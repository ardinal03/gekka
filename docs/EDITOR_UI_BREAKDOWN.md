# Mode Edit Gallery — Pemetaan & Status Final Komponen UI (Noctis)

> **Status**: **100% SELESAI & DIVERIFIKASI DI S25 ULTRA** (`EditorActivity` terpisah, full edge-to-edge AMOLED `#000000`, Dark Leica / Hasselblad flat, 0 AI-card, 0 stacked ripple).

| ID | Komponen UI | File | Status | Keputusan Final |
| :-: | :--- | :--- | :--- | :--- |
| **E0** | **Activity & Edge-to-Edge** | `EditorActivity.kt`, `PhotoEditorScreen.kt`, `AndroidManifest.xml`, `themes.xml` | `[DONE]` | Dipisah ke `EditorActivity` opaque `#000000` dengan 1-shot RAM seed bitmap, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, & `enableOnBackInvokedCallback="false"` (fix crash Android 17 `BackProgressAnimator`). |
| **E1** | **`EditorTopBar`** | `ui/editor/components/EditorTopBar.kt` | `[DONE]` | Kiri hanya **`Undo` (`↶`) & `Redo` (`↷`)** (stack 30 snapshot); kanan **`Kembalikan` · `Simpan` (Warm Amber) · `⋮`** dropdown obsidian (`Simpan Preset`, `Impor Filter (.cube)`, `Keluar Edit`), ripple-free spring recoil. |
| **E2** | **`EditorPhotoCanvas`** | `ui/editor/components/EditorPhotoCanvas.kt` | `[DONE]` | Full-size edge-to-edge (`0dp` padding), split-wipe interaktif 120Hz mengikuti jari (**kiri `ASLI`** \| **kanan `EDIT`**, border Signature Frame tetap utuh di kedua sisi), Pinch-Zoom (`1×–4×`), Pan 1 jari, Double-Tap (`1× ↔ 2.2×`), & Back reset `1×`. |
| **E3** | **`EditorBottomTabBar`** | `ui/editor/components/EditorControlDock.kt` | `[DONE]` | Default tertutup (`activeToolTab = null`) agar foto terbuka penuh; tap tab untuk buka/tutup, LED Amber `18×2dp` + titik indikator override di tab non-aktif. |
| **E4** | **`EditorPresetPane`** | `ui/editor/components/EditorPresetPane.kt` | `[DONE]` | Paritas penuh `LookDrawer`: tagline crossfade, `PresetTabRow`, color-swatch `PresetCarousel`, & `NoctisExpressiveSlider` (`Kekuatan 0–100%`). |
| **E5** | **`EditorAdjustPane`** | `ui/editor/components/EditorAdjustPane.kt` | `[DONE]` | Dark Leica Hardware Strip 2 baris (seragam `HiddenProBar`/`QuickControlTray`): 3 tile (`Terang · Hangat · Tajam` + angka tabular + LED/dot Amber) + 1 slider bipolar `NoctisExpressiveSlider` diapit angka kiri (`42dp`) & reset per-parameter kanan (`36dp`). |
| **E6** | **`EditorEffectsPane`** | `ui/editor/components/EditorEffectsPane.kt` | `[DONE]` | 2 baris ringkas sejajar `Atur`: 3 tile hardware (`Grain · Glow · Tanggal`) + 3-segmen sliding pill `Frame Signature` (`Mati · Putih · Hitam`). |
| **E7** | **Proteksi Keluar & Simpan** | `PhotoEditorScreen.kt`, `EditorActivity.kt`, `GalleryEditorScreen.kt` | `[DONE]` | Dialog `Buang Perubahan?` saat keluar dengan edit belum disimpan; setelah `Simpan` sukses otomatis kembali ke Gallery Preview langsung menyorot foto baru hasil edit. |
