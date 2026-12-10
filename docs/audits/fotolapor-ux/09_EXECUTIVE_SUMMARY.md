# FotoLapor UX Audit — Executive Summary

## Recommendation: REVISE

The audit provides an evidence-backed redesign proposal, but **do not start implementation from this audit yet**. The latest owner prompt introduces Project → many Reports, while `todo.txt`, PRD, architecture, data model, ADRs, BMAD epics and current schema do not contain Project. Reconcile that scope and decide the legacy-report migration/archive policy first. This is a requirement delta, not a technical blocker to unrelated camera work after the owner ends the audit-only freeze.

## Most serious findings

1. **Camera UI overlap — PARTIALLY CONFIRMED (P0).** Retained API36 camera screenshots show the live image overlaps context/control regions at 100% and 200% font scale. Root layout/inset cause and rotation behavior remain unverified. CameraX capture itself exists; this finding does not justify replacing it.
2. **Project management and ownership — CONFIRMED missing relative to this prompt.** No Project model, `projectId`, screen or route exists. Existing reports and photos are report-scoped; reusable template snapshots are global/file-backed. Additive migration requires a product decision and non-destructive backfill plan.
3. **Template creation/fill are not fully separated — PARTIALLY CONFIRMED.** Catalog sample preview works before use, but the Builder’s preview is a textual block outline, and report fields remain mostly fixed. The product should use rendered live preview and a per-Report value model without turning the app into Word.
4. **PDF works functionally but is not visually approved as professional — PARTIALLY CONFIRMED.** The actual 20-photo, 11-page API36 PDF opens; all pages carry `Generated with FotoLapor`; no obvious clipping was seen. Typography is mostly uniform and black, the sample leaves large whitespace, and no pixel comparison or owner-approved style baseline exists. Preserve `PdfDocument` and improve the existing layout/style contract.
5. **Template-specific use and built-ins need stronger structure.** Eight built-ins largely share one A4/list-photo layout. Current fixed `staffName` requirement conflicts with onboarding copy that says optional. Arbitrary dynamic fields are not persisted.

## UX finding status

| Issue | Status | Key conclusion |
|---|---|---|
| UX-01 Template preview | NOT REPRODUCED | Real catalog sample preview and API36 evidence exist. |
| UX-02 Selection flow | PARTIALLY CONFIRMED | Preview can be opened, but direct-use path bypasses it. |
| UX-03 Custom Builder | PARTIALLY CONFIRMED | Block editing exists; no rendered live page preview. |
| UX-04 Project management | CONFIRMED | Absent in code/schema and current canonical plan; new requirement delta. |
| UX-05 Template ownership/versioning | PARTIALLY CONFIRMED | Pinned immutable revisions exist; Project and post-save template switch do not. |
| UX-06 PDF quality | PARTIALLY CONFIRMED | Functional output, fixed footer; visual hierarchy/density not yet approved. |
| UX-07 Camera UI | PARTIALLY CONFIRMED | Screenshot overlap; root cause and rotation not verified. |
| UX-08 Built-in variation | CONFIRMED | Names/headings differ more than structure. |
| UX-09 Learnability | PARTIALLY CONFIRMED | Duplicate/confusing entry paths and staff-requiredness mismatch; no user study. |
| UX-10 Report detail | PARTIALLY CONFIRMED | Core report/photo actions exist; Project context/template switch absent. |
| UX-11 Generic UI | PARTIALLY CONFIRMED | Neutral Material 3 is intentional; one 44dp chip below 48dp target; no Settings redesign justified. |
| UX-12 DOCX | UNVERIFIED | Arbitrary Word compatibility was not tested; keep bounded importer deferred. |

## Evidence and verification

- Repository/BMAD/requirement audit completed; `todo.txt` was read completely and remained the canonical source without edits.
- Current code, retained API36 evidence, actual representative PDF page renders, and templates were inspected.
- A fresh focused JVM test run passed **35/35**: BuiltInTemplatesTest (2), DocxTemplateCandidatePreviewTest (3), ReportPreviewCompilerTest (12), TemplateDocumentStoreTest (18). Build result: `BUILD SUCCESSFUL`.
- No fresh instrumentation test, app launch, emulator screenshot, or Logcat was obtained during this audit: current `adb shell getprop` timed out. Existing Story 2.5/Story 1.8 emulator evidence is cited separately and was not misreported as a fresh run.
- No physical phone was accessed; physical tests remain `DEFERRED — OWNER APPROVED`.

## Council view

Contrarian rejects a Project migration until scope is canonical. First Principles keeps the shortest coherent journey as Project context → template preview → fill Report → capture into the explicit Report → preview/export. Risk Officer requires additive migration and immutable template snapshots. Operator prioritizes the visible active-report context and unobstructed camera. Evidence Keeper separates tested code paths from visual/user-study assumptions. Unresolved owner decisions: Project requirement/canonical alignment, old-report backfill/archive policy, exact Project fields, dynamic field persistence model, and PDF style approval.

## Next action

Owner reviews this audit and decides whether Project becomes a canonical requirement. If approved, reconcile planning artifacts with a traceable delta; then authorize implementation separately. The first implementation candidates are a narrow, measured camera-overlap fix (independent of Project) and, conditionally, additive Project migration with fixtures for every supported Room version. The backlog defines dependencies and measurable criteria.

## Scope statement

**No source, test, schema, data, template, dependency, emulator runtime, or BMAD Gate status was changed by this audit.** All nine requested documents are proposals/evidence records. FotoLapor is not being declared UX-complete, MVP-complete, or release-ready by this audit.