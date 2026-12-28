> **[SUPERSEDED / ARCHIVED — 2026-12-28]**: Dokumen ini telah dikonsolidasikan ke **[NOCTIS_CAMERA_SPEC.md](./NOCTIS_CAMERA_SPEC.md)** (v3 Final Master Spec). Gunakan dokumen master tersebut sebagai *single source of truth*.

# Galaxy Flagship Camera2, 3-Tier Support & Smart Hints Spec

## 1. 3-Tier Device Compatibility & Adaptive Discovery (`domain/device/DeviceTierClassifier.kt`)
- **Minimum OS / Hardware**: Android 12 (`minSdk = 31`), Camera2 API, OpenGL ES 3.2, non-root Play Store-compliant minimal permissions (**ONLY** `CAMERA` & `RECORD_AUDIO` — zero `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`; Gallery Editor uses Android System Photo Picker `PickVisualMedia`).
- **Discovery Rule**: Never hardcode physical camera IDs and never hard-block non-flagship devices. `DeviceTierClassifier` classifies the handset, while `CameraCapabilityProber` dynamically discovers actual lenses, zoom ratios, and Camera2 Extensions at runtime.

| `DeviceTier` | Target Models (`Build.MODEL` prefixes) | Behavior & Calibration | UI Badge (Indonesian) |
| :--- | :--- | :--- | :--- |
| `HERO_S25_ULTRA` | **Galaxy S25 Ultra** (`SM-S938*`) | Full 6-pill lens calibration (`0.6x/1x/2x/3x/5x/10x/Selfie`), tuned Samsung anti-oversharpen profile, full Night/Bokeh/HDR Extensions | `"Terkalibrasi Penuh: Galaxy S25 Ultra"` |
| `VERIFIED_GALAXY_FLAGSHIP` | **Galaxy S22–S25 series** (`SM-S90*`, `SM-S91*`, `SM-S92*`, `SM-S93*`) & **Z Fold / Z Flip 4–7** (`SM-F93*`..`SM-F96*`, `SM-F72*`..`SM-F75*`) | Adaptive lens pills matched to device's real physical cameras (2, 3, or 4 rear lenses), Samsung over-sharpening mitigation, Samsung Camera2 Extensions | `"Verified Galaxy Flagship: <Model>"` |
| `STANDARD_ANDROID` | Any other Android 12+ Camera2 + GLES 3.2 device | Universal runtime lens & extension discovery; runs cleanly without crash or hard lock; shows 1-time subtle info banner | `"Dioptimalkan untuk Samsung Galaxy Flagship — Mode Standar"` |

## 2. Adaptive Multi-Lens Mapping (Hero S25 Ultra Full Table -> Subsets on Other Devices)
Only pills supported by the device's discovered `DeviceCameraProfile` are rendered in the viewfinder.

| Logical UI Pill | `LensType` | Hero S25U Hardware | Adaptive Behavior on Other Models |
| :--- | :--- | :--- | :--- |
| `0.6x` | `ULTRAWIDE` | 50MP Ultrawide (Macro AF capable) | Shown if device exposes zoom `< 0.8f` or ultrawide physical lens |
| `1x` | `WIDE` | 200MP Main (binned 12MP/50MP Camera2 streams) | Always present (primary back camera) |
| `2x` | `CROP_2X` | In-sensor crop on Main | Shown if `maxZoom >= 2.0f` |
| `3x` | `TELE_3X` | 10MP 3x Telephoto | Shown on S/Ultra/Fold with 3x tele; falls back gracefully on Flip |
| `5x` | `PERISCOPE_5X` | 50MP 5x Periscope | Shown on Ultra models with 5x/10x periscope (hidden on 2/3-lens models) |
| `10x` | `ZOOM_10X` | Optical-quality crop / zoom on 5x | Shown when `maxZoom >= 10.0f` on Ultra models |
| `Selfie` | `FRONT` | 12MP Front AF | Dedicated front camera switcher |

## 2. Camera2 Extensions & Graceful Fallback

| `ExtensionMode` | Android Extension API | Fallback if Lens Unsupported |
| :--- | :--- | :--- |
| `AUTO` | `EXTENSION_AUTO` / Standard Camera2 | Standard Camera2 ZSL + preset shader |
| `NIGHT` | `EXTENSION_NIGHT` | Multi-frame/low-ISO bias + shadow lift + noise-safe shader |
| `BOKEH` | `EXTENSION_BOKEH` | Standard Camera2 + Smart Hint recommending `3x` optical compression |
| `HDR` | `EXTENSION_HDR` | Standard Camera2 + highlight/shadow tone curve in shader |

## 3. Smart Hint Engine (`domain/hints/SmartHintEvaluator.kt`)
Runs pure logic fed by throttled (`<= 2 Hz`) `CaptureResult` metadata. Displays at most **1 subtle dismissible chip** with `>= 8s` cooldown and `>= 1.5s` dwell debounce so it never flickers.

| Trigger Condition (`SceneMetrics`) | Suggested Action | Indonesian Hint Copy |
| :--- | :--- | :--- |
| Low light (`iso >= 1600` or `aeBrightness < threshold`) AND not on a `NIGHT` preset | Apply `kyoto_night` | `"Cahaya redup — coba Kyoto Night"` |
| Face detected (`faceCount >= 1` & face area >= 8%) AND lens is `1x` AND not `PORTRAIT` | Switch to `3x` + `soft_portrait` | `"Foto orang? Coba Soft Portrait 3x"` |
| Close subject (`focusDistanceDiopters >= 7.0f`, i.e., `< ~14 cm`) AND lens is `1x` | Switch to `0.6x` (Macro AF) | `"Objek dekat — pindah ke 0.6x Macro"` |
| High zoom (`zoomRatio >= 4.5f`) in low light AND not `concert_5x` | Apply `concert_5x` | `"Zoom jauh di gelap — coba Concert Stage"` |

## 4. Video Recording Pipeline
- **Resolutions**: `4K (3840x2160)` default, `1080p` option.
- **Frame Rates**: `30fps` (cinematic / low-light) and `60fps` (smooth daily).
- **Stabilization**: Enable `CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION` / `OPTICAL_STABILIZATION_MODE_ON` when supported.
- **Live LUT Bake-In**: `PresetGlRenderer` renders each OES frame twice — once to Preview Surface, once to `MediaCodec` input `Surface` — so recorded MP4 videos already have the chosen preset look ready to share.

## 5. Hidden Optional Mode Pro (`ProOverrides`)
- **Hidden by default** (`proModeEnabled = false` in Settings) so the camera stays 100% jargon-free.
- When enabled, a compact Leica-style bottom bar reveals manual toggles:
  - `ISO` (`Auto` or `50..3200` clamped to `SENSOR_INFO_SENSITIVITY_RANGE`)
  - `Shutter` (`Auto` or `1/4000s..4s` clamped to `SENSOR_INFO_EXPOSURE_TIME_RANGE`)
  - `Focus` (`Auto` or `0.0..minFocusDistance` + optional Focus Peaking overlay)
  - `WB Kelvin` (`Auto` or `2500K..8000K`)
  - `RAW DNG` toggle (saves `.dng` alongside graded JPEG when sensor exposes `RAW_SENSOR`).

## 6. Real Device ADB Hardware Probe Log
> **Status**: Deferred (Deployment/Device Testing Gate is paused until user triggers).
> When triggered, run an ADB camera dump on the user's S25 Ultra and record verified physical IDs, max sizes, and supported extensions here.
