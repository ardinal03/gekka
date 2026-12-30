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
  └── GalleryEditorScreen (GalleryPreviewCarousel: DCIM/Gekka photos + inline TextureView videos)
        ├── System Photo & Video Picker (PickVisualMedia ImageAndVideo — 0 storage permissions) -> loads into Gallery Preview
        └── "Edit" pencil button
              ├── Photo -> EditorActivity (opaque AMOLED #000000, launchMode="singleTop", onNewIntent reload) -> DCIM/Gekka/GEKKA_*.jpg
              └── Video -> inline VideoTrimSheet (lossless <0.5s MediaExtractor/MediaMuxer Trim + Mute) -> DCIM/Gekka/GEKKA_VID_*_trim.mp4
```

## 2. Gallery Preview Carousel (`GalleryEditorScreen`)
- **Sort Order & Pager Stability (`ADR-021`)**: `listAppOwnedPhotos()` sorts unified photos + MP4 videos strictly by **`DATE_ADDED DESC`** while preserving original EXIF `DATE_TAKEN` for `GalleryPhotoInfoSheet` and `Date Stamp`. `GalleryEditorScreen` tracks `galleryFocusEpoch` + `syncedFocusEpoch` + `withFrameNanos {}` so `HorizontalPager` never snaps back after deletions or post-edit returns.
- **Reveal & Dismiss Symmetry**: `GalleryCircleRevealHost` unifies open and all dismiss gestures (`←`, System Back, 1:1 pull-down-to-dismiss, empty gallery) back to the exact `54.dp` viewfinder thumbnail coordinates. `hasCompletedOpenReveal` is persisted via `rememberSaveable` so configuration changes never replay the open animation.
- **Inline Video Playback (`GalleryVideoPreviewPage` & `GalleryVideoPlayerController`)**:
  - Uses `TextureView` + `MediaPlayer` with `ContentScale.Fit` aspect-fit `Matrix` (eliminating translucent `SurfaceView` black flashes).
  - Silent auto-play loop on page settle; 0-frame opaque poster snap on swipe/dismiss; floating borderless Play/Pause · slim scrubber · Mute strip.
  - Tracks live `desiredMuted`, `desiredPaused`, and `pendingSeekMs` across `prepareAsync()`, and wires `setOnSeekCompleteListener { onFirstFrameRendered() }` so paused scrubbing reveals the `TextureView` frame immediately.
- **Chrome (`GalleryPreviewChrome` & `GalleryPhotoInfoSheet`)**: Top-left date/count + single top-right 1-tap System Photo Picker (`Pilih Foto Lain`); center-anchored parted-gap filmstrip (with video play badges); 4-icon `Share · Edit (Pencil) · Info · Delete` bar; flat Leica FOTOS metadata sheet (`File`, `Diambil`, `Durasi`, `Resolusi · MP/4K`, `Ukuran`, `Lokasi`).

## 3. Dedicated Re-Preset Photo Editor (`EditorActivity` / `PhotoEditorScreen`)
| Component | Behavior & Acceptance Contract |
| :--- | :--- |
| **`E0` Host & Decode** | 1-shot RAM seed bitmap renders on Frame 0 while `GalleryPreviewLoader` decodes `<=1280px` sRGB original in parallel (preserving any edits made during decode and recycling cancelled intermediate bitmaps). Full-res export uses `GalleryPhotoReader.computeSampleSize()` 15/16 floor (safe for S25U 50MP/200MP). |
| **`E1` `EditorTopBar`** | Left: direct **`←` (Close/Back)** + **`Undo` (`↶`) & `Redo` (`↷`)** (30-snapshot stack covering presets, sliders, FX, frames & crop/rotate/straighten). Right: consistent icon-then-text hierarchy — conditional **`Bookmark+`** (Save Custom Preset, shown only when color/preset/FX changed) placed cleanly before **`Kembalikan` · `Simpan` (Warm Amber)** with zero hidden `⋮` dropdown. Synchronous `isExporting` & `isSavingCustomPreset` double-tap guards. |
| **`E2` `EditorPhotoCanvas`** | Edge-to-edge `0dp` canvas, 120Hz touch split-wipe (**`ASLI` left \| `EDIT` right**, clamped to `innerPhotoRect` with Signature Frame, cleanly auto-gated when geometry is cropped/rotated), Pinch-Zoom (`1×–4×`), 1-finger Pan, Double-Tap (`1× ↔ 2.2×`), and Back zoom-reset. |
| **`E3` `EditorBottomTabBar`** | Opens directly into **`Preset`** (`EditorToolTab.PRESET`) so beginners immediately browse looks with zero extra taps (tapping active tab collapses drawer). 4 tabs (**`Preset · Atur · Efek · Potong`**) with `18×2dp` Amber LED bar + active override dots on inactive tabs. |
| **`E4` `EditorPresetPane`** | Opens and `Kembalikan`-resets onto neutral **`CameraPreset.ORIGINAL`** (`Asli`/`Original`, pinned at index `0` in every tab, dimmed `0%` `Kekuatan` slider, `"GEKKA"` Signature Frame mark when active). Mirrors Camera `LookDrawer` (`PresetTabRow`, frameless 1-line `PresetCarousel` with **live graded thumbnails**, full-width hairline `GekkaExpressiveSlider`). |
| **`E5` `EditorAdjustPane`** | 2-row Dark Leica hardware strip: 3 tiles (`Terang · Hangat · Tajam` with tabular readout + LED/dot) + shared bipolar `GekkaExpressiveSlider` flanked by `42dp` readout & `36dp` per-parameter Reset. |
| **`E6` `EditorEffectsPane`** | 2-row Dark Leica hardware strip: 3 tiles (`Tekstur · Pendar · Tanggal` / EN: `Grain · Glow · Date`) + 5-segment sliding-pill **`Frame Signature`** (`Mati · Putih · Hitam · Polaroid · Film`, zero-jargon editorial borders). |
| **`E6b` `EditorCropPane`** | Tab 4 (**`Potong` / `Crop`**): beginner-friendly 2-row Dark Leica strip with 5 aspect pills (`Asli · 4:3 · 3:2 · 1:1 · 16:9`), 1-tap `Putar 90°`, 1-tap **`Cermin`** (horizontal flip obeying D4 group composition with `Putar 90°`), and bipolar **`Luruskan`** (`-45°..+45°`) auto-scaled via `PhotoCropTransform.computeInscribedScale()` for **zero black corners**. Runs via `PhotoCropRenderer` before GPU grading for 100% preview/export parity. |
| **`E7` Exit & Export Guards** | Unsaved edits trigger `Buang Perubahan?` confirmation modal (`GekkaEditorialDialog`). Successful export never mutates the original photo — saves a new JPEG in `DCIM/Gekka` and auto-returns to Gallery focused on the new shot. |

## 4. Zero-Friction External Share & Home Shortcuts (`ShareEntryActivity`)
- **Single-Media External Share (`ACTION_SEND` `image/*` & `video/*`, `ACTION_EDIT` `image/*`)**: Sharing any photo or video from Samsung Gallery, WhatsApp, or Google Photos routes via `ShareEntryActivity` (zero storage permissions, propagating `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION`): photos open in `EditorActivity`, videos open in `GalleryActivity` (for Frame Grab & Lossless Trim), both showing `ExternalSaveCompleteOverlay` (`Bagikan` / `Selesai`, touch & Back guarded) on save.
- **2 Lean Home Screen App Shortcuts (`res/xml/shortcuts.xml`)**: Long-pressing the Gekka launcher icon offers `Edit Foto` (opens System Photo Picker -> `EditorActivity`) and `Rekam Video` (opens `MainActivity` directly in Video mode). Collage and Batch studios were intentionally pruned (`ADR-028`) to keep the app laser-focused and clutter-free.
