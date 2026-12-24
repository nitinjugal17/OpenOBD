# GitHub Workflow & Release How-To Guide

This guide covers building OpenOBD AI locally, running the full test suite, configuring GitHub Actions CI/CD, pushing changes safely, and cutting signed releases.

---

## 1. Local Development Setup

### Prerequisites
- **JDK 21** (required by Robolectric 4.16.1 running Android SDK 36 unit tests; APK bytecode targets Java 11 for `minSdk = 24`)
- **Android SDK** with:
  - `platforms;android-37.0`
  - `platforms;android-36`
  - `build-tools;36.0.0`
  - `platform-tools`
- **No `google-services.json` or `.env` required** to build and test locally (`googleServices.missing.passthrough=true` and `MissingGoogleServicesStrategy.WARN`).

### Step 1: Clone the repository
```bash
git clone https://github.com/nitinjugal17/OpenOBD.git
cd OpenOBD
```

### Step 2: Generate a local gitignored `debug.keystore`
`app/build.gradle.kts` uses `${rootDir}/debug.keystore` for debug signing (already listed in `.gitignore`). Generate one once locally:

**Linux / macOS:**
```bash
keytool -genkeypair -v \
  -keystore debug.keystore \
  -storepass android \
  -alias androiddebugkey \
  -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

**Windows (PowerShell):**
```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v `
  -keystore debug.keystore `
  -storepass android `
  -alias androiddebugkey `
  -keypass android `
  -keyalg RSA -keysize 2048 -validity 10000 `
  -dname "CN=Android Debug,O=Android,C=US"
```

### Step 3: Build, Test & Lint
```bash
# Linux / macOS
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug

# Windows (PowerShell / CMD)
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

> **Tip (Windows):** If `JAVA_HOME` points to JDK 17, pass `-Dorg.gradle.java.home="D:\tools\jdk-21"` (or your JDK 21 path) to Gradle so Robolectric SDK 36 tests run on Java 21.

### Step 4: Install on a Connected Device or Emulator
```bash
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.aistudio.openobdai.krxmzp/com.example.MainActivity
```

To test without a car: open **Scanner** → choose a fault scenario → tap **Launch Simulator**.

---

## 2. Optional API Keys & AI Setup

Do **not** commit real API keys into `.env` or source files.
- **In-app (recommended):** Open **Settings** → **Cloud AI Engine** → enter your Gemini or OpenAI-Compatible API key. Keys are stored on-device with AES-256-GCM `EncryptedSharedPreferences`, isolated per provider, and excluded from cloud backups.
- **Offline mode:** Copy a MediaPipe-compatible quantized Gemma `.task` or `.bin` model to Downloads (or `adb push model.task /sdcard/Download/`) and select **Import .bin / .task** in **Settings**.

---

## 3. GitHub Actions CI & Secrets Setup

Two workflows live under `.github/workflows/`:

| Workflow | Trigger | What it does |
| --- | --- | --- |
| [`android-ci.yml`](../.github/workflows/android-ci.yml) | Push / PR to `main`, manual dispatch | Sets up JDK 21 + SDK 37, creates ephemeral `debug.keystore`, runs unit tests, builds debug APK, runs Lint, uploads APK + HTML reports as artifacts |
| [`android-release.yml`](../.github/workflows/android-release.yml) | Tag push `v*.*.*`, manual dispatch | Decodes signing keystore from GitHub Secrets, runs unit tests, builds signed release APK & AAB, and publishes a GitHub Release with auto-generated notes |

### Configuring Release Signing Secrets
1. Create an upload keystore (keep it safe, **never commit it**):
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks \
     -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Base64-encode the keystore:
   - **Linux / macOS:** `base64 -w 0 my-upload-key.jks`
   - **Windows PowerShell:** `[Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks")) | Set-Clipboard`
3. In GitHub → **Settings → Secrets and variables → Actions → New repository secret**, add:
   - `KEYSTORE_BASE64`: the single-line base64 string from step 2
   - `STORE_PASSWORD`: keystore password
   - `KEY_PASSWORD`: `upload` key password

---

## 4. Pushing Changes & Cutting a Release

### Normal Feature / Bugfix PR Flow
```bash
git checkout -b fix/my-improvement
# Make changes, run ./gradlew :app:testDebugUnitTest :app:assembleDebug
git status
git add -A
git commit -m "fix(obd): describe change concisely"
git push -u origin fix/my-improvement
```
Then open a Pull Request on GitHub using the PR template and wait for the **Android CI** check to pass before merging to `main`.

### Publishing a Versioned Release
1. Update `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Commit and push to `main`.
3. Tag and push the release:
   ```bash
   git tag -a v1.0.1 -m "Release v1.0.1"
   git push origin v1.0.1
   ```
4. **Android Release** runs automatically, attaches the signed `.apk` and `.aab` to the GitHub Release page, and generates release notes from merged commits/PRs.

---

## 5. Pre-Push Security Checklist
- [ ] `git status` shows no `.env`, `debug.keystore`, `*.jks`, or `local.properties`
- [ ] No hardcoded API keys or VINs in logs, tests, or screenshots
- [ ] Unit tests and Lint reports reviewed locally or in Actions artifacts
