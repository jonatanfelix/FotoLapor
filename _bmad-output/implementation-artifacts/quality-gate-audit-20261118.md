# Quality Gate Audit — FotoLapor Template Builder (2026-11-18)

Scope: template builder, template engine, PDF export, timeline/pair blocks, quick builder.
Basis: actual emulator runs + unit suite in this workstation worktree. No claim beyond evidence.

## Gate status

| Gate | Status | Evidence |
|---|---|---|
| 0 Environment | PASS | BMAD 6.12.4, JDK, Android SDK, emulator API 36, adb, Gradle build exit 0 |
| 1 Architecture | PARTIAL | `bmad-delta-reconciliation-20261118.md`, engine decision note; canonical PRD not rewritten |
| 2 DOCX/PDF feasibility | PASS | DOCX import instrumented test OK; real PDFs with placeholders mapped |
| 3 Core functional | PASS | Camera→report→template→PDF offline flow exercised by project suite + PDF tests |
| 4 Feature MVP | PASS-with-gaps | Built-ins redesigned; custom builder incl. timeline/pair; compression & local storage untouched |
| 5 Quality | PARTIAL | unit 203/0; golden parity 0.004–0.008; 300-photo 2.9 s; no physical-device matrix |
| 6 Release readiness | NOT EXECUTED | No AAB, Play compliance, privacy policy work in this scope |

## Safety invariants and test coverage

| Invariant | Verification |
|---|---|
| Original JPEG unchanged | `inspectionTemplateProducesRealPdfWithThreePhotos` asserts sha256+byteSize before/after |
| Photo owned by report | `allPhotosForReport(reportId)` used; compiler blocks mismatched reportId (PHOTO_DATA_INVALID) |
| Immutable template revisions | `TemplateDocumentStoreTest.editedTemplateKeepsTheReportPinnedRevisionAndSeparatesSchemaFromContentRevision`, `staleTemplateRevisionCannotOverwriteTheLatestDefinition` |
| Free limit 3 custom templates | `fourthCustomTemplateIsBlockedWithoutDeletingSavedTemplates`, `editingAFullLibraryDoesNotConsumeAnotherSlot`, `deletingAnExplicitlySelectedTemplateFreesItsSlot` |
| Footer every page | Golden test asserts footer band per page; raster shows `Generated with FotoLapor` |
| Offline | No network dependency added; PDF via Android `PdfDocument` + Canvas |
| No destructive migration | No Room schema change; added `MAX_SUPPORTED_TEMPLATE_SCHEMA_VERSION` validation only |

## Test matrix actually run (latest)

| Suite | Result |
|---|---|
| `testDebugUnitTest` | 203/0 |
| `InspectionBaselinePdfTest` (12) | OK |
| `ReportHomeProjectInstrumentedTest` | OK (12) |
| `DocxTemplateMappingScreenInstrumentedTest` | OK (1) |
| `CanvasTemplateUiTest` + `CanvasPdfExportTest` | OK (1+1, ordered) |
| `TemplateLibraryInstrumentedTest` | OK (3) — stale assertions ("Template bawaan", back-nav) updated to current UI contract |

## Known gaps (NOT_EXECUTED)

1. RF-AC structured fields (diagnosis/tindakan/uji fungsi) and `pairId` grouping — requires form-field schema + UI + Room values path (table exists, flow does not).
2. Blind Canva review — no reference assets; cannot fabricate.
3. Physical device validation and greyscale print proof.
4. pdfme comparative POC — no JS/WebView harness; decision remains native (documented).
5. 300-photo run with mixed orientations/corrupt files beyond existing fixtures.

## Decision conditions to revisit

- Add AC fields only with explicit schema/revision plan and migration-safe defaults.
- Re-open engine choice only if native blocks cannot express an approved layout family.
