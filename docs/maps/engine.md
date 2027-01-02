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
| `shader/ShaderSources.kt` | `ShaderSources` | Single-source GLSL ES 3.00 OES/2D grading (AgX highlight roll-off, skin-tone protection, corner CA, `cos⁴` vignette, multi-pass Halation, 2-octave grain & 3D LUT) |
| `shader/HalationBloomPass.kt` | `HalationBloomPass` | Shared `1/8-res` 3-pass separable Gaussian Halation/Pro-Mist FBO pipeline for live OES & offscreen 2D |
| `shader/LutTextureLoader.kt` | `LutTextureLoader` | Uploads `CubeLutData` to OpenGL ES 3.2 `GL_TEXTURE_3D` (`GL_LINEAR`, `GL_CLAMP_TO_EDGE`) |
| `shader/GekkaShaderProgram.kt` | `GekkaShaderProgram` | Compiled GLSL program, 28 uniform bindings, dummy `1x1x1` 3D LUT & `1x1` 2D halation fallbacks |
| `shader/PresetGlRenderer.kt` | `PresetGlRenderer` | Live OpenGL ES 3.2 OES viewfinder, secondary `EglRecordingSurface` & ungraded neutral snapshot renderer with multi-pass Halation |
| `shader/PreviewSnapshotCapturer.kt` | `PreviewSnapshotCapturer` | Lightweight `144×144` offscreen FBO capturing 1-shot raw ungraded OES frames for `LookDrawer` preset thumbnails |
| `shader/OffscreenBitmapProcessor.kt` | `OffscreenBitmapProcessor` | Hardened headless EGL14 ES3 pbuffer + FBO sRGB bitmap grader with identical multi-pass Halation |
| `shader/OrganicRawShaders.kt` | `OrganicRawShaders` | GLSL ES 3.00 Bayer merge, Malvar-He-Cutler 5×5 demosaic, Camera2 color/filmic & YCbCr chroma-only denoise shaders |
| `shader/OrganicRawGpuProcessor.kt` | `OrganicRawGpuProcessor` | Headless EGL14 ES3 `RAW_SENSOR` -> organic sRGB JPEG processor (multi-frame ghost-reject merge, 0% sharpen) |
| `shader/ViewfinderFreezeBuffer.kt` | `ViewfinderFreezeBuffer` | GPU-to-GPU FBO snapshot & `glBlitFramebuffer` hold eliminating black viewfinder flashes on pause/resume |
| `shader/GekkaViewfinderSurface.kt` | `GekkaViewfinderSurface` | Full-screen `GLSurfaceView` lifecycle & public API facade (`RENDERMODE_WHEN_DIRTY`, dynamic sub-viewport, recording attach/detach) |
| `shader/ViewfinderGlRenderer.kt` | `ViewfinderGlRenderer` | GL-thread `Renderer` (`HostCallbacks`), OES draw, snapshot capture & `EglRecordingSurface` feed |
| `shader/ViewfinderFlipAnimator.kt` | `ViewfinderFlipAnimator` | Pure-Kotlin 2-phase 3D camera-flip fold & frosted-blur reveal timing/math |
| `shader/RecordableEglConfigChooser.kt` | `RecordableEglConfigChooser` | `EGL_RECORDABLE_ANDROID` RGBA8 `EGLConfig` selector (ES3 -> ES2 fallback) |
| `shader/ViewfinderSurfaceBridge.kt` | `ViewfinderSurfaceBridge` | `@Singleton` coordinator binding `GekkaViewfinderSurface` callbacks to `CameraEngine` & `LiveLutVideoRecorder` |
| `video/EglRecordingSurface.kt` | `EglRecordingSurface` | Secondary EGL14 window surface matching `EGL_CONFIG_ID` (ES3->ES2 fallback) for `MediaRecorder` |
| `video/VideoEncoderSelector.kt` | `VideoEncoderSelector`, `SelectedVideoProfile` | Hardware AVC (`MediaCodecList`) quality prober (`supportedQualityOptions`), 4K/1080p/720p fallback & MP4 `orientationHint` |
| `video/LiveLutVideoRecorder.kt` | `LiveLutVideoRecorder` | Thread-safe Android 12+ `MediaRecorder` (`pause`/`resume` + GL frame gate, error/audio-focus self-teardown, mic fallback) |
| `camera/DeviceCameraProfile.kt` | `CameraCapabilityProber` | Runtime adaptive lens (`0.6x–10x/Selfie`), zoom, OIS, Video/Preview Stabilization, ISO/EV/shutter/focus & Extension discovery |
| `camera/CameraSizeSelector.kt` | `CameraSizeSelector` | Optimal preview & ~12MP flagship still JPEG stream (`MAX_STILL_EDGE = 4096`) picker |
| `camera/FpsRangeSelector.kt` | `FpsRangeSelector` | Selects `CONTROL_AE_TARGET_FPS_RANGE` (photo preview 60fps / still auto / video fixed 30 or 60fps) |
| `camera/CaptureRequestConfigurator.kt` | `CaptureRequestConfigurator`, `RequestConfigSnapshot` | Camera2 request builder (`EDGE_MODE_OFF`, tap-AF, face AE/AF regions, Video EIS/Torch, zoom, OIS, flash, EV, Pro overrides) |
| `camera/SceneMetricsExtractor.kt` | `SceneMetricsExtractor` | Throttled `<= 2 Hz` `TotalCaptureResult` -> `:domain` `SceneMetrics` extractor |
| `camera/ThermalMonitor.kt` | `ThermalMonitor` | Android 12+ `PowerManager.OnThermalStatusChangedListener` -> `StateFlow<ThermalLevel>` |
| `camera/GekkaShutterPcmSynthesizer.kt` | `GekkaShutterPcmSynthesizer` | Deterministic 48kHz 16-bit mono `140ms` crisp optical click PCM/WAV (`24ms` DAC-wake pre-roll, `-5.2 dBFS`) |
| `camera/GekkaShutterSound.kt` | `GekkaShutterSound` | Async `SoundPool` (`USAGE_ASSISTANCE_SONIFICATION`) + `MODE_STREAM` fallback shutter, ringer/API 33+ region compliant |
| `camera/AePrecaptureTracker.kt` | `AePrecaptureTracker` | Flash AE precapture state machine ignoring HAL3 `null`-AE partial results & unique frame counting |
| `camera/CameraEngine.kt` | `CameraEngine` | Hardened Camera2 `CameraGateway` lifecycle, session/extension fallback & repeating request coordinator |
| `camera/CameraThreadController.kt` | `CameraThreadController` | Dedicated single-threaded Camera2 `HandlerThread`, `Handler`, `Executor` & session token ownership |
| `camera/CameraCharacteristicsSnapshot.kt` | `CameraCharacteristicsSnapshot`, `CameraCharacteristicsParser` | Immutable per-camera `CameraCharacteristics` capability snapshot & parser |
| `camera/CameraAfMeteringController.kt` | `CameraAfMeteringController` | Tap-to-focus, AE/AF lock/unlock, EV-drag AE suspension & face metering controller |
| `camera/CameraCaptureCoordinator.kt` | `CameraCaptureCoordinator` | Serialized `captureMutex` still JPEG & `RAW_SENSOR` burst capture + AE precapture convergence |
| `camera/RawSensorMetadataExtractor.kt` | `RawSensorMetadataExtractor` | Resolves active physical camera CFA/BlackLevel/WB/XYZ->sRGB matrix & `STATISTICS_LENS_SHADING_CORRECTION_MAP` |
| `camera/OrganicRawCaptureHelper.kt` | `OrganicRawCaptureHelper` | Native `RAW_SENSOR` plane copy, optional `DngCreator` encoding & `OrganicRawGpuProcessor` orchestration |

## Unit Tests (`engine/src/test/java/com/aex/gekka/engine/`)
| Test File | Coverage |
| :--- | :--- |
| `camera/AePrecaptureTrackerTest.kt` | HAL3 partial `null`-AE ignoring, unique total frame counting & legacy HAL fallback |
| `camera/CameraCharacteristicsParserTest.kt` | Null `CameraCharacteristics` safe hardware fallback defaults |
| `camera/CameraSizeSelectorTest.kt` | 4:3 preview 1080p/720p floor & <=4096 still capture dimension selection |
| `camera/FpsRangeSelectorTest.kt` | Photo preview/still FPS, fixed `[60,60]`/`[30,30]`, variable & 30fps-capped fallbacks |
| `camera/GekkaShutterPcmSynthesizerTest.kt` | Deterministic `140ms` optical click bounds, silent pre-roll/tail & RIFF WAV encoding |
| `camera/GekkaShutterSoundPolicyTest.kt` | User toggle OFF/ON, Silent/Vibrate/Normal, mandatory region & multi-stream audio fallback |
| `camera/RawSensorMetadataExtractorTest.kt` | WB gain normalization & Camera2 XYZ D50 -> Linear sRGB matrix inversion |
| `shader/ShaderSourcesTest.kt` | Single-source OES & 2D GLSL ES 3.00 parity & all 20 uniforms |
| `shader/OrganicRawShadersTest.kt` | GLSL ES 3.00 declaration & uniform contract parity for `RAW Organik` shaders |
| `shader/ViewfinderFlipAnimatorTest.kt` | Deterministic flip fold, blur-in/out, settle callback & watchdog timeout tests |
