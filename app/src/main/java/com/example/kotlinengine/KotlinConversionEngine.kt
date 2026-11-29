package com.example.kotlinengine

import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.gradleengine.AndroidProjectGenerator
import java.io.File

class KotlinConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.KOTLIN

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        val ktFiles = sourceDir.walkTopDown().filter { it.isFile && it.extension.lowercase() == "kt" }.toList()
        if (ktFiles.isEmpty()) {
            warnings += "No .kt files detected; generating a Jetpack Compose starter MainActivity.kt."
        }
        return warnings
    }

    override fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        val warnings = validate(sourceDir, config).toMutableList()
        outputDir.deleteRecursively()

        val ktFiles = sourceDir.walkTopDown().filter { it.isFile && it.extension.lowercase() == "kt" }.toList()
        val isFullAndroid = File(sourceDir, "app/build.gradle.kts").exists() ||
            File(sourceDir, "app/build.gradle").exists() ||
            File(sourceDir, "build.gradle.kts").exists()

        if (isFullAndroid) {
            sourceDir.copyRecursively(outputDir, overwrite = true)
            val generated = outputDir.walkTopDown()
                .filter { it.isFile }
                .map { it.canonicalPath.removePrefix(outputDir.canonicalPath).trimStart(File.separatorChar).replace(File.separatorChar, '/') }
                .toList()
            return ConversionOutput(
                success = true,
                generatedRootPath = outputDir.absolutePath,
                generatedFiles = generated,
                engineUsed = type,
                warnings = warnings
            )
        }

        val generated = AndroidProjectGenerator.writeStandardScaffold(
            outputDir = outputDir,
            config = config,
            options = AndroidProjectGenerator.GradleScaffoldOptions(useCompose = true)
        ).toMutableList()

        val pkgPath = config.packageName.replace('.', '/')
        val ktDestRoot = File(outputDir, "app/src/main/java/$pkgPath").apply { mkdirs() }

        var hasMainActivity = false
        var hasMainFunction = false

        for (file in ktFiles) {
            val raw = file.readText()
            if (file.name == "MainActivity.kt" || raw.contains(": ComponentActivity()") || raw.contains(": AppCompatActivity()")) {
                hasMainActivity = true
            }
            if (raw.contains("fun main(")) {
                hasMainFunction = true
            }
            val rewritten = rewriteKotlinPackage(raw, config.packageName)
            val dest = File(ktDestRoot, file.name)
            dest.writeText(rewritten, Charsets.UTF_8)
            generated += "app/src/main/java/$pkgPath/${file.name}"
        }

        if (!hasMainActivity) {
            val mainInvocation = if (hasMainFunction) {
                """
                val baos = java.io.ByteArrayOutputStream()
                val oldOut = System.out
                System.setOut(java.io.PrintStream(baos))
                runCatching { main() }.onFailure { it.printStackTrace(System.out) }
                System.setOut(oldOut)
                baos.toString().ifBlank { "${config.appName} executed successfully." }
                """.trimIndent()
            } else {
                """"${config.appName} compiled with Kotlin & Jetpack Compose.""""
            }

            File(ktDestRoot, "MainActivity.kt").writeText(
                """
package ${config.packageName}

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var output by remember { mutableStateOf("") }
                LaunchedEffect(Unit) {
                    output = $mainInvocation
                }
                Scaffold { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(20.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("${config.appName}", style = MaterialTheme.typography.headlineMedium)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = output,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
""".trimStart(),
                Charsets.UTF_8
            )
            generated += "app/src/main/java/$pkgPath/MainActivity.kt"
        }

        return ConversionOutput(
            success = true,
            generatedRootPath = outputDir.absolutePath,
            generatedFiles = generated,
            engineUsed = type,
            warnings = warnings
        )
    }

    private fun rewriteKotlinPackage(code: String, targetPackage: String): String {
        val pkgRegex = Regex("""^\s*package\s+[a-zA-Z0-9_.]+""", RegexOption.MULTILINE)
        return if (pkgRegex.containsMatchIn(code)) {
            code.replaceFirst(pkgRegex, "package $targetPackage")
        } else {
            "package $targetPackage\n\n$code"
        }
    }
}
