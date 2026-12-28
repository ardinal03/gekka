> **[SUPERSEDED / ARCHIVED — 2026-12-28]**: Dokumen ini telah dikonsolidasikan ke **[GEKKA_CAMERA_SPEC.md](./GEKKA_CAMERA_SPEC.md)** (v3 Final Master Spec). Gunakan dokumen master tersebut sebagai *single source of truth*.

# Architecture — Gekka (`com.aex.gekka`) — Strict Multi-Module Clean Architecture

## 1. Compiler-Enforced Dependency Rule

```mermaid
flowchart TD
    APP[":app (Presentation UI + DI Composition Root)"] --> DOM[":domain (Pure Kotlin JVM — ZERO android.*)"]
    APP --> DATA[":data (Android Library — Local JSON & MediaStore)"]
    APP --> ENG[":engine (Android Library — OpenGL ES 3.2 & Camera2)"]
    DATA --> DOM
    ENG --> DOM
```

- **Strict Boundary**:
  - `:domain` is a `kotlin("jvm")` module — it is **physically impossible** to import `android.*`, `:data`, `:engine`, or `:app`.
  - `:data` and `:engine` depend **ONLY** on `:domain` (never on each other!).
  - Inside `:app`, **ONLY** `di/GekkaAppContainer.kt` (Composition Root) may reference concrete `:data` and `:engine` implementations; all `ui/*` ViewModels & Composables depend **exclusively on `:domain` Use Cases & models**.

## 2. Runtime Data & Rendering Pipeline

```mermaid
flowchart LR
    C2["Camera2 / CameraX + Extensions (:engine)"] --> ST["SurfaceTexture (OES)"]
    C2 --> META["CaptureResult Metadata (<=2Hz)"]
    META --> HINT["EvaluateSmartHintUseCase (:domain)"]
    ST --> GPU["PresetGlRenderer (:engine)"]
    PRE["ObservePresetsUseCase (:domain)"] --> GPU
    PRE --> C2
    GPU --> PREV["Compose Viewfinder (:app)"]
    GPU --> PHOTO["Photo Capture -> MediaRepository (:data)"]
    GPU --> VID["Video MediaCodec -> MediaRepository (:data)"]
    GAL["GalleryPhotoReader (:data)"] --> GPU
    GPU --> EDIT["Gallery Editor Export (:data + :engine)"]
```

## 3. Module & Package Layout

| Gradle Module | Package | Clean Layer | Responsibility | Allowed Dependencies |
| :--- | :--- | :--- | :--- | :--- |
| `:domain` | `com.aex.gekka.domain.model` | Enterprise / Entities | Pure models (`CameraPreset`, `ColorGradeParams`, `SimpleTweak`, `ResolvedShaderGrade`, `HardwareRecipe`, `AppSettings`, `MediaUri`, `GalleryPhotoItem`, `LensType`, `DeviceIdentity`, `SmartHint`, `ProOverrides`, `SignatureFrameConfig`) | Kotlin stdlib + Coroutines Core |
| `:domain` | `com.aex.gekka.domain.repository` | Interface Ports | Domain-owned contracts: `PresetRepository`, `MediaRepository` (+ M3 `CameraGateway`) | `domain.model` |
| `:domain` | `com.aex.gekka.domain.device`, `.preset`, `.hints` | Domain Services | Pure logic: `DeviceTierClassifier`, `BuiltInPresets`, `SliderMapper`, `CubeLutParser`, `SmartHintEvaluator`, `SignatureFrameLayout` | `domain.model` |
| `:domain` | `com.aex.gekka.domain.usecase` | Application Use Cases | Single-purpose interactors (`ObservePresetsUseCase`, `ToggleFavoritePresetUseCase`, `SaveCustomPresetUseCase`, `RenameCustomPresetUseCase`, `DeleteCustomPresetUseCase`, `ImportCubeLutUseCase`, `ResolveShaderGradeUseCase`, `GetDeviceIdentityUseCase`, `ObserveAppSettingsUseCase`, `UpdateAppSettingsUseCase`, `EvaluateSmartHintUseCase`, `ListGalleryPhotosUseCase`, `ExportGradedPhotoUseCase`) | `domain.model`, `domain.repository`, services |
| `:data` | `com.aex.gekka.data.local` | Data Adapter | `LocalPresetRepository` (Gson atomic JSON presets/favorites + `.cube` LUT files) & `GekkaSettingsDataStore` (Jetpack DataStore Preferences) implementing `PresetRepository` | `:domain` only |
| `:data` | `com.aex.gekka.data.media` | Data Adapter | `AndroidMediaRepository` (implements `MediaRepository`), `MediaStoreSaver` (`DCIM/Gekka`), `GalleryPhotoReader` (AndroidX ExifInterface + Photo Picker URI support, zero `READ_MEDIA_IMAGES`), `SignatureFrameRenderer`, `BitmapGrader` callback | `:domain` only |
| `:engine` | `com.aex.gekka.engine.shader` | Hardware / GPU Engine | `ShaderSources` (single-source GLSL ES 3.00), `GekkaShaderProgram`, `LutTextureLoader`, `PresetGlRenderer`, `OffscreenBitmapProcessor` | `:domain` only |
| `:engine` | `com.aex.gekka.engine.camera` | Hardware / Camera Engine | *(M3)* `DeviceCameraProfile`, `CameraEngine`, `VideoRecorderController` | `:domain` only |
| `:app` | `com.aex.gekka.di` | Composition Root | `GekkaAppContainer` & `GekkaApplication` — wires `:data` & `:engine` concrete impls to `:domain` contracts & Use Cases | `:domain`, `:data`, `:engine` |
| `:app` | `com.aex.gekka.ui.*` | Presentation | `GekkaTheme`, `MainActivity`, *(M3–M5)* `CameraScreen`, `GalleryEditorScreen`, `SettingsSheet` — consumes `:domain` Use Cases only | `:domain` + Compose |

## 4. Core Architectural Invariants
1. **Dependency Inversion**: Domain never knows about Android, OpenGL, MediaStore, or Camera2.
2. **Single Shader Math Source**: Both `OES` (live camera/video) and `2D` (still photo / Gallery Editor) fragment shaders compile the exact same `GRADE_COMMON_GLSL` function.
3. **Decoupled Data & Engine**: `:data` accepts `BitmapGrader` lambda injected by `GekkaAppContainer`, so `:data` and `:engine` remain 100% independent siblings.
4. **Hardware Recipe vs. Session Override**: Selecting a preset applies its `HardwareRecipe`, while manual lens switches or hidden Pro Mode override only live session state without mutating stored presets.
