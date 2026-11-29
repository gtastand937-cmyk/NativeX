package com.example.core.model

enum class BuildStage(val stepIndex: Int, val label: String) {
    IDLE(0, "Ready"),
    IMPORT_ANALYSIS(1, "Project Analysis"),
    SOURCE_DETECTION(2, "Source Detection"),
    DEPENDENCY_RESOLUTION(3, "Dependency Resolution"),
    GRADLE_CONFIGURATION(4, "Gradle Configuration"),
    JAVA_COMPILATION(5, "Java Compilation"),
    KOTLIN_COMPILATION(6, "Kotlin Compilation"),
    NATIVE_COMPILATION(7, "Native NDK / CMake"),
    RESOURCE_PROCESSING(8, "AAPT2 Resource Processing"),
    APK_PACKAGING(9, "D8 / R8 & APK Packaging"),
    APK_SIGNING(10, "APK Signing & Verification"),
    COMPLETED(11, "Build Completed"),
    FAILED(-1, "Build Failed"),
    CANCELLED(-2, "Build Cancelled")
}

enum class BuildStatus {
    QUEUED, RUNNING, SUCCEEDED, FAILED, CANCELLED
}

enum class LogLevel { INFO, WARN, ERROR, COMMAND }

data class BuildLogLine(
    val id: Long = 0,
    val timestampMs: Long = System.currentTimeMillis(),
    val stage: BuildStage = BuildStage.IDLE,
    val level: LogLevel = LogLevel.INFO,
    val message: String
)

data class BuildDiagnosis(
    val category: String,
    val explanation: String,
    val suggestedFix: String
)

data class BuildServerHealth(
    val reachable: Boolean,
    val serverVersion: String? = null,
    val gradleVersion: String? = null,
    val androidSdkVersion: String? = null,
    val ndkInstalled: Boolean = false,
    val flutterInstalled: Boolean = false,
    val pythonInstalled: Boolean = false,
    val nodeInstalled: Boolean = false,
    val activeWorkers: Int = 0,
    val errorMessage: String? = null
)

data class WorkspaceFileNode(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val extension: String = ""
)
