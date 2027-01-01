---
id: ops/decisions
axis: ops
modules: [domain, data, engine, app]
applies_to:
  - "docs/ops/DECISIONS.md"
depends_on:
  - horizontal/architecture
max_lines: 75
max_bytes: 11500
---
# Architecture Decision Records (ADRs) — Gekka (`com.aex.gekka`)

> Compact architectural memory tagged by owning Vertical/Horizontal slice. Keep rationale crisp; superseded ADRs stay 1-line pointers.

| ID | Date | Slices | Decision | Rationale |
| :--- | :--- | :--- | :--- | :--- |
| **ADR-001** | 2026-12-26 | `H:arch`, `H:engine` | **Native Android (Kotlin + Compose + Camera2 + GLES 3.2)** | Low-latency access to S25U Camera2 HAL, Extensions, MediaCodec surface & GLSL 3D LUT shaders. |
| **ADR-002** | 2026-12-26 | `V:camera`, `V:gallery` | **Full Camera2 App + Gallery Re-Preset Editor** | Non-root apps cannot invoke Samsung proprietary 200MP/Expert RAW; pairing Camera2 + Editor grades both Gekka & Stock shots identically. |
| **ADR-003** | 2026-12-26 | `V:camera`, `V:hints-pro` | **Zero-Jargon Surface UX + Hidden Mode Pro** | Surface exposes curated presets + 4 human sliders; manual ISO/SS/MF/WB stays hidden in `Settings > Lanjutan & Lab`. |
| **ADR-004** | 2026-12-26 | `H:engine`, `V:presets` | **Single Shared GLSL Color Pipeline** | Viewfinder OES, photo FBO, live-LUT video & Editor compile identical `ShaderSources.kt` math for 100% WYSIWYG parity. |
| **ADR-005** | 2026-12-26 | `H:engine`, `V:camera` | **Dynamic Runtime Lens & Extension Discovery** | No hardcoded Samsung physical IDs across One UI updates; falls back gracefully when a lens lacks a requested Extension. |
| **ADR-006** | 2026-12-26 | `ops` | **Doc-First Workflow & Deferred Deployment** | Living `docs/` updated after every task; deployment/ADB deferred until explicitly triggered *(evolved by ADR-022)*. |
| **ADR-007** | 2026-12-26 | `H:app-ui` | **Official Brand: Gekka (`by AEX`), `com.aex.gekka`, `DCIM/Gekka`** | Standalone release-ready photography identity *(icon evolved to Golden Gecko-Camera emblem in ADR-020/ADR-032)*. |
| **ADR-008** | 2026-12-26 | `H:arch`, `V:camera` | **3-Tier Galaxy Flagship Support + Standard Fallback** | Hero calibration for S25U (`SM-S938*`), verified S22–S25/Z Fold/Flip, graceful fallback on Android 12+ (`minSdk 31`). |
| **ADR-009** | 2026-12-26 | `V:gallery`, `V:settings` | **Opt-In Leica-Style Signature Frame (Default OFF)** | Optional editorial device/preset border (`GALAXY <MODEL> • <PRESET> • GEKKA`) without mutating source photos. |
| **ADR-010** | 2026-12-26 | `H:data` | **Atomic JSON `PresetCatalogDiskStore` over Room/KSP** | Zero annotation-processor overhead, sub-2ms `fd.sync()` atomic writes, easy JVM disk testing. |
| **ADR-011** | 2026-12-26 | `H:arch` | **4-Module Clean Architecture (`:domain`, `:data`, `:engine`, `:app`)** | `:domain` pure JVM; `:data` & `:engine` depend only on `:domain` (`BitmapGrader`); `GekkaAppContainer` is sole Composition Root. |
| **ADR-012** | 2026-12-26 | `H:arch`, `H:data` | **Play Store Compliance: No Broad Storage / No Portrait Lock** | System Photo Picker + scoped `DCIM/Gekka` MediaStore; no `READ_MEDIA_IMAGES`, no fixed portrait lock (Z Fold compliant). |
| **ADR-013** | 2026-12-26 | `H:data`, `H:app-ui` | **DataStore + Gson + ExifInterface (No `INTERNET`)** | 100% offline, zero Data Safety collection; R8 keeps Gson DTOs via `data/consumer-rules.pro`. |
| **ADR-014** | 2026-12-26 | `H:arch`, `H:domain` | **JDK 21 Toolchain & Centralized Constants/Resources** | Reproducible builds; zero scattered magic constants (`GekkaConstants`, `GekkaPalette`, `GekkaStringMapper`). |
| **ADR-015** | 2026-12-26 | `H:arch`, `ops` | **Strict SRP Small Files (`<= ~180 LOC`) & Auto-Commit** | Focused single-responsibility files prevent monoliths; verified tasks auto-commit cleanly on `main`. |
| **ADR-016** | 2026-12-26 | `H:arch` | **Android 17 (`compileSdk 37.1`/`targetSdk 37`), AGP 9.5.3 & Zero CameraX** | Latest stable Android 17 + Gradle 9.9.4 + Kotlin 2.5.0 + Compose BOM `2026.12.00`; zero CameraX libs. |
| **ADR-017** | 2026-12-27 | `H:app-ui`, `V:camera` | **Zero-Pill Editorial UI, Right Zoom Rail & Below-Shutter Mode** | AMOLED `#000000` gradient veils, Warm Amber LEDs, right-thumb zoom rail, immovable Shutter (`0px` shift). |
| **ADR-018** | 2026-12-28 | `V:presets`, `V:camera` | **v3.1 Upgrade ("Pro Engine, Point-and-Shoot Simplicity")** | 17 presets (3 tabs + `★ Pilihan` + 12→17 migration), 3 Optical FX, `1.5x Street`, `3:2` ratio, `Lanjutan & Lab` *(superseded by ADR-022)*. |
| **ADR-019** | 2026-12-28 | `H:arch`, `V:hints-pro` | **v3.1 Feasibility Triage & Explicit Exclusions** | No RAW DNG, no CPU-vs-GPU diagnostics, no Histogram/Zebras/Focus Peaking, no manual `NOISE_REDUCTION_MODE` override. |
| **ADR-020** | 2026-12-28 | `H:app-ui`, `V:settings` | **Full Gekka Identity & Golden Gecko-Camera Icon** | End-to-end `com.aex.gekka`, `DCIM/Gekka`, `GEKKA_*`, `EXIF Software = Gekka`, adaptive/monochrome icons. |
| **ADR-021** | 2026-12-30 | `V:gallery`, `V:video`, `V:presets`, `V:hints-pro` | **Editor `Original`, `DATE_ADDED DESC`, Mid-REC Lock, `defaultLutIntensity`, Pro Bypass** | Neutral Editor `Original`, unified `DATE_ADDED DESC` sort, mid-REC hardware lock (no mid-REC FPS/Ext/Flash switch), bit-for-bit reload, auto Extension bypass on manual Pro. |
| **ADR-022** | 2026-12-30 | `ops`, `H:arch` | **Vertical × Horizontal Docs Architecture & Zero-Archive Reset** | 19 frontmatter slices (`horizontal/`, `vertical/`, `maps/`, `ops/`), Single-Owner Boundary, FIFO 10 `PROGRESS.md`, no `docs/archive/`, `check_docs.sh`. |
| **ADR-023** | 2026-12-30 | `H:arch`, `H:engine`, `V:presets`, `V:gallery`, `V:camera` | **v3.2 Optical Soul × Newbie Effortlessness** | 17 bundled `17³` `.cube` LUTs, `1/8-res` `HalationBloomPass` FBO, 2-octave grain, zero-jargon frames/copy, default-open Editor `Preset` + `Potong` crop/straighten. |
| **ADR-024** | 2026-12-30 | `V:camera`, `V:presets`, `V:hints-pro`, `V:settings`, `H:engine` | **v3.3 Anti-Fail Shooting & Live Visual Clarity** | Default-ON Selfie Mirror, warm `SelfieScreenFlashOverlay`, opt-in `DCIM/Gekka/Originals`, S25U `Mode Foto` (`QuickControlTray` slot 6), 1-shot `144×144` live preset thumbs. |
| **ADR-025** | 2026-12-30 | `H:engine`, `H:app-ui`, `V:camera`, `V:presets`, `V:video`, `V:settings`, `V:gallery` | **v3.4 De-Clutter & Invisible Pro Optics** | 4-switch `SettingsSheet`, zero-jump `QuickControlTray`, 28-uniform GLSL AgX roll-off, skin-tone protection, corner CA, `cos⁴` vignette, `FaceMeteringTracker`, Video EIS/Torch, `GekkaHaptics`. |
| **ADR-026** | 2026-12-30 | `H:domain`, `H:data`, `H:engine`, `H:app-ui`, `V:camera`, `V:gallery` | **v3.5 Real-Device Polish & 4-Style Signature Frames** | A73 5G `250ms` face polling + `abortCaptures()`, Predictive Back (except translucent `GalleryActivity`), 4 Signature Frames (`Putih`/`Hitam`/`Polaroid`/`Film 35mm`) *(Collage pruned in ADR-028)*. |
| **ADR-027** | 2026-12-30 | `H:domain`, `H:engine`, `H:app-ui`, `V:gallery`, `V:camera` | **v3.6 Zero-Friction Sharing & Crisp `SoundPool` Shutter** | `140ms` pre-rolled `SoundPool` shutter (`USAGE_ASSISTANCE_SONIFICATION` + `MODE_STREAM` fallback), zero-permission `ShareEntryActivity` (`SEND`/`EDIT`) *(Batch/Collage pruned in ADR-028)*. |
| **ADR-028** | 2026-12-31 | `H:app-ui`, `V:gallery`, `V:camera`, `V:presets` | **v3.6.1 Leica De-Clutter & Anti-Bloat Pruning** | Prunes Collage & Batch Studio; keeps 1-photo `ShareEntryActivity` + 2 Home Shortcuts; `2.5dp` hairline slider, frameless 1-line `PresetCarousel`, Pencil `Edit` icon. |
| **ADR-029** | 2026-12-31 | `V:video`, `V:gallery`, `H:engine`, `H:domain`, `H:data` | **v3.7 Video Capture Essentials & Gallery Frame Grab** | Hardware-honest `VideoEncoderSelector`, `DeviceOrientationTracker.reset()`, `MediaRecorder.pause()/resume()` + GL gating, live-LUT GPU Video Snapshot, `Suara Mic` toggle, Frame Grab. |
| **ADR-030** | 2026-12-31 | `V:camera`, `V:video`, `V:gallery`, `H:engine`, `H:data`, `H:domain` | **v3.8 Final 100% Photo & Video Polish** | Long-press AE/AF Lock, Video `0/3/10s` Timer, Paused Flip, Front Video mirror parity, lossless `<0.5s` `VideoTrimmer` + Mute, `ImageAndVideo` Picker/Share, `Cermin` Crop Flip. |
| **ADR-031** | 2026-12-31 | `H:arch`, `H:engine`, `H:data`, `H:app-ui`, `ops` | **v1.0.0 Deep Hardening, Optional `.jks` Signing & CI/CD** | `versionCode=1`, 35 GL/Camera2/OOM/lifecycle fixes, explicit GPS EXIF strip, fail-safe optional `.jks` signing, `README`/`CHANGELOG`/`RELEASE_GUIDE`, `.github/workflows/{ci,release}.yml`. |
| **ADR-032** | 2026-12-31 | `H:app-ui` | **High-DPI Adaptive Gecko-Iris Aperture Lens Icon** | `mipmap-{mdpi..xxxhdpi}/ic_launcher_foreground.webp` (`62dp` safe halo), satin obsidian `ic_launcher_background.xml`, 6-blade `ic_launcher_monochrome.xml`. |
| **ADR-033** | 2026-12-31 | `V:camera`, `V:video`, `V:gallery`, `H:app-ui`, `H:engine` | **35-Item Newbie UI/UX Honesty & Resilience Sweep** | Persisted permission helper, honest Video Mic + `Interrupted` MP4 save, `bottomHudInsetDp` framing, double-Back REC confirm, `Adjust` preservation, pause-on-drag trim, `48dp` sliders. |
| **ADR-034** | 2026-12-31 | `H:app-ui`, `H:engine`, `H:data`, `V:gallery`, `V:camera` | **21-Bug Adversarial E2E Regression & Pipeline Stabilization** | `GekkaWindowInsets`, dialog height fix, conflated Editor pump + `isNeutralIdentity` fast-path, Gallery zoom/scrubber closures, `nudgeFrameDrain`, `CameraEngine` race & Video `9:16` framing. |
| **ADR-035** | 2027-01-01 | `ops` | **Token-Efficient Workflow v2 (`max_bytes`, `outline.sh`, `verify.sh`, Direct `--for`)** | Splits `--for` into Direct vs Optional Deps, adds `max_bytes` & `<=280ch` caps, `outline.sh` (`>400 L` w/ `"""` skip), `verify.sh` (SARIF 0-warn gate & smart routing), drops `.agents/token-saver.json`. |
| **ADR-036** | 2027-01-01 | `H:domain`, `H:engine`, `H:data`, `V:camera` | **`RAW Organik` Pipeline (`RAW_SENSOR` + GLES 3.2 GPU ISP + Optional `.DNG`)** | Integrates `PhotoSceneBoost.ORGANIC` into Quick Settings `Mode Foto` (`1/3/5`-frame ISO/thermal burst, Malvar-He-Cutler 5×5, 0% sharpen, chroma-only denoise -> `ShaderSources.kt` JPEG; silent JPEG fallback; Lab-only `DCIM/Gekka/RAW/*.dng`). |
| **ADR-037** | 2027-01-01 | `H:arch`, `H:app-ui`, `ops` | **Dagger Hilt 2.61 + KSP 2.3.16 Per-Module DI & Dispatcher Injection** | Replaces manual `GekkaAppContainer` with per-module Hilt (`DataModule`, `EngineModule`, `AppModule`, `DispatcherModule`), pure-JVM `javax.inject` + `@IoDispatcher`/`@DefaultDispatcher`/`@MainDispatcher` qualifiers in `:domain`, `@HiltViewModel` (`@AssistedInject` for `GalleryEditorViewModel`), and `ViewfinderSurfaceBridge`/`GalleryTransitionCache`/`GekkaAppInitializer`; preserves Multi-Activity topology intentionally. |
