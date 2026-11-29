package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.FormatUtils
import com.example.core.data.ApkArtifactEntity
import com.example.core.data.BuildRecordEntity
import com.example.core.data.ProjectEntity
import com.example.core.model.BuildServerHealth
import com.example.core.model.BuildStatus
import com.example.projectmanager.ProjectTemplate
import com.example.ui.BuildDashboardUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MetricTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkbenchCard
import com.example.ui.theme.CompilerEmerald
import com.example.ui.theme.CrimsonError

@Composable
fun HomeScreen(
    projects: List<ProjectEntity>,
    builds: List<BuildRecordEntity>,
    apks: List<ApkArtifactEntity>,
    buildState: BuildDashboardUiState,
    serverHealth: BuildServerHealth,
    onCreateFromTemplate: (String, ProjectTemplate) -> Unit,
    onImportZipOrFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onOpenProject: (ProjectEntity) -> Unit,
    onQuickConvert: () -> Unit,
    onOpenBuildDashboard: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_workbench),
                    contentDescription = "Universal APK Builder workbench graphic",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusBadge(
                            text = if (serverHealth.reachable) "GRADLE SERVER ONLINE" else "SERVER OFFLINE",
                            containerColor = if (serverHealth.reachable) {
                                CompilerEmerald.copy(alpha = 0.22f)
                            } else {
                                CrimsonError.copy(alpha = 0.24f)
                            },
                            contentColor = if (serverHealth.reachable) CompilerEmerald else Color(0xFFFFB4AB),
                            icon = if (serverHealth.reachable) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            modifier = Modifier.clickable { onOpenSettings() }
                        )
                        if (buildState.isBuilding) {
                            StatusBadge(
                                text = "BUILDING ${buildState.progressPercent}%",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = "Universal APK Builder",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Convert source code, web apps, APIs, & projects into real signed APKs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
        }

        // Primary Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("home_create_project_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("New Project", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onImportZipOrFiles,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("home_import_project_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Import ZIP/Files", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onImportFolder,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_import_folder_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onQuickConvert,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_quick_convert_button")
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Quick Convert", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Telemetry Metrics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "Projects",
                    value = "${projects.size}",
                    icon = Icons.Rounded.Terminal,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "APKs Built",
                    value = "${apks.size}",
                    icon = Icons.Rounded.Android,
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Build Status",
                    value = if (buildState.isBuilding) "${buildState.progressPercent}%" else buildState.currentStage.label.substringBefore(" "),
                    icon = Icons.Rounded.RocketLaunch,
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenBuildDashboard() }
                )
            }
        }

        // Recent Projects
        item {
            SectionHeader(
                title = "Recent Projects",
                subtitle = "Select a workspace to inspect, convert, or compile"
            )
        }

        if (projects.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.FolderOpen,
                    title = "No Projects Yet",
                    description = "Create a starter template or import source files, folders, or a ZIP archive.",
                    action = {
                        Button(onClick = { showCreateDialog = true }) {
                            Text("Create Starter Project")
                        }
                    }
                )
            }
        } else {
            items(projects.take(4), key = { it.id }) { proj ->
                WorkbenchCard(
                    modifier = Modifier
                        .clickable { onOpenProject(proj) }
                        .testTag("recent_project_${proj.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = proj.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${proj.frameworkName} • ${proj.packageName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(
                            text = "${proj.fileCount} files",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Recent Builds
        item {
            SectionHeader(
                title = "Recent Builds",
                subtitle = "Actual Gradle & apksigner execution history"
            )
        }

        if (builds.isEmpty()) {
            item {
                WorkbenchCard {
                    Text(
                        text = "No builds executed yet. Configure your Remote Build Server in Settings and start a build.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(builds.take(4), key = { it.id }) { build ->
                val succeeded = build.status == BuildStatus.SUCCEEDED.name
                WorkbenchCard(
                    modifier = Modifier.clickable { onOpenBuildDashboard() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(build.projectName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${build.buildType} ${build.outputFormat} • ${FormatUtils.formatDuration(build.durationMs)} • ${FormatUtils.formatTimestamp(build.startedAtMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(
                            text = build.status,
                            containerColor = if (succeeded) CompilerEmerald.copy(alpha = 0.2f) else CrimsonError.copy(alpha = 0.2f),
                            contentColor = if (succeeded) CompilerEmerald else CrimsonError,
                            icon = if (succeeded) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateTemplateProjectDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, tpl ->
                showCreateDialog = false
                onCreateFromTemplate(name, tpl)
            }
        )
    }
}

@Composable
fun CreateTemplateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, ProjectTemplate) -> Unit
) {
    var name by remember { mutableStateOf("MyConvertedApp") }
    var selectedTemplate by remember { mutableStateOf(ProjectTemplate.KOTLIN_COMPOSE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Application Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_project_name_input")
                )
                Text("Select Starter Stack:", style = MaterialTheme.typography.labelLarge)
                LazyColumn(modifier = Modifier.height(240.dp)) {
                    items(ProjectTemplate.entries) { tpl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTemplate = tpl }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedTemplate == tpl,
                                onClick = { selectedTemplate = tpl }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(tpl.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    tpl.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, selectedTemplate) },
                modifier = Modifier.testTag("confirm_create_project_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
