import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const rootDir = path.resolve(__dirname, '..');

export const config = {
  port: Number(process.env.PORT || 8787),
  authToken: (process.env.BUILD_SERVER_TOKEN || '').trim(),
  androidHome: process.env.ANDROID_HOME || '/opt/android-sdk',
  androidNdkHome: process.env.ANDROID_NDK_HOME || '',
  gradleBin: process.env.GRADLE_BIN || 'gradle',
  flutterBin: process.env.FLUTTER_BIN || 'flutter',
  maxUploadBytes: Number(process.env.MAX_UPLOAD_MB || 200) * 1024 * 1024,
  buildTimeoutMs: Number(process.env.BUILD_TIMEOUT_MS || 15 * 60 * 1000),
  workRoot: path.join(os.tmpdir(), 'uab-build-workspaces'),
  storageDir: path.join(rootDir, 'storage', 'artifacts'),
  keystoreDir: path.join(rootDir, 'storage', 'keystores')
};
