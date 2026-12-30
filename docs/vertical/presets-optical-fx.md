---
id: vertical/presets-optical-fx
axis: vertical
modules: [domain, data, engine, app]
applies_to:
  - "domain/src/main/kotlin/com/aex/gekka/domain/preset/**"
  - "domain/src/main/kotlin/com/aex/gekka/domain/usecase/PresetUseCases.kt"
  - "data/src/main/java/com/aex/gekka/data/local/**"
  - "data/src/main/java/com/aex/gekka/data/media/DateStampRenderer.kt"
  - "engine/src/main/java/com/aex/gekka/engine/shader/**"
  - "app/src/main/java/com/aex/gekka/ui/camera/components/LookDrawer.kt"
  - "app/src/main/java/com/aex/gekka/ui/camera/components/Preset*"
  - "app/src/main/java/com/aex/gekka/ui/camera/components/OpticalFxRow.kt"
  - "app/src/main/java/com/aex/gekka/ui/camera/components/SimpleTweakSheet.kt"
  - "app/src/main/java/com/aex/gekka/ui/camera/components/SaveCustomPresetDialog.kt"
depends_on:
  - horizontal/domain-layer
  - horizontal/data-layer
  - horizontal/engine-layer
max_lines: 180
---
# Vertical Slice — Presets, `.cube` LUTs, Human Sliders & Optical FX

> **User Promise**: Built for **beginners who want authentic film & editorial looks with 1 tap** — every built-in preset runs a precision bundled **`17³` `.cube` 3D Film LUT** (`asset://luts/<id>.cube`) + automatic optical glow profile + organic silver-halide grain, paired with **live visual thumbnails** (1-shot GPU camera snapshot in `LookDrawer`, real photo in Photo Editor) and 2-word situation micro-tags directly on every card (`Sore & Orang`, `Lampu Malam`, `Makanan & Travel`) so newbies immediately see and know what to pick before tapping.
> **Contracts**: Schemas in [domain-layer.md](../horizontal/domain-layer.md), storage in [data-layer.md](../horizontal/data-layer.md), GLSL/Halation FBO in [engine-layer.md](../horizontal/engine-layer.md).

## 1. Tab Navigation & Editor Neutral Identity
- **Camera `LookDrawer` Tabs**: `★ Pilihan` (default landing: 5 Daily Picks `⭐` + user favorites) | `Analog` (7) | `2000-an` (`CCD_2000S`, 5) | `Modern` (5) | conditional `Kustom` (shown only when user has saved custom presets or imported `.cube` LUTs).
- **Editor `Original / Asli` (`ADR-021`)**: `CameraPreset.ORIGINAL` (`gekka_original`) is pinned at index `0` in **every** Editor preset tab (never shown in Camera `LookDrawer`). When selected, the `Kekuatan` slider dims at `0%` while internal `tweak.intensity` stays `1.0f` so `Atur` & `Efek` still render.

## 2. Master 17-Preset Catalog, Bundled 3D LUTs & Optical FX Auto-Pairing (`BuiltInPresets.kt`)
Every built-in preset binds a bundled precision `17³` `.cube` film LUT (`data/src/main/assets/luts/<id>.cube`, split-toning + film shoulder + hue matrix + RGB-filtered B&W stocks) cached in RAM (`0ms` switch) plus a tailored `GlowStyle` (`EMULSION_RED`, `GOLDEN_BLOOM`, `PRO_MIST`, `NEON_MIST`) behind the 1-tap toggle. Selecting a preset applies its default Optical FX; manual overrides persist until preset switch or `Reset`. All built-ins default to `ExtensionMode.AUTO` for 0ms zero-freeze switching.

| # | ID | Name (EN) | Tab | ⭐ | 1-Line Situation Hint (ID) | Grain | Glow | Date |
| :-: | :--- | :--- | :--- | :-: | :--- | :--- | :-: | :-: |
| 1 | `gold_200` | **Gold 200** | `ANALOG` | ⭐ | Hangat keemasan; paling aman untuk sore hari & foto orang. | `Halus` | `OFF` | `OFF` |
| 2 | `superia_400` | **Superia 400** | `ANALOG` | — | Warna segar & kontras; cocok untuk jalanan & cuaca mendung. | `Halus` | `OFF` | `OFF` |
| 3 | `cine_800t` | **Cine 800T** | `ANALOG` | ⭐ | Nuansa film malam; memunculkan pendar merah pada lampu kota. | `Halus` | `ON` | `OFF` |
| 4 | `koda_64` | **Koda 64** | `ANALOG` | — | Warna klasik & tegas; pas untuk bangunan & cahaya matahari terik. | `OFF` | `OFF` | `OFF` |
| 5 | `velvia_50` | **Velvia 50** | `ANALOG` | — | Warna sangat hidup & dramatis; ideal untuk pemandangan alam & langit. | `OFF` | `OFF` | `OFF` |
| 6 | `hp5_400_bw` | **HP5 400 (B&W)** | `ANALOG` | — | Hitam putih klasik yang lembut; bagus untuk ekspresi & candid. | `Halus` | `OFF` | `OFF` |
| 7 | `trix_400_bw` | **Tri-X 400 (B&W)** | `ANALOG` | — | Hitam putih tegas & dramatis; cocok untuk permainan bayangan. | `Kasar` | `OFF` | `OFF` |
| 8 | `cyber_2004` | **Cyber 2004** | `CCD_2000S` | ⭐ | Vibe kamera digital awal 2000-an; pas untuk hangout bareng teman. | `Halus` | `OFF` | `ON` |
| 9 | `finepix_chrome` | **FinePix Chrome** | `CCD_2000S` | — | Warna retro cerah & unik; cocok untuk kafe & objek warna-warni. | `OFF` | `OFF` | `ON` |
| 10 | `dv_cam_2001` | **DV Cam 2001** | `CCD_2000S` | — | Nuansa rekaman camcorder lama; santai & nostalgik. | `Kasar` | `ON` | `ON` |
| 11 | `dslr_classic` | **DSLR Classic** | `CCD_2000S` | — | Warna natural kamera profesional era 2000-an; pas untuk foto portrait. | `OFF` | `OFF` | `OFF` |
| 12 | `party_flash` | **Party Flash** | `CCD_2000S` | — | Efek kamera saku dengan flash malam hari (nyalakan flash). | `Halus` | `ON` | `ON` |
| 13 | `cinema_2383` | **Cinema 2383** | `MODERN` | ⭐ | Tampilan ala film layar lebar; warna kulit tetap bersih & natural. | `Halus` | `OFF` | `OFF` |
| 14 | `docu_neutral` | **Docu Neutral** | `MODERN` | ⭐ | Warna jujur & rapi tanpa berlebihan; cocok untuk travel & makanan. | `OFF` | `OFF` | `OFF` |
| 15 | `editorial_matte` | **Editorial Matte** | `MODERN` | — | Lembut ala majalah modern; pas untuk outfit & interior. | `OFF` | `ON` | `OFF` |
| 16 | `neon_night` | **Neon Night** | `MODERN` | — | Sentuhan biru-ungu modern untuk suasana kota di malam hari. | `OFF` | `ON` | `OFF` |
| 17 | `leica_mono_bw` | **Leica Mono (B&W)** | `MODERN` | — | Hitam putih bersih & tajam; cocok untuk arsitektur & minimalis. | `OFF` | `OFF` | `OFF` |

## 3. Legacy 12 → 17 Preset ID Migration (`LegacyPresetIdMigrator`)
Runs transparently on `LocalPresetRepository` load so existing `lastSelectedPresetId` and `favoritePresetIds` never break:
`leica_natural`/`clean_daylight` -> `docu_neutral` | `soft_portrait` -> `dslr_classic` | `golden_skin`/`portra_warm` -> `gold_200` | `fuji_classic` -> `superia_400` | `kyoto_night` -> `cine_800t` | `concert_5x` -> `neon_night` | `cafe_moody` -> `editorial_matte` | `food_pop` -> `finepix_chrome` | `cinema_teal` -> `cinema_2383` | `noir_bw` -> `trix_400_bw`.

## 4. Zero-Jargon Human Controls & Optical FX Layer
| Control | Label (ID) | Surface | Range & Behavior |
| :--- | :--- | :--- | :--- |
| `SimpleTweak.intensity` | **Kekuatan** | `LookDrawer` & `EditorPresetPane` | `0%..100%` linear blend (`GekkaExpressiveSlider`) |
| `SimpleTweak.brightness` | **Terang / Gelap** | `SimpleTweakSheet` & `EditorAdjustPane` | `-100..+100` (clear-scrim `scrimAlpha = 0f` in Camera) |
| `SimpleTweak.warmth` | **Hangat / Dingin** | `SimpleTweakSheet` & `EditorAdjustPane` | `-100..+100` perceptual WB shift (no Kelvin numbers) |
| `SimpleTweak.clarity` | **Tajam / Lembut** | `SimpleTweakSheet` & `EditorAdjustPane` | `-100..+100` (negative = dreamy softness taming ISP sharpening) |
| `OpticalFxState.grain` | **Tekstur** *(EN: Grain)* | `OpticalFxRow`, `QuickControlTray`, `EditorEffectsPane` | `Mati` (`0.00`) / `Halus` (`0.075`) / `Kasar` (`0.18`), 2-octave organic clumped silver-halide emulsion (subtle color grain vs pure monochrome silver on B&W) |
| `OpticalFxState.glowEnabled` | **Pendar** *(EN: Glow)* | `OpticalFxRow`, `QuickControlTray`, `EditorEffectsPane` | `OFF` / `ON` multi-pass `1/8-res` optical bloom FBO tinted automatically per preset (`EMULSION_RED` CineStill halation vs `PRO_MIST` diffusion vs `GOLDEN_BLOOM` vs `NEON_MIST`) |
| `OpticalFxState.dateStampEnabled` | **Tanggal** *(EN: Date)* | `OpticalFxRow`, `EditorEffectsPane` | `OFF` / `ON` layered retro quartz-LED Gregorian `'YY MM DD` (independent of Signature Frame; OFF in Video) |

## 5. Custom Preset Saving & `.cube` LUT Fidelity (`ADR-021`, `ADR-023`)
- **`SaveCustomPresetDialog`** pre-fills a smart Indonesian mood name (e.g., `Gold 200 · Hangat`) for 1-tap saving; protected against double-tap (`isSavingCustomPreset`).
- **`SaveCustomPresetUseCase`** persists exact resolved shader params + `defaultLutIntensity` + `glowStyle` + `OpticalFxState` (and `asset://luts/...` when derived from a built-in LUT, never deleted on custom removal). When `effectiveIntensity <= 0.001f`, neutralizes `ColorGradeParams()`, `OpticalFxState.OFF`, and `lutAssetPath = null`.
- **`.cube` Import**: Kept strictly inside **`Settings > Lanjutan & Lab`** (removed from Photo Editor `⋮` menu so beginners never see `.cube` jargon). Streaming parsed on `Dispatchers.IO`, validated (`2..65` 3D grid, `<= 12 MB`), uploaded as `GL_TEXTURE_3D`, and reference-counted on delete.
