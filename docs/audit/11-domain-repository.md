# Audit Slice 11: `:domain` Repository (`domain.repository`)

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `domain/src/main/kotlin/com/aex/gekka/domain/repository` (4 file, 223 LOC: `CameraGateway.kt`, `MediaRepository.kt`, `PresetRepository.kt`, `VideoRecorderGateway.kt`)
- **Acuan Phase 0**:
  - `01-01`, `01-03`: kontrak bersih, kemurnian `:domain` tanpa I/O atau dependensi platform, serta disiplin `suspend`/dispatcher.

## 2. Daftar Temuan

| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 11-01 | High | `CameraGateway.kt:42-48,59`, `MediaRepository.kt:32-50`, `PresetRepository.kt:29-35`, `VideoRecorderGateway.kt:17` | Contract Purity / Silent Bug Risk | Implementasi default pada interface bersifat optimis atau lossy: (1) `CameraGateway.canLockAeAf() = true` (L42), `lockAeAf(...) = triggerTapToFocus(...)` (L43-48) memalsukan AE/AF lock; `releaseSession(token) = release()` (L59) mengabaikan token dan dapat menutup sesi kamera baru. (2) `MediaRepository.hasEnoughStorageBytes() = true` (L50) menonaktifkan proteksi low-storage bila tidak dioverride. (3) `saveCapturedJpegWithAspect` default (L32-48) membuang argumen `fullAspectOverride`, `mirrorHorizontal`, `saveOriginalCopy`. (4) `PresetRepository.saveCustomPresetWithFx` default membuang `defaultOpticalFx`. (5) `VideoRecorderGateway.supportedVideoQualities() = VideoQualityOption.entries` mengiklankan kualitas yang mungkin tidak didukung. | Hapus implementasi default legacy/lossy setelah seluruh implementasi (`:data`, `:engine`, fakes) lengkap, atau fail-closed (`canLockAeAf() = false`, `hasEnoughStorageBytes = false`). |
| 11-02 | Medium | `PresetRepository.kt:11,20-41`, `MediaRepository.kt:50,52,81-83`, `VideoRecorderGateway.kt:19-28` | Purity / Dispatcher & IO | (1) `PresetRepository.importCubeLutAsPreset` membocorkan `java.io.InputStream` ke kontrak `:domain` dan bersama `saveCustomPreset*`, `renameCustomPreset`, `deleteCustomPreset`, `loadLut` bersifat non-`suspend` meski melakukan disk/fsync IO. (2) `MediaRepository` (`hasEnoughStorageBytes`, `cleanupStalePendingMedia`, `createPendingVideoUri`, `commitPendingVideo`, `discardPendingVideo`) dan `VideoRecorderGateway` (`start/pause/resume/stopRecording`) adalah operasi IPC/disk sinkron non-`suspend` yang rawan memblokir Main thread. | Jadikan operasi IO pada repository/gateway sebagai `suspend` (atau wajibkan eksekusi background via `@IoDispatcher` di use case) dan abstraksikan sumber stream LUT atau dokumentasikan kepemilikan penutupan stream. |
| 11-03 | Medium | `VideoRecorderGateway.kt:27`, `CameraGateway.kt:53-58` | Error Semantics | `VideoRecorderGateway.stopRecording()` mengembalikan `Pair<MediaUri?, Boolean>` (tuple ambigu yang menghilangkan alasan gagal), dan `CameraGateway.captureJpegBytes()` / `captureOrganicPhoto()` mereduksi semua kegagalan (izin, disconnect, timeout) menjadi `null`. | Ganti `Pair<MediaUri?, Boolean>` dengan tipe hasil eksplisit (`StopRecordingResult`) dan sediakan model hasil/error yang jelas untuk capture. |
| 11-04 | Low | `CameraGateway.kt:25-41`, `MediaRepository.kt:17` | Parameter Bounds | `setZoomRatio(Float)`, `setExposureOffset(Int)`, `triggerTapToFocus(Float, Float)` (overload 2-arg dan 4-arg redundan), serta `listRecentPhotos(limit: Int = 60)` belum mendokumentasikan/menjaga rentang domain parameter (`0f..1f`, `limit >= 1`). | Konsolidasikan overload `triggerTapToFocus` yang redundan dan dokumentasikan/validasi invarian rentang parameter. |

## 3. Baseline Terverifikasi Baik
- Batas kemurnian `:domain` terjaga: **0** import Android (`android.*`, `Uri`, `Bitmap`, `Context`) di seluruh 4 interface repository/gateway; `MediaUri` digunakan konsisten sebagai abstraksi URI.

## 4. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
