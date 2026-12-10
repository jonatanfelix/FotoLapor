# FotoLapor Next Action

Use `todo.txt` and BMAD artifacts as authority; this file only points to the current continuation.

- Epic 1 Stories 1.9–1.11 are VERIFIED PASS on API36; evidence is indexed in `test-results/story-1-9/api36/story19-final-verification.md`, `test-results/story-1-10/api36/story110-final-verification.md`, and `test-results/story-1-11/api36/story111-final-verification.md`.
- Epic 2 Stories 2.1–2.5 and the `todo.txt` Screen H minimum editor acceptance are VERIFIED PASS on API36; per-story and Screen H evidence is indexed in `docs/FOTOLAPOR_IMPLEMENTATION_AUDIT.md`.
- The Microsoft Word 16.0-saved synthetic DOCX passes bounded offline engine import/PDF, candidate-preview screen, and product report→preview→13-page PDF flow on `emulator-5556`; evidence: `test-results/gate-2/representative-word-template-20261106/verification.md`. This is one profile, not arbitrary Word support.
- Screen I product OpenDocument flow now passes on API36 offline: actual synthetic Word file selected, nine placeholders displayed, candidate preview rendered, and schema-v4 template saved and shown in the reusable library. Evidence: `test-results/gate-2/representative-word-template-20261106/saf-picker-output/verification.md`.
- Continuous imported-template→CameraX→edit/reorder→preview→PDF→reopen product flow now passes offline on API36 (`emulator-5558`, 1/1). Exact DOCX input, PDF, hashes, per-page renders, screenshots, UTP result and logcat: `test-results/gate-2/word-docx-camera-e2e-20261107-webcam/verified-api36-offline-e2e/verification.md`. This covers two camera photos and one declared template profile only.
- Screen E accessibility at 200% and imported-photo removal now have focused API36 evidence: edits persist, non-drag controls satisfy semantics/target-size checks, and confirmed removal deletes only FotoLapor’s copy while preserving exact synthetic SAF source bytes. Reports: `test-results/accessibility/report-editor-font-scale-api36/verification.md` and `test-results/accessibility/screen-e-photo-delete-api36/verification.md`. Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.
- V2-G08 latest API36 product-path benchmark: all 15 unique-photo/tier cases completed after retaining and recovering the two test-render sync failures; one 300-High Perfetto run measured sampled RSS/PSS, not true peaks. No production PDF/default changed. Full metrics, failure history and paths: `docs/v2-execution/PDF_BENCHMARK_V2.md`.
- Gate 2 remains `IN_PROGRESS`: comparative candidate DOCX runtime/RAM/repeated-photo evidence and physical offline behavior are still formal closure items. Alternative PDF fidelity is `UNMEASURED`; current compatibility evidence has no alternative candidate PDF, and no further probe is justified without a render-capable candidate or a newly identified requirement. Physical offline remains `DEFERRED — OWNER APPROVED`; do not repeat the matrix or claim Gate 2.
- G01 remains unresolved; dependent implementation/compression experiment stays closed. For permitted emulator work, rediscover and pin the current API36 serial (`emulator-5560` was used for the latest G08 run; `emulator-5558` was used in the earlier low-storage E2E) rather than assuming a stale serial. Preserve the existing BMAD `bmad-build` renderer-integrity halt; do not bypass its hash guard.
- Latest unfiltered API36 instrumentation aggregate: 190 tests, 37 failures, 10 skipped, 0 errors; triaged and recorded in `test-results/regression/api36-full-suite-failed-20261027/verification.md`. Do not rerun the full suite absent a relevant product-source fix; use focused tests. `testDebugUnitTest` XML is older than the aggregate and not attributed to that invocation.

## Earlier owner instruction — UX audit only (superseded for safe isolated work)

- The UX audit/rearchitecture proposal is complete in `docs/audits/fotolapor-ux/` (nine files), with recommendation `REVISE`.
- The later overnight goal authorizes safe isolated implementation, research and emulator tests. It does not waive TODO dependencies, G00/G01 owner review, visual sign-off, real-data migration restrictions, physical-device deferral, or V1 Gate 2 status.
- Continue only after the G00/G01 owner gates named above are resolved; preserve `todo.txt`, the existing BMAD status, and all existing work.

## Current continuation — template UI recovery

- Six focused current-source template/navigation instrumentation tests pass on API36. Five default-scale screens and their visual limitations are recorded in `docs/UI_AUDIT_BEFORE_AFTER.md`; screenshots are under `test-results/ui-quality/after/final/template-redesign/`.
- The custom-template editor accessibility checks pass separately at 130% and 200% font scale (1/1 each) on `FotoLapor_API36(AVD) - 16`. Logs, XML and screenshots: `test-results/ui-quality/after/font-scale-130/` and `font-scale-200/`. This is scoped evidence, not whole-app accessibility completion.
- The previous current product-PDF route failure is resolved in the focused custom-template case. Root cause: a custom photo placeholder could lack an `ALL` mapping for uncategorized report photos; `CustomTemplateDocumentFactory` now supplies editable defaults. Current journey evidence: `test-results/ui-quality/pass-2/full-user-journey-verification.md` (one CameraX photo → actual PDF, footer and unchanged source hash).
- Current remaining visual/product gap: this one-page custom PDF is sparse and does not show staff/location because its template lacks those field blocks. The template library uses local nonpersonal photo fixtures; overall template/PDF visual quality remains partial and awaits owner approval.
- Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.

## Latest isolated-workspace checkpoint — API36 — 2026-10-30

- Metadata-rich custom-template product journey passed 1/1 at `2026-10-30T05:35:00Z`; evidence: `test-results/ui-quality/pass-2/full-user-journey-verification.md`.
- Separate report-details test passed 1/1 on API36 at `2026-10-30T06:01:29Z`: notes were entered through the UI, invalid-date save preserved stored data, valid metadata/note persisted, and the preview page rendered after accepting the no-photo warning. Evidence: `test-results/ui-quality/pass-2/report-note-editor-api36-verification.md`. This test did not export a PDF.
- Actual custom-template product PDF remains one page and sparse; no pixel-diff or owner visual approval. Focused LayoutPlan Text/Scalar inline-wrap regression passes; existing PDF engine retained.
- V1 Gate 2 remains `IN_PROGRESS`; physical-device tests remain `DEFERRED — OWNER APPROVED`; MVP/release readiness not established. Next safe action: improve PDF whitespace only against an explicit inspected sample and preserve current PDF output as regression baseline.

## Latest end-to-end UI note → PDF verification — API36 — 2026-10-30

- `webcamCameraCaptureFlowsThroughLivePreviewToOfflineBrandedPdf` passed 1/1 at `2026-10-30T06:17:34Z` (0 failure/error/skip, test time 22.578s; Gradle `BUILD SUCCESSFUL in 47s`) on API36 emulator.
- After the CameraX capture, the test edits the report title and note in the actual UI, verifies the saved values and their compiled layout scalars, previews and exports using the product PDF exporter. The rendered PDF page visibly contains both UI-entered values, the captured emulator photo and `Generated with FotoLapor`; the test checks source-photo hash unchanged and footer bounds/glyphs.
- Actual artifacts and full scope/limitations: `test-results/ui-quality/pass-2/ui-entered-note-camera-pdf/`. The test exposed a real stale-report-revision bug on camera return; `ReportHomeActivity.closeCamera()` now refreshes the report/project/active-session list and photo data. Same scenario passed after the fix.
- Visual limitations remain: one-page sample has substantial whitespace; no pixel-diff or owner visual signoff. Gate 2 `IN_PROGRESS`, physical tests `DEFERRED — OWNER APPROVED`, MVP not complete.
