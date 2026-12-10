# FotoLapor V3 — Semua Alur Utama (Terkini)

**Workspace:** `C:\Users\jonatan\Documents\FotoLapor-overnight`  
**Flow lengkap terbaru:** [Buka gambar flow V3](docs/user-flow-v3-complete-latest.png)  
**Perangkat bukti:** Android Emulator API 36.  
**Status bukti:** Gambar adalah storyboard gabungan screenshot dari beberapa pengujian. Jalur CameraX → edit Report → preview → PDF juga punya satu E2E kontinu; storyboard bukan satu capture/run. Label tiap layar menunjukkan sumber bukti.

![Flow V3 FotoLapor: alur laporan dan template custom dengan status evidence](docs/user-flow-v3-complete-latest.png)

## 1. Alur utama — mulai dari awal sampai PDF

1. **Pertama buka → onboarding.** Pengguna baru melihat pengenalan lalu mulai menggunakan aplikasi. Pengguna yang sudah pernah masuk langsung ke Beranda.
2. **Beranda → Proyek.** Pilih project yang akan dipakai ulang atau buat project baru. Satu project dapat mempunyai banyak report.
3. **Detail Project → Buat laporan.** Report baru dibuat di bawah project yang dipilih.
4. **Pilih template → Pratinjau → Gunakan.** Lihat contoh template terlebih dahulu; pemilihan tidak langsung mengirim pengguna ke form.
5. **Isi report.** Isi judul dan metadata pekerjaan; simpan sebagai draft di perangkat.
6. **Ambil foto di kamera FotoLapor.** CameraX tetap di dalam aplikasi. Kamera memakai report aktif sebagai tujuan foto dan menampilkan timestamp saat pemotretan.
7. **Foto kembali ke report yang sama.** Capture emulator menunjukkan jumlah foto bertambah. Dari report pengguna dapat melihat data/foto, menambah foto, dan membuka preview.
8. **Pratinjau report → Ekspor PDF.** Periksa halaman lalu buat PDF dengan exporter produk. Footer `Generated with FotoLapor` dirender oleh sistem.
9. **Buka report lama.** Report dibuka dari daftar di Beranda atau detail Project; tidak ada tab Laporan khusus dalam navigasi utama.

### Jalur navigasi yang terlihat pada implementasi

- Empat destinasi utama: **Beranda, Proyek, Template, Pengaturan**.
- Tombol kamera kontekstual di tengah membuka CameraX dengan report aktif sebagai tujuan foto.
- Pengaturan merupakan jalur terpisah, bukan langkah wajib membuat report. Tes navigasi memverifikasi empat destinasi; core E2E juga memverifikasi akses kamera melalui laporan aktif.

## 2. Jalur Template Bawaan

`Template → katalog → buka pratinjau → Gunakan template → form report → kamera/foto → preview report → PDF`

Bukti aktual: [Template Library](test-results/ui-quality/pass-2/template-library-final.png) · [contoh pratinjau template](test-results/v2-ux-redesign/after/template-preview-fit.png).

## 3. Jalur Template Custom

`Template → Template Saya → Buat template → mulai kosong / duplikasi template bawaan → edit blok → live preview → simpan → gunakan template → form report`

- Builder mengubah template secara manual; preview halaman berubah sebelum disimpan.
- Template tersimpan dapat dipratinjau, digunakan ulang, diedit, atau dihapus sesuai perilaku library.
- Report menyimpan revisi template yang dipin; perubahan/hapus sumber template tidak boleh mengubah report lama diam-diam.
- Batas Free yang tampil di UI adalah maksimal tiga template custom tersimpan.

Bukti: [pilih cara membuat](test-results/ui-quality/after/final/template-redesign/02-template-start-choices.png) · [blok diedit](test-results/ui-quality/pass-2/template-editor-selected-block-final.png) · [live preview](test-results/ui-quality/pass-2/template-editor-live-preview-final.png) · [template tersimpan](test-results/v2-ux-redesign/after/final/custom-template-library-actions.png).

## 4. Jalur report tersimpan

`Beranda / Detail Proyek → pilih report → lanjutkan/edit → tambah atau ambil foto → preview → ekspor`

Project dan report tetap tersedia setelah app process dihentikan dan dibuka kembali dalam tes terisolasi. Laporan dibuka melalui daftar Beranda atau detail Project; kamera selalu memperjelas report tujuan.

## 5. Bukti runtime per bagian

| Bagian | Hasil yang benar-benar diuji | Evidence |
|---|---|---|
| Onboarding dan app shell | Focused onboarding serta tujuan navigasi utama API36 | [index tes UI](test-results/v2-ux-redesign/verification.md), [onboarding](test-results/v2-ux-redesign/after/onboarding-brand-current.png), [Beranda](test-results/v2-ux-redesign/after/final/bottom-nav-home.png) |
| Project/report context | Project-bound report, pilihan/pin revisi template, dua Project dan banyak Report diuji terpisah | [execution state](docs/EXECUTION_STATE.md#v2-03-09-project-aware-report-detail--api36), [restart verification](test-results/v2-g03/project-report-restart/4ff962f7ec9b4fc3ac7b45571b22d37f/verification.md) |
| Kamera | Timestamp CameraX dan capture portrait/landscape di emulator; foto dikaitkan ke report aktif | [camera verification](test-results/v2-g07/timestamp-camera-api36/verification.md), [capture portrait](test-results/v2-g07/timestamp-camera-api36/camera-capture-portrait-final.png) |
| Template custom | Blok manual, live preview, simpan/pakai dan pin revisi diuji pada API36 | [index tes template](test-results/v2-ux-redesign/verification.md) |
| Preview/PDF | Offline product E2E 20 photo rows; urutan, footer tiap halaman dan hash foto sumber diperiksa. Core journey terpisah menguji 1 foto CameraX → product PDF. | [20-row PDF matrix](test-results/ui-quality/pass-2/preview-pdf-parity.md), [20-row PDF](test-results/ui-quality/pass-2/product-pdf/table-grid-product-report.pdf), [core journey evidence](test-results/ui-quality/pass-2/full-user-journey-verification.md) |

## 6. Core journey yang benar-benar dijalankan

`Beranda → buat Project → buat/edit custom Template → simpan Report → CameraX capture → Detail Project/Report → Preview penuh → Export PDF`

- Satu tes API36 lulus pada `2026-10-30T05:35:00Z`: `fullUserJourneyCreatesProjectCustomTemplateCapturesAndExportsPdf`, 1 test, 0 failure/error/skip; XML, waktu dan perintah tercatat di [verifikasi E2E](test-results/ui-quality/pass-2/full-user-journey-verification.md).
- Bukti gambar satu run: [Beranda](test-results/ui-quality/pass-2/journey-home.png) · [Proyek](test-results/ui-quality/pass-2/journey-project.png) · [Report tersimpan](test-results/ui-quality/pass-2/journey-report-saved.png) · [CameraX preview](test-results/ui-quality/pass-2/journey-camera-live.png) · [foto tertangkap](test-results/ui-quality/pass-2/journey-camera-captured.png) · [detail proyek/report](test-results/ui-quality/pass-2/journey-project-detail.png) · [preview halaman](test-results/ui-quality/pass-2/journey-report-preview-page.png) · [halaman PDF aktual](test-results/ui-quality/pass-2/journey-pdf-page-1.png) · [PDF aktual](test-results/ui-quality/pass-2/fotolapor-full-journey.pdf).
- E2E ini memverifikasi Header, field petugas/lokasi yang dikonfigurasi di template, nilai catatan laporan, foto CameraX emulator, footer tetap, serta SHA-256 foto sumber tidak berubah. Nilai catatan diinisialisasi fixture melalui repository API; edit-catatan UI tidak dicoba pada run tersebut. Secara terpisah, test [edit metadata/catatan dan preview](test-results/ui-quality/pass-2/report-note-editor-api36-verification.md) lulus 1/1 API36: nilai catatan diketik melalui UI, disimpan, dibaca kembali dari DB dan snapshot preview, lalu halaman preview benar-benar dirender.
- Preview dan PDF memiliki teks/foto/footer yang sama pada skenario satu halaman ini; catatan membungkus ke dua baris tanpa overlap. Ini inspeksi visual aktual, bukan pixel-diff. PDF masih jarang/whitespace besar.
- Bukti terpisah untuk edit catatan: [detail tersimpan dari UI](test-results/ui-quality/pass-2/report-note-editor-saved-api36.png) · [halaman preview aktual](test-results/ui-quality/pass-2/report-note-preview-api36.png) · [log dan XML](test-results/ui-quality/pass-2/report-note-editor-api36-verification.md).
- E2E terpisah yang lebih baru lulus API36 `2026-10-30T06:17:34Z`: setelah CameraX capture, judul dan catatan diedit lewat UI, lalu diekspor melalui product PDF exporter offline. Assertion mencakup persisted/compiled `JUDUL`+`CATATAN`, report-photo association, page/footer bounds, footer glyphs, dan SHA-256 foto sumber yang tetap sama. Bukti: [laporan verifikasi](test-results/ui-quality/pass-2/ui-entered-note-camera-pdf/verification.md), [screenshot detail tersimpan](test-results/ui-quality/pass-2/ui-entered-note-camera-pdf/screenshots/report-details-saved.png), [preview report](test-results/ui-quality/pass-2/ui-entered-note-camera-pdf/screenshots/report-preview.png), [halaman PDF nyata](test-results/ui-quality/pass-2/ui-entered-note-camera-pdf/output/camera-report-ui-entered-page-1.png), [PDF](test-results/ui-quality/pass-2/ui-entered-note-camera-pdf/output/camera-report-ui-entered.pdf).
- E2E tersebut menemukan bug nyata: kembali dari kamera tidak memuat ulang revisi Report, sehingga simpan detail ditolak sebagai stale. `ReportHomeActivity.closeCamera()` kini reload state report/project/sesi dan foto; alur yang sama lulus setelah perubahan. Tidak ada perubahan Gate/TODO.

## 7. Yang belum boleh disimpulkan

- E2E terbaru membuktikan core product path tersebut, tetapi tidak mencakup onboarding, Settings, recovery report lama dalam run yang sama, atau keseluruhan kriteria produk.
- Tes PDF 20-row terpisah memakai lima aset fixture yang diulang, bukan 20 konten foto unik; core E2E terbaru mengambil satu foto emulator.
- Tidak ada pixel-diff preview/PDF atau benchmark baru waktu ekspor/peak RAM pada run ini.
- Tombol berbagi PDF dan semua alur Pengaturan tidak dirinci/teruji oleh flow map ini.
- Screenshot kamera adalah emulator API36; kamera fisik belum diuji. Physical-device tests tetap `DEFERRED — OWNER APPROVED`.
- DOCX import tetap deferred untuk perbaikan UI saat ini; flow map ini tidak mengklaim import DOCX selesai.
- Visual belum mendapat persetujuan owner. FotoLapor **belum dinyatakan MVP complete**; V1 Gate 2 tetap `IN_PROGRESS`.

## Gambar lain

- [Flow fokus Template → PDF](docs/user-flow-visual.png) — storyboard yang dirangkai dari beberapa capture aktual, bukan satu E2E.
- [Update status proyek](update.md).


## 8. Pembaruan evidence terbaru — 31 Oktober 2026

- `Coba Isi` Quick Builder: API36, 1/1 test lulus; number/date/pilihan/checklist/repeatable row/Boolean, validasi invalid dan valid. Sandbox tidak menyimpan Report/template. Evidence: [README](test-results/v3/typed-coba-isi-api36/README.md) · [screenshot valid](test-results/v3/typed-coba-isi-api36/screenshots/validated-preview.png).
- Gambar terbaru merangkum E2E Report→CameraX→PDF tanggal 30 Okt dan bukti template dari tes visual terpisah; **bukan satu test run untuk semua layar**.
- Gate 2 V1 tetap `IN_PROGRESS`; physical test `DEFERRED — OWNER APPROVED`; preview/PDF parity dan owner visual sign-off belum selesai. FotoLapor belum dinyatakan MVP complete.
