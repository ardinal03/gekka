> **[SUPERSEDED / ARCHIVED — 2026-12-28]**: Dokumen ini telah dikonsolidasikan ke **[NOCTIS_CAMERA_SPEC.md](./NOCTIS_CAMERA_SPEC.md)** (v3 Final Master Spec). Gunakan dokumen master tersebut sebagai *single source of truth*.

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
├── CameraScreen (Ultra-Airy Zero-Pill Editorial Camera — Hasselblad/Leica × One UI 7 × Pixel 9 Pro)
│   ├── WhisperTopStatusStrip (0% background bare format label + Warm Amber override tokens over ultra-whisper `45%->0%` top fade)
│   ├── FixedFullScreenViewfinder (0dp edge-to-edge atomic GPU sub-viewport + 2-phase vertical GPU 3D flip & frosted-blur focus-pull reveal synced to new camera frame + 170ms Leica optical shutter curtain flash)
│   │   ├── ViewfinderHudOverlays (3×3 Grid + Dual-Reference Optical Waterpass, immovable Focus Ring + 1:1 EV Sun rail, 0%-bg Pinch Zoom & Look Flash)
│   │   ├── SmartHintChip (100% background-free floating hint with breathing Amber dot & horizontal swipe-to-dismiss)
│   │   └── Gestures: 2-finger pinch zoom | 1-tap focus + vertical EV drag | horizontal preset swipe | vertical flip camera
│   ├── RightCenterVerticalZoomRail (100% background-free `10x..0.6x` + shadowed Vertical Precision Tick-Mark Ruler & left-floating `3.7×` readout)
│   └── BottomOneHandedThumbDeck (Animated ultra-whisper `0%->45%` scrim in Idle, deepening smoothly to `82%` when panels open — 0px Shutter shift)
│       ├── AnimatedContent(BottomDeckPanel — spring float-in, universal outside-tap dismiss across viewfinder, letterbox & bottom-deck gradient):
│       │   ├── IDLE: optional borderless `HiddenProBar` (hoisted slider + 1-tap `×` exit) + bare `BottomLookAndMenuRow` (`● Active Look ⌃` left & `⊞` right)
│       │   ├── FLYING_MENU: full-width borderless `QuickControlTray` (`2×4` bounded-ripple tiles + divider-free inline EV Ruler)
│       │   └── FILTER_STUDIO: full-width borderless `LookDrawer` (no `×`, 16dp grid-aligned Header / full-width underlined Tabs / `NoctisSlider` + right-aligned `100%`, frame-0 centered star-free `PresetCarousel`)
│       ├── BottomThumbBar (Immovable: pop-in `54dp` Preview / bare icon | spring-recoil `78dp` Shutter + Video morph | clean camera-free `Cached` Flip icon with crisp `180°` turn)
│       └── BottomModeRow (Quietly anchored BELOW Shutter: borderless `FOTO     VIDEO` with spring-expanding Warm Amber underline)
├── SimpleTweakSheet (In-tree `NoctisBottomSheet` — deliberate `Selesai`/Back/handle dismiss, zero accidental swipe/tap close)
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
