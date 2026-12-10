# UX & Template Engine Review — Report Workspace

Tanggal: 2026-11-08. Basis: kode di `app/src/main/java/com/fotolapor/poc/report/` + tangkapan layar pengguna.

## 1. Kondisi sekarang (fakta dari kode)

`ReportHome()` (`ReportHomeActivity.kt:260`) adalah satu composable ~2.180 baris yang memegang seluruh
navigasi lewat state nullable:

| State | Layar |
|---|---|
| `selectedHomeTab` (HOME/PROJECTS/REPORTS/SETTINGS) | tab bawah |
| `projectDetailOpen` + `selectedProjectId` | daftar proyek vs detail proyek |
| `detailReportId` | detail laporan |
| `previewReportId` | `ReportPreviewScreen` |
| `watermarkSettingsReportId` | layar watermark |
| `templatePicker`, `selectedTemplateId` | alur template |

Akibatnya satu layar menumpuk banyak peran sekaligus.

### Daftar proyek (baris 1480–1560)

Satu proyek dirender jadi **tiga kontrol terpisah**:

```
[ Pilih Proyek A ]        -> hanya set selectedProjectId
[ Buka Proyek A ]         -> baru masuk detail
[ Arsipkan Proyek A ]
```

Ditambah kartu "PROYEK / Belum ada proyek dipilih" dan tombol penuh "Buat proyek". Ini persis
kebingungan yang dilaporkan: *"jgn ada proyek dipilih, trus bwh ny buka proyek"*.

### Detail laporan (baris 1960–2160)

Satu scroll berisi: breadcrumb proyek, kartu identitas, "Pratinjau laporan", kartu template/petugas,
form edit data, form field dinamis, teks "Laporan tersimpan di perangkat ini.", **Hapus laporan**,
**Pengaturan watermark foto**, kontrol sesi aktif, **Buka kamera**, **Impor foto**, lalu baris foto
(12+ aksi per layar, tanpa hierarki).

### Pratinjau (`ReportPreviewScreen.kt`)

Halaman dirender inline dengan `zoom` 0,75–2,0 dan tombol "fullscreen" yang membuka `Dialog`
(`fullScreenPreview`, baris 850). Jadi pratinjau = halaman kecil + overlay, bukan viewer.

## 2. Masalah (dipetakan ke keluhan pengguna)

| # | Masalah | Bukti |
|---|---|---|
| P1 | Proyek dibuat/dipilih lewat dua langkah (`Pilih` lalu `Buka`) | kode baris 1500–1520 |
| P2 | "Buat proyek" jadi tombol penuh di tengah daftar, bukan aksi utama terpisah | baris 1508 |
| P3 | Laporan terasa bukan milik proyek: tab "Semua laporan" setara dengan proyek | `selectedHomeTab` |
| P4 | Layar laporan mencampur data, aksi utama, dan setelan perangkat | baris 2005–2090 |
| P5 | Pratinjau bukan viewer fullscreen | `fullScreenPreview` opsional |
| P6 | Foto di laporan aktif tidak bisa dibuka penuh/diedit; hanya metadata | `ReportPhotoRow` (baris 2705) |
| P7 | Alur foto dimulai dari dialog error ("Foto harus masuk ke satu laporan") | baris 1245 |
| P8 | Template Word (DOCX) memaksa pengguna memahami placeholder OOXML | `DOCX-COMPATIBILITY.md` |

## 3. IA yang diusulkan

Aturan navigasi:

1. **Proyek adalah konteks**. Laporan hanya dibuat dari dalam proyek. Tidak ada "pilih proyek" di root.
2. **Satu ketukan = masuk**. Mengetuk kartu proyek membuka detail proyek; tidak ada tombol "Buka".
3. **Pembuatan proyek dipisah**: FAB `+` kanan bawah di root, bukan tombol di dalam daftar.
4. **Aksi utama per layar maksimal dua**: (a) Buat laporan / Buka kamera, (b) Pratinjau. Sisanya di `⋮`.
5. **Setelan per laporan** (hapus, watermark) tidak pernah sejajar dengan aksi lapangan.

```
Root                         Project                    Report sheet               Viewer
┌──────────────────┐        ┌──────────────────┐       ┌──────────────────┐      ┌──────────────────┐
│ Proyek           │        │ ← Proyek A       │       │ ← Laporan #1  ⋮  │      │ ←  Hal 1/2   ⇪   │
│ ┌──────────────┐ │  tap   │ 3 laporan        │       │ ┌──────────────┐ │ tap  │ ┌──────────────┐ │
│ │ Proyek A  3 →│ ├───────>│ [ Buat laporan ] │  tap  │ │ Halaman 1    │ ├─────>│ │   halaman    │ │
│ └──────────────┘ │        │ ┌──────────────┐ │──────>│ └──────────────┘ │      │ │   penuh      │ │
│ ┌──────────────┐ │        │ │ Laporan #1 → │ │       │ [Buka kamera]    │      │ └──────────────┘ │
│ │ Proyek B  1 →│ │        │ └──────────────┘ │       │ foto ▣ ▣ ▣ +     │      │ ▣ ▣ ▣   PDF  ⋮  │
│ └──────────────┘ │        │ ┌──────────────┐ │       │ [Pratinjau]      │      └──────────────────┘
│            ( + ) │        │ │ Laporan #2 → │ │       └──────────────────┘
└──────────────────┘        └──────────────────┘
```

`⋮` pada report sheet membuka sheet **Setelan laporan**: Edit data · Pengaturan watermark foto ·
(teks kecil) Laporan tersimpan di perangkat ini · **Hapus laporan** (destruktif, paling bawah, warna error).

## 4. Spesifikasi layar

### 4.1 Root — Proyek

- `LazyColumn` kartu proyek: nama, jumlah laporan, 3 thumbnail terakhir.
- Ketuk kartu → detail proyek (`project-open` semantics digabung ke kartu, tag `project-card-<id>`).
- FAB `+` (`project-create-fab`) → dialog "Nama proyek".
- Empty state: satu kalimat + panah ke FAB.
- Tab bawah dipertahankan (Beranda/Proyek/Template/Pengaturan); "Beranda" hanya ringkasan proyek aktif.

### 4.2 Detail proyek

- Header: `←`, nama proyek, `⋮` (Arsipkan / Ganti nama).
- Tombol primer lebar: **Buat laporan** (`project-detail-create-report`).
- Daftar laporan: kartu (judul, tanggal, jumlah foto, status) → report sheet.
- Tanpa tombol "Kembali ke proyek" lebar; back = sistem/panah.

### 4.3 Report sheet

Urutan tetap:

1. Header: `←`, judul laporan, `⋮`.
2. Aksi lapangan: **Buka kamera** (primer, hanya jika sesi aktif) / **Jadikan laporan aktif**.
3. **Foto**: strip thumbnail horizontal (72 dp) + tombol `+` (kamera/impor). Ketuk thumbnail → photo viewer.
4. **Pratinjau** (sekunder).
5. Data laporan ringkas (template, petugas, lokasi) — bukan form; edit lewat `⋮ > Edit data`.

### 4.4 Photo viewer (fullscreen)

- Swipe antar foto, pinch zoom, tombol `✎` per foto.
- Aksi: Kategori, Catatan, Putar 90°, Crop, Urutkan (maju/mundur), Watermark, Hapus.
- Semua aksi menulis ke repository yang sama (sudah ada: `savePhotoMetadata`, `movePhoto`, `savePhotoPlacement`).

### 4.5 Viewer laporan (fullscreen)

- Halaman penuh, pinch zoom, swipe halaman, indikator `Hal n/N`.
- Bottom bar: `Tambah foto` · `PDF` (ekspor) · `⋮` (kualitas PDF, bagikan).
- Tanpa kontrol zoom eksplisit di atas halaman; zoom lewat gesture + reset saat double tap.

## 5. Riset: template HTML → PDF

Pertanyaan: ganti DOCX dengan HTML/CSS yang bisa diekspor PDF?

| Pendekatan | Offline | Ekspor senyap | Ukuran | Lisensi | CSS | Verdict |
|---|---|---|---|---|---|---|
| WebView + PrintManager | ya | **tidak** (dialog print muncul) | 0 | platform | penuh | hanya untuk "Cetak", bukan ekspor otomatis |
| iText7 pdfHTML | ya | ya | ~15–20 MB, 5–8 MB dex | AGPL / komersial | kuat | berat + lisensi |
| OpenPDF + Flying Saucer | ya | ya | ~6–8 MB | LGPL | HTML4/CSS2 saja | tua, tabel rapuh |
| Parser HTML subset sendiri → model internal | ya | ya | 0 | milik sendiri | subset | **dipilih** |
| PrinceXML / wkhtmltopdf | – | – | – | komersial / port mati | – | tidak layak di Android |

**Keputusan**: HTML dipakai sebagai format *penulisan template*, bukan format render. Importer
memetakan subset HTML ke blok internal yang sudah ada (`CustomTemplateBlock`, `LayoutPlan`,
`PdfDocument`), sehingga:

- ekspor tetap deterministik dan offline (mesin PDF sekarang, 194 unit test tetap relevan);
- paginasi, footer "Generated with FotoLapor", dan kompresi gambar tidak berubah;
- tidak ada dependency baru.

Subset yang didukung: `h1 h2 h3 p ul ol li table tr td th img` + kelas CSS terbatas
(`.title .caption .grid-2 .page-break`) + placeholder `{{FOTO_GRID:2}}`, `{{FOTO_SEBELUM}}`,
`{{PETUGAS}}`, `{{TANGGAL}}`, `{{JUDUL}}`, `{{CATATAN}}`. Di luar itu → peringatan eksplisit,
bukan klaim "semua HTML didukung". DOCX tetap ada sebagai jalur lanjutan (schema lama tetap dibaca).

## 6. Rencana implementasi

| Fase | Isi | Kriteria terima | Uji |
|---|---|---|---|
| 1 | Root proyek: kartu satu-ketuk, FAB `+`, hapus "Pilih/Buka", hapus kartu "Proyek aktif" | ketuk kartu → detail; FAB → dialog; tidak ada `project-select-*`/`project-open-*` | `ProjectNavigationUiTest` + screenshot |
| 2 | Detail proyek: header + tombol primer + daftar laporan | "Buat laporan" satu-satunya aksi pembuatan | perluasan tes fase 1 |
| 3 | Report sheet: header `⋮`, strip foto, "Pratinjau" sekunder; setelan di sheet | `⋮` memuat Edit/Watermark/Hapus; hapus tidak terlihat di scroll utama | `ReportSheetUiTest` |
| 4 | Photo viewer fullscreen + aksi edit | buka foto → fullscreen; putar/kategori/catatan tersimpan | `PhotoViewerUiTest` |
| 5 | Viewer laporan fullscreen default | pratinjau langsung penuh, zoom gesture, bottom bar PDF | `ReportViewerUiTest` |
| 6 | Importer HTML subset + schema 12 | template HTML menghasilkan PDF identik dengan blok setara | unit importer + PDF golden |

Tes lama yang harus migrasi di fase 1–2: `CameraMultiReportRestartInstrumentedTest`,
`ImportedDocxReportFlowInstrumentedTest`, `MultipleChoiceTemplateRestartInstrumentedTest`,
`ProjectReportProcessRestartInstrumentedTest`, `ReportHomeFontScaleInstrumentedTest`
(semua memakai `project-create`, `active-project`, `project-open-*`).

## 7. Pembuatan template custom (rancangan)

Template adalah aset **global** (dipakai lintas proyek), bukan bagian dari laporan. Laporan hanya
menyimpan snapshot `templateId` + `templateName` (sudah begitu di `ReportDraft`).

### Titik masuk

Tab **Template** (bottom nav) memakai pola yang sama dengan Proyek:

- Galeri: kartu template bawaan, lalu "Template saya", dengan FAB `+` di kanan bawah.
- Ketuk kartu -> detail template (pratinjau halaman, blok, aksi).
- `+` -> sheet pilihan cara membuat:

| Pilihan | Untuk siapa | Mesin |
|---|---|---|
| **Kanvas kosong** | pengguna yang mau atur posisi bebas (sudah ada) | `CanvasElement` schema 11 |
| **Tempel HTML** | pengguna teknis/punya desain sendiri | importer subset HTML -> blok internal (schema 12) |
| **Duplikat template** | variasi cepat dari bawaan/template sendiri | salin dokumen + revisi baru |
| **Impor DOCX** | jalur lama, ditandai "lanjutan" | `DocxTemplateImporter` (tetap ada) |

### Alur HTML

```mermaid
flowchart LR
  A[Template tab] --> B[+]
  B --> C{Pilih cara}
  C -->|Tempel HTML| D[Editor: Tulis / Pratinjau]
  D --> E[Validasi: tag & placeholder dikenal]
  E -->|error| D
  E -->|ok| F[Simpan + nama + A4]
  F --> G[Galeri Template saya]
  G --> H[Proyek -> Buat laporan -> pilih template -> PDF]
```

Aturan teknis:

- Editor dua tab: **Tulis** (textarea monospace) dan **Pratinjau** (render nyata mesin PDF kita, bukan WebView).
- Panel sisip placeholder (`{{JUDUL}}`, `{{PETUGAS}}`, `{{TANGGAL}}`, `{{CATATAN}}`, `{{FOTO_LIST}}`,
  `{{FOTO_GRID:2}}`, `{{FOTO_SEBELUM}}`, `{{FOTO_SESUDAH}}`) -> ketuk untuk menyisipkan.
- Validasi: tag di luar subset, placeholder tak dikenal, atau HTML rusak -> daftar error bernomor baris,
  tombol Simpan nonaktif. Tidak ada klaim "semua HTML jalan".
- Pratinjau memakai foto contoh + metadata dummy supaya pengguna melihat hasil akhir sebelum menyimpan.
- Batas Free (3 template custom) ditegakkan saat Simpan, dengan pesan jelas, bukan error acak.
- Ekspor `.html` dari template tersimpan (untuk diedit di luar) dan impor kembali.

## 8. Status fase 1 (dikerjakan)

Perubahan di `ReportHomeActivity.kt`:

- Kartu proyek **satu ketuk** membuka detail (`openProject`), tag `project-open-<id>`; tombol
  `project-select-*` dan pasangan "Pilih/Buka" dihapus.
- Arsipkan pindah ke tombol `⋮` di dalam kartu (`project-archive-<id>`).
- Kartu besar "PROYEK / Proyek aktif" diganti satu baris status ringkas
  (`active-project`, teks `Proyek aktif: <nama>` atau `Belum ada proyek dipilih`).
- "Buat proyek" jadi **FAB `+` kanan bawah** (`project-create`) di tab Beranda/Proyek.
- Proyek terarsip: kartu satu ketuk (`project-open-archived-<id>`) + tombol `Pulihkan`.

Migrasi tes: `ReportHomeProjectInstrumentedTest` (tag + alur), serta penghapusan
`performScrollToNode(project-create)` di `CameraMultiReportRestartInstrumentedTest`,
`ImportedDocxReportFlowInstrumentedTest`, `ReportHomeFontScaleInstrumentedTest`,
`ReportHomeInstrumentedTest`.

Catatan lingkungan: setelah `adb shell pm clear com.fotolapor.poc`, izin runtime harus diberikan lagi
sebelum tes UI yang membuka kamera:

```bash
adb shell pm grant com.fotolapor.poc android.permission.CAMERA
```
Bukti fase 1 (tangkapan emulator, alur nyata: onboarding -> Proyek -> FAB -> buat "Proyek Demo" -> buka kartu):

| File | Isi |
|---|---|
| `docs/v3/evidence/projects-root-fab.png` | tab Proyek: satu kartu proyek + status ringkas + FAB `+` |
| `docs/v3/evidence/project-detail-buat-laporan.png` | detail proyek: kartu proyek, kembali, tombol primer "Buat laporan" |

Uji: `ReportHomeProjectInstrumentedTest` **OK (11 tes)**, `CameraMultiReportRestartInstrumentedTest` **OK**.

## 9. Editor kanvas fullscreen (Canva-style) - dikerjakan

`CanvasEditorScreen.kt`:

- Halaman sekarang mengisi tinggi layar (Box `weight(1f)`, `fillMaxHeight()` + aspect ratio), bukan 240/260 dp.
- Kontrol (Tambah, Hapus, geser, rata, lapisan) menjadi satu baris mengapung di atas halaman.
- Panel properti menjadi dock di bawah yang bisa dilipat (`canvas-dock-toggle`); saat dilipat seluruh halaman terlihat.
- Tombol **Pratinjau** (`canvas-preview-toggle`) mengganti kanvas dengan pratinjau contoh berlabel `CONTOH ISI`: judul "Inspeksi Gudang", foto `FOTO 1..n` + kategori Indonesia (Semua/Sebelum/Proses/Sesudah).
- QC pindah ke bar atas; tombol Batal/Selesai tetap di bawah.
- Drag & drop bebas + resize handle tetap seperti sebelumnya (grid 8 pt).

Bukti:

| File | Isi |
|---|---|
| `docs/v3/evidence/canvas-render-before.png` | mode edit, halaman besar, kontrol mengapung |
| `docs/v3/evidence/canvas-dock-collapsed.png` | dock dilipat, seluruh halaman terlihat |
| `docs/v3/evidence/canvas-preview-mode.png` | pratinjau contoh dengan data dummy |

Uji: `CanvasEditorRenderTest` **OK** (drag, resize, QC, pratinjau, lipat dock, kelompok foto), `CanvasTemplateUiTest` **OK**, `CanvasPdfExportTest` **OK**, unit **194/0**.

## 10. Report sheet & photo viewer (dikerjakan sebagian)

`ReportHomeActivity.kt`:

- **Strip foto** di layar laporan (`photo-strip-<id>`): thumbnail 72 dp, bisa digeser, ketuk untuk membuka viewer.
- **Photo viewer fullscreen** (`photo-viewer`): latar hitam, judul/kategori di atas, gambar `ContentScale.Fit`, tombol Tutup dan Hapus foto. Dibuka sebagai layar (bukan dialog) supaya tidak ada masalah transparansi/dim.
- **Setelan laporan** dikelompokkan dalam satu kartu terpisah (watermark di atas, hapus laporan di bawah, warna permukaan berbeda). Tidak lagi sejajar dengan aksi kamera/impor.
- Pemuat thumbnail memakai `PhotoRepository.thumbnail` (turunan watermark), sehingga yang dilihat pengguna sama dengan yang masuk PDF.

Bukti:

| File | Isi |
|---|---|
| `docs/v3/evidence/report-photo-strip.png` | strip foto di layar laporan (thumbnail nyata) |
| `docs/v3/evidence/report-photo-viewer.png` | viewer fullscreen dengan foto nyata |
| `docs/v3/evidence/report-photo-viewer-edited.png` | edit dari viewer: pilih kategori + catatan + Simpan |

Uji: `ReportHomeProjectInstrumentedTest` **OK (12 tes)** termasuk `reportPhotoStripOpensFullPreview` (strip + viewer + tutup).

Edit dari viewer sudah jalan: kategori (chip) dan catatan (field + Simpan) memanggil `savePhotoMetadata`
yang sama dengan daftar foto, jadi tersimpan ke database dan muncul di PDF.

## 11. Penutup: label Preview + layar preview

- Seluruh label UI "Pratinjau" diganti "Preview" (25 tempat) termasuk `Preview laporan`, tombol editor kanvas, dan content description `Preview foto n`.
- `ReportPreviewScreen`: header dipadatkan (satu baris: `← Kembali` + judul), halaman dirender di atas panggung gelap, tombol zoom/halaman tetap ada (tes lama tetap jalan).
- Editor kanvas: mode Preview menyembunyikan toolbar, dock, dan bingkai seleksi; halaman tampil bersih dengan data contoh dan badge `CONTOH ISI`.
- Detail proyek: hero tidak tampil saat membuka proyek/laporan, tombol `Buat laporan` jadi aksi pertama.

Bukti SS terbaru: `projects-root-fab.png`, `project-detail-buat-laporan.png`, `report-photo-strip.png`, `report-photo-viewer.png`, `report-photo-viewer-edited.png`, `report-preview-screen.png`, `canvas-render-before.png`, `canvas-dock-collapsed.png`, `canvas-preview-mode.png`, `canvas-qc-panel.png`.

Uji: `ReportHomeProjectInstrumentedTest` **OK (12)**, `CanvasEditorRenderTest` **OK**, `CanvasPdfExportTest` **OK**, unit **194/0**.
