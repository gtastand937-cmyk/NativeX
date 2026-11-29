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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.PathSanitizer
import com.example.core.data.ProjectEntity
import com.example.core.model.BuildOutputFormat
import com.example.core.model.BuildTypeOption
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.core.model.ScreenOrientationOption
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkbenchCard
import com.example.ui.theme.CompilerEmerald

@Composable
fun ConvertScreen(
    project: ProjectEntity?,
    lastConversion: ConversionOutput?,
    onUpdateProject: ((ProjectEntity) -> ProjectEntity) -> Unit,
    onPickCustomIcon: () -> Unit,
    onConvertNow: () -> Unit,
    onConvertAndBuild: () -> Unit,
    onInspectGeneratedFiles: () -> Unit
) {
    if (project == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStatePanel(
                icon = Icons.Rounded.AutoFixHigh,
                title = "No Project Selected",
                description = "Create or import a project first to select a conversion engine and Android configuration."
            )
        }
        return
    }

    val selectedEngine = runCatching { ConversionEngineType.valueOf(project.selectedEngine) }
        .getOrDefault(ConversionEngineType.KOTLIN)
    val selectedOrientation = runCatching { ScreenOrientationOption.valueOf(project.orientation) }
        .getOrDefault(ScreenOrientationOption.UNSPECIFIED)
    val selectedBuildType = runCatching { BuildTypeOption.valueOf(project.buildType) }
        .getOrDefault(BuildTypeOption.DEBUG)
    val selectedFormat = runCatching { BuildOutputFormat.valueOf(project.outputFormat) }
        .getOrDefault(BuildOutputFormat.APK)
    val isPkgValid = PathSanitizer.isValidPackageName(project.packageName)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Conversion Engine & Android Manifest",
                subtitle = "Configure ${project.name} before Gradle compilation"
            )
        }

        // Engine Picker
        item {
            WorkbenchCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Conversion Engine", style = MaterialTheme.typography.titleMedium)
                    ConversionEngineType.entries.forEach { engine ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateProject { it.copy(selectedEngine = engine.name) } }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedEngine == engine,
                                onClick = { onUpdateProject { it.copy(selectedEngine = engine.name) } }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(engine.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${engine.subtitle} (${engine.supportedInputs})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // App Metadata & SDK
        item {
            WorkbenchCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Application Identity & SDK", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = project.name,
                        onValueChange = { v -> onUpdateProject { it.copy(name = v) } },
                        label = { Text("Application Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = project.packageName,
                        onValueChange = { v -> onUpdateProject { it.copy(packageName = v.trim()) } },
                        label = { Text("Package Name (applicationId)") },
                        isError = !isPkgValid,
                        supportingText = if (!isPkgValid) {
                            { Text("Must be lowercase reverse-domain, e.g. com.company.app") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("convert_package_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = project.versionName,
                            onValueChange = { v -> onUpdateProject { it.copy(versionName = v) } },
                            label = { Text("Version Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = project.versionCode.toString(),
                            onValueChange = { v ->
                                val code = v.toIntOrNull() ?: 1
                                onUpdateProject { it.copy(versionCode = code.coerceAtLeast(1)) }
                            },
                            label = { Text("Version Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = project.minSdk.toString(),
                            onValueChange = { v ->
                                v.toIntOrNull()?.let { sdk ->
                                    onUpdateProject { it.copy(minSdk = sdk.coerceIn(21, 36)) }
                                }
                            },
                            label = { Text("Min SDK") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = project.targetSdk.toString(),
                            onValueChange = { v ->
                                v.toIntOrNull()?.let { sdk ->
                                    onUpdateProject { it.copy(targetSdk = sdk.coerceIn(24, 36)) }
                                }
                            },
                            label = { Text("Target SDK") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedButton(
                        onClick = onPickCustomIcon,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (project.customIconUri.isNullOrBlank()) "Pick Custom Launcher Icon (Photo Picker)"
                            else "Custom Icon Selected (Tap to Change)"
                        )
                    }
                }
            }
        }

        // Permissions, Orientation & Build Output
        item {
            WorkbenchCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Permissions & Build Target", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("INTERNET Permission", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = project.internetPermission,
                            onCheckedChange = { c -> onUpdateProject { it.copy(internetPermission = c) } }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CAMERA Permission", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = project.cameraPermission,
                            onCheckedChange = { c -> onUpdateProject { it.copy(cameraPermission = c) } }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("LOCATION Permission", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = project.locationPermission,
                            onCheckedChange = { c -> onUpdateProject { it.copy(locationPermission = c) } }
                        )
                    }

                    Text("Screen Orientation", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScreenOrientationOption.entries.forEach { opt ->
                            FilterChip(
                                selected = selectedOrientation == opt,
                                onClick = { onUpdateProject { it.copy(orientation = opt.name) } },
                                label = { Text(opt.label) }
                            )
                        }
                    }

                    Text("Build Type & Package Format", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BuildTypeOption.entries.forEach { bt ->
                            FilterChip(
                                selected = selectedBuildType == bt,
                                onClick = { onUpdateProject { it.copy(buildType = bt.name) } },
                                label = { Text(bt.label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BuildOutputFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { onUpdateProject { it.copy(outputFormat = fmt.name) } },
                                label = { Text(fmt.label) }
                            )
                        }
                    }

                    if (selectedEngine in setOf(ConversionEngineType.API, ConversionEngineType.NODE_JS, ConversionEngineType.PHP)) {
                        OutlinedTextField(
                            value = project.apiBaseUrl,
                            onValueChange = { v -> onUpdateProject { it.copy(apiBaseUrl = v) } },
                            label = { Text("Backend / API Base URL") },
                            placeholder = { Text("https://api.example.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onConvertNow,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("convert_generate_button")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Generate Project")
                }
                Button(
                    onClick = onConvertAndBuild,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("convert_and_build_button")
                ) {
                    Icon(Icons.Rounded.Build, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Convert & Build")
                }
            }
        }

        if (lastConversion != null && lastConversion.success) {
            item {
                WorkbenchCard(borderColor = CompilerEmerald.copy(alpha = 0.6f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = CompilerEmerald)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Generated ${lastConversion.generatedFiles.size} Android Project Files",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        if (lastConversion.warnings.isNotEmpty()) {
                            lastConversion.warnings.forEach { w ->
                                Text("• $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                        }
                        OutlinedButton(onClick = onInspectGeneratedFiles) {
                            Text("Inspect Generated Gradle Files")
                        }
                    }
                }
            }
        }
    }
}
