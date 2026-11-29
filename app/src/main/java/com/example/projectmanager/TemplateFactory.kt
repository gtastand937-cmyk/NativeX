package com.example.projectmanager

import com.example.core.model.ConversionEngineType
import java.io.File

enum class ProjectTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val engine: ConversionEngineType
) {
    KOTLIN_COMPOSE("kotlin_compose", "Kotlin Jetpack Compose", "Modern Material 3 Android app in Kotlin", ConversionEngineType.KOTLIN),
    HTML5_PWA("html5_pwa", "HTML5 / CSS / JS App", "Offline-capable interactive web app", ConversionEngineType.HTML),
    JAVA_ANDROID("java_android", "Java Android App", "Java source with AppCompatActivity", ConversionEngineType.JAVA),
    PYTHON_CHAQUOPY("python_chaquopy", "Python Script (Chaquopy)", "Python 3.11 module bundled natively", ConversionEngineType.PYTHON),
    CPP_NDK("cpp_ndk", "C++ Android NDK", "CMake native C++ JNI shared library", ConversionEngineType.NATIVE_CPP),
    REST_API_CLIENT("rest_api", "OpenAPI REST Client", "Retrofit API client from OpenAPI JSON", ConversionEngineType.API),
    REACT_VITE("react_vite", "React + Vite Project", "React TypeScript bundle with package.json", ConversionEngineType.REACT),
    FLUTTER_DART("flutter_dart", "Flutter / Dart App", "Cross-platform Dart Material app", ConversionEngineType.FLUTTER)
}

object TemplateFactory {
    fun populateTemplate(template: ProjectTemplate, destDir: File, appName: String) {
        destDir.mkdirs()
        when (template) {
            ProjectTemplate.KOTLIN_COMPOSE -> {
                File(destDir, "MainActivity.kt").writeText(
                    """
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var count by remember { mutableIntStateOf(0) }
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("$appName", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { count++ }) {
                            Text("Clicks: ${'$'}count")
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
            }

            ProjectTemplate.HTML5_PWA -> {
                File(destDir, "index.html").writeText(
                    """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$appName</title>
  <link rel="stylesheet" href="style.css" />
</head>
<body>
  <main class="card">
    <h1>$appName</h1>
    <p id="status">Running offline via WebViewAssetLoader</p>
    <button id="btn">Tap Counter: 0</button>
  </main>
  <script src="app.js"></script>
</body>
</html>
""".trimStart(),
                    Charsets.UTF_8
                )
                File(destDir, "style.css").writeText(
                    """
body { margin: 0; font-family: system-ui, sans-serif; background: #0b0f14; color: #e6edf3; display: grid; place-items: center; min-height: 100vh; }
.card { background: #17202c; padding: 28px; border-radius: 16px; border: 1px solid #2d3c4e; text-align: center; max-width: 340px; }
button { background: #00e5ff; color: #002026; border: none; padding: 12px 20px; border-radius: 10px; font-weight: 700; cursor: pointer; }
""".trimStart(),
                    Charsets.UTF_8
                )
                File(destDir, "app.js").writeText(
                    """
let count = 0;
const btn = document.getElementById('btn');
btn.addEventListener('click', () => {
  count++;
  btn.textContent = 'Tap Counter: ' + count;
});
""".trimStart(),
                    Charsets.UTF_8
                )
            }

            ProjectTemplate.JAVA_ANDROID -> {
                File(destDir, "AppEntry.java").writeText(
                    """
public class AppEntry {
    public static void main(String[] args) {
        System.out.println("Hello from $appName (Java Engine)");
        System.out.println("2 + 2 = " + (2 + 2));
    }
}
""".trimStart(),
                    Charsets.UTF_8
                )
            }

            ProjectTemplate.PYTHON_CHAQUOPY -> {
                File(destDir, "requirements.txt").writeText("# Add pip packages below\n", Charsets.UTF_8)
                File(destDir, "main.py").writeText(
                    """
import platform

def run_app():
    return f"$appName running CPython {platform.python_version()} natively on Android!"
""".trimStart(),
                    Charsets.UTF_8
                )
            }

            ProjectTemplate.CPP_NDK -> {
                File(destDir, "math_engine.cpp").writeText(
                    """
int compute_checksum(int a, int b) {
    return (a * 31) + b;
}
""".trimStart(),
                    Charsets.UTF_8
                )
            }

            ProjectTemplate.REST_API_CLIENT -> {
                File(destDir, "openapi.json").writeText(
                    """
{
  "openapi": "3.0.0",
  "info": { "title": "$appName", "version": "1.0.0" },
  "servers": [{ "url": "https://jsonplaceholder.typicode.com" }],
  "paths": {
    "/posts/1": { "get": { "summary": "Fetch sample post #1" } },
    "/users": { "get": { "summary": "List directory users" } }
  }
}
""".trimStart(),
                    Charsets.UTF_8
                )
            }

            ProjectTemplate.REACT_VITE -> {
                File(destDir, "package.json").writeText(
                    """
{
  "name": "uab-react-app",
  "private": true,
  "version": "1.0.0",
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vite build"
  },
  "dependencies": {
    "react": "^18.3.1",
    "react-dom": "^18.3.1"
  },
  "devDependencies": {
    "@vitejs/plugin-react": "^4.3.4",
    "vite": "^6.0.0"
  }
}
""".trimStart(),
                    Charsets.UTF_8
                )
                File(destDir, "index.html").writeText(
                    """
<!doctype html>
<html>
  <head><meta charset="UTF-8" /><meta name="viewport" content="width=device-width, initial-scale=1.0" /><title>$appName</title></head>
  <body><div id="root"></div><script type="module" src="/src/main.jsx"></script></body>
</html>
""".trimStart(),
                    Charsets.UTF_8
                )
                File(destDir, "vite.config.js").writeText(
                    """
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
export default defineConfig({ plugins: [react()], base: './' })
""".trimStart(),
                    Charsets.UTF_8
                )
                File(destDir, "src").mkdirs()
                File(destDir, "src/main.jsx").writeText(
                    """
import React, { useState } from 'react'
import { createRoot } from 'react-dom/client'

function App() {
  const [n, setN] = useState(0)
  return (
    <div style={{ padding: 24, fontFamily: 'sans-serif', background: '#0b0f14', color: '#fff', minHeight: '100vh' }}>
      <h1>$appName</h1>
      <button onClick={() => setN(n + 1)}>Count: {n}</button>
    </div>
  )
}
createRoot(document.getElementById('root')).render(<App />)
""".trimStart(),
                    Charsets.UTF_8
                )
            }

            ProjectTemplate.FLUTTER_DART -> {
                File(destDir, "pubspec.yaml").writeText(
                    """
name: uab_flutter_app
description: $appName
version: 1.0.0+1
environment:
  sdk: '>=3.3.0 <4.0.0'
dependencies:
  flutter:
    sdk: flutter
flutter:
  uses-material-design: true
""".trimStart(),
                    Charsets.UTF_8
                )
                File(destDir, "lib").mkdirs()
                File(destDir, "lib/main.dart").writeText(
                    """
import 'package:flutter/material.dart';

void main() => runApp(const MyApp());

class MyApp extends StatelessWidget {
  const MyApp({super.key});
  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      theme: ThemeData.dark(useMaterial3: true),
      home: Scaffold(
        appBar: AppBar(title: const Text('$appName')),
        body: const Center(child: Text('Compiled with Flutter & Gradle')),
      ),
    );
  }
}
""".trimStart(),
                    Charsets.UTF_8
                )
            }
        }
    }
}
