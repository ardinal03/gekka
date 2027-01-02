# Matriks Verifikasi & Uji Regresi Hardening — Gekka

> **Gerbang Wajib Setiap Batch**: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full` -> harus lulus dengan **0 error test, 0 Kotlin/SARIF warning, 0 Detekt/ktlint violation, dan 0 doc error**.

---

## 1. Pemetaan Uji Otomatis per Layer & Temuan Prioritas

### 1.1 `:domain` — Pure JVM + `turbine:1.2.1`
| Target File Test (`domain/src/test/...`) | Temuan Terkait | Skenario Uji Kunci |
| :--- | :--- | :--- |
| `SafeCatchTest` | `05-01`, `12-01` | Memastikan `CancellationException` dan `Error` fatal (`OutOfMemoryError`, `AssertionError`) dilempar ulang; hanya `Exception` yang ditangkap. |
| `BackgroundDevelopQueueTest` | `08-01` | Memverifikasi serialisasi via `Mutex`, penanganan pembatalan, dan propagasi detail error pada `DevelopResult` menggunakan `Turbine`. |
| `CubeLutParserTest` | `10-01` | Memastikan `InputStream`, `String`, dan `Sequence<String>` menolak file melebihi `Lut.MAX_FILE_BYTES` dan batas baris `MAX_LINES` tanpa OOM. |
| `VideoRecordingUseCasesTest` | `12-01`, `12-02` | Memastikan `StopVideoRecordingUseCase` memanggil `discardPendingVideo(uri)` ketika `commitPendingVideo(uri)` mengembalikan `false` atau melempar exception. |

### 1.2 `:data` — JVM Storage & Media IO
| Target File Test (`data/src/test/...`) | Temuan Terkait | Skenario Uji Kunci |
| :--- | :--- | :--- |
| `PresetCatalogDiskStoreTest` | `14-01`, `14-06` | File korup atau melebihi `MAX_CATALOG_BYTES` dikarantina (bukan silent `null`), stream `InputStream` berbatas byte tanpa buffer penuh 12 MB ke RAM. |
| `LocalPresetRepositoryTest` | `13-01`, `13-02`, `14-02`..`14-05`, `DATA-05`, `DATA-06` | Concurrency `loadLut()` vs `deleteCustomPreset()`, rollback state in-memory saat gagal tulis JSON, resync `_settings` saat DataStore write gagal, non-blocking init. |
| `BoundedLutCacheTest` | `14-07` | Batas `maxEntries > 0` dan batas anggaran byte total (`16–24 MB`) saat menampung LUT `65^3`. |
| `MediaStoreSaverAndExifTest` | `15-02`, `DATA-02`, `DATA-03`, `DATA-04`, `DATA-07` | Cleanup `IS_PENDING = 1` pada jalur error/`OOM`, `isVideoUri()` untuk `image/*` berpath `"/video/"`, clamp `ms -> us` tanpa overflow, serta verifikasi nol raw `Uri` di log `Timber`. |
| `VideoTrimmerCancelTest` | `02-02`, `15-01`, `DATA-01` | Pembatalan dari dispatcher non-main men-dispatch `transformer.cancel()` ke `Main` looper tanpa `IllegalStateException`. |

### 1.3 `:engine` — Robolectric 4.14.1 JVM Regression
| Target File Test (`engine/src/test/...`) | Temuan Terkait | Skenario Uji Kunci |
| :--- | :--- | :--- |
| `CameraSessionControllerTest` | `17-01`, `17-02`, `17-05`, `CAM-01`, `CAM-02`, `CAM-07`, `CAM-08`, `CAM-10` | Urutan `closeSessionsOnly` sebelum `previewSurface.release()`, token request ID pada `onPendingJpegChanged`, rekonsiliasi stream di `onOpened`, `cancelPendingCaptures()` saat rebuild, transisi `ExtensionSession` non-blocking. |
| `StillJpegCaptureRunnerTest` | `17-03`, `CAM-03` | Pembatalan sebelum `postIfAlive` & saat `precapture.await()` memanggil `cancelAePrecaptureLocked()` dan tidak membocorkan AE lock. |
| `GekkaShutterSoundTest` | `17-04`, `CAM-04` | Menangkap `UnsupportedOperationException` pada `AudioTrack.Builder.build()`, dan aman saat `release()` paralel dengan `WRITE_BLOCKING`. |
| `CameraAfAndRawTest` | `CAM-05`, `CAM-06`, `CAM-09` | Snapshot `activeCharacteristics`, `AtomicReference` `attachedReader`, dan reset `isTapAfActive` saat pro override berubah. |
| `ViewfinderSurfaceAndRecorderTest` | `18-01`, `18-03`, `19-01`..`19-03`, `GLV-01`, `GLV-04`, `GLV-05`, `GLV-10` | Timeout `latch.await` men-set `pendingRecordingDetach = true` sebelum `Surface.release()`, validasi sebelum buka `pfd`, pembersihan `pendingBufferSize` saat revert `A -> B -> A`. |
| `OrganicRawShaderContractTest` | `18-02`, `GLV-02`, `GLV-03` | Verifikasi kode GLSL memakai `x * x` (bukan `pow(0.0, 2.0)`), indeks `uBlackLevel` spasial 2x2, dan urutan `GBRG` di `cfaColorAt()`. |

### 1.4 `:app` — Robolectric 4.14.1 & Compose UI Tests
| Target File Test (`app/src/test/...`) | Temuan Terkait | Skenario Uji Kunci |
| :--- | :--- | :--- |
| `ShareEntryActivityTest` | `20-01`, `20-02` | Menolak MIME non-allowlist & magic-byte mismatch; selamat dari `BadParcelableException`, `SecurityException`, `ActivityNotFoundException`, serta oversize/overduration input. |
| `PermissionAndBackupTest` | `03-01`, `22-01`, `26-01` | `PermissionDataStore` memulihkan file korup via `ReplaceFileCorruptionHandler`; `data_extraction_rules.xml` mengecualikan `gekka_permissions.preferences_pb`. |
| `ProcessLifecycleTeardownTest` | `21-01`, `21-02` | `ProcessLifecycleOwner` `ON_STOP` melepas `GekkaShutterSound` & `LiveLutVideoRecorder`; `DispatcherModule` mencatat uncaught exception tanpa crash silent. |
| `SettingsAndThemeUiTest` | `23-01`, `24-01`, `25-01` | `GekkaTypography` tidak meng-override `LocalContentColor` pada tombol Amber; `SettingsSheet` aman saat `ActivityNotFoundException`; `CustomPresetManagerSection` mendeteksi user LUT `lut_*.cube` saat konfirmasi hapus. |
| `CameraAndEditorUiTest` | `26-02`..`26-04`, `27-01`..`27-03`, `28-01`..`28-05`, `29-01`..`29-04` | `EditorPhotoCanvas` aman dengan bitmap `isRecycled == true`; `ExoPlayer` dilepas pada `ON_STOP`/`onRelease`; `BottomThumbBar` & `VideoTrimSheet` memuat `Uri` via Coil 3 `ImageLoader` tanpa `Bitmap` map manual. |

---

## 2. Gerbang Statis & Build

1. **Verifikasi Penuh Workspace**:
   `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
   (mencakup unit test semua modul, Kotlin compiler dengan `allWarningsAsErrors`, Detekt/ktlint + SARIF, serta `check_docs.sh`).
2. **Verifikasi R8 / ProGuard Release (Dry-Run Lokal)**:
   `./gradlew :app:assembleRelease` *(hanya cek shrinker/mapping & tanpa menyentuh konfigurasi release signing atau `git push`)*.
   Pastikan `Timber.v/d/i` terhapus di bytecode release (`01-02`) dan `engine/consumer-rules.pro` tidak lagi memakai wildcard `-keep` berlebihan (`16-01`).
3. **Verifikasi Dokumentasi Cepat**:
   `bash .agents/skills/token-efficient-dev/scripts/verify.sh --docs`

---

## 3. Checklist Smoke Test Perangkat Fisik (Pasca-Hardening)

> Jalankan secara manual oleh developer pada perangkat target setelah seluruh batch kode lulus CI lokal:
- [ ] **S25 Ultra (Hero Tier)** / **Galaxy S22–S25/Z (Verified Tier)** / **Standard Android Fallback**:
  - [ ] Cold start kamera ke viewfinder siap (verifikasi efek Baseline Profile).
  - [ ] Capture JPEG + Organic RAW + switch 3-Tier lensa berulang cepat (validasi `CAM-01`..`CAM-10`).
  - [ ] Rekam video 4K/FHD Live-LUT + switch preset mid-REC + tekan Home (`ON_STOP`) lalu kembali ke aplikasi (validasi `ProcessLifecycleOwner` & `GLV-01`).
  - [ ] Share gambar/video valid & invalid dari aplikasi galeri eksternal ke `ShareEntryActivity` (`20-01`/`20-02`).
  - [ ] Buka Editor, geser split-wipe 120Hz, rotasi/lifecycle pause-resume (`EditorPhotoCanvas` & `ExoPlayer`), dan trim video dengan preset aktif (`media3-effect` WYSIWYG parity `28-04`).
  - [ ] Hapus custom preset ber-LUT `.cube` di Settings dan pastikan dialog peringatan LUT muncul (`25-01`).
