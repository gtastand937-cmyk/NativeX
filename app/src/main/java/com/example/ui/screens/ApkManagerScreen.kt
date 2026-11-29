package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.FormatUtils
import com.example.core.data.ApkArtifactEntity
import com.example.core.data.BuildRecordEntity
import com.example.core.data.ProjectEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkbenchCard
import com.example.ui.theme.CompilerEmerald
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ApkManagerScreen(
    apks: List<ApkArtifactEntity>,
    builds: List<BuildRecordEntity>,
    projects: List<ProjectEntity>,
    onSaveApk: (ApkArtifactEntity) -> Unit,
    onShareApk: (ApkArtifactEntity) -> Unit,
    onInstallApkConfirmed: (ApkArtifactEntity) -> Unit,
    onExportProject: (ProjectEntity) -> Unit,
    onRebuildProject: (ProjectEntity) -> Unit,
    onDeleteApk: (ApkArtifactEntity) -> Unit
) {
    var pendingInstallApk by remember { mutableStateOf<ApkArtifactEntity?>(null) }
    var viewingLogBuild by remember { mutableStateOf<BuildRecordEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "APK Manager",
                subtitle = "${apks.size} verified package(s) compiled"
            )
        }

        if (apks.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Android,
                    title = "No Generated APKs Yet",
                    description = "Compile a converted project in the Build Dashboard to produce a real signed APK or AAB."
                )
            }
        } else {
            items(apks, key = { it.id }) { apk ->
                val matchingProject = projects.firstOrNull { it.id == apk.projectId }
                val matchingBuild = builds.firstOrNull { it.id == apk.buildId }

                WorkbenchCard(
                    borderColor = CompilerEmerald.copy(alpha = 0.55f),
                    modifier = Modifier.testTag("apk_card_${apk.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(apk.fileName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = apk.packageName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onDeleteApk(apk) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete APK",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusBadge(
                                text = apk.signingStatus,
                                containerColor = CompilerEmerald.copy(alpha = 0.2f),
                                contentColor = CompilerEmerald,
                                icon = Icons.Rounded.VerifiedUser
                            )
                            StatusBadge(
                                text = FormatUtils.formatBytes(apk.fileSizeBytes),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                            StatusBadge(
                                text = "v${apk.versionName} (${apk.versionCode})",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                            StatusBadge(
                                text = "Min SDK ${apk.minSdk}",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "Built ${FormatUtils.formatTimestamp(apk.createdAtMs)} • SHA-256: ${apk.sha256Digest.take(20)}...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Primary Install / Save / Share
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (apk.outputFormat == "APK") {
                                Button(
                                    onClick = { pendingInstallApk = apk },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("apk_install_button_${apk.id}")
                                ) {
                                    Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Install APK")
                                }
                            }
                            FilledTonalButton(
                                onClick = { onSaveApk(apk) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save")
                            }
                            OutlinedButton(
                                onClick = { onShareApk(apk) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                        }

                        // Secondary Actions
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (matchingBuild != null) {
                                OutlinedButton(onClick = { viewingLogBuild = matchingBuild }) {
                                    Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("View Logs")
                                }
                            }
                            if (matchingProject != null) {
                                OutlinedButton(onClick = { onExportProject(matchingProject) }) {
                                    Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export Project")
                                }
                                OutlinedButton(onClick = { onRebuildProject(matchingProject) }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Rebuild")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingInstallApk?.let { apk ->
        AlertDialog(
            onDismissRequest = { pendingInstallApk = null },
            title = { Text("Confirm APK Installation") },
            text = {
                Text(
                    "Install ${apk.fileName} (${apk.packageName}, v${apk.versionName}) using Android's system package installer?\n\n" +
                        "Signature: ${apk.signingStatus}\nSHA-256: ${apk.sha256Digest.take(24)}..."
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = apk
                    pendingInstallApk = null
                    onInstallApkConfirmed(target)
                }) {
                    Text("Proceed to Installer")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingInstallApk = null }) { Text("Cancel") }
            }
        )
    }

    viewingLogBuild?.let { build ->
        AlertDialog(
            onDismissRequest = { viewingLogBuild = null },
            title = { Text("${build.projectName} Build Logs") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    item {
                        Text(
                            text = build.logDump.ifBlank { "No log lines recorded." },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingLogBuild = null }) { Text("Close") }
            }
        )
    }
}
