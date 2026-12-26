# Progress Tracker — Noctis (`com.aex.noctis`)

- **Current Milestone**: `M5: Hidden Pro Mode, Settings Sheet & Polish` (Completed & Hardened — **100% Feature Complete M0–M5**) -> Awaiting User Trigger for `M6: Deployment & S25U Calibration`
- **Deployment Gate**: `PAUSED` (Feature-first mode until user triggers deployment)
- **Last Updated**: 2026-12-26

## Milestone Checklist

### M0: Foundation, Branding, Skills & Token-Saving Docs
- [x] Complete product & architecture alignment via `/grill-me`
- [x] Lock official brand (**Noctis — by AEX**, `com.aex.noctis`, `DCIM/Noctis`, Minimalist Gold Lens Ring `#E5A93B` on `#000000`, opt-in Signature Frame)
- [x] Lock 3-Tier Device Support (`HERO_S25_ULTRA`, `VERIFIED_GALAXY_FLAGSHIP` S22–S25 & Z Fold/Flip, `STANDARD_ANDROID` soft fallback)
- [x] Create & sync always-on workspace rule (`AGENTS.md`), 4 workspace skills, and full `docs/` knowledge base

### M1: Project Scaffold & Domain Core (DONE)
- [x] Scaffold Android Gradle Kotlin + Jetpack Compose project (`com.aex.noctis`, `minSdk 31`, `compileSdk 36`, Gold Lens Ring Adaptive Icon, `NoctisTheme`, `MainActivity`)
- [x] Implement `domain/model` (`PresetModels.kt`, `CameraModels.kt`) & `DeviceTierClassifier.kt`
- [x] Implement `BuiltInPresets.kt` (12 curated Galaxy Flagship looks)
- [x] Implement `SliderMapper.kt`, `CubeLutParser.kt`, `SmartHintEvaluator.kt`
- [x] Write & pass JVM unit tests (`testDebugUnitTest compileDebugKotlin` — BUILD SUCCESSFUL)

### M2: Shared GPU Shader, PresetStore, MediaStore & Clean Architecture (DONE)
- [x] Enforced strict 4-module Clean Architecture (`:domain` pure JVM, `:data`, `:engine`, `:app` + DI `NoctisAppContainer` + domain `repository` ports & 13 `usecase` interactors)
- [x] Single-source OpenGL ES 3.00/3.2 shaders (`ShaderSources.kt`) shared across OES live viewfinder/video and 2D photo/editor
- [x] `PresetGlRenderer`, `NoctisShaderProgram`, `LutTextureLoader` (`GL_TEXTURE_3D`), and headless EGL14 `OffscreenBitmapProcessor`
- [x] Atomic JSON `LocalPresetRepository` implementing `:domain`'s `PresetRepository`
- [x] `AndroidMediaRepository` implementing `:domain`'s `MediaRepository` (`DCIM/Noctis`, EXIF Gallery reader, opt-in Leica `SignatureFrameRenderer`)
- [x] Full multi-module unit tests (10 test suites across `:domain`, `:data`, `:engine` — BUILD SUCCESSFUL in 19s)

### M3: Adaptive Galaxy Flagship Camera2 Engine & Viewfinder UI (DONE)
- [x] `:domain` `CameraProfileModels`, `LensSelectionPolicy` (adaptive 3-Tier lens & extension fallback), `CameraGateway`, `ApplyPresetToCameraUseCase`, `CaptureGradedPhotoUseCase` + `LensSelectionPolicyTest`
- [x] `:engine` `CameraCapabilityProber`, `CameraEngine` (multi-lens `0.6x–10x/Selfie`, Camera2 Extensions auto-fallback, throttled 2Hz `SceneMetrics`, JPEG capture), & `NoctisViewfinderSurface` (GLES 3.2)
- [x] `:data` `AndroidMediaRepository.saveCapturedJpeg` (8-way EXIF -> shared `OffscreenBitmapProcessor` -> optional `SignatureFrameRenderer` -> `DCIM/Noctis`)
- [x] `:app` Dark Pro-Minimalist `CameraScreen`, `CameraViewModel`, `PresetCarousel`, `AdaptiveLensPills`, `SmartHintChip`, `SimpleTweakSheet`, & `SaveCustomPresetDialog`

### M4: Video Live-LUT Recording & Gallery Re-Preset Editor (DONE)
- [x] `:domain` `VideoRecordingModels`, `VideoRecorderGateway`, `StartVideoRecordingUseCase`, `StopVideoRecordingUseCase` + `VideoRecordingUseCasesTest`
- [x] `:engine` `EglRecordingSurface`, `LiveLutVideoRecorder` (Android 12+ `MediaRecorder` H264/AAC into `DCIM/Noctis`), & dual-surface `NoctisViewfinderSurface`
- [x] `:data` `GalleryPreviewLoader` (fast `<=1280px` EXIF + GPU + Signature Frame preview)
- [x] `:app` `NoctisNavHost`, `RecordingTimerPill`, Android System Photo Picker (`PickVisualMedia`, zero storage permissions), & SRP `GalleryEditorScreen` (Before/After hold-to-compare, Signature Frame Off/Putih/Hitam, `.cube` import, save custom preset & full-res export)

### M5: Hidden Pro Mode, Settings Sheet & Final Polish (DONE)
- [x] `:domain` `WhiteBalanceKelvinMapper` (`2500K..8000K` -> RGGB gains) + hardware shutter/focus bounds on `DeviceCameraCapabilities` + `WhiteBalanceKelvinMapperTest`
- [x] `:engine` `CaptureRequestConfigurator` manual WB Kelvin (`COLOR_CORRECTION_GAINS`) + `CameraCapabilityProber` real shutter & min-focus probing
- [x] `:app` Opt-in `HiddenProBar` (`ISO`, `SS`, `MF`, `WB` — hidden by default), SRP `SettingsSheet` (`SettingsViewModel`, `DeviceTierStatusCard`, `SettingsToggleRows`, `CustomPresetManagerSection`, `Noctis — by AEX`), & tactile haptics on shutter/lens/preset selection

### M6: Deployment & Real S25 Ultra Calibration (Gated)
- [ ] *(Paused until user explicitly triggers deployment)*

## Changelog
- **2026-12-26**: Completed **Full Dependency & Latest SDK Audit (Android 17 / API 37)** — upgraded Gradle Wrapper `8.13` -> `9.6.1`, Foojay `0.10.0` -> `1.0.0`, AGP `8.9.1` -> `9.5.3` (migrated to AGP 9 built-in Kotlin, removed `org.jetbrains.kotlin.android`), Kotlin `2.1.20` -> `2.4.21`, raised `compileSdk` to `37.1` (`release(37) { minorApiLevel = 1 }`) & `targetSdk` to `37`, bumped all Jetpack/Compose BOM (`2026.12.00`)/Coroutines/Gson/ExifInterface/DataStore libraries to latest stable, pruned 5 unused CameraX artifacts from `:engine`, added reusable `NoctisSlider` (`SliderState`) & migrated `rememberBottomSheetState`, and cleared `[EmptySuperCall]`. Achieved **100% `ZERO_ALL_WARNINGS`** (0 compiler, 0 code Lint, 0 dependency Lint warnings) across all 4 modules.
- **2026-12-26**: Completed **M4–M5 Final Hardening Pass** (8 production fixes): added pure `AspectRatioCropMath` GL center-crop across 19.5:9 S25U / Z Fold viewfinder & 9:16 video recording (zero stretch), synchronous `CountDownLatch` GL recording surface detach before `MediaRecorder.stop()` (zero SIGSEGV / `EGL_BAD_SURFACE`), `EGL_RECORDABLE_ANDROID` ES3->ES2 config fallback, `StopVideoRecordingUseCase` ghost MP4 MediaStore discard on ultra-short/failed stops, Samsung Camera2 HAL safe ISO/shutter fallback pairs when `CONTROL_AE_MODE_OFF`, removed unsafe manual Compose `.recycle()` calls in `GalleryEditorViewModel`, fixed startup `.cube` LUT hydration + stale-load race guard in `CameraViewModel`, and added live last-photo mini-thumbnail in `BottomThumbBar`. All 4 modules pass 14 unit test suites & Android Lint with `ZERO_CODE_WARNINGS`.
- **2026-12-26**: Completed **M5 (100% Feature Complete M0–M5)** — added `WhiteBalanceKelvinMapper` + Camera2 manual WB Kelvin (`COLOR_CORRECTION_GAINS`) & real shutter/focus bounds, opt-in `HiddenProBar` (`ISO`/`SS`/`MF`/`WB`, default OFF), SRP `SettingsSheet` (Device Tier status card, `.cube` LUT import, Video quality `4K30/4K60/1080p`, default Signature Frame Putih/Hitam, hidden Mode Pro switch, custom preset rename/delete manager, `Noctis — by AEX`), and tactile haptics. All 4 modules compiled, passed 13 unit test suites & Android Lint with `ZERO_CODE_WARNINGS`.
- **2026-12-26**: Completed **M4** — implemented GPU live-LUT video recording (`EglRecordingSurface`, `LiveLutVideoRecorder`, dual-surface `NoctisViewfinderSurface`, `Start/StopVideoRecordingUseCase`), Play Store-compliant **Gallery Re-Preset Editor** (`PickVisualMedia` System Photo Picker, press-and-hold Before/After, Signature Frame Off/Putih/Hitam, `.cube` LUT import, full-res export to `DCIM/Noctis`), and `NoctisNavHost`. All 4 modules compiled, passed 12 unit test suites & Android Lint with `ZERO_CODE_WARNINGS`.
- **2026-12-26**: Completed **M3 SRP Refactor & Hardening** — split all oversized/multi-class files into single-responsibility files (`:data/media/` 5 files, `:data/local/PresetCatalogDiskStore`, `:engine/shader/` 4 files, `:engine/camera/` 4 files, `:app/ui/camera/components/` 8 focused Compose files + `CameraUiState`). Hardened 6 M3 bugs: `LifecycleEventObserver` `ON_PAUSE`/`ON_RESUME` camera release/reattach, `openGeneration` stale-`CameraDevice` leak guard, upright `JPEG_ORIENTATION` + `JPEG_QUALITY`, `CONTROL_AF_TRIGGER_START` tap-to-focus, `NoctisViewfinderSurface` 3D LUT upload deduplication, and `ViewModel.onCleared()` release. Added permanent Auto-Commit & Strict SRP rules (ADR-015). All tests & Lint `ZERO_CODE_WARNINGS`.
- **2026-12-26**: Completed **M3** — implemented `:domain` `LensSelectionPolicy` & `CameraGateway`, `:engine` `CameraCapabilityProber`, `CameraEngine` (multi-lens optical zoom, Camera2 Extensions auto-fallback, 2Hz `SceneMetrics`, still JPEG capture) & `NoctisViewfinderSurface`, `:data` `saveCapturedJpeg`, and `:app` Dark Pro-Minimalist `CameraScreen` + `PresetCarousel` + `SimpleTweakSheet`. All 4 modules compiled, passed 11 unit test suites & Android Lint with `ZERO_CODE_WARNINGS`.
- **2026-12-26**: Completed ruthless pre-M3 security/graphics/concurrency audit & hardening across all 4 modules (13 fixes): fixed 3D LUT half-texel shift (`uLutSize`), centered vignette/grain under OES crop (`vScreenUv`), skipped redundant 4-tap GPU fetches, hardened EGL3/pbuffer/`GL_MAX_TEXTURE_SIZE` checks, removed `runBlocking` ANR bombs from `LocalPresetRepository` with `catalogLock` + `Mutex`, added 12 MB LUT OOM cap + `canonicalFile` check + JSON corruption recovery + DataStore `ReplaceFileCorruptionHandler`, handled all 8 EXIF orientations (selfie flips), added Signature Frame anti-collision auto-scaling, and fixed lowercase/tab `.cube` parser bugs. All tests & Lint `ZERO_CODE_WARNINGS`.
- **2026-12-26**: Migrated to **Gradle Daemon Toolchain** (`gradle/gradle-daemon-jvm.properties` JDK 21 + Foojay resolver) and eliminated scattered hardcoded values across all 4 modules via centralized `NoctisConstants`, `NoctisPalette`, `NoctisDimens`, `NoctisStringMapper`, `colors.xml`, and `strings.xml` (including `<plurals>`). All modules pass unit tests & Android Lint with `ZERO_CODE_WARNINGS`.
- **2026-12-26**: Upgraded foundation to **Jetpack DataStore Preferences + Gson + AndroidX ExifInterface + Navigation Compose + Material Icons Extended**, enforced **Google Play Photo & Video Permissions compliance** (removed `READ_MEDIA_IMAGES` & `READ_EXTERNAL_STORAGE` in favor of Android System Photo Picker + app-owned scoped MediaStore, added `data_extraction_rules.xml`, unlocked orientation for Z Fold/large screens, set `targetSdk 36`), and eliminated all `[ExifInterface]`, `[UseKtx]`, `[LockedOrientationActivity]`, `[ObsoleteSdkInt]`, and `[UnusedResources]` Lint warnings (`ZERO_CODE_WARNINGS`).
- **2026-12-26**: Refactored project to **Strict 4-Module Clean Architecture** (`:domain` pure Kotlin JVM with zero Android SDK imports, `:data` -> `:domain`, `:engine` -> `:domain`, `:app` Presentation + `NoctisAppContainer` DI Composition Root). Added domain repository ports (`PresetRepository`, `MediaRepository`), 13 focused Use Cases, and `DomainUseCasesTest`; all 4 modules compiled & passed 10 unit test suites (`BUILD SUCCESSFUL`).
- **2026-12-26**: Completed **M2** — implemented single-source GLSL ES 3.00 color grading (`ShaderSources.kt`), OpenGL ES 3.2 live + headless EGL14 offscreen renderer & 3D LUT texture loader (`PresetGlRenderer.kt`), atomic JSON `LocalPresetStore` with `.cube` import & settings (`PresetStore.kt`), and `MediaStoreManager.kt` (`DCIM/Noctis` saver, EXIF Gallery reader, opt-in Leica `SignatureFrameRenderer`). All 8 unit test suites & `compileDebugKotlin` GREEN.
- **2026-12-26**: Completed **M1** — scaffolded `com.aex.noctis` Gradle 8.13 / AGP 8.9.1 / Kotlin 2.1.20 / Compose project with Minimalist Gold Lens Ring adaptive icon, `NoctisTheme`, full pure-Kotlin domain core (`DeviceTierClassifier`, 12 `BuiltInPresets`, `SliderMapper`, `CubeLutParser`, `SmartHintEvaluator`), and 5 passing JVM unit test suites (`testDebugUnitTest compileDebugKotlin` GREEN). Fixed `refresh_tree.sh` maxdepth to 12.
- **2026-12-26**: Locked official branding (**Noctis — by AEX**, `com.aex.noctis`, `DCIM/Noctis`, Warm Amber/Gold Lens Ring icon, opt-in Leica-style Signature Frame) and 3-Tier Galaxy Flagship compatibility architecture via `/grill-me`; synced `AGENTS.md`, skills, and all `docs/*.md`.
- **2026-12-26**: Completed initial `/grill-me` design alignment and initialized workspace rules (`AGENTS.md`), 4 domain skills in `.agents/skills/`, and full token-saving documentation suite in `docs/`.
