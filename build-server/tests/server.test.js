import test from 'node:test';
import assert from 'node:assert/strict';
import os from 'node:os';
import path from 'node:path';
import { resolveSafePath } from '../project-processor/pathUtils.js';
import { buildTaskArguments } from '../gradle-runner/gradleExecutor.js';

test('resolveSafePath blocks Zip-Slip traversal', () => {
  const base = path.join(os.tmpdir(), 'uab-test-base');
  assert.throws(() => resolveSafePath(base, '../../etc/passwd'), /Path traversal blocked/);
  assert.throws(() => resolveSafePath(base, '../outside/file.txt'), /Path traversal blocked/);
  const ok = resolveSafePath(base, 'app/src/main/MainActivity.kt');
  assert.ok(ok.startsWith(path.resolve(base) + path.sep));
});

test('buildTaskArguments maps debug/release APK and AAB tasks cleanly', () => {
  const debugApk = buildTaskArguments({ buildType: 'debug', outputFormat: 'apk', clean: false }, 'gradle');
  assert.ok(debugApk.args.includes('assembleDebug'));

  const releaseAab = buildTaskArguments({ buildType: 'release', outputFormat: 'aab', clean: true }, 'gradle');
  assert.equal(releaseAab.args[0], 'clean');
  assert.ok(releaseAab.args.includes('bundleRelease'));
});
