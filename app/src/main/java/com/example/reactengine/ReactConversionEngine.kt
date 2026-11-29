package com.example.reactengine

import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.gradleengine.AndroidProjectGenerator
import java.io.File

class ReactConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.REACT

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        if (!File(sourceDir, "package.json").exists()) {
            warnings += "package.json not found; please ensure React/Vue/Angular dependencies are declared."
        }
        return warnings
    }

    override fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        val warnings = validate(sourceDir, config).toMutableList()
        outputDir.deleteRecursively()

        val packageJsonText = runCatching { File(sourceDir, "package.json").readText() }.getOrDefault("")
        val isReactNative = packageJsonText.contains("\"react-native\"")

        // If React Native project already contains an android/ Gradle directory, preserve & configure it
        val rnAndroidDir = File(sourceDir, "android")
        if (isReactNative && rnAndroidDir.exists()) {
            sourceDir.copyRecursively(outputDir, overwrite = true)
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

        // For React / Vite / Vue / Angular web projects: bundle source into web_src/ so the Remote Build Server
        // runs `npm install && npm run build` and copies dist/ into app/src/main/assets/www/ before Gradle runs!
        val generated = AndroidProjectGenerator.writeStandardScaffold(
            outputDir = outputDir,
            config = config,
            options = AndroidProjectGenerator.GradleScaffoldOptions(
                useCompose = false,
                useWebViewAssetLoader = true
            )
        ).toMutableList()

        val webSrcDir = File(outputDir, "web_src").apply { mkdirs() }
        sourceDir.walkTopDown()
            .filter { it.isFile && !it.path.contains("/node_modules/") && !it.path.contains("/.git/") }
            .forEach { src ->
                val rel = src.canonicalPath.removePrefix(sourceDir.canonicalPath).trimStart(File.separatorChar)
                val dest = File(webSrcDir, rel)
                dest.parentFile?.mkdirs()
                src.copyTo(dest, overwrite = true)
                generated += "web_src/${rel.replace(File.separatorChar, '/')}"
            }

        // Marker manifest read by the Remote Build Server project-processor before invoking Gradle
        File(outputDir, "uab-prebuild.json").writeText(
            """
{
  "engine": "react",
  "webSourceDir": "web_src",
  "targetAssetsDir": "app/src/main/assets/www",
  "buildCommands": ["npm install --no-audit --no-fund", "npm run build"]
}
""".trimIndent(),
            Charsets.UTF_8
        )
        generated += "uab-prebuild.json"

        // Also seed fallback www asset + WebViewAssetLoader host activity
        val wwwDir = File(outputDir, "app/src/main/assets/www").apply { mkdirs() }
        File(wwwDir, "index.html").writeText(
            "<html><body><h2>${config.appName}</h2><p>Bundled via React Engine.</p></body></html>",
            Charsets.UTF_8
        )
        generated += "app/src/main/assets/www/index.html"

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
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })
        webView.loadUrl("https://appassets.androidplatform.net/assets/www/index.html")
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
