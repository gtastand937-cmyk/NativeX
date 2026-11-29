package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.FormatUtils
import com.example.core.data.ProjectEntity
import com.example.core.model.DiagnosticSeverity
import com.example.core.model.ProjectAnalysisResult
import com.example.projectmanager.ProjectTemplate
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkbenchCard
import com.example.ui.theme.AmberForge
import com.example.ui.theme.CompilerEmerald
import com.example.ui.theme.CrimsonError

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    selectedProjectId: String?,
    analysis: ProjectAnalysisResult?,
    onSelectProject: (String) -> Unit,
    onCreateFromTemplate: (String, ProjectTemplate) -> Unit,
    onImportFiles: () -> Unit,
    onRefreshAnalysis: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenConvert: () -> Unit,
    onExportProject: (ProjectEntity) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    val selected = projects.firstOrNull { it.id == selectedProjectId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Projects & Analyzer",
                subtitle = "${projects.size} workspace(s) stored securely",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onImportFiles,
                            modifier = Modifier.testTag("projects_import_button")
                        ) {
                            Text("Import")
                        }
                        Button(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.testTag("projects_new_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                }
            )
        }

        if (projects.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Folder,
                    title = "No Workspaces Found",
                    description = "Import a ZIP archive, source folder, or create a template project to inspect dependencies and structure."
                )
            }
        } else {
            items(projects, key = { it.id }) { proj ->
                val isSelected = proj.id == selectedProjectId
                WorkbenchCard(
                    borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    modifier = Modifier
                        .clickable { onSelectProject(proj.id) }
                        .testTag("project_card_${proj.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${proj.packageName} • v${proj.versionName} (${proj.versionCode})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusBadge(
                                    text = proj.frameworkName,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                                IconButton(onClick = { onDeleteProject(proj) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete project",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${proj.fileCount} files (${FormatUtils.formatBytes(proj.totalBytes)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "SDK ${proj.minSdk}..${proj.targetSdk}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenFiles,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Files")
                                }
                                OutlinedButton(
                                    onClick = { onExportProject(proj) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Export ZIP")
                                }
                                Button(
                                    onClick = onOpenConvert,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Convert")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selected != null && analysis != null) {
            item {
                SectionHeader(
                    title = "Static Analysis Report",
                    subtitle = analysis.summary,
                    trailing = {
                        IconButton(onClick = onRefreshAnalysis) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Re-analyze project")
                        }
                    }
                )
            }

            item {
                WorkbenchCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(
                                text = "Language: ${analysis.detectedLanguage.displayName}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                            StatusBadge(
                                text = if (analysis.isReadyToConvert) "READY" else "NEEDS FILES",
                                containerColor = if (analysis.isReadyToConvert) CompilerEmerald.copy(alpha = 0.2f) else CrimsonError.copy(alpha = 0.2f),
                                contentColor = if (analysis.isReadyToConvert) CompilerEmerald else CrimsonError
                            )
                        }
                        Text(
                            text = "Recommended Engine: ${analysis.recommendedEngine.title}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (analysis.entryPoints.isNotEmpty()) {
                            Text(
                                text = "Entry Points: ${analysis.entryPoints.joinToString(", ")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (analysis.missingComponents.isNotEmpty()) {
                            Text(
                                text = "Auto-Generated on Convert: ${analysis.missingComponents.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (analysis.dependencies.isNotEmpty()) {
                item {
                    WorkbenchCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Detected Dependencies (${analysis.dependencies.size})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            analysis.dependencies.forEach { dep ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${dep.name} (${dep.version})", style = MaterialTheme.typography.labelMedium)
                                        Text(
                                            text = "${dep.ecosystem} -> ${dep.androidEquivalent ?: "Unsupported"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadge(
                                        text = if (dep.isSupported) "OK" else "WARN",
                                        containerColor = if (dep.isSupported) CompilerEmerald.copy(alpha = 0.18f) else AmberForge.copy(alpha = 0.2f),
                                        contentColor = if (dep.isSupported) CompilerEmerald else AmberForge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (analysis.diagnostics.isNotEmpty()) {
                items(analysis.diagnostics) { diag ->
                    val color = when (diag.severity) {
                        DiagnosticSeverity.ERROR -> CrimsonError
                        DiagnosticSeverity.WARNING -> AmberForge
                        DiagnosticSeverity.INFO -> MaterialTheme.colorScheme.primary
                    }
                    WorkbenchCard(borderColor = color.copy(alpha = 0.6f)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = color)
                                Spacer(Modifier.width(6.dp))
                                Text(diag.title, style = MaterialTheme.typography.titleSmall, color = color)
                            }
                            Text(diag.message, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "Solution: ${diag.suggestion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = onOpenConvert,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Configure Conversion & Build")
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
