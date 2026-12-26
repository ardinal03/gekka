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
├── CameraScreen (Leica LUX / Halide Framed Matte — 48dp+ MinTouchTarget)
│   ├── TopMinimalBar (3-slot AMOLED Matte Bar)
│   │   ├── Flash quick icon (`48dp`)
│   │   ├── Telemetry Pill + Chevron (`3:4 · 12MP ▾` Foto / `4K 30 ▾` Video -> opens QuickControlTray)
│   │   └── Settings Gear (`48dp`)
│   ├── QuickControlTray (Contextual drop-down below Top Bar)
│   │   └── Foto: `Rasio (3:4/9:16/1:1/Full)` | `Timer` | `Grid 3×3` | `Frame` + `Mode Pro` strip; Video: `Kualitas` | `Timer` | `Grid` | `Mode Pro`
│   ├── FramedViewfinder (Single persistent NoctisViewfinderSurface — animated 3:4 / 1:1 / 9:16 / Full & Video 9:16)
│   │   ├── ViewfinderHudOverlays (3×3 Rule-of-Thirds Grid, Focus+EV Reticle, Pinch Zoom `2.4×`, Swipe Look Flash)
│   │   ├── SmartHintChip (Whisper pill at top edge of viewfinder, auto-hides when Tray/Drawer open)
│   │   ├── AdaptiveLensPills (Floating sleek bottom-edge pill, `48x48dp` targets, `0.6x–10x`)
│   │   └── Gestures: 2-finger smooth pinch zoom | 1-tap focus + vertical EV drag | horizontal preset swipe
│   └── BottomMatteDeck (Pure AMOLED `#000000`)
│       ├── HiddenProBar (VISIBLE ONLY when `proModeEnabled == true && !isLookDrawerOpen`)
│       ├── LookDrawer (Collapsible inline Monochrome Leica Drawer: inline `Kekuatan` + `Atur Halus` + `PresetCarousel`)
│       ├── LookAndModeBar (Idle 1-row bar: `[ ● Active Look ⌃ ]` + segmented `[ Foto | Video ]`)
│       └── BottomThumbBar (`54dp` Gallery Thumb | `78dp` Leica Shutter | `54dp` Flip Camera)
├── SimpleTweakSheet (Modal Bottom Sheet — Jargon-Free)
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
