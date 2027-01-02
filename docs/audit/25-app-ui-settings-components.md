# Audit Slice 25: `app-ui-settings-components`

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `app/src/main/java/com/aex/gekka/ui/settings/components` (4 file: `AdvancedLabSection.kt` [145 L], `CustomPresetManagerSection.kt` [330 L], `DeviceTierStatusCard.kt` [49 L], `SettingsToggleRows.kt` [275 L]) + `app/src/test/java/com/aex/gekka/ui/settings/SettingsViewModelTest.kt` (140 L)
- **Acuan Phase 0**: `01-deps-gradle-toolchain.md` (`compose_compiler_config.conf`), `03-deps-runtime-storage-di.md` (`ImmutableList`, Compose UI & test).

## 2. Daftar Temuan
| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `25-01` | High | `CustomPresetManagerSection.kt:190` | Correctness / Logic Bug | `val hasUserLut = target.lutAssetPath?.startsWith("luts/") == true` selalu bernilai **`false`**, karena `PresetCatalogDiskStore` menyimpan `.cube` impor sebagai `"lut_<uuid8>.cube"` (tanpa awalan `"luts/"`, sementara LUT bawaan memakai `"asset://luts/"`). Dialog hapus preset LUT kustom tidak pernah menampilkan peringatan penghapusan file `.cube` (`settings_delete_confirm_body_lut`). | Ganti pengecekan ke `target.lutAssetPath != null && !Storage.isBundledLutPath(target.lutAssetPath)` (konsisten dengan `derivePresetSwatch` di baris 295). |
| `25-02` | Medium | `CustomPresetManagerSection.kt:65,163-173` | Compose Stability & Recomposition | Parameter `customPresets` bertipe `List<CameraPreset>` alih-alih `ImmutableList<CameraPreset>`, dan iterasi `customPresets.forEach` tidak memakai `key(preset.id)`, sehingga penambahan preset baru di indeks `0` menggeser dan merekomposisi seluruh baris. | Ubah parameter ke `ImmutableList<CameraPreset>` dan bungkus tiap `CustomPresetItemRow` (+ divider) dalam `key(preset.id)`. |
| `25-03` | Medium | `CustomPresetManagerSection.kt:71,179-203` | Lifecycle / Dialog Overlay | `pendingDeleteId` disimpan lokal di `rememberSaveable` dan tidak dibersihkan saat `SettingsSheet` menutup (berbeda dengan `RenamePresetDialog` yang di-hoist ke `SettingsUiState`), sehingga dialog hapus tetap melayang selama animasi keluar sheet 160ms. | Hoist `pendingDeletePreset` ke `SettingsUiState` / `SettingsViewModel` dan bersihkan di `onSheetDismissed()` serta guard dengan `if (visible)`. |
| `25-04` | Medium | `SettingsViewModelTest.kt:1-140` | Test Coverage | Belum ada unit test untuk `importCubeLutFromUri()` (sukses, `null` stream, `CubeLutParseException`, `CancellationException`), penguncian `isShutterSoundMandatory == true`, `confirmRenamePreset()` sukses + guard nama kosong, `deletePreset()` sukses, `onSheetDismissed()`, dan emisi `capabilitiesFlow`. | Tambahkan skenario unit test tersebut di `SettingsViewModelTest` menggunakan fake URI resolver dan `FakeCameraAudioFeedback(mandatory = true)`. |
| `25-05` | Low | `AdvancedLabSection.kt:76-81`, `CustomPresetManagerSection.kt:96-102,152,236-247`, `SettingsToggleRows.kt:61-73`, `DeviceTierStatusCard.kt:43` | Accessibility (Semantics & Contrast) | Header collapsible belum menyertakan `stateDescription` (expanded/collapsed); `SettingsSectionHeader` belum memakai `semantics { heading() }`; ikon rename/delete tidak menyebut nama preset di `contentDescription`; dan teks sekunder `alpha = 0.56f` di atas `SurfaceElevated` menghasilkan kontras ~2.7:1 (< 4.5:1 WCAG AA). | Tambahkan `stateDescription`, `heading()`, parameter nama preset pada `cd_rename_preset`/`cd_delete_preset`, dan naikkan alpha teks sekunder ke `>= 0.72f`. |
| `25-06` | Low | `SettingsToggleRows.kt:93-139,235-275` | Dead Code & RTL Directionality | `SettingsSlidingSegmentedBar` tidak memiliki caller sama sekali; `GekkaPrecisionSwitch` (`L267`) menganimasikan `translationX` positif dengan asumsi LTR sehingga thumb terpotong pada layout RTL. | Hapus `SettingsSlidingSegmentedBar` yang tidak terpakai dan balik tanda `translationX` saat `LocalLayoutDirection.current == LayoutDirection.Rtl`. |

## 3. Baseline Terverifikasi Baik
- **Touch Target >= 48dp**: Seluruh kontrol interaktif memenuhi standar (`SettingsSwitchRow` `60.dp`, `ImportLutActionRow` `56.dp`, header collapsible `60.dp`, `FlatPresetIconAction` `48.dp`).
- **Hidden Pro Mode (`Lanjutan & Lab`)**: Default collapsed (`expanded = false`), dan toggle `Save .DNG` terkunci aman pada `supportsRawSensor`.
- **Switch Semantics & Zero Leaks**: `SettingsSwitchRow` memakai `.toggleable(..., role = Role.Switch)` dengan haptics; nol `Log`/`println` maupun `startActivity` tak terjaga.

## 4. Catatan Library / Integrasi
- Kontrak path LUT (`GekkaConstants.Storage.isBundledLutPath` vs `"lut_<uuid>.cube"`) perlu diselaraskan pada `CustomPresetManagerSection.kt:190` (`25-01`).

## 5. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
