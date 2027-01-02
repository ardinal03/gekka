---
id: maps/domain
axis: map
modules: [domain]
applies_to:
  - "domain/**"
depends_on:
  - horizontal/domain-layer
max_lines: 120
---
# Module Map — `:domain` (Pure Kotlin JVM)

> Base path: `domain/src/main/kotlin/com/aex/gekka/domain/` | Sync via `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`

## Source Files
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `di/DispatcherQualifiers.kt` | `@IoDispatcher`, `@DefaultDispatcher`, `@MainDispatcher` | Pure-JVM `javax.inject.Qualifier` annotations for coroutine dispatchers |
| `util/SafeCatch.kt` | `rethrowIfCancellation`, `runSuspendCatching` | Coroutine-safe exception helpers rethrowing `CancellationException` & fatal `Error`s |
| `model/GekkaConstants.kt` | `GekkaConstants` (`Brand`, `Storage`, `Device`, `Slider`, `Lut`, `SmartHint`, `SignatureFrame`, `ShaderUniforms`) | Single centralized cross-module constants registry |
| `model/GekkaPalette.kt` | `GekkaPalette` | Shared ARGB hex color registry for `:app` theme & `:data` frame renderer |
| `model/PresetModels.kt` | `PresetCategory`, `PresetTab`, `GrainLevel`, `OpticalFxState`, `CameraPreset`, `HardwareRecipe` | Core preset, Editor neutral `Original`, Optical FX & hardware recipe models |
| `model/ColorGradeModels.kt` | `GlowStyle`, `ColorGradeParams`, `SimpleTweak`, `ResolvedShaderGrade` | Clamped shader grading parameters, `GlowStyle` & resolved uniform bundle |
| `model/SignatureFrameModels.kt` | `SignatureFrameStyle`, `SignatureFrameConfig` | 4-style Signature Frame configuration models |
| `model/PhotoCropTransform.kt` | `PhotoCropTransform`, `EditorCropAspect` | Non-destructive Editor rotation, D4 horizontal flip, zero-black-corner straighten scale math & orientation-aware center crop |
| `model/CameraModels.kt` | `LensType`, `CaptureMode`, `ExtensionMode`, `PhotoSceneBoost`, `DeviceTier`, `DeviceIdentity`, `SceneMetrics`, `SmartHint`, `SmartHintType`, `SmartHintAction`, `ProOverrides` | Camera session, 3-Tier device, lens, S25U scene boost, Smart Hint & hidden Pro Mode models |
| `model/CameraProfileModels.kt` | `FlashMode`, `TimerOption`, `DeviceCameraCapabilities`, `CameraSessionState` | Immutable (`ImmutableList`/`ImmutableSet`) runtime camera profile & session state |
| `model/VideoRecordingModels.kt` | `VideoRecordingConfig`, `VideoRecordingState`, `VideoTrimRequest` | Validated pure video recording config, live REC state & lossless trim request |
| `model/ThermalModels.kt` | `ThermalLevel`, `ViewfinderPowerPolicy`, `ThermalPolicyResolver` | Zero-frame-skip (`drawEveryNthFrame = 1` always) thermal preview shader relief policy |
| `model/SettingsModels.kt`, `model/ExternalMediaMeta.kt` | `AppSettings`, `PhotoAspectRatio`, `VideoQualityOption`, `MediaUri`, `GalleryPhotoItem`, `ExternalMediaMeta` | Pure domain settings, framework-free media value objects & external media metadata |
| `repository/PresetRepository.kt` | `PresetRepository` | Domain port for presets, favorites, custom CRUD, `.cube` LUTs & settings |
| `repository/MediaRepository.kt` | `MediaRepository` | Domain port for captured JPEG develop/save, gallery reads, export & `Boolean` `commitPendingVideo` |
| `repository/CameraGateway.kt` | `CameraGateway` | Domain port for Camera2 probing, session ownership tokens, lens/zoom/ext/EV/flash/AF/Pro/FPS & capture |
| `repository/VideoRecorderGateway.kt` | `VideoRecorderGateway` | Domain port for GPU live-LUT video recording |
| `camera/BackgroundDevelopQueue.kt` | `BackgroundDevelopQueue`, `DevelopResult` | Bounded serial (`max 3`) non-blocking photo develop queue with `countLock` & `NonCancellable` flush |
| `camera/ExposureBiasPolicy.kt` | `ExposureBiasPolicy` | Computes daylight `-0.3 EV` baseline steps from `evStepSize` (skipped on `NIGHT` Extension) |
| `camera/FaceMeteringTracker.kt` | `FaceMeteringTracker`, `SensorRegion`, `FaceMeteringUpdate` | Invisible Auto Face-Priority AE/AF metering tracker (`400ms` dwell, `800ms` grace, deadband, `<=1.5Hz`) |
| `camera/PhotoSceneBoostPolicy.kt` | `PhotoSceneBoostPolicy` | Resolves hardware-supported `Standar/Organik/Malam/Potret` boosts, `RAW_SENSOR` eligibility & Selfie Screen Flash triggers |
| `camera/OrganicRawPolicy.kt` | `OrganicRawPolicy` | Pure `RAW Organik` eligibility (`<=2.0x` zoom, Flash OFF, non-SEVERE) & ISO/thermal-adaptive `1/3/5`-frame burst policy |
| `camera/LensSelectionPolicy.kt` | `LensSelectionPolicy` | 3-Tier adaptive multi-lens discovery (`0.6x–10x`, incl. `1.5x Street 35mm`) & Extension fallback |
| `camera/AspectRatioCropMath.kt` | `AspectRatioCropMath`, `CenterCropScale`, `PixelCropRect` | Pure GL center-crop scaling, orientation-aware JPEG crop & Camera2 orientation math |
| `camera/WhiteBalanceKelvinMapper.kt` | `WhiteBalanceKelvinMapper`, `RggbGains` | Pure Tanner-curve Kelvin (`2500K..8000K`) -> normalized RGGB gains |
| `device/DeviceTierClassifier.kt` | `DeviceTierClassifier` | Pure 3-Tier classifier (`HERO_S25_ULTRA`, `VERIFIED_GALAXY_FLAGSHIP`, `STANDARD_ANDROID`) |
| `preset/BuiltInPresets.kt` | `BuiltInPresets` (`ALL`, `DAILY_PICKS`, `DEFAULT`, `findById`) | 17 curated presets backed by bundled `17³` `.cube` LUTs (`asset://luts/`), `GlowStyle` & Optical FX auto-pairing |
| `preset/LegacyPresetIdMigrator.kt` | `LegacyPresetIdMigrator` | Pure 12 → 17 legacy preset ID migrator |
| `preset/DateStampFormatter.kt` | `DateStampFormatter` | Pure `GregorianCalendar` retro `'YY MM DD` formatter (immune to Buddhist locales) |
| `preset/SliderMapper.kt` | `SliderMapper` | Maps 4 human sliders + `OpticalFxState` + `defaultLutIntensity` to clamped `ResolvedShaderGrade` |
| `preset/CubeLutParser.kt` | `CubeLutData`, `CubeLutParseException`, `CubeLutParser` | Pure streaming Adobe 3D `.cube` parser (sizes 2..65) |
| `preset/SignatureFrameLayout.kt` | `SignatureFrameLayout` | Pure 4-style Signature Frame (`Putih`, `Hitam`, `Polaroid`, `Film 35mm`) geometry & metadata calculator |
| `hints/SmartHintEvaluator.kt` | `SmartHintEvaluator` | Debounced (`1.5s` dwell, `8s` cooldown) adaptive scene hint engine with per-action dismiss tracking |
| `hints/SmartHintRules.kt` | `SmartHintRules` | Stateless scene-heuristic detector for viewfinder Smart Hints |
| `usecase/PresetUseCases.kt` | `ObservePresetsUseCase`, `ToggleFavoritePresetUseCase`, `SaveCustomPresetUseCase`, `RenameCustomPresetUseCase`, `DeleteCustomPresetUseCase`, `ImportCubeLutUseCase`, `ResolveShaderGradeUseCase` | Preset CRUD, favorites, exact LUT/FX baking, `.cube` import & shader grade resolution |
| `usecase/CoreUseCases.kt` | `GetDeviceIdentityUseCase`, `ObserveAppSettingsUseCase`, `UpdateAppSettingsUseCase`, `EvaluateSmartHintUseCase`, `ListGalleryPhotosUseCase`, `ExportGradedPhotoUseCase` | Device tier, settings, Smart Hint & gallery export interactors |
| `usecase/CameraUseCases.kt` | `AppliedCameraRecipe`, `ApplyPresetToCameraUseCase`, `DevelopCapturedJpegUseCase`, `CaptureGradedPhotoUseCase` | Applies preset recipes (`baselineEvSteps`) & develops/captures sRGB graded JPEG to `DCIM/Gekka` |
| `usecase/VideoRecordingUseCases.kt` | `StartVideoRecordingUseCase`, `PauseVideoRecordingUseCase`, `ResumeVideoRecordingUseCase`, `StopVideoRecordingUseCase`, `SaveVideoSnapshotUseCase`, `ExtractVideoFrameUseCase`, `TrimVideoUseCase` | Scoped `DCIM/Gekka` MP4 start/pause/resume/stop lifecycle, live-LUT snapshot, frame grab & lossless video trim |

## Unit Tests (`domain/src/test/kotlin/com/aex/gekka/domain/`)
| Test File | Coverage |
| :--- | :--- |
| `camera/AspectRatioCropMathTest.kt` | Center-crop math across ratios, invalid-dimension guard & Camera2 JPEG orientation |
| `camera/BackgroundDevelopQueueTest.kt` | Bounded capacity (`maxPendingJobs`), serial FIFO order, `ATOMIC` & `NonCancellable` flush |
| `camera/ExposureBiasPolicyTest.kt` | Daylight `-0.3 EV` step scaling (`0.1`/`1/6`/`1/3 EV`), `NIGHT` skip & clamping |
| `camera/FaceMeteringTrackerTest.kt` | Area bounds (`1.5%..65%`), `400ms` dwell, `800ms` grace hold, deadband & throttle |
| `camera/PhotoSceneBoostPolicyTest.kt` | `Standar/Organik/Malam/Potret` availability/bypass cycling & warm Selfie Screen Flash auto/manual triggers |
| `camera/OrganicRawPolicyTest.kt` | `RAW Organik` zoom/flash/thermal eligibility & ISO-adaptive `1/3/5`-frame burst resolution |
| `camera/LensSelectionPolicyTest.kt` | S25U 6-lens discovery (`0.6x–10x`), Z Flip 2-lens adaptation & Extension fallback |
| `camera/ThermalPolicyResolverTest.kt` | `drawEveryNthFrame = 1` always + `MODERATE`/`SEVERE` preview FX relief |
| `camera/WhiteBalanceKelvinMapperTest.kt` | Warm/cool RGGB gain curve & Kelvin clamping |
| `device/DeviceTierClassifierTest.kt` | S25U Hero, S24U/Z Fold/Z Flip Verified, Galaxy A & Pixel Standard Fallback |
| `hints/SmartHintEvaluatorTest.kt` | Dwell debounce, cooldown, dismissed-hint fallthrough, portrait/concert/macro/flash hints |
| `preset/BuiltInPresetsTest.kt` | 17 unique presets, tab metadata, Daily Picks & B&W saturation |
| `preset/CubeLutParserTest.kt` | Valid `.cube` parse, incomplete table, 1D rejection, missing header |
| `preset/DateStampFormatterTest.kt` | Gregorian `'YY MM DD` formatting under Buddhist-calendar locales (`th-TH`) |
| `preset/PhotoCropTransformTest.kt` | Crop identity, modulo-4 rotation, zero-black-corner inscribed scale & orientation-aware aspect bounds |
| `preset/SignatureFrameLayoutTest.kt` | Disabled no-op & 4-style (`Putih`/`Hitam`/`Polaroid`/`Film 35mm`) geometry/metadata formatting |
| `preset/SliderMapperTest.kt` | Neutral tweak, `defaultLutIntensity`, brightness/warmth/clarity math & Optical FX |
| `usecase/DomainUseCasesTest.kt` | `SaveCustomPresetUseCase` (`.cube` & neutral intensity), `ExportGradedPhotoUseCase`, `GetDeviceIdentityUseCase` |
| `usecase/VideoRecordingUseCasesTest.kt` | Preset FPS override, pending MP4 commit (`Boolean`) & automatic discard on commit/stop failure |
| `util/SafeCatchTest.kt` | `runSuspendCatching` `Exception` vs `CancellationException`/`Error` propagation |
| `model/DomainHardeningModelTests.kt` | `ColorGradeParams`/`ResolvedShaderGrade` clamping, `VideoRecordingConfig` bounds, `FaceMeteringTracker` & `OrganicRawPolicy` guards |
