# Spesifikasi Integrasi & Rasionalisasi Library Wajib — Gekka

> **Kebijakan**: Seluruh poin pada dokumen ini berstatus **WAJIB** (bukan opsional), sesuai keputusan audit Fase 0–4 (`01`, `02`, `03`, `04`, `08`, `16`, `17`, `19`, `20`, `21`, `29`).
> **Prinsip Offline**: Gekka adalah aplikasi **100% offline**. Tidak ada library jaringan, database SQL berat, atau scheduler latar belakang yang bertentangan dengan arsitektur.

---

## 1. Ringkasan Perubahan Library (`gradle/libs.versions.toml` & Modul)

| Aksi | Koordinat Maven / Plugin | Alias `libs.versions.toml` | Versi | Modul Target | Scope Gradle | Referensi Audit |
| :--- | :--- | :--- | :---: | :--- | :--- | :--- |
| **TAMBAH** | `io.coil-kt.coil3:coil-video` | `coil-video` | `3.7.0` | `:app` | `implementation` | `02`, `27-03`, `28-05`, `29-01` |
| **TAMBAH** | `androidx.media3:media3-effect` | `androidx-media3-effect` | `1.11.2` | `:engine` | `implementation` | `02`, `19`, `28-04` |
| **DEKLARASI EKSPLISIT** | `androidx.media3:media3-common` | `androidx-media3-common` *(sudah ada)* | `1.11.2` | `:app` | `implementation` | `02` |
| **TAMBAH** | `androidx.lifecycle:lifecycle-process` | `androidx-lifecycle-process` | `2.11.1` | `:app` | `implementation` | `03`, `16-03`, `21-02` |
| **TAMBAH** | `org.jetbrains.kotlinx:kotlinx-collections-immutable` | `kotlinx-collections-immutable` *(sudah ada)* | `0.5.2` | `:domain` | `implementation` | `03`, `04` |
| **TAMBAH** | `app.cash.turbine:turbine` | `turbine` *(sudah ada)* | `1.2.1` | `:domain` | `testImplementation` | `03`, `08` |
| **TAMBAH** | `org.robolectric:robolectric` | `robolectric` | `4.14.1` | `:engine`, `:app` | `testImplementation` | `03`, `17`, `19`, `20`, `24`, `26`, `29` |
| **TAMBAH MODUL** | `androidx.baselineprofile` + `androidx.benchmark:benchmark-macro-junit4` | `androidx-baselineprofile`, `androidx-benchmark-macro-junit4` | sesuai AGP/BOM | `:baselineprofile` | module plugin + `implementation` | `03` |
| **HAPUS (di Batch 4)** | `androidx.datastore:datastore-preferences` | `androidx-datastore-preferences` | `1.3.0` | `:app` *(tetap ada di `:data`)* | hapus dari `app/build.gradle.kts` | `03-01`, `26-01` |

---

## 2. Penambahan yang Diperlukan pada `gradle/libs.versions.toml`

Key yang sudah ada (`kotlinx-collections-immutable`, `turbine`, `androidx-media3-common`) tinggal dipakai ulang di `build.gradle.kts` modul terkait. Key baru yang wajib ditambahkan:

```toml
[versions]
robolectric = "4.14.1"
baselineprofile = "1.3.3" # selaraskan dengan versi kompatibel AGP 9.5.3 saat Batch 0
benchmarkMacro = "1.3.3"

[libraries]
coil-video = { group = "io.coil-kt.coil3", name = "coil-video", version.ref = "coil" }
androidx-media3-effect = { group = "androidx.media3", name = "media3-effect", version.ref = "media3" }
androidx-lifecycle-process = { group = "androidx.lifecycle", name = "lifecycle-process", version.ref = "lifecycleRuntimeKtx" }
robolectric = { group = "org.robolectric", name = "robolectric", version.ref = "robolectric" }
androidx-benchmark-macro-junit4 = { group = "androidx.benchmark", name = "benchmark-macro-junit4", version.ref = "benchmarkMacro" }

[plugins]
androidx-baselineprofile = { id = "androidx.baselineprofile", version.ref = "baselineprofile" }
```

---

## 3. Kontrak Integrasi Teknis per Library

### 3.1 `io.coil-kt.coil3:coil-video:3.7.0` (`:app`)
- **Tujuan**: Mengganti decoding thumbnail video/galeri manual berbasis `Bitmap` map (`BottomThumbBar`, `GalleryPreviewCarousel`, `GalleryPreviewChrome`, `VideoTrimSheet`) dengan pipeline Coil 3 yang terkelola memori & disk/memory cache-nya (`29-01` Critical, `27-03`, `28-05`).
- **Kontrak**:
  - Implementasikan `SingletonImageLoader.Factory` di `GekkaApplication` dengan `VideoFrameDecoder.Factory()` terdaftar di `ComponentRegistry`.
  - Pastikan **tidak ada** `coil-network-*` (100% offline).
  - Komponen Compose menerima `Uri` / model Coil secara langsung di `AsyncImage`, bukan `Bitmap?` hasil decode manual di ViewModel.

### 3.2 `androidx.media3:media3-effect:1.11.2` (`:engine`) + `media3-common` (`:app`)
- **Tujuan**: Menjamin WYSIWYG parity antara viewfinder/video recording dan hasil trim/export di Editor (`28-04`, `19`).
- **Kontrak**:
  - Di `:engine`, buat wrapper `GlEffect` / `BaseGlShaderProgram` yang menggunakan ulang `ShaderSources` dan `HalationBloomPass` (single source of truth GLSL).
  - Wajib simpan dan pulihkan `GL_FRAMEBUFFER_BINDING` sebagai `restoreFboId` di sekitar render pass agar pipeline FBO internal Media3 Transformer tidak rusak.
  - Teruskan `timeSec = presentationTimeUs / 1_000_000f` ke shader untuk konsistensi animasi grain/optical FX.
  - `VideoTrimmer` (`:data`) dan `GalleryEditorViewModel` (`:app`) memakai `GlEffect` ini pada `EditedMediaItem` / `Effects` saat trim dengan preset aktif.
  - `:app` mendeklarasikan `implementation(libs.androidx.media3.common)` secara eksplisit (tidak mengandalkan transitif).

### 3.3 `androidx.lifecycle:lifecycle-process:2.11.1` (`:app`)
- **Tujuan**: Menghentikan leak hardware audio & video recorder saat aplikasi masuk background (`21-02`, `16-03`).
- **Kontrak**:
  - Daftarkan observer `ProcessLifecycleOwner.get().lifecycle` di startup `:app`.
  - Saat `ON_STOP`, lakukan teardown aman untuk `@Singleton` `GekkaShutterSound` (`AudioTrack`) dan `LiveLutVideoRecorder` (bila masih tertinggal aktif/idle).
  - Saat `ON_START`, siapkan re-init ringan (lazy) bila diperlukan sesi kamera berikutnya.

### 3.4 `kotlinx-collections-immutable:0.5.2` & `turbine:1.2.1` (`:domain`)
- **Tujuan**: Menstabilkan kontrak koleksi `:domain` untuk Compose stability dan menguji `Flow`/`StateFlow` UseCase & Queue (`04`, `08`).
- **Kontrak**:
  - `kotlinx-collections-immutable` tidak membawa dependency Android/Compose Runtime, sehingga `:domain` tetap pure JVM.
  - Gunakan `turbine` di `domain/src/test` untuk verifikasi `BackgroundDevelopQueue`, `SmartHints`, dan UseCase reaktif.

### 3.5 `org.robolectric:robolectric:4.14.1` (`:engine`, `:app` — `testImplementation`)
- **Tujuan**: Membuka uji regresi Android framework (Intent, Uri, ContentResolver, Looper, AudioTrack/Camera2 shadow, Compose UI) di JVM CI tanpa emulator dan **0 byte dampak ke APK release**.
- **Target Suite**:
  - `:engine`: `CAM-01`..`CAM-10`, `GLV-01`/`GLV-05`/`GLV-10`, `GekkaShutterSound`, `LiveLutVideoRecorder`.
  - `:app`: `ShareEntryActivity` (`20-01`, `20-02`), `EditorActivity` (`20-04`), `ActivityNotFoundException` (`24-01`, `26-04`), `EditorPhotoCanvas` & `CustomPresetManagerSection` (`29-11`).

### 3.6 Modul `:baselineprofile` & `androidx.profileinstaller:1.4.1`
- **Tujuan**: Mengisi `profileinstaller:1.4.1` (yang sudah terpasang di `:app`) dengan `baseline-prof.txt` nyata untuk cold-start kamera & shader compilation.

### 3.7 Penghapusan `androidx-datastore-preferences` dari `:app` (Batch 4)
- **Tujuan**: Menjaga Single-Owner Boundary penyimpanan (`:data` memiliki semua DataStore) sekaligus memperbaiki `03-01` & `26-01`.
- **Kontrak**: Seluruh akses preferensi izin (`gekka_permissions.preferences_pb`) dipindah ke repository/store `:data` dengan `ReplaceFileCorruptionHandler { emptyPreferences() }`, lalu `implementation(libs.androidx.datastore.preferences)` dihapus dari `app/build.gradle.kts`.

---

## 4. Guardrail Library Terlarang (Dilarang Masuk ke Proyek)

| Kategori | Library yang Dilarang | Alasan Penolakan |
| :--- | :--- | :--- |
| **Jaringan / Cloud** | `coil-network-okhttp`, `coil-network-ktor*`, Retrofit, OkHttp, Ktor Client, Firebase | Melanggar arsitektur 100% offline & zero-internet permission. |
| **Database & Scheduler** | Room, SQLDelight, Realm, WorkManager | Overkill untuk 17 preset + JSON lokal; melanggar desain ringan Gekka. |
| **Kamera / Media Alternatif** | CameraX, `androidx.media3:media3-muxer`, FFmpegKit, GPUImage, Filament, Oboe | Menggandakan/konflik dengan engine Camera2 + GLES 3.2 + Media3 Transformer native. |
| **Utilitas & UI Berat** | `desugar_jdk_libs` (`minSdk 31`), MockK/Mockito, Arrow-kt, `kotlinx-datetime`, Compose Runtime di `:domain`, Okio, `material-icons-extended`, `navigation-compose`, `accompanist-permissions` | Bloat APK, merusak kemurnian `:domain` JVM, atau menabrak konvensi test/UI Gekka. |
