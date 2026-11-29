package com.example.nativeengine

import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.gradleengine.AndroidProjectGenerator
import java.io.File

class NativeCppConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.NATIVE_CPP

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        val nativeFiles = sourceDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in setOf("c", "cpp", "cc", "cxx", "h", "hpp") }
            .toList()
        if (nativeFiles.isEmpty()) {
            warnings += "No C/C++ sources found; generating default JNI native-lib.cpp."
        }
        return warnings
    }

    override fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        val warnings = validate(sourceDir, config).toMutableList()
        outputDir.deleteRecursively()

        val generated = AndroidProjectGenerator.writeStandardScaffold(
            outputDir = outputDir,
            config = config,
            options = AndroidProjectGenerator.GradleScaffoldOptions(
                useCompose = true,
                useNdkCmake = true
            )
        ).toMutableList()

        val cppDir = File(outputDir, "app/src/main/cpp").apply { mkdirs() }
        val copiedCppFiles = mutableListOf<String>()
        sourceDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in setOf("c", "cpp", "cc", "cxx", "h", "hpp") }
            .forEach { src ->
                val dest = File(cppDir, src.name)
                src.copyTo(dest, overwrite = true)
                generated += "app/src/main/cpp/${src.name}"
                if (src.extension.lowercase() in setOf("c", "cpp", "cc", "cxx")) {
                    copiedCppFiles += src.name
                }
            }

        val jniPkg = config.packageName.replace('.', '_')
        val hasJniExport = copiedCppFiles.any {
            File(cppDir, it).readText().contains("Java_${jniPkg}_MainActivity")
        }

        if (!hasJniExport) {
            File(cppDir, "uab_jni_bridge.cpp").writeText(
                """
#include <jni.h>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_${jniPkg}_MainActivity_nativeSummary(JNIEnv* env, jobject /* this */) {
    std::string msg = "${config.appName} C/C++ NDK library compiled cleanly for ABI.";
    return env->NewStringUTF(msg.c_str());
}
""".trimStart(),
                Charsets.UTF_8
            )
            copiedCppFiles += "uab_jni_bridge.cpp"
            generated += "app/src/main/cpp/uab_jni_bridge.cpp"
        }

        val sourceList = copiedCppFiles.joinToString("\n    ")
        File(cppDir, "CMakeLists.txt").writeText(
            """
cmake_minimum_required(VERSION 3.22.1)
project("nativeapp")

add_library(nativeapp SHARED
    $sourceList
)

find_library(log-lib log)

target_link_libraries(nativeapp
    ${'$'}{log-lib}
)
""".trimStart(),
            Charsets.UTF_8
        )
        generated += "app/src/main/cpp/CMakeLists.txt"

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
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    external fun nativeSummary(): String

    companion object {
        init {
            System.loadLibrary("nativeapp")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val nativeOutput = nativeSummary()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Scaffold { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("${config.appName}", style = MaterialTheme.typography.headlineMedium)
                        Text("Android NDK + CMake Shared Library (.so)", style = MaterialTheme.typography.labelMedium)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = nativeOutput,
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
