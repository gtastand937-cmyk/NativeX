package com.example.core.data

import com.example.core.model.BuildTypeOption
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.BuildOutputFormat
import com.example.core.model.ScreenOrientationOption
import kotlinx.coroutines.flow.Flow

class ProjectRepository(private val projectDao: ProjectDao) {
    val projects: Flow<List<ProjectEntity>> = projectDao.observeAllProjects()

    suspend fun getProject(id: String): ProjectEntity? = projectDao.getById(id)

    suspend fun saveProject(project: ProjectEntity) = projectDao.upsert(project)

    suspend fun deleteProject(id: String) = projectDao.deleteById(id)
}

class BuildRepository(
    private val buildDao: BuildDao,
    private val apkArtifactDao: ApkArtifactDao
) {
    val builds: Flow<List<BuildRecordEntity>> = buildDao.observeAllBuilds()
    val apks: Flow<List<ApkArtifactEntity>> = apkArtifactDao.observeAllApks()

    fun buildsForProject(projectId: String): Flow<List<BuildRecordEntity>> =
        buildDao.observeBuildsForProject(projectId)

    suspend fun getBuild(id: String): BuildRecordEntity? = buildDao.getById(id)

    suspend fun saveBuild(build: BuildRecordEntity) = buildDao.upsert(build)

    suspend fun deleteBuild(id: String) = buildDao.deleteById(id)

    suspend fun saveApk(artifact: ApkArtifactEntity) = apkArtifactDao.upsert(artifact)

    suspend fun deleteApk(id: String) = apkArtifactDao.deleteById(id)
}

fun ProjectEntity.toConversionConfig(): ConversionConfig = ConversionConfig(
    engine = runCatching { ConversionEngineType.valueOf(selectedEngine) }
        .getOrDefault(ConversionEngineType.KOTLIN),
    appName = name,
    packageName = packageName,
    versionName = versionName,
    versionCode = versionCode,
    minSdk = minSdk,
    targetSdk = targetSdk,
    orientation = runCatching { ScreenOrientationOption.valueOf(orientation) }
        .getOrDefault(ScreenOrientationOption.UNSPECIFIED),
    internetPermission = internetPermission,
    cameraPermission = cameraPermission,
    locationPermission = locationPermission,
    customPermissions = customPermissionsCsv.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() },
    customIconUri = customIconUri,
    buildType = runCatching { BuildTypeOption.valueOf(buildType) }
        .getOrDefault(BuildTypeOption.DEBUG),
    outputFormat = runCatching { BuildOutputFormat.valueOf(outputFormat) }
        .getOrDefault(BuildOutputFormat.APK),
    apiBaseUrl = apiBaseUrl,
    offlineAssetsMode = offlineAssetsMode
)
