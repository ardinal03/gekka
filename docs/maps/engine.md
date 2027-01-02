---
id: maps/engine
axis: map
modules: [engine]
applies_to:
  - "engine/**"
depends_on:
  - horizontal/engine-layer
max_lines: 100
---
# Module Map — `:engine` (Camera2, OpenGL ES 3.2 & MediaRecorder)

> Base path: `engine/src/main/java/com/aex/gekka/engine/` | Sync via `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`

## Source Files
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `di/EngineModule.kt` | `EngineBindingsModule`, `EngineModule` | Hilt `@Singleton` bindings/providers for `CameraGateway`, `VideoRecorderGateway`, `DeviceIdentity`, thermal & shutter sound |
| `shader/ShaderSources.kt` | `ShaderSources` | Single-source GLSL ES 3.00 OES/2D grading (AgX highlight roll-off, skin protection, corner CA, `cos⁴` vignette, Halation, grain, 3D LUT) |
| `shader/HalationBloomPass.kt` | `HalationBloomPass` | Shared `1/8-res` 3-pass separable Gaussian Halation/Pro-Mist FBO pipeline for live OES & offscreen 2D |
| `shader/LutTextureLoader.kt` | `LutTextureLoader` | Uploads `CubeLutData` to OpenGL ES 3.2 `GL_TEXTURE_3D` (`GL_LINEAR`, `GL_CLAMP_TO_EDGE`) |
| `shader/GekkaMedia3GlEffect.kt` | `GekkaMedia3GlEffect` | Media3 `GlEffect`/`BaseGlShaderProgram` wrapping `ShaderSources` & `HalationBloomPass` (`restoreFboId`) |
| `shader/GekkaShaderProgram.kt` | `GekkaShaderProgram` | Compiled GLSL program, 28 uniform bindings, dummy `1x1x1` 3D LUT & `1x1` 2D halation fallbacks |
| `shader/PresetGlRenderer.kt` | `PresetGlRenderer` | Live OpenGL ES 3.2 OES viewfinder, secondary `EglRecordingSurface` & ungraded neutral snapshot renderer |
| `shader/PreviewSnapshotCapturer.kt` | `PreviewSnapshotCapturer` | Lightweight `144×144` offscreen FBO capturing 1-shot raw ungraded OES frames for `LookDrawer` preset thumbnails |
| `shader/HeadlessEglDisplay.kt` | `HeadlessEglDisplay` | Thread-safe process-wide `EGL_DEFAULT_DISPLAY` initializer preventing destructive per-call `eglTerminate` |
| `shader/OffscreenBitmapProcessor.kt` | `OffscreenBitmapProcessor` | Hardened headless EGL14 ES3 pbuffer + FBO sRGB bitmap grader using `HeadlessEglDisplay` |
| `shader/OrganicRawShaders.kt` | `OrganicRawShaders` | GLSL ES 3.00 Bayer merge, Malvar-He-Cutler 5×5 demosaic, Camera2 color/filmic & YCbCr chroma-only denoise shaders |
| `shader/OrganicRawGpuProcessor.kt` | `OrganicRawGpuProcessor` | Validated headless EGL14 ES3 `RAW_SENSOR` -> organic sRGB JPEG processor (direct-buffer streaming, OOM-guarded) |
| `shader/ViewfinderFreezeBuffer.kt` | `ViewfinderFreezeBuffer` | GPU-to-GPU FBO snapshot & `glBlitFramebuffer` hold eliminating black viewfinder flashes on pause/resume |
| `shader/GekkaViewfinderSurface.kt` | `GekkaViewfinderSurface` | Full-screen `GLSurfaceView` facade (`RENDERMODE_WHEN_DIRTY`, framing rect, snapshot & recording hooks) |
| `shader/ViewfinderSurfaceLifecycleHelper.kt` | `ViewfinderSurfaceLifecycleHelper` | Host start/resume/pause/stop state machine, pending LUT/detach flushes & bounded GL-thread handshakes |
| `shader/ViewfinderGlRenderer.kt` | `ViewfinderGlRenderer` | GL-thread `Renderer` (`HostCallbacks`), OES draw & flip reveal; dispatches `onFlipSettled` on Main thread |
| `shader/ViewfinderRecordingController.kt` | `ViewfinderRecordingController` | GL-thread `EglRecordingSurface` attach/detach/pause, monotonic PTS & zero-alloc unmirroring crop |
| `shader/ViewfinderSnapshotDelegate.kt` | `ViewfinderSnapshotDelegate` | GL-thread raw/graded 1-shot snapshot & `ViewfinderFreezeBuffer` capture/blit coordinator |
| `shader/ViewfinderFlipAnimator.kt` | `ViewfinderFlipAnimator` | Pure-Kotlin 2-phase 3D camera-flip fold & frosted-blur reveal timing/math |
| `shader/RecordableEglConfigChooser.kt` | `RecordableEglConfigChooser` | `EGL_RECORDABLE_ANDROID` RGBA8 `EGLConfig` selector (ES3 -> ES2 fallback) |
| `shader/ViewfinderSurfaceBridge.kt` | `ViewfinderSurfaceBridge` | `@Singleton` coordinator binding `GekkaViewfinderSurface` callbacks to `CameraEngine` & `LiveLutVideoRecorder` |
| `video/EglRecordingSurface.kt` | `EglRecordingSurface` | Secondary EGL14 window surface matching `EGL_CONFIG_ID` (ES3->ES2 fallback) for `MediaRecorder` |
| `video/VideoEncoderSelector.kt` | `VideoEncoderSelector`, `SelectedVideoProfile` | Hardware AVC (`MediaCodecList`) quality prober, 4K/1080p/720p fallback & MP4 `orientationHint` |
| `video/LiveLutVideoRecorder.kt` | `LiveLutVideoRecorder` | Thread-safe Android 12+ `MediaRecorder` (`pause`/`resume`, error/audio-focus async abort, mic fallback) |
| `camera/DeviceCameraProfile.kt` | `CameraCapabilityProber` | Runtime adaptive lens (`0.6x–10x/Selfie`), zoom, OIS, stabilization, ISO/EV/shutter/focus & Extension discovery |
| `camera/CameraSizeSelector.kt` | `CameraSizeSelector` | Optimal preview & ~12MP flagship still JPEG stream (`MAX_STILL_EDGE = 4096`) picker |
| `camera/FpsRangeSelector.kt` | `FpsRangeSelector` | Selects `CONTROL_AE_TARGET_FPS_RANGE` (photo preview 60fps / still auto / video fixed 30 or 60fps) |
| `camera/CaptureRequestConfigurator.kt` | `CaptureRequestConfigurator`, `RequestConfigSnapshot` | Camera2 request builder (`EDGE_MODE_OFF`, tap-AF, face AE/AF regions, Video EIS/Torch, zoom, OIS, flash, EV, Pro overrides) |
| `camera/SceneMetricsExtractor.kt` | `SceneMetricsExtractor` | Throttled `<= 2 Hz` `TotalCaptureResult` -> `:domain` `SceneMetrics` extractor |
| `camera/ThermalMonitor.kt` | `ThermalMonitor` | Android 12+ `PowerManager.OnThermalStatusChangedListener` -> `StateFlow<ThermalLevel>` |
| `camera/GekkaShutterPcmSynthesizer.kt` | `GekkaShutterPcmSynthesizer` | Deterministic 48kHz 16-bit mono `140ms` crisp optical click PCM/WAV (`24ms` DAC-wake pre-roll, `-5.2 dBFS`) |
| `camera/GekkaShutterSound.kt` | `GekkaShutterSound` | Async `SoundPool` + `AudioTrack(MODE_STREAM)` fallback shutter with tracked `AudioTrack` teardown on `release()` |
| `camera/AePrecaptureTracker.kt` | `AePrecaptureTracker` | Flash AE precapture state machine ignoring HAL3 `null`-AE partial results & unique frame counting |
| `camera/CameraEngine.kt` | `CameraEngine` | Hardened `CameraGateway` facade coordinating thread, settings, session, AF/metering & capture collaborators |
| `camera/CameraSettingsStore.kt` | `CameraSettingsStore` | Camera2 configuration state, Extension bypass rules & `RequestConfigSnapshot` builder/filter |
| `camera/CameraSessionController.kt` | `CameraSessionController` | Camera2 device/session/stream lifecycle, Extension fallback & repeating request controller |
| `camera/CameraPreviewCallback.kt` | `CameraPreviewCallback` | Standard/Extension preview `CaptureCallback` extracting `SceneMetrics` & dispatching face metering |
| `camera/CameraThreadController.kt` | `CameraThreadController` | Dedicated Camera2 `HandlerThread`/`Handler`/`Executor`, session tokens & release-drain synchronization |
| `camera/CameraCharacteristicsSnapshot.kt` | `CameraCharacteristicsSnapshot`, `CameraCharacteristicsParser` | Immutable per-camera `CameraCharacteristics` capability snapshot & parser |
| `camera/CameraAfMeteringController.kt` | `CameraAfMeteringController` | Tap-to-focus, AE/AF lock/unlock & EV-drag AE suspension controller |
| `camera/FaceMeteringEvaluator.kt` | `FaceMeteringEvaluator` | Throttled `250ms` face-detection polling & smoothed face AE/AF metering region evaluator |
| `camera/CameraCaptureCoordinator.kt` | `CameraCaptureCoordinator` | Serialized `captureMutex` coordinator delegating to still JPEG & RAW burst runners |
| `camera/StillJpegCaptureRunner.kt` | `StillJpegCaptureRunner` | Still JPEG capture + flash AE precapture convergence runner |
| `camera/OrganicRawBurstRunner.kt` | `OrganicRawBurstRunner` | Multi-frame `RAW_SENSOR` burst acquisition with `finally` listener/image cleanup on timeout |
| `camera/RawSensorMetadataExtractor.kt` | `RawSensorMetadataExtractor` | Resolves active physical camera CFA/BlackLevel/WB/XYZ->sRGB matrix & `STATISTICS_LENS_SHADING_CORRECTION_MAP` |
| `camera/OrganicRawCaptureHelper.kt` | `OrganicRawCaptureHelper` | Native `RAW_SENSOR` plane copy, DNG encoding & OOM-guarded `OrganicRawGpuProcessor` orchestration |

## Unit Tests (`engine/src/test/java/com/aex/gekka/engine/`)
| Test File | Coverage |
| :--- | :--- |
| `camera/AePrecaptureTrackerTest.kt` | HAL3 partial `null`-AE ignoring, unique total frame counting & legacy HAL fallback |
| `camera/CameraAfAndRawTest.kt` | Pro override AF reset, surface detach EV-drag reset & `<2px` metering rect guard |
| `camera/CameraCharacteristicsParserTest.kt` | Null `CameraCharacteristics` safe hardware fallback defaults |
| `camera/CameraSessionControllerTest.kt` | Non-blocking `CameraThreadController`, timestamp JPEG matching & pending capture cancel |
| `camera/CameraSettingsStoreTest.kt` | Extension bypass rules, zoom/EV clamping & `resetOnRelease` invariants |
| `camera/CameraSizeSelectorTest.kt` | 4:3 preview 1080p/720p floor & <=4096 still capture dimension selection |
| `camera/CameraThreadControllerTest.kt` | Session ownership token monotonicity & idempotent `releaseAsync` |
| `camera/FaceMeteringEvaluatorTest.kt` | Face metering suppression on tap-AF, AE/AF lock & manual Pro overrides |
| `camera/FpsRangeSelectorTest.kt` | Photo preview/still FPS, fixed `[60,60]`/`[30,30]`, variable & 30fps-capped fallbacks |
| `camera/GekkaShutterPcmSynthesizerTest.kt` | Deterministic `140ms` optical click bounds, silent pre-roll/tail & RIFF WAV encoding |
| `camera/GekkaShutterSoundLifecycleTest.kt` | Idempotent `release()` & post-release shutter/video cue safety |
| `camera/GekkaShutterSoundPolicyTest.kt` | User toggle OFF/ON, Silent/Vibrate/Normal, mandatory region & multi-stream audio fallback |
| `camera/GekkaShutterSoundTest.kt` | Robolectric `AudioManager` shutter click, video cue & concurrent `release()` safety |
| `camera/OrganicRawBurstPairingTest.kt` | `SENSOR_TIMESTAMP` RAW image/result pairing & stale head discard |
| `camera/RawSensorMetadataExtractorTest.kt` | WB gain normalization, XYZ D50 -> Linear sRGB inversion & `NaN`/Infinity rejection |
| `camera/StillJpegCaptureRunnerTest.kt` | AE precapture cancellation race & token-bound `onPendingJpegChanged` cleanup |
| `camera/ThermalMonitorTest.kt` | Turbine `StateFlow<ThermalLevel>` initial state & safe start/stop lifecycle |
| `shader/OrganicRawShaderContractTest.kt` | `RAW_MERGE` `x * x` ghost weight, spatial `uBlackLevel` 2x2 index & `GBRG` row parity |
| `shader/ShaderSourcesTest.kt` | Single-source OES & 2D GLSL ES 3.00 parity & all 20 uniforms |
| `shader/OrganicRawShadersTest.kt` | GLSL ES 3.00 declaration & uniform contract parity for `RAW Organik` shaders |
| `shader/ViewfinderFlipAnimatorTest.kt` | Deterministic flip fold, blur-in/out, settle callback & watchdog timeout tests |
| `shader/ViewfinderSurfaceAndRecorderTest.kt` | GL detach timeout fence, grade update order, buffer-size revert & 720p30/pause fallback |
| `video/LiveLutVideoRecorderStateTest.kt` | Turbine `StateFlow<VideoRecordingState>` idle & idempotent `stopRecording`/`release` |
| `video/VideoEncoderSelectorTest.kt` | Portrait orientation rounding & 4K/1080p/720p30 encoder candidate fallback order |
