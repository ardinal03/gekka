# Codebase Map — Noctis (`com.aex.noctis`)

> **Purpose**: Zero-full-read index of every module, file, primary class/interface, and public API contract.
> **Rule**: Update this table at the end of EVERY task (run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`).

Status Legend: `[ACTIVE]` = implemented | `[PLANNED]` = scheduled in roadmap

## Workspace & Meta Files

| Path | Status | Responsibility |
| :--- | :--- | :--- |
| `AGENTS.md` | `[ACTIVE]` | Always-on workspace rules (token-saving protocol, mandatory doc sync, no premature deployment) |
| `.agents/skills/*` | `[ACTIVE]` | 4 domain skills (`token-efficient-dev`, `preset-pipeline-authoring`, `s25u-camera2-engine`, `doc-sync-guardian`) + `refresh_tree.sh` |
| `docs/*.md` | `[ACTIVE]` | Token-saving living documentation (`INDEX`, `PROJECT_BRIEF`, `ARCHITECTURE`, `CODEBASE_MAP`, `PRESET_SPEC`, `CAMERA2_S25U_SPEC`, `UI_UX_SPEC`, `WORKFLOW`, `PROGRESS`, `DECISIONS`) |
| `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle/gradle-daemon-jvm.properties` | `[ACTIVE]` | Multi-module Gradle 8.13 + Daemon Toolchain (JDK 21 + Foojay) + AGP 8.9.1 + Kotlin 2.1.20 (`:domain`, `:data`, `:engine`, `:app`) |

## `:domain` — Pure Kotlin JVM Module (`domain/src/main/kotlin/com/aex/noctis/domain/...`)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `model/NoctisConstants.kt` | `[ACTIVE]` | `NoctisConstants` (`Brand`, `Storage`, `Device`, `Slider`, `Lut`, `SmartHint`, `SignatureFrame`, `ShaderUniforms`) | Single centralized registry of cross-module constants (zero scattered magic values) |
| `model/NoctisPalette.kt` | `[ACTIVE]` | `NoctisPalette` | Shared ARGB color hex registry consumed by `:app` `NoctisTheme` & `:data` `SignatureFrameRenderer` |
| `model/PresetModels.kt` | `[ACTIVE]` | `CameraPreset`, `ColorGradeParams`, `SimpleTweak`, `ResolvedShaderGrade`, `HardwareRecipe`, `PresetCategory`, `SignatureFrameConfig`, `SignatureFrameStyle` | Core immutable preset, tweak, GPU uniform bundle & Signature Frame entities |
| `model/CameraModels.kt` | `[ACTIVE]` | `LensType`, `CaptureMode`, `ExtensionMode`, `DeviceTier`, `DeviceIdentity`, `SceneMetrics`, `SmartHint`, `SmartHintType`, `SmartHintAction`, `ProOverrides` | Camera session, 3-Tier device support, lens, hint & hidden Pro Mode entities |
| `model/CameraProfileModels.kt` | `[ACTIVE]` | `FlashMode`, `TimerOption`, `DeviceCameraCapabilities`, `CameraSessionState` | Discovered camera capability & live session state entities |
| `model/SettingsModels.kt` | `[ACTIVE]` | `AppSettings`, `VideoQualityOption`, `MediaUri`, `GalleryPhotoItem` | Pure domain settings & framework-free media value objects |
| `repository/PresetRepository.kt` | `[ACTIVE]` | `PresetRepository` | Domain port for presets, favorites, custom CRUD, `.cube` LUTs & settings |
| `repository/MediaRepository.kt` | `[ACTIVE]` | `MediaRepository` | Domain port for captured JPEG grading/saving, app-owned gallery reads & Photo Picker export |
| `repository/CameraGateway.kt` | `[ACTIVE]` | `CameraGateway` | Domain port abstracting Camera2 hardware probing, lens/extension/EV/flash/focus control & JPEG capture |
| `camera/LensSelectionPolicy.kt` | `[ACTIVE]` | `LensSelectionPolicy` | Pure adaptive multi-lens discovery (`0.6x–10x`) & graceful fallback policy across 3 device tiers |
| `device/DeviceTierClassifier.kt` | `[ACTIVE]` | `DeviceTierClassifier.classify(manufacturer, model)` | Pure 3-Tier classifier (`HERO_S25_ULTRA`, `VERIFIED_GALAXY_FLAGSHIP`, `STANDARD_ANDROID`) |
| `preset/BuiltInPresets.kt` | `[ACTIVE]` | `BuiltInPresets.ALL`, `BuiltInPresets.findById(id)` | 12 curated Galaxy Flagship presets (`leica_natural` .. `noir_bw`) |
| `preset/SliderMapper.kt` | `[ACTIVE]` | `SliderMapper.resolveGrade(preset/base, tweak)` | Maps 4 Indonesian human sliders to clamped `ResolvedShaderGrade` |
| `preset/CubeLutParser.kt` | `[ACTIVE]` | `CubeLutData`, `CubeLutParseException`, `CubeLutParser.parse(...)` | Pure streaming Adobe 3D `.cube` LUT parser (sizes 2..65) |
| `preset/SignatureFrameLayout.kt` | `[ACTIVE]` | `SignatureFrameLayout.compute(...)` | Pure Leica/Hasselblad Signature Frame geometry & typography metadata calculator |
| `hints/SmartHintEvaluator.kt` | `[ACTIVE]` | `SmartHintEvaluator.evaluate(...)`, `dismiss(...)`, `resetSession()` | Debounced (`1.5s` dwell, `8s` cooldown) adaptive scene hint engine |
| `usecase/PresetUseCases.kt` | `[ACTIVE]` | `ObservePresetsUseCase`, `ToggleFavoritePresetUseCase`, `SaveCustomPresetUseCase`, `RenameCustomPresetUseCase`, `DeleteCustomPresetUseCase`, `ImportCubeLutUseCase`, `ResolveShaderGradeUseCase` | Preset CRUD, favorites, slider baking, `.cube` import & shader grade resolution |
| `usecase/CoreUseCases.kt` | `[ACTIVE]` | `GetDeviceIdentityUseCase`, `ObserveAppSettingsUseCase`, `UpdateAppSettingsUseCase`, `EvaluateSmartHintUseCase`, `ListGalleryPhotosUseCase`, `ExportGradedPhotoUseCase` | Device tier, settings, Smart Hint & gallery export interactors |
| `usecase/CameraUseCases.kt` | `[ACTIVE]` | `ApplyPresetToCameraUseCase`, `CaptureGradedPhotoUseCase` | Applies preset hardware recipes with graceful fallbacks & captures WYSIWYG graded JPEG to `DCIM/Noctis` |

## `:data` — Android Data Adapter Module (`data/src/main/java/com/aex/noctis/data/...`)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `local/NoctisSettingsDataStore.kt` | `[ACTIVE]` | `NoctisSettingsDataStore` | Jetpack DataStore Preferences adapter for reactive `AppSettings` storage |
| `local/LocalPresetRepository.kt` | `[ACTIVE]` | `LocalPresetRepository` | Gson atomic JSON custom presets/favorites + Jetpack DataStore `AppSettings` + internal `.cube` LUT manager implementing `PresetRepository` |
| `media/MediaStoreManager.kt` | `[ACTIVE]` | `AndroidMediaRepository`, `MediaStoreSaver`, `GalleryPhotoReader`, `SignatureFrameRenderer`, `BitmapGrader` | Play Store-compliant `MediaRepository`: scoped `DCIM/Noctis` saver, app-owned photo query + Android System Photo Picker decoder (`androidx.exifinterface`), Canvas Leica frame |

## `:engine` — Android Hardware & GPU Engine (`engine/src/main/java/com/aex/noctis/engine/...`)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `shader/ShaderSources.kt` | `[ACTIVE]` | `ShaderSources.VERTEX_SHADER_QUAD`, `GRADE_COMMON_GLSL`, `buildFragmentShader(isExternalOes)` | Single-source GLSL ES 3.00 color grading + 3D LUT + clarity + halation + grain + vignette |
| `shader/PresetGlRenderer.kt` | `[ACTIVE]` | `PresetGlRenderer`, `NoctisShaderProgram`, `LutTextureLoader`, `OffscreenBitmapProcessor` | OpenGL ES 3.2 live OES viewfinder/video renderer, `GL_TEXTURE_3D` LUT uploader & headless EGL14 bitmap grader |
| `shader/NoctisViewfinderSurface.kt` | `[ACTIVE]` | `NoctisViewfinderSurface` | Live OpenGL ES 3.2 `GLSurfaceView` streaming Camera2 OES frames through `PresetGlRenderer` at 60fps |
| `camera/DeviceCameraProfile.kt` | `[ACTIVE]` | `CameraCapabilityProber` | Runtime adaptive lens (`0.6x–10x/Selfie`), zoom range, OIS, ISO/EV & Camera2 Extension discovery |
| `camera/CameraEngine.kt` | `[ACTIVE]` | `CameraEngine` | Camera2 `CameraGateway` impl: multi-lens optical zoom, Extensions (`NIGHT`/`BOKEH`/`HDR`) auto-fallback, throttled 2Hz `SceneMetrics` & JPEG capture |

## `:app` — Presentation & Composition Root (`app/src/main/java/com/aex/noctis/...`)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `di/NoctisAppContainer.kt` | `[ACTIVE]` | `NoctisAppContainer` | Manual DI Composition Root binding `:data` & `:engine` impls to `:domain` contracts & Use Cases |
| `NoctisApplication.kt` | `[ACTIVE]` | `NoctisApplication` | Holds singleton `NoctisAppContainer` |
| `MainActivity.kt` | `[ACTIVE]` | `MainActivity` | Entry activity consuming `:domain` Use Cases via `NoctisAppContainer` |
| `ui/theme/NoctisTheme.kt` | `[ACTIVE]` | `NoctisTheme`, `NoctisColors`, `NoctisDimens`, `NoctisTypography` | Dark Pro-Minimalist AMOLED palette (sourced from `NoctisPalette`), spacing/dimens & typography tokens |
| `ui/resources/NoctisStringMapper.kt` | `[ACTIVE]` | `NoctisStringMapper` | Centralized `@StringRes` mapper translating `:domain` enums/IDs to `res/values/strings.xml` |
| `res/values/{colors,strings,themes}.xml`, `res/drawable/ic_launcher_*.xml`, `res/mipmap-anydpi/*`, `res/xml/data_extraction_rules.xml` | `[ACTIVE]` | Centralized XML Resources | All brand colors, localized strings/plurals, Gold Lens Ring adaptive icon (`@color/*`) & backup rules |
| `ui/camera/CameraViewModel.kt` | `[ACTIVE]` | `CameraViewModel`, `CameraUiState`, `CameraFeedback` | Pure `:domain` Use Case ViewModel managing viewfinder, adaptive lenses, presets, tweaks, Smart Hints, timer & capture |
| `ui/camera/CameraScreen.kt` | `[ACTIVE]` | `CameraScreen` | Dark Pro-Minimalist Leica viewfinder, permission gate, TopMinimalBar, AdaptiveLensPills, PresetCarousel, SmartHintChip & BottomThumbBar |
| `ui/camera/SimpleTweakSheet.kt` | `[ACTIVE]` | `SimpleTweakSheet`, `SaveCustomPresetDialog` | Jargon-free 4-slider Indonesian modal bottom sheet (`Kekuatan`, `Terang/Gelap`, `Hangat/Dingin`, `Tajam/Lembut`) & custom preset saver |
| `ui/editor/GalleryEditorScreen.kt` | `[PLANNED]` | `GalleryEditorScreen`, `GalleryEditorViewModel` | *(M4)* Re-preset editor for Samsung Gallery photos + before/after + Signature Frame toggle |
| `ui/settings/SettingsSheet.kt` | `[PLANNED]` | `SettingsSheet` | *(M5)* Device Tier badge, Import `.cube` LUT, manage presets, Signature Frame, hidden Mode Pro, `Noctis by AEX` |

## Unit Test Map (All 4 Modules)

| Module & File Path | Status | Coverage |
| :--- | :--- | :--- |
| `:domain` `DeviceTierClassifierTest.kt` | `[ACTIVE]` | S25U Hero, S24U/Z Fold6/Z Flip5 Verified Flagship, Galaxy A & Pixel Standard Fallback |
| `:domain` `BuiltInPresetsTest.kt` | `[ACTIVE]` | 12 unique presets, metadata & Noir B&W saturation |
| `:domain` `SliderMapperTest.kt` | `[ACTIVE]` | Neutral tweak, brightness/warmth/clarity math & clamping |
| `:domain` `CubeLutParserTest.kt` | `[ACTIVE]` | Valid `.cube` parse, incomplete table, 1D LUT rejection, missing header |
| `:domain` `SignatureFrameLayoutTest.kt` | `[ACTIVE]` | Disabled no-op & enabled Leica geometry/metadata formatting |
| `:domain` `SmartHintEvaluatorTest.kt` | `[ACTIVE]` | Dwell debounce, cooldown, dismiss, adaptive 3x/non-3x portrait, concert, 0.6x macro |
| `:domain` `DomainUseCasesTest.kt` | `[ACTIVE]` | `SaveCustomPresetUseCase`, `ExportGradedPhotoUseCase`, `GetDeviceIdentityUseCase` with fakes |
| `:domain` `LensSelectionPolicyTest.kt` | `[ACTIVE]` | Hero S25U 6-lens discovery, Z Flip 2-lens adaptation & graceful 5x/Extension fallback |
| `:data` `LocalPresetStoreTest.kt` | `[ACTIVE]` | Disk reload persistence, favorites, custom CRUD, `.cube` import/cleanup, settings |
| `:data` `MediaStoreSaverTest.kt` | `[ACTIVE]` | Filename slug sanitization for `DCIM/Noctis` |
| `:engine` `ShaderSourcesTest.kt` | `[ACTIVE]` | OES & 2D single-source GLSL ES 3.00 parity & all 20 uniforms |
