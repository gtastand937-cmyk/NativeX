package com.example.filemanager

import android.content.ContentResolver
import android.net.Uri
import com.example.core.common.PathSanitizer
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object ZipArchiveManager {
    private const val MAX_ENTRY_COUNT = 8000
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 250L * 1024L * 1024L // 250 MB zip-bomb guard

    data class ExtractionReport(
        val extractedFiles: Int,
        val totalBytes: Long,
        val skippedUnsafeEntries: Int
    )

    fun extractZipFromUri(
        contentResolver: ContentResolver,
        zipUri: Uri,
        destDir: File
    ): ExtractionReport {
        val inputStream = contentResolver.openInputStream(zipUri)
            ?: throw IllegalStateException("Cannot open ZIP archive URI")
        return inputStream.use { stream ->
            extractZipStream(stream, destDir)
        }
    }

    fun extractZipStream(inputStream: InputStream, destDir: File): ExtractionReport {
        if (!destDir.exists()) destDir.mkdirs()
        var entryCount = 0
        var totalBytes = 0L
        var skipped = 0
        val buffer = ByteArray(8192)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ENTRY_COUNT) {
                    throw SecurityException("ZIP archive exceeds maximum allowed entry count ($MAX_ENTRY_COUNT)")
                }
                val entryName = entry.name
                val targetFile = runCatching {
                    PathSanitizer.resolveSafe(destDir, entryName)
                }.getOrNull()

                if (targetFile == null) {
                    skipped++
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    FileOutputStream(targetFile).use { fos ->
                        var read = zis.read(buffer)
                        while (read != -1) {
                            totalBytes += read
                            if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                throw SecurityException("ZIP archive exceeds maximum uncompressed size (250 MB)")
                            }
                            fos.write(buffer, 0, read)
                            read = zis.read(buffer)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        stripSingleRootWrapperIfPresent(destDir)
        return ExtractionReport(
            extractedFiles = countFiles(destDir),
            totalBytes = totalBytes,
            skippedUnsafeEntries = skipped
        )
    }

    private fun stripSingleRootWrapperIfPresent(destDir: File) {
        val children = destDir.listFiles()?.filter { it.name != "__MACOSX" } ?: return
        if (children.size == 1 && children[0].isDirectory) {
            val wrapper = children[0]
            val innerFiles = wrapper.listFiles() ?: return
            for (inner in innerFiles) {
                val moved = File(destDir, inner.name)
                if (!moved.exists()) {
                    inner.renameTo(moved)
                }
            }
            wrapper.deleteRecursively()
        }
    }

    fun zipDirectory(sourceDir: File, targetZipFile: File): File {
        targetZipFile.parentFile?.mkdirs()
        val baseCanonical = sourceDir.canonicalPath
        ZipOutputStream(BufferedOutputStream(FileOutputStream(targetZipFile))).use { zos ->
            val files = sourceDir.walkTopDown().filter { it.isFile }.toList()
            val buffer = ByteArray(8192)
            for (file in files) {
                val rel = file.canonicalPath
                    .removePrefix(baseCanonical)
                    .trimStart(File.separatorChar)
                    .replace(File.separatorChar, '/')
                if (rel.isBlank() || rel.startsWith(".git/") || rel.startsWith("build/") || rel.startsWith(".gradle/")) {
                    continue
                }
                zos.putNextEntry(ZipEntry(rel))
                BufferedInputStream(FileInputStream(file)).use { bis ->
                    var len = bis.read(buffer)
                    while (len != -1) {
                        zos.write(buffer, 0, len)
                        len = bis.read(buffer)
                    }
                }
                zos.closeEntry()
            }
        }
        return targetZipFile
    }

    private fun countFiles(dir: File): Int =
        dir.walkTopDown().count { it.isFile }
}
