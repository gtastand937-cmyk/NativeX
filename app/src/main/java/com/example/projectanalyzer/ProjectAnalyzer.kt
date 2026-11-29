package com.example.projectanalyzer

import com.example.core.model.ConversionEngineType
import com.example.core.model.DiagnosticIssue
import com.example.core.model.DiagnosticSeverity
import com.example.core.model.ProjectAnalysisResult
import com.example.core.model.ProjectLanguage
import com.example.dependencymanager.DependencyDetector
import org.json.JSONObject
import java.io.File

object ProjectAnalyzer {

    fun analyze(rootDir: File): ProjectAnalysisResult {
        if (!rootDir.exists()) {
            return ProjectAnalysisResult(
                detectedLanguage = ProjectLanguage.UNKNOWN,
                recommendedEngine = ConversionEngineType.KOTLIN,
                frameworkName = "Empty Workspace",
                entryPoints = emptyList(),
                totalFiles = 0,
                totalBytes = 0L,
                dependencies = emptyList(),
                missingComponents = listOf("No source files imported"),
                diagnostics = listOf(
                    DiagnosticIssue(
                        severity = DiagnosticSeverity.ERROR,
                        code = "EMPTY_WORKSPACE",
                        title = "No source files found",
                        message = "The project folder does not contain any files yet.",
                        suggestion = "Import a ZIP archive, project folder, or source files from the File Manager."
                    )
                ),
                detectedPermissions = emptyList(),
                isReadyToConvert = false,
                summary = "Empty workspace — import files to analyze."
            )
        }

        val files = rootDir.walkTopDown()
            .filter { it.isFile && !it.path.contains("/.git/") && !it.path.contains("/build/") }
            .toList()
        val totalFiles = files.size
        val totalBytes = files.sumOf { it.length() }
        val dependencies = DependencyDetector.detectAll(rootDir)
        val fileNames = files.map { it.name.lowercase() }.toSet()
        val extensions = files.groupingBy { it.extension.lowercase() }.eachCount()

        val hasManifest = "androidmanifest.xml" in fileNames
        val hasGradle = "build.gradle.kts" in fileNames || "build.gradle" in fileNames
        val hasPubspec = "pubspec.yaml" in fileNames
        val hasPackageJson = "package.json" in fileNames
        val hasRequirements = "requirements.txt" in fileNames || "pyproject.toml" in fileNames
        val hasCmake = "cmakelists.txt" in fileNames
        val hasIndexHtml = "index.html" in fileNames
        val hasOpenApi = files.any {
            it.name.lowercase() in setOf("openapi.json", "swagger.json", "openapi.yaml", "endpoints.json", "api.json")
        }

        val packageJsonContent = files.find { it.name == "package.json" }?.let {
            runCatching { JSONObject(it.readText()) }.getOrNull()
        }

        val (language, engine, framework) = detectStack(
            hasManifest = hasManifest,
            hasGradle = hasGradle,
            hasPubspec = hasPubspec,
            hasPackageJson = hasPackageJson,
            packageJson = packageJsonContent,
            hasRequirements = hasRequirements,
            hasCmake = hasCmake,
            hasIndexHtml = hasIndexHtml,
            hasOpenApi = hasOpenApi,
            extensions = extensions,
            files = files
        )

        val entryPoints = findEntryPoints(files, rootDir, language)
        val missingComponents = mutableListOf<String>()
        val diagnostics = mutableListOf<DiagnosticIssue>()

        if (totalFiles == 0) {
            missingComponents += "Source files"
        }
        if (entryPoints.isEmpty()) {
            missingComponents += "Application entry point"
            diagnostics += DiagnosticIssue(
                severity = DiagnosticSeverity.WARNING,
                code = "MISSING_ENTRY_POINT",
                title = "No explicit entry point detected",
                message = "Could not automatically locate a main entry file (e.g., MainActivity, index.html, main.py, lib/main.dart).",
                suggestion = "The conversion engine will generate a default Android entry point, or add a main entry file in File Manager."
            )
        }

        if (!hasGradle && engine != ConversionEngineType.ANDROID_NATIVE && engine != ConversionEngineType.FLUTTER) {
            missingComponents += "settings.gradle.kts & app/build.gradle.kts"
        }
        if (!hasManifest && engine != ConversionEngineType.ANDROID_NATIVE && engine != ConversionEngineType.FLUTTER) {
            missingComponents += "AndroidManifest.xml"
        }

        dependencies.filter { !it.isSupported }.forEach { dep ->
            diagnostics += DiagnosticIssue(
                severity = DiagnosticSeverity.WARNING,
                code = "UNSUPPORTED_DEP_${dep.name.uppercase()}",
                title = "Incompatible native desktop/server dependency: ${dep.name}",
                message = "${dep.name} (${dep.ecosystem}) targets desktop or server-only runtimes and cannot run directly on Android.",
                suggestion = dep.androidEquivalent ?: "Replace with an Android-compatible library or API endpoint."
            )
        }

        if (engine == ConversionEngineType.NODE_JS) {
            diagnostics += DiagnosticIssue(
                severity = DiagnosticSeverity.INFO,
                code = "NODE_HYBRID_ARCH",
                title = "Node.js Client-Server Architecture",
                message = "Server-side Node.js routes cannot run as a standalone OS daemon inside an unprivileged APK.",
                suggestion = "Node.js engine will package static/frontend assets locally and scaffold a Retrofit API bridge to your backend URL."
            )
        }
        if (engine == ConversionEngineType.PHP) {
            diagnostics += DiagnosticIssue(
                severity = DiagnosticSeverity.INFO,
                code = "PHP_COMPANION_ARCH",
                title = "PHP Companion Bridge",
                message = "PHP requires a server interpreter; Android APKs cannot embed mod_php natively.",
                suggestion = "PHP engine generates an Android companion client + WebView/API bridge pointing to your PHP server."
            )
        }

        val detectedPermissions = detectRequiredPermissions(files)

        val hasHardError = diagnostics.any { it.severity == DiagnosticSeverity.ERROR }
        val summary = "$framework ($totalFiles files) -> ${engine.title}"

        return ProjectAnalysisResult(
            detectedLanguage = language,
            recommendedEngine = engine,
            frameworkName = framework,
            entryPoints = entryPoints,
            totalFiles = totalFiles,
            totalBytes = totalBytes,
            dependencies = dependencies,
            missingComponents = missingComponents,
            diagnostics = diagnostics,
            detectedPermissions = detectedPermissions,
            isReadyToConvert = totalFiles > 0 && !hasHardError,
            summary = summary
        )
    }

    private fun detectStack(
        hasManifest: Boolean,
        hasGradle: Boolean,
        hasPubspec: Boolean,
        hasPackageJson: Boolean,
        packageJson: JSONObject?,
        hasRequirements: Boolean,
        hasCmake: Boolean,
        hasIndexHtml: Boolean,
        hasOpenApi: Boolean,
        extensions: Map<String, Int>,
        files: List<File>
    ): Triple<ProjectLanguage, ConversionEngineType, String> {
        if (hasGradle && hasManifest) {
            val ktCount = extensions["kt"] ?: 0
            val javaCount = extensions["java"] ?: 0
            val lang = if (ktCount >= javaCount) ProjectLanguage.ANDROID_GRADLE else ProjectLanguage.JAVA
            return Triple(lang, ConversionEngineType.ANDROID_NATIVE, "Android Gradle Project")
        }
        if (hasPubspec || (extensions["dart"] ?: 0) > 0) {
            return Triple(ProjectLanguage.DART_FLUTTER, ConversionEngineType.FLUTTER, "Flutter / Dart")
        }
        if (hasPackageJson && packageJson != null) {
            val allDeps = buildSet {
                packageJson.optJSONObject("dependencies")?.keys()?.forEach { add(it) }
                packageJson.optJSONObject("devDependencies")?.keys()?.forEach { add(it) }
            }
            return when {
                "react-native" in allDeps -> Triple(ProjectLanguage.REACT, ConversionEngineType.REACT, "React Native")
                "react" in allDeps || (extensions["tsx"] ?: 0) > 0 || (extensions["jsx"] ?: 0) > 0 ->
                    Triple(ProjectLanguage.REACT, ConversionEngineType.REACT, "React Web App")
                "vue" in allDeps || (extensions["vue"] ?: 0) > 0 ->
                    Triple(ProjectLanguage.VUE, ConversionEngineType.REACT, "Vue.js App")
                "@angular/core" in allDeps ->
                    Triple(ProjectLanguage.ANGULAR, ConversionEngineType.REACT, "Angular Web App")
                "express" in allDeps || "fastify" in allDeps || "koa" in allDeps ->
                    Triple(ProjectLanguage.NODE_JS, ConversionEngineType.NODE_JS, "Node.js Backend/Hybrid")
                else -> Triple(ProjectLanguage.NODE_JS, ConversionEngineType.NODE_JS, "Node.js / JS Project")
            }
        }
        if (hasOpenApi) {
            return Triple(ProjectLanguage.REST_API, ConversionEngineType.API, "OpenAPI / REST Spec")
        }
        if (hasRequirements || (extensions["py"] ?: 0) > 0) {
            return Triple(ProjectLanguage.PYTHON, ConversionEngineType.PYTHON, "Python (Chaquopy)")
        }
        if (hasCmake || (extensions["cpp"] ?: 0) > 0 || (extensions["c"] ?: 0) > 0) {
            return Triple(ProjectLanguage.CPP_NDK, ConversionEngineType.NATIVE_CPP, "C / C++ Android NDK")
        }
        if ((extensions["php"] ?: 0) > 0) {
            return Triple(ProjectLanguage.PHP, ConversionEngineType.PHP, "PHP Web / API")
        }
        if (hasIndexHtml || (extensions["html"] ?: 0) > 0) {
            val pwa = files.any { it.name.equals("manifest.json", true) || it.name.equals("sw.js", true) }
            return Triple(
                ProjectLanguage.HTML_CSS_JS,
                ConversionEngineType.HTML,
                if (pwa) "Progressive Web App (PWA)" else "HTML5 / CSS / JS"
            )
        }
        if ((extensions["kt"] ?: 0) > 0) {
            val usesCompose = files.any { it.extension == "kt" && it.readText().contains("@Composable") }
            return Triple(
                ProjectLanguage.KOTLIN,
                ConversionEngineType.KOTLIN,
                if (usesCompose) "Kotlin Jetpack Compose" else "Kotlin Source"
            )
        }
        if ((extensions["java"] ?: 0) > 0) {
            return Triple(ProjectLanguage.JAVA, ConversionEngineType.JAVA, "Java Source")
        }
        if ((extensions["ts"] ?: 0) > 0) {
            return Triple(ProjectLanguage.TYPESCRIPT, ConversionEngineType.HTML, "TypeScript Web")
        }
        if ((extensions["js"] ?: 0) > 0) {
            return Triple(ProjectLanguage.HTML_CSS_JS, ConversionEngineType.HTML, "JavaScript App")
        }
        return Triple(ProjectLanguage.UNKNOWN, ConversionEngineType.KOTLIN, "Custom Source")
    }

    private fun findEntryPoints(files: List<File>, rootDir: File, language: ProjectLanguage): List<String> {
        val rootPath = rootDir.canonicalPath
        val candidates = files.filter { f ->
            val name = f.name.lowercase()
            when (language) {
                ProjectLanguage.HTML_CSS_JS, ProjectLanguage.TYPESCRIPT ->
                    name == "index.html" || name == "app.js" || name == "main.ts"
                ProjectLanguage.REACT, ProjectLanguage.VUE, ProjectLanguage.ANGULAR ->
                    name in setOf("index.html", "main.tsx", "main.jsx", "index.tsx", "index.js", "app.tsx", "app.js")
                ProjectLanguage.PYTHON ->
                    name in setOf("main.py", "app.py", "run.py", "__main__.py")
                ProjectLanguage.DART_FLUTTER ->
                    f.canonicalPath.endsWith("lib${File.separator}main.dart") || name == "main.dart"
                ProjectLanguage.CPP_NDK ->
                    name in setOf("cmakelists.txt", "main.cpp", "main.c", "native-lib.cpp")
                ProjectLanguage.KOTLIN, ProjectLanguage.ANDROID_GRADLE ->
                    name == "mainactivity.kt" || (f.extension == "kt" && f.readText().contains("fun main("))
                ProjectLanguage.JAVA ->
                    name == "mainactivity.java" || (f.extension == "java" && f.readText().contains("public static void main"))
                ProjectLanguage.REST_API ->
                    name in setOf("openapi.json", "swagger.json", "endpoints.json", "api.json")
                ProjectLanguage.NODE_JS ->
                    name in setOf("server.js", "index.js", "app.js", "package.json")
                ProjectLanguage.PHP ->
                    name in setOf("index.php", "app.php", "api.php")
                ProjectLanguage.UNKNOWN -> false
            }
        }
        return candidates.map {
            it.canonicalPath.removePrefix(rootPath).trimStart(File.separatorChar).replace(File.separatorChar, '/')
        }.take(6)
    }

    private fun detectRequiredPermissions(files: List<File>): List<String> {
        val perms = linkedSetOf("android.permission.INTERNET")
        for (file in files.take(120)) {
            if (file.length() > 256 * 1024) continue
            val ext = file.extension.lowercase()
            if (ext !in setOf("kt", "java", "js", "ts", "tsx", "jsx", "html", "py", "dart", "xml", "json")) continue
            val content = runCatching { file.readText() }.getOrDefault("")
            if (content.contains("getUserMedia") || content.contains("CameraX") || content.contains("android.hardware.camera")) {
                perms += "android.permission.CAMERA"
            }
            if (content.contains("geolocation") || content.contains("ACCESS_FINE_LOCATION") || content.contains("FusedLocation")) {
                perms += "android.permission.ACCESS_FINE_LOCATION"
            }
        }
        return perms.toList()
    }
}
