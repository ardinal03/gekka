---
id: vertical/video-recording
axis: vertical
modules: [domain, data, engine, app]
applies_to:
  - "domain/src/main/kotlin/com/aex/gekka/domain/model/VideoRecordingModels.kt"
  - "domain/src/main/kotlin/com/aex/gekka/domain/repository/VideoRecorderGateway.kt"
  - "domain/src/main/kotlin/com/aex/gekka/domain/usecase/VideoRecordingUseCases.kt"
  - "engine/src/main/java/com/aex/gekka/engine/video/**"
  - "app/src/main/java/com/aex/gekka/ui/camera/components/RecordingTimerPill.kt"
depends_on:
  - horizontal/domain-layer
  - horizontal/data-layer
  - horizontal/engine-layer
max_lines: 180
---
# Vertical Slice — Live-LUT Video Recording

> **User Promise**: Record 4K or 1080p (30/60fps) video with real-time GPU color grading, `.cube` 3D LUTs, and Optical FX baked directly into the MP4 stream — with zero post-render wait and zero frame skips.
> **Contracts**: Recorder & EGL details in [engine-layer.md](../horizontal/engine-layer.md), MediaStore commit/discard in [data-layer.md](../horizontal/data-layer.md).

## 1. End-to-End Video Recording Flow
```text
BottomModeRow ("VIDEO") -> CameraViewModel
  -> Forces ExtensionMode.AUTO + fixed [60,60] or [30,30] Camera2 FPS (FpsRangeSelector)
  -> Shutter Tap (or Volume Key):
       0. Optional Countdown Timer (`0s / 3s / 10s` in symmetrical 4-slot Video TopBar) with tactile `dialTick()` & cancel via re-tap/Volume/Back/Pause
       1. Guard isTransitioningVideo = true; optional video chime if cameraSoundEnabled
       2. StartVideoRecordingUseCase -> MediaRepository.createPendingVideoUri() [DCIM/Gekka/GEKKA_*.mp4]
       3. LiveLutVideoRecorder.startRecording() [VideoEncoderSelector -> MediaRecorder -> EglRecordingSurface]
       4. PresetGlRenderer dual-renders every OES frame (unthrottled base grade + `mirrorFrontCamera` U/V parity) to Preview + MediaRecorder surface
       5. Clear isTransitioningVideo = false atomically; display RecordingTimerPill (pulsing red dot + MM:SS)
  -> Active REC & Paused Controls (`v3.7`–`v3.8`):
       - Left `54dp` button: 1-tap Pause/Resume (`MediaRecorder.pause()/resume()` + GL recording gate); timer freezes & switches dot to Warm Amber `JEDA`/`PAUSED`
       - Right `54dp` button: Active REC -> 1-tap Live-LUT Video Snapshot (`captureGradedVideoSnapshot` -> `DCIM/Gekka/GEKKA_*.jpg`); Paused REC -> morphs to **Flip Camera (`Back ↔ Front`)** (+ vertical swipe), clearing rear Torch & gating Resume via `onFlipSettled` (`1.5s` safety timeout) so zero stale frames leak
  -> Stop Tap (or Error / Audio Focus Loss):
       1. StopVideoRecordingUseCase -> LiveLutVideoRecorder.stopRecording()
       2. Detach EglRecordingSurface (pendingRecordingDetach flushed even across preserveEGLContextOnPause)
       3. MediaRepository.commitPendingVideo(uri): Boolean
            - true  -> update latest gallery thumbnail & emit saved feedback
            - false -> MediaRepository.discardPendingMedia(uri) & return null (never leaves corrupt MP4)
```

## 2. Hardware-Honest Quality & Frame Rate Options (`VideoQualityOption`)
Configurable directly 1-tap from `CameraTopBar` (`Kualitas` in Video mode — zero duplicate row in Settings):
- `FHD_30` (`1920×1080 @ 30fps`)
- `FHD_60` (`1920×1080 @ 60fps`)
- `UHD_30` (`3840×2160 @ 30fps`, default)
- `UHD_60` (`3840×2160 @ 60fps`)

`VideoEncoderSelector.supportedQualityOptions()` probes hardware AVC capabilities via `MediaCodecList` so unsupported options (such as `4K 60` on Galaxy A73 5G) are hidden from `CameraTopBar` and auto-clamped cleanly, while Galaxy S25 Ultra exposes all 4 modes. `DeviceOrientationTracker.reset()` runs on resume so flat-desk captures default cleanly to upright `0°`.

## 3. Mid-Recording Live Preset Switching (`ADR-021`)
- **Allowed during active REC**: User can switch presets / adjust live GPU LUT & sliders smoothly mid-recording (`PresetGlRenderer` updates uniforms immediately on the next frame).
- **Hardware-Locked during active REC**: `CameraViewModel` strictly locks Camera2 FPS, Camera2 Extension switches, and Flash Smart Hints while `state.isRecordingVideo == true` — including guarding `syncCameraTargetVideoFps()` and `observeCatalogAndSettings()` so persisting `lastSelectedPresetId` never drops a 60fps recording down to 30fps mid-clip.

## 4. Resilience & Edge-Case Rules
- **Unthrottled Video Output**: Even under `MODERATE`/`SEVERE` thermal status, `GekkaViewfinderSurface` always renders the full unthrottled grade to `EglRecordingSurface` with monotonic `st.timestamp` PTS.
- **Audio, 1-Tap Mic Mute, Honest Permission & Fallback**: Persisted `AppSettings.recordVideoAudio` (default ON) is toggleable 1-tap in Video `QuickControlTray` (`Suara Mic`: `Nyala` [Amber] / `Bisu` / `Izin Mati`, reflecting actual `RECORD_AUDIO` OS status and requesting permission or opening Settings on tap). If denied or busy (call/VOIP), records clean silent video with a `VideoMutedNoMic` banner & `MicOff` badge in `RecordingTimerPill` (and `4K 60` / `1080p 60` honors user's Top Bar FPS directly).
- **Double-Back Guard & Mid-REC Torch**: System Back during active REC requires a 2s double-Back confirmation (`VideoBackConfirm`) so edge preset swipes never kill a clip; back-camera video keeps a quiet `48dp` Torch toggle beside `RecordingTimerPill`.
- **Gallery Frame Grab & Lossless Video Trim (`v3.7`–`v3.8`)**: Inline `GalleryVideoPreviewPage` includes a 1-tap Camera button (`VideoFrameExtractor`) saving the current frame to `DCIM/Gekka/GEKKA_*_frame.jpg`, and tapping Gallery `Edit` (Pencil) opens `VideoTrimSheet` (`VideoTrimmer`: lossless `<0.5s` `MediaExtractor`/`MediaMuxer` keyframe trim + optional `Bisu` audio strip, skipping vendor metadata tracks & preserving `orientationHint`, always saving a non-destructive copy to `DCIM/Gekka`).
- **Error / Info / Audio-Focus Self-Teardown**: On permanent/transient audio-focus loss or `OnInfoListener` (`MAX_FILESIZE_REACHED`/`MAX_DURATION_REACHED`), `LiveLutVideoRecorder` emits `VideoRecordingState.Interrupted` so `CameraViewModel` gracefully calls `stopRecording()` to **save** footage recorded so far (`VideoInterruptedSaved`). Fatal `MediaRecorder.OnErrorListener` triggers `abortActiveRecorderAsync()` + `VideoRecordingState.Error`.
- **EGL Surface Safety**: `GekkaViewfinderSurface` cancels attach timeouts cleanly and flushes `pendingRecordingDetach` across pause/resume so no `Surface.release` leaks occur.
- **Hardware Video Stabilization & 1-Tap Torch LED (`ADR-025`)**: In Video mode, automatically engages API 33+ `CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION` (S25U fused OIS+EIS, fallback `MODE_ON`, setting discrete OIS `OFF` per HAL contract to avoid warble) controlled by `AppSettings.videoStabilizationEnabled` (default **ON**, toggleable in Settings for tripod use). Tapping the top-bar Flash icon in Video mode toggles the rear continuous **`FLASH_MODE_TORCH`** directly (`Mati ↔ Nyala`, disabled on Front, auto-cleared on mode switch or host pause).
- **Clean Video Overlays & Unified Sound**: `Date Stamp` and `Signature Frame` stay OFF in video mode; `AppSettings.cameraSoundEnabled` (default `false`) unifies photo shutter click & video start/stop chimes.
