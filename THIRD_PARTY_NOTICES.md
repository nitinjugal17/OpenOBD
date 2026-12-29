# Third-Party Notices

OpenOBD AI integrates code patterns, protocol facts, and offline diagnostic database assets derived from the following third-party open-source project.

## HondaDiagnosticSuite

- **Upstream Repository:** <https://github.com/huhwhatbruh/HondaDiagnosticSuite>
- **Upstream Commit:** `501d4ba`
- **Source License:** GNU General Public License v3.0 or later (`GPL-3.0-or-later`)
- **Integrated Components:**
  - `app/src/main/assets/honda/hondascan.db.bin` — Gzip-compressed offline SQLite database bundled verbatim from `hondascan/data/hondascan.db` (metadata: `HDS 3.105.12 decoded tables (hds-xref)`). Stored with `.bin` extension so Android AAPT2 does not strip the gzip wrapper at packaging time. Contains Honda/Acura systems, CAN discovery rules, packet/signal definitions, converters, DTC descriptions, repair-help texts, ECU ID patterns, DIAG-H bit-mapped DTC tables, and signal help notes.
  - `app/src/main/java/com/example/openobd/domain/honda/` — Kotlin ports of `HondaDiagnosticSuite` VCAN 29-bit addressing, HDS discovery rule evaluator (`honda.rs`), live-data converter equations and bit-field signal decoder (`livedata.rs`, `big.rs`), identity helpers (`ident.rs`: JDM chassis `F190`, Honda 5-3-3 part-number formatting, wildcard ECU matcher), DIAG-H DTC bit-map decoder (`diagh_dtc.rs`), and read-only UDS safety allowlist (`uds.rs`).
  - `app/src/main/java/com/example/openobd/data/honda/HondaDatabaseStore.kt` — Read-only SQLite query layer ported from `db.rs` and `livedata.rs`.

### Upstream Data Provenance Disclaimer

Per the upstream `HondaDiagnosticSuite` README:

> `hondascan.db` is derived from Honda HDS 3.105.12 diagnostic tables and is included for interoperability; the GPL covers the project's code, not Honda's rights in the original diagnostic data.

### License & Copyleft Notice (GPL-3.0-or-later)

Because the ported Honda diagnostic decoder logic in `domain/honda/` and `data/honda/` derives from `GPL-3.0-or-later` source code, any redistribution of binaries incorporating those files must comply with the terms of the GNU General Public License v3.0 or later (including providing corresponding source code and license notices). The full text of GPL-3.0 is available at <https://www.gnu.org/licenses/gpl-3.0.html>.

Honda and Acura are trademarks of Honda Motor Co., Ltd. OpenOBD AI is an independent diagnostic tool and is not affiliated with, sponsored by, or endorsed by Honda Motor Co., Ltd.

### Safety Note

OpenOBD AI's Honda Diagnostic Suite integration is intentionally **read-only** by default: programming sessions (`0x10 0x02`), write-data (`0x2E`), security access (`0x27`), routine execution (`0x31`), IO control (`0x2F`), and download/upload (`0x34`/`0x36`/`0x37`) are blocked in `HondaUdsAllowlist`. Clearing DTCs (`0x14 0xFF 0xFF 0xFF`) requires explicit user opt-in and is blocked on functional broadcast addresses (`0x18DB33F1` / `0x18DBEFF1`).

---

## OBDb (Open OBD Database)

- **Upstream Organization:** <https://github.com/OBDb>
- **Schema Reference:** <https://github.com/OBDb/.schemas> (`signals.json`, `python/can/signals.py`, `python/signalsets/loader.py`, `python/signalsets/year_range.py`)
- **License:** Creative Commons Attribution-ShareAlike 4.0 International (`CC BY-SA 4.0`, <https://creativecommons.org/licenses/by-sa/4.0/>)
- **Required Attribution:**

> Vehicle signal definitions adapted from the OBDb (<https://github.com/OBDb>),
> by OBDb contributors, licensed under CC BY-SA 4.0
> (<https://creativecommons.org/licenses/by-sa/4.0/>).

- **Integrated Components:**
  - `app/src/main/assets/obdb/catalog.bin` — Gzip-compressed offline snapshot index of 940 public OBDb vehicle repositories (stripped of non-vehicle utility repos). Stored with `.bin` (`noCompress`) so Android AAPT2 preserves the gzip archive.
  - `app/src/main/assets/obdb/starter_signalsets.bin` — Gzip-compressed starter pack of 17 popular OBDb `signalsets/v3/default.json` files (`3,873` commands, `8,243` signals; `dbgfilter` stripped for compactness while preserving functional fields and `notice`). Any redistributed modified signal definitions remain under `CC BY-SA 4.0`.
  - `app/src/main/java/com/example/openobd/domain/obdb/` — Pure-Kotlin models, tolerant `v3` parser, bitfield/LSB/two's-complement/scaling/enum decoder, year-range selector, and 11-bit/29-bit `rax` resolver.
  - `app/src/main/java/com/example/openobd/data/obdb/ObdbRepository.kt` — Offline-first cache and dynamic GitHub sync client using `If-None-Match` ETags, rate-limit-aware delta catalog refresh, atomic temp-file writes, and JSON validation before overwriting cached data.

### Maintainer Outreach Notice

Per the upstream OBDb README & signalset `notice`: if you ship a commercial/public product built with OBDb data, get in touch with Clutch Engineering before launch at `obdb@clutch.engineering` and join the Pelican Discord (<https://discord.gg/AdJNJqF5vC>) so maintainers can notify you about vehicle signal fixes and confirm accuracy.

---

## commaai/opendbc

- **Upstream Repository:** <https://github.com/commaai/opendbc>
- **Upstream Commit:** `dfc2b59`
- **License:** MIT License (`Copyright (c) 2020, Comma.ai, Inc.`)
- **Integrated Components:**
  - `app/src/main/assets/opendbc/index.bin` — Gzip-compressed offline catalog index of **92** vehicle DBC files (`5,612` CAN messages, `43,414` signals).
  - `app/src/main/assets/opendbc/dbcs.bin` — Gzip-compressed bundle (`783.3 KB`) containing all **58** standalone `opendbc/dbc/*.dbc` files plus **34** generated DBCs compiled by expanding `CM_ "IMPORT ...";` directives from `opendbc/dbc/generator/`.
  - `app/src/main/java/com/example/openobd/domain/opendbc/` — Pure-Kotlin read-only DBC parser & signal decoder ported from `opendbc/can/dbc.py` (Intel `@1`, Motorola `@0`, signed/unsigned, multiplexing, `VAL_` enums, extended 29-bit IDs).
  - `app/src/main/java/com/example/openobd/data/opendbc/OpendbcRepository.kt` — Offline-first store, GitHub raw sync with `If-None-Match` ETags & validation, and custom `.dbc` importer.

### MIT License Notice

> Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions: The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software. THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED.

---

## Caruspex

- **Upstream Repository:** <https://github.com/SenseiIssei/Caruspex>
- **Upstream Commit:** `ef87c27`
- **Source Code License:** MIT License (`Copyright (c) 2026 SenseiIssei`)
- **Integrated Offline Assets (`app/src/main/assets/caruspex/`, `1.20 MB` total):**
  - `catalog.bin` (`207.2 KB` gz) — **572** brands, **8,751** model generations, **1,279** WMIs, **79** VIN country ranges, **1,752** vehicle dimensions (RDW CC0 / Wikidata CC0), **253** OBD socket locations (`data/obd_sockets.csv`, MIT / NHTSA TSB public domain), **48** engine-code maps (`data/engines/engines.csv`, CC BY-SA 4.0 Wikipedia), and **86** OBDb repo aliases (`data/obdb_aliases.csv`, MIT).
  - `dtc.bin` (`159.1 KB` gz) — **9,364** generic DTCs (`1,379` direct + `7,985` composed) + **6,757** brand-specific DTCs across **36** families (**16,121** total) with severity traffic light (`0..4`), drive advice, `81` plain-English detail cards, causes, self-checks, and cost classes (MIT; facts checked against OBDex CC0, NHTSA & GM public domain).
  - `recalls.bin` (`760.8 KB`, `RCL1\n` block-zlib verbatim from `data/recalls/recalls.z`) — **85** brands, **12,949** official recalls, **1,869** mapped generations (snapshot `2026-12-23`; **RDW** Dutch Vehicle Authority CC0 1.0 + **NHTSA** US road safety authority public domain).
  - `ecus.bin` (`9.8 KB` gz) — **35** brand UDS ECU address maps (**625** rows; MIT, facts from opendbc/OVMS/evDash MIT & OBDb CC BY-SA 4.0).
  - `pids.bin` (`11.0 KB` gz) — **35** curated EV & manufacturer Torque-equation PID packs (**454** PIDs; demo pack excluded; exact per-pack license preserved from `data/pids/ATTRIBUTION.md`):
    - **CC BY-SA 4.0:** `hyundai-ioniq-28`, `hyundai-kona-niro-ev`, `nissan-leaf-ze0-aze0`, `renault-zoe-ph1`, `subaru-solterra` (adapted from OBDb).
    - **Apache-2.0:** `honda-eny1`, `mazda-6e` (`Iternio-Planning-AB/ev-obd-pids`).
    - **CC BY 4.0:** `audi-e-tron-gt` (`anohman77-hub/etron-gt-obd-reference`), `hyundai-elantra-cn7` (`gdincu/HyundaiElantraCN7-OBD2-PIDs`), `stellantis-ecmp` (`EsaHub/EscoEvObdScanner`), `subaru-solterra-more` (`kezarjg/etnga-obd`).
    - **Mixed MIT / Apache-2.0 & MIT / CC BY 4.0:** `mercedes-sprinter-w906` (`sprinter-obd-gauge` MIT / `nomad-dash` Apache-2.0), `subaru-solterra-cells` (`OVMS` MIT / `etnga-obd` CC BY 4.0).
    - **MIT:** remaining EV/body/diesel/petrol packs derived from `OVMS` (`openvehicles/Open-Vehicle-Monitoring-System-3`), `evDash` (`nickn17/evDash`), `model3dbc` (`joshwardell/model3dbc`), `GiuliaAndStelvioDPFMonitor` (`dixtone`), `subaru-obd2-gauge` (`netanelork1-cmd`), and `obd-things` (`JakeIwen`).
  - `vin_extra.bin` (`75.2 KB` gz) — **5,086** VIN model-position rules (public domain / CC0 / CC BY 4.0 open vehicle registers) + **759** JDM chassis frame rules (NZTA CC BY 4.0 & Japan MLIT Public Data License 1.0).
  - `service_guides.bin` (`8.5 KB` gz) — **198** owner's-manual / NHTSA-TSB button-sequence service & oil reset guides + **21** workshop-only notices (MIT, facts only, English wording via `app/src/i18n/new-texts/service.json`).
- **Integrated Code:**
  - `app/src/main/java/com/example/openobd/domain/caruspex/` — Pure-Kotlin models, Torque expression evaluator, ISO 3779 VIN & JDM frame decoder.
  - `app/src/main/java/com/example/openobd/data/caruspex/CaruspexRepository.kt` — Zero-network lazy offline loader with per-brand recall inflation and 3-bucket active DTC triage.
  - `app/src/main/java/com/example/openobd/ui/caruspex/` — 5-tab `CaruspexHubScreen` (`Vehicles`, `DTC Safety`, `Recalls`, `EV & ECUs`, `Service`).

> Adapted datasets under `CC BY-SA 4.0` (OBDb-derived PID packs, engine codes, world vehicle catalogs, WMI subsets) remain licensed under `CC BY-SA 4.0` (<https://creativecommons.org/licenses/by-sa/4.0/>), not the MIT license of the Caruspex code. No GPL-3.0 or CC BY-NC PID packs are included in `pids.bin`.

---

## Dear Gormint (Dear Government)

- **Original Concept & Credit:** **Pankaj Tanwar** (`@the2ndfloorguy`, <https://x.com/the2ndfloorguy>) — original project: <https://github.com/Pankajtanwarbanna/dear-gormint> (`MIT`).
- **Open-Source Website, Live Map & Authority Directory:** <https://deargormint.com> (<https://deargormint.com/map>) — `aieduservices/dear-gormint-web` (<https://github.com/aieduservices/dear-gormint-web>, `MIT`) and `aieduservices/dear-gormint-android` (<https://github.com/aieduservices/dear-gormint-android>, `MIT`).
- **Integrated Components:**
  - `app/src/main/assets/deargormint/authorities.json` — Bundled MIT open directory (`version: 2026-12-17`, 72.8 KB) covering `MoRTH`, `NHAI` (`1033`), `NHIDCL`, **36** Indian State PWDs, **34** Municipal Corporations (with match aliases), and statutory legal-basis citations (`NH`, `SH`, `MDR`, `URBAN`, `RURAL`, `UNKNOWN`).
  - `app/src/main/java/com/example/openobd/domain/deargormint/` & `data/deargormint/` — Pure-Kotlin Bump Bill engine (`₹10` Minor / `₹50` Major / `₹200` Severe / `₹250` bad-stretch surcharge), offline road-authority resolver, email draft composer, ride history & photo mark store, and optional opt-in `API.md` v1 client.
- **Disclaimer:** Satire with a purpose — not affiliated with, endorsed by, or connected to any government body. Amounts are humorous estimates, not real legal claims.

---

## Fog Vision

- **Upstream Repository:** <https://github.com/nsisodiya/fog-vision>
- **Author & Copyright:** **Narendra Sisodiya** (`Copyright (c) 2026 Narendra Sisodiya`)
- **License:** MIT License
- **Integrated Components:**
  - `app/src/main/java/com/example/openobd/domain/fogvision/` — Kotlin port of the 6 presets (`Light fog`, `Dense fog`, `Lane assist`, `Night boost`, `Cartoon`, `Off`), 13 tunable shader parameters, 99.5th-percentile airlight histogram estimator, and full multi-pass GLSL ES 1.00 shaders (`FS_ACC`, `FS_DOWN1`, `FS_DOWN2`, `FS_BLUR`, `FS_FINAL`, `FS_COPY`, `FS_ST`, `FS_BILAT`, `FS_DOG`, `FS_FLOW`, `FS_TOON`).
  - `app/src/main/java/com/example/openobd/data/fogvision/FogVisionGlRenderer.kt` — Native OpenGL ES 2.0/3.0 internal-GPU pipeline supporting zero-copy CameraX `GL_TEXTURE_EXTERNAL_OES` frames, photo/sample textures, Compare split rendering, live FPS/GPU telemetry, and PNG snapshot capture.
  - `app/src/main/java/com/example/openobd/ui/fogvision/FogVisionScreen.kt` — Offline native Compose screen (no WebView, no Google Tag Manager or analytics, zero uploads).
- **Bundled Sample Fog Photographs (`app/src/main/res/drawable-nodpi/`):**
  - `fog_vision_sample_road.jpg` — *Car driving through fog (24364751511)* by **NPS / Hannah Schwalbe** (Public Domain, via Wikimedia Commons).
  - `fog_vision_sample_windscreen.jpg` — *Low visibility in fog near Rocky Mountain House* by **Qwexcxewq** (**CC0 1.0**, via Wikimedia Commons).
- **USB UVC & Wi-Fi RTSP Input Dependencies:**
  - `io.github.mikimn:droiduvc:0.2.1` (<https://github.com/mikimn/polaroid>, **Apache License 2.0**, 16 KB aligned `libuvc` JNI wrapper for USB Video Class webcams, dashcams, and endoscopes).
  - `androidx.media3:media3-exoplayer` & `androidx.media3:media3-exoplayer-rtsp:1.11.2` (<https://github.com/androidx/media>, **Apache License 2.0**, RTSP H.264/H.265 streaming onto OpenGL ES `SurfaceTexture`).

---

## Crankshaft / OpenAuto / AASDK (Android Auto Head Unit Reference)

- **Upstream Repositories:**
  - Crankshaft: <https://github.com/opencardev/crankshaft> (`develop`, **GPL-3.0**)
  - AASDK: <https://github.com/opencardev/aasdk> (`newdev`, **GPL-3.0**)
  - OpenAuto: <https://github.com/f1xpl/openauto> (**GPL-3.0**)
- **Integration Approach:** Clean pure-Kotlin re-implementation inspired by Crankshaft's head-unit UX (USB hotplug AOAP launcher, day/night switching, RHD/LHD driver position, reverse camera overlay with guidelines, wireless TCP `:5277` & BT RFCOMM bootstrap framing) and referencing public AAP/GAL wire message IDs and protobuf field numbers from `aasdk`. No native C++/Qt/`libusb`/OpenSSL code is copied, and **no** upstream embedded vendor certificate/private key pairs are included.
- **Certificate & Pinning Disclaimer:** OpenOBD AI generates an on-device self-signed RSA-2048 X.509 certificate for TLSv1.2 framing (suitable for DHU/developer servers, custom clients, and loopback verification) and allows users to import their own authorized PKCS#12 (`.p12`/`.pfx`) certificate. Android Auto is a trademark of Google LLC; OpenOBD AI is not affiliated with or endorsed by Google LLC.

---

## speed785/open-mechanic

- **Upstream Repository:** <https://github.com/speed785/open-mechanic>
- **Upstream Commit:** `fc01063`
- **License:** MIT License
- **Integrated Offline Assets & Rules:**
  - `app/src/main/assets/mechobdium/open_mechanic_dtcs.bin` (`4,867` B gz) — **522** curated DTCs (`P0`/`U0`/`C0`/`B0`) with structured `severity` (`info`/`warning`/`critical`) and `category` (`11` vehicle systems).
  - Conservative severity/urgency escalation rules and safety disclaimer adapted into `domain/mechobdium/ObdiumOfflineExplainer.kt`.

---

## provrb/obdium

- **Upstream Repository:** <https://github.com/provrb/obdium>
- **Upstream Commit:** `d27529b`
- **License:** GNU General Public License v3.0 (`GPL-3.0`)
- **Integrated Offline Assets & Logic (`47,255` B gz across 4 `.bin` bundles):**
  - `app/src/main/assets/mechobdium/obdium_dtcs.bin` (`40,316` B gz) — **4,655** DTC descriptions from `backend/data/code-descriptions.sqlite` (`P0`/`P1`/`P2`/`P3`/`B1`/`B2`/`C1`/`C2`/`U0`/`U1`/`U2`).
  - `app/src/main/assets/mechobdium/obdium_model_pids.bin` (`1,284` B gz) — **127** GM Extended (`GME`) Mode-22 PIDs from `backend/data/model-pids.sqlite`, evaluated via OpenOBD AI's existing `TorqueExpressionEvaluator`.
  - `app/src/main/assets/mechobdium/obdium_pid_infos.bin` (`2,863` B gz) — **165** standard Mode-01 PID reference specs from `backend/src/dicts.rs`.
  - `app/src/main/assets/mechobdium/obdium_replay_requests.bin` (`2,792` B gz) — **1,127** recorded OBD-II responses from `backend/data/requests.json` (labeled strictly `REPLAY`).
  - `domain/mechobdium/ObdiumOfflineExplainer.kt` — Pure-Kotlin port of `offline_explanation` (SAE J2012 structure) and `status_meaning` (`STORED`/`PENDING`/`PERMANENT`) from `backend/src/explain.rs`.
- **Exclusion Notice:** OBDium's `67 MB` `backend/data/vpic.sqlite.xz` NHTSA MSSQL dump is intentionally excluded to keep the Android APK lean; offline VIN decoding is already provided by Caruspex (`1,279` WMIs, `5,086` model rules, `759` JDM frames).
- **Copyleft Notice:** Components derived from `provrb/obdium` (`GPL-3.0`) remain subject to GNU General Public License v3.0 (<https://www.gnu.org/licenses/gpl-3.0.html>).

---

## NHTSA vPIC API & iFixit API 2.0

- **NHTSA vPIC API:** <https://vpic.nhtsa.dot.gov/api/> — Free US Government (DOT/NHTSA) public domain REST API for 17-digit VIN decoding (`DecodeVinValuesExtended`), WMI lookup (`DecodeWMI`), and model specs (`GetModelsForMakeYear`). No registration or API key required. Optional user-imported standalone SQLite `.db` dumps converted from NHTSA's official MS SQL/PostgreSQL releases are supported offline without inflating the APK.
- **iFixit API 2.0 (Repair Guides):** <https://www.ifixit.com/api/2.0/> — Community-authored automotive & DIY step-by-step repair guides (`suggest`, `guides/{id}`), cached locally for offline reading. *Note:* "Dr. Fixit" is Pidilite's construction waterproofing brand and offers no public automotive API; OpenOBD AI integrates iFixit API 2.0 as the real public repair-guide backend and supports an optional encrypted Bearer key or custom HTTPS FixIt-compatible base URL.

---

## Wal33D/dtc-database

- **Upstream Repository:** <https://github.com/Wal33D/dtc-database>
- **Upstream Commit:** `a39716f`
- **License:** MIT License
- **Integrated Offline Asset:** `app/src/main/assets/connectors/wal33d_dtcs.bin` (`135,605` B gz / `132.4 KB`) — **18,655** OEM-aware DTC definitions (**12,122** unique codes across **33** manufacturers, `GENERIC` + brand-specific `P1xxx` collision checks).

---

## gor3a/vehicle-makes-models

- **Upstream Repository:** <https://github.com/gor3a/vehicle-makes-models>
- **Upstream Commit:** `91d1a6a`
- **License:** Code under **MIT License**; Data under **Open Database License (`ODbL 1.0`)** (`LICENSE-DATA`).
- **Attribution:** Make, model, generation, engine, performance, and dimension facts were compiled and normalized from publicly available information on autoevolution.com (see upstream `LICENSE-DATA` for share-alike obligations).
- **Integrated Offline Asset:** `app/src/main/assets/connectors/gor3a_engines.bin` (`627,567` B gz / `612.9 KB`) — **31,520** engine/powertrain variants across **161** makes (including `Honda`, `Hyundai`, `Maruti Suzuki`, `Suzuki`, `Tata`, `Mahindra`, `Toyota`, `Kia`, `MG`, `Volkswagen`, `BMW`, `Ford`).

---

## MeterApp/vehicle-db

- **Upstream Repository:** <https://github.com/MeterApp/vehicle-db>
- **Upstream Commit:** `3287463`
- **License:** ISC License (underlying national registers and catalogs retain their respective public-data / CC-BY / OGL / factual-name attributions documented upstream).
- **Integrated Offline Assets (`488,320` B gz / `476.9 KB`):**
  - `app/src/main/assets/connectors/meterapp_meta.bin` (`176,144` B gz) — **24** global data sources, **7** vehicle types, **1,649** makes, **40,452** model names.
  - `app/src/main/assets/connectors/meterapp_models.bin` (`312,176` B gz) — **49,130** grouped `(make, model, type)` entries expanding to **228,513** model-year records (1931–2027), including Indian manufacturer/sales catalogs alongside US, UK, EU, NL, NZ/JP, MY, AU, and BR registries.

---

## foerbsnavi/OBDex

- **Upstream Repository:** <https://github.com/foerbsnavi/OBDex>
- **Upstream Commit:** `9ba1ffa`
- **License:** Data under **CC0 1.0 Universal** (`LICENSE-DATA`, Public Domain); accompanying code under **MIT License** (`LICENSE-CODE`).
- **Integrated Sharded Offline Assets (`3,156,979` B gz / `3.01 MB` across 9 `.bin` files):**
  - `app/src/main/assets/obdex/obdex_index.bin` (`99,476` B gz / `97.1 KB`) — **9,533** reviewed generic OBD-II codes index (title, difficulty, DIY flag, EUR cost & hour estimates, MIL/emissions/drive-cycle/limp-mode flags).
  - `app/src/main/assets/obdex/obdex_{P0,P2,P3,B0,C0,U0,U3}.bin` (`3,054,593` B gz total) — Lazily loaded family prose shards with full English descriptions, affected components (mapped to 3D Car X-Ray parts), likelihood-ranked causes, symptoms, related codes, and authoritative reference URLs.
  - `app/src/main/assets/obdex/obdex_pids.bin` (`2,910` B gz / `2.8 KB`) — **132** Mode-01 (`119`) and Mode-09 (`13`) PID definitions used for live data sync range validation.

---

## Operation CHARM (`charm.li`) & LEMON Manuals (`lemon-manuals.la`) — External On-Demand Reader Links

- **Upstream Sites:** <https://charm.li/> (~1982–2014) and <https://lemon-manuals.la/> (1960–2025)
- **Bundled Content:** **None.** Zero manual pages, diagrams, or datasets are bundled inside the OpenOBD AI APK.
- **Integration Behavior:** `domain/charm/OperationCharmModels.kt`, `data/charm/OperationCharmRepository.kt`, and `ui/charm/OperationCharmScreen.kt` fetch single same-origin public `https://charm.li/` or `https://lemon-manuals.la/` HTML pages and diagram PNGs politely on explicit user tap (no bulk crawling, no anti-bot/rate-limit bypass; redirects off-origin are rejected; reads are capped at `3 MB` for indexes / `1 MB` per document) and cache opened pages locally for offline viewing. All linked content remains the property/attribution of its respective archive and Right-to-Repair contributors.

---

## Federated 4-Layer External APIs & Links (`domain/stack/`, `data/stack/`, `ui/stack/`)

- **Bundled Copyrighted Content:** **None.** Zero `boodmo` catalogs, zero `cardiagn.com` manuals, zero `AllDataSheet`/`SamacSys`/`MatWeb` dumps, and zero commercial API keys are bundled in OpenOBD AI.
- **Public Free API (No Key):** **PubChem PUG REST** (`https://pubchem.ncbi.nlm.nih.gov/rest/pug`, US NIH/NCBI) — queried live on explicit user tap with atomic local caching for fluid/refrigerant/insulation chemical & GHS safety specs.
- **Optional User-Key Free-Tier APIs:** **Nexar (Octopart) GraphQL** (`https://api.nexar.com/graphql`) and **DigiKey Product Information v4** (`https://api.digikey.com/products/v4`) — keys stored locally via AES-256-GCM `EncryptedSharedPreferences`.
- **External Browser Handoffs:** `boodmo` (`boodmo.com`), `CardiagN` (`cardiagn.com`), `AllDataSheet` (`alldatasheet.com`), `SamacSys Component Search Engine` (`componentsearchengine.com`), `MatWeb` (`matweb.com`), `open-vehicle-control-system/dbc` (MIT, GitHub), and `BogGyver/opendbc` (MIT, GitHub). All offline IC entries in `FederatedStackEngine.AUTOMOTIVE_IC_SPECS` are concise engineering reference notes explicitly marked to be verified against official manufacturer datasheets.
- **Offline Asset Vault (`domain/vault/`, `data/vault/`, `ui/vault/`):** Stores on-demand user-initiated downloads (PubChem 2D structure PNGs, `charm.li` diagram PNGs, MIT `open-vehicle-control-system/dbc` `.dbc` files, user-key Nexar/DigiKey PDFs) and user-imported/shared files locally only (`filesDir/asset_vault/`); zero third-party images, PDFs, or catalogs are bundled in the APK.

---

## Obscura (`h4ckf0r0day/obscura`) — Optional Companion MCP Server Integration

- **Upstream Repository:** <https://github.com/h4ckf0r0day/obscura>
- **License:** **Apache License 2.0**
- **Bundled Binaries/Code:** **None.** Zero Obscura executables, Rust crates, or V8 libraries are bundled inside the OpenOBD AI APK.
- **Integration Behavior:** `domain/obscura/ObscuraModelsAndPlanner.kt`, `data/obscura/ObscuraMcpClient.kt`, `data/obscura/ObscuraAutomationEngine.kt`, and `ui/obscura/ObscuraAutomationScreen.kt` implement a standard Streamable HTTP MCP JSON-RPC 2.0 client (`POST /mcp`, optional encrypted `Authorization: Bearer` token, native zero-`Origin` caller) with polite Android Direct HTTPS fallback when no companion server is configured. OpenOBD AI never enables `--stealth`, fingerprint spoofing, or anti-bot/CAPTCHA evasion; any `HTTP 403`/`401`/`429`, Cloudflare/Turnstile/CAPTCHA, or login gate halts automation immediately and routes the user to visible browser + `ACTION_SEND` Share-Back into the Offline Asset Vault.
