# Mode Edit Gallery — Pemetaan & Bedah Komponen UI (Noctis)

> **Aturan Eksekusi**: Dokumen ini memisahkan seluruh antarmuka **Mode Edit Gallery** menjadi **7 komponen atomik (`E1`–`E7`)** agar kita bedah, sepakati, dan eksekusi **1 komponen per putaran** (desain disepakati -> implementasi -> build/lint 0 warning -> commit -> verifikasi di S25U).
> **Aesthetic Guardrail**: Dark Leica / Hasselblad (AMOLED `#000000`, Warm Amber `#E5A93B`, flat, 0 AI-card, 0 stacked ripple, spring recoil + micro-haptic, Bahasa Indonesia kasual tanpa jargon).

---

> **Baseline Aktif (Stage 0)**: Seluruh komponen kontrol editor (`EditorTopBar`, `EditorControlDock`) di-hide sementara dan foto di `EditorPhotoCanvas` tampil **full-bleed ukuran asli (0dp padding, 1:1 dengan Preview)** agar setiap komponen (`E1`–`E7`) dapat dibedah dan dimasukkan kembali satu per satu.

## Ringkasan Peta Komponen Mode Edit (`E1`–`E7`)

| ID | Komponen UI | File | Status | Ringkasan Peran |
| :-: | :--- | :--- | :--- | :--- |
| **E1** | **`EditorTopBar`** | `ui/editor/components/EditorTopBar.kt` | `[LEGACY]` | Header atas: keluar/batal, picker foto lain, status/hint atau reset, dan tombol `Simpan` |
| **E2** | **`EditorPhotoCanvas`** | `ui/editor/components/EditorPhotoCanvas.kt` | `[LEGACY]` | Area foto live preview, gestur zoom/pan, tahan-untuk-bandingkan `ASLI`, & state loading |
| **E3** | **`EditorControlDock` (Shell + 3-Tab Bar)** | `ui/editor/components/EditorControlDock.kt` | `[PERLU BEDAH]` | Wadah dock bawah, transisi & tinggi antar pane, serta bar 3 tab (`Preset · Atur · Efek`) |
| **E4** | **`EditorPresetPane` (Tab `Preset`)** | `ui/editor/components/EditorPresetPane.kt` | `[PERLU BEDAH]` | Tagline preset, tab kategori, carousel swatch preset, & slider `Kekuatan` (`0–100%`) |
| **E5** | **`EditorAdjustPane` (Tab `Atur`)** | `ui/editor/components/EditorAdjustPane.kt` | `[PERLU BEDAH]` | Header aksi (`Reset` / `Simpan Preset`) + 3 slider bipolar (`Terang`, `Hangat`, `Tajam`) |
| **E6** | **`EditorEffectsPane` (Tab `Efek`)** | `ui/editor/components/EditorEffectsPane.kt` | `[PERLU BEDAH]` | Kontrol `Grain` · `Glow` · `Tanggal`, pemilih `Frame Signature`, & aksi `Impor .cube` |
| **E7** | **Dialog & Feedback Editor** | `GalleryEditorScreen.kt`, `SaveCustomPresetDialog.kt` | `[PERLU BEDAH]` | Dialog `Simpan Preset`, proteksi `Batal` saat ada edit (unsaved guard), & banner status |

---

## Bedah Detail per Komponen

### E1. `EditorTopBar` (`EditorTopBar.kt`) — `[LEGACY]`
- **Kondisi Saat Ini**:
  - Baris 4 elemen: `Batal` (kiri, masih pakai `ripple`), `IconButton` Gallery Picker (`PhotoLibrary`, masih default Material ripple), teks hint tengah (`"Tahan foto untuk lihat asli"` / `"Pilih preset untuk edit ulang"`), dan `Simpan` Warm Amber (kanan, masih pakai `ripple` + `CircularProgressIndicator` saat export).
- **Hal yang Perlu Dibedah**:
  1. **Ikon Gallery Picker (`PhotoLibrary`)**: Perlu tetap ada di Mode Edit atau dihapus saja (karena sudah ada di `GalleryPreviewTopBar`) supaya header super bersih ala Leica (`Batal` · tengah · `Simpan`)?
  2. **Area Tengah**: Tetap teks hint, atau ganti dengan **tombol ikon `Bandingkan` (Before/After)** / **nama preset aktif** / **tombol `Reset Semua`** yang muncul hanya saat ada edit?
  3. **Gaya Tombol**: Hapus seluruh Material ripple -> ganti spring press recoil + opacity press + micro-haptic (100% seragam dengan `CameraTopBar` & `GalleryPreviewTopBar`).
- **Keputusan**: `[PENDING]`

---

### E2. `EditorPhotoCanvas` (`EditorPhotoCanvas.kt`) — `[LEGACY]`
- **Kondisi Saat Ini**:
  - Hanya menampilkan `Image(ContentScale.Fit)` dengan padding `16.dp` di sekelilingnya + `detectTapGestures(onPress)` untuk tahan-bandingkan `ASLI` + badge teks `ASLI` Amber di atas tengah.
  - **Belum ada** pinch-to-zoom, pan saat zoomed, maupun double-tap zoom.
- **Hal yang Perlu Dibedah**:
  1. **Gestur Zoom vs Bandingkan `ASLI`**:
     - Pinch `1×–4×`, pan 1 jari saat zoomed, double-tap `1× ↔ 2.2×` (spring 120Hz).
     - Agar tahan-untuk-`ASLI` tidak bentrok dengan pinch/pan/double-tap: gunakan `onLongPress` / hold dengan toleransi gerak (`touchSlop`) atau tahan saat tidak drag, plus tombol/indikator `ASLI` yang tetap terlihat saat zoomed?
  2. **Padding & Framing Kanvas**: Padding `16.dp` saat ini mengecilkan foto — apakah lebih elegan rapat (`horizontal = 0..8.dp`, `vertical = 4.dp`) agar foto terlihat sebesar mungkin?
  3. **Back saat Zoomed di Mode Edit**: Konsisten dengan Preview (Back reset zoom `1×` dulu sebelum keluar dari Mode Edit)?
- **Keputusan**: `[PENDING]`

---

### E3. `EditorControlDock` — Shell & Bottom 3-Tab Bar (`EditorControlDock.kt`) — `[PERLU BEDAH]`
- **Kondisi Saat Ini (Commit `95d6fba`)**:
  - Container `minHeight = 222.dp` + hairline `White 8%` + bar 3 tab `54.dp` (`Preset` · `Atur` · `Efek`) dengan ikon + teks horizontal, LED Amber `18×2dp`, dan titik Amber kecil jika tab tidak aktif memiliki override.
- **Hal yang Perlu Dibedah**:
  1. **Proporsi Tinggi Dock vs Foto**: Apakah tinggi `222.dp + 54.dp` (`~276.dp`) sudah pas di S25U, atau terasa terlalu tinggi/pendek?
  2. **Susunan Tab Bawah**: Lebih bersih **ikon + teks sejajar horizontal** (saat ini), **teks saja** (ultra-minimal ala Leica/Darkroom), atau **ikon di atas teks** (ala One UI 7 / Apple Photos)?
  3. **Posisi Tab**: Tab utama tetap di **paling bawah** (jempol paling dekat, di atas navigation bar) atau di **atas kontrol**?
- **Keputusan**: `[PENDING]`

---

### E4. `EditorPresetPane` — Tab 1: `Preset` (`EditorPresetPane.kt`) — `[PERLU BEDAH]`
- **Kondisi Saat Ini (Commit `95d6fba`)**:
  - Urutan vertikal: Tagline 2 baris (`34dp`) -> `PresetTabRow` (`★ Pilihan · Analog · 2000-an · Modern · Kustom`) -> `PresetCarousel` swatch `96dp` -> `NoctisExpressiveSlider` (`Kekuatan 0–100%`).
- **Hal yang Perlu Dibedah**:
  1. **Urutan & Kepadatan**: Apakah urutan 4 baris ini sudah nyaman di jempol, atau tagline sebaiknya lebih ringkas / opsional agar foto lebih besar?
  2. **Status Awal Saat Masuk Mode Edit**: Saat user baru klik `Edit` pada foto, foto tampil asli (`hasAppliedEdit = false`), tapi `activePreset` di carousel sudah menyorot preset default. Apakah perlu opsi/kartu **`Asli`** di paling kiri atau perilaku klik preset untuk mulai apply sudah pas?
  3. **Slider `Kekuatan`**: Perlu tampil selalu di bawah carousel, atau hanya aktif setelah preset dipilih?
- **Keputusan**: `[PENDING]`

---

### E5. `EditorAdjustPane` — Tab 2: `Atur` (`EditorAdjustPane.kt`) — `[PERLU BEDAH]`
- **Kondisi Saat Ini (Commit `95d6fba`)**:
  - Header `34dp` (hint `"Geser untuk menyempurnakan"` atau nama preset + `Reset` & `Simpan Preset` saat diubah) + 3 slider bipolar `NoctisExpressiveSlider` (`Terang / Gelap`, `Hangat / Dingin`, `Tajam / Lembut`).
- **Hal yang Perlu Dibedah**:
  1. **Layout 3 Slider sekaligus vs Selector-1-Slider** (ala One UI 7 / Apple Photos: deretan ikon parameter + 1 slider presisi di bawah):
     - **Opsi A (3 slider langsung terlihat)**: 0 tap tambahan, semua langsung kelihatan & bisa digeser cepat, tapi lebih tinggi secara vertikal.
     - **Opsi B (Ikon parameter + 1 slider aktif)**: Kanvas foto jauh lebih lega & konsisten ala Leica/Apple Photos, mudah ditambah parameter di masa depan (mis. Kontras/Vignette) tanpa bikin dock membengkak.
  2. **Posisi `Simpan Preset`**: Sudah pas di header `Atur`, atau lebih intuitif sebagai aksi global?
- **Keputusan**: `[PENDING]`

---

### E6. `EditorEffectsPane` — Tab 3: `Efek` (`EditorEffectsPane.kt`) — `[PERLU BEDAH]`
- **Kondisi Saat Ini (Commit `95d6fba`)**:
  - Row 1: 3 tile hardware flat (`Grain: Mati/Halus/Kasar` · `Glow: Mati/Aktif` · `Tanggal: Mati/Aktif`) dengan LED Amber.
  - Row 2: `Frame Signature` 3-segmen sliding pill (`Mati · Putih · Hitam`).
  - Row 3: Baris hairline `Impor Filter (.cube)`.
- **Hal yang Perlu Dibedah**:
  1. **Penempatan `Impor Filter (.cube)`**: Apakah cocok di tab `Efek`, atau lebih logis dipindah ke tab `Preset` (mis. tombol kecil di ujung kanan `PresetTabRow` / tab `Kustom`) karena `.cube` menghasilkan Preset baru?
  2. **Tampilan 3 Tile FX (`Grain · Glow · Tanggal`)**: Apakah background `White 3%` saat non-aktif sudah cukup flat atau lebih bersih transparan `0%` (identik dengan `QuickControlTray` kamera)?
  3. **Frame Signature**: Segmented bar `Mati · Putih · Hitam` sudah pas, atau ingin preview proporsi border lebih minimalis?
- **Keputusan**: `[PENDING]`

---

### E7. Dialog & Feedback Editor (`GalleryEditorScreen.kt`, `SaveCustomPresetDialog.kt`) — `[PERLU BEDAH]`
- **Kondisi Saat Ini**:
  - `SaveCustomPresetDialog` sudah pakai `NoctisEditorialDialog` + auto-suggest nama preset.
  - Menekan `Batal` atau System Back saat `hasAppliedEdit == true` langsung keluar ke Preview **tanpa konfirmasi** (edit hilang seketika jika kepencet).
  - Setelah `Simpan` sukses, muncul `FeedbackBanner` `"Foto baru tersimpan di DCIM/Noctis"` dan tetap di Mode Edit (tidak otomatis keluar).
- **Hal yang Perlu Dibedah**:
  1. **Konfirmasi `Buang Perubahan?`**: Perlu munculkan `NoctisEditorialDialog` saat tekan `Batal`/Back jika `hasAppliedEdit == true`, atau tetap langsung keluar tanpa dialog?
  2. **Alur Setelah `Simpan` Sukses**: Tetap di Mode Edit, atau otomatis kembali ke Gallery Preview langsung menyorot foto baru hasil simpan?
- **Keputusan**: `[PENDING]`
