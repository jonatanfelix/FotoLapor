# FotoLapor — Audit Implementasi dan UX

**Tanggal audit:** 2026-10-27 menurut jam host; artefak proyek memuat timestamp 2026-11-07, sehingga tanggal lintas artefak tidak dipakai untuk menyimpulkan urutan kerja.  
**Mode:** audit baca-saja; tidak ada perubahan aplikasi, test, database, template, dependency, atau runtime.  
**Sumber requirement:** `todo.txt` dibaca penuh dan tidak diubah; instruksi pemilik pada prompt audit ini diperlakukan sebagai kebutuhan tambahan yang harus direkonsiliasi dengan artefak kanonis sebelum implementasi.

## Ringkasan keputusan

- BMAD terpasang: **6.12.4**, modul `core` dan `bmm`; configured IDE `codex`. Artefak PRD/UX/architecture/ADR/epics/sprint dipakai. Audit ini menggunakan lima perspektif baca-saja; tidak mengklaim bahwa workflow/agent BMAD formal dijalankan.
- Status gate yang tercatat tetap: Gate 0 `PASS`, Gate 1 `APPROVED WITH CONDITIONS`, Gate 2 `IN_PROGRESS`; tes perangkat fisik tetap `DEFERRED — OWNER APPROVED`. Tidak ada status BMAD yang diubah.
- UX-01 “preview tidak ada” tidak lagi cocok dengan alur katalog saat ini: preview template dengan data contoh, pagination, dan footer tersedia dan diuji di API 36. Namun UX-02 masih sebagian benar: tombol `Bawaan · gunakan` dapat melewati preview.
- Isu berdampak paling nyata: (1) kamera API 36 pada screenshot tertahan menampilkan live image di belakang status/tombol; (2) model Project belum ada; (3) builder tidak mempunyai page preview langsung; (4) metadata report masih fixed, tidak mengikuti template; (5) template bawaan berbeda nama/heading, tetapi struktur/layout dasarnya hampir sama.
- PDF 20 foto benar-benar dibuat, dibuka, dipaginasi 11 halaman, dan memiliki footer pada setiap halaman. Inspeksi visual menunjukkan gaya sangat sederhana dan ruang putih besar; “profesional” belum dapat dinyatakan PASS. Tidak ada pixel-diff preview/PDF.
- Rekomendasi Council: **REVISE** sebelum implementasi arsitektur Project. Bukan menolak kebutuhan Project; artefak kanonis yang diminta tetap menjadi source of truth, tetapi kebutuhan Project yang baru ditulis pemilik belum ada di `todo.txt`, PRD, IA, architecture, atau epics. Migration/backfill dan lifecycle Project perlu disepakati dan dicatat terlebih dahulu.

## Metode dan batas bukti

- Identitas temuan `UX-01`…`UX-12` berasal dari prompt audit pemilik; pencarian repository tidak menemukan ID tersebut di `todo.txt`, `docs`, atau epics. ID itu dipakai di sini sebagai indeks audit, bukan ID native BMAD.
- Bukti dipisahkan menjadi: **source** (kode/schema), **API36 retained runtime** (test, screenshot, PDF/log sebelumnya), **audit ini** (JVM test yang benar-benar dijalankan), **owner-reported**, dan **[INFERENCE]**. Historical emulator PASS bukan verifikasi baru pada setiap build.
- OMP/API36 emulator adalah target yang diizinkan. Tidak ada akses ke Infinix, USB ADB, Wireless ADB, pairing, atau Android MCP.
- ADB emulator pernah merespons `get-state=device`, tetapi `adb shell getprop` timeout. Tidak ada launch, screenshot, logcat, atau instrumentation baru di audit ini. Screenshot API36 tersimpan yang relevan dipakai; beberapa artefak lama tidak cocok dengan source saat ini.
- Perintah baru: `powershell.exe -NoProfile -NonInteractive -Command "& '.\\gradlew.bat' --console=plain :app:testDebugUnitTest --tests 'com.fotolapor.poc.report.BuiltInTemplatesTest' --tests 'com.fotolapor.poc.report.DocxTemplateCandidatePreviewTest' --tests 'com.fotolapor.poc.report.ReportPreviewCompilerTest' --tests 'com.fotolapor.poc.template.TemplateDocumentStoreTest'"` → `BUILD SUCCESSFUL` dalam 14 s. XML hasil: masing-masing 2, 3, 12, dan 18 tes; **35/35 pass, 0 fail, 0 error, 0 skipped**. Bukti: `app/build/test-results/testDebugUnitTest/TEST-com.fotolapor.poc.report.BuiltInTemplatesTest.xml`, `...DocxTemplateCandidatePreviewTest.xml`, `...ReportPreviewCompilerTest.xml`, `...TemplateDocumentStoreTest.xml`. Muncul warning SDK XML v4 vs parser v3, non-fatal. Ini JVM-focused, bukan instrumentation/UI PASS.
- Full suite historis tetap `FAIL` (190 test, 37 failure, 10 skipped, 0 error; `test-results/regression/api36-full-suite-failed-20261027/verification.md`). Tidak diulang karena tidak ada perubahan source dan instruksi melarang pengulangan tanpa hipotesis baru.
- PDF 20 foto yang diperiksa: `test-results/story-screen-k/quality-e2e-output/pdf-output/output/story18-product-report.pdf`; 11 render berada di folder yang sama. Screenshot live-camera yang berisi pemandangan sekitar hanya dirujuk lewat path lokal; tidak disalin ke dokumen audit.

## Matriks gap

| ID audit | Prioritas | Status | Bukti utama | Kesimpulan |
|---|---:|---|---|---|
| UX-01 Preview template | P0 | NOT REPRODUCED | `TemplateCatalogPreview.kt`; Story 2.5 verification/screenshot | Preview katalog ada dan usable sebelum report dibuat. |
| UX-02 Alur memilih template | P0 | PARTIALLY CONFIRMED | `TemplateSelectionFlow.kt:637-652`; Story 2.5 | Preview tersedia, tetapi jalur “gunakan” langsung melewatinya. |
| UX-03 Custom Builder | P0 | PARTIALLY CONFIRMED | `CustomTemplateScreens.kt:193-349`; editor screenshot | Blok dapat diubah, tetapi tidak ada live page preview saat mengedit. |
| UX-04 Project management | P0 | CONFIRMED terhadap instruksi pemilik terbaru | `ReportDatabase` v7; `ReportEntity`; PRD/IA | Tidak ada Project entity, projectId, screen, atau route. Kebutuhan ini belum masuk artefak kanonis. |
| UX-05 Template ownership/versioning | P0 | PARTIALLY CONFIRMED | `ReportRepository.kt`; `TemplateDocumentStore.kt`; Story 2.4 | Pin versi/hash dan soft-delete melindungi report lama; asosiasi ke Project tidak ada. |
| UX-06 Kualitas visual PDF | P0 | PARTIALLY CONFIRMED | PDF 20 foto + 11 renders; Story 1.8 report | PDF valid/footer benar; tampilan minimal/plain dengan whitespace besar. “Profesional” belum tervalidasi. |
| UX-07 Camera screen | P0 | PARTIALLY CONFIRMED | Screenshot camera API36 100%/200%; `CameraCaptureScreen.kt` | Overlap live preview dengan status/tombol tampak pada bukti tersimpan; rotasi lintas orientasi belum diuji. |
| UX-08 Variasi template bawaan | P1 | CONFIRMED | `BuiltInTemplates.kt:20-77`; JVM test | Delapan nama/heading ada, tetapi semua memakai metadata, A4 portrait, dan photo-list satu kolom yang sama. |
| UX-09 Learnability | P1 | PARTIALLY CONFIRMED | Dashboard/onboarding screenshots; source; no field study | Shortcut duplikat, “Ambil foto” dapat membuka template picker, dan staf “opsional” onboarding diwajibkan saat simpan report. Usability belum diuji dengan pekerja lapangan. |
| UX-10 Report Detail | P1 | PARTIALLY CONFIRMED | `ReportHomeActivity.kt:1280-1468` | Detail berisi data/foto/preview/capture/import; tidak ada Project parent atau template switch setelah report dibuat. |
| UX-11 UI generik | P1 | PARTIALLY CONFIRMED | `DESIGN.md`; `TemplateSelectionFlow.kt:622-628`; screenshot | Material 3 neutral memang keputusan draft; satu chip hanya 44dp saat floor UX adalah 48dp. Identitas visual belum diputuskan. |
| UX-12 DOCX | Deferred | UNVERIFIED untuk Word umum; DEFERRED oleh pemilik | Compatibility spec dan bounded API36 E2E | Pertahankan importer yang ada; jangan klaim kompatibilitas semua dokumen Word. |

## Temuan terperinci

### UX-01 — Template Preview Missing

**Issue ID:** UX-01  
**Priority:** P0  
**User-reported behavior:** Template bawaan tidak mempunyai preview yang memadai.  
**Actual verified behavior:** Katalog memiliki screen preview terpisah yang menggunakan definisi terpilih, contoh metadata/foto, pagination, dan footer wajib. Screenshot `test-results/story-2-5/screenshots/story25-builtin-template-preview.png`; `story25-final-verification.md` menyatakan preview sample-only dan tidak membuat report sebelum aksi Use.  
**Expected behavior:** Melihat struktur dokumen sebelum memakai template.  
**Evidence:** `app/src/main/java/com/fotolapor/poc/report/TemplateCatalogPreview.kt`; `app/src/androidTest/java/com/fotolapor/poc/report/TemplateLibraryInstrumentedTest.kt`; `test-results/story-2-5/story25-final-verification.md`.  
**Affected files/classes:** `TemplateSelectionFlow.kt`, `TemplateCatalogPreview.kt`, `ReportPreviewCompiler.kt`, `TemplatePagePreviewRenderer.kt`.  
**Root cause:** Premis “preview tidak ada” kemungkinan merujuk versi/alur terdahulu; tidak terkonfirmasi pada implementasi dan bukti Story 2.5 saat ini.  
**Impact:** Tidak ada gap preview katalog pada alur eksplisit; pengguna masih dapat melewati preview (UX-02).  
**Recommended solution:** Pertahankan renderer dan test; jangan membangun preview kedua. Ubah hanya entry flow bila owner menerima UX-02.  
**Regression risk:** Perubahan flow dapat membuat report tercipta sebelum persetujuan Use atau mengubah revision yang dipreview.  
**Acceptance criteria:** Preview terpilih menggunakan definisi/hash yang sama dengan report; sample jelas diberi label; navigasi Back/Use benar; report count tidak berubah sebelum Use.  
**Verification status:** **NOT REPRODUCED** untuk klaim preview hilang; scope API36 bounded.

### UX-02 — Incorrect Template Selection Flow

**Issue ID:** UX-02  
**Priority:** P0  
**User-reported behavior:** Memilih template langsung meminta judul/nama pekerjaan sebelum desain dipahami.  
**Actual verified behavior:** Picker menyediakan tombol langsung `Bawaan · gunakan` dan tombol terpisah `Pratinjau …` (`TemplateSelectionFlow.kt:637-652`). Tombol Use langsung menavigasi ke form report. Jalur preview → Use → form juga ada dan teruji, tetapi preview tidak diwajibkan.  
**Expected behavior:** Lihat desain; tombol Gunakan Template pada preview baru membuka form.  
**Evidence:** `TemplateSelectionFlow.kt:637-652`; `TemplateLibraryInstrumentedTest` dan `test-results/story-2-5/story25-final-verification.md`.  
**Affected files/classes:** `TemplateSelectionFlow.kt`, `ReportHomeActivity.kt:934-963,1154-1229`.  
**Root cause:** Dua aksi (Use langsung dan Preview) ditampilkan berdampingan; pilihan Use melewati detail desain.  
**Impact:** Keluhan pemilik benar pada jalur langsung; pengguna dapat membuat report tanpa melihat layout.  
**Recommended solution:** Jadikan pemilihan card membuka preview; letakkan satu `Gunakan template` pada preview, baru setelah itu form report.  
**Regression risk:** Satu langkah tambahan untuk pengguna yang sudah hafal template; test perlu memastikan tidak ada report draft prematur.  
**Acceptance criteria:** Dari library, memilih template membuka preview; pembuatan report hanya dapat dimulai dari aksi Use di preview; Back tidak membuat draft; selected revision tetap sama.  
**Verification status:** **PARTIALLY CONFIRMED**.

### UX-03 — Custom Template Builder Confusing

**Issue ID:** UX-03  
**Priority:** P0  
**User-reported behavior:** Builder tidak memiliki preview/pengaturan visual yang jelas.  
**Actual verified behavior:** Builder mendukung nama, orientasi, jumlah foto per halaman, tambah/hapus/pindah blok, label field, logo, validasi dan save. Bagian `Pratinjau susunan blok` hanya menampilkan daftar nama blok; bukan render halaman. Screenshot `test-results/story-screen-k/screen-h-expanded-block-editor-current.png`. Preview katalog terpisah tidak mengikuti perubahan editor secara langsung.  
**Expected behavior:** Pilih starter, ubah blok, dan lihat hasil dokumen terisi secara langsung sebelum save.  
**Evidence:** `CustomTemplateScreens.kt:193-349`; `CustomTemplateDocumentFactory.kt:14-25,53-149`; `test-results/story-screen-k/` Screen H logs/screenshots; `todo.txt:450-478`.  
**Affected files/classes:** `CustomTemplateScreens.kt`, `CustomTemplateDocumentFactory.kt`, `TemplateCatalogPreview.kt`, `LayoutPlan.kt`.  
**Root cause:** Editor memaparkan properti schema, sedangkan preview page hanya dimiliki flow katalog.  
**Impact:** Pengguna tidak dapat mengetahui pagination/hasil visual setelah mengubah blok hingga report preview/PDF. TABLE yang dibuat saat ini hanya satu row dan dua cell.  
**Recommended solution:** Preview editor memakai pipeline `TemplateDocument → LayoutPlan → TemplatePagePreviewRenderer` yang sama; pilih blok melalui daftar/preview dan edit properti terbatas. Hindari freeform canvas.  
**Regression risk:** Preview dan PDF drift; schema migration; sample data dikira data report; branding footer dapat bocor ke template.  
**Acceptance criteria:** Perubahan block/order/label/orientation/foto-per-halaman memperbarui preview sebelum Save; contoh diberi label; footer tetap sistem; save membuat revision baru dan tidak mengubah report lama.  
**Verification status:** **PARTIALLY CONFIRMED**.

### UX-04 — Project Management Missing or Inadequate

**Issue ID:** UX-04  
**Priority:** P0  
**User-reported behavior:** Struktur Project → beberapa Report tidak tersedia/kurang.  
**Actual verified behavior:** Room v7 memuat `ReportEntity` dan `PhotoEntity` saja; `ReportEntity` tidak memiliki `projectId`; route/screen/repository Project tidak ditemukan. PRD/`DATA-MODEL.md` menggambarkan `TEMPLATE → REPORT → PHOTO/EXPORT_JOB`, tanpa Project. Ini confirmed terhadap instruksi pemilik terbaru, tetapi merupakan delta dari source requirement kanonis.  
**Expected behavior:** Project mengelompokkan report; satu template reusable lintas project; photo tetap milik report.  
**Evidence:** `ReportRepository.kt:46-79,154-157`; `schemas/com.fotolapor.poc.report.data.ReportDatabase/7.json`; `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/DATA-MODEL.md:126-135`; PRD FR-1–FR-18; prompt audit pemilik.  
**Affected files/classes:** `ReportRepository.kt`, `ReportHomeActivity.kt`, `ReportHomeViewModel.kt`, `ReportDatabase` v7, `DATA-MODEL.md`, PRD, IA, epics.  
**Root cause:** Persyaratan Project belum ada di baseline PRD/DB/story.  
**Impact:** Tidak dapat membuat Project, melihat daftar report per Project, atau menautkan report lama; shortcut kerja berulang harus memakai active report global.  
**Recommended solution:** Setelah audit disetujui, selaraskan requirement/ADR/epic; desain migration Room non-destructive dan backfill report lama ke Project legacy; jangan mengubah `todo.txt` pada fase audit ini.  
**Regression risk:** Migration gagal/foreign key berubah, report/photo kehilangan parent, report aktif salah konteks, atau template source dianggap milik Project.  
**Acceptance criteria:** Satu Project dapat memiliki banyak report; report lama tetap terbuka dengan ID/foto/hash/template pin sama; template bisa dipakai lintas Project; foto hanya terhubung ke report; close/reopen/migration mempertahankan relasi.  
**Verification status:** **CONFIRMED terhadap owner prompt; tidak tercatat di artefak kanonis yang diaudit.**

### UX-05 — Template Ownership and Versioning

**Issue ID:** UX-05  
**Priority:** P0  
**User-reported behavior:** Perubahan/hapus template berisiko merusak report lama; template harus reusable dan tidak eksklusif pada Project.  
**Actual verified behavior:** `ReportEntity` menyimpan template ID, schema version, content revision, hash, dan name. `TemplateDocumentStore` menyimpan revision immutable, `softDelete` menyembunyikan template tanpa membuang revision pin, dan export memuat revision terpin. Product path memelihara report lama; tidak ada Project relationship dan report detail tidak menyediakan switch template setelah report dibuat.  
**Expected behavior:** Snapshot/version menjaga report; template reusable lintas project; perubahan source hanya berlaku pada report baru.  
**Evidence:** `ReportRepository.kt:46-79`; `TemplateDocumentStore.kt:93-125,158-224`; `ProductPdfExportJob.kt:67-89,507-512`; `test-results/story-2-4/story24-final-verification.md`.  
**Affected files/classes:** `ReportEntity`, `TemplateDocumentStore`, `ReportPreviewCompiler`, `ProductPdfExportJob`, `ReportHomeActivity`.  
**Root cause:** Version pinning sudah diterapkan untuk Report, tetapi Project belum dimodelkan; “Ganti template” hanya tersedia sebelum save report (`ReportHomeActivity.kt:1215-1228`).  
**Impact:** Integritas versi report lama terbukti kuat pada tested path; tidak ada reassignment template yang kompatibel setelah report dibuat, padahal `todo.txt` Screen E memintanya.  
**Recommended solution:** Pertahankan immutable revision pin; desain switch sebagai aksi eksplisit yang memeriksa field/category compatibility, preview dengan foto yang sama, dan konfirmasi sebelum memperbarui pin report.  
**Regression risk:** Kehilangan nilai field/category, preview lama berubah, job ekspor mencampur revision, atau soft-delete berujung pada snapshot tidak terbaca.  
**Acceptance criteria:** Edit/hapus template source tidak mengubah report/export snapshot; switch yang tidak kompatibel ditolak dengan alasan; switch kompatibel mempertahankan foto/order/caption/placement dan membuka preview dengan pin baru; restart tetap konsisten.  
**Verification status:** **PARTIALLY CONFIRMED** (version pin lulus untuk tested path; Project/switch template belum ada).

### UX-06 — Poor PDF Visual Quality

**Issue ID:** UX-06  
**Priority:** P0  
**User-reported behavior:** PDF belum terlihat profesional.  
**Actual verified behavior:** PDF product 20 foto berhasil dibuka 11 halaman; semua foto muncul sesuai urutan dan footer brand ada pada semua halaman. Inspeksi 11 page render dan preview `story18-preview-before-export.png` menunjukkan teks hitam sederhana dengan hirarki tipografi minim, metadata berulang, dan ruang putih besar. Tidak tampak tabrakan/clip pada sampel. Satu foto tampak rotated relatif ke halaman; input orientation/EXIF tidak diverifikasi, jadi akar masalahnya belum diketahui.  
**Expected behavior:** Layout terstruktur, jelas, padat sewajarnya, konsisten, tanpa overlap; style template berbeda sesuai jenis laporan.  
**Evidence:** `test-results/story-1-8/api36/story18-final-verification.md:11-16,29-33`; `test-results/story-screen-k/quality-e2e-output/pdf-output/output/story18-page-1.png`…`story18-page-11.png`; `screenshots/story18-preview-before-export.png`; `PdfExport.kt:121-171`.  
**Affected files/classes:** `PdfExport.kt`, `TemplatePagePreviewRenderer.kt`, `LayoutPlan.kt`, `BuiltInTemplates.kt`.  
**Root cause:** Renderer membentuk white A4 page dan memakai paint teks 11pt generik; built-in block/layout sama. Ini mengonfirmasi tampilan minimal, bukan kegagalan pagination atau footer.  
**Impact:** PDF valid tetapi belum membuktikan standar profesional. Preview/PDF berbagi `LayoutPlan`, namun bitmap paint flags berbeda; pixel fidelity belum diukur.  
**Recommended solution:** Jangan mengganti `PdfDocument`/LayoutPlan. Setelah review desain, tambah style/layout tokens terbatas dan perbaiki hierarchy/whitespace; validasi preview dan PDF dari input yang sama.  
**Regression risk:** Layout overflow, pagination berubah, image quality/raster fidelity berubah, footer bertabrakan, atau report lama berubah bila template revision ditimpa.  
**Acceptance criteria:** Render seluruh halaman tanpa clipping/overlap; aspek foto benar; footer tiap halaman tetap di luar konten; preview dan PDF memiliki geometri/order yang sama; inspeksi visual sample beberapa gaya, portrait/landscape, tabel, halaman terakhir.  
**Verification status:** **PARTIALLY CONFIRMED**; penilaian profesional bersifat UX, tidak ada skor usability atau pixel-diff.

### UX-07 — Camera Screen Problems

**Issue ID:** UX-07  
**Priority:** P0  
**User-reported behavior:** UI kamera bertabrakan dan orientasinya berubah-ubah.  
**Actual verified behavior:** Source menunjukkan `Column`, `PreviewView` di box 240dp, report context overlay di dalam preview, status/capture/back di bawah (`CameraCaptureScreen.kt:140-187,318-378,425-431`). Screenshot API36 virtual-camera font 100% dan 200% yang ditinjau oleh Operator lens menunjukkan live frame berlanjut di belakang status serta tombol capture/back. Existing accessibility verification menyebut kontrol terlihat/tidak clipped; itu menguji semantik/ukuran target, bukan area preview bebas overlap. Screenshot berisi live webcam surroundings, tidak disalin ke dokumen. Root cause teknis belum dipastikan. Manifest tidak menetapkan `screenOrientation`; perubahan rotasi tidak diuji saat audit.  
**Expected behavior:** UI portrait stabil, context report jelas, preview terbatasi, status dan tombol tidak berada di atas image kecuali konteks overlay yang disengaja.  
**Evidence:** `CameraCaptureScreen.kt:140-187,318-378,382-431`; `test-results/accessibility/camera-font-scale-api36/verification.md`; `test-results/accessibility/camera-font-scale-api36/screenshots/camera-live-preview-font-scale-200.png`, `camera-controls-font-scale-200.png`; `test-results/gate-2/word-docx-camera-e2e-20261107-webcam/verified-api36-offline-e2e/word-docx-camera-live-preview.png`.  
**Affected files/classes:** `CameraCaptureScreen.kt`, `ReportHomeActivity.kt`, test `ReportHomeFontScaleInstrumentedTest`.  
**Root cause:** **UNVERIFIED.** Mungkin interaction AndroidView/Compose/PreviewView sizing atau screenshot expectation; source modifier 240dp saja tidak menjelaskan gambar terlihat melewati bounds. Jangan menyimpulkan SurfaceView bug tanpa reproduksi terisolasi.  
**Impact:** Status dapat sulit dibaca dan kontrol tidak terpisah secara visual dari live scene; orientation change belum diketahui.  
**Recommended solution:** Setelah owner mengizinkan implementation, reproduksi pada fixture aman 100%/200%, periksa clipping/z-order/insets, lalu letakkan context/status dan actions dalam region yang terpisah; pertahankan CameraX lifecycle serta orientasi foto berdasarkan display/EXIF.  
**Regression risk:** Preview hit-test/clip, capture rotation/EXIF, landscape source, keyboard/font scaling, safe-insets.  
**Acceptance criteria:** Pada portrait API36 dan font 100%/200%, image berhenti di bounds preview; title/context/status/tombol tidak saling menutupi; capture/action target tetap dapat diakses; simulasikan rotasi atau dokumentasikan lock portrait; bukti virtual camera, tanpa klaim hardware fisik.  
**Verification status:** **PARTIALLY CONFIRMED** (visual overlap dari retained screenshot; orientasi lintas rotasi/root cause tidak terverifikasi).

### UX-08 — Generic Built-in Templates

**Issue ID:** UX-08  
**Priority:** P1  
**User-reported behavior:** Template bawaan terlalu seragam dan generik.  
**Actual verified behavior:** Ada delapan nama/heading yang sesuai daftar `todo.txt`, namun factory memberi semua A4 portrait, margin identik, lima metadata field sama, dan satu `PhotoFlow LIST` satu kolom. Perbedaan utama adalah heading dan category mapping AC.  
**Expected behavior:** Struktur report berbeda sesuai pekerjaan, bukan hanya label.  
**Evidence:** `BuiltInTemplates.kt:20-77`; `BuiltInTemplatesTest` lulus 2/2 pada focused JVM run; `todo.txt:428-439`; `story25-final-verification.md`.  
**Affected files/classes:** `BuiltInTemplates.kt`, `TemplateCatalogPreview.kt`, `LayoutPlan.kt`, report schema.  
**Root cause:** Builder `template(...)` menyusun metadata dan photo flow yang sama untuk semua definisi, hanya `sections`/category yang berubah.  
**Impact:** Filter kategori benar tetapi tidak memberikan variasi visual/struktur yang diminta pemilik.  
**Recommended solution:** Rancang starter blocks dengan struktur Sales, AC before/process/after, progress, inspection checklist, cleaning, maintenance, installation handover, general; pertahankan revision/hash immutable.  
**Regression risk:** Perubahan built-in revision dapat mengubah preview baru; jangan mengubah report yang pin revision lama atau ekspor lama.  
**Acceptance criteria:** Setiap template punya struktur dan category mapping yang dapat dibuktikan lewat preview/PDF sample; footer branding tetap; old report revision/hash tidak berubah.  
**Verification status:** **CONFIRMED** untuk keseragaman struktur dasar.

### UX-09 — Poor Learnability

**Issue ID:** UX-09  
**Priority:** P1  
**User-reported behavior:** Pengguna baru kesulitan memahami penggunaan tanpa tutorial panjang.  
**Actual verified behavior:** Empty dashboard memiliki empty state dan label dasar yang terbaca pada retained screenshot. Tetapi `Buat laporan`, `Template`, dan empty-state `Pilih template bawaan` menuju picker yang sama; `Ambil foto` tanpa report juga membuka picker, bukan kamera. Jika ada laporan tetapi tidak ada active report, tombol kamera hanya menampilkan instruksi “Pilih laporan aktif…”. Setelah report tersimpan, pengguna kembali ke dashboard; global capture action masih ada, tetapi report card tidak memiliki capture shortcut. Onboarding menandai nama petugas opsional, sedangkan `createDraft` menuntut nonblank staff. Tidak ada observasi pekerja lapangan.  
**Expected behavior:** Satu primary action yang jelas; active Project/Report context; validasi menjelaskan field yang memang wajib.  
**Evidence:** `ReportHomeActivity.kt:699-721,975-1037,1513-1570`; `ReportRepository.kt:329-348`; `OnboardingScreen.kt`; screenshot `test-results/story-screen-b/screenshots/screenshots/product-empty-state.png`, `report-after-create.png`, `test-results/story-screen-a/onboarding-data-safety-api36/onboarding-screen.png`.  
**Affected files/classes:** `ReportHomeActivity.kt`, `OnboardingScreen.kt`, `ReportRepository.kt`, `TemplateSelectionFlow.kt`.  
**Root cause:** Beberapa shortcut mengarah ke route yang sama; tombol kamera tidak selalu memiliki konteks report; validasi staf wajib tidak konsisten dengan label opsional onboarding.  
**Impact:** Langkah/tujuan tidak dapat ditebak, duplikasi report mungkin terjadi, atau pengguna menemui kegagalan setelah mengisi form. Operator lens menghitung jalur fresh-install ke PDF sekitar 13 gesture dari source; hitungan ini **[INFERENCE]**, bukan sesi observasi pengguna.  
**Recommended solution:** Setelah Project disepakati, gunakan CTA kontekstual `Lanjutkan <Project/Report>` dan `Buat laporan`; hanya kamera aktif memanggil camera, sementara tiadanya report memberi langkah pemilihan context/template yang eksplisit. Samakan optionality staf.  
**Regression risk:** Menyembunyikan akses Template/Settings atau mengubah recovery bagi draft nonaktif.  
**Acceptance criteria:** Tiap action menuju label yang dijanjikan; camera tanpa active report memberi pemilihan report, bukan dead-end; optional staff dapat disimpan kosong atau tidak diberi label opsional; first-run path diuji tanpa data pribadi dengan tugas pengguna singkat.  
**Verification status:** **PARTIALLY CONFIRMED**; usability nyata pekerja lapangan belum diuji.

### UX-10 — Report Detail Inadequate

**Issue ID:** UX-10  
**Priority:** P1  
**User-reported behavior:** Detail report belum mencakup Project/report/template/foto dan aksi lanjut dengan jelas.  
**Actual verified behavior:** Detail menampilkan title/date/status/order mode, template, staff/location, editor metadata/catatan, preview, pengaturan watermark, kamera atau set active, import, daftar foto, caption/category/order/placement/delete. Yang tidak ada: parent Project dan aksi mengganti template pada report tersimpan.  
**Expected behavior:** Identitas report + project, template terpin, foto, preview/export, dan lanjut capture.  
**Evidence:** `ReportHomeActivity.kt:1280-1468`; `todo.txt:395-409`; report editor/API36 retained screenshots.  
**Affected files/classes:** `ReportHomeActivity.kt`, `ReportHomeViewModel.kt`, `ReportRepository.kt`.  
**Root cause:** Model tidak memiliki Project dan template switch hanya tersedia pada form sebelum save.  
**Impact:** Report tidak terkelompok dan hasil template tidak bisa diganti setelah draft dibuat meski kompatibel.  
**Recommended solution:** Tambah breadcrumb Project dan ringkas aksi utama; switch template lewat compatibility preview + confirmation, bukan mutation otomatis.  
**Regression risk:** Report active/session salah, field/photo mapping hilang, stale export job memakai template berbeda.  
**Acceptance criteria:** Detail menampilkan Project parent dan template pin; one-tap continue camera; perubahan data persistent; compatible switch mempertahankan foto/metadata dan explicit preview; restart mengembalikan state.  
**Verification status:** **PARTIALLY CONFIRMED**.

### UX-11 — Generic UI

**Issue ID:** UX-11  
**Priority:** P1  
**User-reported behavior:** UI generik dan hierarki visual kurang khas.  
**Actual verified behavior:** Aplikasi memakai Material 3 neutral, sesuai `DESIGN.md` yang melarang brand palette/logo tanpa asset owner. Settings memiliki alur dan accessibility 200% yang sudah diverifikasi; tidak ada dasar untuk redesign seluruh Settings. Namun `TemplateSelectionFlow.kt:622-628` menetapkan chip 44dp sementara UX-DR12 dan `EXPERIENCE.md` meminta minimum 48dp. Template preview juga memaparkan `Schema 1 · revisi 2`; report preview memaparkan `builtin.sales`, revision, dan byte count yang bersifat teknis.  
**Expected behavior:** Hierarki, copy, touch target, dan informasi yang ditujukan ke operator.  
**Evidence:** `DESIGN.md:20-34`; `EXPERIENCE.md:87-94`; `TemplateSelectionFlow.kt:622-628`; `ReportPreviewScreen.kt:679-684,928-932`; `test-results/accessibility/settings-font-scale-api36/verification.md`.  
**Affected files/classes:** `TemplateSelectionFlow.kt`, `TemplateCatalogPreview.kt`, `ReportPreviewScreen.kt`, theme resources.  
**Root cause:** Neutral brand memang disengaja; satu ukuran chip tidak mengikuti accessibility contract, dan diagnostik internal ditampilkan pada UI.  
**Impact:** Bukan bukti seluruh UI buruk; ada target sentuh kurang dari standar proyek dan beberapa label teknis dapat membingungkan.  
**Recommended solution:** Pertahankan Material 3 dan Settings; hanya sesuaikan target 48dp, label human-readable, dan hierarchy setelah brand decision.  
**Regression risk:** Jangan menciptakan warna/logo tanpa persetujuan; jangan menurunkan font/target untuk density.  
**Acceptance criteria:** Semua target interaktif ≥48dp; ID/hash/byte metrics hanya muncul pada mode diagnostik; tidak ada perubahan Settings tanpa issue khusus.  
**Verification status:** **PARTIALLY CONFIRMED**.

### UX-12 — DOCX Import Deferred

**Issue ID:** UX-12  
**Priority:** DEFERRED — owner priority  
**User-reported behavior:** DOCX bukan prioritas sebelum Built-in → In-app Builder → Preview → PDF stabil.  
**Actual verified behavior:** Bounded parser/importer tetap tersedia dan mempunyai flow API36 untuk fixture Word tertentu; contoh Word umum/fidelity luas belum dibuktikan. Tidak ada kode importer yang dihapus atau diubah dalam audit ini.  
**Expected behavior:** Pertahankan subset dan diagnostik; tunda perluasan kompatibilitas.  
**Evidence:** `DOCX-COMPATIBILITY.md`; `test-results/gate-2/representative-word-template-20261106/verification.md`; `test-results/gate-2/word-docx-camera-e2e-20261107-webcam/verified-api36-offline-e2e/verification.md`.  
**Affected files/classes:** `DocxImporter.kt`, `TemplateValidator.kt`, `TemplateSelectionFlow.kt`, compatibility artifacts.  
**Root cause:** Bukan defect yang perlu dikerjakan sekarang; Word layout/fidelity universal tidak dijanjikan.  
**Impact:** Template di luar subset ditolak/diberi warning; jangan merusak importer existing.  
**Recommended solution:** Tidak ada implementasi baru sebelum owner membuka scope; pertahankan dokumentasi subset dan uji fixtures yang ada.  
**Regression risk:** Menghapus, mengganti, atau mengklaim dukungan DOCX luas dapat merusak Gate 2 dan old report revisions.  
**Acceptance criteria:** Importer existing tetap bisa dipanggil; unsupported structures menjelaskan alasan; no universal-Word claim.  
**Verification status:** **UNVERIFIED** untuk kompatibilitas umum; **DEFERRED** sesuai instruksi pemilik.

## Temuan tambahan lintas-surface

1. **Artefak requirement/status drift.** `EXPERIENCE.md` menyebut bottom navigation, tetapi app tidak memakai Navigation Compose/NavHost/NavigationBar dan source memakai route-state boolean di `ReportHomeActivity`. `DATA-MODEL.md:3` menyebut belum ada database, sedangkan source Room v7 sudah ada. Dokumen menyebut Room untuk Template/ExportJob, tetapi implementasi custom-template/revision dan product job snapshot berada di app-private files. `sprint-status.yaml` `generated` lebih baru dari `last_updated`; `next_action` tertinggal dibanding `docs/EXECUTION_STATE.md`. Jangan menimpa sejarah secara diam-diam.
2. **[UNVERIFIED] Reorder dapat gagal saat ada tombstone foto.** Unique index mencakup `(reportId, sortOrder)` semua rows; `stageManualOrder` hanya mengubah `ACTIVE`; UI masih bisa memberi aksi reorder saat pending deletion terlihat. Jika tombstone menahan order 0, update active ke 0 dapat berbenturan dengan unique index. Transaction seharusnya rollback, jadi ini indikasi operasi gagal, bukan bukti kehilangan data. Belum direproduksi di Room.
3. **[UNVERIFIED] File/Room orphan window.** `commitStagedSource` rename file ke final path sebelum Room transaction. Process death pada interval tersebut bisa meninggalkan file tanpa row; ADR-003 meminta orphan reconciliation test. Tidak ditemukan bukti reproduksi atau kehilangan foto.
4. **Backup.** Manifest mengatur `allowBackup=false`; kedua rule files mengecualikan semua domain. Test API36 memeriksa konfigurasi, bukan real cloud/device-transfer restore. Onboarding menjelaskan kemungkinan kehilangan data saat app/perangkat hilang.
5. **Settings.** Staff/watermark memerlukan save eksplisit sementara quality/theme auto-save; catat sebagai konsistensi UX, tetapi pemilik menyatakan Settings secara umum baik. Tidak direkomendasikan redesign menyeluruh.

## Status artefak dan implementasi

- Source status tidak diubah: Gate 2 `IN_PROGRESS`; physical tests `DEFERRED — OWNER APPROVED`; Stories 1.1–1.11 dan 2.1–2.5 memiliki hasil scoped API36 yang tercatat, tetapi bukan klaim MVP complete.
- Story 1.8 output PDF verified membuka 11 halaman dan footer tiap halaman; full regression historis gagal, tidak rerun.
- Kebutuhan Project dan screen-level redesign hanya dicatat dalam audit ini. `todo.txt`, PRD, architecture, ADR, epics, sprint status, source, test, DB, dan template tidak diubah.

## Rekomendasi Council

**REVISE** sebelum implementasi Project: tetapkan dokumen kanonis mana yang menerima scope Project, nama/backfill Project untuk report lama, dan aturan archive/delete. Pertahankan kamera/PDF/template engine existing sambil mengerjakan keputusan tersebut. Lihat `02_COUNCIL_REVIEW.md` dan backlog proposed di `08_IMPLEMENTATION_BACKLOG.md`.