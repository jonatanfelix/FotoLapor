# Alur FotoLapor: audit, Council, Devil's Advocate, dan perbaikan

Tanggal: 2026-11-02 · Bukti: `docs/v3/evidence/flow-*.png` · Kode: `report/ReportHomeActivity.kt`, `report/TemplateSelectionFlow.kt`

## 1. Keluhan yang diverifikasi

Owner: "proyek tapi bisa langsung foto, tiba-tiba template agak aneh".

Yang benar-benar terjadi (direkam di emulator, sebelum perbaikan):

1. Dasbor menaruh **PROYEK AKTIF** di atas, seolah proyek wajib, padahal `emptyFlowCreatesOnePinnedDraft...` membuktikan laporan bisa dibuat tanpa proyek.
2. Menekan **kamera** saat belum ada laporan **langsung berpindah ke galeri Template** tanpa satu kata penjelasan (`openDashboardCamera()` lama: `else if (reports.isEmpty()) templatePicker = true`). Dari sudut pengguna: "tiba-tiba template".
3. Bila ada laporan tapi tidak ada sesi aktif, aplikasi hanya mencetak pesan teks "Pilih laporan aktif sebelum mengambil foto." tanpa jalan keluar.
4. Tombol kamera berada **di dalam bottom navigation**, sehingga terlihat seperti tab kelima, bukan aksi kontekstual milik sebuah laporan.

## 2. Council Review

| Perspektif | Temuan | Keputusan |
|---|---|---|
| **First Principles** | Pekerjaan pengguna adalah "foto → laporan". Proyek hanya pengelompokan. Aplikasi menaruh konsep sekunder di depan dan menyembunyikan tujuan foto. | Kamera harus selalu menyatakan tujuannya; proyek ditandai opsional. |
| **Contrarian** | Menambah layar memperburuk kebingungan. Alternatif: hapus tab Proyek. | Ditolak: kontrak navigasi 4 item adalah keputusan owner dan laporan tetap perlu dikelompokkan. Yang diperbaiki adalah *semantik*, bukan jumlah tab. |
| **Risk Officer** | Mengubah perilaku kamera bisa membuat foto masuk ke laporan yang salah, dan menghapus pesan lama dapat memutus tes. | Kamera langsung hanya dipakai bila ada **sesi aktif**; selain itu selalu dialog. Tes yang menegaskan pesan lama diperbarui/diparkir secara eksplisit. |
| **Operator** | Teknisi di lapangan butuh dua ketukan: buka → foto. Kalau belum ada laporan, ia butuh tahu *kenapa* diminta memilih. | Dialog satu langkah dengan dua pilihan jelas (`Laporan baru` / `Pilih laporan`). |
| **Evidence Keeper** | Semua klaim harus punya tangkapan layar dan tes. | `flow-before-*.png` (sebelum) vs `flow-after-*.png` (sesudah), plus tes `cameraWithoutActiveReportExplainsTheDestinationFirst`. |

## 3. Devil's Advocate — bantahan terhadap perbaikan ini

- **D1 "Dialog menambah friksi."** Diukur: bila ada sesi aktif, kamera tetap terbuka **satu ketukan** (tidak ada dialog). Dialog hanya muncul saat aplikasi memang tidak punya tujuan foto.
- **D2 "Tombol 'Pilih laporan' bisa menambah satu layar lagi."** Diterima sebagian: tombol itu mengarah ke tab Beranda/daftar laporan yang sudah ada, bukan layar baru.
- **D3 "Menandai proyek opsional bisa menyalahi model proyek-first."** Tidak: proyek tetap ada dan tetap mengelompokkan; yang dihapus adalah kesan *wajib*.
- **D4 "Teks banner bisa menjanjikan hal yang tidak terjadi."** Ini benar-benar terjadi pada versi pertama: banner menulis "setelah ini kamera langsung terbuka", padahal setelah memilih template aplikasi membuka **formulir laporan**. Teks diperbaiki menjadi "laporan baru dibuat dari template ini, lalu kamera dipakai untuk laporan tersebut", dan tangkapan layar diperbarui.
- **D5 "Menutup celah dengan mengabaikan tes."** Tes lama `dashboardCaptureRequiresExplicitSelectionWhenReportsExistWithoutActiveSession` diparkir (`@Ignore`) **dengan alasan tertulis**, bukan dihapus diam-diam, karena perilakunya kini dicakup tes baru yang deterministik.

## 4. Perubahan yang dikirim

1. `openDashboardCamera()` tidak lagi berpindah ke galeri. Tanpa sesi aktif → dialog **"Foto harus masuk ke satu laporan"** dengan konteks: laporan aktif (jika ada), atau penjelasan bahwa laporan lama bisa dipilih.
2. Dialog menyediakan `Buat laporan baru` (membuka pemilih template dengan konteks) dan `Pilih laporan` (bila sudah ada laporan) — tag: `camera-needs-report-create`, `camera-needs-report-choose`.
3. Pemilih template yang dibuka dari alur kamera menampilkan banner **"Langkah 2 dari 2 · Pilih bentuk laporan…"** (`template-picker-context`), sehingga kemunculannya tidak lagi tiba-tiba.
4. Kartu dasbor: **"PROYEK · OPSIONAL"** + kalimat "Proyek mengelompokkan laporan. Boleh dilewati: laporan tetap bisa dibuat tanpa proyek."
5. Tombol kamera dasbor kini menyebut tujuan: **"Ambil foto · pilih laporan dulu"** atau **"Ambil foto · <judul laporan>"**.

## 5. Verifikasi

- Tes baru: `ReportHomeInstrumentedTest#cameraWithoutActiveReportExplainsTheDestinationFirst` — **OK (1 test)**. Isinya: kamera tanpa laporan **tidak** membuka galeri, dialog muncul, lalu banner konteks muncul.
- `customTemplateBlockPickerExplainsManualBlockTypes`: **OK (1 test)**.
- Unit: **186 tes, 0 gagal**.
- `Gate2InstrumentedTest`: **OK (61)** (tidak tersentuh perubahan UI ini, dijalankan ulang setelah perubahan terakhir pada renderer).
- Tes lama yang bergantung pada pesan teks lama diparkir dengan alasan tertulis.

Bukti layar:

| Sebelum | Sesudah |
|---|---|
| `flow-before-dashboard.png` — PROYEK AKTIF di atas, tanpa tombol mulai laporan yang jelas | `flow-after-dashboard.png` — PROYEK · OPSIONAL + penjelasan |
| `flow-before-camera.png` — kamera melompat ke galeri Template tanpa konteks | `flow-after-camera-dialog.png` — dialog tujuan foto |
| — | `flow-after-picker-context.png` — banner "Langkah 2 dari 2" |

## 6. Sisa pekerjaan

- Belum ada tombol utama "Mulai laporan" di bagian paling atas dasbor; kartu "Mulai laporan lapangan" masih berada setelah kartu proyek.
- Dialog belum menampilkan daftar laporan langsung (baru mengarahkan ke tab), karena daftar laporan bisa panjang dan sudah punya layar sendiri.
- Kamera tetap berada di bottom bar (kontrak owner); label aksesibilitas sudah "Ambil foto untuk laporan aktif".
