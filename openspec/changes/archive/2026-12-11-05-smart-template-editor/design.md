# Design: 05-smart-template-editor

## Context

Four routes (quick, preset, block and canvas) expose different mental models. Users need direct visual personalization with safe layout constraints, and existing freeform defects must not regress. Source snapshot `dccdffc74191444cd7aad3d0ecacef72282622b0`; source-inferred risks require reproduction. See `01_EXISTING_APPLICATION_AUDIT/KNOWN_ISSUES.md` and `08_TECHNICAL_ARCHITECTURE/ARCHITECTURE_AND_DATA.md`.

## Goals / Non-Goals

**Goals:** One visual editing experience with context controls, draft/undo, supported semantic blocks, existing freeform path and isolated advanced settings. Preserve all locked baseline contracts and make the user-visible behavior directly testable.

**Non-Goals:** No vector editor, arbitrary animations, rich Word fidelity or advanced new layer/group/rotation features unless separate approved change.

## Decisions

Keep TemplateDocument as durable truth. Route simple editing through bounded semantic components; select actual preview regions by stable block/element ID. Use one editing transaction/history and autosave session across routes; apply/dismiss canvas edits explicitly and preserve existing revision conflict guard. Reproduce pointerInput key cancellation and equal-layer behavior; stabilize gesture keys, accumulate unsnapped delta and reorder deterministically. Keep sample preview read-only.

Alternatives: Property-only is easiest but cannot edit enough structure. Freeform-first is flexible but violates owner simplicity. Bounded contextual visual editor is selected with existing freeform optional, not a new full editor.

Dependencies: 01-stabilize-report-composition, 04-professional-template-catalog.

Approval gate: OWNER DECISION D02/D06: default bounded editor and existing freeform compatibility; no advanced scope expansion without explicit approval. These are proposals, not implementation authorization.

### Source impact and behavior contracts

- R21: The application SHALL make bounded, visual, context-specific personalization the default for editing a template: the user can select a visible title, logo, metadata section or photo layout and change relevant supported properties without needing coordinates or placeholder syntax.
  - Source: report/TemplateSelectionFlow.kt; report/CustomTemplateScreens.kt; report/CustomTemplateDraftPreview.kt
  - Verification: Compose hit-target tests for title/logo/gallery; usability trial; preview screenshot comparison
  - Approval dependency: D01 D02.
- R22: The application SHALL label Template Design Mode and Report Fill Mode clearly and SHALL persist edits to the correct entity. It SHALL NOT change a reusable template when entering report values or alter historical reports when saving a new template revision.
  - Source: report/TemplateSelectionFlow.kt; report/TemplateTryFillScreen.kt; report/data/ReportFieldValueCodec.kt; template/TemplateDocumentStore.kt
  - Verification: Template/report fill e2e; revision/hash assertions; stable field IDs
  - Approval dependency: none.
- R23: The application SHALL provide undo/redo for completed editor transactions and shall preserve a recoverable draft for supported edits, including canvas changes. It SHALL distinguish cancel, discard, and save; replacement of an existing draft SHALL require confirmation.
  - Source: report/TemplateDraftFile.kt; report/ReportHomeViewModel.kt; report/TemplateSelectionFlow.kt; report/CanvasEditorScreen.kt
  - Verification: Unit command history and persistence + process death instrumentation; revision conflict
  - Approval dependency: D02.
- R24: The existing advanced canvas SHALL support stable drag, resize, selection and layer order within supported elements, without changing document geometry during preview-only interaction. Advanced editing SHALL remain optional.
  - Source: report/CanvasEditorScreen.kt; docx/CanvasPage.kt; layout/LayoutPlan.kt
  - Verification: Compose real touch injection; slow/fast drag; layer overlap; preview immutable state; geometry bounds
  - Approval dependency: D02.
- R25: The editor SHALL let the user add supported automatic information and photo layout components by human-readable names without entering implementation tokens. Stable field identifiers SHALL be preserved across supported label edits.
  - Source: template/TemplateFormSchema.kt; template/CustomTemplateDocumentFactory.kt; report/CustomTemplateScreens.kt; report/data/ReportFieldValueCodec.kt
  - Verification: Compiler round-trip tests; label change; supported field and unsupported type handling
  - Approval dependency: D02.

## Risks / Trade-offs

- Run a reproducible failing test before fixing each suspected defect; no runtime finding is considered confirmed by this planning document alone.
- Enforce legacy baseline, exact snapshot and data ownership; do not relax error checks to make a test pass.
- Separate CPU-intensive work from UI; inspect memory, failure and interruption cases using the shared QA matrix.
- Rollout / rollback: Preserve old template JSON reader and bounded DOCX import. Keep original editor path behind an internal debug fallback until migration/tests/visual review are approved. No silent draft deletion.
- Open questions and migration rules: see decision register and technical design. No changes to production data or deployment in this package.
