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
| `di/DataModule.kt` | `DataModule` | Hilt `@Singleton` providers for DataStore, repositories, MediaStore saver, reader, trimmer & loaders |
| `local/GekkaSettingsDataStore.kt` | `GekkaSettingsDataStore` | Jetpack DataStore Preferences (`ReplaceFileCorruptionHandler`, atomic `update(transform)`) |
| `local/PresetCatalogDiskStore.kt` | `PresetCatalogDiskStore` | Atomic `fd.sync()` `kotlinx.serialization` catalog (`defaultLutIntensity`, `glowStyle`) + bundled `asset://luts/` & 12 MB user `.cube` loader |
| `local/LocalPresetRepository.kt` | `LocalPresetRepository` | Thread-safe `PresetRepository` (`catalogLock`, 24-entry RAM LUT cache, strict FIFO `Channel` settings queue, ref-counted delete protecting `asset://`) |
| `assets/luts/*.cube` (17 files) | Bundled `17³` Film LUTs | Offline precision 3D `.cube` film stock LUTs for all 17 built-in presets (~1.96 MB raw) |
| `data/consumer-rules.pro` | R8 Keep Rules | Minimal consumer rules (`kotlinx.serialization` ships its own rules) |
| `media/BitmapGrader.kt` | `BitmapGrader` | Decoupled functional port injected by `:app/di` so `:data` never depends on `:engine` |
| `media/PresetThumbnailRenderer.kt` | `PresetThumbnailRenderer` | Renders `144×144` sRGB live-graded preset card thumbnails for Camera `LookDrawer` & Photo Editor |
| `media/PhotoCropRenderer.kt` | `PhotoCropRenderer` | Non-destructive 90° rotation, zero-black-corner straighten & aspect crop for Editor preview + export |
| `media/DateStampRenderer.kt` | `DateStampRenderer` | 3-pass retro quartz-LED amber `'YY MM DD` Canvas renderer applied before `SignatureFrameRenderer` |
| `media/SignatureFrameRenderer.kt` | `SignatureFrameRenderer` | 4-style zero-jargon editorial frame renderer (`Putih`, `Hitam`, `Polaroid`, `Film 35mm`) with hairline rim & auto-scaling |
| `media/PolaroidAndFilmFrameDrawer.kt` | `PolaroidAndFilmFrameDrawer` | Dedicated Canvas drawers for warm cream Polaroid instant print & 35mm sprocket negative rebate |
| `media/MediaStoreSaver.kt` | `MediaStoreSaver` | Scoped `DCIM/Gekka` + `Originals` JPEG (`saveJpeg`/`saveRawJpegBytes`) & MP4 writer (`MATCH_ONLY`, `Boolean` `commitPendingVideo`) |
| `media/VideoFrameExtractor.kt` | `VideoFrameExtractor` | Extracts full-resolution upright frame at playback timestamp via `MediaMetadataRetriever` and saves to `DCIM/Gekka` |
| `media/VideoTrimmer.kt` | `VideoTrimmer` | Media3 `Transformer` (`experimentalSetTrimOptimizationEnabled`) MP4 trimmer + optional audio strip & 8-frame timeline strip extractor |
| `media/GalleryPhotoReader.kt` | `GalleryPhotoReader`, `SafeExifMetadata` | `DCIM/Gekka` photo+MP4 query (`DATE_ADDED DESC`), picker-safe `DATE_TAKEN`, 50MP/200MP `computeSampleSize` & 8-way sRGB EXIF |
| `media/GalleryPreviewLoader.kt` | `GalleryPreviewLoader` | Fast `<=1280px` original + GPU-graded + Date Stamp + Signature Frame loader with cancellation recycling |
| `media/AndroidMediaRepository.kt` | `AndroidMediaRepository` | Concrete `MediaRepository` coordinating reader, selfie mirror, `Originals` backup, `BitmapGrader`, renderers & saver |

## Unit Tests (`data/src/test/java/com/aex/gekka/data/`)
| Test File | Coverage |
| :--- | :--- |
| `local/LocalPresetStoreTest.kt` | Atomic reload, FIFO settings queue, `defaultLutIntensity` round-trip, favorites, custom CRUD, `.cube` ref-counted cleanup |
| `local/PresetCatalogDiskStoreTest.kt` | Atomic catalog snapshot round-trip (`defaultLutIntensity`, `glowStyle`, `opticalFx`) & corrupt JSON recovery |
| `media/GalleryPhotoReaderSampleSizeTest.kt` | 12MP/50MP (`8160×6120`)/200MP (`16320×12240`) & 1280px preview `computeSampleSize` 15/16 floor bounds |
| `media/MediaStoreSaverTest.kt` | Filename slug sanitization for `DCIM/Gekka` |
