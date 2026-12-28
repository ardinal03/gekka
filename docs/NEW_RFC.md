> **[CONSOLIDATED / ARCHIVED — 2026-12-28]**: Proposal v3 ini telah dikonsolidasikan sepenuhnya ke **[NOCTIS_CAMERA_SPEC.md](./NOCTIS_CAMERA_SPEC.md)** (v3 Final Master Spec).

# RFC / Proposal Pengembangan: Vintage & Character Camera Rebuild (Samsung S25 Ultra)

> **Status:** Draft Proposal v3 (Target Audiens: Non-Technical / Point-and-Shoot Users)  
> **Target Perangkat:** Samsung Galaxy S25 Ultra (Android)  
> **Filosofi Produk:** *"Pro Engine, Point-and-Shoot Simplicity"* — Seluruh rekayasa *color science*, bypass ISP Samsung, dan simulasi optik bekerja otomatis di balik layar; pengguna awam cukup memilih *vibe* dan menekan *shutter* untuk mendapatkan hasil sekelas fotografer pro.

---

## 1. Instruksi Konsolidasi untuk AI (AGY)

Saat menggabungkan dokumen ini dengan spesifikasi *existing* di repo:
1. **Pertahankan** kontrak API, struktur folder, dan keputusan *stack* yang sudah berjalan di codebase *existing*.
2. **Prioritaskan Kesederhanaan UI (Zero-Jargon):** Sembunyikan istilah teknis kamera (*ISO, Shutter Speed, Histogram, Zebras, Focus Peaking, DNG, Diagnostics*) dari layar utama; pindahkan ke menu *Settings > Advanced / Lab*.
3. **Adopsi** taksonomi 17 preset (3 tab: *Analog*, *2000s CCD*, *Modern*) lengkap dengan **1-line situation hint** agar pengguna awam langsung paham kapan memakainya.
4. **Pisahkan** *Color LUT* dari *Optical FX toggles* sederhana (*Texur/Grain*, *Glow*, *Date Stamp*) dengan nilai default yang sudah dikurasi per preset.
5. **Tandai** bagian yang belum terverifikasi di codebase sebagai `[TBD - Verify Against Existing Code]`.

---

## 2. Gap Analysis Singkat (Existing vs Usulan v3)

| Aspek | Kondisi Existing | Usulan Improvement (v3 — Beginner-Friendly Pro) |
| :--- | :--- | :--- |
| **Target Pengalaman** | Preset berbasis lokasi (*Cafe, Natural*) terasa seperti filter | *Point-and-shoot* rasa kamera pro: otomatis tanpa perlu paham teori kamera |
| **Bahasa Antarmuka** | Istilah teknis / nama tempat | Bahasa visual & situasi (*Hangat/Dingin*, *Terang/Gelap*, *1-line hint* per preset) |
| **Kurasi Awal** | Semua preset ditumpuk sama rata | **Starred / Daily Picks** (4–5 preset paling aman di depan) + 3 tab lengkap |
| **Efek Optik** | Menyatu kaku atau terlalu rumit | 3 *toggle* sederhana (*Grain*, *Glow*, *Date Stamp*) dengan *auto-preset pairing* |
| **Label Lensa** | Angka zoom mentah atau *mm* saja | Kombinasi jarak + fungsi (`Wide`, `Normal`, `Street 35mm`, `Portrait 67mm`) |
| **Mesin & Kecepatan** | Risiko beda *preview* vs hasil jadi | Otomatis *anti-oversharpening*, sRGB, **Background Develop**, & opsi DNG tersembunyi |

---

## 3. Core Product & UX Improvements (Fokus Pengguna Awam)

### 3.1 Zero-Jargon UI & Panduan Instan
* **1-Line Situation Hint:** Setiap preset menampilkan deskripsi singkat 1 baris di bawah namanya saat dipilih (contoh: *"Cocok untuk sore hari & foto orang"*, *"Terbaik untuk malam & lampu kota"*).
* **Kontrol Manusiawi:**
  * Pengatur eksposur memakai ikon **Matahari** (*Terang / Gelap*), bukan angka teknis `-0.3 EV` di layar utama.
  * Pengatur *white balance* memakai ikon **Hangat / Dingin**, bukan angka `Kelvin`.
* **Auto-Pairing & Smart Prompt:**
  * Memilih preset tertentu otomatis menyarankan efek pendukungnya (misal: *Editorial Matte* otomatis menyalakan *Soft Glow* tipis; *Party Flash* memunculkan tombol pintas *"Nyalakan Flash?"*).
* **Starred / Daily Picks:** Menampilkan 4–5 preset paling serbaguna di baris pertama agar pengguna baru tidak bingung memilih dari 17 opsi.
* **Layar Utama Bersih:** Sembunyikan *Histogram, Zebras, Focus Peaking, DNG Backup,* dan *Diagnostics (CPU vs GPU)* di `Settings > Advanced / Lab` `[TBD]`.

### 3.2 Arsitektur Pemrosesan Modular
* **Color Engine (3D LUT `.cube`):** Mengatur kurva kontras dan *color grading* sinematik/vintage tanpa campur tangan pengguna.
* **Optical FX Layer (3 Toggle Sederhana):**
  * `Grain` (Tekstur Film): `OFF` | `Halus` | `Kasar`
  * `Glow` (Pendar Cahaya): `OFF` | `ON`
  * `Date Stamp` (Tanggal Retro): `OFF` | `ON` (otomatis mengikuti orientasi foto *portrait/landscape*)

### 3.3 Otomatisasi "Pro Look" di Balik Layar (S25 Ultra)
Seluruh optimasi berikut berjalan **otomatis tanpa perlu diatur pengguna**:
* **Anti-Oversharpening & Natural Exposure:** Menonaktifkan *edge sharpening* agresif bawaan ISP dan menerapkan bias eksposur sedikit lebih dalam (sekitar `-0.3 EV`) agar foto berdimensi dan tidak *flat*.
* **WYSIWYG & Konsistensi Warna sRGB:** Hasil foto yang tersimpan sama persis dengan *live preview* dan menggunakan profil warna **sRGB** agar tetap terlihat bagus saat diunggah ke Instagram/WhatsApp.
* **Background Develop:** Proses render LUT & efek berjalan di *background queue* agar pengguna bisa terus memotret tanpa menunggu *loading*.
* **Resolusi Optimal (~12MP):** Menjaga *shutter* instan dan mencegah HP panas saat dipakai jalan-jalan.
* **Opsi Lanjutan (Hidden in Settings):** Toggle simpan **DNG (RAW)** dan menu **Diagnostics (CPU vs GPU)** untuk pengujian internal `[TBD - Verify Against Existing Code]`.

### 3.4 Lensa & Framing yang Intuitif
* **Label Lensa Ramah Pemula:**
  * `0.6x` $\rightarrow$ **Wide** *(Pemandangan)*
  * `1x` $\rightarrow$ **Normal** *(Harian)*
  * `1.5x` $\rightarrow$ **Street** *(35mm — Kafe & Jalanan)*
  * `3x` $\rightarrow$ **Portrait** *(67mm — Foto Orang)*
  * `5x` $\rightarrow$ **Zoom** *(115mm — Jarak Jauh)*
* **Rasio Foto Klasik:** Tombol cepat `4:3` (default digicam/klasik), `3:2` (film), `1:1` (kotak), `16:9` (sinematik).
* **Ergonomi Satu Tangan:** Semua tombol utama di area jempol bawah + dukungan tombol volume sebagai *shutter* fisik + *idle FPS throttling* untuk hemat baterai.

---

## 4. Katalog 17 Preset Rekomendasi (Dengan Panduan Pemula)

### Tab 1: ANALOG (Nuansa Film Klasik)
1. **Gold 200** ⭐ — *"Hangat keemasan; paling aman untuk sore hari & foto orang."*
2. **Superia 400** — *"Warna segar & kontras; cocok untuk jalanan & cuaca mendung."*
3. **Cine 800T** ⭐ — *"Nuansa film malam; memunculkan pendar merah pada lampu kota."*
4. **Koda 64** — *"Warna klasik & tegas; pas untuk bangunan & cahaya matahari terik."*
5. **Velvia 50** — *"Warna sangat hidup & dramatis; ideal untuk pemandangan alam & langit."*
6. **HP5 400 (B&W)** — *"Hitam putih klasik yang lembut; bagus untuk ekspresi & candid."*
7. **Tri-X 400 (B&W)** — *"Hitam putih tegas & dramatis; cocok untuk permainan bayangan."*

### Tab 2: 2000s CCD (Kamera Saku Jadul)
8. **Cyber 2004** ⭐ — *"Vibe kamera digital awal 2000-an; pas untuk hangout bareng teman."*
9. **FinePix Chrome** — *"Warna retro cerah & unik; cocok untuk kafe & objek warna-warni."*
10. **DV Cam 2001** — *"Nuansa rekaman camcorder lama; santai & nostalgik."*
11. **DSLR Classic** — *"Warna natural kamera profesional era 2000-an; pas untuk foto portrait."*
12. **Party Flash** — *"Efek kamera saku dengan flash malam hari (nyalakan flash)."*

### Tab 3: MODERN (Sinematik & Bersih)
13. **Cinema 2383** ⭐ — *"Tampilan ala film layar lebar; warna kulit tetap bersih & natural."*
14. **Docu Neutral** ⭐ — *"Warna jujur & rapi tanpa berlebihan; cocok untuk travel & makanan."*
15. **Editorial Matte** — *"Lembut ala majalah modern; pas untuk outfit & interior."*
16. **Neon Night** — *"Sentuhan biru-ungu modern untuk suasana kota di malam hari."*
17. **Leica Mono (B&W)** — *"Hitam putih bersih & tajam; cocok untuk arsitektur & minimalis."*

*(Catatan: Preset bertanda ⭐ masuk ke daftar default **Daily Picks / Starred** saat pertama kali aplikasi dibuka.)*

---

## 5. Checklist Validasi Saat Konsolidasi di AGY
- [ ] Layar utama bebas dari jargon teknis; fitur pro tersembunyi rapi di `Settings > Advanced / Lab`.
- [ ] Setiap preset menampilkan *1-line situation hint* dan 5 preset ⭐ muncul di *Daily Picks*.
- [ ] *Preview* vs *capture* konsisten (WYSIWYG), output sRGB, dan berjalan via **Background Develop**.
- [ ] *Date Stamp* mengikuti orientasi foto dan *Grain* ter-scale sesuai rasio/crop.