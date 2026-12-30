---
id: ops/rfc-v3-8-final-100
axis: ops
modules: [domain, data, engine, app]
applies_to:
  - "docs/ops/RFC_V3_8_FINAL_100.md"
depends_on:
  - ops/progress
  - vertical/camera-capture
  - vertical/video-recording
  - vertical/gallery-photo-editor
max_lines: 180
---
# Temporary RFC — `v3.8` Final 100% Photo & Video Execution Blueprint

> **TEMPORARY EXECUTION SPEC**: Delete this file in the closing commit of `v3.8` once all items below are implemented, verified, and absorbed into `docs/vertical/*`, `docs/horizontal/*`, `docs/maps/*`, and `docs/ops/{PROGRESS,DECISIONS}.md` (`AGENTS.md` Rule 2.4).
> **Goal**: Close every remaining audit bug + ship the final 7 locked-in micro-features so **Mode Foto (100%)** and **Mode Video (100%)** are feature-complete in **one clean execution pass** with **zero new idle camera buttons**.

## 1. Locked User Product Decisions (Pre-Approved via `/grill-me`)
- **Zero-Bloat UI Rule**: Zero new buttons on idle Camera screen; use gestures (`long-press`), symmetrical existing TopBar slot (`Timer` in Video), or existing Gallery `Edit` (Pencil) button.
- **No MP4 Re-Preset Re-Encoding**: Video color presets remain live during capture (already switchable mid-REC); Gallery Video focuses strictly on **Frame Grab + Lossless Trim + Mute**.
- **AE/AF Lock Unlock Policy**: Stays locked after normal photo capture (Flash OFF) so users can shoot multiple frames with identical exposure/focus; tap anywhere else on viewfinder restores auto AF/AE; auto-unlocks on lens switch, flip, mode change, Pro manual override, or host pause. Sun EV rail stays smoothly usable while locked (`250ms` post-drag re-lock settle).
- **Video Dock Morph**: Idle (`Gallery · REC · Flip`) -> Active REC (`Pause · Stop · Snapshot`) -> Paused (`Resume · Stop · Flip` + vertical swipe).
- **Video Trim Policy**: Lossless `<0.5s` `MediaExtractor` + `MediaMuxer` (keyframe-aligned, 0% quality loss), saves a **new copy** in `DCIM/Gekka` (original stays safe) + optional `Suara`/`Bisu` toggle.

## 2. Phase 1 — Audit Bug Fixes (Commit 1: `fix(audit): resolve 15 camera, video, editor & lifecycle edge cases`)

### 2A. Camera & Video Engine Fixes (`:domain`, `:engine`, `:app`)
| # | File & Location | Root Cause & Exact Fix |
| :-: | :--- | :--- |
| 1 | `GekkaAppContainer.kt:77,253`, `CameraViewModel.kt:1430`, `GekkaShutterSound.kt` | **Crash after relaunch**: App-scoped `shutterSound` singleton gets `audioExecutor.shutdown()` in `CameraViewModel.onCleared()`, causing `RejectedExecutionException` on next launch. Fix: remove singleton `release()` from `CameraViewModel.onCleared()` (or guard executor / recreate per-VM cleanly). |
| 2 | `LiveLutVideoRecorder.kt:129-145` | **Missing `OnInfoListener`**: Wire `recorder.setOnInfoListener` for `MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED` & `MAX_DURATION_REACHED` -> emit clean stop/error teardown so UI timer never ticks past halted recording. |
| 3 | `PhotoSceneBoostPolicy.kt:23-39`, `CameraViewModel.kt` | **Fake `Mode Foto` on Selfie**: Pass `activeLens` into `availableBoosts()`; return `[STANDARD]` when `activeLens == LensType.FRONT` (matching HAL `AUTO` force). |
| 4 | `CameraViewModel.kt:1047-1055` | **Party Flash hint desync**: Route `SmartHintAction.EnableFlash` through `setFlashMode(FlashMode.ON)` so `syncSceneBoostAvailability()` runs properly. |
| 5 | `CameraEngine.kt:401-415,1134-1161` | **Tap-AF stall in Extensions**: When `extensionSession != null`, do not flip `isTapAfActive = true` into `AF_MODE_AUTO` unless the extension supports `CONTROL_AF_TRIGGER` and triggers capture on `extensionSession`. |
| 6 | `CameraViewModel.kt:1337-1348` | **Landscape Front Snapshot wrong flip axis**: Apply `postRotate(rot)` BEFORE `postScale(-1f, 1f, ...)` (around rotated center) so `90°`/`270°` un-mirrors horizontally instead of vertically. |
| 7 | `MainActivity.kt:116-132`, `CameraScreen.kt` | **Unified Volume Shutter**: Emit a single `volumeShutterEvent` from `MainActivity` observed by `CameraScreen` so Volume keys & on-screen Shutter share 1 exact path (Timer, `RECORD_AUDIO` prompt, Haptics, Countdown cancel, Start/Stop). |
| 8 | `CaptureRequestConfigurator.kt:181-189`, `CameraEngine.kt` | **Mode Pro single-axis ISO/SS**: Seed the unedited axis (`ISO` or `SS`) from live metered `SceneMetrics` exposure (clamped to hardware range) instead of hardcoding `ISO 200` / `1/60s`. |

### 2B. Gallery, Photo Editor & Activity Lifecycle Fixes (`:data`, `:app`)
| # | File & Location | Root Cause & Exact Fix |
| :-: | :--- | :--- |
| 9 | `EditorPhotoCanvas.kt:238-255` | **Split-wipe leak on cropped photos**: Guard horizontal split-wipe drag with `if (!latestAllowSplitCompare) return@pointerInput` (matching the 140ms hold guard at `:188`). |
| 10 | `GalleryEditorViewModel.kt:717-776` | **False "Buang Perubahan?"**: Replace hardcoded `hasAppliedEdit = true` in `cycleGrainLevel`, `toggleGlow`, `toggleDateStamp`, `updateTweak`, `resetTweak`, `setSignatureFrame` with `hasNonDefaultEdits(...)`. |
| 11 | `GalleryEditorViewModel.kt:1013-1025` | **Blank Custom Preset tile**: Call `generateEditorPresetThumbnailsForActiveTab()` right after `confirmSaveCustomPreset()` switches to `PresetTab.CUSTOM`. |
| 12 | `AndroidManifest.xml:38`, `MainActivity.kt`, `EditorActivity.kt:38-80`, `ShareEntryActivity.kt:46-51` | **Activity & Intent hygiene**: Add `android:launchMode="singleTop"` to `MainActivity` (guard `onNewIntent(ACTION_SHORTCUT_VIDEO)` when `isRecordingVideo`); implement `onNewIntent()` in `EditorActivity` to reload newly shared URI; guard `ACTION_SHORTCUT_PICK_EDIT` with `if (savedInstanceState == null)`. |
| 13 | `ExternalSaveCompleteOverlay.kt:52` | **Touch & Back leak**: Replace `.clickable(enabled = false)` with `.clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}` + add `BackHandler(enabled = visible) { onDone() }`. |
| 14 | `GalleryVideoPreviewPage.kt:138-154`, `GalleryVideoPlayerController.kt:119`, `GalleryPhotoInfoSheet.kt:61-94`, `EditorControlDock.kt:79-198` | **Gallery polish**: Preserve paused video frame when partial pull-down dismiss cancels; allow `targetSeek <= prepared.duration`; decode real upright photo/video dimensions (rotation-adjusted MP4 `W×H` + real EXIF size for external photos, localized fallback name instead of `"Photo"`); delete unused dead 3-tab `EditorControlDock` code. |
| 15 | `res/values*/strings.xml:147`, `CustomPresetManagerSection.kt` | **Accurate delete copy**: Only mention deleting a linked `.cube` LUT file when the custom preset actually references a user-imported `.cube` file (neutral copy for slider-based custom presets). |

## 3. Phase 2 — 7 `v3.8` Features Towards 100% Photo & Video (Commit 2: `feat(v3.8): ...`)

### 3A. Camera & Video Capture (4 Features)
1. **Tekan-Tahan AE/AF Lock (Foto & Video)**
   - **Domain/Engine**: Add `setAeAfLock(locked: Boolean, normalizedX: Float, normalizedY: Float, viewportW: Int, viewportH: Int)` & `unlockAeAf()` on `CameraGateway`/`CameraEngine`, plus `aeLockEnabled: Boolean` on `CaptureRequestConfigurator.RequestConfigSnapshot` (so `lastAppliedRequestConfig` invalidates cleanly). On lock: send one-shot `CONTROL_AF_TRIGGER_START` + repeating `AF_MODE_AUTO` + `CONTROL_AE_LOCK = true` (when `CONTROL_AE_LOCK_AVAILABLE` is true; suppress `4s` `afResetRunnable` & `FaceMeteringTracker`). On unlock: send one-shot `CONTROL_AF_TRIGGER_CANCEL` + restore continuous AF + `CONTROL_AE_LOCK = false`. During Sun EV drag, temporarily set `aeLock = false` so `CONTROL_AE_EXPOSURE_COMPENSATION` converges live, then schedule a **`250ms` debounced re-lock** after drag end (cancelled if dragged again or unlocked). Stays locked across normal photo shots (Flash OFF); temporarily bypasses AE lock during Flash `runAePrecaptureIfNeeded()`. Check `activeExtensionKeys` on `extensionSession != null` — never display fake `TERKUNCI` if active Extension lacks `CONTROL_AE_LOCK`.
   - **UI (`ViewfinderOverlay.kt`, `CameraScreen.kt`)**: Timeout-based long-press (`450ms`, cancel on >slop move or 2nd finger) triggers `gekkaHaptics.horizonSnap()`, locks Warm Amber reticle + background-free `TERKUNCI`/`LOCKED` label (suppress `3s` auto-fade). Tap elsewhere, lens switch, flip, mode change, Pro manual override, or `onHostPaused()` unlocks cleanly.
2. **Countdown Timer (`0/3/10s`) in Video Mode**
   - **UI (`CameraTopBar.kt`)**: Show `TopTimerAction` in Video mode -> symmetrical 4-slot bar (`Torch · Timer · Kualitas · Setelan`).
   - **State (`CameraViewModel.kt`, `CameraScreen.kt`)**: Request `RECORD_AUDIO` (if `recordVideoAudio == true`) **before** starting countdown; reuse `isCapturing` + `countdownSeconds > 0` (`3..1` with `1s` delay + subtle `dialTick()` haptic per second; video chime plays at actual REC start). Enable `CameraScreen.BackHandler` when `countdownSeconds > 0` (Photo & Video) so Back, re-tap Shutter, Volume key, or `onHostPaused()` cancels countdown cleanly without calling `stopActiveRecordingAsync()`.
3. **Flip Kamera Depan ↔ Belakang Saat Video `PAUSED`**
   - **Engine (`CameraEngine.kt`, `GekkaViewfinderSurface.kt`)**: Allow `CameraViewModel.canFlipCamera()` when `isRecordingVideo && isVideoPaused`; auto-clear rear `Torch LED` when flipping to `FRONT`. Reopen target camera onto the existing `SurfaceTexture` **without** detaching `EglRecordingSurface` or resetting `lastVideoPtsNs`. Expose `onFlipSettled` callback on `GekkaViewfinderSurface` fired once the new camera delivers its first real frame so `isFlippingCameraWhilePaused` blocks `resumeRecording()` until settled (`1.5s` safety timeout) and stale rear frames never leak. VFR `System.nanoTime()` PTS handles Back `60fps` -> Front `30fps` cleanly.
   - **UI (`CameraBottomDock.kt`, `CameraScreen.kt`)**: When `isRecordingVideo && isVideoPaused`, morph the right `54dp` slot from Snapshot (`⚪`) to `Flip` (`🔄`) + allow vertical swipe flip.
4. **Konsistensi `Mirror Kamera Depan` pada Rekaman Video MP4**
   - **Engine (`GekkaViewfinderSurface.kt`)**: Keep live preview mirrored; inside `rec.renderFrameOnGlThread` ONLY, when `stagedIsFrontFacing && !mirrorFrontCamera`, invert **`scaleU`** for `0°`/`180°` and **`scaleV`** for `90°`/`270°` locked to the recording's start `orientationHint` (never live tilt). Stage `isFrontFacing` atomically on the first frame after camera open (same pattern as `stageCameraBufferSize`) so paused Back->Front->Back flips never mirror a stale frame.

### 3B. Gallery, Video Trim & Photo Editor (3 Features)
5. **Lossless Video Trim + Toggle Bisu/Audio di Gallery**
   - **Domain**: `VideoTrimRequest(sourceUri, startMs, endMs, keepAudio)`, `MediaRepository.trimVideoToGallery(...)`, `TrimVideoUseCase` (validates `endMs - startMs >= minOf(1_000L, totalDurationMs)` so short `<1s` clips can still be muted cleanly, and gates `Simpan` off when `startMs == 0L && endMs >= totalDurationMs && keepAudio`).
   - **Data (`data/.../media/VideoTrimmer.kt` — dedicated SRP file)**: `MediaExtractor` + `MediaMuxer` via `openFileDescriptor(uri, "r")` -> select **ONLY** the first MP4-compatible `video/*` track (`avc`/`hevc`/`mp4v-es`) and (when `keepAudio`) first `audio/*` track (`mp4a-latm`), skipping vendor Samsung metadata/subtitle tracks that crash `MediaMuxer`. Seek video with `SEEK_TO_PREVIOUS_SYNC` -> record `firstVideoPtsUs` -> seek audio to `firstVideoPtsUs` (drop audio samples `< firstVideoPtsUs` or `> endUs`) -> rebase all sample PTS (`pts - firstVideoPtsUs`, drop negative/codec-config samples, enforce monotonic non-negative PTS), dynamically grow `ByteBuffer` (starting at `>= 2 MB`) if a 4K I-frame exceeds capacity, read `METADATA_KEY_VIDEO_ROTATION` -> `muxer.setOrientationHint(rot)`, verify `wroteVideoSamples > 0` before `muxer.stop()`. Write to pending `DCIM/Gekka/GEKKA_VID_*_trim.mp4` (`IS_PENDING` atomic commit / `discardPendingUri` on error).
   - **UI (`ui/editor/components/VideoTrimSheet.kt` — dedicated SRP file)**: Enable `Edit` (Pencil) in `GalleryPreviewBottomBar` for videos -> release background `GalleryVideoPreviewPage` `MediaPlayer` immediately (`!isTrimmingVideo`) so zero dual-4K decoders contend; host looping `TextureView` (`startMs..endMs`), dual-handle Warm Amber scrubber + 8 fast `getScaledFrameAtTime(..., OPTION_CLOSEST_SYNC)` strip thumbs (`<120ms` on IO), resulting duration (`0:04`), 1 toggle `Suara`/`Bisu`, `Batal` · `Simpan` (storage, no-op & double-tap guards). On save, Gallery refreshes and focuses the new trimmed MP4 (or shows `ExternalSaveCompleteOverlay` with `video/mp4` Share when `EXTRA_IS_EXTERNAL_SHARE == true`).
6. **External Video Picker (`ImageAndVideo`) & Share (`video/*`)**
   - **Picker & Manifest**: Switch `PickVisualMedia` requests in `CameraScreen` & `GalleryEditorScreen` to `ImageAndVideo`; add `video/*` intent filter to `ShareEntryActivity` (`ACTION_SEND`).
   - **Routing & Metadata**: Detect video via `contentResolver.getType(uri)?.startsWith("video/")` (works for `media/picker` & WhatsApp URIs), populate `isVideo`, `durationMs`, and upright `W×H` via `MediaMetadataRetriever` in `GalleryEditorViewModel`, propagate `FLAG_GRANT_READ_URI_PERMISSION` (`ClipData`) + `EXTRA_IS_EXTERNAL_SHARE` across `ShareEntryActivity`/`MainActivity` -> `GalleryActivity`, support `video/mp4` in `ExternalSaveCompleteOverlay`, and make picker & external-remove strings neutral for Photo/Video (`Pilih Foto/Video`, `Hapus dari pratinjau`).
7. **Tombol `Cermin` (Flip Horizontal) di Tab `Potong` (Photo Editor)**
   - **Domain (`PhotoCropTransform.kt`)**: Add `flipHorizontal: Boolean = false` to `PhotoCropTransform` (included in `isIdentity` and `normalized()`). Implement `flippedHorizontally()` using D4 group identity: toggle `flipHorizontal` AND add `2` to `quarterTurns` (`(quarterTurns + 2) % 4`) whenever `normalizedQuarterTurns % 2 == 1` so `Cermin` & `Putar 90°` always compose naturally in screen space.
   - **Data & UI (`PhotoCropRenderer.kt`, `EditorCropPane.kt`, `GalleryEditorViewModel.kt`)**: Apply `postScale(-1f, 1f)` BEFORE `postRotate(quarterTurns * 90f + straightenDeg)`; add crisp `Cermin` (`Flip`) toggle beside `Putar 90°` in `EditorCropPane` wired to Undo/Redo & full-res export.

## 4. Verification, Live S25 Ultra Checklist & Closing Hygiene
1. **Unit Tests**: Add JVM tests for `PhotoSceneBoostPolicy` (`FRONT`), `PhotoCropTransform` (D4 `flipHorizontal` + `rotate90`), `TrimVideoUseCase`, `CameraViewModel` (AE/AF lock/unlock, Video timer cancel, Paused flip, shutter sound relaunch), and `GalleryEditorViewModel` (`hasNonDefaultEdits`, custom preset thumbs, `trimVideo`).
2. **Local Gates**: 4-module unit tests PASS + `0` compiler warnings + `0/0/0` SARIF Android Lint + `check_docs.sh` (`0` errors).
3. **Live S25 Ultra (`SM-S938B`) Verification**:
   - Long-press AE/AF Lock + Sun EV drag + tap-unlock (Photo & Video).
   - Video 3s Timer + cancel; Pause -> Flip Back->Front -> Resume (check MP4 duration/sync & `mirrorFrontCamera=OFF` text orientation).
   - Gallery `Edit` Pencil on 4K 60fps MP4 -> Lossless Trim + Mute -> verify `<0.5s` save, upright playback, original untouched; Photo Editor `Potong` `Cermin` + `Putar 90°` + split-wipe gate.
4. **Closing Hygiene**: Absorb final contracts into `docs/vertical/*`, `docs/horizontal/*`, `docs/maps/*`, `docs/ops/{PROGRESS,DECISIONS}.md`, **DELETE `docs/ops/RFC_V3_8_FINAL_100.md`**, verify `check_docs.sh`, and commit cleanly on `main`.
