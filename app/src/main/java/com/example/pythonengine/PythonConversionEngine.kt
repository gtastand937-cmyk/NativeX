package com.example.pythonengine

import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.dependencymanager.DependencyDetector
import com.example.gradleengine.AndroidProjectGenerator
import java.io.File

class PythonConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.PYTHON

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        val pyFiles = sourceDir.walkTopDown().filter { it.isFile && it.extension.lowercase() == "py" }.toList()
        if (pyFiles.isEmpty()) {
            warnings += "No .py files found; a sample main.py will be generated."
        }
        if (config.minSdk < 24) {
            warnings += "Chaquopy Python runtime requires minSdk >= 24; automatically clamped to 24."
        }
        return warnings
    }

    override fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        val warnings = validate(sourceDir, config).toMutableList()
        outputDir.deleteRecursively()

        val pipPackages = DependencyDetector.detectAll(sourceDir)
            .filter { it.ecosystem == "pip" && it.isSupported }
            .map { if (it.version == "latest") it.name else "${it.name}==${it.version}" }

        val generated = AndroidProjectGenerator.writeStandardScaffold(
            outputDir = outputDir,
            config = config,
            options = AndroidProjectGenerator.GradleScaffoldOptions(
                useCompose = true,
                useChaquopyPython = true,
                pythonPackages = pipPackages
            )
        ).toMutableList()

        val pyDestDir = File(outputDir, "app/src/main/python").apply { mkdirs() }
        val pyFiles = sourceDir.walkTopDown().filter { it.isFile && it.extension.lowercase() == "py" }.toList()
        for (py in pyFiles) {
            val rel = py.canonicalPath.removePrefix(sourceDir.canonicalPath).trimStart(File.separatorChar)
            val dest = File(pyDestDir, rel)
            dest.parentFile?.mkdirs()
            py.copyTo(dest, overwrite = true)
            generated += "app/src/main/python/${rel.replace(File.separatorChar, '/')}"
        }

        val entryModule = when {
            File(pyDestDir, "main.py").exists() -> "main"
            File(pyDestDir, "app.py").exists() -> "app"
            pyFiles.isNotEmpty() -> pyFiles.first().nameWithoutExtension
            else -> {
                File(pyDestDir, "main.py").writeText(
                    """
def run_app():
    return "${config.appName} Python runtime active!"
""".trimIndent(),
                    Charsets.UTF_8
                )
                generated += "app/src/main/python/main.py"
                "main"
            }
        }

        val pkgPath = config.packageName.replace('.', '/')
        val activityFile = File(outputDir, "app/src/main/java/$pkgPath/MainActivity.kt")
        activityFile.parentFile?.mkdirs()
        activityFile.writeText(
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
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var resultText by remember { mutableStateOf("Executing Python module '$entryModule'...") }
                LaunchedEffect(Unit) {
                    resultText = runCatching {
                        val py = Python.getInstance()
                        val mod = py.getModule("$entryModule")
                        when {
                            mod.containsKey("run_app") -> mod.callAttr("run_app").toString()
                            mod.containsKey("main") -> mod.callAttr("main").toString()
                            else -> "Module '$entryModule' loaded successfully."
                        }
                    }.getOrElse { "Python error: ${'$'}{it.message}" }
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
                        Text("CPython 3.11 via Chaquopy", style = MaterialTheme.typography.labelMedium)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = resultText,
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

        return ConversionOutput(
            success = true,
            generatedRootPath = outputDir.absolutePath,
            generatedFiles = generated,
            engineUsed = type,
            warnings = warnings
        )
    }
}
