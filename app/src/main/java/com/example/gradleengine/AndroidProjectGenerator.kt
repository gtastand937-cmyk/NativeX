package com.example.gradleengine

import com.example.core.model.ConversionConfig
import com.example.core.model.ScreenOrientationOption
import java.io.File

object AndroidProjectGenerator {

    data class GradleScaffoldOptions(
        val useCompose: Boolean = true,
        val useJavaOnly: Boolean = false,
        val useWebViewAssetLoader: Boolean = false,
        val useRetrofitMoshi: Boolean = false,
        val useChaquopyPython: Boolean = false,
        val pythonPackages: List<String> = emptyList(),
        val useNdkCmake: Boolean = false,
        val extraDependencies: List<String> = emptyList()
    )

    fun writeStandardScaffold(
        outputDir: File,
        config: ConversionConfig,
        options: GradleScaffoldOptions
    ): List<String> {
        outputDir.mkdirs()
        val generated = mutableListOf<String>()

        fun writeRel(relPath: String, content: String) {
            val file = File(outputDir, relPath)
            file.parentFile?.mkdirs()
            file.writeText(content.trimStart(), Charsets.UTF_8)
            generated += relPath
        }

        // 1. settings.gradle.kts
        val pluginReposExtra = if (options.useChaquopyPython) {
            """        maven { url = uri("https://chaquo.com/maven") }"""
        } else ""
        writeRel(
            "settings.gradle.kts",
            """
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
$pluginReposExtra
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "${escapeGradleString(config.appName)}"
include(":app")
"""
        )

        // 2. gradle/wrapper/gradle-wrapper.properties
        writeRel(
            "gradle/wrapper/gradle-wrapper.properties",
            """
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-8.11.1-bin.zip
networkTimeout=10000
validateDistributionUrl=true
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
"""
        )

        // 3. gradle.properties
        writeRel(
            "gradle.properties",
            """
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
"""
        )

        // 4. Root build.gradle.kts
        val kotlinPluginLine = if (!options.useJavaOnly) {
            """    id("org.jetbrains.kotlin.android") version "2.1.10" apply false"""
        } else ""
        val composePluginLine = if (options.useCompose && !options.useJavaOnly) {
            """    id("org.jetbrains.kotlin.plugin.compose") version "2.1.10" apply false"""
        } else ""
        val chaquoPluginLine = if (options.useChaquopyPython) {
            """    id("com.chaquo.python") version "16.0.0" apply false"""
        } else ""

        writeRel(
            "build.gradle.kts",
            """
plugins {
    id("com.android.application") version "8.8.2" apply false
$kotlinPluginLine
$composePluginLine
$chaquoPluginLine
}
"""
        )

        // 5. app/proguard-rules.pro
        writeRel(
            "app/proguard-rules.pro",
            """
-keepattributes *Annotation*
-keepclassmembers class * { @retrofit2.http.* <methods>; }
"""
        )

        // 6. app/build.gradle.kts
        writeRel("app/build.gradle.kts", buildAppGradle(config, options))

        // 7. AndroidManifest.xml
        writeRel("app/src/main/AndroidManifest.xml", buildManifest(config))

        // 8. res/values/*
        writeRel(
            "app/src/main/res/values/strings.xml",
            """
<resources>
    <string name="app_name">${escapeXml(config.appName)}</string>
</resources>
"""
        )
        writeRel(
            "app/src/main/res/values/colors.xml",
            """
<resources>
    <color name="ic_launcher_bg">#0D1117</color>
    <color name="brand_primary">#00E5FF</color>
</resources>
"""
        )
        writeRel(
            "app/src/main/res/values/themes.xml",
            """
<resources>
    <style name="Theme.ConvertedApp" parent="android:Theme.Material.NoActionBar" />
</resources>
"""
        )

        // 9. Adaptive Icon
        writeRel(
            "app/src/main/res/drawable/ic_launcher_foreground.xml",
            """
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#00E5FF"
        android:pathData="M54,24 L78,38 L78,70 L54,84 L30,70 L30,38 Z M54,34 L39,43 L39,65 L54,74 L69,65 L69,43 Z" />
    <path
        android:fillColor="#10B981"
        android:pathData="M54,44 L62,54 L54,64 L46,54 Z" />
</vector>
"""
        )
        writeRel(
            "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
            """
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_bg" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
"""
        )
        writeRel(
            "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
            """
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_bg" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
"""
        )

        return generated
    }

    private fun buildAppGradle(config: ConversionConfig, options: GradleScaffoldOptions): String {
        val plugins = buildList {
            add("""    id("com.android.application")""")
            if (!options.useJavaOnly) add("""    id("org.jetbrains.kotlin.android")""")
            if (options.useCompose && !options.useJavaOnly) add("""    id("org.jetbrains.kotlin.plugin.compose")""")
            if (options.useChaquopyPython) add("""    id("com.chaquo.python")""")
        }.joinToString("\n")

        val chaquoBlock = if (options.useChaquopyPython) {
            val pipLines = options.pythonPackages.joinToString("\n") { """                install("${escapeGradleString(it)}")""" }
            """
chaquopy {
    defaultConfig {
        version = "3.11"
        pip {
$pipLines
        }
    }
}
"""
        } else ""

        val ndkConfig = if (options.useNdkCmake) {
            """
        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
            }
        }
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
"""
        } else ""

        val externalBuildBlock = if (options.useNdkCmake) {
            """
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
"""
        } else ""

        val deps = buildList {
            add("""    implementation("androidx.core:core-ktx:1.15.0")""")
            if (options.useCompose && !options.useJavaOnly) {
                add("""    implementation(platform("androidx.compose:compose-bom:2025.02.00"))""")
                add("""    implementation("androidx.activity:activity-compose:1.10.1")""")
                add("""    implementation("androidx.compose.ui:ui")""")
                add("""    implementation("androidx.compose.material3:material3")""")
                add("""    implementation("androidx.compose.material:material-icons-extended")""")
            } else {
                add("""    implementation("androidx.appcompat:appcompat:1.7.0")""")
                add("""    implementation("com.google.android.material:material:1.12.0")""")
            }
            if (options.useWebViewAssetLoader) {
                add("""    implementation("androidx.webkit:webkit:1.12.1")""")
            }
            if (options.useRetrofitMoshi) {
                add("""    implementation("com.squareup.retrofit2:retrofit:2.11.0")""")
                add("""    implementation("com.squareup.retrofit2:converter-gson:2.11.0")""")
                add("""    implementation("com.squareup.okhttp3:okhttp:4.12.0")""")
                add("""    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")""")
            }
            options.extraDependencies.forEach { dep ->
                add("""    implementation("$dep")""")
            }
        }.joinToString("\n")

        val effectiveMinSdk = if (options.useChaquopyPython) maxOf(config.minSdk, 24) else config.minSdk

        return """
plugins {
$plugins
}

android {
    namespace = "${config.packageName}"
    compileSdk = ${config.targetSdk}

    defaultConfig {
        applicationId = "${config.packageName}"
        minSdk = $effectiveMinSdk
        targetSdk = ${config.targetSdk}
        versionCode = ${config.versionCode}
        versionName = "${escapeGradleString(config.versionName)}"
$ndkConfig
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    ${if (!options.useJavaOnly) "kotlinOptions {\n        jvmTarget = \"17\"\n    }" else ""}
    ${if (options.useCompose && !options.useJavaOnly) "buildFeatures {\n        compose = true\n    }" else ""}
$externalBuildBlock
}
$chaquoBlock
dependencies {
$deps
}
"""
    }

    private fun buildManifest(config: ConversionConfig): String {
        val permissions = linkedSetOf<String>()
        if (config.internetPermission) permissions += "android.permission.INTERNET"
        if (config.cameraPermission) permissions += "android.permission.CAMERA"
        if (config.locationPermission) permissions += "android.permission.ACCESS_FINE_LOCATION"
        permissions.addAll(config.customPermissions.filter { it.isNotBlank() })

        val permTags = permissions.joinToString("\n") {
            """    <uses-permission android:name="$it" />"""
        }
        val orientationAttr = if (config.orientation != ScreenOrientationOption.UNSPECIFIED) {
            """            android:screenOrientation="${config.orientation.manifestValue}""""
        } else ""

        return """
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

$permTags

    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.ConvertedApp"
        android:usesCleartextTraffic="true">
        <activity
            android:name=".MainActivity"
            android:exported="true"
$orientationAttr>
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
"""
    }

    private fun escapeGradleString(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
