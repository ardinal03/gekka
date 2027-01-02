---
id: maps/data
axis: map
modules: [data]
applies_to:
  - "data/**"
depends_on:
  - horizontal/data-layer
max_lines: 80
---
# Module Map — `:data` (Android Persistence & MediaStore)

> Base path: `data/src/main/java/com/aex/gekka/data/` | Sync via `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`

## Source Files
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `di/DataModule.kt` | `DataModule` | Public Hilt `@Singleton` providers for `GalleryPhotoReader`, `PresetRepository`, `MediaRepository`, `VideoTrimmer`, `GalleryPreviewLoader`, `PresetThumbnailRenderer` |
| `local/GekkaSettingsDataStore.kt` | `GekkaSettingsDataStore` (`internal`) | Jetpack DataStore Preferences (`ReplaceFileCorruptionHandler`, atomic `update(transform)`) |
| `local/PresetCatalogDtoMapper.kt` | `PresetCatalogDtoMapper` (`internal`) | `@Serializable` DTOs (`PresetCatalogSnapshotDto`, `CameraPresetDto`) & float/enum/ID sanitization |
| `local/PresetCatalogDiskStore.kt` | `PresetCatalogDiskStore` (`internal`) | Atomic `fd.sync()` + `Files.move` JSON catalog & bundled `asset://luts/` + 12 MB user `.cube` store |
| `local/BoundedLutCache.kt` | `BoundedLutCache` (`internal`) | Synchronized 24-entry LRU `.cube` cache prioritizing eviction of user LUTs over bundled `asset://` LUTs |
| `local/LocalPresetRepository.kt` | `LocalPresetRepository` (`internal`) | Thread-safe `PresetRepository` (`catalogLock`, FIFO `Channel` settings queue, ref-counted delete) |
| `assets/luts/*.cube` (17 files) | Bundled `17³` Film LUTs | Offline precision 3D `.cube` film stock LUTs for all 17 built-in presets (~1.96 MB raw) |
| `data/detekt-data.yml` | Strict Detekt rules | `:data` strict `TooGenericExceptionCaught`, `SwallowedException`, `ForbiddenComment`, coroutine rules |
| `data/consumer-rules.pro` | R8 Keep Rules | Minimal consumer rules (`kotlinx.serialization` ships its own rules) |
| `media/BitmapGrader.kt` | `BitmapGrader` | Public functional port injected by `:app/di` so `:data` never depends on `:engine` |
| `media/PresetThumbnailRenderer.kt` | `PresetThumbnailRenderer` | Public `144×144` sRGB live-graded preset card thumbnail renderer for Camera & Editor |
| `media/PhotoCropRenderer.kt` | `PhotoCropRenderer` (`internal`) | Non-destructive 90° rotation, zero-black-corner straighten & aspect crop for preview + export |
| `media/DateStampRenderer.kt` | `DateStampRenderer` | Public 3-pass retro quartz-LED amber `'YY MM DD` Canvas renderer applied before `SignatureFrameRenderer` |
| `media/SignatureFrameRenderer.kt` | `SignatureFrameRenderer` | Public 4-style editorial frame renderer (`Putih`, `Hitam`, `Polaroid`, `Film 35mm`) |
| `media/PolaroidAndFilmFrameDrawer.kt` | `PolaroidAndFilmFrameDrawer` (`internal`) | Canvas drawers for warm cream Polaroid instant print & 35mm sprocket negative rebate |
| `media/MediaStoreExifWriter.kt` | `MediaStoreExifWriter` (`internal`) | Non-GPS EXIF writer stripping all GPS location tags on committed MediaStore JPEGs |
| `media/MediaStoreSaver.kt` | `MediaStoreSaver` (`internal`) | Scoped `DCIM/Gekka` + `Originals` + `RAW` `IS_PENDING` writer (`savePendingImage`, `commitPendingVideo`) |
| `media/VideoFrameExtractor.kt` | `VideoFrameExtractor` (`internal`) | Extracts full-resolution upright frame at playback timestamp via `MediaMetadataRetriever` |
| `media/VideoTrimmer.kt` | `VideoTrimmer` | Public Media3 `Transformer` MP4 trimmer + `NonCancellable` pending cleanup & 8-frame strip extractor |
| `media/GalleryMediaStoreQueries.kt` | `GalleryMediaStoreQueries` (`internal`) | Scoped `DCIM/Gekka` photo+MP4 query (`DATE_ADDED DESC`) & `deleteAppOwnedPhoto` |
| `media/GalleryExifMetadataReader.kt` | `GalleryExifMetadataReader` (`internal`), `SafeExifMetadata` | EXIF/video metadata probing (`ParcelFileDescriptor.use`-safe) & picker-safe `DATE_TAKEN` |
| `media/GalleryBitmapDecoder.kt` | `GalleryBitmapDecoder` (`internal`) | 50MP/200MP `computeSampleSize` & 8-way sRGB EXIF decode + aspect crop |
| `media/GalleryPhotoReader.kt` | `GalleryPhotoReader`, `ExternalMediaInfo` | Public facade coordinating queries, EXIF/dimension probing & bitmap decoding |
| `media/GalleryPreviewLoader.kt` | `GalleryPreviewLoader` | Public `<=1280px` original + GPU-graded + Date Stamp + Signature Frame loader |
| `media/PhotoExportPipeline.kt` | `PhotoExportPipeline` (`internal`) | Selfie mirror + `BitmapGrader` -> `DateStampRenderer` -> `SignatureFrameRenderer` -> `MediaStoreSaver` |
| `media/AndroidMediaRepository.kt` | `AndroidMediaRepository` (`internal`) | Concrete `MediaRepository` coordinating reader, `Originals` backup, `PhotoExportPipeline`, saver & video |

## Unit Tests (`data/src/test/java/com/aex/gekka/data/`)
| Test File | Coverage |
| :--- | :--- |
| `local/LocalPresetStoreTest.kt` | Atomic reload, FIFO settings queue, `defaultLutIntensity` round-trip, favorites, custom CRUD, `.cube` ref-counted cleanup |
| `local/PresetCatalogDiskStoreTest.kt` | Atomic catalog snapshot round-trip (`defaultLutIntensity`, `glowStyle`, `opticalFx`) & corrupt JSON recovery |
| `local/GekkaSettingsDataStoreTest.kt` | Default decoding, atomic `update` Turbine emissions, legacy shutter key migration, corrupt DataStore recovery |
| `local/BoundedLutCacheTest.kt` | LRU eviction order, user-LUT priority eviction over bundled `asset://` LUTs, removal |
| `local/PresetCatalogDtoMapperTest.kt` | Non-finite float sanitization, `defaultLutIntensity` clamp, duplicate/built-in ID rejection, DTO round-trip |
| `media/GalleryPhotoReaderSampleSizeTest.kt` | 12MP/50MP/200MP, `1280px` preview & zero/negative boundary `computeSampleSize` |
| `media/MediaStoreSaverTest.kt` | Filename slug sanitization, empty-slug fallback, 48-char truncation & `floorMod` negative timestamps |
