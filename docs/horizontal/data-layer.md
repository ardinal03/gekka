---
id: horizontal/data-layer
axis: horizontal
modules: [data]
applies_to:
  - "data/src/main/java/**"
  - "data/src/test/java/**"
  - "data/consumer-rules.pro"
  - "data/detekt-data.yml"
depends_on:
  - horizontal/architecture
  - horizontal/domain-layer
max_lines: 180
---
# Horizontal Layer — `:data` (Persistence, MediaStore & Renderers)

> **Scope**: Concrete Android implementations of `PresetRepository` and `MediaRepository`, atomic local disk storage, `.cube` LUT file management, scoped `DCIM/Gekka` MediaStore IO, EXIF/sRGB decoding, and Canvas overlays. Symbol map: [maps/data.md](../maps/data.md).
> **Build & Quality Gates**: `explicitApi()`, `allWarningsAsErrors = true`, `lint { warningsAsErrors = true }`, `data/detekt-data.yml` (`TooGenericExceptionCaught`, `SwallowedException`, `ForbiddenComment`, coroutine rules). Only `DataModule`, `BitmapGrader`, `GalleryPhotoReader` (+ `ExternalMediaInfo`), `GalleryPreviewLoader`, `PresetThumbnailRenderer`, `VideoTrimmer`, `DateStampRenderer`, and `SignatureFrameRenderer` are `public`; all internal collaborators are `internal`.

## 1. Settings & Preset Persistence (`data/local/`)

| Component | Storage Backend | Critical Invariants |
| :--- | :--- | :--- |
| **`GekkaSettingsDataStore`** | Jetpack DataStore Preferences (`applicationContext`) | `internal`. Uses `ReplaceFileCorruptionHandler`, atomic `update(transform)`, unified `cameraSoundEnabled` (migrated from legacy photo/video keys), `videoStabilizationEnabled` (`true`), `mirrorFrontCamera` (`true`), `keepOriginalPhoto` (`false`), & `hasSeenSwipeHint`. |
| **`PresetCatalogDtoMapper`** | `kotlinx.serialization.json` DTOs | `internal`. All `@Serializable` DTO fields are nullable (`defaultLutIntensity`, `glowStyle`, `highlightRollOff`, `skinProtection`, `chromaticAberration`). Sanitizes non-finite floats (`NaN`/`Infinity`), unknown enums, and duplicate/built-in IDs. |
| **`PresetCatalogDiskStore`** | Internal JSON file (`filesDir`) + `kotlinx.serialization` | `internal`. Atomic write via temp + `fd.sync()` + `Files.move(ATOMIC_MOVE)` (with `REPLACE_EXISTING` fallback). Protects bundled `asset://luts/` paths. |
| **`.cube` LUT Storage & Bundled Assets** | Bundled `data/src/main/assets/luts/*.cube` (17× `17³`) + user `filesDir/luts/<uuid>.cube` | Hard cap `12 MB`, strict filename/canonical containment validation. Bundled `asset://luts/` files are read-only via `bundledLutOpener` and never deleted on custom preset removal. |
| **`BoundedLutCache` & `LocalPresetRepository`** | Coordinates DataStore + `PresetCatalogDiskStore` | `internal`. Thread-safe `catalogLock`, **24-entry LRU `BoundedLutCache`** (prioritizing eviction of user LUTs over bundled `asset://` LUTs), **strict FIFO `Channel<SettingsQueueOp>`** settings queue, ref-counted user LUT deletion (only after snapshot persistence succeeds), runs `LegacyPresetIdMigrator`. |

## 2. Scoped MediaStore & Gallery IO (`data/media/`)

| Component | Responsibility | Critical Invariants |
| :--- | :--- | :--- |
| **`MediaStoreSaver` & `MediaStoreExifWriter`** | Writes JPEGs, DNGs & MP4s into `DCIM/Gekka` (+ `Originals` & `RAW`) | `internal`. Android 12+ scoped `IS_PENDING` protocol (`0` storage permissions) deduplicated via `savePendingImage`. `cleanupStalePendingMedia()` cleans `DCIM/Gekka`, `Originals`, and `RAW` using `QUERY_ARG_MATCH_PENDING = MATCH_ONLY`. `commitPendingVideo(uri): Boolean` verifies row update (`count > 0`). Stamps `EXIF Software = Gekka`, explicit `ColorSpace.Named.SRGB`, and strips all GPS tags. |
| **`GalleryPhotoReader` & Collaborators** | Queries app-owned `DCIM/Gekka` media, probes EXIF/video metadata & decodes bitmaps safely | Public facade delegating to `internal` `GalleryMediaStoreQueries`, `GalleryExifMetadataReader`, and `GalleryBitmapDecoder`:<br>1. **Sort order (`ADR-021`)**: `listAppOwnedPhotos()` merges photos + MP4 videos strictly by **`DATE_ADDED DESC`** while preserving original EXIF `DATE_TAKEN`.<br>2. **Picker-safe timestamps & FD safety**: `readPhotoDateTakenMs()` isolates EXIF parsing and queries `DATE_TAKEN` separately from `DATE_ADDED`; video metadata probing keeps `MediaMetadataRetriever` inside `ParcelFileDescriptor.use`.<br>3. **50MP/200MP RAM safety**: `computeSampleSize()` uses `(maxEdgePx * 15) / 16` floor (`50MP -> 2`, `200MP -> 4`).<br>4. **Color & Orientation**: Forces `ColorSpace.Named.SRGB` + 8-way AndroidX `ExifInterface` upright rotation. |
| **`GalleryPreviewLoader`** | Fast `<= 1280px` Editor original + graded + frame preview | `public`. Checks `isActive` and catches `CancellationException` to recycle intermediate bitmaps immediately before rethrowing. |
| **`VideoTrimmer` & `VideoFrameExtractor`** | Media3 `Transformer` MP4 trim + full-res frame capture | `VideoTrimmer` (`public`) injects `@IoDispatcher`, discards pending URIs under `NonCancellable` on `CancellationException`, and uses `pfd.use` for 8-frame timeline strips. `VideoFrameExtractor` (`internal`) saves upright MP4 frames via `MediaStoreSaver`. |
| **`AndroidMediaRepository` & `PhotoExportPipeline`** | Implements `:domain` `MediaRepository` | `internal`. Orchestrates decode -> optional horizontal selfie mirror -> optional clean `Originals` backup -> `PhotoExportPipeline` (`BitmapGrader` -> `DateStampRenderer` -> `SignatureFrameRenderer` -> `MediaStoreSaver`), recycling bitmaps on cancellation/failure. |

## 3. Decoupling Port & 2D Canvas Renderers (`data/media/`)

- **`BitmapGrader`**: Public single-method functional interface `(Bitmap, ResolvedShaderGrade, CubeLutData?) -> Bitmap` injected by `:app/di` (wrapping `:engine`'s `OffscreenBitmapProcessor`). Keeps `:data` 100% independent of `:engine`.
- **`PresetThumbnailRenderer`**: Public `144×144` sRGB seed & batch thumbnail grader using `BitmapGrader` + RAM-cached `.cube` LUTs for Camera `LookDrawer` & Photo Editor.
- **`PhotoCropRenderer.applyIfNeeded(source, cropTransform)`**: `internal`. Applies non-destructive 90° rotation, zero-black-corner inscribed-scale straightening, and orientation-aware aspect center-crop **before** `BitmapGrader` in both `GalleryPreviewLoader` and `AndroidMediaRepository` export.
- **`DateStampRenderer.applyIfEnabled(source, dateStampText)`**: Public 3-pass retro 90s/2000s quartz-back LED (`'YY MM DD` outer phosphor halo + amber body + warm-gold LED core) applied strictly **before** `SignatureFrameRenderer`.
- **`SignatureFrameRenderer` & `PolaroidAndFilmFrameDrawer`**: Renders 4 zero-jargon opt-in editorial frames in explicit `SRGB`: **Putih** (`CLEAN_WHITE`), **Hitam** (`MATTE_BLACK`), **Polaroid** (`POLAROID` warm cream stock `#F6F2E9`), and **Film 35mm** (`FILM_35MM` dark charcoal stock with sprockets & `GEKKA 400 · 36A` rebate marks).

## 4. R8 / ProGuard Contract
- `data/consumer-rules.pro` is kept minimal: `kotlinx.serialization.json` ships its own consumer ProGuard rules for `@Serializable` DTOs (`PresetCatalogDtoMapper.kt`).
