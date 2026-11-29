import { spawn } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { config } from '../configuration/config.js';

function findLatestBuildToolsDir() {
  const btRoot = path.join(config.androidHome, 'build-tools');
  if (!fs.existsSync(btRoot)) return null;
  const dirs = fs.readdirSync(btRoot).sort().reverse();
  return dirs.length > 0 ? path.join(btRoot, dirs[0]) : null;
}

function runTool(bin, args, onLog) {
  return new Promise((resolve, reject) => {
    onLog(`$ ${path.basename(bin)} ${args.join(' ')}`);
    const proc = spawn(bin, args, { shell: false });
    proc.stdout.on('data', (d) => d.toString().split(/\r?\n/).filter(Boolean).forEach(onLog));
    proc.stderr.on('data', (d) => d.toString().split(/\r?\n/).filter(Boolean).forEach(onLog));
    proc.on('error', reject);
    proc.on('close', (code) => {
      if (code === 0) resolve();
      else reject(new Error(`${path.basename(bin)} exited with code ${code}`));
    });
  });
}

async function ensureDebugKeystore(onLog) {
  fs.mkdirSync(config.keystoreDir, { recursive: true });
  const ksPath = path.join(config.keystoreDir, 'uab-debug.jks');
  if (!fs.existsSync(ksPath)) {
    onLog('[uab] Generating debug signing keystore with keytool...');
    await runTool('keytool', [
      '-genkeypair', '-v',
      '-keystore', ksPath,
      '-storepass', 'android',
      '-alias', 'androiddebugkey',
      '-keypass', 'android',
      '-keyalg', 'RSA',
      '-keysize', '2048',
      '-validity', '10000',
      '-dname', 'CN=Universal APK Builder,O=UAB,C=US'
    ], onLog);
  }
  return { ksPath, alias: 'androiddebugkey', storePass: 'android', keyPass: 'android' };
}

export async function signAndVerifyApk({ artifactPath, workspaceDir, metadata, onLog }) {
  if (artifactPath.endsWith('.aab')) {
    const sha256 = computeSha256(artifactPath);
    return { finalPath: artifactPath, sha256, signingStatus: 'Bundle Ready' };
  }

  const btDir = findLatestBuildToolsDir();
  if (!btDir) {
    throw new Error('Android build-tools not found in ANDROID_HOME/build-tools');
  }

  const zipalignBin = path.join(btDir, 'zipalign');
  const apksignerBin = path.join(btDir, 'apksigner');

  const alignedPath = path.join(workspaceDir, 'aligned.apk');
  const signedPath = path.join(workspaceDir, 'signed-output.apk');

  onLog('[uab] Running zipalign (4-byte alignment)...');
  await runTool(zipalignBin, ['-f', '-p', '4', artifactPath, alignedPath], onLog);

  let ksInfo;
  let customKsTemp = null;
  if (metadata.keystoreBase64) {
    customKsTemp = path.join(workspaceDir, 'user-upload.jks');
    fs.writeFileSync(customKsTemp, Buffer.from(metadata.keystoreBase64, 'base64'));
    ksInfo = {
      ksPath: customKsTemp,
      alias: metadata.keystoreAlias || 'upload',
      storePass: metadata.keystorePassword || 'android',
      keyPass: metadata.keyPassword || metadata.keystorePassword || 'android'
    };
  } else {
    ksInfo = await ensureDebugKeystore(onLog);
  }

  onLog('[uab] Signing APK with apksigner (v1+v2+v3)...');
  await runTool(apksignerBin, [
    'sign',
    '--ks', ksInfo.ksPath,
    '--ks-key-alias', ksInfo.alias,
    '--ks-pass', `pass:${ksInfo.storePass}`,
    '--key-pass', `pass:${ksInfo.keyPass}`,
    '--out', signedPath,
    alignedPath
  ], onLog);

  onLog('[uab] Verifying APK signature with apksigner verify...');
  await runTool(apksignerBin, ['verify', '--verbose', signedPath], onLog);

  if (customKsTemp && fs.existsSync(customKsTemp)) {
    fs.unlinkSync(customKsTemp);
  }

  const sha256 = computeSha256(signedPath);
  return {
    finalPath: signedPath,
    sha256,
    signingStatus: metadata.keystoreBase64 ? 'Release Signed (v2+v3)' : 'Debug Signed (v2+v3)'
  };
}

export function computeSha256(filePath) {
  const hash = crypto.createHash('sha256');
  const data = fs.readFileSync(filePath);
  hash.update(data);
  return hash.digest('hex');
}
