# OpenOBD AI — Architecture Overview

OpenOBD AI is a native Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, **OkHttp3**, **CameraX**, **PDFBox-Android**, and **MediaPipe Tasks GenAI**.

## Layered System Architecture

```mermaid
flowchart TD
    subgraph UI["UI Layer (Jetpack Compose)"]
        Shell["MainActivity / OpenObdAppShell"]
        Tabs["5 Core Tabs: Scanner, Live, AI Fix, Manuals, Settings"]
        Tools["Workbench Modals: Cockpit, Dyno, Drag, G-Force, EGT, Acoustics, Wiring, DPF, Full Scan, All Sensors, DTC DB, Battery, TPMS, ECU & Terminal, Pro Suite, Alerts, Part Camera"]
        VM["MainDiagnosticViewModel (AndroidViewModel)"]
    end

    subgraph Domain["Domain Layer (Pure Kotlin Engines)"]
        OBD["Elm327ProtocolEngine · ObdPidRegistry · DtcDecoder · VinAndEcuDecoder · DpfDecoder · ComprehensiveSensorCatalog"]
        Diag["LiveAnomalyDetector · TelemetryAlertEvaluator · RollingTrendBuffer · FuelEconomyEngine"]
        Perf["DragTimingEngine · VirtualDynoEngine · LivePowerEstimator · SimulatedDrumDynoEngine · GForceProcessor · EgtAndTurbineCalculator"]
        NVH["AcousticDsp · AcousticAnalyzerEngine · WiringDiagnosticsEngine · ContinuityTestEngine"]
        BattTpms["BatteryProtocolParser · BatteryTestAnalyzer · TpmsProtocolParser · TirePressureCalculator"]
        AI["AiDiagnosticRouter · CloudAiEngine · LocalMediaPipeEngine · DiagnosticPromptBuilder · OfficialGroundingParser · PartAnalysisParser · RepairGuideParser"]
        RAG["ManualImporter · ManualRetriever"]
        Pro["AutomationEngine · EcuDatabaseEngine · CanFrameParser · DoipProtocolHelper · Kwp2000Helper · I18nCatalogEngine"]
        Export["SessionExportFormatter · TrackSessionExporter · SimulatedDynoReportExporter"]
    end

    subgraph Data["Data & Hardware Layer (Android APIs)"]
        Trans["BleObdTransport · SppObdTransport · WifiObdTransport · SimulatedElm327Transport · AndroidDeviceScanner"]
        Sensors["AndroidGpsSpeedTracker · AndroidGForceSensorTracker · AndroidAcousticCaptureManager · AndroidBatteryHardwareClient · AndroidTpmsClient"]
        DB["OpenObdDatabase (Room v4) · OpenObdDao · OpenObdRepository"]
        Prefs["SettingsRepository (EncryptedSharedPreferences AES-256-GCM)"]
        Media["PartImageProcessor · WiringDiagramRepository · DrumDynoPdfGenerator"]
    end

    Shell --> Tabs & Tools
    Tabs & Tools --> VM
    VM --> OBD & Diag & Perf & NVH & BattTpms & AI & RAG & Pro & Export
    VM --> Trans & Sensors & DB & Prefs & Media
    OBD --> Trans
    AI --> Prefs
    RAG --> DB
```

## Module Responsibilities

| Package | Responsibility |
| --- | --- |
| `com.example` | `MainActivity`, Compose shell (`OpenObdAppShell`), adaptive `NavigationBar` / `NavigationRail` |
| `com.example.ui.theme` | Motorsport dark palette (`ObsidianBlack`, `CarbonSurface`, `CrimsonRedline`, `OfficialCyan`, `TelemetryEmerald`, `AmberWarning`), typography (`Barlow Condensed`, `Inter`, `JetBrains Mono`) |
| `com.example.openobd.data.transport` | Physical BLE GATT, Classic BT RFCOMM SPP, Wi-Fi TCP socket, virtual ELM327 simulator, BLE battery testers, BLE TPMS receivers |
| `com.example.openobd.data.local` | Room v4 database (`openobd_ai.db`) storing scan history, AI chat sessions/messages, vehicle profile, manual documents/chunks, drag runs, and battery tests |
| `com.example.openobd.data.settings` | `SettingsRepository` with AES-256-GCM `EncryptedSharedPreferences`, per-provider isolated API keys, units, Wi-Fi defaults, layout/dyno/alert configs |
| `com.example.openobd.data.sensor` / `location` / `audio` | Hardware accelerometer/linear accel, `LocationManager` GPS up to 10 Hz, parallel multi-mic `AudioRecord` manager |
| `com.example.openobd.data.media` / `wiring` / `export` | EXIF-aware JPEG resizer & private LLM storage, Wikimedia Commons open-source wiring schematic fetcher, Android `PdfDocument` vector dyno sheet generator |
| `com.example.openobd.domain.obd` | Serialized ELM327 command mutex engine, Mode 01/02/03/04/07/09/0A & UDS `0x10`/`0x19`/`0x22`/`0x27`/`0x2E`/`0x2F`/`0x31` helpers, multi-frame ISO-TP parsers, offline DTC catalog |
| `com.example.openobd.domain.ai` | Dual-mode router (Gemini REST with `google_search` grounding / OpenAI-Compatible / on-device MediaPipe Gemma with GPU→CPU fallback) |
| `com.example.openobd.domain.pro` | Custom parameter screen designer/recorder, CAN monitor parser, DoIP (`ISO 13400`) UDP/TCP helper, KWP2000 (`ISO 14230`) helper, ZIP-safe `ecu.zip`/XML importer, plugin/PyCLI runner, 15-language gettext `.po` engine |

## Threading, Concurrency & Safety Model

1. **OBD Bus Serialization**: `Elm327ProtocolEngine` guards every AT/OBD/UDS transaction with a Kotlin `Mutex` and pauses background polling (`_isPollingPausedForTerminal`) during terminal commands, multi-ECU scans, DPF routines, BMS probes, and simulated flash workflows.
2. **BLE Callback Isolation**: `BleObdTransport`, `AndroidBatteryHardwareClient`, and `AndroidTpmsClient` verify `gatt === activeGatt`, validate `status == GATT_SUCCESS` before service discovery, serialize CCCD writes before initial reads, select `ENABLE_INDICATION_VALUE` for indicate-only characteristics, and synchronize incoming ASCII line buffers.
3. **On-Device LLM Memory Safety**: `LocalMediaPipeEngine` serializes inference and loading via `Mutex` and defers `unload()` / `close()` / `onTrimMemory()` via `pendingUnload` when inference is active so native handles are never freed mid-call.
4. **Vehicle Write Safety**:
   - Real-vehicle ECU reprogramming (`0x34`/`0x36`) is explicitly halted after a read-only `0x10 03` / `0x27 01` bootloader probe; full simulated flashing runs only on `SimulatedElm327Transport`.
   - DTC clearing (`Mode 04`), DPF regeneration (`31 01 0F 01`), and DPF adaptation resets (`31 01 0F 02`) are gated by explicit safety locks and precondition checks, and verify post-command ECU state.
   - `ATSH7DF` broadcast header restoration runs in `finally` blocks after physical ECU targeting (`7E0`, `7C0`, etc.).
5. **Security Hardening**:
   - Per-provider API key storage (`cloud_api_key_gemini`, `cloud_api_key_openai`) prevents cross-provider credential leakage when switching endpoints.
   - `android:allowBackup="false"` plus exclusion rules in `backup_rules.xml` and `data_extraction_rules.xml` keep preferences out of cloud backups and device transfers.
   - `EcuDatabaseEngine` enforces entry count (256), per-entry size (16 MB), cumulative extraction size (64 MB), and canonical path boundary checks against ZIP bombs and path traversal.

## Known Technical Debt & Future Refactors

- `MainDiagnosticViewModel.kt` is currently ~4,940 lines and coordinates all feature states; a future minor release should decompose it into scoped feature controllers/state holders (`ObdConnectionController`, `BatteryController`, `AcousticController`, `DynoDragController`, `ProSuiteController`).
- `OpenObdDatabase` uses `exportSchema = false` and `fallbackToDestructiveMigration(true)` at schema version 4; future schema changes should enable exported Room schemas and add explicit `Migration` objects.
- A few Compose deprecation warnings remain (legacy `Icons.Filled.*` instead of `Icons.AutoMirrored.Filled.*`, `LocalClipboardManager` instead of `LocalClipboard`, `TabRow` instead of `PrimaryTabRow`/`SecondaryTabRow`, and pre-API-33 `connectGatt` overload warnings).
