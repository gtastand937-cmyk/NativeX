import { spawn } from 'node:child_process';
import { config } from '../configuration/config.js';

export function buildTaskArguments(metadata, runner) {
  const isRelease = metadata.buildType === 'release';
  const isAab = metadata.outputFormat === 'aab';

  if (runner === 'flutter') {
    if (isAab) {
      return { cmd: config.flutterBin, args: ['build', 'appbundle', isRelease ? '--release' : '--debug'] };
    }
    return { cmd: config.flutterBin, args: ['build', 'apk', isRelease ? '--release' : '--debug'] };
  }

  const args = [];
  if (metadata.clean) {
    args.push('clean');
  }
  if (isAab) {
    args.push(isRelease ? 'bundleRelease' : 'bundleDebug');
  } else {
    args.push(isRelease ? 'assembleRelease' : 'assembleDebug');
  }
  args.push('--no-daemon', '--console=plain', '--stacktrace');
  return { cmd: config.gradleBin, args };
}

export function executeBuildCommand({ cmd, args, cwd, timeoutMs, onLog, registerProcess }) {
  return new Promise((resolve, reject) => {
    onLog(`$ ${cmd} ${args.join(' ')}`);
    const proc = spawn(cmd, args, {
      cwd,
      shell: false,
      env: {
        ...process.env,
        ANDROID_HOME: config.androidHome,
        ANDROID_SDK_ROOT: config.androidHome
      }
    });

    if (registerProcess) registerProcess(proc);

    const timer = setTimeout(() => {
      proc.kill('SIGTERM');
      setTimeout(() => proc.kill('SIGKILL'), 5000);
      reject(new Error(`Build timed out after ${Math.round(timeoutMs / 1000)}s`));
    }, timeoutMs);

    const emitLines = (chunk) => {
      chunk.toString().split(/\r?\n/).forEach((line) => {
        if (line.trim().length > 0) onLog(line);
      });
    };

    proc.stdout.on('data', emitLines);
    proc.stderr.on('data', emitLines);

    proc.on('error', (err) => {
      clearTimeout(timer);
      reject(err);
    });

    proc.on('close', (code, signal) => {
      clearTimeout(timer);
      if (signal === 'SIGTERM' || signal === 'SIGKILL') {
        reject(new Error('Build cancelled'));
      } else if (code === 0) {
        resolve();
      } else {
        reject(new Error(`${cmd} failed with exit code ${code}`));
      }
    });
  });
}
