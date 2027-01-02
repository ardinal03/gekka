# Audit Slice 05: `:domain` Util (`domain.util`)

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `domain/src/main/kotlin/com/aex/gekka/domain/util` (1 file, 20 LOC: `SafeCatch.kt`)
- **Acuan Phase 0**:
  - `01-03`: rule Detekt `TooGenericExceptionCaught` dan pencegahan error swallowing.
  - Structured concurrency & `CancellationException` safety.

## 2. Daftar Temuan

| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 05-01 | High | `SafeCatch.kt:15-20` | Concurrency / Error Handling (`01-03`) | `runSuspendCatching` menangkap `t: Throwable` alih-alih `Exception`, sehingga `Error` fatal JVM (`OutOfMemoryError`, `StackOverflowError`, `VirtualMachineError`) ikut ditelan menjadi `Result.failure(t)` dan berisiko merusak state pipeline bitmap/GLES/Camera2. | Lempar ulang `Error` (`if (t is Error) throw t`) atau persempit `catch (e: Exception)` (sertakan `@Suppress` + alasan eksplisit jika rule Detekt `TooGenericExceptionCaught` diaktifkan). |
| 05-02 | Low | `SafeCatch.kt:15` | Concurrency / Cancellation | `block: () -> T` bukan `suspend`, dan `TimeoutCancellationException` (turunan `CancellationException`) dari `withTimeout` di luar/dalam akan dilempar ulang oleh `rethrowIfCancellation()` alih-alih dikembalikan sebagai `Result.failure`. | Dokumentasikan semantik propagasi `TimeoutCancellationException` secara eksplisit bagi pemanggil `runSuspendCatching`. |

## 3. Baseline Terverifikasi Baik
- `Throwable.rethrowIfCancellation()` (`SafeCatch.kt:8-10`) melempar ulang `kotlinx.coroutines.CancellationException` sehingga pembatalan terstruktur coroutine tetap terjaga.
- Nol import `android.*`/`androidx.*`, 20 LOC (memenuhi SRP).

## 4. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
