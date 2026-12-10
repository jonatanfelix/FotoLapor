---
title: 'FotoLapor Android Gate 0 dan POC DOCX ke PDF Gate 2'
type: 'feature'
created: '2026-11-06'
status: 'in-review'
route: 'dispatch'
review_loop_iteration: 0
baseline_commit: '05411087d4d045bf61b6ad76f21ee18447a71d60'
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Belum ada APK atau hasil emulator; impor DOCX terbatas, pemetaan 20 foto, pagination, dan PDF offline berfooter belum terbukti. DOCX contoh memiliki header/logo, tabel, token, tetapi tanpa foto report.

**Approach:** Siapkan JDK17/API36 dan shell Kotlin/Compose; uji bounded OOXML → 20 foto → Layout Plan → `PdfDocument` di emulator. Ini eksperimen kelayakan yang diminta pengguna, bukan MVP atau persetujuan arsitektur.

## Boundaries & Constraints

**Always:** Pakai `_bmad-output` sebagai kontrak; jangan regenerasi PRD/UX/architecture/ADR/epics. Batasi ZIP/XML, relasi internal, dan partial writes; offline, tanpa `INTERNET`, sumber foto immutable. Catat APK, timings, sampled PSS, PDF size/pages. Uji dapat dijalankan atas instruksi pengguna saat Gate 1 masih DRAFT, tetapi Gate 2 tidak PASS sebelum seluruh gate criteria dan approval Gate 1 terpenuhi.

**Never:** Jangan bangun UI produk penuh, pilih library karena populer, klaim semua Word, tambah cloud/AI/analytics, sembunyikan gagal, nyatakan PASS tanpa runtime, atau tetapkan minSdk/budget rilis dari POC.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected | Failure |
|---|---|---|---|
| Valid offline | DOCX contoh + 20 foto dummy mixed + metadata | Semua foto terpetakan dalam Layout Plan; PDF terbuka dan berfooter | Catat output/diagnostik; tiada jaringan |
| Tidak didukung/unsafe | Bukan DOCX, corrupt, relasi traversal/eksternal, token unknown, cap terlampaui | Ditolak sebelum simpan | Kode stabil, redacted, tanpa partial write |

</frozen-after-approval>

## Code Map

- `{project-root}/_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/DOCX-COMPATIBILITY.md` — profil parser dan keamanan.
- `{project-root}/_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/TEMPLATE-ENGINE.md` — schema/layout/pagination/footer.
- `{project-root}/_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/examples/FotoLapor-Contoh-Template.docx` — fixture berisi header/logo/tabel dan 10 kemunculan token (6 scalar, 4 placeholder foto); 20 foto dibuat terpisah.
- `{project-root}/app/` — harness Compose minimal, importer DOCX terbatas, schema internal, layout/paginasi A4 bersama, renderer `PdfDocument`, serta tes unit/instrumentasi. Kamera dan persistensi laporan produk belum termasuk.

## Tasks & Acceptance

**Execution:**
- [x] Berkas proyek Android — shell Compose/API36/JDK17 `com.fotolapor.poc`, KGP2.3.21/AGP8.13.2/Gradle8.13/BOM2026.06.01; tanpa `INTERNET`; `allowBackup=false`. Percobaan KGP2.4.21 gagal saat pemrosesan metadata D8/R8.
- [x] `AppLaunchTest.kt`, `DocxImporterTest.kt`, `LayoutPlanTest.kt` — tes unit/launch, token/urutan/bounds, file rusak/placeholder tak dikenal/DTD/relasi eksternal/traversal/batas XML/rasio ekspansi ZIP.
- [x] `MainActivity.kt`, `DocxImporter.kt`, `TemplateValidator.kt`, `LayoutPlan.kt`, `PdfExport.kt` — harness, parser terbatas, block berversi/tabel sederhana, paginasi deterministik, ekspor PDF di worker dan footer tetap.
- [x] DOCX contoh disalin tanpa perubahan; `invalid/not-docx.docx` dan `invalid/corrupt-package.docx`; 20 foto sintetis portrait/landscape dengan metadata dummy.
- [x] `Gate2InstrumentedTest.kt` — mode pesawat, impor contoh, PDF 20 foto, file invalid, `PdfRenderer`, pemeriksaan latar/footer; suite instrumentasi final lulus **9/9**.
- [ ] Uji emulator terisolasi Apache POI/poi-tl/docx4j dan pengukuran APK/RAM/fidelity per kandidat — **BELUM DIJALANKAN**; bukti alternatif belum tersedia.
- [x] `_bmad-output/implementation-artifacts/gate2-evidence/run-2026-11-06-final-clean/` — APK, PDF, 8 screenshot halaman, 20 input, hash, log, bukti tes, `benchmark.json` dan `benchmark.md`.

**Acceptance Criteria:**
- Given API36 emulator siap, when `gradlew.bat clean test assembleDebug` dan install/launch dijalankan, then APK berjalan; screenshot/logcat tersimpan dan manifest tidak meminta INTERNET.
- Given airplane mode, when DOCX dan 20 foto diproses, then header/logo/tabel/token terbaca, P01–P20 muncul tepat sekali dalam Layout Plan/PDF, bounds/order benar, dan `PdfRenderer` membuka PDF.
- **PDF:** jika dokumen memiliki halaman, setiap screenshot halaman harus memperlihatkan footer tetap `Generated with FotoLapor` di area bawah tanpa overlap terlihat; tes instrumentasi memeriksa latar/geometri halaman dan memastikan ekspor berjalan di luar main thread. Input tidak aman harus ditolak. POC belum memiliki penyimpanan template, jadi rollback transaksional tidak diklaim.
- **Benchmark:** bukti harus mencatat toolchain, ukuran APK/PDF dan jumlah halaman, durasi, PSS sampel, urutan, serta status nyata tiap kandidat. Kandidat yang belum diuji tetap `NOT_RUN`; ambang dan status PASS tidak boleh direkayasa.

## Implementation Notes

- Lingkup dibatasi pada harness Android minimal dan eksperimen Gate 2; kamera, Room, sesi laporan, persistensi custom template, ekspor SAF, dan UI produk penuh belum dibuat.
- Percobaan KGP2.4.21 dengan AGP/R8 terpilih gagal saat pemrosesan metadata Kotlin; KGP2.3.21 adalah pin POC yang berhasil. JDK17/Gradle8.13/API36 sudah diverifikasi.
- Jalur Gate 2: bounded OPC ZIP/XML importer → block model berversi → layout/paginasi A4 bersama → Android `PdfDocument`. Bitmap foto diproses satu per satu; hash JPEG sumber tidak berubah.
- Assertion regresi emulator mereproduksi latar PDF transparan (`pixel=0`) sebelum renderer diubah untuk mengecat latar putih. Suite instrumentasi terhubung lulus setelah perbaikan. `AppLaunchTest` memakai direktori bukti unik agar run berulang tidak gagal karena direktori lama.
- Latest API 36 offline run passed 29 JVM unit tests and 9/9 instrumentation tests. The BMAD DOCX plus 20 mixed synthetic photos produced a 9-page/154,876-byte PDF; `PdfRenderer`, exact-phrase footer comparison, and manual review covered all pages. Final fixture and 10/50/100/300 stress artifacts are in `test-results/gate-2/avd-20261024-final-confirmed/`. The physical Infinix passed minimal UI launch/action validation over Wi-Fi ADB (1/1); camera, report session, DOCX/PDF, and physical offline behavior are not implemented/tested. The earlier large USB transfer still fails and was not retried.

## Spec Change Log

- Delegasi otonom eksplisit dari pengguna; tiga Council reviewers menyetujui arsitektur Gate 1 dengan syarat. Status Gate 1 diperbarui tanpa mengubah intent beku; DOCX tetap bounded dan unsupported content ditolak.

## Review Triage Log
### Individual findings and disposition

- BlindHunter-01 — `IMPLEMENTATION-ROADMAP.md:3` called the toolchain blocked after Gate 0 and Gate 2 evidence existed. **PATCH:** state current gate status and physical-device limitation.
- BlindHunter-02 — `IMPLEMENTATION-ROADMAP.md:33` still listed 10/50/100/300 runs and all candidate build/size measurements as unrun. **PATCH:** distinguish completed scale/APK build measurements from open runtime, RAM, fidelity, and recovery evidence.
- BlindHunter-03 — `TEMPLATE-ENGINE.md:163` called scale time and PDF size unmeasured. **PATCH:** record measured durations, PDF sizes, and sampled—not continuous—PSS.
- BlindHunter-04 — this spec's line 49 said 3/3 instrumentation tests, while the later API36 run passed 9/9. **PATCH:** corrected to the latest run; the older run remains historical evidence.
- BlindHunter-05 — `GATE-1-EVIDENCE-PACKET.md:13` reported only three instrumentation tests. **PATCH:** distinguish the historical 3/3 run from the later 9/9 run.
- BlindHunter-06 — `GATE-1-EVIDENCE-PACKET.md:17` said there were no scale results. **PATCH:** link the 10/50/100/300 API36 characterization and retain the limits of one emulator profile and sampled PSS.
- BlindHunter-07 — the same evidence-packet line said candidate APK deltas were unmeasured. **PATCH:** record the observed build/APK outcomes from `COMPATIBILITY-MATRIX.md`; keep runtime/RAM/fidelity unmeasured.
- BlindHunter-08 — this spec's candidate task said no candidate test had run. **PATCH:** clarify that build/APK-size probes ran, but candidate install/runtime/RAM/repeated-photo/PDF fidelity did not; the acceptance item stays open.
- BlindHunter-09 — `DECISION-LOG.md:34` treated D-005–D-021 as accepted although several rows remain Proposed. **PATCH:** clarify conditional baseline approval versus provisional, unverified decisions; preserve row statuses.
- BlindHunter-10 — `DECISION-LOG.md:36` said durable benchmark capture was pending. **PATCH:** record that benchmark artifacts exist and list remaining compatibility/security/recovery work.
- BlindHunter-11 — `ARCHITECTURE-PROPOSAL.md:99` said the POC established no stress performance. **PATCH:** acknowledge the bounded synthetic scale characterization without claiming device-independent performance.
- BlindHunter-12 — `GATE-1-EVIDENCE-PACKET.md:26` called approved architecture contracts drafts. **PATCH:** say approved with conditions, while preserving that contracts are not runtime proof and Proposed decisions remain provisional.
- EdgeCaseHunter-01 — `DocxImporter.parseDocument` appended `w:delText` as ordinary text instead of rejecting unsupported tracked changes. **PATCH:** add red/green importer regression and reject tracked-change elements.
- EdgeCaseHunter-02 — `w:tab` was ignored, joining surrounding text. **PATCH:** add regression; normalize a tab marker to four spaces and document that custom Word tab stops are not preserved.
- EdgeCaseHunter-03 — importer/layout ignored `w:pgSz` and `w:pgMar` although the approved profile names A4/Letter, portrait/landscape, and explicit margins. **PATCH:** add red/green parsing/layout/PDF tests and preserve only those declared geometries; do not silently narrow the contract.
- EdgeCaseHunter-04 — table text and photo in one cell were drawn at the same top position. **PATCH:** add a same-cell regression and stack text, photo, and caption within cell bounds.
- EdgeCaseHunter-05 — duplicate report of the 3/3 versus 9/9 count. **PATCH:** independently tracked as a duplicate evidence-drift finding; same evidence correction as BlindHunter-04/05.
- VerificationGap-01 — `AppLaunchTest` initially checked Activity lifecycle/title non-null, not rendered Compose content. **PATCH & VERIFIED:** assert visible title/status/action semantics and exercise the action on API 36; physical Infinix UI action also passed 1/1 over Wi-Fi ADB.
- VerificationGap-02 — Gate 2 initially counted dark pixels in each footer band. **PATCH & VERIFIED:** every rendered footer is compared against a PDF-rendered reference mask for the exact literal `Generated with FotoLapor`. The initial direct-Canvas comparison returned 0.1527 despite visible footer text; the PDF→`PdfRenderer` comparison avoids that raster-path mismatch and the latest full API 36 instrumentation run passed 9/9.

### Shared root-cause groups

1. **Evidence drift:** findings 01–12 and duplicate 17 are stale summaries after later successful runs. Patch living status/decision documents; retain dated historical run logs as historical, not as current status.
2. **DOCX contract gaps:** findings 13–15 are importer behavior inconsistent with the approved reject-on-unsupported/page-geometry contract. Add failing tests before minimal parser/model/layout changes.
3. **Layout overlap:** finding 16 violates table-cell geometry. Add a same-cell red test before changing row sizing/placement.
4. **Weak behavioral assertions:** findings 18–19 leave blank/wrong-content outcomes undetected. Strengthen instrumentation assertions against rendered UI/PDF output.

**Routing:** all findings are `PATCH`; none changes product intent or requires an owner decision. Any unsupported DOCX behavior remains explicitly rejected or normalized as documented. Runtime candidate-engine testing and physical-device validation remain open evidence, not silently deferred findings.

## Verification

**Perintah dan hasil terverifikasi:**
- `.\gradlew.bat clean test :app:assembleDebug --no-daemon` — earlier `BUILD SUCCESSFUL`; 22 unit test methods on Debug and Release (44 executions), zero failures. Final strict-footer `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon` — `BUILD SUCCESSFUL` in 22 seconds; 29 Debug JVM unit tests passed, and both APK variants assembled. Main APK: 11,467,716 bytes. Final logs: `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/build.log`; historical logs: `test-results/gate-0/final-clean-host-build.log`, `test-results/gate-2/avd-build-sdk-env-fix-utf8.log`.
- On the API36 AVD in airplane mode, the final strict `adb -s emulator-5554 shell am instrument -w -r com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` returned `OK (9 tests)` in 19.929 seconds. Transcript: `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/instrumentation.log`.
- Final run imported the BMAD DOCX, verified template structure/metadata, mapped P01–P20 once and in order, preserved source hashes, and exported off-main-thread. PDF: `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/gate2/gate2-evidence-15838266/gate2-output.pdf` (154,876 bytes, 9 pages, SHA-256 `05056dabe7e1e18145e35a7791cafc1ad40fabb24dcf11a0cd5c5f57c78d9615`). All nine page images were manually reviewed; strict footer-mask comparison had zero mismatches on every page. Manual record: `test-results/gate-2/avd-20261024-final-confirmed/manual-review.md`.
- Final strict stress run passed 10/50/100/300 photos: export 189/754/1,389/4,869 ms; 5/20/39/114 pages; PDF 93,734/344,134/654,208/2,113,439 bytes; max sampled process PSS 141,368/179,329/170,751/298,531 KiB. PSS samples are not continuous peak or Java heap. Raw evidence: `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/stress/fotolapor-stress-15840049/benchmark.json`.
- The API 36 app harness screenshot is `test-results/gate-2/avd-20261024-launch/app-launch.png`; the AndroidRuntime fatal filter was empty at `test-results/gate-2/avd-androidruntime-logcat.txt`.
- Physical handset: Infinix X6528B / Android 13 / API 33. Wi-Fi pairing and shell succeeded. The current 11,467,716-byte APK transferred in 1.148 seconds; remote size/SHA-256 matched. Both `pm install -r` and `adb install -r --no-streaming --no-incremental` returned `Success` over Wi-Fi. Launch returned `Status: ok` (1,275 ms initially; 1,753 ms after the alternative install); physical `AppLaunchTest` passed 1/1. Screenshots: `test-results/physical-device/screenshots/fotolapor-launch.png`, `screenshots/alt-flags-launch.png`, and `artifacts/ui-test/app-launch.png`. The earlier USB large transfer timed out; no USB retry. Exact USB transport cause remains unisolated. Phone connectivity was not changed, so physical offline/DOCX/PDF remain untested.
- Technical bounded-parser/`PdfDocument` POC passes on one API 36 AVD profile for the documented fixture, offline and with all-page branding. Formal Gate 2 remains `IN_PROGRESS`; physical product DOCX/PDF, broader compatibility/security, candidate runtime, low-storage, cancellation/restart, and recovery evidence remain open. No universal DOCX, product-core, or release-readiness claim.