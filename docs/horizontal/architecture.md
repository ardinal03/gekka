---
id: horizontal/architecture
axis: horizontal
modules: [domain, data, engine, app]
applies_to:
  - "settings.gradle.kts"
  - "build.gradle.kts"
  - "gradle/**"
  - "app/src/main/java/com/aex/gekka/di/**"
depends_on: []
max_lines: 180
---
# Horizontal Architecture — Gekka (`com.aex.gekka`)

> **Product Positioning**: **Gekka** is designed specifically for **everyday smartphone newbies who know nothing about camera settings (ISO, shutter speed, Kelvin, RAW, LUTs) yet want effortless, pro-photographer-grade film & editorial results** with a single tap — *"Pro Engine, Point-and-Shoot Simplicity"*. Every advanced color-science, optical bloom, and anti-oversharpening pipeline runs automatically behind the scenes while the surface stays 100% beginner-friendly and jargon-free.
> **Scope**: Compiler-enforced 4-module Clean Architecture, end-to-end runtime pipeline, 3-Tier Galaxy support model, locked stack, and explicit non-goals.

## 1. Compiler-Enforced 4-Module Dependency Rule (`ADR-011`)

```mermaid
flowchart TD
    APP[":app (Presentation UI + DI Composition Root)"] --> DOM[":domain (Pure Kotlin JVM — ZERO android.*)"]
    APP --> DATA[":data (Android Library — DataStore, JSON, MediaStore)"]
    APP --> ENG[":engine (Android Library — Camera2, GLES 3.2, MediaRecorder)"]
    DATA --> DOM
    ENG --> DOM
```

### Core Architectural Invariants
1. **Pure JVM `:domain`**: Configured with `kotlin("jvm")` + `javax.inject:1` (`@Inject`, `@IoDispatcher`/`@DefaultDispatcher`/`@MainDispatcher` qualifiers). Cannot import `android.*`, `dagger.*`, `:data`, `:engine`, or `:app`.
2. **Data/Engine Decoupling**: `:data` and `:engine` depend solely on `:domain` and never on each other; `:data` invokes GPU grading exclusively via `:data`'s `BitmapGrader` functional port wired in `AppModule`.
3. **Per-Module Hilt Composition (`ADR-037`)**: Hilt 2.61 + KSP 2.3.16 (`DataModule`, `EngineModule`, `AppModule`, `DispatcherModule`) wires `:data` & `:engine` into `:domain` Use Cases and `@HiltViewModel`s (`@AssistedInject` for `GalleryEditorViewModel`); `GekkaAppContainer` is deleted.
4. **Strict SRP Files (`ADR-015`)**: One class, interface, Use Case, GL helper, or distinct Compose section per focused file (target `<= ~180 LOC`).
5. **Single Color Truth (`ADR-004`)**: Live viewfinder (`SurfaceTexture` OES), photo capture FBO, live-LUT MP4 recording, and Gallery Re-Preset Editor compile identical `ShaderSources.GRADE_COMMON_GLSL` math.
6. **100% Offline & Play Store Compliant (`ADR-012`, `ADR-013`)**: Zero `INTERNET` permission, zero broad storage permissions (`READ_MEDIA_IMAGES`/`READ_EXTERNAL_STORAGE`), zero fixed portrait orientation lock. Only `CAMERA` and optional `RECORD_AUDIO`.

## 2. Runtime Data & Rendering Pipeline

```mermaid
flowchart LR
    C2["Camera2 + Extensions (:engine)<br/>EDGE_MODE_OFF, -0.3EV Daylight, ~12MP"] --> ST["SurfaceTexture (OES)"]
    C2 --> META["CaptureResult (<=2Hz)"] --> HINT["SmartHintEvaluator (:domain)"]
    PRE["17 Bundled 3D LUT Presets + Optical FX (:domain/:data)"] --> GPU["PresetGlRenderer + HalationBloomPass (:engine)"]
    PRE --> C2
    ST --> GPU
    GPU --> PREV["GekkaViewfinderSurface (:app)<br/>Frame-Synced + FreezeBuffer"]
    GPU --> VID["EglRecordingSurface -> LiveLutVideoRecorder (:engine) -> MediaStore (:data)"]
    C2 -->|"JPEG (<150ms)"| BGQ["BackgroundDevelopQueue (max 3 serial, :domain)"]
    BGQ --> FBO["OffscreenBitmapProcessor + HalationBloomPass (sRGB, :engine)"]
    FBO -->|"Opt-in DateStamp + SignatureFrame"| SAVE["MediaStoreSaver (DCIM/Gekka, :data)"]
    GAL["GalleryPhotoReader (sRGB, :data)"] --> CROP["PhotoCropRenderer (:data)"] --> FBO --> EDIT["Gallery Editor Export (:data)"]
```

## 3. 3-Tier Device Compatibility (`ADR-008`)

| Tier | Match Rule (`DeviceTierClassifier`) | Experience & Guarantees |
| :--- | :--- | :--- |
| **`HERO_S25_ULTRA`** | Samsung `SM-S938*` | Full calibration: 6 adaptive lenses (`0.6x/1x/1.5x/3x/5x/10x` + Selfie), Camera2 Extensions (`NIGHT`/`BOKEH`/`HDR`/`AUTO`), daylight `-0.3 EV`, anti-oversharpening `EDGE_MODE_OFF`, 4K 30/60fps live-LUT |
| **`VERIFIED_GALAXY_FLAGSHIP`** | Samsung S22–S25 (`SM-S90*..S93*`), Z Fold/Flip 4–7 (`SM-F72*..F96*`) | Dynamic runtime discovery of available lenses & Extensions; graceful fallback when a lens lacks 5x/10x or an Extension |
| **`STANDARD_ANDROID`** | Any Android 12+ (`minSdk 31`) Camera2 + GLES 3.2 device | Full preset/LUT/Editor/Video pipeline on discovered lenses + subtle dismissible Standard Mode banner; never hard-blocked |

## 4. Locked Technology Stack (`ADR-014`, `ADR-016`)

| Area | Locked Choice |
| :--- | :--- |
| **SDK & Build** | Android 17 (`compileSdk 37.1`, `targetSdk 37`, `minSdk 31`), Gradle `9.9.4`, JDK 21 Daemon Toolchain (Foojay `1.0.0`), AGP `9.5.3` (Built-in Kotlin `2.5.0`), KSP `2.3.16`, Dagger Hilt `2.61` |
| **UI & Theme** | Jetpack Compose BOM `2026.12.00`, Material Icons Extended, SplashScreen API, offline Plus Jakarta Sans + JetBrains Mono TTFs |
| **Storage & Media** | Jetpack DataStore Preferences (`AppSettings`), atomic Gson `2.15.0` JSON (`PresetCatalogDiskStore`, R8-protected via `data/consumer-rules.pro`), AndroidX ExifInterface, Android System Photo Picker (`PickVisualMedia`), scoped `DCIM/Gekka` MediaStore |
| **Camera & Graphics** | Native Camera2 HAL + Camera2 Extensions (zero CameraX deps), OpenGL ES 3.2 (GLSL ES 3.00 OES + 2D), Headless EGL14 FBO, Android 12+ `MediaRecorder` + `MediaCodecList` |

## 5. Explicit Non-Goals & Pruned Scope (`ADR-019`)
- **Product Non-Goals**: No cloud sync, user accounts, social feeds, preset marketplace, ads/analytics, root/Knox bypass, or premature Play Store/ADB deployment automation.
- **Intentionally Excluded Technical Features**:
  1. **RAW DNG Capture** — conflicts with Samsung Camera2 Extensions & Background Develop RAM budget; dead `captureRawDng` field pruned.
  2. **In-App CPU vs GPU Diagnostics** — duplicate CPU grading path risks color drift with zero user value.
  3. **Histogram / Zebras / Focus Peaking** — excessive GPU readback overhead for point-and-shoot surface; `HiddenProBar` covers manual needs.
  4. **Manual `NOISE_REDUCTION_MODE` Override** — lowering phone ISP chroma NR introduces green/magenta speckles; keep `EDGE_MODE_OFF` + ISP default NR + GPU Film Grain.
