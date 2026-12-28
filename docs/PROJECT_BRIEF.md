> **[SUPERSEDED / ARCHIVED — 2026-12-28]**: Dokumen ini telah dikonsolidasikan ke **[NOCTIS_CAMERA_SPEC.md](./NOCTIS_CAMERA_SPEC.md)** (v3 Final Master Spec). Gunakan dokumen master tersebut sebagai *single source of truth*.

# Project Brief — Noctis (by AEX)

## 1. Core Identity & Brand
- **App Name**: **Noctis** (*attribution: `Noctis by AEX`*)
- **Permanent IDs**: Package `com.aex.noctis` | Gallery Album `DCIM/Noctis`
- **Positioning**: Personal-first, **release-ready** native Android camera & preset app (device-neutral brand & package ID so future APK sharing or Play Store publication requires zero refactoring).
- **Target Hardware**: Optimized for **Samsung Galaxy Flagships (S22 / S23 / S24 / S25 series & Z Fold / Z Flip)** with **Galaxy S25 Ultra** as the Hero Device (Stock One UI, non-root, Knox intact), plus graceful Standard Mode fallback on other Android 12+ (`minSdk 31`) Camera2 devices.
- **Problem Solved**: Flagship Galaxy phones have extraordinary multi-lens hardware, but manual photography jargon (ISO, shutter, WB, RAW) intimidates non-photographers. **Noctis** lets users pick curated built-in smart presets ("filter pintar") so photos and videos come out pro-grade effortlessly.
- **Connectivity**: 100% offline. Zero auth, zero cloud, zero ads, instant viewfinder startup.

## 2. Locked Product Decisions
| Area | Locked Choice |
| :--- | :--- |
| **Stack** | Native Android (`minSdk 31`, `targetSdk 36`): Kotlin, Jetpack Compose + Navigation Compose, Jetpack DataStore Preferences, Gson, AndroidX ExifInterface, Camera2/CameraX + Extensions, OpenGL ES 3.2 Shaders, Scoped MediaStore + Android Photo Picker |
| **Strategy** | Full Custom Camera2 Pro App maximizing Galaxy Flagship Camera2 HAL + Extensions + GPU LUT engine, PLUS Gallery Re-Preset Editor (so even Stock Camera 200MP/100x shots receive identical presets) |
| **Device Support** | 3-Tier Support: Tier 1 Hero (`Galaxy S25 Ultra`), Tier 2 Verified (`Galaxy S22–S25 & Z Fold/Flip`), Tier 3 Standard Android (soft info banner, never hard-blocked) |
| **Scenarios** | All daily scenarios: Portrait/Selfie, Travel/Street/Landscape, Night/Cafe/Concert Zoom, Food/Macro, Daily & Cinematic Video |
| **Preset Library** | All-Rounder Curated Pack (Natural DSLR-like, Film Fuji/Kodak, Moody Night, Vibrant Food/Travel, Dramatic B&W) |
| **Smart Assistance** | Subtle Smart Hints (low-light, face/portrait, close macro -> gentle 1-tap suggestion chip, non-intrusive) |
| **Preset Control** | Favorites + Intensity (0–100%) + Simple human sliders (Terang/Gelap, Hangat/Dingin, Tajam/Lembut) + Save custom preset + Import `.cube` LUT + Hidden optional **Mode Pro** toggle (off by default) |
| **Storage & Gallery** | Saves 1 ready-to-use photo/video directly to Samsung Gallery (`DCIM/Noctis`) + in-app Gallery Editor + Optional Leica-style Signature Frame (default OFF) |
| **Visual Style** | Dark Pro-Minimalist (AMOLED `#000000` + Warm Amber/Gold `#E5A93B`, Minimalist Gold Lens Ring icon, one-handed ergonomics) |
| **Language** | Mixed: aesthetic English preset names (`Leica Natural`, `Kyoto Night`) + casual jargon-free Indonesian UI labels & Smart Hints |

## 3. Explicit Non-Goals (Out of Scope)
- No social feed, preset marketplace, cloud sync, or user accounts.
- No root/system-partition hacks or Knox-tripping modifications.
- No premature deployment, Play Store release engineering, or release signing until explicitly triggered by the user.
