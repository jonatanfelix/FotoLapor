# Proposal: 07-streamline-report-review-export

## Why

The report should be continuously ready to review; the current preview and export machinery is robust but many controls and evidence states can be clearer.

## What Changes

- R30: Continuously available report preview.
- R31: Simple photo review and organization.
- R32: Single clear export action.
- R33: Final document evidence status.
- R34: Export completeness and pending evidence.

Scope: Report preview, photo management, optional metadata, progress/export/share, stale/retry feedback, final evidence handoff. No removal of existing features or destructive data change is authorized. Non-goals: No new PDF engine, compulsory proof ZIP for ordinary recipients, cloud links, payment, PDF legal signature claims.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `report-composition`: R30.
- `photo-management`: R31.
- `pdf-export`: R32, R33, R34.

## Impact

- Source: `report/ReportPreviewScreen.kt`, `report/ReportPreviewCompiler.kt`, `report/ProductPdfExport.kt`, `report/ProductPdfExportJob.kt`, `report/ProductPdfDestination.kt`, `report/data/PhotoRepository.kt`, `report/ReportDeletion.kt`, `TemplatePagePreviewRenderer.kt`.
- Dependencies: 01-stabilize-report-composition, 03-seal-captured-evidence, 04-professional-template-catalog, 06-simplify-app-navigation
- Owner gate: OWNER DECISION D04/D05/D08: final evidence packaging and report change policy; baseline gates remain open.
- Problems: P11 P12 P22 P23; see audit register and trace matrix.
- Compatibility: preserve historical report/template and original-file contracts. No deployment.
- Success: all requirement scenarios and task evidence for this change pass on real Android emulators; unresolved owner decisions or baseline defects are explicit blockers.
