# Kanvas bebas — bukti implementasi dan uji (2026-11-02)

## Yang dibangun

| Lapisan | Isi |
|---|---|
| Model | `CanvasPage` / `CanvasElement` (TEXT, PHOTO, BOX) dengan koordinat absolut per halaman; `TemplateBodyBlock.Canvas`; schema **11** (aditif) |
| Persistensi | Penulis/pembaca biner di-gate `schemaVersion >= 11`; dokumen schema 1–10 tidak berubah. `canvasPages` **diturunkan** dari body blocks (satu sumber kebenaran) |
| Renderer | Planner memetakan canvas ke halaman sendiri, mempertahankan geometri pt, perataan teks (kiri/tengah/kanan) dan blok warna; preview & PDF memakai `LayoutPlan` yang sama |
| Editor | Dialog "Kanvas bebas": tambah Teks/Foto/Kotak, geser presisi 8 pt (←→↑↓), rata tengah/kiri/atas, hapus, QC (overflow, elemen keluar halaman, teks bertumpuk, minimum 8 pt), readout posisi |
| Integrasi | Blok kanvas ditaruh di awal dokumen (halaman 1); muncul di pratinjau template dan PDF |

## Uji yang benar-benar dijalankan (semua PASS)

| Perintah | Hasil |
|---|---|
| `gradlew :app:testDebugUnitTest` | **191 tes, 0 gagal** (5 tes baru: validasi model, factory schema 11, geometri planner, round-trip store, penolakan elemen keluar halaman) |
| `am instrument -e class com.fotolapor.poc.report.CanvasEditorRenderTest` | **OK (1)** — kanvas merender frame nyata dan tombol geser mengubah posisi (x=48 → 56) |
| `am instrument -e class com.fotolapor.poc.report.CanvasTemplateUiTest` | **OK (1)** — alur UI penuh: Template → Buat → Kosong → Tambah Blok → Kanvas → geser → Selesai → simpan → perpustakaan → pratinjau halaman 0 |
| `am instrument -e class com.fotolapor.poc.report.CanvasPdfExportTest` | **OK (1)** — template hasil UI dibuka dari storage, diekspor PDF, raster halaman 1 memuat judul di posisi geser (x=56, y=64) |
| `am instrument -e class com.fotolapor.poc.Gate2InstrumentedTest` | **OK (61)** — tidak ada regresi pada impor DOCX/ekspor |

## Screenshot bukti

```
docs/v3/evidence/01-editor-empty.png         editor kosong
docs/v3/evidence/02-canvas-block-added.png   blok kanvas ditambahkan
docs/v3/evidence/canvas-render-before.png    kanvas dirender (judul, kotak, foto)
docs/v3/evidence/03-canvas-dragged.png       setelah geser presisi
docs/v3/evidence/04-template-saved.png       "Kanvas Bebas UI · schema 11"
docs/v3/evidence/05-canvas-in-preview.png    pratinjau template (halaman kanvas)
docs/v3/evidence/06-canvas-pdf-page1.png     halaman 1 PDF hasil ekspor
```

## Devil's Advocate — temuan putaran implementasi dan perbaikannya

1. **Dua sumber kebenaran** (`canvasPages` sebagai field + blok body) → field dihapus, nilainya diturunkan dari body blocks.
2. **Dokumen lama bisa rusak** → penulisan hanya menambah ekor untuk schema ≥ 11; dokumen 1–10 dirender dengan jalur lama (Gate 2 tetap 61/61).
3. **Kanvas hilang saat template diedit** → `editDefinition` merekonstruksi blok `CANVAS` dari body blocks.
4. **Elemen bisa keluar halaman tanpa ketahuan** → validasi store + planner melempar `LayoutException`, dan QC di editor memberi peringatan sebelum simpan.
5. **Teks meluber diam-diam** → QC menghitung kebutuhan baris vs tinggi frame dan memblokir "Selesai" sampai diperbaiki atau disengaja.
6. **Kanvas tidak muncul di pratinjau** → terbukti muncul (uji `CanvasTemplateUiTest` + `05-canvas-in-preview.png`).
7. **Gestur seret tidak andal di layar kecil** → tombol geser 8 pt dijadikan jalur utama yang diuji; seret tetap ada tetapi **tidak** diklaim sebagai jalur teruji.
8. **FAB "Buat Template" tertutup bottom navigation** (ditemukan saat uji) → dinaikkan ke atas bilah navigasi.
9. **Halaman kanvas terpotong di dialog** → konten dialog dibuat dapat digulir dan skala memakai Dp, sehingga rasio A4 benar.

## Batasan yang belum ditutup (jujur)

- Elemen kanvas baru TEXT/PHOTO/BOX; QR, pin denah, tabel, dan tanda tangan belum.
- Rotasi dan urutan lapisan (z) ada di model tetapi belum ada kontrol UI.
- QC belum memeriksa kontras warna.
- Seret (drag) belum diuji otomatis; gunakan tombol geser sampai ada uji gestur yang stabil.
- Kanvas hanya satu halaman per blok; teks tidak di-thread antar frame (belum).

## Putaran Devil's Advocate #2 (setelah slice pertama)

| Tuduhan DA | Jawaban | Bukti |
|---|---|---|
| "Seret tidak diuji, jadi jangan diklaim" | Geser diimplementasikan ulang pada **PointerEventPass.Initial** sehingga tidak dimakan scroll dialog, lalu diuji dengan `swipe` nyata | `CanvasEditorRenderTest` (nudge + drag) OK |
| "Tidak ada kontrol lapisan" | Tombol **Lapis ↑ / ↓** (z-order) ditambahkan | `canvas-layer-up/down` ada di dialog |
| "QC tidak memeriksa kontras" | QC sekarang menghitung rasio kontras WCAG teks terhadap latar (kotak di bawahnya) dan memperingatkan < 4,5:1 | `contrastRatio()` di `CanvasEditorScreen.kt` |
| "QC tidak pernah dilihat buktinya" | Panel QC ditangkap saat uji | `docs/v3/evidence/canvas-qc-panel.png` |

Verifikasi ulang setelah perubahan ini: unit **191/0/0**, `CanvasEditorRenderTest` OK, `CanvasTemplateUiTest` OK, `CanvasPdfExportTest` OK, `Gate2InstrumentedTest` **OK (61)**.

Batasan yang tersisa (dicatat, bukan disembunyikan): QR/pin denah/tabel/tanda tangan belum ada di kanvas; teks belum di-thread antar frame; kanvas satu halaman per blok.

## Putaran Devil's Advocate #3 — konten kanvas bisa dikarang dari UI

Tuduhan DA: "Kanvas hanya bisa menggeser kotak contoh; teksnya tidak bisa diubah, jadi ini bukan pembuat template."

Perbaikan:
- Panel properti untuk elemen **TEXT**: field `canvas-text-input` + pilihan peran (Judul/Seksi/Isi/Caption) via chip.
- Panel properti untuk elemen **BOX**: 4 warna blok (`canvas-color-0..3`).
- Uji alur sekarang **mengetik judul** "BRIEF UI TEST" lewat UI, lalu menggeser, menyimpan, dan membuka pratinjau.
- `CanvasPdfExportTest` membuktikan teks itu sampai ke PDF: `BRIEF UI TEST` pada x=56, y=64 (hasil geser), footer `Generated with FotoLapor / Hal 1/2`.

Bukti: `docs/v3/evidence/06-canvas-pdf-page1.png`, `03-canvas-dragged.png` (panel teks), `05-canvas-in-preview.png`.

Verifikasi ulang: unit **191/0/0**, `CanvasEditorRenderTest` OK, `CanvasTemplateUiTest` OK, `CanvasPdfExportTest` OK, `Gate2InstrumentedTest` **OK (61)**.

## Putaran #4 — konten dan caption

- **Teks bisa dikarang dari UI** (`canvas-text-input` + chip peran Judul/Seksi/Isi/Caption). Uji alur mengetik `BRIEF UI TEST`, dan `CanvasPdfExportTest` membuktikan teks itu ada di PDF pada x=56, y=64.
- **Warna blok** untuk elemen BOX (4 pilihan, `canvas-color-0..3`).
- **Caption foto kanvas**: frame foto kini menurunkan caption foto di bawah bingkai (gaya CAPTION), dijaga tidak masuk area footer; unit test `canvasPhotoCarriesItsCaptionUnderTheFrame`.

### Verifikasi final (dijalankan ulang semuanya)

| Uji | Hasil |
|---|---|
| `:app:testDebugUnitTest` | **192 tes, 0 gagal** |
| `CanvasEditorRenderTest` (nudge + drag + QC panel) | **OK (1)** |
| `CanvasTemplateUiTest` (ketik teks → geser → simpan → pratinjau) | **OK (1)** |
| `CanvasPdfExportTest` (PDF memuat `BRIEF UI TEST` di x=56,y=64) | **OK (1)** |
| `Gate2InstrumentedTest` | **OK (61)** |

Screenshot terbaru: `03-canvas-dragged.png` (panel teks + input), `06-canvas-pdf-page1.png` (PDF dengan judul ketikan), `canvas-qc-panel.png` (panel QC).

## Putaran #5 - pemilih kelompok foto dan dialog layar penuh

- Editor kanvas kini memakai dialog layar penuh (bukan AlertDialog sempit) sehingga panel properti dan halaman muat bersama; isi dialog bisa digulir dengan gesture nyata.
- Bingkai foto punya pemilih kelompok: **Umum / Sebelum / Proses / Sesudah** (`canvas-photo-category-*`), status terpilih diekspos lewat semantik `selected`.
- Planner memakai kelompok itu saat memilih foto: `canvasPhotoFramePicksThePhotoFromItsCategory` (unit) membuktikan frame BEFORE mengambil foto kategori BEFORE.
- Caption foto kanvas dirender di bawah bingkai: `canvasPhotoCarriesItsCaptionUnderTheFrame` (unit).
- Dua blok kanvas menghasilkan dua halaman absolut: `twoCanvasBlocksProduceTwoAbsolutePages` (unit).

### Verifikasi final (semua dijalankan ulang pada build terakhir)

| Uji | Hasil |
|---|---|
| `:app:testDebugUnitTest` | **194 tes, 0 gagal** |
| `CanvasEditorRenderTest` (render, nudge, drag nyata, QC, pilih foto, kelompok foto) | **OK (1)** |
| `CanvasTemplateUiTest` (ketik teks -> geser -> simpan -> pratinjau) | **OK (1)** |
| `CanvasPdfExportTest` (PDF memuat `BRIEF UI TEST` di x=56,y=64 + footer) | **OK (1)** |
| `Gate2InstrumentedTest` | **OK (61)** |

Screenshot: `docs/v3/evidence/canvas-photo-category.png` (tombol kelompok foto, "Sebelum" terpilih), `canvas-render-before/after.png`, `canvas-qc-panel.png`, `03-canvas-dragged.png`, `06-canvas-pdf-page1.png`.

## Putaran #6 - geser sudut (resize) dibuktikan

Tuduhan DA: "resize hanya ada di kode, tidak pernah diuji."

Perbaikan + bukti: `CanvasEditorRenderTest` sekarang menyeret pegangan sudut kanan bawah frame judul dengan swipe nyata dan memastikan readout posisi berubah (w/h bertambah). Screenshot `docs/v3/evidence/canvas-resize.png` menampilkan frame yang melebar setelah seret.

Status akhir uji pada build terakhir: unit **194/0/0**, `CanvasEditorRenderTest` **OK**, `CanvasTemplateUiTest` **OK**, `CanvasPdfExportTest` **OK**, `Gate2InstrumentedTest` **OK (61)**.
