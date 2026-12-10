# Phase 6 — Existing Application Audit (read-only, FotoLapor)

Stack: Kotlin + Jetpack Compose + Material 3, single activity (`ReportHomeActivity`), Room, CameraX, offline-first. 221 instrumented tests. Evidence: source grep (398 unique testTags), live screenshots `test-results/redesign-*.png`, prior FigCraft HOME_C audit in `figcraft-mcp-test/`.

## Screen inventory
| Area | Screens/states | Key tags/flows |
|---|---|---|
| Onboarding | First-run: hero, cara kerja, privasi, nama petugas opsional, Lewati, error inline | onboarding-skip/-continue/-staff-name |
| Beranda (HOME) | Header proyek aktif, +Proyek, kartu "Mulai laporan lapangan"/Buat laporan, Ambil foto (kontekstual), Lihat semua laporan, storage status, laporan terbaru list | dashboard-create-report, dashboard-capture, active-project, project-create |
| Proyek (PROJECTS) | Daftar proyek, arsip/pulihkan, detail proyek (+Buat laporan), empty state "Belum ada proyek…" | project-open-*, project-archive-*, project-detail-* |
| Laporan (REPORTS) | Semua laporan, detail laporan (ringkasan, foto, field tambahan), preview, watermark settings, hapus (konfirmasi) | report detail/edit-report-fields, camera-needs-report-create dialog |
| Kamera | Capture ke laporan aktif (wajib 1 laporan — dialog penjelasan bila kosong), multi-foto, strip pratinjau | bottom-nav-camera, dashboard-capture |
| Template (TEMPLATES) | Galeri 8 bawaan (semua/sales/servis/inspeksi/proyek filter, cari), detail+pratinjau, Template Saya (0/3 custom), kelola (rename/duplikat/hapus + konfirmasi), impor DOCX (+diagnostik) | template-library-list, create-custom-template (sticky CTA), import-docx-template |
| Template Start/Studio | Mulai kosong, preset studio, duplikasi bawaan (8), quick builder | quick-builder-* (398 tags incl. field type/move, photo mode/columns, checklist) |
| Template Editor | Preview penuh (tap elemen -> Properti elemen), Tambah Blok, outline blok (drag + Naik/Turun), duplikat/hapus blok, undo/redo, halaman manual vs overflow, canvas bebas, logo (ukuran/posisi), footer | template-editor-full-preview, custom-field-*, photo-block-category-*, add-template-block-* |
| Try-fill / Coba Isi | Isi contoh per tipe field, validasi | TemplateTryFillScreen |
| Ekspor | PDF multi-halaman (job + recovery), kualitas PDF opsional, tujuan SAF, watermark foto per laporan | ProductPdfExport* |
| Pengaturan | Tema (sistem/terang/gelap), nama petugas default, kualitas PDF, watermark default | app-settings-screen |

## Critical user flows (must survive redesign)
1. Foto -> laporan aktif -> template -> PDF offline (core; kamera tidak boleh menyimpan foto lepas).
2. Duplikasi template bawaan -> edit blok -> simpan revisi -> pakai di laporan (revisi ter-pin per laporan).
3. Draf editor pulih setelah keluar proses (atomic local draft).
4. Impor DOCX -> validasi placeholder -> pratinjau -> simpan; file rusak ditolak dengan pesan jelas.

## Root causes for "UI feels mediocre" (from prior HOME_C audit + current screenshots)
- Pre-redesign: hero mint besar mendominasi Beranda; FAB melayang menimpa tombol/kartu (project-create, Buat Template); tipografi Material default campur ukuran lama (28-36sp judul) tanpa skala yang disengaja.
- Editor: fitur kaya (blok, properti, halaman, canvas) menumpuk dalam satu layar scroll — beban kognitif tinggi, hierarki properti vs preview bersaing.
- Inconsistency historis: radius campur (12/16/18/20/24), palet di luar token FigCraft — sudah diseragamkan di TemplateWorkspaceTheme (sesi sebelumnya) tapi konsistensi visual editor belum diaudit sebagai satu sistem.

## Representative page for Phase 8 exploration
**Template Editor** (`CustomTemplateEditorScreen`, ~1150 baris + kartu blok): halaman paling kompleks, membedakan FotoLapor, dan tempat redesign paling berdampak. Beranda sudah punya kandidat HOME_A/B/C di FigCraft (C terpilih & terimplementasi) — tidak diulang.
