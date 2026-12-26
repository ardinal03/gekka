---
name: preset-pipeline-authoring
description: >-
  Guide for designing, implementing, or updating camera presets, 3D LUT (.cube)
  parsing, OpenGL ES/AGSL color grading shaders, simple human sliders, and
  Gallery Re-Preset Editor parity in the S25 Ultra Camera Preset App.
---

# Preset & Color Pipeline Authoring Skill

Use this skill whenever adding or modifying built-in presets, custom preset persistence, `.cube` LUT imports, GPU shaders, or the Gallery Re-Preset Editor.

## Before Editing
1. Read `docs/PRESET_SPEC.md` (data schema, uniform contract, slider math, curated catalog).
2. Read `docs/CODEBASE_MAP.md` (locate `domain/preset`, `engine/shader`, `data/lut`, `feature/editor`).

## Core Invariants
1. **Single Color Truth**: Live viewfinder (`SurfaceTexture`), photo capture bitmap/JPEG export, video encoder surface (`MediaCodec`), and Gallery Re-Preset Editor MUST execute the exact same GLSL/AGSL shader uniform math.
2. **Non-Destructive Human Sliders**:
   - `intensity` (`0.0..1.0`) blends linearly between neutral original frame and full preset grade.
   - `brightness` (`-1.0..1.0`, "Terang / Gelap") maps to subtle EV/gamma curve without clipping highlights harshly.
   - `warmth` (`-1.0..1.0`, "Hangat / Dingin") maps to perceptual WB shift (temperature + subtle tint).
   - `clarity` (`-1.0..1.0`, "Tajam / Lembut") blends subtle unsharp clarity vs. dreamy highlight softness (critical to tame Samsung over-sharpening).
3. **`.cube` LUT Compatibility**:
   - Support standard 1D & 3D `.cube` files (`LUT_3D_SIZE` 17, 32, 33, 64; optional `DOMAIN_MIN`/`DOMAIN_MAX`).
   - Parse streaming on `Dispatchers.IO`, validate bounds, upload as `GL_TEXTURE_3D` with `GL_LINEAR` + `GL_CLAMP_TO_EDGE`.
4. **Preset Naming, Copy & Optional Signature Frame**:
   - Preset names use aesthetic concise English (e.g., `Leica Natural`, `Kyoto Night`).
   - Short descriptions, tags, and hints use clear casual Indonesian without photography jargon.
   - Optional Leica-style Signature Frame (`GALAXY <MODEL> • <PRESET> • NOCTIS`) is strictly opt-in (default OFF) and rendered cleanly during export without mutating original source photos.

## Post-Edit Sync
- Update `docs/PRESET_SPEC.md` (catalog table or uniform spec) and `docs/CODEBASE_MAP.md` after changes.
