package com.example.htmlengine

import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.gradleengine.AndroidProjectGenerator
import java.io.File

class HtmlConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.HTML

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        val hasHtml = sourceDir.walkTopDown().any { it.isFile && it.extension.lowercase() == "html" }
        if (!hasHtml) {
            warnings += "No .html entry file found; a default index.html shell will be generated wrapping detected JS/CSS assets."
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
                useCompose = false,
                useWebViewAssetLoader = true
            )
        ).toMutableList()

        val wwwDir = File(outputDir, "app/src/main/assets/www").apply { mkdirs() }
        sourceDir.walkTopDown()
            .filter { it.isFile && !it.path.contains("/.git/") && !it.path.contains("/node_modules/") }
            .forEach { src ->
                val rel = src.canonicalPath.removePrefix(sourceDir.canonicalPath).trimStart(File.separatorChar)
                val dest = File(wwwDir, rel)
                dest.parentFile?.mkdirs()
                src.copyTo(dest, overwrite = true)
                generated += "app/src/main/assets/www/${rel.replace(File.separatorChar, '/')}"
            }

        val entryHtml = resolveEntryHtml(wwwDir)
        if (!File(wwwDir, entryHtml).exists()) {
            val fallbackHtml = buildFallbackHtml(wwwDir, config.appName)
            File(wwwDir, "index.html").writeText(fallbackHtml, Charsets.UTF_8)
            generated += "app/src/main/assets/www/index.html"
        }

        val pkgPath = config.packageName.replace('.', '/')
        val activityFile = File(outputDir, "app/src/main/java/$pkgPath/MainActivity.kt")
        activityFile.parentFile?.mkdirs()
        activityFile.writeText(
            """
package ${config.packageName}

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.WebViewAssetLoader

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        webView = WebView(this)
        setContentView(webView)

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = if (${config.offlineAssetsMode}) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = false
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        webView.loadUrl("https://appassets.androidplatform.net/assets/www/$entryHtml")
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

    private fun resolveEntryHtml(wwwDir: File): String {
        if (File(wwwDir, "index.html").exists()) return "index.html"
        val firstHtml = wwwDir.walkTopDown().firstOrNull { it.isFile && it.extension.lowercase() == "html" }
        return firstHtml?.canonicalPath?.removePrefix(wwwDir.canonicalPath)
            ?.trimStart(File.separatorChar)?.replace(File.separatorChar, '/') ?: "index.html"
    }

    private fun buildFallbackHtml(wwwDir: File, appName: String): String {
        val cssTags = wwwDir.walkTopDown().filter { it.extension.lowercase() == "css" }
            .joinToString("\n") { """<link rel="stylesheet" href="${it.name}">""" }
        val jsTags = wwwDir.walkTopDown().filter { it.extension.lowercase() == "js" }
            .joinToString("\n") { """<script src="${it.name}"></script>""" }
        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>$appName</title>
$cssTags
</head>
<body>
<div id="app"><h1>$appName</h1><p>Offline assets loaded.</p></div>
$jsTags
</body>
</html>
""".trimIndent()
    }
}
