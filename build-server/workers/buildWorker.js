import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { config } from '../configuration/config.js';
import { extractZipSafely } from '../project-processor/zipExtractor.js';
import { prepareProjectWorkspace } from '../project-processor/prebuildProcessor.js';
import { buildTaskArguments, executeBuildCommand } from '../gradle-runner/gradleExecutor.js';
import { findCompiledArtifact } from '../apk-packager/artifactFinder.js';
import { signAndVerifyApk } from '../apk-signer/apkSigner.js';

const buildRecords = new Map();
const activeProcesses = new Map();

export function getActiveWorkerCount() {
  return activeProcesses.size;
}

export function getBuildRecord(buildId) {
  return buildRecords.get(buildId) || null;
}

export function cancelBuild(buildId) {
  const record = buildRecords.get(buildId);
  if (!record) return false;
  const proc = activeProcesses.get(buildId);
  if (proc) {
    proc.kill('SIGTERM');
    setTimeout(() => proc.kill('SIGKILL'), 3000);
  }
  record.status = 'CANCELLED';
  record.stage = 'CANCELLED';
  record.logs.push('[uab] Cancellation requested.');
  return true;
}

export function enqueueBuild(uploadedZipPath, metadata) {
  const buildId = crypto.randomUUID().slice(0, 12);
  const record = {
    buildId,
    status: 'QUEUED',
    stage: 'IMPORT_ANALYSIS',
    progress: 15,
    logs: ['[uab] Build accepted by remote server.'],
    error: null,
    artifactPath: null,
    artifactFileName: null,
    artifactSizeBytes: null,
    sha256: null,
    signingStatus: null
  };
  buildRecords.set(buildId, record);

  runBuildPipeline(buildId, uploadedZipPath, metadata).catch((err) => {
    if (record.status !== 'CANCELLED') {
      record.status = 'FAILED';
      record.stage = 'FAILED';
      record.error = err.message || 'Unknown build failure';
      record.logs.push(`[error] ${record.error}`);
    }
  });

  return record;
}

async function runBuildPipeline(buildId, uploadedZipPath, metadata) {
  const record = buildRecords.get(buildId);
  const workspaceDir = path.join(config.workRoot, buildId);
  fs.mkdirSync(config.storageDir, { recursive: true });

  const appendLog = (line) => {
    record.logs.push(line);
    const lower = line.toLowerCase();
    if (lower.includes('configuring') || lower.includes(':prebuild')) {
      record.stage = 'GRADLE_CONFIGURATION';
      record.progress = Math.max(record.progress, 35);
    } else if (lower.includes('compile') && lower.includes('java')) {
      record.stage = 'JAVA_COMPILATION';
      record.progress = Math.max(record.progress, 50);
    } else if (lower.includes('compile') && lower.includes('kotlin')) {
      record.stage = 'KOTLIN_COMPILATION';
      record.progress = Math.max(record.progress, 60);
    } else if (lower.includes('cmake') || lower.includes('ndk')) {
      record.stage = 'NATIVE_COMPILATION';
      record.progress = Math.max(record.progress, 68);
    } else if (lower.includes('resources') || lower.includes('aapt')) {
      record.stage = 'RESOURCE_PROCESSING';
      record.progress = Math.max(record.progress, 75);
    } else if (lower.includes('dex') || lower.includes('package') || lower.includes('bundle')) {
      record.stage = 'APK_PACKAGING';
      record.progress = Math.max(record.progress, 85);
    }
  };

  try {
    record.status = 'RUNNING';
    const { extractedFiles } = extractZipSafely(uploadedZipPath, workspaceDir);
    appendLog(`[uab] Extracted ${extractedFiles} project files into isolated workspace.`);
    record.progress = 25;

    const { runner } = await prepareProjectWorkspace(workspaceDir, metadata, appendLog);
    if (record.status === 'CANCELLED') return;

    const { cmd, args } = buildTaskArguments(metadata, runner);
    await executeBuildCommand({
      cmd,
      args,
      cwd: workspaceDir,
      timeoutMs: config.buildTimeoutMs,
      onLog: appendLog,
      registerProcess: (proc) => activeProcesses.set(buildId, proc)
    });
    activeProcesses.delete(buildId);
    if (record.status === 'CANCELLED') return;

    const rawArtifact = findCompiledArtifact(workspaceDir, metadata);
    if (!rawArtifact) {
      throw new Error('Gradle finished but no compiled APK or AAB artifact was found in build outputs.');
    }

    record.stage = 'APK_SIGNING';
    record.progress = 92;
    const { finalPath, sha256, signingStatus } = await signAndVerifyApk({
      artifactPath: rawArtifact,
      workspaceDir,
      metadata,
      onLog: appendLog
    });

    const ext = finalPath.endsWith('.aab') ? 'aab' : 'apk';
    const safeFileName = `${buildId}-${(metadata.packageName || 'app').replace(/[^a-zA-Z0-9._-]/g, '_')}.${ext}`;
    const storedPath = path.join(config.storageDir, safeFileName);
    fs.copyFileSync(finalPath, storedPath);

    record.artifactPath = storedPath;
    record.artifactFileName = safeFileName;
    record.artifactSizeBytes = fs.statSync(storedPath).size;
    record.sha256 = sha256;
    record.signingStatus = signingStatus;
    record.stage = 'COMPLETED';
    record.progress = 100;
    record.status = 'SUCCEEDED';
    appendLog(`[uab] Artifact ready: ${safeFileName} (${record.artifactSizeBytes} bytes)`);
  } finally {
    activeProcesses.delete(buildId);
    fs.rmSync(uploadedZipPath, { force: true });
    fs.rmSync(workspaceDir, { recursive: true, force: true });
  }
}
