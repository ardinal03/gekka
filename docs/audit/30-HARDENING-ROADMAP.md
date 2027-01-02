# Roadmap Eksekusi Hardening — Gekka (`com.aex.gekka`)

> **Status**: Siap Eksekusi (Audit Fase 0–4 Selesai: **224 temuan** — 2 Critical, 56 High, 104 Medium, 62 Low + 27 bug `:data`/`:engine`).
> **Prinsip Utama**: Eksekusi berurutan per batch agar dependensi antar-modul selalu kompilabel, SRP file `<= ~180 LOC`, dan setiap batch ditutup dengan `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`, sinkronisasi `docs/maps/*` + `PROGRESS.md`, serta commit bersih di `main` (tanpa `git push`).

---

## 1. Grafik Dependensi Antar-Batch & Blocker Lintas Modul

```mermaid
flowchart LR
    B0["Batch 0: Build, Toolchain & Katalog Dependensi (01-03)"]
    B1["Batch 1: :domain Pure JVM (04-12)"]
    B2["Batch 2: :data Storage & Media IO (13-15, DATA-01..07)"]
    B3["Batch 3: :engine Camera2, GLES 3.2 & Video (16-19, CAM-01..10, GLV-01..10)"]
    B4["Batch 4: :app Entry, DI, Lifecycle, Theme & Settings (20-25)"]
    B5["Batch 5: :app Camera/Editor UI, Coil Video & Parity (26-29)"]

    B0 --> B1
    B1 -->|"Immutable collections & SafeCatch"| B2
    B1 -->|"Contract purity & Turbine tests"| B3
    B2 -->|"Migrasi PermissionStateHelper -> :data"| B4
    B3 -->|"GlEffect wrapper media3-effect"| B5
    B2 -->|"VideoTrimmer GlEffect wiring"| B5
    B4 -->|"ProcessLifecycleOwner & DI scopes"| B5
```

### Blocker Kritis Antar-Modul (Wajib Dipatuhi Urutannya)
1. **Penghapusan `datastore-preferences` dari `:app`**: tidak boleh dilakukan di Batch 0. Baru dihapus di **Batch 4** setelah persistensi `PermissionStateHelper` dipindahkan ke `:data` (Batch 2/4) dengan `ReplaceFileCorruptionHandler { emptyPreferences() }` (`03-01`, `26-01`).
2. **WYSIWYG Video Trim Parity (`28-04`)**: `media3-effect:1.11.2` dipasang di `:engine` pada **Batch 3** (membungkus `ShaderSources` + `HalationBloomPass` ke `GlEffect`/`BaseGlShaderProgram`), lalu dikonsumsi `VideoTrimmer` (`:data`) dan `GalleryEditorViewModel` (`:app`) pada **Batch 5**.
3. **Immutable Collections & `SafeCatch` (`04-01`, `05-01`)**: diselesaikan di **Batch 1 (`:domain`)** agar state/usecase `:data`, `:engine`, dan `:app` langsung memakai kontrak yang bersih.

---

## 2. Rencana 6 Batch Eksekusi

### Batch 0 — Build, Toolchain & Katalog Dependensi (`01`–`03`)
- **Target File**: `gradle/libs.versions.toml`, `domain/build.gradle.kts`, `engine/build.gradle.kts`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/compose_compiler_config.conf`, scaffold `:baselineprofile` (`settings.gradle.kts`, `baselineprofile/build.gradle.kts`).
- **Cakupan Utama**:
  - Tambahkan katalog & dependency wajib (`31-LIBRARY-INTEGRATION-SPEC.md`): `coil-video:3.7.0`, `media3-effect:1.11.2`, `media3-common:1.11.2` eksplisit di `:app`, `lifecycle-process:2.11.1`, `kotlinx-collections-immutable:0.5.2` + `turbine:1.2.1` di `:domain`, `robolectric:4.14.1` di `:engine` & `:app`, serta `:baselineprofile` (`01`–`03`).
  - Aktifkan `allWarningsAsErrors.set(true)` di `:app` & `:domain`, blok `lint` ketat di `:app` (`01-01`), serta `-assumenosideeffects` `Timber.v/d/i` di `app/proguard-rules.pro` (`01-02`).
  - *Catatan*: `androidx-datastore-preferences` tetap dipertahankan sementara di `app/build.gradle.kts` hingga Batch 4.

### Batch 1 — `:domain` Pure JVM Hardening (`04`–`12`)
- **Target Modul**: `:domain` (`35` file).
- **Cakupan Utama**:
  - `05-01`: Perketat `SafeCatch.runSuspendCatching` agar hanya menangkap `Exception` (melempar ulang `Error` fatal dan `CancellationException`).
  - `08-01`: Perbaiki `BackgroundDevelopQueue` (`NonCancellable` + `runSuspendCatching` + propagasi penyebab error `DevelopResult`).
  - `10-01`: Terapkan batas `Lut.MAX_FILE_BYTES` & `MAX_LINES` pada semua entry point `CubeLutParser.parse(...)` (anti-DoS).
  - `11-01`: Hapus/rapikan implementasi default optimis/lossy pada `CameraGateway`, `MediaRepository`, `PresetRepository`, `VideoRecorderGateway`.
  - `12-01` & `12-02`: Perbaiki error handling `VideoRecordingUseCases` (`rethrowIfCancellation`, `discardPendingVideo` bila `commitPendingVideo` gagal).
  - Sinkronkan temuan Medium/Low di `04`–`12` dan tambahkan unit test JVM + `turbine:1.2.1`.

### Batch 2 — `:data` Storage, Serialization & Media IO (`13`–`15`, `DATA-01`..`DATA-07`)
- **Target Modul**: `:data` (`23` file + `assets/luts/`).
- **Cakupan Utama**:
  - `14-01` **(Critical)**: `PresetCatalogDiskStore.readSnapshot()` — log eksplisit via `Timber.w` dan karantina file `gekka_presets.json` korup/oversize sebelum fallback agar tidak terjadi silent data loss.
  - `13-01` & `13-02`: Satu `@ApplicationScope` `@Singleton` terpusat; hidrasi katalog `LocalPresetRepository` secara asinkron di `@IoDispatcher` (non-blocking `@Provides`).
  - `14-02`..`14-07` & `DATA-05`..`DATA-06`: Jadikan operasi tulis/import/load `PresetRepository` `suspend` di `@IoDispatcher` + `Mutex`, sinkronkan `loadLut` vs `deleteCustomPreset`, resync `_settings` saat write gagal, rollback state saat `persistAndEmitLocked` gagal, streaming `InputStream` ke `CubeLutParser`, serta batasi memori `BoundedLutCache` dalam byte (`16–24 MB`).
  - `15-01` & `DATA-01`: Dispatch `VideoTrimmer` `transformer.cancel()` ke `Main` looper.
  - `15-02`: Hapus seluruh raw `Uri` dari log `Timber` di `VideoTrimmer`, `GalleryExifMetadataReader`, `MediaStoreExifWriter`, `MediaStoreSaver`.
  - `DATA-02`, `DATA-03`, `DATA-04`, `DATA-07`: Cleanup `IS_PENDING = 1` di blok `finally` (`committed` flag), perbaiki `isVideoUri()` untuk `image/*` bertoken `"/video/"`, perbaiki `decoded.recycle()` & overflow `ms -> us`.
  - Sediakan port/implementasi DataStore untuk `PermissionStateHelper` di `:data` dengan `ReplaceFileCorruptionHandler { emptyPreferences() }` (`03-01`).

### Batch 3 — `:engine` Camera2 HAL, GLES 3.2 & Video Pipeline (`16`–`19`, `CAM-01`..`CAM-10`, `GLV-01`..`GLV-10`)
- **Target Modul**: `:engine` (`45` file).
- **Cakupan Utama**:
  - `16-01`: Hapus 3 aturan wildcard `-keep` berlebihan di `engine/consumer-rules.pro` dan ganti rule eksplisit yang minimal.
  - `17-01`..`17-05` & `CAM-01`..`CAM-10`: Tutup session sebelum `previewSurface.release()`, ikat `onPendingJpegChanged` dengan token/request ID di `cameraHandler`, perbaiki cancellation AE precapture, tangkap `UnsupportedOperationException` & sinkronkan lifecycle `AudioTrack` di `GekkaShutterSound`, rapikan `CameraThreadController.postToCamera`, snapshot `activeCharacteristics`, `AtomicReference` `attachedReader`, rekonsiliasi `onOpened`, `cancelPendingCaptures` di rebuild/close, reset `afResetRunnable`, dan transisi non-blocking `ExtensionSession`.
  - `18-01`..`18-03`, `19-01`..`19-03` & `GLV-01`..`GLV-10`: Perbaiki timeout `latch.await` (`pendingRecordingDetach = true`) pada `ViewfinderSurfaceLifecycleHelper` & `LiveLutVideoRecorder`, tangani `GL_R32F` / `uBlackLevel` / `GBRG` / `pow(0.0, 2.0) -> x*x` di shader RAW, perbaiki `ViewfinderSurfaceBridge` & `pendingBufferSize`, pisahkan `HalationBloomPass` untuk recording, buka `pfd` setelah validasi `LiveLutVideoRecorder`, tutup TOCTOU `startRecording` vs `onHostPause`.
  - Implementasikan `GlEffect` / `BaseGlShaderProgram` berbasis `media3-effect:1.11.2` yang membungkus `ShaderSources` + `HalationBloomPass` (mempertahankan `GL_FRAMEBUFFER_BINDING` sebagai `restoreFboId` dan `timeSec = presentationTimeUs / 1_000_000f`).
  - Tambahkan suite tes JVM Robolectric (`robolectric:4.14.1`) untuk `CAM-01..10`, `GLV-01/05/10`, dan hardware audio/video guard.

### Batch 4 — `:app` Entrypoints, DI, Lifecycle, Resources, Theme & Settings (`20`–`25`)
- **Target Scope**: `AndroidManifest.xml`, root Activities, `di/`, `ui/resources/`, `res/xml/`, `ui/theme/`, `ui/settings/`.
- **Cakupan Utama**:
  - `20-01` & `20-02`: Hardening `ShareEntryActivity` (`exported="true"`): MIME allowlist + magic-byte sniffing, `try/catch` `BadParcelableException`/`SecurityException`/`ActivityNotFoundException`, serta batas ukuran/durasi (`20-03`).
  - `21-01` & `03-02`: Ganti `CoroutineExceptionHandler` kosong di `DispatcherModule` dengan logging terstruktur `Timber.e` (aman untuk release).
  - `21-02` & `16-03`: Integrasikan `ProcessLifecycleOwner` (`lifecycle-process:2.11.1`) untuk teardown/re-init terpusat `@Singleton` `GekkaShutterSound` dan `LiveLutVideoRecorder` saat `ON_STOP`/`ON_START`.
  - `22-01`: Kecualikan `gekka_permissions.preferences_pb` dari `data_extraction_rules.xml` (`<device-transfer>`) agar tidak mengunci user di perangkat baru.
  - `23-01`: Hapus hardcoded `color` pada setiap `TextStyle` di `GekkaTypography` agar `LocalContentColor` & kontras WCAG tombol Amber (`CameraPermissionGate`) terjaga.
  - `24-01`: Tambahkan guard `ActivityNotFoundException` pada `OpenDocument` launcher di `SettingsSheet`.
  - `25-01`: Perbaiki deteksi user LUT di `CustomPresetManagerSection.kt:190` (`startsWith("luts/")` selalu false -> cek eksistensi/prefix `lut_` user LUT).
  - Selesaikan migrasi `PermissionStateHelper` ke `:data` + hapus `androidx-datastore-preferences` dari `app/build.gradle.kts`.

### Batch 5 — `:app` Camera & Editor UI, Coil 3 Video & Final Parity (`26`–`29`)
- **Target Scope**: `ui/camera/`, `ui/camera/components/`, `ui/editor/`, `ui/editor/components/`.
- **Cakupan Utama**:
  - `29-01` **(Critical)**, `27-03`, `28-05`: Pasang `coil-video:3.7.0` (`VideoFrameDecoder.Factory()`) di `GekkaApplication.newImageLoader`; migrasikan `BottomThumbBar`, `GalleryPreviewCarousel`, `GalleryPreviewChrome`, dan `VideoTrimSheet` dari map `Bitmap` manual ke `AsyncImage` berbasis `Uri`.
  - `26-02`, `26-03`, `26-04`: Tangani exception `releaseOnCleared()`, kunci race `startActiveRecordingAsync` vs stop, dan lindungi `photoPickerLauncher` / permission launcher dengan `try/catch (ActivityNotFoundException)`.
  - `27-01` & `27-02`: Gunakan `rememberUpdatedState` di dalam `Modifier.pointerInput(Unit)` pada `CameraViewfinderViewport`, `CameraBottomDeck`, dan `CameraScreen`.
  - `28-01`..`28-04`: Pecah God class `GalleryEditorViewModel` (1.217 LOC) menjadi helper/delegate `<= ~180 LOC`, cegah `exportToGallery()` menahan seluruh `GalleryEditorUiState` + Bitmap di `@ApplicationScope`, lacak/batalkan job loader aktif, dan sambungkan `VideoTrimmer` ke `GlEffect` `media3-effect` dengan progress & cancellation.
  - `29-02`, `29-03`, `29-04`: Tambahkan guard `!bitmap.isRecycled` di `EditorPhotoCanvas`, release `ExoPlayer` saat `ON_STOP` & `AndroidView.onRelease` (`GalleryVideoPreviewPage`, `VideoTrimSheet`), serta pindahkan baca `splitXPx` dari komposisi ke draw/modifier phase.
  - Tambahkan tes Robolectric & Compose UI (`ShareEntryActivity`, `EditorActivity`, `EditorPhotoCanvas`, `CustomPresetManagerSection`) dan jalankan baseline profile check.

---

## 3. Exit Criteria Wajib Setiap Batch

1. **Kompilasi & Tes**: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full` lulus dengan **0 test failure, 0 Kotlin/SARIF warning, 0 Detekt/ktlint violation, 0 doc error**.
2. **Arsitektur & Ukuran File**: Tidak melanggar batas 4 modul Clean Architecture (`:domain` pure JVM); file baru/hasil refactor `<= ~180 LOC`.
3. **Dokumentasi & Tracker**:
   - Centang item selesai di `docs/audit/33-HARDENING-TRACKER.md`.
   - Perbarui `docs/maps/<module>.md` dan doc `vertical/`/`horizontal/` terdampak (Single-Owner Boundary).
   - Catat ringkasan via `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --append-progress "<ringkasan>"`.
4. **Git Hygiene**: Stage file eksplisit (hindari `git add -A` / `git add .` karena ada `engine/gekka_shutter_click_v36.wav` untracked) dan commit bersih di `main` (**jangan** `git push`).
