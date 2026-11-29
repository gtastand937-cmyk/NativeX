package com.example.filemanager

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.core.common.PathSanitizer
import com.example.core.model.WorkspaceFileNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class WorkspaceFileManager(private val context: Context) {

    val projectsRootDir: File
        get() = File(context.filesDir, "projects").apply { if (!exists()) mkdirs() }

    val apksDir: File
        get() = File(context.filesDir, "apks").apply { if (!exists()) mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { if (!exists()) mkdirs() }

    fun getProjectSourceDir(projectId: String): File {
        val safeId = PathSanitizer.sanitizeFileName(projectId)
        return File(projectsRootDir, "$safeId/source").apply { if (!exists()) mkdirs() }
    }

    fun getProjectConvertedDir(projectId: String): File {
        val safeId = PathSanitizer.sanitizeFileName(projectId)
        return File(projectsRootDir, "$safeId/android_project").apply { if (!exists()) mkdirs() }
    }

    fun deleteProjectWorkspace(projectId: String) {
        val safeId = PathSanitizer.sanitizeFileName(projectId)
        File(projectsRootDir, safeId).deleteRecursively()
    }

    suspend fun listDirectory(rootDir: File, relativeDir: String = ""): List<WorkspaceFileNode> =
        withContext(Dispatchers.IO) {
            val dir = if (relativeDir.isBlank()) rootDir else PathSanitizer.resolveSafe(rootDir, relativeDir)
            if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
            val rootCanonical = rootDir.canonicalPath
            (dir.listFiles() ?: emptyArray())
                .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                .map { file ->
                    val rel = file.canonicalPath
                        .removePrefix(rootCanonical)
                        .trimStart(File.separatorChar)
                        .replace(File.separatorChar, '/')
                    WorkspaceFileNode(
                        name = file.name,
                        relativePath = rel,
                        isDirectory = file.isDirectory,
                        sizeBytes = if (file.isDirectory) 0L else file.length(),
                        lastModifiedMs = file.lastModified(),
                        extension = if (file.isDirectory) "" else file.extension.lowercase()
                    )
                }
        }

    suspend fun searchFiles(rootDir: File, query: String): List<WorkspaceFileNode> =
        withContext(Dispatchers.IO) {
            if (!rootDir.exists() || query.isBlank()) return@withContext emptyList()
            val q = query.trim().lowercase()
            val rootCanonical = rootDir.canonicalPath
            rootDir.walkTopDown()
                .filter { it != rootDir && it.name.lowercase().contains(q) }
                .take(200)
                .map { file ->
                    val rel = file.canonicalPath
                        .removePrefix(rootCanonical)
                        .trimStart(File.separatorChar)
                        .replace(File.separatorChar, '/')
                    WorkspaceFileNode(
                        name = file.name,
                        relativePath = rel,
                        isDirectory = file.isDirectory,
                        sizeBytes = if (file.isDirectory) 0L else file.length(),
                        lastModifiedMs = file.lastModified(),
                        extension = if (file.isDirectory) "" else file.extension.lowercase()
                    )
                }
                .toList()
        }

    suspend fun readTextFile(rootDir: File, relativePath: String, maxBytes: Int = 512 * 1024): String =
        withContext(Dispatchers.IO) {
            val file = PathSanitizer.resolveSafe(rootDir, relativePath)
            require(file.exists() && file.isFile) { "File not found: $relativePath" }
            if (file.length() > maxBytes) {
                val bytes = ByteArray(maxBytes)
                file.inputStream().use { it.read(bytes) }
                String(bytes, Charsets.UTF_8) + "\n\n/* --- Truncated preview at ${maxBytes / 1024} KB --- */"
            } else {
                file.readText(Charsets.UTF_8)
            }
        }

    suspend fun writeTextFile(rootDir: File, relativePath: String, content: String) =
        withContext(Dispatchers.IO) {
            val file = PathSanitizer.resolveSafe(rootDir, relativePath)
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
        }

    suspend fun createFolder(rootDir: File, relativePath: String) =
        withContext(Dispatchers.IO) {
            val folder = PathSanitizer.resolveSafe(rootDir, relativePath)
            if (!folder.exists()) {
                folder.mkdirs()
            }
        }

    suspend fun renameEntry(rootDir: File, oldRelativePath: String, newName: String): Boolean =
        withContext(Dispatchers.IO) {
            val source = PathSanitizer.resolveSafe(rootDir, oldRelativePath)
            val safeName = PathSanitizer.sanitizeFileName(newName)
            val parentRel = oldRelativePath.substringBeforeLast('/', "")
            val newRel = if (parentRel.isBlank()) safeName else "$parentRel/$safeName"
            val target = PathSanitizer.resolveSafe(rootDir, newRel)
            source.exists() && !target.exists() && source.renameTo(target)
        }

    suspend fun deleteEntry(rootDir: File, relativePath: String): Boolean =
        withContext(Dispatchers.IO) {
            val target = PathSanitizer.resolveSafe(rootDir, relativePath)
            if (!target.exists()) return@withContext false
            if (target.isDirectory) target.deleteRecursively() else target.delete()
        }

    suspend fun copyOrMoveEntry(
        rootDir: File,
        sourceRel: String,
        targetDirRel: String,
        move: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val src = PathSanitizer.resolveSafe(rootDir, sourceRel)
        if (!src.exists()) return@withContext false
        val destRel = if (targetDirRel.isBlank()) src.name else "$targetDirRel/${src.name}"
        val dst = PathSanitizer.resolveSafe(rootDir, destRel)
        if (src.canonicalPath == dst.canonicalPath) return@withContext false
        dst.parentFile?.mkdirs()
        if (move) {
            src.renameTo(dst)
        } else {
            if (src.isDirectory) src.copyRecursively(dst, overwrite = true)
            else src.copyTo(dst, overwrite = true)
            true
        }
    }

    suspend fun importFilesFromUris(uris: List<Uri>, destDir: File): Int = withContext(Dispatchers.IO) {
        var imported = 0
        for (uri in uris) {
            val displayName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}"
            if (displayName.endsWith(".zip", ignoreCase = true) && uris.size == 1) {
                val report = ZipArchiveManager.extractZipFromUri(context.contentResolver, uri, destDir)
                imported += report.extractedFiles
            } else {
                val safeName = PathSanitizer.sanitizeFileName(displayName)
                val target = PathSanitizer.resolveSafe(destDir, safeName)
                target.parentFile?.mkdirs()
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { output ->
                        input.copyTo(output)
                    }
                    imported++
                }
            }
        }
        imported
    }

    suspend fun importFolderFromTreeUri(treeUri: Uri, destDir: File): Int = withContext(Dispatchers.IO) {
        val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("Unable to access selected folder")
        copyDocumentTree(rootDoc, destDir, "")
    }

    private fun copyDocumentTree(doc: DocumentFile, destRoot: File, currentRel: String): Int {
        var count = 0
        for (child in doc.listFiles()) {
            val childName = child.name ?: continue
            if (childName == ".git" || childName == "node_modules" || childName == "build" || childName == ".gradle") {
                continue
            }
            val nextRel = if (currentRel.isBlank()) childName else "$currentRel/$childName"
            val target = runCatching { PathSanitizer.resolveSafe(destRoot, nextRel) }.getOrNull() ?: continue
            if (child.isDirectory) {
                target.mkdirs()
                count += copyDocumentTree(child, destRoot, nextRel)
            } else if (child.isFile) {
                target.parentFile?.mkdirs()
                context.contentResolver.openInputStream(child.uri)?.use { input ->
                    FileOutputStream(target).use { out -> input.copyTo(out) }
                    count++
                }
            }
        }
        return count
    }

    fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    fun calculateStats(rootDir: File): Pair<Int, Long> {
        if (!rootDir.exists()) return 0 to 0L
        var count = 0
        var bytes = 0L
        rootDir.walkTopDown().filter { it.isFile }.forEach {
            count++
            bytes += it.length()
        }
        return count to bytes
    }
}
