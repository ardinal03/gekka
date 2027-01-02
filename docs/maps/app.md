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
| `di/DispatcherModule.kt`, `di/AppModule.kt` | `DispatcherModule`, `AppModule`, `AppBindingsModule`, `@ApplicationScope` | Hilt `@Singleton` DI modules for dispatchers, `@ApplicationScope`, `BitmapGrader`, `BackgroundDevelopQueue` & ports |
| `di/AppPorts.kt`, `di/AppPortImplementations.kt` | `CameraAudioFeedback`, `ThermalStateSource`, `ContentUriResolver`, `GalleryPreviewFacade`, `ElapsedClock` | Narrow injectable ports & Hilt-bound implementations replacing raw ViewModel constructor lambdas |
| `di/GalleryTransitionCache.kt`, `di/GekkaAppInitializer.kt`, `di/ProcessHardwareLifecycleObserver.kt` | `GalleryTransitionCache`, `GekkaAppInitializer`, `ProcessHardwareLifecycleObserver` | Synchronized bitmap handoff cache, once-guarded startup & `ProcessLifecycleOwner` hardware teardown |
| `GekkaApplication.kt` | `GekkaApplication` | `@HiltAndroidApp`, offline Coil 3 + `coil-video` `SingletonImageLoader.Factory`, `onTrimMemory()` & `ProcessLifecycleOwner` |
| `MainActivity.kt` | `MainActivity` | Camera entry Activity hosting `CameraScreen`, Volume Shutter, Video Shortcut & `GalleryActivity` launch |
| `ShareEntryActivity.kt`, `ShareUriValidator.kt` | `ShareEntryActivity`, `ShareUriValidator` | Exported Share/Edit router with MIME allowlist, magic-byte sniffing, size/duration caps & `ClipData` grants |
| `GalleryActivity.kt` | `GalleryActivity` | Translucent Gallery Preview Activity hosting `GalleryCircleRevealHost` & launching `EditorActivity` |
| `EditorActivity.kt` | `EditorActivity` | Opaque AMOLED `#000000` `singleTop` Re-Preset Studio (`RESULT_OK` or external Share/Done overlay) |
| `ui/theme/GekkaTheme.kt`, `GekkaIcons.kt` | `GekkaTheme`, `GekkaColors`, `GekkaIcons` | Dark AMOLED palette, `LocalContentColor`-safe typography & 49 `PUBLICATION`-lazy Material 24dp vector icons |
| `ui/theme/GekkaExpressiveSlider.kt` | `GekkaExpressiveSlider` | Ultra-minimal `2.5dp` Leica hairline slider (unipolar/bipolar, circular Amber thumb, disabled state) |
| `ui/theme/GekkaBottomSheet.kt` | `GekkaBottomSheet` | In-hierarchy editorial bottom sheet (`scrimAlpha`, `BackHandler`, drag dismiss) |
| `ui/theme/GekkaDialog.kt` / `ExternalSaveCompleteOverlay.kt` | `GekkaEditorialDialog`, `ExternalSaveCompleteOverlay` | Bespoke obsidian modal & external-share post-save `Bagikan`/`Selesai` overlay |
| `ui/theme/GekkaWindowInsets.kt` | `gekkaTopBarInsets`, `gekkaBottomBarInsets`, `gekkaSheetTopClearance`, `gekkaFullScreenInsets` | Per-edge `systemBars ∪ displayCutout` inset modifiers preventing double top padding & bottom cutout voids |
| `ui/theme/GekkaHaptics.kt` | `GekkaHaptics`, `rememberGekkaHaptics` | API 31+ linear X-axis motor micro-detents (`USAGE_TOUCH`, system haptic compliant) |
| `ui/resources/GekkaStringMapper.kt` | `GekkaStringMapper` | Centralized `@StringRes` mapper for all `:domain` enums, presets (`Original`/`Asli`) & hints |
| `res/values*/`, `res/font/`, `res/drawable/`, `res/mipmap-*/`, `res/xml/` | XML, TTF & WebP Resources | EN/ID strings, `locales_config.xml`, `shortcuts.xml` (2 App Shortcuts), TTF fonts & Gecko-Iris Lens adaptive/monochrome icons |

## Camera Feature (`ui/camera/`)
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `CameraUiState.kt` | `CameraUiState`, `PresetUiSlice`, `OpticsUiSlice`, `CaptureUiSlice`, `VideoUiSlice`, `OverlayUiSlice`, `CameraFeedback` | Sliced `@Stable`/`@Immutable` Camera state (`ImmutableList`/`ImmutableMap`) & feedback events |
| `CameraViewModel.kt` | `CameraViewModel` | Camera Use Case coordinator + `SavedStateHandle` process-death restoration |
| `CameraVideoController.kt`, `CameraPhotoCaptureController.kt`, `CameraPresetController.kt` | `CameraVideoController`, `CameraPhotoCaptureController`, `CameraPresetController` | Extracted Camera ViewModel controllers for video REC/snapshot, photo/RAW capture & preset/LUT/thumbs |
| `CameraScreen.kt` | `CameraScreen` | Zero-pill Camera coordinator (permissions, lifecycle, `BackHandler`, layout math) |
| `components/CameraViewfinderViewport.kt`, `components/CameraTopOverlayBar.kt`, `components/CameraBottomDeck.kt`, `components/CameraOverlaySheets.kt` | `CameraViewfinderViewport`, `CameraTopOverlayBar`, `CameraBottomDeck`, `CameraOverlaySheets` | Sliced composable sections for GPU viewport/HUDs, top bar/banners, bottom deck & modal sheets |
| `PermissionStateHelper.kt` | `PermissionStateHelper` | DataStore-backed (`ConcurrentHashMap`-cached) `CAMERA`/`RECORD_AUDIO` request tracker & App Settings deep-link |
| `DeviceOrientationTracker.kt` | `DeviceOrientationTracker` | 15° hysteresis `OrientationEventListener` snapping to `0/90/180/270` |
| `DeviceTiltTracker.kt` | `DeviceTiltTracker` | Low-power gravity/accelerometer roll tracker for Horizon Level (Waterpass) |
| `components/CameraPermissionGate.kt` | `CameraPermissionGate` | Dark Gekka runtime `CAMERA` permission gate with Settings deep-link |
| `components/CameraTopBar.kt` | `CameraTopBar`, `StandardModeBanner`, `FeedbackBanner` | 48dp beginner top bar (Photo `Flash/Timer/Rasio/Setelan`; Video 1-tap `Torch/Kualitas/Setelan`) & banners |
| `components/QuickControlTray.kt` | `QuickControlTray` | Consistent quick control grid (Photo `3×2`: `Garis & Level · Mode Foto · Frame · Tanggal · Tekstur · Pendar`; Video `2×2`: `+ Suara Mic`) |
| `components/ViewfinderOverlay.kt` | `ViewfinderHudOverlays`, `detectViewfinderGestures` | 4-way gestures, 3×3 Grid + Waterpass (`0°` haptic snap), Leica focus reticle + 1:1 EV Sun rail & zoom flash HUDs |
| `components/AdaptiveLensPills.kt` | `AdaptiveLensPills` | Right-center thumb-zone Vertical Zoom Rail (`10x..0.6x`) + tactile haptic tick ruler |
| `components/PresetTabRow.kt` | `PresetTabRow` | Shared `48dp` underlined tab bar (`★ Pilihan`, `Analog`, `2000-an`, `Modern`, `Kustom`) |
| `components/DateStampOverlayPreview.kt` | `DateStampOverlayPreview` | Live orientation-aware retro amber `'YY MM DD` Compose viewfinder overlay (Photo only) |
| `components/PresetCarousel.kt` | `PresetCarousel` | Shared frameless `74×54dp` Leica filmstrip with live-graded thumbnails, 1-line name & Warm Amber active outline |
| `components/LookDrawer.kt` | `LookDrawer` | Ultra-minimal 3-row Camera Filter Studio (`PresetTabRow` + `Atur`, `PresetCarousel`, full-width hairline slider) |
| `components/SmartHintChip.kt` | `SmartHintChip` | Background-free whisper Smart Hint (pulsing Amber dot, tap-apply, swipe-dismiss) |
| `components/CameraBottomDock.kt` | `BottomLookAndMenuRow`, `BottomModeRow`, `BottomThumbBar` | Zero-pill thumb deck (immovable `78dp` Shutter, Flip `180°`, Preview + progress ring, `FOTO VIDEO`) |
| `components/SimpleTweakSheet.kt` | `SimpleTweakSheet` | Clear-scrim (`scrimAlpha = 0f`) 3-slider fine-tune sheet with progressive `Reset` + `Simpan` |
| `components/SaveCustomPresetDialog.kt` | `SaveCustomPresetDialog`, `suggestCustomPresetName` | Smart mood-prefilled 1-tap custom preset save dialog |
| `components/SelfieScreenFlashOverlay.kt` | `SelfieScreenFlashOverlay` | Full-screen warm `#FFF4E4` softbox flash + safe window brightness boost/restore for front selfies |
| `components/RecordingTimerPill.kt` | `RecordingTimerPill` | Background-free pulsing red REC dot + `MM:SS` timer with Warm Amber `JEDA`/`PAUSED` state |
| `components/HiddenProBar.kt` | `HiddenProBar`, `ProControlTab` | Opt-in 4-column Dark Leica manual Pro bar (`ISO`, `SS`, `MF`, `WB` + `Auto` reset) |

## Gallery & Photo Editor (`ui/editor/`)
| File | Primary Symbols | 1-Line Responsibility |
| :--- | :--- | :--- |
| `GalleryEditorUiState.kt` | `GalleryEditorUiState`, `EditorFeedback` | `@Stable` Gallery Preview (`galleryFocusEpoch`, `ImmutableMap` bitmaps) & `@Immutable` feedback events |
| `GalleryEditorViewModel.kt` | `GalleryEditorViewModel` | `DCIM/Gekka` coordinator, neutral `ORIGINAL` editing, export/trim & `SavedStateHandle` restoration |
| `EditorHistoryManager.kt`, `EditorPreviewRenderer.kt`, `GalleryCarouselLoader.kt` | `EditorHistoryManager`, `EditorPreviewRenderer`, `GalleryCarouselLoader` | 30-step undo/redo (`CoalesceChannel`), conflated renderer & sliding-window loader |
| `EditorExportCoordinator.kt`, `EditorVideoCoordinator.kt`, `EditorPresetCoordinator.kt` | `EditorExportCoordinator`, `EditorVideoCoordinator`, `EditorPresetCoordinator` | SRP coordinators for `@ApplicationScope` export, Media3 `GlEffect` trim & preset/LUT import |
| `GalleryEditorScreen.kt` | `GalleryEditorScreen` | Full-screen Gallery Preview Carousel launching `EditorActivity` (`isLaunchingEditor` guard) |
| `PhotoEditorScreen.kt` | `PhotoEditorScreen` | Dedicated Re-Preset Editor screen (`E0–E7`, `Buang Perubahan?` guard, post-save auto-return) |
| `components/GalleryCircleRevealHost.kt` | `GalleryCircleRevealHost` | `54dp` circular thumbnail <-> full-screen morph with `PredictiveBackHandler` gesture progress |
| `components/GalleryPreviewCarousel.kt` | `GalleryPreviewCarousel` | `HorizontalPager` for photos & inline MP4 videos with zoom & 1:1 pull-down-to-dismiss |
| `components/GalleryVideoPlayerController.kt` | `GalleryVideoPlayerController` | `TextureView` + Media3 `ExoPlayer` controller (`ContentScale.Fit` matrix, exact seek, silent auto-play) |
| `components/GalleryVideoPreviewPage.kt` | `GalleryVideoPreviewPage`, `formatVideoDuration` | Inline silent auto-play video preview with 0-frame poster snap, scrubber strip & 1-tap Frame Grab |
| `components/VideoTrimSheet.kt` | `VideoTrimSheet` | Full-screen AMOLED video trim & mute overlay w/ Coil strip & dual handles |
| `components/GalleryPreviewChrome.kt` | `GalleryPreviewTopBar`, `GalleryPreviewBottomBar` | One UI 7 × Leica FOTOS date/count header, 1-tap Photo Picker, parted filmstrip & 4-icon bar (`Share · Edit Pencil · Info · Delete`) |
| `components/GalleryPhotoInfoSheet.kt` | `GalleryPhotoInfoSheet` | Flat Leica FOTOS photo & video metadata sheet |
| `components/EditorTopBar.kt` | `EditorTopBar` | Floating `← · Undo · Redo` (left) \| `Kembalikan · Simpan Preset (when edited) · Simpan` (right, zero dropdowns) |
| `components/EditorPhotoCanvas.kt` | `EditorPhotoCanvas` | Edge-to-edge canvas with 120Hz split-wipe (auto-gated during crop/rotate), Pinch-Zoom & Pan |
| `components/EditorControlDock.kt` | `EditorBottomTabBar`, `EditorToolTab` | 4-tab selector (`Preset · Atur · Efek · Potong`, defaults open to `Preset`) with Amber LED & override dots |
| `components/EditorPresetPane.kt` | `EditorPresetPane` | Tab 1 (`Preset`): pinned `Original / Asli`, `PresetTabRow`, `PresetCarousel`, `Kekuatan` slider |
| `components/EditorAdjustPane.kt` | `EditorAdjustPane` | Tab 2 (`Atur`): 3-column hardware strip (`Terang · Hangat · Tajam`) + bipolar slider & per-param reset |
| `components/EditorEffectsPane.kt` | `EditorEffectsPane` | Tab 3 (`Efek`): `Tekstur · Pendar · Tanggal` tiles + 5-segment `Frame Signature` (`Mati · Putih · Hitam · Polaroid · Film`) |
| `components/EditorCropPane.kt` | `EditorCropPane` | Tab 4 (`Potong`/`Crop`): `Asli · 4:3 · 3:2 · 1:1 · 16:9` ratio chips, `Putar 90°`, `Cermin` flip & `Luruskan` (`-45°..+45°`) |

## Settings (`ui/settings/`) & Unit Tests (`app/src/test/java/com/aex/gekka/`)
| File | Primary Symbols / Coverage | 1-Line Responsibility |
| :--- | :--- | :--- |
| `SettingsUiState.kt` / `SettingsViewModel.kt` / `SettingsSheet.kt` | `SettingsUiState`, `SettingsViewModel`, `SettingsSheet` | Flat grouped editorial Settings sheet & Use Case ViewModel |
| `components/AdvancedLabSection.kt` | `AdvancedLabSection` | Collapsible `Lanjutan & Lab` (`Mode Pro` + `.cube` import) |
| `components/DeviceTierStatusCard.kt` | `DeviceTierStatusCard` | Flat hardware calibration footer (`GEKKA — BY AEX`) |
| `components/SettingsToggleRows.kt` | `SettingsSectionHeader`, `GekkaPrecisionSwitch`, `SettingsSwitchRow` | Flat editorial dividers, RTL-aware precision switches & semantic headings |
| `components/CustomPresetManagerSection.kt` | `CustomPresetManagerSection`, `RenamePresetDialog` | Conditional `Preset Saya` accordion (auto-hidden when empty) with derived swatches & obsidian rename/delete modals |
| `test/.../ui/TestFakes.kt` | `MainDispatcherRule`, `FakePresetRepository`, `FakeCameraGateway`, `FakeVideoRecorderGateway`, `FakeMediaRepository` | Shared JVM test doubles for `:app` ViewModel tests |
| `test/.../ui/camera/CameraViewModelTest.kt` | Unit Tests | Sound/region, storage, Camera2/Video Pause/Resume/Snapshot/Mic/Quality, atomic LUT commit, `SavedStateHandle`, Turbine |
| `test/.../ui/editor/GalleryEditorViewModelTest.kt` | Unit Tests | Neutral `ORIGINAL`, `Kembalikan`, `.cube` Undo/Redo, Crop, Video Frame Grab, `SavedStateHandle`, Turbine |
| `test/.../ui/editor/EditorHistoryManagerTest.kt` | Unit Tests | Bounded 30-step undo/redo stack & coalesced tweak history window |
| `test/.../di/GalleryTransitionCacheTest.kt` | Unit Tests | `evictTransientBitmaps()` seed clearing & bounds preservation |
| `test/.../ui/settings/SettingsViewModelTest.kt` | Unit Tests | All Settings toggles + rename/delete failure feedback |
| `test/.../ui/camera/SaveCustomPresetNameTest.kt` | Unit Tests | Mood-based custom preset name suggestions, 40-char cap & `CameraUiState` slice getters |
| `test/.../ui/editor/GalleryVideoDurationFormatTest.kt` | Unit Tests | `formatVideoDuration` formatting across zero, negative, sub-minute & hour-plus clips |
| `test/.../WholeAppIntegrityTest.kt`, `ShareEntryActivityTest.kt`, `PermissionAndBackupTest.kt` | Unit & Robolectric Tests | EN/ID parity, Manifest privacy, zero Log/GPS leaks, `ShareUriValidator`, `PermissionStateHelper` & backup rules |
| `test/.../di/ProcessLifecycleTeardownTest.kt`, `ui/settings/SettingsAndThemeUiTest.kt`, `ui/CameraAndEditorUiTest.kt` | Unit & Robolectric Tests | `ProcessHardwareLifecycleObserver`, `GekkaTypography`, `GalleryVideoPlayerController` & trim parity |
| `androidTest/.../HiltTestRunner.kt`, `HiltDiGraphSmokeTest.kt`, `ComposeComponentsUiTest.kt` | Instrumented Tests | Hilt DI graph smoke test & Compose UI tests (`SaveCustomPresetDialog`, `PresetTabRow`, `RecordingTimerPill`, `SmartHintChip`) |
