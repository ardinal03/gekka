---
id: vertical/settings-localization
axis: vertical
modules: [domain, data, app]
applies_to:
  - "app/src/main/java/com/aex/gekka/ui/settings/**"
  - "app/src/main/java/com/aex/gekka/ui/resources/**"
  - "app/src/main/res/values*/strings.xml"
  - "app/src/main/res/xml/locales_config.xml"
  - "domain/src/main/kotlin/com/aex/gekka/domain/model/SettingsModels.kt"
  - "data/src/main/java/com/aex/gekka/data/local/GekkaSettingsDataStore.kt"
depends_on:
  - horizontal/app-ui-system
  - horizontal/data-layer
max_lines: 180
---
# Vertical Slice — Settings, Custom Preset Manager & Localization

> **User Promise**: Flat, clutter-free editorial Settings with zero AI-card chrome, safe custom preset management, collapsible power-user `Lanjutan & Lab`, and 100% EN/ID localization parity.
> **Contracts**: Persistence in [data-layer.md](../horizontal/data-layer.md), theme/resources in [app-ui-system.md](../horizontal/app-ui-system.md).

## 1. Settings Sheet Structure (`SettingsSheet` & `SettingsViewModel`)
Rendered inside `GekkaBottomSheet` with flat section headers (`SettingsSectionHeader`), `0.5dp` hairline dividers (`SettingsHairlineDivider`), ripple-free `44×24dp` precision switches (`GekkaPrecisionSwitch`), and spring sliding-pill segmented bars (`SettingsSlidingSegmentedBar`):

| Section | Controls & Defaults | Notes |
| :--- | :--- | :--- |
| **`KAMERA & VIDEO`** | `Suara Kamera` (`cameraSoundEnabled`, default **OFF**, unified photo & video tones)<br>`Selfie Seperti Layar` (`mirrorFrontCamera`, default **ON**)<br>`Simpan Foto Asli` (`keepOriginalPhoto`, default **OFF**, saves clean backup in `DCIM/Gekka/Originals`)<br>`Stabilisasi Video` (`videoStabilizationEnabled`, default **ON**, turn off for tripod/gimbal) | Ultra-lean 4-switch group with **zero duplicates**: Video Quality lives in `CameraTopBar`, Frame & Date Stamp live 1-tap in `QuickControlTray`, and Volume Shutter is always active automatically |
| **`KOLEKSI & LANJUTAN`** | `Preset Saya` (`CustomPresetManagerSection`: **auto-hidden when empty**, collapsible accordion with swatches, rename & ref-counted delete)<br>`Lanjutan & Lab` (`AdvancedLabSection`: **collapsed by default**, holds `Mode Pro` & `Import Filter (.cube LUT)`) | Keeps beginner Settings ultra-clean (only 4 switches + 1 collapsed row until user saves a custom preset) |
| **`Profil Perangkat`** | `DeviceTierStatusCard` — flat editorial hardware footer (`GEKKA — BY AEX` + live calibration tier e.g. `"Terkalibrasi Penuh: Galaxy S25 Ultra"`, zero card/dot chrome) | Read-only status derived from `GetDeviceIdentityUseCase` |

## 2. Persistence & Ordering Guarantee
- All Settings toggles route through `UpdateAppSettingsUseCase` -> `LocalPresetRepository`'s strict FIFO `Channel` queue -> `GekkaSettingsDataStore` atomic `update(transform)` so rapid back-to-back toggles never race or drop updates.
- Rename and delete failures surface explicit user-facing feedback via `SettingsFeedback` (covered by `SettingsViewModelTest`).

## 3. Mixed-Language Copy & Localization Contract (`ADR-020`, `WholeAppIntegrityTest`)
- **Language Split**:
  - **Preset Names**: Aesthetic concise English (`Gold 200`, `Cine 800T`, `Cyber 2004`, `Cinema 2383`, `Docu Neutral`), plus localized `Original` (EN) / `Asli` (ID) for `CameraPreset.ORIGINAL` (`preset_original_name`, `tagline_original`).
  - **UI Labels, Sliders, Optical FX, Smart Hints & Settings**: Full bilingual support via Android Per-App Language (`res/xml/locales_config.xml`) — natural English in `res/values/strings.xml` and casual zero-jargon Indonesian in `res/values-in/strings.xml`, centralized through `GekkaStringMapper`.
- **Automated Integrity Gate (`WholeAppIntegrityTest.kt`)**:
  1. Verifies **100% key parity** across all `<string>` and `<plurals>` entries between `values/strings.xml` and `values-in/strings.xml`.
  2. Verifies offline Plus Jakarta Sans & JetBrains Mono TTF font files exist in `res/font/`.
  3. Verifies `locales_config.xml`, zero `INTERNET` / broad storage permissions, zero fixed portrait lock, and zero production `Log.*` / `println` / GPS location leaks.
