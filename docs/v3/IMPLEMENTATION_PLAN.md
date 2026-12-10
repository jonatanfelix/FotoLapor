# FotoLapor V3 Implementation Plan

**Source:** Owner V3 prompt, `todo.txt`, `todo-v2.md`, current source, and V3 architecture/spec artifacts. This plan sequences existing scope; it does not redefine acceptance or mark a gate passed.

## Current implementation slice

**Verified bounded slice:** Create custom template → add/edit stable-ID field → persist immutable revision → create Project/Report pinned to it → enter typed Report value → preview → actual product PDF export. API36 evidence is recorded in `FULL_E2E_VERIFICATION.md`.

The Quick Builder multi-field extension has a passing API36 product round trip. The current next product gap is the remaining P1 dynamic-field capability set, audited against the existing schema, typed-value codec, form controls, shared layout and immutable document serialization before choosing an additive slice.

### Verified — Quick Builder multiple fields and P0 field matrix

- Multiple stable-ID fields can be authored in Quick Builder; the follow-up API36 run persisted the numeric field through Activity recreation, pinned Report, preview and product PDF, with source-photo SHA-256 preserved.
- `ReportHomeInstrumentedTest.quickBuilderLongTextDateAndBooleanReachTheProductPdf` now passes 1/1 on API36; exact output is in `test-results/v3/p0-field-matrix-20261031/`.
- Across focused runs, the V3 P0 field types have Report-form, persistence, preview and actual product-PDF evidence. The runs are separate, not one exhaustive matrix. See the traceability matrix for the per-run limits.
- Evidence for the latest three types: one page, no photos, saved long text, date and Boolean label; footer glyph check passed.

## Ordered work

1. **Closed for vertical slice:** corrected the debug DAO adapter and legacy snapshot fixtures; focused API36 tests pass. Failure logs remain preserved and classified as test-harness issues.
2. **Closed for vertical slice:** verified custom-field authoring through product PDF output with saved value and mandatory footer.
3. **Closed for bounded types:** stable-ID text and configurable checklist authoring, Report-scoped values, preview-route content, and actual one-page product PDF output. Richer composition was not established by those tests.
4. **Verified once, evidence strengthening in progress:** Quick Builder supports multiple stable-ID fields and preserves typed Report values through the existing exporter.
5. **Retained:** CameraX, Room, immutable revisions, existing `PdfDocument` exporter, offline path, and source-photo bytes. The current photo-inclusive test uses a licensed local fixture and hashes its source before/after export.
6. **Next after this slice:** inspect existing table/photo/grid authoring-to-export gaps and select only one concrete unverified behavior; do not create duplicate paths.
7. **Parity/closeout:** pixel parity, full multi-page comparison, visual review, owner sign-off, and required physical test remain pending.

## Safety and verification rules

- Workspace remains `C:\Users\jonatan\Documents\FotoLapor-overnight`; no change to main workspace or user database.
- No destructive Room migration, source-photo rewrite, user-data cleanup, physical-device access, publishing, or Gate 2 promotion.
- Run focused tests first; run full regression only at a meaningful milestone.
- Keep failed logs and screenshots. A historical pass is not a current pass after relevant source changes.
- Record command, API/serial, result, evidence path, and unresolved issue for every verified claim.

## Current stop conditions

The P0 Report-form/persistence/preview/product-PDF field types have focused API36 evidence across separate runs, including long text/date/boolean. Next, audit one remaining P1 capability against current schema serialization and renderer support; full V3 acceptance, multipage/photo parity, visual approval, Gate 2 and release requirements remain open.

## Verified follow-up slices — 2026-10-31

- Named photo areas: schema-v8 Quick Builder categories persist and route fixture photos to the user-selected Report category on API36. `quickBuilderNamedPhotoAreasPersistAndRouteReportPhotos` passed 1/1; evidence is `test-results/v3/named-photo-areas-20261031/`.
- Repeatable-row field authoring → saved Project Report → preview → existing product PDF passed on API36. The final test verifies `Item` / `Status`, persisted `Ganti filter` / `Selesai`, visible settled preview canvas, one-page PDF, and mandatory footer via `PdfRenderer`. Output/PDF/page image/XML and logs are in the same evidence directory.
- A real codec defect in optional blank text/choice values was fixed test-first. The codec class passed 7/7; full JVM regression passed 168/168 after the fix.
- No Room migration or new dependency; existing template revisions, Report/PDF engine, CameraX, and photo sources are retained.
- **Next narrow slice:** audit the remaining P1 field types and their versioned-template serialization contract. Prefer one additive, bounded behavior with codec, immutable-revision compatibility, Report input and product-PDF tests; preserve stable IDs and the existing PDF engine.
- **Open:** the P0 types have focused integration evidence across separate runs, not one exhaustive test; all multi-photo/multipage pagination, pixel/geometry parity, visual quality/owner approval, physical tests, deferred DOCX compatibility scope, V1 Gate 2 and full V3/MVP remain incomplete. Older statements are historical and superseded only for the exact behaviors proven here.

## P0 Report field matrix extension — API36 — 2026-10-31

- `ReportHomeInstrumentedTest.quickBuilderLongTextDateAndBooleanReachTheProductPdf` passed 1/1, 0 failures/errors/skips on API36 AVD `FotoLapor_API36(AVD) - 16`, serial `emulator-5554`. The exact command and output hashes are in `test-results/v3/p0-field-matrix-20261031/README.md`.
- Long text, date, and Boolean were authored through Quick Builder, persisted with the pinned Report, shown in the settled Report view/preview, exported via the existing product worker, opened/rasterized with `PdfRenderer`, and checked for the required footer.
- This updates only the previously open P0 type integration evidence. One-page/no-photo fixture, no full field matrix run, no restart proof for all types, no parity/visual approval, no physical test, no Gate 2 promotion, and no full V3 completion.
## P1 multiple-choice field → saved Report → product PDF — API36 — 2026-10-31

- Added a distinct `MULTIPLE_CHOICE` field using existing stable option IDs, checkbox UI, canonical value codec, preview display order and existing PDF renderer.
- Template schema capability is version 9. TemplateDocument binary record shape did not change; schema-8 fixture remains readable, Room remains v9, and no migration or dependency was added.
- Focused JVM: 4/4 targeted tests passed. Focused API36: `quickBuilderMultipleChoiceReachesTheProductPdf` passed 1/1 on `emulator-5554`; `BUILD SUCCESSFUL in 1m 55s`.
- Actual one-page PDF, page raster, three UI screenshots, XML, UTP log and logcat are linked in `test-results/v3/multiple-choice-schema-20261031/README.md` and the connected-test output path.
- Next technical work: inspect the V3 `STRUCTURED_OBSERVATION` wording against existing `REPEATABLE_ROW`, multiple-choice, checklist and photo-category capabilities. Its PRD names the type but does not define a separate data contract; do not invent one. PDF visual quality/parity remains a separate open gap.
- This bounded slice does not establish photos, multi-page behavior, preview/PDF geometry parity, process restart, visual/owner approval, physical-device validation, Gate 2 closure, full V3/MVP or release readiness.

## Structured-observation audit — 2026-10-31

- The PRD's P1 label lacks a separate schema/value/relationship/validation contract. Existing primitive fields do not prove equivalence to a distinct observation record; implementation is deferred rather than invented.
- The next executable gap is process-reopen integrity for the schema-9 multiple-choice Report/revision. The recent product-PDF E2E did not stop/reopen the target process. Use the established host-orchestrated isolated-fixture pattern; only change production code if a red test demonstrates a defect.
- PDF design remains a separate blocked decision: current output is sparse, and the owner visual baseline/sign-off is still pending.

## Schema-9 process-restart checkpoint — 2026-10-31

- **Verified:** the multiple-choice field values and immutable revision pins for two synthetic Project-backed Reports survived host-forced target-process stop/reopen on API36. Exact direct runner logs, zero-PID evidence, screenshots and fixture hashes are indexed at `test-results/v3/schema9-restart-5a2a9f677d7e456a8261fd0b7992511a/README.md`.
- **No product defect reproduced:** earlier failures were the test's offscreen scroll targets and PowerShell ADB-pull output handling. The harness now scrolls the relevant nodes and captures each Report screenshot before navigating away.
- **No production implementation change** in this checkpoint; it strengthens verification of the existing repository/revision behavior.
- **Next allowed work:** do not invent the PRD's undefined `STRUCTURED_OBSERVATION` contract. Continue only with a concrete V2/V3 acceptance gap whose required design/authorization is available; G04 visual selection and the G05/G06 dependencies remain open in `todo-v2.md`.
- V1 Gate 2 stays `IN_PROGRESS`; physical device remains `DEFERRED — OWNER APPROVED`; no full V3/MVP or release claim.
## Quick Builder field ordering — verified API36 slice

- Gap: users could add/edit/delete custom fields but could not set document order in Quick Builder.
- Implemented accessible field-specific `Naik`/`Turun` controls. `QuickTemplateDraft.customFields` ordering is the model order; `QuickTemplateSchemaCompiler` already emits fields in that order, so stable field IDs and schema format remain unchanged.
- Test-first: new API36 test first failed at the absent move control; after implementation it passed both directions, boundary-disabled assertions, and immutable saved-revision order. Exact evidence: `test-results/v3/quick-builder-field-order-api36/README.md`.
- No Room migration, PDF/CameraX replacement, or dependency. This does not prove rendered PDF section order, live preview fidelity, 200% accessibility, owner visual approval, Gate 2, or full V3.
- Next bounded audit: verify `Coba Isi` generates matching typed inputs and applies the same validator contract as a real Report for supported schema field types; if it does not, add only the missing deterministic field behavior without persisting sandbox data.
## Quick Builder ordering through the product PDF — API36

- The order control feature is verified across builder save and the shared report/export `LayoutPlan`.
- API36 product flow passed 1/1; output, page rasters, screenshots and logs: `test-results/v3/quick-builder-reordered-pdf-api36/README.md`.
- `Coba Isi` code already generates all supported form widgets and uses the shared Report-value codec validator; its values remain ephemeral. No missing implementation was reproduced in source. Do not expand testing without a concrete gap.
- Actual PDF is functionally valid but visually sparse. The report-preview screenshot is not a full-page raster for direct parity comparison.
- Current next-safe-action: continue only explicit product behavior not requiring the unresolved G04 PDF visual-baseline decision; keep PDF styling, visual sign-off and full V3 completion open.

## Optional company identity and logo output — API36 — 2026-10-31

- Quick Builder company text is now verified through an immutable template revision, pinned Project-backed Report, frozen `LayoutPlan`, actual WorkManager PDF, and PDF text extraction.
- The real `OpenDocument` picker logo is verified end-to-end through the same path: the test asserts selected bytes in the pinned revision/LayoutPlan and finds the blue fixture in the actual first-page `PdfRenderer` raster. API36 test passed 1/1; evidence: `test-results/v3/quick-builder-logo-api36/logo-product-pdf/`.
- This closes only this bounded identity/logo behavior. It does not close G04/G05/G06, PDF visual approval, preview/PDF parity, V1 Gate 2, full V3, physical testing or release. PDF styling and the G08 compression trial remain behind their recorded owner decisions.
## Bounded sandbox validation follow-up — API36 — 2026-10-31

- The V3 requirement that `Coba Isi` use the same generated supported controls and validation rules as Report entry is now verified for one synthetic schema. The test covers number/date invalid messages, choice/multiple-choice, repeatable rows, Boolean, generated checklist, valid state and no persistence. Evidence: `test-results/v3/typed-coba-isi-api36/README.md`.
- No production change was needed. The remaining `STRUCTURED_OBSERVATION` type still has no distinct contract, so it remains unimplemented rather than inferred from existing primitives.
- Next product work that changes the Builder/PDF presentation remains subject to V2 G01/G04/G05 dependencies and owner visual baseline selection. Continue with a concrete independent acceptance only; do not change the PDF engine or styling defaults or promote gates.
