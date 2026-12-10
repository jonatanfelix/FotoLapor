# "Bebas & fleksibel seperti Canva, hasilnya selevel Canva" — analisis mendalam

Tanggal: 2026-11-02 · Revisi 2 (menggantikan versi pendek sebelumnya)
Bukti: 5 gambar owner (brief, photo grid, SiteCam, BuilderCo, galeri Canva) + 12 sumber yang benar-benar dibuka.

## 0. Yang owner minta (dinyatakan ulang, tanpa mengecilkan)

> "Variasi template yang bebas dan fleksibel, tapi outputnya bisa sebagus Canva."

Dua hal berbeda yang harus dipenuhi **sekaligus**:
1. **Kebebasan**: pembuat template bisa menempatkan elemen sesuka hati — judul raksasa, chip section, dua kolom, grid foto rapat, QR, pin denah, warna blok.
2. **Kualitas**: hasil akhir tidak boleh terlihat seperti "orang awam menata di Word" — hierarki jelas, sejajar, konsisten, tidak meluber, dan bisa dirender sama persis ke PDF.

Yang membuat ini sulit bukan kebebasannya, tapi **menjaga kualitas saat kebebasan itu dipakai orang non-desainer**.

## 1. Kenapa output Canva terlihat bagus? (bukan karena kanvasnya)

| Mekanisme Canva | Apa yang sebenarnya dikerjakan | Bukti |
|---|---|---|
| **Templat kurasi** | Ribuan layout buatan desainer; pengguna mulai dari yang sudah benar | gambar #5 owner: 9 desain satu halaman yang sudah "jadi" |
| **Brand kit** | Palet + font + logo dikunci agar setiap dokumen konsisten | halaman resmi Canva memblokir fetch; tidak kujadikan bukti teknis |
| **Guides, grid, snapping** | Elemen menempel ke grid/tepi, bukan bebas melayang | standar editor; juga ada di Figma/InDesign |
| **Auto-resize / auto-layout** | Kotak tumbuh mengikuti isi, teks wrap, tidak tumpang tindih | Figma Auto Layout: direction, gap, padding, wrap, grid span |
| **Library komponen** | Chip, divider, badge, tabel siap pakai → konsistensi bentuk | ISN: 4 gaya header, 2 gaya rating; SafetyCulture: preset layout |
| **Prinsip desain sebagai default** | Hierarki, skala, kontras, kesejajaran sudah "tertanam" di templat | Canva *Design elements and principles*: line, scale, colour, hierarchy |

Kesimpulan penting: **kualitas Canva datang dari constraint yang tersembunyi di templat**, bukan dari kebebasan koordinat. Kalau kita memberi kanvas bebas tanpa constraint, hasilnya bukan Canva — hasilnya PowerPoint berantakan.

## 2. Riset pembanding (12 sumber dibuka)

| # | Sumber | Yang dibuktikan | Konsekuensi desain |
|---|---|---|---|
| 1 | **pdfme** (docs) | Template = `basePdf` + `schemas` posisi x/y absolut; plugin text/image/qrcode/table | Posisi absolut **layak** untuk dokumen nyata |
| 2 | **Figma Auto Layout** | Constraint: direction, gap, padding, wrap, grid span, resize rules | Kebebasan + otomatisasi bisa hidup bersama |
| 3 | **InDesign** (data merge, parent pages, styles, text threading, grids, flex, QR) | Model dokumen profesional: **frame bebas** + **styles** + **parent pages** + **threading** + **object styles** | Ini cetak biru yang harus ditiru, bukan Canva |
| 4 | **Typst layout** | `place`, `grid`, `columns`, `pagebreak`, `measure` | Bahasa tata letak modern punya **keduanya**: flow dan place |
| 5 | **WeasyPrint (paged media)** | CSS paged media: margin boxes, page breaks, PDF/A, forms | Flow + page furniture bisa deterministik |
| 6 | **BroadPaper (react-pdf vs designer)** | Layout di DB bisa diubah non-teknis, tapi butuh: format serializable, interpreter, editor, binding, validasi, versioning | Biaya sebenarnya dari "editor bebas" |
| 7 | **Gamma (Sacra)** | Menolak drag-WYSIWYG karena satu edit merusak halaman | Batas realistis untuk pengguna awam |
| 8 | **SiteCam** | Pin denah, tag, GPS, QR; kustomisasi = logo/ukuran/zoom | Kompetitor pun tidak menjual kanvas |
| 9 | **Snap-Report** | Floor plan markup (image/PDF/DXF), pin berlabel, custom template berlogo | Pin denah = modul data, bukan efek |
| 10 | **ISN Report Designer** | 4 gaya header, 2 gaya rating, live preview, publish | Preset struktural = kustomisasi yang dijual |
| 11 | **SafetyCulture/Mitti** | Layout = filter + pengaturan gaya | idem |
| 12 | **NN/g touch targets** | Minimum 1 cm; target rapat = salah tekan | Batas fisik editor di ponsel |

Yang **tidak** bisa kubuktikan: klaim bahwa Canva menyediakan editor kanvas penuh di ponsel untuk dokumen banyak halaman. Halaman bantuannya memblokir fetch, jadi tidak kuklaim.

## 3. Tiga arsitektur, dinilai jujur

### A. Flow-only (status sekarang)
Blok bertumpuk, tanpa posisi bebas. **Kegagalan**: gambar #1 (dua kolom, chip selebar konten, judul 40 pt) dan #4 (tiga kolom asimetris) tidak mungkin.

### B. Canvas-only (Canva-like penuh)
Semua halaman = kanvas absolut.
- **Menang**: kebebasan maksimum; persis seperti keinginan owner.
- **Kalah**: (a) 300 foto → 76 halaman ditata manual; (b) teks meluber tanpa reflow; (c) pagination hilang; (d) pengguna awam merusak dokumen dan menyalahkan aplikasi (bukti Gamma); (e) paritas preview↔PDF harus diuji per dokumen, bukan per template.
- Biaya: penuh — editor, undo, snapping, alignment, resize, preflight (BroadPaper menyebut 6 komponen wajib).

### C. Model InDesign (frame bebas + styles + threading + preflight) — **rekomendasi**
Setiap halaman adalah kanvas, **tetapi** elemen di dalamnya bertipe dan terikat data:

| Konsep InDesign | Padanan FotoLapor | Menjamin |
|---|---|---|
| Frame bebas | `CanvasElement.rect` (x/y/w/h) | kebebasan komposisi |
| Paragraph/Object styles | `StyleTokens` (font role, warna, tracking, fill) | konsistensi tipografi & warna |
| Parent pages | `MasterPage` (header/footer bernomor) | perabot halaman otomatis |
| Text threading | `TextFrameChain` — teks meluber ke frame/halaman berikutnya | tidak ada teks terpotong |
| Data merge | `binding` (FIELD/PHOTO/META/QR) | isi otomatis, bukan ketik manual |
| Preflight | `LayoutLint` (10 aturan) | kualitas terjaga walau ditata bebas |
| Grids/Flex | `anchor: flow` opsional untuk daftar berulang (foto, item) | pagination otomatis untuk data banyak |

**Ini menjawab dua tuntutan sekaligus**: penempatan bebas (frame) + kualitas (styles, threading, preflight) + pagination (flow anchors).

## 4. Council — dengan dissenting opinion yang dicatat

| Perspektif | Argumen | Putusan |
|---|---|---|
| **First Principles** | Kebebasan tanpa jaminan kualitas = memindahkan pekerjaan desain ke pengguna | C |
| **Contrarian** | Model C masih "terlalu aman"; owner minta bebas, bukan aman | **Dissenting**: kebebasan penuh diberikan di level *frame* (posisi, ukuran, rotasi, z), bukan di level *renderer*. Dissent diterima sebagian: rotasi & layer dibuka |
| **Risk Officer** | Absolute + binding = risiko data salah tempat | `binding` divalidasi; frame tanpa binding hanya boleh teks statis/dekorasi |
| **Operator** | Teknisi tidak menata; tapi **owner/desainer** mau menata | Pisahkan dua persona: **Tata** (authoring) vs **Isi** (filling) |
| **Evidence Keeper** | Tanpa rubrik, "selevel Canva" tak terukur | Rubrik 10 kriteria di §7 |

## 5. Devil's Advocate — 10 serangan, termasuk ke rekomendasi sendiri

1. **"C masih belum bebas."** → Frame bebas mencakup posisi, ukuran, rotasi, z-order, warna isi, tanpa grid wajib. Yang tidak boleh: teks yang tidak punya kotak (meluber liar) dan elemen tanpa arti data di template yang dipakai berulang.
2. **"Preflight akan mengganggu, seperti Word yang berteriak."** → Peringatan, bukan blokir; hanya 10 aturan; bisa diabaikan dengan tanda "disengaja".
3. **"Threading teks itu rumit."** → Hanya untuk `TextFrameChain`; PoC membuktikan pada 2 frame + 1 halaman lanjutan.
4. **"Styles akan membuat semua template sama."** → Style pack mengubah peran (judul 26 vs 40 pt, chip solid vs garis vs nomor), bukan hanya warna.
5. **"Pin denah + QR itu fitur besar."** → Dinyatakan modul; PoC-2 hanya membuktikan *penempatan* + gambar statis, bukan editor denah.
6. **"Editor kanvas di ponsel tetap sulit."** → Zoom + mode Tata eksplisit + snap + alignment cepat + undo; batas fisik diakui (NN/g 1 cm). Tablet/desktop jadi jalur nyaman, ponsel tetap bisa.
7. **"Kamu memilih C karena takut."** → Tidak: A sudah terbukti gagal pada gambar #1; B gagal pada 300 foto & pagination. C satu-satunya yang memenuhi keduanya; risikonya ditulis, bukan disembunyikan.
8. **"Kalau C, kenapa tidak langsung B?"** → Karena B menuntut pengguna menata setiap halaman setiap laporan. C memberi *opsi* menata; laporan foto tetap otomatis lewat flow anchor.
9. **"Bagaimana dengan dokumen lama?"** → Schema 11 aditif; dokumen 1–10 dirender dengan renderer lama (V1/V2 token), tidak disentuh.
10. **"Apa jaminan hasilnya sebagus Canva?"** → Tidak ada jaminan otomatis; jaminannya adalah **template kurasi + preflight + rubrik terukur**. Kualitas datang dari templatnya, bukan dari kanvas — persis seperti Canva.

## 6. Spesifikasi (ringkas, dapat diimplementasikan)

```
DocumentTemplate (schema 11)
  pageSize, orientation, gridPt = 8
  master: MasterPage { headerFrames, footerFrames, pageNumber }
  pages: [TemplatePage]
  stylePacks: [StyleTokens]           // satu template bisa punya beberapa paket
  flowAnchors: [FlowAnchor]           // titik tempat data berulang dituangkan

TemplatePage
  frames: [Frame]
  elements: [CanvasElement]           // dekorasi/teks statis bebas
Frame
  rect {x,y,w,h}, rotation, z
  kind: TEXT | PHOTO | GRID | TABLE | QR | PLAN | CHECKLIST | SIGNATURE | DIVIDER | CHIP
  style: tokensRef + overrides
  binding: FIELD(key) | PHOTO(category) | META(field) | STATIC(text) | LIST(collection)
  flow: none | textThread(next) | repeat(collection, direction, gap)
  constraints {minFontPt:8, allowOverflow:false, keepWithNext:bool}

FlowAnchor
  afterFrameId, collection: PHOTOS|ITEMS, layout: grid(cols,gap) | rows | columns(2)
```

Preflight (10 aturan, semuanya terukur):
1. Teks keluar frame → error.
2. Font < 8 pt → warning.
3. Kontras teks/latar < 4.5:1 → warning.
4. Elemen < 6 pt dari tepi → warning (margin).
5. Overlap tak disengaja (bukan dekorasi) → warning.
6. Grid foto tidak sejajar → warning.
7. Rasio foto menyimpang > 15% dari bingkai → info.
8. Frame tanpa binding di template berulang → warning.
9. Halaman kosong / hanya footer → error.
10. Judul > 2 baris di area tetap → warning.

## 7. Rubrik "selevel Canva" (diukur, bukan dirasa)

| # | Kriteria | Ambang |
|---|---|---|
| 1 | Rasio ukuran judul vs body | ≥ 2.3× (ideal 2.5–3.6× seperti gambar #1) |
| 2 | Jumlah warna teks | ≤ 3 per peran |
| 3 | Kontras teks | body ≥ 4.5:1 |
| 4 | Kesejajaran | ≥ 90% edge elemen pada kelipatan 8 pt |
| 5 | Jarak antar blok | 1 skala spasi (4/8/12/16/24/32) |
| 6 | Kepadatan halaman | tinta 30–45% halaman pertama |
| 7 | Caption foto | ≥ 9.5 pt, non-italic, kontras ≥ 4.5:1 |
| 8 | Margin | ≥ 18 pt semua sisi, konsisten per dokumen |
| 9 | Paritas preview↔PDF | piksel beda < 5% per halaman |
| 10 | Tidak ada overflow | 0 elemen keluar halaman, 0 teks terpotong |

Rubrik ini dipakai dua kali: (a) sebagai **preflight** di editor, (b) sebagai **gate** saat template disimpan.

## 8. Rencana bukti (PoC) — sebelum UI besar

| PoC | Isi | Lulus bila |
|---|---|---|
| **P1 — Frame + styles** | 1 halaman A4 meniru gambar #1: judul 40 pt, dua kolom, chip hitam, kotak appendices | rubrik 1–9 pada fixture lolos, paritas < 5% |
| **P2 — Threading** | Teks 3.000 karakter dalam 2 frame + lanjut halaman 2 | tidak ada teks hilang, urutan benar |
| **P3 — Flow anchor foto** | 30 foto → grid 3 kolom rapat, pagination otomatis | semua foto muncul tepat sekali, 0 halaman kosong |
| **P4 — Item card (gambar #4)** | 5 item: foto + pin statis + Field/Tags + QR | tiap item utuh, tidak terpotong antar halaman |
| **P5 — Tiga style pack** | Fixture sama → 3 dokumen berbeda struktur | rubrik 1–10 per dokumen |

## 9. Biaya & risiko (jujur)

| Bagian | Perkiraan | Risiko utama |
|---|---|---|
| Model data + renderer (P1–P2) | 3–4 fokus hari | threading & pengukuran teks |
| Flow anchor + pagination (P3–P4) | 3 hari | foto besar, halaman kosong |
| Editor Tata (zoom, snap, align, undo) | 5–7 hari | gestur di layar kecil |
| Preflight + panel kualitas | 2 hari | peringatan palsu |
| Style packs + galeri | 2–3 hari | variasi terasa sama |
| Migrasi + tes regresi | 3 hari | dokumen lama berubah |

## 10. Keputusan yang harus owner ambil

1. **Model C (frame bebas + styles + threading + preflight)** — atau tetap B (kanvas penuh di semua halaman)?
2. Persona: pembuat template di **ponsel saja**, atau ponsel + jalur nyaman di tablet/desktop nanti?
3. QR & denah: modul data nyata, atau penempatan gambar statis dulu di PoC?
4. Apakah rotasi, layer, dan warna blok ikut di rilis pertama (freedom tinggi) atau sesudah P1–P2 stabil?

Tanpa jawaban ini, membangun editor adalah menebak.

## 11. Bukti kapabilitas (PoC-0) — dijalankan, bukan diklaim

Probe instrumented membangun `LayoutPlan` **manual** (tanpa planner) lalu mengekspornya lewat `PdfExportEngine` asli:

- Judul **40 pt**, satu baris meta, **dua kolom** teks independen, chip isi di belakang label section, footer `Generated with FotoLapor` + `Hal 1/1`.
- Hasil: `docs/v3/evidence/freeform-capability.png` (PDF diraster dari engine yang sama yang dipakai produksi).

Arti penting: **renderer kita sudah menerima posisi absolut sembarang**. Yang belum ada bukan kemampuan menggambar, tapi (a) model data frame, (b) threading teks, (c) flow anchor untuk data berulang, (d) preflight, (e) editor Tata.

Yang **tidak** dibuktikan oleh raster ini: kualitas. Chip hanya menutup satu kolom, jarak belum mengikuti skala, dan tidak ada aturan kualitas yang menegakkan apa pun. Itu pekerjaan §6–§7, bukan efek gambar.

Probe sudah dihapus; `compileDebugAndroidTestKotlin` tetap hijau.
