import path from 'node:path';

export function resolveSafePath(baseDir, relativePath) {
  const normalizedBase = path.resolve(baseDir);
  const cleaned = String(relativePath || '').replace(/\\/g, '/').replace(/^\/+/, '');
  if (!cleaned || cleaned.includes('\0')) {
    throw new Error(`Invalid archive entry path: ${relativePath}`);
  }
  const target = path.resolve(normalizedBase, cleaned);
  if (target !== normalizedBase && !target.startsWith(normalizedBase + path.sep)) {
    throw new Error(`Path traversal blocked: ${relativePath}`);
  }
  return target;
}
