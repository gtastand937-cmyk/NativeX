package com.example.phpengine

import com.example.apiengine.ApiClientConversionEngine
import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import java.io.File

class PhpConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.PHP

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        return listOf(
            "PHP scripts execute server-side; generating an Android REST API companion client targeting your PHP backend URL."
        )
    }

    override fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        return ApiClientConversionEngine().convert(sourceDir, outputDir, config).copy(
            engineUsed = type,
            warnings = validate(sourceDir, config)
        )
    }
}
