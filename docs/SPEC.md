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

### 3.8 Offline Honda / Acura HDS Diagnostic Suite (`HondaSuiteScreen`)
Derived from [`HondaDiagnosticSuite`](https://github.com/huhwhatbruh/HondaDiagnosticSuite) (commit `501d4ba`, `GPL-3.0-or-later`; see [`THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md)). Bundled as `app/src/main/assets/honda/hondascan.db.bin` (`4.40 MB` gzipped, stored with `.bin` + `noCompress` so AAPT2 never strips the wrapper), lazily extracted once to `context.filesDir/honda/hondascan.db` (`21.42 MB` raw SQLite, `HDS 3.105.12`), and opened read-only via Android's built-in `SQLiteDatabase`.
- **DTCs Tab**: Instant offline search across **36,000** Honda/Acura DTCs and **35,397** repair-help entries; ranks real descriptions (e.g. `CANFI` engine entries) ahead of `"Do not diagnose"` placeholders; filters by system, help availability, and temporary flag; Copy / Share / Ask AI actions.
- **Systems Tab**: Browse **182** Honda/Acura systems and **118** HDS 29-bit CAN discovery rules (`TX 0x18DA00F1 | (addr << 8)`, `RX 0x18DAF100 | addr`; tapping any system with signal definitions opens `Signals` pre-selected to it), run offline identity decoding (wildcard `ecus` matcher across **16,031** patterns requiring `<50%` wildcards, Honda 5-3-3 part-number formatting, and length-prefixed JDM `F190` chassis vs. 17-char ISO 3779 VIN), and trigger a read-only ELM327 29-bit VCAN probe (`ATSP7`, `3E 00` / `22 F1 90` / `19 02 FF` with multi-frame ISO-TP reassembly, restoring `ATSP0`/`ATSH7DF` in `finally`). Also reachable via the `HDS` quick-launch pill on `TabletOneScreenDashboard`.
- **Signals Tab**: Explore **25,833** `can_signal_parts`, **3,607** converters (equations `0` linear, `1` reciprocal, `2` two-input linear, `-1` step-aware piecewise map, plus state text tables; proprietary equation `3` HCB flagged unsupported), and **9,373** `signal_help` notes with an interactive hex frame decoder (`BigInteger`-backed for wide multi-part signals).
- **DIAG-H & Safety Tab**: Offline bit-mapped DIAG-H DTC decoder across **1,984** `diagh_dtc_map` entries (separating confirmed single-bit faults, uncertain multi-bit masks, and unread addresses), read-only UDS safety policy matrix (`10 01/03`, `19 01/02/04/06/0A`, `22`, `3E 00/80` allowed; `10 02`, `27`, `2E`, `2F`, `31`, `34/36/37` blocked; `14 FF FF FF` physical-address-only & confirmation-gated), and GPL-3.0-or-later attribution.

### 3.9 Offline-First OBDb Signal Catalog & Dynamic GitHub Sync (`ObdbBrowserScreen`)
Derived from [`OBDb`](https://github.com/OBDb) and [`OBDb/.schemas`](https://github.com/OBDb/.schemas) (`CC BY-SA 4.0`; see [`THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md)).
- **Bundled Offline Snapshot**: `app/src/main/assets/obdb/catalog.bin` (`940` public vehicle repos, `17.3 KB` gz) and `starter_signalsets.bin` (`17` popular ICE/Hybrid/EV vehicles, `3,873` commands, `8,243` signals, `223.3 KB` gz), stored with `.bin` + `noCompress` and extracted once into `filesDir/obdb/` without overwriting user-synced/imported definitions.
- **v3 Decoder Engine (`ObdbSignalDecoder`)**: Tolerant `kotlinx.serialization` JSON parser ignoring unknown future schema fields, MSB-first bitfield extractor with `blsb` slice reversal, two's-complement signing, `mul`/`div`/`add` scaling, `[min, max]` clamping, epsilon-aware `nullmin`/`nullmax` bounds, enum `map` lookup, 11-bit/29-bit `rax` CAN header resolution, `YYYY-YYYY.json` variant selection, and read-only service allowlist (`01`, `21`, `22`).
- **Dynamic GitHub Sync (`ObdbRepository`)**: Delta org API refresh (`sort=updated`, `If-None-Match` ETag, stops once cached `updatedAt` timestamps are reached), conditional `raw.githubusercontent.com` signalset downloads (no 60/hr API cap), year-override discovery, strict JSON validation before atomic temp-file replacement, path-traversal sanitization, rate-limit handling, and offline fallback.
- **Live Read-Only Execution & UI**: Read-only ELM327 execution (`executeObdbCommandReadOnly`, restoring `ATSP0`/`ATSH7DF` in `finally`), local JSON import, auto-sync toggle (6 h cooldown), **Vehicles** / **Signals** / **Sync & Info** tabs, phone dashboard banner, and tablet header `OBDb` pill.

### 3.10 Offline `commaai/opendbc` CAN DBC Library & Unified Cross-Library Bridge (`OpendbcScreen`)
Derived from [`commaai/opendbc`](https://github.com/commaai/opendbc) (commit `dfc2b59`, `MIT License`; see [`THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md)).
- **Bundled Offline Archive**: `assets/opendbc/index.bin` (`3.4 KB` gz) and `dbcs.bin` (`783.3 KB` gz) packaging all **92** vehicle DBCs (**58** standalone + **34** generated by expanding `CM_ "IMPORT ...";` directives — **5,612** CAN messages, **43,414** signals).
- **Read-Only DBC Engine (`OpendbcParser`)**: Parses `BO_` (11-bit & extended 29-bit `0x80000000`-flagged IDs), `SG_` (Intel `@1`, Motorola `@0`, signed/unsigned, factor/offset, multiplexing `M`/`mN`), `VAL_` enums, and `CM_` comments. Read-only by design (zero CAN transmit encoding).
- **Store & GitHub Sync (`OpendbcRepository`)**: LRU parsed cache, ETag (`If-None-Match`) updates from `raw.githubusercontent.com/commaai/opendbc/master/...`, validation (`messageCount > 0`) before atomic replacement, path sanitization, persisted active sniffer DBC, and custom `.dbc` import.
- **Seamless Cross-Library Integration**:
  - Live real-time `CanFrame` decoding directly inside `ProNetworksTab`'s CAN Bus Sniffer (message name + decoded signal values & `VAL_` enum labels).
  - `UnifiedVehicleLibraryBridge` linking **HondaDiagnosticSuite**, **OBDb**, and **opendbc** by vehicle make/model.
  - One-tap cross-links: `HondaSuiteScreen` → Honda DBCs (`DBCs`), `ObdbBrowserScreen` → matching `opendbc` file (`DBC: ...`), `OpendbcScreen` → **CAN Sniffer / Honda HDS / OBDb**, plus phone dashboard banner and tablet `DBC` header pill.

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

### 3.11 Caruspex Offline Intelligence Hub & 4-Way Library Bridge (`MIT` + upstream data licenses)
- **Bundled Assets (`assets/caruspex/`, `1.20 MB` total, `.bin` uncompressed packaging)**: `catalog.bin` (`572` brands, `8,751` generations, `1,279` WMIs, `1,752` dimensions, `253` OBD sockets, `48` engine sets, `86` OBDb aliases), `dtc.bin` (`9,364` generic + `6,757` brand = `16,121` DTCs across `36` families + `81` detail cards), `recalls.bin` (`RCL1\n` block-zlib, `85` brands, `12,949` RDW/NHTSA recalls, `1,869` mapped generations), `ecus.bin` (`35` brands, `625` UDS ECU addresses), `pids.bin` (`35` EV/brand Torque PID packs, `454` PIDs with per-pack license preserved), `vin_extra.bin` (`5,086` VIN model rules + `759` JDM frame rules), `service_guides.bin` (`198` English button-sequence service reset guides + `21` workshop-only entries).
- **Pure-Kotlin Evaluators**: `TorqueExpressionEvaluator` (`A..ZZ`, `[n]`, `{X:bit}`, `INT`, `INT16`, `INT24`, `INT32`, `SIGNED`, `SIGNED16`, `ABS`, `MAX`, `MIN`, `<`, `<<`, `|`), `CaruspexVinDecoder` (ISO 3779 check digit, WMI, country, MY, model rules, JDM frame prefix lookup), and 3-bucket active DTC triage (`STOP NOW` / `WORKSHOP SOON` / `CAN WAIT` with `MIL flashing` misfire promotion).
- **UI & Cross-Library Integration**: 5-tab `CaruspexHubScreen` (`Vehicles`, `DTC Safety`, `Recalls`, `EV & ECUs`, `Service`), phone dashboard banner, tablet `CPX` header pill, direct links from `DtcDatabaseScreen`, `HondaSuiteScreen`, `ObdbBrowserScreen`, `OpendbcScreen` (`Sync & Bridge`), and `ProNetworksTab` (`ECUs` button), plus upgraded 4-way `UnifiedVehicleLibraryBridge` leveraging `obdb_aliases.csv`.
- **Safety**: Read-only; zero writes sent to vehicle ECUs (service guides use dashboard buttons only; recalls link to official RDW/NHTSA authority records with VIN-check disclaimer).

### 3.12 AI + All-Local-Libs Motorsport Race Engineer DTC Analyzer
- **Pure-Logic Offline Synthesizer (`MotorsportDtcAnalyst`)**: Aggregates **all** local data stores in one offline pass with zero API key required: OpenOBD Core `DtcDatabase`, `Caruspex` (16,121 DTCs, severity `0..4`, cost class, causes/checks, recalls, DLC socket), `HondaDiagnosticSuite` (`36K` DTCs + `35.4K` repair-help texts), `OBDb` (`v3` signalsets for live PIDs to log), `commaai/opendbc` (`92` DBCs for related CAN IDs), User PDF Manuals RAG (`ManualRetriever`), live `VehicleHealthSnapshot` checks, and paired active-DTC correlation (e.g. `P0171` + `P0174` shared upstream path; `P0420` + lean/misfire warning).
- **Plain Motorsport Verdict & Fixes**: Outputs pit-wall flag (`RED FLAG · BOX NOW` / `YELLOW · SHORT-SHIFT` / `GREEN · LOG & FINISH`, with flashing-MIL misfire promotion), plain race-engineer explanation, ranked precise fixes (likelihood, pass spec, tools, source tag), interactive checkable pit-wall checklist, and shareable text report.
- **AI Deep Synthesis (`MotorsportAiEnhancer`)**: Reuses existing `AiDiagnosticRouter` (Gemini / OpenAI-compatible / on-device MediaPipe Gemma) injecting all gathered local-lib evidence into a grounded Race Engineer prompt, merging structured markdown headings cleanly onto the offline dossier with source coverage pills (`Core DB`, `Caruspex`, `HDS 36K`, `OBDb`, `opendbc`, `Manual PDF`, `Live Data`, `AI`).
- **UI & Wiring**: Dedicated `MotorsportDtcAnalyzerScreen`, phone dashboard banner (`AI+`), tablet `ENG` header pill, and direct entry buttons from `DtcDatabaseScreen` and `CaruspexHubScreen` (`DTC Safety` tab).

### 3.13 One-Screen Performance Wall, Immersive Full-Screen & Lock Screen Options
- **Zero-Scroll Performance Hub (`PerformanceOneScreenHub`)**: Unites live **Dyno Test** (WHP/torque curve + peaks), **G-G / G-Force Accelerometer** (friction circle + trail + 4-quadrant peaks), **EGT & Turbine** (live Mode `0178`/`013C`/estimated EGT bar, boost, AFR, PR, η — polled while either `isEgtScreenOpen` or `isPerfHubOpen`), **Noise / Acoustics** (SPL meter, dominant Hz, 7-band FFT spectrum, tap-to-capture empty state), and **Others** compact strip (`RPM`, `SPEED`, `VOLTS`, `ECT`, `LTFT`, `L/100`, `DRAG 0-100`, `TPMS`, `BATT SOH`, `DPF`, `DTCs`, `MAF`, `LOAD`, `TPS`, `IAT`). Modes: `ALL` (2×2 grid), `DYNO + G`, `EGT + NVH`. Reachable via phone banner and tablet `ONE` header pill.
- **Immersive Full-Screen & Keep Screen Awake (`DisplayWindowEffect`)**: Persistent AES-256-GCM preferences (`immersiveFullScreen`, `keepScreenAwake`, `showOverLockScreen`, `touchLockHoldMs` clamped `1000..3000 ms`). Uses `WindowInsetsControllerCompat` with `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, hides `NavigationBar`/`NavigationRail` when enabled, shows a floating `EXIT FS` pill, and re-applies flags on `onWindowFocusChanged`.
- **Read-Only Show Over Lock Screen & Radial Hold-to-Unlock (`ScreenLockOverlay`)**: Uses `setShowWhenLocked(true)` (never calls `requestDismissKeyguard()` so unlocked credentials remain protected), swallows accidental touches, blocks system Back via `BackHandler`, and unlocks only after completing a configurable radial Hold-to-Unlock press (`1.0 s`, `1.5 s`, or `2.5 s`).

### 3.14 Vehicle 360° Tandem Intelligence Hub & Zero-Key External AI Handoff/Import
- **Tandem 10-Source Dossier (`Vehicle360Synthesizer`)**: Automatically unites **VIN/JDM decode** (Caruspex ISO 3779 + 5,086 model rules + 759 JDM frames — also enriching `2003 Honda` → `2003 Honda Accord` and upgrading `syncVinToVehicleProfile()`), **Caruspex** (generations, dimensions, DLC socket, engine codes, DTC 3-bucket triage, RDW/NHTSA recalls, brand UDS ECUs, EV/brand PID packs, English button-sequence service reset guides, OBDb aliases), **Core `DtcDatabase`**, **Honda HDS** (`36K` DTCs + help texts + systems + CAN rules), **OBDb** (catalog + v3 PIDs), **commaai/opendbc** (`92` DBCs + message previews), **User PDF Manuals RAG**, **Live OBD** (telemetry, fuel economy, anomalies), **Workshop & Motorsport Suites** (Dyno, Drag, G-G, EGT, Acoustics, Battery, TPMS, DPF, Multi-ECU Scan), and **Saved External AI Results**.
- **Transparent Health Score & Cross-Tool Navigation**: Computes `0..100` score + Pit-Wall Flag, lists prioritized `URGENT` / `RECOMMENDED` / `EXPLORE` actions, and launches any tool pre-populated with exact vehicle/DTC/brand/DBC via Phone banner and Tablet `360°` header pill.
- **Zero-API-Key External AI Search & Result Import (`ExternalAiSearchBridge`)**:
  - Builds grounded prompts containing the full dossier with a compact JSON return contract (`openobd_ext_ai_v1`) and **VIN serial masking ON by default** (last 6 chars → `XXXXXX`).
  - Launches **Share to AI App**, **Copy Full Prompt**, **Perplexity**, **ChatGPT**, **Claude**, **Gemini Web**, **Grok**, **Google Search**, and **NHTSA Recalls** using URL-length-safe `?q=` capping (`<= 1,800` encoded chars; full dossier always copied to clipboard).
  - **Two-Way Import (`ACTION_SEND text/plain` + Clipboard + Paste)**: `MainActivity` (`launchMode="singleTop"`) receives answers shared directly back from external AI apps; `ExternalAiResultParser` handles both fenced/inline JSON v1 (smart-quote & trailing-comma tolerant) and freeform Markdown fallback (verdict inference, ranked fixes, checks, parts, clickable HTTPS URLs, mentioned DTC jump chips).
  - **Persistent Room v4 → v5 Storage (`MIGRATION_4_5`)**: Saves imported External AI results in `external_ai_results` table non-destructively with offline search, interactive persisted checklists, DTC links, and share/delete actions.

### 3.15 Passive TKD01 / SLCAN / `candump` Decoder, Multi-Brand UDS Profiles & CaringCaribou Companion
- **Passive Zero-TX CAN Decoding (`PassiveCanBusTools.kt`)**: Supports reflashed **TKD01 / CANable SLCAN** (`t`/`T` 11/29-bit), Linux SocketCAN **`candump -L` & console**, and strict-hex **ELM327 `ATMA`** lines (fixing arbitrary-text false positives in `CanFrameParser.parseMonitorLine`). Includes copyable TKD01 listen-only init (`C`, `S6`, `L` — silent, zero ACKs / zero diagnostic TX), ELM327 silent monitor (`ATCSM0`, `ATMA`), domain filter chips (`Steering`, `Wheel Spd`, `Radar / ADAS`, `Body / Doors`, `Powertrain`), SAF `.log` file import, and real-ID `Sample DBC Bus` replay.
- **Honest `opendbc` Platform Coverage**: `Honda / Acura` (`15`), `Toyota / Lexus` (`10`), `Hyundai / Kia` (`7`), and `MG` (`1`) bundled offline; `Maruti Suzuki` and `Mahindra / Tata` are **not** in upstream `commaai/opendbc` and are flagged clearly for custom `.dbc` import alongside `OBDb` (`16` Suzuki/Maruti + `6` Mahindra/Tata repos), `Caruspex` (`176` Suzuki + `37` Mahindra + `29` Tata generations), and standard UDS addressing.
- **Multi-Brand UDS Scan Profiles (`EcuScanProfile`)**: `STANDARD_ISO`, **`MARUTI_SUZUKI_INDIA`** (`0x7E0` Engine, `0x7E1` TCM, `0x760` ABS, `0x720` Cluster, `0x7A0` BCM), **`HYUNDAI_KIA_UDS`** (`0x7E0`, `0x7E1`, `0x760`, `0x7D1` ESC, `0x7D4` MDPS, `0x7D2` SRS, `0x720`, `0x7A0`, `0x7B3` HVAC, `0x7E4` BMS), **`TOYOTA_LEXUS_UDS`** (`7E0`, `7E1`, `7B0`, `780`, `7C0`, `750`), and **`MAHINDRA_TATA_INDIA`** (`0x7E0`, `0x7E1`, `0x760`, `0x720`, `0x7A0`, `7E2`, `7E4`), with auto-suggestion from `vehicleProfile` and Caruspex `Maruti Suzuki` → `Suzuki` normalization.
- **Kali Linux / CaringCaribou Read-Only Companion (`CaringCaribouScriptBuilder`)**: Generates copy/share-ready `slcand`, `candump -L`, and read-only `caringcaribou uds discovery/read_dtcs/dump_dids` commands (strictly zero write, unlock, or fuzz commands).
- **Honda India HDS Strip (`HondaSuiteScreen`)**: Quick 29-bit VCAN (`ATSP7`, `TX 18DA00F1`) context strip covering City, Civic, Amaze, Jazz, WR-V, CR-V, Elevate, Brio, and Accord.

### 3.16 One-Click 14-Stage All-Libs Master Diagnosis (`OneClickDiagnosisScreen`)
- **Single-Tap Full-Stack Orchestrator (`OneClickDiagnosisEngine`)**: Runs all 14 engines and offline libraries sequentially with live streaming progress (`QUEUED → RUNNING → PASS / WARN / FAIL / INFO / SKIPPED`), computing a unified `0..100` Master Health Score, Pit-Wall Flag, prioritized action plan, and one-tap deep-dive links straight into each subsystem:
  1. Vehicle Identity / ISO 3779 VIN & JDM Frame Decode (`readDeepEcuInfo` live + Caruspex VIN enrichment + auto `EcuScanProfile`)
  2. OBD-II Live Telemetry & DTCs (`pollSnapshot` + `readAllDtcs` + `DtcDatabase` + anomaly/fuel-trim/ECT/voltage flags)
  3. Multi-ECU UDS Scan (`runFullVehicleDtcScan` across brand `EcuScanProfile` modules e.g. `0x7E0/0x760/0x720/0x7A0`) + Caruspex brand ECUs + read-only Kali Linux **CaringCaribou** preview
  4. Honda / Acura HDS 36K Suite (`probeHondaVcanReadOnly` 29-bit probe when Honda/Acura + HDS DTC/help matching + 182 systems + 118 CAN rules)
  5. OBDb 940-Repo v3 Live Signalsets (4-way bridge match + up to 2 live read-only `01/21/22` PID reads via `executeObdbCommandReadOnly`)
  6. `commaai/opendbc` Passive Zero-TX CAN Decode (92-DBC match, live/imported `canFrames` decoding or labeled real-ID `Sample DBC Bus` preview across `Steering` / `Wheel Spd` / `Radar / ADAS` / `Body / Doors` / `Powertrain`, and honest coverage disclosure for Maruti Suzuki / Mahindra / Tata)
  7. Caruspex Recalls (`DO NOT DRIVE` check), 3-Bucket DTC Triage, DLC Socket, PID Packs & Oil/Service Reset Guides
  8. DPF & Emissions Aftertreatment (`readDpfSnapshot` live + soot/ash/ΔP/temps + `DpfDecoder.evaluatePreconditions`)
  9. Battery, Starter & Alternator (`ObdBatteryParser` engine phase & Pin-16→ECU drop + latest BLE clamp SOH/CCA/cranking/ripple)
  10. TPMS & TRA/ETRTO Tire Load Physics (`TirePressureCalculator.calculate` + `evaluateWheels` leak/pressure/temp/sensor-battery warnings)
  11. Performance (`Dyno` WHP/Nm, `Drag` 0–100/¼mi, `G-G` Peak G) & EGT / Turbine Thermodynamics (`readEgtSensorBundle` + `EgtAndTurbineCalculator`)
  12. Acoustics & NVH Fault Scan (mic SPL dB, dominant Hz, logged zones, critical/watch fault findings)
  13. Wiring, J1962 Pinouts, DMM & 5V Reference Continuity (`WiringDiagnosticsEngine.analyze` + `ContinuityTestEngine.extractObdSensorCues` + `SENSOR_REF_5V` diagnosis)
  14. Manuals RAG (`ManualRetriever`), Motorsport Race Engineer (`MotorsportDtcAnalyst.analyzeOffline`), & Saved External AI Results
- **Entry Points & Zero-Key External AI Handoff**: Reachable in one tap from `ONE-CLICK MASTER DIAGNOSIS` dashboard banner (`dashboard_one_click_diag_banner`) and tablet `DIAG` header pill (`tablet_one_click_diag_button`). Supports filter chips (`All (14)`, `Issues`, `Libs`, `Wiring / TPMS / Batt / DPF`), full text Share Sheet export, and one-tap **Send All to External AI** (automatically attaches the compact 14-stage context block to `ExternalAiSearchTab` with zero API key needed).

### 3.17 Live Vehicle Data Authority & Explicit Link Health (`VehicleConnectionHealth`)
- **Single-Source-of-Truth Link State (`VehicleLinkStatusResolver`)**: Classifies connection health into `LIVE_VEHICLE`, `CONNECTING`, `VEHICLE_UNAVAILABLE` (adapter connected, `>= 3` consecutive empty/no-data polls), `DISCOVERY_FAILED` (BT radio off, missing permissions, BLE `SCAN_FAILED_*`, or scan timeout with 0 adapters), `CONNECTION_FAILED` (explicit human-readable GATT/SPP/Wi-Fi/ELM327 init error), `CONNECTION_LOST` (unexpected drop during active session), `DISCONNECTED` (clean user disconnect), and `SIMULATOR_MODE` (explicit demo only).
- **Zero Simulation Bleed When Real Vehicle Connects**:
  - Connecting any non-simulator adapter (`BLE`, `SPP`, `WIFI`) automatically stops and clears all running subsystem simulations (`TPMS`, `Drag`, `G-Force`, `EGT`, `Acoustics`, `Battery`) and clears stale telemetry (`_snapshot`, `_dtcs`, `_anomalies`, `_ecuInfo`, `_fullScanReport`, `_oneClickReport`, `_canFrames`, `_dpfSnapshot`).
  - Attempts to start any subsystem simulation while a real vehicle is connecting/connected are refused with a clear message (`"Real vehicle connected — simulation is turned off"`).
  - In `OneClickDiagnosisEngine`, Stage 6 (`opendbc`) never injects synthetic preview CAN frames when a real vehicle is connected without captured frames, and Stage 2 (`OBD-II`) flags `FAIL` (`Vehicle unavailable — ECU returned no live PIDs`) if a connected real ECU returns empty telemetry.
- **Visible Indicators Across Screens**: `VehicleLinkStatusBanner` surfaces clear reason + retry guidance across `ScannerScreen`, `LiveDashboardScreen`, `TabletTelemetryDashboard`, `PerformanceOneScreenHub`, and `OneClickDiagnosisScreen`.

### 3.18 Simple Mode (Default) vs. Pro Mode & Plain-English Tool Hub (`ToolHubScreen`)
- **Simple Mode Default (`UserSettings.simpleModeEnabled = true`)**: Keeps 100% of every feature while reducing everyday visual overload, persisted via `SettingsRepository` and switchable anytime in Settings, the Tablet header (`Pro View` / `Simple`), or `ToolHubScreen`:
  - **Tablet Dashboard**: Header simplified from `17` acronym buttons (`HDS`/`OBDb`/`DBC`/`CPX`/`ENG`/`ONE`/`DIAG`/`FS`) down to `5` clear labeled controls (`Check Car`, `Ask AI`, `Tools`, `Pro View`, Lock); bottom dock simplified from `10` chips down to `4` spacious actions (`Check Car`, `Fault Codes`, `Driving`, `All Tools`).
  - **Phone / All-Feed Dashboard**: Replaces the `25`-banner Quick Launch wall with a calm **Check My Car** hero card + `2×2` grid (`Fault Codes`, `Ask AI`, `Battery`, `All Tools`) + `Switch to Pro View`.
  - **Categorized Searchable Tool Hub (`ToolHubScreen`)**: Organizes all `24` features into plain-English groups (*Everyday Checks*, *Hardware & Maintenance*, *Driving, Power & Sound*, and collapsible *Advanced / Pro Tools*), plus quick utility chips (`Units`, `Full Screen`, `Lock Touch`, `Customize Gauges`, `Share Report`).
  - **Scanner Screen**: Reorders real Bluetooth/BLE adapter discovery **first**, collapses `Wi-Fi Adapter (Optional)` and `No adapter? Try Demo Mode` (8 simulator scenarios) into compact expandable rows below real hardware.
  - **Full Health Check (`OneClickDiagnosisScreen`)**: Uses plain-English stage names (`Car Identity`, `Engine & Warning Codes`, `Car Computer Modules`, `Wiring & Grounds`, `Tire Pressure`, etc.), friendly filters (`All`, `Problems`, `Car Systems`, `Hardware`), and progressive `"Show technical details"` disclosure in Simple Mode.

### 3.19 USB OTG Serial ELM327 Support (`UsbSerialChipset`, `UsbSerialDriver`, `UsbObdTransport`)
- **Zero-Dependency Native Android `UsbManager` Stack**: Adds `TransportType.USB("USB Serial")` and full offline USB OTG support with no external serial Maven dependencies:
  - **Supported Chipsets (`UsbElmCatalog` & `res/xml/usb_device_filter.xml`)**:
    - **FTDI**: `FT232R` (`0403:6001`), `FT2232H` (`6010`), `FT4232H` (`6011`), `FT232H` (`6014`), `FT231X` (`6015`, OBDLink EX / vLinker FS), clone IDs (`EC60`, `F448`, `F449`), and ScanTool OBDLink (`FA20`, `FA24`).
    - **Silicon Labs CP210x**: `CP2102/CP2104` (`10C4:EA60`), `CP2102N` (`EA61`), `EA63`, `CP2105` (`EA70`), `CP2108` (`EA71`), `EA80`.
    - **WCH CH340/CH341/CH330 (vendor-specific CH34x)**: `1A86:7523`, `7522`, `5523`, `E523`.
    - **WCH CH342/CH343/CH9102/CH344 (native CDC-ACM)**: `1A86:55D2`, `55D3`, `55D4`, `55D5`.
    - **Prolific PL2303 & PL2303G**: `067B:2303`, `23A3`..`23F3` (classic HX vendor init + PL2303G `0x80` reset + CDC `SET_LINE_CODING`).
    - **Native USB CDC-ACM**: STM32 VCP (`0483:5740`), CANable/slcan (`16D0:117E`), CANtact (`AD50:60C4`), ESP32-S3 (`303A:1001`), RP2040 (`2E8A:000A`), Microchip CDC (`04D8:000A`), and generic `class=2, subclass=2` / `class=2+10` fallback. Non-serial devices (e.g., USB Mass Storage class `8`) are rejected.
  - **Exact Hardware Framing & Divisor Math (`UsbProtocolMath`)**: FTDI AN_120 3 MHz fractional baud divisors + 2-byte modem/line status header stripping per `maxPacketSize` boundary, CH34x Linux `ch341.c` `0x1312`/`0x0F2C` register math (+ `0x80` clock-latch bit), CP210x 4-byte LE uint32 baud + DTR/RTS/purge, and CDC-ACM/PL2303 7-byte 8N1 `SET_LINE_CODING` + `SET_CONTROL_LINE_STATE`.
  - **Permission, Auto-Baud & Hot-Plug (`UsbObdTransport`, `AndroidDeviceScanner`, `MainActivity`)**:
    - Android 14+ / SDK 34–37 compliant explicit `PendingIntent.FLAG_MUTABLE` permission request registered via `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)` with 30s timeout and guaranteed receiver cleanup.
    - Auto-Baud probing (`Auto` = `38400 → 115200 → 9600 → 57600 → 230400 → 500000`) via `ATI\r` (+ `ATZ\r` fallback on `38400`/`115200`/`9600`) or user-pinned fixed baud persisted in `SettingsRepository.usbBaudRate`.
    - Live `ACTION_USB_DEVICE_ATTACHED` / `ACTION_USB_DEVICE_DETACHED` handling in both `AndroidDeviceScanner` (with `release()` in `onCleared()`) and `MainActivity` manifest filter (`@xml/usb_device_filter`), keeping USB adapters visible even when Bluetooth is OFF/unavailable or unpermitted.
    - Treats `TransportType.USB` as a real vehicle authority (auto-disables all subsystem simulations, surfaces plain-English USB permission/unplug/baud/transfer errors via `VehicleLinkStatusResolver`).
  - **UI Controls (`ScannerScreen`, `SettingsScreen`)**: Dedicated **USB Cable (OTG)** section with live adapter count, `Icons.Filled.Usb` chipset badges, `Refresh USB Adapters`, and Baud Rate selector chips (`Auto`, `38400`, `115200`, `9600`, `57600`, `230400`, `500000`) in both Scanner and Settings.
