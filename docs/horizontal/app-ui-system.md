---
id: horizontal/app-ui-system
axis: horizontal
modules: [app]
applies_to:
  - "app/src/main/java/com/aex/gekka/ui/theme/**"
  - "app/src/main/java/com/aex/gekka/ui/resources/**"
  - "app/src/main/java/com/aex/gekka/di/**"
  - "app/src/main/res/**"
  - "app/src/main/AndroidManifest.xml"
depends_on:
  - horizontal/architecture
  - horizontal/domain-layer
max_lines: 180
---
# Horizontal Layer — `:app` (Design System, Activities, DI & Resources)

> **Scope**: Dark Pro-Minimalist visual language, typography, shared atomic Compose controls, multi-Activity topology, manual DI container, EN/ID resource rules, and Manifest compliance. Symbol map: [maps/app.md](../maps/app.md).

## 1. Visual Language & Design Tokens (`ui/theme/GekkaTheme.kt`)

| Token | Value | Usage Rule |
| :--- | :--- | :--- |
| **Background / Canvas** | `#000000` (AMOLED Pure Black) | Primary viewfinder letterbox, Editor canvas, flat sheets |
| **Accent Primary** | `#E5A93B` (Warm Amber / Gold) | Active LED bars (`16×2dp`/`18×2dp`), active slider fill, active override dots, `Simpan` CTA, Gecko emblem |
| **Elevated Surface** | `#121214` | Obsidian dropdowns, dialogs (`0.5dp` hairline rim), subtle tonal tracks |
| **Text Primary / Secondary** | `#F5F5F7` / `#9A9AA3` | High-contrast legible copy over dark scrims |
| **Recording Accent** | `#E53935` (Shutter Red) | Pulsing REC indicator & video shutter morph |

### Zero-Pill Editorial Ergonomics (`ADR-017`)
- **No capsule/pill chrome or busy outline borders**: HUD elements float cleanly with crisp drop shadows over ultra-whisper gradient veils (`0% -> 45%` idle, `82%` open drawer).
- **Zero Shutter Shift**: Opening `QuickControlTray`, `LookDrawer`, or `HiddenProBar` MUST never move the `78dp` primary shutter button by even `1px`.
- **Accessibility & Touch**: Minimum `48dp` touch targets; offline-bundled **Plus Jakarta Sans** (UI) + **JetBrains Mono** (`tnum` tabular figures for readouts) in `res/font/*.ttf`; all percentage/numeric slots use `widthIn(min = 44.dp)` + `softWrap = false` and `heightIn(min = 36.dp)` so `1.3×` font scale never clips.

## 2. Shared Atomic UI Kit (`ui/theme/` & `ui/camera/components/`)

| Component | Purpose & Contract |
| :--- | :--- |
| **`GekkaExpressiveSlider`** | Ultra-minimal Leica/Halide `2.5dp` hairline slider (`12dp` -> `15dp` circular Amber thumb with black separation halo, bipolar center tick with zero stop-dot clutter, magnetic snap-to-zero, haptic detents, disabled/dimmed state for Editor `Original`). |
| **`GekkaSlider`** | Sleek 3dp Warm-Amber Leica/Halide slider for compact secondary rows. |
| **`GekkaBottomSheet`** | In-hierarchy editorial bottom sheet supporting `scrimAlpha = 0f` (live-grading sheets like `SimpleTweakSheet`), `dismissOnScrimTap`, `BackHandler`, and top-handle drag. |
| **`GekkaEditorialDialog` / `ExternalSaveCompleteOverlay`** | Bespoke obsidian modal (`0.5dp` rim, 50/50 split action footer) & post-save `Bagikan` / `Selesai` overlay shown when `EditorActivity`/`CollageActivity` finish an external Share/Shortcut session. |
| **`GekkaHaptics`** | API 31+ linear X-axis motor micro-detents (`PRIMITIVE_LOW_TICK`/`PRIMITIVE_TICK`/`PRIMITIVE_CLICK` via `VibrationAttributes.USAGE_TOUCH`, strictly honoring system haptic settings) for Zoom Ruler, `0°` Horizon snap, preset swipes & shutter. |
| **`PresetTabRow` / `PresetCarousel`** | Shared identically between Camera `LookDrawer`, Editor `EditorPresetPane` & `BatchEditScreen` (`★ Pilihan`, `Analog`, `2000-an`, `Modern`, conditional `Kustom`; frameless `74×54dp` live-graded thumbnails + single 1-line preset name, with the active preset's 2-word situation hint shown quietly inline beside the hairline intensity slider). |

## 3. Multi-Activity Topology & Lifecycle

```text
MainActivity (CameraScreen + Volume Shutter + Video Shortcut + CameraPermissionGate)
  └── launches -> GalleryActivity (translucent window, GalleryCircleRevealHost 54dp morph -> GalleryEditorScreen)
                    ├── launches (singleTop, isLaunchingEditor guard) -> EditorActivity (opaque #000000 -> RESULT_OK URI)
                    ├── launches (singleTop, isLaunchingEditor guard) -> CollageActivity (opaque #000000 -> RESULT_OK URI)
                    └── launches (singleTop, isLaunchingEditor guard) -> BatchEditActivity (opaque #000000 -> RESULT_OK URI)
ShareEntryActivity (exported="true": ACTION_SEND/EDIT/SEND_MULTIPLE + Home Screen App Shortcuts)
  ├── 1 photo / Edit Shortcut  -> EditorActivity (external mode -> ExternalSaveCompleteOverlay)
  ├── 2–3 photos               -> 1-tap choice modal -> CollageActivity (1–3 slots) or BatchEditActivity
  └── 4+ photos / Batch Shortcut -> BatchEditActivity (<= 20 photos, Share All + View Gallery)
```
- **Zero-Permission URI Propagation & App Shortcuts (`ADR-027`)**: `ShareEntryActivity` is the sole external content entry (`EditorActivity`, `CollageActivity`, `BatchEditActivity` stay `exported="false"`), propagating `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION` with zero storage permissions. `res/xml/shortcuts.xml` exposes 4 localized Home Screen shortcuts (`Edit Foto`, `Edit Banyak`, `Kolase`, `Rekam Video`).
- **Frame-0 RAM Seed**: `MainActivity` -> `GalleryActivity` -> `EditorActivity` pass a 1-shot in-memory bitmap seed for instant 0-frame visual handoff before disk decode finishes.
- **Android 16/17 Predictive Back**: `enableOnBackInvokedCallback="true"` at `<application>` level for clean predictive back on `MainActivity`, `EditorActivity`, and `CollageActivity`, while `GalleryActivity` explicitly opts out (`enableOnBackInvokedCallback="false"`) to preserve its custom `GalleryCircleRevealHost` 54dp circular morph without translucent window squish.
- **Camera Session Ownership**: `CameraViewModel` acquires a `cameraSessionToken` from `CameraGateway` and calls `releaseSession(token)` in `onCleared()` so Activity recreation cannot tear down a newer instance's Camera2 session.

## 4. DI Composition Root & Resources (`di/`, `ui/resources/`, `res/`)

- **`GekkaApplication` / `GekkaAppContainer`**: Manual singleton Composition Root wiring `:data` (`GekkaSettingsDataStore`, `LocalPresetRepository`, `AndroidMediaRepository`) and `:engine` (`OffscreenBitmapProcessor`, `CameraEngine`, `LiveLutVideoRecorder`, `ThermalMonitor`, `GekkaShutterSound`) into `:domain` Use Cases.
- **Localization (`values/strings.xml` EN + `values-in/strings.xml` ID + `xml/locales_config.xml`)**:
  - Aesthetic concise **English** preset names paired with localized 2-word situation micro-tags (`Sore & Orang`, `Lampu Malam`, `Makanan & Travel`) + `Original` (EN) / `Asli` (ID) for Editor neutral identity.
  - Zero-jargon newbie surface copy: Indonesian uses everyday words (`Tekstur`, `Pendar`, `Tanggal`, `Potong`, `Luruskan`, `Standar/Film/Kotak/Story`, `Lebar/Jalanan/Potret`); `.cube` import stays hidden inside `Settings > Lanjutan & Lab`.
  - 100% EN/ID string & plural parity enforced by `WholeAppIntegrityTest.kt` alongside offline TTF verification, zero production `Log`/`println`/GPS leaks, and Manifest privacy checks.
- **Branding (`ADR-020`)**: Golden Gecko-Camera emblem (`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`) — stealthy gecko perched on minimalist camera body with vertical 3-pinhole Gecko Eye lens (`#E5A93B` on `#000000`).
