# Design: 07-streamline-report-review-export

## Context

The report should be continuously ready to review; the current preview and export machinery is robust but many controls and evidence states can be clearer. Source snapshot `dccdffc74191444cd7aad3d0ecacef72282622b0`; source-inferred risks require reproduction. See `01_EXISTING_APPLICATION_AUDIT/KNOWN_ISSUES.md` and `08_TECHNICAL_ARCHITECTURE/ARCHITECTURE_AND_DATA.md`.

## Goals / Non-Goals

**Goals:** Report preview, photo management, optional metadata, progress/export/share, stale/retry feedback, final evidence handoff. Preserve all locked baseline contracts and make the user-visible behavior directly testable.

**Non-Goals:** No new PDF engine, compulsory proof ZIP for ordinary recipients, cloud links, payment, PDF legal signature claims.

## Decisions

Use existing report revisions and shared LayoutPlan. Build or refresh preview from committed eligible photo data, showing pending counts clearly. Generate PDF only on demand from immutable verified snapshot. Retain SAF and FileProvider share paths, durable WorkManager jobs and explicit retry. Add signed manifest over exact exported PDF only if D04 approved; bind ordered evidence IDs, photo placements and renderer/template revision; distinguish report content from source capture truth.

Alternatives: Regenerate PDF after every photo is wasteful; static preview then manual assembly violates goal; on-demand PDF with incremental preview selected. Embedded PDF signing vs detached proof: detached proof first if owner approves; no unverified legal claims.

Dependencies: 01-stabilize-report-composition, 03-seal-captured-evidence, 04-professional-template-catalog, 06-simplify-app-navigation.

Approval gate: OWNER DECISION D04/D05/D08: final evidence packaging and report change policy; baseline gates remain open. These are proposals, not implementation authorization.

### Source impact and behavior contracts

- R30: The application SHALL present an up-to-date report preview from the current committed eligible photo and field data without requiring manual photo placement or PDF regeneration after every capture.
  - Source: report/ReportPreviewCompiler.kt; report/ReportPreviewScreen.kt; report/data/PhotoRepository.kt
  - Verification: End-to-end capture-to-preview fixture; layout IDs and pending counts; no repeated generate action
  - Approval dependency: D04.
- R31: The application SHALL allow the user to review recent photos, reorder, caption, categorize, pair and explicitly delete where supported without altering original bytes for non-destructive edits or moving a photo to another report silently.
  - Source: report/ReportHomeActivity.kt; report/data/PhotoRepository.kt; report/data/PhotoOrdering.kt; report/ReportDeletion.kt
  - Verification: Photo ordering, process restart, deletion and import instrumented tests; hash and ownership assertions
  - Approval dependency: none.
- R32: The application SHALL expose a clear local PDF export/share workflow with visible progress, cancel or retry where appropriate, and no partial file reported as a completed PDF. A completed output SHALL correspond to the displayed validated snapshot.
  - Source: report/ReportPreviewScreen.kt; report/ProductPdfExport.kt; report/ProductPdfExportJob.kt; report/ProductPdfDestination.kt
  - Verification: WorkManager/SAF/FileProvider actual instrumentation, stale snapshot, cancel, revoked destination and process restart
  - Approval dependency: none.
- R33: The application SHALL distinguish an ordinary exported PDF from a separately verifiable evidence package. If evidence-package export is enabled after owner approval, it SHALL include the exact final PDF digest and a signed manifest binding the report revision, template revision, ordered eligible evidence IDs and relevant render/placement data; modification SHALL be detectable.
  - Source: report/ProductPdfExport.kt; report/ProductPdfExportJob.kt; watermark/PhotoSeal.kt; report/PhotoSealUi.kt
  - Verification: Independent verifier fixture; tampered PDF/manifest/asset; full vs derivative-only sharing; owner-approved threat model
  - Approval dependency: D04 D05 D08.
- R34: A final evidence-enabled report export SHALL account for every report photo, refuse a silent omission of pending, failed or corrupted required evidence, and identify any imported or legacy records according to their actual status. It SHALL preserve mandatory branding on each page.
  - Source: report/ProductPdfExport.kt; report/ReportPreviewCompiler.kt; report/data/PhotoRepository.kt; layout/DocumentFooter.kt
  - Verification: Source tamper and pending failure, page and ID coverage, old report regression, actual PDF open and footer
  - Approval dependency: D04 D05.

## Risks / Trade-offs

- Run a reproducible failing test before fixing each suspected defect; no runtime finding is considered confirmed by this planning document alone.
- Enforce legacy baseline, exact snapshot and data ownership; do not relax error checks to make a test pass.
- Separate CPU-intensive work from UI; inspect memory, failure and interruption cases using the shared QA matrix.
- Rollout / rollback: Preserve existing local PDF export for legacy records with honest integrity status. Disable optional proof sharing if not approved. Never replace completed output with a partial file.
- Open questions and migration rules: see decision register and technical design. No changes to production data or deployment in this package.
