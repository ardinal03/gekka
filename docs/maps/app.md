---
id: maps/app
axis: map
modules: [app]
applies_to:
  - "app/**"
depends_on:
  - horizontal/app-ui-system
max_lines: 140
---
# Module Map — `:app` (Presentation UI, Activities & DI)

> Base path: `app/src/main/java/com/aex/gekka/` | Sync via `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`

## Entry Points, DI & Theme
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `di/GekkaAppContainer.kt` | `GekkaAppContainer` | Manual DI Composition Root binding `:data` & `:engine` to `:domain` Use Cases |
| `GekkaApplication.kt` | `GekkaApplication` | Application singleton holding `GekkaAppContainer` |
| `MainActivity.kt` | `MainActivity` | Camera entry Activity hosting `CameraScreen`, Volume Shutter, Video Shortcut & `GalleryActivity` launch |
| `ShareEntryActivity.kt` | `ShareEntryActivity` | Exported Share/Edit (`SEND`/`EDIT`/`SEND_MULTIPLE`) & App Shortcut router propagating `FLAG_GRANT_READ_URI_PERMISSION` |
| `GalleryActivity.kt` | `GalleryActivity` | Translucent Gallery Preview Activity hosting `GalleryCircleRevealHost` & launching Editor/Collage/Batch |
| `EditorActivity.kt` | `EditorActivity` | Opaque AMOLED `#000000` `singleTop` Re-Preset Studio (`RESULT_OK` or external Share/Done overlay) |
| `CollageActivity.kt` | `CollageActivity` | Opaque AMOLED `#000000` `singleTop` Collage Studio (1–3 seeded URIs, `RESULT_OK` or external Share/Done) |
| `BatchEditActivity.kt` | `BatchEditActivity` | Opaque AMOLED `#000000` `singleTop` Batch Preset Studio (`ACTION_SEND_MULTIPLE` share-all & Gallery handoff) |
| `ui/theme/GekkaTheme.kt` | `GekkaTheme`, `GekkaColors`, `GekkaDimens`, `GekkaTypography` | Dark AMOLED palette, spacing & offline Plus Jakarta Sans + JetBrains Mono typography |
| `ui/theme/GekkaSlider.kt` | `GekkaSlider` | Sleek 3dp Warm-Amber Leica/Halide slider |
| `ui/theme/GekkaExpressiveSlider.kt` | `GekkaExpressiveSlider` | M3 Expressive split-track vertical-bar slider (unipolar/bipolar, disabled dimmed state, 1.3x safe) |
| `ui/theme/GekkaBottomSheet.kt` | `GekkaBottomSheet` | In-hierarchy editorial bottom sheet (`scrimAlpha`, `BackHandler`, drag dismiss) |
| `ui/theme/GekkaDialog.kt` / `ExternalSaveCompleteOverlay.kt` | `GekkaEditorialDialog`, `ExternalSaveCompleteOverlay` | Bespoke obsidian modal & external-share post-save `Bagikan`/`Selesai` overlay |
| `ui/theme/GekkaHaptics.kt` | `GekkaHaptics`, `rememberGekkaHaptics` | API 31+ linear X-axis motor micro-detents (`USAGE_TOUCH`, system haptic compliant) |
| `ui/resources/GekkaStringMapper.kt` | `GekkaStringMapper` | Centralized `@StringRes` mapper for all `:domain` enums, presets (`Original`/`Asli`) & hints |
| `res/values*/`, `res/font/`, `res/drawable/`, `res/xml/` | XML & TTF Resources | EN/ID strings, `locales_config.xml`, `shortcuts.xml` (4 App Shortcuts), TTF fonts & Gecko emblem |

## Camera Feature (`ui/camera/`)
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `CameraUiState.kt` | `CameraUiState`, `CameraFeedback` | Immutable Camera screen state & feedback events |
| `CameraViewModel.kt` | `CameraViewModel` | Camera Use Case ViewModel (session token ownership, mid-REC hardware lock, capture/video/hints) |
| `CameraScreen.kt` | `CameraScreen` | Zero-pill editorial Camera coordinator (0dp GPU framing, outside-tap dismiss, overlays, deck) |
| `DeviceOrientationTracker.kt` | `DeviceOrientationTracker` | 15° hysteresis `OrientationEventListener` snapping to `0/90/180/270` |
| `DeviceTiltTracker.kt` | `DeviceTiltTracker` | Low-power gravity/accelerometer roll tracker for Horizon Level (Waterpass) |
| `components/CameraPermissionGate.kt` | `CameraPermissionGate` | Dark Gekka runtime `CAMERA` permission gate with Settings deep-link |
| `components/CameraTopBar.kt` | `CameraTopBar`, `StandardModeBanner`, `FeedbackBanner` | 48dp beginner top bar (Photo `Flash/Timer/Rasio/Setelan`; Video 1-tap `Torch/Kualitas/Setelan`) & banners |
| `components/QuickControlTray.kt` | `QuickControlTray` | Consistent `3×2` quick control grid (Photo: `Garis & Level · Mode Foto · Frame · Tanggal · Tekstur · Pendar`; Video: `3×1`) |
| `components/ViewfinderOverlay.kt` | `ViewfinderHudOverlays`, `detectViewfinderGestures` | 4-way gestures, 3×3 Grid + Waterpass (`0°` haptic snap), Leica focus reticle + 1:1 EV Sun rail & zoom flash HUDs |
| `components/AdaptiveLensPills.kt` | `AdaptiveLensPills` | Right-center thumb-zone Vertical Zoom Rail (`10x..0.6x`) + tactile haptic tick ruler |
| `components/PresetTabRow.kt` | `PresetTabRow` | Shared `48dp` underlined tab bar (`★ Pilihan`, `Analog`, `2000-an`, `Modern`, `Kustom`) |
| `components/DateStampOverlayPreview.kt` | `DateStampOverlayPreview` | Live orientation-aware retro amber `'YY MM DD` Compose viewfinder overlay (Photo only) |
| `components/PresetCarousel.kt` | `PresetCarousel` | Shared `96dp` preset strip with live-graded photo/viewfinder thumbnails (fallback swatch), 2-word situation tags & Warm Amber border |
| `components/LookDrawer.kt` | `LookDrawer` | Compact 3-row Camera Filter Studio (`PresetTabRow` + `Atur`, `PresetCarousel`, `GekkaExpressiveSlider`) |
| `components/SmartHintChip.kt` | `SmartHintChip` | Background-free whisper Smart Hint (pulsing Amber dot, tap-apply, swipe-dismiss) |
| `components/CameraBottomDock.kt` | `BottomLookAndMenuRow`, `BottomModeRow`, `BottomThumbBar` | Zero-pill thumb deck (immovable `78dp` Shutter, Flip `180°`, Preview + progress ring, `FOTO VIDEO`) |
| `components/SimpleTweakSheet.kt` | `SimpleTweakSheet` | Clear-scrim (`scrimAlpha = 0f`) 3-slider fine-tune sheet with progressive `Reset` + `Simpan` |
| `components/SaveCustomPresetDialog.kt` | `SaveCustomPresetDialog`, `suggestCustomPresetName` | Smart mood-prefilled 1-tap custom preset save dialog |
| `components/SelfieScreenFlashOverlay.kt` | `SelfieScreenFlashOverlay` | Full-screen warm `#FFF4E4` softbox flash + safe window brightness boost/restore for front selfies |
| `components/RecordingTimerPill.kt` | `RecordingTimerPill` | Background-free pulsing red REC dot + `MM:SS` live timer |
| `components/HiddenProBar.kt` | `HiddenProBar`, `ProControlTab` | Opt-in 4-column Dark Leica manual Pro bar (`ISO`, `SS`, `MF`, `WB` + `Auto` reset) |

## Gallery & Photo Editor (`ui/editor/`)
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `GalleryEditorUiState.kt` | `GalleryEditorUiState`, `EditorFeedback` | Immutable Gallery Preview (`galleryFocusEpoch`, LRU bitmaps) & Editor state |
| `GalleryEditorViewModel.kt` | `GalleryEditorViewModel` | `DCIM/Gekka` loader, neutral `ORIGINAL` editing, 30-step Undo/Redo, debounced GPU preview & export |
| `GalleryEditorScreen.kt` | `GalleryEditorScreen` | Full-screen Gallery Preview Carousel launching `EditorActivity` (`isLaunchingEditor` guard) |
| `PhotoEditorScreen.kt` | `PhotoEditorScreen` | Dedicated Re-Preset Editor screen (`E0–E7`, `Buang Perubahan?` guard, post-save auto-return) |
| `components/GalleryCircleRevealHost.kt` | `GalleryCircleRevealHost` | `54dp` circular thumbnail <-> full-screen morph (`rememberSaveable` open state) |
| `components/GalleryPreviewCarousel.kt` | `GalleryPreviewCarousel` | `HorizontalPager` for photos & inline MP4 videos with zoom & 1:1 pull-down-to-dismiss |
| `components/GalleryVideoPlayerController.kt` | `GalleryVideoPlayerController` | `TextureView` + `MediaPlayer` controller (`ContentScale.Fit` matrix, `prepareAsync` state sync, paused scrub frame reveal) |
| `components/GalleryVideoPreviewPage.kt` | `GalleryVideoPreviewPage`, `formatVideoDuration` | Inline silent auto-play video preview with 0-frame poster snap & floating scrubber strip |
| `components/GalleryPreviewChrome.kt` | `GalleryPreviewTopBar`, `GalleryPreviewBottomBar` | One UI 7 × Leica FOTOS date/count header, Collage + Photo Picker actions, parted filmstrip & `Share · Edit · Info · Delete` bar |
| `components/GalleryPhotoInfoSheet.kt` | `GalleryPhotoInfoSheet` | Flat Leica FOTOS photo & video metadata sheet |
| `components/EditorTopBar.kt` | `EditorTopBar` | Floating `← · Undo · Redo` (left) \| `Kembalikan · Simpan Preset (when edited) · Simpan` (right, zero dropdowns) |
| `components/EditorPhotoCanvas.kt` | `EditorPhotoCanvas` | Edge-to-edge canvas with 120Hz split-wipe (auto-gated during crop/rotate), Pinch-Zoom & Pan |
| `components/EditorControlDock.kt` | `EditorBottomTabBar`, `EditorControlDock`, `EditorToolTab` | 4-tab selector (`Preset · Atur · Efek · Potong`, defaults open to `Preset`) with Amber LED & override dots |
| `components/EditorPresetPane.kt` | `EditorPresetPane` | Tab 1 (`Preset`): pinned `Original / Asli`, `PresetTabRow`, `PresetCarousel`, `Kekuatan` slider |
| `components/EditorAdjustPane.kt` | `EditorAdjustPane` | Tab 2 (`Atur`): 3-column hardware strip (`Terang · Hangat · Tajam`) + bipolar slider & per-param reset |
| `components/EditorEffectsPane.kt` | `EditorEffectsPane` | Tab 3 (`Efek`): `Tekstur · Pendar · Tanggal` tiles + 5-segment `Frame Signature` (`Mati · Putih · Hitam · Polaroid · Film`) |
| `components/EditorCropPane.kt` | `EditorCropPane` | Tab 4 (`Potong`/`Crop`): `Asli · 4:3 · 3:2 · 1:1 · 16:9` ratio chips, `Putar 90°` & `Luruskan` (`-45°..+45°`) |

## Editorial Collage & Batch Preset Studios (`ui/collage/`, `ui/batch/`)
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `ui/collage/CollageUiState.kt` / `CollageViewModel.kt` / `CollagePreviewCache.kt` / `CollageScreen.kt` | `CollageUiState`, `CollageViewModel`, `CollagePreviewCache`, `CollageScreen` | Diptych/Triptych state (1–3 seeded URIs), slot bitmap/grading cache, pan/swap & 2400px JPEG export |
| `ui/collage/components/CollageCanvas.kt` / `CollageSlotPickerSheet.kt` | `CollageCanvas`, `CollageSlotPickerSheet` | Interactive pan-crop collage canvas & recent/`PickVisualMedia` slot picker sheet |
| `ui/collage/components/CollageControlDock.kt` / `CollageLayoutPaperPanes.kt` / `CollageLookPane.kt` | `CollageControlDock`, `LayoutControlsPane`, `PaperControlsPane`, `LookControlsPane` | Split SRP 3-tab dock (`Susunan · Kertas · Warna`): 4 layouts, 3 ratios, 3 papers & optional preset |
| `ui/batch/BatchEditUiState.kt` / `BatchEditViewModel.kt` / `BatchEditScreen.kt` | `BatchEditUiState`, `BatchEditViewModel`, `BatchEditScreen` | Up to 20 photos, tap-to-preview WYSIWYG canvas, 2-tab (`Preset`/`Efek`) dock & serial export |
| `ui/batch/components/BatchPhotoStrip.kt` / `BatchAddPhotosSheet.kt` / `BatchExportOverlays.kt` | `BatchPhotoStrip`, `BatchAddPhotosSheet`, `BatchExportProgressOverlay`, `BatchExportDoneOverlay` | Batch filmstrip, multi-select Gekka/`PickMultipleVisualMedia` sheet, progress & `Share All` done UI |

## Settings (`ui/settings/`) & Unit Tests (`app/src/test/java/com/aex/gekka/`)
| File | Primary Symbols / Coverage | 1-Line Responsibility |
| :--- | :--- | :--- |
| `SettingsUiState.kt` / `SettingsViewModel.kt` / `SettingsSheet.kt` | `SettingsUiState`, `SettingsViewModel`, `SettingsSheet` | Flat grouped editorial Settings sheet & Use Case ViewModel |
| `components/AdvancedLabSection.kt` | `AdvancedLabSection` | Collapsible `Lanjutan & Lab` (`Mode Pro` + `.cube` import) |
| `components/DeviceTierStatusCard.kt` | `DeviceTierStatusCard` | Flat hardware calibration footer (`GEKKA — BY AEX`) |
| `components/SettingsToggleRows.kt` | `SettingsSectionHeader`, `SettingsSlidingSegmentedBar`, `GekkaPrecisionSwitch`, ... | Flat editorial dividers, sliding segmented bars & ripple-free precision switches |
| `components/CustomPresetManagerSection.kt` | `CustomPresetManagerSection`, `RenamePresetDialog` | Conditional `Preset Saya` accordion (auto-hidden when empty) with derived swatches & obsidian rename/delete modals |
| `test/.../ui/TestFakes.kt` | `MainDispatcherRule`, `FakePresetRepository`, `FakeCameraGateway`, `FakeVideoRecorderGateway`, `FakeMediaRepository` | Shared JVM test doubles for `:app` ViewModel tests |
| `test/.../ui/camera/CameraViewModelTest.kt` | Unit Tests | Shutter sound/region, storage, Camera2/Video errors, mid-REC preset lock, flip cooldown, volume shutter |
| `test/.../ui/collage/CollageViewModelTest.kt` | Unit Tests | Collage slot readiness, 3-photo auto-triptych seed, 2↔3 layout switch, swap/recenter & storage guard |
| `test/.../ui/batch/BatchEditViewModelTest.kt` | Unit Tests | Batch 20-photo cap, selection shift, FX/frame toggles, serial export & low-storage guard |
| `test/.../ui/editor/GalleryEditorViewModelTest.kt` | Unit Tests | Neutral `ORIGINAL`, `Kembalikan`, `.cube` Undo/Redo, fast-edit decode, delete feedback, focus epoch |
| `test/.../ui/settings/SettingsViewModelTest.kt` | Unit Tests | All Settings toggles + rename/delete failure feedback |
| `test/.../WholeAppIntegrityTest.kt` | Unit Tests | 100% EN/ID string/plural parity, offline TTFs, `locales_config`, Manifest privacy & zero Log/GPS leaks |
