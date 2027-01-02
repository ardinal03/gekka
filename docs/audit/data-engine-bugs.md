# Catatan Audit Bug & Issue — Modul `:data` & `:engine`

- **Tanggal Audit**: `2027-01-02`
- **Cakupan**:
  - `:data` — 23 file Kotlin (`data/src/main/java/com/aex/gekka/data/`)
  - `:engine` — 45 file Kotlin (`engine/src/main/java/com/aex/gekka/engine/{di,camera,shader,video}/`)
- **Status**: Catatan temuan terverifikasi (belum diperbaiki).

## Ringkasan Severity

| Sub-Area | High | Medium | Low | Total |
| :--- | :---: | :---: | :---: | :---: |
| `:data` | 1 | 3 | 3 | 7 |
| `:engine` — Camera2 | 4 | 6 | 0 | 10 |
| `:engine` — Shader/GLES & Video | 1 | 5 | 4 | 10 |
| **Total** | **6** | **14** | **7** | **27** |

---

## 1. Modul `:data` (`DATA-01`..`DATA-07`)

### High
- [x] **DATA-01** — `Transformer.cancel()` dipanggil dari thread canceller yang salah
  - **Lokasi**: `data/src/main/java/com/aex/gekka/data/media/VideoTrimmer.kt:68-96`
  - **Masalah**: `Transformer` dibuat dan dijalankan di `Dispatchers.Main.immediate`, tetapi `cont.invokeOnCancellation { transformer.cancel() }` berjalan sinkron di thread pemanggil cancel (mis. `IO`/`Default`). Media3 `Transformer.cancel()` memanggil `verifyApplicationThread()` dan melempar `IllegalStateException("Transformer is accessed on the wrong thread.")`.
  - **Arah Perbaikan**: Dispatch `transformer.cancel()` ke `Main` looper (mis. `Handler(Looper.getMainLooper()).post { transformer.cancel() }`) jika belum berada di main thread.

### Medium
- [x] **DATA-02** — Row MediaStore `IS_PENDING = 1` bocor saat `OutOfMemoryError` atau `RuntimeException` lain (Image)
  - **Lokasi**: `data/src/main/java/com/aex/gekka/data/media/MediaStoreSaver.kt:173-205`
  - **Masalah**: `savePendingImage()` hanya menangkap `IOException`, `SecurityException`, `IllegalArgumentException`, dan `IllegalStateException` untuk memanggil `discardPendingUri(uri)`. Jika `writeBlock` (mis. `bitmapToSave.compress`) melempar `OutOfMemoryError` atau `RuntimeException` lain, baris `IS_PENDING = 1` tertinggal di MediaStore (termasuk saat `AndroidMediaRepository.saveCapturedJpegWithAspect` menangkap OOM di level atas).
  - **Arah Perbaikan**: Gunakan flag `committed` dan bersihkan `uri` yang belum ter-commit di blok `finally`.
- [x] **DATA-03** — Row MediaStore `IS_PENDING = 1` bocor saat `OutOfMemoryError` atau `RuntimeException` lain (Video Trim)
  - **Lokasi**: `data/src/main/java/com/aex/gekka/data/media/VideoTrimmer.kt:48-135`
  - **Masalah**: Sama seperti `DATA-02`: `trimToGallery()` hanya memanggil `discardPendingUri(pendingUri)` di blok `catch` terbatas, sehingga `OutOfMemoryError` atau `RuntimeException` lain meninggalkan baris video `IS_PENDING = 1` yatim.
  - **Arah Perbaikan**: Lakukan `discardPendingUri(pendingUri)` di `finally` jika belum berhasil commit.
- [x] **DATA-04** — URI gambar yang mengandung `"/video/"` salah diklasifikasi sebagai video
  - **Lokasi**: `data/src/main/java/com/aex/gekka/data/media/GalleryExifMetadataReader.kt:144-148`
  - **Masalah**: `isVideoUri(uri)` mengevaluasi `mime.startsWith("video/", ignoreCase = true) || uri.toString().contains("/video/", ignoreCase = true)` secara unconditionally, bahkan ketika `contentResolver.getType(uri)` secara eksplisit mengembalikan `image/*`. Path seperti `.../video/thumb.jpg` akan dialihkan ke `MediaMetadataRetriever` alih-alih `BitmapFactory`.
  - **Arah Perbaikan**: Jika `mime` tidak kosong dan berawalan `image/`, kembalikan `false`; gunakan fallback cek path `"/video/"` hanya saat `mime` kosong/tidak diketahui.
- [x] **DATA-05** — Race `loadLut()` vs `deleteCustomPreset()` membangkitkan kembali LUT terhapus di cache
  - **Lokasi**: `data/src/main/java/com/aex/gekka/data/local/LocalPresetRepository.kt:170-220`
  - **Masalah**: `deleteCustomPreset()` menghapus file dan memanggil `lutCache.remove(lutPath)` di dalam `catalogLock`, sedangkan `loadLut()` tidak memakai lock. `loadLut()` yang membaca disk sesaat sebelum penghapusan bisa mengeksekusi `lutCache.put()` setelahnya dan menghidupkan kembali entry LUT yang sudah dihapus.
  - **Arah Perbaikan**: Sinkronkan `loadLut()` (atau cek kepemilikan + cache population) terhadap `catalogLock` / per-path lock.

### Low
- [x] **DATA-06** — Gagal tulis DataStore membuat `_settings` permanen out-of-sync
  - **Lokasi**: `data/src/main/java/com/aex/gekka/data/local/LocalPresetRepository.kt:90-101, 222-228`
  - **Masalah**: `updateSettings` memperbarui `_settings.value` secara optimistik sebelum antrean DataStore selesai. Jika write gagal (`persisted == null`), `settingsFlow` tidak re-emit sehingga `_settings` tetap menyimpan nilai yang gagal ditulis.
  - **Arah Perbaikan**: Re-sync `_settings.value` dari nilai terpersisted terakhir saat write gagal dan `pendingSettingsWrites` kembali ke 0.
- [x] **DATA-07** — `decoded` Bitmap bocor pada `IllegalStateException` di `exportGradedPhoto` / `Long` overflow pada konversi `ms -> us`
  - **Lokasi**:
    - `data/src/main/java/com/aex/gekka/data/media/AndroidMediaRepository.kt:144-160` (`decoded` tidak di-recycle jika `PhotoCropRenderer.applyIfNeeded` melempar `IllegalStateException` atau exception lain sebelum rethrow)
    - `data/src/main/java/com/aex/gekka/data/media/VideoFrameExtractor.kt:25-27` (`positionMs.coerceAtLeast(0L) * 1_000L` tanpa upper-bound clamp)
    - `data/src/main/java/com/aex/gekka/data/media/VideoTrimmer.kt:154-160, 205` (`(safeDur * frac).toLong() * 1_000L` — promosi `MAX_SAFE_TRIM_MS` ke `Float` bisa membulatkan ke atas melewati `Long.MAX_VALUE / 1_000L`)
  - **Arah Perbaikan**: Pastikan `decoded.recycle()` aman di jalur error, dan clamp `positionMs` / hasil `(safeDur * frac.toDouble()).toLong()` sebelum dikalikan `1_000L`.

---

## 2. Modul `:engine` — Camera2 (`CAM-01`..`CAM-10`)

### High
- [x] **CAM-01** — `previewSurface.release()` dipanggil saat capture session masih streaming
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/CameraSessionController.kt:121-131, 185-190`
  - **Masalah**: Saat `attachPreviewSurfaceLocked` menerima `SurfaceTexture` baru (`!sameTexture`) sementara `CameraCaptureSession`/`CameraExtensionSession` aktif, `previewSurface?.release()` dijalankan *sebelum* `openOrReconfigureLocked()` menutup session (`closeSessionsOnlyLocked()`). Meng-abandon `BufferQueue` saat repeating request aktif memicu error HAL/Camera2.
  - **Arah Perbaikan**: Tutup session terlebih dahulu sebelum me-release `previewSurface` lama.
- [x] **CAM-02** — JPEG basi dari capture yang timeout dapat menyelesaikan capture berikutnya
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/StillJpegCaptureRunner.kt:36-47, 102-110` & `engine/src/main/java/com/aex/gekka/engine/camera/CameraSessionController.kt:338-352`
  - **Masalah**: `onPendingJpegChanged(deferred)` di-set di caller thread sebelum `postIfAlive` menguras stale frame di `imageReader`. Jika capture #1 timeout lalu capture #2 langsung dimulai, JPEG telat dari #1 yang tiba lebih dulu di `cameraHandler` akan menyelesaikan `deferred` milik #2.
  - **Arah Perbaikan**: Set `onPendingJpegChanged(deferred)` di dalam `postIfAlive` pada `cameraHandler` setelah stale frame di-drain, dan ikat callback dengan token/request ID capture aktif.
- [x] **CAM-03** — Cancellation saat AE precapture membocorkan `pendingAePrecapture`, membiarkan AE lock tersuspend, dan melewati `CANCEL`
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/StillJpegCaptureRunner.kt:33-35, 108-120, 125-233`
  - **Masalah**:
    1. Jika dibatalkan sebelum lambda `postIfAlive` dieksekusi di `cameraHandler`, `finally` berjalan lebih dulu saat `pendingAePrecapture` masih `null`, lalu lambda yang menyusul tetap men-set `pendingAePrecapture` dan `isAeLockSuspendedForEvDrag = true` serta memicu `AE_PRECAPTURE_TRIGGER_START`.
    2. Jika dibatalkan saat `precapture.await()`, `ranPrecapture` belum ter-assign `true` sehingga `finally` di `capture()` melewati `cancelAePrecaptureLocked()`.
  - **Arah Perbaikan**: Cek `cancelled` flag sebelum memicu precapture di `cameraHandler` dan tandai `ranPrecapture` sebelum/di dalam `finally` precapture.
- [x] **CAM-04** — Uncaught `UnsupportedOperationException` pada `AudioTrack.Builder.build()` & race `release()` vs `WRITE_BLOCKING`
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/GekkaShutterSound.kt:99-120, 197-240`
  - **Masalah**:
    1. `AudioTrack.Builder.build()` dapat melempar `UnsupportedOperationException` pada perangkat tertentu / slot AudioFlinger penuh, tetapi `try/catch` hanya menangkap `IllegalStateException` dan `IllegalArgumentException`.
    2. `created` ditambahkan ke `activeStreamTracks` di dalam `soundLock` sebelum `created.play()` dan `created.write(..., WRITE_BLOCKING)` berjalan di luar lock, sehingga `release()` paralel dapat memanggil `stop()`/`release()` saat `write()` masih aktif.
  - **Arah Perbaikan**: Tangkap `UnsupportedOperationException` dan lindungi lifecycle `play()`/`write()`/`release()` atau hentikan track secara aman.

### Medium
- [x] **CAM-05** — Data race & stale `host.activeCharacteristics` saat develop RAW burst asinkron
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/OrganicRawBurstRunner.kt:49, 79-86, 231-245` & `CameraSessionController.kt:79-80`
  - **Masalah**: `activeCharacteristics` non-`@Volatile` dan dibaca di `defaultDispatcher` pada `developOrganicFrames()` setelah burst selesai; pergantian lensa atau penutupan kamera tepat setelah jepret mengubahnya menjadi `null` atau karakteristik kamera baru.
  - **Arah Perbaikan**: Snapshot `activeCharacteristics` ke dalam `BurstCaptureContext` di `cameraHandler`.
- [x] **CAM-06** — Akses lintas thread tanpa sinkronisasi pada `attachedReader` di `OrganicRawBurstRunner.capture()`
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/OrganicRawBurstRunner.kt:54, 78, 215-228`
  - **Masalah**: `attachedReader` di-assign di `cameraHandler` dan dibaca di caller coroutine thread pada `finally` tanpa `@Volatile` atau `AtomicReference`.
  - **Arah Perbaikan**: Gunakan `AtomicReference<ImageReader?>`.
- [x] **CAM-07** — `setOrganicRawEnabled()` & `setVideoMode()` diabaikan untuk konfigurasi stream saat kamera berstatus `Opening`
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/CameraEngine.kt:263-293` & `CameraSessionController.kt:202-225`
  - **Masalah**: Keduanya return early saat `cameraDevice == null`, lalu `onOpened` hanya mengecek apakah `ExtensionMode` berubah — tidak mengecek apakah `rawImageReader` perlu dibuat/dihapus.
  - **Arah Perbaikan**: Rekonsiliasi kebutuhan stream RAW/video di `onOpened` (bandingkan state `rawImageReader != null` vs kebutuhan saat ini).
- [x] **CAM-08** — Rebuild session/stream tidak membatalkan capture yang sedang berjalan
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/CameraSessionController.kt:264-293, 601-623, 646-668`
  - **Masalah**: `closeSessionAndDeviceLocked()` memanggil `captureCoordinator.cancelPendingCaptures()`, sedangkan `closeSessionsOnlyLocked()` dan `beginExtensionCloseForTransitionLocked()` tidak, sehingga capture in-flight bisa menggantung hingga timeout atau tersubmit ke session baru.
  - **Arah Perbaikan**: Panggil `captureCoordinator.cancelPendingCaptures()` saat session ditutup/direbuild.
- [x] **CAM-09** — `clearOnProOverridesChanged()` membatalkan `afResetRunnable` tanpa mereset `isTapAfActive`/`pendingAfRegion`
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/CameraAfMeteringController.kt:98-115`
  - **Masalah**: Saat Tap-AF aktif lalu user mengaktifkan ISO atau shutter manual (dengan `manualFocusDiopters == null`), timer reset 4 detik dibatalkan tetapi `isTapAfActive` tetap `true` selamanya (AF terkunci di mode `AUTO`).
  - **Arah Perbaikan**: Jika `afResetRunnable` dibatalkan dan `isTapAfActive` tidak di-clear, jadwalkan ulang reset atau clear `isTapAfActive`/`pendingAfRegion` sekalian.
- [x] **CAM-10** — `attachPreviewSurfaceLocked()` menutup `ExtensionSession` secara sinkron tanpa menunggu `onClosed`
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/camera/CameraSessionController.kt:121-131, 185-190, 646-665`
  - **Masalah**: Memanggil `closeSessionsOnlyLocked()` lalu langsung `createExtensionSession()` sebelum `CameraExtensionSession.StateCallback.onClosed()` selesai rawan memicu `onConfigureFailed` pada Extension HAL.
  - **Arah Perbaikan**: Gunakan transisi non-blocking `beginExtensionCloseForTransitionLocked` seperti pada alur perpindahan lensa.

---

## 3. Modul `:engine` — Shader/GLES & Video (`GLV-01`..`GLV-10`)

### High
- [x] **GLV-01** — Teardown `MediaRecorder` / `Surface` balapan dengan GL thread saat timeout handshake
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/shader/ViewfinderSurfaceLifecycleHelper.kt:148-219` & `engine/src/main/java/com/aex/gekka/engine/video/LiveLutVideoRecorder.kt:239-250, 328-342, 362-375`
  - **Masalah**: `detachRecordingSurfaceBlocking()` (400 ms) dan `setRecordingPausedBlocking()` (150 ms) mengabaikan status timeout `latch.await(...)` dan tidak men-set `pendingRecordingDetach = true` saat timeout. Jika GL thread sedang sibuk >400 ms, `LiveLutVideoRecorder` langsung memanggil `recorder.stop()/release()` dan `inputSurface.release()` sementara GL thread masih memakai `EGLSurface` dari `ANativeWindow` yang sudah dihancurkan (`EGL_BAD_SURFACE` / native crash).
  - **Arah Perbaikan**: Tangkap hasil boolean `latch.await`; saat timeout, set `pendingRecordingDetach = true` / sinkronkan dengan flag pembatalan sebelum melepas `Surface` & `MediaRecorder`.

### Medium
- [x] **GLV-02** — Salah indeks `uBlackLevel` (dan `lsc` green untuk `GBRG`) pada sensor non-RGGB
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/shader/OrganicRawShaders.kt:79-103` (ref: `RawSensorMetadataExtractor.kt:97-103`)
  - **Masalah**: `blackLevel[0..3]` diisi berdasar koordinat spasial 2×2 Camera2 (`(col%2) + 2*(row%2)`), tetapi `fetchRaw()` mengindeks `uBlackLevel` memakai `cfaColorAt()` (`0=R, 1=Ge, 2=Go, 3=B`). Pada `GRBG`/`GBRG`/`BGGR`, komponen black level tertukar antar channel; dan pada `GBRG`, `lsc.g`/`lsc.b` juga tertukar.
  - **Arah Perbaikan**: Indeks `uBlackLevel` dengan `(clamped.x & 1) + 2 * (clamped.y & 1)`, dan perbaiki urutan `Ge`/`Go` pada `GBRG` di `cfaColorAt()`.
- [x] **GLV-03** — Undefined `pow(0.0, 2.0)` di `RAW_MERGE_FRAGMENT_SHADER` berpotensi menghasilkan `NaN`
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/shader/OrganicRawShaders.kt:54-56`
  - **Masalah**: Pada area piksel identik (`meanDiff == 0.0`, mis. highlight clipped atau hitam pekat), `pow(0.0, 2.0)` adalah undefined behavior di GLSL ES 3.00 dan pada driver yang menurunkannya ke `exp2(y*log2(x))` menyebarkan `NaN` ke output RAW JPEG.
  - **Arah Perbaikan**: Ganti `pow(x, 2.0)` dengan perkalian langsung `x * x`.
- [x] **GLV-04** — Race `updateGradeAndLut()` menimpa grade slider terbaru dengan grade lama
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/shader/ViewfinderSurfaceLifecycleHelper.kt:88-124`
  - **Masalah**: Saat `lutChanged == true`, `renderer.activeGrade = grade` ditunda ke `queueEvent` (GL thread); saat `lutChanged == false`, ditulis langsung di UI thread. Mengubah preset lalu menggeser slider sebelum queue GL terkuras membuat GL runnable menimpa grade slider dengan grade lama.
  - **Arah Perbaikan**: Tulis `renderer.activeGrade` secara konsisten (atau gunakan `pendingGrade` / tulis segera di UI thread dengan `@Volatile` sebelum `queueEvent` upload LUT).
- [x] **GLV-05** — `stageCameraBufferSize()` tidak membersihkan `pendingBufferSize` basi saat kamera revert sebelum frame tiba
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/shader/ViewfinderGlRenderer.kt:171-182`
  - **Masalah**: Transisi cepat `A -> B -> A` sebelum frame `B` dikonsumsi `onDrawFrame()` membuat panggilan `A` kedua membandingkan terhadap state aktif (masih `A`), sehingga `pendingBufferSize` tetap menyimpan `B` (mis. `isFrontFacing = true`) dan salah diterapkan ke frame kamera belakang berikutnya.
  - **Arah Perbaikan**: Selalu bersihkan `pendingBufferSize.set(null)` pada cabang `else` ketika nilai baru sama dengan state aktif.
- [x] **GLV-06** — Thrashing FBO/texture 2× per frame pada `HalationBloomPass` saat live-LUT recording
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/shader/PresetGlRenderer.kt:16, 69-81`, `HalationBloomPass.kt:79-85, 127-146`, `ViewfinderGlRenderer.kt:264-303`
  - **Masalah**: Satu `HalationBloomPass` dipakai bersama oleh pass viewfinder (mis. 4:3) dan pass recording (9:16) di dalam satu `onDrawFrame()`. Jika `halation > 0` dan ukuran berbeda, `ensureBuffers()` menghapus dan mengalokasi ulang 2 FBO + 2 tekstur RGBA8 dua kali setiap frame.
  - **Arah Perbaikan**: Gunakan instance `HalationBloomPass` terpisah untuk pass recording (atau cache per ukuran/target).

### Low
- [x] **GLV-07** — Update multi-field non-atomik lintas UI & GL thread (`ViewfinderFlipAnimator`, `frame*Px`, `SnapshotDelegate`)
  - **Lokasi**: `ViewfinderFlipAnimator.kt:40-45, 122-128`, `GekkaViewfinderSurface.kt:111-118`, `ViewfinderGlRenderer.kt:225-234`, `ViewfinderSnapshotDelegate.kt:31-43`
  - **Masalah**: Field terpisah yang ditulis/dibaca lintas UI & GL thread tanpa snapshot immutable/lock berisiko torn framing rect 1 frame atau `reset()` menimpa `trigger()` baru.
- [x] **GLV-08** — `OffscreenBitmapProcessor` & `OrganicRawGpuProcessor` mereset EGL context menjadi `NO_CONTEXT` alih-alih merestorasi context sebelumnya
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/shader/OffscreenBitmapProcessor.kt:198`, `OrganicRawGpuProcessor.kt:231`
  - **Masalah**: Aman di dedicated dispatcher saat ini, tetapi akan meng-unbind context jika pernah dipanggil dari thread ber-EGLContext.
- [x] **GLV-09** — `EglRecordingSurface.initOnGlThread` mencatat `EGL_SUCCESS` karena `finally` merestorasi context sebelum `eglGetError()` dipanggil
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/video/EglRecordingSurface.kt:40-51`
  - **Masalah**: `eglMakeCurrent` pemulihan di `finally` me-reset error EGL sebelum baris log `EGL14.eglGetError()` dieksekusi.
- [x] **GLV-10** — `VideoEncoderSelector` mengecek kapabilitas semua hardware AVC encoder, bukan hanya encoder default `MediaRecorder`
  - **Lokasi**: `engine/src/main/java/com/aex/gekka/engine/video/VideoEncoderSelector.kt:38-42, 62-75`
  - **Masalah**: Jika perangkat memiliki >1 hardware `video/avc` encoder dengan batas berbeda, profil yang dipilih bisa hanya didukung encoder sekunder bukan encoder default `MediaRecorder`.
