import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import express from 'express';
import multer from 'multer';
import { config } from '../configuration/config.js';
import { probeInstalledToolchains } from '../dependency-resolver/toolchainProbe.js';
import { cancelBuild, enqueueBuild, getActiveWorkerCount, getBuildRecord } from '../workers/buildWorker.js';

export function createServerApp() {
  const app = express();
  app.use(express.json({ limit: '1mb' }));

  const uploadDir = path.join(os.tmpdir(), 'uab-uploads');
  fs.mkdirSync(uploadDir, { recursive: true });
  const upload = multer({
    dest: uploadDir,
    limits: { fileSize: config.maxUploadBytes }
  });

  // Bearer token authentication middleware
  app.use((req, res, next) => {
    if (!config.authToken) {
      return next();
    }
    const header = req.headers.authorization || '';
    const token = header.startsWith('Bearer ') ? header.slice(7).trim() : '';
    const expected = Buffer.from(config.authToken);
    const provided = Buffer.from(token);
    if (expected.length !== provided.length || !crypto.timingSafeEqual(expected, provided)) {
      return res.status(401).json({ error: 'Unauthorized: invalid or missing Bearer token' });
    }
    next();
  });

  app.get('/api/v1/health', async (_req, res) => {
    const toolchains = await probeInstalledToolchains();
    res.json({
      ok: true,
      ...toolchains,
      activeWorkers: getActiveWorkerCount()
    });
  });

  app.post('/api/v1/builds', upload.single('project'), (req, res) => {
    if (!req.file) {
      return res.status(400).json({ error: 'Missing project ZIP upload' });
    }
    let metadata = {};
    try {
      metadata = req.body?.metadata ? JSON.parse(req.body.metadata) : {};
    } catch {
      fs.rmSync(req.file.path, { force: true });
      return res.status(400).json({ error: 'Invalid metadata JSON' });
    }

    const record = enqueueBuild(req.file.path, metadata);
    res.status(202).json({
      buildId: record.buildId,
      status: record.status
    });
  });

  app.get('/api/v1/builds/:id', (req, res) => {
    const record = getBuildRecord(req.params.id);
    if (!record) {
      return res.status(404).json({ error: 'Build ID not found' });
    }
    const fromLine = Math.max(0, Number(req.query.fromLine || 0));
    res.json({
      buildId: record.buildId,
      status: record.status,
      stage: record.stage,
      progress: record.progress,
      logs: record.logs.slice(fromLine),
      error: record.error,
      artifactFileName: record.artifactFileName,
      artifactSizeBytes: record.artifactSizeBytes,
      sha256: record.sha256,
      signingStatus: record.signingStatus
    });
  });

  app.post('/api/v1/builds/:id/cancel', (req, res) => {
    const ok = cancelBuild(req.params.id);
    if (!ok) return res.status(404).json({ error: 'Build ID not found' });
    res.json({ cancelled: true });
  });

  app.get('/api/v1/builds/:id/artifact', (req, res) => {
    const record = getBuildRecord(req.params.id);
    if (!record || record.status !== 'SUCCEEDED' || !record.artifactPath) {
      return res.status(404).json({ error: 'Compiled artifact not available' });
    }
    const base = path.resolve(config.storageDir);
    const resolved = path.resolve(record.artifactPath);
    if (!resolved.startsWith(base + path.sep) || !fs.existsSync(resolved)) {
      return res.status(404).json({ error: 'Artifact file missing' });
    }
    res.download(resolved, record.artifactFileName);
  });

  return app;
}

if (process.argv[1] && process.argv[1].endsWith('server.js')) {
  const app = createServerApp();
  app.listen(config.port, '0.0.0.0', () => {
    console.log(`Universal APK Builder Server listening on :${config.port}`);
    if (!config.authToken) {
      console.warn('WARNING: BUILD_SERVER_TOKEN is empty. Set it before exposing outside localhost.');
    }
  });
}
