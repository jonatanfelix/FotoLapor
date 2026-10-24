---
title: 'FotoLapor Android Gate 0 dan POC DOCX ke PDF Gate 2'
type: 'feature'
created: '2026-11-06'
status: 'ready-for-dev'
route: 'dispatch'
review_loop_iteration: 0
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
- `{project-root}/_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/examples/FotoLapor-Contoh-Template.docx` — header/logo/tabel/9 token; tidak ada 20 foto.
- `{project-root}/_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/IMPLEMENTATION-ROADMAP.md` — gate/version baseline; root: no app/Gradle source.

## Tasks & Acceptance

**Execution:**
- [ ] `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar`, `gradlew.bat`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml` — buat shell Compose API36/JDK17, `com.fotolapor.poc`, KGP2.4.21/AGP8.13.2/Gradle8.13/BOM2026.06.01; tanpa INTERNET.
- [ ] `app/src/androidTest/java/com/fotolapor/poc/AppLaunchTest.kt`, `app/src/test/java/com/fotolapor/poc/docx/DocxImporterTest.kt`, `app/src/test/java/com/fotolapor/poc/layout/LayoutPlanTest.kt` — tulis tes red dahulu untuk launch, token, order/bounds, corrupt/unknown/external/traversal/cap failure.
- [ ] `app/src/main/java/com/fotolapor/poc/MainActivity.kt`, `app/src/main/java/com/fotolapor/poc/docx/DocxImporter.kt`, `app/src/main/java/com/fotolapor/poc/docx/TemplateValidator.kt`, `app/src/main/java/com/fotolapor/poc/layout/LayoutPlan.kt`, `app/src/main/java/com/fotolapor/poc/pdf/PdfExport.kt` — implementasikan harness, bounded parser, layout deterministik, PDF per halaman/footer; tanpa library DOCX di jalur utama.
- [ ] `app/src/androidTest/assets/FotoLapor-Contoh-Template.docx` — salin fixture tanpa edit; tambahkan invalid assets pada `app/src/androidTest/assets/invalid/`. `app/src/androidTest/java/com/fotolapor/poc/PhotoFixture.kt` membuat 20 foto 10 portrait/10 landscape: P01–05 BEFORE, P06–10 LIST, P11–15 GRID, P16–20 AFTER, tanpa duplikasi.
- [ ] `app/src/androidTest/java/com/fotolapor/poc/Gate2InstrumentedTest.kt` — airplane mode, import, PDF, invalid cases, `PdfRenderer`, footer tiap halaman; spike terisolasi POI/poi-tl/docx4j bila Android build memungkinkan.
- [ ] `_bmad-output/implementation-artifacts/gate2-evidence/` — simpan APK, screenshot semua halaman, logcat, PDF, input hash, versi, benchmark JSON/CSV, page count dan hasil/failure kandidat.

**Acceptance Criteria:**
- Given API36 emulator siap, when `gradlew.bat clean test assembleDebug` dan install/launch dijalankan, then APK berjalan; screenshot/logcat tersimpan dan manifest tidak meminta INTERNET.
- Given airplane mode, when DOCX dan 20 foto diproses, then header/logo/tabel/token terbaca, P01–P20 muncul tepat sekali dalam Layout Plan/PDF, bounds/order benar, dan `PdfRenderer` membuka PDF.
- Given PDF memiliki halaman, when semua halaman dirender, then Layout Plan memuat footer tetap dan screenshot tiap halaman memperlihatkan “Generated with FotoLapor” di footer band tanpa overlap. Test membuktikan pemrosesan bukan main thread; input unsafe ditolak tanpa partial write.
- Given benchmark selesai, when evidence ditulis, then catat toolchain, APK/PDF size/pages, timing, sampled PSS, urutan, dan hasil kandidat. Jangan karang ambang/PASS; laporkan sebab/bukti/alternatif/trade-off jika gagal.

## Implementation Notes


## Spec Change Log

## Review Triage Log

## Verification

**Commands:**
- `gradlew.bat clean test assembleDebug` — unit tests pass, debug APK exists.
- `gradlew.bat :app:connectedDebugAndroidTest` — launch/POC instrumentation passes on active API36 emulator.
- `adb install -r app/build/outputs/apk/debug/app-debug.apk`; `adb shell am start -n com.fotolapor.poc/.MainActivity`; `adb shell dumpsys package com.fotolapor.poc` — launch succeeds, INTERNET permission absent.
- Instrumented `PdfRenderer` opens every page; manual review of saved page screenshots confirms exact footer branding and no content overlap.