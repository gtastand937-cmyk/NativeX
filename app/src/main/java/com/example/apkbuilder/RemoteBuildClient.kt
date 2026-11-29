package com.example.apkbuilder

import com.example.core.model.BuildServerHealth
import com.example.core.model.ConversionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class RemoteBuildClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    data class RemoteBuildSubmission(
        val remoteBuildId: String,
        val status: String
    )

    data class RemoteBuildStatus(
        val remoteBuildId: String,
        val status: String,
        val stage: String,
        val progressPercent: Int,
        val logs: List<String>,
        val errorMessage: String?,
        val artifactFileName: String?,
        val artifactSizeBytes: Long?,
        val sha256: String?,
        val signingStatus: String?
    )

    suspend fun checkHealth(serverUrl: String, apiToken: String): BuildServerHealth =
        withContext(Dispatchers.IO) {
            if (serverUrl.isBlank()) {
                return@withContext BuildServerHealth(
                    reachable = false,
                    errorMessage = "Remote Build Server URL is not configured."
                )
            }
            val url = "${serverUrl.trimEnd('/')}/api/v1/health"
            val reqBuilder = Request.Builder().url(url).get()
            if (apiToken.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $apiToken")
            }
            runCatching {
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext BuildServerHealth(
                            reachable = false,
                            errorMessage = "HTTP ${resp.code}: ${body.take(180)}"
                        )
                    }
                    val json = JSONObject(body)
                    BuildServerHealth(
                        reachable = true,
                        serverVersion = json.optString("version", "1.0.0"),
                        gradleVersion = json.optString("gradleVersion", "Unknown"),
                        androidSdkVersion = json.optString("androidSdk", "API 35"),
                        ndkInstalled = json.optBoolean("ndkInstalled", false),
                        flutterInstalled = json.optBoolean("flutterInstalled", false),
                        pythonInstalled = json.optBoolean("pythonInstalled", false),
                        nodeInstalled = json.optBoolean("nodeInstalled", false),
                        activeWorkers = json.optInt("activeWorkers", 0)
                    )
                }
            }.getOrElse { err ->
                BuildServerHealth(
                    reachable = false,
                    errorMessage = err.message ?: "Unable to connect to $url"
                )
            }
        }

    suspend fun submitBuild(
        serverUrl: String,
        apiToken: String,
        projectZip: File,
        config: ConversionConfig,
        cleanBuild: Boolean
    ): RemoteBuildSubmission = withContext(Dispatchers.IO) {
        val url = "${serverUrl.trimEnd('/')}/api/v1/builds"
        val metadata = JSONObject().apply {
            put("appName", config.appName)
            put("packageName", config.packageName)
            put("versionName", config.versionName)
            put("versionCode", config.versionCode)
            put("minSdk", config.minSdk)
            put("targetSdk", config.targetSdk)
            put("engine", config.engine.id)
            put("buildType", config.buildType.name.lowercase())
            put("outputFormat", config.outputFormat.name.lowercase())
            put("clean", cleanBuild)
            if (config.signingConfig.useCustomKeystore && !config.signingConfig.keystoreBase64.isNullOrBlank()) {
                put("keystoreAlias", config.signingConfig.keystoreAlias)
                put("keystorePassword", config.signingConfig.keystorePassword)
                put("keyPassword", config.signingConfig.keyPassword)
                put("keystoreBase64", config.signingConfig.keystoreBase64)
            }
        }

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("metadata", metadata.toString())
            .addFormDataPart(
                "project",
                projectZip.name,
                projectZip.asRequestBody("application/zip".toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url(url)
            .apply { if (apiToken.isNotBlank()) addHeader("Authorization", "Bearer $apiToken") }
            .post(body)
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Server rejected build (${resp.code}): $raw")
            }
            val json = JSONObject(raw)
            RemoteBuildSubmission(
                remoteBuildId = json.getString("buildId"),
                status = json.optString("status", "QUEUED")
            )
        }
    }

    suspend fun fetchBuildStatus(
        serverUrl: String,
        apiToken: String,
        remoteBuildId: String,
        fromLine: Int
    ): RemoteBuildStatus = withContext(Dispatchers.IO) {
        val url = "${serverUrl.trimEnd('/')}/api/v1/builds/$remoteBuildId?fromLine=$fromLine"
        val req = Request.Builder()
            .url(url)
            .apply { if (apiToken.isNotBlank()) addHeader("Authorization", "Bearer $apiToken") }
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Status check failed (${resp.code}): $raw")
            }
            val json = JSONObject(raw)
            val logsArr = json.optJSONArray("logs")
            val logs = buildList {
                if (logsArr != null) {
                    for (i in 0 until logsArr.length()) {
                        add(logsArr.optString(i))
                    }
                }
            }
            RemoteBuildStatus(
                remoteBuildId = json.optString("buildId", remoteBuildId),
                status = json.optString("status", "RUNNING"),
                stage = json.optString("stage", "GRADLE_CONFIGURATION"),
                progressPercent = json.optInt("progress", 0),
                logs = logs,
                errorMessage = json.optString("error").takeIf { it.isNotBlank() && it != "null" },
                artifactFileName = json.optString("artifactFileName").takeIf { it.isNotBlank() && it != "null" },
                artifactSizeBytes = if (json.has("artifactSizeBytes") && !json.isNull("artifactSizeBytes")) {
                    json.optLong("artifactSizeBytes")
                } else null,
                sha256 = json.optString("sha256").takeIf { it.isNotBlank() && it != "null" },
                signingStatus = json.optString("signingStatus").takeIf { it.isNotBlank() && it != "null" }
            )
        }
    }

    suspend fun cancelBuild(serverUrl: String, apiToken: String, remoteBuildId: String): Boolean =
        withContext(Dispatchers.IO) {
            val url = "${serverUrl.trimEnd('/')}/api/v1/builds/$remoteBuildId/cancel"
            val req = Request.Builder()
                .url(url)
                .apply { if (apiToken.isNotBlank()) addHeader("Authorization", "Bearer $apiToken") }
                .post("{}".toRequestBody("application/json".toMediaType()))
                .build()
            runCatching {
                client.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }

    suspend fun downloadArtifact(
        serverUrl: String,
        apiToken: String,
        remoteBuildId: String,
        destFile: File
    ): File = withContext(Dispatchers.IO) {
        val url = "${serverUrl.trimEnd('/')}/api/v1/builds/$remoteBuildId/artifact"
        val req = Request.Builder()
            .url(url)
            .apply { if (apiToken.isNotBlank()) addHeader("Authorization", "Bearer $apiToken") }
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("APK download failed (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IllegalStateException("Empty artifact response")
            destFile.parentFile?.mkdirs()
            body.byteStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
        }
        destFile
    }
}
