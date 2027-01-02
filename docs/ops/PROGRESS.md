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
- **Last Updated**: 2027-01-02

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
- **2027-01-02**: Resolved 213/216 Android Studio inspection findings across :domain/:data/:engine/:app (dead code, Duration delays, currentCoroutineContext, Kotlin 2.5 syntax, Robolectric 4.19, test-fake suppressions); verify.sh --full GREEN
- **2027-01-02**: Batch 5 hardening: Coil 3 video URI migration, GekkaMedia3GlEffect trim parity, Editor SRP split, ExoPlayer ON_STOP release, gesture fixes, R8 dry-run green
- **2027-01-02**: Cleaned 10 :domain inspection findings (BackgroundDevelopQueue, PhotoSceneBoostPolicy, SliderMapper, Pair destructuring, dead symbols SETTINGS_DATASTORE_FILE/saveDirect/CaptureGradedPhotoUseCase) and synced domain docs.
- **2027-01-02**: Batch 4 hardening (slices 20-25, 03-01, 26-01): PermissionStateStore migration, ProcessLifecycleOwner hardware teardown, ShareUriValidator, LocalContentColor typography, Settings guards & Robolectric tests; verify.sh --full GREEN
- **2027-01-02**: Batch 3 (:engine) hardened: DI/R8, Camera2 HAL (CAM-01..10), GLES 3.2 + GekkaMedia3GlEffect, LiveLutVideoRecorder (GLV-01..10), 6 test suites, verify --full PASS.
- **2027-01-02**: Hardening Batch 2 (:data 13-15 & DATA-01..07): suspend+Mutex PresetRepository, corrupt JSON quarantine, 20MB BoundedLutCache, PermissionStateDataStore, main-looper VideoTrimmer cancel & IS_PENDING cleanup.
- **2027-01-02**: Hardening Batch 1 (:domain 04-12): SafeCatch Error safety, BackgroundDevelopQueue+Turbine, CubeLutParser DoS caps, ImmutableList/Set, repo contracts, VideoRecordingUseCases cleanup; verify.sh --full GREEN
- **2027-01-02**: Hardening Batch 0: added wajib libs, scaffolded :baselineprofile, enabled app/domain warningsAsErrors + app lint + R8 Timber strip + wrapper sha256; verify --full PASS.
- **2027-01-02**: Audit docs 30-33 added (hardening roadmap, wajib library spec, test matrix, 224-finding tracker) & linked in 00-INDEX
- **2027-01-02**: Disabled explicitApi() in :data and :engine, stripped redundant public modifiers across 16 Kotlin files, updated horizontal docs, and verified with verify.sh --full.
