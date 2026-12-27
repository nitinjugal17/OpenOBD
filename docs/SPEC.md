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

### 3.20 Model-Aware BLE/USB/Wi-Fi Setup Guide & Live Capture Protocol Analyzer (`BleAdapterProfileCatalog`, `LiveCaptureProtocolAnalyzer`, `LiveCaptureAndGuideScreen`)
- **Adapter-Specific Setup Profiles (`BleAdapterProfileCatalog`)**: Auto-resolves exact guidance for **10 hardware types** (`KONNWEI_BLE`, `VGATE_VLINKER`, `VEEPEAK_BLE`, `OBDLINK_STN`, `CARISTA_BLE`, `GENERIC_HM10_ELM`, `USB_SERIAL_OTG`, `WIFI_TCP_ELM`, `SLCAN_TKD01_CAN`, and `SIMULATOR_DEMO`) from device name, `matchedSignature`, transport type, GATT service UUID, and firmware string. Includes exact GATT UUIDs, write/notify characteristics, MTU rules, OS pairing guidance (`DO NOT pair in Android Settings` vs. SPP PIN `1234`/`0000`), checkable setup steps, hardware checklist, bundled offline library map, and model-specific quirks/fixes.
- **Live BLE GATT Diagnostics (`BleObdTransport.diagnostics`)**: Streams real discovered `serviceUuid`, `writeCharUuid`, `notifyCharUuid`, `writeMode` (`WRITE_DEFAULT` / `WRITE_NO_RESPONSE`), `notifyMode` (`NOTIFY` / `INDICATE`), `negotiatedMtuPayload`, `mtuSkippedForStability`, `cccdEnabled`, `txBytes`, `rxBytes`, and `lastError` without impacting clone timing.
- **Protocol Analyzer & Dual-Parser Sensor Audit (`LiveCaptureProtocolAnalyzer`)**:
  - Decodes all 13 ELM327 `ATDPN` protocol codes (`0`..`C`, including `A`-prefixed auto-detected links) with bus type, bitrate, header bit-width, and vehicle/platform hints.
  - Captures strictly read-only `TX → RX` frames (`ATI`, `ATRV`, `ATDPN`, `ATDP`, `0100`/`0120`/`0140`, and all 11 core Mode 01 PIDs) with per-command latency while temporarily pausing background polling (`manualTerminalPause`).
  - Cross-checks `ObdPidRegistry.parseDouble(...)` against `ComprehensiveSensorCatalog.decodeMode01(...)` side-by-side (`PASS` / `WARN` / `MISMATCH` / `NO DATA` / `ERROR`) plus plausibility checks and shareable plain-text report export.
  - Also fixed `ComprehensiveSensorCatalog.isNegativeOrEmpty()` so a secondary ECU returning `NO DATA` (e.g., `7E8 04 41 0C 0D 20\n7E9 NO DATA`) no longer discards a valid primary `7E8` reply.
- **Modular Compose Host (`LiveCaptureGuideHost`)**: Mounted alongside `OpenObdAppShell` in `MainActivity` to keep `OpenObdAppShell` safely below the JVM 64 KB method bytecode limit. Reachable from `ScannerScreen` (**Adapter Setup Guide & Live Capture**) and `ToolHubScreen` (**Everyday Checks → Adapter Setup & Live Capture**).

### 3.21 User-Space USB Bluetooth HCI Dongles & Guided TPMS GATT Live Capture (`UsbBluetoothAdapterCatalog`, `UsbBluetoothHciClient`, `TpmsCaptureDiagnostics`)
- **TP-Link & Open USB Bluetooth HCI Stack (Zero Root / Zero External Deps)**:
  - Recognizes **TP-Link UB500/UB5A (`2357:0604`)**, **UB500 Rev 2 (`2357:0601`)**, **Mercusys MA530 (`2C4E:0115`)**, **TP-Link UB400 / CSR8510 (`0A12:0001`)**, **Barrot BR8551 (`33FA:0001`)**, **Actions ATS2851 (`10D7:B012`)**, **Realtek RTL8761B/8761BU/8852BE**, **ASUS BT400/BT500**, **Broadcom BCM20702**, **Intel AX200**, **MediaTek MT7921**, and generic `E0:01:01` HCI dongles (`res/xml/usb_device_filter.xml`).
  - Pure-Kotlin `UsbBluetoothHciCodec` builds `HCI_Reset`, `Read_Local_Version_Information`, `Read_BD_ADDR`, `Set_Event_Mask`, `LE_Set_Event_Mask`, `LE_Set_Scan_Parameters`, and `LE_Set_Scan_Enable`, and parses `Command_Complete` (`0x0E`) plus exact Bluetooth Core column-major `LE_Advertising_Report` (`0x02`) packets and AD structures (`0x02/0x03`, `0x08/0x09`, `0x16`, `0xFF`).
  - Streams live LE advertisements from ROM-ready dongles (e.g., **UB400 / CSR8510**, **Barrot**, **Actions ATS2851**) straight into `TpmsProtocolParser` and `TpmsDebugHud`, while transparently flagging firmware-patch dongles (e.g., **UB500 / Realtek RTL8761BU** needing `rtl8761bu_fw.bin` on Linux `btusb`).
- **TPMS GATT Table & Wheel-Delta Capture Proof (`TpmsDebugHudOverlay`)**:
  - `AndroidTpmsClient` now exposes `gattServices: StateFlow<List<GattServiceSnapshot>>` (Service UUID, Characteristic UUID, `[props]`, `CCCD`, read/notify counts, last hex preview) and removes the last `2` `!!` assertions (`0` across all `214` Kotlin files).
  - Three modes inside `TpmsDebugHudOverlay`: **Live Packets** (with **Mark Baseline → deflate/wake 1 tire → Check Delta** byte-diff proof), **GATT Table**, and **Guide & USB BT** (live USB BT probe controls, 5-step user checklist, supported open USB BT catalog, and **Copy Bundle** export via `TpmsDeltaDiffEngine.buildGuidedCaptureReport`).

### 3.22 Live Tablet Verification on JK Tyre `0xFFE0` Sensors (`HA1Z4ZWP`)
- **Hardware Findings**: Live capture on Lenovo Tab Plus `TB351FU` (`HA1Z4ZWP`, Android 16 / SDK 36) with `com.treel.android` installed discovered all **5 encrypted JK Tyre Smart Tyre / Treel passive beacons** (`CA:1F:9A:72:16:BD`, `F4:FB:B2:22:C2:73`, `C0:F2:06:F3:2D:7B`, `EB:16:94:17:5F:CA`, `C9:E8:0F:E4:BC:BA`), every one transmitting Android SparseArray-split `[2B MAC[0..1] LE as companyId] + [4B MAC[2..5]] + [16B AES-128 block]` under `0xFFE0`.
- **Fixes Applied From Live Evidence**:
  - **Removed Smartwatch False Positives (`TpmsProtocolParser`)**: Moved `0x0157` (Huami / Amazfit) from `KNOWN_MFG_COMPANY_IDS` to `NON_TPMS_COMPANY_IDS` and removed `"fee0"` from `TPMS_UUID_HINTS` so `Amazfit GTR 2e` no longer pollutes `TPMS/Live`.
  - **Tightened `inspectTreelAlignment` (`TpmsProtocolParser`, `TpmsDebugHud`)**: Prevented unrelated 27-byte `0xFEF3` service-data frames from triggering `TREEL-16B?` alignment banners, and vertically centered the toggle header inside the 48 dp minimum tap target.
  - **Encrypted Sensor Discovery UX (`TpmsAndPressureScreen`, `TpmsComponents`)**: Highlighted detected `0xFFE0 MAC+16B` broadcasts in the discovery list as **`JK Tyre / 0xFFE0` · `ENC · AES-128`**, moved the `AES-128 Key` field directly underneath the amber warning inside `Add TPMS Sensor`, and included `encryptedFrame != null` in `showAesField`.
  - **Priority Packet Retention & Filter (`MainDiagnosticViewModel`, `TpmsDebugHud`)**: Retained up to 120 priority frames (decoded, mapped, GATT, USB-BT, encrypted/AES) separately from 120 noisy raw frames so 30–60 s parked JK Tyre packets are never evicted by 1 Hz watches/buds, and added the **`Enc/TPMS`** filter chip.
  - **Live Regression Tests (`UsbBtAndTpmsCaptureTest`)**: Added `liveTabletCapture_detectsAllFiveJkTyreSensorsAndRejectsAmazfitAndFef3()` using the exact 5 live frames, `Amazfit GTR 2e`, and `0xFEF3` payloads captured on `HA1Z4ZWP` (`65` suites / `346` unit tests / `0` failures).

### 3.23 Built-in Android BLE Live Test & Active Read-Only GATT Probe
- **Verified Plugged-In Dongle (`HA1Z4ZWP`)**: `lsusb` + `UsbBluetoothHciClient` confirmed **`TP-Link UB500 / UB5A (2357:0604)`** (Realtek `RTL8761BU`, `HCI BT 5.1`, `BD_ADDR B8:FB:B3:81:67:CE`) which requires `rtl8761bu_fw.bin + rtl8761b_config.bin` on cold boot. Built-in Android BLE is therefore the recommended zero-driver radio on unrooted Android.
- **Built-in BLE Live Test Tab (`TpmsLiveTestAnalyzer`, `TpmsDebugHudOverlay`, `MainDiagnosticViewModel`)**:
  - Dedicated **`Live Test`** mode inside `TpmsDebugHudOverlay` (also reachable via the **`Live Test`** button in `TPMS SOURCE`) with **Radio Mode** (`Built-in BLE` vs `USB BT OTG`), **Test Window** (`30s` / `60s` / `90s` / `Continuous`), and **Refresh Cadence** (`Low-Lat Cont.` / `Refresh 15s` / `30s` / `60s`, safely below Android's 5-starts/30s scan throttle).
  - Real per-sensor scorecard computing `packetCount`, `avgIntervalSec`, `lastIntervalSec`, `payloadChanged`, `latestRssi`, `statusLabel` (`DECODED`, `ENC 0xFFE0`, `GATT`, `RAW`), and **Copy Report** export (`TpmsLiveTestAnalyzer.buildLiveTestReport`).
- **One-Tap Read-Only Active GATT Probe (`AndroidTpmsClient.probeGattReadOnly`)**:
  - Added **`GATT`** button on discovered `JK Tyre / 0xFFE0` cards and **`Probe GATT`** on every `Live Test` row so users can test active GATT services/characteristics on any sensor without saving a receiver bridge, then automatically resume passive BLE scanning (`65` suites / `347` unit tests / `0` failures).

### 3.24 Manual & History Pipeline Audit & Fixes
- **Retriever Precision (`ManualRetriever`)**: Added `shortAutomotiveTerms` (`nm`, `o2`, `ac`, `ev`, `at`, `mt`, `v6`, `v8`, `i4`, `hp`, `kw`, `tx`, `rx`, `5w`, `0w`) with exact word-boundary matching so 2-character units/terms (`Nm`, `O2`, `AC`) match accurately without substring false positives, added `extractDtcTokens(input)`, and standardized on `Locale.US`.
- **Safe Atomic Importer (`ManualImporter`, `OpenObdDao`, `OpenObdRepository`)**:
  - Synchronized `PDFBoxResourceLoader.init` with `pdfBoxLock`, added `truncatedFromPages: Int?` (`MAX_PDF_PAGES = 250`), caught `InvalidPasswordException` with an actionable error message, capped plain-text imports at `12 MB`, added UTF-16LE/BE/UTF-8 BOM stripping plus ISO-8859-1 fallback, guarded `queryMeta` with `runCatching` + `isNull`, and lowered min chunk length `20 → 15`.
  - Replaced sequential writes with `@Transaction OpenObdDao.insertManualWithChunks(...)` batching chunks in slices of `500`.
- **ViewModel Guards (`MainDiagnosticViewModel`)**: Prevented double-imports, reported PDF page truncation and `"ERROR: ..."` failures inline, cancelled stale `manualSearchJob` queries to eliminate out-of-order races, removed unrelated active-DTC `+18` score pollution during manual search, cleared/refreshed search results after deletion to prevent ghost citations, and changed blank `verifySpecOrDtcWithGoogleSearch` to `Idle` + Snackbar hint instead of looping `Error` / `Retry Verification`.
- **UI & Official Lookup Polish (`ManualsScreen`, `ManualModels`)**: Removed `"*/*"` from `OpenDocument` MIME filter (PDF/TXT/MD/CSV only), added dirty-aware `Save Vehicle Profile` button (`"Vehicle Profile Saved"` when clean) preserving `notes` and uppercasing VIN (`Locale.US`), showed file sizes, added `Remove Manual?` and `Delete Saved Scan?` confirmation dialogs, added search clear (`×`), empty-search guidance card (`manual_search_empty`), and excerpt Copy button with Snackbar confirmation, removed hardcoded `"P0171"` fallback from `OfficialLookupLinks.buildForVehicle`, decoded `scan.dtcsJson` directly in `Scan History` cards, and updated empty-state copy to reference `Live → All Tools → Full Module Scan → Log to History` (or `Live → Scan DTCs`).
- **Tests & Live Verification (`ManualPipelineTest`, `HA1Z4ZWP`)**: Added 3 Robolectric unit tests (`66` suites / `350` unit tests / `0` failures, `Lint: Fatal=0 Errors=0 Warnings=96`) and live-verified every flow on `HA1Z4ZWP` (Android 16 SDK 36): clean/dirty profile save, filtered document picker, real PDFBox PDF import (`accord_test_manual.pdf`), `Nm`/`O2`/`AC`/`lug`/`zzzz` searches, clear & clipboard copy + Snackbar, `Remove Manual?` confirmation & ghost-result clearing, blank `Verify` Snackbar without retry loop, clean `OBD-II Standard Reference` link, `Full Module Scan → Log to History → Scan History (1)` decoded DTC display, and `Delete Saved Scan?` confirmation back to `(0)`. Zero crashes/exceptions in `logcat`.

### 3.25 Safe Pace Guard v2 (Live GPS Origin, Destination Search, Online Road/Limiter Analysis & Smart Timing)
- **Pure-Kotlin Domain Engine (`RoadLimiterModels.kt`)**:
  - Added `PaceDestination`, `SpeedLimitSource` (`POSTED_OSM`, `REGIONAL_ESTIMATE`, `MANUAL_OVERRIDE`), `RoadLimiterType` (`SPEED_BUMP`, `TRAFFIC_SIGNAL`, `TOLL_BOOTH`, `ROUNDABOUT`, `CROSSING`, `SPEED_CAMERA`, `SCHOOL_ZONE`, `UNPAVED_SURFACE`, `DIMENSIONAL_LIMIT`), `RoadLimiterItem`, `RoadSegmentAnalysis`, `TimingRecommendations`, `RoadRouteAnalysis`, `LiveRoadAheadState`, `ResolvedOriginInfo`, and `PaceRouteAdvisorState`.
  - Added `PaceRoadSpeedDefaults` (OSM `maxspeed` parsing for numeric, `km/h`, `mph`, `IN:urban`, `DE:motorway`, `walk`, plus transparent country-aware highway class defaults for `IN`, `GB`, `US`, `AE`, and global).
  - Added `RoadTimingAnalyzer` (maps OSM ways onto route steps, projects & deduplicates physical limiters strictly within `140 m` of the route polyline, computes limiter delay totals, legal minimum vs realistic safe pace ETA, recommended cruise speed, 15-min rest breaks every 2 h, departure/fog timing notes, offline fallback estimates, and `toTollCorridor(...)` with clean short titles).
- **Zero-Key Online Road Intelligence Client (`OnlineRoadIntelligenceClient.kt`)**:
  - **Nominatim** reverse geocoding (with Android `Geocoder` fallback) for auto-detected live GPS origin.
  - **Photon / Komoot** location-biased destination autocomplete (with Nominatim search fallback and offline `lat, lon` / Google Maps URL parsing).
  - **OSRM** public driving router (`overview=full`, `geometries=geojson`, `steps=true`, `alternatives=true`, `annotations=speed,distance`) plus extraction of `roundabout`/`rotary` maneuvers and `toll` intersection classes.
  - **Overpass API** (`overpass-api.de` + `overpass.kumi.systems` mirror fallback, polite `14 s` global background cooldown, single compact multi-coord `around:` query + sparse `toll_booth`/`speed_camera` bbox, and `selectCurrentRoadWay` prioritizing Nominatim-snapped road name/ref & class over tiny side-road centroids). Respects `forceOfflineMode`.
- **Streamlined Driver-Friendly UI (`PaceGuardComponents.kt`, `TollTimeCheckScreen.kt`, `ToolHubSheet.kt`)**:
  - Replaced mandatory pre-selected toll presets with **auto live GPS origin → `"Where are you going?"` destination search** (optional toll corridors & Custom A→B remain cleanly tucked under **`Presets`**).
  - Added authentic circular red-ring **`LiveSpeedLimitBanner`** (`POSTED`/`EST` badge, road class/lanes/surface, live speed & overspeed warning, nearby limiter pills), **`RoutePlannerCard`** (autocomplete + paste + recent chips + progress bar), **`TimingAdvisorCard`** (Legal Min vs Safe Pace ETA vs Arrive By + rest breaks + fog/departure tip + expandable limiters & road-by-road speed limits + honest `OSM LIVE` / `ESTIMATED` / `OFFLINE EST` badges), **`AnalyzedRouteMapCard`** (real OSRM polyline + limiter dots + driven breadcrumb trail), **`CollapsibleSystemChecksCard`**, and `ABOVE ROAD LIMIT` alignment in `PaceHeroCard`.
  - Wired single `PaceGuardAction` sealed dispatcher via `MainDiagnosticViewModel.kt` (minimal 3-line addition in `MainActivity.kt` keeping `OpenObdAppShell` under the 64 KB JVM bytecode limit).
- **Persistence, Tests & Live Verification (`RoadTimingAnalyzerTest`, `HA1Z4ZWP`)**:
  - Extended `TollSessionState` with backwards-compatible defaulted `recentDestinations` and `lastRouteAnalysis`.
  - Added 9 Robolectric tests (`67` suites / `359` tests / `0` failures, `Lint: Fatal=0 Errors=0 Warnings=97`, APK `108,973,837` bytes).
  - Live-verified on `HA1Z4ZWP` (Android 16 SDK 36): auto-tracked `NH75` live GPS origin (`Latteri → Pernampattu → Ramatheertham`), fixed `NH75` vs `40 km/h Local Road` flicker, verified Photon `Vellore Fort` autocomplete, `47.0 km` road-by-road analysis + OSRM polyline, `205.1 km` `Chennai` long-trip analysis with `+15m rest` & fog advisory, honest `ESTIMATED` notice when Overpass throttled, wrong-direction heading alert (`NH75 → Chennai`), clean `Start Trip` / `End Trip`, and `Presets` dialog with zero crashes/exceptions in `logcat`.

### 3.26 One-Page Live Telemetry Wall v2, Sidebar & Home Access
- **Adaptive Zero-Scroll Layout (`PerformanceOneScreenHub`, `PerformanceHubMode`)**:
  - Added `VITALS` mode (`ALL`, `DYNO + G`, `EGT + NVH`, `VITALS`).
  - Replaced the horizontally scrolling mini-tile ribbon with a responsive zero-scroll `VitalsFullGrid` (`2×8` on wide screens `>= 820 dp`, `4×4` on compact phones/tall screens, `4×4` giant high-contrast grid in `VITALS` mode) showing all 16 metrics simultaneously (`RPM`, `SPEED`, `VOLTS`, `COOLANT`, `IAT`, `LTFT`, `STFT`, `L/100` or `MPG`, `MAF`, `LOAD`, `TPS`, `DRAG 0-100`, `TPMS`, `BATT SOH`, `DPF SOOT`, `DTCs`).
  - Added 1-tap **Reset Peaks** (`resetPerfHubPeaks`), inline **Mic capture toggle** (`togglePerfHubMic`), and optional **Safe Pace live speed-limit pill** (`LIMIT XX` → jumps to Safe Pace Guard).
- **Sensor Lifecycle & Honest-Data Bug Fixes (`MainDiagnosticViewModel`, `PerformanceOneScreenHub`)**:
  - Fixed dead sensors inside One-Page Wall: `openPerfHub()` now starts `gForceTracker`, starts `gpsTracker` (when permitted), refreshes `acousticManager` permission/devices, and calculates an initial live EGT sample when connected; `gForceTracker.readings` collector and `stopGpsIfUnused()` / `closeGForceScreen()` now honor `_isPerfHubOpen`; `closePerfHub()` cleanly releases unused sensors.
  - Eliminated misleading `0` / green values offline (`WHP`, `TQ`, `Pk`, `RPM`, `SPEED`, `DTCs` now show `--` muted when unavailable); added honest `WAITING`, `NO SENSOR`, `NO PERM`, `SIM`, and `LIVE` badges; respected `UnitSystem.IMPERIAL` for `MPG`, `ft-lb` curve/labels, `bar`/`psi`, and `°F`.
- **Dedicated Home Page & Sidebar Access (`ScannerScreen`, `MainActivity`)**:
  - Added **`1-Page`** item in the tablet `NavigationRail` sidebar (`rail_perf_wall`, keeping phone bottom `NavigationBar` at 5 items).
  - Added **`One-Page Live Wall`** (`1-PAGE`) card directly on the Home (`Scanner`) screen (`scanner_open_perf_wall`).
  - Extracted `OpenObdNavigationRail`, `TollMonitorHost`, and `PerfHubHost` out of `OpenObdAppShell` (removing 4 redundant state captures) to keep `MainActivityKt` comfortably below the 64 KB JVM bytecode limit.
- **Tests & Live Verification (`DisplayAndPerfHubTest`, `HA1Z4ZWP`)**:
  - Added `performanceHubMode_includesAllFourZeroScrollViews()` (`67` suites / `360` tests / `0` failures, `Lint: Fatal=0 Errors=0 Warnings=97`, APK `108,975,589` bytes).
  - Live-verified on `HA1Z4ZWP`: sidebar `1-Page` & Home card present and working, `16/16` vitals visible offline (`--` verified) and in Demo Mode, all 4 modes (`ALL`, `DYNO + G`, `EGT + NVH`, `VITALS`), `Reset Peaks`, and `ERROR_LINES: 0` in `logcat`.

### 3.27 Safe Pace Guard One-Page Cockpit, Always-On, Fullscreen & Sidebar/Home Access
- **Adaptive Zero-Scroll One-Page Cockpit (`TollTimeCheckScreen`, `PaceGuardComponents`)**:
  - Wide screens (`>= 820 dp`) default to a 2-column zero-scroll cockpit (`1-Page` / `Scroll` toggle in header):
    - **Left column**: `LiveSpeedLimitBanner` (`POSTED`/`EST` speed sign + live GPS speed + overspeed alert), compact `ActiveRouteStrip` (`Edit` / `Refresh`, expands to `RoutePlannerCard` on demand), `PaceHeroCard`, `Start`/`End Trip`, and buffer/auto-start chips.
    - **Right column**: `TimingAdvisorCard` (with new 1-tap **`Save`** to Presets alongside **`Maps`** and **`Refresh`**), full-height `AnalyzedRouteMapCard` (real OSRM polyline + breadcrumb trail + live vehicle dot), and compact 3-tile telemetry row + `Checks` pill opening `AccuracyChecksDialog`.
  - Removed 13 KB of dead unused composables (`CorridorMapCard`, `LegendDot`, `SystemChecksCard`).
  - Fixed `PaceHeroCard` wrong-direction state to display crisp **`U-TURN`** with a **`Reverse A↔B`** shortcut instead of an ambiguous early-arrival countdown.
- **First-Class Full Screen, Always-On & Touch-Lock Controls**:
  - Added `MainDiagnosticViewModel.toggleKeepScreenAwake()` and exposed **`Always-On` (`WbSunny`)**, **`Full Screen`**, and **`Touch-Lock`** controls directly in Safe Pace Guard's top bar (and **`Always-On`** in `PerformanceOneScreenHub`).
  - Extracted `FloatingFullScreenPillHost` in `MainActivity.kt` so the global `EXIT FS` floating pill hides cleanly when `1-Page Wall` or `Safe Pace Guard` are open (both provide built-in header controls, preventing corner overlaps).
- **Dedicated Home Page & Sidebar Access (`MainActivity`, `ScannerScreen`)**:
  - Added **`Pace`** (`Safe Pace Guard`) item to `OpenObdNavigationRail` (`rail_pace_guard`) alongside **`1-Page`** (`rail_perf_wall`).
  - Added **`Safe Pace Guard (GPS)`** (`PACE`) card directly on the Home (`Scanner`) screen (`scanner_open_pace_guard`) and fixed the `ScannerScreen.kt:298` Kotlin warning.
- **Build & Live Verification (`HA1Z4ZWP`)**:
  - `67` suites / `360` tests / `0` failures, `Lint: Fatal=0 Errors=0 Warnings=100`, APK `108,977,070` bytes.
  - Live-verified on `HA1Z4ZWP`: both sidebar items (`1-Page`, `Pace`) and both Home cards working, zero-scroll `1-Page Cockpit` rendering **`80 POSTED`** (`Old Madras Road · 2 lanes · Asphalt · OSM Live`), **`NH75 → Bengaluru · 105.0 km`** polyline + green GPS breadcrumb trail, `dumpsys window windows` proving `FLAG_KEEP_SCREEN_ON` toggles `True → False → True`, true edge-to-edge Fullscreen with `FLOATING_EXIT_PILL_HIDDEN: True`, `Scroll` / `1-Page` toggle, `Checks` dialog, `LIMIT 80` + `Always-On` sun icon on `1-Page Wall`, and `ERROR_LINES: 0` in `logcat`.

### 3.28 Safe Pace Guard v3 (Multi-Route Map, Speed-Limit Provenance, Navigation Turns & Live Timing)
- **Exact Speed-Limit Provenance & Area Precision (`RoadLimiterModels`, `OnlineRoadIntelligenceClient`, `PaceGuardComponents`)**:
  - Upgraded `SpeedLimitSource` (`POSTED_OSM`, `OSM_ZONE`, `NATIONAL_STD`, `OSRM_GRAPH`, `REGIONAL_ESTIMATE`, `MANUAL_OVERRIDE`) and added `PaceRoadSpeedDefaults.resolveSpeedLimit(...)` with transparent, lane-aware statutory rules (`IN MoRTH` GSR 342(E) 4+ lane 100 vs 2-lane 80 vs expressway + fog note, `UK DfT`, `US DOT`, `UAE RTA`, `DE/FR/IT/ES/NL/AT/CH` including `DE:motorway` = `130`), plus `OSM_ZONE` (`IN:urban`) and `OSRM_GRAPH` fallbacks.
  - Expanded Nominatim reverse geocoding to populate `areaLabel` (`neighbourhood`/`suburb`/`village`/`town` + `city`/`district`) and `regionLabel` (`state`, `country_code`), surfaced directly inside `LiveSpeedLimitBanner` alongside the exact `authorityBadge` (`OSM 80`, `IN MoRTH 2L`, `IN MoRTH 4L`) and 1-line basis explanation.
  - Added route-wide provenance percentages (`postedCoveragePct`, `osmZoneCoveragePct`, `nationalRuleCoveragePct`, `osrmGraphCoveragePct`) with a legacy persisted-route fallback guard in UI.
- **Interactive Multi-Route Limiter & Navigation Map (`LiveRouteLimiterMap.kt`)**:
  - Parses **all OSRM route alternatives (`alternatives=3`, up to 3 routes)** via `OnlineRoadIntelligenceClient.parseOsrmRoutes(...)`, sampling interior points of alternative routes in a single polite Overpass query, labeling routes (`Fastest`, `Shortest`, `Alt 3`) via `RoadTimingAnalyzer.labelRouteOptions(...)`, and letting drivers switch routes live (updating `activeCorridor`, timing, provenance, turns, limiters, and highlighted map polyline).
  - Zoom/pan/fit/follow Canvas (`detectTransformGestures` + `+`/`−`/`Fit`/`Follow` controls) displaying unselected alternatives as dashed slate-cyan lines, the active route via `MapColoredSegment` speed bands (`≥100` cyan, `75–99` emerald, `45–74` amber, `<45` crimson, unpaved dashed orange), speed-colored breadcrumb trail (`TollTrailPoint.limitKmh`), prioritized tappable limiter pins (`T`, `C`, `B`, `S`, `R`, `X`, `U`, `!`, `P`) with selection callout strip, `A`/`B` pins, rotated directional vehicle arrow (`gpsStatus.lastBearingDeg`), `N ↑`, dynamic metric scale bar, next-limiter pill, top next-turn maneuver banner, **`OFF ROUTE (> 450 m)`** alert with 1-tap **`Re-route`**, and `OSM · OSRM` attribution.
- **Tabbed Timing Advisor & Clamped Live ETA (`PaceGuardComponents`, `TollTimeCheckScreen`, `MainDiagnosticViewModel`)**:
  - Added 4 centered inner tabs inside `TimingAdvisorCard`: **`Summary`** (Legal Min · OSRM Est · Safe Pace / Live ETA · Arrive By), **`Turns`** (projected OSRM maneuvers), **`Limiters`** (tappable sorted list synced with the map), and **`Sources`** (stacked provenance bar + road-by-road authority table).
  - `RoadTimingAnalyzer.computeLiveNavProgress(...)` clamps blended speed to `effectiveAvgSpeedLimitKmh` and hides `livePaceEtaSec` when off-route or pre-trip (`!isTripActive`) so overspeeding/off-route states never display misleading ETAs.
  - Zero edits required to `MainActivity.kt` (keeping `MainActivityKt` safely below the 64 KB JVM bytecode limit); fixed the `Icons.Filled.ViewQuilt` deprecation warning in `TollTimeCheckScreen.kt`.
- **Tests, Build & Live Verification (`RoadTimingAnalyzerTest`, `HA1Z4ZWP`)**:
  - Added unit tests for lane-aware `resolveSpeedLimit`, `DE:motorway` = `130`, `parseOsrmRoutes` (3 routes, maneuvers, symbols), `labelRouteOptions`, `computeLiveNavProgress` (on-route & off-route `livePaceEtaSec == null`), and `parseNominatimReverse` area/region extraction.
  - Final build: **`67` suites / `363` tests / `0` failures**, `compileReleaseKotlin` passed, **`Lint: 0 errors` (`101` warnings)**, APK **`108,979,724` bytes**.
  - Live-verified on `HA1Z4ZWP`: `NH75 → Kempegowda International Airport` (`182.9 km`, `OSM LIVE`, `90% OSM / 10% Nat'l`, `Turns (25)`, `Limiters (20)` tap-highlight sync, `Sources` stacked bar); `NH75 → Krishnagiri` (**2 real OSRM routes**: `Shortest 131.5 km · 2h 45m · via NH48 · OSM 62% / Nat'l 38%` vs `Fastest 153.5 km · 2h 20m · via NH42 · OSM 1% / Nat'l 99%`, live chip switching, zoom `100 km → 50 km`, auto-start tracking with `Go straight onto NH75 · 36.9 km`, `School Zone · 258m`, `R · Roundabout · 84.6 km`, `Live ETA 2h 10m`, off-route banner `67.7 km off path`, pre-trip `Safe Pace` tile, and **`ERROR_LINES: 0`** in `logcat`).

### 3.29 Always-On GPS & Gyro Trip Recorder, Bumps/Rash Detection, Auto Toll-to-Toll & Full Export
- **Pure-Kotlin Engines (`TripTelemetryModels.kt`, `TripDataExporter.kt`)**:
  - `GpsFixFilter`: rejects invalid coordinates, weak accuracy (`> 85 m`), non-monotonic timestamps, and teleport jumps (`> 280 km/h` implied speed across `0.25–15 s`), exposing exact filtered/rejected counts.
  - `MotionEventDetector`: tunable `BumpSensitivity` (`HIGH=0.36g`, `NORMAL=0.52g`, `OFFROAD=0.78g`); detects `BUMP` (with `MILD`/`MODERATE`/`SEVERE`, allowing sharp `>= 0.85g` vertical tap check even stationary), `HARSH_BRAKE`, `HARSH_ACCEL`, `HARSH_CORNER` (lateral `g` + gyro yaw rate), `SWERVE` (rapid yaw sign reversal within `1.2 s`), and `OVERSPEED` (`> 8 km/h` over limit), with desk-handling suppression (`< 3 km/h`), per-type cooldowns, and fair `0–100` `smoothnessScore` (separate road bumps from driver-controlled rash events). Fixed first-event cooldown bug when `timestampMs < cooldownMs`.
  - `AutoTollMatcher`: heading-aware upcoming toll ranking (ignores plazas behind vehicle when bearing delta `> 78°`, blends active route + forward-corridor OSM Overpass + built-in `TollCorridorCatalog` fallback), hysteresis crossing detection (`160 m` enter / `280 m` exit re-arm / `45 s` cooldown), automatic `TollToTollLeg` rotation (recording bumps by severity, rash breakdown, avg/max speed, and smoothness score inside each toll-to-toll segment), and active-leg verdict (`ON PACE` / `EASE OFF` / `REST BEFORE TOLL` / `CLEAR`).
  - `TripDataExporter`: formats `FULL_JSON`, `GPS_CSV`, `EVENTS_CSV` (incl. accel X/Y/Z `g` + gyro X/Y/Z `°/s`), `TOLL_LEGS_CSV`, and `GPX` (`<trkpt>` + `<wpt>` for toll gates, bumps & rash events) with strict RFC-4180 CSV & XML escaping.
- **Hardware Sensors, Crash-Safe Storage & Always-On Foreground Service (`AndroidMotionImuTracker`, `TripTelemetryStore`, `TripTelemetryForegroundService`, `AndroidManifest.xml`)**:
  - `AndroidMotionImuTracker`: captures `TYPE_LINEAR_ACCELERATION` (or `TYPE_ACCELEROMETER` high-pass fallback) + `TYPE_GYROSCOPE` at `SENSOR_DELAY_GAME` (~50 Hz), rotation-remapped via `DisplayManager`.
  - `TripTelemetryStore`: crash-safe append-only NDJSON logs under `filesDir/trip_telemetry/` (`8 MB` rolling cap on GPS log) + zero-permission **`MediaStore.Downloads`** export (`Downloads/OpenOBD/`) and `FileProvider` Share Sheet (`cacheDir/telemetry_exports/`).
  - `TripTelemetryForegroundService`: proper Android `foregroundServiceType="location"` service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`) with ongoing notification + `Stop` action; auto-resumes if left ON and survives navigating away from the app.
  - Added `OnlineRoadIntelligenceClient.fetchForwardTollBooths(...)` (polite 14 s cooldown + 180 s spatial cache) to suggest upcoming toll gates even with **no destination entered**.
- **UI & Map Integration (`TripRecorderUiComponents.kt`, `LiveRouteLimiterMap.kt`, `TollTimeCheckScreen.kt`, `MainDiagnosticViewModel.kt`)**:
  - Compact `AutoTollAndRecorderStrip` (Always-On `Switch`, live GPS quality/rejected count, bump/rash counts, smoothness score, `Next Toll` + `Last Toll` crossing elapsed/avg/verdict, 1-tap `Mark Toll`, and `Data` button).
  - `TripRecorderExportDialog`: live gyro/accel/peak-g readout, sensitivity chips, one-tap download for all 5 formats + `Share`, `Scan Tolls`, `Mark Toll Now`, completed toll-to-toll legs, recent events feed, and confirmed `Clear Logs`.
  - `LiveRouteLimiterMap` plots auto-suggested `upcomingToll` (`T` pulsing cyan pin even with no destination route) and captured bumps (orange diamond) & rash events (crimson diamond).
  - Zero edits to `MainActivity.kt` (still safely below JVM 64 KB bytecode limit).
- **Tests, Build & Live Verification (`TripTelemetryAndAutoTollTest`, `HA1Z4ZWP`)**:
  - **`68` suites / `367` tests / `0` failures**, `compileReleaseKotlin` passed, **`Lint: 0 errors` (`101` warnings)**, APK **`108,982,941` bytes**.
  - Live-verified on `HA1Z4ZWP`: `TripTelemetryForegroundService` running (`isForeground=true foregroundId=4108 types=0x00000008`) even after pressing Android Home; live Bosch **`bmi3xy gyro` (50 Hz)** + **Linear Acceleration Sensor**; `GPS: 34 pts · 3 jump/weak filtered`; **`Next Toll: Toll Plaza · 101.4 km (~111m)`** + **`Last: Toll Plaza (12.874 · 00:31 ago · 0 km/h · 0b/0r · ON PACE)`**; all 5 real export files written to `/sdcard/Download/OpenOBD/` (`json 12K`, `gps csv 3.2K`, `gyro events csv 173B`, `toll legs csv 246B`, `gpx 3.7K`); **`ERROR_LINES: 0`** in `logcat`.

### 3.30 Dear Gormint ("Bump Bill"), Offline Indian Road Authority Directory & Live Map Integration
- **Credits & Licensing (`THIRD_PARTY_NOTICES.md`)**:
  - Inspired by **Pankaj Tanwar** (`@the2ndfloorguy`, `Pankajtanwarbanna/dear-gormint`, `MIT`).
  - Bundles **`app/src/main/assets/deargormint/authorities.json`** (`72.8 KB`, `version: 2026-12-17`, `MIT`) from `aieduservices/dear-gormint-web` covering `MoRTH`, `NHAI` (`1033`), `NHIDCL`, **36** Indian State PWDs, **34** Municipal Corporations, and 6 statutory legal-basis citations (`NH`, `SH`, `MDR`, `URBAN`, `RURAL`, `UNKNOWN`).
- **Pure-Kotlin Billing, Authority Resolver & Email Composer (`DearGormintModels.kt`)**:
  - `DearGormintBillingEngine`: exact **₹10 Minor**, **₹50 Major**, **₹200 Severe**, and **₹250 bad-stretch surcharge** (when any Major or Severe impact occurs), `DG-YYYYMMDD-XXXX` Report IDs, worst-spots ranking with Google Maps links, and RFC-4180 CSV export (`formatJoltsCsv`). Maps `BUMP` events (`HARSH_BRAKE` etc. excluded from pothole billing) + manual `Mark Pothole` spots.
  - `IndianRoadAuthorityResolver`: routes `NH`/`NE`/expressway/trunk → **NHAI**, `SH`/`MDR` → **State PWD**, city-matched roads → **Municipal Corporation** (e.g., `Greater Bengaluru Authority (GBA)` / `comm@bbmp.gov.in` / helpline `1533`), always copying **MoRTH** (`js.morth@gov.in`) and attaching the exact legal-basis paragraph.
  - `DearGormintEmailComposer`: drafts `"Dear Respected Government — Pothole Bump Bill #DG-..."` with itemized totals, Google Maps links, legal citation, live map URL (`deargormint.com/map`), satire disclaimer, and Pankaj Tanwar credit.
- **Offline Store, Photo Marks & Optional Official `API.md` v1 Client (`DearGormintRepository.kt`)**:
  - Persists ride invoices (`invoices.jsonl` with all-time `₹` total), manual pothole marks (`manual_marks.jsonl` + optional camera JPEG compressed `<= 1600 px` via `FileProvider` `deargormint_photos/`), and privacy-first opt-in config (`anonymousSharingEnabled = false` by default).
  - Implements exact `API.md` v1 endpoints (`GET /v1/stats`, `GET /v1/potholes`, `POST /v1/jolts`, `POST /v1/potholes/{id}/verify`) **only** when the user configures an explicit API base URL and respects `forceOfflineMode` & opt-in sharing (never invents/hardcodes fake endpoints; `deargormint.com/map` and `/feed` open directly in browser).
- **UI & Safe Pace Guard Integration (`DearGormintScreen.kt`, `TripRecorderUiComponents.kt`, `TollTimeCheckScreen.kt`, `MainDiagnosticViewModel.kt`)**:
  - 1-tap **`₹ Bill`** badge inside `AutoTollAndRecorderStrip` opening the 4-tab `DearGormintDialog`: **`Bump Bill`** (itemized invoice + `JoltIntensityBarChart` Canvas + authority card + expandable `Legal Basis` + **`Mark Pothole`** camera flow + **`Draft Email`** + **`Save Ride Bill`** + **`Open in Maps`**), **`India Map`** (`deargormint.com/map` + `deargormint.com/feed` + local/remote pin map with `Still there` / `Fixed` verification), **`History`** (`All-Time Bump Bill` + saved invoices), and **`Credits & API`** (opt-in sharing toggle, optional API v1 URL, safety warning, disclaimer, and MIT repo links).
  - Zero edits to `MainActivity.kt`.
- **Tests, Build & Live Verification (`DearGormintTest`, `HA1Z4ZWP`)**:
  - **`69` suites / `369` tests / `0` failures**, `compileReleaseKotlin` passed, **`Lint: 0 errors` (`104` warnings)**, APK **`109,077,949` bytes**.
  - Live-verified on `HA1Z4ZWP`: auto-resolved real live location to **`Greater Bengaluru Authority (GBA)` (`URBAN`, `To: comm@bbmp.gov.in`, `CC: js.morth@gov.in`, `Helpline: 1533`)**, expanded **`Legal Basis`**, saved ride bill, verified all 4 tabs (`Bump Bill`, `India Map`, `History`, `Credits & API`), and confirmed **`ERROR_LINES: 0`** in `logcat`.


### 3.31 Fastest-First Routing, Toll / Expressway Only Option & Dear Gormint–Enriched Live Toll Gates
- **Fastest-First Default & `Toll / Expressway Only` Routing (`RoadLimiterModels.kt`, `OnlineRoadIntelligenceClient.kt`, `MainDiagnosticViewModel.kt`)**:
  - `RoadTimingAnalyzer.labelRouteOptions(raw, preferTollRoads)` always sorts the fastest route (`realisticSafePaceSec`, tie-broken by `osrmBaselineSec`) to index `0` so slower shortcuts never steal the default selection.
  - Added `preferTollRoads: Boolean` toggle (`RoutePlannerCard` chip, `ActiveRouteStrip` `Toll` pill, and map route-chip row): prioritizes fastest toll/expressway routes (`hasTollRoad || expresswayCoveragePct >= 30`), probes one toll-biased OSRM waypoint via the closest forward `TollCorridorCatalog` plaza (`<= 1.38×` straight / `<= 1.42×` distance, `<= 45°` bearing delta) when OSRM omits a toll route, and shows an honest notice when no toll/expressway alternative exists.
  - Route option chips display **`TOLL · X`**, **`Exp %`**, and **`Xm faster`** savings.
- **3-Source Toll Gate Fusion & Intercity `> 220 km` Fix (`OnlineRoadIntelligenceClient.kt`, `RoadLimiterModels.kt`)**:
  - Fuses OSM Overpass `barrier=toll_booth` (`operator`, `fee`, `payment:fastag`/`payment:electronic_toll_collection`, `lanes`), OSRM `intersections[].classes` (`"toll"`), and built-in `TollCorridorCatalog` plazas.
  - Fixed two live-discovered issues: (1) rich live `OSM` booths now beat `CATALOG` names during 400 m dedup (preserving `operator`, `fee`, `FASTag`, `lanes`), plus same-name opposite-direction booths within `1.5 km` merge into one plaza; (2) Overpass **`out tags`** omitted `lat`/`lon` — fixed both `buildRouteTollBboxQuery` (`220–750 km` intercity routes, `out 200;`) and `fetchForwardTollBooths` (`out 60;`) to include full coordinates, and widened `TOLL_BOOTH` corridor matching from `0.16 km` → `0.45 km`.
  - Updated `lastLat`/`lastLon` on re-route so the map viewport never stretches to a previous city's stale GPS fix.
- **Dear Gormint Toll Enrichment & Live UI (`DearGormintModels.kt`, `LiveRouteLimiterMap.kt`, `PaceGuardComponents.kt`, `TollTimeCheckScreen.kt`)**:
  - Added `DearGormintTollEnricher`: enriches every `RouteTollGateDetail` from the bundled MIT `authorities.json` (`NHAI`/`PWD`/`City Corp`, phone e.g. `1033`, email, portal, legal act citation) and computes non-double-counted per-section `bumpCount` and `₹` Bump Bill using point-to-segment assignment; `DearGormintInvoice` includes `tollCorridorSummary` in drafted emails.
  - `LiveRouteLimiterMap` draws priority `-2` **`T1..Tn` pill badges** (never suppressed by crowding; emerald = `PASSED`, cyan with pulsing ring = `NEXT`, cyan-aqua = `AHEAD`), hit-tests toll gates first, displays an always-visible **Live Toll Gate Ribbon** (with acronym shortening like `NHAI 1033`), and opens a compact **Selected Toll Gate Detail Strip** showing source, FASTag/fee honesty, authority contact, section bump bill, and `Mark` action.
  - Added **`PaceDetailTab.TOLLS`** (`Tolls (X)`) tab inside `TimingAdvisorCard`; kept **`0` edits to `MainActivity.kt`**.
- **Tests, Build & Live Verification (`TollRoutingAndEnrichmentTest`, `HA1Z4ZWP`)**:
  - **`70` suites / `376` tests / `0` failures**, `compileReleaseKotlin` passed with `0` warnings on edited code, **`Lint: 0 errors` (`105` warnings)**, APK **`109,082,808` bytes**.
  - Live-verified on `HA1Z4ZWP`:
    - `Bengaluru Urban → Krishnagiri` (`66.4 km`, `OSM LIVE`, `85% OSM / 15% Nat'l`): live **`Elevated Section/ Electronic City` (`NHAI · 1033 · rajmargyatra@nhai.org`)** + **`Attibele (BETL)`**, compact **Selected Toll Gate Detail Strip**, and **`Toll / Exp Only: ON`** toggle switching to **`Toll Fastest`**.
    - `Bengaluru Urban → Chennai` (`335.6 km`, `OSM LIVE`, `24% OSM / 76% Nat'l`): **`Tolls (7)`** with all **`T1..T7`** badges plotted across the full route, **Live Toll Gate Ribbon** (`Passed 0/7 · Next: Toll Plaza · 30.9 km (~41m) · Public Works Dep 080-22251548`), forward **Auto-Toll Scanner** (`Next Toll: Toll Plaza · 23.0 km (~25m)`), and **`ERROR_LINES: 0`** in `logcat`.
