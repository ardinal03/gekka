# Development Workflow & Milestone Plan — Noctis (`com.aex.noctis`)

## 1. Standard Feature Development Loop
Every task follows this exact cycle (enforced by `AGENTS.md` + `token-efficient-dev` + `doc-sync-guardian`):

1. **Read Index Only**: Open `docs/INDEX.md` -> open ONLY the specific spec doc(s) needed (avoid full-source reading).
2. **Scoped Build**: Implement the targeted feature slice cleanly within its Clean Architecture layer.
3. **Local Verify**: Run JVM & Android module unit tests plus debug compile (`JAVA_HOME=/home/ardinal03/.jdks/jbr-21.0.13.1 ./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :app:compileDebugKotlin`).
4. **Mandatory Doc, Workflow Sync & Auto-Commit**:
   - Run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`
   - Update `docs/CODEBASE_MAP.md`, `docs/PROGRESS.md`, `docs/WORKFLOW.md`, and any changed domain spec/ADR.
   - Immediately create a clean Conventional Commit on `main` (never push to remote until user asks).
5. **Report Concisely**: Summarize what changed (including commit hash) and propose the next feature milestone.

## 2. Deployment Gate (CURRENTLY PAUSED)
- **Rule**: Do NOT spend cycles on release signing, ProGuard/R8 release tuning, Play Store packaging, or ADB device flashing/probing until the user explicitly triggers deployment.
- **Focus**: Pure feature engineering, shader quality, clean UI/UX, and unit-testable architecture.

## 3. Feature Milestones

| Milestone | Scope | Verification Target | Status |
| :--- | :--- | :--- | :--- |
| **M0: Foundation, Brand & Docs** | Workspace rules (`AGENTS.md`), 4 skills, locked **Noctis (`com.aex.noctis`)** branding & 3-Tier Galaxy support, token-saving `docs/` suite | All docs & skills synced and cross-linked | **DONE** |
| **M1: Project Scaffold & Domain Core** | Gradle Android project (`com.aex.noctis`, `minSdk 31`, Gold Lens Ring adaptive icon), `domain.model`, `DeviceTierClassifier`, `BuiltInPresets` (12 looks), `SliderMapper`, `CubeLutParser`, `SmartHintEvaluator` + JVM unit tests | `testDebugUnitTest compileDebugKotlin` green | **DONE** |
| **M2: Shared GPU Shader & Preset Engine** | OpenGL ES 3.2 `PresetGlRenderer` + `OffscreenBitmapProcessor`, single-source `ShaderSources` (OES + 2D), `LutTextureLoader`, `LocalPresetStore` (atomic JSON), `MediaStoreManager` (`DCIM/Noctis`) + `SignatureFrameRenderer` | Compile + shader/LUT/repo/frame unit tests green | **DONE** |
| **M3: Camera2 Engine & Viewfinder UI** | `CameraCapabilityProber` (3-Tier adaptive lenses), `CameraEngine` (multi-lens + Extensions auto-fallback + JPEG capture), `NoctisViewfinderSurface` (GLES 3.2), Dark Noctis `CameraScreen`, `PresetCarousel`, `SimpleTweakSheet` | Multi-module tests + Lint `ZERO_CODE_WARNINGS` | **DONE** |
| **M4: Video + Smart Hints + Gallery Editor** | Video live-LUT recording (`EglRecordingSurface` + `LiveLutVideoRecorder`), `GalleryEditorScreen` (Android System Photo Picker + Before/After hold-to-compare + Signature Frame Off/Putih/Hitam + `.cube` import + export), `NoctisNavHost` | Multi-module tests + Lint `ZERO_CODE_WARNINGS` | **DONE** |
| **M5: Hidden Pro Mode & Polish** | Opt-in `HiddenProBar` (`ISO`/`SS`/`MF`/`WB Kelvin` via `WhiteBalanceKelvinMapper`), SRP `SettingsSheet` (Device Tier card, manage/rename/delete custom presets, Import `.cube`, Video quality, default Signature Frame, hidden Mode Pro toggle, `Noctis — by AEX`), tactile haptics | Multi-module tests + Lint `ZERO_CODE_WARNINGS` | **DONE** |
| **V3-A: 17 Presets + Optical FX Layer** | Replace 12 presets with 17 RFC v3 presets (3 tabs + `★ Pilihan` 5 Daily Picks + `Kustom` + 12→17 migration), decouple 3 Optical FX toggles (`Grain` crop-aware `uViewportAspect`, `Glow`, `Date Stamp` retro amber Canvas + Compose overlay) with preset Auto-Pairing across Camera & Gallery Editor | Multi-module tests + Lint `ZERO_CODE_WARNINGS` | **DONE** |
| **V3-B: Lenses, 3:2 Ratio, Hints & Zero-Jargon** | `1.5x Street (35mm)` replacing `2x` pill + beginner zoom readout, `RATIO_2_3` (`4:3/3:2/1:1/16:9/Full`), Smart Hints remap + `EnableFlash` (`Party Flash`), Volume Shutter, remove `Mode Pro` from `QuickControlTray` into collapsible `Settings > Lanjutan & Lab` (prune dead `captureRawDng`) | Multi-module tests + Lint `ZERO_CODE_WARNINGS` | **DONE** |
| **V3-C: S25U sRGB & Daylight -0.3 EV** | Explicit `ColorSpace.Named.SRGB` decode/FBO/JPEG pipeline + daylight-only `-0.3 EV` natural bias via `CONTROL_AE_COMPENSATION_STEP` (skipped on `NIGHT` Extension) | Multi-module tests + Lint `ZERO_CODE_WARNINGS` | **DONE** |
| **V3-D: Background Develop & Safe-Drain Thermal** | Serial bounded Background Develop queue (`max 2–3 jobs`, progress ring thumbnail, safe flush) + Safe-Drain Idle FPS drop (`10s → 15fps`, draining `updateTexImage()` every VSync) + `PowerManager` thermal listener | Multi-module tests + Lint `ZERO_CODE_WARNINGS` | **DONE** |
| **M6: Deployment & S25U Calibration** | Live ADB deployment, full V3-A..V3-D hardware verification & visual polish on real Galaxy S25 Ultra (`SM-S938B` / Android 17) | Live S25U screenshots + R8 + 18 tests + Lint `ZERO_CODE_WARNINGS` | **DONE** |
