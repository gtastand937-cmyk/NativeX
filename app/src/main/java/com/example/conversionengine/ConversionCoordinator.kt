package com.example.conversionengine

import android.content.Context
import com.example.apiengine.ApiClientConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.flutterengine.FlutterDartConversionEngine
import com.example.htmlengine.HtmlConversionEngine
import com.example.javaengine.JavaConversionEngine
import com.example.kotlinengine.KotlinConversionEngine
import com.example.nativeengine.NativeCppConversionEngine
import com.example.nodejsengine.NodeJsConversionEngine
import com.example.phpengine.PhpConversionEngine
import com.example.pythonengine.PythonConversionEngine
import com.example.reactengine.ReactConversionEngine
import java.io.File

class ConversionCoordinator(private val context: Context) {

    private val engines: Map<ConversionEngineType, ConversionEngine> = mapOf(
        ConversionEngineType.HTML to HtmlConversionEngine(),
        ConversionEngineType.JAVA to JavaConversionEngine(),
        ConversionEngineType.KOTLIN to KotlinConversionEngine(),
        ConversionEngineType.REACT to ReactConversionEngine(),
        ConversionEngineType.PYTHON to PythonConversionEngine(),
        ConversionEngineType.NATIVE_CPP to NativeCppConversionEngine(),
        ConversionEngineType.FLUTTER to FlutterDartConversionEngine(),
        ConversionEngineType.API to ApiClientConversionEngine(),
        ConversionEngineType.NODE_JS to NodeJsConversionEngine(),
        ConversionEngineType.PHP to PhpConversionEngine()
    )

    fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        val result = if (config.engine == ConversionEngineType.ANDROID_NATIVE) {
            copyAndUpdateAndroidProject(sourceDir, outputDir, config)
        } else {
            val engine = engines[config.engine] ?: KotlinConversionEngine()
            engine.convert(sourceDir, outputDir, config)
        }
        if (result.success) {
            IconAssetInjector.applyCustomIconIfConfigured(context, outputDir, config.customIconUri)
        }
        return result
    }

    private fun copyAndUpdateAndroidProject(
        sourceDir: File,
        outputDir: File,
        config: ConversionConfig
    ): ConversionOutput {
        outputDir.deleteRecursively()
        outputDir.mkdirs()
        sourceDir.walkTopDown()
            .filter { !it.path.contains("/.git/") && !it.path.contains("/build/") && !it.path.contains("/.gradle/") }
            .forEach { src ->
                val rel = src.canonicalPath.removePrefix(sourceDir.canonicalPath).trimStart(File.separatorChar)
                if (rel.isBlank()) return@forEach
                val dst = File(outputDir, rel)
                if (src.isDirectory) dst.mkdirs()
                else {
                    dst.parentFile?.mkdirs()
                    src.copyTo(dst, overwrite = true)
                }
            }
        val files = outputDir.walkTopDown().filter { it.isFile }.map {
            it.canonicalPath.removePrefix(outputDir.canonicalPath).trimStart(File.separatorChar).replace(File.separatorChar, '/')
        }.toList()
        return ConversionOutput(
            success = files.isNotEmpty(),
            generatedRootPath = outputDir.absolutePath,
            generatedFiles = files,
            engineUsed = ConversionEngineType.ANDROID_NATIVE,
            warnings = if (files.isEmpty()) listOf("Source folder had no files.") else emptyList(),
            errorMessage = if (files.isEmpty()) "No files in Android project." else null
        )
    }
}
