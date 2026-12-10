# Proposal: 04-professional-template-catalog

## Why

The eight existing templates provide real business structures, but a consistent single text-and-table style can feel like a generic Word document. Improve visual composition, not just colors.

## What Changes

- R17: Visual template discovery.
- R18: Professional document families.
- R19: Revisions for redesigned templates.
- R20: Adaptable photo layout and optional fields.

Scope: Eight built-ins, four distinctive design families, visual catalog, sample preview and document rendering tokens. No removal of existing features or destructive data change is authorized. Non-goals: No template marketplace, downloaded copyrighted assets, arbitrary industry expansion, full Canva clone or Word fidelity rewrite.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `template-management`: R17, R19.
- `report-composition`: R18, R20.

## Impact

- Source: `report/BuiltInTemplates.kt`, `report/ReportPreviewCompiler.kt`, `layout/DocumentDesignTokens.kt`, `layout/LayoutCanvasStyles.kt`, `layout/DocumentFooter.kt`, `report/TemplateCatalogPreview.kt`, `report/TemplateSelectionFlow.kt`.
- Dependencies: 01-stabilize-report-composition
- Owner gate: OWNER DECISION D01/D06: approve four actual rendered PDF art directions, scope of optional fields and new renderer revisions.
- Problems: P13 P14 P03; see audit register and trace matrix.
- Compatibility: preserve historical report/template and original-file contracts. No deployment.
- Success: all requirement scenarios and task evidence for this change pass on real Android emulators; unresolved owner decisions or baseline defects are explicit blockers.
