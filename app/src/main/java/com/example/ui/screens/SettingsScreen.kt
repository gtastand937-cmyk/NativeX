package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.data.AppSettings
import com.example.core.model.BuildServerHealth
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkbenchCard
import com.example.ui.theme.CompilerEmerald
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ThemePreference

@Composable
fun SettingsScreen(
    settings: AppSettings,
    serverHealth: BuildServerHealth,
    onSaveServer: (String, String) -> Unit,
    onTestServer: () -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onUpdateSdkDefaults: (Int, Int) -> Unit,
    onPickKeystore: (String) -> Unit,
    onClearKeystore: () -> Unit
) {
    var serverUrl by remember { mutableStateOf(settings.serverUrl) }
    var apiToken by remember { mutableStateOf(settings.apiToken) }
    var minSdkStr by remember { mutableStateOf(settings.defaultMinSdk.toString()) }
    var targetSdkStr by remember { mutableStateOf(settings.defaultTargetSdk.toString()) }
    var keyAlias by remember { mutableStateOf(settings.customKeystoreAlias) }

    LaunchedEffect(settings) {
        serverUrl = settings.serverUrl
        apiToken = settings.apiToken
        minSdkStr = settings.defaultMinSdk.toString()
        targetSdkStr = settings.defaultTargetSdk.toString()
        keyAlias = settings.customKeystoreAlias
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Settings & Build Server",
                subtitle = "Configure Remote Gradle Compilation, Signing, and Theme"
            )
        }

        // Remote Build Server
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
                        Text("Remote Gradle Build Server", style = MaterialTheme.typography.titleMedium)
                        StatusBadge(
                            text = if (serverHealth.reachable) "ONLINE" else "OFFLINE",
                            containerColor = if (serverHealth.reachable) CompilerEmerald.copy(alpha = 0.2f) else CrimsonError.copy(alpha = 0.2f),
                            contentColor = if (serverHealth.reachable) CompilerEmerald else CrimsonError,
                            icon = if (serverHealth.reachable) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff
                        )
                    }

                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Server Base URL") },
                        placeholder = { Text("http://10.0.2.2:8787 or https://build.yourdomain.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_server_url_input")
                    )

                    OutlinedTextField(
                        value = apiToken,
                        onValueChange = { apiToken = it },
                        label = { Text("Bearer API Token") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_api_token_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onSaveServer(serverUrl, apiToken) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_save_server_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Save & Connect")
                        }
                        OutlinedButton(
                            onClick = onTestServer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Test Health")
                        }
                    }

                    if (serverHealth.reachable) {
                        Text(
                            text = "Toolchains: Gradle ${serverHealth.gradleVersion} | SDK ${serverHealth.androidSdkVersion} | " +
                                "NDK=${serverHealth.ndkInstalled} | Flutter=${serverHealth.flutterInstalled} | Python=${serverHealth.pythonInstalled} | Node=${serverHealth.nodeInstalled}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CompilerEmerald
                        )
                    } else if (!serverHealth.errorMessage.isNullOrBlank()) {
                        Text(
                            text = serverHealth.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonError
                        )
                    }

                    Text(
                        text = "Tip: Run `cd build-server && docker compose up --build` (port 8787). Android Emulator reaches host via http://10.0.2.2:8787.",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Theme
        item {
            WorkbenchCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = settings.themePreference == pref,
                                onClick = { onSelectTheme(pref) },
                                label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                }
            }
        }

        // Default SDK Versions
        item {
            WorkbenchCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Default Android SDK Targets", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = minSdkStr,
                            onValueChange = { minSdkStr = it },
                            label = { Text("Min SDK") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = targetSdkStr,
                            onValueChange = { targetSdkStr = it },
                            label = { Text("Target SDK") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val min = minSdkStr.toIntOrNull() ?: 24
                            val target = targetSdkStr.toIntOrNull() ?: 35
                            onUpdateSdkDefaults(min, target)
                        }
                    ) {
                        Text("Save SDK Defaults")
                    }
                }
            }
        }

        // Release Keystore
        item {
            WorkbenchCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Release Signing Keystore", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (settings.customKeystoreBase64.isNotBlank()) {
                            "Custom keystore loaded (alias: ${settings.customKeystoreAlias})."
                        } else {
                            "Using server debug/ephemeral signing key unless a custom .jks/.keystore is imported."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = keyAlias,
                        onValueChange = { keyAlias = it },
                        label = { Text("Key Alias") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onPickKeystore(keyAlias) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Import .jks/.keystore")
                        }
                        if (settings.customKeystoreBase64.isNotBlank()) {
                            OutlinedButton(onClick = onClearKeystore) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }
        }
    }
}
