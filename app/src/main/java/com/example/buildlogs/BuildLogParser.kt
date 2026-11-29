package com.example.buildlogs

import com.example.core.model.BuildDiagnosis
import com.example.core.model.BuildLogLine
import com.example.core.model.BuildStage
import com.example.core.model.LogLevel

object BuildLogParser {

    fun classifyLine(line: String, currentStage: BuildStage): BuildLogLine {
        val lower = line.lowercase()
        val level = when {
            lower.contains("error:") || lower.contains("failure:") || lower.contains("exception") || lower.contains("execution failed") -> LogLevel.ERROR
            lower.contains("warning:") || lower.startsWith("w:") -> LogLevel.WARN
            line.startsWith("> Task ") || line.startsWith("$ ") || line.startsWith("[uab]") -> LogLevel.COMMAND
            else -> LogLevel.INFO
        }

        val detectedStage = when {
            lower.contains("analyzing project") || lower.contains("uab-prebuild") -> BuildStage.IMPORT_ANALYSIS
            lower.contains("npm install") || lower.contains("resolving dependencies") || lower.contains(":app:prebuild") -> BuildStage.DEPENDENCY_RESOLUTION
            lower.contains("configuring") || lower.contains("configure project") -> BuildStage.GRADLE_CONFIGURATION
            lower.contains("compiledebugjava") || lower.contains("compilereleasejava") -> BuildStage.JAVA_COMPILATION
            lower.contains("compiledebugkotlin") || lower.contains("compilereleasekotlin") -> BuildStage.KOTLIN_COMPILATION
            lower.contains("buildcmake") || lower.contains("externalnativebuild") || lower.contains("ndk") -> BuildStage.NATIVE_COMPILATION
            lower.contains("processdebugresources") || lower.contains("processreleaseresources") || lower.contains("aapt2") -> BuildStage.RESOURCE_PROCESSING
            lower.contains("dexbuilder") || lower.contains("package") || lower.contains("minify") || lower.contains("r8") || lower.contains("bundle") -> BuildStage.APK_PACKAGING
            lower.contains("apksigner") || lower.contains("zipalign") || lower.contains("signing") -> BuildStage.APK_SIGNING
            lower.contains("build successful") || lower.contains("[uab] artifact ready") -> BuildStage.COMPLETED
            else -> currentStage
        }

        return BuildLogLine(
            stage = detectedStage,
            level = level,
            message = line
        )
    }

    fun diagnoseFailure(logDump: String): BuildDiagnosis {
        val lower = logDump.lowercase()
        return when {
            lower.contains("failed to connect") || lower.contains("connectexception") || lower.contains("unknownhostexception") || lower.contains("timeout") ->
                BuildDiagnosis(
                    category = "Build Server Connection Failure",
                    explanation = "Could not reach the configured Remote Gradle Build Server.",
                    suggestedFix = "Open Settings, verify the Remote Build Server URL (e.g., http://10.0.2.2:8787 for emulator or your host LAN IP), confirm the Docker/Node server is running, and tap Test Connection."
                )
            lower.contains("401") || lower.contains("403") || lower.contains("unauthorized") ->
                BuildDiagnosis(
                    category = "Authentication Error",
                    explanation = "The Remote Build Server rejected the API Bearer token.",
                    suggestedFix = "Check BUILD_SERVER_TOKEN in your build-server .env and paste the matching token in Settings."
                )
            lower.contains("could not resolve") || lower.contains("could not find") ->
                BuildDiagnosis(
                    category = "Missing Dependencies",
                    explanation = "Gradle or npm could not resolve a declared library dependency.",
                    suggestedFix = "Check dependency versions in app/build.gradle.kts or package.json, ensure the build server has internet access, and rebuild."
                )
            lower.contains("sdk location not found") || lower.contains("failed to install the following android sdk") ->
                BuildDiagnosis(
                    category = "Missing Android SDK Component",
                    explanation = "The build server is missing the requested compileSdk platform or Build-Tools version.",
                    suggestedFix = "Verify targetSdk/compileSdk in Conversion Settings matches an installed SDK platform on the build server (e.g. API 35/36)."
                )
            lower.contains("androidmanifest.xml") || lower.contains("manifest merger failed") ->
                BuildDiagnosis(
                    category = "Invalid Android Manifest",
                    explanation = "AAPT2 or the Manifest Merger found conflicting or invalid XML attributes in AndroidManifest.xml.",
                    suggestedFix = "Open app/src/main/AndroidManifest.xml in File Manager, verify package/activity declarations, and re-run Convert."
                )
            lower.contains("aapt") || lower.contains("resource compilation failed") || lower.contains("res/") ->
                BuildDiagnosis(
                    category = "Resource Processing Error (AAPT2)",
                    explanation = "An XML layout, string, color, or drawable asset failed AAPT2 compilation.",
                    suggestedFix = "Verify resource filenames are lowercase [a-z0-9_.] and check XML syntax in app/src/main/res/."
                )
            lower.contains("cmake") || lower.contains("ndk") || lower.contains("clang") || lower.contains("ld: error") ->
                BuildDiagnosis(
                    category = "Native C/C++ Compilation Error",
                    explanation = "CMake or Clang failed while compiling native JNI sources.",
                    suggestedFix = "Inspect CMakeLists.txt and C/C++ source headers in app/src/main/cpp/ and ensure NDK is installed on the build server."
                )
            lower.contains("apksigner") || lower.contains("keystore") || lower.contains("pkcs12") ->
                BuildDiagnosis(
                    category = "APK Signing Error",
                    explanation = "apksigner could not sign the APK with the provided keystore or password.",
                    suggestedFix = "Check your Release keystore alias and passwords in Settings / Conversion Config, or switch to Debug build type."
                )
            lower.contains("error:") || lower.contains("unresolved reference") ->
                BuildDiagnosis(
                    category = "Source Compilation Failure",
                    explanation = "javac or kotlinc reported a syntax, import, or type error in the source code.",
                    suggestedFix = "Inspect the highlighted error line in Build Logs, edit the source file in File Manager, re-convert, and rebuild."
                )
            else ->
                BuildDiagnosis(
                    category = "Gradle Build Error",
                    explanation = "Gradle exited with a non-zero status code during project compilation.",
                    suggestedFix = "Review the full Gradle output above, run Clean Project, and retry the build."
                )
        }
    }
}
