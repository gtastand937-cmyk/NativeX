import fs from 'node:fs';
import path from 'node:path';
import AdmZip from 'adm-zip';
import { resolveSafePath } from './pathUtils.js';

const MAX_ENTRIES = 10000;
const MAX_TOTAL_BYTES = 350 * 1024 * 1024;

export function extractZipSafely(zipFilePath, destDir) {
  fs.mkdirSync(destDir, { recursive: true });
  const zip = new AdmZip(zipFilePath);
  const entries = zip.getEntries();

  if (entries.length > MAX_ENTRIES) {
    throw new Error(`Archive contains too many entries (${entries.length} > ${MAX_ENTRIES})`);
  }

  let totalBytes = 0;
  let extractedFiles = 0;

  for (const entry of entries) {
    const targetPath = resolveSafePath(destDir, entry.entryName);
    if (entry.isDirectory) {
      fs.mkdirSync(targetPath, { recursive: true });
      continue;
    }

    const data = entry.getData();
    totalBytes += data.length;
    if (totalBytes > MAX_TOTAL_BYTES) {
      throw new Error('Archive exceeds maximum uncompressed size limit (350 MB)');
    }

    fs.mkdirSync(path.dirname(targetPath), { recursive: true });
    fs.writeFileSync(targetPath, data);
    extractedFiles++;
  }

  return { extractedFiles, totalBytes };
}
