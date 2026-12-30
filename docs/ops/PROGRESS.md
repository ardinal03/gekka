---
id: ops/progress
axis: ops
modules: [domain, data, engine, app]
applies_to:
  - "docs/ops/PROGRESS.md"
depends_on:
  - ops/workflow
max_lines: 90
---
# Progress Tracker — Gekka (`com.aex.gekka`)

- **Checkpoint Baseline**: `v3.3` (*Anti-Fail Shooting & Live Visual Clarity*) — built atop `v3.2` & `checkpoint/v3.1-clean-docs`
- **Current State**: `M0–M6 + V3-A..V3-D + 33-Bug Audit + v3.2 + v3.3 COMPLETE` (`ZERO_COMPILER_WARNINGS`, `ZERO_LINT_WARNINGS`, R8 GREEN)
- **Deployment Gate**: `PAUSED` (Feature-first mode until user explicitly triggers deployment)
- **Last Updated**: 2026-12-30

## Baseline Milestone Ledger (Verified at Checkpoint)
| Phase | Scope | Status |
| :--- | :--- | :---: |
| **M0–M1** | Brand (`Gekka — by AEX`, `com.aex.gekka`, Golden Gecko-Camera emblem), 3-Tier Galaxy support, Gradle scaffold & `:domain` core | **DONE** |
| **M2** | Strict 4-module Clean Architecture (`:domain`, `:data`, `:engine`, `:app`), single-source GLSL ES 3.00 shaders, atomic JSON store, scoped `DCIM/Gekka` MediaStore | **DONE** |
| **M3** | Adaptive Galaxy Flagship Camera2 Engine (`0.6x–10x/Selfie`, Extensions auto-fallback, `EDGE_MODE_OFF`, ~12MP) & Zero-Pill Dark Editorial `CameraScreen` | **DONE** |
| **M4** | 4K/1080p 30/60fps Live-LUT Video Recording, in-app Gallery Preview Carousel (`TextureView` video), Photo Picker & dedicated `EditorActivity` (`E0–E7`) | **DONE** |
| **M5** | Hidden `Mode Pro` (`Settings > Lanjutan & Lab` + `HiddenProBar`), flat `SettingsSheet`, bespoke soft mechanical shutter PCM & full EN/ID localization | **DONE** |
| **V3-A..V3-D** | 17 presets (3 tabs + `★ Pilihan` + 12→17 migration), 3 decoupled Optical FX (`Grain`/`Glow`/`Date Stamp`), `1.5x Street (35mm)`, `3:2` ratio, explicit sRGB, daylight `-0.3 EV`, bounded Background Develop queue & zero-frame-skip thermal policy | **DONE** |
| **M6 & Hardening** | Live S25U (`SM-S938B`) hardware calibration + whole-codebase 33-bug audit sweep (`331e425`..`0a1ccc6`) across all 4 modules | **DONE** |
| **v3.2 (`A–E`)** | **Optical Soul × True Newbie Effortlessness**: 17 bundled `17³` `.cube` film LUTs, shared `1/8-res` multi-pass Halation FBO + 2-octave organic silver-halide grain, zero-jargon Frame/quartz-LED Date Stamp + beginner copy (`Tekstur`/`Pendar`, 2-word situation tags, ratio/zoom cues), 1-time swipe & anti-blur whispers, default-open Editor `Preset` + `Potong` (Crop & Straighten) | **DONE** |
| **v3.3 (`A–E`)** | **Anti-Fail Shooting & Live Visual Clarity**: Default-ON Selfie Mirror (pre-DateStamp/Frame), warm full-screen Selfie Screen Flash (`ON`/`AUTO` low-light), S25U `Mode Foto` (`Standar/Malam/Potret` Camera2 Extensions in `QuickControlTray` slot 6 + Smart Hints, removing stray `Mode Pro` tile), opt-in Anti-Rugi `Simpan Foto Asli` (`DCIM/Gekka/Originals`), and live graded `144×144` visual thumbnails on `PresetCarousel` cards in Camera (`PreviewSnapshotCapturer`) & Photo Editor (`PresetThumbnailRenderer`) | **DONE** |

## Active Backlog / Next Focus
- Ready for next user-requested feature milestone (deployment/ADB remains paused until requested).

## Recent Changelog (FIFO Cap: Max 10 Entries — Older History in `git log`)
- **2026-12-30**: Delivered **Milestone `v3.3` — Anti-Fail Shooting & Live Visual Clarity** (`ADR-024`): added `mirrorFrontCamera` (default ON, flips front JPEG before Date Stamp & Signature Frame) & opt-in `keepOriginalPhoto` (default OFF, saves clean ungraded backup in `DCIM/Gekka/Originals` via `BackgroundDevelopQueue`); added warm full-screen `SelfieScreenFlashOverlay` (`Flash ON` or `AUTO` in dark scenes on Front Photo with guaranteed window-brightness restore); exposed S25U `NIGHT`/`BOKEH` Camera2 Extensions cleanly via `PhotoSceneBoostPolicy` + 6th `Mode Foto` (`Standar/Malam/Potret`) tile in `QuickControlTray` (removing stray `Mode Pro` tile & unused `tray_pro` string) + 1-tap `BOOST_NIGHT_MODE` / `BOOST_PORTRAIT_BLUR` Smart Hints; upgraded `PresetCarousel` in both Camera `LookDrawer` (`PreviewSnapshotCapturer` 1-shot raw `144×144` GPU snapshot on open/lens-change) & Photo Editor (`PresetThumbnailRenderer` lazy per-tab grading) with real visual preset thumbnails.
- **2026-12-30**: Delivered **Milestone `v3.2` — Optical Soul × True Newbie Effortlessness** (`ADR-023`): bundled 17 precision `17³` `.cube` film LUTs in `data/src/main/assets/luts/` with 24-entry RAM cache & `asset://` delete protection; replaced 1-pixel glow & hash noise with shared `1/8-res` multi-pass `HalationBloomPass` FBO (`GlowStyle` per preset) & 2-octave organic silver-halide grain (post-LUT B&W saturation); polished zero-jargon Signature Frame hairline & 3-pass quartz-LED Date Stamp; localized beginner copy (`Tekstur`/`Pendar`, 2-word situation tags on `PresetCarousel`, ratio & zoom role cues, removed `.cube` from Editor `⋮`); added 1-time swipe whisper (`hasSeenSwipeHint`) & slow-shutter anti-blur `HOLD_STEADY_LOW_LIGHT` whisper; defaulted Editor open to `Preset` and added beginner-friendly 4th `Potong` (`EditorCropPane` + `PhotoCropRenderer`, zero-black-corner straighten + 90° rotate + aspect crops, Undo/Redo & full-res WYSIWYG export).
- **2026-12-30**: Restructured documentation into **Context-Aware Vertical × Horizontal Architecture** (`docs/INDEX.md`, 5 `horizontal/`, 6 `vertical/`, 4 `maps/`, 3 `ops/`), deleted 12 obsolete specs/audits/assets (preserved at tag `checkpoint/pre-docs-reset`), synced `AGENTS.md` + 4 skills + `refresh_tree.sh`, and added `check_docs.sh` automated validator & `--for <path>` context resolver (`ADR-022`, tag `checkpoint/v3.1-clean-docs`).
- **2026-12-30**: Completed **Whole-Codebase 33-Bug Deep Audit & 4-Module Fix Sweep** (`331e425`, `c744270`, `a95ccd6`, `0a1ccc6`, `ADR-021`): added Editor neutral `CameraPreset.ORIGINAL`, `defaultLutIntensity` reload fidelity, `BackgroundDevelopQueue` `ATOMIC`/`NonCancellable` flush, `SmartHintEvaluator` fallthrough, Gregorian `DateStampFormatter`, FIFO `LocalPresetRepository` channel queue, Android 12+ `MATCH_ONLY` stale pending cleanup, `Boolean` `commitPendingVideo`, 50MP/200MP 15/16 `computeSampleSize`, `DATE_ADDED DESC` gallery sort, Camera2 loop-safe Extension fallback, `AePrecaptureTracker`, `CONTROL_AF_MODE_AUTO` tap-AF, Pro Mode Extension bypass, session ownership tokens, `LiveLutVideoRecorder` error/audio-focus teardown, mid-REC live GPU preset lock, and Editor/Gallery UI guards (`0` compiler/lint warnings across all 4 modules).
