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
| **`GekkaEditorialDialog` / `ExternalSaveCompleteOverlay`** | Bespoke obsidian modal (`0.5dp` rim, 50/50 split action footer) & post-save `Bagikan` / `Selesai` overlay shown when `EditorActivity` finishes an external Share/Shortcut session. |
| **`GekkaHaptics`** | API 31+ tactile controller: X-axis primitives (`PRIMITIVE_LOW_TICK`/`TICK`/`CLICK`) on flagships + calibrated `VibrationEffect.createOneShot`/`createWaveform` fallback on ERM devices (e.g. Galaxy A73 5G), routed via `VibrationAttributes.USAGE_TOUCH` for Zoom Ruler, `0°` Horizon snap, preset swipes & shutter. |
| **`PresetTabRow` / `PresetCarousel`** | Shared identically between Camera `LookDrawer` and Editor `EditorPresetPane` (`★ Pilihan`, `Analog`, `2000-an`, `Modern`, conditional `Kustom`; frameless `74×54dp` live-graded thumbnails + single 1-line preset name above a full-width hairline intensity slider). |

## 3. Multi-Activity Topology & Lifecycle

```text
MainActivity (CameraScreen + Volume Shutter + Video Shortcut + CameraPermissionGate)
  └── launches -> GalleryActivity (translucent window, GalleryCircleRevealHost 54dp morph -> GalleryEditorScreen)
                    └── launches (singleTop, isLaunchingEditor guard) -> EditorActivity (opaque #000000 -> RESULT_OK URI)
ShareEntryActivity (exported="true": ACTION_SEND/EDIT image/* + Edit Foto Home Shortcut)
  └── routes directly -> EditorActivity (external mode -> ExternalSaveCompleteOverlay)
```
- **Zero-Permission URI Propagation & App Shortcuts (`ADR-027`, `ADR-028`)**: `ShareEntryActivity` is the sole external content entry (`EditorActivity` stays `exported="false"`), propagating `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION` with zero storage permissions. `res/xml/shortcuts.xml` exposes 2 lean localized Home Screen shortcuts (`Edit Foto`, `Rekam Video`).
- **Frame-0 RAM Seed**: `MainActivity` -> `GalleryActivity` -> `EditorActivity` pass a 1-shot in-memory bitmap seed for instant 0-frame visual handoff before disk decode finishes.
- **Android 16/17 Predictive Back**: `enableOnBackInvokedCallback="true"` at `<application>` level for clean predictive back on `MainActivity` and `EditorActivity`, while `GalleryActivity` explicitly opts out (`enableOnBackInvokedCallback="false"`) to preserve its custom `GalleryCircleRevealHost` 54dp circular morph without translucent window squish.
- **Camera Session Ownership**: `CameraViewModel` acquires a `cameraSessionToken` from `CameraGateway` and calls `releaseSession(token)` in `onCleared()` so Activity recreation cannot tear down a newer instance's Camera2 session.

## 4. DI Composition Root & Resources (`di/`, `ui/resources/`, `res/`)

- **`GekkaApplication` & Hilt DI (`di/`, `ADR-037`)**: `@HiltAndroidApp` triggers `GekkaAppInitializer`; `DispatcherModule`, `AppModule`, `AppPorts`/`AppPortImplementations`, and `GalleryTransitionCache` wire `:data` (`DataModule`) and `:engine` (`EngineModule`, `ViewfinderSurfaceBridge`) into `@AndroidEntryPoint` Activities and `@HiltViewModel`s.
- **Localization (`values/strings.xml` EN + `values-in/strings.xml` ID + `xml/locales_config.xml`)**:
  - Aesthetic concise **English** preset names + `Original` (EN) / `Asli` (ID) for Editor neutral identity.
  - Zero-jargon newbie surface copy: Indonesian uses everyday words (`Tekstur`, `Pendar`, `Tanggal`, `Potong`, `Luruskan`, `Standar/Film/Kotak/Story`, `Lebar/Jalanan/Potret`); `.cube` import stays hidden inside `Settings > Lanjutan & Lab`.
  - 100% EN/ID string & plural parity enforced by `WholeAppIntegrityTest.kt` alongside offline TTF verification, zero production `Log`/`println`/GPS leaks, and Manifest privacy checks.
- **Branding (`ADR-020`, `ADR-032`)**: Golden Gecko-Iris Aperture Lens adaptive icon (`drawable/ic_launcher_foreground.xml` `<bitmap android:mipMap="true" android:filter="true" android:antialias="true" />` backed by Lanczos-prefiltered `mipmap-{mdpi..xxxhdpi}/ic_launcher_foreground_src.webp`, full-bleed satin obsidian diagonal gradient `drawable/ic_launcher_background.xml`, matching 6-blade geometric `drawable/ic_launcher_monochrome.xml`, and dedicated `1024×1024` `drawable-nodpi/ic_splash_logo.webp` wired to `Theme.Gekka.Starting` SplashScreen).
