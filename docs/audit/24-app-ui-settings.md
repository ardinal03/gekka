# Audit Slice 24: `app-ui-settings`

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `app/src/main/java/com/aex/gekka/ui/settings` (3 file: `SettingsUiState.kt` [30 L], `SettingsViewModel.kt` [187 L], `SettingsSheet.kt` [179 L])
- **Acuan Phase 0**: `01-deps-gradle-toolchain.md` (`compose_compiler_config.conf`), `03-deps-runtime-storage-di.md` (Coroutines, `collectAsStateWithLifecycle`, `Timber` hygiene).

## 2. Daftar Temuan
| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `24-01` | High | `SettingsSheet.kt:160` | Security / Intent Launch Safety | `cubePickerLauncher.launch(arrayOf("*/*"))` (`OpenDocument`) tidak memiliki `try { ... } catch (e: ActivityNotFoundException)`. Pada profil terbatas, Android Go, atau custom ROM tanpa `DocumentsUI`, mengetuk *Import Filter (.cube)* langsung membuat `MainActivity` crash. | Bungkus `cubePickerLauncher.launch(...)` dengan `try/catch (ActivityNotFoundException)`, log via `Timber.w`, dan tampilkan banner error melalui `SettingsViewModel`; hoist `arrayOf("*/*")` menjadi `private val`. |
| `24-02` | Medium | `SettingsViewModel.kt:126-128,142-144` | Concurrency / Error Handling | `confirmRenamePreset` dan `deletePreset` memanggil `withContext(ioDispatcher)` tanpa `runSuspendCatching` (berbeda dengan `importCubeLutFromUri`), sehingga `RuntimeException`/`SecurityException` dari `PresetRepository` akan menjatuhkan `viewModelScope`. | Bungkus kedua blok `withContext(ioDispatcher)` dengan `runSuspendCatching`, log via `Timber.w`, dan petakan `.getOrDefault(false)` ke `SettingsFeedback.PresetActionFailed`. |
| `24-03` | Medium | `SettingsViewModel.kt:162-182`, `SettingsSheet.kt:56-67` | Concurrency / Feedback Race & Logging | `importCubeLutFromUri` menelan error via `.getOrNull()` tanpa `Timber` log dan tanpa guard re-entrancy (`isImportingLut`/`Mutex`) untuk file `.cube` hingga 12 MB. Selain itu, jika sheet ditutup sebelum impor selesai, coroutine yang selesai belakangan memicu `LaunchedEffect(state.feedback, state.feedbackId)` dan mengonsumsi timer `2_200L` secara diam-diam di belakang sheet tertutup. | Log exception dengan `Timber.w`, cegah impor `.cube` paralel (`Mutex` / single-flight), dan kunci `LaunchedEffect(visible, state.feedback, state.feedbackId)` pada `if (visible && state.feedback != null)`. |
| `24-04` | Low | `SettingsSheet.kt:76-94` | Compose Animation | `AnimatedVisibility(visible = state.feedback != null, exit = fadeOut())` membungkus `state.feedback?.let { ... }`, sehingga saat `feedback` menjadi `null` teks langsung hilang pada frame pertama sebelum `fadeOut()` berjalan. | Simpan `SettingsFeedback` non-null terakhir (atau gunakan `AnimatedContent`) agar `fadeOut()` menganimasikan teks banner dengan mulus. |
| `24-05` | Low | `SettingsSheet.kt:170-177`, `SettingsViewModel.kt:120-124` | Dialog Keying & Input Validation | `RenamePresetDialog` belum dibungkus `key(preset.id)`, dan `confirmRenamePreset` tidak memvalidasi batas 40 karakter (`MAX_PRESET_NAME_LENGTH`) maupun short-circuit bila nama baru sama dengan `target.name`. | Bungkus `RenamePresetDialog` dalam `key(preset.id)` dan tambahkan validasi panjang serta no-op guard di `confirmRenamePreset`. |
| `24-06` | Low | `SettingsViewModel.kt:53-85,108-110` | Flow & Capability Guard | `observePresets().collect` memfilter dan mengonversi `ImmutableList` di `Main` alih-alih `defaultDispatcher`; `setSaveOrganicDng(enabled)` tidak mengecek `_uiState.value.supportsRawSensor` di ViewModel. | Tambahkan `flowOn(defaultDispatcher)` untuk transformasi daftar preset dan guard `supportsRawSensor` di `setSaveOrganicDng`. |

## 3. Baseline Terverifikasi Baik
- **`collectAsStateWithLifecycle()`**: `SettingsSheet.kt:18,48` konsisten memakai `collectAsStateWithLifecycle()`.
- **Stabilitas State**: `SettingsUiState.kt` memakai `@Immutable` dan `ImmutableList` (`persistentListOf()`), berpasangan dengan `compose_compiler_config.conf`.
- **Cancellation & Region Shutter Lock**: `importCubeLutFromUri` memakai `runSuspendCatching` (`CancellationException` dilempar ulang) dan `stream.use`; `setCameraSoundEnabled` menegakkan `audioFeedback.isMandatoryByRegion()`.

## 4. Catatan Library / Integrasi
- Tidak ada library baru untuk slice ini; `kotlinx-collections-immutable:0.5.2`, `lifecycle-runtime-compose:2.11.1`, dan `GekkaBottomSheet` terintegrasi bersih.

## 5. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
