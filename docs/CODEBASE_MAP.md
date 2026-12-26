# Codebase Map — Noctis (`com.aex.noctis`)

> **Purpose**: Zero-full-read index of every file, primary class/interface, and public API contract.
> **Rule**: Update this table at the end of EVERY task (run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`).

Status Legend: `[ACTIVE]` = implemented | `[PLANNED]` = scheduled in roadmap

## Workspace & Meta Files

| Path | Status | Responsibility |
| :--- | :--- | :--- |
| `AGENTS.md` | `[ACTIVE]` | Always-on workspace rules (token-saving protocol, mandatory doc sync, no premature deployment) |
| `.agents/skills/token-efficient-dev/SKILL.md` | `[ACTIVE]` | Standard feature dev & doc-sync runbook + `scripts/refresh_tree.sh` |
| `.agents/skills/preset-pipeline-authoring/SKILL.md` | `[ACTIVE]` | Preset schema, `.cube` LUT, GLSL shader & Gallery Editor parity guide |
| `.agents/skills/s25u-camera2-engine/SKILL.md` | `[ACTIVE]` | S25 Ultra Camera2, multi-lens, Extensions, Smart Hints & Pro Mode guide |
| `.agents/skills/doc-sync-guardian/SKILL.md` | `[ACTIVE]` | Post-task documentation & workflow audit checklist |
| `docs/INDEX.md` | `[ACTIVE]` | Master documentation router |
| `docs/PROJECT_BRIEF.md` | `[ACTIVE]` | Locked product blueprint from `/grill-me` |
| `docs/ARCHITECTURE.md` | `[ACTIVE]` | System pipeline, Clean Architecture layers & invariants |
| `docs/PRESET_SPEC.md` | `[ACTIVE]` | Preset data schema, shader uniforms, slider math & curated catalog |
| `docs/CAMERA2_S25U_SPEC.md` | `[ACTIVE]` | S25 Ultra lens, Camera2 Extension, Smart Hint & Pro Mode specs |
| `docs/UI_UX_SPEC.md` | `[ACTIVE]` | Leica dark theme tokens, screen tree & mixed ID/EN copy guide |
| `docs/WORKFLOW.md` | `[ACTIVE]` | Dev lifecycle, milestone roadmap & deployment gate |
| `docs/PROGRESS.md` | `[ACTIVE]` | Live task checklist & session changelog |
| `docs/DECISIONS.md` | `[ACTIVE]` | Architecture Decision Records (ADRs) |

## Android Source Map (`app/src/main/java/com/aex/noctis/...` & Gradle/Res)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts` | `[ACTIVE]` | Gradle 8.13 + AGP 8.9.1 + Kotlin 2.1.20 (`com.aex.noctis`, `minSdk 31`, `compileSdk 36`) | Android Compose, CameraX/Camera2, SplashScreen, Coroutines, JUnit |
| `app/src/main/AndroidManifest.xml`, `res/values/{strings,themes}.xml` | `[ACTIVE]` | `MainActivity`, `Theme.Noctis.Starting` | Permissions (`CAMERA`, `RECORD_AUDIO`, `READ_MEDIA_IMAGES`), GLES 3.2 requirement, pure-black SplashScreen |
| `res/drawable/ic_launcher_*.xml`, `res/mipmap-anydpi-v26/ic_launcher*.xml` | `[ACTIVE]` | Adaptive Vector Icon | Minimalist Gold Lens Ring (`#E5A93B` on `#000000`) + monochrome One UI layer |
| `MainActivity.kt` | `[ACTIVE]` | `MainActivity` | Entry activity installing SplashScreen, classifying `DeviceIdentity`, hosting `NoctisTheme` |
| `ui/theme/NoctisTheme.kt` | `[ACTIVE]` | `NoctisTheme`, `NoctisColors`, `NoctisTypography` | Dark Pro-Minimalist AMOLED (`#000000` + `#E5A93B`) palette & typography tokens |
| `domain/model/PresetModels.kt` | `[ACTIVE]` | `CameraPreset`, `ColorGradeParams`, `SimpleTweak`, `ResolvedShaderGrade`, `HardwareRecipe`, `PresetCategory`, `SignatureFrameConfig`, `SignatureFrameStyle` | Core immutable preset, tweak, GPU uniform bundle & opt-in Signature Frame models |
| `domain/model/CameraModels.kt` | `[ACTIVE]` | `LensType`, `CaptureMode`, `ExtensionMode`, `DeviceTier`, `DeviceIdentity`, `SceneMetrics`, `SmartHint`, `SmartHintAction`, `ProOverrides` | Camera session, 3-Tier device support, adaptive lens, hint & hidden Pro Mode models |
| `domain/device/DeviceTierClassifier.kt` | `[ACTIVE]` | `DeviceTierClassifier.classify(manufacturer, model)` | Pure classifier for `HERO_S25_ULTRA`, `VERIFIED_GALAXY_FLAGSHIP` (S22–S25 & Z Fold/Flip), and `STANDARD_ANDROID` |
| `domain/preset/BuiltInPresets.kt` | `[ACTIVE]` | `BuiltInPresets.ALL`, `BuiltInPresets.findById(id)` | 12 curated Galaxy Flagship presets (`leica_natural` .. `noir_bw`) across all daily scenarios |
| `domain/preset/SliderMapper.kt` | `[ACTIVE]` | `SliderMapper.resolveGrade(preset/base, tweak)` | Maps 4 human Indonesian sliders (`intensity`, `brightness`, `warmth`, `clarity`) to clamped `ResolvedShaderGrade` |
| `domain/preset/CubeLutParser.kt` | `[ACTIVE]` | `CubeLutData`, `CubeLutParseException`, `CubeLutParser.parse(...)` | Pure streaming Adobe 3D `.cube` LUT parser (`LUT_3D_SIZE` 2..65, `DOMAIN_MIN/MAX`, packed RGB float array) |
| `domain/hints/SmartHintEvaluator.kt` | `[ACTIVE]` | `SmartHintEvaluator.evaluate(metrics, activePreset, availableLenses, nowMs)`, `dismiss(...)`, `resetSession()` | Debounced (`1.5s` dwell, `8s` cooldown) adaptive low-light / concert 5x / portrait / macro hint engine |
| `data/local/PresetStore.kt` | `[ACTIVE]` | `PresetRepository`, `LocalPresetStore`, `AppSettings`, `VideoQualityOption` | Atomic JSON local store for favorites, custom presets, `.cube` LUT import/cleanup & app settings (`proMode`, `signatureFrame`, `videoQuality`) |
| `data/media/MediaStoreManager.kt` | `[ACTIVE]` | `MediaStoreSaver`, `GalleryPhotoReader`, `GalleryPhotoItem`, `SignatureFrameRenderer`, `SignatureFrameLayout` | Scoped MediaStore JPEG/MP4 saver (`DCIM/Noctis`), EXIF-oriented Samsung Gallery loader & opt-in Leica-style frame composer |
| `engine/shader/PresetGlRenderer.kt` | `[ACTIVE]` | `PresetGlRenderer`, `NoctisShaderProgram`, `LutTextureLoader`, `OffscreenBitmapProcessor` | Shared OpenGL ES 3.2 pipeline for live OES viewfinder/video surface, `GL_TEXTURE_3D` LUT uploader & headless EGL14 bitmap grading |
| `engine/shader/ShaderSources.kt` | `[ACTIVE]` | `ShaderSources.VERTEX_SHADER_QUAD`, `GRADE_COMMON_GLSL`, `buildFragmentShader(isExternalOes)` | Single-source GLSL ES 3.00 color grading + 3D LUT + clarity + halation + grain + vignette math shared by OES & 2D |
| `engine/camera/DeviceCameraProfile.kt` | `[PLANNED]` | `DeviceCameraProfile`, `CameraCapabilityProber` | Runtime adaptive lens (`0.6x–10x/Selfie`) & Camera2 Extension capability discovery across supported Galaxy & Android devices |
| `engine/camera/CameraEngine.kt` | `[PLANNED]` | `CameraEngine`, `VideoRecorderController` | Camera2/CameraX lifecycle, lens switching, Extensions fallback, photo/video capture, hidden Pro overrides |
| `ui/camera/CameraScreen.kt` | `[PLANNED]` | `CameraScreen`, `CameraViewModel` | Main viewfinder, preset carousel, adaptive lens pills, Smart Hint chip, shutter, mode switch |
| `ui/camera/TweakAndProSheets.kt` | `[PLANNED]` | `SimpleTweakSheet`, `HiddenProDrawer` | Jargon-free human sliders + save custom preset + hidden Mode Pro controls |
| `ui/editor/GalleryEditorScreen.kt` | `[PLANNED]` | `GalleryEditorScreen`, `GalleryEditorViewModel` | Re-preset editor for any Samsung Gallery photo with hold-to-compare, intensity slider & Signature Frame toggle |
| `ui/settings/SettingsSheet.kt` | `[PLANNED]` | `SettingsSheet` | Device Tier badge, Import `.cube` LUT, manage custom presets, Signature Frame default, hidden **Mode Pro** toggle, `Noctis by AEX` |

## Unit Test Map (`app/src/test/java/com/aex/noctis/...`)

| File Path | Status | Coverage |
| :--- | :--- | :--- |
| `domain/device/DeviceTierClassifierTest.kt` | `[ACTIVE]` | S25 Ultra Hero, S24U/Z Fold6/Z Flip5 Verified Flagship, Galaxy A & Pixel Standard Fallback |
| `domain/preset/BuiltInPresetsTest.kt` | `[ACTIVE]` | 12 unique curated presets, valid metadata, lookup & Noir B&W saturation |
| `domain/preset/SliderMapperTest.kt` | `[ACTIVE]` | Neutral tweak preservation, brightness/warmth/clarity math & range clamping |
| `domain/preset/CubeLutParserTest.kt` | `[ACTIVE]` | Valid 2x2x2 `.cube` parse, incomplete RGB, 1D LUT rejection, missing header |
| `domain/hints/SmartHintEvaluatorTest.kt` | `[ACTIVE]` | Dwell debounce, cooldown, dismiss, adaptive 3x vs non-3x portrait, concert priority, 0.6x macro |
| `engine/shader/ShaderSourcesTest.kt` | `[ACTIVE]` | Verifies OES & 2D fragment shaders share identical GLSL ES 3.00 grading math & all 20 uniforms |
| `data/local/LocalPresetStoreTest.kt` | `[ACTIVE]` | Atomic disk persistence across reloads, favorites, custom CRUD, `.cube` LUT import/reload/cleanup, AppSettings |
| `data/media/MediaStoreAndFrameTest.kt` | `[ACTIVE]` | `SignatureFrameLayout` enabled/disabled geometry & Leica metadata formatting, filename sanitization |
