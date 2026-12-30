---
id: vertical/gallery-photo-editor
axis: vertical
modules: [domain, data, engine, app]
applies_to:
  - "app/src/main/java/com/aex/gekka/GalleryActivity.kt"
  - "app/src/main/java/com/aex/gekka/EditorActivity.kt"
  - "app/src/main/java/com/aex/gekka/ui/editor/**"
  - "data/src/main/java/com/aex/gekka/data/media/Gallery*"
  - "data/src/main/java/com/aex/gekka/data/media/SignatureFrameRenderer.kt"
depends_on:
  - horizontal/app-ui-system
  - horizontal/data-layer
  - vertical/presets-optical-fx
max_lines: 180
---
# Vertical Slice — In-App Gallery & Re-Preset Photo Editor

> **User Promise**: Seamless Samsung One UI 7 × Leica FOTOS gallery browsing for `DCIM/Gekka` photos & videos plus a full non-destructive Re-Preset Studio (`EditorActivity`) that grades both Gekka shots and external Stock Camera photos via Android System Photo Picker with 100% shader parity.
> **Contracts**: Activity/UI kit in [app-ui-system.md](../horizontal/app-ui-system.md), MediaStore/EXIF in [data-layer.md](../horizontal/data-layer.md).

## 1. Two-Stage Activity Flow
```text
CameraScreen thumbnail tap -> GalleryActivity (translucent, 54dp GalleryCircleRevealHost morph)
  ├── GalleryEditorScreen (GalleryPreviewCarousel: DCIM/Gekka photos + inline TextureView videos)
  │     ├── System Photo Picker (PickVisualMedia — 0 storage permissions) -> opens directly in EditorActivity
  │     ├── "Edit Banyak" header button -> BatchEditActivity (Batch Preset Studio; <= 20 photos, serial export)
  │     ├── "Kolase" header button -> CollageActivity (Diptych/Triptych Studio; active photo seeds Slot 1)
  │     │     └── CollageScreen -> ExportCollageUseCase -> DCIM/Gekka/GEKKA_*_collage.jpg -> RESULT_OK focuses collage
  │     └── "Edit" button (isLaunchingEditor guard + FLAG_ACTIVITY_SINGLE_TOP)
  │           └── EditorActivity (opaque AMOLED #000000, launchMode="singleTop", cutout-always)
  │                 └── PhotoEditorScreen -> ExportGradedPhotoUseCase -> DCIM/Gekka/GEKKA_*.jpg
  │                       └── returns RESULT_OK (new URI) -> Gallery focuses newly exported photo
```

## 2. Gallery Preview Carousel (`GalleryEditorScreen`)
- **Sort Order & Pager Stability (`ADR-021`)**: `listAppOwnedPhotos()` sorts unified photos + MP4 videos strictly by **`DATE_ADDED DESC`** while preserving original EXIF `DATE_TAKEN` for `GalleryPhotoInfoSheet` and `Date Stamp`. `GalleryEditorScreen` tracks `galleryFocusEpoch` + `syncedFocusEpoch` + `withFrameNanos {}` so `HorizontalPager` never snaps back after deletions or post-edit returns.
- **Reveal & Dismiss Symmetry**: `GalleryCircleRevealHost` unifies open and all dismiss gestures (`←`, System Back, 1:1 pull-down-to-dismiss, empty gallery) back to the exact `54.dp` viewfinder thumbnail coordinates. `hasCompletedOpenReveal` is persisted via `rememberSaveable` so configuration changes never replay the open animation.
- **Inline Video Playback (`GalleryVideoPreviewPage` & `GalleryVideoPlayerController`)**:
  - Uses `TextureView` + `MediaPlayer` with `ContentScale.Fit` aspect-fit `Matrix` (eliminating translucent `SurfaceView` black flashes).
  - Silent auto-play loop on page settle; 0-frame opaque poster snap on swipe/dismiss; floating borderless Play/Pause · slim scrubber · Mute strip.
  - Tracks live `desiredMuted`, `desiredPaused`, and `pendingSeekMs` across `prepareAsync()`, and wires `setOnSeekCompleteListener { onFirstFrameRendered() }` so paused scrubbing reveals the `TextureView` frame immediately.
- **Chrome (`GalleryPreviewChrome` & `GalleryPhotoInfoSheet`)**: Top-left date/count + single top-right `+` studio menu (`Pilih Foto Lain` · `Buat Kolase` · `Edit Banyak`); center-anchored parted-gap filmstrip (with video play badges); 4-icon `Share · Edit · Info · Delete` bar; flat Leica FOTOS metadata sheet (`File`, `Diambil`, `Durasi`, `Resolusi · MP/4K`, `Ukuran`, `Lokasi`).

## 3. Dedicated Re-Preset Photo Editor (`EditorActivity` / `PhotoEditorScreen`)
| Component | Behavior & Acceptance Contract |
| :--- | :--- |
| **`E0` Host & Decode** | 1-shot RAM seed bitmap renders on Frame 0 while `GalleryPreviewLoader` decodes `<=1280px` sRGB original in parallel (preserving any edits made during decode and recycling cancelled intermediate bitmaps). Full-res export uses `GalleryPhotoReader.computeSampleSize()` 15/16 floor (safe for S25U 50MP/200MP). |
| **`E1` `EditorTopBar`** | Left: direct **`←` (Close/Back)** + **`Undo` (`↶`) & `Redo` (`↷`)** (30-snapshot stack covering presets, sliders, FX, frames & crop/rotate/straighten). Right: **`Kembalikan` · direct `Simpan Preset` bookmark (appears only when edited) · `Simpan` (Warm Amber)** — zero hidden `⋮` dropdown. Synchronous `isExporting` & `isSavingCustomPreset` double-tap guards. |
| **`E2` `EditorPhotoCanvas`** | Edge-to-edge `0dp` canvas, 120Hz touch split-wipe (**`ASLI` left \| `EDIT` right**, clamped to `innerPhotoRect` with Signature Frame, cleanly auto-gated when geometry is cropped/rotated), Pinch-Zoom (`1×–4×`), 1-finger Pan, Double-Tap (`1× ↔ 2.2×`), and Back zoom-reset. |
| **`E3` `EditorBottomTabBar`** | Opens directly into **`Preset`** (`EditorToolTab.PRESET`) so beginners immediately browse looks with zero extra taps (tapping active tab collapses drawer). 4 tabs (**`Preset · Atur · Efek · Potong`**) with `18×2dp` Amber LED bar + active override dots on inactive tabs. |
| **`E4` `EditorPresetPane`** | Opens and `Kembalikan`-resets onto neutral **`CameraPreset.ORIGINAL`** (`Asli`/`Original`, pinned at index `0` in every tab, dimmed `0%` `Kekuatan` slider, `"GEKKA"` Signature Frame mark when active). Mirrors Camera `LookDrawer` (`PresetTabRow`, slim 1-line `PresetCarousel` with **live graded thumbnails**, active 2-word situation hint inline beside hairline `GekkaExpressiveSlider`). |
| **`E5` `EditorAdjustPane`** | 2-row Dark Leica hardware strip: 3 tiles (`Terang · Hangat · Tajam` with tabular readout + LED/dot) + shared bipolar `GekkaExpressiveSlider` flanked by `42dp` readout & `36dp` per-parameter Reset. |
| **`E6` `EditorEffectsPane`** | 2-row Dark Leica hardware strip: 3 tiles (`Tekstur · Pendar · Tanggal` / EN: `Grain · Glow · Date`) + 5-segment sliding-pill **`Frame Signature`** (`Mati · Putih · Hitam · Polaroid · Film`, zero-jargon editorial borders). |
| **`E6b` `EditorCropPane`** | Tab 4 (**`Potong` / `Crop`**): beginner-friendly 2-row Dark Leica strip with 5 aspect pills (`Asli · 4:3 · 3:2 · 1:1 · 16:9`), 1-tap `Putar 90°`, and bipolar **`Luruskan`** (`-45°..+45°`) auto-scaled via `PhotoCropTransform.computeInscribedScale()` for **zero black corners**. Runs via `PhotoCropRenderer` before GPU grading for 100% preview/export parity. |
| **`E7` Exit & Export Guards** | Unsaved edits trigger `Buang Perubahan?` confirmation modal (`GekkaEditorialDialog`). Successful export never mutates the original photo — saves a new JPEG in `DCIM/Gekka` and auto-returns to Gallery focused on the new shot. |

## 4. Editorial Collage Studio (`CollageActivity` / `CollageScreen`)
- **Entry**: 1-tap `Kolase` icon in `GalleryPreviewTopBar`. The active photo automatically populates **Slot 1**; empty slots show an Amber `+` opening `CollageSlotPickerSheet` (`DCIM/Gekka` recent strip + Android System Photo Picker + `Tukar Posisi` & `Tengahkan` utilities).
- **Interactive Canvas (`CollageCanvas`)**: Auto center-crop with 1-finger drag reframing inside every slot (`CollageLayoutCalculator.computeCropSourceRect()`), sharing exact math with full-res export.
- **3-Tab Dock (`CollageControlDock`)**: `Susunan` (`2 Samping`, `2 Tumpuk`, `3 Strip`, `1 + 2` + `4:5 Feed`, `1:1 Kotak`, `9:16 Story`), `Kertas` (`Putih`, `Krem`, `Hitam` + `Celah: Rapat/Lapang` + optional `Tanda Gekka` default OFF), and `Warna` (optional 1-tap unified preset via shared GPU `BitmapGrader`).
- **Export**: Saves crisp `2400px` sRGB JPEG to `DCIM/Gekka`, returning `RESULT_OK` so Gallery immediately focuses the newly created collage (or shows `ExternalSaveCompleteOverlay` with `Bagikan` / `Selesai` when launched from external Share).

## 5. Batch Preset Studio & External Share Entry (`BatchEditActivity` / `ShareEntryActivity`)
- **Zero-Friction External Sharing (`ACTION_SEND` / `ACTION_EDIT` / `ACTION_SEND_MULTIPLE`)**: Sharing from Samsung Gallery, WhatsApp, or Google Photos routes via `ShareEntryActivity` (`ShareIntentRoutingPolicy`, zero storage permissions): `1` photo -> `EditorActivity`; `2–3` photos -> 1-tap choice (`Buat Kolase` auto-seeding slots 1–3, or `Edit Banyak`); `4+` photos -> `BatchEditActivity` (clamped at 20).
- **Batch Preset Studio (`BatchEditScreen`)**: Reachable from Gallery header, Home Screen App Shortcut (`Edit Banyak`), or external Share. Supports up to **20 photos** (via `DCIM/Gekka` multi-select grid or Android System `PickMultipleVisualMedia`), live WYSIWYG preview on tapping any strip thumbnail, compact 2-tab dock (`Preset` + `Kekuatan` | `Efek`: `Tekstur · Pendar · Tanggal · 5-style Frame`), memory-safe serial export (`BatchExportPhotosUseCase`, single LUT load, live `Menyimpan X dari Y…` progress + `Batal`), and 1-tap **`Bagikan Semua`** / **`Lihat Galeri`** completion actions.
