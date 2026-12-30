---
name: preset-pipeline-authoring
description: >-
  Guide for designing, implementing, or updating camera presets, 3D LUT (.cube)
  parsing, OpenGL ES color grading shaders, Optical FX, simple human sliders,
  and Gallery Re-Preset Editor parity in Gekka.
---

# Preset & Color Pipeline Authoring Skill

Use this skill whenever adding or modifying built-in presets, `CameraPreset.ORIGINAL`, custom preset persistence, `.cube` LUT imports, Optical FX (`Grain`/`Glow`/`Date Stamp`), GPU shaders, or the Gallery Re-Preset Editor.

## Before Editing (Context-Aware Load)
1. Vertical specs: `docs/vertical/presets-optical-fx.md` (and `docs/vertical/gallery-photo-editor.md` if touching Editor).
2. Horizontal contracts: `docs/horizontal/domain-layer.md`, `docs/horizontal/engine-layer.md`, `docs/horizontal/data-layer.md`.
3. Module maps: `docs/maps/domain.md`, `docs/maps/engine.md`, `docs/maps/data.md`.

## Core Invariants
1. **Single Color Truth (`ADR-004`)**: Live viewfinder (`SurfaceTexture` OES), photo capture FBO, live-LUT MP4 video surface, and Gallery Re-Preset Editor MUST compile identical `ShaderSources.GRADE_COMMON_GLSL` math (20 uniforms incl. crop-aware `uViewportAspect`).
2. **Non-Destructive Human Sliders & `defaultLutIntensity` (`ADR-021`)**:
   - `intensity` (`0.0..1.0`) multiplies `base.defaultLutIntensity` so saved custom `.cube` LUTs and Optical FX reload bit-for-bit.
   - `brightness` (`-1..1`, `"Terang / Gelap"`), `warmth` (`-1..1`, `"Hangat / Dingin"`), `clarity` (`-1..1`, `"Tajam / Lembut"`).
   - Editor opens & resets (`Kembalikan`) onto neutral `CameraPreset.ORIGINAL` (dimmed `0%` slider visually while internal `uIntensity = 1.0f` lets `Atur`/`Efek` render).
3. **Decoupled Optical FX & Signature Frame**:
   - `Grain` (`Mati`/`Halus`/`Kasar` via `uViewportAspect`), `Glow` (`OFF`/`ON`), and Gregorian `Date Stamp` (`'YY MM DD` via `DateStampFormatter` + `DateStampRenderer`, independent of Signature Frame, OFF in Video).
   - Optional Leica Signature Frame (`GALAXY <MODEL> • <PRESET> • GEKKA`, or `"GEKKA"` when preset name is blank) defaults OFF and never mutates original photos.
4. **`.cube` 3D LUT Compatibility**:
   - Streaming parse on `Dispatchers.IO` (`LUT_3D_SIZE` 2..65, `<= 12 MB`, canonical containment, ref-counted delete), uploaded as `GL_TEXTURE_3D` (`GL_LINEAR`, `GL_CLAMP_TO_EDGE`) with dummy `1x1x1` fallback.

## Post-Edit Sync
- Update affected `docs/vertical/presets-optical-fx.md`, `docs/horizontal/{domain,engine,data}-layer.md`, `docs/maps/*.md`, and run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh`.
