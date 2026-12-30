---
id: horizontal/data-layer
axis: horizontal
modules: [data]
applies_to:
  - "data/src/main/java/**"
  - "data/src/test/java/**"
  - "data/consumer-rules.pro"
depends_on:
  - horizontal/architecture
  - horizontal/domain-layer
max_lines: 180
---
# Horizontal Layer — `:data` (Persistence, MediaStore & Renderers)

> **Scope**: Concrete Android implementations of `PresetRepository` and `MediaRepository`, atomic local disk storage, `.cube` LUT file management, scoped `DCIM/Gekka` MediaStore IO, EXIF/sRGB decoding, and Canvas overlays. Symbol map: [maps/data.md](../maps/data.md).

## 1. Settings & Preset Persistence (`data/local/`)

| Component | Storage Backend | Critical Invariants |
| :--- | :--- | :--- |
| **`GekkaSettingsDataStore`** | Jetpack DataStore Preferences (`applicationContext`) | Uses `ReplaceFileCorruptionHandler`, atomic `update(transform)`, unified `cameraSoundEnabled` (migrated from legacy photo/video keys), `videoStabilizationEnabled` (`true`), `mirrorFrontCamera` (`true`), `keepOriginalPhoto` (`false`), & `hasSeenSwipeHint`. |
| **`PresetCatalogDiskStore`** | Internal JSON file (`filesDir`) + Gson `2.15.0` | Atomic write via temp + `fd.sync()` + rename. All Gson DTO fields are nullable (`defaultLutIntensity`, `glowStyle`, `highlightRollOff`, `skinProtection`, `chromaticAberration`). Protects bundled `asset://luts/` paths & R8-kept via `data/consumer-rules.pro`. |
| **`.cube` LUT Storage & Bundled Assets** | Bundled `data/src/main/assets/luts/*.cube` (17× `17³`) + user `filesDir/luts/<uuid>.cube` | Hard cap `12 MB`, strict filename/canonical containment validation. Bundled `asset://luts/` files are read-only via `bundledLutOpener` and never deleted on custom preset removal. |
| **`LocalPresetRepository`** | Coordinates DataStore + `PresetCatalogDiskStore` | Thread-safe `catalogLock`, **bounded 24-entry in-memory LUT cache** (`0ms` repeat switches across all 17 built-ins), **strict FIFO `Channel<SettingsQueueOp>`** settings queue, ref-counted user LUT deletion, runs `LegacyPresetIdMigrator`. |

## 2. Scoped MediaStore & Gallery IO (`data/media/`)

| Component | Responsibility | Critical Invariants |
| :--- | :--- | :--- |
| **`MediaStoreSaver`** | Writes JPEGs & MP4s into `DCIM/Gekka` (and opt-in originals into `DCIM/Gekka/Originals`) | Android 12+ scoped `IS_PENDING` protocol (`0` storage permissions). `cleanupStalePendingMedia()` cleans both `DCIM/Gekka` and `DCIM/Gekka/Originals` using `QUERY_ARG_MATCH_PENDING = MATCH_ONLY`. `commitPendingVideo(uri): Boolean` verifies row update (`count > 0`). Stamps `EXIF Software = Gekka` and explicit `ColorSpace.Named.SRGB`. |
| **`GalleryPhotoReader`** | Queries app-owned `DCIM/Gekka` media & decodes bitmaps safely | 1. **Sort order (`ADR-021`)**: `listAppOwnedPhotos()` merges photos + MP4 videos strictly by **`DATE_ADDED DESC`** while preserving original EXIF `DATE_TAKEN` for Info Sheet & Date Stamp.<br>2. **Picker-safe timestamps**: `readPhotoDateTakenMs()` isolates EXIF parsing and queries `DATE_TAKEN` separately from `DATE_ADDED` (Photo Picker URIs may omit `DATE_ADDED`).<br>3. **50MP/200MP RAM safety**: `computeSampleSize()` uses `(maxEdgePx * 15) / 16` floor so S25U 50MP (`8160×6120`) decodes at `sampleSize = 2` and 200MP (`16320×12240`) at `sampleSize = 4` (eliminating ~200MB RAM spikes).<br>4. **Color & Orientation**: Forces `BitmapFactory.Options.inPreferredColorSpace = ColorSpace.Named.SRGB` + 8-way AndroidX `ExifInterface` upright rotation. |
| **`GalleryPreviewLoader`** | Fast `<= 1280px` Editor original + graded + frame preview | Checks `if (!isActive)` to recycle intermediate bitmaps immediately after `DateStampRenderer` and `SignatureFrameRenderer`, preventing cancellation bitmap leaks. |
| **`AndroidMediaRepository`** | Implements `:domain` `MediaRepository` | Orchestrates decode -> optional horizontal selfie mirror -> optional clean `Originals` backup -> `BitmapGrader` -> `DateStampRenderer` -> `SignatureFrameRenderer` -> `MediaStoreSaver`. |

## 3. Decoupling Port & 2D Canvas Renderers (`data/media/`)

- **`BitmapGrader`**: Single-method functional interface `(Bitmap, ResolvedShaderGrade, CubeLutData?) -> Bitmap` injected by `:app/di/GekkaAppContainer` (wrapping `:engine`'s `OffscreenBitmapProcessor`). Keeps `:data` 100% independent of `:engine`.
- **`PresetThumbnailRenderer`**: Center-crops and scales source bitmaps into `144×144` sRGB seeds and batch-grades visible preset tabs using `BitmapGrader` + RAM-cached `.cube` LUTs for live visual preset cards in Camera & Editor.
- **`PhotoCropRenderer.applyIfNeeded(source, cropTransform)`**: Applies non-destructive 90° rotation, zero-black-corner inscribed-scale straightening, and orientation-aware aspect center-crop **before** `BitmapGrader` in both `GalleryPreviewLoader` and `AndroidMediaRepository` export for 100% WYSIWYG parity.
- **`DateStampRenderer.applyIfEnabled(source, dateStampText)`**:
  - Draws authentic 3-pass retro 90s/2000s quartz-back LED (`'YY MM DD` outer phosphor halo + amber body + warm-gold LED core) at bottom-right relative to upright orientation, strictly **before** `SignatureFrameRenderer`.
- **`SignatureFrameRenderer` & `PolaroidAndFilmFrameDrawer`**:
  - Renders 4 zero-jargon opt-in editorial frames: **Putih** (`CLEAN_WHITE`), **Hitam** (`MATTE_BLACK`), **Polaroid** (`POLAROID` warm cream stock `#F6F2E9` with classic wide chin & recessed lip), and **Film 35mm** (`FILM_35MM` dark charcoal stock with top/bottom sprocket perforations & warm-amber `GEKKA 400 · 36A` rebate marks).
- **`CollageRenderer`**:
  - Composes 2–3 bitmaps into crisp `2400px` sRGB editorial Diptych/Triptych JPEGs using `CollageLayoutCalculator` exact slot/pan math, optional unified `BitmapGrader` preset, hairline photo rims, and optional Gekka footer mark (`AndroidMediaRepository.exportCollage()`).

## 4. R8 / ProGuard Contract
- `data/consumer-rules.pro` MUST retain all Gson DTO classes in `com.aex.gekka.data.local.*` so `:app:minifyReleaseWithR8` never strips serialized JSON fields.
