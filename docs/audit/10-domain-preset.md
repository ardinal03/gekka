# Audit Slice 10: `:domain` Preset (`domain.preset`)

## 1. Ringkasan Slice & Acuan Dependency Phase 0
- **Modul / Package**: `domain/src/main/kotlin/com/aex/gekka/domain/preset` (6 file, 853 LOC: `BuiltInPresets.kt`, `CubeLutParser.kt`, `DateStampFormatter.kt`, `LegacyPresetIdMigrator.kt`, `SignatureFrameLayout.kt`, `SliderMapper.kt`)
- **Acuan Phase 0**:
  - `01-03`: kepatuhan SRP (`<= ~180 LOC`).
  - `01-04`: `com.aex.gekka.domain.preset.*` ditandai stable secara menyeluruh oleh `app/compose_compiler_config.conf`.

## 2. Daftar Temuan

| ID | Severity | Lokasi | Kategori | Dampak | Rekomendasi Hardening / Integrasi Library |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 10-01 | High | `CubeLutParser.kt:51-68` | Security / DoS | `CubeLutParser.parse(InputStream)`, `parse(String)`, dan `parse(Sequence<String>)` tidak membatasi ukuran byte/karakter maupun jumlah baris (`LUT_3D_SIZE` hanya membatasi `rgbData` hingga `65^3`, tetapi jutaan baris `# comment` atau baris kosong sebelum `LUT_3D_SIZE` dapat memicu CPU/GC DoS atau OOM saat dipanggil langsung). | Terapkan batas `Lut.MAX_FILE_BYTES` pada entry point `InputStream`/`String` dan batas ketat `MAX_LINES` (mis. `65^3 + 1024`) di `parse(Sequence<String>)`. |
| 10-02 | Medium | `CubeLutParser.kt:79-83,104-110,157-166` | Security / Validation | (1) `TITLE` tidak dibatasi panjangnya maupun disanitasi dari karakter kontrol, dan duplikat header `TITLE`/`DOMAIN_MIN`/`DOMAIN_MAX` menimpa nilai sebelumnya alih-alih ditolak seperti duplikat `LUT_3D_SIZE` (L91). (2) `parseTriplet` hanya memeriksa `isFinite()` sehingga nilai ekstrem (mis. `±1e38f`) di `rgbData`/`DOMAIN_*` dapat menyebabkan overflow pada math LUT GLSL. | Tolak duplikat `TITLE`/`DOMAIN_MIN`/`DOMAIN_MAX`; sanitasi dan batasi panjang `TITLE` (mis. `<= 64`, hapus control chars); batasi rentang nilai `rgbData` dan `DOMAIN_*` yang valid (mis. `[-16f, 16f]`). |
| 10-03 | Medium | `CubeLutParser.kt:9-37` | Compose Stability (`01-04`) / Immutability | `CubeLutData` mengoverride `equals`/`hashCode` dengan benar (L21-36), tetapi mengekspos field array mutable mentah (`domainMin`, `domainMax`, `rgbData`) di dalam package `domain.preset.*` yang ditandai stable oleh Compose. Mutasi array dapat merusak cache LRU dan kontrak stabilitas UI. | Perlakukan array sebagai kepemilikan defensif (jangan diekspos ke Compose UI; sediakan accessor read-only atau `copyOf` di batas modul bila diperlukan). |
| 10-04 | Medium | `SignatureFrameLayout.kt:33-34,47,56-59,70,99,125` | Validation / Overflow | `photoWidth`/`photoHeight` tidak memiliki batas atas (berisiko `Int` overflow pada `safeW + sidePadding * 2` mendekati `Int.MAX_VALUE`). `deviceMarketingName` dan `presetName` hanya di-`.trim().uppercase(Locale.US)` tanpa batas panjang atau sanitasi newline/control characters. | Clamp dimensi maksimum (mis. `1..65536`) atau gunakan aritmatika aman overflow; hapus `\r`/`\n`/control chars dan batasi panjang string render. |
| 10-05 | Low | `BuiltInPresets.kt:1-389` | Build / SRP (`01-03`) | File berukuran 389 LOC (melebihi target `~180 LOC`); `findById(id)` (L384-387) belum melakukan `.trim()` pada input ID. | Pecah definisi preset per kategori bila batas `<= 180 LOC` diberlakukan ketat, dan tambahkan `.trim()` di `findById`. |
| 10-06 | Low | `CubeLutParser.kt:73,77` | Performance / DoS | `line.split(WHITESPACE_REGEX)` dipanggil dua kali per baris non-komentar (`rawTokens` di L73 dan `tokens` di L77), menggandakan alokasi `List`/`String` hingga 274.625 baris data. | Ekstrak token pertama tanpa full regex split sebelum mengecek `TITLE`, lalu split `effectiveLine` sekali saja. |

## 3. Baseline Terverifikasi Baik
- `SliderMapper.kt:35-110`: seluruh input `Float` dijaga dengan `isFinite()` (`finiteOr` / `safeClamp`) dan di-clamp sesuai batas `GekkaConstants.Slider`.
- `DateStampFormatter.kt:12-20`: menggunakan `GregorianCalendar` + `Locale.US` sehingga bebas bug kalender/digit lokalisasi.
- `CubeLutParser.kt:91-101,136-141`: menegakkan batas `LUT_3D_SIZE` (`2..65`), menolak 1D LUT & duplikat `LUT_3D_SIZE`, serta memvalidasi `domainMax[i] - domainMin[i] > 0f` dan finite.

## 4. Rencana Verifikasi
- Target gate setelah hardening: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full`
