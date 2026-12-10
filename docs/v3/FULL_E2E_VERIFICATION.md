# FotoLapor V3 — Focused End-to-End Verification

**Status:** `PASS — bounded V3 slices: text/checklist export, ephemeral Coba Isi, Quick Builder persistence, and one-photo Quick Builder → Report → product-PDF flow`
**Device:** `FotoLapor_API36` Android Emulator, serial `emulator-5554`  
**Workspace:** `C:\Users\jonatan\Documents\FotoLapor-overnight`  
**Physical device:** not accessed.

## Scenario actually exercised

Instrumentation test: `ReportHomeInstrumentedTest.customTextFieldCanBeFilledSavedAndLoadedIntoReportPreview`.

The test used an isolated synthetic database and performed:

1. Create/select a synthetic Project.
2. Open Template Library → Template Saya → create blank custom template.
3. Name it `Inspeksi Dinamis`, add a custom-field block, set its label to `Kondisi Rak`, and save through the UI.
4. Verify the stored immutable custom-template revision is schema 6 / revision 1.
5. Use that revision to create report `Inspeksi Gudang A` and pin the Report to the revision.
6. Enter `Baik — tidak ada kerusakan` through the Report custom-field UI; verify typed value persistence.
7. Open report preview; verify the field value in preview-page semantics.
8. Accept the explicit no-photo and empty-note preview warnings for this test case.
9. Export through the existing product WorkManager/PDF pipeline.
10. Verify WorkManager `SUCCEEDED`, frozen snapshot field values, resolved `LayoutPlan`, real PDF file, `PdfRenderer` page count and mandatory footer glyph positions; preserve the PDF and rendered PNG.

## Commands and results

Build:

```powershell
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon --console=plain
```

Observed: `BUILD SUCCESSFUL in 34s`; instrumentation APK packaged. Existing Kotlin deprecation/non-null warnings were not changed by this work.

Install and run focused test (serial pinned):

```powershell
adb -s emulator-5554 install -r app\build\outputs\apk\debug\app-debug.apk
adb -s emulator-5554 install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w -r -e class com.fotolapor.poc.report.ReportHomeInstrumentedTest#customTextFieldCanBeFilledSavedAndLoadedIntoReportPreview com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner
```

Observed runner output: `OK (1 test)`, zero reported failures/errors/skips, test time 23.735s. The script checked the runner text and failed on `FAILURES!!!`; it did not infer success from ADB's instrumentation exit code alone.

Focused legacy snapshot regression:

```powershell
adb -s emulator-5554 shell am instrument -w -r -e class com.fotolapor.poc.report.ProductPdfExportJobInstrumentedTest#legacySchemaOneAndTwoSnapshotsRemainLoadable com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner
```

Observed: `OK (1 test)`, 0.132s.

## Evidence

- Main instrumentation log: `test-results/v3/dynamic-field-export-20261030/instrumentation-fixed.log` (SHA-256 `72041770B4B66CF8319792A0ED15E22FA276E4022C9AB0A0E31DE74AF1DE8966`)
- Legacy regression log: `test-results/v3/dynamic-field-export-20261030/legacy-snapshot-instrumentation.log` (SHA-256 `BFF92B0CDEBE5FDAC4254F3E49DF3F3F00032FFD2FD0A32D0668ED96BFC795D0`)
- API36 screenshots, PDF, and page PNG: `test-results/v3/dynamic-field-export-20261030/device-output-pass/`
- PDF: `dynamic-field-export/dynamic-field-report.pdf`, 38,518 bytes, SHA-256 `26B583BC17A4CFE9D2810D3BE226FFF18F51A6EE3105867D98A13D5B283362D4`
- Rendered page: `dynamic-field-export/dynamic-field-page-1.png`, SHA-256 `054FB3E7A45E21E1898B6BCD030021CD159594A06D3DE092C700BDDC26982696`
- Visual comparison and limitations: `docs/v3/PREVIEW_PDF_PARITY.md`

## Failures preserved and diagnosis

- `instrumentation.log`: an earlier attempt passed an `additionalTestOutputDir` created by the shell, which the app process could not write under scoped storage. This was test-harness output ownership, not a product export failure. The rerun wrote evidence under app-owned external files.
- `instrumentation-owned-storage.log`: the product worker reached success and produced the PDF, but the test called `frozen.compile()` without supplying the pinned custom revision. The snapshot API intentionally requires that revision. The test now loads the exact pinned revision and supplies it; the corrected API36 run passed.
- These logs are retained. Neither failed attempt is counted as a pass or reported as a product defect.

## Scope not established

The earlier text/checklist fixtures are not a full V3 E2E or MVP sign-off. The later Quick Builder typed-field fixture adds one synthetic local warehouse photo and verifies source-hash preservation and mandatory branding, but remains one-page/one-photo. None of these tests cover CameraX capture in this flow, multiple-photo ordering, image compression, portrait/landscape pagination, process restart, DOCX import, physical hardware or pixel-level preview/PDF parity. The PDF remains visually sparse and is not judged professionally designed. V1 Gate 2 remains `IN_PROGRESS`; physical-device testing remains `DEFERRED — OWNER APPROVED`.

## Additional bounded configurable-checklist journey — 2026-10-30

Test: `ReportHomeInstrumentedTest.customFieldBuilderOffersChecklistTypeAndConfigurableOptions` on the authorized API36 AVD. Latest Gradle `:app:connectedDebugAndroidTest` run exited 0; instrumentation XML reports `tests=1 failures=0 errors=0 skipped=0`, test time 30.909 seconds. Focused JVM `ReportPreviewCompilerTest` and `ReportFieldValueCodecTest` also passed.

The test creates a custom template, adds a `CHECKLIST` field, configures three label/ID pairs, saves the immutable revision, creates a pinned Report, selects `Keamanan` and `Kondisi Rak`, verifies the persisted IDs, opens the report-preview route, verifies the user-visible labels in the layout semantics, and exports through the actual WorkManager/PDF exporter. It verifies completed worker state, the frozen layout’s labels, a real one-page PDF with Android `PdfRenderer`, and zero mismatch in the mandatory footer glyph check.

Evidence:

- Test log and result: `test-results/v3/checklist-builder-e2e-20261030/build-test.log`, `instrumentation.xml`, `logcat.txt`.
- Screenshots: `screenshots/v3-checklist-report-field-saved.png`, `screenshots/v3-checklist-report-preview.png`, `screenshots/v3-checklist-report-pdf-ready.png`.
- Product output: `output/dynamic-checklist-report.pdf`, `output/dynamic-checklist-page-1.png`, `pdf-manifest.txt`.
- PDF text: `Pemeriksaan: Keamanan, Kondisi Rak`; footer: `Generated with FotoLapor`.
- Size/hash: 37,145 bytes; SHA-256 `0BAFB1F7C1511D3DED21B83DBACE4C5F52E7188B4CDF6C1E0E582A02940898C6`.

Diagnosis and fix:

- The first UI test could not reach `report-preview-screen`; the captured Compose hierarchy showed `open-report-preview` located inside the pinned viewport under a large `stickyHeader`. A screenshot showed the pinned header occupying the same region as the action. Changing only that Report header to a regular list item exposed the action; the exact API36 test then passed.
- The first passing preview test revealed the PDF/layout path returned opaque checklist option IDs instead of user-facing labels. `ReportPreviewCompiler` now translates typed single-choice/checklist values through `ReportFieldValueCodec` for layout only; the frozen snapshot retains canonical IDs. The ordering regression is covered by `ReportPreviewCompilerTest.rendersChecklistLabelsInTemplateOrderAndKeepsStableIdsInSnapshot`.
- `ReportFieldValueCodec.displayValue` now presents selected labels in template order, independent of sorted opaque IDs; `ReportFieldValueCodecTest.checklistLabelsUseTemplateOrderInsteadOfOpaqueOptionIdOrder` passes.
- Earlier red/midflow/route-failure evidence is preserved in `diagnostics/` or timestamped files under `test-results/v3/`; failures are not counted as passes.

Limitations: no photos, physical camera, multi-page layout, application restart, Quick Builder, `Coba Isi`, complete V3 flow, or pixel-diff. The preview-route screenshot remains warning/metadata-heavy; PDF is sparse. Owner visual approval and V1 Gate 2 closure remain unclaimed.

## Status clarification — bounded text + checklist slices

The bounded text/checklist journeys, one ephemeral sample preview, Quick Builder save, and one Quick Builder-created revision used in a real one-photo Report/PDF have each passed their focused API36 tests. They do not establish full V3, photo-rich/multi-page behavior, restart, visual approval, physical testing, V1 Gate 2 closure, or MVP completion.
## Additional bounded `Coba Isi` sandbox journey — 2026-10-30

Instrumentation: `ReportHomeInstrumentedTest.tryFillUsesEphemeralValuesWithoutCreatingReportOrSavingTemplate` passed on offline API36 `FotoLapor_API36(AVD)`, serial `emulator-5554`. Gradle `:app:connectedDebugAndroidTest` exited 0; XML reports 1 test, 0 failures/errors/skips, test time 16.55 s.

The test creates an unsaved custom short-text field labeled `Kondisi Rak`, opens `Coba Isi`, enters `Rak aman`, waits for the preview render, and confirms the value appears on page 5/5. It snapshots and compares report rows, active report ID, photo-row count and `TemplateDocumentStore` contents before/after to prove this test flow created no Report, Photo or saved template.

Implementation: `TemplateTryFillScreen.kt` keeps values in local Compose state and compiles a local document; `CustomTemplateDraftPreview.kt` receives ephemeral field values. The screen does not call repository persistence or PDF export. Page accessibility semantics now retain the full page text; previously a 180-character summary truncated the field value after photo captions. The test also waits for async page generation before inspecting it.

Evidence:

- XML: `test-results/v3/coba-isi-20261030/instrumentation.xml`
- Screenshots: `test-results/v3/coba-isi-20261030/screenshots/v3-template-coba-isi-form.png`, `.../v3-template-coba-isi-preview.png`
- Logcat: `test-results/v3/coba-isi-20261030/logs/logcat.txt`; filtered fatal/process-death scan returned no matches.
- Focused JVM XML: `test-results/v3/coba-isi-20261030/unit-test-results/`.
- Earlier failing attempts are retained under `test-results/v3/coba-isi-20261030/diagnostics/`.

Limitations for this earlier sandbox run: it proves one synthetic short-text field on a five-page sample preview and ephemeral state isolation only. The separate Quick Builder journey below does not create a Report or export a PDF. Neither establishes all field types, type validation, visual approval, physical hardware, Gate 2 or full V3 completion. The earlier Coba Isi capture includes an IME/stylus overlay.
## Additional bounded Quick Builder journey — API36 — 2026-10-30

`ReportHomeInstrumentedTest.quickBuilderPreviewsSandboxAndPersistsOneReusableTemplate` passed on `FotoLapor_API36(AVD)` / `emulator-5554`: Gradle `BUILD SUCCESSFUL in 1m 11s`; XML `tests=1 failures=0 errors=0 skipped=0`, test time 14.985 s.

The product flow exercised:

1. Open report template selection → Template Saya → create template → Quick Builder.
2. Move through Identitas, Informasi, Foto and Pratinjau.
3. Assert that the document preview and pinned Coba Isi/Save actions are visible.
4. Open the local sample-data form; verify the sample label and that no template was persisted during sandbox use.
5. Save the template and verify the local template library contains the saved `Inspeksi Gudang` revision with form fields `Kondisi Rak` and `Pemeriksaan`.

Evidence:

- XML: `test-results/v3/quick-builder-20261030/instrumentation-final.xml`
- Runner: `test-results/v3/quick-builder-20261030/logs/test-results-final.log`
- Logcat: `test-results/v3/quick-builder-20261030/logs/logcat-final.txt`
- Screenshots: `test-results/v3/quick-builder-20261030/screenshots/v3-quick-builder-document-preview-fixed.png`, `v3-quick-builder-try-fill-header-fixed.png`, `v3-quick-builder-saved-template-fixed.png`
- Failure history: `test-results/v3/quick-builder-20261030/diagnostics/sticky-actions-test-failure.md`

The same focused test had one earlier failure after the UI actions were pinned: the test attempted `performScrollTo()` without a scrollable parent (`Semantic Node has no parent layout with a Scroll SemanticsAction`). The test now checks visibility and clicks directly; all acceptance assertions remain.

Limitations: no Report was created from this new Quick Builder revision, and this test did not export a PDF. Existing text/checklist Report-to-PDF journeys are separate and do not prove this new revision integration. No full V3, MVP, PDF parity, physical test, owner visual signoff, V1 Gate 2 closure, or release readiness is claimed.

## Quick Builder typed choice → saved Report → product PDF — API36 — 2026-10-30

Test: `ReportHomeInstrumentedTest.quickBuilderRevisionCreatesProjectReportAndBrandedPdf`, executed through:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#quickBuilderRevisionCreatesProjectReportAndBrandedPdf" --no-daemon --console=plain
```

Final result: `BUILD SUCCESSFUL in 2m 59s`; XML `tests=1 failures=0 errors=0 skipped=0`, test time `73.594 s`, API36 AVD `emulator-5554`. The test additionally waits for visible `product-pdf-ready` after WorkManager reports `SUCCEEDED`; the ready-state assertion passed.

The test selects Quick Builder field type `SINGLE_CHOICE`, saves the two distinct options in a pinned immutable revision, creates a Project-backed Report using that revision, selects a choice and checklist values, imports one local nonpersonal warehouse panorama, verifies source hash preservation, opens report preview, exports through the existing product WorkManager/PDF path, opens the output with `PdfRenderer`, verifies one-page count and zero mandatory-footer glyph mismatches.

Focused JVM regression command:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests=com.fotolapor.poc.template.QuickTemplateSchemaCompilerTest --tests=com.fotolapor.poc.report.data.ReportFieldValueCodecTest --tests=com.fotolapor.poc.report.ReportPreviewCompilerTest --no-daemon --console=plain
```

Result: `BUILD SUCCESSFUL in 26s`, 21 tests total, zero failures/errors/skips (4 compiler, 4 codec, 13 preview compiler).

Evidence: `test-results/v3/quick-builder-typed-field-20261030/README.md`, `report-preview-settled.png`, `pdf-ready-screen-settled.png`, `quick-builder-inspeksi-gudang-settled.pdf`, and `pdf-page-1-settled.png`. The PDF is 493,004 bytes, SHA-256 `a0fc54701115337d8cff476245e2c460a919081193f6ddfbef30a8fd51e2b827`. The preview/PDF show matching key content and one page, but no pixel diff was run; the page is visibly sparse and not owner-approved. The first screenshot taken before waiting for UI settlement showed an intermediate progress message; the strengthened test waited for `PDF siap`, and the settled screenshot confirms it. No product export defect was reproduced.

This adds one-photo single-choice integration only. It does not prove every field type through UI/PDF, multiple photos, multi-page layout, process restart, CameraX capture, DOCX Gate 2, physical device, visual parity, owner approval or V3/MVP completion. V1 Gate 2 remains `IN_PROGRESS`; physical-device tests remain `DEFERRED — OWNER APPROVED`.

## Quick Builder named photo areas → saved Report → actual product PDF — API36 — 2026-10-31

**Result: PASS for the bounded one-photo named-area product-PDF path.** `ReportHomeInstrumentedTest.quickBuilderNamedPhotoAreasPersistAndRouteReportPhotosToProductPdf` passed on `FotoLapor_API36(AVD) - 16` / `emulator-5554`. The final XML reports `tests=1 failures=0 errors=0 skipped=0`; testcase time `57.469 s`, instrumentation runner `57.589 s`; Gradle reported `BUILD SUCCESSFUL in 1m 57s`.

Command:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#quickBuilderNamedPhotoAreasPersistAndRouteReportPhotosToProductPdf" --no-daemon --console=plain
```

The flow authors `Area Masuk` and `Rak Penyimpanan` in Quick Builder, saves/reloads immutable schema-v8, creates a Project-backed Report pinned to it, imports one nonpersonal warehouse-panorama fixture, assigns the photo to `Area Masuk`, and checks the source SHA-256 remains unchanged. The Report preview contains the entered location and selected area. The existing WorkManager product exporter succeeds; the frozen plan contains the named area and one photo with the selected category/source-category ID, contains no “Foto belum terpetakan”, and matches the one-page PDF. Android `PdfRenderer` opened the PDF and the mandatory footer glyph mismatch count is zero.

Fixture provenance: `app/src/main/assets/template-preview-photos/warehouse-panorama.jpg`, documented as people-free CC0 1.0 in `app/src/main/assets/template-preview-photos/ATTRIBUTION.md`, SHA-256 `af235436a43530fa611efb78666c62bc36d783b200324ad2265cd98d77e5348f`.

Evidence bundle: `test-results/v3/named-photo-areas-20261031/warehouse-fixture/`. Product PDF `named-area-product-report.pdf` is 492,893 bytes, SHA-256 `e37dd89183d8fbaa1ad1989cb719f6ae76fd41d17ff5b451a41b5bbd3ff0e929`; `named-area-pdf-page-1.png` is a direct PDF raster showing the photo under `Area Masuk` and `Generated with FotoLapor`; `named-area-report-preview-api36.png` shows the product preview with the same photo; `named-area-pdf-ready-api36.png` shows the settled app export state. XML, instrumentation runner output, result proto, and test logcat are retained in the same folder.

The earlier category-only test remains historical evidence for assignment/persistence. The initial product-PDF attempt failed before enqueue because report location was blank and the preview warning `missing-location` was not accepted; no export job pointer was created. The test now fills and asserts the location, waits for saved-export status lookup to finish, and asserts the export control is enabled before tapping. The later run passed; the earlier harness failure is not evidence of a product exporter defect.

**Limits:** one photo was assigned to `Area Masuk`; `Rak Penyimpanan` has no photo. This is one page and one selected category, not multi-area/multiphoto ordering, multipage pagination, visual parity, or professional-quality approval. It does not verify all field types, camera capture, process restart, DOCX Gate 2, physical-device tests, V1 Gate 2, owner visual approval, full V3/MVP, or release readiness. V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.
## Quick Builder repeatable table → Report values → product PDF — API36 — 2026-10-31

**Result: PASS for the bounded saved-Report/table/PDF path.** `ReportHomeInstrumentedTest.quickBuilderRepeatableTableRowsReachTheProductPdf` ran on API36 AVD `emulator-5554`; final settled run log: `test-results/v3/named-photo-areas-20261031/repeatable-table-preview-settlement.log`; XML: `repeatable-table-api36.xml` (`tests=1 failures=0 errors=0 skipped=0`, test time 64.332 s; Gradle `BUILD SUCCESSFUL in 2m 1s`).

The test authors a `REPEATABLE_ROW` field in Quick Builder with columns `Item` and `Status`, saves a pinned schema-v7 revision, creates a Project-backed Report, enters `Ganti filter` / `Selesai`, verifies typed values using the complete pinned field schema, checks preview accessibility text, exports through the existing WorkManager product PDF, opens the output with `PdfRenderer`, checks plan/page count and zero required-footer glyph mismatches, and writes an actual PNG raster of the PDF page.

Evidence:
- Product PDF: `test-results/v3/named-photo-areas-20261031/repeatable-table-report.pdf`, 53,912 bytes, SHA-256 `b365559807f232022c96ea6e0e97672338ccf59d40ee15aa73e477c0c4db2096`.
- Actual PDF page raster: `repeatable-table-page-1.png`; actual settled Report preview screenshot `repeatable-table-report-preview.png` visibly renders the table rows; settled PDF-ready screen: `repeatable-table-product-pdf-ready.png`.
- Test runner/log and focused optional-blank-field red/green tests are in the same directory; after the codec fix, full JVM regression passed 168/168 with zero failures/errors/skips (`full-jvm-after-table-codec-fix.log`).

Defect fixed during this path: optional blank text/choice fields are stored as an empty value, but the codec attempted JSON unquoting on that empty value. The new test first failed with `IllegalArgumentException: Nilai field tersimpan rusak.`; `ReportFieldValueCodec.decode()` now returns empty for optional fields while rejecting a corrupt empty required field. The 7-test codec class passed after the fix.

The final test now waits for Compose idle, asserts zero `preview-page-loading` nodes and a displayed preview canvas before saving the screenshot. The actual screenshot shows the Report preview table and values. The one-page preview and PDF have matching visible content, but no pixel-diff/geometry-parity threshold was run and no visual owner approval is claimed.

At the time of this repeatable-table checkpoint, the full P0 field-type integration matrix was open. The later 2026-10-31 API36 run below supersedes only that P0 status. This table case remains a sparse one-page no-photo fixture and proves only its row data and mandatory footer; it is not professional visual approval or multi-page parity. Named-area routing is covered separately. DOCX Gate 2 closure, physical-device testing, full V3/MVP, and release readiness remain open. V1 Gate 2 is `IN_PROGRESS`; physical tests are `DEFERRED — OWNER APPROVED`.

## P0 long-text/date/boolean → Report → actual product PDF — API36 — 2026-10-31

**Result:** `PASS` for this bounded field-only Report/PDF path. `ReportHomeInstrumentedTest.quickBuilderLongTextDateAndBooleanReachTheProductPdf` ran on the API36 AVD `FotoLapor_API36(AVD) - 16`, serial `emulator-5554`. XML: `tests=1 failures=0 errors=0 skipped=0`, testcase 79.722 s; Gradle reported `BUILD SUCCESSFUL in 2m 19s`.

Command:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#quickBuilderLongTextDateAndBooleanReachTheProductPdf" --no-daemon --console=plain
```

The test authors long-text, date, and Boolean fields through Quick Builder, persists an immutable revision, creates a Project-backed Report, writes values, verifies Report readback and the settled preview, then exports through the existing WorkManager/product-PDF path. Android `PdfRenderer` opens and rasterizes the actual PDF; the required footer glyph check passes.

Evidence: `test-results/v3/p0-field-matrix-20261031/README.md`, XML `logs/TEST-FotoLapor_API36.xml`, screenshots `screenshots/report-fields-saved.png`, `report-preview.png`, `pdf-export-ready.png`, PDF `output/p0-long-date-boolean.pdf` (44,669 bytes, SHA-256 `f9c69696f4fafafd97d6ab4a2a5aa14ba9b0825a264cd8474f94f1146b706c2e`), and raster `output/p0-long-date-boolean-page-1.png`.

Across focused API36 runs, P0 field types now have Report form/persistence/preview/product-PDF evidence. The matrix is not a single combined run. This fixture is one page with no photos; it does not prove all-type process restart, photo output, pagination, preview/PDF geometry parity, professional visual quality, owner approval, physical device, V1 Gate 2 closure, full V3/MVP completion, or release readiness. V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.
## P1 MULTIPLE_CHOICE → pinned Report → product PDF — API36 — 2026-10-31

**Result: PASS for this bounded field-only flow.** The API36 AVD `FotoLapor_API36(AVD)` serial `emulator-5554` ran `ReportHomeInstrumentedTest.quickBuilderMultipleChoiceReachesTheProductPdf`. XML `tests=1 failures=0 errors=0 skipped=0`, testcase 59.551 s; Gradle `BUILD SUCCESSFUL in 1m 55s`.

Command:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#quickBuilderMultipleChoiceReachesTheProductPdf" --no-daemon --console=plain
```

The flow authored `Jenis Temuan` with three options through Quick Builder; saved/reopened an immutable schema-9 template revision; created a Project-backed Report pinned to it; selected `Keamanan` and `Kondisi struktur`; persisted stable IDs `choice-1,choice-3`; verified the display-order labels in Report and preview; exported through the existing WorkManager product-PDF path; reopened and rasterized the output with `PdfRenderer`; and asserted frozen-plan/page count plus zero mandatory-footer glyph mismatches.

Four focused JVM test methods passed: codec stable-ID/order behavior, form-schema options, Quick Builder schema-9 compilation, and schema-8/store compatibility. XML reports are under `app/build/test-results/testDebugUnitTest/`; Gradle output is `test-results/v3/multiple-choice-schema-20261031/diagnostics/green-focused-unit.log`.

Actual product PDF (41,729 bytes, SHA-256 `AEFF4AACB448EF40C20CF0BA0BC3AD35FA31F433DC724BB7C6C277469B412C91`), page-1 raster (20,930 bytes, SHA-256 `0788BB096A09AC558B9AAFD3F81014FE32BA573B1FBA159D4569C875D3E861B9`), Report/preview/PDF-ready screenshots, API36 XML, runner and logcat are under `app/build/outputs/connected_android_test_additional_output/debugAndroidTest/connected/FotoLapor_API36(AVD) - 16/` and `app/build/outputs/androidTest-results/connected/debug/`.

Observed PDF text includes `Jenis Temuan: Keamanan, Kondisi struktur` and `Generated with FotoLapor`. Visual inspection confirms one-page output and footer, but also substantial unused space. This no-photo fixture does not prove photo handling, pagination, preview/PDF pixel parity, professional visual quality or owner visual approval. Logcat scan found no `FATAL EXCEPTION`, fatal signal, or app process-death match; emulator slow-frame/IME warnings are present and not treated as a clean performance result.

The API36 test initially failed before implementation because the Quick Builder did not expose the expected type selector; that red UI evidence is preserved at `test-results/v3/multiple-choice-schema-20261031/diagnostics/ui-red.log`. The four JVM red tests are preserved in `diagnostics/red-tests-rerun.log`. The green run supersedes those expected-red runs only for this exact behavior. V1 Gate 2 remains `IN_PROGRESS`; physical-device tests remain `DEFERRED — OWNER APPROVED`.

## Schema-9 multiple-choice pin/value survival across process stop — API36 — 2026-10-31

**Result:** VERIFIED PASS for the isolated schema-9 restart scenario only. The test did not change production source; it adds a host-driven instrumentation test and runner.

Command:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-v3-multiple-choice-restart.ps1
```

Observed: debug and AndroidTest build `BUILD SUCCESSFUL in 22s`; test APKs installed with `adb install -r`; seed phase `OK (1 test)`; host `am force-stop` stopped both `com.fotolapor.poc` and `com.fotolapor.poc.test` (both `pidof` outputs empty); post-stop verify phase `OK (1 test)`, 14.242 s; API36 emulator serial `emulator-5554`. The direct runner transcript is stored instead of attributing stale Gradle connected-test XML/UTP output to this host-orchestrated run.

The fixture uses a token-specific synthetic Room database, template directory and DataStore keys. Report A pins immutable revision 1 and stores `choice-1,choice-3`; Report B pins revision 2 and stores `choice-2`. The test reopened the stored documents by revision/hash and verified each field definition and value directly from the repository/TemplateDocumentStore, then reopened both Report details in the UI and asserted their distinct selected-label summaries. The fixture is removed only through the test's exact-token cleanup path after successful verification.

Evidence: `test-results/v3/schema9-restart-5a2a9f677d7e456a8261fd0b7992511a/README.md`, including direct seed/verify logs, zero-PID stop record, two actual Report-detail screenshots, fixture ID/hash manifest, build output and logcat. No fatal app failure matched the script scan.

Earlier host/test-harness failures and explicit cleanup logs remain under the three earlier `schema9-restart-*` run directories. The initial ADB-pull stderr handling and two offscreen list targets were corrected in the harness; no production data-loss defect was reproduced. Misattributed stale Gradle result copies were removed.

**Limits:** host-forced app-process stop/reopen, not device reboot; one schema-9 field type and two synthetic Reports only; no PDF regeneration during this test, no all-field restart matrix, no photo/multipage parity, migration restore, visual approval, physical-device test or V1 Gate 2/V3/MVP/release claim. The separate multiple-choice product PDF proof remains at `test-results/v3/multiple-choice-schema-20261031/README.md`.
## Quick Builder field order → Report → actual product PDF — API36

The existing `ReportHomeInstrumentedTest.quickBuilderRevisionCreatesProjectReportAndBrandedPdf` was extended to assert the order selected in Quick Builder in both the stored immutable revision and shared `LayoutPlan`. The rest of the test exercised a real Project-backed Report, typed field values, two local warehouse photo fixtures categorized Before/After, preview, WorkManager product export, Android `PdfRenderer`, mandatory footer checks, and source-photo hash preservation.

Command:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#quickBuilderRevisionCreatesProjectReportAndBrandedPdf"
```

Observed result: Gradle `BUILD SUCCESSFUL in 37s`; API36 emulator serial `emulator-5554`; XML `tests=1 failures=0 errors=0 skipped=0`, testcase time 16.633 s.

Evidence: `test-results/v3/quick-builder-reordered-pdf-api36/README.md`, including the actual 1,222,796-byte PDF, both page rasters, app screenshots, transcript, XML, UTP output and logcat. Visual inspection confirms the two photos are ordered and the mandatory footer is visible on both pages; field order appears as `Jumlah Rak` then `Kondisi Rak`. Test assertions confirm source photo hashes did not change.

The exported PDF is sparse, with substantial unused page area. The app preview route screenshot contains UI controls and does not show a comparable full-page document raster; preview/PDF visual parity is **not verified**. This run proves a bounded functional flow only, not all V3 acceptance, the DOCX Gate 2, physical device behavior, owner visual approval or release readiness. V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.

## Quick Builder logo selection → saved Report → PDF raster — API36 — 2026-10-31

`ReportHomeInstrumentedTest.quickBuilderRevisionCreatesProjectReportAndBrandedPdf` now exercises the production `OpenDocument` picker with a synthetic blue PNG staged in emulator Downloads, persists it in the custom revision, creates a Report pinned to that revision, imports two warehouse fixtures, and exports through the existing WorkManager/PDF engine.

- Exact command: `.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#quickBuilderRevisionCreatesProjectReportAndBrandedPdf"`.
- Result: `BUILD SUCCESSFUL`; API36 AVD serial `emulator-5554`; XML `tests=1, failures=0, errors=0, skipped=0`; runner `OK (1 test)`.
- Assertions: revision bytes equal selected PNG; frozen `LayoutPlan` contains those bytes; blue logo pixels appear inside first-page image bounds after `PdfRenderer` output; PDF has 2 pages and required footer on both; company identity text remains; source-photo hashes unchanged.
- Evidence: `test-results/v3/quick-builder-logo-api36/logo-product-pdf/` — actual 1,225,550-byte product PDF, page-1/page-2 raster, product-ready app screenshot, XML, runner output and logcat. The screenshot includes a system overlay. The actual PDF pages still have substantial whitespace; this is not visual approval or preview/PDF parity.
- Scope: one synthetic logo/header profile only; logo styling, all-format logo handling, page-by-page preview parity, owner visual approval and full V3 acceptance remain open. No gate was promoted.
## Typed `Coba Isi` field controls and validation — API36 — 2026-10-31

`ReportHomeInstrumentedTest.quickBuilderTryFillRendersTypedControlsAndValidatesWithoutPersistence` passed 1/1 on `FotoLapor_API36(AVD) - 16` / `emulator-5554`. The final XML reports one test with zero failures/errors/skips; Gradle reported `BUILD SUCCESSFUL in 5m`.

The synthetic Quick Builder draft includes NUMBER, DATE, SINGLE_CHOICE, MULTIPLE_CHOICE, REPEATABLE_ROW, Boolean, and the generated checklist. The test verifies visible inputs/options, rejects invalid number/date strings with exact messages, accepts corrected values, and confirms no Report, active Report, Photo, custom-template entry, or template revision was persisted by Coba Isi.

Actual form, invalid-state and valid-state screenshots, Gradle/UTP output, XML, logcat and harness recovery record are indexed in `test-results/v3/typed-coba-isi-api36/README.md`. The screenshot helper captures the separate Compose Dialog window. The final logcat scan had no app fatal exception, ANR or fatal-signal match.

This is one ephemeral sandbox scenario, not a complete application E2E, PDF export, all-field boundary matrix, restart test, PDF parity, owner visual approval, V1 Gate 2 closure, physical-device acceptance or V3/MVP sign-off. No production behavior changed.

## Imported DOCX → pinned report → product PDF — E2E PASS — API36 — 2026-10-31

- Test: `ImportedDocxReportFlowInstrumentedTest#savedImportedDocxCreatesPinnedReportPreviewAndPdf`, 1/1 with 0 failures/errors/skips, 19.4 s on `FotoLapor_API36(AVD) - 16`.
- Steps actually executed: import `FotoLapor-Contoh-Template.docx`, map every photo-flow placeholder, save an immutable custom template, open it from the catalogue, confirm `Preview Template`, create a report, import 20 photos, verify original photo bytes and ordering, export through the product PDF pipeline, and verify the fixed footer on every rendered page.
- Prerequisite now explicit in the flow: a project must be created before a report is saved (matches the owner E2E scenario step 2).
- Product fix required to reach this state: gallery thumbnails crashed for templates with inline images (`Preview image was not prepared: word/media/logo.png`); `TemplateDocumentPageThumbnail` now decodes and recycles preview images.
- Not covered by this run: CameraX capture, free-template limit, revision-safety pair, and pixel-level preview/PDF diff. Those remain separate evidence items; no full V3 completion is claimed.

## Free-limit refusal at the app boundary — API36 — 2026-10-31

- `ReportHomeInstrumentedTest#viewModelRefusesTheFourthTemplateWhenTheLibraryIsFull`: three templates stored, then `ReportHomeViewModel.saveCustomTemplate` rejects the fourth with `TEMPLATE_LIMIT_REACHED` and the original three identities survive. 1/1 on API36.
- This is the same call the editor's Save button performs, so the limit is enforced regardless of how the UI is driven.
- The automated UI dialog path and the editor-sheet typing remain blocked by a test-environment issue (sheet renders in a second Compose root; text actions lose the field). Manual typing is verified in `test-results/v3/ui-reference-gallery/builder-sheet-typing-name.png`.
