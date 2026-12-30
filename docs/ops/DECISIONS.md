---
id: ops/decisions
axis: ops
modules: [domain, data, engine, app]
applies_to:
  - "docs/ops/DECISIONS.md"
depends_on:
  - horizontal/architecture
max_lines: 90
---
# Architecture Decision Records (ADRs) — Gekka (`com.aex.gekka`)

> Compact architectural memory tagged by owning Vertical/Horizontal slice. Keep active rationale crisp; superseded ADRs remain 1-line pointers.

| ID | Date | Slices | Decision | Rationale |
| :--- | :--- | :--- | :--- | :--- |
| **ADR-001** | 2026-12-26 | `H:arch`, `H:engine` | **Native Android (Kotlin + Compose + Camera2 + OpenGL ES 3.2)** | Direct low-latency access to S25U Camera2 HAL, Extensions, MediaCodec surface & GLSL 3D LUT shaders. |
| **ADR-002** | 2026-12-26 | `V:camera`, `V:gallery` | **Full Camera2 App + Gallery Re-Preset Editor (Non-Root Stock One UI)** | Non-root apps cannot invoke Samsung proprietary 200MP/Expert RAW pipelines; pairing Camera2 + Gallery Editor grades both Gekka and Stock Camera shots identically. |
| **ADR-003** | 2026-12-26 | `V:camera`, `V:hints-pro` | **Zero-Jargon Surface UX + Hidden Opt-In Mode Pro** | Surface exposes curated presets + 4 human Indonesian sliders; manual ISO/SS/MF/WB stays hidden inside `Settings > Lanjutan & Lab`. |
| **ADR-004** | 2026-12-26 | `H:engine`, `V:presets` | **Single Shared GLSL Color Pipeline** | Viewfinder OES, photo capture FBO, live-LUT video & Gallery Editor compile identical `ShaderSources.kt` math for 100% WYSIWYG parity. |
| **ADR-005** | 2026-12-26 | `H:engine`, `V:camera` | **Dynamic Runtime Lens & Extension Discovery** | Eliminates hardcoded Samsung physical IDs across One UI updates; falls back gracefully when a lens lacks a requested Extension. |
| **ADR-006** | 2026-12-26 | `ops` | **Doc-First Token-Efficient Workflow & Deferred Deployment** | Living `docs/` updated after every task; deployment/ADB deferred until explicitly triggered *(structure evolved by ADR-022)*. |
| **ADR-007** | 2026-12-26 | `H:app-ui` | **Official Brand: Gekka (`by AEX`), `com.aex.gekka`, `DCIM/Gekka`** | Standalone release-ready photography identity *(icon evolved to Golden Gecko-Camera emblem in ADR-020)*. |
| **ADR-008** | 2026-12-26 | `H:arch`, `V:camera` | **3-Tier Galaxy Flagship Support + Soft Standard Fallback** | Hero calibration for S25 Ultra (`SM-S938*`), verified support for Galaxy S22–S25 & Z Fold/Flip, graceful fallback on Android 12+ (`minSdk 31`). |
| **ADR-009** | 2026-12-26 | `V:gallery`, `V:settings` | **Opt-In Leica-Style Signature Frame (Default OFF)** | Optional editorial device/preset border (`GALAXY <MODEL> • <PRESET> • GEKKA`) without mutating source photos. |
| **ADR-010** | 2026-12-26 | `H:data` | **Atomic JSON `PresetCatalogDiskStore` over Room/KSP** | Zero annotation-processor overhead, sub-2ms `fd.sync()` atomic writes, easy inspection & real-disk JVM unit tests. |
| **ADR-011** | 2026-12-26 | `H:arch` | **Compiler-Enforced 4-Module Clean Architecture (`:domain`, `:data`, `:engine`, `:app`)** | `:domain` is pure JVM; `:data` & `:engine` depend only on `:domain` (decoupled via `BitmapGrader`); `GekkaAppContainer` is sole Composition Root. |
| **ADR-012** | 2026-12-26 | `H:arch`, `H:data` | **Play Store Compliance: Zero Broad Storage Permissions & No Portrait Lock** | Uses System Photo Picker (`PickVisualMedia`) + scoped `DCIM/Gekka` MediaStore; no `READ_MEDIA_IMAGES`, no fixed portrait lock (Z Fold compliant). |
| **ADR-013** | 2026-12-26 | `H:data`, `H:app-ui` | **DataStore + Gson + AndroidX ExifInterface (No Retrofit / No `INTERNET`)** | 100% offline with zero Play Store Data Safety collection; R8 keeps Gson DTOs via `data/consumer-rules.pro`. |
| **ADR-014** | 2026-12-26 | `H:arch`, `H:domain` | **Gradle Daemon Toolchain (JDK 21) & Centralized Constants/Resources** | Reproducible builds via Foojay JDK 21; zero scattered magic constants (`GekkaConstants`, `GekkaPalette`, `GekkaStringMapper`). |
| **ADR-015** | 2026-12-26 | `H:arch`, `ops` | **Strict SRP Small Files (`<= ~180 LOC`) & Auto-Commit on `main`** | Focused single-responsibility files prevent monoliths; verified tasks auto-commit cleanly on `main`. |
| **ADR-016** | 2026-12-26 | `H:arch` | **Android 17 (`compileSdk 37.1`/`targetSdk 37`), AGP 9.5.3 Built-in Kotlin & Zero CameraX** | Targets latest stable Android 17 with Gradle 9.9.4 + Kotlin 2.5.0 + Compose BOM `2026.12.00`; prunes unused CameraX libs. |
| **ADR-017** | 2026-12-27 | `H:app-ui`, `V:camera` | **Zero-Pill Editorial UI, Right-Center Vertical Zoom Rail & Below-Shutter Mode Switcher** | Eliminates capsule chrome in favor of AMOLED `#000000` gradient veils, Warm Amber LEDs, right-thumb zoom rail, and immovable Shutter (`0px` shift). |
| **ADR-018** | 2026-12-28 | `V:presets`, `V:camera` | **v3.1 Product Upgrade ("Pro Engine, Point-and-Shoot Simplicity")** | 17 presets (3 tabs + `★ Pilihan` + 12→17 migration), decoupled 3 Optical FX toggles, `1.5x Street (35mm)`, `3:2` ratio, `Settings > Lanjutan & Lab`, S25U automation *(monolith doc superseded by ADR-022)*. |
| **ADR-019** | 2026-12-28 | `H:arch`, `V:hints-pro` | **v3.1 Feasibility Triage & Explicit Technical Exclusions** | Drops RAW DNG, CPU-vs-GPU diagnostics, Histogram/Zebras/Focus Peaking, and manual `NOISE_REDUCTION_MODE` override due to HAL conflicts/overhead. |
| **ADR-020** | 2026-12-28 | `H:app-ui`, `V:settings` | **Full Gekka Identity & Golden Gecko-Camera Emblem Icon** | End-to-end `com.aex.gekka`, `DCIM/Gekka`, `GEKKA_*`, `EXIF Software = Gekka`, and bespoke Golden Gecko-Camera adaptive/monochrome icons. |
| **ADR-021** | 2026-12-30 | `V:gallery`, `V:video`, `V:presets`, `V:hints-pro` | **Editor `Original` Neutral State, `DATE_ADDED DESC` Sort, Mid-REC Hardware Lock, `defaultLutIntensity` & Pro Extension Bypass** | Locks 5 core invariants from the 33-bug audit: neutral Editor `Original`, unified `DATE_ADDED DESC` gallery sort, live GPU preset switch during video with Camera2 FPS/Ext/Flash lock, bit-for-bit `.cube`/FX reload via `defaultLutIntensity`, and auto Extension bypass on manual Pro overrides. |
| **ADR-022** | 2026-12-30 | `ops`, `H:arch` | **Context-Aware Vertical × Horizontal Docs Architecture & Zero-Archive Checkpoint Reset** | Replaces monolithic `GEKKA_CAMERA_SPEC.md`, 34KB `CODEBASE_MAP.md`, 97KB `PROGRESS.md`, and 12 obsolete root docs/audits (preserved at tag `checkpoint/pre-docs-reset`) with 19 frontmatter-tagged slices (`horizontal/`, `vertical/`, `maps/`, `ops/`), strict Single-Owner Boundaries, FIFO 10-entry `PROGRESS.md`, ephemeral audit deletion, and automated `check_docs.sh` validation/routing. |
| **ADR-023** | 2026-12-30 | `H:arch`, `H:engine`, `V:presets`, `V:gallery`, `V:camera` | **v3.2 Optical Soul × True Newbie Effortlessness (17 Bundled `.cube` LUTs, Multi-Pass Halation, Zero-Jargon UX & Editor Crop)** | Upgrades pro optical engine invisibly behind the scenes (17 bundled `17³` `.cube` LUTs, shared `1/8-res` `HalationBloomPass` FBO + per-preset `GlowStyle`, 2-octave organic silver-halide grain) while explicitly rejecting technical EXIF frame specs (`f/`/`ISO`) & hidden hold-to-compare traps in favor of 100% newbie-friendly copy (`Tekstur`/`Pendar`, 2-word situation tags, ratio/zoom cues), 1-time swipe/anti-blur whispers, default-open Editor `Preset`, and zero-black-corner `Potong` (Crop & Straighten). |
