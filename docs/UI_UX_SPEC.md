# Brand & UI/UX Specification — Noctis (by AEX)

## 1. Brand Identity, Icon & Visual Tokens (`ui/theme/NoctisTheme.kt`)
- **Brand Name**: **Noctis** (*Settings/About attribution: `Noctis by AEX`*)
- **Launcher Icon**: **Minimalist Gold Lens Ring** — crisp geometric Warm Amber (`#E5A93B`) thin aperture/lens ring with a single golden highlight dot on `#000000` pure black (Android Adaptive Icon + monochrome layer for One UI themed icons).
- **Splash Screen**: Android 12+ SplashScreen API (<300ms) showing `#000000` + Gold Lens Ring -> direct instant viewfinder.
- **Aesthetic**: Dark Pro-Minimalist inspired by **Leica / Halide** — pure AMOLED black, Warm Amber/Gold signature accents, unobstructed viewfinder, comfortable one-handed thumb zone.

| Token | Hex | Usage |
| :--- | :--- | :--- |
| `BackgroundPure` | `#000000` | Main canvas / AMOLED black backdrop |
| `SurfaceElevated` | `#121214` | Bottom sheets, preset cards, settings panel |
| `SurfacePill` | `#1F1F24` (80% alpha) | Floating lens pills, Smart Hint chips |
| `AccentAmber` | `#E5A93B` | Signature Noctis Warm Amber/Gold: active preset, active lens, icon glint |
| `AccentShutterRed` | `#E53935` | Video recording button & active REC dot |
| `TextPrimary` | `#F5F5F7` | Primary labels, preset names |
| `TextSecondary` | `#9A9AA3` | Indonesian taglines, inactive tabs, `by AEX` subtitle |
| `DividerSubtle` | `#26262C` | Hairline separators |

## 2. Optional Leica-Style Signature Frame (`SignatureFrameConfig`)
- **Default**: **OFF** (clean borderless photos by default).
- **Where Available**: Quick toggle inside **Gallery Editor** (per-photo preview & export) + optional default toggle in **Settings**.
- **Layout**: Clean thin white or matte-black bottom bar beneath the photo with subtle editorial typography:
  - Left: Device marketing name (e.g., `GALAXY S25 ULTRA`)
  - Right: Active preset name + Noctis mark (e.g., `KYOTO NIGHT  •  NOCTIS`)

## 3. Screen & Component Tree

```text
NoctisNavHost
├── CameraScreen (Seamless Zero-Pill Editorial Camera — Hasselblad/Leica × One UI 7 × Pixel 9 Pro)
│   ├── WhisperTopStatusStrip (Zero pills/borders; bare format label + Warm Amber override tokens over top gradient veil)
│   ├── FixedFullScreenViewfinder (0dp edge-to-edge atomic GPU sub-viewport — 0% stretch across 3:4 / 1:1 / 9:16 / Full / Video)
│   │   ├── ViewfinderHudOverlays (3×3 Grid + Live Horizon Level Waterpass, Focus+EV Reticle, borderless Pinch Zoom & Look Flash)
│   │   ├── SmartHintChip (Edge-fading horizontal gradient whisper strip at top of viewfinder, auto-hides when panels open)
│   │   └── Gestures: 2-finger pinch zoom | 1-tap focus + vertical EV drag | horizontal preset swipe | vertical flip camera
│   ├── RightCenterVerticalZoomRail (`AdaptiveLensPills` at Alignment.CenterEnd over feathered radial scrim: `10x` top -> `0.6x` bottom; vertical drag/long-press morphs into Vertical Precision Tick-Mark Ruler with left-floating `2.8×` readout)
│   └── BottomOneHandedThumbDeck (Seamless multi-stop AMOLED `#000000` gradient veil — 0px Shutter shift)
│       ├── AnimatedContent(BottomDeckPanel):
│       │   ├── IDLE: optional borderless `HiddenProBar` + borderless `BottomLookAndMenuRow` (`● Active Look ⌃` left & `⊞` right)
│       │   ├── FLYING_MENU: full-width borderless `QuickControlTray` (`2×4` grid + inline EV Ruler)
│       │   └── FILTER_STUDIO: full-width borderless `LookDrawer` (underlined `Kekuatan/Terang/Hangat/Tajam` tabs + slider + `PresetCarousel`)
│       ├── BottomThumbBar (Immovable Primary Bar: `54dp` 1-tap Preview / long-press Picker | `78dp` Leica Shutter | `54dp` Flip Camera)
│       └── BottomModeRow (Quietly anchored BELOW Shutter: borderless editorial `FOTO     VIDEO` with `14dp` Warm Amber underline)
├── SimpleTweakSheet (Modal Bottom Sheet — used inside Gallery Editor)
│   ├── Slider: `Kekuatan` (0%..100%)
│   ├── Slider: `Terang / Gelap` (-100..+100)
│   ├── Slider: `Hangat / Dingin` (-100..+100)
│   ├── Slider: `Tajam / Lembut` (-100..+100)
│   └── Actions: `Reset` | `Simpan Preset Baru`
├── GalleryEditorScreen (Seamless Zero-Pill Re-Preset Editor for any Samsung Gallery photo)
│   ├── EditorTopBar (Borderless `Batal` | `48dp` Photo Picker | hint | bold Warm Amber `Simpan`)
│   ├── EditorPhotoCanvas (press-and-hold = Before/After comparison + borderless gradient `ASLI` badge)
│   └── EditorControlDock (Inline Intensity Slider + borderless `Atur | Frame | Impor .cube` + soft-matte `PresetCarousel`)
└── SettingsSheet (Cohesive Borderless Soft-Matte Surface Tints)
    ├── Device Tier Status Card (e.g. "Terkalibrasi Penuh: Galaxy S25 Ultra")
    ├── `Import Filter (.cube LUT)`
    ├── `Kelola Preset Saya` (rename / delete custom presets)
    ├── `Frame Signature` [Switch — default OFF, subtitle: "Tambahkan border estetik nama HP & preset"]
    ├── `Kualitas Video` (`4K 30fps` / `4K 60fps` / `1080p`)
    ├── `Mode Pro (Lanjutan)` [Switch — default OFF, subtitle: "Buka kontrol manual ISO, Shutter & RAW"]
    └── Footer: `Noctis — by AEX`
```

## 4. Copy & Language Rules (Mixed ID / EN)
- **Preset names**: Short, evocative English (`Leica Natural`, `Portra Warm`, `Kyoto Night`, `Food Pop`, `Noir B&W`).
- **All UI labels, buttons, sliders, and Smart Hints**: Natural, friendly Indonesian without photography jargon (`Kekuatan`, `Terang / Gelap`, `Hangat / Dingin`, `Tajam / Lembut`, `Simpan ke Galeri`, `Cahaya redup — coba Kyoto Night`).
- **Exception**: Inside the opt-in **Mode Pro** bar only, standard short tokens (`ISO`, `SS`, `MF`, `WB`, `RAW`) are used.
