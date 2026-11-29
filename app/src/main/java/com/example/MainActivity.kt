package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.AppRoute
import com.example.ui.MainViewModel
import com.example.ui.screens.ApkManagerScreen
import com.example.ui.screens.BuildScreen
import com.example.ui.screens.ConvertScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.UniversalApkBuilderTheme

private data class NavDestinationItem(
    val route: AppRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            UniversalApkBuilderTheme(themePreference = settings.themePreference) {
                UniversalApkBuilderApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalApkBuilderApp(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val analysis by viewModel.analysis.collectAsStateWithLifecycle()
    val lastConversion by viewModel.lastConversionOutput.collectAsStateWithLifecycle()
    val fileState by viewModel.fileState.collectAsStateWithLifecycle()
    val buildState by viewModel.buildState.collectAsStateWithLifecycle()
    val builds by viewModel.builds.collectAsStateWithLifecycle()
    val apks by viewModel.apks.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val serverHealth by viewModel.serverHealth.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val selectedProject = projects.firstOrNull { it.id == selectedProjectId }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    var importCreateNew by remember { mutableStateOf(true) }
    var pendingKeystoreAlias by remember { mutableStateOf("upload") }

    val importFilesLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importFilesAsNewOrCurrentProject(uris, createNew = importCreateNew) {
                if (importCreateNew) {
                    navController.navigate(AppRoute.Projects) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    val importFolderLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            viewModel.importFolderAsProject(it, createNew = importCreateNew) {
                if (importCreateNew) {
                    navController.navigate(AppRoute.Projects) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    val exportZipLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let { viewModel.writePendingExportToUri(it) }
    }

    val saveApkLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        uri?.let { viewModel.writePendingApkToUri(it) }
    }

    val pickIconLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { picked ->
            viewModel.updateProjectConfig { it.copy(customIconUri = picked.toString()) }
            viewModel.postMessage("Custom launcher icon selected")
        }
    }

    val pickKeystoreLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importSigningKeystore(it, pendingKeystoreAlias) }
    }

    val allDestinations = remember {
        listOf(
            NavDestinationItem(AppRoute.Home, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
            NavDestinationItem(AppRoute.Projects, "Projects", Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_projects"),
            NavDestinationItem(AppRoute.FileManager, "Files", Icons.Rounded.FolderOpen, Icons.Outlined.FolderOpen, "nav_files"),
            NavDestinationItem(AppRoute.Convert, "Convert", Icons.Rounded.AutoFixHigh, Icons.Outlined.AutoFixHigh, "nav_convert"),
            NavDestinationItem(AppRoute.Build, "Build", Icons.Rounded.Build, Icons.Outlined.Build, "nav_build"),
            NavDestinationItem(AppRoute.ApkManager, "APKs", Icons.Rounded.Android, Icons.Outlined.Android, "nav_apks"),
            NavDestinationItem(AppRoute.Settings, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val bottomDestinations = remember {
        listOf(
            allDestinations[0], // Home
            allDestinations[1], // Projects
            allDestinations[2], // Files
            allDestinations[4], // Build
            allDestinations[5]  // APKs
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    fun navigateTopLevel(route: AppRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = selectedProject?.name?.let { "UAB • $it" } ?: "Universal APK Builder",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    actions = {
                        IconButton(
                            onClick = { navigateTopLevel(AppRoute.Convert) },
                            modifier = Modifier.testTag("topbar_convert_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "Conversion Settings",
                                tint = if (currentDestination?.hasRoute(AppRoute.Convert::class) == true) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        IconButton(
                            onClick = { navigateTopLevel(AppRoute.Settings) },
                            modifier = Modifier.testTag("topbar_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = if (currentDestination?.hasRoute(AppRoute.Settings::class) == true) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        bottomDestinations.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail {
                        allDestinations.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Home,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 880.dp)
                    ) {
                        composable<AppRoute.Home> {
                            HomeScreen(
                                projects = projects,
                                builds = builds,
                                apks = apks,
                                buildState = buildState,
                                serverHealth = serverHealth,
                                onCreateFromTemplate = { name, tpl ->
                                    viewModel.createProjectFromTemplate(name, tpl) {
                                        navigateTopLevel(AppRoute.Projects)
                                    }
                                },
                                onImportZipOrFiles = {
                                    importCreateNew = true
                                    importFilesLauncher.launch(arrayOf("*/*"))
                                },
                                onImportFolder = {
                                    importCreateNew = true
                                    importFolderLauncher.launch(null)
                                },
                                onOpenProject = { proj ->
                                    viewModel.selectProject(proj.id)
                                    navigateTopLevel(AppRoute.Projects)
                                },
                                onQuickConvert = {
                                    navigateTopLevel(AppRoute.Convert)
                                },
                                onOpenBuildDashboard = {
                                    navigateTopLevel(AppRoute.Build)
                                },
                                onOpenSettings = {
                                    navigateTopLevel(AppRoute.Settings)
                                }
                            )
                        }

                        composable<AppRoute.Projects> {
                            ProjectsScreen(
                                projects = projects,
                                selectedProjectId = selectedProjectId,
                                analysis = analysis,
                                onSelectProject = viewModel::selectProject,
                                onCreateFromTemplate = { name, tpl ->
                                    viewModel.createProjectFromTemplate(name, tpl)
                                },
                                onImportFiles = {
                                    importCreateNew = true
                                    importFilesLauncher.launch(arrayOf("*/*"))
                                },
                                onRefreshAnalysis = viewModel::refreshActiveProjectWorkspace,
                                onOpenFiles = { navigateTopLevel(AppRoute.FileManager) },
                                onOpenConvert = { navigateTopLevel(AppRoute.Convert) },
                                onExportProject = { proj ->
                                    viewModel.prepareProjectExportZip(proj) { filename ->
                                        exportZipLauncher.launch(filename)
                                    }
                                },
                                onDeleteProject = viewModel::deleteProject
                            )
                        }

                        composable<AppRoute.FileManager> {
                            FileManagerScreen(
                                project = selectedProject,
                                fileState = fileState,
                                onToggleSourceOrConverted = viewModel::toggleBrowseConverted,
                                onImportFiles = {
                                    importCreateNew = selectedProject == null
                                    importFilesLauncher.launch(arrayOf("*/*"))
                                },
                                onImportFolder = {
                                    importCreateNew = selectedProject == null
                                    importFolderLauncher.launch(null)
                                },
                                onNavigateDir = viewModel::navigateToDirectory,
                                onNavigateUp = viewModel::navigateUpDirectory,
                                onSearchQuery = viewModel::searchFilesInWorkspace,
                                onOpenFile = viewModel::openFile,
                                onEditContent = viewModel::updateOpenFileContent,
                                onSaveFile = viewModel::saveOpenFile,
                                onCloseFile = viewModel::closeOpenFile,
                                onCreateEntry = viewModel::createNewFileOrFolder,
                                onRenameEntry = viewModel::renameWorkspaceEntry,
                                onDeleteEntry = viewModel::deleteWorkspaceEntry,
                                onStageClipboard = viewModel::stageClipboard,
                                onPasteHere = viewModel::pasteClipboardHere
                            )
                        }

                        composable<AppRoute.Convert> {
                            ConvertScreen(
                                project = selectedProject,
                                lastConversion = lastConversion,
                                onUpdateProject = viewModel::updateProjectConfig,
                                onPickCustomIcon = {
                                    pickIconLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onConvertNow = { viewModel.convertSelectedProject() },
                                onConvertAndBuild = {
                                    viewModel.convertSelectedProject { out ->
                                        if (out.success) {
                                            navigateTopLevel(AppRoute.Build)
                                            viewModel.startBuild(cleanBuild = false)
                                        }
                                    }
                                },
                                onInspectGeneratedFiles = {
                                    viewModel.toggleBrowseConverted(true)
                                    navigateTopLevel(AppRoute.FileManager)
                                }
                            )
                        }

                        composable<AppRoute.Build> {
                            BuildScreen(
                                project = selectedProject,
                                buildState = buildState,
                                builds = builds,
                                serverHealth = serverHealth,
                                onBuildApk = { viewModel.startBuild(cleanBuild = false) },
                                onRebuildClean = { viewModel.startBuild(cleanBuild = true) },
                                onCleanProject = viewModel::cleanSelectedProjectBuild,
                                onCancelBuild = viewModel::cancelActiveBuild,
                                onExportProject = { proj ->
                                    viewModel.prepareProjectExportZip(proj) { filename ->
                                        exportZipLauncher.launch(filename)
                                    }
                                },
                                onOpenApks = { navigateTopLevel(AppRoute.ApkManager) },
                                onOpenSettings = { navigateTopLevel(AppRoute.Settings) }
                            )
                        }

                        composable<AppRoute.ApkManager> {
                            ApkManagerScreen(
                                apks = apks,
                                builds = builds,
                                projects = projects,
                                onSaveApk = { apk ->
                                    viewModel.prepareSaveApkToDownloads(apk) { filename ->
                                        saveApkLauncher.launch(filename)
                                    }
                                },
                                onShareApk = viewModel::shareApk,
                                onInstallApkConfirmed = viewModel::installApk,
                                onExportProject = { proj ->
                                    viewModel.prepareProjectExportZip(proj) { filename ->
                                        exportZipLauncher.launch(filename)
                                    }
                                },
                                onRebuildProject = { proj ->
                                    viewModel.selectProject(proj.id)
                                    navigateTopLevel(AppRoute.Build)
                                    viewModel.startBuild(cleanBuild = false)
                                },
                                onDeleteApk = viewModel::deleteApkArtifact
                            )
                        }

                        composable<AppRoute.Settings> {
                            SettingsScreen(
                                settings = settings,
                                serverHealth = serverHealth,
                                onSaveServer = viewModel::saveServerSettings,
                                onTestServer = viewModel::refreshServerHealth,
                                onSelectTheme = viewModel::updateThemePreference,
                                onUpdateSdkDefaults = viewModel::updateSdkDefaults,
                                onPickKeystore = { alias ->
                                    pendingKeystoreAlias = alias
                                    pickKeystoreLauncher.launch(arrayOf("*/*"))
                                },
                                onClearKeystore = viewModel::clearSigningKeystore
                            )
                        }
                    }
                }
            }
        }
    }
}
