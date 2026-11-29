package com.example.nodejsengine

import com.example.apiengine.ApiClientConversionEngine
import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.htmlengine.HtmlConversionEngine
import java.io.File

class NodeJsConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.NODE_JS

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        val hasPublicHtml = sourceDir.walkTopDown().any { it.isFile && it.extension.lowercase() == "html" }
        if (!hasPublicHtml) {
            warnings += "Node.js server routes require hosting; generating a native Android Retrofit companion client."
        }
        return warnings
    }

    override fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        val publicDir = listOf("public", "dist", "build", "static")
            .map { File(sourceDir, it) }
            .firstOrNull { it.exists() && File(it, "index.html").exists() }

        return if (publicDir != null) {
            HtmlConversionEngine().convert(publicDir, outputDir, config).copy(engineUsed = type)
        } else {
            ApiClientConversionEngine().convert(sourceDir, outputDir, config).copy(
                engineUsed = type,
                warnings = validate(sourceDir, config)
            )
        }
    }
}
