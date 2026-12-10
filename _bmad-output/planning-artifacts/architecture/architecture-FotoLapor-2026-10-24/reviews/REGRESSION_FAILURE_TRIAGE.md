# FotoLapor — Historical Full-Regression Failure Triage

**Historical run: FAIL.** The API36 aggregate contains 190 tests, 37 failures, 0 errors, 10 skipped, 143 passed; instrumentation time was 924.277 seconds and Gradle exited 1. Evidence: `test-results/regression/api36-full-suite-failed-20261027/{verification.md,instrumentation.xml,test-results.log}`. This document classifies those 37 failures; it does not rerun or erase the result.

## Classification summary

| Classification | Count | Meaning |
|---|---:|---|
| Environment/tool/test-harness failure | 14 | Missing host phase arguments/permissions/preflight or aggregate state contamination; not evidence of a product regression. |
| Stale test/fixture/selector | 18 | Current bounded contract, Room version, text semantics, or lazy composition differed from the historical assertion/fixture. Some corrected tests have focused follow-up passes; some selector cases still need updated tests. |
| Actual product regression confirmed | 0 | No historical failure has been reproduced as a product regression with evidence. This is not proof that no product defect exists. |
| Unknown / needs reproduction | 5 | The historical failure cannot be safely attributed from available evidence. One exact test later passed in isolation, but the aggregate failure’s cause remains unknown. |
| **Total** | **37** | Counts sum to the historical failure total. |

The full-run report explains aggregate fixture/runner issues in `verification.md:19–39`. Focused corrections were made to tests/fixtures, not to the corresponding application code. The full 190-test suite was not rerun after those corrections; do not call the suite PASS.

## Environment / tool / harness failures — 14

| Test | Historical error | Evidence-backed cause assessment | Implementation impact / later evidence |
|---|---|---|---|
| `holdsRealPdfRenderUntilHostKillsProcess` | `IllegalArgumentException: Required value was null` | Host-orchestrated P02 phase omitted required `p02RunId`. | Generic Gradle run is not the host force-stop workflow. Use its dedicated P02 runner if this criterion is next; no renderer change inferred. |
| `recoversAfterProcessDeathAndRetriesFromTheSameSnapshot` | `IllegalArgumentException: Required value was null` | Same missing `p02RunId`. | Same as above. |
| `reopenedJobHasNoPartialSuccessAndCanRetrySameSnapshot` | Required value null | Reopen phase omitted the shared `story19RecoveryToken`. | Run seed/force-stop/reopen phases with one token; not a product recovery regression. |
| `foregroundNotificationCancellationIsTerminalAndRetryReusesSnapshot` | Notification/runtime precondition failure | Launcher did not grant/configure `POST_NOTIFICATIONS` required by the test. | Test setup only; preserve notification behavior and use explicit permission preflight. |
| `foregroundExportUsesDataSyncServiceTypeAtRuntime` | Notification/runtime precondition failure | Same launcher permission/configuration issue. | Test setup only; the separate Story 1.9 evidence records foreground service type at runtime. |
| `offlineReportExportStressMatrixCapturesBaselines` | Expected Wi-Fi state 0, observed 3 | Aggregate run lacked offline preflight. | No offline product failure proved. Existing offline Gate 2 run is separate evidence; keep physical offline deferred. |
| `revokedPersistableDestinationGrantKeepsPrivatePdfAndAllowsReselection` | `No compose hierarchies found` | Occurred after a host-seeded long export in the aggregate; the UI host had no active hierarchy. | Same revoked-grant scenario has prior isolated API36 pass evidence in the Gate 2 checklist. Do not edit SAF behavior from this aggregate alone. |
| `confirmedPhotoDeletionRemovesOnlyThatPhotoAndPrivateExports` | `IllegalArgumentException: Required value was null` at historical `ReportDeletionInstrumentedTest.kt:380` | `activeReportId()` was null in the aggregate test fixture. | The isolated Story 1.11 deletion class later reports `OK (6 tests)`; no product deletion regression reproduced. |
| `failedReportCleanupShowsRetryAndStartupRecoveryRemovesOnlyPendingReport` | Required value null at historical line 520 | Missing active-report fixture precondition. | Same isolated class follow-up; preserve source/delete guarantees. |
| `reportDetailOffersExplicitDeleteActionBeforeAnyDataIsRemoved` | Compose timeout after 10,000 ms in `awaitVisible` | Aggregate test did not reach its expected report detail state; run was after the long export seed. | Same isolated deletion class later reports `OK (6 tests)`. No deletion source fix justified by this failure. |
| `photoRowOffersExplicitDeleteActionWithoutTouchingItsSource` | Required value null at historical line 113 | Missing active-report fixture precondition. | Same isolated deletion class follow-up; source file preservation remains tested there. |
| `confirmedReportDeletionRemovesPrivateCopiesButPreservesPickerSourceAndSafPdf` | Required value null at historical line 191 | Missing active-report fixture precondition. | Same isolated deletion class follow-up. |
| `pendingReportRejectsPinnedCaptureAtCommitAndPreservesStagedSource` | Required value null at historical line 155 | Missing active-report fixture precondition. | Same isolated deletion class follow-up. |
| `wordSavedDocxCanBePickedReviewedAndSavedThroughProductFlow` | `IllegalArgumentException` | Instrumentation launcher omitted required `docxPickerFilename`. | Test command must pass the fixture argument; this does not demonstrate DOCX importer failure. |

The deletion details and missing arguments are recorded in `test-results/regression/api36-full-suite-failed-20261027/test-results.log`; isolated deletion evidence is `test-results/story-1-11/api36/story111-final-verification.md`. The bounded P02 runner is `scripts/test-gate2-p02-crash-retry.ps1` (see historical triage report).

## Stale tests / fixtures / selectors — 18

| Test | Historical error | Cause assessment | Follow-up and impact |
|---|---|---|---|
| `importsDocxAtExact512EntryLimitOnAndroid` | `UNSUPPORTED_ELEMENT` at `DocxImporter.kt:195` | Boundary fixture included an unsupported/unreferenced part before reaching the intended count. | Corrected fixtures/expectations later covered all 7 DOCX boundary cases; no importer source change. |
| `excludesUnreferencedHeaderImageRelationshipFromInlineTemplateOnAndroid` | `UNSUPPORTED_ELEMENT` at `DocxImporter.kt:215` | Test expected unsupported/unreferenced header content to be silently ignored; bounded profile rejects it. | Corrected to assert explicit rejection per `DOCX-COMPATIBILITY.md`; no silent content loss. |
| `excludesImagesFromUnselectedHeaderPartInSchemaTwoOnAndroid` | `UNSUPPORTED_ELEMENT` at `DocxImporter.kt:195` | Fixture expectation conflicted with strict reachability profile. | Same corrected DOCX focused evidence. |
| `importsXmlAtNodeLimitOnAndroid` | `UNSUPPORTED_ELEMENT` at `DocxImporter.kt:195` | Unsupported header content prevented the parser-node boundary from being reached. | Corrected XML fixture then had a parser-comment boundary issue; a start/end `w:pgSz` fixture passed separately. |
| `rejectsHighlyCompressedXmlAboveExpansionRatioOnAndroid` | `UNSUPPORTED_ELEMENT` at `DocxImporter.kt:195` | Unsupported reachable/unreferenced fixture content failed before expansion-ratio assertion. | Fixture corrected to reach the intended security limit; importer unchanged. |
| `keepsLegacySchemaOneMediaAssignmentWhenNoBodyInlineImageExistsOnAndroid` | `UNSUPPORTED_ELEMENT` at `DocxImporter.kt:215` | Expected legacy header-logo behavior was outside the documented subset. | Corrected test now expects clear unsupported-element rejection; no compatibility widening. |
| `importsEmbeddedMediaAtAggregateByteLimitOnAndroid` | `UNSUPPORTED_ELEMENT` at `DocxImporter.kt:215` | Fixture media relationships were not all reachable under strict package validation. | Corrected to reference all three media parts; covered by the focused DOCX follow-up. |
| `invalidDateErrorIsVisibleBesideSaveAndAnnouncedAt200PercentFontScale` | Touch injection failed because selector text `Pilih template bawaan` was absent. | Historical text selector no longer matches current UI wording/semantics. | Update selector to stable current semantics; the aggregate says nothing about 200% product accessibility. |
| `reportPreviewAndWarningsRemainAccessibleAt200PercentFontScale` | Same stale text-selector failure. | Same mismatch. | Requires current semantic selector if this scenario is revisited; do not infer visual failure from this selector. |
| `templateAndSaveActionsExpandAt200PercentFontScale` | Same stale text-selector failure. | Same mismatch. | Same. |
| `switchingActiveReportIsExplicitAndKeepsOtherDrafts` | Selector for `Teknisi AC` matched two nodes. | Current screen has the category and the selectable template with the same visible text. | Use a stable test tag or scoped semantic matcher; no application behavior defect established. |
| `photoPlacementUsesAccessibleControlsAndPersistsReportRevision` | Compose timeout locating an off-screen photo placement control. | Current source has the expected `photo-placement-toggle-${photo.id}` tag; a lazy-list row must be composed before the query. | Scroll the parent list before query; no product change justified by the aggregate. |
| `acPhotoReviewEditsCategoryCaptionAndManualOrderAccessibly` | Compose timeout locating the expected photo preview. | Current source exposes the preview content description, but old test does not compose/scroll to the lazy row first. | Update test navigation/scroll; photo editing behavior requires its focused current test, not this aggregate result. |
| `templatePickerShowsBuiltInAndCustomLibraryEntryPoints` | Exact text `Bawaan` not found. | Current UI label is `Bawaan · gunakan`; exact-string assertion is stale. | Update selector; no template-library regression established. |
| `ReportTemplateSchemaInstrumentedTest.rejectsUnknownSchemaAfterCurrentDocxVersionWithoutPersisting` | Assertion failed because the fixture did not represent a future unsupported version. | Historical fixture derived `current + 1` from a stale schema constant and produced supported mapping schema 5; it must derive from the current supported schema constant instead. | Corrected to `TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION + 1`; schema class focused run passed. |
| `PhotoSchemaMigrationInstrumentedTest.versionOneReportsMigrateWithoutLosingDraftsAndGainPhotoStorage` | Expected Room version 6, actual 7. | Historical assertion lagged the current v7 DB. | Updated assertion; included in focused schema run (6 tests, 0 failures). |
| `PhotoSchemaV2ToV3InstrumentedTest.versionTwoDataMigratesThroughCurrentSchemaWithDefaultPlacement` | Expected 6, actual 7. | Same stale schema-version assertion. | Updated assertion; focused schema run passed. |
| `PhotoWatermarkConsentMigrationInstrumentedTest.existingV4ReportsAndPhotosMigrateWithLocationAndWatermarkOptInsOff` | Expected 6, actual 7. | Same stale schema-version assertion. | Updated assertion; focused schema run passed. |

Follow-up evidence for DOCX and schema corrections: `test-results/regression/api36-full-suite-failed-20261027/verification.md:33–39`; focused directories `focused-docx-fixture-contract-red-20261027/`, `focused-docx-node-limit-green-20261027/`, and `focused-schema-expectations-20261027-0647Z/`. The label “red” in the first directory is preserved historical evidence, not the corrected final result.

## Unknown / reproduction needed — 5

| Test | Historical error | Current evidence / hypothesis | Product impact and next action |
|---|---|---|---|
| `corruptImageIsRejectedAndLaterBatchPhotosRemainUsable` | Compose timeout while awaiting the expected UI state. | No current isolated reproduction or diagnostic establishes whether the import error was absent or the UI query was stale. | Before changing batch import, run this exact scenario alone on API36 and inspect state/logs; preserve a corrupt fixture plus a valid following photo. |
| `selectedLocalPhotosAreCopiedPrivatelyAndPreserveMetadata` | Compose timeout. | Historical source lines drift from current test source; failure cause is unknown. | Focused import test before modifying Photo import/privacy flow; verify private copy and metadata. |
| `identicalPhotoImportWarnsAndKeepsBothRows` | Compose timeout awaiting warning. | Could be missing duplicate warning or stale async/UI expectation; no isolated evidence decides. | Reproduce before changes to duplicate policy; preserve both rows as required by this test. |
| `templateLimitFailureKeepsTheImportedCandidateInspectableAndPreservesExistingTemplates` | `AssertionError` at historical `ReportHomeInstrumentedTest.kt:1384` (`Ready` state assertion). | The exact test later returned instrumentation success in `test-results/story-2-2/test-template-limit-final.log`; the aggregate failure cause remains unexplained. | Do not treat it as a current product regression. Preserve isolated PASS; if importer/editor changes, rerun focused with its compatible DOCX fixture. |
| `unavailablePhotoProviderIsReportedAndRemainingBatchContinues` | Compose timeout. | No current isolated reproduction; provider failure may be product handling or test harness/fixture. | Reproduce before changing batch import; verify one failed URI does not prevent later valid URIs. |

The first, second, third and fifth cases remain unresolved historical failures. They are narrow focused follow-up candidates before changing the corresponding Photo import behaviors; they do not justify another full-suite run. The template-limit case has an isolated later pass, but the aggregate failure’s cause remains unknown.

## Implementation impact

- **Do not change application code merely to force this historical aggregate to green.** Corrected DOCX/schema/font selectors are test-fixture/assertion corrections; no source regression was demonstrated.
- **Before project migration:** the new v7→v8 migration requires its own migration fixtures and failure-recovery test regardless of this old suite.
- **Before editing Photo import/batch behavior:** focused reproduce the four unresolved cases above; do not rerun unrelated test groups.
- **Before expanding the custom builder/import path:** retain the isolated template-limit pass and run only relevant focused tests if the flow changes.
- Formal Gate 2 remains `IN_PROGRESS`. This triage neither closes nor expands its criteria.
