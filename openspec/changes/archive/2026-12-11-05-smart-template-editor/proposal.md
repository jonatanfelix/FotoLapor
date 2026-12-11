# Proposal: 05-smart-template-editor

## Why

Four routes (quick, preset, block and canvas) expose different mental models. Users need direct visual personalization with safe layout constraints, and existing freeform defects must not regress.

## What Changes

- R21: Visual personalization default.
- R22: Separate design and fill.
- R23: Unified editing transaction and recovery.
- R24: Reliable existing canvas interaction.
- R25: Human-readable dynamic fields.

Scope: One visual editing experience with context controls, draft/undo, supported semantic blocks, existing freeform path and isolated advanced settings. No removal of existing features or destructive data change is authorized. Non-goals: No vector editor, arbitrary animations, rich Word fidelity or advanced new layer/group/rotation features unless separate approved change.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `template-editor`: R21, R22, R23, R24, R25.

## Impact

- Source: `report/TemplateSelectionFlow.kt`, `report/CustomTemplateScreens.kt`, `report/CustomTemplateDraftPreview.kt`, `report/CanvasEditorScreen.kt`, `report/TemplateDraftFile.kt`, `report/ReportHomeViewModel.kt`, `template/CustomTemplateDocumentFactory.kt`, `template/TemplateDocumentStore.kt`.
- Dependencies: 01-stabilize-report-composition, 04-professional-template-catalog
- Owner gate: OWNER DECISION D02/D06: default bounded editor and existing freeform compatibility; no advanced scope expansion without explicit approval.
- Problems: P15 P16 P17 P18; see audit register and trace matrix.
- Compatibility: preserve historical report/template and original-file contracts. No deployment.
- Success: all requirement scenarios and task evidence for this change pass on real Android emulators; unresolved owner decisions or baseline defects are explicit blockers.
