# Indeks Perencanaan Audit Hardening — Gekka (`com.aex.gekka`)

> **Ruang Lingkup**: **Gekka** (*by AEX*) — aplikasi kamera Android native 100% offline + editor preset foto/video (`minSdk 31`, `targetSdk 37`, `compileSdk 37.1`, Java 17).
> **Prinsip Eksekusi**: Audit dimulai dari **Phase 0 (Library & Dependency Utama)** agar rekomendasi hardening & integrasi library (termasuk **Media3**, **Coil 3**, **DataStore**, **R8/ProGuard**) langsung menjadi acuan saat mengaudit 26 slice kode (`Phase 1`–`Phase 4`).
> **Aturan Kerja**: Inspeksi *read-only* per slice sebelum perbaikan; setiap perubahan hardening wajib lulus gate `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`.

---

## 1. Peta Arsitektur & Dependensi Antar Modul

Repositori ini menggunakan arsitektur Clean Architecture 4 modul Gradle (`settings.gradle.kts`):

```mermaid
flowchart TD
    app[":app (Android Application)\ncom.aex.gekka — 78 files"]
    data[":data (Android Library)\ncom.aex.gekka.data — 23 files + 17 LUTs"]
    engine[":engine (Android Library)\ncom.aex.gekka.engine — 45 files"]
    domain[":domain (Pure Kotlin/JVM)\n35 files"]

    app -->|"implementation(project(...))"| domain
    app -->|"implementation(project(...))"| data
    app -->|"implementation(project(...))"| engine
    data -->|"implementation(project(...))"| domain
    engine -->|"implementation(project(...))"| domain
```

| Modul | Tipe Gradle | `project(...)` Dependencies | Jumlah File `src/main` | Catatan Struktur |
| :--- | :--- | :--- | :--- | :--- |
| `:domain` | `kotlin-jvm` | *(tidak ada)* | 35 `.kt` | 9 package (`camera`, `device`, `di`, `hints`, `model`, `preset`, `repository`, `usecase`, `util`) |
| `:data` | `android-library` | `implementation(project(":domain"))` | 23 `.kt` + 17 `.cube` | 3 package (`di`, `local`, `media`) + `assets/luts/` |
| `:engine` | `android-library` | `implementation(project(":domain"))` | 45 `.kt` | 4 package (`camera`, `di`, `shader`, `video`) |
| `:app` | `android-application` | `implementation(project(":domain"))`, `implementation(project(":data"))`, `implementation(project(":engine"))` | 78 `.kt` | 10 package non-kosong (`ui/navigation/` kosong / 0 file) + `res/` & `AndroidManifest.xml` |

### Ringkasan `AndroidManifest.xml` (`:app`)
- **Hardware Features**: `android.hardware.camera.any` (`required=true`), `android.hardware.microphone` (`required=false`), `glEsVersion="0x00030002"` (GLES 3.2 `required=true`).
- **Permissions**: `CAMERA`, `RECORD_AUDIO`, `VIBRATE`. **Tanpa** `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, atau `READ_EXTERNAL_STORAGE` (menggunakan Scoped MediaStore + Android System Photo Picker).
- **Application Flags**: `allowBackup="false"`, `dataExtractionRules="@xml/data_extraction_rules"`, `enableOnBackInvokedCallback="true"`, `localeConfig="@xml/locales_config"`.
- **Activities**:
  - `MainActivity` (`exported="true"`, `MAIN`/`LAUNCHER`, `singleTop`, `portrait`)
  - `ShareEntryActivity` (`exported="true"`, `SEND` `image/*` & `video/*`, `EDIT` `image/*`) — **surface keamanan utama (URI/MIME validation)**
  - `GalleryActivity` (`exported="false"`)
  - `EditorActivity` (`exported="false"`, `singleTop`)

---

## 2. Inventaris Dependency Utama

Sumber: `gradle/libs.versions.toml` serta `build.gradle.kts` root dan per modul.

| Kategori | Library / Plugin | Versi | Cakupan Modul | Catatan Hardening / Audit |
| :--- | :--- | :--- | :--- | :--- |
| **Build & Static Analysis** | AGP / Kotlin / KSP | `9.5.3` / `2.5.0` / `2.3.16` | Root, semua modul | `kotlin-metadata-jvm:2.5.0` di-force di `subprojects` |
| **Lint & Format** | Detekt / ktlint | `2.0.0-alpha.8` / `15.0.1` | Semua modul | Config: `config/detekt/detekt.yml` |
| **Shrinker & Compiler** | R8/ProGuard & Compose Compiler | AGP built-in | `:app` (release), `:data` (`consumer-rules.pro`) | `isMinifyEnabled=true`, `isShrinkResources=true`; stability config: `app/compose_compiler_config.conf` |
| **Concurrency & Core** | `kotlinx-coroutines-core` / `-android` | `1.11.0` | `:domain` (core), `:data`, `:engine`, `:app` | Structured concurrency & dispatcher discipline |
| **Serialization & Collections** | `kotlinx-serialization-json` / `kotlinx-collections-immutable` | `1.13.0` / `0.5.2` | `:data` (JSON), `:app` (Immutable) | Schema evolution & stability |
| **Dependency Injection** | `javax.inject` / Dagger Hilt | `1` / `2.61` | `:domain` (`javax.inject`), `:data`, `:engine`, `:app` (Hilt+KSP) | Scoping & binding boundaries |
| **UI & Lifecycle** | Compose BOM (`ui`, `ui-graphics`, `ui-tooling-preview`, `material3`), `activity-compose`, `lifecycle-*`, `core-ktx`, `core-splashscreen`, `profileinstaller` | BOM `2026.12.00`, Activity `1.13.1`, Lifecycle `2.11.1`, Core `1.20.0`, Splash `1.2.0`, ProfileInstaller `1.4.1` | `:app` | Lifecycle-aware collection & baseline profiles |
| **Storage & Metadata** | `datastore-preferences` / `exifinterface` | `1.3.0` / `1.4.2` | DataStore (`:data`, `:app`), Exif (`:data`) | Corruption handler, atomic IO, EXIF privacy/sanitization |
| **Media & Imaging** | **Media3** (`media3-transformer`, `media3-exoplayer`, `media3-common`), **Coil 3** (`coil-compose`) | Media3 `1.11.2`, Coil `3.7.0` | Media3 Transformer (`:data`), ExoPlayer (`:app`), Common (`:data`, `:app`), Coil (`:app`) | **Fokus Phase 0**: optimalisasi integrasi & resource release |
| **Logging & Debug** | `timber` / `leakcanary-android` | `5.0.1` / `2.14` | Timber (`:data`, `:engine`, `:app`), LeakCanary (`debugImplementation` `:app`) | Zero sensitive log leak di release |
| **Testing (Inventaris)** | JUnit, `kotlinx-coroutines-test`, Turbine, Compose UI Test, AndroidX Test, Hilt Testing | `4.13.2`, `1.11.0`, `1.2.1`, BOM, `1.3.0`/`1.7.0`, `2.61` | Sesuai modul | Referensi inventaris saja (tidak dijalankan pada tahap indeks) |

> **Catatan Arsitektur Offline**: Project ini **tidak** menggunakan Retrofit, OkHttp, Room, Firebase, atau WorkManager. Tahap audit **tidak boleh** menyarankan library jaringan atau database yang bertentangan dengan desain 100% offline Gekka.

---

## 3. Rubrik Fokus Full Android Hardening & Template Standar Laporan

### Rubrik Hardening (Profil Gekka)
1. **Library Integration & Build Hardening (Phase 0)**: pemanfaatan optimal Media3 (`exoplayer`/`transformer`), Coil 3, DataStore; kelengkapan R8/ProGuard keep rules; Compose stability config; aturan Detekt/ktlint.
2. **Security, Privacy & Intent Hardening**: validasi `Uri`, MIME type, dan batas ukuran/durasi pada exported `ShareEntryActivity`; Scoped MediaStore IO; sanitasi EXIF; zero sensitive logging di release (`Timber`).
3. **Concurrency, Lifecycle & State Safety**: pembatalan coroutine (*structured concurrency*), disiplin `Dispatchers`, `repeatOnLifecycle` / `collectAsStateWithLifecycle`, serta atomisitas & `ReplaceFileCorruptionHandler` DataStore.
4. **Hardware, GLES 3.2, Media & Memory Resilience**: penutupan `CameraCaptureSession`/`CameraDevice`/`Surface`/`ImageReader`, pencegahan leak tekstur/FBO EGL/GLES 3.2, release `MediaRecorder`/Media3 `ExoPlayer`/`Transformer`, serta pemulihan thermal/error.

### Template Standar Laporan Audit (`docs/audit/<NN>-<slice>.md`)
```markdown
# Audit Slice <NN>: <Nama Slice>

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- Modul / Package: `<path>` (<N> file)
- Acuan Phase 0: <poin relevan dari 01/02/03>

## 2. Daftar Temuan
| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| <NN>-01 | Critical/High/Medium/Low | `File.kt:Lx` | Security/Concurrency/Memory/Build | ... | ... |

## 3. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
```

---

## 4. Urutan Prioritas, Antrean File Output & Status Checklist

### Phase 0 — Build, Toolchain & Library/Dependency Utama (Prioritas #1)
- [x] Done — `docs/audit/01-deps-gradle-toolchain.md` — Root & module Gradle, `libs.versions.toml`, `gradle.properties`, Detekt/ktlint, ProGuard/R8, `compose_compiler_config.conf`
- [x] Done — `docs/audit/02-deps-media-imaging.md` — **Media3 (`exoplayer`, `transformer`, `common`)**, **Coil 3**, **ExifInterface** (audit versi, hardening, dan peluang integrasi langsung ke `:data`/`:engine`/`:app`)
- [x] Done — `docs/audit/03-deps-runtime-storage-di.md` — **Coroutines**, **Kotlinx Serialization**, **Immutable Collections**, **DataStore**, **Hilt/KSP**, **AndroidX Core/Lifecycle/ProfileInstaller**, **Timber**, **LeakCanary**

### Phase 1 — `:domain` (Pure JVM, 9 slice — 35 file)
- [x] Done — `docs/audit/04-domain-model.md` — `domain/src/main/kotlin/com/aex/gekka/domain/model` (9 file)
- [x] Done — `docs/audit/05-domain-util.md` — `domain/src/main/kotlin/com/aex/gekka/domain/util` (1 file)
- [x] Done — `docs/audit/06-domain-di.md` — `domain/src/main/kotlin/com/aex/gekka/domain/di` (1 file)
- [x] Done — `docs/audit/07-domain-device.md` — `domain/src/main/kotlin/com/aex/gekka/domain/device` (1 file)
- [x] Done — `docs/audit/08-domain-camera.md` — `domain/src/main/kotlin/com/aex/gekka/domain/camera` (8 file)
- [x] Done — `docs/audit/09-domain-hints.md` — `domain/src/main/kotlin/com/aex/gekka/domain/hints` (1 file)
- [x] Done — `docs/audit/10-domain-preset.md` — `domain/src/main/kotlin/com/aex/gekka/domain/preset` (6 file)
- [x] Done — `docs/audit/11-domain-repository.md` — `domain/src/main/kotlin/com/aex/gekka/domain/repository` (4 file)
- [x] Done — `docs/audit/12-domain-usecase.md` — `domain/src/main/kotlin/com/aex/gekka/domain/usecase` (4 file)

### Phase 2 — `:data` (Storage, Serialization & Media IO, 3 slice — 23 file + 17 LUTs)
- [x] Done — `docs/audit/13-data-di.md` — `data/src/main/java/com/aex/gekka/data/di` (1 file)
- [x] Done — `docs/audit/14-data-local.md` — `data/src/main/java/com/aex/gekka/data/local` (5 file)
- [x] Done — `docs/audit/15-data-media.md` — `data/src/main/java/com/aex/gekka/data/media` (17 file + `assets/luts/` 17 `.cube`)

### Phase 3 — `:engine` (Camera2 HAL, GLES 3.2 & Video Pipeline, 4 slice — 45 file)
- [x] Done — `docs/audit/16-engine-di.md` — `engine/src/main/java/com/aex/gekka/engine/di` (1 file)
- [x] Done — `docs/audit/17-engine-camera.md` — `engine/src/main/java/com/aex/gekka/engine/camera` (22 file)
- [x] Done — `docs/audit/18-engine-shader.md` — `engine/src/main/java/com/aex/gekka/engine/shader` (19 file)
- [x] Done — `docs/audit/19-engine-video.md` — `engine/src/main/java/com/aex/gekka/engine/video` (3 file)

### Phase 4 — `:app` (Entrypoints, DI, Theme & Compose UI, 10 slice — 78 file)
> Catatan: `app/src/main/java/com/aex/gekka/ui/navigation` saat ini kosong (0 file).
- [x] Done — `docs/audit/20-app-entry.md` — `app/src/main/java/com/aex/gekka` root Activities + `AndroidManifest.xml` (5 file)
- [x] Done — `docs/audit/21-app-di.md` — `app/src/main/java/com/aex/gekka/di` (6 file)
- [x] Done — `docs/audit/22-app-ui-resources.md` — `app/src/main/java/com/aex/gekka/ui/resources` + `res/` & `res/xml/` (1 file + resources)
- [x] Done — `docs/audit/23-app-ui-theme.md` — `app/src/main/java/com/aex/gekka/ui/theme` (9 file)
- [x] Done — `docs/audit/24-app-ui-settings.md` — `app/src/main/java/com/aex/gekka/ui/settings` (3 file)
- [x] Done — `docs/audit/25-app-ui-settings-components.md` — `app/src/main/java/com/aex/gekka/ui/settings/components` (4 file)
- [x] Done — `docs/audit/26-app-ui-camera.md` — `app/src/main/java/com/aex/gekka/ui/camera` (9 file)
- [x] Done — `docs/audit/27-app-ui-camera-components.md` — `app/src/main/java/com/aex/gekka/ui/camera/components` (20 file)
- [x] Done — `docs/audit/28-app-ui-editor.md` — `app/src/main/java/com/aex/gekka/ui/editor` (7 file)
- [x] Done — `docs/audit/29-app-ui-editor-components.md` — `app/src/main/java/com/aex/gekka/ui/editor/components` (14 file)

---

## 5. Dokumen Pendukung Eksekusi Hardening & Ringkasan Temuan

> **Ringkasan Temuan Audit (Phase 0–4, `01`–`29`)**: **224 temuan** (**2 Critical**, **56 High**, **104 Medium**, **62 Low**) + **27 bug terverifikasi** (`DATA-01..07`, `CAM-01..10`, `GLV-01..10`).

| Dokumen | Peran & Isi Utama |
| :--- | :--- |
| [30-HARDENING-ROADMAP.md](./30-HARDENING-ROADMAP.md) | Rencana eksekusi 6 batch (`Batch 0`–`Batch 5`), grafik dependensi/blocker lintas modul, dan exit criteria wajib per batch. |
| [31-LIBRARY-INTEGRATION-SPEC.md](./31-LIBRARY-INTEGRATION-SPEC.md) | Spesifikasi **WAJIB** penambahan/rasionalisasi library (`coil-video`, `media3-effect`, `media3-common`, `lifecycle-process`, `kotlinx-collections-immutable`, `turbine`, `robolectric`, `:baselineprofile`, penghapusan `datastore-preferences` dari `:app`) + guardrail library terlarang. |
| [32-VERIFICATION-TEST-MATRIX.md](./32-VERIFICATION-TEST-MATRIX.md) | Pemetaan suite uji regresi (`:domain`, `:data`, `:engine`, `:app`), gerbang statis/R8 (`verify.sh --full`), dan checklist smoke test perangkat fisik. |
| [33-HARDENING-TRACKER.md](./33-HARDENING-TRACKER.md) | Rollup severity per fase/slice (`2C / 56H / 104M / 62L`) dan checklist eksekusi live untuk seluruh temuan Critical/High serta `DATA`/`CAM`/`GLV`. |
| [data-engine-bugs.md](./data-engine-bugs.md) | Catatan bug terverifikasi mendalam pada `:data` (`DATA-01`..`DATA-07`) dan `:engine` (`CAM-01`..`CAM-10`, `GLV-01`..`GLV-10`). |
