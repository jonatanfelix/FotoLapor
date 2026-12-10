# Proposal: 01-stabilize-report-composition

## Why

Photo allocation, geometry checks and palette caching can disagree between canvas, preview and export. Fix these correctness risks before producing more templates.

## What Changes

- R01: Palette isolation.
- R02: Explicit photo allocation.
- R03: Shared geometry validation.
- R04: Deterministic continuation and parity.

Scope: Canvas/photo allocation, cache identity, layout validation, coverage and deterministic preview/export geometry. No removal of existing features or destructive data change is authorized. Non-goals: No new PDF engine, no editor rewrite, no new entitlement rules.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `report-composition`: R01, R02, R03, R04.

## Impact

- Source: `layout/LayoutPlan.kt`, `layout/LayoutCanvasStyles.kt`, `docx/PhotoFlowMapping.kt`, `report/ReportPreviewCompiler.kt`, `report/ProductPdfExport.kt`, `report/CanvasEditorScreen.kt`, `template/TemplateDocumentStore.kt`.
- Dependencies: Baseline verification only.
- Owner gate: APPROVAL: defect reproduction and compatibility strategy; no unapproved changes to historical visuals.
- Problems: P01 P02 P03 P04; see audit register and trace matrix.
- Compatibility: preserve historical report/template and original-file contracts. No deployment.
- Success: all requirement scenarios and task evidence for this change pass on real Android emulators; unresolved owner decisions or baseline defects are explicit blockers.
