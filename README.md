<div align="center">

<p align="center">
  <img src="site/assets/readme-banner.png" alt="Gekka - Offline Samsung Galaxy S25 Ultra Film and Digicam 3D LUT Camera Studio" width="100%" />
</p>

**Offline film & digicam camera app calibrated for Samsung Galaxy S25 Ultra and Galaxy flagships — 17 bundled 3D LUTs, 4K 60fps Live-LUT video, zero cloud bloat.**

[![Website](https://img.shields.io/badge/Showcase-v1.0.0-E5A93B?style=flat)](https://ardinal03.github.io/gekka/)
[![Obtainium](https://img.shields.io/badge/Android-Obtainium-8B5CF6?style=flat)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/ardinal03/gekka)
[![Platform](https://img.shields.io/badge/Platform-Android%2012%2B%20(API%2031%2B)-3DDC84?style=flat)](https://developer.android.com/)
[![Stack](https://img.shields.io/badge/Stack-Kotlin%20%C2%B7%20Camera2%20%C2%B7%20OpenGL%20ES%203.2-F59E0B?style=flat)](docs/horizontal/engine-layer.md)
[![CI](https://github.com/ardinal03/gekka/actions/workflows/ci.yml/badge.svg)](https://github.com/ardinal03/gekka/actions/workflows/ci.yml)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-E5A93B?style=flat)](LICENSE)

</div>

---

**Gekka** is a 100% offline **Samsung Galaxy S25 Ultra** and Android camera app for people who want film and early-2000s digicam looks straight out of the shutter without babysitting ISO and shutter speed. Underneath a clean AMOLED interface sits a single-source **OpenGL ES 3.2** color pipeline with **17 bundled `17³` `.cube` 3D LUTs**, multi-pass halation, 2-octave silver grain, and adaptive **Camera2 HAL** probing (including full 6-lens `0.6x–10x` rail and 4K 60fps Live-LUT video on S25 Ultra). No `INTERNET` permission, no broad gallery scans, and GPS EXIF tags are stripped automatically.

> Interactive showcase & 17-preset film catalog: [https://ardinal03.github.io/gekka/](https://ardinal03.github.io/gekka/)

---

## Highlights

### 17 Film & Digicam Presets + Bundled `17³` `.cube` 3D LUTs
Each preset pairs a bundled `17³` `.cube` LUT (`0ms` RAM-cached switch) with optical glow (`EMULSION_RED` CineStill halation, `PRO_MIST`, `GOLDEN_BLOOM`, `NEON_MIST`), AgX highlight roll-off, skin-tone protection, and 2-octave film grain.

<details>
  <summary><strong>See all 17 bundled presets</strong> (Daily Picks, Analog, 2000s Digicam, Modern)</summary>
  <br />

| # | Preset | Tab | Pick | Best For | Default Optical FX |
| :-: | :--- | :--- | :-: | :--- | :--- |
| 1 | **Gold 200** | Analog | Daily | Golden warmth for sunset & portraits | Grain: Soft |
| 2 | **Superia 400** | Analog | - | Crisp emerald shadows for streets & overcast days | Grain: Soft |
| 3 | **Cine 800T** | Analog | Daily | Tungsten night cinema with red-orange halation | Grain: Soft · Glow: ON |
| 4 | **Koda 64** | Analog | - | Bold slide color for bright sunlight & architecture | Clean Optics |
| 5 | **Velvia 50** | Analog | - | Vivid saturation for landscapes & skies | Clean Optics |
| 6 | **HP5 400 (B&W)** | Analog | - | Soft classic monochrome for candid shots | Grain: Soft |
| 7 | **Tri-X 400 (B&W)** | Analog | - | High-contrast B&W for dramatic shadows | Grain: Coarse |
| 8 | **Cyber 2004** | 2000s | Daily | Early-2000s CCD digicam look for hangouts | Grain: Soft · Date: ON |
| 9 | **FinePix Chrome** | 2000s | - | Bright retro color for cafes & colorful scenes | Date: ON |
| 10 | **DV Cam 2001** | 2000s | - | Camcorder grain, dreamy glow & quartz date | Grain: Coarse · Glow · Date |
| 11 | **DSLR Classic** | 2000s | - | Natural 2000s full-frame skin tones for portraits | Clean Optics |
| 12 | **Party Flash** | 2000s | - | Night point-and-shoot flash look (prompts flash ON) | Grain: Soft · Glow · Date |
| 13 | **Cinema 2383** | Modern | Daily | Theatrical 2383 print look with clean skin tones | Grain: Soft |
| 14 | **Docu Neutral** | Modern | Daily | Honest editorial color for travel & food | Clean Optics |
| 15 | **Editorial Matte** | Modern | - | Soft matte with Pro-Mist highlight bloom | Glow: ON |
| 16 | **Neon Night** | Modern | - | Indigo-violet glow for night cityscapes | Glow: ON |
| 17 | **Leica Mono (B&W)** | Modern | - | Clean architectural monochrome with deep blacks | Clean Optics |

> Custom preset saving and `.cube` 3D LUT import live in `Settings > Advanced & Lab`.

</details>

### Photo Mode
- **Adaptive Multi-Lens Zoom Rail:** Runtime-probed lenses (`0.6x · 1x · 1.5x Street · 3x · 5x · 10x · Selfie`) with tactile haptic ticks.
- **5 Classic Aspect Ratios:** `4:3`, `3:2`, `1:1`, `9:16`, and `Full` matched pixel-for-pixel to GPU `glViewport`.
- **Reliable Everyday Framing:** Tap-AF + vertical Sun EV rail, Long-Press AE/AF Lock, backlit Face Metering, optical Horizon Waterpass (`0°` haptic snap), Galaxy Night/Portrait Camera2 Extensions, warm Selfie Screen Flash, Selfie Mirror, opt-in `DCIM/Gekka/Originals` clean backup, `EDGE_MODE_OFF` anti-oversharpening, `-0.3 EV` daylight bias, and bilingual Smart Hints.
- **Optical FX, 4 Signature Frames & Optional Mode Pro:** Retro quartz-LED Date Stamp (`'26 12 31`), 1-tap Signature Frames (`White · Black · Polaroid · 35mm Film`), `140ms` optical shutter sound, and opt-in Mode Pro (`ISO / SS / MF / WB`) inside `Settings > Advanced & Lab`.

### 4K 60fps Live-LUT Video Mode
- **Zero Post-Render Wait:** Real-time GLSL 3D LUT grading baked directly into `4K / 1080p` (`30 / 60fps`) MP4 files, using runtime `MediaCodecList` probing so only sustained hardware modes appear.
- **Creator Controls:** Fused OIS+EIS `PREVIEW_STABILIZATION`, 1-tap Torch LED (also mid-REC), `0/3/10s` Countdown Timer, Pause & Resume, Flip Front/Back while paused, 1-tap Live-LUT Snapshot mid-REC, 1-tap Mic mute toggle, mid-REC preset switching, double-Back stop guard, and `mirrorFrontCamera` MP4 parity.

### Gallery, Re-Preset Photo Editor & Lossless Video Trim
- **Scoped `DCIM/Gekka` Gallery:** Inline `TextureView` video playback, 1-tap 4K Video Frame Grab, and lossless `<0.5s` Video Trim + Mute (`MediaExtractor` / `MediaMuxer`).
- **Non-Destructive Photo Editor (`EditorActivity`):** Uses the exact same `ShaderSources.kt` GLSL math as the live camera, with 4 tabs (`Preset · Adjust · Effects · Crop`), `Rotate 90°`, `Mirror` flip, zero-black-corner `Straighten`, 30-step Undo/Redo, 120Hz `ASLI | EDIT` split-wipe, external Share (`image/*` & `video/*`), Android System Photo Picker, and 2 launcher shortcuts (`Edit Photo`, `Record Video`).

---

## 3-Tier Galaxy Hardware Support

| Tier | Devices | Calibrated Experience |
| :--- | :--- | :--- |
| **Tier 1 (Hero)** | **Samsung Galaxy S25 Ultra** (`SM-S938*`) | Full 6-lens rail (`0.6x-10x`), `4K 60fps` Live-LUT, Camera2 Night/Portrait Extensions, `PREVIEW_STABILIZATION`, X-axis linear haptics |
| **Tier 2 (Verified)** | Samsung Galaxy S22-S25, Z Fold & Z Flip | Adaptive runtime lens discovery, hardware-probed video qualities, Camera2 Extensions & OIS/EIS |
| **Tier 3 (Standard)** | Any Android 12+ (`API 31+`) Camera2 + GLES 3.2 device | Clean Standard Mode with hardware-honest lens, flash, stabilization & encoder probing |

---

## Installation

### Option A: Signed APK (GitHub Releases)
1. Download `gekka-v1.0.0-release.apk` and `SHA256SUMS.txt` from [GitHub Releases](https://github.com/ardinal03/gekka/releases/latest).
2. Verify checksum:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
3. Install on any Android 12+ (`API 31+`) device.

### Option B: Automatic Updates via Obtainium
Add `https://github.com/ardinal03/gekka` in **Obtainium** (or use the [one-tap redirect](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/ardinal03/gekka)) to track signed releases automatically.

---

## Privacy & Permissions

| Permission | Usage | Optional? |
| :--- | :--- | :---: |
| `CAMERA` | Live Camera2 viewfinder, photo capture & video capture | Required |
| `RECORD_AUDIO` | Video audio track (records clean silent MP4 if denied or muted) | Optional |
| `VIBRATE` | Subtle mechanical haptics on shutter, zoom ruler & horizon snap | Standard |

- **No `INTERNET` or `ACCESS_NETWORK_STATE` permission:** 100% offline by design.
- **No `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` scans:** uses Android System Photo Picker (`PickVisualMedia`) and scoped `DCIM/Gekka` MediaStore.
- **Automatic GPS EXIF Stripping** on every captured and exported JPEG (`EXIF Software = Gekka`).

See [SECURITY.md](SECURITY.md) for the full privacy and threat model.

---

## Architecture (4-Module Clean Architecture)

```text
├── domain/        # Pure Kotlin JVM: models, policies, .cube LUT & crop math, Use Cases, gateway ports
├── data/          # DataStore, atomic JSON catalog, DCIM/Gekka MediaStore, GPS stripper, VideoTrimmer
├── engine/        # Camera2 HAL, Extensions, GLES 3.2 shaders/Halation FBO, LiveLutVideoRecorder, PCM shutter
├── app/           # Jetpack Compose UI, Activities, ViewModels, manual DI (GekkaAppContainer), EN/ID
├── site/          # Static GitHub Pages showcase (https://ardinal03.github.io/gekka/)
├── fastlane/      # Bilingual (en-US / id) F-Droid / IzzyOnDroid / Play Store metadata
├── AGENTS.md      # Agent context router, SRP invariants & build/verify gates
└── docs/          # Context-aware Vertical x Horizontal architecture slices & module maps
```

---

## Local Development & Verification

**Requirements:** JDK 21, Android SDK (`compileSdk 37`, `minSdk 31`), Gradle Wrapper (`./gradlew`).

```bash
# Run all 4-module unit tests + 0-warning Android Lint gate
./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :engine:lintDebug :app:lintDebug --no-daemon

# Validate context-aware docs (frontmatter, line budgets, links, FIFO cap)
bash .agents/skills/token-efficient-dev/scripts/check_docs.sh

# Build R8 Release APK & Google Play AAB (auto-signs when keystore.properties is present)
./gradlew :app:assembleRelease :app:bundleRelease --no-daemon
```

See [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/ops/RELEASE_GUIDE.md](docs/ops/RELEASE_GUIDE.md) for keystore signing & CI/CD details.

---

## Troubleshooting

- **Microphone shows "No Access" in Video Quick Tray:** Tap `Mic` inside the Video Quick Tray to grant `RECORD_AUDIO`. Gekka records silent video cleanly whenever mic access is off.
- **4K 60fps option is hidden on my device:** Gekka probes your AVC encoder via `MediaCodecList` at runtime and hides modes your SoC cannot sustain reliably.
- **Filing a bug report:** Use the [Bug Report template](.github/ISSUE_TEMPLATE/bug_report.yml) with your device model, Android/One UI version, and active preset/lens.

---

## Documentation

See also [CHANGELOG.md](CHANGELOG.md), [SECURITY.md](SECURITY.md), and [CONTRIBUTING.md](CONTRIBUTING.md).

| Document | Description |
| :--- | :--- |
| [docs/INDEX.md](docs/INDEX.md) | Context-aware router across all Vertical, Horizontal, Map, and Ops docs |
| [docs/horizontal/architecture.md](docs/horizontal/architecture.md) | 4-module Clean Architecture, 3-Tier Galaxy support & product non-goals |
| [docs/horizontal/engine-layer.md](docs/horizontal/engine-layer.md) | Camera2 HAL, Extensions, GLSL ES 3.00 28-uniform contract & `LiveLutVideoRecorder` |
| [docs/vertical/camera-capture.md](docs/vertical/camera-capture.md) | Viewfinder gestures, multi-lens rail, AE/AF Lock, Face Metering & Background Develop |
| [docs/vertical/presets-optical-fx.md](docs/vertical/presets-optical-fx.md) | 17 bundled `.cube` LUTs, human sliders, Optical FX & custom presets |
| [docs/vertical/video-recording.md](docs/vertical/video-recording.md) | 4K/1080p Live-LUT video, Pause/Flip/Snapshot, Torch & lossless Trim |
| [docs/vertical/gallery-photo-editor.md](docs/vertical/gallery-photo-editor.md) | Circular reveal Gallery, Re-Preset Studio, Crop/Straighten & external Share |
| [docs/ops/RELEASE_GUIDE.md](docs/ops/RELEASE_GUIDE.md) | Keystore signing (`.jks`), GitHub Actions CI/CD secrets & Play Console checklist |

---

## Part of the AEX Ecosystem

Small, local-first tools built for daily Android and Ubuntu GNOME workflows under [ardinal03.github.io](https://ardinal03.github.io/) — headlined by **Gekka**. No accounts, no cloud relays, no subscription nags.

| Project | What it does | Stack | Showcase |
|---|---|---|---|
| **Gekka** *(this repo · active development)* | **100% offline film & digicam camera studio with 17 bundled 3D LUTs and 4K 60fps Live-LUT video for Galaxy flagships** | Kotlin · Camera2 · OpenGL ES | [ardinal03.github.io/gekka](https://ardinal03.github.io/gekka/) |
| **[AEXDeck](https://github.com/ardinal03/aexdeck)** | Turn an Android phone/tablet into a LAN control deck for Ubuntu GNOME | Go · Kotlin · GTK3 | [ardinal03.github.io/aexdeck](https://ardinal03.github.io/aexdeck/) |
| **[AEXFan](https://github.com/ardinal03/aexfan)** | Linear ACPI EC fan curves, thermal guard, and native GTK4 dashboard for HP OMEN on Linux | Python · GTK4 · systemd | [ardinal03.github.io/aexfan](https://ardinal03.github.io/aexfan/) |
| **[AEXPack](https://github.com/ardinal03/aexpack)** | Find and safely clean Snap, APT, and Flatpak storage bloat on Ubuntu GNOME | Python · GTK4 · Polkit | [ardinal03.github.io/aexpack](https://ardinal03.github.io/aexpack/) |
| **[AEXTube](https://github.com/ardinal03/aextube)** | 6 MB client-only IPTV player for Android TV and 1 GB RAM STBs with LAN QR playlist upload | Kotlin · Compose TV · Media3 | [ardinal03.github.io/aextube](https://ardinal03.github.io/aextube/) |
| **[AEX TV OS](https://github.com/ardinal03/aextv)** | Fast, ad-free custom Android TV OS for legacy 1 GB RAM STBs (ZTE B860H v1.1) | Kotlin · C · AOSP 6 | [ardinal03.github.io/aextv](https://ardinal03.github.io/aextv/) |

---

## License

Licensed under the [GNU General Public License v3.0 (GPL-3.0)](LICENSE). Copyright (c) 2026 **ardinal03** (AEX Ecosystem).
