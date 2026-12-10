# Design: 01-stabilize-report-composition

## Context

Photo allocation, geometry checks and palette caching can disagree between canvas, preview and export. Fix these correctness risks before producing more templates. Source snapshot `dccdffc74191444cd7aad3d0ecacef72282622b0`; source-inferred risks require reproduction. See `01_EXISTING_APPLICATION_AUDIT/KNOWN_ISSUES.md` and `08_TECHNICAL_ARCHITECTURE/ARCHITECTURE_AND_DATA.md`.

## Goals / Non-Goals

**Goals:** Canvas/photo allocation, cache identity, layout validation, coverage and deterministic preview/export geometry. Preserve all locked baseline contracts and make the user-visible behavior directly testable.

**Non-Goals:** No new PDF engine, no editor rewrite, no new entitlement rules.

## Decisions

Use an explicit allocation pass by stable photo ID, category and placement intent before layout. Preserve all existing flow layouts. Share document geometry validation. Replace the incomplete Paint cache key with the complete immutable style identity and avoid mutable shared paint across concurrent render calls. Make render policy versioned where behavior differs; do not silently change old revisions.

Alternatives: Minimal isolated patches are cheap but can leave divergent validators. Moderate shared geometry/allocation is selected. New renderer or WebView migration adds duplicate layout truth and is rejected absent evidence.

Dependencies: None beyond baseline verification..

Approval gate: APPROVAL: defect reproduction and compatibility strategy; no unapproved changes to historical visuals. These are proposals, not implementation authorization.

### Source impact and behavior contracts

- R01: A rendered template SHALL use its selected palette independent of other templates rendered earlier or concurrently.
  - Source: layout/LayoutCanvasStyles.kt; layout/DocumentDesignTokens.kt
  - Verification: JVM token/identity + instrumented pixel sampling on actual Canvas; alternating and concurrent order
  - Approval dependency: none.
- R02: The application SHALL assign each eligible photo by stable identity, category and explicit repeat policy. A photo SHALL appear exactly once unless a defined intentional repeat rule applies; unallocated photos SHALL be clearly surfaced and never silently discarded.
  - Source: docx/PhotoFlowMapping.kt; layout/LayoutPlan.kt; report/ReportPreviewCompiler.kt
  - Verification: JVM allocation fixtures plus instrumented PDF unique ID fixture; order and category assertions
  - Approval dependency: D06.
- R03: The application SHALL apply consistent page, margin, reserved footer and text-fit constraints when editing, saving, previewing and exporting a template. Intentional overlap of background or decoration is permitted; obstructive content overlap SHALL be rejected or explicitly resolved.
  - Source: report/CanvasEditorScreen.kt; template/TemplateDocumentStore.kt; layout/LayoutPlan.kt; layout/LayoutCanvasStyles.kt
  - Verification: Boundary tests across portrait/landscape; long strings; intentional/obstructive overlap; preview and PDF assertions
  - Approval dependency: none.
- R04: The application SHALL use one version-aware layout contract for preview and export, include every eligible photo and preserve the pinned historical template behavior unless an explicitly approved correction is applied.
  - Source: layout/LayoutPlan.kt; report/ReportPreviewCompiler.kt; TemplatePagePreviewRenderer.kt; pdf/PdfExport.kt
  - Verification: Unit layout golden manifest; emulator PDF raster comparison; old version fixtures; no byte-identical promise for PDF metadata
  - Approval dependency: none.

## Risks / Trade-offs

- Run a reproducible failing test before fixing each suspected defect; no runtime finding is considered confirmed by this planning document alone.
- Enforce legacy baseline, exact snapshot and data ownership; do not relax error checks to make a test pass.
- Separate CPU-intensive work from UI; inspect memory, failure and interruption cases using the shared QA matrix.
- Rollout / rollback: Run old and new fixtures against pinned renderer policies. Preserve old definitions and render semantics except explicit owner-approved bug corrections. Revert the feature branch before release if gates fail; never downgrade a live Room schema.
- Open questions and migration rules: see decision register and technical design. No changes to production data or deployment in this package.
