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
> **Build & Quality Gates**: `allWarningsAsErrors = true`, `lint { warningsAsErrors = true }`, `data/detekt-data.yml` (`TooGenericExceptionCaught`, `SwallowedException`, `ForbiddenComment`, coroutine rules). Only `DataModule`, `BitmapGrader`, `GalleryPhotoReader` (+ `ExternalMediaInfo`), `GalleryPreviewLoader`, `PresetThumbnailRenderer`, `VideoTrimmer`, `DateStampRenderer`, and `SignatureFrameRenderer` are `public`; all internal collaborators are `internal`.

## 1. Settings & Preset Persistence (`data/local/`)

| Component | Storage Backend | Critical Invariants |
| :--- | :--- | :--- |
| **`GekkaSettingsDataStore` & `PermissionStateDataStore`** | Jetpack DataStore Preferences (`applicationContext`) | `internal`. Uses `ReplaceFileCorruptionHandler` (logged via `Timber.w`), shared `@ApplicationScope`, atomic `update(transform)`, unified `cameraSoundEnabled`, & persisted runtime-permission tracker. |
| **`PresetCatalogDtos` & `PresetCatalogDtoMapper`** | `kotlinx.serialization.json` DTOs | `internal`. Schema-versioned nullable DTOs. Sanitizes non-finite floats, clamps all `ColorGradeParams` & `cameraEvOffset`, rejects `ORIGINAL_ID`/duplicate/built-in IDs. |
| **`PresetCatalogDiskStore` & `AtomicFileWriter`** | Internal JSON file (`filesDir`) + `kotlinx.serialization` | `internal`. Lazy-initialized atomic write (`fd.sync()` + `ATOMIC_MOVE`), quarantines corrupt/oversize `gekka_presets.json.corrupt` before reset, protects `asset://luts/`. |
| **`.cube` LUT Storage & Bundled Assets** | Bundled `data/src/main/assets/luts/*.cube` (17× `17³`) + user `filesDir/luts/<uuid>.cube` | Hard cap `12 MB`, streaming `CubeLutParser.parse(InputStream)`, symlink & `.cube` extension checks. Bundled `asset://luts/` files are read-only via `bundledLutOpener`. |
| **`BoundedLutCache`, `SettingsSyncCoordinator` & `LocalPresetRepository`** | Coordinates DataStore + `PresetCatalogDiskStore` | `internal`. Non-blocking async hydration, `Mutex`-guarded `suspend` CRUD with rollback on write failure, **24-entry / 20 MB LRU `BoundedLutCache`**, **strict FIFO `SettingsSyncCoordinator`** w/ failure resync, single-flight `loadLut` w/ ownership re-check, ref-counted user LUT deletion. |

## 2. Scoped MediaStore & Gallery IO (`data/media/`)

| Component | Responsibility | Critical Invariants |
| :--- | :--- | :--- |
| **`MediaStoreSaver` & `MediaStoreExifWriter`** | Writes JPEGs, DNGs & MP4s into `DCIM/Gekka` (+ `Originals` & `RAW`) | `internal`. Android 12+ scoped `IS_PENDING` protocol (`finally` discard on `OOM`/error), `cleanupStalePendingMedia()` (`suspend`), full `ExifInterface.TAG_GPS_*` stripping, and zero raw `Uri` in `Timber` logs. |
| **`GalleryPhotoReader` & Collaborators** | Queries app-owned `DCIM/Gekka` media, probes EXIF/video metadata & decodes bitmaps safely | Public facade delegating to `internal` `GalleryMediaStoreQueries`, `GalleryExifMetadataReader`, and `GalleryBitmapDecoder` (single-FD `FileInputStream` rewind, `MediaMetadataRetriever.use`, `content://`/`android.resource://` scheme allowlist, `image/*` `isVideoUri` guard, strict `maxEdgePx` sample-size ceiling). |
| **`GalleryPreviewLoader`** | Fast `<= 1280px` Editor original + graded + frame preview | `public`. Checks `isActive` and catches `CancellationException` to recycle intermediate bitmaps immediately before rethrowing. |
| **`VideoTrimmer`, `VideoTimelineStripExtractor` & `VideoFrameExtractor`** | Media3 `Transformer` MP4 trim + timeline strip + full-res frame capture | `VideoTrimmer` (`public`) dispatches `transformer.cancel()` on Main looper, cleans `IS_PENDING` in `finally`, sweeps stale `gekka_trim_*.mp4` files, and delegates strip extraction (`Double` `ms -> us` safe math, `MediaMetadataRetriever.use`). |
| **`AndroidMediaRepository` & `PhotoExportPipeline`** | Implements `:domain` `MediaRepository` | `internal`. Orchestrates decode -> optional horizontal selfie mirror -> optional clean `Originals` backup -> `PhotoExportPipeline` (`BitmapGrader` -> `DateStampRenderer` -> `SignatureFrameRenderer` -> `MediaStoreSaver`), recycling bitmaps on cancellation/failure. |

## 3. Decoupling Port & 2D Canvas Renderers (`data/media/`)

- **`BitmapGrader`**: Public single-method functional interface `(Bitmap, ResolvedShaderGrade, CubeLutData?) -> Bitmap` injected by `:app/di` (wrapping `:engine`'s `OffscreenBitmapProcessor`). Keeps `:data` 100% independent of `:engine`.
- **`PresetThumbnailRenderer`**: Public `144×144` sRGB seed & batch thumbnail grader using `BitmapGrader` + RAM-cached `.cube` LUTs for Camera `LookDrawer` & Photo Editor.
- **`PhotoCropRenderer.applyIfNeeded(source, cropTransform)`**: `internal`. Applies non-destructive 90° rotation, zero-black-corner inscribed-scale straightening, and orientation-aware aspect center-crop **before** `BitmapGrader` in both `GalleryPreviewLoader` and `AndroidMediaRepository` export.
- **`DateStampRenderer.applyIfEnabled(source, dateStampText)`**: Public 3-pass retro 90s/2000s quartz-back LED (`'YY MM DD` outer phosphor halo + amber body + warm-gold LED core) applied strictly **before** `SignatureFrameRenderer`.
- **`SignatureFrameRenderer` & `PolaroidAndFilmFrameDrawer`**: Renders 4 zero-jargon opt-in editorial frames in explicit `SRGB`: **Putih** (`CLEAN_WHITE`), **Hitam** (`MATTE_BLACK`), **Polaroid** (`POLAROID` warm cream stock `#F6F2E9`), and **Film 35mm** (`FILM_35MM` dark charcoal stock with sprockets & `GEKKA 400 · 36A` rebate marks).

## 4. R8 / ProGuard Contract
- `data/consumer-rules.pro` is kept minimal: `kotlinx.serialization.json` ships its own consumer ProGuard rules for `@Serializable` DTOs (`PresetCatalogDtoMapper.kt`).
