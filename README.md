# Universal APK Builder

**Convert Almost Any Supported Source Code or Project into a Real, Installable Android APK.**

## Architecture

1. **Android Client (`app/`)** — Built with Kotlin, Jetpack Compose (Material 3), Room, DataStore, Navigation Compose, Retrofit/OkHttp, and Storage Access Framework (SAF).
   - **File Manager (`filemanager/`)**: Imports individual files, multiple files, complete folders (`OpenDocumentTree`), and ZIP archives (with Zip-Slip and Zip-bomb protection), edits source code with monospace editor, searches, renames, copies, moves, and exports full Android Studio project ZIPs.
   - **Project Analyzer (`projectanalyzer/`, `dependencymanager/`)**: Automatically detects language, framework, entry points, npm/pip/pub/Maven/Composer/CMake dependencies, permissions, and missing components.
   - **Multi-Engine Conversion System (`conversionengine/`, `htmlengine/`, `javaengine/`, `kotlinengine/`, `reactengine/`, `pythonengine/`, `nativeengine/`, `flutterengine/`, `apiengine/`, `nodejsengine/`, `phpengine/`)**: Generates real, buildable Android Gradle Kotlin DSL projects (`gradleengine/AndroidProjectGenerator.kt`).
   - **Build Dashboard & APK Manager (`apkbuilder/`, `apksigner/`, `buildlogs/`)**: Submits converted projects to the Remote Gradle Build Server, streams real compiler logs, diagnoses failures, verifies downloaded APKs via `PackageManager` + SHA-256, and launches Android's confirmation-gated package installer via `FileProvider`.

2. **Remote Gradle Build Server (`build-server/`)** — Containerized Node.js + OpenJDK 17 + Android SDK 35 + Build-Tools (`aapt2`, `d8`, `zipalign`, `apksigner`) + Android NDK + CMake + Gradle 8.11.1 + Python 3 + Node.js 20.
   - See `build-server/README.md` for Docker setup and connection instructions.

## Running Tests

```bash
# Android Unit & Robolectric Tests
gradle :app:testDebugUnitTest

# Remote Build Server Tests
cd build-server && npm test
```
