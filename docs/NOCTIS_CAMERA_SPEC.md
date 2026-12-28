# Noctis (`com.aex.noctis`) — Consolidated Master Camera Specification (v3 Final)

> **Status**: **Canonical Single Source of Truth** (Consolidates `NEW_RFC.md` v3 + `PROJECT_BRIEF`, `ARCHITECTURE`, `PRESET_SPEC`, `CAMERA2_S25U_SPEC`, `UI_UX_SPEC`)  
> **Brand & IDs**: **Noctis** (*by AEX*) | Package: `com.aex.noctis` | Gallery Album: `DCIM/Noctis` | Icon: Minimalist Gold Lens Ring (`#E5A93B` on `#000000`)  
> **Product Philosophy**: *"Pro Engine, Point-and-Shoot Simplicity"* — seluruh rekayasa *color science*, anti-oversharpening ISP, simulasi optik, & Background Develop bekerja otomatis di balik layar; pengguna non-teknis cukup memilih *vibe* dan menekan *shutter*.  
> **Verification Legend**: `[VERIFIED]` = terverifikasi ada di codebase aktual | `[PARTIAL]` = ada sebagian di codebase, perlu perluasan | `[TBD - Verify Against Existing Code]` = target v3 yang belum terimplementasi / perlu verifikasi saat eksekusi kode.

---

## 1. Product Vision, Scope & Preserved Stack

### 1.1 Target Hardware & Positioning
- **Personal-first, release-ready** native Android camera & preset app, **100% offline** (zero auth, zero cloud, zero ads, zero `INTERNET` permission, zero broad storage permissions).
- **3-Tier Device Compatibility** (`[VERIFIED]` `DeviceTierClassifier.kt`):
  - **Tier 1 Hero**: **Samsung Galaxy S25 Ultra** (`SM-S938*`) — kalibrasi penuh anti-oversharpening, lensa lengkap, Camera2 Extensions, & automasi *Pro Look*.
  - **Tier 2 Verified**: **Samsung Galaxy Flagships** (S22–S25 & Z Fold/Flip 4–7) — penemuan lensa & Extension adaptif sesuai hardware riil.
  - **Tier 3 Standard Android**: Android 12+ (`minSdk 31`) Camera2 + OpenGL ES 3.2 — graceful fallback dengan banner info halus 1×, tidak pernah di-block.
- **Full Feature Scope Retained**: Foto WYSIWYG (S25U Pro Engine), **Video 4K 30/60fps Live-LUT**, **Gallery Re-Preset Editor** (paritas penuh LUT + Optical FX + Before/After + System Photo Picker), **Smart Hints**, & **Leica-Style Signature Frame** (opt-in, default OFF).
- **Explicit Non-Goals**: Tidak ada social feed, preset marketplace, cloud sync, akun user, root/Knox bypass, atau deployment/Play Store release engineering sebelum dipicu user.

### 1.2 Locked Technology Stack (Preserved 100%)
| Layer / Area | Preserved Decision (`[VERIFIED]`) |
| :--- | :--- |
| **Android SDK & Build** | Android 17 (`compileSdk 37.1`, `targetSdk 37`, `minSdk 31`), Gradle `9.9.4`, Daemon Toolchain JDK 21 (Foojay `1.0.0`), AGP `9.5.3` (Built-in Kotlin `2.5.0`) |
| **UI & Navigation** | Jetpack Compose BOM `2026.12.00`, Navigation Compose, Material Icons Extended, SplashScreen API (`<300ms`), zero fixed portrait lock (Z Fold/large-screen compliant) |
| **Persistence & Serialization** | Jetpack DataStore Preferences (`AppSettings`), Atomic JSON `PresetCatalogDiskStore` + Gson `2.15.0` (`data/consumer-rules.pro` R8-protected), AndroidX ExifInterface |
| **Camera & Graphics** | Native Camera2 HAL + Camera2 Extensions (zero unused CameraX deps), OpenGL ES 3.2 (single-source GLSL ES 3.00 OES + 2D), Headless EGL14 FBO (`OffscreenBitmapProcessor`), Android 12+ `MediaRecorder` + `MediaCodecList` |
| **Permissions & Media** | Play Store compliant: **ONLY** `CAMERA` & `RECORD_AUDIO` (`microphone` optional). Scoped MediaStore (`DCIM/Noctis`) + Android System Photo Picker (`PickVisualMedia`) — zero `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` |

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
  2. `:data` dan `:engine` hanya bergantung pada `:domain` (tidak saling tahu; decoupled via `BitmapGrader` lambda yang disuntikkan oleh `NoctisAppContainer`).
  3. Hanya `app/.../di/NoctisAppContainer.kt` yang boleh mereferensikan implementasi konkret `:data` & `:engine`; seluruh `ui/*` hanya mengonsumsi `:domain` Use Cases & models.
  4. **Strict SRP**: Satu tanggung jawab per file (`<= ~180 LOC`).

### 2.2 Runtime Data, Optical FX & Background Develop Pipeline
```mermaid
flowchart LR
    C2["Camera2 + Extensions (:engine)<br/>EDGE_MODE_OFF, -0.3EV [TBD], ~12MP"] --> ST["SurfaceTexture (OES)"]
    C2 --> META["CaptureResult (<=2Hz)"]
    META --> HINT["EvaluateSmartHintUseCase (:domain)"]
    PRE["17 Presets + Optical FX (:domain)"] --> GPU["PresetGlRenderer (:engine)<br/>Color LUT + Grain/Glow/DateStamp"]
    PRE --> C2
    ST --> GPU
    GPU --> PREV["NoctisViewfinderSurface (:app)<br/>Idle/Thermal Throttling [TBD]"]
    GPU --> VID["MediaRecorder MP4 -> MediaRepository (:data)"]
    C2 -->|"JPEG (<150ms shutter)"| BGQ["Background Develop Queue [TBD]<br/>OffscreenBitmapProcessor (sRGB)"]
    BGQ -->|"Opt-in DateStamp / Frame"| SAVE["MediaStoreSaver (DCIM/Noctis)"]
    GAL["GalleryPhotoReader (:data)"] --> GPU2["OffscreenBitmapProcessor (2D)"]
    GPU2 --> EDIT["Gallery Editor Export (:data)"]
```

### 2.3 Preserved Module & Package Contracts
| Module | Package | Preserved Contracts (`[VERIFIED]`) | Additive v3 Extensions (`[TBD - Verify Against Existing Code]`) |
| :--- | :--- | :--- | :--- |
| `:domain` | `domain.model` | `CameraPreset`, `ColorGradeParams`, `SimpleTweak`, `ResolvedShaderGrade`, `HardwareRecipe`, `AppSettings`, `LensType`, `PhotoAspectRatio`, `DeviceIdentity`, `SmartHint`, `ProOverrides`, `SignatureFrameConfig` | `OpticalFxState` (`GrainLevel`, `glowEnabled`, `dateStampEnabled`), `PresetTab` (`DAILY_PICKS`, `ANALOG`, `CCD_2000S`, `MODERN`, `CUSTOM`), `LensType.STREET_1_5X`, `PhotoAspectRatio.RATIO_3_2`, `SmartHintAction.EnableFlash`, `AdvancedLabSettings` (`captureRawDng`, `showHistogram`, `showZebras`, `showFocusPeaking`, `enableDiagnostics`, `volumeShutterEnabled`) |
| `:domain` | `domain.repository` | `PresetRepository`, `MediaRepository`, `CameraGateway`, `VideoRecorderGateway` | `CameraGateway` hooks for thermal/idle FPS cap, EV step query (`CONTROL_AE_COMPENSATION_STEP`), & optional RAW DNG stream |
| `:domain` | `domain.usecase` | 15 Use Cases (`PresetUseCases`, `CoreUseCases`, `CameraUseCases`, `VideoRecordingUseCases`) | `EnqueueBackgroundDevelopUseCase` (non-blocking capture queue), legacy 12→17 ID resolver inside `ObservePresetsUseCase` / catalog migration |
| `:data` | `data.local`, `data.media` | `NoctisSettingsDataStore`, `PresetCatalogDiskStore`, `LocalPresetRepository`, `AndroidMediaRepository`, `MediaStoreSaver`, `GalleryPhotoReader`, `GalleryPreviewLoader`, `SignatureFrameRenderer`, `BitmapGrader` | Legacy ID migration on catalog load, explicit `ColorSpace.Named.SRGB` decode/encode, `DateStampRenderer` (orientation-aware), `DngMediaSaver` (when `captureRawDng` ON) |
| `:engine` | `engine.shader`, `engine.camera`, `engine.video` | `ShaderSources`, `NoctisShaderProgram`, `LutTextureLoader`, `PresetGlRenderer`, `OffscreenBitmapProcessor`, `NoctisViewfinderSurface`, `CameraEngine`, `CameraCapabilityProber`, `CameraSizeSelector`, `FpsRangeSelector`, `CaptureRequestConfigurator`, `SceneMetricsExtractor`, `EglRecordingSurface`, `VideoEncoderSelector`, `LiveLutVideoRecorder` | Aspect/crop-aware grain uniform (`uGrainScale`/`uViewportAspect`), `BackgroundDevelopQueue` worker, `ThermalMonitor` + idle FPS controller, global `-0.3 EV` baseline, optional `NOISE_REDUCTION_MODE`, `RAW_SENSOR` reader + `DngCreator`, CPU-vs-GPU diagnostics harness |
| `:app` | `di`, `ui.*` | `NoctisAppContainer`, `NoctisNavHost`, `CameraScreen`, `LookDrawer`, `PresetCarousel`, `SimpleTweakSheet`, `QuickControlTray`, `AdaptiveLensPills`, `ViewfinderOverlay`, `HiddenProBar`, `GalleryEditorScreen`, `SettingsSheet` | 3-tab + `★ Pilihan` + conditional `Kustom` LookDrawer, 3 Optical FX toggles, beginner lens readout, `4:3/3:2/1:1/16:9/Full` labels, Volume key shutter, collapsible `Settings > Lanjutan & Lab` (removing `Mode Pro` from `QuickControlTray`), Pro visual overlays (Histogram/Zebras/Focus Peaking) |

---

## 3. Curated 17-Preset Catalog, Navigation & Migration

### 3.1 Tab Navigation Structure (Look Drawer & Gallery Editor)
- **Default Landing Tab**: **`★ Pilihan`** — berisi **5 Daily Picks (⭐)** bawaan saat pertama kali dibuka + seluruh preset yang ditandai favorit oleh user (agar pengguna baru langsung mendapat 5 pilihan paling aman tanpa *choice paralysis*).
- **3 Core Tabs**: **`Analog`** (7 preset) | **`2000s CCD`** (5 preset) | **`Modern`** (5 preset).
- **Conditional Tab**: **`Kustom`** — muncul otomatis hanya jika user menyimpan preset buatan sendiri atau mengimpor `.cube` LUT (`[VERIFIED]` storage pipeline via `PresetCatalogDiskStore` + `CubeLutParser`).
- **1-Line Situation Hint**: Setiap preset menampilkan deskripsi singkat 1 baris dalam Bahasa Indonesia di bawah namanya saat dipilih (`CameraPreset.taglineId` `[VERIFIED]` di `LookDrawer.kt:91-106`).

### 3.2 Master 17-Preset Catalog & Auto-Pairing Defaults (`[TBD - Verify Against Existing Code]`)
> **Aturan Auto-Pairing**: Memilih preset otomatis menerapkan nilai default `Grain`, `Glow`, dan `Date Stamp` pada tabel di bawah (serta `HardwareRecipe` / Smart Prompt). Jika user mengubah salah satu toggle Optical FX secara manual, override tersebut bertahan selama preset aktif sampai user mengganti preset atau menekan `Reset`.

| # | ID | Preset Name (EN) | Tab | ⭐ | 1-Line Situation Hint (ID) | Default Grain | Default Glow | Default Date Stamp | Hidden Hardware / Prompt Pairing |
| :-: | :--- | :--- | :--- | :-: | :--- | :--- | :---: | :---: | :--- |
| 1 | `gold_200` | **Gold 200** | `ANALOG` | ⭐ | Hangat keemasan; paling aman untuk sore hari & foto orang. | `Halus` | `OFF` | `OFF` | `AUTO`, `-0.3 EV` baseline, protected skin vibrance |
| 2 | `superia_400` | **Superia 400** | `ANALOG` | — | Warna segar & kontras; cocok untuk jalanan & cuaca mendung. | `Halus` | `OFF` | `OFF` | `AUTO`, slight green-cyan shadow cast |
| 3 | `cine_800t` | **Cine 800T** | `ANALOG` | ⭐ | Nuansa film malam; memunculkan pendar merah pada lampu kota. | `Halus` | `ON` | `OFF` | `NIGHT` ext (bypass on flash), highlight protection, warm halation |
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
| 16 | `neon_night` | **Neon Night** | `MODERN` | — | Sentuhan biru-ungu modern untuk suasana kota di malam hari. | `OFF` | `ON` | `OFF` | `NIGHT` ext, cool-violet shadow split, strong highlight recovery |
| 17 | `leica_mono_bw` | **Leica Mono (B&W)** | `MODERN` | — | Hitam putih bersih & tajam; cocok untuk arsitektur & minimalis. | `OFF` | `OFF` | `OFF` | `AUTO`, `saturation=0`, micro-contrast clarity (`+0.25`), clean blacks |

### 3.3 Legacy 12 → 17 Preset ID Migration Table (`[TBD - Verify Against Existing Code]`)
Menjaga kompatibilitas penuh dengan `NoctisSettingsDataStore` (`lastSelectedPresetId`) & `PresetCatalogDiskStore` (`favoritePresetIds`) dari instalasi versi sebelumnya tanpa menghapus custom preset user:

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
- File tersimpan aman secara portable di internal `filesDir/luts/<uuid>.cube` dengan batas ukuran `12 MB`, canonical path containment, dan reference-counted deletion (`PresetCatalogDiskStore` & `LocalPresetRepository`).
- Diunggah ke GPU sebagai `GL_TEXTURE_3D` (`GL_LINEAR`, `GL_CLAMP_TO_EDGE`) melalui `LutTextureLoader` + unit tekstur dedicated `1` (dengan fallback dummy `1x1x1` 3D LUT untuk kepatuhan Adreno ES 3.0).

---

## 4. Modular Processing: Color Engine vs. Optical FX & Shared Shaders

### 4.1 Pemisahan Color Engine & 3 Toggle Optical FX
Untuk menghindari filter yang kaku namun tetap bebas jargon, pipeline dipisah menjadi 2 modul independen:

1. **Color Engine (3D LUT `.cube` + `ColorGradeParams`)**: Mengatur kurva kontras, warna kulit, *highlight roll-off*, dan *color grading* preset. Pengguna cukup mengatur intensitasnya via slider **`Kekuatan` (`0%..100%`)**.
2. **Optical FX Layer (3 Toggle Sederhana di `LookDrawer` & `GalleryEditorScreen`)**:
   - **`Grain` (Tekstur Film)**: `OFF` (`0.00`) | `Halus` (`~0.07`) | `Kasar` (`~0.18`) — **aspect- & crop-aware** (`[TBD - Verify Against Existing Code]`): ukuran butiran diskalakan relatif terhadap dimensi output/crop aktual (menggantikan virtual grid fixed `1200x1600` di `ShaderSources.kt:139-145`) agar densitas dan bentuk butiran 100% identik di rasio `4:3`, `3:2`, `1:1`, `16:9`, maupun Gallery Editor.
   - **`Glow` (Pendar Cahaya)**: `OFF` (`0.00`) | `ON` (mengaktifkan *soft highlight bloom / halation* sesuai profil preset atau default `~0.22`) `[TBD - Verify Against Existing Code]`.
   - **`Date Stamp` (Tanggal Retro)**: `OFF` | `ON` — gaya retro 90s/2000s **amber-orange monospace** format `'YY MM DD` (contoh `'26 12 28`) dengan pendar cahaya halus di **pojok kanan-bawah relatif terhadap orientasi upright foto** (*portrait* maupun *landscape* via `DeviceOrientationTracker` / EXIF). Aktif konsisten di *live preview*, *photo capture*, & *Gallery Editor*; default **OFF di mode Video** `[TBD - Verify Against Existing Code]`.
   - **Independensi dengan Signature Frame**: `Date Stamp` (dicetak di dalam area foto) dan `Leica Signature Frame` (border putih/hitam di bawah foto) bersifat **independen** dan dapat diaktifkan terpisah maupun bersamaan.

### 4.2 Zero-Jargon Human Controls (`SliderMapper`)
| Lokasi UI | Label (ID) | Field / Model | Rentang | Pemetaan Efektif ke Pipeline |
| :--- | :--- | :--- | :--- | :--- |
| `LookDrawer` & `Editor` | **Kekuatan** | `SimpleTweak.intensity` `[VERIFIED]` | `0%..100%` | `mix(originalRgb, gradedRgb, uIntensity)` |
| `LookDrawer` & `Editor` | **Grain** / **Glow** / **Date Stamp** | `OpticalFxState` `[TBD]` | `OFF/Halus/Kasar`, `OFF/ON`, `OFF/ON` | Mengatur `uGrain`, `uHalation`, & overlay `DateStampRenderer` |
| `SimpleTweakSheet` | **Terang / Gelap** *(Ikon Matahari)* | `SimpleTweak.brightness` `[VERIFIED]` | `-100..+100` | Menambah `brightness * 0.55` ke `uExposure` + shadow recovery halus *(di viewfinder juga tersedia rail Matahari 1:1 untuk EV hardware)* |
| `SimpleTweakSheet` | **Hangat / Dingin** | `SimpleTweak.warmth` `[VERIFIED]` | `-100..+100` | Menambah `warmth * 0.45` ke `uWarmth` (bukan angka Kelvin) |
| `SimpleTweakSheet` | **Tajam / Lembut** | `SimpleTweak.clarity` `[VERIFIED]` | `-100..+100` | Menambah `clarity * 0.60` ke `uClarity` (negatif = lembut ala Leica/film) |

### 4.3 Shared GLSL ES 3.00 Uniform Contract (`ShaderSources.kt`)
Viewfinder OES, Video MediaRecorder Surface, Photo Capture FBO, dan Gallery Editor 2D mengompilasi fungsi `GRADE_COMMON_GLSL` yang **100% identik** (`[VERIFIED]`):
- **Existing Uniforms (`[VERIFIED]`)**: `uIntensity`, `uExposure`, `uContrast`, `uHighlights`, `uShadows`, `uWarmth`, `uTint`, `uSaturation`, `uVibrance`, `uClarity`, `uGrain`, `uHalation`, `uVignette`, `uFadeBlack`, `uHasLut`, `uLutSize` (half-texel alignment `(N-1)/N + 0.5/N`), `uLutDomainMin`, `uLutDomainMax`, `uLutTex` (`sampler3D` unit 1), `uTimeSec`, `uTexelSize`, `uBlurAmount` (25-tap Vogel-spiral frosted blur khusus transisi flip kamera; `0.0` saat idle/capture/video).
- **Additive v3 Uniforms (`[TBD - Verify Against Existing Code]`)**: `uViewportAspect` / `uGrainGridScale` untuk grain yang proporsional terhadap rasio crop aktif (`4:3`, `3:2`, `1:1`, `16:9`, `Full`).
- **Performance Guard (`[VERIFIED]`)**: 4-tap neighbor sampling otomatis di-skip bila `uClarity == 0` dan `uHalation == 0`.

---

## 5. S25 Ultra Automation, Camera2 Engine, Lenses & Smart Hints

### 5.1 Otomatisasi "Pro Look" di Balik Layar (Zero User Setup)
Seluruh optimasi berikut berjalan **otomatis** tanpa perlu diatur pengguna:

| Optimasi | Status Codebase | Kontrak Teknis & Perilaku |
| :--- | :---: | :--- |
| **Anti-Oversharpening ISP** | `[PARTIAL]` | `EDGE_MODE_OFF` sudah aktif (`CaptureRequestConfigurator.kt:60-62`, `BuiltInPresets.kt`). Perluasan v3: probe & terapkan `NOISE_REDUCTION_MODE_MINIMAL` / `HIGH_QUALITY` secara adaptif bila didukung lensa tanpa merusak tekstur film `[TBD - Verify Against Existing Code]`. |
| **Natural Exposure Bias (`-0.3 EV`)** | `[TBD - Verify Against Existing Code]` | Saat ini default EV `0` (`CameraUiState.kt:42`). Target v3: probe `CONTROL_AE_COMPENSATION_STEP` di `CameraCapabilityProber`, hitung langkah terdekat ke `-0.3 EV` sebagai baseline natural default (menghindari foto *flat* & highlight pecah), tetap dapat di-override penuh oleh user via EV Sun rail / slider. |
| **Resolusi Optimal (~12MP)** | `[VERIFIED]` | `CameraSizeSelector.kt:19,52-69` (`MAX_STILL_EDGE = 4096`, fallback `4000×3000`). Menjaga shutter instan, menghindari bottleneck 200MP, dan menekan panas saat memotret di luar ruangan. |
| **WYSIWYG & Konsistensi sRGB** | `[TBD - Verify Against Existing Code]` | Saat ini masih implisit default Android (`ARGB_8888` tanpa tag warna). Target v3: paksa `ColorSpace.Named.SRGB` secara eksplisit saat decode JPEG (`BitmapFactory.Options.inPreferredColorSpace`), FBO GPU readback, & kompresi JPEG output agar warna 100% konsisten saat diunggah ke Instagram/WhatsApp. |
| **Background Develop Queue** | `[TBD - Verify Against Existing Code]` | Saat ini capture masih blocking (`isCapturing = true` + `captureMutex`). Target v3: pisahkan tahap *Camera2 JPEG acquisition* (`<150ms` -> shutter langsung bebas) dari tahap *GPU LUT + Optical FX + Date Stamp + Signature Frame + MediaStore save* dalam **bounded background queue (max 3–4 in-flight jobs)** dengan shimmer progress pada mini-thumbnail, backpressure halus bila antrean penuh, dan flush aman (`NonCancellable` / lifecycle-safe) saat app masuk background. |
| **Idle FPS & Thermal Throttling** | `[TBD - Verify Against Existing Code]` | Saat ini viewfinder `RENDERMODE_CONTINUOUSLY` tanpa thermal listener. Target v3: **(1) Idle FPS Drop**: turunkan frame render viewfinder `60 → 15 fps` setelah `10 detik` tanpa sentuhan/rekam/gerak fokus (tetap drain `SurfaceTexture` agar tidak memicu `BokehExt ETIMEDOUT -110`); **(2) Thermal Listener (`PowerManager.OnThermalStatusChangedListener`)**: status `MODERATE` → turunkan FPS preview & matikan preview *Glow*; status `SEVERE` → tampilkan pesan halus non-intrusif & pause heavy live FX di preview sementara *capture pipeline* tetap me-render preset penuh. |
| **Camera2 Extensions & Flash Safety** | `[VERIFIED]` | `AUTO` / `NIGHT` / `BOKEH` / `HDR` dengan fallback otomatis ke Camera2 standar bila lensa tak mendukung, serta bypass otomatis `CameraExtensionSession` ketika `Flash = ON/AUTO` agar 2-stage `AE_PRECAPTURE` flash metering S25U akurat (mencegah foto putih *blown-out*). |

### 5.2 Adaptive Multi-Lens Mapping & Beginner-Friendly Labels
Hanya lensa yang didukung `DeviceCameraCapabilities` perangkat yang tampil di **Right-Center Vertical Zoom Rail** (`10x` di atas → `0.6x` di bawah). Rail menampilkan angka zoom ringkas; saat disentuh/aktif, readout melayang menampilkan **label ramah pemula** (`"Street 35mm · 1.5×"`):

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
- Label UI distandarisasi ke konvensi kamera klasik (secara internal tetap otomatis menyesuaikan orientasi *portrait* maupun *landscape* saat capture melalui `AspectRatioCropMath` `[VERIFIED]`):
  - **`4:3`** *(Default — Digicam / Klasik)* `[VERIFIED]` (sebelumnya berlabel `3:4`)
  - **`3:2`** *(Film 35mm)* — tambah `PhotoAspectRatio.RATIO_3_2` + crop math `[TBD - Verify Against Existing Code]`
  - **`1:1`** *(Kotak)* `[VERIFIED]`
  - **`16:9`** *(Sinematik)* `[VERIFIED]` (sebelumnya berlabel `9:16`)
  - **`Full`** *(Layar Penuh — opsi ke-5 opsional)* `[VERIFIED]`

### 5.4 Smart Hints Engine (`SmartHintEvaluator`) & Flash Prompt
Berjalan dari `SceneMetrics` throttled `<= 2 Hz` dengan dwell `>= 1.5s`, cooldown `>= 8s`, max 1 chip melayang tanpa background (swipe horizontal `>56dp` untuk tutup):

| Kondisi Pemicu | Aksi (`SmartHintAction`) | Copy Indonesia (Zero-Jargon) | Status |
| :--- | :--- | :--- | :---: |
| Preset `party_flash` dipilih & `flashMode == OFF` | `EnableFlash` *(baru)* | `"Nyalakan Flash untuk Party Flash?"` | `[TBD - Verify Against Existing Code]` |
| Cahaya redup (`iso >= 1600` / low AE) & bukan preset malam | `ApplyPreset("cine_800t")` | `"Cahaya redup — coba Cine 800T"` | `[PARTIAL]` *(remap ID)* |
| Wajah terdeteksi (`faceCount >= 1`, area `>= 8%`) & lensa `1x` & bukan portrait | `SwitchLensAndPreset(TELE_3X, "dslr_classic")` *(atau `gold_200` bila tanpa 3x)* | `"Foto orang? Coba Portrait 3x"` | `[PARTIAL]` *(remap ID)* |
| Objek sangat dekat (`focusDistanceDiopters >= 7.0f`, `< ~14 cm`) & lensa `1x` | `SwitchLens(ULTRAWIDE)` | `"Objek dekat — pindah ke Wide Macro"` | `[VERIFIED]` |
| Zoom tinggi (`>= 4.5x`) di kondisi gelap & bukan `cine_800t`/`neon_night` | `ApplyPreset("cine_800t")` | `"Zoom malam — coba Cine 800T"` | `[PARTIAL]` *(remap ID)* |

### 5.5 Video Recording Live-LUT Pipeline (`[VERIFIED]`)
- Resolusi: **4K (`3840×2160`)** default atau **1080p**; Frame rate: **30fps** (sinematik/low-light) & **60fps** (harian mulus), dipaksa `ExtensionMode.AUTO` demi FPS tinggi & stabilisasi.
- `PresetGlRenderer` merender frame OES secara sinkron ke Preview Surface dan `EglRecordingSurface` (`MediaRecorder` input Surface) dengan monotonic `st.timestamp` PTS, hardware AVC `VideoEncoderSelector` + `orientationHint`, dan fallback mic bisu bila mikrofon sibuk. `Date Stamp` default OFF saat merekam video.

---

## 6. UI/UX Specification ("Pro Engine, Point-and-Shoot Simplicity")

### 6.1 Visual Tokens & Editorial Ergonomics (`[VERIFIED]`)
- **Aesthetic**: Dark Pro-Minimalist (Leica / Halide × One UI 7 × Pixel 9 Pro) — AMOLED Pure Black `#000000`, Warm Amber/Gold `#E5A93B`, Elevated `#121214`, Text Primary `#F5F5F7`, Secondary `#9A9AA3`, Shutter Red `#E53935`.
- **Zero-Pill Seamless Chrome**: Tanpa capsule/border ramai; seluruh HUD melayang dengan *drop shadow* tajam di atas *ultra-whisper scrim* (`0%→45%` idle, `82%` saat drawer buka), **0px Shutter shift** di semua state, touch target minimum `48dp`.
- **Ergonomi Satu Tangan**: Seluruh kontrol di zona jempol bawah + Right-Center Vertical Zoom Rail + **Tombol Volume sebagai Shutter Fisik** (default ON untuk Foto/Video, bisa dimatikan di Settings) `[TBD - Verify Against Existing Code]`.

### 6.2 Screen & Component Tree (Consolidated v3)
```text
NoctisNavHost
├── CameraScreen (100% Zero-Jargon Main Surface)
│   ├── WhisperTopStatusStrip (Active-only bare format label e.g. "4:3 · 12MP" + Amber override tokens)
│   ├── FixedFullScreenViewfinder (0dp edge-to-edge GPU sub-viewport + 2-phase 3D flip blur + 170ms shutter curtain)
│   │   ├── ViewfinderHudOverlays (3×3 Grid + Waterpass, Focus Reticle + 1:1 EV Sun Rail, Pinch Zoom / Look Flash)
│   │   ├── DateStampOverlayPreview [TBD] (only when Date Stamp ON, upright portrait/landscape)
│   │   ├── ProVisualAssistsOverlay [TBD] (Histogram / Zebras / Focus Peaking — ONLY when Mode Pro & toggle ON)
│   │   ├── SmartHintChip (floating whisper hint incl. "Nyalakan Flash?" for Party Flash)
│   │   └── Gestures: Pinch zoom | Tap focus + Sun EV drag | Horizontal preset swipe | Vertical flip | Volume Shutter [TBD]
│   ├── RightCenterVerticalZoomRail (`10x..0.6x` stops + Vertical Tick Ruler + beginner active readout e.g. "Street 35mm · 1.5×")
│   └── BottomOneHandedThumbDeck (0px Shutter shift, universal outside-tap dismiss)
│       ├── IDLE: optional `HiddenProBar` (ONLY if enabled in Settings > Lanjutan & Lab) + bare `● Active Look ⌃` & `⊞`
│       ├── FLYING_MENU (`QuickControlTray` — zero-jargon): `Flash`, `Rasio (4:3/3:2/1:1/16:9/Full)` / `Kualitas`, `Timer`, `Terang/Gelap (EV)`, `Grid + Level`, `Frame`, `Setelan` (Mode Pro tile DIHAPUS dari layar utama!)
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
    ├── ▼ `Lanjutan & Lab` (Collapsible — Default TERTUTUP & Semua OFF) [TBD]
    │   ├── `Mode Pro (Kontrol Manual)` — membuka `HiddenProBar` (`ISO`, `SS`, `MF`, `WB Kelvin`)
    │   ├── `Simpan RAW DNG` — simpan `.dng` mentah bersama JPEG ter-grade (`RAW_SENSOR` + `DngCreator`) [TBD]
    │   ├── `Asisten Visual Pro` — sub-toggle `Histogram`, `Zebras`, `Focus Peaking` (hanya aktif saat Mode Pro ON) [TBD]
    │   └── `Diagnostik Render (CPU vs GPU)` — benchmark paritas & latensi render internal QA [TBD]
    └── Footer: `Noctis — by AEX`
```

### 6.3 Copy & Language Rules
- **Nama Preset**: Bahasa Inggris estetik singkat (`Gold 200`, `Cine 800T`, `Cyber 2004`, `Cinema 2383`, `Docu Neutral`).
- **Seluruh UI, Situation Hints, Sliders, Optical FX, & Smart Hints**: Bahasa Indonesia kasual ramah pengguna awam, nol jargon fotografi (*Kekuatan, Terang/Gelap, Hangat/Dingin, Tajam/Lembut, Halus/Kasar, Nyalakan Flash?*).
- **Pengecualian Terisolasi**: Singkatan teknis (`ISO`, `SS`, `MF`, `WB`, `DNG`, `Histogram`, `Zebras`, `Focus Peaking`, `CPU vs GPU`) hanya muncul di dalam sub-menu terlipat **`Settings > Lanjutan & Lab`** dan bar **`HiddenProBar`** saat user secara sadar menyalakannya.

---

## 7. Codebase Verification Ledger (`[VERIFIED]` vs `[TBD - Verify Against Existing Code]`)

| Domain | Requirement | Status | Codebase Evidence / Implementation Gap |
| :--- | :--- | :---: | :--- |
| **Camera2** | ~12MP default still resolution (`MAX_STILL_EDGE = 4096`) | `[VERIFIED]` | `CameraSizeSelector.kt:19,52-69`, `CameraEngine.kt:730-736` |
| **Camera2** | Anti-oversharpening `EDGE_MODE_OFF` | `[VERIFIED]` | `CaptureRequestConfigurator.kt:60-62`, `CameraUseCases.kt:41-43` |
| **Camera2** | `NOISE_REDUCTION_MODE` tuning | `[TBD - Verify Against Existing Code]` | Belum ada di `CaptureRequestConfigurator.kt` |
| **Camera2** | Default global `-0.3 EV` bias via `CONTROL_AE_COMPENSATION_STEP` | `[TBD - Verify Against Existing Code]` | Saat ini default EV `0` (`CameraUiState.kt:42`, `PresetModels.kt:84`) & step belum di-probe |
| **Color** | Single-source GLSL ES 3.00 OES + 2D parity & `.cube` 3D LUT | `[VERIFIED]` | `ShaderSources.kt`, `NoctisShaderProgram.kt`, `OffscreenBitmapProcessor.kt`, `CubeLutParser.kt` |
| **Color** | Explicit `ColorSpace.Named.SRGB` enforcement | `[TBD - Verify Against Existing Code]` | Saat ini implisit Android default (0 referensi `ColorSpace`/`SRGB` di `src/`) |
| **Pipeline** | Background Develop non-blocking queue (max 3–4 jobs, `<150ms` shutter) | `[TBD - Verify Against Existing Code]` | Saat ini sinkron/blocking (`CameraViewModel.kt:532-569`, `CameraEngine.kt:62,328`) |
| **Power** | Idle FPS drop (10s → 15fps) & `PowerManager` Thermal Listener | `[TBD - Verify Against Existing Code]` | `NoctisViewfinderSurface.kt:67` fixed `RENDERMODE_CONTINUOUSLY`; 0 thermal listener |
| **Presets** | 17 preset (3 tab + 5 Daily Picks ⭐ + `★ Pilihan` + legacy 12→17 migration) | `[TBD - Verify Against Existing Code]` | Saat ini 12 preset dalam 8 kategori datar (`BuiltInPresets.kt`, `PresetCarousel.kt`) |
| **Presets** | 1-line Indonesian situation hint per preset | `[VERIFIED]` | `CameraPreset.taglineId`, `LookDrawer.kt:91-106`, `NoctisStringMapper.kt:64-92` |
| **Optical FX** | 3 Toggle sederhana (`Grain OFF/Halus/Kasar`, `Glow OFF/ON`, `Date Stamp OFF/ON`) + Auto-Pairing | `[TBD - Verify Against Existing Code]` | `uGrain`/`uHalation` ada di shader, tapi belum ada UI toggles/auto-pairing; `Date Stamp` belum ada |
| **Optical FX** | Aspect- & crop-aware Grain scaling | `[TBD - Verify Against Existing Code]` | `ShaderSources.kt:139-145` masih memakai fixed grid `1200x1600` |
| **Lenses** | `0.6x/1x/3x/5x/10x/Selfie` adaptive discovery | `[VERIFIED]` | `LensType`, `LensSelectionPolicy.kt`, `AdaptiveLensPills.kt` |
| **Lenses** | `1.5x Street (35mm)` menggantikan slot `2x` + beginner labels di readout | `[TBD - Verify Against Existing Code]` | Saat ini `2x` (`CROP_2X`), belum ada `1.5x` & label ramah pemula |
| **Ratios** | `4:3`, `1:1`, `16:9`, `Full` orientation-aware crop | `[VERIFIED]` | `SettingsModels.kt:12-20`, `AspectRatioCropMath.kt:77-101` (label lama `3:4`/`9:16`) |
| **Ratios** | Rasio film `3:2` (`RATIO_3_2`) & standarisasi label `4:3`/`16:9` | `[TBD - Verify Against Existing Code]` | `RATIO_3_2` belum ada di `PhotoAspectRatio` |
| **Hints** | Remap Smart Hints ke 17 preset + aksi `EnableFlash` (`Party Flash`) | `[TBD - Verify Against Existing Code]` | `SmartHintEvaluator.kt:89-146` masih menunjuk ID lama & tanpa `EnableFlash` |
| **Ergonomics** | Volume button physical shutter (default ON) | `[TBD - Verify Against Existing Code]` | 0 handler `KEYCODE_VOLUME` di `MainActivity.kt` / `CameraScreen.kt` |
| **Pro / Lab** | Collapsible `Settings > Lanjutan & Lab` & hapus tile `Mode Pro` dari `QuickControlTray` | `[TBD - Verify Against Existing Code]` | `SettingsSheet.kt:70-128` masih datar; `Mode Pro` masih ada di `QuickControlTray` |
| **Pro / Lab** | `RAW DNG` capture (`RAW_SENSOR` + `DngCreator`) | `[TBD - Verify Against Existing Code]` | Hanya dead field `ProOverrides.captureRawDng` (`CameraModels.kt:78`), belum wired di `CameraEngine` |
| **Pro / Lab** | `Histogram`, `Zebras`, `Focus Peaking`, `Diagnostics (CPU vs GPU)` | `[TBD - Verify Against Existing Code]` | 0 implementasi di seluruh 4 modul |

---

## 8. Ringkasan Diff & Perubahan Utama (Existing Spec vs. Final Consolidated v3)

| Area | Kondisi Existing (M0–M5) | Spesifikasi Final Terkonsolidasi (v3) | Dampak Arsitektur / Kontrak |
| :--- | :--- | :--- | :--- |
| **Struktur Dokumen** | 5 spec domain terpisah (`PROJECT_BRIEF`, `ARCHITECTURE`, `PRESET_SPEC`, `CAMERA2_S25U_SPEC`, `UI_UX_SPEC`) + draft `NEW_RFC.md` | **1 Master Spec Final** (`docs/NOCTIS_CAMERA_SPEC.md`); dokumen lama & `NEW_RFC.md` ditandai *Superseded / Archived* | Single source of truth, lebih hemat token, nol duplikasi aturan |
| **Katalog Preset** | 12 preset dalam 8 kategori (`NATURAL`, `PORTRAIT`, `FILM`, `NIGHT`, `TRAVEL_FOOD`, `VIDEO`, `BW`, `CUSTOM`), carousel datar tanpa tab | **17 preset** dalam **3 tab** (`Analog`, `2000s CCD`, `Modern`) + tab landing **`★ Pilihan`** (5 Daily Picks ⭐ + favorit) + tab kondisional **`Kustom`** + **tabel migrasi 12→17** | Tambah enum `PresetTab` & mapper migrasi ID; kontrak `PresetRepository` & `.cube` tetap utuh |
| **Efek Optik** | `grainAmount` & `halationAmount` menyatu kaku di `ColorGradeParams`; tanpa toggle cepat; tanpa `Date Stamp`; grain fixed `1200x1600` | Pisahkan **Color LUT** dari **3 toggle sederhana** (`Grain: OFF/Halus/Kasar`, `Glow: OFF/ON`, `Date Stamp: OFF/ON` retro amber orientation-aware) dengan **Auto-Pairing** default per preset & aspect-aware grain; independen dari Signature Frame | Tambah `OpticalFxState` di `:domain`, uniform crop-aware grain di `:engine`, `DateStampRenderer` di `:data` |
| **Surface Zero-Jargon & Pro Lab** | `Mode Pro` masih muncul sebagai tile di `QuickControlTray`; `SettingsSheet` datar; DNG baru field kosong; tanpa Histogram/Zebras/Peaking/Diagnostics | Layar utama 100% bebas jargon (**hapus tile `Mode Pro` dari `QuickControlTray`**); pindahkan Mode Pro, RAW DNG, Histogram/Zebras/Peaking, & Diagnostics (CPU vs GPU) ke sub-grup terlipat **`Settings > Lanjutan & Lab`** (default OFF) | Tambah `AdvancedLabSettings` di `AppSettings` & UI collapsible section di `SettingsSheet` |
| **Lensa & Rasio** | Pill rail `0.6x/1x/2x/3x/5x/10x` angka mentah; rasio `3:4`, `9:16`, `1:1`, `Full` | Pill rail `0.6x Wide`, `1x Normal`, **`1.5x Street (35mm)`** (gantikan slot `2x`), `3x Portrait (67mm)`, `5x Zoom (115mm)`, + `10x Super Zoom` (Periscope) dengan label pemula di readout; rasio klasik **`4:3`**, **`3:2`**, **`1:1`**, **`16:9`**, + `Full` | Tambah `LensType.STREET_1_5X` & `PhotoAspectRatio.RATIO_3_2` tanpa memutus `LensSelectionPolicy` & `AspectRatioCropMath` |
| **Otomatisasi S25 Ultra** | `EDGE_MODE_OFF` & ~12MP sudah ada; capture masih blocking; EV default `0`; sRGB implisit; tanpa thermal/idle throttling; tanpa Volume Shutter | Tambah global **`-0.3 EV`** natural bias, explicit **`ColorSpace.SRGB`**, **Background Develop** bounded queue (3–4 job, shutter `<150ms`), **Idle FPS drop** (10s→15fps) + **Thermal Listener**, & **Volume Shutter** | Semua additive di `:engine` & `:app` tanpa mengubah boundary 4-modul Clean Architecture |
| **Smart Hints** | 5 hint scene menunjuk ID preset lama (`kyoto_night`, `soft_portrait`, `concert_5x`) | Remap ke 17 preset baru (`Cine 800T`, `DSLR Classic`/`Gold 200`) + tambah aksi **`EnableFlash`** (`"Nyalakan Flash?"` untuk *Party Flash*) | Tambah `SmartHintAction.EnableFlash` di `CameraModels.kt` & `SmartHintEvaluator.kt` |
| **Scope Dipertahankan** | Video 4K 30/60fps live-LUT, Gallery Re-Preset Editor, 3-Tier Galaxy Support, Leica Signature Frame | **100% Dipertahankan** dengan paritas penuh Color LUT + 3 Optical FX di Gallery Editor & zero-permission Play Store compliance | Nol regresi fitur existing M0–M5 |
