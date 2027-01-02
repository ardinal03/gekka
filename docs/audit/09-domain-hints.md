# Audit Slice 09: `:domain` Hints (`domain.hints`)

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `domain/src/main/kotlin/com/aex/gekka/domain/hints` (1 file, 253 LOC: `SmartHintEvaluator.kt`)
- **Acuan Phase 0**:
  - `01-03`: kepatuhan SRP (`<= ~180 LOC` per file).
  - `01-04`: `domain.hints.*` tidak tercantum di `app/compose_compiler_config.conf`.

## 2. Daftar Temuan

| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 09-01 | Medium | `SmartHintEvaluator.kt:1-253` | Build / SRP (`01-03`) | File berukuran 253 LOC (`> ~180 LOC`), menggabungkan state machine dwell/cooldown/dismissal (`evaluate`, `dismiss`, `resetSession`) dengan 7 aturan heuristik scene (`detectCandidate`). | Ekstrak fungsi stateless `detectCandidate` ke file `SmartHintRules.kt` (~130 LOC) sehingga `SmartHintEvaluator` fokus pada state sesi (~110 LOC). |
| 09-02 | Medium | `SmartHintEvaluator.kt:18-33` | Compose Stability (`01-04`) | `domain.hints.*` berada di luar `compose_compiler_config.conf` dan `SmartHintEvaluator` menyimpan field `var` serta `mutableSetOf`/`mutableMapOf`. | Pastikan hanya `SmartHint?` (`domain.model.*`) yang masuk ke state Compose UI dan jangan pernah meneruskan `SmartHintEvaluator` ke Composable. |
| 09-03 | Medium | `SmartHintEvaluator.kt:21-25,30-33` | Concurrency / DI State Scoping | `@Inject constructor()` bersifat unscoped meski menyimpan state sesi (`dismissedHintIds`, `lastEmittedMs`). Injeksi terpisah (mis. di `CameraViewModel` dan `CameraPresetController`) menghasilkan instance evaluator berbeda dengan cooldown/dismissal yang tidak sinkron. | Bagikan satu instance `EvaluateSmartHintUseCase` / `SmartHintEvaluator` per sesi kamera (atau scope yang sesuai) agar status dismissal/cooldown konsisten. |
| 09-04 | Low | `SmartHintEvaluator.kt:26-27,64-75,80-101` | Validation / Edge Cases | (1) Saat `dwellMs == 0L`, `evaluate` mengembalikan `null` pada frame cocok pertama (L64-68) sebelum memicu di panggilan kedua. (2) `dismiss` (L96-101) menambahkan string `hintId` ke `dismissedHintIds` tanpa batas. (3) `partyFlashPrompt` (L80-93) melewati cooldown `lastEmittedMs`. | Evaluasi `(nowMs - candidateFirstSeenMs) >= safeDwellMs` langsung setelah latching `candidateFirstSeenMs` bila emisi 0ms pada frame pertama diinginkan; batasi ukuran `dismissedHintIds` dan dokumentasikan kebijakan cooldown `partyFlashPrompt`. |

## 3. Baseline Terverifikasi Baik
- Seluruh method publik stateful (`evaluate`, `partyFlashPrompt`, `dismiss`, `resetSession`) dilindungi `@Synchronized` (`SmartHintEvaluator.kt:35,80,96,104`).
- Lompatan waktu mundur (`nowMs < lastEmitted`, `nowMs < candidateFirstSeenMs`) ditangani aman tanpa melewati cooldown/dwell.
- Perbandingan threshold `Float` di `detectCandidate` mengevaluasi `Float.NaN` menjadi `false` sehingga tidak memicu hint palsu.

## 4. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
