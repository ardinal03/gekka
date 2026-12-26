---
name: s25u-camera2-engine
description: >-
  Guide for implementing or modifying the S25 Ultra Camera2/CameraX engine,
  multi-lens switching (0.6x/1x/3x/5x/Selfie), Camera2 Extensions (Night/HDR/Bokeh),
  Smart Hint scene analysis, video recording, and hidden Pro Mode overrides.
---

# Galaxy Flagship Camera2 & Hardware Engine Skill (Noctis)

Use this skill when working on camera sessions, 3-Tier Galaxy Flagship device detection, lens switching, Camera2 Extensions, MediaStore capture, video recording, Smart Hints, or the hidden Pro Mode.

## Before Editing
1. Read `docs/CAMERA2_S25U_SPEC.md` (lens strategy, extension capability checks, Smart Hint heuristics, Pro Mode bounds).
2. Read `docs/CODEBASE_MAP.md` (locate `engine/camera`, `engine/hints`, `feature/camera`).

## Core Invariants (Non-Root Stock One UI & Tiered Support)
1. **Runtime Capability Probing & 3-Tier Support**: NEVER hardcode Samsung physical Camera IDs or hard-block non-flagship devices. Query `CameraManager.getCameraCharacteristics` and `CameraExtensionCharacteristics` dynamically, classify into `DeviceTier` (`HERO_S25_ULTRA`, `VERIFIED_GALAXY_FLAGSHIP` for S22–S25 & Z Fold/Flip, or `STANDARD_ANDROID`), and adapt lens pills/extensions gracefully.
2. **Graceful Extension Fallbacks**:
   - If a preset requests `NIGHT` or `BOKEH` extension on a lens that does not expose it, seamlessly fall back to standard Camera2 session + preset GPU shader tuning (never crash or block shutter).
3. **Hidden Hardware Tuning from Presets**:
   - Every preset carries an optional `HardwareRecipe` (preferred zoom/lens, preferred extension mode, subtle EV bias, metering bias, stabilization mode for video).
   - User manually switching lens or toggling hidden Pro Mode overrides the preset's hardware recipe for that session without mutating the saved preset.
4. **Smart Hint Restraint**:
   - Run lightweight frame/metadata analysis (`CONTROL_AE_EXPOSURE_COMPENSATION`, `SENSOR_SENSITIVITY`, `LENS_FOCUS_DISTANCE`, `STATISTICS_FACES`) throttled to `<= 2 Hz`.
   - Apply debounce + cooldown (`>= 8s`) so hint chips never flicker or spam the viewfinder.
5. **No Premature ADB / Deployment**:
   - Write unit-testable capability mappers and mockable `CameraCapabilityProvider` interfaces so logic is verified locally without requiring a connected device until the user triggers deployment/testing.

## Post-Edit Sync
- Update `docs/CAMERA2_S25U_SPEC.md` and `docs/CODEBASE_MAP.md` after changes.
