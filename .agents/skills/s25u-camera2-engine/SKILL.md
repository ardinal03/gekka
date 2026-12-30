---
name: s25u-camera2-engine
description: >-
  Guide for implementing or modifying Gekka's Camera2 HAL engine, 3-Tier Galaxy
  multi-lens switching (0.6x/1x/1.5x/3x/5x/10x/Selfie), Camera2 Extensions,
  Smart Hints, live-LUT video recording, and hidden Pro Mode overrides.
---

# Galaxy Flagship Camera2 & Hardware Engine Skill (Gekka)

Use this skill when working on camera sessions, 3-Tier Galaxy discovery, lens switching, Camera2 Extensions, AE precapture/flash, video recording, Smart Hints, thermal/background develop, or hidden Mode Pro.

## Before Editing (Context-Aware Load)
1. Vertical specs: `docs/vertical/camera-capture.md` (plus `docs/vertical/video-recording.md` or `docs/vertical/smart-hints-pro-mode.md` as relevant).
2. Horizontal contracts: `docs/horizontal/engine-layer.md` and `docs/horizontal/domain-layer.md`.
3. Module maps: `docs/maps/engine.md` and `docs/maps/domain.md`.

## Core Invariants (Non-Root Stock One UI & Tiered Support)
1. **Dynamic 3-Tier Discovery (`ADR-005`, `ADR-008`)**: NEVER hardcode Samsung physical Camera IDs or block non-flagships. Probe `CameraManager` & `CameraExtensionCharacteristics` dynamically (`HERO_S25_ULTRA`, `VERIFIED_GALAXY_FLAGSHIP`, `STANDARD_ANDROID`).
2. **Hardened Extensions & Flash/Pro Bypass (`ADR-021`)**:
   - Loop-safe Extension fallback (`failedExtension` + standard stream rebuild) when a lens rejects an Extension.
   - Automatically bypass Camera2 Extensions to `ExtensionMode.AUTO` whenever `Flash = ON/AUTO` OR any manual `ProOverrides` field is active (`hasManualProOverrides()`).
   - Use `AePrecaptureTracker` (ignores HAL3 `null`-AE partial results) for reliable 2-stage flash metering.
3. **Session Ownership & Tap-AF Safety**:
   - Guard teardown with `acquireSessionToken()` / `releaseSession(token)` + `threadEpoch` so stale ViewModels never close a live session.
   - Temporarily switch to `CONTROL_AF_MODE_AUTO` during tap-to-focus active scan and reset to damped continuous AF after `4s`.
4. **Mid-Recording Lock & Zero-Frame-Skip Thermal Policy**:
   - Live GPU LUT preset switching is allowed during video REC, while Camera2 FPS, Extension, and Flash Smart Hints stay strictly locked until recording stops.
   - `drawEveryNthFrame = 1` always (never drop viewfinder/video FPS); `MODERATE`/`SEVERE` thermal relaxes preview FX only.
5. **Smart Hint Restraint & No Premature ADB**:
   - `SceneMetricsExtractor` throttled `<= 2 Hz`, `1.5s` dwell, `8s` cooldown, per-action dismiss fallthrough.
   - Keep logic unit-testable via `CameraGateway`/`VideoRecorderGateway` mocks; no unsolicited ADB installs/probes.

## Post-Edit Sync
- Update affected `docs/vertical/{camera-capture,video-recording,smart-hints-pro-mode}.md`, `docs/horizontal/engine-layer.md`, `docs/maps/engine.md`, and run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh`.
