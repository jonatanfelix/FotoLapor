# FotoLapor — TODO V2 / Product Recovery & UX Quality Roadmap

> **Dokumen:** `todo-v2.md`  
> **Versi dokumen:** 2.0.0 — initial planning baseline  
> **Tanggal penyusunan:** 27 Oktober 2026  
> **Status keseluruhan:** `PLANNING / REVISE / NOT AUTHORIZED FOR IMPLEMENTATION`  
> **Framework kerja:** OMP standar + BMAD Method v6.12.x yang dilaporkan terpasang + The Council  
> **Produk:** FotoLapor, Android native, offline-first, tanpa AI/LLM dalam aplikasi  
> **Pemilik keputusan produk:** Owner FotoLapor  
> **PENTING:** Pembuatan file TODO V2 **tidak** otomatis memberi izin menulis source code, migrasi database, mengganti dependency, atau menaikkan status Gate V1.

---

## 00 — Cara membaca dan menggunakan dokumen ini

- `[ ]` = belum selesai atau belum ada bukti kelulusan. **Tidak berarti fitur belum ada.** Beberapa adalah validasi ulang pekerjaan existing.
- `[x]` hanya boleh diberikan setelah *acceptance criteria* dan bukti benar-benar terpenuhi, dengan tanggal, versi kode, dan referensi artefak.
- `PROPOSED` = arah rekayasa yang boleh diuji, **belum** otomatis menjadi keputusan owner.
- `LOCKED PRODUCT` = kebutuhan produk yang jelas ditegaskan pemilik.
- `EVIDENCE-BACKED` = dilaporkan didukung audit source, tes, atau artefak yang ditunjuk; bukan berarti sudah direproduksi oleh penulis TODO V2.
- `NEEDS DECISION` = perlu keputusan eksplisit sebelum masuk story yang mengubah perilaku/data.
- `DEFERRED` = ditunda; jangan dihapus dari scope lama dan jangan diklaim telah selesai.
- Gunakan penamaan **V2-Gxx** untuk gate dan **V2-...** untuk pekerjaan. Ini **ID tracking lokal**, bukan ID resmi Epic/Story BMAD. BMAD harus membuat pemetaan ID sendiri ketika reconciliation selesai.

### Aturan sumber kebenaran

1. **Produk:** keputusan owner eksplisit terbaru mengalahkan usulan desain sebelumnya, tetapi tidak otomatis menghapus kewajiban kompatibilitas/data yang masih berlaku.
2. **Baseline V1:** `todo.txt`, PRD, architecture, ADR, BMAD epics, dan bukti tes lama tetap disimpan apa adanya sebagai catatan historis. Jangan menandai story V1 `done` menjadi belum selesai atau sebaliknya tanpa review.
3. **V2:** file ini adalah **indeks eksekusi dan checklist perubahan**. Setelah reconciliation, persyaratan kanonis baru ditulis dengan change record pada artefak BMAD yang tepat; hindari dua spesifikasi yang saling bertentangan.
4. Bila dokumen audit menyebut `OWNER-APPROVED` untuk **detail engineering** yang hanya berasal dari rekomendasi assistant/prompt, turunkan sementara ke `PROPOSED` sampai owner mengesahkan detailnya.
5. Semua pekerjaan yang mempengaruhi data pengguna wajib memakai fixture/backup terverifikasi, bukan menguji migration destructive terhadap instalasi pengguna.

### Status V1 saat snapshot audit (jangan ubah tanpa bukti baru)

| Area | Snapshot bukti yang dilaporkan | Implikasi V2 |
|---|---|---|
| BMAD | Audit melaporkan 6.12.4 core + bmm; konfigurasi Codex-oriented | Cek aktual saat eksekusi; jangan mengarang BMAD native di OMP |
| Formal Gate 0 | PASS (historis) | Jangan reset |
| Formal Gate 1 | APPROVED WITH CONDITIONS (historis) | Jangan menganggap seluruh kondisinya hilang |
| Formal Gate 2 | IN_PROGRESS (historis) | Tidak boleh dinyatakan PASS oleh TODO V2 |
| Physical device | DEFERRED — OWNER APPROVED (historis) | Jadwalkan ulang hanya setelah izin/akses jelas |
| Audit focused JVM | 35/35 PASS | Bukti sempit, bukan UI/full suite PASS |
| API36 full regression historis | 190 tes: 143 PASS, 37 FAIL, 10 SKIP | Klasifikasi sudah ada; belum ada full rerun yang menutup agregat |
| Triage 37 FAIL | 18 stale selector/fixture, 14 harness/environment, 5 unknown | 4 kasus import foto perlu isolasi; 1 template-limit pernah isolated PASS |
| PDF 20 foto | 11 halaman; dapat dibuka; footer setiap halaman | Kualitas visual belum disetujui owner |
| Stress product 300 photo rows | 151 halaman; 310.543.877 byte; 65,3 dtk; sampled PSS 708.778 KiB | Hanya 4 gambar diulang; bukan benchmark 300 foto unik |
| Audit emulator terakhir | `adb shell getprop` timeout; tidak ada launch/UI test baru | Perlu pulihkan pengujian runtime sebelum klaim baru |

**Sumber paket audit:** `01_AUDIT_REPORT.md`–`09_EXECUTIVE_SUMMARY.md`, `REQUIREMENTS_DELTA.md`, `IMPLEMENTATION_GATE.md`, `PDF_PERFORMANCE_PLAN.md`, `POST_AUDIT_DECISIONS.md`, `PROJECT_MIGRATION_PLAN.md`, `REGRESSION_FAILURE_TRIAGE.md`, dan `FOTOLAPOR_COUNCIL_DEEP_AUDIT_2026-10-27.md`. Semua klaim baseline di atas berasal dari dokumen tersebut; kode dan perangkat tidak diuji ulang untuk menyusun TODO ini.

---

## 01 — Kontrak produk yang dikunci

### 01.1 Identitas dan pengalaman utama

- [ ] **V2-CONTRACT-01 [LOCKED PRODUCT]** Alur utama: **lihat contoh → pilih template → isi laporan → ambil/impor foto → preview → ekspor PDF**.
- [ ] **V2-CONTRACT-02 [LOCKED PRODUCT]** Hirarki informasi **Project → banyak Reports → banyak Photos**; setiap Report menggunakan **satu revisi Template** yang dipilih. Template adalah perpustakaan global yang dapat dipakai lintas Project.
- [ ] **V2-CONTRACT-03 [LOCKED PRODUCT]** Pengguna tidak perlu membuat Project baru setiap akan mengambil foto. Project yang ada dapat dilanjutkan/dipakai berulang.
- [ ] **V2-CONTRACT-04 [LOCKED PRODUCT]** Foto yang diambil langsung masuk ke **Report aktif yang jelas**, tanpa memilih semua foto ulang. Foto tidak disimpan sebagai anak langsung Project.
- [ ] **V2-CONTRACT-05 [LOCKED PRODUCT]** Pembeda mutlak **Template Design Mode** (mengubah definisi/desain reusable) vs **Report Fill Mode** (mengisi data satu laporan).
- [ ] **V2-CONTRACT-06 [LOCKED PRODUCT]** Preview template berbentuk contoh halaman dengan data dummy berlabel jelas **sebelum** pengguna diminta membuat Report. Preview live selama mengedit template.
- [ ] **V2-CONTRACT-07 [LOCKED PRODUCT]** Template custom dibuat **dalam aplikasi**, mudah dipahami orang awam; impor `.docx` **peningkatan lanjut**, bukan blocker pengalaman inti V2.
- [ ] **V2-CONTRACT-08 [LOCKED PRODUCT]** Keluaran PDF harus rapi/profesional; tidak cukup hanya valid secara teknis.
- [ ] **V2-CONTRACT-09 [LOCKED PRODUCT]** UI kamera portrait-first, elemen tidak bertabrakan; sumber foto portrait/landscape tetap didukung dan EXIF dihormati.
- [ ] **V2-CONTRACT-10 [LOCKED PRODUCT]** Pengaturan existing yang sudah memadai dipertahankan; ubah hanya bila temuan spesifik terkonfirmasi.

### 01.2 Model gratis, offline dan privasi

- [ ] **V2-CONTRACT-11 [LOCKED PRODUCT]** Foto, Project, Report, dan PDF ekspor lokal **unlimited tanpa kuota aplikasi**; penyimpanan fisik tetap membatasi.
- [ ] **V2-CONTRACT-12 [LOCKED PRODUCT]** Free maksimal **3 identitas custom template yang tersimpan dan bisa dipilih**; built-in dan revisi historis yang dipin Report tidak memakai slot baru. Pro membuka jumlah custom template; sistem pembayaran bukan scope V2 inti.
- [ ] **V2-CONTRACT-13 [LOCKED PRODUCT]** Seluruh alur inti offline dan tanpa login, cloud, API berbayar, AI, maupun LLM yang tertanam dalam aplikasi.
- [ ] **V2-CONTRACT-14 [LOCKED PRODUCT]** Footer `Generated with FotoLapor` kecil dan tidak mengganggu **wajib ada setiap halaman PDF**, termasuk template custom/Pro. Tidak bisa dimatikan lewat aplikasi/template.
- [ ] **V2-CONTRACT-15 [LOCKED PRODUCT]** Watermark metadata foto (GPS, waktu, nama petugas, dsb.) adalah kontrol berbeda dari footer branding PDF; penggunaan GPS harus berdasarkan izin.
- [ ] **V2-CONTRACT-16 [LOCKED PRODUCT]** Foto asli tidak ditimpa/dihapus diam-diam; pengolahan/kompresi memakai turunan/cache yang dapat ditelusuri.

### 01.3 Hal yang masih memerlukan keputusan owner

- [ ] **V2-DEC-01 [NEEDS DECISION]** Konfirmasi nama dan perilaku folder migrasi untuk Report lama: usulan **`Laporan Sebelumnya`**, terlihat sejak awal dan dapat diarsipkan. Jika database v7 kosong, usulan tidak membuat Project legacy kosong.
- [ ] **V2-DEC-02 [NEEDS DECISION]** Field Project minimal: nama wajib; lokasi/nama klien/referensi opsional atau ditunda? Default engineering: nama saja wajib.
- [ ] **V2-DEC-03 [NEEDS DECISION]** Aturan `staffName` saat membuat Report: mengikuti requiredness Template, bukan selalu wajib; selaraskan teks onboarding. Periksa migrasi formulir lama.
- [ ] **V2-DEC-04 [NEEDS DECISION]** Pilihan persistence custom fields: tabel Room bertipe vs JSON versioned; ukur kompleksitas migrasi, query, dan kompatibilitas.
- [ ] **V2-DEC-05 [NEEDS DECISION]** Visual baseline 4 PDF profesional (jenis huruf, kepadatan, foto, warna, tabel, spacing). Owner menyetujui contoh hasil **sebelum** dinyatakan selesai.
- [ ] **V2-DEC-06 [NEEDS DECISION]** Perlukah export/import backup manual lokal sebelum rilis atau cukup pemberitahuan risiko kehilangan data pada V2 awal? Jangan mengaktifkan backup/cloud tanpa izin.
- [ ] **V2-DEC-07 [PROPOSED]** Ambang stress test 48 MiB working raster dan 512 MiB *sampled PSS* API36 hanyalah guardrail eksperimen, **bukan NFR global atau jaminan HP pengguna**.
- [ ] **V2-DEC-08 [NEEDS DECISION]** Scope “ganti template pada Report setelah dibuat”: tampilkan preview kompatibilitas dan lakukan secara eksplisit; jika terlalu besar, boleh ditunda tanpa mengorbankan pemilihan per-Report sejak awal.

**Freeze:** Semua `V2-DEC` di atas tidak boleh diam-diam dipromosikan menjadi fakta yang sudah disetujui.

---

## 02 — Dua jalur kerja dan urutan ketergantungan

```mermaid
flowchart TD
  A[V2-G00 Baseline & audit reconciliation] --> B[V2-G01 Product/architecture decisions]
  B --> C[V2-G02 Data migration design/tests]
  C --> D[V2-G03 Project and Report integration]
  B --> E[V2-G04 Template UX prototype and PDF design samples]
  E --> F[V2-G05 Typed fields + Builder implementation]
  D --> F
  F --> G[V2-G06 Built-ins and PDF visual implementation]
  B --> H[V2-G07 Camera UX focused fix]
  B --> I[V2-G08 PDF unique-photo measurement]
  D --> J[V2-G09 Integrated testing]
  G --> J
  H --> J
  I --> J
  J --> K[V2-G10 Release readiness]
```

**Jalur A — Foundation & Integrity:** V2-G00 → V2-G01 → V2-G02 → V2-G03.  
**Jalur B — UX Value:** V2-G04 untuk desain/POC berbasis fixture bisa berjalan **tanpa menyentuh DB pengguna** setelah keputusan perencanaan; implementasi field/perubahan penyimpanan di V2-G05 menunggu kontrak data. Perbaikan layout kamera V2-G07 dan benchmark V2-G08 dapat menjadi story independen setelah gate yang relevan memberi izin.  
**Integrasi:** V2-G09 menyatukan semuanya.  
**Rilis:** V2-G10 adalah review, bukan klaim aplikasi pasti siap Play Store.

### Pengaturan status per gate

`NOT STARTED` → `IN PROGRESS` → `EVIDENCE READY` → `COUNCIL REVIEW` → `OWNER APPROVED` → `PASS`.

Alternatif status: `BLOCKED` / `REVISE` / `DEFERRED` / `FAILED`. `OWNER APPROVED` tanpa tes **tidak** cukup untuk `PASS`; tes yang lulus tanpa review dampak juga **tidak** cukup untuk menutup gate berisiko tinggi.

| Gate | Nama | Status saat pembuatan TODO V2 | Izin code? |
|---|---|---|---|
| V2-G00 | Audit baseline & traceability | NOT STARTED | Tidak; dokumentasi saja |
| V2-G01 | Product decisions + BMAD alignment | NOT STARTED | Tidak; dokumentasi saja |
| V2-G02 | Migration design & executable fixtures | NOT STARTED | Hanya test fixture terisolasi **setelah izin terpisah** |
| V2-G03 | Project model dan report UX | BLOCKED BY G02 | Setelah izin implementasi & migration gate PASS |
| V2-G04 | **IN PROGRESS** — synthetic samples and test-only bounded preview are evidenced; V2-04-08 flow is now verified at 480×854 for Sales only; V2-04-10 owner visual selection still pending. | Four sample outputs and editor-flow evidence are in `docs/v2-execution/PDF_VISUAL_BASELINE.md` and `G04_PROTOTYPE_EVIDENCE.md`; there is no production Builder change. |
| V2-G05 | Live Builder + dynamic field persistence | BLOCKED BY G01/G03/G04 | Setelah approval kontrak data |
| V2-G06 | Built-in & PDF professional design | BLOCKED BY G04/G05 | Setelah visual baseline dipilih |
| V2-G07 | Camera UX focused repair | NOT STARTED | Setelah reproduksi & izin perbaikan terarah |
| V2-G08 | PDF performance & compression benchmark | IN PROGRESS — 300 fixtures have 300 unique source hashes and decoded-pixel signatures; the full 15-case `ProductPdfExporter` matrix, all-page checks, and a focused 300-High Perfetto sample are recorded. A 20-photo offline save/share E2E is verified. The initial two 300-row cases failed during test-render PNG sync after export; only those cases were rerun after verified evidence-storage relocation. Compression before/after trial remains open, and G01 dependency is unresolved. | Keep the current PDF engine and quality policy; do not change compression/defaults without measured benefit and the required review |
| V2-G09 | Regression, E2E, usability & recovery | BLOCKED BY INTEGRATION | Setelah fitur siap diuji |
| V2-G10 | Release safety & package | BLOCKED BY G09 | Setelah readiness review |

---

## V2-G00 — Rekonstruksi baseline, keamanan kerja, dan bukti

**Tujuan:** Satu sumber status yang benar; tidak mengulang coding yang sudah berhasil atau merusak perubahan existing. **Prioritas P0.**

### Tasks

- [x] **V2-00-01** Buka root project FotoLapor yang benar; catat path, branch, `git rev-parse HEAD`, `git status --short`, file staged/unstaged/untracked. Jangan `git reset --hard`, `git clean`, atau overwrite data.
- [x] **V2-00-02** Baca `todo.txt` V1 penuh beserta Gate 0/1/2, PRD, ADR, architecture, BMAD epics/stories, sprint status, dan audit 9+6 dokumen.
- [x] **V2-00-03** Periksa BMAD yang **benar-benar terpasang**, versi, skills/workflow, kecocokan dengan OMP. Bila OMP tidak punya native BMAD agent invocation, gunakan artefaknya tanpa berpura-pura telah menjalankan workflow resmi.
- [x] **V2-00-04** Buat matriks requirement lama vs requirement baru; tandai `unchanged`, `new`, `clarified`, `deferred`, `conflict`; jangan menghapus acceptance V1.
- [x] **V2-00-05** Buat inventaris source existing: Report/Photo Room v7, pinned Template version+hash, immutable template file revisions, DataStore `activeReportId`, CameraX, `LayoutPlan`, `PdfDocument`, preview, watermark footer, bounded DOCX importer.
- [x] **V2-00-06** Catat keadaan tes: 35 focused JVM PASS historis, 190 aggregate historis FAIL, Gate 2 masih `IN_PROGRESS`; identifikasi bukti mana terkait commit/build saat ini.
- [x] **V2-00-07** Recovered and verified API36 emulator/ADB before product UI change; captured `adb devices -l`, API/profile, launch/screenshot/logcat evidence. Evidence: `test-results/v2-g07/final-adb-devices.txt`, `final-api-check.txt` (36), `final-display-check.txt` (720×1280), `final-app-home-settled.png`, `final-app-logcat-settled.txt`. V2-G00 owner review and gate acceptance remain open.
- [x] **V2-00-08** Buat `EVIDENCE_MANIFEST.md` memuat `commit SHA`, dirty tree flag, UTC/run timestamp, OS, JDK/SDK/Gradle, API/AVD, build variant, fixture hash/seed, command, hasil tes, screenshot/PDF/log paths. Catat timestamp anomali bila ditemukan.
- [x] **V2-00-09** Mapping `UX-01`…`UX-12` ke hasil audit terkonfirmasi/parsial/tidak direproduksi/unverified, dan hubungkan ke gate V2. Jangan menganggap semua keluhan berarti fitur sama sekali tidak ada.
- [x] **V2-00-10** Kunci scope `DOCX improvements = DEFERRED`, `Settings redesign = OUT OF SCOPE`, `no cloud/no AI/no new payment engine`.

### Gate acceptance

- [ ] Matriks traceability selesai; tidak ada perubahan `todo.txt` V1 atau status lama tanpa record.
- [ ] Baseline source/evidence reproducibility tercatat, termasuk keterbatasan emulator.
- [ ] Semua asumsi baru memiliki owner/status, bukan dicatat sebagai implementasi selesai.
- [ ] The Council mengonfirmasi bahwa baseline faktual dan requirement tidak tercampur.

**Bukti wajib:** `BASELINE_V2.md`, `EVIDENCE_MANIFEST.md`, `REQUIREMENT_TRACEABILITY_V2.md`, dan diff (diharapkan hanya artefak planning).  
**Keluar gate:** review owner atas scope, lanjut **V2-G01**; tidak ada izin code otomatis.

---

## V2-G01 — Keputusan produk dan sinkronisasi BMAD

**Tujuan:** Menjadikan scope Project & builder V2 resmi tanpa menghilangkan kewajiban lama. **Prioritas P0.**

### Tasks

- [x] **V2-01-01** Rekam keputusan user tentang Project → banyak Reports → banyak Photos, satu pinned Template revision per Report, template global reusable. Evidence: `docs/v2-execution/DECISIONS.md` D-V2-04; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/REQUIREMENT_TRACEABILITY_V2.md`; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G01.md`. Owner-approved requirement; no implementation claim.
- [x] **V2-01-02** Rekam aturan membuat/membuka Project: tidak ada project-per-photo; Quick Add mewarisi Project yang jelas dipilih; bila tidak ada konteks, pemilihan eksplisit. Evidence: TODO V2 owner-designated rule, `REQUIREMENT_TRACEABILITY_V2.md` reconciliation row; runtime/navigation behavior remains unverified for G03.
- [ ] **V2-01-03** Putuskan legacy project `Laporan Sebelumnya`, visible/archive behavior, empty v7 handling, pindah Project, dan aturan penghapusan/arsip.
  Partial decision record: existing Reports visible under the owner-specified `Laporan Sebelumnya`; archiving retains Reports/Photos. Empty-v7 “no empty legacy Project” is provisional per overnight goal. Project reassignment/hard-delete behavior remains unresolved; see `DECISIONS.md` and `COUNCIL_G01.md`.
- [x] **V2-01-04** Putuskan field Project minimal dan required/optional Report field berdasarkan template. Hindari banyak formulir wajib. Evidence: owner-authorized engineering defaults in `FOTOLAPOR_OMP_OVERNIGHT_GOAL.md` §3 and `docs/v2-execution/DECISIONS.md` D-V2-07; defaults are not final owner product sign-off, and existing form compatibility remains to be tested.
- [ ] **V2-01-05** Putuskan scope Report template switching dan cara memetakan nilai/foto lama saat berpindah.
- [x] **V2-01-06** Putuskan MVP Builder: editor blok terbatas, live preview, bukan drag-freeform Word/Canva; validasi 3 custom template Free. Evidence: owner-approved builder scope, `todo.txt` Screen H, `docs/v2-execution/DECISIONS.md` D-V2-05; runtime/product persistence not claimed.
- [ ] **V2-01-07** Putuskan apakah backup manual offline termasuk release scope, dan bagaimana memberi peringatan risiko uninstall/device loss tanpa klaim cloud.
- [ ] **V2-01-08** Tetapkan definisi kualitas PDF profesional berdasarkan sampel owner, bukan hanya kata “rapi” dan “cantik”.
- [ ] **V2-01-09** Susun Architecture Decision Records: `AD-V2-PROJECT`, `AD-V2-FIELDS`, `AD-V2-PREVIEW-PDF`, `AD-V2-LEGACY`, `AD-V2-RELEASE-DATA-LIFETIME` (gunakan konvensi repo aktual).
- [ ] **V2-01-10** Perbarui artefak planning BMAD melalui **traceable delta** setelah keputusan: PRD → architecture → IA/UX → epics/stories → acceptance mapping; jangan overwrite history/story yang `done`.
- [ ] **V2-01-11** Beri identitas BMAD story resmi untuk tugas baru; kaitkan silang ID tersebut dengan `V2-xx` di TODO V2.
- [x] **V2-01-12** Jalankan Council 5 perspektif pada keputusan P0; catat keberatan minor vs blocker, bukti, pemilik keputusan, dan alasan akhir. Evidence: canonical `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G01.md`; one-orchestrator structured review, not independent agents or a formal BMAD workflow. G01 remains open.

### Gate acceptance

- [ ] Tidak ada pertentangan requirement utama antara V1/BMAD/V2 tanpa rationale dan tanggal perubahan.
- [ ] Setiap P0 memiliki keputusan yang disetujui owner atau eksplisit tertahan.
- [ ] Project dan Report ownership memiliki invariants dan contoh user journey.
- [ ] Dokumen BMAD memetakan story + acceptance; status Gate V1 tetap tidak berubah.

**Bukti wajib:** `V2_DECISION_LOG.md`, `BMAD_REQUIREMENT_DELTA_MAP.md`, ADR, revision/diff, `COUNCIL_G01.md`.  

Artifact crosswalk: the existing `docs/v2-execution/DECISIONS.md` is the V2 decision log (`V2_DECISION_LOG.md` role); canonical `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/REQUIREMENT_TRACEABILITY_V2.md` is the BMAD delta map (`BMAD_REQUIREMENT_DELTA_MAP.md` role). No duplicate planning files were created.
**Izin berikutnya:** owner memberi **persetujuan implementasi terpisah** untuk story/gate yang akan dikerjakan, bukan otorisasi global tanpa batas.

---

## V2-G02 — Project database: desain migrasi aman & proof sebelum pengguna nyata

**Tujuan:** menyiapkan relasi satu Project untuk setiap Report, menjaga semua data Room v7 dan file terkait. **Prioritas P0; gate data kritis.**

### Kontrak data yang tidak boleh dilanggar

- `Project` punya banyak `Report`; setiap `Report` persis satu Project dalam skema final, kecuali masa staging migrasi fixture yang terisolasi.
- `TemplateDefinition` tetap global; `Report` menyimpan ID/schema/revision/hash/name yang dipin.
- `Photo.reportId` tetap menjadi sumber kepemilikan foto; **jangan tambah `Photo.projectId`**.
- `activeReportId` tetap sumber benar untuk kamera/import; `lastProjectId` hanya membantu shortcut dan harus divalidasi.
- `ON DELETE RESTRICT`/archive-first; tidak ada cascade delete pada laporan/foto ketika Project diarsipkan/dihapus.
- Jangan menyalin ulang/menimpa file foto hanya untuk mengganti pengelompokan Project.

### Tasks

- [ ] **V2-02-01** Ambil ekspor Room schema yang benar untuk v1–v7 dan migration chain existing; pastikan hash schema/konfigurasi test sesuai commit baseline.
  Partial evidence (checkbox remains open): `test-results/v2-g02/v2-02-01-baseline-inventory.txt` records exported schemas 1–7, identity hashes, current migration chain, KSP/test configuration, and file/blob hashes. Equality to the commit baseline is unverified because the source/schema files are absent from HEAD and the two staged build-config additions differ from their working copies.
- [x] **V2-02-02** Bandingkan **minimal dua strategi**: (A) `projects` + `Report.projectId NOT NULL FK` dengan rebuild tervalidasi, (B) transition nullable/association yang menjaga konsistensi melalui migrasi bertahap. Tuliskan trade-off risiko FK, SQLite rename/drop, rollback, dan final invariant. Evidence: `reviews/MIGRATION_ALTERNATIVES.md`, `test-results/v2-g02/final-migration-instrumentation.log` (fixture-only; not production decision).
- [x] **V2-02-03** Pilih strategi hanya setelah executable fixture; jangan menyalin sketsa SQL `PROJECT_MIGRATION_PLAN.md` sebagai production SQL tanpa validasi.
  Provisional engineering choice only: direct `Report.projectId NOT NULL FK RESTRICT` with transactional table rebuild is retained for isolated Room-v8 tests because the association-table fixture did not enforce exactly one Project. Registered v1–v7→v8 fixtures now pass; production schema/backfill approval and rollout remain explicitly open. Evidence: `reviews/MIGRATION_ALTERNATIVES.md`, `reviews/PROJECT_SCHEMA_DECISION.md`, `test-results/v2-g02/room-migration/0d251e7e369244e981591f41c2aa5df5/`.
- [ ] **V2-02-04** Tentukan shape minimal Project: ID stabil, nama, waktu dibuat/diubah, status arsip; tambahan field menunggu approval. Pakai Room query/index yang memenuhi layar Project tanpa kompleksitas berlebihan.
- [x] **V2-02-05** Siapkan fixture populated v7: Report draft, completed/archived, pending-delete; dengan/ tanpa Photo; Unicode, null metadata, beberapa revisi template, `activeReportId` DataStore. Evidence: `ProjectMigrationDesignInstrumentedTest.kt`, `test-results/v2-g02/final-migration-instrumentation.log`.
- [x] **V2-02-06** Siapkan fixture v7 **kosong** dan fixture duplikasi/urut foto ekstrem; uji legacy seed policy sebelum disetujui.
  Evidence: the earlier test-only SQLite candidate asserted `ProjectMigrationDesignInstrumentedTest#emptyV7FixtureDoesNotSeedAnUnattachedLegacyProjectInCandidate` and extreme/duplicate order rules. The registered Room 7→8 `ProjectRoomMigrationInstrumentedTest#emptyV7DatabaseMigratesWithoutCreatingALegacyProject` now also passed on API36, confirming zero legacy projects/reports and valid FKs after migration: `test-results/v2-g02/room-migration/0d251e7e369244e981591f41c2aa5df5/`. Empty-v7 no-seed remains the authorized provisional default, not final production sign-off.
- [x] **V2-02-07** Jalankan migration path dari **seluruh versi Room yang memang disupport** (v1–v7) ke skema target; validasi exported schema/Room identity, nama index, FK.
  Latest evidence (2026-10-28, Room 2.8.5, API36 `emulator-5560`): `ProjectRoomMigrationInstrumentedTest#everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV8` exercised each exported v1–v7 start schema into registered Room v8; build `BUILD SUCCESSFUL`; latest class run reports `OK (6 tests)` with five PASS plus one intentional host-phase assumption SKIP; identity `354efb9aaf5143c6e36b0cba5dd50664`; FK/index/data assertions passed. `test-results/v2-g02/room-migration/1ac46e9339e84336a9908318decb6a5b/instrumentation.txt`.
- [x] **V2-02-08** Validasi `PRAGMA foreign_key_check` kosong; count Report/Photo/Project benar; seluruh ID, status, sortOrder, file path/source hash, caption, consent GPS, report/template revision sama setelah migrasi. Evidence: latest registered Room 7→8 fixtures compare v7 Report/Photo columns/values and assert project/report/photo counts, FK/index names, template pins and exact Room identity; `test-results/v2-g02/room-migration/1ac46e9339e84336a9908318decb6a5b/instrumentation.txt`.
- [x] **V2-02-09** Uji close/reopen, process stop di boundary aman, low-storage preflight, failure sesudah staging sebelum table swap, dan rollback transactional dengan failpoint test-only.
  Evidence (2026-10-28, API36 `emulator-5560`): latest class run `1ac46e9339e84336a9908318decb6a5b/instrumentation.txt` has five PASS plus one intentional host-phase assumption SKIP (not six passes). `failureImmediatelyBeforeFirstSwapRollsBackStagedCopiesAndCanRetry`, `injectedFailureAfterMigrationBodyLeavesV7FixtureReadableAndRetryable`, and `insufficientStoragePreflightRefusesBeforeStagingAndPreservesV7ForRetry` passed. The low-space branch injects a zero-available-bytes provider, verifies a clear recoverable error and untouched v7 rows/schema before DDL, then retries with the real filesystem provider; no disk fill/actual ENOSPC was performed.
  Successful v8 process-stop/reopen was separately proven using the same UUID fixture: host phases each `OK (1 test)` after a completed v7→v8 migration, force-stop, and second-process reopen; Report/Photo digests, template pins, active report, file hashes, schema identity v8 and FK integrity matched. Evidence: `test-results/v2-g02/room8-process-restart/99e68849bb31409fa6000da2b40cb927/`.
  Remaining limitation for the task: actual filesystem exhaustion and full application backup/restore were not tested; the task covers the preflight branch and safe fixture recovery only.
  No user/default database, physical device, or emulator storage fill was used.
- [x] **V2-02-10** Desain backup yang konsisten untuk SQLite WAL: database quiesced/checkpoint/copy/verify; jangan raw-copy DB aktif tanpa WAL, jangan menyebut restore v7 aman setelah ada write v8. Evidence: the isolated API36 Room-v7 WAL fixture asserted a committed non-empty WAL before checkpoint, closed before copying the main DB file, then matched the copied file hash, `quick_check`, FK check, full Report/Photo row digests, v7 `user_version`, and Room-v7 reopen: `test-results/v2-g02/wal-copy/45bf7f95ea394e7481187780170e46a3/`; runner `scripts/test-v2-g02-wal-backup.ps1`. Database-only fixture; not a full app backup or production restore.
- [x] **V2-02-11** Verifikasi template file revisions, foto privat, export snapshots, serta `activeReportId` tetap dapat diakses setelah migrasi. Jangan mengklaim file dan DB satu transaksi. Evidence: synthetic fixture hash checks and active-ID resolution in `ProjectMigrationDesignInstrumentedTest.kt`; final API36 log.
- [x] **V2-02-12** Tulis recovery plan untuk migrasi gagal vs validasi setelah commit; cegah destructive fallback, silent data drop, dan downgrade yang menghilangkan perubahan v8. Evidence: existing `reviews/RECOVERY_RUNBOOK.md` preflight, transaction rollback, post-commit validation, and no-v7-downgrade-after-v8-writes sections; focused WAL/reopen evidence at `test-results/v2-g02/wal-copy/45bf7f95ea394e7481187780170e46a3/`. Plan deliverable is complete; post-commit execution/recovery remains untested.
- [x] **V2-02-13** Review Council Risk Officer + Evidence Keeper terhadap SQL final/test logs sebelum mengizinkan patch schema pada aplikasi. Review recorded in canonical `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G02.md` (2026-10-28 06:38 +07): `REVISE / EXPERIMENT REQUIRED`, isolated-fixture use only, not rollout approval; independent reviewer found P1 missing Project assignment in report creation. The review is a completed review task, not permission to launch against the default DB.

### Gate acceptance — P0 (semua wajib)

- [ ] Skema target dan backfill legacy disetujui owner.
- [x] Fixture semua supported Room migrations PASS tanpa row loss/ID change/orphan FK. Evidence: v1–v7→v8 Room fixtures, exact column/value preservation, FK/index/identity checks; latest run `test-results/v2-g02/room-migration/0d251e7e369244e981591f41c2aa5df5/instrumentation.txt`.
- [x] Fault injection sebelum table swap dan sesudah migration body menghasilkan v7 yang tetap terbaca, tanpa partial staging yang diperlakukan sukses; retry berhasil. Evidence: `failureImmediatelyBeforeFirstSwapRollsBackStagedCopiesAndCanRetry` and `injectedFailureAfterMigrationBodyLeavesV7FixtureReadableAndRetryable` in `test-results/v2-g02/room-migration/1ac46e9339e84336a9908318decb6a5b/instrumentation.txt`.
- [x] Validasi restart dan template pin/hash lulus. Evidence: `test-results/v2-g02/room8-process-restart/99e68849bb31409fa6000da2b40cb927/` (successful v8 migration→host force-stop→second-process reopen; UUID synthetic fixture, template pins and photo/template/export hashes preserved).
- [x] Test menjalankan database **terisolasi**, bukan file data pengguna. All latest migration instrumentation uses UUID `MigrationTestHelper` databases on API36 `emulator-5560`; no default database or physical device was accessed.
- [ ] Rencana backup/recovery dapat dijalankan/dibuktikan; tidak ada `fallbackToDestructiveMigration`.

**Bukti wajib:** `MIGRATION_ALTERNATIVES.md`, `PROJECT_SCHEMA_DECISION.md`, migration tests/logs/row-diff manifest, `RECOVERY_RUNBOOK.md`, `COUNCIL_G02.md`.  
**Hard STOP:** tidak boleh rollout Room schema real sampai gate ini PASS dan owner menyetujui story migrasi spesifik.

---

## V2-G03 — Project management dan alur Report yang jelas

**Tujuan:** pekerjaan lapangan dikelompokkan secara benar, tetapi tetap cepat dioperasikan. **Prioritas P0; tergantung V2-G02 PASS.**

### User flow yang menjadi target

`Home / Project terakhir → Project Detail → Tambah Report → Katalog Template → Lihat Contoh → Gunakan Template → Form Report → Detail Report → Ambil/Impor Foto → Preview → Export`.

- Tombol kamera global jika belum ada Report aktif **tidak** mengirim pengguna ke error dead-end. Ia meminta memilih/membuat Report dalam Project yang jelas.
- Setelah pengguna kembali ke Project, Report tetap ada; pengguna bisa melanjutkan tanpa foto salah masuk Report lain.
- Project tidak memiliki Template tersendiri; tiap Report bebas memilih desain berbeda.

### Tasks

- [ ] **V2-03-01** Tambahkan model/query Project dan `Report.projectId` mengikuti migrasi yang lulus V2-G02; simpan mapping legacy sesuai keputusan.
- [ ] **V2-03-02** Bangun Home/Project List: Project terakhir, buat Project, cari/buka Project, jumlah Report, status arsip; jangan menampilkan informasi teknis seperti schema hash.
- [ ] **V2-03-03** Bangun Create Project form minimal; validasi nama, cancel tanpa DB row, tidak ada Project duplikat dari double tap.
- [ ] **V2-03-04** Bangun Project Detail: report list per Project, nama template, tanggal, jumlah foto/status, tombol `Buat laporan`, akses Report lama.
- [ ] **V2-03-05** Bangun `Lanjutkan Project`/`Quick Add Report`: wariskan Project **yang eksplisit terlihat**; jika last Project diarsipkan/tidak ada, minta pilihan baru.
- [ ] **V2-03-06** Perbaiki selector Template: tap kartu membuka halaman **contoh**; tombol `Gunakan Template` baru menuju create form; back/cancel tidak membuat Report.
- [ ] **V2-03-07** Cegah shortcut langsung dari `Bawaan · gunakan` yang melewati preview atau ganti dengan flow yang terbukti tidak membingungkan; **reuse** preview existing (`TemplateCatalogPreview`) daripada menulis ulang.
- [ ] **V2-03-08** Pastikan create Report tepat satu kali, selalu mengunci ID Project dan revisi Template; form hanya meminta field required yang diatur dalam desain (setelah model field tersedia, integrasi final G05).
- [ ] **V2-03-09** Bangun Report Detail Project-aware: breadcrumb Project, judul, template, tanggal, metadata, foto/urutan, tambah foto, preview, ekspor; reuse layar yang sudah memiliki fungsi terkait.
- [ ] **V2-03-10** `activeReportId` tetap otoritas kamera. Perpindahan Project hanya mengganti konteks navigasi, **bukan secara diam-diam tujuan foto**.
- [ ] **V2-03-11** Implement archive-first dan akses kembali Project terarsip; jangan cascade delete Report/Photo/Template/Export. Hard delete Project dengan Report ditahan sampai kebijakan terpisah.
- [ ] **V2-03-12** Uji app restart, kembali ke Project terakhir, Report terakhir, switching Project/Report, dan nested back behavior; cegah laporan atau sesi foto tertukar.
- [ ] **V2-03-13** Tes kegunaan alur dua Project dan satu Project berisi 10 Reports memakai template berbeda; buat draft/cancel/edit pada saat bersamaan.

### Gate acceptance

- [ ] 1 Project dapat menyimpan **10 Reports** berbeda dan Report berisi Template revision masing-masing.
- [ ] 1 Template dapat dipakai di banyak Project; update Template sumber tidak memengaruhi Report lama.
- [ ] Semua foto/metadata tetap report-scoped, termasuk setelah restart/switch.
- [ ] Project archive tidak menghapus/hide total akses ke Report/Photo.
- [ ] Tidak ada Report tercipta hanya karena pengguna melihat contoh atau membatalkan pilihan.
- [ ] Legacy Reports dapat diakses melalui Project legacy tanpa kehilangan ID/file.

**Bukti wajib:** migration+repository focused tests, screenshot flow, E2E Project/Report/capture, restart/db assertions, `COUNCIL_G03.md`.

---

## V2-G04 — Template UX prototype + standar desain PDF (jalur B independen)

**Tujuan:** sebelum membuat UI baru yang mahal, buktikan desain template mudah dipahami dan hasil contoh PDF **diinginkan owner**. **Prioritas P0 nilai produk.**

### Riset dan keputusan desain

- [x] **V2-04-01** Audit ulang katalog preview existing yang menurut audit sudah dapat menampilkan sample halaman. Tandai jalur yang melewatinya; jangan duplikasi renderer tanpa alasan. Evidence: `docs/v2-execution/G04_TEMPLATE_PREVIEW_AUDIT.md`.
- [x] **V2-04-02** Siapkan **4 template referensi berbeda struktur**, bukan hanya header/warna: (1) Kunjungan Sales, (2) Servis AC, (3) Inspeksi, (4) Progres Proyek. Evidence: `docs/v2-execution/G04_SAMPLE_DESIGN.md`.
- [x] **V2-04-03** Untuk masing-masing: spesifikasi field/sections/foto/keterangan/table/checklist/hasil yang relevan; satu halaman dengan sedikit foto dan satu multipage dengan foto banyak. Evidence: `G04_SAMPLE_DESIGN.md`; all four compact and 20-photo samples generated.
- [x] **V2-04-04** Buat sample output lokal dengan **data sintetis/CC0**, diberi `DATA CONTOH`; jangan mengambil foto privat webcam/galeri pengguna untuk preview. Evidence: 20 generated PNGs and eight PDFs under `test-results/v2-g04/template-prototype-api36/final-output/`.
- [x] **V2-04-05** Tetapkan token desain awal (title, section, metadata, body, caption, divider, spacing, margins, photo grid, reserved footer). Angka/font/warna final ditentukan sesudah review visual. Named tokens only: `G04_SAMPLE_DESIGN.md`; final style awaits owner.
- [x] **V2-04-06** Cek contoh untuk A4 portrait, layout foto 1/2/4 kolom, landscape source, before/after, long caption, page break, signature/notes bila relevan. Visual findings and limits: `PDF_VISUAL_BASELINE.md`; AC final-page signature orphan and small 4-column photos retained.
- [x] **V2-04-07** Buat prototype **bounded block editing + sample live page preview** yang terisolasi dan bisa dibuang; jangan mengubah DB user atau mengaktifkan editor freeform. Test-only prototype and focused API36 result: `G04_PROTOTYPE_EVIDENCE.md`.
- [x] **V2-04-08** Uji urutan interaksi di layar kecil: `Pilih desain → Lihat contoh → Ketuk blok → Edit properti → Lihat perubahan → Simpan`; sediakan `Move up/Move down`, bukan hanya drag. **Verified only in the isolated Sales test prototype at 480×854**; save writes a test-only text artifact, not a reusable product template. Evidence: `test-results/v2-g04/template-prototype-api36/instrumentation-flow-480x854-final-evidence.log` and `flow-final-evidence/`.
- [x] **V2-04-09** Definisikan kebijakan preview multi halaman: satu halaman pada satu waktu, indikator `1 / N`, navigasi maju/mundur, tidak merender semua bitmap fullsize sekaligus. Focused API36 test verifies 1/N and next/previous; `G04_PROTOTYPE_EVIDENCE.md`.
- [ ] **V2-04-10** Owner memilih desain baseline dari sampel. Catat apa yang tidak diterima dan alasan, bukan klaim subjektif “premium”.
- [x] **V2-04-11** Lakukan Council loop: apakah tiap komponen benar-benar perlu? apakah preview nyata konsisten dengan output PDF? apa jalan tersederhana yang tidak mengulang engine? Structured five-lens review (single orchestrator, not independent agents): `COUNCIL_G04.md`; owner visual decision remains pending.

### Gate acceptance

- [ ] Owner dapat menunjuk **4 output contoh** dengan struktur berbeda yang layak menjadi patokan desain.
- [x] Desain contoh jelas menampilkan judul, petugas, lokasi/tanggal, susunan foto dan footer. Verified from rendered samples and all-page footer-region checks; details in `PDF_VISUAL_BASELINE.md`.
- [x] Prototype sederhana dapat mendemonstrasikan blok diubah → preview langsung ikut berubah, tanpa mengubah Report existing. Focused API36 interaction test; no Room/report access; see `G04_PROTOTYPE_EVIDENCE.md`.
- [x] Tidak ada klaim “PDF profesional PASS” sebelum output aktual dari engine diperiksa nanti di G06. This milestone explicitly records visual limits; owner selection and G06 review remain pending.

**Bukti wajib:** sample PDF/PNG per desain, `PDF_VISUAL_BASELINE.md`, user flow prototype, `COUNCIL_G04.md` dan sign-off visual owner.

---

## V2-G05 — Custom Template Builder & data field dinamis per Report

**Tujuan:** membuat template yang benar-benar fleksibel, bukan hanya mengubah label visual. **Prioritas P0 UX; tergantung kontrak field + jalur integrasi.**

### Kontrak objek

```text
TemplateDefinition (global, immutable revisions)
  - templateId / lineage / schemaVersion / revision / hash
  - blocks / style tokens / field definitions / photo grouping rules

TemplateFieldDefinition
  - stable fieldId (tidak bergantung label)
  - label / type / required / allowed options

Report
  - projectId / reportId
  - pinned templateId + revision/hash
  - report metadata and values for the pinned fieldIds
  - photos by reportId / category / caption / order

ReportFieldValue
  - reportId + stable fieldId + typed value
```

**Usulan tipe awal:** `SHORT_TEXT`, `MULTILINE_TEXT`, `DATE`, `SINGLE_CHOICE`, `CHECKLIST_ITEM`. Tabel input kompleks, formula, signature digital legal, field bercabang dinamis, rich-text Word-level **bukan scope** tanpa keputusan baru.

### Tasks

- [ ] **V2-05-01** Finalkan schema block/field version dan `fieldId` stabil; label berganti tidak membuang nilai Report lama.
- [ ] **V2-05-02** Bandingkan Room table vs versioned JSON values. Tentukan migration/path recovery secara terpisah dari Project v8 bila masuk akal; **jangan mengasumsikan nomor DB v9** sebelum desain selesai.
- [ ] **V2-05-03** Implement mode **Edit Desain Template** terpisah dari **Isi Laporan**; perubahan desain tidak menulis ReportFieldValue pengguna.
- [ ] **V2-05-04** Buat layar starter: `Template bawaan`, `Duplikasi desain`, `Mulai sederhana`, contoh data jelas.
- [ ] **V2-05-05** Pertahankan kontrol editor lama yang berguna (nama, A4 orientation, photos/page, logo, urutan/blok), lalu tambah halaman preview nyata yang membaca draft state.
- [ ] **V2-05-06** Tapping komponen di preview memilih blok terkait; tersedia fallback list dengan label & aksesibilitas keyboard/TalkBack.
- [ ] **V2-05-07** Buat editor properti terbatas untuk teks, foto grid, caption, kategori foto, metadata, requiredness, pilihan field, checklist, tabel sederhana.
- [ ] **V2-05-08** Tambah `Add Block`, hapus dengan konfirmasi, `Move up/down`, cancel changes, save revision; cegah perubahan hilang saat pindah tab/preview.
- [ ] **V2-05-09** Preview dari sample data tidak pernah membuat Report atau menyalin foto pengguna. Label selalu `Data contoh — tidak disimpan`.
- [ ] **V2-05-10** Gunakan `LayoutPlan` versi terkontrol sebagai sumber geometry/pagination editor preview, catalog preview, report preview dan PDF. Pisahkan rendering tekniknya bila perlu, tetapi jangan punya aturan layout kontradiktif.
- [ ] **V2-05-11** Simpan revisi Template immutable; laporan lama tetap pinned meski Template diubah, diberi nama baru, disembunyikan/dihapus dari picker.
- [ ] **V2-05-12** Free slot dihitung berdasarkan **identitas custom template tersimpan yang masih selectable**, bukan revision count atau jumlah Report yang memakai template tersebut.
- [ ] **V2-05-13** Form Report mengikuti field template yang dipin; required hanya sesuai definisi; nilai optional boleh kosong; `staffName` policy harus diputuskan/selaras dengan onboarding.
- [ ] **V2-05-14** Bila fitur ganti template pada Report disetujui: candidate preview + compatibility mapping (`fieldId`, type, categories/photos), tampilkan kehilangan mapping, minta konfirmasi; cancel harus mempertahankan seluruh data lama.
- [ ] **V2-05-15** Error schema/field unknown harus terlihat manusiawi, menyebut elemen bermasalah, tidak silently drop. Hindari teknis ID/hash di layar normal.
- [ ] **V2-05-16** Uji 200% font scale, 48dp target, small viewport, tombol Save/Cancel selalu bisa dijangkau, seluruh fitur tersedia tanpa gesture drag-only.

### Gate acceptance

- [ ] Pengguna bisa membuat custom template dalam aplikasi dengan preview nyata sebelum Save.
- [ ] Mengubah blok langsung memperbarui preview; Cancel memulihkan keadaan; save/reopen mempertahankan layout dan versi.
- [ ] Field `Nama Toko`/`Hasil Kunjungan` contoh dapat berbeda nilainya antara Report A dan B yang memakai Template sama.
- [ ] Perubahan label field dengan `fieldId` sama tidak menghilangkan nilai yang sesuai.
- [ ] Template source yang diedit/dihapus tidak mengubah Report/PDF historis.
- [ ] Free custom-template #1–#3 dapat disimpan; #4 ditolak dengan penjelasan tanpa menghapus draft/report; revisions tidak memakai slot.
- [ ] Render/footer tetap sesuai seluruh halaman; semua percobaan tanpa internet.

**Bukti wajib:** template field schema ADR, repository tests, screen recording/screenshot before-after, report-value isolation test, version-pinning test, `COUNCIL_G05.md`.

---

## V2-G06 — Empat desain laporan unggulan + PDF yang profesional

**Tujuan:** memperbaiki kualitas output, bukan sekadar antarmuka. **Prioritas P0 kualitas produk.**

### Format dan konten minimal yang dibedakan

| Template unggulan | Struktur khas yang wajib dapat dicontohkan | Foto |
|---|---|---|
| **Kunjungan Sales** | Ringkasan kunjungan, identitas toko, display, hasil, tindak lanjut | Dokumentasi display dan kondisi lokasi |
| **Servis AC** | Identitas unit, kondisi awal, tindakan, hasil pemeriksaan, catatan | Before / proses / after manual-category |
| **Inspeksi** | Lokasi/objek, checklist, temuan, prioritas, tindak lanjut | Bukti tiap temuan/kategori |
| **Progres Proyek** | Identitas pekerjaan, bagian/pekerjaan, progres keterangan, kendala | Grid dokumentasi per bagian |

Delapan nama template bawaan yang sudah ada **jangan dihapus** untuk mencapai hanya empat desain. Empat di atas adalah **baseline kualitas/desain pertama**; kemudian audit dan perbaiki katalog lain agar delapan built-in tetap kompatibel, tidak mengubah Report lama yang memakai versi existing.

### Tasks

- [ ] **V2-06-01** Pelajari kode export nyata (`PdfDocument`, `LayoutPlan`, `ReportPreviewCompiler`, immutable template revision); **jangan ganti engine** sebagai respons kosmetik.
- [ ] **V2-06-02** Buat style token per semantic block: dokumen title, section heading, metadata label/value, body, caption, table header/cell, divider, footer; jangan pakai satu `Paint` 11pt untuk semuanya.
- [ ] **V2-06-03** Sesuaikan density/margin agar laporan beberapa foto tidak menyisakan ruang kosong besar tanpa alasan, tetapi tetap nyaman dibaca/print.
- [ ] **V2-06-04** Foto 1/2/4 kolom sesuai desain, aspect ratio aman, portrait/landscape, pilihan fit/crop yang eksplisit, caption per foto dan kategori manual.
- [ ] **V2-06-05** Uji overflow text panjang, metadata kosong optional, tabel sederhana lintas page boundary, page break di dekat foto repeatable, before/after yang jumlahnya tidak seimbang.
- [ ] **V2-06-06** Pastikan footer branding ditempatkan di reserved band semua halaman, tidak bisa dipindah/ditimpa template block; tidak merusak company footer yang dibolehkan.
- [ ] **V2-06-07** Pertahankan temp file → render → `PdfRenderer` validation → final publish. Gagal export harus mengembalikan keadaan aman tanpa PDF sukses palsu.
- [ ] **V2-06-08** Bandingkan input sama untuk Template preview / Report preview / PDF final: page count, element bounds/order, gambar dan style token yang sama. Pixel-diff dalam toleransi yang disepakati, bukan klaim pixel-identical tanpa bukti.
- [ ] **V2-06-09** Render screenshot setiap halaman PDF sampel; inspeksi setidaknya halaman pertama, padat, transisi, akhir; periksa clipping/overlap/whitespace dan image orientation.
- [ ] **V2-06-10** Uji foto sumber hash unchanged, semua photo ID muncul sekali dan tepat urut, dokumen dapat dibuka offline, footer halaman pertama sampai akhir.
- [ ] **V2-06-11** Pertahankan `PDF Quality` settings yang sudah ada; bedakan decode-resolution Economy/Standard/High dari kualitas encoding JPEG turunan—jangan salah label.
- [ ] **V2-06-12** Lakukan review visual owner menggunakan hasil **PDF dari engine produk**, bukan mockup statis atau screenshot editor saja. Revisi sampai ada persetujuan visual yang terdokumentasi.
- [ ] **V2-06-13** Periksa asset & lisensi untuk referensi/ikon/font/template; jangan menyalin desain proprietary dari internet tanpa izin.

### Gate acceptance

- [ ] 4 template unggulan mempunyai **section dan field yang benar-benar berbeda**, bukan warna/judul berbeda saja.
- [ ] Owner menyetujui hasil PDF sebenarnya untuk keempat desain.
- [ ] Zero clipping/overlap pada seluruh halaman fixture acceptance yang diuji, plus footer semua halaman.
- [ ] Preview/report/PDF sama secara struktural (bounds, urutan, content, page breaks) pada input fixture identik.
- [ ] Foto asli/hash tak berubah, eksport berhasil offline dan dapat dibuka.
- [ ] Template bawaan/revisi lama masih bisa dipakai oleh Reports yang sudah ada.

**Bukti wajib:** 4 sample-PDF dari exporter + PNG halaman + approval visual owner, comparison report, tests, `COUNCIL_G06.md`.

---

## V2-G07 — Kamera: layout, konteks Report, orientasi, aksesibilitas

**Tujuan:** memperbaiki overlap yang dilaporkan pada screen kamera tanpa rewrite CameraX. **Prioritas P0 keamanan UX; bisa independen dari migrasi.**

### Tasks

- [x] **V2-07-01** Reproduce screenshot overlap API36 at 100% and 200% font scale. If emulator fails, report blocker; do not claim fixed. 100% default (host `font_scale=1.0`) at 720×1280 was captured; at 200%, geometry test RED at 480×854 confirmed context/preview overlap, while 720×1280 had not shown it. After fix, focused test PASS at 480×854 and 720×1280. Evidence: `camera-capture-preview-regression.png`, `camera-small-viewport-live.png`, `camera-context-overlap-red-instrumentation.log`, `camera-streaming-visibility-instrumentation.log`, `camera-context-layout-standard-instrumentation.log`, `camera-standard-viewport-live-after-fix.png`.
- [x] **V2-07-02** Inspect Compose constraints, safe area/insets, layering, preview crop and viewport. Evidence: `CameraCaptureScreen.kt` preview remains 240dp / `FILL_CENTER`; camera UI is inside the `report-home-list` `WindowInsets.safeDrawing` host; context was positioned in the preview Box. 480×854/720×1280 screenshots and rectangle assertions identify the overlap.
- [x] **V2-07-03** Choose the smallest layout fix supported by reproduction; do not replace CameraX or change manifest orientation. Evidence: TDD RED in `camera-context-overlap-red-instrumentation.log`; `CameraReportContext` moved below the preview in `CameraCaptureScreen.kt`; focused 200%-font tests pass on both viewports. CameraX, preview size/crop, permissions and capture logic unchanged.
- [x] **V2-07-04** Tampilkan Project dan Report aktif yang tidak menutup shutter/context; `activeReportId` tetap sumber capture. **API36 emulator verified:** `ReportHomeProjectInstrumentedTest#cameraLayoutBoundsDoNotOverlapAt100PercentFontScale` and `#cameraLayoutBoundsDoNotOverlapAt200PercentFontScale` each returned `OK (1 test)`; exact text assertions cover Project + Report titles and active Report ID, while layout bounds keep camera controls in viewport. The `CameraMultiReportRestartInstrumentedTest` final run `e0a66d70cab443a79f901c3c94a7342a` additionally captured A=2/B=1 and verified every photo's owning Report ID. Evidence: `test-results/v2-g07/camera-overlap-recheck-20261028/test-project-context-green2-{100,200}.log` and `test-results/v3/camera-report-restart-e0a66d70cab443a79f901c3c94a7342a/`. Emulator scope only.
- [ ] **V2-07-05** Tombol shutter besar, back/cancel jelas, jumlah foto, akses photo review, tidak menutup capture preview penting; tetap bisa digunakan satu tangan.
  - Emulator portion is partially verified: `ReportHomeInstrumentedTest#cameraPhotoReviewIsReachableFromCaptureScreenWithoutScrolling` proves visible `Kembali`/`Lihat foto`, count update, no preview overlap, and photo review on API36; focused 480×854/200% camera accessibility regression also passes. Evidence: `test-results/v2-g07/camera-photo-review-api36/verification.md`. Physical one-hand ergonomics remain `DEFERRED — OWNER APPROVED`; leave this requirement unchecked.
- [x] **V2-07-06** UI utama portrait; source image orientation/EXIF portrait dan landscape tetap benar. Uji rotasi perangkat dan pembatalan agar state tidak hilang. Evidence API36: `orientation-validation-20261028-030302/` verifies portrait/landscape EXIF, dimensions and source hash; `camera-landscape-cancel-semantic-20261028-0316/instrumentation.log` verifies active-preview semantics after rotation, capture cancellation cleanup and active Report identity. Screenshot `clean-focused-20261028-025617/screenshots/additional_test_output/camera-landscape-capture-api36.png`. G07 remains partial.
- [x] **V2-07-07** Uji beberapa viewport, 100%/200% font, navigation modes, keyboard bila ada, TalkBack semantics; screenshot before/after berdampingan. Evidence API36: default 1.0 runtime camera screenshot/test at 720×1280; 200% accessibility test at 480×854 and 720×1280; the same 200% semantics test passed in gesture navigation (`navigation_mode=2`) and three-button navigation (`navigation_mode=0`), each `OK (1 test)`. Paired output: `test-results/v2-g07/camera-nav-modes-api36-20261028-032310/camera-controls-navigation-before-after.png`; raw screenshots/logs and restored mode in that directory. Camera has no editable input and hides IME on entry (`CameraCaptureScreen.kt:117-124`); TalkBack semantics role/actions are asserted by the Compose test, not a live spoken-service session. Emulator only.
- [x] **V2-07-08** Uji capture multiple quick photos, pindah Report dan back/restart agar foto tidak salah relasi. **Final API36 evidence, `emulator-5554` (720×1280):** `scripts/test-v2-07-08-camera-restart.ps1 -Serial emulator-5554 -RunToken e0a66d70cab443a79f901c3c94a7342a`; build/install, capture `OK (1 test)`, host force-stop of app/test, verify `OK (1 test)`. Two Project-backed Reports; CameraX captures A=2/B=1; report IDs, active ID, photo IDs, original SHA-256/size, paths and derivatives match before/after process restart; TSV snapshots byte-identical; fixture cleaned and CAMERA restored denied. Evidence: `test-results/v3/camera-report-restart-e0a66d70cab443a79f901c3c94a7342a/README.md`. Physical camera remains deferred; no V2 gate or V1 Gate 2 status changed.

### Gate acceptance

- [ ] Tidak ada overlap/clipping elemen interaktif pada matrix layar yang disepakati.
- [ ] Kamera dapat capture/cancel, original tetap utuh, metadata benar, Report ID tepat.
- [ ] Source portrait/landscape tidak salah orientasi.
- [ ] Jika uji webcam emulator bukan bukti hardware fisik, nyatakan keterbatasan itu jelas.

**Bukti wajib:** reproduksi baseline, screenshots before-after, ADB/logcat, CameraX focused tests, `COUNCIL_G07.md`.

---

## V2-G08 — Baseline performa PDF & eksperimen kompresi

**Tujuan:** mengetahui ukuran, waktu, dan memori sesungguhnya sebelum mengubah renderer. **Prioritas P1, risiko tinggi pada report besar.**

### Tasks

- [x] **V2-08-01** Buat generator/manifest fixture 300 JPEG **unik**, dengan SHA-256 berbeda, konten piksel berbeda, portrait+landscape, gambar detail dan sederhana, dimensi sumber bervariasi (mis. 2–12 MP).
- [x] **V2-08-02** Jalankan exact **product export path `ProductPdfExporter`**, bukan hanya POC/exporter sintetis, untuk 10/20/50/100/300 foto unik dengan setup yang sama.
- [x] **V2-08-03** Ulangi pada Economy/Standard/High bila masuk akal; simpan seed, input hashes, template, metadata, halaman, output bytes, bytes/photo, durasi, storage tersisa, PSS/RSS/heap sampling interval dan status responsiveness.
- [x] **V2-08-04** Bedakan **sampled maximum PSS** dari true peak memory; jika mampu gunakan profiler/Perfetto untuk native/PDF memory, jangan mengklaim memory konstan karena bitmap direcycle satu per satu.
- [x] **V2-08-05** Validasi PDF setiap halaman, setiap photo ID tepat sekali, page/footer lengkap, orientasi tepat, original hashes unchanged.
- [x] **V2-08-06** Periksa alur Share pada laporan tipikal 10–30 foto; ukuran file & pengalaman kirim tidak boleh diasumsikan sesuai limit platform tertentu tanpa verifikasi.
- [ ] **V2-08-07** Hanya jika benchmark menuntut, buat **satu eksperimen export-only** kompresi/resampling. Kandidat encode JPEG 82/88/92 adalah *trial*, bukan default otomatis; ukur apakah `PdfDocument` benar-benar menghasilkan bytes lebih kecil.
- [ ] **V2-08-08** Bandingkan before/after kualitas visual, crop, orientation, halaman, waktu, PSS, PDF bytes; usulan aturan evaluasi pengurangan 30% bytes boleh diuji, tetapi bukan requirement produk tanpa approval.
- [x] **V2-08-09** Uji low-storage, cancelled export, process death/retry, partial temp cleanup; jangan hapus foto asli atau publish dokumen rusak sebagai berhasil.
- [x] **V2-08-10** Simpan keputusan: keep current engine / targeted improvement / separately approved rearchitecture, berdasarkan bukti.

### Gate acceptance

- [x] Baseline 10/20/50/100/300 foto **unik** tersedia dengan metode reproducible.
- [x] Semua hasil diuji dibuka; footer, foto, hash, urutan dan pagination tervalidasi.
- [x] Tidak ada klaim benchmark POC setara product path.
- [x] Perubahan kompresi, bila ada, menunjukkan benefit terukur tanpa degradasi yang tidak disetujui.
- [x] Kegagalan storage/retry bersifat aman dan tidak merusak sumber.

**Bukti wajib:** `PDF_BENCHMARK_V2.md`, fixture manifest, profiler/log, before-after sample, `COUNCIL_G08.md`.

---

## V2-G09 — Regresi, integrasi offline, recovery, dan uji pengguna awam

**Tujuan:** memastikan semua perubahan terhubung benar dan dapat dipakai lapangan. **Prioritas P0 sebelum release.**

### 09.1 Tes regresi wajib

- [ ] **V2-09-01** Mulai dari klasifikasi historis 190 tes: 18 stale fixtures/selectors, 14 harness, 5 unknown. Jangan mengejar green dengan mematikan test tanpa pengganti.
- [ ] **V2-09-02** Isolasi ulang **4 kasus import foto** sebelum mengubah path import: `corruptImageIsRejectedAndLaterBatchPhotosRemainUsable`, `selectedLocalPhotosAreCopiedPrivatelyAndPreserveMetadata`, `identicalPhotoImportWarnsAndKeepsBothRows`, `unavailablePhotoProviderIsReportedAndRemainingBatchContinues`.
- [ ] **V2-09-03** Catat hasil isolated template-limit yang pernah lulus, dan rerun fokus jika builder/import terkait berubah.
- [ ] **V2-09-04** Perbaiki script runner/args/permission preflight untuk host-phase process-death/recovery/notification/offline; hindari contamination antar test.
- [ ] **V2-09-05** Update stale selector ke test tags/semantics stabil tanpa melemahkan assert bahwa UI benar-benar terlihat dan bisa digunakan.
- [ ] **V2-09-06** Jalankan focused tests setelah tiap story; full suite pada milestone integrasi, laporkan PASS/FAIL/SKIP yang faktual.
- [ ] **V2-09-07** Tambah boundary tests untuk active+pending-deletion reorder pada unique `(reportId, sortOrder)` dan file rename-before-DB transaction; reproduksi terlebih dahulu sebelum mengubah logic.
- [ ] **V2-09-08** Recovery export: interrupted temp/final output, SAF grant revoked, storage full, restart, retry/cancel WorkManager; pertahankan snapshot dan no-partial-success.

### 09.2 E2E lintas fitur

- [ ] **V2-09-09** Buat Project A dan B, Project A berisi **10 laporan** dengan beberapa template berbeda. Semua Report punya template revision dan Project ID benar.
- [ ] **V2-09-10** Capture/import foto di Report A, lanjut Report B, restart; verifikasi tidak ada cross-report photo transfer.
- [ ] **V2-09-11** Lihat contoh tanpa menyimpan Report; buat template custom, edit satu blok, lihat preview; simpan lalu gunakan di dua laporan dengan nilai field berbeda.
- [ ] **V2-09-12** Ubah template source: Report lama tetap versi semula; soft-delete template tidak membuat Report lama gagal dibuka.
- [ ] **V2-09-13** Export 4 jenis PDF unggulan; periksa semua halaman, footer, orisinal foto, dan approved visual baseline.
- [ ] **V2-09-14** Uji offline penuh (airplane mode), tidak minta login/Internet, tidak ada remote API yang diperlukan untuk capture/report/PDF.
- [ ] **V2-09-15** Uji project archive & legacy migration dengan database fixture; report dapat diakses/reopen setelah restart.
- [ ] **V2-09-16** Uji aksesibilitas 100%/200% font, small viewport, TalkBack spot-check, 48dp touch targets; semua flow dapat dikendalikan tanpa drag-only.

### 09.3 Usability test lapangan (perlu consent/sampel yang pantas)

- [ ] **V2-09-17** Rekrut **5 pengguna baru** yang belum mengetahui arsitektur app, mewakili minimal beberapa peran lapangan jika memungkinkan. Jangan memakai data privat asli tanpa izin.
- [ ] **V2-09-18** Lima tugas tanpa coaching: (a) lihat contoh template, (b) buat custom template sederhana, (c) buat Project+Report, (d) masukkan 10 foto, (e) preview dan ekspor PDF.
- [ ] **V2-09-19** Catat waktu/tap, task completion, kebingungan, error dan bantuan yang diminta. Kriteria numerik seperti minimal 4/5 sukses tanpa bantuan ditetapkan **sebelum** uji dan ditandai owner-approved/provisional, bukan diklaim pasca-fakta.
- [ ] **V2-09-20** Revisi wording/navigasi yang menghambat; ulangi tes bermasalah dengan sampel independen jika diperlukan; Settings tidak dirombak tanpa masalah nyata.

### Gate acceptance

- [ ] Semua skenario P0 dan migration integrity lulus; kegagalan lain tercatat dengan severity, tidak disembunyikan.
- [ ] Full suite milestone dijalankan dan status mutakhir terdokumentasi (jangan klaim 190/190 jika ada FAIL/SKIP).
- [ ] Offline E2E Project→Report→Photos→Preview→PDF berhasil beserta restart/recovery.
- [ ] Usability test memberi bukti bahwa alur cukup mudah; semua temuan blocking diselesaikan sebelum UX dinyatakan PASS.
- [ ] Batas pengujian emulator vs HP fisik dijelaskan jujur.

**Bukti wajib:** `E2E_V2_REPORT.md`, latest regression XML/log, screenshots/PDF per halaman, usability study result, `COUNCIL_G09.md`.

---

## V2-G10 — Release readiness, keamanan data, dan Google Play

**Tujuan:** menilai apakah produk layak didistribusikan, bukan otomatis menerbitkan. **Prioritas P1 setelah G09.**

### Tasks

- [ ] **V2-10-01** Review build release signing/AAB, target SDK & Google Play rules **pada tanggal rilis**; jangan memakai persyaratan historis tanpa verifikasi terbaru.
- [ ] **V2-10-02** Audit permission CAMERA, lokasi opsional, Photo Picker/SAF, export/share URI; tidak meminta permission luas tanpa kebutuhan.
- [ ] **V2-10-03** Audit privacy policy, Play Data Safety, backup setting, penyimpanan app-private, watermark lokasi dan komunikasi risiko uninstall.
- [ ] **V2-10-04** Tentukan apakah backup/restore manual offline perlu story tersendiri; jika ya, enkripsi/keutuhan paket, duplikasi ID, konflik revisi dan trial restore harus dispesifikasi sebelum dibangun.
- [ ] **V2-10-05** Validasi crash-free flows pada emulator dan setidaknya satu perangkat Android fisik **setelah izin akses/perangkat diberikan**; mencakup storage permission revoke dan low storage.
- [ ] **V2-10-06** Inventory dependency/lisensi/NOTICE, evaluasi ukuran APK/AAB dan startup; jangan menambah SDK analytics/cloud/ads secara diam-diam.
- [ ] **V2-10-07** Verifikasi seluruh user-visible `unlimited` bukan klaim mengabaikan ruang penyimpanan; jelaskan warning jika ruang tidak memadai.
- [ ] **V2-10-08** Lakukan review final atas watermark branding setiap PDF page, export yang dapat dibuka, original-file safety, project/report integrity.
- [ ] **V2-10-09** Rekonsiliasi Gate V1 yang masih berjalan (khususnya formal Gate 2), catat deferred physical criterion dan release blocker yang sebenarnya. Jangan menutup V1 tanpa tesnya.
- [ ] **V2-10-10** The Council release review independen berdasarkan artefak terbaru dan owner sign-off `GO / CONDITIONAL GO / BLOCKED`.

### Gate acceptance

- [ ] Tidak ada P0 unresolved dan tidak ada data-loss scenario yang diterima diam-diam.
- [ ] Release build dibuka dan diuji dengan data fixture/perangkat yang disetujui.
- [ ] Privacy/legal/Play readiness diverifikasi dari ketentuan aktual.
- [ ] Owner menyetujui release candidate secara eksplisit. `PASS V2-G10` tidak otomatis berarti sudah diunggah ke Play Store.

**Bukti wajib:** `RELEASE_READINESS_V2.md`, signed artifact hashes/build metadata (tanpa membocorkan signing keys), license report, Play checklist, Council sign-off.

---

## 03 — Matriks layar: apa yang wajib terlihat pengguna

| Layar | Isi minimum | Aksi primer | Jangan dilakukan |
|---|---|---|---|
| Home | Project terakhir/terbaru, akses template, Settings | `Lanjutkan Project` / `Buat Project` | Membuat Report tanpa konteks yang jelas |
| Project List | Nama, jumlah Report, aktivitas terakhir, status arsip | `Buka Project` | Menyembunyikan total laporan terarsip tanpa akses |
| Create Project | Nama wajib, field opsional yang disetujui | `Simpan Project` | Form panjang/membuat project duplikat |
| Project Detail | Daftar Report dengan template, tanggal, status, foto | `Buat laporan` | Memaksakan satu Template per Project |
| Template Catalog | Kategori, jenis built-in/custom, thumbnail/tujuan | `Lihat contoh` | Langsung menuju create form tanpa memahami desain |
| Template Preview | A4/halaman sampel, sample fields/foto, footer | `Gunakan template` | Menulis Report ke DB ketika sekadar preview |
| Template Builder | Starter, preview langsung, blok, properti, undo/cancel | `Simpan Template` | Canvas bebas kompleks, JSON mentah sebagai UI |
| Report Fill | Field sesuai Template pinned; required/optional jelas | `Simpan laporan` | Selalu wajib `staffName` jika template tidak membutuhkannya |
| Report Detail | Project breadcrumb, pinned Template, foto/urutan, edit, preview | `Ambil foto` / `Preview PDF` | Mengubah foto/report lain saat berpindah layar |
| Camera | Project+Report aktif, shutter, jumlah foto, close | `Ambil foto` | Overlap, landscape UI tak sengaja, salah reportId |
| Photo Review | Thumbnail, urut, kategori, caption, placement | `Simpan perubahan` | Menimpa/menghapus original diam-diam |
| Report Preview | Page 1/N, warning tepat, tanpa raw template ID | `Ekspor PDF` | Klaim siap bila input fatal belum valid |
| Export Result | File valid, page count, save/share | `Simpan` / `Bagikan` | Berhasil palsu saat temp file belum difinalkan |
| Settings | Nama petugas, PDF quality, tampilan/watermark existing | `Simpan` | Redesign total tanpa temuan |

### Kalimat UI yang diuji pengguna

- `Lihat contoh` / `Gunakan template` / `Edit desain` / `Buat laporan` / `Lanjutkan mengambil foto` / `Preview PDF` / `Simpan PDF` / `Bagikan`.
- Di editor: `Data contoh — tidak disimpan sebagai laporan`.
- Pada foto: `Foto akan masuk ke laporan: [judul]` dengan identitas Project.
- Jangan tampilkan `builtin.sales`, hash, revisi mentah, path file, atau error stack trace pada UI normal; diagnosa tetap tersedia di log/support.

---

## 04 — Matriks pengujian dan kualitas bukti

### Skenario kritis (minimum; tambahkan berdasarkan kode)

| Test ID | Input / tindakan | Expected | Gate |
|---|---|---|---|
| T-DATA-01 | Upgrade populated v7 ke skema baru | Semua ID/row, template pin, foto/hash tetap | G02 |
| T-DATA-02 | Upgrade v7 kosong | Sesuai kebijakan legacy empty yang disetujui | G02 |
| T-DATA-03 | Failpoint setelah staging copy | DB lama utuh dan bisa reopen | G02 |
| T-DATA-04 | Project archive dengan banyak Reports | Bisa dibuka lagi, tanpa cascade | G03 |
| T-DATA-05 | 10 Reports, 3 Templates dalam 1 Project | Mapping persis, tidak ada silang | G03/G09 |
| T-DATA-06 | Edit/hide Template yang dipin Report lama | Report lama identik, tidak hilang | G05/G09 |
| T-DATA-07 | Reorder active+pending deletion | Tidak duplicate order/data-loss | G09 |
| T-UX-01 | Tap built-in template | Sample preview; belum ada Report dibuat | G03 |
| T-UX-02 | Cancel preview dan create form | Zero unintended rows | G03 |
| T-UX-03 | Edit blok live | Preview berubah; Cancel rollback draft | G04/G05 |
| T-UX-04 | Free membuat custom #4 | Pesan jelas; tiga lama tidak hilang | G05 |
| T-UX-05 | 200% font / small viewport | Tombol & controls reachable | G05/G07 |
| T-CAM-01 | Multiple capture pada active Report | Semua Photo.reportId tepat | G07/G09 |
| T-CAM-02 | Switch Report dan restart | Tidak tersimpan ke Report sebelumnya | G03/G09 |
| T-CAM-03 | Portrait UI, landscape photo | UI tidak overlap, EXIF benar | G07 |
| T-PDF-01 | 20 foto campuran → multipage | Semua ID sekali, urut, footer semua | G06 |
| T-PDF-02 | Text panjang + table + image | No clipping/overlap/overflow | G06 |
| T-PDF-03 | Template preview vs final PDF | Sama layout plan, page bounds/order | G06 |
| T-PDF-04 | 300 gambar unik | Benchmark jelas & tervalidasi | G08 |
| T-SAFE-01 | Cancel/process death saat export | No partial published PDF | G08/G09 |
| T-SAFE-02 | Storage low / permission revoked | Retry aman, source utuh | G08/G09 |
| T-SAFE-03 | DOCX yang sudah didukung | Tidak rusak selama fitur lain dikembangkan | G09 |
| T-USR-01 | Pengguna baru buat 1 report + 10 foto | Dapat selesai dengan guidance minimal sesuai rubrik | G09 |

### Standar evidence manifest untuk **setiap** claim PASS

```yaml
story_id: "V2-xx-yy / official-BMAD-story-id-if-assigned"
commit_sha: "<full SHA>"
working_tree: "clean | dirty + changed-file summary"
build_variant: "debug | release"
test_environment: "Android API / AVD/device model / OS / resolution / font scale"
command: "exact command or deterministic automation entrypoint"
fixture_manifest: "generator/seed/photo count/SHA-256 references"
run_utc: "ISO-8601 timestamp"
result: "PASS | FAIL | SKIP | BLOCKED"
checks: "what was checked, count and assertions"
artifacts: ["test XML/log", "screenshots", "PDF", "hash comparison"]
known_limitations: ["what this test does NOT prove"]
review: "Council decision + owner approval if gate requires"
```

**Aturan:** PASS tes historis pada commit lama tidak boleh otomatis dipindahkan ke commit baru. Tes fokus tidak membuktikan seluruh E2E; screenshot mock tidak membuktikan PDF exporter. Bila tidak bisa memperoleh bukti, gunakan `UNVERIFIED`.

---

## 05 — Register risiko yang harus dipantau

| Risk ID | Tingkat | Risiko | Trigger / mitigasi | Penanggung jawab evaluasi |
|---|---|---|---|---|
| R-01 | Critical | Report/foto hilang akibat migrasi Project | Isolated fixture semua versi, backup/rollback tervalidasi; stop production migration | Risk Officer |
| R-02 | High | Proses kamera menyimpan ke Report salah | `activeReportId` tunggal, UI context, switching/restart E2E | Operator + QA |
| R-03 | High | Edit Template merusak laporan lama | Immutable revision/hash pin + version tests | Architect |
| R-04 | High | PDF tampak amatir walau valid | Owner-approved PDF visual samples dan inspeksi halaman aktual | Operator + Owner |
| R-05 | High | Preview dan PDF berbeda | Shared LayoutPlan + paired page comparison | Architect + QA |
| R-06 | High | PDF besar/PSS tinggi pada report banyak foto | Unique-photo benchmark path produk; no engine swap tanpa pembuktian | Evidence Keeper |
| R-07 | High | Original photo tertimpa/hilang | SHA-256 before/after, private derivative, cancellation recovery | Risk Officer |
| R-08 | High | DB transaction dan file rename berbeda waktu | Reconciliation/crash fixture sebelum cleanup otomatis | Risk Officer |
| R-09 | High | Muncul 37 FAIL full-suite secara historis | 18/14/5 triage, focused reproduction, milestone suite | QA + Evidence Keeper |
| R-10 | Medium | Builder terlalu rumit bagi awam | Block UI, sample preview, 5-person task study | Operator |
| R-11 | Medium | UI kamera menabrak controls | API36 100/200% font screenshot and targeted fix | UX + QA |
| R-12 | Medium | Offline data hilang saat uninstall/device failure | Jelaskan lifetime; owner putuskan manual backup/restore | Owner + Risk Officer |
| R-13 | Medium | Scope creep DOCX/cloud/AI/pembayaran | Freeze scope, traceable change request | Product Owner |
| R-14 | Medium | Bukti tes tidak sesuai build karena timestamp/commit | Evidence manifest dengan SHA, fixture, run UTC | Evidence Keeper |

**Eskalasi:** Setiap indikasi data loss, perubahan original file, salah reportId, footer hilang, atau migration corruption = `BLOCKED` untuk domain terkait sampai ada reproduksi/mitigasi. Cosmetic nit minor tidak boleh diperlakukan seperti data-loss issue.

---

## 06 — The Council operating procedure per gate

**The Council adalah disiplin review dengan lima lensa; jangan menyatakan lima agent independen sudah dijalankan jika hanya satu AI yang mensimulasikan perspektif tersebut.** BMAD Party Mode formal hanya diklaim jika benar-benar dipanggil dan tercatat.

| Lensa | Pertanyaan wajib |
|---|---|
| Contrarian | Bisakah solusi lebih kecil? Apakah kita memperbaiki komponen yang sebenarnya sudah bekerja? Apakah scope creep? |
| First Principles | Siapa pemilik data? Apa input/output? Bagaimana pengguna menyelesaikan pekerjaan dengan langkah paling sedikit? |
| Risk Officer | Apa skenario kehilangan data, downtime, gagal migrasi, retry dan rollback? Apa batas pemulihan? |
| Operator | Apakah alurnya mudah dipahami orang awam dan pengguna lapangan? Apa yang dilihat/ditekan sebenarnya? |
| Evidence Keeper | Bukti test/log/screenshot/PDF mana yang mendukung? Apa yang belum diverifikasi? Apakah commit cocok? |

**Loop minimum saat keputusan besar:**

1. **Proposal:** satu alternatif utama + paling sedikit satu alternatif realistis.
2. **Challenge:** kelima lensa mengajukan satu risiko/keberatan material masing-masing atau menyatakan tidak ada berdasarkan alasan.
3. **Revision:** perbaiki usulan dan catat trade-off, jangan menghapus dissent.
4. **Recheck:** jalankan ulang terhadap acceptance dan bukti; jika ketidakpastian memerlukan data baru, berhenti dan jalankan eksperimen spesifik.
5. **Decision:** `APPROVE DESIGN`, `EXPERIMENT REQUIRED`, `REVISE`, `BLOCKED`, `REJECT`. `APPROVE DESIGN` bukan `PASS TEST` atau izin auto-deploy.

**Catatan wajib per Council:** tanggal, commit, gate, proposal, argument pro-kontra, alternatif, keputusan, dissent, bukti, tes lanjutan, pemilik persetujuan.

### Council khusus yang tidak bisa dilewati

- [ ] Scope V2 Project + user journeys + baseline visual (G01/G04).
- [ ] Migrasi Project SQL/Room dan failure recovery (G02).
- [ ] Data custom field per-Report, template compatibility/snapshot (G05).
- [ ] PDF sample output dan performance decision (G06/G08).
- [ ] Milestone E2E & release candidate (G09/G10).

---

## 07 — Catatan implementasi untuk OMP + BMAD

### Instruksi pengerjaan yang harus selalu dibaca coding agent

1. Baca `todo-v2.md` dan `todo.txt`, artefak BMAD yang paling baru, `git status`, dan evidence manifest **sebelum** mulai satu story.
2. Cari ID story BMAD yang dipetakan. Bila belum ada, hanya lanjutkan planning/reconciliation, jangan mengarang ID atau mengubah status resmi.
3. Pilih **satu story dengan batas file dan acceptance yang jelas**; jangan membangun keseluruhan backlog dengan `/vibe` sekaligus.
4. OMP standar untuk audit, migrasi, perubahan bersama dan integrasi. `/vibe` hanya selektif untuk subtugas independen (mis. mock visual vs test fixtures) setelah ada izin dan aturan file ownership yang tidak konflik.
5. Ubah source **hanya jika** gate/story tersebut memiliki authorization yang eksplisit. Pembacaan, desain, dan uji fixture terisolasi harus dibedakan dari menulis data aplikasi.
6. Jangan jalankan perubahan destruktif, reset Git, migrasi database pengguna, publikasi Play Store, pembelian, atau unggah foto privat tanpa izin khusus.
7. Sesudah tiap story: build → focused tests → screenshot/PDF nyata jika UI/export terlibat → Council → catat hasil/limit → update checklist hanya yang terbukti.
8. Jika blocked: lakukan riset dan test terarah, dokumentasikan failure; jangan mengisi TODO dengan `PASS` palsu atau bypass acceptance.
9. Jangan memperkenalkan dependency/framework/cloud/server baru hanya karena lebih populer; buat ADR yang membuktikan kebutuhan dan biaya lisensinya.
10. Jangan mengulang full suite 190 tes setiap perubahan kecil; gunakan tes fokus dan satu full regression pada milestone integrasi dengan runner yang benar.
11. Simpan evidence artefak di lokasi repo yang disepakati (mis. `test-results/v2/...`), hindari file berisi foto personal/koordinat sensitif dalam Git.
12. Jangan mengklaim selesai, deploy, atau release tanpa artefak runtime dan owner gate yang sesuai.

### Template pembaruan status singkat (setiap handoff OMP)

```text
FOTOLAPOR V2 HANDOFF
- Date/commit/build:
- Gate & story:
- Scope / files changed:
- Requirements / decisions used:
- Tests run (exact command + PASS/FAIL/SKIP):
- Screenshots/PDF/log evidence:
- Source photo/DB integrity result:
- New risks/blockers:
- Council decision + dissent:
- Next permitted story:
- Owner approval needed (if any):
```

### Aturan update checklist

- [ ] Jangan centang item hanya karena file baru dibuat.
- [ ] Jangan naikkan Gate 2 V1 karena cerita V2 yang mirip sudah jalan; uji formal V1 tetap terpisah.
- [ ] Jangan menandai `PASS` jika ada blocker P0, data loss, atau bukti tidak cocok dengan build.
- [ ] Cantumkan `approved-by`, tanggal, commit, link evidence setiap perubahan status gate.
- [ ] Jika desain berubah, update `decision log`, affected ADR/PRD/story dan test traceability; jangan diam-diam menyesuaikan checklist agar terlihat selesai.

---

## 08 — Out of scope dan pekerjaan tertunda

**Tetap dicatat, tetapi tidak otomatis dikerjakan dalam V2 core:**

- [ ] **DEFERRED DOCX ADVANCED:** ekspansi kompatibilitas Word kompleks, layout bebas Word-fidelity, nested/positioned floating objects, converter Office baru. **Importer DOCX existing tetap harus lolos regresi kompatibilitas bounded.**
- [ ] **DEFERRED CLOUD/TEAM:** login, sinkronisasi, tim, approval, dashboard web, integrasi Drive/WA, backend.
- [ ] **DEFERRED AI:** OCR, AI categorization, LLM/report generation; tidak menjadi dependency fitur gratis.
- [ ] **DEFERRED PAYMENTS:** langganan Pro/pembayaran/billing UI komersial.
- [ ] **DEFERRED FULL CANVAS EDITOR:** editor bebas dengan posisi x/y, rich Word formatting, animasi kompleks.
- [ ] **DEFERRED LEGAL ESIGN:** jangan klaim blok Signature sebagai tandatangan elektronik sah tanpa desain/persyaratan khusus.
- [ ] **PROPOSED BACKUP:** export/import backup lokal baru bisa masuk setelah scope, keamanan, dan restore policy disetujui.
- [ ] **OUT OF SCOPE SETTINGS REDESIGN:** pertahankan tampilan Settings existing, kecuali defect spesifik terbukti.

---

## 09 — Milestone dan definisi “V2 selesai”

| Milestone | Makna untuk owner | Bukti minimum |
|---|---|---|
| M0 — Foundation agreed | Scope dan test baseline jelas | G00/G01 review + traceability |
| M1 — Data safe | Project migration terbukti non-destruktif | G02 fixtures/failure/reopen PASS |
| M2 — Work organized | Project berisi banyak Report, kamera tepat sasaran | G03 E2E dan screenshots |
| M3 — Templates understandable | Contoh template dan editor live benar-benar terlihat | G04/G05 demo + sample input |
| M4 — Reports look professional | 4 jenis PDF nyata diterima owner | G06 visual proof + footer/pagination tests |
| M5 — Camera & performance reliable | Overlap diperbaiki, stress evidence terukur | G07/G08 focused test/benchmark |
| M6 — V2 integrated | E2E offline dan usability cukup baik | G09 actual tests + user study |
| M7 — Ready for release review | Keamanan, Play, perangkat fisik dan kebijakan data dinilai | G10 evidence + owner sign-off |

### Definition of Done V2 (semua yang relevan, tidak bisa hanya “Build Successful”)

- [ ] Proyek dapat digunakan ulang dan mempunyai ≥10 laporan campuran template tanpa data silang.
- [ ] Katalog menyediakan preview contoh yang terlihat **sebelum** create form; cancel tidak membuat laporan.
- [ ] Template Builder punya live page preview dan custom fields yang disimpan per Report, bukan ke Template sumber.
- [ ] Empat jenis built-in unggulan terlihat berbeda secara struktur dan menghasilkan PDF yang disetujui pemilik.
- [ ] Preview/PDF konsisten dalam layout dan isi untuk format didukung; foto tampil tanpa clipping/distorsi pada fixture wajib.
- [ ] Semua halaman PDF menampilkan `Generated with FotoLapor`; foto asli/hashes tidak berubah.
- [ ] Kamera portrait-first dapat dipakai pada matrix device/font yang diuji, mengarah tepat ke active Report.
- [ ] Migrasi Room lama→baru lulus semua supported historical schemas dan fault injection, tidak ada row loss.
- [ ] Export PDF untuk jumlah foto tipikal dan stress sudah dikarakterisasi pada product path unik; kompromi kualitas/ukuran didokumentasikan.
- [ ] Full regression milestone dan empat kasus impor foto yang belum jelas ditangani secara terbuka; tidak ada status PASS palsu.
- [ ] Usability test memberi bukti, bukan sekadar opini, bahwa alur dapat dimengerti pengguna baru.
- [ ] Scope offline/Free/watermark dan importer DOCX existing tidak mengalami regresi.
- [ ] Gate V1 yang masih berjalan tidak ditutup tanpa kriterianya sendiri; physical-device status dilaporkan apa adanya.
- [ ] Owner memberi final approval sebelum klaim release-ready dan sebelum distribusi publik.

---

## 10 — Log keputusan dan gate handoff (diisi selama development)

| Tanggal | Gate/Story | Keputusan / perubahan | Status | Evidence / commit | Reviewer/Owner |
|---|---|---|---|---|---|
| 2026-10-27 | TODO V2 creation | Roadmap rinci dibuat dari paket audit + The Council. Tidak ada source code/DB/SDK yang diubah dalam pekerjaan pembuatan TODO. | PLANNING | Dokumen ini | Pending owner review |
| 2026-10-27* | V2-G00 | Baseline evidence prepared; emulator guest shell unresponsive; owner scope review pending. | COUNCIL REVIEW | `reviews/BASELINE_V2.md`, `reviews/EVIDENCE_MANIFEST.md`, `reviews/REQUIREMENT_TRACEABILITY_V2.md`, `reviews/COUNCIL_G00.md`; HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60` (dirty). | Owner review pending |
| 2026-10-28 05:48 +07 | V2-G01 | Owner-approved requirements, authorized defaults, unresolved decisions, and one-orchestrator five-lens Council review recorded; no application/schema change. | IN PROGRESS — partial decision evidence; gate open | `docs/v2-execution/DECISIONS.md`; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/REQUIREMENT_TRACEABILITY_V2.md`; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G01.md` | Open decisions and full BMAD/story delta remain |
| 2026-10-28 05:12 +07 | V2-G02 / V2-02-06 | Added isolated empty-v7 and extreme/duplicate sort-order fixture checks; candidate seed behavior observed only. | IN PROGRESS — fixture evidence | `docs/v2-execution/MIGRATION_POC_RESULTS.md`; `test-results/v2-g02/migration-g02-02-06-*`; HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60` (no commit). | Owner approval still required for final schema/backfill/empty policy |
| 2026-10-28 05:16 +07 | V2-02-01 | Inventoried schema exports 1–7 and the 1→2→…→7 migration chain; baseline hash comparison remains impossible because source/schema paths are absent from HEAD and build config is AM. | PARTIAL — checkbox remains open | `test-results/v2-g02/v2-02-01-baseline-inventory.txt` | Preserve staged/untracked work; no staging/commit/reset performed |
| 2026-10-28 | V2-G02 / V2-02-09 | Added UUID-fixture rollback → host force-stop → reopen verification. Safe post-rollback boundary only; no migration preflight exists. | IN PROGRESS — partial evidence | `docs/v2-execution/MIGRATION_POC_RESULTS.md`; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G02.md`; `test-results/v2-g02/process-restart/dee810d0ee204e8fb77330f6fbb096ac/`; HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60` (no commit). | Low-storage preflight and G02 owner decisions remain open |
| 2026-10-28 05:38 +07 | V2-G02 / V2-02-10/12 | Verified a synthetic Room-v7 WAL checkpoint → close → main-file copy → `quick_check` → Room reopen fixture; updated the existing recovery runbook and Council record. | IN PROGRESS — task evidence only; G02 open | `docs/v2-execution/MIGRATION_POC_RESULTS.md`; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/{RECOVERY_RUNBOOK.md,COUNCIL_G02.md}`; `scripts/test-v2-g02-wal-backup.ps1`; `test-results/v2-g02/wal-copy/45bf7f95ea394e7481187780170e46a3/`; failed assertion run retained at `test-results/v2-g02/wal-copy/7c83c9b1822c4d709a4d6e21918d27c0/`; HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60` (no commit). | Low-storage, migration integration, supported-version paths, baseline provenance and owner decisions remain open |
| 2026-10-28 05:48 +07 | V2-G01 decision reconciliation | Recorded owner-approved Project/Report/Template/Photo invariants, authorized defaults, unresolved decisions, and a transparent five-lens Council review; no code or schema changed. | IN PROGRESS — partial decision evidence; G01 open | `docs/v2-execution/DECISIONS.md`; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/REQUIREMENT_TRACEABILITY_V2.md`; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G01.md`; HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60` (no commit). | Project reassignment/deletion, field persistence, template-switch mapping, PDF sign-off, backup policy, and official BMAD story mapping remain open |
| 2026-10-28 | V2-G02 / V2-02-09 | Added deterministic available-space preflight and tested zero-space refusal, pre-swap/post-body transactional rollback, retry, and successful v8 process-stop/reopen using synthetic UUID fixtures. Task evidence complete; G02 remains open. | TASK PASS / GATE IN PROGRESS | `test-results/v2-g02/room-migration/1ac46e9339e84336a9908318decb6a5b/`; `test-results/v2-g02/room8-process-restart/99e68849bb31409fa6000da2b40cb927/`; `docs/v2-execution/MIGRATION_POC_RESULTS.md` | Actual low-storage exhaustion, full app backup/restore, baseline provenance, schema/backfill approval and Project-assignment defect remain unresolved |
| — | V2-G03 | — | BLOCKED BY G02 | — | — |
| — | V2-G04 | — | NOT STARTED | — | — |
| — | V2-G05 | — | BLOCKED BY G01/G03/G04 | — | — |
| — | V2-G06 | — | BLOCKED BY G04/G05 | — | — |
| 2026-10-28 04:18 +07 | V2-G07 | Focused API36 camera layout, orientation, accessibility, multi-Report restart, and direct photo-review evidence; physical checks remain deferred. | PARTIAL | `test-results/v2-g07/camera-photo-review-api36/verification.md`; `docs/v2-execution/STATUS.md`; HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60` (dirty, no commit). | Physical one-hand ergonomics/owner review pending |
| 2026-10-28 | V2-G08 | Initial runner argument parser was fixed after all 15 invocations got `count=-1`; a second run then passed all 15 product-export cases, but the wrapper exited 1 after ADB had successfully pulled artifacts because PowerShell treated progress stderr as terminating. Review of the fixture-profile assertion then proved the old “detail” grid only produced 44 sampled colors; the test now requires ≥256 distinct sampled colors for detail vs <256 for smooth, and the generator uses deterministic high-entropy noise. The final high-detail-verified 15-case run is executing. | IN PROGRESS — final matrix pending | `test-results/v2-g08/product-pdf-benchmark/20261028000000000000000000000001/`; `.../4ec555daa1c446db8c525cf8baf8a578/`; red entropy proof `.../fixture-entropy-red/b10bb66c1fdc4ef49e1f8a223f830c55/`; fixed runner `scripts/run-v2-g08-product-pdf-benchmark.ps1` | Prior 4ec metrics are retained as diagnostic, not final high-detail baseline; no production PDF code changed |
| — | V2-G09 | — | BLOCKED BY INTEGRATION | — | — |
| — | V2-G10 | — | BLOCKED BY G09 | — | — |
| 2026-10-27 (host clock; see evidence manifest) | V2-G00 | Baseline, manifest, traceability and Council evidence prepared; guest shell probe timed out; owner scope review pending. | COUNCIL REVIEW | `reviews/BASELINE_V2.md`, `reviews/EVIDENCE_MANIFEST.md`, `reviews/REQUIREMENT_TRACEABILITY_V2.md`, `reviews/COUNCIL_G00.md`; HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60` (dirty). | Owner scope review pending |
| 2026-10-28 04:18 +07 | V2-07-05 | Added visible Report photo-review action; focused API36 capture/review and 480×854/200% accessibility checks passed. Physical one-hand ergonomics remain deferred; requirement stays unchecked/PARTIAL. | PARTIAL | `test-results/v2-g07/camera-photo-review-api36/verification.md`; RED/GREEN logs, screenshots, `docs/v2-execution/COUNCIL_G07.md`; HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60` (no commit). | Structured Council by one orchestrator; physical owner review pending |

### Kalimat pertama yang disarankan ketika menyerahkan TODO ini kepada OMP

> Baca `todo-v2.md` sebagai *execution roadmap*, bukan izin otomatis mengubah kode. Baca `todo.txt` V1 dan artefak BMAD, identifikasi source commit serta bukti audit. Mulai **V2-G00 lalu V2-G01**. Jangan implementasi migrasi/UX sampai owner menyetujui story/gate. Pertahankan Gate 2 V1 `IN_PROGRESS`. Jalankan The Council di setiap keputusan berisiko dan laporkan evidence dengan jujur.

---

## Referensi internal (bukti yang menjadi dasar TODO ini)

1. `01_AUDIT_REPORT.md`, `02_COUNCIL_REVIEW.md`, `03_INFORMATION_ARCHITECTURE.md`, `04_TEMPLATE_BUILDER_SPEC.md`, `05_PDF_QUALITY_REVIEW.md`, `06_DATA_INTEGRITY_REVIEW.md`, `07_UX_REDESIGN_PROPOSAL.md`, `08_IMPLEMENTATION_BACKLOG.md`, `09_EXECUTIVE_SUMMARY.md`.
2. `REQUIREMENTS_DELTA.md`, `IMPLEMENTATION_GATE.md`, `PDF_PERFORMANCE_PLAN.md`, `POST_AUDIT_DECISIONS.md`, `PROJECT_MIGRATION_PLAN.md`, `REGRESSION_FAILURE_TRIAGE.md`.
3. `FOTOLAPOR_COUNCIL_DEEP_AUDIT_2026-10-27.md` (audit lintas dokumen; bukan tes source/runtime mandiri).
4. Root project V1 `todo.txt`, BMAD PRD/architecture/ADR/epics/sprint, Room schema exports, artefak API36 dan PDF **harus dibuka kembali oleh coding agent pada workspace sesungguhnya**, karena file tersebut tidak semuanya ada dalam paket lampiran pembuat TODO V2.

**STATUS FINAL SAAT DIBUAT: `PLANNING / REVISE — NO AUTOMATIC IMPLEMENTATION AUTHORIZATION`.**

## 11 — Addendum: autorisasi eksekusi lokal otonom

**Dicatat:** 2026-10-27 (waktu host; +07:00).  
**Sumber:** `FOTOLAPOR_OMP_OVERNIGHT_GOAL.md` yang diberikan pemilik proyek.

- Pemilik mengizinkan implementasi, perubahan source/test/dokumentasi, fixture sintetis, APK debug lokal, dan migrasi hanya pada fixture/emulator disposable di workspace terisolasi `C:\Users\jonatan\Documents\FotoLapor-overnight`.
- Izin ini menggantikan larangan implementasi historis di bagian 00 hanya untuk pekerjaan lokal yang aman; tidak mengubah requirement, acceptance criteria, keputusan produk yang belum disetujui, atau status Gate V1.
- Database asli, HP fisik, kredensial, layanan berbayar, Git push, publikasi, dan data privat tetap di luar izin.
- Sign-off visual owner, studi pengguna nyata, validasi perangkat fisik, serta keputusan material yang secara eksplisit masih memerlukan owner tetap tertunda; pekerjaan teknis independen boleh diteruskan.
- `todo.txt` V1 dan seluruh histori TODO V2 sebelum addendum ini tidak diubah. Checkmark dan status gate hanya boleh diperbarui setelah evidence memenuhi acceptance criteria yang ada.
- Status eksekusi saat addendum: `IN PROGRESS`; belum ada source, schema, atau database yang diubah dalam sesi ini.

## Addendum — V2-04-08 isolated small-screen interaction evidence

**Checkpoint:** 2026-10-28 05:05 +07:00 (host-reported). The requirement wording is unchanged; only the evidence-backed V2-04-08 task checkbox was updated.

- Target: explicit API36 `emulator-5560`, AVD `FotoLapor_API36_Overnight`; run viewport 480×854, restored and verified at 720×1280. Physical device was not accessed.
- Build: `gradlew.bat :app:assembleDebugAndroidTest --no-daemon --console=plain` → `BUILD SUCCESSFUL` in 16 s (`test-results/v2-g04/template-prototype-api36/build-flow-final-evidence.log`); test APK update install returned `Success` (`install-flow-final-evidence.log`).
- Test: `G04TemplatePrototypeInstrumentedTest#selectedDesignCanBePreviewedEditedReorderedAndSavedLocally` → `OK (1 test)`, 6.245 s (`instrumentation-flow-480x854-final-evidence.log`). It selects Sales from the four-option test catalog, opens the sample, edits title and follow-up, checks live layout text/body order, clicks Move Up and Move Down, and reads back the edited local test artifact.
- Screenshots and saved artifact: `test-results/v2-g04/template-prototype-api36/flow-final-evidence/`; the catalog and sample preview were visually inspected. The editor viewport scrolls between controls and preview; the reorder Canvas capture is partial. This does not prove production UI, template reuse/persistence, or full-page visual parity.
- Failure diagnosis retained: a wrapped `LayoutElement.Text` is represented in adjacent fragments, and the report title also appears in header metadata before the body title. The final test asserts joined visible text and the exact body title; no acceptance criterion was relaxed. Earlier diagnostic logs are retained.
- Only AndroidTest prototype/test code and evidence/status documentation changed. No production source, database/schema, dependency, V1 `todo.txt`, owner visual decision, or Gate status changed. V2-04-10 and G04 owner selection remain pending; V2-G04 stays `IN PROGRESS`; V1 Gate 2 stays `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.

## Addendum — Room migration-chain extension and v8 rollback evidence

**Checkpoint:** 2026-10-31; isolated workspace and disposable API36 fixtures only.

- `ProjectRoomMigrationInstrumentedTest.everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV9` passed on `FotoLapor_API36` / `emulator-5554`; each populated Room v1–v7 starting fixture reached v9 and retained Report/Photo rows, IDs, Project assignment, active Report selection, expected indexes/FKs, and identity hash. Evidence: `test-results/v3/room-v7-v9-chain-9b94374624cc4c51938952f33424a512/README.md`.
- `ProjectRoomMigrationInstrumentedTest.injectedFailureAfterV8ToV9BodyLeavesFixtureReadableAndRetryable` passed; a test-only callback mirrored current v8→v9 DDL and injected failure, leaving the fixture at v8 with existing rows intact; retry through production migrations reached v9. It does not inject inside the private production migration instance. Evidence: `test-results/v3/room-v8-v9-rollback-921ec32497474710b02819a55a79b612/README.md`.
- The earlier conflicting-index attempt was an invalid failure premise (`CREATE INDEX IF NOT EXISTS` is a no-op when the index name already exists); another earlier test registered 7→8 only against a v9 DB and Room correctly rejected the missing 7→9 path. Failed evidence is retained and diagnosed; no production migration code changed.
- No V2 checkbox, acceptance criterion, owner decision, or gate status changed. V2-G02 remains in progress and rollout is not authorized; V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`. No user/default DB or phone was accessed.
