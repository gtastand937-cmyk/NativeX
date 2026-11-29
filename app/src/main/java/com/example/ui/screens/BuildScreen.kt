package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.FormatUtils
import com.example.core.data.BuildRecordEntity
import com.example.core.data.ProjectEntity
import com.example.core.model.BuildServerHealth
import com.example.core.model.BuildStage
import com.example.core.model.BuildStatus
import com.example.core.model.LogLevel
import com.example.ui.BuildDashboardUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkbenchCard
import com.example.ui.theme.AmberForge
import com.example.ui.theme.CompilerEmerald
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun BuildScreen(
    project: ProjectEntity?,
    buildState: BuildDashboardUiState,
    builds: List<BuildRecordEntity>,
    serverHealth: BuildServerHealth,
    onBuildApk: () -> Unit,
    onRebuildClean: () -> Unit,
    onCleanProject: () -> Unit,
    onCancelBuild: () -> Unit,
    onExportProject: (ProjectEntity) -> Unit,
    onOpenApks: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val logListState = rememberLazyListState()
    var inspectingLogBuild by remember { mutableStateOf<BuildRecordEntity?>(null) }

    LaunchedEffect(buildState.liveLogs.size) {
        if (buildState.liveLogs.isNotEmpty()) {
            logListState.animateScrollToItem(buildState.liveLogs.lastIndex)
        }
    }

    val pipelineStages = remember {
        listOf(
            BuildStage.IMPORT_ANALYSIS,
            BuildStage.SOURCE_DETECTION,
            BuildStage.DEPENDENCY_RESOLUTION,
            BuildStage.GRADLE_CONFIGURATION,
            BuildStage.JAVA_COMPILATION,
            BuildStage.KOTLIN_COMPILATION,
            BuildStage.NATIVE_COMPILATION,
            BuildStage.RESOURCE_PROCESSING,
            BuildStage.APK_PACKAGING,
            BuildStage.APK_SIGNING,
            BuildStage.COMPLETED
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Build Dashboard",
                subtitle = project?.let { "${it.name} (${it.packageName})" } ?: "No project selected",
                trailing = {
                    StatusBadge(
                        text = if (serverHealth.reachable) "SERVER READY" else "OFFLINE",
                        containerColor = if (serverHealth.reachable) CompilerEmerald.copy(alpha = 0.2f) else CrimsonError.copy(alpha = 0.2f),
                        contentColor = if (serverHealth.reachable) CompilerEmerald else CrimsonError
                    )
                }
            )
        }

        if (!serverHealth.reachable) {
            item {
                WorkbenchCard(borderColor = AmberForge.copy(alpha = 0.65f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Remote Gradle Build Server Not Connected",
                            style = MaterialTheme.typography.titleSmall,
                            color = AmberForge
                        )
                        Text(
                            text = serverHealth.errorMessage ?: "Start the included build-server (Docker or Node.js) and configure its URL in Settings to run real Gradle & APK signing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenSettings) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Configure Server")
                            }
                            if (project != null) {
                                FilledTonalButton(onClick = { onExportProject(project) }) {
                                    Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export Project ZIP")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (project == null) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Build,
                    title = "Select a Project to Compile",
                    description = "Choose or import a project in the Projects tab to run Gradle compilation."
                )
            }
        } else {
            // Controls
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (buildState.isBuilding) {
                            Button(
                                onClick = onCancelBuild,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("build_cancel_button")
                            ) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel Build")
                            }
                        } else {
                            Button(
                                onClick = onBuildApk,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("build_start_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Build ${project.outputFormat}")
                            }
                        }
                        FilledTonalButton(
                            onClick = onRebuildClean,
                            enabled = !buildState.isBuilding,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("build_rebuild_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Rebuild")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCleanProject,
                            enabled = !buildState.isBuilding
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clean Project")
                        }
                        OutlinedButton(onClick = { onExportProject(project) }) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Android Studio ZIP")
                        }
                        if (buildState.currentStage == BuildStage.COMPLETED) {
                            Button(onClick = onOpenApks) {
                                Text("Open APK Manager")
                            }
                        }
                    }
                }
            }

            // Pipeline Stage Progress
            item {
                WorkbenchCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Stage: ${buildState.currentStage.label}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${buildState.progressPercent}% • ${FormatUtils.formatDuration(buildState.lastDurationMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { buildState.progressPercent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pipelineStages.forEach { st ->
                                val active = buildState.currentStage == st
                                val passed = buildState.currentStage.stepIndex > st.stepIndex
                                StatusBadge(
                                    text = "${st.stepIndex}. ${st.label}",
                                    containerColor = when {
                                        active -> MaterialTheme.colorScheme.primaryContainer
                                        passed -> CompilerEmerald.copy(alpha = 0.2f)
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = when {
                                        active -> MaterialTheme.colorScheme.primary
                                        passed -> CompilerEmerald
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Failure Diagnosis
            buildState.lastDiagnosis?.let { diag ->
                item {
                    WorkbenchCard(borderColor = CrimsonError) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CrimsonError)
                                Spacer(Modifier.width(8.dp))
                                Text(diag.category, style = MaterialTheme.typography.titleSmall, color = CrimsonError)
                            }
                            Text(diag.explanation, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "Suggested Fix: ${diag.suggestedFix}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Terminal Output
            item {
                Text("Compiler & Gradle Output", style = MaterialTheme.typography.titleMedium)
            }
            item {
                WorkbenchCard {
                    LazyColumn(
                        state = logListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 340.dp)
                            .background(Color(0xFF070A0E))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (buildState.liveLogs.isEmpty()) {
                            item {
                                Text(
                                    text = "$ gradle assembleDebug  # waiting for build start...",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        } else {
                            items(buildState.liveLogs) { log ->
                                val color = when (log.level) {
                                    LogLevel.ERROR -> Color(0xFFF87171)
                                    LogLevel.WARN -> Color(0xFFFBBF24)
                                    LogLevel.COMMAND -> Color(0xFF38BDF8)
                                    LogLevel.INFO -> Color(0xFFE2E8F0)
                                }
                                Text(
                                    text = log.message,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }

        // Build History
        item {
            SectionHeader(title = "Build History", subtitle = "Tap a record to inspect full logs")
        }
        items(builds, key = { it.id }) { record ->
            val ok = record.status == BuildStatus.SUCCEEDED.name
            WorkbenchCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${record.projectName} (${record.buildType} ${record.outputFormat})", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${FormatUtils.formatTimestamp(record.startedAtMs)} • ${FormatUtils.formatDuration(record.durationMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        record.errorSummary?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonError, maxLines = 2)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusBadge(
                            text = record.status,
                            containerColor = if (ok) CompilerEmerald.copy(alpha = 0.2f) else CrimsonError.copy(alpha = 0.2f),
                            contentColor = if (ok) CompilerEmerald else CrimsonError,
                            icon = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline
                        )
                        TextButton(onClick = { inspectingLogBuild = record }) {
                            Text("Logs")
                        }
                    }
                }
            }
        }
    }

    inspectingLogBuild?.let { rec ->
        AlertDialog(
            onDismissRequest = { inspectingLogBuild = null },
            title = { Text("${rec.projectName} Logs") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    item {
                        Text(
                            text = rec.logDump.ifBlank { "No logs recorded." },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingLogBuild = null }) { Text("Close") }
            }
        )
    }
}
