# Audit Slice 08: `:domain` Camera (`domain.camera`)

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `domain/src/main/kotlin/com/aex/gekka/domain/camera` (8 file, 686 LOC: `AspectRatioCropMath.kt`, `BackgroundDevelopQueue.kt`, `ExposureBiasPolicy.kt`, `FaceMeteringTracker.kt`, `LensSelectionPolicy.kt`, `OrganicRawPolicy.kt`, `PhotoSceneBoostPolicy.kt`, `WhiteBalanceKelvinMapper.kt`)
- **Acuan Phase 0**:
  - `01-01`: kesiapan `allWarningsAsErrors.set(true)`.
  - `01-03`: disiplin error handling (`TooGenericExceptionCaught`) dan structured concurrency.
  - `01-04`: `domain.camera.*` belum tercakup di `app/compose_compiler_config.conf`.

## 2. Daftar Temuan

| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 08-01 | High | `BackgroundDevelopQueue.kt:64-68` | Concurrency / Error Handling (`01-03`) | `withContext(NonCancellable)` membungkus `serialMutex.withLock { runCatching { developBlock() }.getOrNull() }`. `runCatching` menelan `Throwable` (termasuk `OutOfMemoryError`/JVM `Error` dan `CancellationException` internal), menghilangkan diagnostik error (`DevelopResult` hanya `Boolean`), serta mencegah job antrean batal saat scope dibatalkan. | Gunakan `runSuspendCatching` (`SafeCatch.kt`) atau tangkap `Exception` saja; sertakan penyebab error pada `DevelopResult`; batasi `NonCancellable` hanya untuk cleanup counter `finally` bila pembatalan mid-flight diinginkan. |
| 08-02 | Medium | `BackgroundDevelopQueue.kt:40,42,48,74` | Concurrency / Memory | (1) `workerDispatcher` memiliki default `Dispatchers.Default.limitedParallelism(1)` (asumsi dispatcher hardcoded di `:domain`). (2) `safeMaxJobs = maxPendingJobs.coerceAtLeast(1)` tanpa batas atas berisiko menumpuk closure JPEG mentah hingga OOM jika salah konfigurasi. (3) `_results.tryEmit(...)` (L74) mengabaikan return boolean sehingga event bisa hilang diam-diam saat `maxPendingJobs > 8` atau collector lambat. | Injeksikan dispatcher tanpa default `Dispatchers.Default`, batasi `safeMaxJobs` dengan `coerceIn(1, MAX_PENDING_JOBS_CAP)`, dan samakan `extraBufferCapacity` >= `safeMaxJobs` atau tangani kegagalan emit. |
| 08-03 | Medium | `BackgroundDevelopQueue.kt:36` | Build (`01-01`) | `@OptIn(ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)` mencantumkan `DelicateCoroutinesApi` yang tidak dibutuhkan oleh `limitedParallelism(1)`, berisiko memicu compiler warning di bawah `allWarningsAsErrors`. | Hapus `DelicateCoroutinesApi` yang tidak terpakai dari `@OptIn`. |
| 08-04 | Medium | `FaceMeteringTracker.kt:49-52,74,92,101` | Concurrency / State Machine | State mutable `var` (`firstValidSeenMs`, `lastValidSeenMs`, `lastEmitMs`, `activeRegion`) tidak disinkronkan meski `CaptureCallback` Camera2 berjalan di handler background sementara `reset()` dapat dipanggil dari thread main/lifecycle. Selain itu, `nowMs` diasumsikan monotonik sehingga lompatan waktu mundur membekukan metering. | Lindungi transisi state dengan lock atau tegaskan single-thread confinement, serta tangani `nowMs` mundur (`if (nowMs < prev)` reset state). |
| 08-05 | Medium | `app/compose_compiler_config.conf:1-3`, `AspectRatioCropMath.kt:3-13`, `BackgroundDevelopQueue.kt:23-26`, `FaceMeteringTracker.kt:10-32`, `WhiteBalanceKelvinMapper.kt:6-11` | Build / Compose (`01-04`) | Tipe data immutable di `domain.camera` (`CenterCropScale`, `PixelCropRect`, `DevelopResult`, `SensorRegion`, `FaceMeteringUpdate`, `RggbGains`) dianggap unstable oleh Compose. **Jangan** menambahkan `domain.camera.*` secara blanket karena `BackgroundDevelopQueue` & `FaceMeteringTracker` bersifat stateful (`var`). | Pindahkan model data murni ke `domain.model` atau daftarkan kelas immutable tersebut secara eksplisit di `compose_compiler_config.conf`. |
| 08-06 | Low | `OrganicRawPolicy.kt:20-29`, `LensSelectionPolicy.kt:14-36` | Validation / Bounds | `OrganicRawPolicy.effectiveDigitalZoom` mengembalikan `NaN` bila `currentZoomRatio` bernilai `NaN`. `LensSelectionPolicy.discoverBackLenses` belum memvalidasi `isFinite()` / `> 0f` pada `minZoomRatio`/`maxZoomRatio` (`minZoomRatio <= 0f` keliru menambahkan `ULTRAWIDE`). | Tambahkan guard `!currentZoomRatio.isFinite() || currentZoomRatio <= 0f` di `effectiveDigitalZoom` dan validasi finiteness/`> 0f` di `discoverBackLenses`. |

## 3. Baseline Terverifikasi Baik
- `AspectRatioCropMath.kt:21-99`: menjaga dimensi `<= 0`, aspek non-finite/`<= 0`, dan normalisasi sudut negatif.
- `ExposureBiasPolicy.kt:17-33`: menangani `evRange` terbalik, `stepEv` sangat kecil/non-finite, dan bypass mode `NIGHT`.
- `WhiteBalanceKelvinMapper.kt:20-59`: clamp Kelvin (`2500..8000`), channel `0..255`, floor linearisasi (`0.05`), dan gain akhir (`0.6f..2.8f`) bebas `NaN`.
- `FaceMeteringTracker.kt:101,143-149`: menjaga overflow pengurangan `Long.MIN_VALUE` dan clamp bounding box terhadap `sensorArray`.

## 4. Keputusan Library Testing `:domain` (Wajib — Acuan Hardening)
- **Wajib — Tambah `app.cash.turbine` (`1.2.1`) di `testImplementation` `:domain`** (`domain/build.gradle.kts`, dev-only / 0 dampak ke APK, sudah tersedia di `libs.versions.toml`) untuk pengujian deterministik `StateFlow`/`SharedFlow` pada `BackgroundDevelopQueue` (`08-01`, `08-02`).

## 5. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
