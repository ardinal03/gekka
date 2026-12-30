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

### Complete Uniform Contract (25 Uniforms)
| Group | Uniforms | Notes / Invariants |
| :--- | :--- | :--- |
| **Mix & Exposure** | `uIntensity`, `uExposure`, `uContrast`, `uHighlights`, `uShadows` | `mix(originalRgb, gradedRgb, uIntensity)` — Editor keeps internal `uIntensity = 1.0` on `ORIGINAL` so `Atur`/`Efek` adjustments render |
| **Color & Tone** | `uWarmth`, `uTint`, `uSaturation`, `uVibrance`, `uFadeBlack` | Perceptual WB shift + matte black lift; `uSaturation` runs **post-LUT** so RGB-channel-filtered B&W 3D LUTs receive full color input before enforcing pure monochrome |
| **Optical Halation & Grain** | `uClarity`, `uHalation`, `uHalationTint`, `uHasHalationTex`, `uHalationTex` (unit `2`), `uBlurDirection`, `uGrain`, `uGrainChroma`, `uVignette`, `uViewportAspect`, `uTimeSec`, `uTexelSize` | True multi-pass `1/8-res` separable Gaussian bloom FBO (`HalationBloomPass`) tinted per `GlowStyle` with thermal single-pass fallback; 2-octave clumped organic silver-halide grain (`uGrainChroma = 0` on B&W, `0.28` on color); 4-tap neighbor fetch auto-skipped when not needed |
| **3D LUT** | `uHasLut`, `uLutSize`, `uLutDomainMin`, `uLutDomainMax`, `uLutTex` (`sampler3D`, unit `1`) | Half-texel coordinate `(N-1)/N + 0.5/N`; binds dummy `1x1x1` 3D LUT & `1x1` 2D halation texture when inactive for Adreno ES 3.0 compliance |
| **Flip Transition** | `uBlurAmount` | Conditional 25-tap Vogel-spiral frosted blur strictly during camera flip animation (`0.0` at idle/capture/video) |

### GPU Surface & Offscreen Components
- **`HalationBloomPass`**: Reusable `1/8-res` (clamped `48..256px`) 3-pass FBO bloom pipeline (highlight threshold extract -> 9-tap separable H blur -> V blur) restoring caller's active FBO (`0` for live/video, `fboId` for offscreen capture/Editor).
- **`PresetGlRenderer` / `PreviewSnapshotCapturer` / `GekkaShaderProgram` / `LutTextureLoader`**: Live OES rendering to viewfinder & secondary `EglRecordingSurface` with monotonic `st.timestamp` PTS, multi-pass `HalationBloomPass`, `GL_TEXTURE_3D` upload, and 1-shot `144×144` raw ungraded OES FBO snapshots (`drawNeutralFrame`) for live `LookDrawer` preset card thumbnails.
- **`OffscreenBitmapProcessor`**: Headless EGL14 ES3 `1x1` pbuffer + `GL_FRAMEBUFFER` (FBO) bitmap grader running identical `HalationBloomPass` + `GekkaShaderProgram` (`ColorSpace.Named.SRGB`).
- **`ViewfinderFreezeBuffer`**: GPU-to-GPU FBO snapshot + `glBlitFramebuffer` hold eliminating black viewfinder flashes across translucent `GalleryActivity` return and Camera2 cold-open warmup.
- **`GekkaViewfinderSurface`**: Fixed full-screen `GLSurfaceView` running frame-synced `RENDERMODE_WHEN_DIRTY` (1:1 camera frame pacing; bursts 120Hz only during 3D flip). Handles `pendingLutUpload` flush on start/resume/`onDrawFrame`, `pendingRecordingDetach` flush across `preserveEGLContextOnPause`, attach-timeout cancellation, and bounded latch wait in `onDetachedFromWindow()` to prevent `SurfaceTexture` leaks. Always renders unthrottled base grade to `EglRecordingSurface`.

## 2. Camera2 HAL & Extensions Engine (`engine/camera/`)

| Component | Critical Contracts & Hardened Invariants |
| :--- | :--- |
| **`CameraCapabilityProber`** | Dynamic runtime `CameraManager` + `CameraExtensionCharacteristics` discovery (zero hardcoded Samsung IDs). Probes lenses (`0.6x–10x/Selfie`), zoom bounds, OIS, ISO/shutter/focus bounds, `CONTROL_AE_COMPENSATION_STEP` (`evStepSize`), and per-lens Extensions. |
| **`CameraSizeSelector`** | Picks optimal preview stream and `~12MP` flagship still JPEG stream (`MAX_STILL_EDGE = 4096`, fallback `4000×3000`). |
| **`FpsRangeSelector`** | Photo preview: locked `60..60` (fallback `15..60`/`30..30`), cleared on still capture; Video mode: fixed `[60,60]` / `[30,30]`. |
| **`CaptureRequestConfigurator`** | Applies `EDGE_MODE_OFF` (anti-oversharpening, keeping ISP default NR), `CONTROL_ZOOM_RATIO`, damped `CONTINUOUS_VIDEO` AF (no 60fps hunting), temporary `CONTROL_AF_MODE_AUTO` active-scan during tap-to-focus (`tapAfLockActive`), `JPEG_ORIENTATION`, OIS, flash, daylight EV baseline, and hidden Pro overrides (`COLOR_CORRECTION_GAINS`, ISO, SS, MF). |
| **`AePrecaptureTracker`** | Deterministic flash AE precapture state machine ignoring HAL3 `onCaptureProgressed` partial results where `CONTROL_AE_STATE == null` and counting fallback frames once per distinct `TotalCaptureResult`. |
| **`CameraEngine`** | Implements `CameraGateway` under `threadLock` + `captureMutex`. Enforces: (1) **Session ownership tokens** (`acquireSessionToken`/`releaseSession(token)`) + `threadEpoch` blocking stale ViewModel teardown; (2) **Loop-safe Extension fallback** (`failedExtension` + standard stream rebuild); (3) **Automatic Extension bypass** to `AUTO` when `Flash = ON/AUTO` OR any manual `ProOverrides` is active (`hasManualProOverrides()`); (4) **In-flight `openCamera()` stream rebuild** on mismatch + no double-open when toggling lenses while `Opening`; (5) **4s tap-AF reset** back to continuous AF; (6) Clean `stopRepeating()` & null `ImageReader` listener before teardown. |
| **`SceneMetricsExtractor`** | Extracts throttled `<= 2 Hz` `SceneMetrics` (ISO, AE state, focus distance diopters, face count/area) from `TotalCaptureResult`. |
| **`ThermalMonitor`** | Android 12+ `PowerManager.OnThermalStatusChangedListener` exposing `StateFlow<ThermalLevel>`. |

## 3. Live-LUT Video Recorder & Bespoke Shutter Audio

- **`VideoEncoderSelector` & `EglRecordingSurface`**: Probes hardware AVC profiles via `MediaCodecList` (4K/1080p/720p) + computes MP4 `orientationHint`; creates secondary EGL14 surface matching `EGL_CONFIG_ID` (ES3 -> ES2 fallback).
- **`LiveLutVideoRecorder`**: Thread-safe (`recorderLock` + isolated `hookLock`, `@Volatile mediaRecorder`), Android 12+ `MediaRecorder` (`"rwt"` retry, silent mic fallback, explicit `activeInputSurface.release()`). Self-tears down asynchronously (`abortActiveRecorderAsync`) on encoder error or audio-focus loss while retaining `abortedUriPendingDiscard` so `stopRecording()` reports the failed URI for MediaStore discard.
- **`GekkaShutterPcmSynthesizer` & `GekkaShutterSound`**: Deterministic ~48ms 48kHz 16-bit mono soft Leica/leaf-shutter PCM (`0.85` FS, `220–400Hz` + `1280/2150Hz`, raised-cosine fades) played via static `AudioTrack` on `USAGE_MEDIA` (no audio focus theft; avoids muted One UI `STREAM_SYSTEM`), ringer-aware (Silent/Vibrate respected), plus API 33+ mandatory shutter region compliance and `MediaActionSound` video chimes.
