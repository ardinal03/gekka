> **[SUPERSEDED / ARCHIVED — 2026-12-28]**: Dokumen ini telah dikonsolidasikan ke **[NOCTIS_CAMERA_SPEC.md](./NOCTIS_CAMERA_SPEC.md)** (v3 Final Master Spec). Gunakan dokumen master tersebut sebagai *single source of truth*.

# Preset Engine, Shader Uniforms & Curated Catalog Spec

## 1. Core Data Schema (`domain/model/PresetModels.kt`)

```kotlin
data class CameraPreset(
    val id: String,
    val name: String,                  // Aesthetic English (e.g., "Leica Natural")
    val taglineId: String,             // Casual Indonesian 1-liner (e.g., "Warna natural ala kamera profesional")
    val category: PresetCategory,      // NATURAL, PORTRAIT, FILM, NIGHT, TRAVEL_FOOD, VIDEO, BW, CUSTOM
    val grade: ColorGradeParams,
    val hardware: HardwareRecipe,
    val lutAssetPath: String? = null,  // Built-in or imported .cube LUT path
    val isBuiltIn: Boolean = true,
    val isFavorite: Boolean = false
)

data class ColorGradeParams(
    val exposureBias: Float = 0f,      // -1.0 .. +1.0 (stops-equivalent tone curve)
    val contrast: Float = 1.0f,        // 0.70 .. 1.40
    val highlights: Float = 0f,        // -1.0 .. +1.0 (negative recovers blown lights)
    val shadows: Float = 0f,           // -1.0 .. +1.0 (positive lifts dark shadows)
    val warmth: Float = 0f,            // -1.0 .. +1.0 (blue-cool to golden-warm)
    val tint: Float = 0f,              // -1.0 .. +1.0 (green to magenta)
    val saturation: Float = 1.0f,      // 0.0 (B&W) .. 1.5
    val vibrance: Float = 0f,          // -0.5 .. +0.5 (protects skin tones)
    val clarity: Float = 0f,           // -1.0 (soft/dreamy) .. +1.0 (crisp)
    val grainAmount: Float = 0f,       // 0.0 .. 0.35 (subtle analog grain)
    val halationAmount: Float = 0f,    // 0.0 .. 0.40 (warm highlight bloom)
    val vignetteAmount: Float = 0f,    // 0.0 .. 0.50
    val fadeBlack: Float = 0f          // 0.0 .. 0.15 (lifted film matte blacks)
)

data class SimpleTweak(
    val intensity: Float = 1.0f,       // 0.0 .. 1.0 ("Kekuatan")
    val brightness: Float = 0f,        // -1.0 .. +1.0 ("Terang / Gelap")
    val warmth: Float = 0f,            // -1.0 .. +1.0 ("Hangat / Dingin")
    val clarity: Float = 0f            // -1.0 .. +1.0 ("Tajam / Lembut")
)

data class HardwareRecipe(
    val preferredLens: LensType? = null,       // null = keep current lens
    val preferredExtension: ExtensionMode = ExtensionMode.AUTO,
    val cameraEvOffset: Int = 0,               // Subtle Camera2 AE compensation steps (-2..+2)
    val reduceEdgeSharpening: Boolean = true,  // Tames Samsung default over-sharpening
    val preferredVideoFps: Int? = null         // 30 or 60 when video mode active
)
```

## 2. Human-Friendly Slider Mapping (`SliderMapper`)
Users never see raw shader parameters on the main UI. Only 4 Indonesian sliders are shown:

| UI Label (ID) | Field | Range | Effective Mapping on Final Uniforms |
| :--- | :--- | :--- | :--- |
| **Kekuatan** | `intensity` | `0%..100%` | `mix(originalRgb, gradedRgb, intensity)` in fragment shader |
| **Terang / Gelap** | `brightness` | `-100..+100` | Adds `brightness * 0.55` to `uExposure` + slight shadow recovery |
| **Hangat / Dingin** | `warmth` | `-100..+100` | Adds `warmth * 0.45` to `uWarmth` |
| **Tajam / Lembut** | `clarity` | `-100..+100` | Adds `clarity * 0.60` to `uClarity` (negative gives Leica/film softness) |

## 3. Shared GLSL Shader Uniform Contract (`ShaderSources.kt`)
Every render target (Viewfinder OES, Video Encoder Surface, Photo Capture, Gallery Editor 2D) binds identical uniforms:
- `uIntensity`, `uExposure`, `uContrast`, `uHighlights`, `uShadows`, `uWarmth`, `uTint`, `uSaturation`, `uVibrance`, `uClarity`, `uGrain`, `uHalation`, `uVignette`, `uFadeBlack`, `uHasLut`, `uLutSize`, `uLutDomainMin`, `uLutDomainMax`, `uLutTex` (`sampler3D`), `uTimeSec`, `uTexelSize`, `uBlurAmount` (25-tap Vogel-spiral frosted blur active strictly during camera flip transitions; `0.0` at idle/capture/video).
- Uses exact OpenGL half-texel 3D LUT alignment (`(uLutSize - 1) / uLutSize + 0.5 / uLutSize`), dedicated `vScreenUv` for centered vignette/grain under Camera2 OES crop matrices, and skips 4-tap neighbor sampling when clarity & halation are inactive.

## 4. `.cube` 3D LUT Import Spec (`CubeLutParser`)
- Supports Adobe `.cube` standard (`TITLE`, `LUT_3D_SIZE` 17/32/33/64, `DOMAIN_MIN`, `DOMAIN_MAX`).
- Streams line-by-line on `Dispatchers.IO`, ignores `#` comments and blank lines, validates exact `size^3` float triplets, stores normalized copy in app internal `filesDir/luts/<uuid>.cube`.
- Uploaded as `GL_TEXTURE_3D` (`GL_RGB16F` or `GL_RGB8` fallback) with `GL_LINEAR` filtering and `GL_CLAMP_TO_EDGE`.

## 5. Curated Built-In Preset Catalog (Initial 12 Noctis Galaxy Flagship Presets)

| ID | Preset Name (EN) | Tagline (ID) | Category | Signature Look & Hidden S25U Tuning |
| :--- | :--- | :--- | :--- | :--- |
| `leica_natural` | **Leica Natural** | Warna asli & tajam pas, anti lebay | `NATURAL` | Neutral WB, soft highlight roll-off, reduced edge sharpening, micro-contrast |
| `clean_daylight` | **Clean Daylight** | Cerah bersih untuk harian | `NATURAL` | Balanced HDR extension, lifted shadows, crisp true-to-life greens/blues |
| `soft_portrait` | **Soft Portrait** | Kulit halus natural, bokeh cakep | `PORTRAIT` | Suggests 3x lens + `BOKEH` extension, protected skin vibrance, negative clarity (-0.15) |
| `golden_skin` | **Golden Portrait** | Hangat estetik buat foto orang & selfie | `PORTRAIT` | Warm golden highlights, gentle pink skin tint, subtle vignette |
| `portra_warm` | **Portra Warm** | Tone film analog lembut & hangat | `FILM` | Warm pastel highlights, lifted matte blacks (`fadeBlack=0.05`), subtle grain (`0.08`) |
| `fuji_classic` | **Fuji Classic** | Nuansa film Jepang, hijau & biru khas | `FILM` | Classic Chrome-inspired muted cyan sky, rich greens, punchy shadows |
| `kyoto_night` | **Kyoto Night** | Malam sinematik, lampu kota rapi | `NIGHT` | `NIGHT` extension, strong highlight protection (`-0.55`), cool shadows + warm neon halation |
| `concert_5x` | **Concert Stage** | Zoom panggung 5x, lampu nggak silau | `NIGHT` | Prefers 5x lens, `-1` EV offset to stop stage blowout, crisp clarity, low-noise shadows |
| `cafe_moody` | **Moody Cafe** | Estetik ruangan redup & kopi | `NIGHT` | Warm tungsten amber, deep chocolate shadows, subtle matte fade |
| `food_pop` | **Food Pop** | Warna makanan segar & menggugah | `TRAVEL_FOOD` | Warm clarity boost, vibrant reds/yellows, gentle shadow lift |
| `cinema_teal` | **Cinema Teal** | Langsung sinematik buat video & foto | `VIDEO` | Teal-orange shadow/highlight split, 30fps cinematic stabilization, subtle halation |
| `noir_bw` | **Noir B&W** | Hitam-putih dramatis ala street photo | `BW` | `saturation=0`, high contrast (`1.28`), deep blacks, fine film grain (`0.12`) |
