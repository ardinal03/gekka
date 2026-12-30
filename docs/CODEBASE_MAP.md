# Codebase Map — Gekka (`com.aex.gekka`)

> **Purpose**: Zero-full-read index of every module, file, primary class/interface, and public API contract.
> **Rule**: Update this table at the end of EVERY task (run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`).

Status Legend: `[ACTIVE]` = implemented | `[PLANNED]` = scheduled in roadmap

## Workspace & Meta Files

| Path | Status | Responsibility |
| :--- | :--- | :--- |
| `AGENTS.md` | `[ACTIVE]` | Always-on workspace rules (token-saving protocol, mandatory doc sync, no premature deployment) |
| `.agents/skills/*` | `[ACTIVE]` | 4 domain skills (`token-efficient-dev`, `preset-pipeline-authoring`, `s25u-camera2-engine`, `doc-sync-guardian`) + `refresh_tree.sh` |
| `docs/*.md` | `[ACTIVE]` | Token-saving living documentation: canonical master spec **[`GEKKA_CAMERA_SPEC.md`](./GEKKA_CAMERA_SPEC.md)** (v3 Final), **[`UI_COMPONENT_AUDIT.md`](./UI_COMPONENT_AUDIT.md)** (atomic UI/UX map & newbie enhancements), plus `INDEX`, `CODEBASE_MAP`, `WORKFLOW`, `PROGRESS`, `DECISIONS`, `AUDIT_REPORT` (legacy domain specs archived) |
| `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle/gradle-daemon-jvm.properties` | `[ACTIVE]` | Multi-module Gradle 9.9.4 + Daemon Toolchain (JDK 21 + Foojay 1.0.0) + AGP 9.5.3 (Built-in Kotlin) + Kotlin 2.5.0 + Gson 2.15.0 + Android 17 (`compileSdk 37.1`, `targetSdk 37`) (`:domain`, `:data`, `:engine`, `:app`) |

## `:domain` — Pure Kotlin JVM Module (`domain/src/main/kotlin/com/aex/gekka/domain/...`)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `model/GekkaConstants.kt` | `[ACTIVE]` | `GekkaConstants` (`Brand`, `Storage`, `Device`, `Slider`, `Lut`, `SmartHint`, `SignatureFrame`, `ShaderUniforms`) | Single centralized registry of cross-module constants (zero scattered magic values) |
| `model/GekkaPalette.kt` | `[ACTIVE]` | `GekkaPalette` | Shared ARGB color hex registry consumed by `:app` `GekkaTheme` & `:data` `SignatureFrameRenderer` |
| `model/PresetModels.kt` | `[ACTIVE]` | `CameraPreset` (`ORIGINAL`, `isOriginal`), `ColorGradeParams` (`defaultLutIntensity`), `SimpleTweak`, `ResolvedShaderGrade`, `HardwareRecipe`, `PresetCategory`, `PresetTab`, `GrainLevel`, `OpticalFxState`, `SignatureFrameConfig`, `SignatureFrameStyle` | Core immutable preset, Editor neutral `Original` identity preset, `.cube` LUT intensity preservation, decoupled Optical FX (`Grain`/`Glow`/`Date Stamp`), tab taxonomy & Signature Frame entities |
| `model/CameraModels.kt` | `[ACTIVE]` | `LensType`, `CaptureMode`, `ExtensionMode`, `DeviceTier`, `DeviceIdentity`, `SceneMetrics`, `SmartHint`, `SmartHintType`, `SmartHintAction`, `ProOverrides` | Camera session, 3-Tier device support, lens, hint & hidden Pro Mode entities |
| `model/CameraProfileModels.kt` | `[ACTIVE]` | `FlashMode`, `TimerOption`, `DeviceCameraCapabilities`, `CameraSessionState` | Discovered camera capability & live session state entities |
| `model/VideoRecordingModels.kt` | `[ACTIVE]` | `VideoRecordingConfig`, `VideoRecordingState` | Pure video recording config & live REC state entities |
| `model/ThermalModels.kt` | `[ACTIVE]` | `ThermalLevel`, `ViewfinderPowerPolicy`, `ThermalPolicyResolver` | Zero-frame-skip (`drawEveryNthFrame = 1` always) thermal preview shader relief policy protecting viewfinder & video FPS |
| `model/SettingsModels.kt` | `[ACTIVE]` | `AppSettings`, `PhotoAspectRatio`, `VideoQualityOption`, `MediaUri`, `GalleryPhotoItem` | Pure domain settings (incl. `photoAspectRatio` `4:3/3:2/1:1/16:9/Full`, `gridEnabled`, `dateStampEnabled` default OFF, `volumeShutterEnabled`, separate `photoShutterSoundEnabled` & `videoShutterSoundEnabled` default OFF, `proModeEnabled`, `signatureFrame`, `videoQuality`) & framework-free media value objects |
| `repository/PresetRepository.kt` | `[ACTIVE]` | `PresetRepository` | Domain port for presets, favorites, custom CRUD, `.cube` LUTs & settings |
| `repository/MediaRepository.kt` | `[ACTIVE]` | `MediaRepository` | Domain port for captured JPEG grading/saving, app-owned gallery reads, Photo Picker export & `Boolean` `commitPendingVideo` verification |
| `repository/CameraGateway.kt` | `[ACTIVE]` | `CameraGateway` | Domain port abstracting Camera2 hardware probing, session ownership tokens (`acquireSessionToken`/`releaseSession`), lens/smooth-zoom/extension/EV/flash/video-FPS/focus control & JPEG capture |
| `repository/VideoRecorderGateway.kt` | `[ACTIVE]` | `VideoRecorderGateway` | Domain port abstracting GPU live-LUT video recording |
| `camera/BackgroundDevelopQueue.kt` | `[ACTIVE]` | `BackgroundDevelopQueue`, `DevelopResult` | Bounded serial (`max 3 jobs`) non-blocking background photo develop queue with synchronized `countLock` & `NonCancellable` safe flush |
| `camera/ExposureBiasPolicy.kt` | `[ACTIVE]` | `ExposureBiasPolicy.computeDefaultEvSteps(...)` | Computes automatic daylight `-0.3 EV` baseline steps from `CONTROL_AE_COMPENSATION_STEP` (skipped on `NIGHT` Extension) |
| `camera/LensSelectionPolicy.kt` | `[ACTIVE]` | `LensSelectionPolicy` | Pure adaptive multi-lens discovery (`0.6x–10x`, incl. `1.5x Street 35mm`) & graceful fallback policy across 3 device tiers |
| `camera/AspectRatioCropMath.kt` | `[ACTIVE]` | `AspectRatioCropMath`, `CenterCropScale`, `PixelCropRect` | Pure OpenGL aspect-ratio center-crop scaling, orientation-aware still JPEG crop (`3:4/9:16/1:1/Full`) & Camera2 JPEG orientation math |
| `camera/WhiteBalanceKelvinMapper.kt` | `[ACTIVE]` | `WhiteBalanceKelvinMapper`, `RggbGains` | Pure Tanner-curve Kelvin (`2500K..8000K`) -> normalized RGGB white-balance gain mapper |
| `device/DeviceTierClassifier.kt` | `[ACTIVE]` | `DeviceTierClassifier.classify(manufacturer, model)` | Pure 3-Tier classifier (`HERO_S25_ULTRA`, `VERIFIED_GALAXY_FLAGSHIP`, `STANDARD_ANDROID`) |
| `preset/BuiltInPresets.kt` | `[ACTIVE]` | `BuiltInPresets.ALL`, `BuiltInPresets.DAILY_PICKS`, `BuiltInPresets.DEFAULT`, `BuiltInPresets.findById(id)` | 17 curated v3 presets across `ANALOG`/`CCD_2000S`/`MODERN` + 5 Daily Picks & auto-pairing Optical FX defaults (all `ExtensionMode.AUTO` for 0ms zero-freeze switching) |
| `preset/LegacyPresetIdMigrator.kt` | `[ACTIVE]` | `LegacyPresetIdMigrator.migrateOrKeep(id)`, `migrateSet(ids)` | Pure 12 → 17 legacy preset ID migrator preserving user favorites & settings |
| `preset/DateStampFormatter.kt` | `[ACTIVE]` | `DateStampFormatter.format(epochMillis)` | Pure retro `'YY MM DD` camera date stamp formatter |
| `preset/SliderMapper.kt` | `[ACTIVE]` | `SliderMapper.resolveGrade(preset/base, tweak, opticalFx)` | Maps 4 Indonesian human sliders + decoupled `OpticalFxState` (`Grain`/`Glow`) to clamped `ResolvedShaderGrade` |
| `preset/CubeLutParser.kt` | `[ACTIVE]` | `CubeLutData`, `CubeLutParseException`, `CubeLutParser.parse(...)` | Pure streaming Adobe 3D `.cube` LUT parser (sizes 2..65) |
| `preset/SignatureFrameLayout.kt` | `[ACTIVE]` | `SignatureFrameLayout.compute(...)` | Pure Leica/Hasselblad Signature Frame geometry & typography metadata calculator |
| `hints/SmartHintEvaluator.kt` | `[ACTIVE]` | `SmartHintEvaluator.evaluate(...)`, `dismiss(...)`, `resetSession()` | Debounced (`1.5s` dwell, `8s` cooldown) adaptive scene hint engine |
| `usecase/PresetUseCases.kt` | `[ACTIVE]` | `ObservePresetsUseCase`, `ToggleFavoritePresetUseCase`, `SaveCustomPresetUseCase`, `RenameCustomPresetUseCase`, `DeleteCustomPresetUseCase`, `ImportCubeLutUseCase`, `ResolveShaderGradeUseCase` | Preset CRUD, favorites, slider baking, `.cube` import & shader grade resolution |
| `usecase/CoreUseCases.kt` | `[ACTIVE]` | `GetDeviceIdentityUseCase`, `ObserveAppSettingsUseCase`, `UpdateAppSettingsUseCase`, `EvaluateSmartHintUseCase`, `ListGalleryPhotosUseCase`, `ExportGradedPhotoUseCase` | Device tier, settings, Smart Hint & gallery export interactors |
| `usecase/CameraUseCases.kt` | `[ACTIVE]` | `AppliedCameraRecipe`, `ApplyPresetToCameraUseCase` (`applyWithResult`), `DevelopCapturedJpegUseCase`, `CaptureGradedPhotoUseCase` | Applies preset hardware recipes (returning applied `baselineEvSteps` for daylight `-0.3 EV`) & develops/captures WYSIWYG graded sRGB JPEG to `DCIM/Gekka` |
| `usecase/VideoRecordingUseCases.kt` | `[ACTIVE]` | `StartVideoRecordingUseCase`, `StopVideoRecordingUseCase` | Creates/commits/discards scoped `DCIM/Gekka` MP4 URIs around `VideoRecorderGateway` |

## `:data` — Android Data Adapter Module (`data/src/main/java/com/aex/gekka/data/...`)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `local/GekkaSettingsDataStore.kt` | `[ACTIVE]` | `GekkaSettingsDataStore` | Jetpack DataStore Preferences adapter (`applicationContext`, `ReplaceFileCorruptionHandler`, atomic `update(transform)`) |
| `local/PresetCatalogDiskStore.kt` | `[ACTIVE]` | `PresetCatalogDiskStore` | Atomic `fd.sync()` nullable-DTO Gson catalog I/O + portable relative 12 MB bounded `.cube` LUT storage & canonical containment |
| `local/LocalPresetRepository.kt` | `[ACTIVE]` | `LocalPresetRepository` | Thread-safe `PresetRepository` (`catalogLock`, strict FIFO `Channel` settings write queue, ref-counted shared LUT delete, `defaultLutIntensity` persistence) |
| `data/consumer-rules.pro` | `[ACTIVE]` | Consumer R8 rules | Protects nullable Gson catalog DTOs under `:app:minifyReleaseWithR8` |
| `media/BitmapGrader.kt` | `[ACTIVE]` | `BitmapGrader` | Decoupled functional port injected by `:app/di` so `:data` never depends on `:engine` |
| `media/DateStampRenderer.kt` | `[ACTIVE]` | `DateStampRenderer.applyIfEnabled(source, dateStampText)` | Retro amber-orange monospace `'YY MM DD` Canvas renderer applied before `SignatureFrameRenderer` (upright portrait/landscape) |
| `media/SignatureFrameRenderer.kt` | `[ACTIVE]` | `SignatureFrameRenderer` | Opt-in Leica/Hasselblad frame renderer with narrow-crop text collision auto-scaling |
| `media/MediaStoreSaver.kt` | `[ACTIVE]` | `MediaStoreSaver` | Scoped Android 12+ `DCIM/Gekka` JPEG/MP4 MediaStore writer (`QUERY_ARG_MATCH_PENDING = MATCH_ONLY` stale cleanup, `Boolean` `commitPendingVideo`) |
| `media/GalleryPhotoReader.kt` | `[ACTIVE]` | `GalleryPhotoReader` (`readPhotoDateTakenMs`, `computeSampleSize`) | App-owned `DCIM/Gekka` unified photo + MP4 video query (`DATE_ADDED DESC`), picker-safe `DATE_TAKEN` reader, 50MP/200MP RAM-safe downsampling & 8-way sRGB EXIF decoder |
| `media/GalleryPreviewLoader.kt` | `[ACTIVE]` | `GalleryPreviewLoader` | Fast downsampled (`<=1280px`) original + GPU-graded + Signature Frame bitmap preview loader |
| `media/AndroidMediaRepository.kt` | `[ACTIVE]` | `AndroidMediaRepository` | Concrete `MediaRepository` coordinating reader, `BitmapGrader`, `SignatureFrameRenderer`, & saver |

## `:engine` — Android Hardware & GPU Engine (`engine/src/main/java/com/aex/gekka/engine/...`)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `shader/ShaderSources.kt` | `[ACTIVE]` | `ShaderSources.VERTEX_SHADER_QUAD`, `GRADE_COMMON_GLSL`, `buildFragmentShader(isExternalOes)` | Single-source GLSL ES 3.00 color grading + half-texel 3D LUT + `vScreenUv` vignette + 4-tap skip + conditional 25-tap Vogel-spiral `uBlurAmount` frosted glass blur |
| `shader/LutTextureLoader.kt` | `[ACTIVE]` | `LutTextureLoader` | Uploads parsed `CubeLutData` to OpenGL ES 3.2 `GL_TEXTURE_3D` with linear filtering |
| `shader/GekkaShaderProgram.kt` | `[ACTIVE]` | `GekkaShaderProgram` | Compiled GLSL program, uniform binding (distinct texture units 0/1 + dummy `1x1x1` 3D LUT fallback for Adreno ES 3.0 compliance) & fullscreen quad renderer |
| `shader/PresetGlRenderer.kt` | `[ACTIVE]` | `PresetGlRenderer` | Live OpenGL ES 3.2 OES viewfinder & video surface renderer |
| `shader/OffscreenBitmapProcessor.kt` | `[ACTIVE]` | `OffscreenBitmapProcessor` | Hardened headless EGL14 ES3 `1x1` pbuffer + `GL_FRAMEBUFFER` (FBO) bitmap grader (hardware-bitmap safe, `GL_MAX_TEXTURE_SIZE` validated) |
| `shader/ViewfinderFreezeBuffer.kt` | `[ACTIVE]` | `ViewfinderFreezeBuffer` | SRP GPU-to-GPU FBO snapshot & `glBlitFramebuffer` hold eliminating black viewfinder blinks on translucent `GalleryActivity` return & Camera2 ISP cold-open warmup frames |
| `shader/GekkaViewfinderSurface.kt` | `[ACTIVE]` | `GekkaViewfinderSurface` | Fixed full-screen GLES 3.2 `GLSurfaceView` running frame-synced `RENDERMODE_WHEN_DIRTY` (1:1 camera frame pacing, zero 120Hz duplicate shader burn; bursts 120Hz strictly during 3D flip animation), GPU freeze-frame hold across pause/resume warmup, unthrottled base grade for MP4 video recording, dynamic GPU sub-viewport `updateFramingRect()`, & monotonic video PTS |
| `video/EglRecordingSurface.kt` | `[ACTIVE]` | `EglRecordingSurface` | Secondary EGL14 window surface matching context `EGL_CONFIG_ID` with ES3->ES2 fallback for `MediaRecorder.surface` |
| `video/VideoEncoderSelector.kt` | `[ACTIVE]` | `VideoEncoderSelector`, `SelectedVideoProfile` | Hardware AVC (`MediaCodecList`) portrait-4K/1080p/720p prober + right-angle MP4 `orientationHint` selector |
| `video/LiveLutVideoRecorder.kt` | `[ACTIVE]` | `LiveLutVideoRecorder` | Thread-safe (`recorderLock` + isolated `hookLock`) Android 12+ `MediaRecorder` (`VideoEncoderSelector`, `orientationHint`, `"rwt"` retry, `OnErrorListener`, silent mic fallback, explicit `activeInputSurface.release()`) |
| `camera/DeviceCameraProfile.kt` | `[ACTIVE]` | `CameraCapabilityProber` | Runtime adaptive lens (`0.6x–10x/Selfie`), zoom range, OIS, ISO/EV & Camera2 Extension discovery |
| `camera/CameraSizeSelector.kt` | `[ACTIVE]` | `CameraSizeSelector` | Optimal preview & 12MP flagship still JPEG stream resolution picker |
| `camera/FpsRangeSelector.kt` | `[ACTIVE]` | `FpsRangeSelector` | Selects Camera2 `CONTROL_AE_TARGET_FPS_RANGE`: locked `60..60` (fallback `15..60`/`30..30`) in Photo preview (cleared on still capture) & fixed `[60,60]`/`[30,30]` in Video mode |
| `camera/CaptureRequestConfigurator.kt` | `[ACTIVE]` | `CaptureRequestConfigurator`, `RequestConfigSnapshot` | Camera2 request builder (`CONTROL_ZOOM_RATIO`, `TARGET_FPS_RANGE` preview-only, damped `CONTINUOUS_VIDEO` AF preventing 60fps focus hunting, `JPEG_ORIENTATION`, `EDGE_MODE_OFF`, OIS, flash, AF metering, Pro overrides) |
| `camera/SceneMetricsExtractor.kt` | `[ACTIVE]` | `SceneMetricsExtractor` | Throttled `<= 2 Hz` `TotalCaptureResult` -> `:domain` `SceneMetrics` extractor |
| `camera/ThermalMonitor.kt` | `[ACTIVE]` | `ThermalMonitor` | Android 12+ `PowerManager.OnThermalStatusChangedListener` exposing `:domain` `ThermalLevel` `StateFlow` |
| `camera/GekkaShutterPcmSynthesizer.kt` | `[ACTIVE]` | `GekkaShutterPcmSynthesizer` | Pure deterministic 48kHz 16-bit mono PCM synthesizer producing Gekka's ~48ms soft Leica/leaf-shutter mechanical click (`0.85` FS, smartphone-speaker tuned `220–400Hz` + `1280/2150Hz`, raised-cosine zero-pop fades) |
| `camera/GekkaShutterSound.kt` | `[ACTIVE]` | `GekkaShutterSound` | Ringer-aware & API 33+ region-compliant shutter controller playing bespoke soft mechanical PCM via static `AudioTrack` (`USAGE_MEDIA` without audio focus theft so One UI muted `STREAM_SYSTEM` doesn't silence it) and `MediaActionSound` chimes for video |
| `camera/AePrecaptureTracker.kt` | `[ACTIVE]` | `AePrecaptureTracker` | Deterministic Camera2 flash AE precapture state machine ignoring HAL3 `null`-AE partial results and counting post-trigger frames once per unique total frame |
| `camera/CameraEngine.kt` | `[ACTIVE]` | `CameraEngine` | Hardened Camera2 `CameraGateway` (`threadLock` + session ownership tokens, `captureMutex`, `AePrecaptureTracker` flash metering, loop-safe Extension fallback + automatic Extension bypass for Flash ON/AUTO & manual Pro overrides, in-flight stream rebuild, `CONTROL_AF_MODE_AUTO` active-scan tap-AF + 4s reset, Extension `setRepeatingRequest` throttling & fatal error surfacing) |

## `:app` — Presentation & Composition Root (`app/src/main/java/com/aex/gekka/...`)

| File Path | Status | Primary Symbols | Key Responsibilities / Public API |
| :--- | :--- | :--- | :--- |
| `di/GekkaAppContainer.kt` | `[ACTIVE]` | `GekkaAppContainer` | Manual DI Composition Root binding `:data` & `:engine` impls to `:domain` contracts & Use Cases |
| `GekkaApplication.kt` | `[ACTIVE]` | `GekkaApplication` | Holds singleton `GekkaAppContainer` |
| `MainActivity.kt` | `[ACTIVE]` | `MainActivity` | Camera entry activity hosting `CameraScreen` & physical Volume Shutter, launching `GalleryActivity` with Frame-0 thumbnail seed |
| `GalleryActivity.kt` | `[ACTIVE]` | `GalleryActivity` | Dedicated translucent-window Activity for Gallery Preview hosting `GalleryCircleRevealHost` & launching `EditorActivity` with Frame-0 RAM seed |
| `EditorActivity.kt` | `[ACTIVE]` | `EditorActivity` | Dedicated opaque AMOLED `#000000` Activity for Gekka Photo Re-Preset Studio with full edge-to-edge cutout layout & post-save `RESULT_OK` URI return |
| `ui/theme/GekkaTheme.kt` | `[ACTIVE]` | `GekkaTheme`, `GekkaColors`, `GekkaDimens`, `GekkaUiFontFamily`, `GekkaHudFontFamily`, `GekkaTypography` | Dark Pro-Minimalist AMOLED palette (`GekkaPalette`), spacing/dimens, offline bundled Plus Jakarta Sans + JetBrains Mono (`tnum`) full Material 3 typography tokens |
| `ui/theme/GekkaSlider.kt` | `[ACTIVE]` | `GekkaSlider` | Sleek Leica/Halide 3dp Warm-Amber slider (bipolar zero-tick + 18dp circular thumb in tight 20dp container for 16dp architectural grid alignment) built on Material 3 `SliderState` |
| `ui/theme/GekkaExpressiveSlider.kt` | `[ACTIVE]` | `GekkaExpressiveSlider` | Material 3 Expressive split-track vertical-bar slider supporting unipolar (`0..1`) & bipolar (`-1..1` center-outward Amber fill, magnetic snap-to-zero, 5 stop dots, `font_scale`-safe right-aligned tabular readout) |
| `ui/theme/GekkaBottomSheet.kt` | `[ACTIVE]` | `GekkaBottomSheet` | In-hierarchy editorial bottom sheet supporting configurable `scrimAlpha` (`0f` for live-grading sheets) & `dismissOnScrimTap` alongside `Selesai`, `BackHandler`, & top-handle drag |
| `ui/resources/GekkaStringMapper.kt` | `[ACTIVE]` | `GekkaStringMapper` | Centralized `@StringRes` mapper translating `:domain` enums/IDs to `res/values/strings.xml` |
| `res/values/{colors,strings,themes}.xml`, `res/values-in/strings.xml`, `res/font/*.ttf`, `res/drawable/ic_launcher_*.xml`, `res/mipmap-anydpi/*`, `res/xml/{data_extraction_rules,locales_config}.xml` | `[ACTIVE]` | Centralized XML & Font Resources | Brand colors, full EN (`values/`) + ID (`values-in/`) Gekka localized strings & plurals, Android 13+ `locales_config.xml`, offline Plus Jakarta Sans + JetBrains Mono TTFs, Golden Gecko-Camera emblem (perched gecko + pinhole-slit eye lens) adaptive & monochrome icon & transfer rules |
| `ui/camera/CameraUiState.kt` | `[ACTIVE]` | `CameraUiState`, `CameraFeedback` | Immutable presentation state & feedback sealed events |
| `ui/camera/CameraViewModel.kt` | `[ACTIVE]` | `CameraViewModel` | Pure `:domain` Use Case ViewModel managing viewfinder, adaptive lenses, presets, tweaks, Smart Hints, timer & capture |
| `ui/camera/CameraScreen.kt` | `[ACTIVE]` | `CameraScreen` | Ultra-Airy Zero-Pill Editorial Camera coordinator (0dp GPU sub-viewport, animated ultra-whisper `0%->45%`/`82%` bottom scrim, root letterbox + bottom-deck outside-tap dismissal for Pro/Look/Flying panels, GPU 3D camera-flip trigger, optical shutter curtain pulse, Right-Center Zoom Rail, Horizon Level, spring-animated Flying Menu & Inline Filter Studio, immovable Shutter + below-Shutter `FOTO VIDEO`) |
| `ui/camera/DeviceOrientationTracker.kt` | `[ACTIVE]` | `DeviceOrientationTracker` | Lifecycle-safe `OrientationEventListener` with 15° hysteresis snapping to `0/90/180/270` for upright portrait/landscape photos & videos |
| `ui/camera/DeviceTiltTracker.kt` | `[ACTIVE]` | `DeviceTiltTracker` | Low-power gravity/accelerometer roll tracker for live Horizon Level (Waterpass) active only when `Grid + Level` is enabled & resumed |
| `ui/camera/components/CameraPermissionGate.kt` | `[ACTIVE]` | `CameraPermissionGate` | Dark Gekka runtime `CAMERA` permission gate with Settings deep-link fallback (zero broad storage permissions) |
| `ui/camera/components/CameraTopBar.kt` | `[ACTIVE]` | `CameraTopBar`, `StandardModeBanner`, `FeedbackBanner` | Clean 48dp beginner top bar (`Flash` · `Timer` · `Rasio`/`Kualitas` · `Setelan`) with 1-tap controls & seamless banners |
| `ui/camera/components/QuickControlTray.kt` | `[ACTIVE]` | `QuickControlTray` | Uniform 3-column (`3×2`) quick control grid (`Terang`, `Garis & Level`, Photo-only `Frame`, contextual preset `Grain`/`Glow`, & `Mode Pro`) with equal 1/3 column alignment |
| `ui/camera/components/ViewfinderOverlay.kt` | `[ACTIVE]` | `ViewfinderHudOverlays`, `detectViewfinderGestures` | 4-way gestures, 3×3 Grid + live Horizon Level, zero-bounce Leica rangefinder focus reticle + continuous 1:1 vertical EV rail with rotating Sun thumb & smart edge-flip, & 0%-background shadowed Pinch Zoom / Look Flash HUDs |
| `ui/camera/components/AdaptiveLensPills.kt` | `[ACTIVE]` | `AdaptiveLensPills` | Clean right-side thumb-zone Vertical Zoom Rail (`10x..0.6x`, `44dp` rows, zero floating text labels & Vertical Precision Tick-Mark Ruler with clean numeric readout) |
| `ui/camera/components/PresetTabRow.kt` | `[ACTIVE]` | `PresetTabRow` | Editorial `48dp` underlined `★ Pilihan` / `Analog` / `2000-an` / `Modern` / conditional `Kustom` tab bar shared by Camera & Editor |
| `ui/camera/components/OpticalFxRow.kt` | `[ACTIVE]` | `OpticalFxRow` | Decoupled 3-toggle Optical FX strip (`Grain: Mati/Halus/Kasar`, `Glow`, `Tanggal`) shared by Camera & Editor |
| `ui/camera/components/DateStampOverlayPreview.kt` | `[ACTIVE]` | `DateStampOverlayPreview` | Live orientation-aware retro amber `'YY MM DD` Compose viewfinder overlay (Photo mode only) |
| `ui/camera/components/PresetCarousel.kt` | `[ACTIVE]` | `PresetCarousel` | Compact `96dp` color-swatch preset strip with curated multi-stop tone gradients per preset, clean 1-line title (no repeated category), Warm Amber active border & frame-0 active centering |
| `ui/camera/components/LookDrawer.kt` | `[ACTIVE]` | `LookDrawer` | Compact 3-row Filter Studio with persistent Title + Description hint (`PresetTabRow` + `Atur` -> color-swatch `PresetCarousel` -> `GekkaExpressiveSlider`) |
| `ui/camera/components/SmartHintChip.kt` | `[ACTIVE]` | `SmartHintChip` | 100% background-free top-viewfinder whisper Smart Hint with zero-jargon Indonesian copy, pulsing Amber dot, tap-to-apply, & horizontal swipe-to-dismiss (no `×`) |
| `ui/camera/components/CameraBottomDock.kt` | `[ACTIVE]` | `BottomLookAndMenuRow`, `BottomModeRow`, `BottomThumbBar` | Zero-pill bottom thumb deck with bounded container ripples (`10dp`/`12dp`/`CircleShape`): bare `● Look ⌃` & `⊞`, spring-recoil Shutter + Video morph + clean camera-free `Cached` Flip icon (`180°` crisp turn) + pop-in Preview, & spring-underlined `FOTO   VIDEO` below Shutter |
| `ui/camera/components/SimpleTweakSheet.kt` | `[ACTIVE]` | `SimpleTweakSheet` | Minimal clear-scrim (`scrimAlpha = 0f`) 3-slider fine-tune sheet with zero footer clutter & progressive header `Reset` + `Simpan` appearing only when edited |
| `ui/camera/components/SaveCustomPresetDialog.kt` | `[ACTIVE]` | `SaveCustomPresetDialog`, `suggestCustomPresetName` | Custom preset save dialog pre-filled with a smart Indonesian mood name (e.g. `Gold 200 · Hangat`) for 1-tap saving |
| `ui/camera/components/RecordingTimerPill.kt` | `[ACTIVE]` | `RecordingTimerPill` | 100% background-free pulsing red REC dot + shadowed `MM:SS` live timer during video recording |
| `ui/camera/components/HiddenProBar.kt` | `[ACTIVE]` | `HiddenProBar`, `ProControlTab` | Opt-in symmetrical 4-column Dark Leica Hardware manual Pro bar (`ISO`, `SS`, `MF`, `WB` with `16×2dp` LED indicator & animated 120Hz `GekkaExpressiveSlider` + right `Auto` reset) |
| `ui/editor/GalleryEditorUiState.kt` | `[ACTIVE]` | `GalleryEditorUiState`, `EditorFeedback` | Immutable Gallery Preview Carousel (`isEditing`, `galleryPhotos`, LRU `previewBitmaps`/`thumbnailBitmaps`) & Re-Preset Editor state |
| `ui/editor/GalleryEditorViewModel.kt` | `[ACTIVE]` | `GalleryEditorViewModel` | Gekka `DCIM/Gekka` gallery loader with LRU bitmap window, Preview/Edit mode transitions, debounced GPU preview & full-res export |
| `ui/editor/GalleryEditorScreen.kt` | `[ACTIVE]` | `GalleryEditorScreen` | Pure full-screen Gallery Preview Carousel launching `EditorActivity` on `Edit` and auto-focusing newly exported shots on return |
| `ui/editor/PhotoEditorScreen.kt` | `[ACTIVE]` | `PhotoEditorScreen` | Dedicated Photo Editor screen (`EditorPhotoCanvas`, `EditorTopBar`, collapsed-by-default `EditorBottomTabBar`, 3 hardware panes, `Buang Perubahan?` guard & post-save auto-return) |
| `ui/editor/components/GalleryCircleRevealHost.kt` | `[ACTIVE]` | `GalleryCircleRevealHost` | Coordinate-exact `54.dp` circular preview thumbnail <-> full-screen morph container unifying open & ALL back/dismiss mechanisms (`←`, System Back, pull-down, empty gallery) |
| `ui/editor/components/GalleryPreviewCarousel.kt` | `[ACTIVE]` | `GalleryPreviewCarousel` | Full-screen `HorizontalPager` browsing all Gekka photos & MP4 videos with pinch/double-tap zoom, inline video playback & 1:1 pull-down-to-dismiss gesture |
| `ui/editor/components/GalleryVideoPlayerController.kt` | `[ACTIVE]` | `GalleryVideoPlayerController` | SRP `TextureView` + `MediaPlayer` controller with `ContentScale.Fit` aspect-fit `Matrix` eliminating translucent `SurfaceView` hole-punch black flashes |
| `ui/editor/components/GalleryVideoPreviewPage.kt` | `[ACTIVE]` | `GalleryVideoPreviewPage`, `formatVideoDuration` | Samsung One UI 7 inline `TextureView` video preview (silent auto-play loop on settle, 0-frame opaque poster snap on swipe/dismiss, floating borderless Play/Pause · slim scrubber · Mute strip) |
| `ui/editor/components/GalleryPreviewChrome.kt` | `[ACTIVE]` | `GalleryPreviewTopBar`, `GalleryPreviewBottomBar` | Samsung One UI 7 × Leica FOTOS preview chrome: top-left date/count + Gallery Picker, center-anchored parted-gap filmstrip (with video play badges), & 4-icon `Share · Edit · Info · Delete` bar |
| `ui/editor/components/GalleryPhotoInfoSheet.kt` | `[ACTIVE]` | `GalleryPhotoInfoSheet` | Flat Leica FOTOS photo & video spec sheet (`File`, `Diambil`, `Durasi`, `Resolusi · MP/4K`, `Ukuran`, `Lokasi`) |
| `ui/editor/components/EditorTopBar.kt` | `[ACTIVE]` | `EditorTopBar` | Dark Leica floating header: `Undo · Redo` (left) \| `Kembalikan · Simpan · ⋮` obsidian dropdown (right), ripple-free spring recoil |
| `ui/editor/components/EditorPhotoCanvas.kt` | `[ACTIVE]` | `EditorPhotoCanvas` | Full-size edge-to-edge canvas with 120Hz touch split-wipe (`ASLI` left \| `EDIT` right, continuous Signature Frame) + Pinch-Zoom (`1×–4×`), Pan, & Double-Tap (`1× ↔ 2.2×`) |
| `ui/editor/components/EditorControlDock.kt` | `[ACTIVE]` | `EditorBottomTabBar`, `EditorControlDock`, `EditorToolTab` | Collapsed-by-default Dark Leica bottom 3-tab selector (`Preset · Atur · Efek`) with spring Amber LED bars & active override dots |
| `ui/editor/components/EditorPresetPane.kt` | `[ACTIVE]` | `EditorPresetPane` | Tab 1 (`Preset`): mirrors Camera `LookDrawer` (`tagline`, `PresetTabRow`, color-swatch `PresetCarousel`, & `GekkaExpressiveSlider` intensity) |
| `ui/editor/components/EditorAdjustPane.kt` | `[ACTIVE]` | `EditorAdjustPane` | Tab 2 (`Atur`): compact 3-column Dark Leica hardware strip (`Terang · Hangat · Tajam`) + shared bipolar `GekkaExpressiveSlider` & fixed `36dp` per-param Reset slot |
| `ui/editor/components/EditorEffectsPane.kt` | `[ACTIVE]` | `EditorEffectsPane` | Tab 3 (`Efek`): 2-row Dark Leica hardware layout (`Grain · Glow · Tanggal` tiles with LED bars + 3-segment sliding-pill `Frame Signature` `Mati · Putih · Hitam`) |
| `ui/settings/SettingsUiState.kt` | `[ACTIVE]` | `SettingsUiState`, `SettingsFeedback` | Immutable Settings sheet state & `.cube` import feedback |
| `ui/settings/SettingsViewModel.kt` | `[ACTIVE]` | `SettingsViewModel` | Pure `:domain` Use Case ViewModel for settings, `.cube` import & custom preset management |
| `ui/settings/SettingsSheet.kt` | `[ACTIVE]` | `SettingsSheet` | Flat grouped editorial Settings sheet (`KAMERA & VIDEO`, `TAMPILAN FOTO`, `KOLEKSI & LANJUTAN`, `Profil Perangkat` + `Gekka — by AEX`) |
| `ui/settings/components/AdvancedLabSection.kt` | `[ACTIVE]` | `AdvancedLabSection` | Collapsible flat `Settings > Lanjutan & Lab` row (default collapsed) grouping `Mode Pro` & `.cube` filter import |
| `ui/settings/components/DeviceTierStatusCard.kt` | `[ACTIVE]` | `DeviceTierStatusCard` | Flat editorial hardware footer (`GEKKA — BY AEX` + device calibration tier spec, zero card/dot) |
| `ui/settings/components/SettingsToggleRows.kt` | `[ACTIVE]` | `SettingsSectionHeader`, `SettingsHairlineDivider`, `SettingsSlidingSegmentedBar`, `ImportLutActionRow`, `SettingsSwitchRow`, `GekkaPrecisionSwitch` | Flat editorial section headers, `0.5dp` hairline dividers, spring-animated sliding pill segmented bar, ripple-free `44×24dp` precision switch & clean opacity-press action rows |
| `ui/settings/components/VideoQualitySelectorRow.kt` | `[ACTIVE]` | `VideoQualitySelectorRow` | Precision 4-segment sliding-pill `Kualitas Video` bar (`1080·30`..`4K·60`) with haptic detents |
| `ui/settings/components/SignatureFrameSettingsRow.kt` | `[ACTIVE]` | `SignatureFrameSettingsRow` | Flat `Frame Signature` toggle expanding a 2-segment sliding-pill Putih/Hitam swatch bar |
| `ui/settings/components/CustomPresetManagerSection.kt` | `[ACTIVE]` | `CustomPresetManagerSection`, `RenamePresetDialog` | Collapsible flat `Preset Saya` accordion with derived mini tone swatches, ripple-free actions & `GekkaEditorialDialog` rename/delete modals |
| `ui/theme/GekkaDialog.kt` | `[ACTIVE]` | `GekkaEditorialDialog`, `GekkaDialogTextField` | Bespoke Leica/iOS dark obsidian dialog (`0.5dp` hairline rim, 50/50 split action footer, auto-focused tonal `BasicTextField` with inline clear & counter) |

## Unit Test Map (All 4 Modules)

| Module & File Path | Status | Coverage |
| :--- | :--- | :--- |
| `:domain` `DeviceTierClassifierTest.kt` | `[ACTIVE]` | S25U Hero, S24U/Z Fold6/Z Flip5 Verified Flagship, Galaxy A & Pixel Standard Fallback |
| `:domain` `BuiltInPresetsTest.kt` | `[ACTIVE]` | 12 unique presets, metadata & Noir B&W saturation |
| `:domain` `SliderMapperTest.kt` | `[ACTIVE]` | Neutral tweak, brightness/warmth/clarity math & clamping |
| `:domain` `CubeLutParserTest.kt` | `[ACTIVE]` | Valid `.cube` parse, incomplete table, 1D LUT rejection, missing header |
| `:domain` `DateStampFormatterTest.kt` | `[ACTIVE]` | Gregorian two-digit year formatting even under Buddhist-calendar locales (`th-TH`) |
| `:domain` `SignatureFrameLayoutTest.kt` | `[ACTIVE]` | Disabled no-op & enabled Leica geometry/metadata formatting |
| `:domain` `SmartHintEvaluatorTest.kt` | `[ACTIVE]` | Dwell debounce, cooldown, dismiss, adaptive 3x/non-3x portrait, concert, 0.6x macro |
| `:domain` `DomainUseCasesTest.kt` | `[ACTIVE]` | `SaveCustomPresetUseCase`, `ExportGradedPhotoUseCase`, `GetDeviceIdentityUseCase` with fakes |
| `:domain` `BackgroundDevelopQueueTest.kt` | `[ACTIVE]` | Bounded capacity (`maxPendingJobs`), serial FIFO execution order & clean `pendingCount` drain |
| `:domain` `ThermalPolicyResolverTest.kt` | `[ACTIVE]` | Verifies `drawEveryNthFrame = 1` always (zero idle/thermal FPS skip) + MODERATE/SEVERE preview FX relief |
| `:domain` `ExposureBiasPolicyTest.kt` | `[ACTIVE]` | Daylight `-0.3 EV` dynamic step scaling (`0.1`/`1/6`/`1/3 EV`), `NIGHT` Extension skip, explicit preset override & clamping |
| `:domain` `LensSelectionPolicyTest.kt` | `[ACTIVE]` | Hero S25U 6-lens discovery (`0.6x/1x/1.5x/3x/5x/10x`), Z Flip 2-lens adaptation & graceful 5x/Extension fallback |
| `:domain` `AspectRatioCropMathTest.kt` | `[ACTIVE]` | 4:3 -> 19.5:9 & 9:16 -> 3:4 center-crop math, invalid-dimension guard & Camera2 JPEG orientation |
| `:domain` `VideoRecordingUseCasesTest.kt` | `[ACTIVE]` | Preset FPS override, pending MP4 commit on stop & automatic discard on start or ultra-short stop failure |
| `:domain` `WhiteBalanceKelvinMapperTest.kt` | `[ACTIVE]` | Warm/cool RGGB gain physics & out-of-range Kelvin clamping |
| `:data` `LocalPresetStoreTest.kt` | `[ACTIVE]` | Disk reload persistence, favorites, custom CRUD, `.cube` import/cleanup, settings |
| `:data` `MediaStoreSaverTest.kt` | `[ACTIVE]` | Filename slug sanitization for `DCIM/Gekka` |
| `:data` `GalleryPhotoReaderSampleSizeTest.kt` | `[ACTIVE]` | 12MP/50MP (`8160×6120`)/200MP (`16320×12240`) & 1280px preview `computeSampleSize` bounds |
| `:engine` `AePrecaptureTrackerTest.kt` | `[ACTIVE]` | HAL3 partial `null`-AE result ignoring, unique total frame counting & legacy HAL fallback |
| `:engine` `ShaderSourcesTest.kt` | `[ACTIVE]` | OES & 2D single-source GLSL ES 3.00 parity & all 20 uniforms |
| `:engine` `FpsRangeSelectorTest.kt` | `[ACTIVE]` | Photo `null` auto-FPS, fixed `[60,60]`/`[30,30]`, variable `[30,60]` & 30fps-capped fallbacks |
| `:engine` `GekkaShutterSoundPolicyTest.kt` | `[ACTIVE]` | User toggle OFF/ON, ringer Silent/Vibrate/Normal & mandatory shutter region compliance |
| `:app` `CameraViewModelTest.kt` | `[ACTIVE]` | Shutter sound toggle & mandatory region, low storage, Camera2/Video errors, 450ms flip cooldown, `FULL` aspect override, volume shutter & custom preset Optical FX |
| `:app` `GalleryEditorViewModelTest.kt` | `[ACTIVE]` | Non-zero focus index & parallel seed preload, video vs photo delete/remove feedback, Undo/Redo & custom preset Optical FX |
| `:app` `SettingsViewModelTest.kt` | `[ACTIVE]` | `shutterSoundEnabled` & all Settings toggles + rename/delete failure feedback |
| `:app` `WholeAppIntegrityTest.kt` | `[ACTIVE]` | 100% EN/ID string & plural parity, offline font TTFs, `locales_config.xml`, Manifest privacy/portrait lock & zero Log/`println`/GPS leaks |
