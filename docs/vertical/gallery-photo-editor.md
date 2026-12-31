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
- **Chrome (`GalleryPreviewChrome`, `GalleryPhotoInfoSheet` & Empty/Error States)**: Top-left date/count + single top-right 1-tap System Photo Picker; center-anchored parted-gap filmstrip; 4-icon `Share · Edit (Pencil for Photo / Scissors ContentCut for Video) · Info · Delete` bar; empty gallery shows centered `Pilih Foto atau Video` CTA; corrupt/expired photos & videos show honest error text instead of infinite spinners; external shares fade smoothly when `originBoundsPx == null`.
- **Video Playback & Trim Polish**: `OneUiVideoScrubber` pauses `90ms` polling while dragging & blocks pull-down-dismiss conflicts; `VideoTrimSheet` pauses playback during handle drag (preventing end-handle snap-back), distinguishes handle proximity vs center playhead scrub, shows `<1s` clip hint & playback error state, and enforces `48dp` targets.

## 3. Dedicated Re-Preset Photo Editor (`EditorActivity` / `PhotoEditorScreen`)
| Component | Behavior & Acceptance Contract |
| :--- | :--- |
| **`E0` Host & Decode** | 1-shot RAM seed bitmap renders on Frame 0 while `GalleryPreviewLoader` decodes `<=1280px` sRGB original in parallel (preserving any edits made during decode and recycling cancelled intermediate bitmaps). Full-res export uses `GalleryPhotoReader.computeSampleSize()` 15/16 floor (safe for S25U 50MP/200MP). |
| **`E1` `EditorTopBar`** | Left: direct **`←` (Close/Back)** + **`Undo` (`↶`) & `Redo` (`↷`)** (30-snapshot stack). Right: conditional **`Bookmark+`** (Save Custom Preset) · **`RestartAlt`** icon (Revert, compact for ID/`1.3×` clearance) · **`Simpan`** (Warm Amber, never clips). Synchronous `isExporting` & `isSavingCustomPreset` double-tap guards + I/O failure catch. |
| **`E2` `EditorPhotoCanvas`** | Unobstructed `weight(1f)` viewport **above** the bottom dock (portrait Date Stamp & Signature Frame are never occluded), 120Hz touch split-wipe (**`ASLI` \| `EDIT`**, active only when `hasAppliedEdit && cropTransform.isIdentity`), Pinch-Zoom (`1×–4×`), 1-finger Pan, Double-Tap (`1× ↔ 2.2×`), live 3×3 horizon alignment grid while dragging `Luruskan`, and auto zoom-reset on crop/rotate. |
| **`E3` `EditorBottomTabBar`** | Opens directly into **`Preset`** (`EditorToolTab.PRESET`, hidden on failed load with clean `Tutup` CTA). 4 tabs (**`Preset · Atur · Efek · Potong`**) with `18×2dp` Amber LED bar + active override dots on all 4 inactive tabs (including `Preset` when non-Original). |
| **`E4` `EditorPresetPane`** | Opens and `Kembalikan`-resets onto neutral **`CameraPreset.ORIGINAL`**. Switching presets preserves user's `Atur` (`brightness`/`warmth`/`clarity`) and customized `Grain`/`Glow` (resetting only `intensity = 1f`). Mirrors Camera `LookDrawer` with live graded thumbnails & `48dp` `systemGestureExclusion()` `GekkaExpressiveSlider`. |
| **`E5` `EditorAdjustPane`** | 2-row Dark Leica hardware strip: 3 tiles (`Terang · Hangat · Tajam`) + shared bipolar `GekkaExpressiveSlider`. |
| **`E6` `EditorEffectsPane`** | 2-row Dark Leica hardware strip: 3 tiles (`Tekstur · Pendar · Tanggal`) + scroll-safe 5-option **`Frame Signature`** strip (`Mati · Putih · Hitam · Polaroid · Film`, zero truncation at `1.3×`). |
| **`E6b` `EditorCropPane`** | Tab 4 (**`Potong` / `Crop`**): scroll-safe 5 aspect pills (`Asli · 4:3 · 3:2 · 1:1 · 9:16`), 1-tap `Putar 90°`, 1-tap **`Cermin`** (D4 horizontal flip), bipolar **`Luruskan`** (`-45°..+45°`, live 3×3 grid, `computeInscribedScale()` zero black corners) & `48dp` `RestartAlt` reset. |
| **`E7` Exit, `onNewIntent` & Export Guards** | Unsaved edits trigger `Buang Perubahan?` modal on Back/Close **and** on incoming `EditorActivity.onNewIntent` external shares (never silently wipes edits); `ShareEntryActivity` shows localized toast on invalid/unsupported URIs; export never mutates originals. |

## 4. Zero-Friction External Share & Home Shortcuts (`ShareEntryActivity`)
- **Single-Media External Share (`ACTION_SEND` `image/*` & `video/*`, `ACTION_EDIT` `image/*`)**: Sharing any photo or video from Samsung Gallery, WhatsApp, or Google Photos routes via `ShareEntryActivity` (zero storage permissions, propagating `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION`): photos open in `EditorActivity`, videos open in `GalleryActivity` (for Frame Grab & Lossless Trim), both showing `ExternalSaveCompleteOverlay` (`Bagikan` / `Selesai`, touch & Back guarded) on save.
- **2 Lean Home Screen App Shortcuts (`res/xml/shortcuts.xml`)**: Long-pressing the Gekka launcher icon offers `Edit Foto` (opens System Photo Picker -> `EditorActivity`) and `Rekam Video` (opens `MainActivity` directly in Video mode). Collage and Batch studios were intentionally pruned (`ADR-028`) to keep the app laser-focused and clutter-free.
