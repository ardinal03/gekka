# Noctis (`com.aex.noctis`) — Consolidated Master Camera Specification (v3.1 Pruned & Execution-Ready)

> **Status**: **Canonical Single Source of Truth (Execution-Ready)** — Konsolidasi final `NEW_RFC.md` v3 + spesifikasi Noctis existing, setelah pemangkasan item berisiko/low-ROI (lihat ADR-019 & Section 1.3).  
> **Brand & IDs**: **Noctis** (*by AEX*) | Package: `com.aex.noctis` | Gallery Album: `DCIM/Noctis` | Icon: Minimalist Gold Lens Ring (`#E5A93B` on `#000000`)  
> **Product Philosophy**: *"Pro Engine, Point-and-Shoot Simplicity"* — seluruh rekayasa *color science*, anti-oversharpening ISP, simulasi optik, & Background Develop bekerja otomatis di balik layar; pengguna non-teknis cukup memilih *vibe* dan menekan *shutter*.  
> **Verification Legend**: `[VERIFIED]` = terverifikasi ada di codebase aktual | `[PARTIAL]` = ada sebagian, perlu perluasan | `[TBD - Verify Against Existing Code]` = target pengembangan v3 yang siap diimplementasikan.

---

## 1. Product Vision, Scope, Stack & Explicit Exclusions

### 1.1 Target Hardware & Retained Scope
- **Personal-first, release-ready** native Android camera & preset app, **100% offline** (zero auth, zero cloud, zero ads, zero `INTERNET` permission, zero broad storage permissions).
- **3-Tier Device Compatibility** (`[VERIFIED]` `DeviceTierClassifier.kt`):
  - **Tier 1 Hero**: **Samsung Galaxy S25 Ultra** (`SM-S938*`) — kalibrasi penuh anti-oversharpening, lensa lengkap, Camera2 Extensions, & automasi *Pro Look*.
  - **Tier 2 Verified**: **Samsung Galaxy Flagships** (S22–S25 & Z Fold/Flip 4–7) — penemuan lensa & Extension adaptif sesuai hardware riil.
  - **Tier 3 Standard Android**: Android 12+ (`minSdk 31`) Camera2 + OpenGL ES 3.2 — graceful fallback dengan banner info halus 1×, tidak pernah di-block.
- **Full Feature Scope Retained**: Foto WYSIWYG (S25U Pro Engine), **Video 4K 30/60fps Live-LUT**, **Gallery Re-Preset Editor** (paritas penuh LUT + Optical FX + Before/After + System Photo Picker), **Smart Hints**, & **Leica-Style Signature Frame** (opt-in, default OFF).

### 1.2 Locked Technology Stack (Preserved 100%)
| Layer / Area | Preserved Decision (`[VERIFIED]`) |
| :--- | :--- |
| **Android SDK & Build** | Android 17 (`compileSdk 37.1`, `targetSdk 37`, `minSdk 31`), Gradle `9.9.4`, Daemon Toolchain JDK 21 (Foojay `1.0.0`), AGP `9.5.3` (Built-in Kotlin `2.5.0`) |
| **UI & Navigation** | Jetpack Compose BOM `2026.12.00`, Navigation Compose, Material Icons Extended, SplashScreen API (`<300ms`), zero fixed portrait lock (Z Fold/large-screen compliant) |
| **Persistence & Serialization** | Jetpack DataStore Preferences (`AppSettings`), Atomic JSON `PresetCatalogDiskStore` + Gson `2.15.0` (`data/consumer-rules.pro` R8-protected), AndroidX ExifInterface |
| **Camera & Graphics** | Native Camera2 HAL + Camera2 Extensions (zero unused CameraX deps), OpenGL ES 3.2 (single-source GLSL ES 3.00 OES + 2D), Headless EGL14 FBO (`OffscreenBitmapProcessor`), Android 12+ `MediaRecorder` + `MediaCodecList` |
| **Permissions & Media** | Play Store compliant: **ONLY** `CAMERA` & `RECORD_AUDIO` (`microphone` optional). Scoped MediaStore (`DCIM/Noctis`) + Android System Photo Picker (`PickVisualMedia`) — zero `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` |

### 1.3 Explicit Non-Goals & Taken-Out RFC Items (ADR-019)
- Tidak ada social feed, preset marketplace, cloud sync, akun user, root/Knox bypass, atau deployment/Play Store release engineering sebelum dipicu user.
- **Resmi Di-Take Out dari Scope v3**:
  1. **RAW DNG Capture (`RAW_SENSOR` + `DngCreator`)** — bentrok dengan Samsung Camera2 Extensions, membebani memori antrean Background Develop, kalah dari Samsung Expert RAW, & kontra-filosofi *point-and-shoot* (dead field `ProOverrides.captureRawDng` dibersihkan saat fase implementasi).
  2. **Diagnostics (`CPU vs GPU`) di dalam App** — memelihara renderer CPU tandingan rawan *color drift* dan nol manfaat bagi user; seluruh pipeline sudah 100% single-source GPU GLSL (`ShaderSources.kt`).
  3. **Histogram, Zebras, & Focus Peaking** — GPU/CPU readback overhead tinggi untuk fitur tersembunyi; `HiddenProBar` (`ISO/SS/MF/WB`) sudah mencukupi kebutuhan Pro darurat.
  4. **Manual `NOISE_REDUCTION_MODE` Override (`MINIMAL`/`OFF`)** — menurunkan chroma NR ISP pada sensor HP memunculkan bintik digital hijau-magenta; cukup pertahankan `EDGE_MODE_OFF` + tekstur organik dari **GPU Film Grain**.

---

## 2. Clean Architecture, Folder Layout & Preserved API Contracts

### 2.1 Compiler-Enforced 4-Module Dependency Rule (`[VERIFIED]`)
```mermaid
flowchart TD
    APP[":app (Presentation UI + DI Composition Root)"] --> DOM[":domain (Pure Kotlin JVM — ZERO android.*)"]
    APP --> DATA[":data (Android Library — Local JSON, DataStore & MediaStore)"]
    APP --> ENG[":engine (Android Library — OpenGL ES 3.2, Camera2 & MediaRecorder)"]
    DATA --> DOM
    ENG --> DOM
```
- **Invariants**:
  1. `:domain` adalah modul `kotlin("jvm")` murni (mustahil mengimpor `android.*`, `:data`, `:engine`, `:app`).
  2. `:data` dan `:engine` hanya bergantung pada `:domain` (decoupled via `BitmapGrader` lambda dari `NoctisAppContainer`).
  3. Hanya `app/.../di/NoctisAppContainer.kt` yang boleh mereferensikan implementasi konkret `:data` & `:engine`; seluruh `ui/*` hanya mengonsumsi `:domain` Use Cases & models.
  4. **Strict SRP**: Satu tanggung jawab per file (`<= ~180 LOC`).

### 2.2 Runtime Data, Optical FX & Background Develop Pipeline
```mermaid
flowchart LR
    C2["Camera2 + Extensions (:engine)<br/>EDGE_MODE_OFF, -0.3EV Daylight [TBD], ~12MP"] --> ST["SurfaceTexture (OES)"]
    C2 --> META["CaptureResult (<=2Hz)"]
    META --> HINT["EvaluateSmartHintUseCase (:domain)"]
    PRE["17 Presets + Optical FX (:domain)"] --> GPU["PresetGlRenderer (:engine)<br/>Color LUT + Crop-Aware Grain + Glow"]
    PRE --> C2
    ST --> GPU
    GPU --> PREV["NoctisViewfinderSurface (:app)<br/>Safe-Drain Idle/Thermal Throttle [TBD] + DateStamp Overlay"]
    GPU --> VID["MediaRecorder MP4 -> MediaRepository (:data)"]
    C2 -->|"JPEG (<150ms shutter)"| BGQ["Background Develop Queue (max 2-3) [TBD]<br/>OffscreenBitmapProcessor (sRGB)"]
    BGQ -->|"Opt-in DateStamp / Frame"| SAVE["MediaStoreSaver (DCIM/Noctis)"]
    GAL["GalleryPhotoReader (sRGB) (:data)"] --> GPU2["OffscreenBitmapProcessor (2D)"]
    GPU2 --> EDIT["Gallery Editor Export (:data)"]
```

### 2.3 Preserved Module & Package Contracts
| Module | Package | Preserved Contracts (`[VERIFIED]`) | Additive v3 Extensions (`[TBD - Verify Against Existing Code]`) |
| :--- | :--- | :--- | :--- |
| `:domain` | `domain.model` | `CameraPreset`, `ColorGradeParams`, `SimpleTweak`, `ResolvedShaderGrade`, `HardwareRecipe`, `AppSettings`, `LensType`, `PhotoAspectRatio`, `DeviceIdentity`, `SmartHint`, `ProOverrides`, `SignatureFrameConfig` | `OpticalFxState` (`GrainLevel`, `glowEnabled`, `dateStampEnabled`), `PresetTab` (`DAILY_PICKS`, `ANALOG`, `CCD_2000S`, `MODERN`, `CUSTOM`), `LensType.STREET_1_5X`, `PhotoAspectRatio.RATIO_3_2`, `SmartHintAction.EnableFlash`, `AppSettings.volumeShutterEnabled`; bersihkan dead field `ProOverrides.captureRawDng` |
| `:domain` | `domain.repository` | `PresetRepository`, `MediaRepository`, `CameraGateway`, `VideoRecorderGateway` | `CameraGateway` probe `evStepSize` (`CONTROL_AE_COMPENSATION_STEP`) + thermal/idle preview hooks |
| `:domain` | `domain.usecase` | 15 Use Cases (`PresetUseCases`, `CoreUseCases`, `CameraUseCases`, `VideoRecordingUseCases`) | `EnqueueBackgroundDevelopUseCase` (bounded non-blocking queue), legacy 12→17 ID resolver pada `ObservePresetsUseCase` / catalog load |
| `:data` | `data.local`, `data.media` | `NoctisSettingsDataStore`, `PresetCatalogDiskStore`, `LocalPresetRepository`, `AndroidMediaRepository`, `MediaStoreSaver`, `GalleryPhotoReader`, `GalleryPreviewLoader`, `SignatureFrameRenderer`, `BitmapGrader` | Legacy ID migration on catalog load, explicit `ColorSpace.Named.SRGB` decode/encode, `DateStampRenderer` (Canvas orientation-aware retro amber `'YY MM DD`) |
| `:engine` | `engine.shader`, `engine.camera`, `engine.video` | `ShaderSources`, `NoctisShaderProgram`, `LutTextureLoader`, `PresetGlRenderer`, `OffscreenBitmapProcessor`, `NoctisViewfinderSurface`, `CameraEngine`, `CameraCapabilityProber`, `CameraSizeSelector`, `FpsRangeSelector`, `CaptureRequestConfigurator`, `SceneMetricsExtractor`, `EglRecordingSurface`, `VideoEncoderSelector`, `LiveLutVideoRecorder` | Aspect/crop-aware grain uniform (`uViewportAspect`), `BackgroundDevelopQueue` serial worker (max 2–3 jobs), `ThermalMonitor` + safe-drain idle FPS controller (drain `updateTexImage()` tiap VSync, skip GPU draw), daylight `-0.3 EV` baseline |
| `:app` | `di`, `ui.*` | `NoctisAppContainer`, `NoctisNavHost`, `CameraScreen`, `LookDrawer`, `PresetCarousel`, `SimpleTweakSheet`, `QuickControlTray`, `AdaptiveLensPills`, `ViewfinderOverlay`, `HiddenProBar`, `GalleryEditorScreen`, `SettingsSheet` | 3-tab + `★ Pilihan` + conditional `Kustom` LookDrawer & Editor, 3 Optical FX toggles, Compose `DateStampOverlayPreview`, beginner lens readout, `4:3/3:2/1:1/16:9/Full` labels, Volume key shutter, hapus tile `Mode Pro` dari `QuickControlTray` & pindahkan ke collapsible `Settings > Lanjutan & Lab` |

---

## 3. Curated 17-Preset Catalog, Navigation & Migration

### 3.1 Tab Navigation Structure (Look Drawer & Gallery Editor)
- **Default Landing Tab**: **`★ Pilihan`** — berisi **5 Daily Picks (⭐)** bawaan saat pertama kali dibuka + seluruh preset favorit user (menghilangkan *choice paralysis* bagi pengguna baru).
- **3 Core Tabs**: **`Analog`** (7 preset) | **`2000s CCD`** (5 preset) | **`Modern`** (5 preset).
- **Conditional Tab**: **`Kustom`** — muncul otomatis hanya jika user menyimpan preset buatan sendiri atau mengimpor `.cube` LUT (`[VERIFIED]`).
- **1-Line Situation Hint**: Setiap preset menampilkan deskripsi singkat 1 baris dalam Bahasa Indonesia di bawah namanya saat dipilih (`CameraPreset.taglineId` `[VERIFIED]` di `LookDrawer.kt:91-106`).
- **Optimasi Asset Ukuran APK**: Gunakan `ColorGradeParams` untuk preset yang dapat direpresentasikan akurat secara parametrik, dan bundle mini-LUT `.cube` **`17×17×17`** secara selektif hanya untuk *film stock* kompleks (`Cinema 2383`, `Cine 800T`, `Gold 200`, `Velvia 50`) agar ukuran APK tetap ramping.

### 3.2 Master 17-Preset Catalog & Auto-Pairing Defaults (`[TBD - Verify Against Existing Code]`)
> **Aturan Auto-Pairing**: Memilih preset otomatis menerapkan default `Grain`, `Glow`, dan `Date Stamp` pada tabel di bawah (serta `HardwareRecipe` / Smart Prompt). Jika user mengubah toggle Optical FX secara manual, override bertahan selama preset aktif hingga user mengganti preset atau menekan `Reset`.

| # | ID | Preset Name (EN) | Tab | ⭐ | 1-Line Situation Hint (ID) | Default Grain | Default Glow | Default Date Stamp | Hidden Hardware / Prompt Pairing |
| :-: | :--- | :--- | :--- | :-: | :--- | :--- | :---: | :---: | :--- |
| 1 | `gold_200` | **Gold 200** | `ANALOG` | ⭐ | Hangat keemasan; paling aman untuk sore hari & foto orang. | `Halus` | `OFF` | `OFF` | `AUTO`, daylight `-0.3 EV`, protected skin vibrance |
| 2 | `superia_400` | **Superia 400** | `ANALOG` | — | Warna segar & kontras; cocok untuk jalanan & cuaca mendung. | `Halus` | `OFF` | `OFF` | `AUTO`, slight green-cyan shadow cast |
| 3 | `cine_800t` | **Cine 800T** | `ANALOG` | ⭐ | Nuansa film malam; memunculkan pendar merah pada lampu kota. | `Halus` | `ON` | `OFF` | `NIGHT` ext (bypass on flash, no extra -0.3 EV cut), warm halation |
| 4 | `koda_64` | **Koda 64** | `ANALOG` | — | Warna klasik & tegas; pas untuk bangunan & cahaya matahari terik. | `OFF` | `OFF` | `OFF` | `HDR` ext, crisp reds/blues, deep shadow roll-off |
| 5 | `velvia_50` | **Velvia 50** | `ANALOG` | — | Warna sangat hidup & dramatis; ideal untuk pemandangan alam & langit. | `OFF` | `OFF` | `OFF` | `HDR` ext, high vibrance/contrast for landscapes |
| 6 | `hp5_400_bw` | **HP5 400 (B&W)** | `ANALOG` | — | Hitam putih klasik yang lembut; bagus untuk ekspresi & candid. | `Halus` | `OFF` | `OFF` | `AUTO`, `saturation=0`, soft midtone latitude, matte black |
| 7 | `trix_400_bw` | **Tri-X 400 (B&W)** | `ANALOG` | — | Hitam putih tegas & dramatis; cocok untuk permainan bayangan. | `Kasar` | `OFF` | `OFF` | `AUTO`, `saturation=0`, punchy street contrast |
| 8 | `cyber_2004` | **Cyber 2004** | `CCD_2000S` | ⭐ | Vibe kamera digital awal 2000-an; pas untuk hangout bareng teman. | `Halus` | `OFF` | `ON` | `AUTO`, cool-cyan CCD highlights, classic digicam roll-off |
| 9 | `finepix_chrome` | **FinePix Chrome** | `CCD_2000S` | — | Warna retro cerah & unik; cocok untuk kafe & objek warna-warni. | `OFF` | `OFF` | `ON` | `AUTO`, punchy retro saturation & warm midtones |
| 10 | `dv_cam_2001` | **DV Cam 2001** | `CCD_2000S` | — | Nuansa rekaman camcorder lama; santai & nostalgik. | `Kasar` | `ON` | `ON` | `AUTO`, softer clarity (`-0.25`), nostalgic 30fps video bias |
| 11 | `dslr_classic` | **DSLR Classic** | `CCD_2000S` | — | Warna natural kamera profesional era 2000-an; pas untuk foto portrait. | `OFF` | `OFF` | `OFF` | `BOKEH` ext (on portrait/3x), natural skin tones |
| 12 | `party_flash` | **Party Flash** | `CCD_2000S` | — | Efek kamera saku dengan flash malam hari (nyalakan flash). | `Halus` | `ON` | `ON` | **Smart Prompt**: `"Nyalakan Flash?"` (`EnableFlash`) jika Flash = OFF |
| 13 | `cinema_2383` | **Cinema 2383** | `MODERN` | ⭐ | Tampilan ala film layar lebar; warna kulit tetap bersih & natural. | `Halus` | `OFF` | `OFF` | `AUTO`, Kodak 2383 teal-warm split, 30fps cinematic video bias |
| 14 | `docu_neutral` | **Docu Neutral** | `MODERN` | ⭐ | Warna jujur & rapi tanpa berlebihan; cocok untuk travel & makanan. | `OFF` | `OFF` | `OFF` | `AUTO`, neutral WB, balanced dynamic range, zero fade |
| 15 | `editorial_matte` | **Editorial Matte** | `MODERN` | — | Lembut ala majalah modern; pas untuk outfit & interior. | `OFF` | `ON` | `OFF` | `AUTO`, lifted matte blacks (`fadeBlack`), soft highlight bloom |
| 16 | `neon_night` | **Neon Night** | `MODERN` | — | Sentuhan biru-ungu modern untuk suasana kota di malam hari. | `OFF` | `ON` | `OFF` | `NIGHT` ext (no extra -0.3 EV cut), cool-violet split, highlight recovery |
| 17 | `leica_mono_bw` | **Leica Mono (B&W)** | `MODERN` | — | Hitam putih bersih & tajam; cocok untuk arsitektur & minimalis. | `OFF` | `OFF` | `OFF` | `AUTO`, `saturation=0`, micro-contrast clarity (`+0.25`), clean blacks |

### 3.3 Legacy 12 → 17 Preset ID Migration Table (`[TBD - Verify Against Existing Code]`)
Menjaga kompatibilitas penuh dengan `NoctisSettingsDataStore` (`lastSelectedPresetId`) & `PresetCatalogDiskStore` (`favoritePresetIds`) dari instalasi sebelumnya tanpa menghapus custom preset user:

| Legacy Built-In ID (12 Old) | Mapped New ID (17 v3) | Migration Rationale |
| :--- | :--- | :--- |
| `leica_natural` | `docu_neutral` | Clean, honest pro color without over-processing |
| `clean_daylight` | `docu_neutral` | Balanced daily neutral rendering |
| `soft_portrait` | `dslr_classic` | Natural portrait skin tones & bokeh pairing |
| `golden_skin` | `gold_200` | Warm golden skin highlights for people & golden hour |
| `portra_warm` | `gold_200` | Warm pastel analog film latitude |
| `fuji_classic` | `superia_400` | Fresh Japanese film greens & street contrast |
| `kyoto_night` | `cine_800t` | Cinematic night halation & city highlight control |
| `concert_5x` | `neon_night` | High-contrast night stage & neon city look |
| `cafe_moody` | `editorial_matte` | Soft warm interior & muted matte tones |
| `food_pop` | `finepix_chrome` | Vibrant retro color pop for cafes & food |
| `cinema_teal` | `cinema_2383` | Theatrical print film color for photo & video |
| `noir_bw` | `trix_400_bw` | Dramatic high-contrast street B&W |

### 3.4 `.cube` 3D LUT Import Contract (`[VERIFIED]`)
- `CubeLutParser` mendukung Adobe `.cube` standar (`TITLE`, `LUT_3D_SIZE` 2..65 — umum 17/32/33/64, `DOMAIN_MIN`, `DOMAIN_MAX`), streaming line-by-line di `Dispatchers.IO`, menolak 1D LUT & tabel cacat.
- File tersimpan aman di internal `filesDir/luts/<uuid>.cube` dengan batas ukuran `12 MB`, canonical path containment, dan reference-counted deletion (`PresetCatalogDiskStore` & `LocalPresetRepository`).
- Diunggah ke GPU sebagai `GL_TEXTURE_3D` (`GL_LINEAR`, `GL_CLAMP_TO_EDGE`) via `LutTextureLoader` pada texture unit `1` (dengan dummy `1x1x1` 3D LUT fallback untuk kepatuhan Adreno ES 3.0).

---

## 4. Modular Processing: Color Engine vs. Optical FX & Shared Shaders

### 4.1 Pemisahan Color Engine & 3 Toggle Optical FX
1. **Color Engine (3D LUT `.cube` + `ColorGradeParams`)**: Mengatur kurva kontras, warna kulit, *highlight roll-off*, dan *color grading* preset. Intensitas dikontrol via slider **`Kekuatan` (`0%..100%`)**.
2. **Optical FX Layer (3 Toggle Sederhana di `LookDrawer` & `GalleryEditorScreen`)**:
   - **`Grain` (Tekstur Film)**: `OFF` (`0.00`) | `Halus` (`~0.07`) | `Kasar` (`~0.18`) — **aspect- & crop-aware** (`[TBD - Verify Against Existing Code]`): ukuran butiran diskalakan terhadap `uViewportAspect` (menggantikan fixed virtual grid `1200x1600` di `ShaderSources.kt:139-145`) agar tekstur konsisten di `4:3`, `3:2`, `1:1`, `16:9`, `Full`, & Gallery Editor.
   - **`Glow` (Pendar Cahaya)**: `OFF` (`0.00`) | `ON` (mengaktifkan *soft highlight bloom / halation* sesuai profil preset atau default `~0.22`) `[TBD - Verify Against Existing Code]`.
   - **`Date Stamp` (Tanggal Retro)**: `OFF` | `ON` — gaya retro 90s/2000s **amber-orange monospace** format `'YY MM DD` (mis. `'26 12 28`) dengan pendar halus di **pojok kanan-bawah relatif terhadap orientasi upright foto** (*portrait* & *landscape* via `DeviceOrientationTracker` / EXIF). Dirender sebagai **Compose overlay** di *live viewfinder* dan **Android Canvas (`DateStampRenderer`)** saat *photo capture* & *Gallery Editor* (default **OFF di Video**) `[TBD - Verify Against Existing Code]`.
   - **Independensi dengan Signature Frame**: `Date Stamp` (di dalam foto) dan `Leica Signature Frame` (border putih/hitam di bawah foto) bersifat **independen** dan dapat aktif terpisah maupun bersamaan.

### 4.2 Zero-Jargon Human Controls (`SliderMapper`)
| Lokasi UI | Label (ID) | Field / Model | Rentang | Pemetaan Efektif ke Pipeline |
| :--- | :--- | :--- | :--- | :--- |
| `LookDrawer` & `Editor` | **Kekuatan** | `SimpleTweak.intensity` `[VERIFIED]` | `0%..100%` | `mix(originalRgb, gradedRgb, uIntensity)` |
| `LookDrawer` & `Editor` | **Grain** / **Glow** / **Date Stamp** | `OpticalFxState` `[TBD]` | `OFF/Halus/Kasar`, `OFF/ON`, `OFF/ON` | Mengatur `uGrain`, `uHalation`, & `DateStampRenderer` / overlay |
| `SimpleTweakSheet` | **Terang / Gelap** *(Ikon Matahari)* | `SimpleTweak.brightness` `[VERIFIED]` | `-100..+100` | Menambah `brightness * 0.55` ke `uExposure` + shadow recovery halus *(di viewfinder juga ada EV Sun rail 1:1)* |
| `SimpleTweakSheet` | **Hangat / Dingin** | `SimpleTweak.warmth` `[VERIFIED]` | `-100..+100` | Menambah `warmth * 0.45` ke `uWarmth` (bukan angka Kelvin) |
| `SimpleTweakSheet` | **Tajam / Lembut** | `SimpleTweak.clarity` `[VERIFIED]` | `-100..+100` | Menambah `clarity * 0.60` ke `uClarity` (negatif = lembut ala Leica/film) |

### 4.3 Shared GLSL ES 3.00 Uniform Contract (`ShaderSources.kt`)
Viewfinder OES, Video MediaRecorder Surface, Photo Capture FBO, dan Gallery Editor 2D mengompilasi `GRADE_COMMON_GLSL` yang **100% identik** (`[VERIFIED]`):
- **Existing Uniforms (`[VERIFIED]`)**: `uIntensity`, `uExposure`, `uContrast`, `uHighlights`, `uShadows`, `uWarmth`, `uTint`, `uSaturation`, `uVibrance`, `uClarity`, `uGrain`, `uHalation`, `uVignette`, `uFadeBlack`, `uHasLut`, `uLutSize` (half-texel `(N-1)/N + 0.5/N`), `uLutDomainMin`, `uLutDomainMax`, `uLutTex` (`sampler3D` unit 1), `uTimeSec`, `uTexelSize`, `uBlurAmount` (25-tap Vogel-spiral frosted blur khusus transisi flip kamera; `0.0` saat idle/capture/video).
- **Additive v3 Uniform (`[TBD - Verify Against Existing Code]`)**: `uViewportAspect` untuk menskalakan grain secara proporsional terhadap rasio crop aktif (`4:3`, `3:2`, `1:1`, `16:9`, `Full`).
- **Performance Guard (`[VERIFIED]`)**: 4-tap neighbor sampling otomatis di-skip bila `uClarity == 0` dan `uHalation == 0`.

---

## 5. S25 Ultra Automation, Camera2 Engine, Lenses & Smart Hints

### 5.1 Otomatisasi "Pro Look" di Balik Layar (Zero User Setup)
| Optimasi | Status Codebase | Kontrak Teknis & Perilaku |
| :--- | :---: | :--- |
| **Anti-Oversharpening ISP** | `[VERIFIED]` | `EDGE_MODE_OFF` aktif (`CaptureRequestConfigurator.kt:60-62`, `BuiltInPresets.kt`). `NOISE_REDUCTION_MODE` dibiarkan default ISP agar chroma noise sensor HP tetap bersih lalu diberi tekstur organik via GPU Grain. |
| **Daylight Natural Exposure (`-0.3 EV`)** | `[TBD - Verify Against Existing Code]` | Probe `CONTROL_AE_COMPENSATION_STEP` di `CameraCapabilityProber` untuk menghitung offset terdekat ke `-0.3 EV` sebagai baseline natural pada mode standar/siang (`AUTO`/`HDR`), **tanpa** memotong ekstra saat `NIGHT` Extension aktif; tetap bisa di-override penuh oleh user via EV Sun rail / slider. |
| **Resolusi Optimal (~12MP)** | `[VERIFIED]` | `CameraSizeSelector.kt:19,52-69` (`MAX_STILL_EDGE = 4096`, fallback `4000×3000`). Menjaga shutter instan dan menekan panas saat memotret di luar ruangan. |
| **WYSIWYG & Konsistensi sRGB** | `[TBD - Verify Against Existing Code]` | Paksa `ColorSpace.Named.SRGB` secara eksplisit saat decode (`BitmapFactory.Options.inPreferredColorSpace`), FBO readback (`Bitmap.createBitmap(..., SRGB)`), & kompresi JPEG output agar warna 100% akurat di Instagram/WhatsApp. |
| **Background Develop Queue** | `[TBD - Verify Against Existing Code]` | Pisahkan tahap *Camera2 JPEG acquisition* dari tahap *GPU LUT + Optical FX + Date Stamp + Signature Frame + MediaStore save* dalam **bounded serial queue (`max 2–3 in-flight jobs`, `limitedParallelism(1)`)** agar RAM aman dari OOM spike & EGL context thread-safe; tampilkan shimmer progress di mini-thumbnail, backpressure halus saat penuh, & flush aman saat app masuk background. |
| **Safe-Drain Idle FPS & Thermal Throttle** | `[TBD - Verify Against Existing Code]` | **(1) Safe-Drain Idle FPS**: setelah `10 detik` idle tanpa sentuhan/rekam, **tetap panggil `st.updateTexImage()` di tiap VSync** (mencegah Samsung `BokehExt ETIMEDOUT -110`), namun **skip GPU draw / `eglSwapBuffers`** (render 1 dari 4 frame → ~15fps); **(2) Thermal Listener (`PowerManager.OnThermalStatusChangedListener`)**: `MODERATE` → turunkan draw FPS & matikan preview *Glow*; `SEVERE` → info halus non-intrusif & pause heavy live FX di preview sementara *capture pipeline* tetap me-render preset penuh. |
| **Camera2 Extensions & Flash Safety** | `[VERIFIED]` | `AUTO` / `NIGHT` / `BOKEH` / `HDR` dengan fallback otomatis ke Camera2 standar bila lensa tak mendukung, serta bypass otomatis `CameraExtensionSession` saat `Flash = ON/AUTO` agar 2-stage `AE_PRECAPTURE` flash metering akurat. |

### 5.2 Adaptive Multi-Lens Mapping & Beginner-Friendly Labels
Hanya lensa yang didukung `DeviceCameraCapabilities` perangkat yang tampil di **Right-Center Vertical Zoom Rail** (`10x` atas → `0.6x` bawah). Rail menampilkan angka zoom ringkas; readout aktif menampilkan **label ramah pemula** (`"Street 35mm · 1.5×"`):

| Zoom Pill | `LensType` | Label Pemula (ID) | Fungsi / Keterangan | S25 Ultra Hardware & Status |
| :--- | :--- | :--- | :--- | :--- |
| `0.6x` | `ULTRAWIDE` | **Wide** | Pemandangan & Macro | 50MP Ultrawide AF `[VERIFIED]` |
| `1x` | `WIDE` | **Normal** | Harian | 200MP Main (12MP binned stream) `[VERIFIED]` |
| `1.5x` | `STREET_1_5X` | **Street** *(35mm)* | Kafe & Jalanan | In-sensor crop 1.5× pada Main — menggantikan slot pill `2x` (`2x` tetap mulus via pinch & vertical ruler) `[TBD - Verify Against Existing Code]` |
| `3x` | `TELE_3X` | **Portrait** *(67mm)* | Foto Orang | 10MP 3x Telephoto `[VERIFIED]` |
| `5x` | `PERISCOPE_5X` | **Zoom** *(115mm)* | Jarak Jauh | 50MP 5x Periscope `[VERIFIED]` |
| `10x` | `ZOOM_10X` | **Super Zoom** *(230mm)* | Jarak Sangat Jauh | Optical-quality crop pada 5x Periscope (khusus perangkat Periscope) `[VERIFIED]` |
| `Selfie` | `FRONT` | **Depan** | Selfie & Vlog | 12MP Front AF + 2-phase vertical 3D GPU frosted-blur flip `[VERIFIED]` |

### 5.3 Classic Aspect Ratios (`PhotoAspectRatio`)
Label UI distandarisasi ke konvensi kamera klasik (secara internal tetap otomatis menyesuaikan orientasi *portrait* maupun *landscape* via `AspectRatioCropMath` `[VERIFIED]`):
- **`4:3`** *(Default — Digicam / Klasik)* `[VERIFIED]`
- **`3:2`** *(Film 35mm — `PhotoAspectRatio.RATIO_3_2`)* `[TBD - Verify Against Existing Code]`
- **`1:1`** *(Kotak)* `[VERIFIED]`
- **`16:9`** *(Sinematik)* `[VERIFIED]`
- **`Full`** *(Layar Penuh — opsi ke-5 opsional)* `[VERIFIED]`

### 5.4 Smart Hints Engine (`SmartHintEvaluator`) & Flash Prompt
Berjalan dari `SceneMetrics` throttled `<= 2 Hz` dengan dwell `>= 1.5s`, cooldown `>= 8s`, max 1 chip melayang tanpa background (swipe horizontal `>56dp` untuk tutup):

| Kondisi Pemicu | Aksi (`SmartHintAction`) | Copy Indonesia (Zero-Jargon) | Status |
| :--- | :--- | :--- | :---: |
| Preset `party_flash` dipilih & `flashMode == OFF` | `EnableFlash` *(baru)* | `"Nyalakan Flash untuk Party Flash?"` | `[TBD - Verify Against Existing Code]` |
| Cahaya redup (`iso >= 1600` / low AE) & bukan preset malam | `ApplyPreset("cine_800t")` | `"Cahaya redup — coba Cine 800T"` | `[PARTIAL]` *(remap ID)* |
| Wajah terdeteksi (`faceCount >= 1`, area `>= 8%`) & lensa `1x` & bukan portrait | `SwitchLensAndPreset(TELE_3X, "dslr_classic")` *(atau `gold_200` tanpa 3x)* | `"Foto orang? Coba Portrait 3x"` | `[PARTIAL]` *(remap ID)* |
| Objek sangat dekat (`focusDistanceDiopters >= 7.0f`, `< ~14 cm`) & lensa `1x` | `SwitchLens(ULTRAWIDE)` | `"Objek dekat — pindah ke Wide Macro"` | `[VERIFIED]` |
| Zoom tinggi (`>= 4.5x`) di kondisi gelap & bukan `cine_800t`/`neon_night` | `ApplyPreset("cine_800t")` | `"Zoom malam — coba Cine 800T"` | `[PARTIAL]` *(remap ID)* |

### 5.5 Video Recording Live-LUT Pipeline (`[VERIFIED]`)
- Resolusi: **4K (`3840×2160`)** default atau **1080p**; Frame rate: **30fps** & **60fps**, dipaksa `ExtensionMode.AUTO` demi FPS tinggi & stabilisasi.
- `PresetGlRenderer` merender frame OES secara sinkron ke Preview Surface & `EglRecordingSurface` (`MediaRecorder`) dengan monotonic `st.timestamp` PTS, hardware AVC `VideoEncoderSelector` + `orientationHint`, & fallback mic bisu. `Date Stamp` default OFF saat merekam video.

---

## 6. UI/UX Specification ("Pro Engine, Point-and-Shoot Simplicity")

### 6.1 Visual Tokens & Editorial Ergonomics (`[VERIFIED]`)
- **Aesthetic**: Dark Pro-Minimalist (Leica / Halide × One UI 7 × Pixel 9 Pro) — AMOLED `#000000`, Warm Amber/Gold `#E5A93B`, Elevated `#121214`, Text Primary `#F5F5F7`, Secondary `#9A9AA3`, Shutter Red `#E53935`.
- **Zero-Pill Seamless Chrome**: Tanpa capsule/border ramai; seluruh HUD melayang dengan *drop shadow* tajam di atas *ultra-whisper scrim* (`0%→45%` idle, `82%` saat drawer buka), **0px Shutter shift**, touch target minimum `48dp`.
- **Ergonomi Satu Tangan**: Seluruh kontrol di zona jempol bawah + Right-Center Vertical Zoom Rail + **Tombol Volume sebagai Shutter Fisik** (default ON untuk Foto/Video, bisa dimatikan di Settings) `[TBD - Verify Against Existing Code]`.

### 6.2 Screen & Component Tree (Pruned v3.1)
```text
NoctisNavHost
├── CameraScreen (100% Zero-Jargon Main Surface)
│   ├── WhisperTopStatusStrip (Active-only bare format label e.g. "4:3 · 12MP" + Amber override tokens)
│   ├── FixedFullScreenViewfinder (0dp edge-to-edge GPU sub-viewport + 2-phase 3D flip blur + 170ms shutter curtain)
│   │   ├── ViewfinderHudOverlays (3×3 Grid + Waterpass, Focus Reticle + 1:1 EV Sun Rail, Pinch Zoom / Look Flash)
│   │   ├── DateStampOverlayPreview [TBD] (Compose upright retro amber preview when Date Stamp ON)
│   │   ├── SmartHintChip (floating whisper hint incl. "Nyalakan Flash?" for Party Flash)
│   │   └── Gestures: Pinch zoom | Tap focus + Sun EV drag | Horizontal preset swipe | Vertical flip | Volume Shutter [TBD]
│   ├── RightCenterVerticalZoomRail (`10x..0.6x` stops + Vertical Tick Ruler + beginner active readout e.g. "Street 35mm · 1.5×")
│   └── BottomOneHandedThumbDeck (0px Shutter shift, universal outside-tap dismiss)
│       ├── IDLE: optional `HiddenProBar` (ONLY if enabled in Settings > Lanjutan & Lab) + bare `● Active Look ⌃` & `⊞`
│       ├── FLYING_MENU (`QuickControlTray` — 100% zero-jargon): `Flash`, `Rasio (4:3/3:2/1:1/16:9/Full)` / `Kualitas`, `Timer`, `Terang/Gelap (EV)`, `Grid + Level`, `Frame`, `Setelan` (Mode Pro tile DIHAPUS!)
│       ├── FILTER_STUDIO (`LookDrawer`):
│       │   ├── Category Tabs: `★ Pilihan` | `Analog` | `2000s CCD` | `Modern` | (`Kustom`)
│       │   ├── 1-Line Situation Hint (ID) + `Atur` button -> `SimpleTweakSheet`
│       │   ├── `Kekuatan` Slider (0–100%) + 3 Simple Optical FX Toggles (`Grain: OFF/Halus/Kasar`, `Glow: OFF/ON`, `Date Stamp: OFF/ON`) [TBD]
│       │   └── Frame-0 centered `PresetCarousel`
│       ├── BottomThumbBar: Pop-in Preview thumbnail (+ Background Develop shimmer [TBD]) | Immovable `78dp` Shutter | Flip `180°`
│       └── BottomModeRow (below Shutter): borderless `FOTO     VIDEO`
├── SimpleTweakSheet (In-tree `NoctisBottomSheet`)
│   ├── Slider: `Terang / Gelap` (ikon Matahari, -100..+100)
│   ├── Slider: `Hangat / Dingin` (-100..+100)
│   ├── Slider: `Tajam / Lembut` (-100..+100)
│   └── Actions: `Reset` | `Simpan Preset Baru`
├── GalleryEditorScreen (100% Parity: Color LUT + 3 Optical FX Toggles + Signature Frame)
│   ├── EditorTopBar (`Batal` | Photo Picker `48dp` | `Simpan`)
│   ├── EditorPhotoCanvas (Press-and-hold Before/After + live Date Stamp & Signature Frame preview)
│   └── EditorControlDock (Tabs `★ Pilihan/Analog/2000s CCD/Modern/Kustom` + `Kekuatan` + 3 Optical FX Toggles + `Atur | Frame | Impor .cube`)
└── SettingsSheet (Clean Surface + Collapsible `Lanjutan & Lab`)
    ├── Device Tier Status Card ("Terkalibrasi Penuh: Galaxy S25 Ultra")
    ├── `Import Filter (.cube LUT)` & `Kelola Preset Saya` (rename / delete)
    ├── `Frame Signature` (Switch default OFF + gaya Putih/Hitam; independen dari Date Stamp)
    ├── `Kualitas Video` (`4K 30fps` / `4K 60fps` / `1080p`)
    ├── `Tombol Volume untuk Jepret` (Switch default ON) [TBD]
    ├── ▼ `Lanjutan & Lab` (Collapsible — Default TERTUTUP & OFF) [TBD]
    │   └── `Mode Pro (Kontrol Manual)` — membuka `HiddenProBar` (`ISO`, `SS`, `MF`, `WB Kelvin`)
    └── Footer: `Noctis — by AEX`
```

### 6.3 Copy & Language Rules
- **Nama Preset**: Bahasa Inggris estetik singkat (`Gold 200`, `Cine 800T`, `Cyber 2004`, `Cinema 2383`, `Docu Neutral`).
- **Seluruh UI, Situation Hints, Sliders, Optical FX, & Smart Hints**: Bahasa Indonesia kasual ramah pengguna awam, nol jargon fotografi (*Kekuatan, Terang/Gelap, Hangat/Dingin, Tajam/Lembut, Halus/Kasar, Nyalakan Flash?*).
- **Pengecualian Terisolasi**: Singkatan teknis (`ISO`, `SS`, `MF`, `WB`) hanya muncul di dalam sub-menu terlipat **`Settings > Lanjutan & Lab`** dan bar **`HiddenProBar`** saat diaktifkan.

---

## 7. Execution-Ready Verification Ledger (`[VERIFIED]` vs `[TBD]`)

| Fase | Domain | Requirement | Status | Codebase Evidence / Implementation Plan |
| :---: | :--- | :--- | :---: | :--- |
| — | **Camera2** | ~12MP default still resolution (`MAX_STILL_EDGE = 4096`) | `[VERIFIED]` | `CameraSizeSelector.kt:19,52-69`, `CameraEngine.kt:730-736` |
| — | **Camera2** | Anti-oversharpening `EDGE_MODE_OFF` | `[VERIFIED]` | `CaptureRequestConfigurator.kt:60-62`, `CameraUseCases.kt:41-43` |
| — | **Color** | Single-source GLSL ES 3.00 OES + 2D parity & `.cube` 3D LUT | `[VERIFIED]` | `ShaderSources.kt`, `NoctisShaderProgram.kt`, `OffscreenBitmapProcessor.kt`, `CubeLutParser.kt` |
| — | **Presets** | 1-line Indonesian situation hint per preset | `[VERIFIED]` | `CameraPreset.taglineId`, `LookDrawer.kt:91-106`, `NoctisStringMapper.kt:64-92` |
| **V3-A** | **Presets** | 17 preset (3 tab + `★ Pilihan` 5 Daily Picks + `Kustom` + 12→17 migration + selective `17³` LUTs) | `[TBD - Verify Against Existing Code]` | Ganti 12 preset `BuiltInPresets.kt`, tambah `PresetTab`, mapper migrasi, & tab `LookDrawer`/`GalleryEditor` |
| **V3-A** | **Optical FX** | 3 Toggle (`Grain OFF/Halus/Kasar`, `Glow OFF/ON`, `Date Stamp OFF/ON`) + Auto-Pairing + Crop-Aware Grain (`uViewportAspect`) | `[TBD - Verify Against Existing Code]` | Tambah `OpticalFxState`, update `ShaderSources.kt:139-145`, buat `DateStampRenderer` (Canvas) + Compose overlay |
| **V3-B** | **Lenses & Ratios** | `1.5x Street (35mm)` gantikan slot `2x` + label pemula readout + `RATIO_3_2` (`4:3/3:2/1:1/16:9/Full`) | `[TBD - Verify Against Existing Code]` | Update `LensType`, `LensSelectionPolicy`, `AdaptiveLensPills`, `PhotoAspectRatio`, `AspectRatioCropMath` |
| **V3-B** | **Hints & UX** | Smart Hints remap 17 preset + `EnableFlash` (`Party Flash`), Volume Shutter, hapus `Mode Pro` dari `QuickControlTray` → collapsible `Settings > Lanjutan & Lab` (hapus dead `captureRawDng`) | `[TBD - Verify Against Existing Code]` | Update `SmartHintEvaluator`, `MainActivity`, `QuickControlTray`, `SettingsSheet`, `CameraModels` |
| **V3-C** | **S25U Color & EV** | Explicit `ColorSpace.Named.SRGB` + Daylight `-0.3 EV` via `CONTROL_AE_COMPENSATION_STEP` (skip on `NIGHT`) | `[TBD - Verify Against Existing Code]` | Update `GalleryPhotoReader`, `OffscreenBitmapProcessor`, `MediaStoreSaver`, `CameraCapabilityProber`, `CaptureRequestConfigurator` |
| **V3-D** | **Background & Power** | Background Develop bounded serial queue (`max 2–3 jobs`, shimmer thumbnail, safe flush) + Safe-Drain Idle FPS (`10s → 15fps`) + `PowerManager` Thermal Listener | `[TBD - Verify Against Existing Code]` | Tambah `BackgroundDevelopQueue`, update `CameraViewModel`, `NoctisViewfinderSurface`, `ThermalMonitor` |

---

## 8. Ringkasan Diff & Perubahan Utama (Existing M0–M5 vs. Final Pruned v3.1)

| Area | Kondisi Existing (M0–M5) | Spesifikasi Final Execution-Ready (v3.1) |
| :--- | :--- | :--- |
| **Struktur Dokumen** | 5 spec domain terpisah + draft `NEW_RFC.md` | **1 Master Spec Final** (`docs/NOCTIS_CAMERA_SPEC.md`); dokumen lama & `NEW_RFC.md` ditandai *Superseded / Archived* |
| **Katalog Preset** | 12 preset dalam 8 kategori datar | **17 preset** dalam **3 tab** (`Analog`, `2000s CCD`, `Modern`) + **`★ Pilihan`** (5 Daily Picks ⭐ + favorit) + **`Kustom`** + **migrasi 12→17** + selective `17³` `.cube` LUT |
| **Efek Optik** | `grain` & `halation` kaku di preset; grain fixed `1200x1600`; tanpa `Date Stamp` | **3 toggle Optical FX** (`Grain` crop-aware, `Glow`, `Date Stamp` retro amber orientation-aware) dengan **Auto-Pairing** default per preset; independen dari Signature Frame |
| **Surface Zero-Jargon & Pro** | `Mode Pro` ada di `QuickControlTray`; `SettingsSheet` datar; dead `captureRawDng` | **Hapus tile `Mode Pro` dari `QuickControlTray`**; bungkus `Mode Pro` dalam collapsible **`Settings > Lanjutan & Lab`**; **take out** RAW DNG, Diagnostics CPU vs GPU, Histogram/Zebras/Focus Peaking, & manual `NOISE_REDUCTION_MODE` |
| **Lensa, Rasio & Smart Hints** | `0.6x/1x/2x/3x/5x/10x` angka mentah; `3:4/9:16/1:1/Full`; 5 hint ID lama | `0.6x Wide`, `1x Normal`, **`1.5x Street (35mm)`**, `3x Portrait`, `5x Zoom`, + `10x Super Zoom`; rasio **`4:3`, `3:2`, `1:1`, `16:9`, `Full`**; remap Smart Hints + **`EnableFlash`** (`Party Flash`) + **Volume Shutter** |
| **Otomatisasi S25 Ultra** | `EDGE_MODE_OFF` & ~12MP; capture blocking; EV `0`; sRGB implisit; tanpa thermal/idle throttling | Tambah **daylight `-0.3 EV`**, **explicit `sRGB`**, **Background Develop** serial queue (`max 2–3 jobs`), & **Safe-Drain Idle FPS + Thermal Listener** |
| **Scope Dipertahankan** | Video 4K 30/60fps live-LUT, Gallery Re-Preset Editor, 3-Tier Galaxy Support, Leica Signature Frame | **100% Dipertahankan** dengan paritas penuh Color LUT + 3 Optical FX di Gallery Editor & zero-permission Play Store compliance |
