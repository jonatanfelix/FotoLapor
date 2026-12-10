# Rekonsiliasi Paket Riset → BMAD Kanonis (2026-11-18)

Status dokumen: **PROPOSED_DELTA**, bukan pengganti artefak kanonis. Tidak ada artefak `_bmad-output` lama yang ditimpa.

## Identitas terpasang

- BMAD installer: **6.12.4** (`_bmad/core/config.yaml`), output `_bmad-output`.
- Repo: branch `master`, HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`, worktree kotor (781 entri), staged 27 file, unstaged 36 file.
- Snapshot kerja terisolasi: `C:/Users/jonatan/Documents/FotoLapor-snapshots/20261118-pre-milestone` (70 MB, tanpa build/test-results).

## Klasifikasi artefak paket

| Kelas | Isi | Tindakan |
|---|---|---|
| CONFIRMED | Batas keselamatan (foto milik report, JPEG asli utuh, footer setiap halaman, 3 template custom Free, offline) | Dipakai sebagai konstrain implementasi |
| HISTORICAL | Agregat 190 tes (143 PASS/37 FAIL/10 SKIP), Room v7, stress 300 row | Tidak dipakai sebagai bukti PASS saat ini |
| PROPOSED | Design grammar, UX editor, 4 brief (Sales/AC/Inspeksi/Progres), POC-A/B, roadmap 24 story | Delta; story dikerjakan setelah bukti |
| NOT_EXECUTED | Audit repo, PDF aktual, screenshot UI, migrasi, POC pdfme, blind review Canva, usability, perangkat fisik | Diisi bertahap; milestone 1 mengisi audit + PDF aktual |

## Milestone 1 (E01-S01) — hasil

- Baseline PDF Inspeksi 3 foto: 2 halaman, halaman 2 orphan (satu kata).
- Perbaikan: pagination paragraf, checklist selalu tampil, galeri adaptif 3/2 kolom, tinggi foto padat, caption.
- Hasil: 3 foto → 1 halaman; 10 foto → 2 halaman padat (ink 29%/29%); 1 foto + caption 194 + catatan 278 → 2 halaman.
- Bukti: `evidence/inspection/` (PDF, raster, manifest, compare).

## Story mapping (proposal → status)

| Story paket | Status sekarang |
|---|---|
| E01-S01 inventory + snapshot | IMPLEMENTED |
| Milestone visual Inspeksi 3 foto | VERIFIED_IN_SCOPE |
| Hero + 2 kolom | REVISE (tipe `HeroGallery` tersedia, belum diaktifkan karena memboroskan ruang) |
| 10/30 foto, long caption | 10 foto + long caption VERIFIED_IN_SCOPE; 30 foto NOT_EXECUTED |
| Preview ↔ PDF parity | NOT_EXECUTED |
| POC pdfme (POC-B) | NOT_EXECUTED (butuh keputusan/dependency) |
| Editor UX vertical slice | NOT_EXECUTED |

## Aturan lanjutan

1. Jangan menimpa `_bmad-output` kanonis; delta ditambahkan sebagai file baru.
2. Setiap story wajib bukti PDF/raster aktual + hash + perintah.
3. Jangan migrasi engine sebelum POC-A/B sebanding.

## Milestone 1b — matriks foto dan paritas (2026-11-18)

| Kasus | Hasil | Bukti |
|---|---|---|
| 0 foto | 1 halaman, tabel + checklist, ink 10% | `evidence/inspection/zero/` |
| 3 foto | 1 halaman, galeri 3 kolom + caption | `evidence/inspection/improved/` |
| 10 foto | 2 halaman, galeri 2 kolom, ink 29%/29% | `evidence/inspection/many/` |
| 30 foto | 5 halaman, semua foto ditempatkan, ink 0.284–0.374 | `evidence/inspection/thirty/` |
| 1 foto + caption/catatan panjang | 2 halaman wajar | `evidence/inspection/long/` |
| Preview ↔ PDF | ink PDF 0.231 vs preview 0.262 (diff 0.031) | `evidence/inspection/parity/` |

Tes: `InspectionBaselinePdfTest` OK (5), `CanvasPdfExportTest` OK, `ReportHomeProjectInstrumentedTest` OK (12), unit 194/0.

## Milestone 1c — performa 300 foto + keputusan engine

| Metrik | Hasil aktual |
|---|---|
| Foto | 300 (semua ditempatkan, `LayoutElement.Photo` == 300) |
| Halaman | 38 |
| Waktu ekspor | 2,9 detik (emulator, 1200 px) |
| Ukuran PDF | 2.774.558 byte |
| Raster sampel | `evidence/inspection/300/page-1.png`, `page-38.png` |

Keputusan engine: native LayoutPlan dipertahankan (lihat `engine-decision-native-vs-pdfme-20261118.md`); pdfme tetap NOT_EXECUTED karena belum ada POC sebanding dan butuh persetujuan sebelum migrasi.

## Milestone 2 — bukti UI builder + perbaikan blocker simpan

- Screenshot UI nyata (11 berkas) di `evidence/ui/`: quick builder 4 langkah, daftar template (1/3, schema 10), palet blok, editor, dan import DOCX.
- Defect UX diperbaiki: alasan tombol "Simpan template" nonaktif kini tampil tepat di atas tombol (`docx-save-blocker.png`).
- Alur E2E yang dijalankan: onboarding → Template → impor DOCX (placeholder terpetakan) → simpan → daftar; buat quick template "Inspeksi Gudang" → Edit → Tambah Blok (Photo Grid) → preview.
- Tes: `DocxTemplateMappingScreenInstrumentedTest` OK (1), unit 194/0. Catatan: template uji dihapus setelah verifikasi (data emulator, bukan data pengguna).

## Milestone 2b — akses "Buat template" saat daftar terisi

- CTA "Buat template baru" dipindah ke atas daftar (sebelum kartu template); duplikat bawah dihapus.
- Bukti: `evidence/ui/template-library-top-create.png` (1/3 tersimpan, CTA terlihat tanpa menggulir), tap membuka "Pilih cara membuat template".
- Tes: `CanvasTemplateUiTest` OK (1 test); build `assembleDebug`/`assembleDebugAndroidTest` sukses.

## Milestone 3 — RF-WH hero+pair dan akses cepat

- Inspeksi 3 foto kini memakai `HeroGallery`: hero 60% kiri, dua foto bertumpuk kanan, caption di bawah mosaic, notes tetap halaman 1 → **1 halaman**, `c5951516…`, 144.765 B.
- 1 foto memakai `PhotoGrid(1)` (foto lebar penuh); ≥2 memakai grid 2 kolom.
- `addHeroGallery` ditulis ulang (sebelumnya menaruh hero lalu memindahkan foto lain ke halaman baru); tinggi hero 200pt agar notes muat.
- Estimasi paragraf memakai tinggi baris aktual 17pt (bukan 22pt).
- CTA "Buat template baru" di atas daftar template (lihat `evidence/ui/template-library-top-create.png`).
- Tes: `InspectionBaselinePdfTest` OK (6), unit 194/0.

## Milestone 4 — RF-AC: pasangan SEBELUM/SESUDAH

- Token baru `TokenBlock.PhotoPair(leftCategory, rightCategory)`; dirender dua panel sejajar dengan label SEBELUM / SESUDAH, caption, dan placeholder "Belum tersedia" bila sisi kosong.
- Template `ac-service-v2`: mapping BEFORE, AFTER, PROCESS (+ALL bila ada foto belum terpetakan); body: tabel data → pair → proses → catatan.
- Serialisasi: `TOKEN_PHOTO_PAIR`, validasi kategori, cabang di MainActivity/DocumentFactory/Store; guard jumlah mapping mencegah `ArrayIndexOutOfBounds` (diganti `LayoutException`).
- Bukti: `evidence/ac/ac-service/` (2 halaman, 3 foto, pair di halaman 1).
- Tes: unit 194/0, `InspectionBaselinePdfTest` OK (7).
- Gap RF-AC: field diagnosis/tindakan/uji fungsi belum ada di template AC; pair belum memakai `pairId` (hanya satu pasang).

## Defect ditemukan (REVISE)

- Heading "CATATAN TEKNISI" tetap dirender saat catatan kosong (halaman AC 1). Perbaikan kondisional di compiler gagal karena `report` tidak tersedia di builder body; perlu aturan planner "lewati heading bila blok berikutnya kosong" agar berlaku semua template.

## Milestone 5 — RF-SV, RF-CP (parsial) + heading kosong

- Sales `sales-v2`: heading "BUKTI KUNJUNGAN" + `HeroGallery` (hero kiri + rail kanan), tetap 1 halaman; foto >5 melanjutkan grid di halaman berikutnya (overflow `addPhotos`).
- Progress `construction-progress-v2`: tabel "PERIODE & PENANGGUNG JAWAB" nyata (Tanggal/Lokasi/Petugas), grid bukti 2 kolom, section hambatan hanya dirender bila catatan diisi. Baris sample "65%/80%" tidak muncul pada laporan nyata.
- Planner: heading uppercase dilewati bila blok berikutnya kosong (`paragraphRendersEmpty`), memperbaiki heading "CATATAN TEKNISI" tanpa isi.
- HeroGallery: batasi tumpukan kanan agar tinggi sel >=60pt dan alirkan sisanya ke grid (mencegah `Hero stack cells are too short` pada 20 foto contoh).
- Bukti: `evidence/sales/sales-visit/`, `evidence/progress/project-progress/`.
- Tes: unit 194/0, `InspectionBaselinePdfTest` OK (9).

## Milestone 5b — tabel bersih

- Baris tabel yang seluruh nilai dinamis (Scalar/ReportField) kosong dihilangkan; label statis tetap dirender. Sales tidak lagi menampilkan "Tindak lanjut" kosong.
- Bukti: `evidence/sales/sales-visit/page-1.png`.
- Tes: unit 194/0, `InspectionBaselinePdfTest` OK (9).

## Milestone 6 — regresi UI + overflow pair

- `PhotoPair` mengalirkan foto kategori berlebih ke grid 2 kolom (20 foto contoh AC kini tampil 20, bukan 2).
- Unit baru: placeholder "Belum tersedia" saat sisi AFTER kosong (plan tetap valid, 1 foto).
- Suite instrumented: `ReportHomeProjectInstrumentedTest` OK (12), `CanvasPdfExportTest` OK, `CanvasTemplateUiTest` OK, `DocxTemplateMappingScreenInstrumentedTest` OK, `InspectionBaselinePdfTest` OK (9).
- `TemplateLibraryInstrumentedTest` FAIL (3 tes, 1 gagal) — **pre-existing**: asersi menunggu teks "Template bawaan" yang tidak ada di source UI; file tes untracked, tidak diubah oleh milestone ini. Tidak ada klaim PASS.
- Unit total: 195/0.

## Milestone 7 — golden lintas template + paritas footer/foto

- Golden terpadu: empat template (Inspeksi, AC, Sales, Progres), 3 foto masing-masing. Setiap halaman dicek footer band, jumlah foto, ink 0.02–0.65, dan paritas preview/PDF < 0.08.
- Defect nyata ditemukan: PDF tidak menggambar latar placeholder foto (preview menggambar), menyebabkan drift AC 0.096. Perbaikan: `PdfExport.kt` mengisi `element.bounds` dengan rgb(238,241,244) sebelum bitmap. Hasil: drift 0.004–0.008 di keempat template.
- Ringkasan aktual: Inspection 1 hal (ink 0.300), AC 2 hal (0.236/0.354), Sales 1 hal (0.257), Progress 1 hal (0.322). Bukti raster di `evidence/golden/`.
- Temuan UX (bukan defect): AC dengan foto tanpa kategori BEFORE/AFTER menampilkan "Belum tersedia" dan memindahkan foto ke "Foto belum terpetakan" — sesuai aturan brief agar tidak melabeli before/after tanpa kategori; perlu panduan pemetaan kategori.
- Tes: unit 195/0; `InspectionBaselinePdfTest` OK (10).

## Milestone 7b — pair kosong dipadatkan

- `addPhotoPair`: bila kedua sisi tidak punya foto kategori, tinggi sel 40pt (bukan 168pt) → ruang untuk grid foto berikutnya. AC golden: halaman 1 ink 0.236→0.412, paritas 0.000.
- Golden ringkas: Inspection 0.300 (p 0.007), AC 0.412/0.179 (p 0.000), Sales 0.257 (p 0.006), Progress 0.322 (p 0.008).
- Tes: `InspectionBaselinePdfTest` OK (10), unit 195/0.

## Milestone 8 — RF-CP timeline per tanggal

- Token `TokenBlock.PhotoTimeline(columns)`; planner mengelompokkan foto berdasarkan tanggal watermark capture, menulis "TANGGAL yyyy-MM-dd", lalu grid 2 kolom; ganti halaman jika grup tidak muat.
- Serialisasi `TOKEN_PHOTO_TIMELINE=9`, placeholder `{{FOTO_TIMELINE}}`, validasi columns 1..4, cabang di MainActivity/DocumentFactory/Store.
- Progress `construction-progress-v2` memakai timeline (bukan grid statis). Bukti: `evidence/progress/project-progress/page-1.png` menampilkan "TANGGAL 2026-10-26" + 3 foto grid.
- Unit baru: dua tanggal capture → dua heading TANGGAL, 2 foto.
- Tes: unit 196/0; `InspectionBaselinePdfTest` OK (10).

## Milestone 8b — edge case timeline & tanpa foto

- Timeline tanpa `watermarkMetadata.date` → grup "TANGGAL TANPA TANGGAL" (unit test).
- Heading uppercase dilewati bila blok berikutnya HeroGallery/Timeline tanpa foto (sales 0 foto tidak mencetak "BUKTI KUNJUNGAN" menggantung; progress 0 foto tidak mencetak "DOKUMENTASI PROGRES").
- Catatan QC: `CanvasPdfExportTest` bergantung pada template "Kanvas Bebas UI" dari `CanvasTemplateUiTest`; dijalankan berurutan → OK (1+1). Kegagalan saat dijalankan sendiri adalah urutan tes, bukan regresi produk.
- Tes: unit 198/0; `InspectionBaselinePdfTest` OK (10).

## Milestone 9 — timeline tersedia di builder pengguna

- `CustomTemplateBlockKind.PHOTO_TIMELINE` + palet "Timeline Foto" (ikon K) + pengaturan kolom/judul; factory memetakan ke `TokenBlock.PhotoTimeline`.
- Quick builder: mode "Per tanggal" (enum `TIMELINE`) menghasilkan blok timeline; chip dipindah ke baris kedua agar tidak terpotong horizontal pada layar 720px.
- Unit: factory timeline token + quick mode timeline; total 200/0.
- Bukti UI: `evidence/ui/timeline-palette.png`, `timeline-added.png`, `timeline-preview.png`, `quick-builder-timeline-chip.png`.
- Catatan: template uji "Kanvas Bebas UI" di emulator menjadi revisi 2 setelah blok timeline ditambahkan (data emulator, bukan data pengguna).

## Milestone 10 — E2E timeline kustom + bug schema laporan

- Bukti E2E: quick template mode TIMELINE → disimpan → laporan dibuat → PDF 2 halaman dengan heading "TANGGAL 2026-10-26" dan "TANGGAL 2026-10-27", 3 foto, 126.939 B (`evidence/custom-timeline/`).
- **Bug kritis diperbaiki:** `ReportRepository.createDraft(snapshot)` membatasi `schemaVersion <= 9`, sedangkan template modern (design tokens schema 10) dan kanvas (schema 11) adalah schema yang sah. Akibatnya template hasil quick builder/builder modern gagal dipakai untuk laporan ("Versi template tidak valid"). Batas diganti `MAX_SUPPORTED_TEMPLATE_SCHEMA_VERSION = 11`.
- Tes: unit 200/0; `InspectionBaselinePdfTest` OK (11) setelah store tes diisolasi & direset per run.
- Catatan fixture: caption uji "Foto 2026-10-29" tidak sama dengan tanggal watermark (epoch fixture = 2026-10-26); heading timeline mengikuti capture timestamp, bukan caption.

## Milestone 11 — blok Sebelum/Sesudah untuk pengguna + split timeline 30 foto

- Palet builder kini memakai `PHOTO_PAIR` untuk "Sebelum/Sesudah" (satu blok dua panel), bukan empat blok label+grid. Quick mode BEFORE_AFTER memakai pair yang sama.
- Uji: factory memetakan mapping BEFORE/AFTER + token PhotoPair; quick mode menghasilkan PhotoPair. Total unit 203/0.
- Uji split: 30 foto, dua tanggal capture → setiap heading "TANGGAL ..." memiliki minimal satu foto di halaman yang sama.
- UI visual palet belum diambil ulang (data emulator mencapai 3/3 template sehingga navigasi berubah); klaim hanya pada level kode+unit, bukan screenshot baru.
- `InspectionBaselinePdfTest` OK (11).

## Milestone 12 — pair E2E + label kosong

- UI: quick builder mode "Sebelum & sesudah" menampilkan panel SEBELUM | SESUDAH pada preview langkah 4 (`evidence/ui/quick-builder-pair-preview.png`).
- E2E instrumented: quick BEFORE_AFTER → simpan → laporan → PDF 1 halaman, 2 foto satu baris, caption, 92.232 B (`evidence/custom-pair/`).
- Defect ditemukan & diperbaiki: label "Catatan:" tetap tercetak saat catatan kosong (paragraf label+scalar kosong). Planner kini melewati paragraf yang hanya berisi label berakhiran ':' dengan semua nilai dinamis kosong.
- Tes: unit 203/0; `InspectionBaselinePdfTest` OK (12).

## Milestone 13 — audit quality gate

- Dokumen baru: `quality-gate-audit-20261118.md` (status gate 0–6, invariant keselamatan + tes, gap NOT_EXECUTED).
- Verifikasi ulang aktual: `ReportHomeProjectInstrumentedTest` OK (12), `DocxTemplateMappingScreenInstrumentedTest` OK (1), unit 203/0, `InspectionBaselinePdfTest` OK (12).
- `TemplateLibraryInstrumentedTest` tetap gagal pre-existing (asersi teks UI tidak ada di source); tidak diklaim PASS.

## Milestone 14 — RF-AC field terstruktur (tanpa migrasi Room)

- Field AC baru: `ac-keluhan`, `ac-tindakan`, `ac-hasil` (LONG_TEXT, required) didefinisikan pada `builtInTemplateDocument` untuk `ac-service-v2`; body memakai `ReportField` setelah heading KELUHAN/TINDAKAN/UJI FUNGSI.
- Penyimpanan memakai tabel `report_field_values` yang sudah ada → **tanpa migrasi Room**. `ReportHomeActivity` kini memuat field built-in dari dokumen template (sebelumnya selalu `emptyList()` untuk built-in), sehingga laporan AC menampilkan editor field di detail laporan.
- Bukti PDF: nilai "AC tidak dingin …", "Bersihkan filter …", "Suhu keluar 16 derajat …" tampil di halaman 1–2 (`evidence/ac/ac-service/`), sha baru, 148.087 B, 2 halaman.
- Tes: unit 204/0; `InspectionBaselinePdfTest` OK (12), termasuk verifikasi nilai field mencapai PDF.
- Gap: editor field belum diuji lewat screenshot UI; alur pengisian terjadi di detail laporan setelah pembuatan (bukan form pembuatan).

## Milestone 14b — percobaan verifikasi UI field AC

- Mencoba alur UI: Buat laporan → Teknisi AC → Gunakan Template → isi Judul/Petugas → Simpan laporan.
- Hasil: penyimpanan ditolak dengan pesan "Pilih proyek di beranda sebelum menyimpan laporan." (lihat `evidence/ui/ac-create-form.png`, `ac-report-detail.png`). Field AC memang hanya muncul di detail laporan setelah laporan tersimpan, sehingga screenshot editor field **belum didapat**.
- Status: **BLOCKED untuk bukti screenshot** (bukan bug produk; alur mengharuskan proyek aktif). Bukti fungsional tetap: unit 204/0 + nilai field tampil di PDF AC 2 halaman.
- Tidak ada laporan yang tersimpan selama percobaan.

## Milestone 14c — verifikasi UI field AC

- Alur UI lengkap: buat proyek ("Proyek AC Server") → Buat laporan → Teknisi AC → isi Judul/Petugas → Simpan → detail laporan.
- Detail menampilkan "Informasi tambahan" dan tiga field required: **Keluhan & diagnosis**, **Tindakan teknisi**, **Uji fungsi & hasil** (`evidence/ui/ac-field-editor.png`).
- Percobaan pengisian via adb `input text` menghasilkan teks teracak ("A BersihkangSuhu") karena karakter spasi/IME; tidak dipakai sebagai bukti persistensi. Persistensi sudah dibuktikan tes instrumented (nilai tampil di PDF).
- Laporan uji ini adalah data emulator; tidak ada data pengguna.

## Milestone 15 — eksperimen strip proses AC + pembersihan

- Mencoba `PhotoGrid(2)` untuk PROSES SERVIS (sesuai brief "strip"). Hasil raster: hanya satu foto → separuh sel kosong berwarna abu, halaman tetap 2, tidak ada pengurangan halaman. **Direvert** ke foto full-width `PhotoCategory("PROCESS")`; bukti AC final 148.087 B / 2 halaman (hash kembali ke versi field).
- Membersihkan 330 artefak sementara (dump UI XML, log tes) di root repo dan folder `.research` hasil ekstraksi ZIP. Semua file tersebut tidak dilacak git; tidak ada source/evidence yang dihapus.
- Verifikasi akhir: `testDebugUnitTest` 204/0, `assembleDebug` sukses.

## Milestone 16 — banyak pasangan SEBELUM/SESUDAH

- `addPhotoPair` tidak lagi hanya memasangkan foto pertama: pasangan ke-n = foto BEFORE ke-n + AFTER ke-n, dirender baris terpisah; bila lebih dari satu pasangan diberi label "PASANGAN n". Sisi yang hilang tetap "Belum tersedia" tanpa menggeser pasangan.
- Foto kategori berlebih tidak lagi dialirkan ke grid (sebelumnya bisa menduplikasi peran); pasangan tak berpasangan dirender sebagai baris dengan placeholder.
- Unit baru: 2 BEFORE + 2 AFTER + 1 PROCESS → "PASANGAN 1", "PASANGAN 2", total 5 foto.
- Batasan: belum ada `pairId` semantik; pengelompokan berdasarkan urutan kategori. PDF multi-pair belum dibuat sebagai raster (bukti level plan).
- Tes: unit 205/0; `InspectionBaselinePdfTest` OK (12).

## Milestone 16b — PDF multi-pair

- Bukti raster/PDF: `evidence/ac-multi-pair/` — 2 halaman, 180.281 B, 5 foto: PASANGAN 1 (before1/after3), PASANGAN 2 (before2/after4), proses di halaman 2.
- Tes instrumented baru `acServiceMultiplePairsReachPdfWithNumberedRows`; total kelas OK (13).
- Catatan: pasangan tetap berbasis urutan; tanpa pairId.

## Milestone 17 — POC-B pdfme (Node desktop)

- POC nyata: 3 foto, tabel checklist, footer → 1 halaman, 127 ms, 163.819 B; bukti `evidence/pdfme-poc/`.
- Catatan: font Segoe UI POC (tidak layak distribusi), tanpa auto-pagination/watermark, header tabel kontras buruk. Android WebView POC tetap NOT_EXECUTED.
- Keputusan native dipertahankan; kondisi pembalikan tetap seperti dokumen engine decision.

## Milestone 18 — ringkasan status eksekusi

- Dokumen baru `execution-status-20261118.md`: status per deliverable, matriks tes terakhir, invariant keselamatan, blocker, index bukti.

## Milestone 19 — tes library diselaraskan

- `TemplateLibraryInstrumentedTest`: asersi lama "Template bawaan" → "TEMPLATE PILIHAN"; navigasi kembali dari form memakai tombol "Ganti template" (bukan BACK yang menutup activity); pemilihan template kustom memakai tab "Template Saya"; label form kustom setelah "Gunakan" diselaraskan.
- Hasil: **OK (3 tests)**. Tidak ada perubahan kode produk pada milestone ini.

## Milestone 20 — verifikasi blocker eksternal

Bukti langsung yang dikumpulkan:

- `adb devices -l` → hanya `emulator-5554` (sdk_gphone64_x86_64). **Tidak ada perangkat fisik** terpasang; validasi perangkat/cetak grayscale tidak dapat dijalankan di workstation ini.
- Pencarian aset referensi (`*canva*`, `*reference*.pdf`, `*lynk*`) di repo hanya menemukan dokumen analisis/evidence internal (`docs/v3/*`) — **tidak ada PDF/desain referensi Canva** yang bisa dipakai untuk blind review. Panel/reviewer eksternal juga tidak tersedia.
- POC pdfme Android WebView belum ada: POC Node (milestone 17) tersimpan; harness WebView + bundling + font berlisensi belum dibuat dan tidak boleh diklaim.

Status blocker: tetap **BLOCKED untuk blind review dan perangkat fisik**; **NOT_EXECUTED untuk POC WebView** (keputusan native tidak berubah).

## Milestone 21 — POC pdfme Android WebView selesai

- Bundle pdfme berjalan offline di WebView emulator; hasil 3 foto: 468 ms, 157.563 B, 1 halaman.
- Pembanding native: 290 ms, 144.806 B; native unggul waktu/ukuran serta punya watermark/footer/pagination otomatis.
- Harness test di-@Ignore (membutuhkan aset push manual); bukti tersimpan di `evidence/pdfme-poc-webview/`.
- Keputusan engine tidak berubah: native LayoutPlan.

## Milestone 22 — kontras token & bukti grayscale

- Unit baru `DesignTokensContrastTest`: V2 title/section/body/metadata/caption ≥4.5:1 pada putih, header tabel ≥4.5:1 terhadap fill; V1 body/caption/section tetap ≥4.5. Total unit 208/0.
- Bukti grayscale emulator untuk 4 golden (halaman 1) di `evidence/print-proof/`; ink grayscale 0.256–0.412. Ini bukan cetak fisik; densitas printer/ukuran fisik belum diuji.
- Status blind review & perangkat fisik tetap BLOCKED.

## Milestone 23 — self-assessment Q0

- Dokumen `q0-self-assessment-20261118.md`: penilaian PDF aktual terhadap brief 4 keluarga, deviasi eksplisit (severity WH, pairId AC, action table SV, timeline area CP), status bukan owner sign-off.
- Tidak ada panel independen/aset Canva; blind review tetap BLOCKED.

## Milestone 24 — field Sales (RF-SV parsial)

- `sales-v2` kini punya form field: `sales-tujuan`, `sales-hasil`, `sales-tindak-lanjut`, `sales-tenggat` (DATE). Tabel ringkasan menampilkan nilai nyata; baris kosong tetap dihapus.
- UI memuat field built-in dari dokumen (wiring yang sama dengan AC); bukti PDF `evidence/sales/sales-visit/` (135.549 B, 1 halaman) dengan tujuan/hasil/tindak lanjut/tenggat.
- Tes sales instrumented mengisi field via repository dan memastikan setiap nilai mencapai PDF.
- Golden Progress berubah menjadi 2 halaman (0.238/0.097) karena fixture kini memakai tiga tanggal capture berbeda → timeline tiga grup; bukan regresi.
- Tes: unit 208/0; `InspectionBaselinePdfTest` OK (13).

## Milestone 25 — field Progress (RF-CP)

- `construction-progress-v2`: field `progress-area`, `progress-capaian`, `progress-kendala`, `progress-rencana`; tabel "RINGKASAN KEGIATAN" di atas "PERIODE & PENANGGUNG JAWAB"; nilai nyata tampil di PDF (`evidence/progress/`, 2 halaman).
- Planner: tabel yang hanya berisi baris header teks (tanpa foto/gambar) tidak dirender; tabel header+foto tetap aman (unit 208/0).
- Tes progress mengisi field via repository dan memastikan setiap nilai mencapai PDF.
- Golden Progress: 0.228/0.097 (2 halaman karena 3 tanggal capture); paritas 0.004.

## Milestone 26 — field temuan Inspeksi (RF-WH)

- `warehouse-inspection-v2`: field `inspection-area`, `inspection-temuan`, `inspection-severity` (SINGLE_CHOICE Minor/Mayor/Kritis), `inspection-tindakan`; tabel "RINGKASAN TEMUAN" sebelum dokumentasi foto.
- Bug ditemukan & diperbaiki: nilai SINGLE_CHOICE pada template built-in dirender sebagai id mentah ("major") karena `layoutFieldValues` melewati `displayValue`. Kini built-in juga memetakan id→label; PDF menampilkan "Mayor".
- Bukti: `evidence/inspection/findings/` (2 halaman, 141.287 B, 3 foto).
- Tes: unit 208/0; `InspectionBaselinePdfTest` OK (14).

## Milestone 27 — ID temuan Inspeksi

- Field `inspection-ref` (ID temuan) ditambahkan; tabel "RINGKASAN TEMUAN" menampilkan ID (F-001), Area, Temuan, Tingkat, Tindakan.
- Bukti teks PDF: `evidence/inspection/findings/` ("ID temuan F-001").
- Tes: `InspectionBaselinePdfTest` OK (14); unit 208/0.
- Batas: satu temuan utama per laporan; multi-temuan per area belum.

## Milestone 28 — multi-temuan Inspeksi (repeatable rows)

- Field `inspection-findings` bertipe REPEATABLE_ROW (kolom ID/Area/Temuan/Tingkat/Tindakan) dirender sebagai tabel "DAFTAR TEMUAN" di PDF.
- Bukti: `evidence/inspection/findings/` — dua baris (F-001 Mayor, F-002 Kritis) tampil di halaman 1.
- Tes findings mengisi repeatable rows via codec dan memastikan kedua baris mencapai PDF.
- Tes: unit 208/0; `InspectionBaselinePdfTest` OK (14).
- Q0 WH: deviasi tinggal gaya kartu per area (masih tabel), bukan data.

## Milestone 29 — grayscale semua halaman

- Konversi semua halaman 4 golden (Inspeksi 1, AC 2, Sales 1, Progres 2) ke grayscale: `evidence/print-proof/*-grayscale.png`.
- Masih bukan cetak fisik; densitas/ukuran fisik/bleed belum diuji.

## Milestone 30 — gate approval pairId

- Dokumen `pairid-approval-request-20261118.md`: tiga opsi (terima urutan / kolom pairId + migrasi / kategori kustom), risiko, syarat backup/migrasi/rollback.
- Tidak ada perubahan skema atau data. `pairId` tetap NOT_EXECUTED sampai owner memilih opsi.

## Milestone 31 — regresi field built-in

- Unit test mengunci daftar field terstruktur untuk 4 template (sales/inspection/progress/ac) agar field tidak hilang tanpa sengaja.
- Unit 209/0.
- Tidak ada perubahan produk; gate pairId tetap menunggu approval.

## Milestone 32 — explicit pairId (owner approved option B)

- Room DB v10 dengan migrasi aditif `ALTER TABLE photos ADD COLUMN pairId TEXT`; tanpa destructive fallback; schema 10 diekspor; schema 9 dipulihkan dari polusi build.
- Repository: `pairPhotos(before,after)` memvalidasi report aktif, satu BEFORE + satu AFTER, belum berpasangan; `unpairPhotos` membersihkan seluruh grup.
- Planner: grouping memakai pairId eksplisit; foto tanpa pairId fallback urutan. UI: "Pasangkan Foto" (dropdown kandidat lawan kategori) dan "Lepaskan Pasangan" di viewer + row editor.
- Migration test `ReportDatabaseMigrationTest`: 9→10 mempertahankan baris & caption, pairId NULL; rantai 1→10 tervalidasi.
- E2E: 2 pasangan, urutan foto dibalik, restart DB, lempar pasangan → PDF 2 halaman; `evidence/pairid/`, screenshot `evidence/ui/pair-viewer-{unpaired,menu,paired,unpaired-after}.png`.
- Tes: unit 210/0; migration 2/2; `InspectionBaselinePdfTest` 15/15.

## Milestone 33 — pairId UI + backup/restore evidence

- UI nyata di viewer foto: "Pasangkan Foto" → menu kandidat "Foto 1 · Sesudah servis" → "Pasangan terhubung" + "Lepaskan Pasangan" → kembali "Belum dipasangkan". Screenshot: `evidence/ui/pair-viewer-{unpaired,menu,paired,unpaired-after}.png`.
- Migration test tambahan: file DB v9 dibackup (salinan file) lalu dibuka ulang read-only; caption data utuh → bukti backup/restore pada data uji.
- `ReportDatabaseMigrationTest` OK (3); `InspectionBaselinePdfTest` OK (15); unit 210/0.
- Catatan: DB user nyata tidak disentuh; emulator sudah bermigrasi ke v10 otomatis saat aplikasi dibuka (data uji).

## Milestone 34 — bukti pairId diperbaiki + heading kategori kosong

- PDF bukti pairId sebelumnya menyisakan halaman 2 hanya berisi heading "PROSES SERVIS" (tanpa foto). Planner kini melewati heading bila blok berikutnya `PhotoCategory` tidak punya foto.
- Fixture pairId ditambah satu foto PROCESS; PDF 2 halaman (178.942 B) dengan pasangan 1/2 di halaman 1 dan proses di halaman 2.
- Tes: `InspectionBaselinePdfTest` OK (15); unit 210/0.
