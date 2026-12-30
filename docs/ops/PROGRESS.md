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

- **Checkpoint Baseline**: `checkpoint/v3.1-clean-docs` (pre-reset docs preserved in git tag `checkpoint/pre-docs-reset`)
- **Current State**: `M0–M6 + V3-A..V3-D + 33-Bug Audit 100% COMPLETE & LIVE-VERIFIED ON GALAXY S25 ULTRA (SM-S938B / Android 17)` (`ZERO_COMPILER_WARNINGS`, `ZERO_LINT_WARNINGS`, R8 GREEN)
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

## Active Backlog / Next Focus
- Ready for next user-requested feature milestone (deployment/ADB remains paused until requested).

## Recent Changelog (FIFO Cap: Max 10 Entries — Older History in `git log`)
- **2026-12-30**: Restructured documentation into **Context-Aware Vertical × Horizontal Architecture** (`docs/INDEX.md`, 5 `horizontal/`, 6 `vertical/`, 4 `maps/`, 3 `ops/`), deleted 12 obsolete specs/audits/assets (preserved at tag `checkpoint/pre-docs-reset`), synced `AGENTS.md` + 4 skills + `refresh_tree.sh`, and added `check_docs.sh` automated validator & `--for <path>` context resolver (`ADR-022`, tag `checkpoint/v3.1-clean-docs`).
- **2026-12-30**: Completed **Whole-Codebase 33-Bug Deep Audit & 4-Module Fix Sweep** (`331e425`, `c744270`, `a95ccd6`, `0a1ccc6`, `ADR-021`): added Editor neutral `CameraPreset.ORIGINAL`, `defaultLutIntensity` reload fidelity, `BackgroundDevelopQueue` `ATOMIC`/`NonCancellable` flush, `SmartHintEvaluator` fallthrough, Gregorian `DateStampFormatter`, FIFO `LocalPresetRepository` channel queue, Android 12+ `MATCH_ONLY` stale pending cleanup, `Boolean` `commitPendingVideo`, 50MP/200MP 15/16 `computeSampleSize`, `DATE_ADDED DESC` gallery sort, Camera2 loop-safe Extension fallback, `AePrecaptureTracker`, `CONTROL_AF_MODE_AUTO` tap-AF, Pro Mode Extension bypass, session ownership tokens, `LiveLutVideoRecorder` error/audio-focus teardown, mid-REC live GPU preset lock, and Editor/Gallery UI guards (`0` compiler/lint warnings across all 4 modules).
