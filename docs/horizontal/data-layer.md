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
| **`GekkaSettingsDataStore`** | Jetpack DataStore Preferences (`applicationContext`) | Uses `ReplaceFileCorruptionHandler`, atomic `update(transform)`, backwards-compatible migration from legacy `shutter_sound_enabled` -> separate `photoShutterSoundEnabled` & `videoShutterSoundEnabled` (both default `false`). |
| **`PresetCatalogDiskStore`** | Internal JSON file (`filesDir`) + Gson `2.15.0` | Atomic write via temp file + `FileDescriptor.sync()` + rename. All Gson DTO fields are nullable for forward/backward schema tolerance (`ColorGradeParamsDto.defaultLutIntensity: Float?` defaults to `1.0f`). Protected under R8 via `data/consumer-rules.pro`. |
| **`.cube` LUT Storage** | Internal `filesDir/luts/<uuid>.cube` | Hard cap `12 MB`, canonical path containment validation (prevents traversal), portable relative paths stored in catalog JSON. |
| **`LocalPresetRepository`** | Coordinates DataStore + `PresetCatalogDiskStore` | Thread-safe `catalogLock`, **strict FIFO `Channel<SettingsQueueOp>(Channel.UNLIMITED)`** single consumer for ordered settings mutations (`awaitSettingsSync()` barrier), reference-counted shared LUT deletion (never deletes a `.cube` still referenced by another custom preset), runs `LegacyPresetIdMigrator` on load. |

## 2. Scoped MediaStore & Gallery IO (`data/media/`)

| Component | Responsibility | Critical Invariants |
| :--- | :--- | :--- |
| **`MediaStoreSaver`** | Writes JPEGs & MP4s into `DCIM/Gekka` (`GEKKA_*` filenames) | Android 12+ scoped `IS_PENDING` protocol (`0` storage permissions). `cleanupStalePendingMedia()` uses `Bundle` with `MediaStore.QUERY_ARG_MATCH_PENDING = MediaStore.MATCH_ONLY`. `commitPendingVideo(uri): Boolean` verifies row update (`count > 0`) and returns `false` on failure so callers discard broken entries. Stamps `EXIF Software = Gekka` and encodes explicit `ColorSpace.Named.SRGB`. |
| **`GalleryPhotoReader`** | Queries app-owned `DCIM/Gekka` media & decodes bitmaps safely | 1. **Sort order (`ADR-021`)**: `listAppOwnedPhotos()` merges photos + MP4 videos strictly by **`DATE_ADDED DESC`** while preserving original EXIF `DATE_TAKEN` for Info Sheet & Date Stamp.<br>2. **Picker-safe timestamps**: `readPhotoDateTakenMs()` isolates EXIF parsing and queries `DATE_TAKEN` separately from `DATE_ADDED` (Photo Picker URIs may omit `DATE_ADDED`).<br>3. **50MP/200MP RAM safety**: `computeSampleSize()` uses `(maxEdgePx * 15) / 16` floor so S25U 50MP (`8160×6120`) decodes at `sampleSize = 2` and 200MP (`16320×12240`) at `sampleSize = 4` (eliminating ~200MB RAM spikes).<br>4. **Color & Orientation**: Forces `BitmapFactory.Options.inPreferredColorSpace = ColorSpace.Named.SRGB` + 8-way AndroidX `ExifInterface` upright rotation. |
| **`GalleryPreviewLoader`** | Fast `<= 1280px` Editor original + graded + frame preview | Checks `if (!isActive)` to recycle intermediate bitmaps immediately after `DateStampRenderer` and `SignatureFrameRenderer`, preventing cancellation bitmap leaks. |
| **`AndroidMediaRepository`** | Implements `:domain` `MediaRepository` | Orchestrates decode -> `BitmapGrader` -> `DateStampRenderer` -> `SignatureFrameRenderer` -> `MediaStoreSaver`. |

## 3. Decoupling Port & 2D Canvas Renderers (`data/media/`)

- **`BitmapGrader`**: Single-method functional interface `(Bitmap, ResolvedShaderGrade, CubeLutData?) -> Bitmap` injected by `:app/di/GekkaAppContainer` (wrapping `:engine`'s `OffscreenBitmapProcessor`). Keeps `:data` 100% independent of `:engine`.
- **`DateStampRenderer.applyIfEnabled(source, dateStampText)`**:
  - Draws retro 90s/2000s amber-orange monospace `'YY MM DD` with subtle glow at bottom-right relative to upright photo orientation.
  - Always applied **before** `SignatureFrameRenderer` so the stamp sits inside the photograph, independent of the border.
- **`SignatureFrameRenderer`**:
  - Renders opt-in Leica/Hasselblad white or black editorial frame (`GALAXY <MODEL> • <PRESET> • GEKKA`, or `"GEKKA"` alone when preset name is blank, e.g., `CameraPreset.ORIGINAL`).
  - Auto-scales typography on narrow aspect crops (`9:16` / `16:9`) to prevent text collision.

## 4. R8 / ProGuard Contract
- `data/consumer-rules.pro` MUST retain all Gson DTO classes in `com.aex.gekka.data.local.*` so `:app:minifyReleaseWithR8` never strips serialized JSON fields.
