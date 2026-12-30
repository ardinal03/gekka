---
id: horizontal/domain-layer
axis: horizontal
modules: [domain]
applies_to:
  - "domain/src/main/kotlin/**"
  - "domain/src/test/kotlin/**"
depends_on:
  - horizontal/architecture
max_lines: 180
---
# Horizontal Layer — `:domain` (Pure Kotlin JVM)

> **Scope**: Framework-free domain entities, mathematical policies, Use Cases, and repository/gateway contracts. Zero `android.*` imports. Symbol map: [maps/domain.md](../maps/domain.md).

## 1. Core Domain Models (`domain/model/`)

| File | Key Entities | Critical Invariants & Defaults |
| :--- | :--- | :--- |
| `GekkaConstants.kt` | `Brand`, `Storage`, `Device`, `Slider`, `Lut`, `SmartHint`, `SignatureFrame`, `ShaderUniforms` | Single source of cross-module constants (album `DCIM/Gekka`, `BUNDLED_LUT_PREFIX = "asset://luts/"`, LUT max `12 MB`, 28 shader uniform names) |
| `GekkaPalette.kt` | `GekkaPalette` | Pure ARGB hex registry (`#000000`, `#E5A93B`, `#121214`, `#F5F5F7`, `#9A9AA3`, `#E53935`) shared by `:app` theme & `:data` `SignatureFrameRenderer` |
| `PresetModels.kt` | `CameraPreset` (`ORIGINAL`), `ColorGradeParams` (`defaultLutIntensity`, `glowStyle`, `highlightRollOff`, `skinProtection`, `chromaticAberration`), `GlowStyle`, `SimpleTweak`, `ResolvedShaderGrade` (`isMonochrome`), `OpticalFxState`, `GrainLevel`, `PresetTab`, `HardwareRecipe`, `SignatureFrameConfig` | `CameraPreset.ORIGINAL` is neutral (`0f` roll-off/skin/CA); `GlowStyle` pairs optical bloom; per-preset optical roll-off, skin-tone protection & vintage-only corner CA (`ADR-025`) |
| `PhotoCropTransform.kt` | `PhotoCropTransform`, `EditorCropAspect` | Non-destructive Editor rotation (`quarterTurns`), zero-black-corner straightening (`-45°..+45°`, `computeInscribedScale`), and orientation-aware center aspect crop (`ORIGINAL`, `4:3`, `3:2`, `1:1`, `16:9`) |
| `CollageModels.kt` | `CollageLayoutType`, `CollageAspectRatio`, `CollagePaperStyle`, `CollageSpacing`, `CollageSlotOffset`, `CollageSpec` | 4 editorial Diptych/Triptych layouts (`2 Samping`, `2 Tumpuk`, `3 Strip`, `1+2`), 3 ratios (`4:5`, `1:1`, `9:16`), 3 papers (`Putih`/`Krem`/`Hitam`), spacing, optional Gekka mark (default OFF), clamped pan offsets |
| `BatchModels.kt` | `ShareIntentRoute`, `ShareIntentRoutingPolicy`, `BatchExportProgress`, `BatchExportResult` | Deterministic external Share routing (`1 -> SingleEditor`, `2–3 -> ChooseCollageOrBatch`, `4+ -> BatchStudio <= 20`) & serial batch export progress/result contracts |
| `CameraModels.kt` | `LensType`, `CaptureMode`, `ExtensionMode`, `PhotoSceneBoost`, `DeviceTier`, `DeviceIdentity`, `SceneMetrics`, `SmartHint`, `SmartHintType`, `SmartHintAction`, `ProOverrides` | `PhotoSceneBoost` (`STANDARD`/`NIGHT`/`PORTRAIT`) maps beginner `Mode Foto` to Camera2 Extensions; `SmartHintAction.EnableSceneBoost` & `Acknowledge`; `ProOverrides` has no `captureRawDng` (`ADR-019`) |
| `CameraProfileModels.kt` | `FlashMode`, `TimerOption`, `DeviceCameraCapabilities`, `CameraSessionState` | Includes discovered `evStepSize`, lens zoom bounds, OIS, Video/Preview Stabilization, shutter/ISO/focus bounds, supported Extensions per lens |
| `SettingsModels.kt` | `AppSettings` (`cameraSoundEnabled`, `mirrorFrontCamera`, `keepOriginalPhoto`, `videoStabilizationEnabled`, `hasSeenSwipeHint`), `PhotoAspectRatio`, `VideoQualityOption`, `MediaUri`, `GalleryPhotoItem` | Unified `cameraSoundEnabled = false`, `mirrorFrontCamera = true`, `keepOriginalPhoto = false`, `videoStabilizationEnabled = true`, `proModeEnabled = false`, `signatureFrame.enabled = false` (Volume Shutter always active automatically) |
| `ThermalModels.kt` | `ThermalLevel`, `ViewfinderPowerPolicy`, `ThermalPolicyResolver` | **Zero-frame-skip invariant**: `drawEveryNthFrame = 1` ALWAYS (never throttles viewfinder or video FPS); `MODERATE`/`SEVERE` only relax heavy preview shader FX while full capture renders unmodified |
| `VideoRecordingModels.kt` | `VideoRecordingConfig`, `VideoRecordingState` | `Idle`, `Recording(elapsedMs)`, `Error(message)` |

## 2. Repository & Gateway Ports (`domain/repository/`)

| Port Interface | Implemented By | Key Contract Rules |
| :--- | :--- | :--- |
| `PresetRepository` | `:data` `LocalPresetRepository` | Reactive `Flow` of presets (built-in + custom + favorites) & `AppSettings`; atomic custom CRUD, `.cube` LUT import, `updateSettings(transform)` |
| `MediaRepository` | `:data` `AndroidMediaRepository` | `saveCapturedJpeg(...)`, `listAppOwnedPhotos()`, `loadGalleryPreview(...)`, `exportGradedPhoto(...)`, `exportCollage(...)`, `createPendingVideoUri()`, `commitPendingVideo(uri): Boolean` (`ADR-021`: false triggers caller discard), `discardPendingMedia(uri)`, `deleteMedia(uri)` |
| `CameraGateway` | `:engine` `CameraEngine` | `acquireSessionToken(): Long` & `releaseSession(token: Long)` prevent stale ViewModel teardown races; exposes `sessionState`, `capabilities`, `sceneMetrics`, lens/smooth-zoom/extension/EV/flash/AF/Pro/video-FPS controls, `captureJpeg()` |
| `VideoRecorderGateway` | `:engine` `LiveLutVideoRecorder` | `recordingState: StateFlow<VideoRecordingState>`, `startRecording(config, fd)`, `stopRecording()` |

## 3. Pure Domain Math & Policies (`domain/{camera,preset,hints,device}/`)

- **`SliderMapper.resolveGrade(base, tweak, opticalFx)`**:
  - `intensity` (`0..1`) multiplies `base.defaultLutIntensity` for effective LUT/grade mix (`ADR-021`).
  - `brightness` (`-1..1`) adds `brightness * 0.55` to exposure + shadow recovery; `warmth` adds `warmth * 0.45`; `clarity` adds `clarity * 0.60`.
  - Decoupled `OpticalFxState` overrides `grain` (`GrainLevel.shaderAmount`) and `halation` (`glowEnabled` -> preset halation or default `0.22f`).
- **`ExposureBiasPolicy.computeDefaultEvSteps(...)`**: Computes daylight `-0.3 EV` baseline steps from `CONTROL_AE_COMPENSATION_STEP` (`evStepSize`), clamped to hardware EV range, **skipped on `ExtensionMode.NIGHT`**.
- **`FaceMeteringTracker`**: Invisible Auto Face-Priority AE/AF metering tracker (`1.5%..65%` sensor area gate, `400ms` dwell, `800ms` grace hold, `6%`/`15%` deadband, `<= 1.5 Hz` throttle, `+15%` box padding) preventing backlight silhouettes without exposure pumping.
- **`PhotoSceneBoostPolicy`**: Resolves hardware-supported `Standar/Malam/Potret` Camera2 Extension boosts (auto-collapsing to `STANDARD` on Video, Flash ON/AUTO, or manual Pro overrides) and warm front-camera Selfie Screen Flash triggers (`ON`, or `AUTO` in low light).
- **`BackgroundDevelopQueue`**: Bounded serial queue (`maxPendingJobs = 3`), synchronized under `countLock` with `!scope.isActive` guard, `CoroutineStart.ATOMIC`, and `withContext(NonCancellable) { serialMutex.withLock { ... } }` so shutdown flushes cleanly without leaks.
- **`AspectRatioCropMath`**: Pure GL center-crop scale (`CenterCropScale`), orientation-aware still JPEG crop (`PixelCropRect`), and Camera2 JPEG rotation calculation.
- **`LensSelectionPolicy`**: Maps discovered hardware lenses to 3-Tier pills (`0.6x/1x/1.5x/3x/5x/10x/Selfie`) and resolves graceful Extension fallbacks.
- **`WhiteBalanceKelvinMapper`**: Tanner-curve `2500K..8000K` -> normalized `RggbGains` for hidden Pro Mode.
- **`CubeLutParser`**: Pure streaming Adobe 3D `.cube` parser (`LUT_3D_SIZE` 2..65, `DOMAIN_MIN`/`DOMAIN_MAX`), rejects 1D LUTs and malformed tables.
- **`DateStampFormatter`**: Uses explicit `GregorianCalendar` so non-Gregorian locales (e.g., `th_TH` Buddhist calendar) always emit Gregorian `'YY MM DD` (`'26`, not `'69`).
- **`LegacyPresetIdMigrator`**: Maps legacy 12 preset IDs -> new 17 preset IDs without losing user favorites or custom presets.
- **`CollageLayoutCalculator`**: Pure-JVM pixel layout & clamped center-crop pan math shared identically by Compose `CollageCanvas` and `:data` `CollageRenderer` (`4:5`, `1:1`, `9:16` at `2400px` export).
- **`SmartHintEvaluator`**: `1.5s` dwell, `8s` cooldown, tracks `dismissedActions` + `emittedActionsById` per candidate inside `detectCandidate()` so dismissing one hint lets lower-priority hints surface without re-emitting duplicate actions.

## 4. Use Cases (`domain/usecase/`)
- **`PresetUseCases.kt`**: `ObservePresetsUseCase`, `ToggleFavoritePresetUseCase`, `SaveCustomPresetUseCase` (persists exact shader params + `defaultLutIntensity`; neutralizes `ColorGradeParams()`/`OpticalFxState.OFF`/`lutAssetPath = null` when `effectiveIntensity <= 0.001f`), `RenameCustomPresetUseCase`, `DeleteCustomPresetUseCase`, `ImportCubeLutUseCase`, `ResolveShaderGradeUseCase`.
- **`CoreUseCases.kt`**: `GetDeviceIdentityUseCase`, `ObserveAppSettingsUseCase`, `UpdateAppSettingsUseCase`, `EvaluateSmartHintUseCase`, `ListGalleryPhotosUseCase`, `ExportGradedPhotoUseCase`.
- **`CameraUseCases.kt`**: `ApplyPresetToCameraUseCase` (returns `AppliedCameraRecipe` incl. `baselineEvSteps`), `DevelopCapturedJpegUseCase`, `CaptureGradedPhotoUseCase`.
- **`VideoRecordingUseCases.kt`**: `StartVideoRecordingUseCase`, `StopVideoRecordingUseCase` (returns `null` & discards MediaStore entry if `commitPendingVideo()` returns `false`).
- **`CollageUseCases.kt`**: `ExportCollageUseCase` (validates filled slots, resolves optional unified preset grade/LUT via `SliderMapper`, exports `2400px` JPEG into `DCIM/Gekka`).
- **`BatchUseCases.kt`**: `BatchExportPhotosUseCase` (loads `.cube` LUT once, exports up to 20 photos serially with `isCancelled` & live `BatchExportProgress` callbacks into `DCIM/Gekka`).
