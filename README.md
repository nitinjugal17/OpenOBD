<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="OpenOBD AI Icon" width="108" />

# OpenOBD AI

**Motorsport-grade Android OBD-II diagnostics, live telemetry, performance suites, workshop hardware tools, and dual-mode AI repair guidance.**

[![Android CI](https://github.com/nitinjugal17/OpenOBD/actions/workflows/android-ci.yml/badge.svg)](https://github.com/nitinjugal17/OpenOBD/actions/workflows/android-ci.yml)
![Platform](https://img.shields.io/badge/Platform-Android%207.0%20–%2017%20(API%2024–37)-10D88A?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-00D1FF?style=flat-square&logo=jetpackcompose&logoColor=white)
![Tests](https://img.shields.io/badge/Unit%20Tests-176%20passing-10D88A?style=flat-square)
![Lint](https://img.shields.io/badge/Android%20Lint-0%20errors-10D88A?style=flat-square)

[Features](#-feature-suite) · [Screenshots](#-screenshots) · [Architecture](#-architecture) · [Quick Start](#-quick-start) · [Specs](#-documentation) · [GitHub CI & Releases](#-github-ci--releases)

<br />

<img src="docs/screenshots/12_tablet_dashboard.png" alt="OpenOBD AI Tablet One-Screen Telemetry Dashboard" width="94%" />

<sub><i>Adaptive tablet workspace (2000×1200) running the built-in Virtual ELM327 v1.5 Simulator — NavigationRail, live anomaly alert bar, RPM arc gauge, 60s rolling trends, live WHP/torque curve, 10 sparkline sensor tiles, and 10-tool quick-launch dock.</i></sub>

</div>

---

## ⚡ Why OpenOBD AI?

Most OBD-II apps stop at basic code reading. **OpenOBD AI** combines a hardware-tested multi-protocol ELM327/UDS stack, deterministic anomaly detection, motorsport timing & virtual dyno tools, workshop companion hardware (battery, TPMS, multi-mic acoustics, wiring schematics), **offline technical manual RAG**, and **dual-mode Cloud + On-Device Gemma AI** — all inside a single zero-clutter dark obsidian cockpit with a built-in **hex-accurate ELM327 simulator** so you can explore every workflow before plugging into a car.

---

## 🧰 Feature Suite

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🔌 Multi-Protocol Discovery & ECUs</h3>
      <ul>
        <li><strong>BLE GATT, Classic SPP & Wi-Fi TCP</strong> — auto-tags KONNWEI, KDIAG, ELM327, V-LINK, VEEPEAK & CARISTA adapters (15 s battery-safe BLE timeout).</li>
        <li><strong>Virtual ELM327 v1.5 Simulator</strong> — genuine hex frames for Lean Leak, Overheat, Thermostat Open, Weak Alternator, Idle Misfire, MAF Fault & Diesel DPF Soot scenarios.</li>
        <li><strong>Full-Vehicle Multi-ECU Scan</strong> — sweeps ECM, TCM, ABS/ESP, SRS, EPS, HVAC, BMS, BCM & IPC via Modes <code>03/07/0A</code> and UDS <code>0x19 02 09</code> with health scoring.</li>
        <li><strong>All-Units Sensor Decoder</strong> — queries Mode 01 pages <code>0100–01C0</code> + read-only UDS <code>0x22</code> DIDs, surfacing raw undecoded hex candidates.</li>
        <li><strong>Offline DTC Database</strong> — 180 searchable SAE J2012 & OEM P1xxx codes across 12 makes with code-anatomy decoder & bookmarks.</li>
        <li><strong>Diesel DPF & Regen Suite</strong> — soot load, oil ash vs. 70 g limit, ΔP, inlet/outlet EGT, AdBlue %, safety-locked stationary regen & adaptation reset.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🏎️ Live Telemetry & Performance</h3>
      <ul>
        <li><strong>Customizable Live Dashboard</strong> — Street / Track / Fuel Trim / Thermal / Eco presets, Sport / Carbon / Retro / Neon skins, shift lights & redline editor.</li>
        <li><strong>Adaptive Phone & Tablet Layouts</strong> — bottom <code>NavigationBar</code> on phones; side <code>NavigationRail</code> + multi-panel one-screen dashboard on tablets (≥ 600 dp).</li>
        <li><strong>One-Window Drive Cockpit</strong> — live RPM/speed, WHP/Nm, eco score, color-coded fuel trim warnings, G-force friction circle, TPMS, EGT & DPF strip.</li>
        <li><strong>Virtual & Simulated Drum Dyno</strong> — real-time MAF/RPM & BMEP torque curves, SAE J1349 correction, CSV export & vector US Letter PDF dyno sheets.</li>
        <li><strong>GPS + OBD Drag Timing</strong> — up to 10 Hz GNSS fusion, 1-ft rollout, slope %, 0–60/100 km/h, 60 ft, 1/8 mi & 1/4 mi slips + JSON/CSV export.</li>
        <li><strong>G-Force & EGT Monitors</strong> — linear accelerometer friction circle, peak polygon envelope, exhaust thermal arc & oscilloscope trend charts.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🔧 Workshop Hardware & NVH Tools</h3>
      <ul>
        <li><strong>Battery & Alternator Tester</strong> — KONNWEI BK/KW, BM2/BM6, ESP32/INA226 open-HW, BLE BAS (<code>0x180F</code>), OBD <code>ATRV+0142</code> feed & bench demo.</li>
        <li><strong>Full Electrical Diagnostics</strong> — temp-compensated SOC/SOH/CCA, internal resistance, cranking sag, diode ripple, parasitic draw, cable drop & BMS checklist.</li>
        <li><strong>TPMS & Load Calculator</strong> — passive BLE advertisement decoding, GATT receivers, OBD UDS probe, wheel swap & weight/temp PSI guidance.</li>
        <li><strong>Multi-Mic Acoustic / NVH Map</strong> — parallel built-in, BT wireless & USB mic capture with 512-pt Radix-2 FFT across 7 diagnostic bands & 8 vehicle zones.</li>
        <li><strong>Wiring Diagrams & Continuity</strong> — Wikimedia Commons CC schematic search, local photo import, pinch-zoom viewer & guided DMM continuity tests.</li>
        <li><strong>Audio & Haptic Telemetry Alerts</strong> — custom overheat, boost, RPM & voltage alarm thresholds with tone styles and tactile waveforms.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🧠 Dual-Mode AI, RAG & Pro Suite</h3>
      <ul>
        <li><strong>Cloud AI (Gemini & OpenAI-Compatible)</strong> — multimodal broken-part photo ID, replacement part suggestions & live <code>google_search</code> grounding for OEM/NHTSA/SAE portals.</li>
        <li><strong>100% Offline MediaPipe Gemma</strong> — sideload <code>.task</code>/<code>.bin</code> models via SAF with ABI/RAM/thermal probes, GPU→CPU fallback & safe memory unloading.</li>
        <li><strong>Technical Manual RAG</strong> — import PDF (≤ 250 pp), TXT, MD & CSV manuals with zero broad storage permissions and page-level citations.</li>
        <li><strong>Safe ECU Terminal & Flash Guard</strong> — raw AT/OBD/UDS shell with risk hints; real-vehicle writes halted after read-only bootloader probe.</li>
        <li><strong>Pro Engineering Suite</strong> — custom screen builder/recorder, CAN frame sniffer with byte deltas, DoIP (<code>ISO 13400</code>), KWP2000 (<code>ISO 14230</code>) & ZIP-safe <code>ecu.zip</code>/XML import.</li>
        <li><strong>Automation & 15 Languages</strong> — JSON diagnostic plugins, on-device <code>PyCLI</code> sandbox & 15 gettext <code>.po</code> catalogs including Arabic (RTL) & Hindi.</li>
      </ul>
    </td>
  </tr>
</table>

---

## 📱 Screenshots

### Core Diagnostic Flow (Phone · 1080×2400 · Android 16)

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/01_scanner.png" alt="Scanner & Virtual Simulator" /><br />
      <sub><b>Scanner & Simulator</b><br />Multi-protocol discovery</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/02_live_dashboard.png" alt="Live Telemetry Dashboard" /><br />
      <sub><b>Live Telemetry</b><br />Shift lights & RPM gauge</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/03_live_telemetry_scroll.png" alt="Fuel Economy & Eco Score" /><br />
      <sub><b>Fuel Economy</b><br />Burn rate & Eco score</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/08_drive_cockpit.png" alt="One-Window Drive Cockpit" /><br />
      <sub><b>Drive Cockpit</b><br />All-in-one HUD view</sub>
    </td>
  </tr>
</table>

### Performance, Diagnostics & Workshop Tools

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/09_virtual_dyno.png" alt="Virtual Dyno" /><br />
      <sub><b>Virtual Dyno</b><br />Live WHP & torque curves</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/10_dtc_database.png" alt="Offline DTC Database" /><br />
      <sub><b>DTC Database</b><br />180 offline codes · 12 makes</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/11_dpf_monitor.png" alt="Diesel DPF & Ash Monitor" /><br />
      <sub><b>Diesel DPF Suite</b><br />Soot arc, ash & regen lock</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/13_battery_tester.png" alt="Battery & Alternator Tester" /><br />
      <sub><b>Battery Tester</b><br />BLE / OBD / Demo modes</sub>
    </td>
  </tr>
</table>

### AI Mechanic, Manuals & Encrypted Settings

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/04_live_tools.png" alt="Diagnostic Tool Launchers" /><br />
      <sub><b>Motorsport & Tools</b><br />Dyno, Drag, G-G, DLC, EGT</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/05_ai_mechanic.png" alt="AI Mechanic" /><br />
      <sub><b>AI Mechanic</b><br />Manuals + Official Web</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/06_manuals.png" alt="Manuals & Vehicle Profile" /><br />
      <sub><b>Manuals & History</b><br />VIN auto-sync & PDF RAG</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/07_settings.png" alt="Encrypted Settings" /><br />
      <sub><b>Settings</b><br />AES-256 per-provider keys</sub>
    </td>
  </tr>
</table>

---

## 🏗️ Architecture

```mermaid
flowchart LR
    UI["Jetpack Compose UI<br/>5 Tabs + 17 Tool Suites"] --> VM["MainDiagnosticViewModel<br/>StateFlows & Safety Locks"]
    VM --> Domain["Pure Kotlin Domain Engines<br/>OBD · UDS · Anomaly · Dyno<br/>Drag · Battery · TPMS · FFT · RAG"]
    VM --> AI["Dual-Mode AI Router<br/>Gemini REST · OpenAI-Compat<br/>MediaPipe Gemma (Offline)"]
    VM --> Data["Hardware & Persistence<br/>BLE · SPP · Wi-Fi · Sim<br/>Room v4 · AES-256 Prefs"]
    Domain --> Trans["Elm327ProtocolEngine<br/>Mutex-Serialized Bus"]
    Trans --> Data
```

| Layer | Highlights |
| --- | --- |
| **UI** | Material 3 Compose, adaptive `NavigationBar` / `NavigationRail`, `WindowInsets.safeDrawing`, custom Canvas gauges & charts |
| **Domain** | Pure-Kotlin engines covered by 176 JVM & Robolectric unit tests (zero Android coupling inside core math/protocol parsers) |
| **Data** | Room v4 (`openobd_ai.db`), `EncryptedSharedPreferences` with per-provider isolated API keys, SAF/Photo Picker (no broad storage permissions) |
| **Hardware** | BLE GATT (with `GATT_SUCCESS`, stale-callback & indication handling), Classic BT SPP, Wi-Fi TCP, `LocationManager` GPS, `AudioRecord` FFT |

---

## 🚀 Quick Start

### Prerequisites
- **JDK 21** (required for Robolectric 4.16.1 SDK 36 unit tests; APK bytecode targets Java 11 for `minSdk = 24`)
- **Android SDK** with `platforms;android-37.0`, `platforms;android-36`, and `build-tools;36.0.0`

### 1. Clone & create a local debug keystore
```bash
git clone https://github.com/nitinjugal17/OpenOBD.git
cd OpenOBD

keytool -genkeypair -v -keystore debug.keystore \
  -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```
*(Already listed in `.gitignore` — never commit keystores or `.env` files.)*

### 2. Run Tests, Build & Lint
```bash
# macOS / Linux
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug

# Windows (PowerShell / CMD)
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

### 3. Install & Test Without a Car
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.aistudio.openobdai.krxmzp/com.example.MainActivity
```
Inside the app, open **Scanner** → pick any fault scenario → tap **Launch Simulator**.

---

## 🔒 Safety, Privacy & Release Audit Highlights

> [!IMPORTANT]
> **Real-Vehicle Protection**: Raw firmware writes (`UDS 0x34 / 0x36`) are blocked on physical vehicles after a safe read-only bootloader probe (`10 03` / `27 01`). Full simulated flashing runs exclusively on the built-in Virtual ELM327 Simulator.

- **Credential Security**: API keys are stored via **AES-256-GCM `EncryptedSharedPreferences`**, **isolated per provider** (switching between Gemini and OpenAI-Compatible never forwards another provider's key), and excluded from cloud backups (`android:allowBackup="false"`).
- **Archive Safety**: `ecu.zip` / XML imports enforce ZIP-Slip canonical boundary checks (`File.separator`), max entry count (`256`), per-entry cap (`16 MB`), and total extraction cap (`64 MB`).
- **Release Hardening Applied**: Fixed `LocalMediaPipeEngine` native unload race, BLE GATT stale-callback/indication/sequencing bugs across OBD/Battery/TPMS clients, `AndroidDeviceScanner` dual-scan lifecycle + 15 s timeout, `AndroidAcousticCaptureManager` coroutine cancellation safety, `Elm327ProtocolEngine` strict Mode `04` ack & simulated flash block checks, `ATS0` ISO-TP multi-frame parsing in `DtcDecoder` & `VinAndEcuDecoder`, `LiveDashboardScreen` DPF `Pair` formatting bug, non-US locale decimal bugs (including JSON raw frames), and 3 phone UI layout polish issues (`LIVE TELEMETRY` header, `Official Web` chip, `Imperial` unit chip).

---

## 🤖 GitHub CI & Releases

| Workflow | Trigger | Output |
| --- | --- | --- |
| [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) | Push / PR to `main` | Runs 176 unit tests, builds debug APK, runs Android Lint, uploads APK & HTML reports |
| [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml) | Git tag `v*.*.*` | Decodes signing secrets (`KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`), tests, builds signed `.apk` & `.aab`, publishes GitHub Release |

See [`docs/GITHUB_HOWTO.md`](docs/GITHUB_HOWTO.md) for the complete setup guide for GitHub Secrets, branching, PR checks, and cutting releases.

---

## 📚 Documentation

- **[Product & Engineering Specification](docs/SPEC.md)** — full module specs, protocols, permissions, and audit changelog
- **[Architecture Overview](docs/ARCHITECTURE.md)** — layered Mermaid diagram, concurrency/safety model, and technical debt notes
- **[GitHub Workflow & Release How-To](docs/GITHUB_HOWTO.md)** — local setup (Windows/macOS/Linux), CI/CD secrets, and release checklist

---

<div align="center">

<sub>Built with Kotlin, Jetpack Compose, Room, CameraX, PDFBox-Android, OkHttp3, and MediaPipe Tasks GenAI.<br />
Repository: <a href="https://github.com/nitinjugal17/OpenOBD">nitinjugal17/OpenOBD</a></sub>

</div>
