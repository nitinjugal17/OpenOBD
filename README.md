<div align="center">

<img src="docs/branding/openobd_ai_logo_round_512.png" alt="OpenOBD AI High-Resolution Logo" width="136" />

# OpenOBD AI

**Motorsport-grade Android OBD-II diagnostics, live telemetry, federated factory manuals & IC datasheets, 3D X-Ray car workspace, and dual-mode AI repair guidance.**

<p>
  <img src="docs/branding/made_in_bharat.svg" alt="Made with love in Bharat — OpenOBD AI" width="248" height="32" />
</p>

<sub>Crafted by <strong>Jugal Kishore</strong> (<a href="https://github.com/nitinjugal17">@nitinjugal17</a>) · <code>com.openobd.ai</code></sub>

<br /><br />

[![Android CI](https://github.com/nitinjugal17/OpenOBD/actions/workflows/android-ci.yml/badge.svg)](https://github.com/nitinjugal17/OpenOBD/actions/workflows/android-ci.yml)
![Platform](https://img.shields.io/badge/Platform-Android%207.0%20–%2017%20(API%2024–37)-10D88A?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-00D1FF?style=flat-square&logo=jetpackcompose&logoColor=white)
![Tests](https://img.shields.io/badge/Unit%20Tests-500%20passing%20(93%20suites)-10D88A?style=flat-square)
![Lint](https://img.shields.io/badge/Release%20Lint-0%20errors%20·%20111%20warn-10D88A?style=flat-square)
![Security](https://img.shields.io/badge/Integrity%20Shield-R8%20·%20Cert%20Pin%20·%20Anti--Debug-00D1FF?style=flat-square)

[Features](#-feature-suite) · [Brand & Bharat Emblem](#-brand-identity--made-in-bharat) · [Screenshots](#-screenshots) · [Security & Anti-Tamper](#-security-integrity-shield--anti-repack-protection) · [Architecture](#-architecture) · [Quick Start](#-quick-start) · [Specs](#-documentation)

<br />

<img src="docs/screenshots/12_tablet_dashboard.png" alt="OpenOBD AI Tablet One-Screen Telemetry Dashboard" width="94%" />

<sub><i>Adaptive tablet workspace (2000×1200) running the built-in Virtual ELM327 v1.5 Simulator — NavigationRail, live anomaly alert bar, RPM arc gauge, 60s rolling trends, live WHP/torque curve, 10 sparkline sensor tiles, and 10-tool quick-launch dock.</i></sub>

</div>

---

## ⚡ Why OpenOBD AI?

Most OBD-II apps stop at basic code reading. **OpenOBD AI** combines a hardware-tested multi-protocol ELM327/UDS/USB-OTG stack, deterministic anomaly detection, motorsport timing & virtual dyno tools, **3D Live Car X-Ray**, **Federated 4-Layer Vehicle Intelligence** (`LEMON` + `Operation CHARM` + `opendbc`/`OVCS` + `boodmo`/IC datasheets + `PubChem` + offline SQLite graph DB), **All-Libs 18-Source Diagnosis**, **Android Auto Head Unit (Crankshaft-style)**, **Safe Pace Guard & Dear Gormint pothole/toll tracking**, **Fog Vision GPU dashcam**, **offline PDF/manual RAG**, and **dual-mode Cloud + On-Device Gemma AI** — all hardened with R8 repackaging protection and runtime anti-tamper checks inside a crisp obsidian cockpit.

---

## 🧰 Feature Suite

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🔌 Multi-Protocol Discovery & ECUs</h3>
      <ul>
        <li><strong>BLE GATT, Classic SPP, USB OTG & Wi-Fi TCP</strong> — auto-tags KONNWEI, KDIAG, ELM327, V-LINK, VEEPEAK & CARISTA plus FTDI, CH340, CP210x, PL2303 & CDC-ACM USB adapters.</li>
        <li><strong>Virtual ELM327 v1.5 Simulator</strong> — genuine hex frames for Lean Leak, Overheat, Thermostat Open, Weak Alternator, Idle Misfire, MAF Fault & Diesel DPF Soot scenarios.</li>
        <li><strong>All-Libs Hub, Cleanup &amp; Help (18 Sources)</strong> — runs VIN, OBD-II, UDS/CaringCaribou, Honda HDS, OBDb, <code>opendbc</code>, <code>OVCS</code>, Caruspex, <code>OBDex</code>, <code>open-mechanic</code>/<code>obdium</code>, <code>dtc-database</code>, <code>gor3a</code>, <code>vehicle-db</code>, NHTSA vPIC, DPF, Battery, TPMS, EGT/Dyno/NVH &amp; Manuals RAG together with prioritized cleanup &amp; guided next steps.</li>
        <li><strong>Full-Vehicle Multi-ECU Scan</strong> — brand UDS profiles (<code>ISO</code>, <code>Maruti Suzuki</code>, <code>Hyundai/Kia</code>, <code>Toyota/Lexus</code>, <code>Mahindra/Tata</code> covering <code>0x7E0</code>/<code>0x760</code>/<code>0x720</code>/<code>0x7A0</code>) + strictly read-only Kali Linux <strong>CaringCaribou</strong> export.</li>
        <li><strong>Honda / Acura HDS Suite (100% Offline)</strong> — bundled <code>hondascan.db</code> (<code>HDS 3.105.12</code>, 4.40 MB gz): 36,000 DTCs, 35,397 help texts, 182 systems, 118 CAN rules, 25,833 signals, 3,607 converters &amp; 1,984 DIAG-H bit mappings (<code>GPL-3.0-or-later</code>).</li>
        <li><strong>OBDb Signal Catalog (Offline + Live GitHub Sync)</strong> — bundled 940-vehicle catalog &amp; 17-vehicle starter pack (<code>8,243</code> signals) with ETag delta sync, JSON validation &amp; local import (<code>CC BY-SA 4.0</code>).</li>
        <li><strong>commaai/opendbc + OVCS iBooster + TKD01 SLCAN</strong> — 92 vehicle DBCs + OVCS MIT <code>.dbc</code> decoding passive SLCAN (<code>t</code>/<code>T</code>), SocketCAN <code>candump</code> &amp; <code>ATMA</code> frames with zero diagnostic TX requests.</li>
        <li><strong>Caruspex Intelligence Hub (Offline)</strong> — <code>572</code> brands, <code>8,751</code> generations, <code>16,121</code> severity-rated DTCs, <code>12,949</code> RDW/NHTSA recalls, <code>454</code> Torque PIDs, ISO 3779 VIN/JDM decoder, <code>253</code> DLC locations &amp; <code>198</code> service reset guides.</li>
        <li><strong>OBDex CC0, open-mechanic, obdium &amp; NHTSA vPIC</strong> — offline <code>9,533</code>-DTC / <code>132</code>-PID OBDex catalog, <code>open-mechanic</code>/<code>obdium</code> sync, <code>dtc-database</code>/<code>gor3a</code>/<code>vehicle-db</code> collation, and VIN/WMI decoding with Master Regressive Report &amp; DIY repair manuals.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>📚 Federated Manuals, Vault & SQLite Graph</h3>
      <ul>
        <li><strong>LEMON Manuals (1960–2025) + Operation CHARM (1982–2013)</strong> — dual-archive polite on-demand auto-fetch (<code>AUTO</code> prefers <code>lemon-manuals.la</code> for MY ≥ 2014 with automatic fallback to <code>charm.li</code>), breadcrumb-clean trim trees, offline reader &amp; inline wiring diagram PNGs.</li>
        <li><strong>Federated 4-Layer Vehicle Intelligence Stack</strong> — maps <strong>13 Indian↔Global platform twins</strong> (e.g. Maruti Swift↔Suzuki Swift, Hyundai i20, Honda City↔Fit/Grace), <strong>16 curated automotive IC specs</strong>, <strong>12 seeded OEM↔IC links</strong>, live free <strong>PubChem PUG REST</strong> chemical/MSDS specs &amp; 2D structures, and optional encrypted Nexar/DigiKey API keys.</li>
        <li><strong>Persistent 8-Table Offline SQLite DB</strong> — <code>federated_vehicle_graph.db</code> linking <code>vehicle_twins</code>, <code>manual_sources</code>, <code>bus_signal_maps</code>, <code>oem_parts</code>, <code>ic_components</code>, <code>part_ic_links</code>, <code>material_specs</code> &amp; <code>dtc_graph_edges</code> with <strong>System Priority</strong> ranking (ECU Pinouts / Powertrain Wiring / Sensor &amp; IC Datasheets) and <code>Export .db</code>.</li>
        <li><strong>Cross-Source Collision &amp; Mismatch Auditor</strong> — detects overlapping CAN arbitration IDs, DLC/extended-frame mismatches across <code>opendbc</code> vs <code>OVCS</code>, model-year gaps, RHD vs LHD warnings &amp; fuel/protocol conflicts.</li>
        <li><strong>Offline Diagrams &amp; Datasheets Vault</strong> — native <code>PdfRenderer</code> &amp; pinch-zoom image viewers, SSRF/HTTPS-downgrade blocked remote pulls, <code>ACTION_SEND</code> Share-Back receiver for <code>HTTP 403</code> portals (<code>cardiagn.com</code>, <code>alldatasheet.com</code>, <code>componentsearchengine.com</code>, <code>matweb.com</code>, <code>boodmo</code>), and canonical <code>filesDir</code> safety.</li>
        <li><strong>Obscura Web Automation Hub + On-Device Embedded MCP Server</strong> — includes a <strong>toggleable ON/OFF Embedded Obscura-Compatible MCP Server</strong> right inside the app (loopback <code>127.0.0.1</code>, hardened zero-JS-bridge Android System WebView Chromium/V8, 32-byte constant-time Bearer auth, <code>Origin</code> block, smart port fallback, real Markdown/PNG/PDF rendering — zero PC/Docker needed), plus optional external <code>h4ckf0r0day/obscura</code> companion MCP &amp; automatic <strong>Android Direct HTTPS</strong> fallback. Zero stealth/anti-bot bypass — stops cleanly on <code>403</code>/CAPTCHA/login gates with Share-Back.</li>
      </ul>
      <h3>🏎️ Live Telemetry, 3D Car &amp; Safety</h3>
      <ul>
        <li><strong>3D Live Car X-Ray &amp; CAD Mesh</strong> — interactive inside/outside view with live engine piston/valve/spark/injector parameters, module voltage/amp draw, alternator balance, TPMS, lights, doors, HVAC &amp; always-on NVH map.</li>
        <li><strong>One-Screen Performance Wall</strong> — Dyno WHP/TQ, G-G friction circle, live EGT &amp; turbine, 7-band FFT acoustics &amp; 15 auxiliary tiles with immersive full-screen, keep-awake &amp; show-over-lock-screen radial Hold-to-Unlock.</li>
        <li><strong>Safe Pace Guard + Dear Gormint</strong> — live GPS speed-limit monitoring, multi-route toll/fastest-route tracking, toll-gate interval capture, accelerometer pothole/jolt bump billing &amp; CSV/gyro export.</li>
        <li><strong>Fog Vision GPU Dashcam &amp; Android Auto Head Unit</strong> — USB UVC / Wi-Fi / phone camera fog enhancement plus Crankshaft-style AA receiver (USB AOAP, Wireless <code>:5277</code>, BT RFCOMM, Reverse Cam &amp; Day/Night).</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🔧 Workshop Hardware &amp; NVH Tools</h3>
      <ul>
        <li><strong>Battery, Cranking &amp; Alternator Suite</strong> — KONNWEI BK/KW, BM2/BM6, ESP32/INA226, BLE BAS, OBD <code>ATRV+0142</code>, crank amp-draw breakout &amp; live alternator amp generation tracking.</li>
        <li><strong>TPMS &amp; Load Calculator</strong> — passive BLE &amp; JK Tyre workflows, GATT receivers, OBD UDS probe, wheel swap &amp; weight/temp PSI guidance.</li>
        <li><strong>Multi-Mic Acoustic / NVH Map</strong> — parallel built-in, BT &amp; USB mic capture with 512-pt Radix-2 FFT across 7 diagnostic bands &amp; 8 vehicle zones.</li>
        <li><strong>Vital Snapshots &amp; Multi-Trip Drift</strong> — interval telemetry recording with storage quota management &amp; cross-trip discrepancy comparison.</li>
        <li><strong>Diesel DPF &amp; Oil-Change Intelligence</strong> — soot/ash/ΔP/AdBlue regen lock plus fuel-aware engine oil life advisor.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🧠 Dual-Mode AI, RAG &amp; Pro Suite</h3>
      <ul>
        <li><strong>Cloud AI (Gemini &amp; OpenAI-Compatible)</strong> — multimodal broken-part photo ID, replacement suggestions &amp; live <code>google_search</code> grounding.</li>
        <li><strong>Zero-Key External AI Handoff</strong> — builds privacy-masked prompts for ChatGPT / Perplexity / Claude / Gemini / Google / NHTSA and imports structured answers back via Share Sheet (<code>ACTION_SEND</code>) or clipboard.</li>
        <li><strong>100% Offline MediaPipe Gemma</strong> — sideload <code>.task</code>/<code>.bin</code> models via SAF with ABI/RAM/thermal probes &amp; GPU→CPU fallback.</li>
        <li><strong>Technical Manual RAG &amp; Safe ECU Terminal</strong> — PDF/TXT/MD/CSV manual search with page citations; real-vehicle firmware writes strictly blocked after read-only probe.</li>
        <li><strong>15 Languages &amp; Automation</strong> — JSON diagnostic plugins, on-device <code>PyCLI</code> sandbox &amp; 15 gettext <code>.po</code> catalogs including Arabic (RTL) &amp; Hindi.</li>
      </ul>
    </td>
  </tr>
</table>

---

## Brand Identity & Made in Bharat

<div align="center">

<table>
  <tr>
    <td align="center" width="38%">
      <img src="docs/branding/openobd_ai_logo_512.png" alt="OpenOBD AI Squircle Logo" width="160" /><br />
      <sub><b>Adaptive / Squircle Icon (512×512)</b><br /><code>openobd_ai_logo_512.png</code></sub>
    </td>
    <td align="center" width="38%">
      <img src="docs/branding/openobd_ai_logo_round_512.png" alt="OpenOBD AI Round Logo" width="160" /><br />
      <sub><b>Circular Icon (512×512)</b><br /><code>openobd_ai_logo_round_512.png</code></sub>
    </td>
    <td align="center" width="24%">
      <img src="docs/branding/made_in_bharat.svg" alt="Made with love in Bharat" width="210" /><br /><br />
      <sub><b>Developer Signature</b><br />Jugal Kishore (<code>@nitinjugal17</code>)<br /><code>made_in_bharat.svg</code></sub>
    </td>
  </tr>
</table>

</div>

- High-resolution icon assets are generated across all Android densities (`mipmap-mdpi` through `mipmap-xxxhdpi` + `drawable/openobd_logo_hd.png`) with clean transparent margins (**`0` `IconLauncherShape` lint warnings**).
- Unified application identity: **`OpenOBD AI`**, package **`com.openobd.ai`**, theme **`Theme.OpenObdAi`** (`#070A0F` obsidian launch surface).
- Inside the app, **Settings → About, Developer Signature & Security** displays the HD emblem, developer signature (`Jugal Kishore (@nitinjugal17)`), a vector tricolor heart **`Made with ♥ in Bharat`** pill, live integrity shield status, and one-tap **Re-Verify** & **GitHub Repo** controls.

---

## 🔒 Security, Integrity Shield & Anti-Repack Protection

> [!IMPORTANT]
> **Real-Vehicle & Binary Protection**: Raw firmware writes (`UDS 0x34 / 0x36`) are blocked on physical vehicles, DTC clearing is gated behind a persistent Safety Lock, and non-debug APKs undergo runtime anti-repack, anti-debug, and anti-hook verification.

### Compile / Recompile & Anti-Tamper Hardening
- **R8 Code Shrinking & Obfuscation** (`app/build.gradle.kts`, `app/proguard-rules.pro`): Always enabled in `r8Test` and CI releases (`-PENABLE_R8=true` in `.github/workflows/android-release.yml`; optional on local `release` via `ENABLE_R8`), with `-renamesourcefileattribute SourceFile` and `-assumenosideeffects` stripping `android.util.Log.v/d` calls from minified builds.
- **Runtime Integrity Guard** (`AppBrandAndIntegrity.kt`, `AppIntegrityGuard.kt`):
  - **Anti-Repack / Signing Cert Pin**: Reads `GET_SIGNING_CERTIFICATES` SHA-256 and compares against build-time `BuildConfig.EXPECTED_CERT_SHA256` (when embedded).
  - **Package ID Lock**: Verifies runtime `packageName == BuildConfig.APPLICATION_ID` to catch cloned packages.
  - **Anti-Debug Injection**: Flags `FLAG_DEBUGGABLE` injected into a non-debug build (e.g. `apktool` recompile), `Debug.isDebuggerConnected()`, `Debug.waitingForDebugger()`, and `/proc/self/status` `TracerPid != 0`.
  - **Anti-Hook Detection**: Scans `/proc/self/maps` and runtime classes for Frida, Frida Gadget, Xposed, LSPosed, and Cydia Substrate.
  - **Root / Environment Notice**: Surfaces `test-keys` and `su` binaries as non-blocking warnings so enthusiasts on rooted diagnostic tablets remain informed without false lockouts.
  - **Sensitive-Action Gate**: If a build evaluates to `TAMPER / DEBUG` (`COMPROMISED`), `MainDiagnosticViewModel` blocks `clearDtcsConfirmed()`, `clearUdsModuleDtcs()`, `clearAllScannedUdsDtcs()`, and disabling the DTC Clear Safety Lock (`setDtcClearLocked(false)`), logging `SEC_LOCK` locally.
- **Zero-Secret Hygiene & Vault Safety**:
  - API keys stored via **AES-256-GCM `EncryptedSharedPreferences`** isolated per provider, excluded from backups (`android:allowBackup="false"`, `backup_rules.xml`, `data_extraction_rules.xml`).
  - `usesCleartextTraffic="false"`; Offline Asset Vault blocks private/loopback SSRF hosts, rejects HTTPS→HTTP redirects, blocks non-`content://` or self-`FileProvider` URIs, and validates `filesDir` canonical paths on `Dispatchers.IO`.
  - Verified **`0` secret leaks** in source/docs/APK (`app-r8Test.apk` = `561` entries, `0` `.env`/`.jks`/`.keystore`/`.pem`/`local.properties`).

### Embedding Your Release Signing Pin
Pass your upload certificate's 64-character SHA-256 fingerprint when building a production release:
```bash
# Find your upload keystore SHA-256 (remove colons)
keytool -list -v -keystore my-upload-key.jks -alias upload

# Build hardened release with R8 enabled and pinned certificate
./gradlew :app:assembleRelease -PENABLE_R8=true -PEXPECTED_CERT_SHA256=<64-hex-sha256>
```
*(Or export `EXPECTED_CERT_SHA256` as a CI/environment variable — when omitted on local `debug` / `r8Test` builds, the shield displays `DEV / R8TEST` or `WARNING` with no false lockout.)*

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

### Offline Honda / Acura HDS Diagnostic Suite (100% Offline)

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/14_honda_dtcs.png" alt="Honda HDS DTC Search" /><br />
      <sub><b>Honda HDS DTCs</b><br />36,000 codes &amp; help text</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/15_honda_systems.png" alt="Honda Systems & Identity Decoder" /><br />
      <sub><b>Systems &amp; Identity</b><br />182 systems &amp; JDM F190</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/16_honda_signals.png" alt="Honda Signal Decoder" /><br />
      <sub><b>Live Signal Decoder</b><br />25,833 signals &amp; converters</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/17_honda_diagh.png" alt="Honda DIAG-H & Safety Allowlist" /><br />
      <sub><b>DIAG-H &amp; Safety</b><br />Bit-mapped DTCs &amp; UDS gate</sub>
    </td>
  </tr>
</table>

### Offline OBDb Signal Catalog & Dynamic GitHub Sync (`CC BY-SA 4.0`)

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/18_obdb_vehicles.png" alt="OBDb 940-Vehicle Catalog" /><br />
      <sub><b>940-Vehicle Catalog</b><br />Offline starter + live GitHub delta sync</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/19_obdb_signals.png" alt="OBDb v3 Signal Decoder" /><br />
      <sub><b>v3 Signal Decoder</b><br />ECUs, 29-bit headers &amp; live read</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/20_obdb_sync.png" alt="OBDb Dynamic GitHub Sync" /><br />
      <sub><b>Dynamic Sync &amp; Import</b><br />ETag caching, quota &amp; local JSON</sub>
    </td>
  </tr>
</table>

### Offline commaai/opendbc CAN DBC Library & Unified Bridge (`MIT`)

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/21_opendbc_list.png" alt="opendbc 92-Vehicle DBC Library" /><br />
      <sub><b>92 Vehicle DBCs</b><br />5,612 msgs · 43,414 signals</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/22_opendbc_messages.png" alt="opendbc Message & Hex Decoder" /><br />
      <sub><b>Message &amp; Hex Decoder</b><br />Intel/Motorola · Mux · VAL_ enums</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/23_opendbc_bridge.png" alt="Unified Offline Library Bridge" /><br />
      <sub><b>Unified Bridge &amp; Import</b><br />HDS + OBDb + opendbc + Caruspex</sub>
    </td>
  </tr>
</table>

### Offline Caruspex Intelligence Hub (`MIT` + upstream data licenses)

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/24_caruspex_vehicles.png" alt="Caruspex Vehicles and VIN Decoder" /><br />
      <sub><b>8,751 Vehicles &amp; VIN/JDM</b><br />572 brands · 253 DLC sockets</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/25_caruspex_dtc_safety.png" alt="Caruspex DTC Safety and Triage" /><br />
      <sub><b>16,121 DTCs &amp; Safety Triage</b><br />Keep driving? · Cost class · Causes</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/26_caruspex_recalls.png" alt="Caruspex RDW and NHTSA Recalls" /><br />
      <sub><b>12,949 Official Recalls</b><br />RDW (CC0) &amp; NHTSA (Public Domain)</sub>
    </td>
  </tr>
</table>

### AI + All-Local-Libs Race Engineer DTC Analyzer

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/27_race_engineer_verdict.png" alt="Race Engineer Pit-Wall Verdict" /><br />
      <sub><b>Plain Motorsport Verdict &amp; Correlation</b><br />Pit-wall flag · Active DTCs · Live LTFT/STFT</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/28_race_engineer_fixes.png" alt="Race Engineer Ranked Precise Fixes and Offline Dossier" /><br />
      <sub><b>Ranked Fixes &amp; Offline Lib Dossier</b><br />Pass specs · Interactive checklist · HDS/OBDb/DBC</sub>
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
      <sub><b>Settings</b><br />AES-256 keys &amp; Integrity Shield</sub>
    </td>
  </tr>
</table>

---

## 🏗️ Architecture

```mermaid
flowchart LR
    UI["Jetpack Compose UI<br/>5 Tabs · 3D Car · AA · Vault · Stack"] --> VM["MainDiagnosticViewModel<br/>StateFlows · Safety &amp; Tamper Locks"]
    VM --> Sec["AppIntegrityGuard<br/>Cert Pin · Anti-Debug · Hook Scan"]
    VM --> Domain["Pure Kotlin Domain Engines<br/>OBD · UDS · DBC · Auditor · Dyno · FFT"]
    VM --> AI["Dual-Mode AI Router<br/>Gemini · OpenAI · Gemma · Share-Back"]
    VM --> Data["Hardware &amp; Persistence<br/>BLE · SPP · USB · Wi-Fi · Room · SQLite Graph"]
    Domain --> Trans["Elm327ProtocolEngine<br/>Mutex-Serialized Bus"]
    Trans --> Data
```

| Layer | Highlights |
| --- | --- |
| **UI** | Material 3 Compose (`Theme.OpenObdAi`), adaptive `NavigationBar` / `NavigationRail`, `WindowInsets.safeDrawing`, custom Canvas gauges, 3D X-Ray & `PdfRenderer` Vault |
| **Domain** | Pure-Kotlin engines covered by **500 JVM & Robolectric unit tests across 93 suites** (`0` failures) |
| **Data** | Room (`openobd_ai.db`) + 8-table persistent SQLite graph (`federated_vehicle_graph.db`), AES-256 `EncryptedSharedPreferences`, SAF/Photo Picker |
| **Security** | `AppIntegrityGuard`, R8 (`ENABLE_R8=true` in CI/`r8Test`), `Log.v/d` stripping, SSRF/HTTPS/loopback-scoped `network_security_config.xml` |
| **Hardware** | BLE GATT, Classic BT SPP, USB OTG Serial, Wi-Fi TCP, GPS + Accelerometer, Multi-Mic `AudioRecord` FFT, UVC/Wi-Fi Fog Vision |

---

## 🚀 Quick Start

### Prerequisites
- **JDK 21** (required for Robolectric SDK 36 unit tests; APK bytecode targets Java 11 for `minSdk = 24`)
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

### 2. Run Tests, Release Lint & R8 Verification Build
```bash
# macOS / Linux
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleR8Test --max-workers=2

# Windows (PowerShell)
.\gradlew.bat :app:testDebugUnitTest --max-workers=2
.\gradlew.bat :app:lintRelease :app:assembleR8Test --max-workers=2
```

### 3. Install & Test Without a Car
```bash
adb install -r app/build/outputs/apk/r8Test/app-r8Test.apk
adb shell am start -n com.openobd.ai/com.example.MainActivity
```
Inside the app, open **Scanner** → pick any fault scenario → tap **Launch Simulator**.

**Latest Verified Build (`HA1Z4ZWP` · Android 16 / SDK 36 · `r8Test`)**
- Unit tests: **`93` suites / `500` tests / `0` failures / `0` errors / `0` skipped**
- Release Lint: **`0` errors / `111` warnings / `0` hints** (`0` `IconLauncherShape` warnings)
- Minified APK: **`84,298,745` bytes** (`562` entries, `0` secret/keystore leaks)
- Cold launch: **`921 ms`**, **`0` app exceptions / crashes / ANRs**

---

## 🤖 GitHub CI & Releases

| Workflow | Trigger | Output |
| --- | --- | --- |
| [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) | Push / PR to `main` | Runs unit tests, builds debug & R8-minified `r8Test` APKs, runs Android Lint, uploads artifacts |
| [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml) | Git tag `v*.*.*` | Decodes signing secrets (`KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`), tests + `:app:lintRelease`, builds signed R8-minified `.apk` & `.aab`, publishes GitHub Release |

See [`docs/GITHUB_HOWTO.md`](docs/GITHUB_HOWTO.md) for the complete guide to GitHub Secrets, branching, PR checks, and cutting releases.

---

## 📚 Documentation

- **[Product & Engineering Specification](docs/SPEC.md)** — full module specs, protocols, permissions, and audit changelog (through `§3.68`)
- **[Architecture Overview](docs/ARCHITECTURE.md)** — layered Mermaid diagram, concurrency/safety model, and technical debt notes
- **[GitHub Workflow & Release How-To](docs/GITHUB_HOWTO.md)** — local setup (Windows/macOS/Linux), CI/CD secrets, and release checklist
- **[Third-Party Notices](THIRD_PARTY_NOTICES.md)** — attribution, provenance disclaimers, and licenses for `HondaDiagnosticSuite`, `OBDb`, `commaai/opendbc`, `OVCS`, `Caruspex`, `OBDex`, `open-mechanic`, `obdium`, `dtc-database`, `gor3a`, `vehicle-db`, `Operation CHARM`, `LEMON Manuals`, `PubChem`, `Crankshaft`, `Fog Vision`, `Dear Gormint` & `Obscura`

---

<div align="center">

<p><img src="docs/branding/made_in_bharat.svg" alt="Made with love in Bharat — OpenOBD AI" width="248" height="32" /></p>

<sub>Developed &amp; signed by <strong>Jugal Kishore (<a href="https://github.com/nitinjugal17">@nitinjugal17</a>)</strong> · Built with Kotlin, Jetpack Compose, Room, SQLite, CameraX, PDFBox-Android, OkHttp3, and MediaPipe Tasks GenAI.<br />
Repository: <a href="https://github.com/nitinjugal17/OpenOBD">github.com/nitinjugal17/OpenOBD</a></sub>

</div>
