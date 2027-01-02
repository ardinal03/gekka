# Audit Slice 16: Engine DI (`engine/di`)

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `engine/src/main/java/com/aex/gekka/engine/di` (1 file: `EngineModule.kt`, 81 LOC) + `engine/build.gradle.kts` (64 LOC) + `engine/consumer-rules.pro` (9 LOC).
- **Acuan Phase 0**:
  - `01-deps-gradle-toolchain.md` (`01-02`: eliminasi wildcard R8 `consumer-rules.pro`).
  - `02-deps-media-imaging.md` (`androidx.media3:media3-effect:1.11.2` **Wajib** untuk parity shader `VideoTrimmer`).
  - `03-deps-runtime-storage-di.md` (disiplin Dagger Hilt, dispatcher injection, dan Timber release-safe).

## 2. Daftar Temuan
| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **16-01** | **High** | `engine/consumer-rules.pro:1-9` | Build / R8 | Aturan wildcard `-keep class com.aex.gekka.engine.di.** { *; }`, `-keep class * implements com.aex.gekka.domain.repository.CameraGateway { *; }`, dan `-keep class * implements com.aex.gekka.domain.repository.VideoRecorderGateway { *; }` tidak diperlukan oleh Hilt (codegen compile-time) dan menghambat R8 shrinking/inlining/obfuscation pada `CameraEngine`, `LiveLutVideoRecorder`, dan `EngineModule` (konsisten dengan `01-02` & `13-01`). | Hapus ketiga aturan wildcard `-keep` tersebut; pertahankan hanya constructor `GekkaViewfinderSurface` bila diperlukan oleh XML inflation (atau hapus seluruhnya karena Compose `AndroidView` memanggil constructor langsung di Kotlin). |
| **16-02** | **Medium** | `EngineModule.kt:47-48` | Lifecycle / Runtime | `provideCameraManager` memakai unsafe cast `context.getSystemService(Context.CAMERA_SERVICE) as CameraManager` tanpa null-guard kontekstual (konsisten dengan `13-02`). | Ganti ke `requireNotNull(context.getSystemService(CameraManager::class.java)) { "CameraManager service unavailable" }`. |
| **16-03** | **Medium** | `EngineModule.kt:50-72` | Lifecycle / Concurrency | Seluruh hardware component (`CameraEngine`, `LiveLutVideoRecorder`, `ThermalMonitor`, `GekkaShutterSound`, `OffscreenBitmapProcessor`) di-scope `@Singleton` tanpa injeksi dispatcher terstandar ke `LiveLutVideoRecorder`, dan bergantung pada panggilan `release()` manual dari UI. | Inject `@IoDispatcher` / `@DefaultDispatcher` ke `LiveLutVideoRecorder` untuk testability & concurrency discipline, serta verifikasi kepemilikan `release()` terpusat saat audit `:app` (Phase 4). |
| **16-04** | **Low** | `EngineModule.kt:26-73` | Maintainability / DI | Boilerplate `@Provides` manual untuk kelas internal `:engine` (`CameraEngine`, `LiveLutVideoRecorder`, `ThermalMonitor`, `GekkaShutterSound`, `OffscreenBitmapProcessor`) rawan drift saat parameter konstruktor bertambah. | Migrasikan konstruktor kelas `:engine` ke `@Inject constructor` + `@Singleton` dan pertahankan `@Provides` hanya untuk tipe eksternal (`CameraManager`, `DeviceIdentity`). |

## 3. Baseline Terverifikasi Baik
- `EngineBindingsModule` (`EngineModule.kt:26-35`) menggunakan `@Binds` ke interface `:domain` (`CameraGateway`, `VideoRecorderGateway`) sehingga boundary `:domain <- :engine` bersih.
- `@DefaultDispatcher` sudah di-inject ke `CameraEngine` (`EngineModule.kt:50-56`).
- `engine/build.gradle.kts` mengaktifkan `warningsAsErrors = true`, `allWarningsAsErrors = true`, Detekt + `detekt-engine.yml`, ktlint, dan menyertakan `turbine` di `testImplementation`.

## 4. Catatan Library / Integrasi
- **Wajib (`02-deps-media-imaging.md`)**: Tambahkan `androidx.media3:media3-effect:1.11.2` ke `engine/build.gradle.kts` pada fase hardening untuk mengekspor factory `GlEffect` / `BaseGlShaderProgram` shared `ShaderSources` ke `VideoTrimmer` (`:data`).
- **Wajib (`03-deps-runtime-storage-di.md`)**: Tambahkan `testImplementation("org.robolectric:robolectric:4.14.1")` di `engine/build.gradle.kts` (0 dampak ukuran APK) untuk pengujian regresi JVM kelas `:engine` yang terikat `Handler`/`Looper`/`Rect`/`MediaCodecInfo`.

## 5. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
