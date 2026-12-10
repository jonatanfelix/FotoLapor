---
status: final
stepsCompleted: [1, 2, 3, 4]
inputDocuments:
  - briefs/brief-FotoLapor-2026-10-24/brief.md
  - prds/prd-FotoLapor-2026-10-24/prd.md
  - architecture/architecture-FotoLapor-2026-10-24/ARCHITECTURE-SPINE.md
  - architecture/architecture-FotoLapor-2026-10-24/ARCHITECTURE-PROPOSAL.md
  - architecture/architecture-FotoLapor-2026-10-24/ADR-001-docx-import.md
  - architecture/architecture-FotoLapor-2026-10-24/ADR-002-pdf-rendering.md
  - architecture/architecture-FotoLapor-2026-10-24/ADR-003-local-storage.md
  - architecture/architecture-FotoLapor-2026-10-24/TEMPLATE-ENGINE.md
  - architecture/architecture-FotoLapor-2026-10-24/DOCX-COMPATIBILITY.md
  - architecture/architecture-FotoLapor-2026-10-24/DATA-MODEL.md
  - architecture/architecture-FotoLapor-2026-10-24/WORD-TEMPLATE-GUIDE.md
  - architecture/architecture-FotoLapor-2026-10-24/examples/FotoLapor-Contoh-Template.docx
  - architecture/architecture-FotoLapor-2026-10-24/RISK-REGISTER.md
  - architecture/architecture-FotoLapor-2026-10-24/TEST-STRATEGY.md
  - architecture/architecture-FotoLapor-2026-10-24/IMPLEMENTATION-ROADMAP.md
  - architecture/architecture-FotoLapor-2026-10-24/DECISION-LOG.md
  - ux-designs/ux-FotoLapor-2026-10-24/DESIGN.md
  - ux-designs/ux-FotoLapor-2026-10-24/EXPERIENCE.md
---

# FotoLapor - Epic Breakdown

## Overview

This document contains the installed BMAD workflow's Step 1 inventory, user-approved Step 2 epic list/FR coverage map, and the complete Step 3 story backlog. Stories remain unreviewed individually. Gate 0 and a limited 20-photo API36 DOCX/PDF experiment now have evidence; full product, camera, persistence, and broader Word behavior remain unverified.

## Requirements Inventory

### Functional Requirements

FR-1: The user can create a report from a built-in or saved custom template and set title, date, staff, and optional location; the report pins the template ID, schema format, immutable content revision, and canonical definition hash.

FR-2: Reports, photos per report, and PDF exports have no artificial application quota; physical device capacity is the only limit, and low storage never triggers automatic deletion. Report/photo deletion requires explicit scope confirmation, waits for related jobs to finish/cancel, removes only named FotoLapor-owned copies, leaves external source and completed SAF PDFs untouched, and exposes retryable `DELETE_PENDING` cleanup failures.

FR-3: The user can set one active report session; successful camera captures are automatically attached to that report without reselecting from a gallery, and committed photos/reports survive process restart.

FR-4: The user can capture with the in-session camera or import user-selected photos through Android Photo Picker/SAF; durable imports are copied to app-private storage, and unavailable offline providers fail visibly without creating fake records.

FR-5: Each photo records stable IDs, report ID, capture/import times, order, orientation, category, caption, source and processing state, and optional location; EXIF orientation is corrected without changing the original. Device GPS and EXIF-GPS reading are independent per-report opt-ins, both off by default; absent metadata stays absent.

FR-6: The user can manually reorder photos, change category/caption and fit/crop placement, and retain changes across restart; AUTO order is `(captureTimeUtc ?: importedAt, photoId)`, MANUAL persists a complete contiguous order and later photos append by commit order; versioned `PhotoPlacementV1` drives matching preview/PDF geometry and is pinned in export snapshots.

FR-7: The user configures metadata watermarks per report, separately from fixed PDF branding; template defaults are copied once, report configuration is authoritative, GPS watermark is independently off by default, and only derivatives are watermarked (EXIF GPS stripped from derivatives).

FR-8: Eight reusable built-in templates are available offline: Kunjungan Sales, Teknisi AC, Progres Proyek, Inspeksi Lokasi, Cleaning Service, Maintenance, Instalasi Perangkat, and Dokumentasi Umum.

FR-9: The user can create simple custom templates or import compatible DOCX templates; Free can save at most three custom templates, built-ins do not count, the fourth save is blocked with an actionable choice, and no payment/Pro system is implemented before core stability.

FR-10: The app validates selected DOCX packages, detects and displays known and unknown FotoLapor placeholders/unsupported structures, shows a representative preview, and saves only after explicit confirmation; invalid/unsupported imports never persist partially.

FR-11: The user maps photo categories to `FOTO_LIST`, `FOTO_GRID:n`, `FOTO_SEBELUM`, and `FOTO_SESUDAH`; resolution and ordering are deterministic, empty/unmapped content is warned before export, and repeated collections paginate without clipping or overlap.

FR-12: Each template has a schema-format version and separate immutable content revision/canonical hash; edits create new revisions, while existing reports/export jobs retain the exact pinned definition; migrations are explicit and unsupported formats fail visibly.

FR-13: Preview and PDF use the same immutable Layout Plan; page order, content order, size, and reserved footer geometry are consistent.

FR-14: Text, tables, supported headers/logos, and repeated photos flow across pages without overlap/clipping; the feasibility fixture uses 20 mixed portrait/landscape photos and the generated PDF must open.

FR-15: Every final PDF page receives one fixed, small `Generated with FotoLapor` footer from the export engine; template and settings cannot remove it, it does not overlap content, and it remains distinct from photo watermarks.

FR-16: The user exports without quota, observes progress, cancels, saves by SAF, and shares only a completed PDF. A stable snapshot covers report revision, exact template revision/definition, full photo order/placement, and watermark settings; background exports use WorkManager foreground progress/cancel notification, picker dismissal retains verified output in `AWAITING_DESTINATION`, revoked access requires `DESTINATION_PERMISSION_REQUIRED`, and failed/partial copies are never success. Deferred SAF copy may be queued only after returned read/write flags are successfully retained with `takePersistableUriPermission`; otherwise copy promptly while the temporary grant is valid or request a new destination.

FR-17: Core report, capture, template, preview, compression, and PDF operations work from local data in airplane mode without account, backend, cloud, network/API, AI/ML/LLM, advertising, analytics, or telemetry, whether bundled, local, or networked.

FR-18: Camera/location permissions are just-in-time; location sources are opt-in; Photo Picker/SAF avoids broad storage access; reports, photos, templates, databases, export snapshots, and settings are excluded from Android cloud backup and device-to-device transfer by default until an explicit policy is approved.

### NonFunctional Requirements

NFR-1 — Offline: automated airplane-mode tests prove that core operations using local files complete without network; missing external provider bytes produce a visible recoverable error.

NFR-2 — Performance/memory: never decode all full-resolution photos simultaneously; use sampled derivatives/sequential processing and measure memory, time, PDF bytes, and integrity for 10/50/100/300 photos on a named emulator/device profile; set numeric limits after baseline and before Gate 5.

NFR-3 — Responsiveness: import, decode, compression, layout, and PDF work run off the main thread; visible progress and cancellation do not freeze navigation.

NFR-4 — Reliability: file/metadata transitions have durable states; app restart recovers reports/jobs; low-storage, IO, cancellation, and process death do not report partial output as success.

NFR-5 — Data integrity: photo originals remain byte-for-byte unchanged and are not automatically deleted; duplicates can be retained; derivatives are separately addressable and regenerable.

NFR-6 — DOCX security: treat ZIP/XML as untrusted; use one strict canonical OPC resolver for validation, relationship resolution, and ZIP lookup; enforce actual-byte, entry, expansion, part, XML depth/node, and decoded-image pixel limits; reject aliases/traversal, external relationships, DTD/entities, malformed packages, and unsupported structures without unbounded allocation or partial saves.

NFR-7 — Privacy: no network/cloud/ads/analytics/telemetry SDKs or local collection; device GPS, EXIF-GPS extraction, and GPS watermark are separate opt-ins (off by default); derivatives strip EXIF GPS; diagnostics are centrally redacted; report data stays out of cloud backup/device transfer by default.

NFR-8 — Accessibility: meaningful TalkBack labels/roles, at least 48dp targets, non-color-only state, scalable text, usable focus/reading order, accessible reorder and crop controls, and non-repetitive capture/export announcements.

NFR-9 — Dependency/license footprint: audit licenses, transitive dependencies, merged manifest, APK delta, runtime behavior, and memory for each added library; no library is selected by popularity alone.

### Additional Requirements

- Product stack remains Kotlin/Compose/Material 3, CameraX, Room, DataStore, WorkManager, Android Canvas/Bitmap, `PdfDocument`, SAF/Photo Picker, JUnit/Android tests. POC exercises Compose, the bounded DOCX parser, and `PdfDocument`; CameraX, Room, DataStore, WorkManager, Photo Picker/SAF flows, and product persistence are not implemented.
- POC toolchain tested: JDK17, KGP2.3.21, AGP8.13.2, Gradle8.13, compile SDK API36, Build Tools35.0.0, Compose BOM2026.06.01. Clean build and API36 instrumentation passed; KGP2.4.21 trial failed during D8/R8 Kotlin-metadata processing. API36 system image is stable. This tuple is POC evidence, not final product/release lock. WorkManager2.12.0 implies minSdk24, while the temporary harness minSdk23; final minSdk/device-fleet decision remains open.
- Use an offline-first layered design: UI observes repositories; use cases own mutations; Room owns structured metadata; app-private files own original/derived media and temporary exports; DataStore is for small settings. No network repository exists in MVP.
- Preserve immutable originals; sampled derivatives handle orientation/compression/watermark; stable IDs, deterministic total order, report/template-content revision pins, schema-versioned templates, and safe file/DB recovery are required.
- DOCX is untrusted OPC ZIP/XML. Only a declared compatibility subset is accepted; validate relationships, streaming byte limits and safe XML configuration; reject unsupported features; save normalized internal blocks only after preview and explicit user confirmation. No claim of universal Word fidelity.
- Compare Apache POI, poi-tl, docx4j, bounded OOXML parsing, internal JSON/block model as canonical representation, and PDF positional templates as an explicitly non-equivalent alternative. Measure Android build compatibility, APK delta, RAM/time, license, repeat/pagination, layout fidelity, and offline conversion on the same emulator before final selection. The bounded parser has only one-fixture POC evidence; POI/poi-tl/docx4j were not emulator-tested, and no third-party DOCX dependency is approved.
- A single shared Layout Plan drives POC layout/PDF; `PdfDocument` produced an 8-page offline fixture, but it does not promise constant memory. Durable job state/retry, SAF output and preview/PDF production contract remain unimplemented.
- Build and verify the Gate 2 POC before full UI: the bounded DOCX→20 mixed-photo→offline PDF fixture experiment ran on API36 and passed its technical checks. Formal Gate 2 remains blocked until Gate 1 approval and the documented library/security/stress gaps are resolved or explicitly accepted.
- Use official Android Emulator as baseline; capture APK install/launch, screenshots, logcat and PDF page evidence. Performance tests must cover 10/50/100/300 photos; Maestro is optional and not yet assessed/installed.
- Do not add broad storage, internet, AI/ML/LLM, analytics/telemetry (local or network), advertising, cloud, or payment SDKs. Request location only after opt-in. Audit manifest and Android backup rules.
- Use typed actionable errors through one SafeDiagnosticMapper; release/persisted diagnostics exclude filenames, paths, URIs, raw XML/tokens, GPS, and provider exception strings; protect sources on cancellation, process death, low storage, corruption, and SAF failure.

### UX Design Requirements

UX-DR1: Use a practical native Material 3 single-column phone UI with safe insets, semantic colors and standard typography; do not invent brand palette/logo or decorative PDF-like chrome before assets/brand decisions exist.

UX-DR2: Honor Android font scaling; keep captions, report identity, capture time, errors, and export state legible without losing primary actions.

UX-DR3: Implement the documented information architecture: report list, template picker, report detail, camera, photo review, page preview, export, template management/import, and settings; switching the active report is always explicit.

UX-DR4: A report row shows title/date/status; starting another report never removes a draft. Template selection identifies built-in/custom in text and shows saved custom count; a fourth custom template save is blocked without automatic deletion.

UX-DR5: Keep active report identity visible on camera and review; capture is a direct action, commits file/metadata before success feedback, and returns to the same report session without a gallery re-selection step.

UX-DR6: Photo rows/grids expose thumbnail, order, category, caption, and watermark controls; manual order persists. Reordering must offer accessible move-up/move-down actions, not drag-only controls.

UX-DR7: DOCX import displays progress, supported features, recognized/unknown tokens, unsupported structures, category mapping, and a representative preview before Save; prevent duplicate submit and leave existing templates unchanged on failure.

UX-DR8: Page preview mirrors PDF page order and reserved footer band; keep warnings visible until resolved or explicitly accepted; the PDF footer remains visually separate from template content.

UX-DR9: Export UI shows durable stage/progress, allows navigation/cancel, offers retry from a saved snapshot after interruption, and exposes share only after successful output completion.

UX-DR10: Use short, direct Bahasa Indonesia microcopy that names saved data, the specific failure, and the next action; never say upload/cloud/AI is happening.

UX-DR11: Provide explicit states and recovery for no reports, permission denial, location disabled, import validation, unknown placeholder, unsupported DOCX, unavailable offline source, low storage/corrupt photo, export interruption/failure, and successful share/save.

UX-DR12: Every interactive control has a meaningful TalkBack label and role; targets are at least 48dp; status is not color-only; font scaling preserves capture/save/cancel/export access.

UX-DR13: Preserve logical visual/read/focus order; dialogs return focus to their initiator; announce capture/export state changes without repeatedly interrupting the user.

UX-DR14: Deleting a photo reference or report requires explicit confirmation and must not silently delete the original source file; explain any separate deletion of app-owned copies.

### FR Coverage Map

FR-1: Epic 1 — Create a report from a built-in template; custom-template selection is added by Epic 2.
FR-2: Epic 1 — Unlimited reports/photos/PDFs, device-capacity handling, and safe deletion lifecycle.
FR-3: Epic 1 — Active report session and automatic capture association.
FR-4: Epic 1 — Camera and local Photo Picker/SAF photo import.
FR-5: Epic 1 — Photo metadata, orientation, timestamps, and optional location.
FR-6: Epic 1 — Manual order, captions/categories, and persistent photo placement.
FR-7: Epic 1 — Per-report photo watermark, distinct from PDF branding.
FR-8: Epic 1 — Eight reusable built-in templates.
FR-9: Epic 2 — Simple custom templates, three-slot Free limit, and compatible DOCX import.
FR-10: Epic 2 — DOCX validation, placeholders, unsupported-feature reporting, and preview-before-save.
FR-11: Epic 2 — User category mapping for list/grid/before/after photo flows.
FR-12: Epic 2 — Schema migration and immutable custom-template content revisions.
FR-13: Epic 1 — Shared preview/PDF Layout Plan and footer geometry.
FR-14: Epic 1 — Flowing tables, headers/logos, and repeated photos across pages.
FR-15: Epic 1 — Unremovable `Generated with FotoLapor` footer on every PDF page.
FR-16: Epic 1 — Progress, cancel/recovery, SAF save/share, and destination grant safety.
FR-17: Epic 1 — Offline operation and prohibition of AI/network/ads/analytics/telemetry.
FR-18: Epic 1 — Just-in-time permissions, local storage, and backup exclusions.

## Epic List

### Epic 1: Dokumentasikan Pekerjaan Lapangan Offline dan Bagikan sebagai PDF Profesional
Pengguna dapat membuat laporan dari template bawaan, mengambil atau mengimpor foto tanpa memilih ulang hasil kamera, mengatur metadata dan urutan, meninjau halaman, lalu menghasilkan dan membagikan PDF profesional secara offline. Foto asli tetap terlindungi; setiap halaman PDF memuat footer FotoLapor.
**FRs covered:** FR-1, FR-2, FR-3, FR-4, FR-5, FR-6, FR-7, FR-8, FR-13, FR-14, FR-15, FR-16, FR-17, FR-18.
**Implementation notes:** Epic ini tetap berguna sendiri dengan delapan template bawaan. Gate 0 lalu POC DOCX/PDF 20 foto dan kasus DOCX tidak kompatibel wajib sebelum UI penuh; POC adalah feasibility gate, bukan epic teknis atau pengganti DOCX import.

### Epic 2: Buat, Impor, dan Gunakan Template Laporan Sendiri
Pengguna dapat membuat template sederhana atau mengimpor DOCX yang kompatibel, memetakan placeholder foto ke kategori, memeriksa dukungan dan preview, lalu menyimpan serta memakai ulang template secara offline; template kustom gratis dibatasi tiga.
**FRs covered:** FR-9, FR-10, FR-11, FR-12.
**Implementation notes:** Epic ini membangun pada report, template, Layout Plan, dan export flow Epic 1; setelah selesai, pengguna dapat memakai template kustom tanpa epic masa depan. Pemisahan tetap dipilih meski Template/Renderer berbagi komponen karena built-in flow harus tetap bernilai sendiri, sedangkan parser DOCX adalah risiko format/security yang ditahan di Gate 2 sebelum UI; Gate 2 memberi feedback untuk compatibility profile sebelum perluasan DOCX. NFR berlaku lintas epic; NFR-6 terutama berlaku di sini.

**Dependency:** Epic 1 menghasilkan alur laporan/PDF lengkap dan tetap berguna tanpa Epic 2. Epic 2 bergantung pada fondasi tersebut, tetapi merupakan hasil pengguna yang lengkap, bukan lapisan teknis terpisah.

## Epic 1: Dokumentasikan Pekerjaan Lapangan Offline dan Bagikan sebagai PDF Profesional

Pengguna membuat laporan dari template bawaan, mendokumentasikan pekerjaan dengan foto tanpa internet, meninjau layout, lalu menghasilkan dan membagikan PDF berfooter FotoLapor. **Gate 0 dan Gate 1 harus lulus sebelum POC Gate 2; Gate 2 wajib lulus sebelum implementasi UI produk.**

### Story 1.1: Membuat dan Melanjutkan Draft dari Template Bawaan (FR-1, FR-3, FR-8, FR-17)

As a pekerja lapangan,
I want membuat laporan dari template bawaan dan melanjutkannya setelah aplikasi dibuka kembali,
So that saya dapat menyiapkan laporan tanpa internet.

**Acceptance Criteria:**

**Given** aplikasi dalam mode pesawat dan daftar template bawaan tersedia
**When** pengguna memilih satu template, mengisi judul, tanggal, nama petugas, serta lokasi opsional, lalu menyimpan
**Then** tepat satu laporan `DRAFT` dibuat dengan ID stabil dan pin `templateId`, `schemaVersion`, immutable `contentRevision`, serta `canonicalDefinitionHash`, lalu menjadi sesi aktif tanpa kuota laporan buatan aplikasi
**And** tidak ada login, jaringan, pembayaran, atau batas selain kapasitas perangkat

**Given** laporan telah tersimpan
**When** aplikasi ditutup paksa lalu dibuka kembali
**Then** laporan dan metadata yang sama terlihat tepat satu kali dan sesi dapat dilanjutkan
**And** tidak ada laporan duplikat yang dibuat oleh pemulihan sesi

**Given** pengguna membuka pemilih template bawaan saat offline
**When** daftar template ditampilkan
**Then** delapan pilihan bernama Kunjungan Sales, Teknisi AC, Progres Proyek, Inspeksi Lokasi, Cleaning Service, Maintenance, Instalasi Perangkat, dan Dokumentasi Umum selalu tersedia
**And** template bawaan tidak mengonsumsi slot kustom atau memerlukan akun/pembayaran

**Given** daftar laporan memiliki draft tersimpan
**When** pengguna meninjau daftar atau berpindah sesi
**Then** setiap baris menampilkan judul/tanggal/status, perpindahan laporan aktif selalu eksplisit, dan draft lain tidak dihapus
**And** layar memakai single-column Material 3, safe insets, tipografi/warna sistem, dan tanpa logo/palet dekoratif yang belum disetujui

**Given** belum ada laporan
**When** pengguna membuka daftar laporan
**Then** empty state menjelaskan bahwa belum ada laporan dan menawarkan aksi memilih template bawaan
**And** tidak ada contoh palsu atau draft yang dibuat otomatis

**Given** pengguna memakai kontrol atau menerima error
**When** dialog/feedback ditampilkan
**Then** microcopy Bahasa Indonesia yang singkat menyebut data, masalah, dan aksi berikutnya; kontrol berlabel TalkBack, target minimal 48dp, teks scalable, dan status tidak hanya berbasis warna
**And** dialog mengembalikan fokus ke pemanggil dan pengumuman status tidak berulang tanpa perubahan

**Given** manifest Android dan dependency graph app dasar diperiksa
**When** build pertama yang siap dirilis dibuat
**Then** app tidak memiliki izin `INTERNET`; dependency graph tidak berisi integrasi akun/backend/cloud/AI-ML-LLM/iklan/analytics/telemetry/pembayaran
**And** tidak ada pengumpulan data lokal atau telemetri; mode pesawat menjadi baseline uji setiap fitur lokal

### Story 1.2: Mengambil Foto ke Laporan Aktif (FR-3, FR-5, FR-17)

As a teknisi lapangan,
I want mengambil beberapa foto langsung ke laporan aktif,
So that setiap bukti kerja tercatat tanpa memilih ulang foto dari galeri.

**Acceptance Criteria:**

**Given** laporan aktif dipilih dan perangkat berada dalam mode pesawat
**When** pengguna membuka kamera
**Then** izin kamera diminta saat fitur digunakan dan identitas laporan aktif tetap terlihat
**And** penolakan izin memberi aksi pemulihan berbahasa Indonesia tanpa crash atau kehilangan draft

**Given** kamera diizinkan dan foto berhasil diambil
**When** file dan metadata disimpan
**Then** `photoId`, `reportId`, `sourceKind=CAMERA`, `sourceRelativePath` privat, hash/MIME/bytes/dimensi sumber, `captureTimeUtc` opsional, `importedAt`, orientasi, urutan awal, dan processing state tersimpan untuk laporan yang dipin
**And** sukses baru diumumkan setelah Foto Asli dan metadata commit; lokasi tetap kosong tanpa persetujuan, Foto Asli byte-identical, dan tidak ada batas jumlah foto per laporan

**Given** aplikasi berhenti setelah commit foto
**When** pengguna membuka kembali laporan
**Then** foto tetap ada dan terikat pada laporan yang sama tanpa langkah pemilihan ulang
**And** foto tidak dapat tersimpan ke sesi lain akibat pergantian laporan selama capture

### Story 1.3: Mengimpor Foto Lokal Tanpa Mengubah Sumber (FR-4, FR-5, FR-17, FR-18)

As a surveyor,
I want mengimpor foto yang sudah ada lewat Photo Picker atau SAF,
So that dokumentasi lama dapat dimasukkan tanpa memberi akses storage luas.

**Acceptance Criteria:**

**Given** pengguna memilih satu atau beberapa foto lokal saat offline
**When** impor selesai
**Then** source bytes disalin ke `sourceRelativePath` privat dengan `sourceKind=PICKER_IMPORT`, `sourceSha256`, MIME/ukuran/dimensi, `importedAt`, orientasi EXIF, dan processing state sebelum foto dianggap tersimpan
**And** sumber eksternal tidak berubah, URI provider tidak dianggap durable, impor/copy berjalan off-main dengan progress batch, dan tidak ada batas jumlah foto buatan aplikasi

**Given** provider tidak dapat menyediakan bytes saat offline atau file rusak
**When** impor dicoba
**Then** aplikasi menampilkan alasan dan aksi pemulihan, tidak membuat record foto palsu, dan tidak menulis log yang memuat path/URI mentah
**And** laporan serta foto lain tetap dapat digunakan

**Given** foto memiliki orientasi EXIF atau metadata waktu yang hilang
**When** thumbnail dan metadata foto ditampilkan
**Then** orientasi dibaca benar tanpa menimpa Foto Asli dan waktu kosong tetap kosong sampai aturan AUTO menggunakan fallback yang ditetapkan
**And** aplikasi tidak meminta `MANAGE_EXTERNAL_STORAGE`

### Story 1.4: Mengatur Catatan, Kategori, dan Urutan Foto (FR-5, FR-6)

As a pengawas proyek,
I want mengubah catatan, kategori, dan urutan foto,
So that isi laporan mengikuti urutan pekerjaan yang sebenarnya.

**Acceptance Criteria:**

**Given** laporan lokal dibuka offline dan foto memiliki waktu capture tersedia atau tidak tersedia
**When** urutan AUTO dihitung
**Then** urutan deterministik memakai `(captureTimeUtc ?: importedAt, photoId)`
**And** query repository dan UI memakai satu comparator bersama; tidak ada layer lain yang menyortir ulang

**Given** pengguna melakukan reorder manual
**When** urutan disimpan
**Then** seluruh ID foto tersimpan sebagai urutan lengkap tanpa duplikasi/gap dan mode menjadi `MANUAL`
**And** foto baru ditambahkan berdasarkan urutan commit sampai pengguna mengubah urutan lagi

**Given** pengguna membuka review foto dalam laporan aktif
**When** daftar/grid foto ditampilkan
**Then** identitas laporan tetap terlihat; setiap foto menunjukkan thumbnail, capture time dalam zona waktu tampilan yang konsisten, urutan, kategori, dan caption
**And** metadata bertahan setelah restart, duplikat hanya memberi peringatan, dan reorder dapat dilakukan dengan aksi aksesibel move-up/move-down

### Story 1.5: Mengatur Fit, Crop, dan Posisi Foto (FR-6)

As a teknisi,
I want mengatur cara foto masuk ke frame laporan,
So that objek penting terlihat tanpa mengubah foto sumber.

**Acceptance Criteria:**

**Given** laporan lokal dan foto diproses offline dengan frame laporan tersedia
**When** pengguna memilih `CONTAIN`
**Then** seluruh foto berorientasi EXIF ditampilkan dengan rasio aspek terjaga dan tanpa peregangan
**And** nilai default `PhotoPlacementV1` adalah center/zoom 1×

**Given** pengguna memilih `COVER` dan mengatur focal point/zoom
**When** posisi disimpan
**Then** koordinat focal berada pada rentang 0–10000 dan zoom 1000–4000 permille pada bidang sumber berorientasi EXIF
**And** crop di-clamp ke batas gambar, perubahan menaikkan revisi laporan, dan invalid value ditolak

**Given** placement diubah pada foto dengan EXIF orientation 0/90/180/270
**When** nilai `PhotoPlacementV1` diserialisasi, dibaca kembali, dan crop resolver deterministik diuji pada fixture portrait/landscape
**Then** hasil crop yang sama mematuhi batas frame, rasio aspek, focal point, dan zoom tanpa peregangan
**And** Foto Asli byte-identical; kontrol crop dapat dipakai dengan TalkBack dan aksi selain gesture/drag saja

### Story 1.6: Mengatur Watermark Foto dan Persetujuan Lokasi (FR-5, FR-7, FR-18)

As a petugas lapangan,
I want memilih metadata yang ditampilkan pada watermark foto dan mengontrol penggunaan lokasi,
So that laporan informatif tanpa membocorkan lokasi secara tidak sengaja.

**Acceptance Criteria:**

**Given** template memiliki default watermark dan laporan baru dibuat offline
**When** konfigurasi disalin saat pembuatan laporan, lalu pengguna membuka Pengaturan Laporan
**Then** default hanya disalin satu kali saat laporan dibuat dan layar menampilkan konfigurasi watermark foto yang authoritative untuk tanggal/waktu, lokasi, petugas, pekerjaan, serta catatan custom
**And** perubahan menaikkan revisi laporan; model watermark foto terpisah dari branding PDF tetap dan tidak menyediakan kontrol untuk mengubah/menghapusnya

**Given** pengguna meninjau foto dalam laporan aktif
**When** ia memilih aksi `Watermark` dari baris/grid foto
**Then** Pengaturan Laporan membuka konfigurasi report-wide yang sama, tanpa override berbeda per foto, dan kembali ke laporan yang sama setelah disimpan
**And** aksi/status field berlabel aksesibel dan perubahan menaikkan revisi laporan

**Given** persetujuan lokasi belum diaktifkan
**When** foto diambil atau diimpor
**Then** lokasi perangkat dan GPS EXIF tidak dibaca secara default, tidak ada prompt izin lokasi sebelum pengguna mengaktifkan GPS perangkat, GPS watermark off, dan capture tetap berjalan bila izin ditolak
**And** baca GPS perangkat, baca GPS EXIF, dan tampilkan GPS watermark merupakan tiga pilihan terpisah

**Given** foto memerlukan turunan untuk dirender dan pilihan GPS tetap terpisah
**When** turunan dibuat
**Then** turunan sampled/compressed dibuat off-main pada path terpisah yang dapat dibuat ulang, hanya menampilkan lokasi yang diizinkan, dan tidak menanam EXIF GPS
**And** Foto Asli byte-identical; pencabutan izin menghapus koordinat cache dan membuat ulang turunan yang terpengaruh

### Story 1.7: Meninjau Preview dan Pagination Laporan (FR-13, FR-14, FR-15)

As a pengguna,
I want meninjau halaman laporan sebelum ekspor,
So that saya dapat menemukan layout yang terpotong atau tidak sesuai.

**Acceptance Criteria:**

**Given** laporan lokal, template bawaan valid, dan perangkat offline
**When** pengguna membuka Preview
**Then** halaman, urutan foto, teks, tabel, header/logo yang didukung, dan margin berasal dari satu Layout Plan immutable
**And** warning konten kosong/tidak terpetakan tetap terlihat sampai diselesaikan atau disetujui eksplisit; error blocking menahan status valid

**Given** template bawaan memiliki aturan field/foto dan laporan memuat metadata/foto
**When** Layout Plan dihitung
**Then** nilai scalar berasal dari laporan, foto ditempatkan sesuai kategori/aturan template dan urutan efektif tanpa AI
**And** foto yang tidak terpetakan tetap ditampilkan sebagai warning dan tidak dibuang diam-diam

**Given** konten memerlukan beberapa halaman
**When** pagination dihitung
**Then** tidak ada konten melewati body/footer bounds, foto tidak saling tumpang tindih, dan area footer tetap kosong bagi template
**And** semua halaman memperlihatkan ruang bagi satu footer tetap `Generated with FotoLapor`

**Given** pengguna memperbesar font sistem atau menggunakan TalkBack
**When** preview dan warning dibaca
**Then** urutan baca/fokus konsisten, status tidak hanya dibedakan dengan warna, dan aksi inti tetap tersedia
**And** layout dihitung tanpa memblokir main thread, warning menyebut masalah dan aksi, serta perubahan data merefresh revisi terbaru

### Story 1.8: Menghasilkan PDF Offline Tanpa Kuota dengan Footer Wajib (FR-2, FR-14, FR-15, FR-16)

As a pengguna,
I want menghasilkan PDF dari laporan yang telah ditinjau,
So that saya dapat menyerahkan dokumentasi kerja yang konsisten dan profesional.

**Acceptance Criteria:**

**Given** preview lolos validasi dan perangkat offline
**When** ekspor dimulai
**Then** job membekukan revisi laporan, definisi/revisi template, urutan/placement foto, dan konfigurasi watermark dalam snapshot
**And** tidak ada kuota aplikasi untuk jumlah ekspor; kapasitas fisik saja yang membatasi dan PDF privat sementara baru siap setelah close serta validasi halaman/bytes berhasil

**Given** PDF selesai dibuat
**When** setiap halaman dibuka untuk verifikasi
**Then** setiap halaman memuat tepat satu `Generated with FotoLapor` pada posisi tetap tanpa overlap
**And** template, pengaturan, dan user watermark tidak dapat mengubah/menonaktifkan footer; PDF cocok dengan preview dan terbuka melalui `PdfRenderer`

**Given** foto perlu didekode untuk layout/PDF
**When** ekspor dijalankan
**Then** pemrosesan berlangsung off-main dengan sampled derivative dan tidak memuat semua bitmap resolusi penuh sekaligus
**And** kegagalan IO/ruang penuh menampilkan error dan retry yang jelas, tidak membagikan file parsial, serta tidak menghapus Foto Asli

### Story 1.9: Memantau dan Memulihkan Ekspor Latar Belakang (FR-16)

As a pengguna,
I want melihat progres dan melanjutkan ekspor jika aplikasi dipindah ke background,
So that proses ekspor yang lama tidak hilang tanpa status.

**Acceptance Criteria:**

**Given** ekspor dimulai oleh pengguna lalu aplikasi masuk background
**When** pekerjaan perlu berlanjut
**Then** WorkManager memakai foreground execution dan notifikasi progress/cancel dengan tipe `dataSync` yang sesuai target Android
**And** progres/status juga terbaca di aplikasi, navigasi tidak freeze, dan aksi TalkBack/focus order tersedia

**Given** notifikasi ditolak atau OS menghentikan proses
**When** aplikasi dibuka kembali
**Then** status/progres dan aksi tersedia di aplikasi, job tidak mengklaim sukses parsial, dan retry memakai snapshot yang sama
**And** pembatalan menghasilkan status terminal yang terlihat tanpa menghapus sumber

**Given** beban 10/50/100/300 foto tersedia di emulator bernama
**When** matriks reliabilitas dijalankan
**Then** waktu, PSS/heap, ukuran PDF, urutan, responsivitas, ANR/crash, restart, cancel, dan storage pressure direkam
**And** batas numerik diset setelah baseline sebelum Gate 5, bukan diklaim dari rancangan

### Story 1.10: Menyimpan dan Membagikan PDF melalui SAF (FR-16, FR-17, FR-18)

As a pengguna,
I want menyimpan lalu membagikan PDF yang sudah terverifikasi,
So that penerima memperoleh file lengkap tanpa layanan cloud FotoLapor.

**Acceptance Criteria:**

**Given** PDF privat telah terverifikasi
**When** pengguna membuka SAF CreateDocument
**Then** status `AWAITING_DESTINATION` bertahan saat picker dibatalkan tanpa merender ulang
**And** file privat yang selesai tetap tersedia untuk retry

**Given** provider mengembalikan grant persistable dan read/write flags
**When** aplikasi menyiapkan deferred copy
**Then** hanya flags yang dikembalikan dipertahankan dengan `takePersistableUriPermission` dan dicatat; grant dilepas setelah job terminal
**And** jika grant persistable tidak tersedia/gagal, copy tidak diantrekan tertunda dan hanya dicoba segera selama grant sementara berlaku

**Given** akses URI hilang atau provider gagal saat menulis
**When** copy/retry dijalankan
**Then** job masuk `DESTINATION_PERMISSION_REQUIRED`, meminta tujuan baru, menyimpan PDF privat, dan tidak membuka aksi share
**And** hanya write/flush/close berhasil yang mengubah state menjadi `SUCCEEDED`; hanya output lengkap yang dapat dikirim ke Android Sharesheet

### Story 1.11: Menghapus Laporan/Foto dengan Konfirmasi dan Pemulihan (FR-2, FR-18)

As a pemilik laporan,
I want menghapus salinan kerja secara eksplisit tanpa menyentuh sumber eksternal,
So that saya dapat mengelola kapasitas perangkat dengan aman.

**Acceptance Criteria:**

**Given** pengguna memilih hapus laporan/foto
**When** dialog konfirmasi ditampilkan
**Then** dialog menamai tepat FotoLapor-owned original, derivative, snapshot, dan private PDF output yang akan dihapus
**And** file sumber eksternal dan PDF yang telah disalin ke SAF tetap utuh

**Given** Export Job terkait masih nonterminal
**When** pengguna meminta hapus
**Then** penghapusan ditunda sampai job selesai/dibatalkan dan laporan aktif dinonaktifkan sebelum capture baru dapat dimulai
**And** metadata commit memvalidasi kembali report ID yang dipin

**Given** cleanup gagal atau proses berhenti
**When** aplikasi dipulihkan
**Then** `DELETE_PENDING` bertahan, cleanup idempotent dapat dicoba ulang, dan tombstone hanya dilepas setelah file app-private dipastikan tidak ada
**And** ruang rendah menampilkan error tanpa auto-delete file/laporan/sumber lain; kapasitas fisik perangkat saja membatasi jumlah data, dan backup Android/device transfer mengecualikan reports, photos, templates, database, snapshots, settings

## Epic 2: Buat, Impor, dan Gunakan Template Laporan Sendiri

Pengguna dapat menyusun template sederhana atau mengimpor DOCX yang kompatibel, memetakan placeholder foto, memeriksa preview, menyimpan schema internal, lalu memakai ulang template itu secara offline.

### Story 2.1: Membuat Template Kustom Sederhana (FR-1, FR-9)

As a pengguna,
I want membuat dan menyimpan template sederhana,
So that laporan dapat mengikuti kebutuhan pekerjaan saya.

**Acceptance Criteria:**

**Given** perangkat offline dan belum ada tiga template kustom tersimpan
**When** pengguna mengisi nama, metadata, dan blok template dari pilihan yang didukung
**Then** template lolos validasi lalu tersimpan lokal sebagai model schema-versioned dengan immutable `contentRevision` awal/hash dan dapat dipilih saat membuat laporan
**And** template bawaan tetap tersedia dan tidak dihitung ke batas kustom

**Given** template bawaan dan kustom tersedia di picker
**When** pengguna memilih template untuk laporan
**Then** setiap pilihan berlabel teks `Bawaan` atau `Kustom` dan jumlah template kustom tersimpan ditampilkan
**And** seluruh template bawaan tetap tersedia terlepas dari jumlah template kustom

**Given** tiga template kustom telah tersimpan
**When** pengguna mencoba menyimpan template keempat
**Then** penyimpanan diblokir dengan pilihan yang jelas dan tidak menghapus template otomatis
**And** tidak ada pembayaran/entitlement Pro atau ketergantungan jaringan

**Given** pengguna memilih kelola template saat tiga slot kustom terpakai
**When** pengguna memilih satu template kustom dan mengonfirmasi penghapusan
**Then** template di-soft-delete, hilang dari picker, dan slotnya dapat dipakai kembali tanpa menghapus otomatis template lain
**And** Report/ExportJob yang memakainya tetap dapat membaca definisi/revisi/hash yang dipin sampai tidak direferensikan; template tidak dibersihkan saat job terkait nonterminal

**Given** editor digunakan dengan font sistem besar atau TalkBack
**When** field dan aksi dibaca
**Then** label, role, fokus, dan target sentuh memenuhi NFR aksesibilitas
**And** error menjelaskan field/fitur yang perlu diperbaiki

### Story 2.2: Mengimpor dan Memvalidasi DOCX secara Aman (FR-9, FR-10)

As a pengguna,
I want mengimpor DOCX yang memakai subset FotoLapor,
So that saya dapat memulai dari format Word yang sudah digunakan.

**Acceptance Criteria:**

**Given** pengguna memilih `.docx` lokal melalui SAF saat offline
**When** impor berjalan
**Then** UI menunjukkan progress; parser mengikuti profile `DOCX-COMPATIBILITY.md` dengan satu resolver canonical untuk ZIP lookup/relationship/XML dan validasi actual-byte/entry/expanded-size/depth/node/media caps
**And** pemrosesan berjalan off-main; traversal/alias, external relationship/DTD/entity, duplikasi part, file corrupt, serta media over-limit ditolak tanpa partial save, alokasi tak terbatas, atau akses jaringan; submit ganda dicegah

**Given** package berisi placeholder yang didukung, token tak dikenal, atau struktur di luar profile
**When** validasi selesai
**Then** scalar `{{PETUGAS}}`, `{{TANGGAL}}`, `{{LOKASI}}`, `{{JUDUL}}`, `{{CATATAN}}` dan photo-flow `{{FOTO_LIST}}`, `{{FOTO_GRID:n}}` (n=1–4), `{{FOTO_SEBELUM}}`, `{{FOTO_SESUDAH}}` dikenali
**And** token unknown ditampilkan tepat untuk koreksi dan memblokir save; unsupported feature diberi alasan jelas, diagnosis tersimpan redacted, dan tidak ada klaim dukungan semua Word

**Given** kandidat DOCX valid siap disimpan saat tiga template kustom telah tersimpan
**When** pengguna menekan Save
**Then** save diblokir dengan pilihan mengelola template lama atau membatalkan, preview tetap dapat diperiksa, dan tidak ada template terhapus otomatis
**And** template bawaan tidak dihitung pada batas tiga

**Given** impor gagal atau dibatalkan
**When** pengguna kembali ke daftar template
**Then** template lama dan sumber DOCX tetap utuh, tidak ada model parsial, dan pesan Bahasa Indonesia menyebut aksi berikutnya tanpa path/URI/XML mentah

**Given** implementasi mempertimbangkan library DOCX pihak ketiga
**When** kandidat dievaluasi sebelum ditambahkan
**Then** Android build compatibility, lisensi, dependency transitif, APK delta, RAM/waktu, fidelity, dan ekspor offline dibuktikan pada emulator
**And** dependency tidak dipilih berdasarkan popularitas dan Gate 2 tetap menahan UI penuh sampai bukti tersedia

### Story 2.3: Memetakan Placeholder Foto dan Meninjau Template (FR-10, FR-11)

As a pengguna,
I want memetakan placeholder foto ke kategori pekerjaan,
So that foto yang sesuai masuk ke bagian laporan yang benar.

**Acceptance Criteria:**

**Given** DOCX kandidat berisi scalar/photo-flow token dan perangkat offline
**When** preview kandidat dibuat dengan metadata/foto contoh representatif
**Then** pengguna dapat memetakan `FOTO_LIST`, `{{FOTO_GRID:n}}` (n=1–4), `FOTO_SEBELUM`, dan `FOTO_SESUDAH` ke kategori, lalu meninjau hasil sebelum Save
**And** tidak ada klasifikasi foto otomatis/AI

**Given** placeholder tak dikenal, kategori kosong, atau foto tidak terpetakan
**When** validator membangun preview
**Then** token/masalah disebut tepat dan save ditahan sampai diperbaiki atau pemetaan diselesaikan
**And** tiap foto hanya muncul sekali kecuali kategori sama sengaja dipetakan ke beberapa blok; preview menandai pengulangan eksplisit dan daftar/grid dari 20 foto portrait/landscape paginate tanpa overlap/clipping

**Given** preview telah diperiksa
**When** pengguna mengonfirmasi Save
**Then** template dinormalisasi ke schema internal yang reusable offline dan bukan diparse ulang dari DOCX pada setiap laporan
**And** pembatalan/invalid input tidak menyimpan template parsial

### Story 2.4: Memakai Revisi Template Kustom secara Konsisten (FR-1, FR-12)

As a pengguna,
I want memperbarui template tanpa mengubah arti laporan lama,
So that ekspor yang diulang tetap menghasilkan layout yang sama.

**Acceptance Criteria:**

**Given** template kustom yang disimpan lokal sedang diedit offline dan dipakai laporan/export job
**When** pengguna mengedit template
**Then** sistem membuat `contentRevision` dan hash baru terpisah dari `schemaVersion`
**And** revisi lama tetap tersedia selama direferensikan

**Given** laporan atau retry export memakai template lama
**When** template terkini telah berubah
**Then** preview/export/retry memakai definisi, schema, revisi, dan hash yang dipin oleh laporan/job
**And** tidak ada campuran layout dari revisi berbeda

**Given** schema internal berubah
**When** migrasi dijalankan
**Then** setiap migrasi punya test dari versi sebelumnya, round-trip fixture, dan penolakan versi tak dikenal
**And** file DOCX sumber bukan authority runtime setelah model internal tersimpan


### Story 2.5: Menjelajah Katalog Template dan Memeriksa Preview (FR-1, FR-11)

As a pengguna,
I want menjelajah template berdasarkan kategori dan melihat pratinjau yang representatif,
So that saya dapat memilih format yang tepat sebelum membuat laporan.

**Acceptance Criteria:**

**Given** template bawaan dan kustom tersedia tanpa koneksi internet
**When** pengguna membuka katalog template
**Then** delapan kategori Screen G memfilter template bawaan tanpa menyembunyikan atau menghitung ulang template kustom
**And** seluruh template dapat dipilih serta template kustom tetap terlihat di bagian terpisah.

**Given** pengguna membuka preview template bawaan atau kustom
**When** layout preview disusun
**Then** halaman menggunakan definisi template yang dipilih, `LayoutPlan`, dan renderer yang sama dengan preview laporan/PDF
**And** foto/metadata contoh diberi label jelas sebagai contoh, tidak memakai data laporan pengguna, dan footer FotoLapor tetap terlihat.

**Given** preview template kustom dibuka
**When** definisi dipulihkan dari penyimpanan
**Then** preview memakai `contentRevision`, `schemaVersion`, dan hash yang dipilih, bukan sumber DOCX atau revisi lain
**And** aksi Kembali dan Gunakan template bekerja tanpa membuat laporan sebelum pengguna memilih Gunakan.


## Story Coverage Maps

### FR-to-Story Coverage

FR-1: Stories 1.1, 2.1, 2.4–2.5.
FR-2: Stories 1.1, 1.8, 1.11.
FR-3: Stories 1.1, 1.2.
FR-4: Stories 1.2, 1.3.
FR-5: Stories 1.2, 1.3, 1.4, 1.6.
FR-6: Stories 1.4, 1.5.
FR-7: Story 1.6.
FR-8: Story 1.1.
FR-9: Stories 2.1, 2.2.
FR-10: Stories 2.2, 2.3.
FR-11: Stories 2.3, 2.5.
FR-12: Story 2.4.
FR-13: Stories 1.7, 1.8.
FR-14: Stories 1.7, 1.8, 2.3.
FR-15: Stories 1.7, 1.8.
FR-16: Stories 1.8, 1.9, 1.10.
FR-17: Stories 1.1–1.11, 2.1–2.5.
FR-18: Stories 1.2, 1.3, 1.6, 1.10, 1.11.

### NFR Coverage

NFR-1 offline: Stories 1.1–1.9, 2.1–2.5.
NFR-2 performance/memory: Stories 1.3, 1.5, 1.7–1.9, 2.2–2.3.
NFR-3 responsiveness: Stories 1.2–1.3, 1.6–1.10, 2.2.
NFR-4 reliability/recovery: Stories 1.1–1.4, 1.8–1.11, 2.1–2.4.
NFR-5 source integrity: Stories 1.2–1.6, 1.8, 1.11.
NFR-6 DOCX security: Stories 2.2–2.3.
NFR-7 privacy: Stories 1.1–1.3, 1.6, 1.10–1.11, 2.2.
NFR-8 accessibility: Stories 1.1–1.11 and 2.1–2.3, 2.5.
NFR-9 dependency/license footprint: Stories 1.8, 2.2, 2.4; audit licenses, transitive graph, merged manifest, APK delta, runtime, and memory before adding each library.

### UX-DR Coverage

UX-DR1: Stories 1.1, 1.7, 2.1.
UX-DR2: Stories 1.1, 1.7, 1.8, 2.1, 2.3.
UX-DR3: Stories 1.1–1.2, 1.4, 1.6–1.10, 2.1–2.3.
UX-DR4: Stories 1.1, 2.1.
UX-DR5: Stories 1.2, 1.4.
UX-DR6: Stories 1.4–1.6.
UX-DR7: Stories 2.2–2.3.
UX-DR8: Story 1.7.
UX-DR9: Stories 1.8–1.10.
UX-DR10: Stories 1.1–1.11, 2.1–2.3.
UX-DR11: Stories 1.1–1.3, 1.6–1.11, 2.1–2.3.
UX-DR12: Stories 1.1–1.10, 2.1–2.3.
UX-DR13: Stories 1.1–1.2, 1.4–1.10, 2.1–2.3.
UX-DR14: Story 1.11.

## Story Ordering and Gate Constraints

- Stories run in numeric order; each depends only on earlier stories or the approved Epic 1 foundation. Epic 2 starts only after Epic 1's report/PDF path exists.
- Story 2.5 is a bounded Screen G slice depending on Stories 2.1, 2.3 and 2.4; it may proceed alongside unresolved Gate 2 criteria using the already-verified local layout/preview components. This does not close Gate 2 or assert DOCX fidelity.
- Data/entities diperkenalkan ketika story pertama membutuhkannya: Report/active session di 1.1, Photo di 1.2, ExportJob di 1.8; tidak ada migrasi/tabel lengkap yang dibuat di awal tanpa kebutuhan story.
- Gate 0 is a prerequisite: build/install/launch a minimal Kotlin/Compose APK on the official stable API 36 emulator and capture screenshot/logcat.
- Gate 1 requires owner review/approval of the PRD, UX, architecture, ADRs, and build tuple; the roadmap currently marks it `DRAFT, NOT APPROVED`.
- Gate 2 is a prerequisite before any full product UI story: run the Android DOCX→PDF feasibility harness offline with the editable DOCX fixture (table, header, inline logo, placeholders), 20 mixed portrait/landscape photos, and dummy metadata; prove import/preview/pagination without overlap, PDF opens, every page has the fixed footer, and incompatible/unsafe DOCX inputs fail safely. No Gate 2 PASS is claimed because the workstation lacks the Android toolchain.
- The story acceptance criteria are unexecuted planning contracts. They do not assert that any Android behavior has passed.

**Planning note:** Stories were generated as one batch at the user's explicit request, not reviewed individually. This artifact is finalized as a planning contract; it does not claim Android implementation or behavioral tests.
