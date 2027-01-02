# Audit Slice 13: `:data` DI (`data.di`)

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `data/src/main/java/com/aex/gekka/data/di` (1 file, 119 LOC: `DataModule.kt`)
- **Acuan Phase 0 & Phase 1**:
  - `03-02`: konsolidasi `@ApplicationScope` & `CoroutineExceptionHandler` agar tidak membuat scope terpisah tanpa handler.
  - `03-05`: konsolidasi provider `MediaStoreSaver` menjadi satu `@Singleton`.
  - `11-02`: hindari blocking disk I/O saat inisialisasi singleton di thread pemanggil.

## 2. Daftar Temuan

| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 13-01 | High | `DataModule.kt:47-58` | Concurrency / Lifecycle (`03-02`) | `providePresetRepository` membuat **dua** instance `CoroutineScope(SupervisorJob() + ioDispatcher)` terpisah, dan scope untuk `GekkaSettingsDataStore.create` (L49) tidak memiliki `CoroutineExceptionHandler`. | Pindahkan qualifier `@ApplicationScope` ke `:domain/di` (atau sediakan satu scope `@Singleton` di DI) dan bagikan ke DataStore & `LocalPresetRepository` dengan `CoroutineExceptionHandler` terpasang. |
| 13-02 | High | `DataModule.kt:43-62` | Concurrency / IO (`11-02`) | `providePresetRepository` menginstansiasi `LocalPresetRepository` secara sinkron di dalam `@Provides @Singleton`, memicu disk I/O `cleanupOrphanTempFiles` + `readSnapshot()` pada thread pertama yang me-resolve Hilt `PresetRepository` (sering kali Main thread). | Hydrate katalog secara asinkron di `@IoDispatcher` alih-alih blocking di dalam `@Provides` / `init`. |
| 13-03 | Medium | `DataModule.kt:70,81` | DI (`03-05`) | `MediaStoreSaver(context.contentResolver)` diinstansiasi dua kali (`provideVideoTrimmer` L70 dan `provideMediaRepository` L81). | Tambahkan `@Provides @Singleton fun provideMediaStoreSaver(@ApplicationContext context: Context): MediaStoreSaver` dan injeksikan ke kedua provider. |
| 13-04 | Low | `DataModule.kt:59-61` | Hygiene / Exceptions | `bundledLutOpener` memakai `runCatching { context.assets.open(assetPath) }.getOrNull()` yang menelan `Throwable` (termasuk `Error`) dan menghilangkan diagnostik. | Tangkap `IOException` secara spesifik dan catat kegagalan tak terduga (selain `FileNotFoundException`) via `Timber.w`. |

## 3. Baseline Terverifikasi Baik
- Ukuran file `DataModule.kt` ringkas (119 LOC, di bawah batas `~180 LOC`).
- Menginjeksikan qualifier `@IoDispatcher` dan `@DefaultDispatcher` dari `:domain` tanpa hardcode `Dispatchers.*`.
- `ioScope` untuk `LocalPresetRepository` (L54-58) sudah memakai `SupervisorJob()` + `CoroutineExceptionHandler` berbasis `Timber.e`.

## 4. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
