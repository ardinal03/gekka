---
id: ops/progress
axis: ops
modules: [domain, data, engine, app]
applies_to:
  - "docs/ops/PROGRESS.md"
depends_on:
  - ops/workflow
max_lines: 70
max_bytes: 6500
---
# Progress Tracker — Gekka (`com.aex.gekka`)

- **Checkpoint Baseline**: `v1.0.0` (*Release-Ready + 35-Issue Hardening + 21-Bug E2E Stabilization*)
- **Current State**: `v1.0.0 RELEASE-READY` (`ZERO_COMPILER_WARNINGS`, `ZERO_LINT_WARNINGS`, R8 `4.5MB` APK & `5.8MB` AAB GREEN)
- **Release Pipeline**: Fail-safe optional `.jks` signing (`keystore.properties` / `GEKKA_KEYSTORE_*`) + `.github/workflows/{ci,release}.yml` ([RELEASE_GUIDE.md](./RELEASE_GUIDE.md))
- **Last Updated**: 2027-01-01

## Baseline Milestone Ledger (Verified at Checkpoint)
| Era | Scope | Status |
| :--- | :--- | :---: |
| **M0–M6 & V3** | Brand (`Gekka by AEX`, `com.aex.gekka`), 3-Tier Galaxy Camera2 + Extensions, 4-module Clean Arch, shared GLES 3.2 `ShaderSources.kt`, 17 presets, Live-LUT Video, Gallery/Editor, hidden `Mode Pro`, EN/ID, S25U calibration | **DONE** |
| **v3.2–v3.4** | Optical Soul (`17³` `.cube` LUTs, `1/8-res` Halation FBO, silver-halide grain, AgX roll-off, Skin Protection, corner CA), live `144×144` preset thumbs, Selfie Mirror/Screen Flash, `Originals` backup, `Mode Foto`, Face Metering, Video EIS/Torch, `GekkaHaptics` | **DONE** |
| **v3.5–v3.6.1** | A73 5G real-device hardening, 4-style Signature Frame, `140ms` crisp `SoundPool` shutter, `ShareEntryActivity`, Leica hairline slider & frameless `PresetCarousel` pruning (`ADR-028`) | **DONE** |
| **v3.7–v3.8** | Hardware-honest Video quality, Pause/Resume + live-LUT Video Snapshot, `Suara Mic` toggle, Gallery Frame Grab, AE/AF Lock, Video `0/3/10s` Timer, Paused Flip, lossless `VideoTrimmer` & `Cermin` Crop Flip (`ADR-030`) | **DONE** |
| **v1.0.0** | 35-issue deep hardening (`ADR-031`), Gecko-Iris Aperture icon (`ADR-032`), 35-item newbie UX sweep (`ADR-033`), 21-bug E2E regression fix (`ADR-034`), optional `.jks` signing, `README`/`CHANGELOG`/CI | **DONE** |

## Active Backlog / Next Focus
- **Release**: Ready for user `.jks` keystore creation (`docs/ops/RELEASE_GUIDE.md`) and `v1.0.0` signed APK/AAB build or tag release.
- **Next Enhancements (12 Pooled)**: Non-root S25U hardware/computational backlog (`LONG EXP`, Extreme Zoom, `RAW Organik`, Auto-Macro & Pro Aids, Cinema Video, ZSL & `AEB HDR`, Ultra HDR Gainmap, Horizon Lock, 120/240fps, Low-Light+Torch, WB+Gray-Card, Custom LUT) -> [ROADMAP.md](./ROADMAP.md).

## Recent Changelog (FIFO Cap: Max 10 Entries — Older History in `git log`)
- **2027-01-01**: Phase 4 (`refactor/decompose-god-classes`): decomposed `GekkaViewfinderSurface`, `CameraEngine`, `CameraViewModel`, `GalleryEditorViewModel`, `CameraScreen`; sliced `CameraUiState`; `SavedStateHandle`, `onTrimMemory()`, `PredictiveBackHandler`.
- **2027-01-01**: Phase 3 (`refactor/modern-libraries`): `kotlinx.serialization`, Media3 (`ExoPlayer`+`Transformer`), offline Coil 3, `GekkaIcons`, `collectAsStateWithLifecycle`, `derivedStateOf`, `ImmutableList`/`@Stable`, `profileinstaller`, Turbine.
- **2027-01-01**: Phase 2 (refactor/error-handling-logging): Timber+LeakCanary+StrictMode (debug), SafeCatch CancellationException guard, logged 90+ silent catches, PermissionStateHelper DataStore migration, fixed !! & Thread.sleep.
- **2027-01-01**: refactor(di): migrated to Dagger Hilt 2.61 + KSP 2.3.16 per-module DI, injected coroutine dispatchers, converted ViewModels to @HiltViewModel/@AssistedInject, deleted GekkaAppContainer, ADR-037 & 4-phase ROADMAP
- **2027-01-01**: Shipped **RAW Organik (ADR-036)**: Mode Foto Organik (RAW_SENSOR 1/3/5-frame ISO/thermal burst + GLES 3.2 Malvar-He-Cutler & chroma-only denoise -> ShaderSources.kt JPEG), silent JPEG fallback, shutter ring & Lab DCIM/Gekka/RAW .DNG.
- **2027-01-01**: Upgraded **Token-Efficient Workflow v2 (`ADR-035`)**: Direct-only `--for`, `max_bytes` caps, `outline.sh` (`>400 L` w/ `"""` skip), `verify.sh` (SARIF 0-warn gate), `--brief` & `--append-progress`.
- **2026-12-31**: Completed **21-bug E2E regression fix (`ADR-034`)**: `GekkaWindowInsets`, dialog height fix, conflated Editor pump + `isNeutralIdentity` fast-path, `VideoTrimSheet` drag/scrubber fixes, `nudgeFrameDrain` & `CameraEngine` race fixes.
- **2026-12-31**: Completed **35-item newbie UI/UX sweep (`ADR-033`)**: persisted permission state, honest Video Mic & `Interrupted` MP4 save, `bottomHudInsetDp` framing, `Adjust` preset-switch preservation, pause-on-drag trim, `48dp` sliders.
- **2026-12-31**: Upgraded **Adaptive Gecko-Iris Aperture Lens icon (`ADR-032`)**: high-DPI `mipmap-*` foreground WebPs (`62dp` safe halo), satin obsidian gradient background, 6-blade monochrome & SplashScreen wiring.
- **2026-12-31**: Completed **`v1.0.0` Deep Hardening & Release Prep (`ADR-031`)**: 35 GL/Camera2/OOM/security fixes, explicit GPS EXIF strip, `versionCode=1`, optional `.jks` signing, `README`/`CHANGELOG`/CI (`0/0/0` Lint, `4.5MB` R8 APK).
