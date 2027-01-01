---
name: s25u-camera2-engine
description: >-
  Gekka Camera2 HAL, 3-Tier Galaxy lenses, Extensions, Smart Hints, live-LUT video, and hidden Pro Mode.
---

# Galaxy Flagship Camera2 & Hardware Engine Skill (Gekka)

Use this skill when working on camera sessions, 3-Tier Galaxy discovery, lens switching, Camera2 Extensions, AE precapture/flash, video recording, Smart Hints, thermal/background develop, or hidden Mode Pro.

## Before Editing (Context-Aware Load)
1. Run `check_docs.sh --for <target-path>` and load `[LOAD NOW — Direct]` slices (`camera-capture.md`, `video-recording.md`, `smart-hints-pro-mode.md`, `engine-layer.md`, `domain-layer.md`, `maps/engine.md`).
2. Run `outline.sh CameraEngine.kt` / `outline.sh CameraViewModel.kt` before `read_file(StartLine, EndLine)`.

## Core Invariants (Non-Root Stock One UI & Tiered Support)
1. **Dynamic 3-Tier Discovery (`ADR-005`, `ADR-008`)**: NEVER hardcode Samsung physical Camera IDs or block non-flagships. Probe `CameraManager` & `CameraExtensionCharacteristics` dynamically (`HERO_S25_ULTRA`, `VERIFIED_GALAXY_FLAGSHIP`, `STANDARD_ANDROID`).
2. **Hardened Extensions & Flash/Pro Bypass (`ADR-021`)**:
   - Loop-safe Extension fallback (`failedExtension` + standard stream rebuild) when a lens rejects an Extension.
   - Automatically bypass Camera2 Extensions to `ExtensionMode.AUTO` whenever `Flash = ON/AUTO` OR any manual `ProOverrides` field is active (`hasManualProOverrides()`).
   - Use `AePrecaptureTracker` (ignores HAL3 `null`-AE partial results) for reliable 2-stage flash metering.
3. **Session Ownership & Tap-AF Safety**:
   - Guard teardown with `acquireSessionToken()` / `releaseSession(token)` + `threadEpoch` so stale ViewModels never close a live session.
   - Temporarily switch to `CONTROL_AF_MODE_AUTO` during tap-to-focus active scan and reset to damped continuous AF after `4s` (preserving long-press AE/AF Lock).
4. **Mid-Recording Lock & Zero-Frame-Skip Thermal Policy**:
   - Live GPU LUT preset switching is allowed during video REC, while Camera2 FPS, Extension, and Flash Smart Hints stay strictly locked until recording stops.
   - `drawEveryNthFrame = 1` always (never drop viewfinder/video FPS); `MODERATE`/`SEVERE` thermal relaxes preview FX only.
5. **Smart Hint Restraint & No Premature ADB**:
   - `SceneMetricsExtractor` throttled `<= 2 Hz`, `1.5s` dwell, `8s` cooldown, per-action dismiss fallthrough.
   - Keep logic unit-testable via `CameraGateway`/`VideoRecorderGateway` mocks; no unsolicited ADB installs/probes.

## Post-Edit Verify & Sync
- Run `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full` and sync affected docs + `check_docs.sh --append-progress`.
