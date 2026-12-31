# Gekka — by AEX

> **Pro Engine, Point-and-Shoot Simplicity** — Offline native Android film & digicam camera preset app calibrated for **Samsung Galaxy S25 Ultra** and **Galaxy Flagships**, with graceful support on Android 12+ (`minSdk 31`).

**Package ID:** `com.aex.gekka` · **Version:** `1.0.0` · **Album:** `DCIM/Gekka` · **100% Offline & Zero Trackers**

---

## Highlights

- **17 Curated Film & Digicam Presets + Bundled `17³` `.cube` 3D LUTs** — Analog (`Gold 200`, `Superia 400`, `Cine 800T`, `Koda 64`, `Velvia 50`, `HP5 400`, `Tri-X 400`), 2000s (`Cyber 2004`, `FinePix Chrome`, `DV Cam 2001`, `DSLR Classic`, `Party Flash`), and Modern (`Cinema 2383`, `Docu Neutral`, `Editorial Matte`, `Neon Night`, `Leica Mono`), plus Custom Preset saving & `.cube` import (`Settings > Advanced & Lab`).
- **Shared OpenGL ES 3.2 Optical Pipeline** — Viewfinder, ~12MP still capture, live-LUT 4K/1080p video recording, and the Gallery Re-Preset Editor share identical GLSL ES 3.00 math: AgX filmic highlight roll-off, post-LUT skin-tone protection, `1/8-res` multi-pass Halation/Pro-Mist glow FBO, 2-octave organic silver-halide grain, vintage outer-corner lateral CA, and `cos⁴` vignette.
- **Complete Photo Mode (`100%`)** — Adaptive 3-Tier multi-lens rail (`0.6x · 1x · 1.5x Street · 3x · 5x · 10x · Selfie`), 5 classic ratios (`4:3 · 3:2 · 1:1 · 16:9 · Full`), Tap-AF + Sun EV rail, **Long-press AE/AF Lock**, invisible backlit Face Metering, optical Waterpass with calibrated haptics, S25U Night/Portrait Extensions (`Mode Foto`), warm Selfie Screen Flash, Selfie Mirror, opt-in `Originals` backup, 4 Signature Frames, retro quartz-LED Date Stamp, and hidden `Mode Pro` (`ISO / SS / MF / WB`).
- **Complete Video Mode (`100%`)** — Hardware-honest `4K / 1080p` (`30 / 60fps`) Live-LUT MP4 recording, fused OIS+EIS Preview Stabilization, 1-tap Torch LED, `0/3/10s` Countdown Timer, **Pause & Resume**, **Flip Front ↔ Back while Paused**, **1-tap Live-LUT Snapshot** mid-REC, `Suara Mic` mute toggle, mid-REC live preset switching, and `mirrorFrontCamera` parity.
- **Gallery, Re-Preset Photo Editor & Lossless Video Trim** — Circular thumbnail morph gallery (`DCIM/Gekka`), 1-tap **4K Video Frame Grab**, **Lossless `<0.5s` Video Trim + Mute** (`MediaExtractor`/`MediaMuxer`), non-destructive Photo Editor (`Preset · Atur · Efek · Potong` with `Putar 90°`, D4 `Cermin` flip, zero-black-corner Straighten, 30-step Undo/Redo, 120Hz split-wipe), plus zero-permission external Share (`image/*` & `video/*`) and System Photo/Video Picker.
- **Strict Offline Privacy** — Zero `INTERNET` permission, zero broad storage permissions (`READ_MEDIA_*`), zero analytics/crash SDKs, and automatic GPS EXIF stripping on every saved photo.

---

## 3-Tier Hardware Support

| Tier | Devices | Experience |
| :--- | :--- | :--- |
| **Tier 1 (Hero)** | Samsung Galaxy S25 Ultra (`SM-S938*`) | Full 6-lens rail (`0.6x–10x`), `4K 60fps` Live-LUT, Camera2 Night/Portrait Extensions, `PREVIEW_STABILIZATION`, X-axis linear haptics |
| **Tier 2 (Verified)** | Samsung Galaxy S22–S25, Z Fold & Z Flip | Adaptive runtime lens discovery, hardware-probed video qualities, Extensions & OIS/EIS |
| **Tier 3 (Standard)** | Any Android 12+ (`API 31+`) Camera2 + GLES 3.2 device | Clean Standard Mode with hardware-honest lens & encoder probing |

---

## Architecture (4-Module Clean Architecture)

```text
:domain  (Pure Kotlin JVM — models, policies, LUT/crop math, Use Cases, gateway/repo ports)
   ▲           ▲
:data      :engine
(DataStore, (Camera2 HAL, Extensions, GLES 3.2 shaders/FBO,
 Gson JSON,  MediaRecorder, ThermalMonitor, Shutter Sound)
 MediaStore,
 VideoTrimmer)
   ▲           ▲
   └─────┬─────┘
       :app  (Jetpack Compose UI, Activities, ViewModels, Manual DI GekkaAppContainer)
```

For full context-aware architecture, slice contracts, and module maps, start at [docs/INDEX.md](docs/INDEX.md).

---

## Local Development & Verification

**Requirements:** JDK 21, Android SDK (`compileSdk 37`, `minSdk 31`), Gradle Wrapper (`./gradlew`).

- **Run all 4-module unit tests + Android Lint (`0` warnings gate):**
  ```bash
  ./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :engine:lintDebug :app:lintDebug
  ```
- **Validate documentation integrity:**
  ```bash
  bash .agents/skills/token-efficient-dev/scripts/check_docs.sh
  ```
- **Build Debug APK:**
  ```bash
  ./gradlew :app:assembleDebug
  ```
- **Build R8 Release APK & Play Store AAB:**
  ```bash
  ./gradlew :app:assembleRelease :app:bundleRelease
  ```

---

## Release Signing (`.jks`) & CI/CD

Release signing is pre-wired in `app/build.gradle.kts` and safely optional until you generate your `.jks` upload keystore:

1. Copy `keystore.properties.example` to `keystore.properties` (gitignored).
2. Generate your keystore and fill in credentials — see the complete step-by-step instructions in [docs/ops/RELEASE_GUIDE.md](docs/ops/RELEASE_GUIDE.md).
3. GitHub Actions workflows are ready under `.github/workflows/`:
   - **`ci.yml`** — runs 4-module unit tests, `0`-warning SARIF Android Lint, `check_docs.sh`, and Debug + R8 Release build checks on every push/PR to `main`.
   - **`release.yml`** — triggered on `v*` tags (e.g. `v1.0.0`) or manual dispatch to build signed Release APK + AAB + R8 mapping artifacts and publish a GitHub Release.

---

## License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) for details.
