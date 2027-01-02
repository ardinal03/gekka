---
id: ops/roadmap
axis: ops
modules: [domain, data, engine, app]
applies_to:
  - "docs/ops/ROADMAP.md"
depends_on:
  - ops/progress
max_lines: 100
max_bytes: 7500
---
# Gekka Next Enhancement Roadmap (Non-Root S25 Ultra Pool)

- **Target**: Non-root Samsung Galaxy S25 Ultra (`SM-S938B`, Android 15 / API 35, Camera2 + GLES 3.2 + MediaCodec) with graceful runtime-probed fallback on Galaxy S22–S25/Z & Standard Android.
- **Explicit Drops / Deferrals**: 3rd-party 50MP/200MP RAW (locked by Samsung firmware; Camera2 caps at 12.5MP binned `RAW_SENSOR`), gimmicks (Double Exposure, Roll Film), Dual-Lens Concurrent, Hyperlapse.
- **Zero-Clutter UX Rule**: Pro/experimental controls live strictly in `Settings > Lanjutan & Lab` or `Mode Pro`; newbie-safe automation (`Auto-Macro 0.6x`, `ZSL Ring-Buffer`, `USB-C/BT Mic` auto-detect, `Low-Light Boost`, `Ultra HDR` transparent gainmap) runs silently with zero viewfinder clutter.

## Pooled Enhancements (`Status: POOLED`)

| # | Feature | Technical Scope & Architecture | Placement |
| :-: | :--- | :--- | :--- |
| 1 | **`LONG EXP` Mode** | 3rd `BottomModeRow` tab (`FOTO · VIDEO · LONG EXP`), GLES 3.2 `1920×1440` ping-pong FBO live accumulation (`Jejak Cahaya` max-blend + `Air Halus` running mean), `2d/4d/8d/∞(60d)` duration + progress ring, cancel (`×`), AE/AWB lock, gentle shake warning, auto-save via `BackgroundDevelopQueue`. | 3rd Mode Tab |
| 2 | **Non-Root Extreme Zoom** | AlmaZoom-style photo-only hardware-first zoom + 60fps GLES `texMatrix` digital extension (`100x` default / `1000x` Lab toggle on periscope; adaptive cap on non-periscope), zero-copy `>=20x` top-left Mini-Map PiP (1-tap reset), Tap-AF remap, `2048px` smart crop + adaptive sharpen. | Seamless `FOTO` / `1000x` Lab |
| 3 | **`RAW Organik` Pipeline (DONE)** | 12.5MP `RAW_SENSOR` bypassing Samsung ISP oversharpening; adaptive `1/3/5`-frame GLES 3.2 ghost-reject merge, Malvar-He-Cutler demosaic & chroma-only denoise -> `ShaderSources.kt` JPEG, plus optional `.DNG` save (`DCIM/Gekka/RAW/`, default OFF). | `Mode Foto: Organik` / `.DNG` Lab |
| 4 | **Auto-Macro & Pro Optical Aids** | Automatic zero-clutter `0.6x` AF Auto-Macro switch (1-tap dismiss) for all users; GPU Focus Peaking (Sobel), 2x–4x Focus Loupe, Zebra (`>95%`), Live Histogram, and 5-slice Focus Bracketing + GLES 3.2 Laplacian Focus Stack. | Auto-Macro Silent / Aids `Mode Pro` & Lab |
| 5 | **Cinema Video Engine** | HEVC (H.265) + 10-bit `HLG10` HDR (API 33+ `DynamicRangeProfiles` + EGL14 `BT2020_HLG` + live LUT); `24fps` CFR + 180° Shutter Angle; auto-detect USB-C/BT external mic (`AudioDeviceInfo`) + Mode Pro/external-mic Live dB VU Meter. | `Settings`/Lab & `Mode Pro`; Mic Silent |
| 6 | **ZSL Ring-Buffer & `AEB HDR`** | Automatic `CONTROL_ENABLE_ZSL` 4–6 frame ring buffer + Laplacian sharpest-frame pick in standard `FOTO` (Flash/Extensions off, RAM/Thermal guarded); 3-frame `-2/0/+2 EV` `captureBurst()` + GLES 3.2 Mertens HDR fusion. | ZSL Silent / AEB `Mode Pro` & Lab |
| 7 | **Ultra HDR Photo (`Gainmap`)** | API 34+ standard SDR JPEG + embedded `android.graphics.Gainmap` (`JPEG_R`) so film highlights glow on S25U OLED while staying 100% backward-compatible with SDR viewers. | `Settings`/Lab (default-safe) |
| 8 | **Gyro Horizon Lock** | `Sensor.TYPE_ROTATION_VECTOR` + GLES 3.2 real-time inverse-roll horizon leveling for rock-steady video. | Video `Settings` / `Mode Pro` |
| 9 | **120/240fps High-Speed Slow-Mo** | Camera2 `CameraConstrainedHighSpeedCaptureSession` hardware streams (`1080p@120/240fps` & `4K@120fps` on S25U, runtime-probed). | Video FPS Selector / Lab |
| 10 | **Low-Light Boost + Torch Dimmer** | API 35 `CONTROL_AE_MODE_ON_LOW_LIGHT_BOOST_BRIGHTNESS_PRIORITY` for bright zero-lag night viewfinder + API 33 `turnOnTorchWithStrengthLevel` 5-level hardware LED brightness control. | Low-Light Silent / Torch Stepper |
| 11 | **Manual WB Kelvin + Tint & Gray-Card** | Camera2 `RggbChannelVector` manual Kelvin (`2000K–10000K`) + Tint + 1-tap eyedropper gray-card WB calibration for accurate skin tones & film looks. | `Mode Pro` |
| 12 | **Custom `.cube` 3D LUT Import** | Offline import of user `.cube` (`17³`/`33³`) 3D LUTs directly into Gekka's live viewfinder, video & Editor GLES 3.2 pipeline. | `Settings > Lanjutan & Lab` |

## Codebase Refactor & Modernization Phases (Multi-Activity Preserved)

| Phase | Branch | Scope & Standard Libraries | Status |
| :---: | :--- | :--- | :--- |
| 1 | `refactor/hilt-di` | Dagger Hilt 2.61 + KSP 2.3.16 per-module DI, `@IoDispatcher`/`@DefaultDispatcher`/`@MainDispatcher`, `@HiltViewModel` & ports | **DONE** |
| 2 | `refactor/error-handling-logging` | Fix 90+ silent `catch` blocks + `CancellationException` rethrow (`SafeCatch`), `Timber`, `LeakCanary`, `StrictMode`, `PermissionStateHelper` DataStore, fix `!!` & `Thread.sleep` | **DONE** |
| 3 | `refactor/modern-libraries` | `kotlinx.serialization` (replace Gson + broad R8 keep), `Coil 3`, `Media3` (`ExoPlayer` + `Transformer`), `collectAsStateWithLifecycle` + `derivedStateOf`, `kotlinx.collections.immutable` + `@Immutable`/`@Stable`, `Turbine`, `profileinstaller`, drop `material-icons-extended` | **DONE** |
| 4 | `refactor/decompose-god-classes` | Decompose `CameraEngine`, `CameraViewModel`, `GalleryEditorViewModel`, `CameraScreen`, `GekkaViewfinderSurface`, slice `CameraUiState`, `SavedStateHandle` (process death), `onTrimMemory()` cache eviction & predictive back | **DONE** |
| 5 | `refactor/testing-static-analysis` | Test hygiene (`runBlocking` -> `runTest` + `StandardTestDispatcher`), Compose UI / Hilt `androidTest`, module coverage, `Detekt`, `ktlint`, `.editorconfig` & `app/lint.xml` | **DONE** |
