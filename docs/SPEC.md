# OpenOBD AI — Product & Engineering Specification

> **Version**: 1.0 (Release-Hardened Audit)  
> **Application ID**: `com.aistudio.openobdai.krxmzp`  
> **Namespace**: `com.example`  
> **SDK Targets**: `minSdk = 24` (Android 7.0) · `compileSdk = 37` · `targetSdk = 37` · **Java/JVM target**: Bytecode 11 (build/test toolchain JDK 21)

---

## 1. Purpose & Scope

OpenOBD AI is a motorsport-styled Android OBD-II diagnostic, telemetry, performance, and AI repair assistant platform. It talks directly to physical ELM327/Konnwei adapters over **BLE**, **Bluetooth Classic SPP**, or **Wi-Fi TCP**, and ships with a full-fidelity **Virtual ELM327 v1.5 Simulator** so every diagnostic flow can be demonstrated and verified without a physical vehicle.

---

## 2. Core Navigation & Adaptive Layout

| Viewport | Chrome | Destinations |
| --- | --- | --- |
| `< 600 dp` width (phones) | Bottom `NavigationBar` | Scanner · Live · AI Fix · Manuals · Settings |
| `>= 600 dp` width (tablets / foldables / landscape) | Side `NavigationRail` + multi-panel `TabletTelemetryDashboard` | Scanner · Live · AI Fix · Manuals · Settings |

All screens apply `WindowInsets.safeDrawing` edge-to-edge padding and dark obsidian motorsport theming (`#0A0A0D` background, `#FF2A41` crimson redline, `#00D1FF` official cyan, `#10D88A` telemetry emerald, `#FFB020` amber warning).

---

## 3. Feature Specification

### 3.1 Adapter Discovery & Transports (`ScannerScreen`)
- Simultaneous discovery across **Bluetooth Classic SPP** (`00001101-0000-1000-8000-00805F9B34FB`), **BLE GATT** (priority services `FFF0` Konnwei, `FFE0` HM-10, `6E400001` Nordic UART, plus generic write+notify/indicate fallback), **Wi-Fi TCP** (default `192.168.0.10:35000`), and **Virtual ELM327 v1.5 Simulator**.
- Known adapter signature sorting (ELM327 / Konnwei), bonded prioritization, RSSI ordering, and 15-second battery-safe BLE scan timeout.
- Configurable simulator fault scenarios: lean vacuum leak, overheat, thermostat stuck open, weak alternator, idle misfire, MAF plausibility, and diesel DPF high soot.
- Full ELM327 init sequence: `ATZ → ATE0 → ATL0 → ATS0 → ATSP0 → 0100 (+ 0120 / 0140)` with automatic `ATRV` voltage fallback when `0142` is unsupported.

### 3.2 Live Telemetry Dashboard & Cockpit (`LiveDashboardScreen`, `DriveCockpitScreen`)
- Customizable gauge layouts, presets, hero/secondary metric slots, tile styles, skin themes, shift lights, and redline RPM configuration.
- Rolling 30-second trend buffer, session peak tracking, real-time fuel economy (`MAF` stoichiometric with `MAP/IAT/RPM` speed-density fallback), efficiency grade (`S`–`D`), and driving coaching tips.
- Deterministic anomaly detector flagging:
  - Engine overheating (`ECT > 105°C`)
  - Thermostat stuck open (`runtime > 8 min && ECT < 65°C`)
  - Sustained lean/rich fuel trim (`|STFT + LTFT| > 15%` for `> 10 s`)
  - Weak resting battery (`< 12.1 V` at `0 RPM`) / charging fault (`< 13.2 V` or `> 14.9 V` running)
  - Idle instability (`±120 RPM` swing or `< 550 RPM` when warm at `0 km/h`)
  - Implausible MAF (`RPM > 2000`, `load > 40%`, `MAF < 3.0 g/s`)
- Custom alert rules (`TelemetryAlertScreen`) with audio tones (`ToneGenerator`) and tactile haptic waveforms (`Vibrator`/`VibratorManager`).
- Session telemetry export in **JSON** and **CSV** via Android `FileProvider` share intents (locale-independent `Locale.US` decimals).

### 3.3 Vehicle Diagnostics & ECU Tools
- **Offline DTC Database (`DtcDatabaseScreen`)**: Searchable SAE J2012 generic and OEM-specific catalog across 12+ makes, code anatomy decoder, bookmarks, severity classification, AI repair advice + cost estimates, and Google Search grounding verification.
- **Full-Vehicle Multi-ECU Scan (`FullVehicleScanScreen`)**: Scans ECM (`7DF`), TCM (`7E1`), ABS/ESP (`7E2`), SRS, EPS, HVAC, BMS, BCM (`7C0`), and IPC using Modes `03/07/0A` and UDS `0x19 02 09` (with Mode `03` fallback), producing a 0–100 health score.
- **All-Units Sensor Decoder (`AllSensorsDecoderScreen`)**: Queries Mode 01 pages `0100..01C0` plus read-only UDS `0x22` DIDs, surfacing both decoded values and raw undecoded hex payloads with candidate interpretations.
- **Deep ECU & Locks (`EcuControlsScreen`)**: Mode 09 VIN (ISO 3779 check-digit + WMI decoder including Indian/global OEMs), Cal ID, CVN, ECU name, Mode 01 MIL & readiness monitors, freeze-frame DTC, bus latency/voltage health sweep, protocol selector (`ATSP0..`), guarded DTC cleanup & verification, and BCM door-lock probe.
- **Diesel DPF Control (`DpfControlScreen`)**: Reads PID `0178`, `017A` (ΔP), `017C` (inlet/outlet temp), `018B`, and UDS `222014`/`222015`/`222016` (soot %, ash g, distance, AdBlue %). Enforces safety lock and stationary/coolant/voltage/critical-DTC preconditions before regen (`31 01 0F 01`) and verifies `1003` extended session before adaptation reset (`31 01 0F 02`).
- **Terminal & Flash Workbench (`FlashAndTerminalScreen`)**: Serialized raw AT/OBD/UDS terminal with command risk classification and response decoder. Safe real-vehicle flash guard stops after read-only `1003`/`2701` probe; full simulated `1002 → 2702 → 34 → 36 → 37 → 1101` sequence verifies block/exit acknowledgments on the virtual simulator only.

### 3.4 Performance & Motorsport Suites
- **Drag Timing (`DragTimingScreen`)**: GPS (up to 10 Hz via `LocationManager`) / OBD fused timing with staging, auto launch, optional 1-ft rollout (`0.3048 m`), slope %, splits (`0–60 km/h`, `0–100 km/h`, `0–60 mph`, `60 ft`, `1/8 mi`, `1/4 mi`), saved runs, time slip sharing, CSV/JSON export.
- **Virtual & Simulated Drum Dyno (`VirtualDynoScreen`)**: Live MAF/RPM and BMEP RPM+Load estimation, road-load acceleration cross-check, SAE J1349 atmospheric correction, baseline comparisons, CSV export, and single-page US Letter vector PDF dyno sheet (`DrumDynoPdfGenerator`).
- **G-Force Friction Circle (`GForceGaugeScreen`)**: Linear accelerometer (with software high-pass gravity fallback), mount/filter modes, zero calibration, peak envelope polygon, CSV/JSON export.
- **EGT & Turbine Monitor (`EgtMonitorScreen`)**: Mode 01 `0178`/`013C`/`0144`/`0133`/`010E` polling, thermal arc gauge, oscilloscope trend chart, fuel/turbine config, export.
- **Track Export Sheet (`TrackExportSheet`)**: Unified export of dyno, drag, G-force, EGT, or combined JSON bundle.

### 3.5 Hardware & Workshop Companion Tools
- **Battery & Alternator Tester (`BatteryTesterScreen`, `BatteryToolsTab`)**: Connects to KONNWEI BK/KW, BM2/BM6, ESP32/INA226 open-HW, Standard BLE BAS (`180F`/`2A19`), OBD `ATRV`+`0142` feed, or bench simulation. Evaluates SOC (temperature-compensated across Flooded/AGM/EFB/GEL/LiFePO4), SOH/CCA/internal resistance, cranking sag, alternator ripple, parasitic draw, cable voltage drop, rating conversions, cold derating, and BMS checklist.
- **TPMS & Load-Based Pressure (`TpmsAndPressureScreen`)**: Passive BLE advertisement decoding, GATT receiver support, OBD UDS probe, wheel swap, and load/temperature target pressure calculation.
- **Multi-Mic Acoustic / NVH Analyzer (`AcousticAnalyzerScreen`)**: Enumerates built-in, Bluetooth wireless, USB external, and wired mics; parallel `AudioRecord` capture with Radix-2 512-pt FFT into 7 diagnostic bands mapped across 8 vehicle zones to infer belt squeal, knock/lifter tick, boost leak, wheel bearing hum, brake squeal, suspension clunk, exhaust leak, and cabin wind noise.
- **Wiring Diagrams & Guided Continuity (`WiringDiagramsScreen`, `GuidedContinuityTab`)**: Searches Wikimedia Commons CC/Public Domain diagrams, supports local photo import, pinch-zoom schematic viewer, persisted DMM readings, and guided continuity branch testing.

### 3.6 Dual-Mode AI, Part Vision & Manual RAG
- **Cloud Providers**: Google Gemini REST (`inline_data` multimodal photo ID + native `google_search` grounding for official OEM/NHTSA/EPA/SAE portal citations) and OpenAI-Compatible endpoints (OpenAI, OpenRouter, Ollama, LM Studio). API keys are encrypted via AES-256-GCM and isolated per provider.
- **Offline On-Device LLM**: MediaPipe Tasks GenAI (`.task`/`.bin` sideload via SAF) with 64-bit ABI/RAM/storage/thermal pre-flight probes, GPU→CPU delegate fallback, exact SentencePiece token budget trimming, per-request session reset, and race-free deferred `unload()`/`onTrimMemory()`.
- **Two-Pass Broken Part Camera (`PartCameraScreen`)**: CameraX viewfinder + Photo Picker → EXIF rotation & 1280px resize → structured part ID, damage mode, cost range, OEM/aftermarket replacement suggestions, and manual cross-lookup.
- **Technical Manual RAG (`ManualsScreen`)**: Imports PDF (up to 250 pages via PDFBox-Android), TXT, MD, or CSV via SAF with zero broad storage permissions; chunks with overlap and ranks exact DTC/symptom citations.

### 3.7 Pro Engineering Suite (`ProEngineeringSuiteScreen`)
- Custom ECU parameter screen builder & live session recorder (JSON/CSV).
- Raw CAN frame sniffer with byte-delta highlighting, ISO 13400 **DoIP** UDP/TCP discovery probes, and ISO 14230 **KWP2000** init helper.
- ZIP-Slip & ZIP-bomb-hardened `ecu.zip` / XML importer (`256` entries, `16 MB`/entry, `64 MB` total max) converting definitions to internal JSON and extracting graphic assets.
- Extensible JSON diagnostic plugins and on-device `PyCLI` scripting sandbox.
- 15 built-in language catalogs (`en`, `es`, `fr`, `de`, `it`, `pt`, `ru`, `pl`, `ro`, `tr`, `ar` RTL, `hi`, `zh`, `ja`, `ko`) with gettext `.po` import/export.

---

## 4. Release-Audit Bug Fixes Applied

| Area | Fix Applied |
| --- | --- |
| `LocalMediaPipeEngine` | Eliminated race condition where `unload()` / `close()` / `onTrimMemory()` could free native `LlmInference` during active inference; removed redundant `!!` assertions |
| `SettingsRepository` & `SettingsScreen` | Isolated API keys per provider (`cloud_api_key_gemini` / `cloud_api_key_openai`) with legacy migration; flagged unencrypted fallback badge in amber (`UNENCRYPTED`) |
| `BleObdTransport` | Added stale `gatt` guard, `GATT_SUCCESS` check on connect, `ENABLE_INDICATION_VALUE` support for indicate-only characteristics, and `finally` cleanup for `writeDeferred` |
| `AndroidBatteryHardwareClient` | Added stale `gatt` guard, `GATT_SUCCESS` check, indicate support, and sequenced initial BAS `readCharacteristic` inside `onDescriptorWrite` (no concurrent GATT op) |
| `AndroidTpmsClient` | Added stale `gatt` guard, `GATT_SUCCESS` check, indicate support, synchronized `asciiBuffer`, and `Locale.US` formatting |
| `AndroidDeviceScanner` | Unregistered `classicReceiver` even when adapter is null, tracked BLE vs Classic scan state accurately, and added a 15 s battery-safe BLE scan timeout |
| `AndroidAcousticCaptureManager` | Made `captureJobs` `@Volatile`, checked `currentCoroutineContext().isActive`, guarded post-stop SPL updates, and cancelled `scope` in `release()` |
| `Elm327ProtocolEngine` | Hardened `clearDtcs()` / Mode `04` ack checking against `7F` negative responses and error frames containing `44`; failed fast on rejected blocks/exit in simulated flash; verified `1003` before DPF adaptation reset; hardened Mode `03` fallback check |
| `DtcDecoder` & `VinAndEcuDecoder` | Stripped ISO-TP multi-frame prefixes (`0:`, `1:`, `2:`) both with and without spaces (`ATS0` mode) and rejected `7F` negative responses |
| `EcuDatabaseEngine` & `WiringDiagramRepository` | Added ZIP-bomb entry/size caps and `File.separator` boundary checks on canonical paths; updated Wikimedia `User-Agent` to repo URL |
| `AutomationEngine` & JSON codecs | Safe `toIntOrNull()` for `for i in range(...)` loops; reused shared `Json` format instances |
| `LiveDashboardScreen` | Fixed DPF subtitle rendering raw `Pair.toString()` (e.g., `(18, kPa)`) from `UnitFormatter.formatPressure` / `formatTemp` |
| Locale-independent formatting | Added `Locale.US` across diagnostic prompts, anomaly messages, `MetricStats`, battery analyzer, dashboard, wiring zoom badge, and ViewModel JSON raw frames (prevents invalid comma-decimal JSON in non-US locales) |
| Windows & CI Readiness | Added `gradlew.bat`, GitHub Actions CI & Release workflows, issue/PR templates, and `RegressionFixesTest` |

---

## 5. Permissions Summary

- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`: Wi-Fi ELM327 TCP sockets, DoIP probes, Wikimedia Commons wiring search, optional Cloud AI API calls.
- `BLUETOOTH`, `BLUETOOTH_ADMIN` (max API 30), `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT` (API 31+): OBD-II, battery tester, and TPMS Bluetooth discovery/GATT.
- `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`: Optional GPS drag timing speed/distance/slope (OBD fallback available).
- `CAMERA`: Optional live broken-part viewfinder.
- `RECORD_AUDIO`: Optional vehicle noise & acoustic FFT analyzer.
- `VIBRATE`: Optional tactile telemetry alerts.
- Zero broad storage permissions (`READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` not requested; SAF / Photo Picker used exclusively).
