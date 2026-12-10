# PdfExportEngine + Workers

**Status:** CONFIRMED — `app/src/main/java/com/fotolapor/poc/pdf/PdfExport.kt:30`, `report/ProductPdfExportJob.kt:471`

## A. Identitas
Ekspor PDF produksi dan penyalinan hasil ke lokasi pengguna.

## B. Awam
Menyusun PDF dari halaman yang sudah direncanakan, lalu (lewat WorkManager) menyalinnya ke folder yang dipilih pengguna. Proses bisa gagal dan diulang tanpa kehilangan data.

## C. Teknis
- Input: `LayoutPlan`, bitmap foto, kualitas gambar (`PdfImageQuality`).
- Proses: `PdfDocument` per halaman, decode foto per halaman, footer merek di setiap halaman.
- Output: file PDF privat → `ProductPdfDestinationCopyWorker` (SAF) → Downloads.
- Status: pekerjaan disimpan (`ProductPdfExportJobPointer`) agar bisa dilacak setelah aplikasi ditutup.

## D. Referensi
- `pdf/PdfExport.kt:28,30`
- `report/ProductPdfExportJob.kt:471` (worker)
- `report/ProductPdfDestination.kt:667` (copy worker), `:60` (store)

## E. Error
Peringatan belum diterima → ekspor diblokir; worker gagal → status tersimpan + tombol ulang.

## F. Terkait
Parent: d03. Sebelum: LayoutPlanner.
