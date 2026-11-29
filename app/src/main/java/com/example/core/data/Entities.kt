package com.example.core.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val workspacePath: String,
    val convertedPath: String?,
    val detectedLanguage: String,
    val selectedEngine: String,
    val frameworkName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val minSdk: Int,
    val targetSdk: Int,
    val orientation: String,
    val internetPermission: Boolean,
    val cameraPermission: Boolean,
    val locationPermission: Boolean,
    val customPermissionsCsv: String,
    val buildType: String,
    val outputFormat: String,
    val customIconUri: String?,
    val apiBaseUrl: String,
    val offlineAssetsMode: Boolean,
    val fileCount: Int,
    val totalBytes: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(
    tableName = "builds",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class BuildRecordEntity(
    @PrimaryKey val id: String,
    val remoteBuildId: String?,
    val projectId: String,
    val projectName: String,
    val packageName: String,
    val engineId: String,
    val buildType: String,
    val outputFormat: String,
    val status: String,
    val currentStage: String,
    val progressPercent: Int,
    val startedAtMs: Long,
    val finishedAtMs: Long?,
    val durationMs: Long,
    val errorSummary: String?,
    val errorSuggestion: String?,
    val logDump: String
)

@Entity(
    tableName = "apk_artifacts",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class ApkArtifactEntity(
    @PrimaryKey val id: String,
    val buildId: String,
    val projectId: String,
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Int,
    val minSdk: Int,
    val targetSdk: Int,
    val buildType: String,
    val outputFormat: String,
    val signingStatus: String,
    val sha256Digest: String,
    val createdAtMs: Long
)
