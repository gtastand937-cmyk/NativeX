package com.example.apiengine

import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.gradleengine.AndroidProjectGenerator
import org.json.JSONObject
import java.io.File

class ApiClientConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.API

    data class ParsedEndpoint(
        val method: String,
        val path: String,
        val summary: String
    )

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        val specFile = findSpecFile(sourceDir)
        if (specFile == null) {
            warnings += "No OpenAPI/endpoints JSON found; generating a configurable Retrofit REST client shell."
        }
        return warnings
    }

    override fun convert(sourceDir: File, outputDir: File, config: ConversionConfig): ConversionOutput {
        val warnings = validate(sourceDir, config).toMutableList()
        outputDir.deleteRecursively()

        val generated = AndroidProjectGenerator.writeStandardScaffold(
            outputDir = outputDir,
            config = config.copy(internetPermission = true),
            options = AndroidProjectGenerator.GradleScaffoldOptions(
                useCompose = true,
                useRetrofitMoshi = true
            )
        ).toMutableList()

        val specFile = findSpecFile(sourceDir)
        val (baseUrl, endpoints) = parseApiSpec(specFile, config.apiBaseUrl)

        val pkgPath = config.packageName.replace('.', '/')
        val srcDir = File(outputDir, "app/src/main/java/$pkgPath").apply { mkdirs() }

        // Generate Retrofit ApiService
        val serviceMethods = endpoints.mapIndexed { idx, ep ->
            val fnName = "callEndpoint$idx"
            val cleanPath = ep.path.trimStart('/')
            """
    @retrofit2.http.HTTP(method = "${ep.method}", path = "$cleanPath", hasBody = false)
    suspend fun $fnName(): okhttp3.ResponseBody
"""
        }.joinToString("\n")

        File(srcDir, "ApiService.kt").writeText(
            """
package ${config.packageName}

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

interface ApiService {
$serviceMethods

    @retrofit2.http.GET
    suspend fun fetchRaw(@retrofit2.http.Url url: String): okhttp3.ResponseBody

    companion object {
        fun create(baseUrl: String): ApiService {
            val normalized = if (baseUrl.endsWith("/")) baseUrl else "${'$'}baseUrl/"
            val client = OkHttpClient.Builder().build()
            return Retrofit.Builder()
                .baseUrl(normalized)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(ApiService::class.java)
        }
    }
}
""".trimStart(),
            Charsets.UTF_8
        )
        generated += "app/src/main/java/$pkgPath/ApiService.kt"

        val endpointsListLiteral = endpoints.joinToString(",\n            ") {
            """EndpointSpec("${it.method}", "${it.path}", "${it.summary.replace("\"", "'")}")"""
        }

        File(srcDir, "MainActivity.kt").writeText(
            """
package ${config.packageName}

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

data class EndpointSpec(val method: String, val path: String, val summary: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val scope = rememberCoroutineScope()
                var baseUrl by remember { mutableStateOf("$baseUrl") }
                var responseText by remember { mutableStateOf("Tap any endpoint to execute a live HTTP request.") }
                var isLoading by remember { mutableStateOf(false) }
                val endpoints = remember {
                    listOf(
                        $endpointsListLiteral
                    )
                }

                Scaffold { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("${config.appName}", style = MaterialTheme.typography.headlineSmall)
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("API Base URL") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(endpoints) { ep ->
                                ElevatedCard(
                                    onClick = {
                                        scope.launch {
                                            isLoading = true
                                            responseText = runCatching {
                                                val api = ApiService.create(baseUrl)
                                                val target = baseUrl.trimEnd('/') + "/" + ep.path.trimStart('/')
                                                api.fetchRaw(target).string()
                                            }.getOrElse { "Request failed: ${'$'}{it.message}" }
                                            isLoading = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text("${'$'}{ep.method} ${'$'}{ep.path}", fontFamily = FontFamily.Monospace)
                                        Text(ep.summary, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Card(modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp)) {
                            Text(
                                text = responseText,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(12.dp)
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

    private fun findSpecFile(dir: File): File? =
        dir.walkTopDown().firstOrNull {
            it.isFile && it.name.lowercase() in setOf("openapi.json", "swagger.json", "endpoints.json", "api.json")
        }

    private fun parseApiSpec(file: File?, fallbackUrl: String): Pair<String, List<ParsedEndpoint>> {
        val defaultUrl = fallbackUrl.ifBlank { "https://jsonplaceholder.typicode.com" }
        val defaultEndpoints = listOf(
            ParsedEndpoint("GET", "/posts/1", "Sample GET Resource"),
            ParsedEndpoint("GET", "/users", "List Users")
        )
        if (file == null) return defaultUrl to defaultEndpoints
        return runCatching {
            val json = JSONObject(file.readText())
            val servers = json.optJSONArray("servers")
            val serverUrl = servers?.optJSONObject(0)?.optString("url")?.takeIf { it.startsWith("http") }
                ?: json.optString("baseUrl").takeIf { it.startsWith("http") }
                ?: defaultUrl

            val list = mutableListOf<ParsedEndpoint>()
            val paths = json.optJSONObject("paths")
            if (paths != null) {
                val keys = paths.keys()
                while (keys.hasNext()) {
                    val path = keys.next()
                    val pathObj = paths.optJSONObject(path) ?: continue
                    val methods = pathObj.keys()
                    while (methods.hasNext()) {
                        val method = methods.next().uppercase()
                        val op = pathObj.optJSONObject(method.lowercase())
                        val summary = op?.optString("summary")?.ifBlank { path } ?: path
                        list += ParsedEndpoint(method, path, summary)
                    }
                }
            }
            val arr = json.optJSONArray("endpoints")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    list += ParsedEndpoint(
                        method = item.optString("method", "GET").uppercase(),
                        path = item.optString("path", "/"),
                        summary = item.optString("summary", "Endpoint")
                    )
                }
            }
            serverUrl to (list.ifEmpty { defaultEndpoints })
        }.getOrDefault(defaultUrl to defaultEndpoints)
    }
}
