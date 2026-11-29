package com.example.flutterengine

import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import java.io.File

class FlutterDartConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.FLUTTER

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        if (!File(sourceDir, "pubspec.yaml").exists()) {
            warnings += "pubspec.yaml missing; a default Flutter pubspec.yaml will be generated."
        }
        if (!File(sourceDir, "lib/main.dart").exists()) {
            warnings += "lib/main.dart missing; ensure your Dart entry point is inside lib/main.dart."
        }
        return warnings
    }

    override fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        val warnings = validate(sourceDir, config).toMutableList()
        outputDir.deleteRecursively()
        outputDir.mkdirs()

        sourceDir.copyRecursively(outputDir, overwrite = true)

        if (!File(outputDir, "pubspec.yaml").exists()) {
            val safePkg = config.packageName.substringAfterLast('.').lowercase().replace("-", "_")
            File(outputDir, "pubspec.yaml").writeText(
                """
name: $safePkg
description: ${config.appName} converted by Universal APK Builder
publish_to: 'none'
version: ${config.versionName}+${config.versionCode}

environment:
  sdk: '>=3.3.0 <4.0.0'

dependencies:
  flutter:
    sdk: flutter

flutter:
  uses-material-design: true
""".trimStart(),
                Charsets.UTF_8
            )
        }

        if (!File(outputDir, "lib/main.dart").exists()) {
            File(outputDir, "lib").mkdirs()
            val dartSource = sourceDir.walkTopDown().firstOrNull { it.isFile && it.extension.lowercase() == "dart" }
            if (dartSource != null) {
                dartSource.copyTo(File(outputDir, "lib/main.dart"), overwrite = true)
            } else {
                File(outputDir, "lib/main.dart").writeText(
                    """
import 'package:flutter/material.dart';

void main() => runApp(const MaterialApp(home: Scaffold(body: Center(child: Text('${config.appName}')))));
""".trimStart(),
                    Charsets.UTF_8
                )
            }
        }

        // Write prebuild marker instructing Remote Build Server to run `flutter create . --platforms=android` if android/ is missing,
        // then `flutter build apk --debug/--release`!
        File(outputDir, "uab-prebuild.json").writeText(
            """
{
  "engine": "flutter",
  "packageName": "${config.packageName}",
  "appName": "${config.appName}",
  "buildType": "${config.buildType.name.lowercase()}",
  "outputFormat": "${config.outputFormat.name.lowercase()}"
}
""".trimIndent(),
            Charsets.UTF_8
        )

        val generated = outputDir.walkTopDown().filter { it.isFile }.map {
            it.canonicalPath.removePrefix(outputDir.canonicalPath).trimStart(File.separatorChar).replace(File.separatorChar, '/')
        }.toList()

        return ConversionOutput(
            success = true,
            generatedRootPath = outputDir.absolutePath,
            generatedFiles = generated,
            engineUsed = type,
            warnings = warnings
        )
    }
}
