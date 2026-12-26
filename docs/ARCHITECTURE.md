# Architecture — Noctis (`com.aex.noctis`)

## 1. High-Level Pipeline

```mermaid
flowchart LR
    C2["Camera2 / CameraX + Extensions"] --> ST["SurfaceTexture (OES)"]
    C2 --> META["CaptureResult Metadata (<=2Hz)"]
    META --> HINT["SmartHintEngine"]
    ST --> GPU["Shared GLSL/LUT Renderer (OpenGL ES 3.2)"]
    PRE["PresetRepository + ActivePresetState"] --> GPU
    PRE --> C2
    GPU --> PREV["Compose Viewfinder Surface"]
    GPU --> PHOTO["Photo Capture Pipeline (JPEG -> MediaStore)"]
    GPU --> VID["Video MediaCodec Surface (MP4 -> MediaStore)"]
    GAL["Samsung Gallery Photo"] --> GPU
    GPU --> EDIT["Gallery Editor Preview & Export"]
```

## 2. Clean Architecture Layers & Package Layout

Single Android `:app` module initially (keeps Gradle fast & clean; split into sub-modules only if needed).

| Package (`com.aex.noctis.*`) | Layer | Responsibility | Allowed Dependencies |
| :--- | :--- | :--- | :--- |
| `domain.model` | Domain | Pure Kotlin models (`CameraPreset`, `ColorGradeParams`, `HardwareRecipe`, `SimpleTweak`, `LensType`, `SmartHint`, `ProOverrides`, `CaptureMode`, `DeviceTier`, `SignatureFrameConfig`) | Kotlin stdlib only |
| `domain.device` | Domain | Pure `DeviceTierClassifier` (maps `Build.MANUFACTURER` + `Build.MODEL` to `HERO_S25_ULTRA` / `VERIFIED_GALAXY_FLAGSHIP` / `STANDARD_ANDROID` + display marketing name) | `domain.model` |
| `domain.preset` | Domain | Curated built-in preset registry, human-slider-to-grade math (`SliderMapper`), `.cube` LUT parser (`CubeLutParser`) | `domain.model` |
| `domain.hints` | Domain | Pure heuristic evaluator (`SmartHintEvaluator`) with debounce & cooldown (100% unit-testable) | `domain.model` |
| `data.local` | Data | Room DB / JSON store for custom presets, favorites, imported `.cube` files, user settings (`ProModeEnabled`, `SignatureFrameEnabled`, last preset) | `domain.*`, Room/Coroutines |
| `data.media` | Data | `MediaStoreSaver` (saves JPEG/MP4 to `DCIM/Noctis`), `SignatureFrameRenderer` (opt-in Leica-style border), `GalleryLoader` (reads Samsung Gallery photos for Re-Preset Editor) | `domain.*`, Android MediaStore |
| `engine.camera` | Engine | `DeviceCameraProfile` (dynamic multi-lens & extension discovery per device tier), `CameraEngine` (Camera2/CameraX + Extensions + Video + Pro overrides) | `domain.*`, Android Camera2/CameraX |
| `engine.shader` | Engine | Shared OpenGL ES 3.2 EGL context, OES & 2D texture fragment shaders, 3D LUT texture uploader, offscreen bitmap & MediaCodec surface renderer | `domain.*`, OpenGL ES 3.2 |
| `ui.theme` | UI | Noctis Dark Pro-Minimalist AMOLED Compose theme (`#000000` + `#E5A93B`), typography, haptic tokens | Compose |
| `ui.camera` | UI | Main Viewfinder screen, ViewModel, Preset Carousel, Adaptive Lens Pills, Smart Hint Chip, Simple Tweak Bottom Sheet, Hidden Pro Drawer | `domain.*`, `data.*`, `engine.*`, `ui.theme` |
| `ui.editor` | UI | Gallery Re-Preset Editor screen, ViewModel, Before/After hold-to-compare, Intensity & Simple Sliders, Optional Signature Frame toggle, Export to `DCIM/Noctis` | `domain.*`, `data.*`, `engine.shader`, `ui.theme` |
| `ui.settings` | UI | Lightweight drawer/sheet: Active Device Tier badge, Import `.cube` LUT, manage custom presets, Default Signature Frame toggle, Hidden **Mode Pro** toggle, About (`Noctis by AEX`) | `domain.*`, `data.*`, `ui.theme` |

## 3. Core Architectural Invariants
1. **Single Shader Math Source**: Both `OES` (live camera/video) and `2D` (still photo / Gallery Editor) fragment shaders include/share the exact same color-grading GLSL function (`applyPresetGrade`).
2. **Pure Domain Testability**: `SliderMapper`, `CubeLutParser`, `SmartHintEvaluator`, `LensSelector`, and `PresetRepository` have zero Android framework coupling so all core logic passes fast JVM unit tests (`testDebugUnitTest`).
3. **Non-Blocking Render Thread**: Camera frames and GL rendering run on dedicated `HandlerThread` (`CameraThread`, `GLRenderThread`); Compose UI reacts via throttled `StateFlow` without stalling frames.
4. **Hardware Recipe vs. Session Override**: Selecting a preset applies its `HardwareRecipe` (lens, extension, EV bias), but manual user changes (switching zoom pill or toggling hidden Pro Mode) override only the live session state without mutating the stored preset.
