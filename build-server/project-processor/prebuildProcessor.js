import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { config } from '../configuration/config.js';

function runCommand(cmd, args, cwd, onLog) {
  return new Promise((resolve, reject) => {
    onLog(`$ ${cmd} ${args.join(' ')}`);
    const proc = spawn(cmd, args, { cwd, shell: false, env: process.env });
    proc.stdout.on('data', (chunk) => {
      chunk.toString().split(/\r?\n/).filter(Boolean).forEach(onLog);
    });
    proc.stderr.on('data', (chunk) => {
      chunk.toString().split(/\r?\n/).filter(Boolean).forEach(onLog);
    });
    proc.on('error', reject);
    proc.on('close', (code) => {
      if (code === 0) resolve();
      else reject(new Error(`${cmd} exited with code ${code}`));
    });
  });
}

export async function prepareProjectWorkspace(workspaceDir, metadata, onLog) {
  onLog('[uab] Analyzing uploaded project structure...');

  // Write local.properties pointing to server Android SDK (never trusting uploaded local.properties)
  const localProps = [
    `sdk.dir=${config.androidHome}`,
    config.androidNdkHome ? `ndk.dir=${config.androidNdkHome}` : null
  ].filter(Boolean).join('\n') + '\n';
  fs.writeFileSync(path.join(workspaceDir, 'local.properties'), localProps, 'utf8');

  const prebuildFile = path.join(workspaceDir, 'uab-prebuild.json');
  if (fs.existsSync(prebuildFile)) {
    const prebuild = JSON.parse(fs.readFileSync(prebuildFile, 'utf8'));

    if (prebuild.engine === 'react') {
      const webDir = path.join(workspaceDir, 'web_src');
      const targetAssets = path.join(workspaceDir, 'app/src/main/assets/www');
      if (fs.existsSync(path.join(webDir, 'package.json'))) {
        onLog('[uab] Running npm install && npm run build for React/Web bundle...');
        await runCommand('npm', ['install', '--no-audit', '--no-fund'], webDir, onLog);
        await runCommand('npm', ['run', 'build'], webDir, onLog);

        const distCandidate = ['dist', 'build', 'out'].map((d) => path.join(webDir, d)).find((d) => fs.existsSync(d));
        if (distCandidate) {
          fs.rmSync(targetAssets, { recursive: true, force: true });
          fs.cpSync(distCandidate, targetAssets, { recursive: true });
          onLog(`[uab] Copied web production bundle from ${path.basename(distCandidate)}/ into app/src/main/assets/www/`);
        }
      }
    }

    if (prebuild.engine === 'flutter') {
      const androidDir = path.join(workspaceDir, 'android');
      if (!fs.existsSync(androidDir)) {
        onLog('[uab] Generating Android embedding with flutter create...');
        await runCommand(config.flutterBin, ['create', '.', '--platforms=android'], workspaceDir, onLog);
      }
      await runCommand(config.flutterBin, ['pub', 'get'], workspaceDir, onLog);
      return { runner: 'flutter' };
    }
  }

  return { runner: 'gradle' };
}
