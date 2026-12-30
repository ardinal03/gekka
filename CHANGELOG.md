# Changelog — Gekka (`com.aex.gekka`)

All notable releases of **Gekka** (*by AEX*) are documented in this file.

## [1.0.0] — 2026-12-31

Initial production release — **100% Photo Mode & 100% Video Mode**, deep-audited across all 4 modules (`:domain`, `:data`, `:engine`, `:app`) and verified on Samsung Galaxy S25 Ultra (`SM-S938B`) and Galaxy A73 5G (`SM-A736B`).

### Added
- **17 Curated Presets + Bundled `17³` `.cube` 3D Film LUTs**: Analog (`Gold 200`, `Superia 400`, `Cine 800T`, `Koda 64`, `Velvia 50`, `HP5 400`, `Tri-X 400`), 2000s (`Cyber 2004`, `FinePix Chrome`, `DV Cam 2001`, `DSLR Classic`, `Party Flash`), and Modern (`Cinema 2383`, `Docu Neutral`, `Editorial Matte`, `Neon Night`, `Leica Mono`), plus Custom Preset saving & `.cube` import in `Settings > Lanjutan & Lab`.
- **Shared OpenGL ES 3.2 Optical Engine**: Single-source GLSL ES 3.00 pipeline with AgX highlight roll-off, post-LUT skin-tone protection, `1/8-res` multi-pass Halation/Pro-Mist glow FBO, 2-octave organic film grain, vintage outer-corner lateral CA, and `cos⁴` vignette.
- **Complete Photo Capture**: Adaptive 3-Tier multi-lens Zoom Rail (`0.6x · 1x · 1.5x · 3x · 5x · 10x · Selfie`), 5 classic ratios (`4:3 · 3:2 · 1:1 · 16:9 · Full`), Tap-AF + Sun EV rail, **Long-press AE/AF Lock**, invisible backlit Face Metering, optical Waterpass with calibrated haptics, S25U Night/Portrait Extensions (`Mode Foto`), warm Selfie Screen Flash, Selfie Mirror, opt-in `Originals` backup, 4 Signature Frames (`Putih`, `Hitam`, `Polaroid`, `Film 35mm`), retro quartz-LED Date Stamp, Smart Hints, crisp `140ms` optical shutter sound, and hidden `Mode Pro` (`ISO / SS / MF / WB`).
- **Complete Live-LUT Video Capture**: Hardware-honest `4K/1080p` (`30/60fps`) recording, fused OIS+EIS Preview Stabilization, 1-tap rear Torch LED, `0/3/10s` Countdown Timer, **Pause & Resume**, **Flip Front ↔ Back while Paused**, **1-tap Live-LUT Snapshot** mid-REC, 1-tap `Suara Mic` mute toggle, mid-REC live preset switching, and `mirrorFrontCamera` MP4 parity.
- **Gallery, Re-Preset Photo Editor & Lossless Video Trim**: Circular reveal gallery (`DCIM/Gekka`), 1-tap **4K Video Frame Grab**, **Lossless `<0.5s` Video Trim + Mute** (`MediaExtractor`/`MediaMuxer`), 4-tab Photo Editor (`Preset · Atur · Efek · Potong` with `Putar 90°`, D4 `Cermin` flip, zero-black-corner Straighten, 30-step Undo/Redo, 120Hz split-wipe), external Share (`image/*` & `video/*`) + System Photo/Video Picker, and 2 Home Screen shortcuts (`Edit Foto`, `Rekam Video`).
- **Full EN/ID Localization & Offline Privacy**: Complete English & Bahasa Indonesia strings (`locales_config.xml`), zero `INTERNET` / `READ_MEDIA_*` permissions, and guaranteed GPS EXIF stripping.
- **Release Infrastructure**: `v1.0.0` signing setup (`keystore.properties` / CI env vars), hardened R8 rules, `README.md`, `RELEASE_GUIDE.md`, and GitHub Actions CI/CD workflows (`ci.yml`, `release.yml`).

### Hardened (Pre-1.0.0 Deep Audit)
- Fixed Halation/Glow black freeze-frame on resume (`ViewfinderFreezeBuffer` `restoreFboId`), EGL context-loss cleanup, `AtomicReference` snapshot callback safety, FP32 long-session grain wrap, `EglRecordingSurface` dead-surface guard, and `SoundPool` preload race.
- Hardened `CameraEngine` (`@Volatile` sessions, Extension in-flight collision, AE precapture `try/finally` + lock suspension, stale `ImageReader` drain, per-ID capability probe resilience, Front flash AE gate) and `LiveLutVideoRecorder` detach-before-unpause ordering.
- Hardened `:data` & `:app` (`ShareEntryActivity` `content://`-only scheme security check, `VideoTrimmer` overflow/32MB/FD leak guards, `PresetThumbnailRenderer` cancellation cleanup, `DateStampRenderer` non-mutating copy, `MediaStoreSaver` explicit GPS strip, `VideoTrimSheet` mid-save Back & `ON_PAUSE` guards, `EditorActivity`/`GalleryActivity` config-change state persistence, synchronous capture/video transition guards).
