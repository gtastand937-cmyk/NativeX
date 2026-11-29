import fs from 'node:fs';
import path from 'node:path';

function walkFiles(dir, acc = []) {
  if (!fs.existsSync(dir)) return acc;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walkFiles(full, acc);
    else if (entry.isFile()) acc.push(full);
  }
  return acc;
}

export function findCompiledArtifact(workspaceDir, metadata) {
  const isAab = metadata.outputFormat === 'aab';
  const ext = isAab ? '.aab' : '.apk';
  const searchRoots = [
    path.join(workspaceDir, 'app', 'build', 'outputs'),
    path.join(workspaceDir, 'build', 'app', 'outputs')
  ];

  const candidates = searchRoots.flatMap((r) => walkFiles(r))
    .filter((f) => f.endsWith(ext) && !f.endsWith('-androidTest.apk'));

  if (candidates.length === 0) {
    return null;
  }

  // Prefer signed or release/debug matching file
  const preferredTag = metadata.buildType === 'release' ? 'release' : 'debug';
  return candidates.find((f) => f.toLowerCase().includes(preferredTag)) || candidates[0];
}
