# Tracker Eksekusi Hardening & Rollup Temuan — Gekka

> **Total Temuan Audit (`01`–`29`)**: **224 temuan** (**2 Critical**, **56 High**, **104 Medium**, **62 Low**) + **27 bug terverifikasi** (`DATA-01..07`, `CAM-01..10`, `GLV-01..10`) di [`data-engine-bugs.md`](./data-engine-bugs.md).
> **Aturan Update**: Centang `[x]` per item setelah perbaikan terverifikasi lulus `verify.sh --full`.

---

## 1. Ringkasan Severity per Fase & Slice

| Fase | Slice | Dokumen Audit | Critical | High | Medium | Low | Total | Status Batch |
| :---: | :---: | :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| **0** | `01` | [01-deps-gradle-toolchain.md](./01-deps-gradle-toolchain.md) | 0 | 2 | 2 | 2 | 6 | Batch 0 — Done (01-03/01-04 deferred) |
| **0** | `02` | [02-deps-media-imaging.md](./02-deps-media-imaging.md) | 0 | 2 | 2 | 1 | 5 | Batch 0/2/5 — Pending |
| **0** | `03` | [03-deps-runtime-storage-di.md](./03-deps-runtime-storage-di.md) | 0 | 2 | 3 | 1 | 6 | Batch 0/4 — Pending |
| **1** | `04`–`12` | `:domain` (`04-domain-model.md` .. `12-domain-usecase.md`) | 0 | 6 | 20 | 13 | 39 | Batch 1 — Pending |
| **2** | `13` | [13-data-di.md](./13-data-di.md) | 0 | 2 | 1 | 1 | 4 | Batch 2 — Pending |
| **2** | `14` | [14-data-local.md](./14-data-local.md) | 1 | 6 | 5 | 2 | 14 | Batch 2 — Pending |
| **2** | `15` | [15-data-media.md](./15-data-media.md) | 0 | 2 | 8 | 3 | 13 | Batch 2 — Pending |
| **3** | `16` | [16-engine-di.md](./16-engine-di.md) | 0 | 1 | 2 | 1 | 4 | Batch 3 — Pending |
| **3** | `17` | [17-engine-camera.md](./17-engine-camera.md) | 0 | 5 | 10 | 3 | 18 | Batch 3 — Pending |
| **3** | `18` | [18-engine-shader.md](./18-engine-shader.md) | 0 | 3 | 8 | 5 | 16 | Batch 3 — Pending |
| **3** | `19` | [19-engine-video.md](./19-engine-video.md) | 0 | 3 | 6 | 5 | 14 | Batch 3 — Pending |
| **4** | `20` | [20-app-entry.md](./20-app-entry.md) | 0 | 2 | 4 | 1 | 7 | Batch 4 — Pending |
| **4** | `21` | [21-app-di.md](./21-app-di.md) | 0 | 2 | 3 | 1 | 6 | Batch 4 — Pending |
| **4** | `22` | [22-app-ui-resources.md](./22-app-ui-resources.md) | 0 | 1 | 1 | 4 | 6 | Batch 4 — Pending |
| **4** | `23` | [23-app-ui-theme.md](./23-app-ui-theme.md) | 0 | 1 | 3 | 3 | 7 | Batch 4 — Pending |
| **4** | `24` | [24-app-ui-settings.md](./24-app-ui-settings.md) | 0 | 1 | 2 | 3 | 6 | Batch 4 — Pending |
| **4** | `25` | [25-app-ui-settings-components.md](./25-app-ui-settings-components.md) | 0 | 1 | 3 | 2 | 6 | Batch 4 — Pending |
| **4** | `26` | [26-app-ui-camera.md](./26-app-ui-camera.md) | 0 | 4 | 4 | 3 | 11 | Batch 5 — Pending |
| **4** | `27` | [27-app-ui-camera-components.md](./27-app-ui-camera-components.md) | 0 | 3 | 7 | 3 | 13 | Batch 5 — Pending |
| **4** | `28` | [28-app-ui-editor.md](./28-app-ui-editor.md) | 0 | 4 | 5 | 3 | 12 | Batch 5 — Pending |
| **4** | `29` | [29-app-ui-editor-components.md](./29-app-ui-editor-components.md) | 1 | 3 | 5 | 2 | 11 | Batch 5 — Pending |
| **Total** | **`01`–`29`** | **Seluruh Audit** | **2** | **56** | **104** | **62** | **224** | **1 / 6 Batch** |

---

## 2. Checklist Critical (2) & High (56) per Batch Eksekusi

### Batch 0 — Build, Toolchain & Katalog Dependensi (`01`–`03`)
- [x] **01-01** (`High`) — `app/build.gradle.kts`, `domain/build.gradle.kts`: aktifkan `allWarningsAsErrors.set(true)` & blok `lint` `:app`.
- [x] **01-02** (`High`) — `app/proguard-rules.pro`: tambahkan `-assumenosideeffects` untuk menghapus `Timber.v/d/i` di release.
- [ ] **02-01** (`High`) — `GalleryVideoPlayerController.kt`, `VideoTrimmer.kt`: perbaiki audio focus Media3 (`handleAudioFocus = true`) & kebersihan log `Uri`.
- [ ] **02-02** (`High`) — `VideoTrimmer.kt`: dispatch `transformer.cancel()` ke `Main` looper (`DATA-01`).
- [ ] **03-01** (`High`) — `PermissionStateHelper.kt`: tambah `ReplaceFileCorruptionHandler` dan migrasikan store ke `:data`.
- [ ] **03-02** (`High`) — `DispatcherModule.kt`, `DataModule.kt`: ganti `CoroutineExceptionHandler` kosong dengan logging `Timber.e`.

### Batch 1 — `:domain` Pure JVM (`04`–`12`)
- [ ] **05-01** (`High`) — `SafeCatch.kt:15-20`: tangkap `Exception` saja (jangan telan `Error` fatal).
- [ ] **08-01** (`High`) — `BackgroundDevelopQueue.kt:64-68`: gunakan `runSuspendCatching` & propagasi error `DevelopResult`.
- [ ] **10-01** (`High`) — `CubeLutParser.kt:51-68`: batas `Lut.MAX_FILE_BYTES` & `MAX_LINES` di semua `parse(...)`.
- [ ] **11-01** (`High`) — `CameraGateway.kt`, `MediaRepository.kt`, `PresetRepository.kt`, `VideoRecorderGateway.kt`: hapus default method optimis/lossy.
- [ ] **12-01** (`High`) — `VideoRecordingUseCases.kt:33-61`: perbaiki error handling `Start/Pause/ResumeVideoRecordingUseCase`.
- [ ] **12-02** (`High`) — `VideoRecordingUseCases.kt:67-76`: panggil `discardPendingVideo(uri)` bila `commitPendingVideo(uri)` gagal.

### Batch 2 — `:data` Storage & Media IO (`13`–`15`)
- [ ] **14-01** (**`Critical`**) — `PresetCatalogDiskStore.kt:49-61`, `LocalPresetRepository.kt:247-253`: log & karantina `gekka_presets.json` korup/oversize.
- [ ] **13-01** (`High`) — `DataModule.kt:47-58`: satu `@ApplicationScope` `@Singleton` terpusat.
- [ ] **13-02** (`High`) — `DataModule.kt:43-62`: hidrasi `LocalPresetRepository` asinkron di `@IoDispatcher`.
- [ ] **14-02** (`High`) — `LocalPresetRepository.kt`: migrasikan operasi tulis/import/load `PresetRepository` menjadi `suspend` + `Mutex`.
- [ ] **14-03** (`High`) — `LocalPresetRepository.kt`: sinkronkan `loadLut()` vs `deleteCustomPreset()` (`DATA-05`).
- [ ] **14-04** (`High`) — `LocalPresetRepository.kt:89-99`: resync `_settings.value` saat write DataStore gagal (`DATA-06`).
- [ ] **14-05** (`High`) — `LocalPresetRepository.kt`: rollback state in-memory atau propagasikan error di `persistAndEmitLocked()`.
- [ ] **14-06** (`High`) — `PresetCatalogDiskStore.kt`: streaming `InputStream` berbatas byte ke `CubeLutParser`.
- [ ] **14-07** (`High`) — `BoundedLutCache.kt:10-41`: validasi `maxEntries > 0` & batas anggaran byte (`16–24 MB`).
- [ ] **15-01** (`High`) — `VideoTrimmer.kt`: dispatch `transformer.cancel()` ke `Main` looper (`DATA-01`).
- [ ] **15-02** (`High`) — `VideoTrimmer.kt`, `GalleryExifMetadataReader.kt`, `MediaStoreExifWriter.kt`, `MediaStoreSaver.kt`: hapus raw `Uri` dari log `Timber`.

### Batch 3 — `:engine` Camera2, GLES 3.2 & Video (`16`–`19`)
- [ ] **16-01** (`High`) — `engine/consumer-rules.pro:1-9`: hapus 3 wildcard `-keep` berlebihan.
- [ ] **17-01** (`High`) — `CameraSessionController.kt`: tutup session sebelum `previewSurface.release()` (`CAM-01`).
- [ ] **17-02** (`High`) — `StillJpegCaptureRunner.kt`, `CameraSessionController.kt`: set `onPendingJpegChanged` di `cameraHandler` + token ID (`CAM-02`).
- [ ] **17-03** (`High`) — `StillJpegCaptureRunner.kt`: perbaiki cancellation race AE precapture (`CAM-03`).
- [ ] **17-04** (`High`) — `GekkaShutterSound.kt`: tangkap `UnsupportedOperationException` & amankan `release()` vs `WRITE_BLOCKING` (`CAM-04`).
- [ ] **17-05** (`High`) — `CameraThreadController.kt:54-135`: amankan `postToCamera()` dari callback Main/UI.
- [ ] **18-01** (`High`) — `ViewfinderSurfaceLifecycleHelper.kt`: cek hasil boolean `latch.await` & set `pendingRecordingDetach = true` saat timeout (`GLV-01`).
- [ ] **18-02** (`High`) — `OrganicRawGpuProcessor.kt`: validasi dukungan/fallback FBO `GL_R32F`.
- [ ] **18-03** (`High`) — `ViewfinderSurfaceBridge.kt:31-70`: amankan pembacaan `activeViewfinderRef` lintas GL/UI thread.
- [ ] **19-01** (`High`) — `LiveLutVideoRecorder.kt`: sinkronkan detach/pause blocking terhadap timeout (`GLV-01`).
- [ ] **19-02** (`High`) — `LiveLutVideoRecorder.kt:132-160`: buka `pfd` setelah validasi & konfigurasi siap.
- [ ] **19-03** (`High`) — `LiveLutVideoRecorder.kt`, `ViewfinderSurfaceLifecycleHelper.kt`: tutup TOCTOU `startRecording` vs `onHostPause`/`unbindGlSurfaceHooks`.

### Batch 4 — `:app` Entrypoints, DI, Lifecycle, Resources, Theme & Settings (`20`–`25`)
- [ ] **20-01** (`High`) — `ShareEntryActivity.kt`: MIME allowlist + magic-byte sniffing untuk `exported="true"`.
- [ ] **20-02** (`High`) — `ShareEntryActivity.kt`: `try/catch` `BadParcelableException`/`SecurityException`/`ActivityNotFoundException` pada `getParcelableUri`.
- [ ] **21-01** (`High`) — `DispatcherModule.kt:40-45`: catat uncaught exception di `@ApplicationScope` via `Timber.e`.
- [ ] **21-02** (`High`) — `AppPorts.kt`, `AppPortImplementations.kt`: `ProcessLifecycleOwner` (`ON_STOP`/`ON_START`) untuk teardown `GekkaShutterSound` & `LiveLutVideoRecorder`.
- [ ] **22-01** (`High`) — `data_extraction_rules.xml:10`: kecualikan `gekka_permissions.preferences_pb` dari `<device-transfer>`.
- [ ] **23-01** (`High`) — `GekkaTheme.kt:79-187`: hapus hardcoded `color` di `GekkaTypography` untuk menjaga kontras tombol Amber.
- [ ] **24-01** (`High`) — `SettingsSheet.kt:160`: tambah guard `ActivityNotFoundException` pada `OpenDocument`.
- [ ] **25-01** (`High`) — `CustomPresetManagerSection.kt:190`: perbaiki cek `hasUserLut` (bukan `startsWith("luts/")`).

### Batch 5 — `:app` Camera & Editor UI, Coil 3 Video & Parity (`26`–`29`)
- [ ] **29-01** (**`Critical`**) — `GekkaApplication`, `BottomThumbBar`, `GalleryPreviewCarousel`, `GalleryPreviewChrome`, `VideoTrimSheet`: pasang `coil-video:3.7.0` (`VideoFrameDecoder`) & migrasikan dari map `Bitmap` manual ke `Uri` `AsyncImage`.
- [ ] **26-01** (`High`) — `PermissionStateHelper.kt`: selesaikan migrasi ke `:data` + hapus `datastore-preferences` dari `:app`.
- [ ] **26-02** (`High`) — `CameraVideoController.kt`: tangani exception pada `releaseOnCleared()`.
- [ ] **26-03** (`High`) — `CameraVideoController.kt`, `CameraViewModel`: kunci race `startActiveRecordingAsync` vs stop.
- [ ] **26-04** (`High`) — `CameraScreen.kt`: guard `ActivityNotFoundException` pada `photoPickerLauncher` & permission launcher.
- [ ] **27-01** (`High`) — `CameraViewfinderViewport.kt:155-228`: gunakan `rememberUpdatedState` di `pointerInput(Unit)`.
- [ ] **27-02** (`High`) — `CameraBottomDeck.kt:92-98`, `CameraScreen.kt:519`: gunakan `rememberUpdatedState` di `pointerInput(Unit)`.
- [ ] **27-03** (`High`) — `CameraBottomDock.kt`, `CameraBottomDeck.kt`: migrasikan `BottomThumbBar` ke `Uri` Coil 3.
- [ ] **28-01** (`High`) — `GalleryEditorViewModel.kt`: pecah God class 1.217 LOC menjadi komponen SRP `<= ~180 LOC`.
- [ ] **28-02** (`High`) — `GalleryEditorViewModel.kt:1133-1207`: cegah `exportToGallery()` menahan seluruh `GalleryEditorUiState` + Bitmap di `@ApplicationScope`.
- [ ] **28-03** (`High`) — `GalleryEditorViewModel.kt`: lacak & batalkan job loader aktif (`loadNewSourcePhoto`, `ensureThumbnailLoaded`, dll).
- [ ] **28-04** (`High`) — `GalleryEditorViewModel.kt:939-1007`: integrasikan `GlEffect` `media3-effect:1.11.2` + progress & cancel pada trim video.
- [ ] **29-02** (`High`) — `EditorPhotoCanvas.kt`: tambah guard `!bitmap.isRecycled` sebelum `.asImageBitmap()`.
- [ ] **29-03** (`High`) — `GalleryVideoPreviewPage.kt`, `VideoTrimSheet.kt`: release `ExoPlayer` saat `ON_STOP` & `AndroidView.onRelease`.
- [ ] **29-04** (`High`) — `EditorPhotoCanvas.kt`, `GalleryPreviewCarousel.kt`: pindahkan baca `splitXPx` dari komposisi ke draw/modifier phase.

---

## 3. Checklist Bug Terverifikasi `:data` & `:engine` (`data-engine-bugs.md`)

- **`:data` (`DATA-01`..`DATA-07`)**:
  - [ ] `DATA-01` *(High -> Batch 2)* | [ ] `DATA-02` *(Med -> Batch 2)* | [ ] `DATA-03` *(Med -> Batch 2)* | [ ] `DATA-04` *(Med -> Batch 2)*
  - [ ] `DATA-05` *(Med -> Batch 2)* | [ ] `DATA-06` *(Low -> Batch 2)* | [ ] `DATA-07` *(Low -> Batch 2)*
- **`:engine` Camera2 (`CAM-01`..`CAM-10`)**:
  - [ ] `CAM-01` *(High -> Batch 3)* | [ ] `CAM-02` *(High -> Batch 3)* | [ ] `CAM-03` *(High -> Batch 3)* | [ ] `CAM-04` *(High -> Batch 3)*
  - [ ] `CAM-05` *(Med -> Batch 3)* | [ ] `CAM-06` *(Med -> Batch 3)* | [ ] `CAM-07` *(Med -> Batch 3)* | [ ] `CAM-08` *(Med -> Batch 3)*
  - [ ] `CAM-09` *(Med -> Batch 3)* | [ ] `CAM-10` *(Med -> Batch 3)*
- **`:engine` Shader/GLES & Video (`GLV-01`..`GLV-10`)**:
  - [ ] `GLV-01` *(High -> Batch 3)* | [ ] `GLV-02` *(Med -> Batch 3)* | [ ] `GLV-03` *(Med -> Batch 3)* | [ ] `GLV-04` *(Med -> Batch 3)*
  - [ ] `GLV-05` *(Med -> Batch 3)* | [ ] `GLV-06` *(Med -> Batch 3)* | [ ] `GLV-07` *(Low -> Batch 3)* | [ ] `GLV-08` *(Low -> Batch 3)*
  - [ ] `GLV-09` *(Low -> Batch 3)* | [ ] `GLV-10` *(Low -> Batch 3)*

> **Catatan Medium (104) & Low (62)**: Rincian per baris untuk temuan Medium & Low tetap berada di masing-masing laporan slice `01`–`29` dan diselesaikan bersamaan pada Batch terkait.
