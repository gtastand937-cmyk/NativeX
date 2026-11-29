package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.apkbuilder.RemoteBuildClient
import com.example.apksigner.ApkInspector
import com.example.apksigner.ApkInstaller
import com.example.buildlogs.BuildLogParser
import com.example.conversionengine.ConversionCoordinator
import com.example.core.common.PathSanitizer
import com.example.core.data.ApkArtifactEntity
import com.example.core.data.AppDatabase
import com.example.core.data.AppSettings
import com.example.core.data.BuildRecordEntity
import com.example.core.data.BuildRepository
import com.example.core.data.ProjectEntity
import com.example.core.data.ProjectRepository
import com.example.core.data.SettingsRepository
import com.example.core.data.toConversionConfig
import com.example.core.model.BuildDiagnosis
import com.example.core.model.BuildLogLine
import com.example.core.model.BuildOutputFormat
import com.example.core.model.BuildServerHealth
import com.example.core.model.BuildStage
import com.example.core.model.BuildStatus
import com.example.core.model.BuildTypeOption
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.core.model.LogLevel
import com.example.core.model.ProjectAnalysisResult
import com.example.core.model.ScreenOrientationOption
import com.example.core.model.SigningConfig
import com.example.core.model.WorkspaceFileNode
import com.example.filemanager.WorkspaceFileManager
import com.example.filemanager.ZipArchiveManager
import com.example.projectanalyzer.ProjectAnalyzer
import com.example.projectmanager.ProjectTemplate
import com.example.projectmanager.TemplateFactory
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class FileManagerUiState(
    val inspectingConvertedOutput: Boolean = false,
    val currentSubPath: String = "",
    val nodes: List<WorkspaceFileNode> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<WorkspaceFileNode> = emptyList(),
    val openFilePath: String? = null,
    val openFileContent: String = "",
    val hasUnsavedEdits: Boolean = false,
    val clipboardPath: String? = null,
    val clipboardIsMove: Boolean = false
)

data class BuildDashboardUiState(
    val isBuilding: Boolean = false,
    val activeBuildId: String? = null,
    val activeRemoteBuildId: String? = null,
    val currentStage: BuildStage = BuildStage.IDLE,
    val progressPercent: Int = 0,
    val liveLogs: List<BuildLogLine> = emptyList(),
    val lastDiagnosis: BuildDiagnosis? = null,
    val lastDurationMs: Long = 0L
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val projectRepo = ProjectRepository(db.projectDao())
    private val buildRepo = BuildRepository(db.buildDao(), db.apkArtifactDao())
    private val settingsRepo = SettingsRepository(application)
    val fileManager = WorkspaceFileManager(application)
    private val coordinator = ConversionCoordinator(application)
    private val remoteClient = RemoteBuildClient()

    val projects: StateFlow<List<ProjectEntity>> = projectRepo.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val builds: StateFlow<List<BuildRecordEntity>> = buildRepo.builds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val apks: StateFlow<List<ApkArtifactEntity>> = buildRepo.apks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _analysis = MutableStateFlow<ProjectAnalysisResult?>(null)
    val analysis: StateFlow<ProjectAnalysisResult?> = _analysis.asStateFlow()

    private val _lastConversionOutput = MutableStateFlow<ConversionOutput?>(null)
    val lastConversionOutput: StateFlow<ConversionOutput?> = _lastConversionOutput.asStateFlow()

    private val _fileState = MutableStateFlow(FileManagerUiState())
    val fileState: StateFlow<FileManagerUiState> = _fileState.asStateFlow()

    private val _buildState = MutableStateFlow(BuildDashboardUiState())
    val buildState: StateFlow<BuildDashboardUiState> = _buildState.asStateFlow()

    private val _serverHealth = MutableStateFlow(BuildServerHealth(reachable = false))
    val serverHealth: StateFlow<BuildServerHealth> = _serverHealth.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pendingExportSourceDir = MutableStateFlow<File?>(null)
    private val _pendingSaveApkFile = MutableStateFlow<File?>(null)
    private var activeBuildJob: Job? = null

    init {
        viewModelScope.launch {
            val existing = projectRepo.projects.first()
            if (existing.isNotEmpty() && _selectedProjectId.value == null) {
                selectProject(existing.first().id)
            }
            refreshServerHealth()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun postMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun selectProject(projectId: String) {
        _selectedProjectId.value = projectId
        _fileState.value = FileManagerUiState()
        refreshActiveProjectWorkspace()
    }

    fun createProjectFromTemplate(name: String, template: ProjectTemplate, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val id = UUID.randomUUID().toString().take(12)
            val sourceDir = fileManager.getProjectSourceDir(id)
            val cleanName = name.trim().ifBlank { template.title }
            withContext(Dispatchers.IO) {
                TemplateFactory.populateTemplate(template, sourceDir, cleanName)
            }
            val result = withContext(Dispatchers.IO) { ProjectAnalyzer.analyze(sourceDir) }
            val currentSettings = settings.value
            val slug = cleanName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "app" }.take(14)
            val now = System.currentTimeMillis()
            val entity = ProjectEntity(
                id = id,
                name = cleanName,
                workspacePath = sourceDir.absolutePath,
                convertedPath = null,
                detectedLanguage = result.detectedLanguage.name,
                selectedEngine = template.engine.name,
                frameworkName = result.frameworkName,
                packageName = "com.uab.$slug",
                versionName = "1.0.0",
                versionCode = 1,
                minSdk = currentSettings.defaultMinSdk,
                targetSdk = currentSettings.defaultTargetSdk,
                orientation = ScreenOrientationOption.UNSPECIFIED.name,
                internetPermission = true,
                cameraPermission = false,
                locationPermission = false,
                customPermissionsCsv = "",
                buildType = BuildTypeOption.DEBUG.name,
                outputFormat = BuildOutputFormat.APK.name,
                customIconUri = null,
                apiBaseUrl = "",
                offlineAssetsMode = true,
                fileCount = result.totalFiles,
                totalBytes = result.totalBytes,
                createdAtMs = now,
                updatedAtMs = now
            )
            projectRepo.saveProject(entity)
            _selectedProjectId.value = id
            _analysis.value = result
            refreshFileList()
            _statusMessage.value = "Created '$cleanName' (${result.frameworkName})"
            onCreated(id)
        }
    }

    fun importFilesAsNewOrCurrentProject(
        uris: List<Uri>,
        createNew: Boolean,
        projectNameHint: String? = null,
        onReady: (String) -> Unit = {}
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val targetId = if (createNew || _selectedProjectId.value == null) {
                    UUID.randomUUID().toString().take(12)
                } else {
                    _selectedProjectId.value!!
                }
                val sourceDir = fileManager.getProjectSourceDir(targetId)
                val importedCount = fileManager.importFilesFromUris(uris, sourceDir)
                val firstDisplay = fileManager.resolveDisplayName(uris.first())
                    ?.substringBeforeLast('.')
                    ?.ifBlank { "Imported Project" } ?: "Imported Project"
                val finalName = projectNameHint?.ifBlank { firstDisplay } ?: firstDisplay
                saveAnalyzedProject(targetId, finalName, sourceDir, isNew = createNew || _selectedProjectId.value == null)
                _statusMessage.value = "Imported $importedCount file(s) safely"
                onReady(targetId)
            }.onFailure { err ->
                _statusMessage.value = "Import failed: ${err.message}"
            }
        }
    }

    fun importFolderAsProject(treeUri: Uri, createNew: Boolean, onReady: (String) -> Unit = {}) {
        viewModelScope.launch {
            runCatching {
                val targetId = if (createNew || _selectedProjectId.value == null) {
                    UUID.randomUUID().toString().take(12)
                } else {
                    _selectedProjectId.value!!
                }
                val sourceDir = fileManager.getProjectSourceDir(targetId)
                val count = fileManager.importFolderFromTreeUri(treeUri, sourceDir)
                val folderName = fileManager.resolveDisplayName(treeUri)?.ifBlank { "Imported Folder" } ?: "Imported Folder"
                saveAnalyzedProject(targetId, folderName, sourceDir, isNew = createNew || _selectedProjectId.value == null)
                _statusMessage.value = "Imported folder ($count files)"
                onReady(targetId)
            }.onFailure { err ->
                _statusMessage.value = "Folder import failed: ${err.message}"
            }
        }
    }

    private suspend fun saveAnalyzedProject(
        id: String,
        name: String,
        sourceDir: File,
        isNew: Boolean
    ) {
        val result = withContext(Dispatchers.IO) { ProjectAnalyzer.analyze(sourceDir) }
        val existing = projectRepo.getProject(id)
        val now = System.currentTimeMillis()
        val currentSettings = settings.value
        val slug = name.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "app" }.take(14)

        val entity = if (existing != null && !isNew) {
            existing.copy(
                detectedLanguage = result.detectedLanguage.name,
                frameworkName = result.frameworkName,
                fileCount = result.totalFiles,
                totalBytes = result.totalBytes,
                updatedAtMs = now
            )
        } else {
            ProjectEntity(
                id = id,
                name = name,
                workspacePath = sourceDir.absolutePath,
                convertedPath = null,
                detectedLanguage = result.detectedLanguage.name,
                selectedEngine = result.recommendedEngine.name,
                frameworkName = result.frameworkName,
                packageName = "com.uab.$slug",
                versionName = "1.0.0",
                versionCode = 1,
                minSdk = currentSettings.defaultMinSdk,
                targetSdk = currentSettings.defaultTargetSdk,
                orientation = ScreenOrientationOption.UNSPECIFIED.name,
                internetPermission = true,
                cameraPermission = "android.permission.CAMERA" in result.detectedPermissions,
                locationPermission = "android.permission.ACCESS_FINE_LOCATION" in result.detectedPermissions,
                customPermissionsCsv = "",
                buildType = BuildTypeOption.DEBUG.name,
                outputFormat = BuildOutputFormat.APK.name,
                customIconUri = null,
                apiBaseUrl = "",
                offlineAssetsMode = true,
                fileCount = result.totalFiles,
                totalBytes = result.totalBytes,
                createdAtMs = now,
                updatedAtMs = now
            )
        }
        projectRepo.saveProject(entity)
        _selectedProjectId.value = id
        _analysis.value = result
        refreshFileList()
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                fileManager.deleteProjectWorkspace(project.id)
            }
            projectRepo.deleteProject(project.id)
            if (_selectedProjectId.value == project.id) {
                _selectedProjectId.value = projects.value.firstOrNull { it.id != project.id }?.id
                refreshActiveProjectWorkspace()
            }
            _statusMessage.value = "Deleted '${project.name}'"
        }
    }

    fun refreshActiveProjectWorkspace() {
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val sourceDir = File(proj.workspacePath)
            val result = withContext(Dispatchers.IO) { ProjectAnalyzer.analyze(sourceDir) }
            _analysis.value = result
            projectRepo.saveProject(
                proj.copy(
                    detectedLanguage = result.detectedLanguage.name,
                    frameworkName = result.frameworkName,
                    fileCount = result.totalFiles,
                    totalBytes = result.totalBytes,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            refreshFileList()
        }
    }

    fun updateProjectConfig(transform: (ProjectEntity) -> ProjectEntity) {
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val current = projectRepo.getProject(pid) ?: return@launch
            val updated = transform(current).copy(updatedAtMs = System.currentTimeMillis())
            projectRepo.saveProject(updated)
        }
    }

    // --- File Manager Operations ---

    private fun activeBrowseRoot(proj: ProjectEntity): File =
        if (_fileState.value.inspectingConvertedOutput && !proj.convertedPath.isNullOrBlank()) {
            File(proj.convertedPath)
        } else {
            File(proj.workspacePath)
        }

    fun toggleBrowseConverted(inspectConverted: Boolean) {
        _fileState.update {
            it.copy(
                inspectingConvertedOutput = inspectConverted,
                currentSubPath = "",
                openFilePath = null,
                searchResults = emptyList()
            )
        }
        refreshFileList()
    }

    fun navigateToDirectory(subPath: String) {
        _fileState.update { it.copy(currentSubPath = subPath, searchQuery = "", searchResults = emptyList()) }
        refreshFileList()
    }

    fun navigateUpDirectory() {
        val cur = _fileState.value.currentSubPath
        if (cur.isBlank()) return
        val parent = cur.substringBeforeLast('/', "")
        navigateToDirectory(parent)
    }

    fun refreshFileList() {
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val root = activeBrowseRoot(proj)
            val nodes = fileManager.listDirectory(root, _fileState.value.currentSubPath)
            _fileState.update { it.copy(nodes = nodes) }
        }
    }

    fun searchFilesInWorkspace(query: String) {
        _fileState.update { it.copy(searchQuery = query) }
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val root = activeBrowseRoot(proj)
            val matches = if (query.isBlank()) emptyList() else fileManager.searchFiles(root, query)
            _fileState.update { it.copy(searchResults = matches) }
        }
    }

    fun openFile(relativePath: String) {
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val root = activeBrowseRoot(proj)
            runCatching {
                fileManager.readTextFile(root, relativePath)
            }.onSuccess { text ->
                _fileState.update {
                    it.copy(
                        openFilePath = relativePath,
                        openFileContent = text,
                        hasUnsavedEdits = false
                    )
                }
            }.onFailure { err ->
                _statusMessage.value = "Cannot open file: ${err.message}"
            }
        }
    }

    fun updateOpenFileContent(newText: String) {
        _fileState.update { it.copy(openFileContent = newText, hasUnsavedEdits = true) }
    }

    fun saveOpenFile() {
        val pid = _selectedProjectId.value ?: return
        val rel = _fileState.value.openFilePath ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val root = activeBrowseRoot(proj)
            runCatching {
                fileManager.writeTextFile(root, rel, _fileState.value.openFileContent)
            }.onSuccess {
                _fileState.update { it.copy(hasUnsavedEdits = false) }
                refreshActiveProjectWorkspace()
                _statusMessage.value = "Saved $rel"
            }.onFailure { err ->
                _statusMessage.value = "Save failed: ${err.message}"
            }
        }
    }

    fun closeOpenFile() {
        _fileState.update { it.copy(openFilePath = null, openFileContent = "", hasUnsavedEdits = false) }
    }

    fun createNewFileOrFolder(name: String, isFolder: Boolean) {
        val pid = _selectedProjectId.value ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val root = activeBrowseRoot(proj)
            val safeName = PathSanitizer.sanitizeFileName(name)
            val cur = _fileState.value.currentSubPath
            val rel = if (cur.isBlank()) safeName else "$cur/$safeName"
            runCatching {
                if (isFolder) fileManager.createFolder(root, rel)
                else fileManager.writeTextFile(root, rel, "")
            }.onSuccess {
                refreshActiveProjectWorkspace()
                _statusMessage.value = if (isFolder) "Created folder $safeName" else "Created file $safeName"
            }.onFailure { err ->
                _statusMessage.value = "Error: ${err.message}"
            }
        }
    }

    fun renameWorkspaceEntry(oldRel: String, newName: String) {
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val root = activeBrowseRoot(proj)
            val ok = fileManager.renameEntry(root, oldRel, newName)
            if (ok) {
                refreshActiveProjectWorkspace()
                _statusMessage.value = "Renamed to $newName"
            } else {
                _statusMessage.value = "Rename failed"
            }
        }
    }

    fun deleteWorkspaceEntry(relPath: String) {
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val root = activeBrowseRoot(proj)
            if (fileManager.deleteEntry(root, relPath)) {
                if (_fileState.value.openFilePath == relPath) closeOpenFile()
                refreshActiveProjectWorkspace()
                _statusMessage.value = "Deleted $relPath"
            }
        }
    }

    fun stageClipboard(relPath: String, move: Boolean) {
        _fileState.update { it.copy(clipboardPath = relPath, clipboardIsMove = move) }
        _statusMessage.value = if (move) "Ready to move $relPath" else "Copied $relPath to clipboard"
    }

    fun pasteClipboardHere() {
        val pid = _selectedProjectId.value ?: return
        val src = _fileState.value.clipboardPath ?: return
        val isMove = _fileState.value.clipboardIsMove
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val root = activeBrowseRoot(proj)
            val ok = fileManager.copyOrMoveEntry(root, src, _fileState.value.currentSubPath, isMove)
            if (ok) {
                _fileState.update { it.copy(clipboardPath = null) }
                refreshActiveProjectWorkspace()
                _statusMessage.value = if (isMove) "Moved entry" else "Pasted copy"
            } else {
                _statusMessage.value = "Paste failed (check target folder)"
            }
        }
    }

    // --- Conversion Engine ---

    fun convertSelectedProject(onComplete: (ConversionOutput) -> Unit = {}) {
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            if (!PathSanitizer.isValidPackageName(proj.packageName)) {
                _statusMessage.value = "Invalid package name '${proj.packageName}'. Use e.g. com.company.app"
                return@launch
            }
            val sourceDir = File(proj.workspacePath)
            val outputDir = fileManager.getProjectConvertedDir(proj.id)
            val config = proj.toConversionConfig()
            val output = withContext(Dispatchers.IO) {
                coordinator.convert(sourceDir, outputDir, config)
            }
            _lastConversionOutput.value = output
            if (output.success) {
                projectRepo.saveProject(
                    proj.copy(
                        convertedPath = outputDir.absolutePath,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                _statusMessage.value = "Converted via ${output.engineUsed.title} (${output.generatedFiles.size} files)"
            } else {
                _statusMessage.value = output.errorMessage ?: "Conversion failed"
            }
            onComplete(output)
        }
    }

    // --- Export Android Project ZIP ---

    fun prepareProjectExportZip(project: ProjectEntity, onReadyForSaveIntent: (String) -> Unit) {
        viewModelScope.launch {
            val dir = project.convertedPath?.let { File(it) }?.takeIf { it.exists() }
                ?: File(project.workspacePath)
            val tempZip = File(fileManager.exportsDir, "${PathSanitizer.sanitizeFileName(project.name)}_android_project.zip")
            withContext(Dispatchers.IO) {
                ZipArchiveManager.zipDirectory(dir, tempZip)
            }
            _pendingExportSourceDir.value = tempZip
            onReadyForSaveIntent(tempZip.name)
        }
    }

    fun writePendingExportToUri(destUri: Uri) {
        val zipFile = _pendingExportSourceDir.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(destUri)?.use { out ->
                    zipFile.inputStream().use { input -> input.copyTo(out) }
                }
            }.onSuccess {
                _statusMessage.value = "Exported Android Studio project ZIP"
            }.onFailure { err ->
                _statusMessage.value = "Export failed: ${err.message}"
            }
        }
    }

    // --- Real Remote Gradle Build Pipeline ---

    fun startBuild(cleanBuild: Boolean = false) {
        val pid = _selectedProjectId.value ?: return
        if (_buildState.value.isBuilding) return

        activeBuildJob = viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            val currentSettings = settings.value
            val startedAt = System.currentTimeMillis()
            val buildId = UUID.randomUUID().toString().take(12)

            val logBuffer = mutableListOf<BuildLogLine>()
            fun appendLog(stage: BuildStage, level: LogLevel, msg: String) {
                val line = BuildLogLine(stage = stage, level = level, message = msg)
                logBuffer += line
                _buildState.update {
                    it.copy(
                        currentStage = stage,
                        liveLogs = logBuffer.toList()
                    )
                }
            }

            _buildState.value = BuildDashboardUiState(
                isBuilding = true,
                activeBuildId = buildId,
                currentStage = BuildStage.IMPORT_ANALYSIS,
                progressPercent = 5
            )

            // 1. Validate package & run conversion if not converted yet
            if (!PathSanitizer.isValidPackageName(proj.packageName)) {
                val diag = BuildDiagnosis(
                    category = "Invalid Package Identifier",
                    explanation = "'${proj.packageName}' is not a valid Android applicationId.",
                    suggestedFix = "Set a valid reverse-domain package name like com.company.myapp in Convert Settings."
                )
                finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, "Invalid packageName")
                return@launch
            }

            appendLog(BuildStage.IMPORT_ANALYSIS, LogLevel.COMMAND, "[uab] Analyzing workspace for '${proj.name}'...")
            val sourceDir = File(proj.workspacePath)
            val analysisResult = withContext(Dispatchers.IO) { ProjectAnalyzer.analyze(sourceDir) }
            if (!analysisResult.isReadyToConvert) {
                val msg = analysisResult.diagnostics.firstOrNull()?.message ?: "Workspace has no buildable source files."
                val diag = BuildDiagnosis("Project Validation Error", msg, "Import valid source files in File Manager.")
                finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, msg)
                return@launch
            }

            appendLog(BuildStage.SOURCE_DETECTION, LogLevel.INFO, "[uab] Detected ${analysisResult.frameworkName} (${analysisResult.totalFiles} files)")
            _buildState.update { it.copy(progressPercent = 12) }

            // 2. Convert / refresh Android Gradle project
            val convertedDir = fileManager.getProjectConvertedDir(proj.id)
            var config = proj.toConversionConfig()
            if (currentSettings.customKeystoreBase64.isNotBlank() && config.buildType == BuildTypeOption.RELEASE) {
                config = config.copy(
                    signingConfig = SigningConfig(
                        useCustomKeystore = true,
                        keystoreAlias = currentSettings.customKeystoreAlias,
                        keystoreBase64 = currentSettings.customKeystoreBase64
                    )
                )
            }
            appendLog(BuildStage.GRADLE_CONFIGURATION, LogLevel.COMMAND, "[uab] Generating Gradle Android project via ${config.engine.title}...")
            val conversion = withContext(Dispatchers.IO) {
                coordinator.convert(sourceDir, convertedDir, config)
            }
            if (!conversion.success) {
                val diag = BuildDiagnosis("Conversion Engine Failure", conversion.errorMessage ?: "Conversion failed", "Review source files and conversion config.")
                finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, diag.explanation)
                return@launch
            }
            conversion.warnings.forEach { warn ->
                appendLog(BuildStage.GRADLE_CONFIGURATION, LogLevel.WARN, "[warn] $warn")
            }
            projectRepo.saveProject(proj.copy(convertedPath = convertedDir.absolutePath, updatedAtMs = System.currentTimeMillis()))

            // 3. Package converted project into ZIP
            val uploadZip = File(fileManager.exportsDir, "build_$buildId.zip")
            withContext(Dispatchers.IO) { ZipArchiveManager.zipDirectory(convertedDir, uploadZip) }
            appendLog(BuildStage.GRADLE_CONFIGURATION, LogLevel.INFO, "[uab] Packaged ${conversion.generatedFiles.size} project files (${uploadZip.length() / 1024} KB)")
            _buildState.update { it.copy(progressPercent = 20) }

            // 4. Verify Remote Build Server connectivity & submit real Gradle build
            val serverUrl = currentSettings.serverUrl
            val apiToken = currentSettings.apiToken
            appendLog(BuildStage.DEPENDENCY_RESOLUTION, LogLevel.COMMAND, "[uab] Connecting to Remote Gradle Build Server: $serverUrl")

            val health = remoteClient.checkHealth(serverUrl, apiToken)
            _serverHealth.value = health
            if (!health.reachable) {
                val errText = health.errorMessage ?: "Build server unreachable"
                appendLog(BuildStage.FAILED, LogLevel.ERROR, "[error] Failed to connect to build server: $errText")
                val diag = BuildLogParser.diagnoseFailure("failed to connect $errText")
                finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, errText)
                uploadZip.delete()
                return@launch
            }

            appendLog(BuildStage.DEPENDENCY_RESOLUTION, LogLevel.INFO, "[uab] Server ready (Gradle ${health.gradleVersion}, SDK ${health.androidSdkVersion})")

            val submission = runCatching {
                remoteClient.submitBuild(serverUrl, apiToken, uploadZip, config, cleanBuild)
            }.getOrElse { err ->
                appendLog(BuildStage.FAILED, LogLevel.ERROR, "[error] ${err.message}")
                val diag = BuildLogParser.diagnoseFailure(err.message.orEmpty())
                finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, err.message ?: "Submit failed")
                uploadZip.delete()
                return@launch
            }
            uploadZip.delete()

            val remoteId = submission.remoteBuildId
            _buildState.update { it.copy(activeRemoteBuildId = remoteId, progressPercent = 25) }
            appendLog(BuildStage.GRADLE_CONFIGURATION, LogLevel.INFO, "[uab] Build queued on server (ID: $remoteId)")

            var consumedLines = 0
            var finalStatus: RemoteBuildClient.RemoteBuildStatus? = null

            while (isActive) {
                val status = runCatching {
                    remoteClient.fetchBuildStatus(serverUrl, apiToken, remoteId, consumedLines)
                }.getOrElse { err ->
                    appendLog(BuildStage.FAILED, LogLevel.ERROR, "[error] Lost connection to build server: ${err.message}")
                    val diag = BuildLogParser.diagnoseFailure("failed to connect ${err.message}")
                    finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, err.message ?: "Polling failed")
                    return@launch
                }

                if (status.logs.isNotEmpty()) {
                    consumedLines += status.logs.size
                    status.logs.forEach { rawLine ->
                        val parsed = BuildLogParser.classifyLine(rawLine, _buildState.value.currentStage)
                        logBuffer += parsed
                        _buildState.update {
                            it.copy(
                                currentStage = parsed.stage,
                                liveLogs = logBuffer.toList()
                            )
                        }
                    }
                }

                _buildState.update {
                    it.copy(progressPercent = status.progressPercent.coerceIn(it.progressPercent, 98))
                }

                if (status.status in setOf("SUCCEEDED", "FAILED", "CANCELLED")) {
                    finalStatus = status
                    break
                }
                delay(900)
            }

            val endStatus = finalStatus ?: return@launch
            val duration = System.currentTimeMillis() - startedAt

            when (endStatus.status) {
                "CANCELLED" -> {
                    appendLog(BuildStage.CANCELLED, LogLevel.WARN, "[uab] Build cancelled by user.")
                    _buildState.update {
                        it.copy(isBuilding = false, currentStage = BuildStage.CANCELLED, lastDurationMs = duration)
                    }
                    buildRepo.saveBuild(
                        BuildRecordEntity(
                            id = buildId,
                            remoteBuildId = remoteId,
                            projectId = proj.id,
                            projectName = proj.name,
                            packageName = proj.packageName,
                            engineId = config.engine.id,
                            buildType = config.buildType.name,
                            outputFormat = config.outputFormat.name,
                            status = BuildStatus.CANCELLED.name,
                            currentStage = BuildStage.CANCELLED.label,
                            progressPercent = _buildState.value.progressPercent,
                            startedAtMs = startedAt,
                            finishedAtMs = System.currentTimeMillis(),
                            durationMs = duration,
                            errorSummary = "Cancelled by user",
                            errorSuggestion = null,
                            logDump = logBuffer.joinToString("\n") { it.message }
                        )
                    )
                }

                "FAILED" -> {
                    val dump = logBuffer.joinToString("\n") { it.message } + "\n" + (endStatus.errorMessage ?: "")
                    val diag = BuildLogParser.diagnoseFailure(dump)
                    finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, endStatus.errorMessage ?: "Compilation failed")
                }

                "SUCCEEDED" -> {
                    val ext = if (config.outputFormat == BuildOutputFormat.AAB) "aab" else "apk"
                    val safeName = PathSanitizer.sanitizeFileName("${proj.name}-${config.versionName}-${config.buildType.name.lowercase()}.$ext")
                    val destFile = File(fileManager.apksDir, "${buildId}_$safeName")
                    appendLog(BuildStage.APK_SIGNING, LogLevel.COMMAND, "[uab] Downloading signed $ext artifact...")
                    runCatching {
                        remoteClient.downloadArtifact(serverUrl, apiToken, remoteId, destFile)
                    }.onFailure { err ->
                        val diag = BuildLogParser.diagnoseFailure("download failed ${err.message}")
                        finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, err.message ?: "Download failed")
                        return@launch
                    }

                    val inspected = withContext(Dispatchers.IO) {
                        ApkInspector.inspectApk(getApplication(), destFile)
                    }
                    if (!inspected.isValidArchive || (ext == "apk" && !inspected.hasAndroidManifest)) {
                        destFile.delete()
                        val diag = BuildDiagnosis(
                            category = "Invalid APK Artifact",
                            explanation = "The downloaded binary is not a valid Android package archive.",
                            suggestedFix = "Inspect server packaging logs and ensure apksigner & zipalign completed."
                        )
                        finalizeFailedBuild(proj, buildId, startedAt, logBuffer, diag, diag.explanation)
                        return@launch
                    }

                    appendLog(BuildStage.COMPLETED, LogLevel.INFO, "[uab] Verified ${destFile.name} (${destFile.length() / 1024} KB, SHA-256: ${inspected.sha256.take(16)}...)")
                    _buildState.update {
                        it.copy(
                            isBuilding = false,
                            currentStage = BuildStage.COMPLETED,
                            progressPercent = 100,
                            lastDurationMs = duration
                        )
                    }

                    val now = System.currentTimeMillis()
                    buildRepo.saveBuild(
                        BuildRecordEntity(
                            id = buildId,
                            remoteBuildId = remoteId,
                            projectId = proj.id,
                            projectName = proj.name,
                            packageName = inspected.packageName ?: proj.packageName,
                            engineId = config.engine.id,
                            buildType = config.buildType.name,
                            outputFormat = config.outputFormat.name,
                            status = BuildStatus.SUCCEEDED.name,
                            currentStage = BuildStage.COMPLETED.label,
                            progressPercent = 100,
                            startedAtMs = startedAt,
                            finishedAtMs = now,
                            durationMs = duration,
                            errorSummary = null,
                            errorSuggestion = null,
                            logDump = logBuffer.joinToString("\n") { it.message }
                        )
                    )
                    buildRepo.saveApk(
                        ApkArtifactEntity(
                            id = UUID.randomUUID().toString().take(12),
                            buildId = buildId,
                            projectId = proj.id,
                            fileName = safeName,
                            filePath = destFile.absolutePath,
                            fileSizeBytes = destFile.length(),
                            packageName = inspected.packageName ?: proj.packageName,
                            appName = proj.name,
                            versionName = inspected.versionName ?: proj.versionName,
                            versionCode = inspected.versionCode,
                            minSdk = inspected.minSdk,
                            targetSdk = proj.targetSdk,
                            buildType = config.buildType.name,
                            outputFormat = config.outputFormat.name,
                            signingStatus = endStatus.signingStatus ?: "Signed (v2+v3)",
                            sha256Digest = inspected.sha256,
                            createdAtMs = now
                        )
                    )
                    _statusMessage.value = "Build succeeded! Signed $safeName ready."
                }
            }
        }
    }

    private suspend fun finalizeFailedBuild(
        proj: ProjectEntity,
        buildId: String,
        startedAt: Long,
        logBuffer: List<BuildLogLine>,
        diagnosis: BuildDiagnosis,
        errorText: String
    ) {
        val duration = System.currentTimeMillis() - startedAt
        _buildState.update {
            it.copy(
                isBuilding = false,
                currentStage = BuildStage.FAILED,
                lastDiagnosis = diagnosis,
                lastDurationMs = duration
            )
        }
        buildRepo.saveBuild(
            BuildRecordEntity(
                id = buildId,
                remoteBuildId = _buildState.value.activeRemoteBuildId,
                projectId = proj.id,
                projectName = proj.name,
                packageName = proj.packageName,
                engineId = proj.selectedEngine.lowercase(),
                buildType = proj.buildType,
                outputFormat = proj.outputFormat,
                status = BuildStatus.FAILED.name,
                currentStage = BuildStage.FAILED.label,
                progressPercent = _buildState.value.progressPercent,
                startedAtMs = startedAt,
                finishedAtMs = System.currentTimeMillis(),
                durationMs = duration,
                errorSummary = "${diagnosis.category}: $errorText",
                errorSuggestion = diagnosis.suggestedFix,
                logDump = logBuffer.joinToString("\n") { it.message }
            )
        )
        _statusMessage.value = "${diagnosis.category}: see Build Dashboard"
    }

    fun cancelActiveBuild() {
        val remoteId = _buildState.value.activeRemoteBuildId
        viewModelScope.launch {
            if (!remoteId.isNullOrBlank()) {
                remoteClient.cancelBuild(settings.value.serverUrl, settings.value.apiToken, remoteId)
            }
            activeBuildJob?.cancel()
            _buildState.update {
                it.copy(isBuilding = false, currentStage = BuildStage.CANCELLED)
            }
            _statusMessage.value = "Build cancellation requested"
        }
    }

    fun cleanSelectedProjectBuild() {
        val pid = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val proj = projectRepo.getProject(pid) ?: return@launch
            withContext(Dispatchers.IO) {
                fileManager.getProjectConvertedDir(proj.id).deleteRecursively()
            }
            projectRepo.saveProject(proj.copy(convertedPath = null, updatedAtMs = System.currentTimeMillis()))
            _buildState.value = BuildDashboardUiState()
            _statusMessage.value = "Cleaned generated Gradle output for '${proj.name}'"
        }
    }

    // --- APK Management ---

    fun prepareSaveApkToDownloads(artifact: ApkArtifactEntity, onReady: (String) -> Unit) {
        val file = File(artifact.filePath)
        if (!file.exists()) {
            _statusMessage.value = "APK file missing on disk"
            return
        }
        _pendingSaveApkFile.value = file
        onReady(artifact.fileName)
    }

    fun writePendingApkToUri(destUri: Uri) {
        val src = _pendingSaveApkFile.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(destUri)?.use { out ->
                    src.inputStream().use { input -> input.copyTo(out) }
                }
            }.onSuccess {
                _statusMessage.value = "Saved APK to chosen location"
            }.onFailure { err ->
                _statusMessage.value = "Save failed: ${err.message}"
            }
        }
    }

    fun shareApk(artifact: ApkArtifactEntity) {
        val file = File(artifact.filePath)
        if (!file.exists()) {
            _statusMessage.value = "APK file missing"
            return
        }
        val mime = if (artifact.outputFormat == "AAB") "application/octet-stream" else "application/vnd.android.package-archive"
        ApkInstaller.shareFile(getApplication(), file, mime, "Share ${artifact.fileName}")
    }

    fun installApk(artifact: ApkArtifactEntity) {
        val ctx = getApplication<Application>()
        val file = File(artifact.filePath)
        if (!file.exists()) {
            _statusMessage.value = "APK file not found on disk"
            return
        }
        if (!ApkInstaller.canInstallPackages(ctx)) {
            _statusMessage.value = "Allow 'Install unknown apps' for Universal APK Builder in System Settings"
            ApkInstaller.openInstallPermissionSettings(ctx)
            return
        }
        ApkInstaller.launchSystemApkInstaller(ctx, file)
    }

    fun deleteApkArtifact(artifact: ApkArtifactEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { File(artifact.filePath).delete() }
            buildRepo.deleteApk(artifact.id)
            _statusMessage.value = "Removed ${artifact.fileName}"
        }
    }

    // --- Settings ---

    fun refreshServerHealth() {
        viewModelScope.launch {
            val s = settings.value
            _serverHealth.value = remoteClient.checkHealth(s.serverUrl, s.apiToken)
        }
    }

    fun saveServerSettings(url: String, token: String) {
        viewModelScope.launch {
            settingsRepo.updateServerConnection(url, token)
            val health = remoteClient.checkHealth(url.trim().trimEnd('/'), token.trim())
            _serverHealth.value = health
            _statusMessage.value = if (health.reachable) {
                "Connected to Build Server (Gradle ${health.gradleVersion})"
            } else {
                "Saved settings — server unreachable: ${health.errorMessage}"
            }
        }
    }

    fun updateThemePreference(pref: ThemePreference) {
        viewModelScope.launch { settingsRepo.updateTheme(pref) }
    }

    fun updateSdkDefaults(minSdk: Int, targetSdk: Int) {
        viewModelScope.launch {
            settingsRepo.updateSdkDefaults(minSdk, targetSdk)
            _statusMessage.value = "Updated default SDK range ($minSdk..$targetSdk)"
        }
    }

    fun importSigningKeystore(uri: Uri, alias: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Cannot read keystore file")
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                settingsRepo.updateSigningKeystore(alias, b64)
            }.onSuccess {
                _statusMessage.value = "Imported signing keystore (alias: $alias)"
            }.onFailure { err ->
                _statusMessage.value = "Keystore import failed: ${err.message}"
            }
        }
    }

    fun clearSigningKeystore() {
        viewModelScope.launch {
            settingsRepo.updateSigningKeystore("upload", "")
            _statusMessage.value = "Cleared custom release keystore"
        }
    }
}
