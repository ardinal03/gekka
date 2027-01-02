# Audit Slice 03: Runtime, Storage, Coroutines & DI

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**:
  - **DataStore Preferences** (`1.3.0`): `data/src/main/java/com/aex/gekka/data/local/GekkaSettingsDataStore.kt`, `app/src/main/java/com/aex/gekka/ui/camera/PermissionStateHelper.kt`
  - **Kotlinx Serialization & Disk Persistence** (`1.13.0`): `data/src/main/java/com/aex/gekka/data/local/PresetCatalogDiskStore.kt`
  - **Coroutines & Hilt DI** (`1.11.0`, Hilt `2.61`): `app/src/main/java/com/aex/gekka/di/DispatcherModule.kt`, `AppModule.kt`, `GekkaAppInitializer.kt`, `data/src/main/java/com/aex/gekka/data/di/DataModule.kt`, `engine/src/main/java/com/aex/gekka/engine/di/EngineModule.kt`
  - **Runtime / Observability / Startup**: `GekkaApplication.kt` (`Timber 5.0.1`, `StrictMode`), `app/build.gradle.kts` (`leakcanary-android 2.14`, `androidx-profileinstaller 1.4.1`), UI screens & states (`collectAsStateWithLifecycle`, `kotlinx-collections-immutable 0.5.2`).
- **Acuan Phase 0**:
  - Seluruh penyimpanan lokal wajib tahan korupsi data (`ReplaceFileCorruptionHandler`, atomic write), bebas silent-swallow exception pada scope aplikasi, dan konsisten dalam pengelolaan DI & dispatcher.

## 2. Daftar Temuan

| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 03-01 | High | `app/src/main/java/com/aex/gekka/ui/camera/PermissionStateHelper.kt:35-51` | Storage / Concurrency | `PreferenceDataStoreFactory.create(...)` dibuat **tanpa** `ReplaceFileCorruptionHandler` (berbeda dengan `GekkaSettingsDataStore.kt:144`), sehingga file `.preferences_pb` yang korup dapat memicu `CorruptionException` tak tertangani. Selain itu, `PermissionStateHelper` adalah global `object` dengan `CoroutineScope(SupervisorJob() + Dispatchers.IO)` sendiri di luar Hilt DI dan memaksa `:app` bergantung langsung pada `datastore-preferences`. | Tambahkan `ReplaceFileCorruptionHandler { emptyPreferences() }` dan migrasikan ke class `@Singleton` terinjeksi Hilt menggunakan `@IoDispatcher` (atau pindahkan ke `:data`). |
| 03-02 | High | `app/src/main/java/com/aex/gekka/di/DispatcherModule.kt:40-44`, `data/src/main/java/com/aex/gekka/data/di/DataModule.kt:48-59` | Concurrency / Observability | `@ApplicationScope` memakai `CoroutineExceptionHandler { _, _ -> }` kosong yang menelan uncaught exception secara diam-diam, sedangkan `DataModule` membuat `CoroutineScope` terpisah untuk `GekkaSettingsDataStore` dan `LocalPresetRepository`. | Catat uncaught exception di `DispatcherModule` via `Timber.e(err, ...)` (terutama untuk debug/diagnostik) dan konsolidasikan lifecycle scope aplikasi melalui DI. |
| 03-03 | Medium | `data/src/main/java/com/aex/gekka/data/local/PresetCatalogDiskStore.kt:34-39,52-63` | Storage / Serialization | Konfigurasi `Json` (`ignoreUnknownKeys`, `coerceInputValues`, `encodeDefaults`) sudah baik untuk evolusi skema, namun `readSnapshot()` menelan error deserialisasi via `runCatching { ... }.getOrNull()` tanpa logging maupun karantina file korup sehingga preset kustom bisa hilang diam-diam saat write berikutnya. | Tambahkan `.onFailure { Timber.w(it, ...) }` dan backup/karantina file katalog korup sebelum ditimpa ulang. |
| 03-04 | Medium | `app/build.gradle.kts:145` | Build / Startup Performance | `androidx.profileinstaller:1.4.1` terpasang di `:app`, tetapi belum ada `baseline-prof.txt` maupun modul `:baselineprofile` di repositori, sehingga hanya menambah overhead `ContentProvider` saat startup tanpa payload profil. | Tambahkan `baseline-prof.txt` untuk jalur cold start kamera/editor atau hapus dependensi `profileinstaller` hingga profil tersedia. |
| 03-05 | Medium | `data/src/main/java/com/aex/gekka/data/di/DataModule.kt:67-89` | DI | `MediaStoreSaver(context.contentResolver)` diinstansiasi dua kali (`provideVideoTrimmer` dan `provideMediaRepository`) alih-alih dibagi melalui satu provider `@Singleton`. | Sediakan satu `@Singleton` `@Provides` untuk `MediaStoreSaver` di `DataModule`. |
| 03-06 | Low | `GekkaApplication.kt:28-50`, `app/build.gradle.kts:154`, UI screens & UiState | Runtime Hygiene (Baseline Terverifikasi) | Praktik baik yang sudah terverifikasi sebagai acuan Phase 1–4: `collectAsStateWithLifecycle()` dipakai di 4 layar utama (`CameraScreen`, `SettingsSheet`, `GalleryEditorScreen`, `PhotoEditorScreen`); `ImmutableList`/`persistentListOf` dipakai di UiState utama; `Timber.DebugTree()` & `StrictMode` hanya aktif pada `BuildConfig.DEBUG`; `LeakCanary` terisolasi di `debugImplementation`. | Pertahankan baseline ini pada seluruh slice Phase 1–4; pastikan tidak ada regresi ke `collectAsState()` atau `Timber.plant` di release. |

## 3. Keputusan Library & Rasionalisasi Dependency (Wajib — Acuan Hardening)
- **Wajib — Tambah Baseline Profile (`androidx.baselineprofile` + `androidx.benchmark:benchmark-macro-junit4`)**: buat modul `:baselineprofile` untuk menghasilkan `baseline-prof.txt` nyata (optimasi cold-start TTFF kamera/editor via `androidx-profileinstaller`, terkait `03-04`).
- **Wajib — Hapus `androidx-datastore-preferences` dari `app/build.gradle.kts`**: pindahkan `PermissionStateHelper` / abstraksi persistence-nya ke `:data` agar seluruh penyimpanan lokal terpusat di `:data` (terkait `03-01`).
- **Wajib — Tambah `org.robolectric:robolectric:4.14.1` (`testImplementation` di `:engine`)**: aktifkan pengujian regresi JVM cepat tanpa emulator untuk kelas `:engine` yang terikat framework Android (`Handler`/`Looper`/`Rect`/`Rational`/`MediaCodecInfo`, mencakup `CAM-01`..`CAM-10` dan `GLV-01`/`GLV-05`/`GLV-10`) tanpa dampak ukuran APK.
- **Guardrail Runtime & Testing (Dilarang)**: `desugar_jdk_libs` (`minSdk 31` sudah mendukung penuh `java.time.*` & Java 17 APIs) serta MockK/Mockito (pertahankan pure-JVM fakes + `kotlinx-coroutines-test` + `turbine` + `robolectric`).

## 4. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
