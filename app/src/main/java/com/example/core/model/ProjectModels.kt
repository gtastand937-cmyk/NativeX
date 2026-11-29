package com.example.core.model

enum class ProjectLanguage(val displayName: String, val badge: String) {
    KOTLIN("Kotlin", "KT"),
    JAVA("Java", "JAVA"),
    ANDROID_GRADLE("Android Studio / Gradle", "GRADLE"),
    HTML_CSS_JS("HTML / CSS / JavaScript", "WEB"),
    TYPESCRIPT("TypeScript", "TS"),
    REACT("React / React Native", "REACT"),
    VUE("Vue.js", "VUE"),
    ANGULAR("Angular", "NG"),
    NODE_JS("Node.js", "NODE"),
    PYTHON("Python", "PY"),
    CPP_NDK("C / C++ (NDK)", "C++"),
    DART_FLUTTER("Dart / Flutter", "DART"),
    PHP("PHP", "PHP"),
    REST_API("REST API / OpenAPI", "API"),
    UNKNOWN("Unknown / Custom", "SRC")
}

enum class ConversionEngineType(
    val id: String,
    val title: String,
    val subtitle: String,
    val supportedInputs: String
) {
    ANDROID_NATIVE("android", "Android Gradle Passthrough", "Existing Android Studio & Gradle projects", "build.gradle(.kts), AndroidManifest.xml"),
    KOTLIN("kotlin", "Kotlin Native Engine", "Jetpack Compose & Android SDK generation", ".kt, .kts"),
    JAVA("java", "Java Android Engine", "Compiles Java sources & Activity hosts", ".java, pom.xml"),
    HTML("html", "HTML5 / PWA Engine", "WebViewAssetLoader offline-first bundle", ".html, .css, .js, manifest.json"),
    REACT("react", "React / Web Bundle Engine", "Vite/CRA build + React Native bridge", "package.json, .tsx, .jsx"),
    PYTHON("python", "Python (Chaquopy) Engine", "Bundles CPython runtime & pip packages", ".py, requirements.txt"),
    NATIVE_CPP("native", "C / C++ NDK Engine", "CMake + JNI native shared libraries", ".c, .cpp, .h, CMakeLists.txt"),
    FLUTTER("flutter", "Flutter / Dart Engine", "Flutter SDK Android APK compilation", "pubspec.yaml, .dart"),
    API("api", "REST API Client Engine", "Retrofit + Moshi + Compose client app", "openapi.json, .yaml, endpoints.json"),
    NODE_JS("nodejs", "Node.js Hybrid Engine", "Client UI extraction & API companion", "package.json, server.js, .mjs"),
    PHP("php", "PHP Companion Engine", "Backend bridge & mobile client generator", ".php, composer.json")
}

enum class ScreenOrientationOption(val manifestValue: String, val label: String) {
    UNSPECIFIED("unspecified", "Auto (System)"),
    PORTRAIT("portrait", "Portrait"),
    LANDSCAPE("landscape", "Landscape")
}

enum class BuildOutputFormat(val label: String, val gradleTaskDebug: String, val gradleTaskRelease: String) {
    APK("APK (Installable)", "assembleDebug", "assembleRelease"),
    AAB("AAB (Play Bundle)", "bundleDebug", "bundleRelease")
}

enum class BuildTypeOption(val label: String) {
    DEBUG("Debug"),
    RELEASE("Release")
}

data class ConversionConfig(
    val engine: ConversionEngineType = ConversionEngineType.KOTLIN,
    val appName: String = "Converted App",
    val packageName: String = "com.converted.app",
    val versionName: String = "1.0.0",
    val versionCode: Int = 1,
    val minSdk: Int = 24,
    val targetSdk: Int = 35,
    val themeMode: String = "Material3.Dark",
    val orientation: ScreenOrientationOption = ScreenOrientationOption.UNSPECIFIED,
    val internetPermission: Boolean = true,
    val cameraPermission: Boolean = false,
    val locationPermission: Boolean = false,
    val customPermissions: List<String> = emptyList(),
    val customIconUri: String? = null,
    val buildType: BuildTypeOption = BuildTypeOption.DEBUG,
    val outputFormat: BuildOutputFormat = BuildOutputFormat.APK,
    val signingConfig: SigningConfig = SigningConfig(),
    val apiBaseUrl: String = "",
    val offlineAssetsMode: Boolean = true
)

data class SigningConfig(
    val useCustomKeystore: Boolean = false,
    val keystoreAlias: String = "upload",
    val keystorePassword: String = "",
    val keyPassword: String = "",
    val keystoreBase64: String? = null,
    val signingScheme: String = "v2+v3 (apksigner)"
)

data class DiagnosticIssue(
    val severity: DiagnosticSeverity,
    val code: String,
    val title: String,
    val message: String,
    val suggestion: String,
    val filePath: String? = null
)

enum class DiagnosticSeverity { INFO, WARNING, ERROR }

data class DependencyInfo(
    val name: String,
    val version: String,
    val ecosystem: String,
    val androidEquivalent: String? = null,
    val isSupported: Boolean = true
)

data class ProjectAnalysisResult(
    val detectedLanguage: ProjectLanguage,
    val recommendedEngine: ConversionEngineType,
    val frameworkName: String,
    val entryPoints: List<String>,
    val totalFiles: Int,
    val totalBytes: Long,
    val dependencies: List<DependencyInfo>,
    val missingComponents: List<String>,
    val diagnostics: List<DiagnosticIssue>,
    val detectedPermissions: List<String>,
    val isReadyToConvert: Boolean,
    val summary: String
)

data class ConversionOutput(
    val success: Boolean,
    val generatedRootPath: String,
    val generatedFiles: List<String>,
    val engineUsed: ConversionEngineType,
    val warnings: List<String>,
    val errorMessage: String? = null
)
