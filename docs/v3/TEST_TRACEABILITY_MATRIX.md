# FotoLapor V3 Test Traceability Matrix

Status labels describe evidence available at the latest audit; `IN PROGRESS` and `NOT VERIFIED` are not passes.

| Requirement | Implementation under test | Test/evidence | Current status | Gap / next verification |
|---|---|---|---|---|
| Stable field identity and schema validation | `TemplateFormSchema.kt`, `TemplateValidator.kt`, `TemplateDocumentStore.kt`, `QuickTemplateSchemaCompiler.kt` | `TemplateFormSchemaTest`, `TemplateDocumentStoreTest`, `CustomTemplateDocumentFactoryTest`; compiler unit tests; API36 P0 field-to-product-PDF runs | VERIFIED for exercised schema/revision paths and P0 field definitions | P0 Report/PDF integration is covered across separate focused tests, not one exhaustive matrix; P1/P2 types remain scoped separately |
| Custom field persists in an immutable template revision | `CustomTemplateDocumentFactory.kt`, `TemplateDocumentStore.kt`, `CustomTemplateScreens.kt` | API36 Quick Builder field round trips, including `quickBuilderLongTextDateAndBooleanReachTheProductPdf` | VERIFIED PASS for the separately tested field authoring/revision paths | Not every field type is covered by one combined template or every field label/validation boundary |
| Report field values are typed, report-scoped, and revision-checked | `ReportFieldValueCodec.kt`, `ReportRepository.kt`, Room v9 | `ReportDynamicFieldsInstrumentedTest.fieldValuesAreTypedReportScopedRevisionCheckedAndPersistent`; `MultipleChoiceTemplateRestartInstrumentedTest.pinnedMultipleChoiceRevisionsAndReportValuesSurviveTargetProcessRestart` | VERIFIED for the tested synthetic API36 cases; schema-9 multiple-choice IDs/values and revision pin survive host-forced target-process stop/reopen | Restart test covers two Reports and two revisions for one field type only; no full P0 type restart matrix or device reboot |
| Existing rows retained by additive migration | `ReportDatabase` migration 8→9 and registered legacy migration chain | API36 `ProjectRoomMigrationInstrumentedTest.everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV9`; `injectedFailureAfterV8ToV9BodyLeavesFixtureReadableAndRetryable` | VERIFIED PASS on disposable synthetic API36 fixtures: each Room v1–v7 populated fixture reaches v9; separate test-only mirrored-DDL v8→v9 failure rolls back and production retry reaches v9 | Failure was not injected inside private production migration object; no user/default DB, backup/restore, post-delete cascade assertion, or physical-device migration |
| Field values resolve into shared layout with display labels | `ReportPreviewCompiler.kt`, `LayoutPlan.kt`, `ReportFieldValueCodec.kt` | `LayoutPlanTest.resolvesStableReportFieldValuesInlineInSharedLayout`; `ReportPreviewCompilerTest.rendersChecklistLabelsInTemplateOrderAndKeepsStableIdsInSnapshot` | VERIFIED PASS: canonical IDs remain in snapshot; layout resolves checklist labels in template order | One-page fixture; no multi-page or photo parity established |
| Export snapshot freezes field values across retry | `ProductPdfExportJob.kt` schema 5 | `ProductPdfExportJobInstrumentedTest.persistedSnapshotAndRetryKeepPinnedReportInputsAndLayout`; checklist export E2E | VERIFIED for snapshot/retry and actual custom checklist export on API36 | Checklist test verifies one product export without retry |
| Legacy export snapshot schema 1/2 loads after schema 5 addition | `ProductPdfExportJob.kt` codec | API36 `ProductPdfExportJobInstrumentedTest.legacySchemaOneAndTwoSnapshotsRemainLoadable`; `test-results/v3/dynamic-field-export-20261030/legacy-snapshot-instrumentation.log` | VERIFIED PASS: `OK (1 test)` after correcting legacy-shaped fixtures to omit `reportFieldValues` | Other historical snapshot versions are outside this focused test |
| Dynamic field form can be saved and read in Report detail | `ReportHomeActivity.kt`, `ReportRepository.kt` | API36 `quickBuilderRevisionCreatesProjectReportAndBrandedPdf`, multi-field Quick Builder run, and `quickBuilderLongTextDateAndBooleanReachTheProductPdf`; `test-results/v3/p0-field-matrix-20261031/` | VERIFIED PASS across focused paths for P0 field types: generated Report controls, persisted typed values, and readback/display for exercised values | Separate reports/tests, not one exhaustive matrix; process-reopen behavior for the complete P0 field set remains unverified |
| Actual custom-field PDF contains saved Report values | existing `ReportPreviewCompiler` + `ProductPdfExportWorker` + `PdfDocument` | API36 `quickBuilderRevisionCreatesProjectReportAndBrandedPdf`, repeatable-row export, and `quickBuilderLongTextDateAndBooleanReachTheProductPdf`; `test-results/v3/p0-field-matrix-20261031/` | VERIFIED PASS across the referenced bounded exports; new fixture confirms saved long text, date `2026-10-30`, Boolean label `Ya`, PDF open/raster and mandatory footer | New P0 fixture is one page and contains no photo; sparse design, no multipage/pixel parity or professional-visual approval |
| Configurable checklist authoring → persistence → preview → product PDF | `CustomTemplateScreens.kt`, `CustomTemplateDocumentFactory.kt`, `ReportRepository.kt`, `ReportPreviewCompiler.kt` | API36 `ReportHomeInstrumentedTest.customFieldBuilderOffersChecklistTypeAndConfigurableOptions`; `test-results/v3/checklist-builder-e2e-20261030/instrumentation.xml`, PDF, page raster, screenshots | VERIFIED PASS 1/1 on API36; three stable options saved, two selected IDs persisted and rendered as labels in product PDF | Does not test Quick Builder/Coba Isi, multipage/photo, app restart, physical device, or visual approval |
| Mandatory branding remains on every exported page | existing product PDF renderer | Dynamic-field and checklist product PDF tests assert renderer page count and zero footer glyph mismatches on every rendered page | VERIFIED PASS for each one-page fixture; prior PDF tests cover additional layouts | Not generalized to untested templates or page counts |
| Source photos are unchanged | `PhotoRepository.exportBitmapForPdf`, product exporter | Existing CameraX→PDF E2E hashes source bytes | VERIFIED for that prior one-photo scenario | Checklist fixture contains no source photo |
| CameraX and existing PDF engine retained | existing app modules | Prior API36 CameraX→product PDF E2E; current checklist export uses same exporter | VERIFIED for prior product flow and checklist UI export | Hardware camera/physical device remain deferred |
| Preview/PDF visual parity | `TemplatePagePreviewRenderer`, existing `PdfExportEngine` | `report-preview-settled.png`, `pdf-page-1-settled.png` and product PDF under `test-results/v3/quick-builder-typed-field-20261030/` | PARTIAL content consistency: title, date, staff, selected choice/checklist labels and photo agree; PDF footer visible | No full-page pixel comparison or multipage/portrait-landscape parity; PDF is visibly sparse and not owner-approved |
| Bounded custom-field authoring-to-export vertical slices | `QuickTemplateSchemaCompiler.kt`, `CustomTemplateScreens.kt`, `ReportHomeActivity.kt`, `ReportPreviewCompiler.kt`, existing product exporter | API36 field, checklist, repeatable-row, multi-field, named-area and P0 field matrix runs; linked evidence directories | VERIFIED PASS for each specifically tested bounded slice, including the P0 long-text/date/boolean addition through saved Report, preview and actual product PDF | No single all-feature E2E; multipage/photo parity, restart, visual approval, physical device and full V3/MVP remain unverified |
| Bounded Quick Builder → live preview/sandbox → stored revision → Report/PDF | `QuickTemplateSchemaCompiler.kt`, `CustomTemplateScreens.kt`, `TemplateTryFillScreen.kt`, `TemplateDocumentStore.kt` | API36 Quick Builder and product-report tests, including `test-results/v3/p0-field-matrix-20261031/` | VERIFIED PASS for the tested bounded flows; separate API36 product-PDF paths now cover the P0 field types | Not full schema/one combined matrix, multipage, large text scale, parity, physical device, visual approval or full V3 |
| `Coba Isi` sandbox isolation, supported typed controls and validation | `TemplateTryFillScreen.kt`, `TemplateTryFillValidation.kt`, `ReportFieldValueCodec.kt`; API36 `ReportHomeInstrumentedTest.quickBuilderTryFillRendersTypedControlsAndValidatesWithoutPersistence` | VERIFIED PASS for one synthetic Quick Builder schema: number/date, single choice, multiple-choice/checklist, repeatable row and Boolean controls render; invalid number/date produce exact validation messages; corrected values show valid state; Report, active Report, Photo, saved-template and revision stores remain unchanged | Does not cover every field boundary, PDF export from sandbox, restart, 130/200% sandbox, preview/PDF parity, physical device, owner visual approval or full V3 |
| Typed Coba Isi API36 evidence | `test-results/v3/typed-coba-isi-api36/README.md` and `diagnostics/harness-recovery.md` | Final XML: 1 test, 0 failures/errors/skips; Gradle `BUILD SUCCESSFUL in 5m`; actual form, validation-error and valid-state screenshots plus logcat/runner output archived | Test-only instrumentation change; no production code change in this slice |

## Quick Builder typed Coba Isi — API36 — 2026-10-31

- Focused test: `quickBuilderTryFillRendersTypedControlsAndValidatesWithoutPersistence`.
- Final run: API36 `FotoLapor_API36(AVD) - 16` / `emulator-5554`; XML `tests=1 failures=0 errors=0 skipped=0`; testcase `180.901 s`; Gradle `BUILD SUCCESSFUL in 5m`.
- Coverage: typed input/choice controls render; invalid number/date validation is shown; valid values pass; sandbox does not persist Reports, active Report, Photos, custom templates or revisions.
- Evidence: `test-results/v3/typed-coba-isi-api36/README.md`; actual screenshots in `screenshots/`, XML, runner, logcat and Gradle output in the same directory.
- Log scan found no matching app `FATAL EXCEPTION`, ANR or fatal-signal markers.
- This is bounded sandbox evidence only. No PDF from Coba Isi, all-field boundaries, parity, visual approval, physical test, V1 Gate 2 closure or V3/MVP completion is claimed.
## Quick Builder + Coba Isi focused API36 verification — 2026-10-30

Command:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#quickBuilderPreviewsSandboxAndPersistsOneReusableTemplate" --no-daemon --console=plain
```

Final observed run: Gradle `BUILD SUCCESSFUL in 1m 11s`; XML `tests=1 failures=0 errors=0 skipped=0`, test time 14.985 s; API36 AVD serial `emulator-5554`. The test proved the visible progress/actions, sample document preview, non-persistence during sandbox, and stored revision fields `Kondisi Rak` and `Pemeriksaan`.

Screenshots: `test-results/v3/quick-builder-20261030/screenshots/v3-quick-builder-document-preview-fixed.png`, `v3-quick-builder-try-fill-header-fixed.png`, and `v3-quick-builder-saved-template-fixed.png`. XML: `instrumentation-final.xml`; runner: `logs/test-results-final.log`; app logcat: `logs/logcat-final.txt`.

The previous scroll-action test failure is preserved in `test-results/v3/quick-builder-20261030/diagnostics/sticky-actions-test-failure.md`; it was corrected to assert and click the now-visible pinned action. No test assertion was removed.

## Focused verification commands run on API36

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.fotolapor.poc.report.ReportPreviewCompilerTest" --tests "com.fotolapor.poc.report.data.ReportFieldValueCodecTest" --no-daemon --console=plain
.\gradlew.bat :app:testDebugUnitTest --tests "com.fotolapor.poc.report.DocxTemplateCandidatePreviewTest" --tests "com.fotolapor.poc.template.CustomTemplateDocumentFactoryTest" --no-daemon --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#tryFillUsesEphemeralValuesWithoutCreatingReportOrSavingTemplate" --no-daemon --console=plain
```

Observed Coba Isi run: Gradle exit 0; instrumentation XML `tests=1 failures=0 errors=0 skipped=0`, test time 16.55 s, device `FotoLapor_API36(AVD)`. Focused JVM command and XMLs are recorded in `test-results/v3/coba-isi-20261030/unit-test-results/`.

Screenshots: `test-results/v3/coba-isi-20261030/screenshots/v3-template-coba-isi-form.png` and `.../v3-template-coba-isi-preview.png`. The preview screenshot visibly shows `Kondisi Rak: Rak aman` on page 5/5 and the FotoLapor footer. Current instrumentation logcat is `test-results/v3/coba-isi-20261030/logs/logcat.txt`; no fatal app exception/process death matched the focused scan.

Earlier attempt failures are retained under `test-results/v3/coba-isi-20261030/diagnostics/`. One failure was the test reading before async preview generation completed; the next was a 180-character accessibility-summary truncation that hid the field value after photo captions. The test now waits for a rendered page/error and the preview exposes full page text to accessibility semantics.

Observed for the latest checklist instrumentation run: XML `tests=1 failures=0 errors=0 skipped=0`, API36 AVD, 30.909 seconds test time, Gradle exit code 0. PDF size 37,145 bytes and SHA-256 `0BAFB1F7C1511D3DED21B83DBACE4C5F52E7188B4CDF6C1E0E582A02940898C6`.

Evidence: `test-results/v3/checklist-builder-e2e-20261030/`. These commands record actual checks from this run, not a claim that all regression tests passed.

## Quick Builder typed field → Report → product PDF — API36

`ReportHomeInstrumentedTest.quickBuilderRevisionCreatesProjectReportAndBrandedPdf` passed on `FotoLapor_API36(AVD)` / `emulator-5554`. Connected XML: `tests=1 failures=0 errors=0 skipped=0`, test time `73.594 s`; final Gradle run `BUILD SUCCESSFUL in 2m 59s`. The final test also waits for the rendered `product-pdf-ready` state after the WorkManager job completes.

The test selected `SINGLE_CHOICE` in Quick Builder, saved and verified stable options, created a Project-backed Report pinned to that immutable revision, selected an option and checklist values, imported the local warehouse panorama, and verified the original source hash was unchanged after real product export. Android `PdfRenderer` opened the one-page output and the mandatory footer glyph check returned zero mismatches.

Focused JVM run: `QuickTemplateSchemaCompilerTest` 4/4, `ReportFieldValueCodecTest` 4/4, `ReportPreviewCompilerTest` 13/13; Gradle `BUILD SUCCESSFUL in 26s`. XMLs are under `app/build/test-results/testDebugUnitTest/`.

Evidence directory: `test-results/v3/quick-builder-typed-field-20261030/` (README, actual app preview, settled PDF-ready screen, PDF and rendered page). PDF: 493,004 bytes, SHA-256 `a0fc54701115337d8cff476245e2c460a919081193f6ddfbef30a8fd51e2b827`. UI/PDF content consistency is partial; the PDF is sparse and no pixel parity or owner visual approval is claimed. V1 Gate 2 stays `IN_PROGRESS`; physical tests remain deferred.

## Before/After photo category vertical slice — API36 — 2026-10-30

| Requirement | Implementation / proof | Status |
|---|---|---|
| Quick Builder can define general photos or separate Before/After groups | `QuickTemplateSchemaCompiler.kt`, `QuickTemplateSchemaCompilerTest.beforeAndAfterPhotoModeCreatesLabeledCategoryMappedGroups` | PASS for schema generation; category mappings are ordered `BEFORE`, `AFTER` and use the shared schema version. |
| Advanced Builder edits a photo block category without losing existing block identity | `CustomTemplateScreens.kt`, `CustomTemplateDocumentFactory.kt`; `ReportHomeInstrumentedTest.customTemplateEditorExplainsSetupAndShowsItsLivePage` | PASS on API36; selected block ID remains stable, visible label changes to `Kelompok foto: Sebelum`, and the draft carries `BEFORE`. |
| Saved revision uses category mappings to place the right photos | `quickBuilderRevisionCreatesProjectReportAndBrandedPdf`; immutable revision loaded from the store | PASS on API36 with two distinct local fixtures, assigned to BEFORE/AFTER and verified through the stored photo rows and compiled plan. |
| Category section pagination keeps a heading with its image | Existing uppercase-heading lookahead in `LayoutPlan.kt`; actual product PDF | PASS for this two-photo test: page 1 contains `FOTO SEBELUM` and its photo; page 2 starts with `FOTO SESUDAH` and its photo. This uses the current shared planner; it does not establish all template layouts. |
| Export integrity, footer, original photo bytes | Actual WorkManager product export; `PdfRenderer`; fixture file hashes | PASS for the tested two-page output: 2 photo elements, 2 rendered pages, zero footer glyph mismatches per page, source hashes unchanged. |

Evidence directory: `test-results/v3/before-after-categorized-pdf-20261030/`. It contains the product PDF, both page rasters, report-preview and export-ready screenshots, category-editor screenshot, JVM XMLs, and API36 instrumentation XMLs. The category screenshot has a transient loading overlay; it is not preview/PDF visual-parity evidence.

Focused JVM tests: 15/15 across `CustomTemplateDocumentFactoryTest` and `QuickTemplateSchemaCompilerTest`. Focused API36 instrumentation: 1/1 Advanced Builder category interaction and 1/1 actual categorized Report→PDF export. No full-suite claim. The PDF is sparse; professional quality, pixel/geometry parity, full V3 E2E, owner visual approval, physical-device testing, and formal V1 Gate 2 remain open.

## Quick Builder named photo areas → Report category → actual product PDF — API36 — 2026-10-31

| Requirement | Implementation / proof | Status |
|---|---|---|
| Create named photo categories in Quick Builder and retain them in an immutable revision | `QuickTemplateSchemaCompiler.kt`, `TemplateDocumentStore.kt`; `ReportHomeInstrumentedTest.quickBuilderNamedPhotoAreasPersistAndRouteReportPhotosToProductPdf` | PASS for schema-v8 persistence and reload. |
| Create a Report pinned to the custom revision, then assign an imported fixture photo to a named category | `ReportRepository.kt`, `PhotoRepository.kt`, `ReportHomeActivity.kt`; same API36 test | PASS; Report UI displays `Kategori: Area Masuk`. |
| Preserve source photo bytes | Same test; source SHA-256 captured before and checked after assignment/export | PASS for the tested fixture. |
| Route a named-category photo into the category-specific product PDF | `LayoutPlan.kt`; same API36 instrumentation; frozen plan and rendered PDF inspected | PASS for one photo assigned to `Area Masuk`; the selected category/source-category IDs match, `Area Masuk` is rendered, and no unmapped-photo placeholder appears. `Rak Penyimpanan` has no photo in this case. |
| Export the Report through the product path and verify the PDF/footer | Existing WorkManager product exporter; Android `PdfRenderer`; same test | PASS for one page; worker `SUCCEEDED`, output opened, plan/page count matched, zero mandatory-footer glyph mismatches. |
| Inspect actual app preview and PDF raster | `named-area-report-preview-api36.png`, `named-area-pdf-page-1.png` | PASS for visible photo/category/footer content only; no pixel/geometry parity threshold or owner visual approval. |

API36 command and output: `test-results/v3/named-photo-areas-20261031/warehouse-fixture/`; XML reports `tests=1 failures=0 errors=0 skipped=0`, testcase `57.469 s`. Product PDF `named-area-product-report.pdf`: 492,893 bytes, SHA-256 `e37dd89183d8fbaa1ad1989cb719f6ae76fd41d17ff5b451a41b5bbd3ff0e929`. Fixture `warehouse-panorama.jpg` is local nonpersonal CC0 1.0; original bytes remained unchanged.

Limits: one selected category/photo and one page only. This does not prove multiple named areas with photos, ordering, pagination, all field types, parity, camera capture, restart, DOCX Gate 2, physical device, V1 Gate 2, full V3/MVP, or release readiness. Physical tests remain `DEFERRED — OWNER APPROVED`.

## Quick Builder repeatable table → saved Report → actual product PDF — API36

| Requirement | Implementation / proof | Status |
|---|---|---|
| Author a repeatable table with stable columns in Quick Builder and persist/reload an immutable revision | `QuickTemplateSchemaCompiler.kt`, `TemplateDocumentStore.kt`; `ReportHomeInstrumentedTest.quickBuilderRepeatableTableRowsReachTheProductPdf` | PASS for schema-v7 template and `Item` / `Status` columns. |
| Create a Project-backed Report, edit table rows and persist typed row values | `ReportRepository.kt`, `ReportFieldValueCodec.kt`, `ReportHomeActivity.kt`; API36 instrumentation | PASS for `Ganti filter` / `Selesai`, read back using the full pinned form schema. |
| Preview and export row content via the product PDF worker; verify page count and mandatory footer | `ReportPreviewCompiler.kt`, existing `ProductPdfExportJob.kt` / exporter; same API36 instrumentation | PASS for the one-page no-photo fixture; actual PDF opened by `PdfRenderer`, plan/page count matched and footer glyph mismatch count was zero. |
| Decode blank optional typed values without treating them as malformed JSON | `ReportFieldValueCodec.kt`; new `ReportFieldValueCodecTest.optionalEmptyValuesRoundTripWithoutJsonDecoding` | PASS; 7/7 codec tests, with a red-before reproduction. Required blank values remain rejected. |
| Visually verify the Report preview canvas settles and shows table values | `repeatable-table-report-preview.png`; final test waits for Compose idle, asserts no loading node and visible canvas | PASS for rendered content visibility only; no pixel/geometry parity comparison or owner visual approval. |

Evidence bundle: `test-results/v3/named-photo-areas-20261031/`, including `repeatable-table-api36.xml`, `repeatable-table-report.pdf`, `repeatable-table-page-1.png`, `repeatable-table-product-pdf-ready.png`, and `full-jvm-after-table-codec-fix.log`. This is not PDF parity, a photo/multipage test, owner visual approval, V1 Gate 2 closure, or full V3/MVP completion.
## P0 typed Report fields → actual product PDF — API36 — 2026-10-30

The focused test `ReportHomeInstrumentedTest.quickBuilderLongTextDateAndBooleanReachTheProductPdf` passed 1/1 on API36 (`FotoLapor_API36(AVD) - 16`, serial `emulator-5554`); XML: `tests=1 failures=0 errors=0 skipped=0`, testcase 79.722 s. Exact command, artifacts, hashes, and limits: `test-results/v3/p0-field-matrix-20261031/README.md`.

This closes the previously open P0 field-type integration claim only across separate focused runs: short text/number/choice/checklist paths and now long text/date/boolean paths are represented in saved Report UI, persisted typed values, preview and actual product-PDF evidence. It is not a single exhaustive matrix run and does not imply P1/P2 field completion.

Scope limit: the new fixture contains no photos and exports one page. It does not establish process-restart coverage for all field types, preview/PDF geometry parity, professional PDF quality, owner visual approval, physical-device verification, V1 Gate 2 closure, full V3/MVP completion, or release readiness. V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.
## P1 multiple-choice schema-9 to product-PDF path — API36

| Requirement | Implementation / proof | Status |
|---|---|---|
| Author multiple-choice field with stable options and validate unique choices | `CustomTemplateScreens.kt`, `QuickTemplateSchemaCompiler.kt`, `TemplateFormSchema.kt`; focused JVM test | PASS for the exercised three-option Quick Builder field |
| Persist immutable schema-9 revision while keeping schema-8 revision readable | `CustomTemplateDocumentFactory.kt`, `TemplateDocumentStore.kt`; `TemplateDocumentStoreTest.multipleChoiceUsesSchemaNineAndLeavesSchemaEightRevisionsReadable` | PASS for the local round-trip fixture; no Room migration |
| Create Report pinned to schema 9 and persist several selected values | `ReportRepository.kt`, `ReportHomeActivity.kt`, `ReportFieldValueCodec.kt`; API36 test | PASS for `choice-1,choice-3` on synthetic API36 data |
| Resolve selected labels in option order in preview and actual product PDF | `ReportPreviewCompiler.kt`, existing WorkManager/PDF exporter; API36 test + `PdfRenderer` | PASS for one page; PDF includes `Keamanan, Kondisi struktur`, footer glyph mismatch count 0 |
| Preserve legacy and unsupported-schema behavior | Schema-8 store fixture and future-version Report repository test source | Schema-8 read and schema-9 Report acceptance exercised; unsupported future schema test updated but not rerun in this focused run |

Evidence: `test-results/v3/multiple-choice-schema-20261031/README.md`. Limits: one page/no photos; no pixel/geometry parity, restart, visual approval, physical device, Gate 2 or full V3/MVP claim.

## Schema-9 Report/revision process restart — API36 — 2026-10-31

- Requirement: selected multiple-choice values remain Report-scoped, and each Report continues to resolve its immutable pinned template revision after the app process stops and reopens.
- Test: `MultipleChoiceTemplateRestartInstrumentedTest.pinnedMultipleChoiceRevisionsAndReportValuesSurviveTargetProcessRestart`, host-orchestrated seed → force-stop app and test packages → verify.
- Result: seed `OK (1 test)`; post-stop verification `OK (1 test)`; API36 serial `emulator-5554`; both `pidof` results were empty before verify; no matching fatal app log in the captured logcat.
- Evidence and exact fixture hashes/screenshots/logs: `test-results/v3/schema9-restart-5a2a9f677d7e456a8261fd0b7992511a/README.md`.
- Scope: synthetic local fixture, Reports A/B pinned to revisions 1/2 with separate option IDs; no PDF was regenerated during restart. This is not all-field restart, device reboot, migration/restore, photo/PDF parity, V1 Gate 2 or V3/MVP completion.

## CameraX multi-Report capture → process restart — API36

| Requirement | Implementation / proof | Status |
|---|---|---|
| Capture photos while Report A is active; preserve report association and source integrity | Existing `CameraCaptureScreen.kt`, `PhotoRepository.kt`; `CameraMultiReportRestartInstrumentedTest.rapidCameraCapturesStayWithTheirReportAcrossSwitchAndProcessRestart` | VERIFIED PASS for synthetic A=2/B=1 on API36; each row has the expected `reportId`, source exists with matching stored size/SHA-256, derivative exists and is `DERIVATIVE_READY`. |
| Switch to Report B and return to Report A without cross-association | Same test; `before-restart.tsv` | VERIFIED PASS; Report B has exactly one photo; Report A retains exactly two; active ID and photo IDs match. |
| Preserve Report/photo state after stopping and reopening target processes | Host runner `scripts/test-v2-07-08-camera-restart.ps1`; both app/test PIDs empty between phases; `after-restart.tsv` | VERIFIED PASS for target-process stop/reopen; before/after snapshots match IDs, hashes, sizes, and file paths. |
| Preserve original CAMERA permission and clean only the test fixture | `camera-permission-before.txt`, `camera-permission-after.txt`, success cleanup in test | VERIFIED PASS; initial and final permission were denied; exact-token synthetic DB/files/template store were cleaned. |

Evidence: `test-results/v3/camera-report-restart-e0a66d70cab443a79f901c3c94a7342a/README.md`. Does not establish physical camera hardware, all OEM behavior, one-handed ergonomics, CameraX→PDF, V1 Gate 2, full V3/MVP, visual approval or release readiness. Physical tests remain `DEFERRED — OWNER APPROVED`.

## Populated Room migration chain and rollback — API36

- **Chain:** `ProjectRoomMigrationInstrumentedTest.everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV9` passed 1/1 on `FotoLapor_API36` / `emulator-5554`; the test iterates populated Room v1–v7 fixtures through the registered chain to v9. It checks retained Report/Photo rows and IDs, legacy Project assignment, active Report key, indexes, foreign keys, Room identity, and final schema version.
- **Rollback/retry:** `ProjectRoomMigrationInstrumentedTest.injectedFailureAfterV8ToV9BodyLeavesFixtureReadableAndRetryable` passed 1/1. A test-only callback mirrors the current v8→v9 DDL, injects failure, and confirms the fixture remains v8 with prior rows intact; retry through production migrations reaches v9. It does not inject inside the private production migration instance.
- **Commands:** `powershell.exe -NoProfile -File scripts/test-v3-room-v7-v9-chain.ps1 -Serial emulator-5554 -RunToken 9b94374624cc4c51938952f33424a512`; and the same runner with token `921ec32497474710b02819a55a79b612 -TestMethod injectedFailureAfterV8ToV9BodyLeavesFixtureReadableAndRetryable`.
- **Evidence:** `test-results/v3/room-v7-v9-chain-9b94374624cc4c51938952f33424a512/README.md`; `test-results/v3/room-v8-v9-rollback-921ec32497474710b02819a55a79b612/README.md`.
- Failed test-harness attempts remain under tokens `a91ee680...`, `d6c7a41e...`, and `6c8509b5...`; the latter two showed the test had registered 7→8 only against a v9 target (Room reported missing 7→9 path). They were corrected without touching production migration code. See rollback README.
- No default/user database or physical device was accessed; no application migration rollout or Gate status change is implied.
## Quick Builder field order — API36

| Requirement | Implementation / test | Result |
|---|---|---|
| Users can order custom information without changing field identity | `CustomTemplateScreens.kt`; `quickBuilderReordersCustomFieldsAndPersistsTheSameOrder` | PASS on API36: Up/Down both reorder, endpoints disable, saved immutable revision has asserted order. |
| Order survives reusable-template persistence | `ReportHomeViewModel.loadCustomTemplateRevision`; same test | PASS for one isolated synthetic template revision. |
| Evidence | `test-results/v3/quick-builder-field-order-api36/README.md` | Screenshot/XML/UTP/transcript/logcat preserved. |

Scope does not establish PDF or report-form ordering, preview/PDF parity, font-scale coverage, visual approval, V2/V1 Gate completion, full V3, or physical behavior.
## Quick Builder order → saved Report → actual product PDF — API36

- Requirement: authored custom-field order is reflected in the immutable revision and the shared `LayoutPlan` used by report preview/export.
- Test: `ReportHomeInstrumentedTest.quickBuilderRevisionCreatesProjectReportAndBrandedPdf`.
- Command: `.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#quickBuilderRevisionCreatesProjectReportAndBrandedPdf"`.
- Result: Gradle `BUILD SUCCESSFUL in 37s`; API36 `emulator-5554`; XML `tests=1 failures=0 errors=0 skipped=0`, testcase 16.633 s. The field order asserted is `Jumlah Rak` before `Kondisi Rak`; actual PDF page count, footer glyphs per page and unchanged source hashes remain asserted.
- Evidence: `test-results/v3/quick-builder-reordered-pdf-api36/README.md`, actual PDF, page-1/page-2 raster, app screenshots and test logs.
- Scope: bounded Before/After export only. Inspection found substantial unused white space; app preview route capture is not a full-page equivalent. No visual parity or professional-PDF approval is claimed.

## Quick Builder logo + optional company identity — API36

| Requirement | Implementation / test | Result |
|---|---|---|
| Add optional brand logo and company identity in Quick Builder | `CustomTemplateScreens.kt`, `QuickTemplateSchemaCompiler.kt`; `QuickTemplateBuilderLogoInstrumentedTest.quickBuilderLogoAndCompanyInfoAppearInPreviewAndStayInSavedDraft` | PASS on API36 for the synthetic logo input and company-text entry/draft callback; no persistence/schema change |
| Resolve company info to shared layout | `QuickTemplateSchemaCompilerTest.includesOptionalCompanyInformationInReusableDocument` | PASS: `LayoutPlan` text contains the optional company value; empty value produces no company block |
| Preserve existing Quick Builder→Report→product PDF flow | `ReportHomeInstrumentedTest.quickBuilderRevisionCreatesProjectReportAndBrandedPdf` | PASS 1/1 in separate run: the saved company value is present in the immutable revision and frozen export `LayoutPlan`; actual PDF is readable, has expected page count and mandatory footer, and fixture-photo source hashes remain unchanged |
| Actual Compose preview evidence | `test-results/v3/quick-builder-logo-api36/quick-builder-identity-preview.png` | Captured from API36 document canvas; viewport crop, not visual approval or parity |
| Select a local PNG through the production OpenDocument picker and persist its bytes in an immutable template revision | `ReportHomeInstrumentedTest.quickBuilderLogoUsesOpenDocumentAndPersistsInRevision` | PASS API36 1/1: synthetic Downloads PNG selected in DocumentsUI; saved revision bytes match exactly; fixture removed after test |
| Selected PNG is drawn inside the actual product PDF's planned logo bounds | Extended `ReportHomeInstrumentedTest.quickBuilderRevisionCreatesProjectReportAndBrandedPdf` | PASS API36 1/1: DocumentsUI-selected PNG is stored in saved revision, preserved in frozen `LayoutPlan`, and its color is found in the actual first-page `PdfRenderer` raster |

Focused unit class: 12/12; connected API36 run: 2/2, 0 failures/errors/skips. Full trace, commands and retained failed attempts: `test-results/v3/quick-builder-logo-api36/README.md`.

- Product-route pagination check `ReportHomeInstrumentedTest.quickBuilderPreviewsSandboxAndPersistsOneReusableTemplate`: PASS API36, 1/1; traverses page 1/2 → 2/2 → 1/2 after scrolling controls into view, then verifies sandbox, persistence and reusable template. XML/transcript: `test-results/v3/quick-builder-logo-api36/`. Earlier isolated control attempt did not scroll and is retained as harness failure evidence; no app pagination defect was reproduced.

Actual product output: `test-results/v3/quick-builder-logo-api36/product-pdf/` contains the 1,225,274-byte two-page PDF and both `PdfRenderer` rasters. Extracted PDF text contains `CV FotoLapor QA · Palembang` and `Generated with FotoLapor`. Test XML/transcript/logcat are archived in the same evidence folder.

SAF evidence: `test-results/v3/quick-builder-logo-api36/open-document/` contains actual builder screenshot, instrumentation XML (1 test, 0 failures/errors/skips), and logcat (no fatal/ANR match). Harness failures (grid accessibility, text assertion API, fixed action scroll) and corrections are retained in the parent evidence README.

Actual selected-logo product output: `test-results/v3/quick-builder-logo-api36/logo-product-pdf/` contains the real two-page product PDF, both rendered pages, app screenshot, instrumentation XML, runner output and logcat. The blue fixture logo is visible in the PDF page rasters; mandatory FotoLapor branding remains on both pages. The screenshot contains a system overlay and is not owner-approved.
Scope: no owner visual approval, no preview/PDF geometry parity, no full V3/quality gate completion, and no physical-device test.

## Quick Builder font-scale reachability and responsive title — API36

| Requirement | Implementation / test | Result |
|---|---|---|
| Quick Builder flow and saved reusable template still work at default scale | `CustomTemplateScreens.kt`; `ReportHomeInstrumentedTest.quickBuilderPreviewsSandboxAndPersistsOneReusableTemplate` | PASS 1/1; sample preview, sandbox, persistence and reuse path |
| Next, Coba Isi, and Save remain visible with at least 48dp targets at 130% and 200% | `ReportHomeFontScaleInstrumentedTest.quickBuilderControlsRemainReachableAt130PercentFontScale` / `...At200PercentFontScale` | PASS 1/1 per scale on API36 |
| 200% Quick Builder heading has enough width to avoid narrow-column wrapping | `CustomTemplateScreens.kt`; 200% test asserts heading width ≥65% of viewport | Red-before measured 288/720 px and failed; after moving title/step below the Back/counter row, green test passed |
| Actual UI is captured and failures remain auditable | API36 Compose captures and XML/logcat | `test-results/v3/font-scale-quick-builder/README.md`, with screenshots and preserved failed harness/red attempts |

Coverage is only the Quick Builder route. It does not establish whole-app font-scale support or TalkBack traversal. No PDF/Room/CameraX change and no gate promotion.

## Added 2026-10-31 — reference-parity UI, preview fidelity, limit and revision invariants

| Requirement | Implementation under test | Test/evidence | Current status | Gap / next verification |
|---|---|---|---|---|
| Template gallery follows the owner reference (title/subtitle, search action, category pills, two-column document cards, `Buat Template` FAB) | `TemplateSelectionFlow.kt` | `TemplateLibraryInstrumentedTest#builtInTemplateGalleryShowsTwoDocumentCardsOnFirstRow` 1/1; captures `gallery-final-v3.png`, `gallery-font-200.png` | VERIFIED PASS on API36 at 100% and 200% font scale | Owner visual approval not given |
| Selecting a template opens `Preview Template` and only `Gunakan Template` starts a Report | `TemplateCatalogPreview.kt`, `TemplateSelectionFlow.kt` | `TemplateLibraryInstrumentedTest#directTemplateChoiceOpensPreviewWithoutCreatingReport` 1/1; `#categoriesFilterBuiltInsAndSavedTemplatesPreviewAndReuseWithoutCreatingReports` 1/1 | VERIFIED PASS | Category coverage is the five reference chips plus `Semua` |
| Preview shows real sample photos and its own revision/schema line | `TemplateCatalogPreview.kt`, `TemplatePreviewPhotoCache.kt` | Capture `preview-photos.png`; `TemplateLibraryInstrumentedTest` asserts `Data contoh · 20 foto portrait/landscape` and `Foto contoh ditempatkan: 20` | VERIFIED PASS (visual + assertions) | Sample photos are bundled assets, not user photos — intentional |
| Gallery thumbnails render templates that contain inline images | `TemplateSelectionFlow.kt` (`TemplateDocumentPageThumbnail`) | `ImportedDocxReportFlowInstrumentedTest#savedImportedDocxCreatesPinnedReportPreviewAndPdf` 1/1 (previously threw `IllegalStateException: Preview image was not prepared`) | FIXED and VERIFIED | — |
| Real report documents carry only report data, never illustrative sample rows | `ReportPreviewCompiler.kt` (`sampleData = false`) | `BuiltInReportLayoutsTest#realReportDocumentsNeverCarryIllustrativeSampleValues`; exported page rasters `real-report-page-1.png`, `real-report-page-2.png`; in-app capture `real-report-no-fabricated-values.png` | VERIFIED PASS | Applies to built-in templates; custom/DOCX routes unaffected |
| Document typography and section rules are shared by preview and PDF | `LayoutCanvasStyles.kt`, `TemplatePagePreviewRenderer.kt`, `pdf/PdfExport.kt` | Preview capture `preview-typography.png`; exported PDF raster `pdf-page-1-typography.png` | VERIFIED for the exercised fixture | No pixel diff; branded header/info boxes/checklist remain unimplemented |
| Free template limit refuses a fourth template at the app boundary without data loss | `TemplateDocumentStore.kt`, `ReportHomeViewModel.kt` | `TemplateDocumentStoreTest#fourthCustomTemplateIsBlockedWithoutDeletingSavedTemplates`, `#editingAFullLibraryDoesNotConsumeAnotherSlot`; `ReportHomeInstrumentedTest#viewModelRefusesTheFourthTemplateWhenTheLibraryIsFull` 1/1 | VERIFIED PASS at store and ViewModel | The refusal dialog through automated UI is still unproven |
| Editing a template creates revision 2 while revision 1 stays loadable | `TemplateDocumentStore.kt`, `ReportPreviewCompiler.kt` | `TemplateDocumentStoreTest#editedTemplateKeepsTheReportPinnedRevisionAndSeparatesSchemaFromContentRevision`, `#staleTemplateRevisionCannotOverwriteTheLatestDefinition`; `ReportPreviewCompilerTest#customPreviewUsesTheReportPinnedTemplateRevisionAfterTheLibraryIsEdited` | VERIFIED at store/compiler | Editor-driven edit → revision 2 is blocked by the sheet-typing harness issue; also `editDefinition` intentionally refuses templates with incomplete photo-flow mappings |
| Template area remains usable at 130% and 200% font scale | `TemplateSelectionFlow.kt`, `CustomTemplateScreens.kt` | `templateEditorSheetKeepsPreviewVisibleAt200PercentFontScale`, `templateAndSaveActionsExpandAt130/200PercentFontScale`, `customTemplateEditorControlsRemainAccessibleAt130/200PercentFontScale` — 1/1 each | VERIFIED PASS on API36 | Bottom-navigation labels still wrap at 200% (owner-gated navigation) |
| Full import → Report → product PDF end-to-end | DOCX importer, template store, Report, exporter | `ImportedDocxReportFlowInstrumentedTest#savedImportedDocxCreatesPinnedReportPreviewAndPdf` 1/1, 19.4 s, 20 photos, SHA-verified sources, per-page footer | VERIFIED PASS on API36 | Camera route and physical device not covered |
| Known red checks | — | `ReportHomeInstrumentedTest#fourthCustomTemplateIsBlockedWithoutDeletingExistingTemplates`, `#editedCustomTemplateRevisionPreviewsAndExportsItsPinnedDefinition` (editor-sheet typing); `Gate2InstrumentedTest#exportsOnePhotoOffline` (stale page-count and footer-ink threshold) | NOT PASS | Documented defects in the tests themselves; no product regression demonstrated |

## Gate 2 and app-launch suites — API36 — 2026-10-31

| Suite | Result | Notes |
|---|---|---|
| `Gate2InstrumentedTest` | **OK (61 tests)** | Was 3 red before this pass; all three were test-side, not product-side |
| `AppLaunchTest` | **OK (3 tests)** | Was 1 red on evidence capture only |
| `ReportHomeInstrumentedTest` | running | Long class; previous known reds were the two sheet-editor tests |

### Why the three Gate 2 failures were not product defects

1. `importsTwentyPhotosAndRendersEveryFooterOfflineOffMainThread` — "Branding footer missing on page 1". The page raster contains the footer (`docs/v3/evidence/probe-page-01.png`), but the detector required `Color.red < 80` while the exported branding uses `LayoutTextStyle.METADATA` = `0xFF526575`, red channel **82**. Off by two. The detector now uses `BRANDING_INK_THRESHOLD = 200` (any non-white ink) and its reference bitmap is drawn with the exporter's own colour instead of black, so the glyph-shape comparison and the actual page are now commensurable.
2. `exportsOnePhotoOffline` and the two label tests — a single photo of the real DOCX fixture legitimately continues onto a second page once the template body fills page 1. The tests asserted `pageCount == 1` and used `pages.single()`. They now assert what actually matters: every planned page carries content, the sole photo is placed exactly once, and the label checks pick the page that holds the photo.
3. `AppLaunchTest#saveAtThreeCustomTemplatesShowsManagementChoiceWithoutDeletingAny` — the functional assertions (limit dialog, store unchanged) always passed; `UiAutomation.takeScreenshot()` returns null on this AVD. `captureScreenshot` now falls back to `PixelCopy` on the activity window.

Bisect evidence for (1) and (2): both reproduce identically with the new grid clamp temporarily removed, so neither is caused by the layout change made earlier in this session.
