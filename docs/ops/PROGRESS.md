---
id: ops/progress
axis: ops
modules: [domain, data, engine, app]
applies_to:
  - "docs/ops/PROGRESS.md"
depends_on:
  - ops/workflow
max_lines: 70
max_bytes: 6500
---
# Progress Tracker — Gekka (`com.aex.gekka`)

- **Checkpoint Baseline**: `v1.0.0` (*Release-Ready + 35-Issue Hardening + 21-Bug E2E Stabilization*)
- **Current State**: `v1.0.0 RELEASE-READY` (`ZERO_COMPILER_WARNINGS`, `ZERO_LINT_WARNINGS`, R8 `4.5MB` APK & `5.8MB` AAB GREEN)
- **Release Pipeline**: Fail-safe optional `.jks` signing (`keystore.properties` / `GEKKA_KEYSTORE_*`) + `.github/workflows/{ci,release}.yml` ([RELEASE_GUIDE.md](./RELEASE_GUIDE.md))
- **Last Updated**: 2027-01-01

## Baseline Milestone Ledger (Verified at Checkpoint)
| Era | Scope | Status |
| :--- | :--- | :---: |
| **M0–M6 & V3** | Brand (`Gekka by AEX`, `com.aex.gekka`), 3-Tier Galaxy Camera2 + Extensions, 4-module Clean Arch, shared GLES 3.2 `ShaderSources.kt`, 17 presets, Live-LUT Video, Gallery/Editor, hidden `Mode Pro`, EN/ID, S25U calibration | **DONE** |
| **v3.2–v3.4** | Optical Soul (`17³` `.cube` LUTs, `1/8-res` Halation FBO, silver-halide grain, AgX roll-off, Skin Protection, corner CA), live `144×144` preset thumbs, Selfie Mirror/Screen Flash, `Originals` backup, `Mode Foto`, Face Metering, Video EIS/Torch, `GekkaHaptics` | **DONE** |
| **v3.5–v3.6.1** | A73 5G real-device hardening, 4-style Signature Frame, `140ms` crisp `SoundPool` shutter, `ShareEntryActivity`, Leica hairline slider & frameless `PresetCarousel` pruning (`ADR-028`) | **DONE** |
| **v3.7–v3.8** | Hardware-honest Video quality, Pause/Resume + live-LUT Video Snapshot, `Suara Mic` toggle, Gallery Frame Grab, AE/AF Lock, Video `0/3/10s` Timer, Paused Flip, lossless `VideoTrimmer` & `Cermin` Crop Flip (`ADR-030`) | **DONE** |
| **v1.0.0** | 35-issue deep hardening (`ADR-031`), Gecko-Iris Aperture icon (`ADR-032`), 35-item newbie UX sweep (`ADR-033`), 21-bug E2E regression fix (`ADR-034`), optional `.jks` signing, `README`/`CHANGELOG`/CI | **DONE** |

## Active Backlog / Next Focus
- **Release**: Ready for user `.jks` keystore creation (`docs/ops/RELEASE_GUIDE.md`) and `v1.0.0` signed APK/AAB build or tag release.
- **Next Enhancement — `LONG EXP` Mode**: 3rd `BottomModeRow` tab (`FOTO · VIDEO · LONG EXP`) with GLES 3.2 `1920×1440` ping-pong FBO live accumulation (`Jejak Cahaya` max-blend + `Air Halus` running mean), `2d/4d/8d/∞(60d)` duration + progress ring, cancel (`×`), AE/AWB lock, gentle shake warning, and auto-save via `BackgroundDevelopQueue`.
- **Next Enhancement — Non-Root Extreme Zoom (AlmaZoom-style)**: Photo-only hardware-first zoom + 60fps GLES `texMatrix` digital extension (`100x` default / `1000x` Lab toggle on periscope; adaptive cap on non-periscope), zero-copy `>=20x` top-left Mini-Map PiP (1-tap reset), Tap-AF remap, and `2048px` smart crop + adaptive sharpen.
- **Next Enhancement — `RAW Organik` Pipeline (`RAW_SENSOR` + GPU Stack)**: Lab-only (`Settings > Lanjutan & Lab`) 12.5MP `RAW_SENSOR` pipeline bypassing Samsung ISP oversharpening; adaptive `1–2` frame bright / `4–6` frame low-light GLES 3.2 align+merge & demosaic -> `ShaderSources.kt` JPEG, plus Lab-only optional `.DNG` save (`DngCreator`, default OFF).
- **Next Enhancement — Auto-Macro & Pro Optical Aids**: Automatic zero-clutter `0.6x` AF Auto-Macro switch (1-tap dismiss) for all users; Mode Pro/Lab-only GPU Focus Peaking (Sobel), 2x–4x Focus Loupe, Zebra (>95%), Live Histogram, and 5-slice Focus Bracketing + GLES 3.2 Laplacian Focus Stack.
- **Next Enhancement — Cinema Video Engine**: Settings/Lab HEVC (H.265) + 10-bit `HLG10` HDR (API 33+ `DynamicRangeProfiles` + EGL14 `BT2020_HLG` + live LUT); Mode Pro `24fps` CFR + 180° Shutter Angle; auto-detect USB-C/BT external mic (`AudioDeviceInfo`) + Mode Pro/external-mic Live dB VU Meter.
- **Next Enhancement — ZSL Ring-Buffer & `AEB HDR`**: Automatic zero-clutter `CONTROL_ENABLE_ZSL` 4–6 frame ring buffer + Laplacian sharpest-frame pick in standard `FOTO` (Flash/Extensions off, RAM/Thermal guarded); Mode Pro/Lab-only 3-frame `-2/0/+2 EV` `captureBurst()` + GLES 3.2 Mertens HDR fusion.

## Recent Changelog (FIFO Cap: Max 10 Entries — Older History in `git log`)
- **2027-01-01**: Upgraded **Token-Efficient Workflow v2 (`ADR-035`)**: Direct-only `--for`, `max_bytes` caps, `outline.sh` (`>400 L` w/ `"""` skip), `verify.sh` (SARIF 0-warn gate), `--brief` & `--append-progress`.
- **2026-12-31**: Completed **21-bug E2E regression fix (`ADR-034`)**: `GekkaWindowInsets`, dialog height fix, conflated Editor pump + `isNeutralIdentity` fast-path, `VideoTrimSheet` drag/scrubber fixes, `nudgeFrameDrain` & `CameraEngine` race fixes.
- **2026-12-31**: Completed **35-item newbie UI/UX sweep (`ADR-033`)**: persisted permission state, honest Video Mic & `Interrupted` MP4 save, `bottomHudInsetDp` framing, `Adjust` preset-switch preservation, pause-on-drag trim, `48dp` sliders.
- **2026-12-31**: Upgraded **Adaptive Gecko-Iris Aperture Lens icon (`ADR-032`)**: high-DPI `mipmap-*` foreground WebPs (`62dp` safe halo), satin obsidian gradient background, 6-blade monochrome & SplashScreen wiring.
- **2026-12-31**: Completed **`v1.0.0` Deep Hardening & Release Prep (`ADR-031`)**: 35 GL/Camera2/OOM/security fixes, explicit GPS EXIF strip, `versionCode=1`, optional `.jks` signing, `README`/`CHANGELOG`/CI (`0/0/0` Lint, `4.5MB` R8 APK).
- **2026-12-31**: Shipped **`v3.8` Final Photo & Video Polish (`ADR-030`)**: 15 audit fixes, AE/AF Lock, Video `0/3/10s` timer, Paused Flip, Front Video mirror parity, lossless `VideoTrimmer` + Mute, `ImageAndVideo` share & `Cermin` crop flip.
- **2026-12-31**: Completed **Live S25 Ultra (`SM-S938B`) Verification Sweep**: closed 9 concurrency/snapshot/pause-timer/MediaPlayer continuity gaps; verified `8ms` 4K60 A/V sync & seamless Frame Grab.
- **2026-12-31**: Shipped **`v3.7` Video Capture Essentials (`ADR-029`)**: hardware-honest `VideoEncoderSelector`, `MediaRecorder.pause()/resume()` + GL gating, live-LUT GPU Video Snapshot, `Suara Mic` toggle & Gallery Frame Grab.
- **2026-12-31**: Polished **A73 5G Haptics & Zero-Blink Presets**: calibrated `GekkaHaptics` ERM/X-axis detents, atomic `updateGradeAndLut()` commit & unified `BookmarkAdd` header hierarchy.
- **2026-12-31**: Completed **Leica Visual De-Clutter (`v3.6.1`, `ADR-028`)**: `2.5dp` hairline `GekkaExpressiveSlider`, frameless `74×54dp` 1-line `PresetCarousel`, Pencil `Edit` icon, and Collage/Batch pruning.
