package com.example.javaengine

import com.example.conversionengine.ConversionEngine
import com.example.core.model.ConversionConfig
import com.example.core.model.ConversionEngineType
import com.example.core.model.ConversionOutput
import com.example.gradleengine.AndroidProjectGenerator
import java.io.File

class JavaConversionEngine : ConversionEngine {
    override val type: ConversionEngineType = ConversionEngineType.JAVA

    override fun validate(sourceDir: File, config: ConversionConfig): List<String> {
        val warnings = mutableListOf<String>()
        val javaFiles = sourceDir.walkTopDown().filter { it.isFile && it.extension.lowercase() == "java" }.toList()
        if (javaFiles.isEmpty()) {
            warnings += "No .java source files found; a starter MainActivity.java will be generated."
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
                useJavaOnly = true
            )
        ).toMutableList()

        val pkgPath = config.packageName.replace('.', '/')
        val javaDestRoot = File(outputDir, "app/src/main/java/$pkgPath").apply { mkdirs() }
        val javaFiles = sourceDir.walkTopDown().filter { it.isFile && it.extension.lowercase() == "java" }.toList()

        var hasMainActivity = false
        var mainClassEntry: String? = null

        for (file in javaFiles) {
            val content = file.readText()
            if (content.contains("extends Activity") || content.contains("extends AppCompatActivity")) {
                if (file.name == "MainActivity.java") hasMainActivity = true
            }
            if (content.contains("public static void main")) {
                mainClassEntry = file.nameWithoutExtension
            }
            val rewritten = rewritePackage(content, config.packageName)
            val target = File(javaDestRoot, file.name)
            target.writeText(rewritten, Charsets.UTF_8)
            generated += "app/src/main/java/$pkgPath/${file.name}"
        }

        if (!hasMainActivity) {
            val entryInvocation = if (mainClassEntry != null) {
                """
                try {
                    java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                    java.io.PrintStream oldOut = System.out;
                    System.setOut(new java.io.PrintStream(baos));
                    $mainClassEntry.main(new String[]{});
                    System.setOut(oldOut);
                    output.setText(baos.toString());
                } catch (Throwable t) {
                    output.setText("Runtime error: " + t.getMessage());
                }
                """.trimIndent()
            } else {
                """output.setText("${config.appName} Java Android App Ready.");"""
            }

            val activityFile = File(javaDestRoot, "MainActivity.java")
            activityFile.writeText(
                """
package ${config.packageName};

import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        TextView output = new TextView(this);
        output.setPadding(48, 64, 48, 64);
        output.setTextSize(15f);
        output.setTypeface(android.graphics.Typeface.MONOSPACE);
        scroll.addView(output);
        setContentView(scroll);
        $entryInvocation
    }
}
""".trimStart(),
                Charsets.UTF_8
            )
            generated += "app/src/main/java/$pkgPath/MainActivity.java"
        }

        return ConversionOutput(
            success = true,
            generatedRootPath = outputDir.absolutePath,
            generatedFiles = generated,
            engineUsed = type,
            warnings = warnings
        )
    }

    private fun rewritePackage(code: String, targetPackage: String): String {
        val pkgRegex = Regex("""^\s*package\s+[a-zA-Z0-9_.]+\s*;""", RegexOption.MULTILINE)
        return if (pkgRegex.containsMatchIn(code)) {
            code.replaceFirst(pkgRegex, "package $targetPackage;")
        } else {
            "package $targetPackage;\n\n$code"
        }
    }
}
