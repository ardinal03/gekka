<div align="center">

<p align="center">
  <img src="site/assets/readme-banner.png" alt="Gekka — Pro Engine, Point-and-Shoot Simplicity" width="100%" />
</p>

**Pro Engine, Point-and-Shoot Simplicity — a 100% offline native Android film &amp; digicam camera preset studio calibrated for Samsung Galaxy S25 Ultra and Galaxy Flagships.**

[![Website](https://img.shields.io/badge/Website-Live%20Showcase%20v1.0.0-E5A93B?logo=googlechrome&logoColor=black)](https://ardinal03.github.io/gekka/)
[![Obtainium](https://img.shields.io/badge/Get%20it%20on-Obtainium-8B5CF6?logo=android&logoColor=white)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/ardinal03/gekka)
[![Android](https://img.shields.io/badge/Android-12%2B%20(API%2031%2B)-3DDC84?logo=android&logoColor=black)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin%20%2B-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Engine](https://img.shields.io/badge/Engine-Camera2%20%2B%20OpenGL%20ES%203.2-F59E0B)](docs/horizontal/engine-layer.md)
[![Privacy](https://img.shields.io/badge/Privacy-100%25%20Offline%20%C2%B7%20Zero%20GPS-10B981)](SECURITY.md)
[![CI](https://github.com/ardinal03/gekka/actions/workflows/ci.yml/badge.svg)](https://github.com/ardinal03/gekka/actions/workflows/ci.yml)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-E5A93B.svg)](LICENSE)

</div>

---

**Gekka** (*by AEX*) is built specifically for everyday shooters who know nothing about camera settings yet want effortless, authentic film &amp; editorial results straight out of the shutter. Under its zero-pill AMOLED Leica/Hasselblad-inspired surface runs a single-source **OpenGL ES 3.2** color engine with **17 bundled `17³` `.cube` 3D Film LUTs**, multi-pass optical Halation, organic 2-octave silver-halide grain, and adaptive **Camera2 HAL** calibration — **100% offline** with zero `INTERNET` permission, zero broad storage permissions, and guaranteed GPS EXIF stripping.

> 🌐 **Explore the interactive Gekka `v1.0.0` showcase &amp; 17-preset film catalog:** [https://ardinal03.github.io/gekka/](https://ardinal03.github.io/gekka/)

---

## ✨ Highlights

### 🎞️ 17 Curated Film &amp; Digicam Presets + Bundled `17³` `.cube` 3D LUTs
Every built-in look pairs a precision bundled `17³` `.cube` LUT (`0ms` RAM-cached switch) with tailored optical glow character (`EMULSION_RED` CineStill halation, `PRO_MIST`, `GOLDEN_BLOOM`, `NEON_MIST`), AgX filmic highlight roll-off, post-LUT skin-tone protection, and organic silver-halide grain.

<details>
  <summary><strong>Explore all 17 bundled film &amp; digicam presets</strong> (★ Daily Picks, Analog, 2000s Digicam, Modern)</summary>
  <br />

| # | Preset | Tab | Pick | Ideal Situation | Default Optical FX |
| :-: | :--- | :--- | :-: | :--- | :--- |
| 1 | **Gold 200** | Analog | ★ | Golden warmth; effortless for sunset &amp; portraits | Grain: Soft |
| 2 | **Superia 400** | Analog | — | Crisp emerald shadows; great for streets &amp; overcast | Grain: Soft |
| 3 | **Cine 800T** | Analog | ★ | Tungsten night cinema with red-orange halation | Grain: Soft · Glow: ON |
| 4 | **Koda 64** | Analog | — | Classic bold slide color for harsh sunlight &amp; architecture | Clean Optics |
| 5 | **Velvia 50** | Analog | — | Vivid dramatic saturation for landscapes &amp; skies | Clean Optics |
| 6 | **HP5 400 (B&amp;W)** | Analog | — | Soft classic monochrome for candid expressions | Grain: Soft |
| 7 | **Tri-X 400 (B&amp;W)** | Analog | — | Punchy high-contrast B&amp;W for bold shadow play | Grain: Coarse |
| 8 | **Cyber 2004** | 2000s | ★ | Early-2000s CCD digicam vibe for hangouts | Grain: Soft · Date: ON |
| 9 | **FinePix Chrome** | 2000s | — | Bright retro pop for cafes &amp; colorful subjects | Date: ON |
| 10 | **DV Cam 2001** | 2000s | — | Nostalgic camcorder grain, dreamy glow &amp; quartz date | Grain: Coarse · Glow · Date |
| 11 | **DSLR Classic** | 2000s | — | Natural 2000s full-frame skin tones for portraits | Clean Optics |
| 12 | **Party Flash** | 2000s | — | Night point-and-shoot flash look (prompts flash ON) | Grain: Soft · Glow · Date |
| 13 | **Cinema 2383** | Modern | ★ | Theatrical 2383 print emulation with clean skin tones | Grain: Soft |
| 14 | **Docu Neutral** | Modern | ★ | Honest editorial color for travel &amp; food | Clean Optics |
| 15 | **Editorial Matte** | Modern | — | Soft magazine matte with Pro-Mist bloom | Glow: ON |
| 16 | **Neon Night** | Modern | — | Indigo-violet glow crafted for night cityscapes | Glow: ON |
| 17 | **Leica Mono (B&amp;W)** | Modern | — | Razor-clean architectural monochrome | Clean Optics |

> Plus **Custom Preset saving** (with mood-prefilled names) and **`.cube` 3D LUT import** tucked cleanly inside `Settings > Advanced & Lab`.

</details>

### 📷 Complete Photo Mode (`100%`)
- **Adaptive Multi-Lens Vertical Zoom Rail**: Runtime-probed lenses (`0.6x · 1x · 1.5x Street · 3x · 5x · 10x · Selfie`) with tactile X-axis haptic tick ruler.
- **5 Classic Aspect Ratios**: `4:3`, `3:2`, `1:1`, `9:16`, and `Full` synced pixel-for-pixel to GPU `glViewport` with zero shutter shift.
- **Effortless Framing &amp; Anti-Fail Optics**: Tap-AF + 1:1 vertical Sun EV rail, **Long-Press AE/AF Lock**, invisible backlit Face Metering, optical Horizon Waterpass (`0°` haptic snap), S25U Night/Portrait Extensions (`Mode Foto`), warm Selfie Screen Flash, Selfie Mirror, opt-in `DCIM/Gekka/Originals` clean backup, `EDGE_MODE_OFF` anti-oversharpening, `-0.3 EV` daylight balance, and bilingual Smart Hints.
- **Optical FX, 4 Signature Frames &amp; Hidden Mode Pro**: Layered retro quartz-LED Date Stamp (`'26 12 31`), 1-tap Signature Frames (`White · Black · Polaroid · 35mm Film`), crisp `140ms` optical shutter sound, and opt-in **Mode Pro** (`ISO / SS / MF / WB` with automatic Extension bypass) inside `Settings > Advanced & Lab`.

### 🎬 Complete 4K 60fps Live-LUT Video Mode (`100%`)
- **Zero Post-Render Wait**: Real-time GLSL 3D LUT grading baked directly into `4K / 1080p` (`30 / 60fps`) MP4 files with hardware-honest encoder probing.
- **Full Creator Controls**: Fused OIS+EIS `PREVIEW_STABILIZATION`, 1-tap rear Torch LED (also mid-REC), `0/3/10s` Countdown Timer, **Pause &amp; Resume**, **Flip Front ↔ Back while Paused**, **1-tap Live-LUT Snapshot** mid-REC, 1-tap `Mic` mute toggle, mid-REC live preset switching, double-Back accidental-stop guard, and `mirrorFrontCamera` MP4 parity.

### 🖼️ Gallery, Re-Preset Photo Editor &amp; Lossless Video Trim
- **Circular Reveal `DCIM/Gekka` Gallery**: Inline `TextureView` video playback with silent auto-play loop, 1-tap **4K Video Frame Grab**, and **Lossless `&lt;0.5s` Video Trim + Mute** (`MediaExtractor` / `MediaMuxer`).
- **Non-Destructive Photo Editor (`EditorActivity`)**: 100% identical GLSL shader math to live Camera, 4 tabs (`Preset · Adjust · Effects · Crop` with `Rotate 90°`, D4 `Mirror` flip, zero-black-corner `Straighten`, 30-step Undo/Redo, 120Hz `ASLI | EDIT` split-wipe), plus zero-permission external **Share** (`image/*` &amp; `video/*`), System Photo Picker, and 2 Home Screen shortcuts (`Edit Photo`, `Record Video`).

---

## 📱 3-Tier Galaxy Hardware Support

| Tier | Devices | Calibrated Experience |
| :--- | :--- | :--- |
| **Tier 1 (Hero)** | **Samsung Galaxy S25 Ultra** (`SM-S938*`) | Full 6-lens rail (`0.6x–10x`), `4K 60fps` Live-LUT, Camera2 Night/Portrait Extensions, `PREVIEW_STABILIZATION`, X-axis linear haptics |
| **Tier 2 (Verified)** | Samsung Galaxy S22–S25, Z Fold &amp; Z Flip | Adaptive runtime lens discovery, hardware-probed video qualities, Camera2 Extensions &amp; OIS/EIS |
| **Tier 3 (Standard)** | Any Android 12+ (`API 31+`) Camera2 + GLES 3.2 device | Clean Standard Mode with hardware-honest lens, flash, stabilization &amp; encoder probing |

---

## 📦 Installation

### Option A — Signed APK (GitHub Releases)
1. Download `gekka-v1.0.0-release.apk` and `SHA256SUMS.txt` from [GitHub Releases](https://github.com/ardinal03/gekka/releases/latest).
2. Verify integrity:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
3. Install the APK on any Android 12+ (`API 31+`) device.

### Option B — Automatic Updates via Obtainium
Tap the badge above or add `https://github.com/ardinal03/gekka` in **Obtainium** to receive signed releases automatically.

---

## 🔒 Privacy &amp; Permissions Guarantee

| Permission | Usage | Optional? |
| :--- | :--- | :---: |
| `CAMERA` | Live Camera2 viewfinder, photo capture &amp; video capture | Required |
| `RECORD_AUDIO` | Video soundtrack recording (records clean silent MP4 if denied/muted) | Optional |
| `VIBRATE` | Subtle mechanical haptics on shutter, zoom ruler &amp; horizon snap | Standard |

- **Zero `INTERNET`** or `ACCESS_NETWORK_STATE` permissions — 100% offline by design.
- **Zero `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO`** broad storage scans — uses Android System Photo Picker (`PickVisualMedia`) and scoped `DCIM/Gekka` MediaStore.
- **Automatic GPS EXIF Stripping** on every captured and exported JPEG (`EXIF Software = Gekka`).

See [SECURITY.md](SECURITY.md) for the full privacy &amp; threat model.

---

## 🏗️ Architecture (4-Module Clean Architecture)

```text
├── domain/        # Pure Kotlin JVM: models, policies, .cube LUT & crop math, Use Cases, gateway ports
├── data/          # DataStore, atomic JSON catalog, DCIM/Gekka MediaStore, GPS stripper, VideoTrimmer
├── engine/        # Camera2 HAL, Extensions, GLES 3.2 shaders/Halation FBO, LiveLutVideoRecorder, PCM shutter
├── app/           # Jetpack Compose zero-pill UI, Activities, ViewModels, manual DI (GekkaAppContainer), EN/ID
├── site/          # Static GitHub Pages showcase website (https://ardinal03.github.io/gekka/)
├── fastlane/      # Bilingual (en-US / id) F-Droid / IzzyOnDroid / Play Store metadata
├── AGENTS.md      # AI-agent context router, SRP invariants & build/verify gates
└── docs/          # Context-aware Vertical × Horizontal architecture slices & module maps
```

---

## 🛠️ Local Development &amp; Verification

**Requirements:** JDK 21, Android SDK (`compileSdk 37`, `minSdk 31`), Gradle Wrapper (`./gradlew`).

```bash
# Run all 4-module unit tests + 0-warning Android Lint gate
./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :engine:lintDebug :app:lintDebug --no-daemon

# Validate context-aware docs (frontmatter, line budgets, links, FIFO cap)
bash .agents/skills/token-efficient-dev/scripts/check_docs.sh

# Build R8 Release APK & Google Play AAB (auto-signs when keystore.properties is present)
./gradlew :app:assembleRelease :app:bundleRelease --no-daemon
```

See [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/ops/RELEASE_GUIDE.md](docs/ops/RELEASE_GUIDE.md) for keystore signing &amp; CI/CD details.

---

## 🩺 Troubleshooting

- **Microphone shows "No Access" in Video Quick Tray:** Tap the `Mic` tile inside the Video Quick Tray to grant `RECORD_AUDIO` (or open App Settings if permanently denied). Gekka records clean silent video automatically whenever mic access is off.
- **4K 60fps option is hidden on my device:** Gekka probes your hardware AVC encoder via `MediaCodecList` at runtime and hides frame rates/resolutions your SoC cannot sustain cleanly.
- **Filing a bug report:** Use our structured [Bug Report template](.github/ISSUE_TEMPLATE/bug_report.yml) with your exact device model, Android/One UI version, and active preset/lens.

---

## 📚 Documentation

See also [CHANGELOG.md](CHANGELOG.md), [SECURITY.md](SECURITY.md), and [CONTRIBUTING.md](CONTRIBUTING.md).

| Document | Description |
| :--- | :--- |
| [docs/INDEX.md](docs/INDEX.md) | Context-aware router across all Vertical, Horizontal, Map, and Ops docs |
| [docs/horizontal/architecture.md](docs/horizontal/architecture.md) | 4-module Clean Architecture, 3-Tier Galaxy support &amp; product non-goals |
| [docs/horizontal/engine-layer.md](docs/horizontal/engine-layer.md) | Camera2 HAL, Extensions, GLSL ES 3.00 28-uniform contract &amp; `LiveLutVideoRecorder` |
| [docs/vertical/camera-capture.md](docs/vertical/camera-capture.md) | Viewfinder gestures, multi-lens rail, AE/AF Lock, Face Metering &amp; Background Develop |
| [docs/vertical/presets-optical-fx.md](docs/vertical/presets-optical-fx.md) | 17 bundled `.cube` LUTs, human sliders, Optical FX &amp; custom presets |
| [docs/vertical/video-recording.md](docs/vertical/video-recording.md) | 4K/1080p Live-LUT video, Pause/Flip/Snapshot, Torch &amp; lossless Trim |
| [docs/vertical/gallery-photo-editor.md](docs/vertical/gallery-photo-editor.md) | Circular reveal Gallery, Re-Preset Studio, Crop/Straighten &amp; external Share |
| [docs/ops/RELEASE_GUIDE.md](docs/ops/RELEASE_GUIDE.md) | Keystore signing (`.jks`), GitHub Actions CI/CD secrets &amp; Play Console checklist |

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) file for details.
