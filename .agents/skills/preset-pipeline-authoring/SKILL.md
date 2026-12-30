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
1. **Single Color Truth (`ADR-004`, `ADR-023`)**: Live viewfinder (`SurfaceTexture` OES), photo capture FBO, live-LUT MP4 video surface, and Gallery Re-Preset Editor MUST compile identical `ShaderSources.GRADE_COMMON_GLSL` math (25 uniforms incl. crop-aware `uViewportAspect`, `uGrainChroma`, `uHalationTint`, `uHalationTex`) and share `HalationBloomPass` (`1/8-res` 3-pass separable Gaussian bloom FBO).
2. **Bundled 17 Precision 3D LUTs + Non-Destructive Human Sliders (`ADR-021`, `ADR-023`)**:
   - All 17 built-in presets bind bundled `17³` `.cube` LUTs (`asset://luts/<id>.cube` in `data/src/main/assets/luts/`, cached in RAM, never deleted on custom preset removal) + tailored `GlowStyle`.
   - `intensity` (`0.0..1.0`) multiplies `base.defaultLutIntensity` so saved custom `.cube` LUTs and Optical FX reload bit-for-bit.
   - `brightness` (`-1..1`, `"Terang / Gelap"`), `warmth` (`-1..1`, `"Hangat / Dingin"`), `clarity` (`-1..1`, `"Tajam / Lembut"`).
   - Editor opens directly into `Preset` on neutral `CameraPreset.ORIGINAL` (dimmed `0%` slider visually while internal `uIntensity = 1.0f` lets `Atur`/`Efek`/`Potong` render).
3. **Decoupled Optical FX, Crop & Zero-Jargon Signature Frame**:
   - `Tekstur`/`Grain` (`Mati`/`Halus`/`Kasar`, 2-octave organic silver-halide), `Pendar`/`Glow` (`OFF`/`ON`, multi-pass Halation/Pro-Mist), and Gregorian `Tanggal`/`Date` (`'YY MM DD` 3-pass quartz LED via `DateStampRenderer`, independent of Signature Frame, OFF in Video).
   - Optional clean zero-jargon Signature Frame (`GALAXY <MODEL> • <PRESET> • GEKKA`, or `"GEKKA"` when preset name is blank) defaults OFF and never mutates original photos.
   - `PhotoCropRenderer` applies rotation/straighten/aspect BEFORE GPU grading for 100% Editor preview/export parity.
4. **`.cube` 3D LUT Compatibility**:
   - User `.cube` import lives strictly inside `Settings > Lanjutan & Lab` (zero `.cube` jargon in Editor). Streaming parsed on `Dispatchers.IO` (`LUT_3D_SIZE` 2..65, `<= 12 MB`, canonical containment, ref-counted delete protecting `asset://`), uploaded as `GL_TEXTURE_3D` (`GL_LINEAR`, `GL_CLAMP_TO_EDGE`) with dummy `1x1x1` fallback.

## Post-Edit Sync
- Update affected `docs/vertical/presets-optical-fx.md`, `docs/horizontal/{domain,engine,data}-layer.md`, `docs/maps/*.md`, and run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh`.
