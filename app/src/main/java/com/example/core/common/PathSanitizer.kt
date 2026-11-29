package com.example.core.common

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PathSanitizer {
    /**
     * Resolves a relative path inside [rootDir] and guarantees the canonical target
     * never escapes [rootDir] (Zip-Slip / Path Traversal confinement).
     */
    fun resolveSafe(rootDir: File, relativePath: String): File {
        val cleaned = relativePath
            .replace('\\', '/')
            .trimStart('/')
        require(cleaned.isNotBlank()) { "Path must not be empty" }
        require(!cleaned.contains('\u0000')) { "Invalid null byte in path" }

        val rootCanonical = rootDir.canonicalFile
        val candidate = File(rootCanonical, cleaned).canonicalFile
        val rootPrefix = rootCanonical.path.trimEnd(File.separatorChar) + File.separator
        require(candidate.path == rootCanonical.path || candidate.path.startsWith(rootPrefix)) {
            "Unsafe path traversal detected: $relativePath"
        }
        return candidate
    }

    fun isValidPackageName(packageName: String): Boolean {
        val regex = Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+$")
        return regex.matches(packageName) && !packageName.contains("..")
    }

    fun sanitizeFileName(name: String): String {
        val base = name.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_')
        return base.ifBlank { "file_${System.currentTimeMillis()}" }
    }
}

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return if (min > 0) "${min}m ${sec}s" else "${sec}s"
    }

    fun formatTimestamp(epochMs: Long): String {
        val sdf = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.US)
        return sdf.format(Date(epochMs))
    }
}

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String, val suggestion: String? = null) : UiState<Nothing>
}
