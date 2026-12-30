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
| `local/GekkaSettingsDataStore.kt` | `GekkaSettingsDataStore` | Jetpack DataStore Preferences (`ReplaceFileCorruptionHandler`, atomic `update(transform)`) |
| `local/PresetCatalogDiskStore.kt` | `PresetCatalogDiskStore` | Atomic `fd.sync()` nullable-DTO Gson catalog (`defaultLutIntensity`) + 12 MB bounded `.cube` storage |
| `local/LocalPresetRepository.kt` | `LocalPresetRepository` | Thread-safe `PresetRepository` (`catalogLock`, strict FIFO `Channel` settings queue, ref-counted LUT delete) |
| `data/consumer-rules.pro` | R8 Keep Rules | Retains Gson DTOs in `com.aex.gekka.data.local.*` under `:app:minifyReleaseWithR8` |
| `media/BitmapGrader.kt` | `BitmapGrader` | Decoupled functional port injected by `:app/di` so `:data` never depends on `:engine` |
| `media/DateStampRenderer.kt` | `DateStampRenderer` | Retro amber monospace `'YY MM DD` Canvas renderer applied before `SignatureFrameRenderer` |
| `media/SignatureFrameRenderer.kt` | `SignatureFrameRenderer` | Opt-in Leica/Hasselblad frame renderer with narrow-crop text auto-scaling |
| `media/MediaStoreSaver.kt` | `MediaStoreSaver` | Scoped `DCIM/Gekka` JPEG/MP4 writer (`QUERY_ARG_MATCH_PENDING = MATCH_ONLY`, `Boolean` `commitPendingVideo`) |
| `media/GalleryPhotoReader.kt` | `GalleryPhotoReader`, `SafeExifMetadata` | `DCIM/Gekka` photo+MP4 query (`DATE_ADDED DESC`), picker-safe `DATE_TAKEN`, 50MP/200MP `computeSampleSize` & 8-way sRGB EXIF |
| `media/GalleryPreviewLoader.kt` | `GalleryPreviewLoader` | Fast `<=1280px` original + GPU-graded + Date Stamp + Signature Frame loader with cancellation recycling |
| `media/AndroidMediaRepository.kt` | `AndroidMediaRepository` | Concrete `MediaRepository` coordinating reader, `BitmapGrader`, renderers & saver |

## Unit Tests (`data/src/test/java/com/aex/gekka/data/`)
| Test File | Coverage |
| :--- | :--- |
| `local/LocalPresetStoreTest.kt` | Atomic reload, FIFO settings queue, `defaultLutIntensity` round-trip, favorites, custom CRUD, `.cube` ref-counted cleanup |
| `media/GalleryPhotoReaderSampleSizeTest.kt` | 12MP/50MP (`8160×6120`)/200MP (`16320×12240`) & 1280px preview `computeSampleSize` 15/16 floor bounds |
| `media/MediaStoreSaverTest.kt` | Filename slug sanitization for `DCIM/Gekka` |
