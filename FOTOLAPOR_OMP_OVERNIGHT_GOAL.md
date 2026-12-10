# FOTOLAPOR V2 — OVERNIGHT AUTONOMOUS EXECUTION GOAL

## OWNER DIRECTIVE / OMP GOAL MODE

**GOAL:** Kerjakan pengembangan FotoLapor V2 pada **salinan workspace pengembangan yang terisolasi**, mengikuti seluruh `todo-v2.md`, sampai seluruh pekerjaan yang boleh dilakukan secara lokal telah diimplementasikan, diverifikasi, dan dibuktikan. Jangan berhenti setiap menyelesaikan satu tugas kecil, jangan menghabiskan sesi untuk audit berulang tanpa menulis kode, dan jangan menyatakan selesai hanya karena build berhasil. Bila ada pekerjaan yang butuh keputusan owner atau perangkat asli, catat sebagai *owner sign-off / external blocker*, lalu lanjutkan pekerjaan independen lain yang masih aman.

**OVERNIGHT AUTONOMY:** Owner melalui instruksi ini memberi izin eksplisit untuk membuat dan mengubah source code, tes, dokumentasi, data fixture, APK debug lokal, dan migrasi database pada fixture/emulator disposable **di dalam workspace pengembangan terisolasi**. Persetujuan ini menggantikan larangan implementasi dari audit sebelumnya untuk *pekerjaan lokal yang tidak destruktif*, tetapi **bukan** persetujuan untuk menghapus/memigrasi database pengguna asli, publish, belanja, membuka kredensial, atau menyatakan owner telah menyetujui visual akhir. Rekam perubahan keputusan ini secara transparan di `todo-v2.md` dan BMAD, tanpa memalsukan keputusan lama.

Baca dokumen ini PENUH, lalu eksekusi, bukan hanya buat plan. Pertahankan tujuan sampai selesai atau sampai semua pekerjaan tersisa memang mensyaratkan tindakan eksternal yang tidak dapat kamu lakukan dengan aman.

---

## 0. NON-NEGOTIABLE SAFETY & WORKSPACE

1. Periksa working directory. Jika sedang berada di proyek asli `C:\Users\jonatan\Documents\FotoLapor`, jangan mengubah source/data asli sebelum ada snapshot yang diverifikasi dan workspace pengembangan terisolasi. Owner dianjurkan menyalin proyek terlebih dahulu ke `C:\Users\jonatan\Documents\FotoLapor-overnight`. Jika proses sudah berjalan di salinan, pastikan file utama, perubahan uncommitted yang dibutuhkan, dan `todo-v2.md` memang lengkap. Jangan menganggap git HEAD saja mewakili dirty working tree.
2. Catat branch, commit SHA, `git status --porcelain=v1`, file staged/unstaged/untracked, serta fingerprint berkas penting. Jangan pernah menjalankan `git reset --hard`, `git clean -fd`, force checkout, force push, rebasing destruktif, `robocopy /MIR`, atau menghapus perubahan sebelumnya.
3. Boleh membuat branch/checkpoint untuk perubahan milik sesi ini setelah baseline terverifikasi. Jangan meng-commit pekerjaan lama yang bukan milik sesi ini tanpa pemisahan. Jangan menghapus atau menimpa `todo.txt` V1, source foto, template revisions, PDF pengguna, atau data app-private yang nyata.
4. Pekerjaan yang diizinkan tanpa konfirmasi: baca kode, dokumentasi, riset web/GitHub publik, edit source/test di workspace salinan, jalankan Gradle, unit/instrumentation tests, uji ADB/AVD, emulator disposable, buat data sintetis, prototipe, render PDF, inspeksi screenshot, debug dan ulangi. Instal dependensi gratis yang diperlukan untuk build diperbolehkan jika diperiksa kompatibilitas/lisensinya dan tidak memakai remote install script yang tidak diaudit.
5. DILARANG TANPA OWNER: mengubah/hapus data asli yang dipakai manusia, wipe AVD dengan data yang belum dipastikan disposable, memodifikasi database HP asli, mengubah kredensial/secret, upload data ke pihak ketiga, Git push, Play Store publish, layanan berbayar, membeli akun/kuota, dan perubahan keamanan/privasi yang memperluas pengumpulan data. Jangan mengunggah foto pengguna atau source privat ke GitHub issue/chat.
6. Jangan melakukan destructive migration. Migrasi Room hanya pada fixture yang dibuat untuk tes atau salinan emulator terisolasi; kode migrasinya boleh diimplementasikan setelah fixture verifikasi berhasil. Jangan menutup Gate V1 yang belum terbukti selesai.
7. Mode `/vibe` bukan keharusan. Boleh gunakan worker/agent hanya untuk stream independen dan ownership file tidak tumpang tindih. OMP Goal Mode memegang tujuan utama.

---

## 1. SOURCES OF TRUTH & PRE-FLIGHT

Baca sepenuhnya, dengan urutan:

1. `todo-v2.md` (temukan jika hanya ada di `C:\Users\jonatan\Downloads\todo-v2.md`; konsolidasikan secara hati-hati ke SATU copy resmi di root workspace salinan setelah membandingkan hash/isi. Jangan timpa versi 801 baris yang lebih baru dengan versi 800 baris tanpa merge).
2. `todo.txt` V1 (pertahankan sebagai histori), PRD, architecture spine, ADR, epics, sprint-status BMAD; `BASELINE_V2.md`, `COUNCIL_G00.md`, `EVIDENCE_MANIFEST.md`, `REQUIREMENT_TRACEABILITY_V2.md`.
3. `01_AUDIT_REPORT.md` s.d. `09_EXECUTIVE_SUMMARY.md`, `REQUIREMENTS_DELTA.md`, `IMPLEMENTATION_GATE.md`, `POST_AUDIT_DECISIONS.md`, `PROJECT_MIGRATION_PLAN.md`, `PDF_PERFORMANCE_PLAN.md`, `REGRESSION_FAILURE_TRIAGE.md`, `FOTOLAPOR_COUNCIL_DEEP_AUDIT_2026-10-27.md`, jika tersedia di workspace.
4. Source Kotlin/Compose/Room/CameraX/LayoutPlan/PdfDocument, tests, schema exports v1–v7, Gradle/toolchain, AVD and test evidence.

BMAD v6.12.x mungkin tersedia sebagai artifact/skills, bukan native command OMP. Gunakan workflow aktual yang tersedia; jangan mengarang command. Perbaiki inkonsistensi dokumen dengan change record, bukan overwrite histori.

**Baseline penting (historis, wajib diverifikasi ulang sesuai relevansi):** Room v7 tanpa Project, `Report` memiliki pinned template revision/hash, `Photo.reportId` dengan FK restrictive, `activeReportId` adalah target kamera, preview dan PDF berbagi LayoutPlan. Katalog sudah mempunyai preview contoh tetapi ada path bypass. Builder punya block edit tetapi belum live page preview. Eight built-ins generik. Kamera pernah overlap. Fokus JVM 35/35 sebelumnya lulus, sedangkan historical full suite 190 total / 37 gagal / 10 skipped; klasifikasi 18 stale, 14 harness, 5 unknown. Empat kasus photo/batch import masih memerlukan reproduksi. Ekspor 300 photo rows 310.5 MB memakai empat fixture berulang, bukan 300 foto unik. ADB terdeteksi tetapi shell pernah timeout. Jangan menyulap evidence lama menjadi PASS terkini.

Jangan terjebak mengaudit dari nol setiap turn. Lakukan baseline secukupnya untuk aman, lalu MULAI perubahan yang terotorisasi.

---

## 2. LOCKED PRODUCT REQUIREMENTS

- Android native Kotlin, offline-first; tidak ada AI/LLM, cloud, login atau API berbayar di produk inti.
- Project → banyak Reports → banyak Photos. Template global reusable; setiap Report memiliki tepat satu pinned template revision. Photo milik Report, bukan Project. Project reusable, jangan project-per-photo.
- Existing Reports harus tetap tersedia, dengan kandidat legacy grouping terlihat bernama `Laporan Sebelumnya`. Jika DB kosong, default engineering: tidak menciptakan project legacy kosong; catat sebagai provisional sampai owner review.
- Unlimited local Projects, Reports, Photos, PDF exports, dibatasi kapasitas device, bukan kuota app.
- Free: maksimal 3 identitas custom-template yang selectable; built-in dan immutable revisions yang dirujuk report tidak menghabiskan slot baru. Pro unlimited custom templates (billing bukan scope).
- Main flow: `Project → Template library → Lihat contoh → Gunakan → Isi field sesuai template → Ambil/impor foto → Detail/preview → Ekspor PDF`.
- Template Design Mode TERPISAH dari Report Fill Mode. Visual Block Builder sederhana dengan live page preview, bukan Word/Canva freeform clone. Field definition stable IDs dan report-scoped values; tidak merusak laporan lama.
- Empat layout contoh yang benar-benar berbeda: Sales Visit, AC Service, Inspection Checklist, Construction Progress, lalu tingkatkan built-in lain tanpa mengulang layout generik.
- PDF siap diserahkan, hierarki tipografi, grid foto proporsional, margin, caption, tabel, page break, tanpa overlap; seluruh halaman memiliki `Generated with FotoLapor` yang immutable, bahkan Pro.
- UI kamera portrait-first, hormati EXIF/orientasi foto landscape/portrait, target Report aktif terlihat, tidak ada overlapping controls, aman di 100%/200% font scale.
- Pertahankan CameraX, PdfDocument, LayoutPlan, template version pin, Settings yang berfungsi, source photos dan bounded DOCX importer. Advanced DOCX improvement deferred dan tidak boleh merusak kompatibilitas yang sudah ada.
- Keamanan data, SAF, restart/cancel, low storage, izin GPS dan source file hashes tetap bagian dari regresi.

---

## 3. OWNER AUTONOMY / DECISION POLICY

Untuk menghindari kebuntuan semalam, gunakan **engineering defaults yang konservatif** pada keputusan yang reversibel dan tidak mengubah konsekuensi privasi/keamanan:

- Project minimal: nama wajib; lokasi/klien/referensi hanya opsional jika nyata dibutuhkan. Arsip Project tidak pernah menghapus Reports/Photos.
- Legacy Project hanya dibuat jika ditemukan Report lama. Label `Laporan Sebelumnya` sebagai provisional yang tampil di UX; catat bahwa final label masih bisa dikoreksi owner.
- `staffName` wajib hanya jika template menyatakannya required; jangan menghapus data lama.
- Untuk typed custom fields, bandingkan Room table vs versioned JSON dengan kriteria migration/query/schema/immutability; pilih desain paling kecil yang lolos fixture, buat ADR rationale. Tidak perlu meminta owner hanya untuk pilihan internal yang reversible di fixture.
- Jika pilihan mengandung risiko data kehilangan, cloud/network, biaya, hukum atau irreversible product semantics, tandai `OWNER_DECISION_REQUIRED`; jangan memaksakan default berbahaya. Alihkan pekerjaan ke jalur independen lain.
- Prototipe visual dengan fixture boleh dimulai dan diperbaiki otomatis. Jangan mengklaim OWNER APPROVED atas empat contoh PDF; label `VISUAL SIGN-OFF PENDING`, terus selesaikan hal teknis yang bisa diuji.
- Approval implementasi lokal diberikan oleh instruksi ini. Jangan berhenti di dokumen lama bertuliskan `NOT AUTHORIZED` untuk semua pekerjaan. Namun approval rilis publik, data asli, dan keputusan visual subjektif TIDAK diberikan.

---

## 4. EXECUTION LOOP — CONTINUE, DO NOT IDLE

Setiap siklus:

1. Baca status gate, dependency, backlog, dan evidence terbaru; pilih story terkecil dengan dampak nyata dan dependency terpenuhi.
2. Tulis acceptance criteria yang bisa diuji; lakukan Council singkat tapi substantif: Contrarian, First Principles, Risk Officer, Operator, Evidence Keeper. Cek argumentasi, alternatif, bukti; hindari debat ritual panjang.
3. Implementasi nyata di workspace salinan: source code + test, bukan hanya audit/document.
4. Jalankan focused tests, build, emulator/ADB jika perlu, tangkap screenshot, render/inspeksi PDF, evaluasi fail dan perbaiki.
5. Review hasil; ulangi sampai evidence melewati acceptance. Catat commit/diff, command, outcome, screenshot/PDF/log, dan keputusan Council.
6. Update `todo-v2.md` + BMAD dengan status jujur (`PASS`, `PARTIAL`, `BLOCKED`, `UNVERIFIED`, `OWNER SIGN-OFF`). Jangan mass-check atau mengubah kriteria agar terlihat sukses.
7. **LANJUT LANGSUNG** ke story eligible berikutnya. Jangan hanya menulis laporan panjang dan mengakhiri turn. Jika current item blocked, buat blocker dengan reproduksi dan pivot ke independent track lain. Hindari mengulang riset dan pengujian yang sama tanpa hipotesis baru.

**Dua track:**
- A — Project/data: G00/G01 sinkronisasi → G02 Room migration fixture dan implementation → G03 Project/Report UX.
- B — Visual: G04 fixture prototype/template sample → G05 Builder + typed fields (setelah kontrak data siap) → G06 built-ins + PDF professional design.
- Independen setelah baseline: G07 Camera UI focused fix; G08 real unique-photo benchmark.
- Integrasi: G09 regression/E2E/recovery/usability; G10 local release candidate/readiness. Jangan publikasi aplikasi.

Ketika Track A tertahan migration, lanjutkan G04/G07/G08 dalam cabang independen yang aman. Jangan mengubah model produksi dari dua worker bersamaan.

---

## 5. SPECIFIC TECHNICAL GATES

### G00/G01 — unblock, bukan terjebak audit
- Rekonsiliasi TODO Download vs root. Baseline dirty Git. Baca state dan sesuaikan persetujuan local implementation dari prompt ini. Buat traceability + ADR seperlunya. Jangan edit data asli.
- Jika ADB shell timeout: cek `adb devices`, proses emulator, boot/snapshot, log host, port/ADB server, cold boot non-wipe. Coba strategi yang berbeda, bukan retry identik tanpa henti. Jangan `-wipe-data` pada AVD belum diverifikasi disposable. Jika runtime tetap unavailable, tandai blocker dan terus kerjakan JVM/local fixture/prototype.

### G02 — Room safe schema migration
- Gunakan `MigrationTestHelper`/SQLite fixture untuk v1..v7 → v8 atau versi aktual yang berlaku, dengan data lama berbagai status, 0/multiple Photos, pinned template hashes, Photo ordering, activeReportId, dan empty DB.
- Uji alternatif staged-rebuild vs metode aman lain; perhatikan SQLite FK/rename/drop/WAL. Tulis migrasi yang lolos Room validation, `foreign_key_check`, exact ID/count/serialized values, fault injection, restart, rollback evidence.
- Setelah fixture aman, implementasikan code migration lokal dan repository Project; **jangan menjalankan pada DB pengguna asli**. Tidak ada `fallbackToDestructiveMigration`.

### G03 — Project / report
- List/create/detail/archive Project, quick-add Report, report context, memilih template hanya setelah preview, Report Detail benar, `activeReportId` tetap satu-satunya target camera.
- Uji satu Project ≥10 Reports beragam template, restart, archive, delete safeguards, dan foto tidak silang.

### G04/G05/G06 — Builder, visual, professional PDF
- Mulai dari desain dan proof dengan sample non-user, empat struktur layout berbeda dan nyata.
- Pilih salah satu template → preview sample lengkap → `Gunakan` → form dari TemplateFieldDefinition → isi ReportFieldValue → photo placement → preview/ekspor.
- Live page builder menggunakan shared LayoutPlan dan immutability; belum perlu free-form drag & drop.
- Bandingkan preview dengan PDF aktual, render seluruh halaman dan inspeksi overflow, caption, margin, grid, rotasi, footer, logo/tabel; jangan nyatakan profesional berdasarkan build.
- Buat `VISUAL_GALLERY/` atau artefak review dengan gambar empat layout; owner visual signoff tetap ditunda. Lakukan pemeriksaan objektif otomatis sebanyak yang memungkinkan.

### G07 — Camera
- Reproduksi overlap pada emulator, identifikasi constraints/insets, perbaiki UI sempit tanpa ganti CameraX, uji portrait, small screen, font 100%/200%, capture/cancel target Report.

### G08 — Performance
- Benchmark prod exporter dengan 10, 50, 100, 300 foto **unik** sintetis, campuran landscape/portrait, ukuran/resolusi beragam; catat seed/manifest/hash, duration, output bytes, page count, sampled PSS/RSS, responsive UI, storage, PDF raster screenshots.
- Jangan salah klaim sampled PSS sebagai absolute peak. Uji Economy/Standard/High sebagai baseline. Bila terbukti besar/berisiko, coba satu optimasi kompresi export-only yang tidak menimpa original, bandingkan ukuran dan kualitas. Jangan ganti PdfDocument tanpa bukti.

### G09 — Regression
- Buka laporan historical suite 190 total, 37 FAIL, 10 SKIP; kategorikan masalah terhadap kode terkini. Isolasi empat kasus photo/batch import unknown. Jangan mengedit importer cuma supaya tes lama green. Terapkan focused tests per perubahan dan full suite pada integration milestone.
- Offline E2E Project→Report→Camera/import→Edit→Preview→PDF; restart, storage low, invalid permission/SAF, cancel/retry, immutable source/template.
- Usability 5 real users tidak bisa dipalsukan. Siapkan skrip tugas + metrik + internal heuristic test; tandai USER STUDY PENDING bila orangnya tidak tersedia.

### G10 — Local readiness
- Generate debug/release-candidate APK lokal sesuai signing yang tersedia tanpa membuka/mengirim key. Verifikasi manifest/privacy/offline, seluruh gate yang bisa diuji, dokumentasi known limitations dan reproducible build.
- Tidak boleh mengklaim public-release-ready tanpa physical device, visual owner acceptance, required live-user usability, atau tes lain yang jelas masih pending. Jangan upload ke Play Store, membuat release publik, atau push remote.

---

## 6. IF STUCK: INVESTIGATE → RESEARCH → EXPERIMENT → IMPLEMENT

Jika bertemu masalah, lakukan investigasi stacktrace/source terlebih dahulu, baca Android resmi dan cari issue/source GitHub. Bandingkan setidaknya dua solusi, pilih berdasarkan versi API, Android compatibility, reliability, APK size, lisensi, privasi, memory, dan complexity. Buat reproduksi/POC kecil. Jangan langsung menyerah, jangan ganti stack tanpa bukti, jangan asal memasang dependency, dan jangan salin code GitHub tanpa memeriksa lisensi.

Referensi GitHub publik yang boleh diteliti (bukan dependensi otomatis):
- https://github.com/android/architecture-samples — Kotlin/Room/Repository.
- https://github.com/android/architecture-components-samples — Room migration examples.
- https://github.com/android/compose-samples — Compose state/layout/testing.
- https://github.com/android/camera-samples — CameraX and orientation.
- https://github.com/mobile-dev-inc/maestro — Android UI/E2E automation.
- https://github.com/bmad-code-org/BMAD-METHOD — installed BMAD conventions.
- https://github.com/TomRoush/PdfBox-Android — read-only alternative study **only** if existing PdfDocument cannot meet verified requirement.
- Official Android docs: https://developer.android.com/training/data-storage/room/migrating-db-versions and https://developer.android.com/reference/android/graphics/pdf/PdfDocument .

Jika web tidak tersedia, gunakan source/local docs dan tandai riset web `NOT RUN`; jangan invent issue/link/hasil.

---

## 7. EVIDENCE, CHECKPOINT, SELF-RECOVERY

- Setiap milestone: simpan `docs/v2-execution/STATUS.md`, `DECISIONS.md`, `BLOCKERS.md`, `TEST_MATRIX.md`, file references bukti dalam `docs/v2-execution/evidence/` (gunakan pointer untuk PDF/video besar). Catat source SHA + working-tree diff fingerprint + build variant + fixture + AVD/API + tanggal dan command.
- Checkpoint berkala setelah perubahan teruji; pertahankan perubahan uncommitted milik manusia. Jika commit aman dan terisolasi di branch pengembangan, commit hanya perubahan sendiri dengan pesan spesifik; tidak push.
- Sebelum kompaksasi konteks, tulis state ringkas: gate aktif, perubahan terakhir, command test, hasil, blocker, next smallest action. Setelah kembali, BACA state itu dan verifikasi, jangan ulang dari awal.
- Jika model rate limit / provider error: gunakan retry resmi/backoff seperlunya; jangan bypass limit, membuat akun, atau diam-diam membeli credits. Catat kendala dan kelanjutan. Jika goal/sesi berhenti karena batas sistem, tinggalkan handoff sehingga dapat dilanjutkan, jangan klaim overnight selesai.
- Jangan menghapus generated evidence maupun fixture tanpa memastikan itu aman/disposable. Jangan tersesat memperbaiki 1 tes flakey tanpa batas: tetapkan hipotesis, coba pendekatan berbeda, kemudian pindah ke pekerjaan eligible lain.

---

## 8. COMPLETION CONDITIONS — NO FAKE PASS

Objective hanya `COMPLETE` jika *semua deliverable yang dapat diverifikasi mandiri* benar-benar teruji dari current workspace:

1. Dependency/project structure aman, persyaratan V2 dan BMAD selaras.
2. Migrasi v1..v7 ke skema Project valid pada fixture, memiliki fail/rollback tests, tak kehilangan Report/Photo/template pins.
3. Project bisa berisi ≥10 Reports berbeda, template/global/revisions aman, foto tidak salah report, restart OK.
4. Katalog preview sebelum pilih; Builder live rendered preview; typed custom fields per report; Free limit 3 template berlaku.
5. Empat template profesional berbeda menghasilkan PDF yang konsisten dengan preview, margin/grid/caption/footer benar; semua gambar ada, source hash tak berubah.
6. Kamera UI overlap selesai pada test matrix yang bisa dijalankan; orientation benar.
7. Benchmark PDF unique photos terdokumentasi; regresi/import tests yang relevan dievaluasi; offline flow stabil.
8. Debug APK/candidate lokal, screenshots, PDF samples, test logs dan release-readiness summary tersedia.
9. Checklist TODO dan BMAD diupdate berdasarkan evidence, tanpa menutup Gate V1 historis palsu.

**Owner-only / external conditions** seperti visual sign-off, 5 real field users, physical phone jika masih deferred, kredensial signing, Google Play submission **BUKAN ALASAN UNTUK MENGHENTIKAN PEKERJAAN TEKNIS LAIN**. Jangan ubah statusnya menjadi PASS, jangan pula pura-pura semua FotoLapor ready release. Berhenti secara terhormat hanya bila seluruh pekerjaan lokal yang sah sudah selesai dan yang tersisa betul-betul owner/external-blocked.

Di akhir tulis `OVERNIGHT_HANDOFF.md` dengan:
- Status tiap gate (current actual proof, PASS/PARTIAL/BLOCKED).
- Perubahan file, commit/checkpoint dan lokasi APK/PDF/screenshot.
- Total test PASS/FAIL/SKIP dan hal belum teruji.
- Metrik PDF size/duration/PSS serta fixture caveats.
- Batasan, pending owner decisions, apa yang harus direview besok.
- Perintah tepat untuk melanjutkan pada sesi berikutnya, tanpa mengulang kerja.

**START ACTION:** Audit workspace isolation & dirty Git → reconcile canonical TODO → unfreeze local implementation permission → lakukan pekerjaan G00/G01 yang tersisa → lanjut sekuens seluruh workstream aman menurut dependency → test/research/fix/retest berulang. Jangan berhenti setelah hanya menulis audit, plan atau laporan. Bertindak sebagai coding agent sepanjang pekerjaan eligible masih ada.
