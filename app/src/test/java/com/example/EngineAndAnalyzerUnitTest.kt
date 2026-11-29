package com.example

import com.example.apiengine.ApiClientConversionEngine
import com.example.buildlogs.BuildLogParser
import com.example.core.common.PathSanitizer
import com.example.core.model.BuildStage
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ProjectLanguage
import com.example.filemanager.ZipArchiveManager
import com.example.htmlengine.HtmlConversionEngine
import com.example.javaengine.JavaConversionEngine
import com.example.kotlinengine.KotlinConversionEngine
import com.example.nativeengine.NativeCppConversionEngine
import com.example.projectanalyzer.ProjectAnalyzer
import com.example.pythonengine.PythonConversionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EngineAndAnalyzerUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `PathSanitizer rejects Zip-Slip traversal and validates package names`() {
        val root = tempFolder.newFolder("workspace")
        assertThrows(IllegalArgumentException::class.java) {
            PathSanitizer.resolveSafe(root, "../../etc/passwd")
        }
        val safe = PathSanitizer.resolveSafe(root, "src/Main.kt")
        assertTrue(safe.canonicalPath.startsWith(root.canonicalPath))

        assertTrue(PathSanitizer.isValidPackageName("com.example.myapp"))
        assertFalse(PathSanitizer.isValidPackageName("InvalidPackage"))
        assertFalse(PathSanitizer.isValidPackageName("com..bad"))
    }

    @Test
    fun `ZipArchiveManager skips malicious Zip-Slip entries during extraction`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil.txt"))
            zos.write("malicious".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("index.html"))
            zos.write("<h1>Hello</h1>".toByteArray())
            zos.closeEntry()
        }

        val dest = tempFolder.newFolder("extracted")
        val report = ZipArchiveManager.extractZipStream(ByteArrayInputStream(baos.toByteArray()), dest)
        assertEquals(1, report.skippedUnsafeEntries)
        assertTrue(File(dest, "index.html").exists())
        assertFalse(File(dest.parentFile, "evil.txt").exists())
    }

    @Test
    fun `ProjectAnalyzer detects HTML, Python, C++, and Kotlin projects accurately`() {
        val webDir = tempFolder.newFolder("web")
        File(webDir, "index.html").writeText("<html></html>")
        val webRes = ProjectAnalyzer.analyze(webDir)
        assertEquals(ProjectLanguage.HTML_CSS_JS, webRes.detectedLanguage)
        assertEquals(ConversionEngineType.HTML, webRes.recommendedEngine)

        val pyDir = tempFolder.newFolder("py")
        File(pyDir, "main.py").writeText("print('hi')")
        File(pyDir, "requirements.txt").writeText("requests==2.32.0\ntkinter\n")
        val pyRes = ProjectAnalyzer.analyze(pyDir)
        assertEquals(ProjectLanguage.PYTHON, pyRes.detectedLanguage)
        assertEquals(ConversionEngineType.PYTHON, pyRes.recommendedEngine)
        assertTrue(pyRes.dependencies.any { it.name == "requests" && it.isSupported })
        assertTrue(pyRes.dependencies.any { it.name == "tkinter" && !it.isSupported })

        val cppDir = tempFolder.newFolder("cpp")
        File(cppDir, "calc.cpp").writeText("int add(int a, int b) { return a + b; }")
        val cppRes = ProjectAnalyzer.analyze(cppDir)
        assertEquals(ProjectLanguage.CPP_NDK, cppRes.detectedLanguage)
        assertEquals(ConversionEngineType.NATIVE_CPP, cppRes.recommendedEngine)
    }

    @Test
    fun `Conversion engines generate complete Gradle Android project structures`() {
        val cfg = ConversionConfig(appName = "TestApp", packageName = "com.uab.testapp")

        // HTML Engine
        val htmlSrc = tempFolder.newFolder("html_src")
        File(htmlSrc, "index.html").writeText("<h1>Hi</h1>")
        val htmlOut = tempFolder.newFolder("html_out")
        val htmlResult = HtmlConversionEngine().convert(htmlSrc, htmlOut, cfg)
        assertTrue(htmlResult.success)
        assertTrue(File(htmlOut, "settings.gradle.kts").exists())
        assertTrue(File(htmlOut, "app/build.gradle.kts").exists())
        assertTrue(File(htmlOut, "app/src/main/assets/www/index.html").exists())

        // Python Engine
        val pySrc = tempFolder.newFolder("py_src")
        File(pySrc, "main.py").writeText("def run_app(): return 'ok'")
        val pyOut = tempFolder.newFolder("py_out")
        val pyResult = PythonConversionEngine().convert(pySrc, pyOut, cfg)
        assertTrue(pyResult.success)
        assertTrue(File(pyOut, "app/src/main/python/main.py").exists())
        assertTrue(File(pyOut, "app/build.gradle.kts").readText().contains("com.chaquo.python"))

        // C++ NDK Engine
        val cppSrc = tempFolder.newFolder("cpp_src")
        File(cppSrc, "lib.cpp").writeText("int f() { return 42; }")
        val cppOut = tempFolder.newFolder("cpp_out")
        val cppResult = NativeCppConversionEngine().convert(cppSrc, cppOut, cfg)
        assertTrue(cppResult.success)
        assertTrue(File(cppOut, "app/src/main/cpp/CMakeLists.txt").exists())

        // API Engine
        val apiSrc = tempFolder.newFolder("api_src")
        File(apiSrc, "openapi.json").writeText("""{"paths":{"/items":{"get":{"summary":"Items"}}}}""")
        val apiOut = tempFolder.newFolder("api_out")
        val apiResult = ApiClientConversionEngine().convert(apiSrc, apiOut, cfg)
        assertTrue(apiResult.success)
        assertTrue(File(apiOut, "app/src/main/java/com/uab/testapp/ApiService.kt").exists())

        // Java & Kotlin Engines
        val javaSrc = tempFolder.newFolder("java_src")
        File(javaSrc, "Hello.java").writeText("public class Hello { public static void main(String[] a) {} }")
        val javaOut = tempFolder.newFolder("java_out")
        assertTrue(JavaConversionEngine().convert(javaSrc, javaOut, cfg).success)

        val ktSrc = tempFolder.newFolder("kt_src")
        File(ktSrc, "App.kt").writeText("fun main() { println(\"hi\") }")
        val ktOut = tempFolder.newFolder("kt_out")
        assertTrue(KotlinConversionEngine().convert(ktSrc, ktOut, cfg).success)
    }

    @Test
    fun `BuildLogParser classifies Gradle stages and diagnoses errors`() {
        val line = BuildLogParser.classifyLine("> Task :app:compileDebugKotlin", BuildStage.GRADLE_CONFIGURATION)
        assertEquals(BuildStage.KOTLIN_COMPILATION, line.stage)

        val diag = BuildLogParser.diagnoseFailure("Execution failed: Could not resolve com.example:missing:1.0")
        assertEquals("Missing Dependencies", diag.category)
    }
}
