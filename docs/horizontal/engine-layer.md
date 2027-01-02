---
id: horizontal/engine-layer
axis: horizontal
modules: [engine]
applies_to:
  - "engine/src/main/java/**"
  - "engine/src/test/java/**"
depends_on:
  - horizontal/architecture
  - horizontal/domain-layer
max_lines: 180
---
# Horizontal Layer — `:engine` (Camera2, OpenGL ES 3.2 & MediaRecorder)

> **Scope**: Native Camera2 HAL & Extensions engine, single-source GLSL ES 3.00 shader/FBO pipeline, dual-surface live-LUT MP4 recording, thermal monitoring, and bespoke shutter audio synthesis. Symbol map: [maps/engine.md](../maps/engine.md).

## 1. Shared OpenGL ES 3.2 / GLSL ES 3.00 Contract (`engine/shader/`)

`ShaderSources.kt` builds both `samplerExternalOES` (live viewfinder & video) and `sampler2D` (still JPEG capture & Gallery Editor) from **one** `GRADE_COMMON_GLSL` source (`ADR-004`).

### Complete Uniform Contract (28 Uniforms)
| Group | Uniforms | Notes / Invariants |
| :--- | :--- | :--- |
| **Mix & Exposure** | `uIntensity`, `uExposure`, `uContrast`, `uHighlights`, `uShadows` | `mix(originalRgb, gradedRgb, uIntensity)` — Editor keeps internal `uIntensity = 1.0` on `ORIGINAL` so `Atur`/`Efek` adjustments render |
| **Color, Tone & Pro Optics** | `uWarmth`, `uTint`, `uSaturation`, `uVibrance`, `uFadeBlack`, `uHighlightRollOff`, `uSkinProtection`, `uChromaticAberration` | AgX-inspired pre-LUT soft highlight shoulder (`uHighlightRollOff`), ITU-R BT.601 YCbCr post-LUT skin-tone hue preservation (`uSkinProtection`, `0` on B&W/`Original`), UV-relative outer-corner lateral CA (`uChromaticAberration`, vintage tabs only, skipped on `SEVERE` thermal preview), post-LUT `uSaturation` |
| **Optical Halation & Grain** | `uClarity`, `uHalation`, `uHalationTint`, `uHasHalationTex`, `uHalationTex` (unit `2`), `uBlurDirection`, `uGrain`, `uGrainChroma`, `uVignette`, `uViewportAspect`, `uTimeSec`, `uTexelSize` | Multi-pass `1/8-res` separable Gaussian bloom FBO (`HalationBloomPass`) tinted per `GlowStyle`; 2-octave silver-halide grain (`uGrainChroma = 0` on B&W, `0.28` on color); physical `cos⁴` aspect-balanced optical vignette (`uViewportAspect`) |
| **3D LUT** | `uHasLut`, `uLutSize`, `uLutDomainMin`, `uLutDomainMax`, `uLutTex` (`sampler3D`, unit `1`) | Half-texel coordinate `(N-1)/N + 0.5/N`; binds dummy `1x1x1` 3D LUT & `1x1` 2D halation texture when inactive for Adreno ES 3.0 compliance |
| **Flip Transition** | `uBlurAmount` | Conditional 25-tap Vogel-spiral frosted blur strictly during camera flip animation (`0.0` at idle/capture/video) |

### GPU Surface & Offscreen Components
- **`HalationBloomPass`**: Reusable `1/8-res` (clamped `48..256px`) 3-pass FBO bloom pipeline (highlight threshold extract -> 9-tap separable H blur -> V blur) restoring caller's active FBO (`0` for live/video, `fboId` for offscreen capture/Editor).
- **`PresetGlRenderer` / `GekkaMedia3GlEffect` / `PreviewSnapshotCapturer` / `GekkaShaderProgram` / `LutTextureLoader`**: Live OES rendering to viewfinder & secondary `EglRecordingSurface` (with dedicated recording `HalationBloomPass` to avoid FBO thrashing), Media3 `GlEffect`/`BaseGlShaderProgram` (`GekkaMedia3GlEffect`) preserving `GL_FRAMEBUFFER_BINDING` as `restoreFboId` and `timeSec = presentationTimeUs / 1_000_000f`, `GL_TEXTURE_3D` upload, and 1-shot `144×144` raw ungraded OES FBO snapshots (`drawNeutralFrame`).
- **`OffscreenBitmapProcessor` / `OrganicRawGpuProcessor` / `HeadlessEglDisplay`**: Headless EGL14 ES3 `1x1` pbuffer + `GL_FRAMEBUFFER` (FBO) processors sharing a single process-wide `HeadlessEglDisplay` (`EGL_DEFAULT_DISPLAY` initialized once without destructive per-call `eglTerminate`): `OffscreenBitmapProcessor` grades sRGB bitmaps via `HalationBloomPass` + `GekkaShaderProgram`, while `OrganicRawGpuProcessor` validates EGL/GL/FBO/max-texture bounds and streams 12.5MP `RAW_SENSOR` bursts directly into `FloatBuffer` (`OrganicRawShaders.kt`: ghost-rejected Bayer merge, Malvar-He-Cutler 5×5 demosaic, LSC, Camera2 XYZ->sRGB, filmic roll-off, YCbCr chroma-only denoise, 0% artificial sharpening) under an explicit OOM guard.
- **`ViewfinderFreezeBuffer`**: GPU-to-GPU FBO snapshot + `glBlitFramebuffer` hold eliminating black viewfinder flashes across translucent `GalleryActivity` return and Camera2 cold-open warmup.
- **`GekkaViewfinderSurface` / `ViewfinderSurfaceLifecycleHelper`**: Fixed full-screen `GLSurfaceView` running frame-synced `RENDERMODE_WHEN_DIRTY` (1:1 camera frame pacing; bursts 120Hz only during 3D flip). Enforces `-Werror`, `warningsAsErrors`, `detekt-engine.yml` (`TooGenericExceptionCaught`), and `consumer-rules.pro`; dispatches `onFlipSettled` on Main thread and uses atomic warmup frame counting. Always renders unthrottled base grade to `EglRecordingSurface` via `ViewfinderRecordingController`.

## 2. Camera2 HAL & Extensions Engine (`engine/camera/`)

| Component | Critical Contracts & Hardened Invariants |
| :--- | :--- |
| **`CameraCapabilityProber`** | Dynamic runtime `CameraManager` + `CameraExtensionCharacteristics` discovery (zero hardcoded Samsung IDs). Probes lenses (`0.6x–10x/Selfie`), zoom bounds, OIS, Video/Preview Stabilization, ISO/shutter/focus bounds, `evStepSize`, and per-lens Extensions. |
| **`CameraSizeSelector`** | Picks optimal preview stream and `~12MP` flagship still JPEG stream (`MAX_STILL_EDGE = 4096`, fallback `4000×3000`). |
| **`FpsRangeSelector`** | Photo preview: locked `60..60` (fallback `15..60`/`30..30`), cleared on still capture; Video mode: fixed `[60,60]` / `[30,30]`. |
| **`CaptureRequestConfigurator`** | Applies `EDGE_MODE_OFF`, `CONTROL_ZOOM_RATIO`, damped `CONTINUOUS_VIDEO` AF, temporary `CONTROL_AF_MODE_AUTO` tap-AF, hardware-gated `STATISTICS_FACE_DETECT_MODE`, invisible `faceMeteringRegion` AE/AF fallback, Video `PREVIEW_STABILIZATION` (API 33+, disabling discrete OIS per HAL contract), Video `FLASH_MODE_TORCH`, `JPEG_ORIENTATION`, OIS, flash, EV, and Pro overrides. |
| **`AePrecaptureTracker`** | Deterministic flash AE precapture state machine ignoring HAL3 `onCaptureProgressed` partial results where `CONTROL_AE_STATE == null` and counting fallback frames once per distinct `TotalCaptureResult`. |
| **`CameraEngine`** | Implements `CameraGateway` via `CameraThreadController`, `CameraSettingsStore`, `CameraSessionController`, `CameraPreviewCallback`, `CameraAfMeteringController`, and `CameraCaptureCoordinator`. Enforces: (1) guaranteed release-drain synchronization across `HandlerThread` epochs; (2) loop-safe Extension fallback; (3) automatic Extension bypass on Flash, Pro overrides, or `RAW_SENSOR`; (4) `finally`-guarded `ImageReader` listener/image cleanup on RAW timeout; (5) clean `stopRepeating` + `abortCaptures` + `close` teardown. |
| **`SceneMetricsExtractor`** | Extracts throttled `<= 2 Hz` `SceneMetrics` (ISO, AE state, focus distance diopters, face count/area) from `TotalCaptureResult`. |
| **`ThermalMonitor`** | Android 12+ `PowerManager.OnThermalStatusChangedListener` exposing `StateFlow<ThermalLevel>`. |

## 3. Live-LUT Video Recorder & Bespoke Shutter Audio

- **`VideoEncoderSelector` & `EglRecordingSurface`**: Probes hardware AVC profiles via `MediaCodecList` (4K/1080p/720p) + computes MP4 `orientationHint`; creates secondary EGL14 surface matching `EGL_CONFIG_ID` (ES3 -> ES2 fallback).
- **`LiveLutVideoRecorder`**: Thread-safe (`recorderLock` + isolated `hookLock`, `@Volatile mediaRecorder`), Android 12+ `MediaRecorder` (`Os.fstatvfs` 16 MB storage check + `setMaxFileSize`, `RECORD_AUDIO` pre-check, `"rwt"` pfd opened after encoder/recorder setup, `MediaRecorder.stop()` logging, GL pause-fence timeout abort, sanitized errors). Self-tears down asynchronously (`abortActiveRecorderAsync`) while retaining `abortedUriPendingDiscard` so `stopRecording()` reports the failed URI for MediaStore discard.
- **`GekkaShutterPcmSynthesizer` & `GekkaShutterSound`**: Deterministic `140 ms` 48 kHz 16-bit mono crisp optical-shutter PCM/WAV (`24 ms` DAC-wake silent pre-roll + clean damped high-clarity click transient + silent tail, `-5.2 dBFS`, zero harsh buzz/pop) preloaded into `SoundPool` on `USAGE_ASSISTANCE_SONIFICATION` via a non-blocking single-thread audio executor; falls back cleanly to synchronized `AudioTrack(MODE_STATIC)` (`>= minBufferSize`, `USAGE_NOTIFICATION` / `USAGE_MEDIA`, catching `UnsupportedOperationException`), respects Silent/Vibrate, and complies with API 33+ mandatory shutter regions alongside `MediaActionSound` video chimes.
