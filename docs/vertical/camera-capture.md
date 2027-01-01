---
id: vertical/camera-capture
axis: vertical
modules: [domain, data, engine, app]
applies_to:
  - "app/src/main/java/com/aex/gekka/MainActivity.kt"
  - "app/src/main/java/com/aex/gekka/ui/camera/**"
  - "domain/src/main/kotlin/com/aex/gekka/domain/camera/**"
  - "domain/src/main/kotlin/com/aex/gekka/domain/usecase/CameraUseCases.kt"
  - "engine/src/main/java/com/aex/gekka/engine/camera/**"
depends_on:
  - horizontal/domain-layer
  - horizontal/engine-layer
  - horizontal/app-ui-system
max_lines: 180
---
# Vertical Slice — Camera Viewfinder & Photo Capture

> **User Promise**: *"Pro Engine, Point-and-Shoot Simplicity"* — crafted for **camera newbies who know nothing about settings yet want pro-photographer-grade shots effortlessly**. Precision 3D film LUTs, multi-pass optical halation, S25U anti-oversharpening, `-0.3 EV` daylight balance, ~12MP sizing, sRGB color, and Background Develop run automatically behind the shutter.
> **Contracts**: See [domain-layer.md](../horizontal/domain-layer.md), [engine-layer.md](../horizontal/engine-layer.md), [app-ui-system.md](../horizontal/app-ui-system.md).

## 1. End-to-End Capture Pipeline
```text
Shutter Tap / Volume Key -> CameraViewModel
  -> Optional Timer (0s / 3s / 10s) + Optical Shutter Curtain Pulse (170ms) + GekkaShutterSound
  -> CameraGateway.captureJpeg() [~12MP, EDGE_MODE_OFF, 2-stage AePrecaptureTracker when Flash ON/AUTO]
  -> BackgroundDevelopQueue.enqueue() [max 3 serial jobs; thumbnail progress ring]
       -> DevelopCapturedJpegUseCase -> AndroidMediaRepository.saveCapturedJpeg()
            -> 8-way EXIF + AspectRatioCropMath + sRGB decode -> Opt-in Selfie Mirror -> Opt-in Clean Backup (`DCIM/Gekka/Originals`)
            -> OffscreenBitmapProcessor (shared GLSL LUT + Grain + Glow)
            -> Opt-in DateStampRenderer -> Opt-in SignatureFrameRenderer
            -> MediaStoreSaver -> DCIM/Gekka/GEKKA_*.jpg (EXIF Software=Gekka)
```

## 2. Adaptive Multi-Lens Mapping & Zoom Rail
Only hardware-verified lenses appear on the right-center thumb-zone **Vertical Zoom Rail** (`AdaptiveLensPills`, `10x` top -> `0.6x` bottom + vertical precision tick ruler):

| Zoom Pill | `LensType` | Beginner Readout (ID) | Role | S25 Ultra Hardware |
| :--- | :--- | :--- | :--- | :--- |
| `0.6x` | `ULTRAWIDE` | **Wide** | Landscapes & Macro | 50MP Ultrawide AF |
| `1x` | `WIDE` | **Normal** | Daily primary | 200MP Main (12MP binned) |
| `1.5x` | `STREET_1_5X` | **Street** *(35mm)* | Cafe & Street (replaces `2x` pill; `2x` still reachable via pinch/ruler) | 1.5× in-sensor Main crop |
| `3x` | `TELE_3X` | **Portrait** *(67mm)* | People & Portraits | 10MP 3x Telephoto |
| `5x` | `PERISCOPE_5X` | **Zoom** *(115mm)* | Distant subjects | 50MP 5x Periscope |
| `10x` | `ZOOM_10X` | **Super Zoom** *(230mm)* | Far telephoto (Periscope devices only) | 10× crop on 5x Periscope |
| `Selfie` | `FRONT` | **Depan** | Selfie & Vlog (2-phase 3D GPU frosted-blur flip, 450ms cooldown) | 12MP Front AF |

## 3. Classic Aspect Ratios (`PhotoAspectRatio`)
- Labels pair classic photography ratios with beginner context subtitles in the top selector (`4:3 Standar`, `3:2 Film`, `1:1 Kotak`, `9:16 Story`, `Full Penuh`), automatically rotated for portrait/landscape via `DeviceOrientationTracker` 15° hysteresis + `AspectRatioCropMath`.
- `GekkaViewfinderSurface.updateFramingRect()` adjusts GPU sub-viewport cleanly with `0dp` edge-to-edge letterboxing and zero shutter shift.

## 4. Camera Screen Layout & Gestures (`CameraScreen`)
- **Top Bar (`CameraTopBar`)**: Clean 48dp symmetrical 4-slot beginner controls (Photo: `Flash · Timer · Rasio · Setelan`; Video: **1-tap rear `Lampu` Torch toggle** auto-dimmed on Front · `Timer` · `Kualitas` · `Setelan`) + `StandardModeBanner` (Tier 3) + `FeedbackBanner`. Tapping anywhere on the bottom deck or root letterbox dismisses open menus.
- **Viewfinder HUD (`ViewfinderOverlay`)**:
  - 5 gestures: Pinch zoom (showing zoom readout + beginner role subtitle `Lebar/Normal/Jalanan/Potret/Zoom`), Tap-to-Focus + 1:1 vertical Sun EV drag, **Long-press (`450ms`) AE/AF Lock** (Warm Amber reticle + background-free `TERKUNCI`/`LOCKED`, stays locked after normal photo capture, `250ms` post-EV-drag re-lock settle, tap elsewhere / lens / flip / mode / Pro / pause unlocks), horizontal preset swipe, vertical camera flip.
  - **Invisible Auto Face-Priority Metering (`FaceMeteringTracker`)**: Silently meters AE/AF on detected faces (`400ms` dwell, `800ms` grace, deadband, `<= 1.5Hz`) to rescue backlit portraits/selfies with zero viewfinder boxes, auto-yielding to manual Tap-AF or Mode Pro.
  - 1-Time Gentle Beginner Whisper (`hasSeenSwipeHint`): on first launch only (no popup modal), shows quiet bottom-viewfinder whisper *"Geser layar kiri/kanan untuk ganti gaya"* and auto-dismisses on first swipe or after `5.5s`.
  - Tap-to-Focus temporarily engages `CONTROL_AF_MODE_AUTO` active scan (`CaptureRequestConfigurator`) and resets to continuous AF after `4s`.
  - 3×3 Grid + low-power gravity Horizon Level (`DeviceTiltTracker`, `0°` tactile snap via `GekkaHaptics`, active only when `Grid + Level` is ON & resumed).
  - `DateStampOverlayPreview` renders layered retro quartz-LED amber `'YY MM DD` in Photo mode only and auto-hides while panels/sheets are open.
- **Bottom Thumb Deck (`CameraBottomDock`, `QuickControlTray`)**:
  - `QuickControlTray` (rock-solid zero-jump grid): Photo mode `3×2` (`Garis & Level`, `Mode Foto` [`Standar/Organik/Malam/Potret`, rear only; `Organik` runs `RAW_SENSOR` + GPU ISP w/ silent JPEG fallback & optional Lab `.DNG`], `Frame` [1-tap cycle `Mati → Putih → Hitam → Polaroid → Film → Mati`], `Tanggal`, `Tekstur`, `Pendar`); Video mode `2×2` (`Garis & Level`, `Suara Mic`, `Tekstur`, `Pendar`) — **zero duplicate `Terang` EV tile & zero `Mode Pro` tile**.
  - **Flagship Tactile Haptics (`GekkaHaptics`)**: Linear X-axis motor micro-detents (`USAGE_TOUCH`, strictly obeying Android system haptics) on Zoom Ruler, `0°` Horizon snap, preset switches & Shutter/Video Start-Stop.
  - **Selfie Anti-Fail (`SelfieScreenFlashOverlay` & `mirrorFrontCamera`)**: Front camera photos mirror horizontally by default (before Date Stamp & Signature Frame so text stays readable). When `Flash = ON` (or `AUTO` in dark scenes) on Front Photo, a warm softbox screen flash (`#FFF4E4`) illuminates briefly with guaranteed window-brightness restoration.
  - **Anti-Rugi Original Backup (`keepOriginalPhoto`)**: Opt-in background save of a clean ungraded copy into `DCIM/Gekka/Originals` (0ms added shutter lag; keeps Gekka Gallery free of duplicates).
  - `BottomThumbBar`: Pop-in preview thumbnail (with Background Develop progress ring) | immovable `78dp` Shutter | `180°` Flip.
  - `BottomModeRow`: Borderless spring-underlined `FOTO     VIDEO` anchored quietly below Shutter.

## 5. Key Lifecycle & Edge-Case Acceptance Rules
- **First-Time & Permanently Denied `CAMERA` Permission**: Immediately triggers `onHostResumed()` + `keepScreenOn` once granted. `PermissionStateHelper` persists request state across app kills so permanently denied `CAMERA` swaps `CameraPermissionGate`'s primary CTA straight to `Open Settings` (scrollable with full bar insets).
- **Safe HUD Insets, Overlay Gestures & Honest Hardware**: Floating viewfinder HUDs (`Pinch Zoom`, `Date Stamp`, `Swipe Whisper`) respect `bottomHudInsetDp` on `9:16`/`Full`/Video so Bottom Dock never occludes them; `SmartHintChip` yields to active banners & display cutouts; downward swipe closes open `LookDrawer`/`QuickControlTray` (both have collapse chevrons) instead of flipping the camera; `onTapToFocus` resets manual EV to baseline; countdown shows `×` on Shutter & disables Gallery/Flip; rear Flash/Torch & `Video Stabilization` reflect actual hardware capabilities, and `AdaptiveLensPills` excludes right-edge system gestures.
- **Zero-Blink Return**: `ViewfinderFreezeBuffer` holds last GPU frame across translucent `GalleryActivity` return and Camera2 cold-open warmup.
- **Daylight `-0.3 EV` Baseline**: Applied automatically on `AUTO`/`HDR` via `ExposureBiasPolicy` using real `CONTROL_AE_COMPENSATION_STEP`; skipped on `NIGHT` Extension; user EV Sun rail overrides freely.
- **Thermal Policy**: `drawEveryNthFrame = 1` always (never drops viewfinder FPS); `MODERATE`/`SEVERE` thermal status relaxes heavy preview FX while full JPEG capture still grades 100%.
- **Volume Shutter, Countdown Back-Cancel & Unified Sound**: Physical Volume Up/Down routes through the exact same unified `CameraScreen` shutter handler (Timer, `RECORD_AUDIO`, Haptics, countdown cancel, Start/Stop); Back cancels active `3s`/`10s` countdowns cleanly. Unified `cameraSoundEnabled` (default OFF) plays bespoke soft mechanical shutter PCM & video chimes while respecting Silent/Vibrate and API 33+ mandatory shutter regions.
- **Overlay Gating**: `LookDrawer`, `SmartHintChip`, `AdaptiveLensPills`, and `BackHandler` are strictly gated behind `!isTweakSheetOpen && !isSettingsSheetOpen`.
