# FotoLapor V3 — Template aesthetics + "Canva-like" customization: research, council review, decision

Tanggal: 2026-11-01 · Workspace: `C:\Users\jonatan\Documents\FotoLapor-overnight`
Status: **analisis + keputusan arsitektur UX**, belum ada perubahan kode. Semua angka di sini terukur dari kode/aset yang ada di repo ini.

---

## 1. Diagnosis: kenapa dokumen sekarang terasa "b aja"

Empat bukti keras, bukan opini.

### 1.1 Delapan template bawaan memakai satu kerangka yang sama

`app/src/main/java/com/fotolapor/poc/report/BuiltInTemplates.kt:36-42` membangun **setiap** template dari satu string JSON:

```
{"blocks":[<paragraf body untuk tiap section>{"type":"photoFlow","mode":"LIST","categoryIds":[...],"columns":1}],
 "metadataFields":["JUDUL","TANGGAL","PETUGAS","LOKASI","CATATAN"],
 "page":{"marginsPt":[36,36,36,42],"orientation":"PORTRAIT","size":"A4"}}
```

Yang berbeda antar template hanya **nama section** dan **kategori foto**. Margin, gaya teks, urutan blok, cara foto disajikan: identik. Jadi memang benar: delapan template itu satu template dengan delapan judul. Ini penyebab utama kesan "b aja", bukan warna.

### 1.2 Token visual terlalu ramping dan terlalu banyak warna teks

`app/src/main/java/com/fotolapor/poc/layout/LayoutCanvasStyles.kt`:

| Peran | Warna | Ukuran | Masalah |
|---|---|---|---|
| TITLE | `#16324F` | 19 pt | rasio judul/body hanya **1.73×** |
| SECTION | `#087A55` | 11.5 pt, tracking 0.35 | hampir seukuran body (11 pt) |
| BODY | `#243544` | 11 pt | — |
| METADATA | `#526575` | 9.5 pt | abu ketiga |
| CAPTION | `#667085` | 9 pt *italic* | italic 9 pt = legibilitas turun |
| TABLE_HEADER | `#174A3A` di `#E8F4EE` | 9.5 pt | emerald kedua |

Kontras tekstual sebenarnya **lulus** (terukur: body 12.6:1, caption 4.97:1, section 5.35:1, header tabel 8.96:1). Jadi masalahnya bukan aksesibilitas; masalahnya **hierarki dan komposisi**: 6 warna teks, 3 abu-abu berbeda, 2 hijau berbeda, rentang ukuran cuma 9–19 pt, satu typeface sistem, satu gaya.

### 1.3 Foto diperlakukan sebagai lampiran, bukan konten

- Grid bawaan `columns:1` + `mode:LIST` → foto turun satu per satu, bukan galeri.
- Bingkai `#CBD5DF` (kontras 1.49:1) nyaris tak terlihat, sementara caption italic 9 pt.
- Tidak ada hero image, tidak ada pasangan sebelum/sesudah yang berhadapan, tidak ada chip nomor bukti.

### 1.4 Halaman tidak punya "perabot" dokumen

Raster PDF produk (`test-results/v3/ui-reference-gallery/pdf-page-1-typography.png`) menunjukkan: tanpa pita header, tanpa nomor halaman, tanpa ringkasan di atas, metadata disajikan sebagai tabel berbingkai penuh (terasa seperti formulir), dan sekitar **separuh halaman pertama kosong**. Dokumen profesional memakai header/footer berjalan, ringkasan fakta, dan kepadatan yang disengaja.

**Kesimpulan diagnosis:** yang harus diperbaiki bukan "ganti warna", tapi (a) kerangka dokumen, (b) sistem tipografi/spasi, (c) perlakuan foto, (d) perbedaan struktural antar template.

---

## 2. Riset: apa yang terbukti bekerja, dan apa yang berbahaya

| Sumber | Fakta yang diambil | Implikasi untuk FotoLapor |
|---|---|---|
| Material 3 type scale (m3.material.io/styles/typography/type-scale-tokens) | Skala tipe resmi M3 memakai 15 gaya baseline + 15 emphasized, satu keluarga token per peran (size/line-height/tracking/weight). Gaya "emphasized" khusus untuk seleksi/aksi/editorial. | Pakai **ramp token**, bukan angka ad-hoc per blok. Tambah peran "display/hero" yang sekarang tidak ada. |
| NN/g, *Touch Targets on Touchscreens* (nngroup.com/articles/touch-target-size) | Target sentuh minimal **1 cm × 1 cm** (≈48 dp); target kecil memperlambat dan menambah salah tekan; kepadatan target berdekatan memperburuk. | Menentukan batas realistis editor di ponsel: **tidak** ada handle drag 8 px seperti Canva desktop. |
| Gamma (Sacra, "Gamma built slides as responsive documents") | Gamma sengaja **menolak** WYSIWYG drag: "in a drag-based tool, every box has a hand placed position, so small edits by a non-designer can push text off the page"; mereka memilih blok bertumpuk + reflow otomatis. | Argumen paling kuat menentang kanvas bebas di ponsel, dari perusahaan yang justru laku karena itu. |
| ISN Report Designer (inspectionsupport.com) | Kustomisasi laporan inspeksi disediakan sebagai **pilihan terbatas + live preview + publish**: 4 gaya header (default, full-width, galeri multi-foto, tanpa foto), 2 gaya rating (color blocks / color flags), toggle overview. | Model "Canva yang mudah" untuk dokumen bisnis = **slot + preset**, bukan kanvas. Ini yang harus ditiru. |
| SafetyCulture / Mitti, *report layouts* (help.safetyculture.com/000061) | Layout laporan = filter + pengaturan gaya (cover, logo, ukuran halaman, ukuran/kualitas gambar), bukan editor grafis. | Konsisten: pemain serius memilih preset, karena keluaran PDF harus konsisten dan bisa diaudit. |
| PhotoReport, *construction inspection template* (photoreport.app) | Struktur yang dianggap kredibel: header (proyek, tanggal, jenis inspeksi, inspektur), scope, temuan per zona dengan **nomor referensi + foto bernomor + severity**, diakhiri tanda tangan. | Template kita harus memuat **severity + nomor bukti foto**, karena itu yang membuat dokumen terasa "profesional", bukan gradien. |

Catatan metodologi: semua klaim di tabel diambil dari halaman yang benar-benar dibuka (bukan dari judul hasil pencarian). `pdfme`, `docx4j`, dan reorderable library **tidak** dibahas ulang di sini karena sudah ada di `OPEN_SOURCE_ADAPTATION_MATRIX.md`.

---

## 3. Devil's Advocate (argumen terkuat menentang rencanaku sendiri)

**D1 — "Bikin lebih cantik" tanpa struktur akan gagal.**
Kalau hanya menaikkan estetika token sementara kerangka tetap satu (paragraf + foto satu kolom), hasilnya tetap terasa sama saat isi laporan berbeda-beda. Kontra-argumen ini **diterima**: proposal wajib mengubah kerangka (cover/ringkasan, perabot halaman, sistem foto), bukan cuma palet.

**D2 — Kanvas bebas seperti Canva tidak layak di ponsel. Ini yang paling penting.**
- 6 inci, target 48 dp → kanvas efektif hanya beberapa kolom; handle drag menutupi konten yang sedang diedit.
- Teks yang ditata manual pecah begitu pengguna mengubah satu kalimat (bukti langsung dari Gamma).
- Dokumen panjang (20–300 foto, banyak halaman) tidak mungkin ditata per halaman di ponsel.
- Setiap penataan manual menciptakan variasi geometri yang harus dibuktikan paritas preview↔PDF; kita punya uji paritas yang bergantung pada `LayoutPlan` yang deterministik.
- Beban dukungan: pengguna akan membuat dokumen rusak dan menyalahkan aplikasi.
**Keputusan: tolak kanvas bebas untuk v1.** Yang diambil adalah *rasa* Canva (galeri preset dengan thumbnail nyata, pratinjau langsung, ganti tema sekali sentuh), bukan mekaniknya.

**D3 — Empat tema = empat kali risiko paritas.**
Benar, jika tema mengubah geometri. Mitigasi: tema **hanya** mengubah token (warna, tipe, spasi, gaya bingkai) dan pemilihan varian blok yang sudah ada di `LayoutPlan`; satu renderer, satu uji paritas per tema pada fixture yang sama.

**D4 — Serif untuk tema "Editorial" berisiko.**
Font serif sistem bisa berbeda antar perangkat dan metrik teks berubah. Mitigasi: hanya untuk peran display/section, ukur paritas pada 595×842, dan sediakan fallback sans bila `Typeface.SERIF` gagal.

**D5 — Menambah pilihan bisa membuat pengguna awam makin bingung.**
Mitigasi: **default yang bagus + 3 sentuhan**. Pilihan lanjutan disembunyikan di "Sesuaikan"; setiap pilihan berupa kartu bergambar, bukan slider angka.

**D6 — Menaikkan kepadatan bisa menabrak aturan "tidak boleh silent truncation".**
Mitigasi: pagination tetap deterministik; target kepadatan diukur (mis. tinta 30–45% di halaman 1), dan bila konten tidak muat, sistem menambah halaman — bukan memotong.

---

## 4. Council Review (lima perspektif, satu sesi)

| Perspektif | Temuan | Keputusan yang didorong |
|---|---|---|
| **First Principles** | Pengguna tidak butuh "desainer"; mereka butuh dokumen yang terlihat dibuat orang kompeten, dengan usaha minimal. Nilai tertinggi ada di *default* dan *struktur*, bukan kebebasan. | Preset dulu, kustomisasi sebagai lapisan kedua. |
| **Contrarian** | "Seperti Canva" adalah jebakan: Canva unggul karena kanvas besar + mouse, dan karena penggunanya bersedia menata. Pengguna lapangan tidak. | Tolak kanvas bebas; tiru *galeri preset* dan *live preview*-nya saja. |
| **Risk Officer** | Perubahan token menyentuh renderer preview **dan** PDF; revisi template lama harus tetap bisa dirender; jangan ada migrasi destruktif. | Token baru = revisi baru; dokumen lama tetap pakai token lamanya; uji paritas per tema; tanpa perubahan Room. |
| **Operator** | Teknisi di lapangan ingin 3 sentuhan lalu ekspor. Delapan template yang identik membuat mereka memilih berdasarkan nama saja. | Template harus berbeda secara **struktur** agar pilihan masuk akal; alur "Pilih pekerjaan → Pilih tampilan → Selesai". |
| **Evidence Keeper** | Semua klaim di atas punya path/berkas/angka; tidak ada satu pun yang berasal dari "sepertinya". | Setiap tahap implementasi wajib menghasilkan raster PDF + paritas terukur sebelum diklaim selesai. |

**Keputusan council (ringkas):** bangun **Design System v2 + 4 preset struktural + model slot terbatas** (Canva-feel tanpa kanvas); tunda kanvas bebas sampai ada bukti kebutuhan.

---

## 5. Proposal konkret

### 5.1 Design tokens v2 (menggantikan `LayoutCanvasStyles` saat template baru dibuat)

Tipografi (pt, satu keluarga sans + satu serif opsional untuk display):

| Token | Ukuran | Berat | Warna | Catatan |
|---|---|---|---|---|
| `display` | 26 | bold | ink | judul laporan di cover/hero |
| `h1` | 16 | bold | ink | judul bagian utama |
| `h2` | 12.5 | semibold | ink | sub-bagian |
| `eyebrow` | 8.5 | semibold, tracking 0.6, uppercase | accent | label kecil di atas heading |
| `body` | 11 | regular | ink | line-height 1.45 |
| `body-weak` | 10 | regular | ink-weak | keterangan |
| `caption` | 9.5 | **regular** (bukan italic) | ink-weak | caption foto |
| `micro` | 8.5 | medium | ink-weak | nomor halaman, label chip |

Spasi (pt): 4 / 8 / 12 / 16 / 24 / 32. Grid margin A4: 40 pt (kiri/kanan), 44 pt atas, 36 pt bawah.

Warna (4 + 1 sinyal, semua diperiksa kontras):
- `ink #101828`, `ink-weak #475467`, `rule #E4E7EC`, `surface-soft #F2F5F4`
- `accent #0F7B5A`, `accent-soft #E7F2ED`
- sinyal severity: `warn #B54708`, `danger #B42318` (hanya untuk status temuan, tidak untuk dekorasi)

Yang **dibuang**: caption italic, tabel berbingkai penuh untuk metadata, dua hijau berbeda, tiga abu-abu berbeda.

### 5.2 Perabot halaman (page furniture)

- **Header berjalan** (56 pt): logo 22 pt + nama dokumen + tanggal; garis `rule` 0.6 pt di bawahnya.
- **Footer berjalan** (18 pt): `Generated with FotoLapor` (kiri) + `Hal n/m` (kanan). Footer branding tidak bisa dimatikan.
- **Hero/cover** di halaman 1: `eyebrow` + `display` + satu baris subjudul + **4 tile fakta** (Petugas, Tanggal, Lokasi, Jumlah foto) — menggantikan tabel metadata.
- **Section marker**: `eyebrow` + `h1` + hairline; tiga varian: bernomor (01/02), garis aksen kiri, atau tanpa penanda.

### 5.3 Sistem foto

| Varian | Aturan | Kapan dipakai |
|---|---|---|
| `hero+grid` | 1 foto 16:9 penuh lebar + grid 2 kolom (4:3) | laporan lapangan umum |
| `pair` | sebelum/sesudah berdampingan 2 kolom, label di atas foto | servis AC, perbaikan |
| `mosaic3` | 1 besar kiri + 2 kecil kanan | progres konstruksi |
| `list` | 1 kolom (warisan, tetap ada untuk kompatibilitas) | dokumen lama |

Aturan tetap: caption `caption` di bawah foto + chip nomor bukti (`micro`); foto sumber tidak pernah diubah; maksimum 6 foto per halaman pada grid 2 kolom; tinggi baris dihitung `LayoutPlanner` seperti sekarang.

### 5.4 Empat preset yang benar-benar berbeda (bukan beda nama)

| Preset | Struktur | Ciri visual | Cocok untuk |
|---|---|---|---|
| **Editorial** | cover hero → ringkasan naratif → section bernomor → galeri hero+grid → lampiran | serif di display, banyak ruang putih, hairline tipis | inspeksi, survei, laporan ke klien |
| **Korporat** | kop berjalan → tabel fakta 2 kolom → section bar aksen → grid 3 kolom → tanda tangan | sans tegas, pita aksen, tabel rapi | sales visit, laporan manajemen |
| **Lapangan** | kop ringkas → chip status temuan → section padat → grid 2 kolom + severity | kontras tinggi, kepadatan tinggi, sedikit ornamen | maintenance, cleaning, teknisi |
| **Minimal** | tanpa kop, display besar, satu section per halaman, foto full-bleed | hampir tanpa garis, fokus foto | portofolio, progres proyek |

Perbedaan ini menyentuh **komposisi** (urutan, jumlah kolom, penggunaan halaman), bukan hanya warna.

### 5.5 Model kustomisasi "gampang, rasa Canva"

Alur default (3 sentuhan): **pilih jenis pekerjaan → pilih thumbnail preset (render nyata dari data contoh) → Simpan**.

Lapisan "Sesuaikan" (opsional) berisi **slot enumeratif**, semua dengan pratinjau langsung:

| Slot | Pilihan |
|---|---|
| Gaya kop | pita aksen / polos / hero-foto / tanpa kop |
| Gaya informasi | tile fakta / tabel ringkas / inline |
| Layout foto | hero+grid / pair / mosaic3 / list |
| Penanda bagian | bernomor / bar aksen / eyebrow saja |
| Status temuan | chip severity / teks biasa / sembunyikan |
| Cover | aktif / nonaktif |
| Warna aksen | 6 pilihan yang sudah diuji kontras |

Aturan tegas: **tidak ada drag bebas, tidak ada slider x/y, tidak ada input ukuran font**. Pengurutan section memakai tombol Naik/Turun (sudah ada) + drag sebagai bonus.

### 5.6 Yang eksplisit TIDAK dilakukan sekarang

- Kanvas bebas Canva-style untuk dokumen multi-halaman di ponsel.
- Menambah library desain pihak ketiga.
- Menyimpan posisi absolut per elemen.
- Menghapus footer branding untuk alasan estetika.

---

## 6. Kriteria penerimaan terukur

1. **Hierarki**: rasio `display` : `body` ≥ 2.3× (sekarang 1.73×).
2. **Warna teks**: maksimum 3 peran abu + 1 aksen per dokumen (sekarang 3 abu + 2 hijau).
3. **Kepadatan**: tinta halaman 1 pada laporan 6 foto berada di 30–45% (sekarang ~21–22% pada fixture paritas).
4. **Foto**: minimal 150×112 pt pada grid 2 kolom; caption ≥ 9.5 pt non-italic.
5. **Kontras**: body ≥ 4.5:1, teks besar ≥ 3:1, semua kombinasi token diuji otomatis.
6. **Paritas**: selisih piksel preview↔PDF < 5% dan selisih cakupan tinta < 2 pp per halaman, untuk **tiap** preset.
7. **Usaha pengguna**: template dari nol dengan preset = ≤ 3 sentuhan; dengan kustomisasi penuh = ≤ 10 sentuhan, tanpa mengetik angka.
8. **Kompatibilitas**: dokumen/template lama tetap dirender dengan token lamanya; tidak ada migrasi destruktif.

---

## 7. Roadmap bertahap (dengan gate bukti)

| Fase | Isi | Bukti yang wajib ada sebelum lanjut |
|---|---|---|
| **A. Tokens + perabot halaman** | `LayoutCanvasStyles` v2, header/footer berjalan, tile fakta, caption non-italic | raster PDF + paritas terukur di 4 halaman fixture |
| **B. Empat preset struktural** | Definisi preset yang mengubah komposisi, thumbnail di galeri | 4 PDF berbeda struktur + uji bahwa template lama tidak berubah |
| **C. Slot kustomisasi** | Model slot + UI "Sesuaikan" + pratinjau langsung | uji UI: setiap slot mengubah dokumen, tanpa angka/koordinat |
| **D. Sistem foto lanjutan** | `pair` sebelum/sesudah + chip nomor bukti + severity chip | PDF sebelum/sesudah + uji urutan & kategori |
| **E. (Ditunda) Kanvas satu halaman** | Poster/sertifikat saja, modul terpisah | hanya jika ada permintaan nyata + POC gesture di AVD |

---

## 8. Risiko dan cara mengujinya

| Risiko | Uji |
|---|---|
| Token baru merusak paritas | raster preview vs PDF per preset, threshold yang sama dengan `PREVIEW_PDF_PARITY.md` |
| Serif tidak tersedia/berbeda | muat `Typeface.SERIF` di API36 + fallback sans, uji paritas |
| Kepadatan membuat pagination aneh | fixture 1/6/20/100/300 foto, cek halaman kosong = 0 |
| Pilihan membingungkan pengguna | uji 3-sentuhan pada AVD, hitung langkah |
| Template lama berubah tampilan | uji render dokumen lama sebelum/sesudah (hash raster harus identik) |

---

## 9. Status

- Diagnosis: **terukur** (path + angka di atas).
- Proposal: **rancangan**, belum diimplementasikan.
- Kanvas bebas: **ditolak untuk v1** dengan alasan tertulis di §3.
- Keputusan owner yang masih dibutuhkan: (1) setuju arah 4 preset + slot, (2) apakah tema "Editorial" boleh memakai serif, (3) prioritas A vs C lebih dulu.

### Status implementasi (diperbarui 2026-11-01)

- **Fase A, slice 1 — selesai dan terverifikasi.** `DocumentDesignTokens` V1/V2 + `DocumentFooter` sudah terpasang; template baru (schema 10) memakai V2, dokumen lama tetap V1. Bukti: unit 186/0/0, raster `docs/v3/evidence/design-token-page-v2.png` vs `-v1.png`, paritas 1,293%.
- **Fase A, slice 2 — selesai sebagian dan terverifikasi.** Pita header berjalan + hairline sudah aktif untuk dokumen V2 (halaman 1 saja) dan densitas foto kini berbasis token (168 pt di V2). Tile fakta, cover/hero, dan penanda bagian bernomor belum.
- **Fase B — selesai untuk struktur.** Empat template yang tadinya identik kini punya layout berbeda (`cleaning-v2`, `maintenance-v2`, `installation-v2`, `general-v2`) dengan revisi baru dan revisi lama tetap dapat dirender. QC 8 preset: paritas ≤2,9%, tinta 19–25%.
- **Fase C — belum.** UI slot kustomisasi (Canva-feel) belum dibangun.
- Rekomendasi urutan berikutnya: slice 2 (perabot halaman) sebelum Fase B, karena preset struktural akan memakai blok perabot yang sama.
