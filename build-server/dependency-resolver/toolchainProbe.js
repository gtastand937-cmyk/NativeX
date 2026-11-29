import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { config } from '../configuration/config.js';

function probeVersion(cmd, args) {
  return new Promise((resolve) => {
    const proc = spawn(cmd, args, { shell: false });
    let out = '';
    proc.stdout.on('data', (d) => { out += d.toString(); });
    proc.stderr.on('data', (d) => { out += d.toString(); });
    proc.on('error', () => resolve({ ok: false, output: '' }));
    proc.on('close', (code) => resolve({ ok: code === 0, output: out.trim() }));
  });
}

export async function probeInstalledToolchains() {
  const [gradleRes, nodeRes, pythonRes, flutterRes] = await Promise.all([
    probeVersion(config.gradleBin, ['--version']),
    probeVersion('node', ['--version']),
    probeVersion('python3', ['--version']),
    probeVersion(config.flutterBin, ['--version'])
  ]);

  const gradleLine = gradleRes.output.split(/\r?\n/).find((l) => l.includes('Gradle')) || 'Unavailable';
  const platformsDir = path.join(config.androidHome, 'platforms');
  const platforms = fs.existsSync(platformsDir) ? fs.readdirSync(platformsDir) : [];
  const ndkExists = Boolean(config.androidNdkHome && fs.existsSync(config.androidNdkHome)) ||
    fs.existsSync(path.join(config.androidHome, 'ndk'));

  return {
    version: '1.0.0',
    gradleVersion: gradleLine.replace('Gradle ', '').trim(),
    androidSdk: platforms.join(', ') || 'Configured',
    ndkInstalled: ndkExists,
    flutterInstalled: flutterRes.ok,
    pythonInstalled: pythonRes.ok,
    nodeInstalled: nodeRes.ok
  };
}
