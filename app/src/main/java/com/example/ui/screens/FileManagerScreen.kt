package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.FormatUtils
import com.example.core.data.ProjectEntity
import com.example.core.model.WorkspaceFileNode
import com.example.ui.FileManagerUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.WorkbenchCard
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun FileManagerScreen(
    project: ProjectEntity?,
    fileState: FileManagerUiState,
    onToggleSourceOrConverted: (Boolean) -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onNavigateDir: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onEditContent: (String) -> Unit,
    onSaveFile: () -> Unit,
    onCloseFile: () -> Unit,
    onCreateEntry: (String, Boolean) -> Unit,
    onRenameEntry: (String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onStageClipboard: (String, Boolean) -> Unit,
    onPasteHere: () -> Unit
) {
    if (project == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStatePanel(
                icon = Icons.Rounded.FolderOpen,
                title = "No Active Project Selected",
                description = "Select or import a project first to browse and edit its files.",
                action = {
                    Button(onClick = onImportFiles) { Text("Import Project Files / ZIP") }
                }
            )
        }
        return
    }

    // Source code editor mode
    if (fileState.openFilePath != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onCloseFile) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close file")
                    }
                    Column {
                        Text(
                            text = fileState.openFilePath.substringAfterLast('/'),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = fileState.openFilePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = onSaveFile,
                    enabled = fileState.hasUnsavedEdits,
                    modifier = Modifier.testTag("file_editor_save_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (fileState.hasUnsavedEdits) "Save" else "Saved")
                }
            }

            OutlinedTextField(
                value = fileState.openFileContent,
                onValueChange = onEditContent,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("file_editor_textfield"),
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            )
        }
        return
    }

    var showCreateDialog by remember { mutableStateOf<Boolean?>(null) } // true=folder, false=file
    var renameTarget by remember { mutableStateOf<WorkspaceFileNode?>(null) }

    val activeNodes = if (fileState.searchQuery.isNotBlank()) fileState.searchResults else fileState.nodes

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "File Manager",
                subtitle = "${project.name} (${project.fileCount} files)"
            )
        }

        // Toggle Source vs Generated Android Project
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !fileState.inspectingConvertedOutput,
                    onClick = { onToggleSourceOrConverted(false) },
                    label = { Text("Imported Source") }
                )
                FilterChip(
                    selected = fileState.inspectingConvertedOutput,
                    onClick = { onToggleSourceOrConverted(true) },
                    enabled = !project.convertedPath.isNullOrBlank(),
                    label = { Text("Generated Android Project") }
                )
            }
        }

        // Toolbar Actions
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = onImportFiles, modifier = Modifier.testTag("fm_import_files")) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import Files/ZIP")
                }
                OutlinedButton(onClick = onImportFolder, modifier = Modifier.testTag("fm_import_folder")) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import Folder")
                }
                OutlinedButton(onClick = { showCreateDialog = false }) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New File")
                }
                OutlinedButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Folder")
                }
                if (fileState.clipboardPath != null) {
                    Button(onClick = onPasteHere) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (fileState.clipboardIsMove) "Move Here" else "Paste Here")
                    }
                }
            }
        }

        // Search & Breadcrumb
        item {
            OutlinedTextField(
                value = fileState.searchQuery,
                onValueChange = onSearchQuery,
                label = { Text("Search files in workspace") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fm_search_input")
            )
        }

        if (fileState.currentSubPath.isNotBlank() && fileState.searchQuery.isBlank()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateUp() }
                        .padding(vertical = 4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up directory")
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "/${fileState.currentSubPath}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (activeNodes.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Code,
                    title = if (fileState.searchQuery.isNotBlank()) "No Matching Files" else "Empty Directory",
                    description = "Import files, extract a ZIP, or create a new source file here."
                )
            }
        } else {
            items(activeNodes, key = { it.relativePath }) { node ->
                var menuExpanded by remember { mutableStateOf(false) }
                WorkbenchCard(
                    modifier = Modifier.clickable {
                        if (node.isDirectory) onNavigateDir(node.relativePath)
                        else onOpenFile(node.relativePath)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (node.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Code,
                            contentDescription = null,
                            tint = if (node.isDirectory) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = node.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (node.isDirectory) "Folder • ${node.relativePath}" else "${FormatUtils.formatBytes(node.sizeBytes)} • ${node.relativePath}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "File actions")
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            if (!node.isDirectory) {
                                DropdownMenuItem(
                                    text = { Text("Open & Edit") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenFile(node.relativePath)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                onClick = {
                                    menuExpanded = false
                                    renameTarget = node
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Copy") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                onClick = {
                                    menuExpanded = false
                                    onStageClipboard(node.relativePath, false)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Move") },
                                leadingIcon = { Icon(Icons.Rounded.DriveFileMove, null) },
                                onClick = {
                                    menuExpanded = false
                                    onStageClipboard(node.relativePath, true)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteEntry(node.relativePath)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    showCreateDialog?.let { isFolder ->
        var entryName by remember { mutableStateOf(if (isFolder) "utils" else "Helper.kt") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = null },
            title = { Text(if (isFolder) "Create Folder" else "Create File") },
            text = {
                OutlinedTextField(
                    value = entryName,
                    onValueChange = { entryName = it },
                    label = { Text("Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateEntry(entryName, isFolder)
                    showCreateDialog = null
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = null }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename ${target.name}") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameEntry(target.relativePath, newName)
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}
