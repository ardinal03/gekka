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
├── CameraScreen (Samsung One UI 7 × Leica One-Handed "Zero Top Reach" — 48dp+ MinTouchTarget)
│   ├── WhisperTopStatusStrip (Zero top buttons; subtle format label + active-only override chips)
│   ├── FixedFullScreenViewfinder (Atomic GPU sub-viewport — 0% stretch across 3:4 / 1:1 / 9:16 / Full / Video)
│   │   ├── ViewfinderHudOverlays (3×3 Grid + Live Horizon Level Waterpass, Focus+EV Reticle, Pinch Zoom, Swipe Look Flash)
│   │   ├── SmartHintChip (Whisper pill at top edge of viewfinder, auto-hides when drawers open)
│   │   └── Gestures: 2-finger pinch zoom | 1-tap focus + vertical EV drag | horizontal preset swipe | vertical flip camera
│   └── BottomOneHandedThumbDeck (Pure AMOLED `#000000` / translucent scrim in Full & Video)
│       ├── AdaptiveLensPills (1-tap optical `0.6x–10x` + drag/long-press logarithmic Precision Tick-Mark Zoom Ruler)
│       ├── HiddenProBar (VISIBLE ONLY when `proModeEnabled == true` & drawers closed)
│       ├── QuickControlTray (Bottom `2×4` Flying Menu: Flash, Rasio/Kualitas, Timer, EV + inline EV Ruler, Grid, Frame, Pro, Setelan)
│       ├── LookDrawer (Inline Filter Studio: `PresetCarousel` + 4 parameter tabs `Kekuatan/Terang/Hangat/Tajam` + precision slider + Save)
│       ├── BottomLookAndMenuRow (`[ ● Active Look ⌃ ]` left & `[ ⊞ ]` Flying Menu button right)
│       ├── CenteredModeRow (Centered `[ Foto | Video ]` segmented pill)
│       └── BottomThumbBar (`54dp` 1-tap Preview / long-press Picker | `78dp` Leica Shutter | `54dp` Flip Camera)
├── SimpleTweakSheet (Modal Bottom Sheet — used inside Gallery Editor)
│   ├── Slider: `Kekuatan` (0%..100%)
│   ├── Slider: `Terang / Gelap` (-100..+100)
│   ├── Slider: `Hangat / Dingin` (-100..+100)
│   ├── Slider: `Tajam / Lembut` (-100..+100)
│   └── Actions: `Reset` | `Simpan Preset Baru`
├── GalleryEditorScreen (Re-Preset any Samsung Gallery photo)
│   ├── TopBar (`Batal` | `Tahan foto untuk lihat asli` | `Simpan`)
│   ├── ZoomablePhotoCanvas (press-and-hold = Before/After comparison + live Signature Frame preview)
│   ├── PresetCarousel (all built-in + custom + imported LUT presets)
│   └── BottomControls (Intensity Slider + `Atur Halus` + `Frame` toggle)
└── SettingsSheet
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
