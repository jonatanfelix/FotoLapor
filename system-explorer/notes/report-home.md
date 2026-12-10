# ReportHomeActivity (UI shell)

**Status:** CONFIRMED — `app/src/main/java/com/fotolapor/poc/report/ReportHomeActivity.kt:273`

## A. Identitas
Composable `ReportHome(...)` — layar utama aplikasi (beranda, proyek, laporan, template, pengaturan).

## B. Penjelasan awam
Semua layar utama ada di sini: daftar proyek, detail proyek, form laporan, kamera, viewer foto, preview, dan pengaturan. Satu layar dipilih lewat state (projectDetailOpen, detailReportId, previewReportId, cameraReportId, selectedTemplateId).

## C. Teknis
- Input: state Room (projects, reports, photos), preferensi (laporan aktif, proyek terakhir), aksi pengguna.
- Output: panggilan `ReportHomeViewModel`/repository, navigasi layar, PDF job.
- Cabang: onboarding, kamera, detail proyek, detail laporan, draft template, daftar laporan berkelompok per hari (`ReportRow.Day`/`Item`).
- Config: `lastProjectPreferenceKey`, `AppThemeMode`, `PdfImageQuality`.

## D. Referensi
- `ReportHomeActivity.kt:273` (ReportHome)
- `ReportHomeViewModel.kt:110`
- `data/ReportRepository.kt:445`, `data/PhotoRepository.kt:215`

## E. Error handling
Validasi proyek/judul/petugas → banner `report-action-error`; impor foto gagal → `photo-import-status`; hapus tertunda → `ReportDeletionStatus`.

## F. Terkait
Parent: d00. Child: d01, d02. Berikutnya: d03, d04, d05.
