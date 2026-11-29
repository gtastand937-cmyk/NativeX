# Universal APK Builder — Remote Build Server

This server performs **real Android compilation** using OpenJDK 17, Gradle 8.11.1, Android SDK Platform 35, Build-Tools (`aapt2`, `d8`, `zipalign`, `apksigner`), Android NDK, CMake, Node.js, and Python 3.

## Quick Start (Docker — Recommended)

```bash
cd build-server
export BUILD_SERVER_TOKEN="replace-with-strong-random-token"
docker compose up --build -d
```

Verify health:

```bash
curl -H "Authorization: Bearer $BUILD_SERVER_TOKEN" http://localhost:8787/api/v1/health
```

## Connect from the Android App

1. Open **Universal APK Builder** -> **Settings**.
2. Set **Server Base URL**:
   - Android Emulator: `http://10.0.2.2:8787`
   - Physical device on same Wi-Fi: `http://<YOUR_MACHINE_LAN_IP>:8787` (or HTTPS reverse proxy URL).
3. Paste your `BUILD_SERVER_TOKEN` into **Bearer API Token**.
4. Tap **Save & Connect**.

## API Endpoints

- `GET /api/v1/health` — Returns installed Gradle, SDK, NDK, Flutter, Python, and Node toolchain status.
- `POST /api/v1/builds` — Multipart upload (`project` ZIP + `metadata` JSON) queueing a real isolated build.
- `GET /api/v1/builds/:id?fromLine=0` — Polls stage, progress, and incremental compiler stdout/stderr logs.
- `POST /api/v1/builds/:id/cancel` — Terminates the running Gradle/Flutter process cleanly.
- `GET /api/v1/builds/:id/artifact` — Downloads the signed `.apk` or `.aab` binary.
