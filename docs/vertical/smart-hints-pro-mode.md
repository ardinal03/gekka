---
id: vertical/smart-hints-pro-mode
axis: vertical
modules: [domain, engine, app]
applies_to:
  - "domain/src/main/kotlin/com/aex/gekka/domain/hints/**"
  - "domain/src/main/kotlin/com/aex/gekka/domain/camera/WhiteBalanceKelvinMapper.kt"
  - "engine/src/main/java/com/aex/gekka/engine/camera/SceneMetricsExtractor.kt"
  - "app/src/main/java/com/aex/gekka/ui/camera/components/SmartHintChip.kt"
  - "app/src/main/java/com/aex/gekka/ui/camera/components/HiddenProBar.kt"
  - "app/src/main/java/com/aex/gekka/ui/settings/components/AdvancedLabSection.kt"
depends_on:
  - horizontal/domain-layer
  - horizontal/engine-layer
max_lines: 180
---
# Vertical Slice — Smart Hints & Hidden Mode Pro

> **User Promise**: Gentle, zero-jargon scene guidance that never spams the viewfinder, paired with an optional manual **Mode Pro** tucked safely inside `Settings > Lanjutan & Lab` (OFF by default) for power-user emergencies.
> **Contracts**: Evaluator in [domain-layer.md](../horizontal/domain-layer.md), Camera2 overrides in [engine-layer.md](../horizontal/engine-layer.md).

## 1. Smart Hints Engine (`SmartHintEvaluator`)
- **Telemetry**: `SceneMetricsExtractor` extracts `SceneMetrics` from `TotalCaptureResult` throttled to **`<= 2 Hz`** (ISO, AE state, focus distance diopters, face count & relative area).
- **Restraint Rules**:
  - Dwell debounce: **`>= 1.5s`** continuous trigger before emitting.
  - Cooldown: **`>= 8s`** between hints; at most **1** hint visible at a time.
  - **Dismissal & Fallthrough (`ADR-021` / 33-bug fix)**: `SmartHintEvaluator` tracks `dismissedActions` and `emittedActionsById` per candidate inside `detectCandidate()`. Dismissing a higher-priority hint (e.g., Portrait or Macro) allows lower-priority hints (e.g., Low-Light Night) to surface while preventing duplicate re-emission of an already dismissed action (e.g., `ApplyPreset("cine_800t")` after dismissing `hint_concert_5x`).
  - **Mid-Video Lock**: Flash and hardware-mutating Smart Hints are suppressed while `isRecordingVideo == true`.

### Active Smart Hint Rules (Zero-Jargon Indonesian Copy)
| Trigger Condition | `SmartHintAction` | Indonesian Whisper Copy |
| :--- | :--- | :--- |
| Preset `party_flash` active & `flashMode == OFF` | `EnableFlash` | `"Nyalakan Flash untuk Party Flash?"` |
| Low light (`iso >= 1600` / low AE) & not night preset | `ApplyPreset("cine_800t")` | `"Cahaya redup — coba Cine 800T"` |
| Face detected (`faceCount >= 1`, area `>= 8%`) on `1x` & not portrait preset | `SwitchLensAndPreset(TELE_3X, "dslr_classic")` *(fallback `gold_200` if no 3x lens)* | `"Foto orang? Coba Portrait 3x"` |
| Very close subject (`focusDistanceDiopters >= 7.0f`, `< ~14 cm`) on `1x` | `SwitchLens(ULTRAWIDE)` | `"Objek dekat — pindah ke Wide Macro"` |
| High zoom (`>= 4.5x`) in dark scene & not `cine_800t`/`neon_night` | `ApplyPreset("cine_800t")` | `"Zoom malam — coba Cine 800T"` |
| Face detected (`>= 8%` area) & active lens supports `BOKEH` (`Flash = OFF`, no Pro overrides) | `EnableSceneBoost(PORTRAIT)` | `"Foto orang? Aktifkan Blur Potret"` |
| Very dark (`iso >= 2400` / brightness `< 0.17`) & active lens supports `NIGHT` (`Flash = OFF`, no Pro overrides) | `EnableSceneBoost(NIGHT)` | `"Sangat gelap — aktifkan Mode Malam?"` |
| Very low light (`iso >= 3200` / brightness `< 0.14`) on slow-shutter night preset (`cine_800t` / `neon_night`) | `Acknowledge` *(informational whisper, no `Pakai` CTA)* | `"Cahaya redup — tahan sebentar agar tidak blur"` |

### Whisper UI (`SmartHintChip` & 1-Time Swipe Whisper)
- 100% background-free top-viewfinder floating chip with pulsing Warm Amber dot, zero `×` button. Actionable hints show `Pakai`; `Acknowledge` whispers omit the CTA and dismiss cleanly on tap or horizontal swipe (`> 56dp`).
- First-launch non-blocking swipe whisper (`AppSettings.hasSeenSwipeHint`): quietly shows *"Geser layar kiri/kanan untuk ganti gaya"* once at viewfinder bottom, auto-dismissing on first swipe or after `5.5s`.
- Hidden automatically whenever `SimpleTweakSheet` or `SettingsSheet` is open.

## 2. Hidden Mode Pro (`AdvancedLabSection` + `HiddenProBar`)
- **Zero-Jargon Isolation**: Technical photography terms (`ISO`, `SS`, `MF`, `WB`) NEVER appear on the default camera surface or `QuickControlTray`.
- **Entry Point**: Collapsible **`Settings > Lanjutan & Lab`** (collapsed & OFF by default). Turning on `Mode Pro (Kontrol Manual)` reveals `HiddenProBar` directly above the bottom look/menu row (with `0px` shutter shift).
- **Controls (`HiddenProBar`)**: Symmetrical 4-column Dark Leica hardware bar (`16×2dp` Amber LED indicator + 120Hz `GekkaExpressiveSlider` + right `Auto` reset):
  1. **`ISO`** — bounded by runtime-probed `DeviceCameraCapabilities.isoRange`
  2. **`SS`** (Shutter Speed) — bounded by probed `exposureTimeRangeNs`
  3. **`MF`** (Manual Focus) — bounded by probed `minFocusDistanceDiopters`
  4. **`WB`** (White Balance Kelvin `2500K..8000K`) — mapped via `WhiteBalanceKelvinMapper` to `COLOR_CORRECTION_GAINS`
- **Automatic Camera2 Extension Bypass (`ADR-021`)**: Whenever any manual `ProOverrides` field is non-null (`CameraEngine.hasManualProOverrides()`), Camera2 Extensions (`NIGHT`/`BOKEH`/`HDR`) automatically bypass to `ExtensionMode.AUTO` (mirroring Flash behavior) so manual `SENSOR_SENSITIVITY`/`EXPOSURE_TIME`/`LENS_FOCUS_DISTANCE`/`COLOR_CORRECTION_GAINS` take true hardware effect — and seamlessly restore once Pro overrides are reset to `Auto` or Mode Pro is turned off.
- **Explicitly Excluded (`ADR-019`)**: No RAW DNG capture, no Histogram/Zebras/Focus Peaking, no manual `NOISE_REDUCTION_MODE`.
