package com.example.dependencymanager

import com.example.core.model.DependencyInfo
import org.json.JSONObject
import java.io.File

object DependencyDetector {

    fun detectAll(rootDir: File): List<DependencyInfo> {
        if (!rootDir.exists()) return emptyList()
        val results = mutableListOf<DependencyInfo>()

        val files = rootDir.walkTopDown()
            .filter { it.isFile && !it.path.contains("/build/") && !it.path.contains("/.gradle/") }
            .toList()

        files.find { it.name == "package.json" }?.let { results += parsePackageJson(it) }
        files.find { it.name == "requirements.txt" }?.let { results += parseRequirementsTxt(it) }
        files.find { it.name == "pubspec.yaml" }?.let { results += parsePubspecYaml(it) }
        files.find { it.name == "build.gradle.kts" || it.name == "build.gradle" }?.let {
            results += parseGradleFile(it)
        }
        files.find { it.name == "pom.xml" }?.let { results += parsePomXml(it) }
        files.find { it.name == "composer.json" }?.let { results += parseComposerJson(it) }
        files.find { it.name == "CMakeLists.txt" }?.let { results += parseCmake(it) }

        return results.distinctBy { "${it.ecosystem}:${it.name}" }
    }

    private fun parsePackageJson(file: File): List<DependencyInfo> = runCatching {
        val json = JSONObject(file.readText())
        val list = mutableListOf<DependencyInfo>()
        listOf("dependencies", "devDependencies").forEach { block ->
            val obj = json.optJSONObject(block) ?: return@forEach
            val keys = obj.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                val version = obj.optString(name, "*")
                val isServerNativeOnly = name in setOf("sqlite3", "sharp", "canvas", "bcrypt", "serialport")
                list += DependencyInfo(
                    name = name,
                    version = version,
                    ecosystem = "npm",
                    androidEquivalent = when (name) {
                        "axios", "node-fetch" -> "OkHttp / Retrofit"
                        "react-native" -> "Android React Native Gradle Module"
                        "express", "fastify", "koa" -> "Client-Server REST Bridge"
                        else -> if (!isServerNativeOnly) "Bundled via Vite/Webpack" else null
                    },
                    isSupported = !isServerNativeOnly
                )
            }
        }
        list
    }.getOrDefault(emptyList())

    private fun parseRequirementsTxt(file: File): List<DependencyInfo> = runCatching {
        file.readLines()
            .map { it.substringBefore("#").trim() }
            .filter { it.isNotBlank() && !it.startsWith("-") }
            .map { line ->
                val parts = line.split(Regex("==|>=|<=|~=|!="), limit = 2)
                val pkg = parts[0].trim()
                val ver = parts.getOrNull(1)?.trim() ?: "latest"
                val incompatible = pkg.lowercase() in setOf("tkinter", "pygame", "pywin32", "pyqt5", "pyside6")
                DependencyInfo(
                    name = pkg,
                    version = ver,
                    ecosystem = "pip",
                    androidEquivalent = if (incompatible) "Requires Android native UI host" else "Chaquopy pip wheel",
                    isSupported = !incompatible
                )
            }
    }.getOrDefault(emptyList())

    private fun parsePubspecYaml(file: File): List<DependencyInfo> = runCatching {
        val lines = file.readLines()
        val deps = mutableListOf<DependencyInfo>()
        var inDeps = false
        for (raw in lines) {
            val trimmed = raw.trim()
            if (trimmed == "dependencies:" || trimmed == "dev_dependencies:") {
                inDeps = true
                continue
            }
            if (inDeps && !raw.startsWith(" ") && !raw.startsWith("\t") && trimmed.isNotBlank()) {
                inDeps = false
            }
            if (inDeps && trimmed.contains(":") && !trimmed.startsWith("#")) {
                val name = trimmed.substringBefore(":").trim()
                val ver = trimmed.substringAfter(":").trim().ifBlank { "sdk" }
                if (name != "sdk" && name != "flutter") {
                    deps += DependencyInfo(
                        name = name,
                        version = ver,
                        ecosystem = "pub",
                        androidEquivalent = "Flutter pub get",
                        isSupported = true
                    )
                }
            }
        }
        deps
    }.getOrDefault(emptyList())

    private fun parseGradleFile(file: File): List<DependencyInfo> = runCatching {
        val regex = Regex("""(?:implementation|api|ksp|kapt|testImplementation)\s*\(?\s*["']([^"']+)["']\s*\)?""")
        regex.findAll(file.readText()).map { match ->
            val coord = match.groupValues[1]
            val parts = coord.split(":")
            DependencyInfo(
                name = parts.take(2).joinToString(":"),
                version = parts.getOrElse(2) { "managed" },
                ecosystem = "maven",
                androidEquivalent = "Gradle dependency",
                isSupported = true
            )
        }.toList()
    }.getOrDefault(emptyList())

    private fun parsePomXml(file: File): List<DependencyInfo> = runCatching {
        val text = file.readText()
        val regex = Regex("""<artifactId>([^<]+)</artifactId>""")
        regex.findAll(text).map {
            DependencyInfo(
                name = it.groupValues[1],
                version = "maven",
                ecosystem = "maven",
                androidEquivalent = "Gradle Maven Central",
                isSupported = true
            )
        }.toList()
    }.getOrDefault(emptyList())

    private fun parseComposerJson(file: File): List<DependencyInfo> = runCatching {
        val json = JSONObject(file.readText())
        val req = json.optJSONObject("require") ?: return@runCatching emptyList()
        val list = mutableListOf<DependencyInfo>()
        val keys = req.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            list += DependencyInfo(
                name = k,
                version = req.optString(k, "*"),
                ecosystem = "composer",
                androidEquivalent = "Server Companion API",
                isSupported = true
            )
        }
        list
    }.getOrDefault(emptyList())

    private fun parseCmake(file: File): List<DependencyInfo> = runCatching {
        val text = file.readText()
        val regex = Regex("""find_library\s*\(\s*\S+\s+(\S+)\s*\)""")
        regex.findAll(text).map {
            DependencyInfo(
                name = it.groupValues[1],
                version = "NDK",
                ecosystem = "ndk",
                androidEquivalent = "Android NDK system library",
                isSupported = true
            )
        }.toList()
    }.getOrDefault(emptyList())
}
