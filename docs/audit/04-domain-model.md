# Audit Slice 04: `:domain` Model (`domain.model`)

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `domain/src/main/kotlin/com/aex/gekka/domain/model` (9 file, 891 LOC: `CameraModels.kt`, `CameraProfileModels.kt`, `GekkaConstants.kt`, `GekkaPalette.kt`, `PhotoCropTransform.kt`, `PresetModels.kt`, `SettingsModels.kt`, `ThermalModels.kt`, `VideoRecordingModels.kt`)
- **Acuan Phase 0**:
  - `01-01`: kesiapan `allWarningsAsErrors.set(true)` di `:domain`.
  - `01-03`: kepatuhan SRP (`<= ~180 LOC` per file) & kebersihan warning/comment.
  - `01-04`: stabilitas Compose (`app/compose_compiler_config.conf` menandai `com.aex.gekka.domain.model.*` sebagai stable secara menyeluruh).

## 2. Daftar Temuan

| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 04-01 | Medium | `PresetModels.kt:1-239` | Build / SRP (`01-03`) | Melebihi batas `<= ~180 LOC` (239 LOC), menggabungkan taksonomi tab preset, Optical FX, model grading shader, hardware recipe, dan model Signature Frame dalam satu file. | Pecah menjadi file terfokus (mis. `ColorGradeModels.kt`, `SignatureFrameModels.kt`, `PresetModels.kt`). |
| 04-02 | Medium | `CameraModels.kt:98-118` | Compose Stability (`01-04`) | `OrganicCaptureResult` menyimpan field `ByteArray` (`jpegBytes`, `dngBytes`) di dalam `domain.model.*` yang ditandai stable oleh `compose_compiler_config.conf`. Meski `equals`/`hashCode` sudah dioverride, elemen array tetap mutable dari luar. | Pertahankan `OrganicCaptureResult` hanya di pipeline capture/data dan jangan pernah diteruskan ke state Compose UI. |
| 04-03 | Medium | `PresetModels.kt:131-150,171-190` | Validation / NaN Safety | Berbeda dari `SimpleTweak.clamped()` (`PresetModels.kt:158-163`), `ColorGradeParams` dan `ResolvedShaderGrade` tidak memiliki guard `.isFinite()` atau batas rentang pada field `Float` (berisiko meneruskan `NaN`/`Infinity` atau nilai negatif ke uniform shader). | Tambahkan `.clamped()` atau validasi `init` berbasis `isFinite()` yang mengacu pada `GekkaConstants.Slider` sebelum konsumsi uniform shader. |
| 04-04 | Medium | `VideoRecordingModels.kt:3-17` | Validation / Bounds | `VideoRecordingConfig` (`width`, `height`, `fps`) dan `VideoTrimRequest` (`startMs`, `endMs`, `totalDurationMs`) tidak memiliki invarian `init` (dimensi/`fps <= 0`, timestamp negatif, atau `endMs <= startMs` dapat lolos). | Tambahkan invarian `require(...)` pada blok `init` atau factory constructor tervalidasi. |
| 04-05 | Low | `ThermalModels.kt:30,35` | Build / Dead Code (`01-01`) | `ThermalPolicyResolver.resolve` memakai `@Suppress("UNUSED_PARAMETER") isIdle: Boolean` (L35) dan `IDLE_TIMEOUT_MS` (L30) tidak terpakai di seluruh modul. | Hapus parameter mati `isIdle` dan `IDLE_TIMEOUT_MS` (atau implementasikan perilaku idle) daripada menekan warning. |
| 04-06 | Low | `CameraProfileModels.kt:19,22,34-38` | Compose Stability (`01-04`) | `DeviceCameraCapabilities` menyimpan `List<LensType>` dan `Set<ExtensionMode>` (jika disuplai `MutableList`/`MutableSet`, mutasi melanggar kontrak stabilitas Compose); `allAvailableLenses` mengalokasikan `Set` baru via `buildSet` di setiap pembacaan getter. | Pastikan salinan read-only saat konstruksi atau materialisasikan `allAvailableLenses` sebagai properti `val`/`lazy` bila sering dibaca UI. |
| 04-07 | Low | `CameraModels.kt:50-58,86-92`, `CameraProfileModels.kt:14-33` | Validation / Bounds | `SceneMetrics`, `ProOverrides`, dan `DeviceCameraCapabilities` belum memiliki validasi `isFinite()` / rentang batas pada parameter numerik kamera. | Validasi atau clamp di batas Camera2 dan UI sebelum diteruskan ke engine. |
| 04-08 | Low | `SettingsModels.kt:3,25` | Package Coupling | `SettingsModels.kt` (`domain.model`) mengimpor `domain.preset.BuiltInPresets` untuk nilai default `AppSettings.lastSelectedPresetId`. | Pindahkan konstanta ID default ke `GekkaConstants` atau injeksikan default pada layer repository. |
| 04-09 | Low | `GekkaConstants.kt:1-182` | Build / SRP (`01-03`) | Berada tepat di atas ambang `~180 LOC` (182 LOC) karena menampung konstanta Brand, Storage, Device, Slider, Lut, OpticalFx, SmartHint, SignatureFrame, dan ShaderUniforms. | Pisahkan `ShaderUniforms`/`SignatureFrame` jika ada penambahan konstanta baru. |

## 3. Baseline Terverifikasi Baik
- Kemurnian `:domain`: **0** import `android.*`/`androidx.*`, **0** field `var` mutable, dan **0** `ForbiddenComment`.
- `OrganicCaptureResult` (`CameraModels.kt:103-117`) mengoverride `equals`/`hashCode` menggunakan `contentEquals`/`contentHashCode`.
- `PhotoCropTransform` (`PhotoCropTransform.kt:33-39,90-125`) menjaga `straightenDegrees.isFinite()`, dimensi `> 0`, wrap `quarterTurns` aman dari `Int.MIN_VALUE`, dan `coerceIn` batas crop.
- `SimpleTweak.clamped()` (`PresetModels.kt:158-163`) menjaga `isFinite()` dan rentang 4 slider.

## 4. Rekomendasi Library `:domain` (Acuan Hardening)
- **Opsional — `kotlinx-collections-immutable` (`0.5.2`)**: dapat ditambahkan ke `:domain` (pure JVM, sudah tersedia di `libs.versions.toml`) untuk menjamin imutabilitas tipe koleksi pada `DeviceCameraCapabilities` (`04-06`), atau pertahankan salinan defensif `toList()`/`toSet()` + `.toImmutableList()` di `:app`.
- **Guardrail `:domain` (Tidak Ditambahkan)**: Arrow-kt, `kotlinx-datetime` (JVM 17/`minSdk 31` sudah native `java.time`), anotasi Compose Runtime (tetap gunakan `app/compose_compiler_config.conf`), serta Hilt/KSP (pertahankan `javax.inject`).

## 5. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
