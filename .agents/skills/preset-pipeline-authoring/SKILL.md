---
name: preset-pipeline-authoring
description: >-
  Gekka presets, 17^3 .cube 3D LUTs, GLES 3.2 color shaders, Optical FX, sliders, and Editor parity.
---

# Preset & Color Pipeline Authoring Skill

Use this skill whenever adding or modifying built-in presets, `CameraPreset.ORIGINAL`, custom presets, `.cube` LUT imports, Optical FX (`Grain`/`Glow`/`Date Stamp`), GPU shaders, or the Gallery Re-Preset Editor.

## Before Editing (Context-Aware Load)
1. Run `check_docs.sh --for <target-path>` and load `[LOAD NOW — Direct]` slices (`presets-optical-fx.md`, `gallery-photo-editor.md`, `domain-layer.md`, `engine-layer.md`, `data-layer.md`, and matching `maps/*.md` as needed).
2. Run `outline.sh ShaderSources.kt` (or target file `>400 L`) before `read_file(StartLine, EndLine)`.
3. For `data/src/main/assets/luts/*.cube`, read `StartLine=1..15` header only (never full `4,917`-line `.cube` files).

## Core Invariants
1. **Single Color Truth (`ADR-004`, `ADR-023`, `ADR-025`)**: Live viewfinder (`SurfaceTexture` OES), photo capture FBO, live-LUT MP4 video surface, and Gallery Re-Preset Editor MUST compile identical `ShaderSources.GRADE_COMMON_GLSL` math (28 uniforms incl. AgX highlight roll-off, crop-aware `uViewportAspect`, `uGrainChroma`, `uHalationTint`, `uHalationTex`) and share `HalationBloomPass` (`1/8-res` 3-pass separable Gaussian bloom FBO).
2. **Bundled 17 Precision 3D LUTs + Non-Destructive Human Sliders (`ADR-021`, `ADR-023`)**:
   - All 17 built-in presets bind bundled `17³` `.cube` LUTs (`asset://luts/<id>.cube` in `data/src/main/assets/luts/`, cached in RAM, never deleted on custom preset removal) + tailored `GlowStyle`.
   - `intensity` (`0.0..1.0`) multiplies `base.defaultLutIntensity` so saved custom `.cube` LUTs and Optical FX reload bit-for-bit.
   - `brightness` (`-1..1`, `"Terang / Gelap"`), `warmth` (`-1..1`, `"Hangat / Dingin"`), `clarity` (`-1..1`, `"Tajam / Lembut"`).
   - Editor opens directly into `Preset` on neutral `CameraPreset.ORIGINAL` (`ResolvedShaderGrade.isNeutralIdentity` fast-path; `Adjust` preserved across preset switches).
3. **Decoupled Optical FX, Crop & Zero-Jargon Signature Frame**:
   - `Tekstur`/`Grain` (`Mati`/`Halus`/`Kasar`, 2-octave organic silver-halide), `Pendar`/`Glow` (`OFF`/`ON`, multi-pass Halation/Pro-Mist), and Gregorian `Tanggal`/`Date` (`'YY MM DD` 3-pass quartz LED via `DateStampRenderer`, independent of Signature Frame, OFF in Video).
   - Optional clean zero-jargon Signature Frame (`Putih`, `Hitam`, `Polaroid`, `Film 35mm`) defaults OFF and never mutates original photos.
   - `PhotoCropRenderer` applies rotation/straighten/flip/aspect BEFORE GPU grading for 100% Editor preview/export parity.
4. **`.cube` 3D LUT Compatibility**:
   - User `.cube` import lives strictly inside `Settings > Lanjutan & Lab`. Streaming parsed on `Dispatchers.IO` (`LUT_3D_SIZE` 2..65, `<= 12 MB`, canonical containment, ref-counted delete protecting `asset://`), uploaded as `GL_TEXTURE_3D` (`GL_LINEAR`, `GL_CLAMP_TO_EDGE`) with dummy `1x1x1` fallback.

## Post-Edit Verify & Sync
- Run `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full` and sync affected docs + `check_docs.sh --append-progress`.
