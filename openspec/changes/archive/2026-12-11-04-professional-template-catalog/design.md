# Design: 04-professional-template-catalog

## Context

The eight existing templates provide real business structures, but a consistent single text-and-table style can feel like a generic Word document. Improve visual composition, not just colors. Source snapshot `dccdffc74191444cd7aad3d0ecacef72282622b0`; source-inferred risks require reproduction. See `01_EXISTING_APPLICATION_AUDIT/KNOWN_ISSUES.md` and `08_TECHNICAL_ARCHITECTURE/ARCHITECTURE_AND_DATA.md`.

## Goals / Non-Goals

**Goals:** Eight built-ins, four distinctive design families, visual catalog, sample preview and document rendering tokens. Preserve all locked baseline contracts and make the user-visible behavior directly testable.

**Non-Goals:** No template marketplace, downloaded copyrighted assets, arbitrary industry expansion, full Canva clone or Word fidelity rewrite.

## Decisions

Retain eight template identities and pinned legacy definitions. Add new content revisions and, where necessary, versioned design token/layout profiles rather than overwrite a revision. Use Editorial, Comparison, Timeline and Structured Inspection families. Compose thumbnails from the same sample document renderer with tagged dummy data and licensed or synthetic images. Keep contain default for evidence.

Alternatives: Palette-only change insufficient; bounded new document components selected; full freeform built-in layouts or external HTML/PDF library would increase parity risk.

Dependencies: 01-stabilize-report-composition.

Approval gate: OWNER DECISION D01/D06: approve four actual rendered PDF art directions, scope of optional fields and new renderer revisions. These are proposals, not implementation authorization.

### Source impact and behavior contracts

- R17: The template library SHALL offer clear preview thumbnails of the actual template structure, grouped by purpose, with search and access to personal templates; the user SHALL be able to choose a built-in without entering an editor.
  - Source: report/TemplateSelectionFlow.kt; report/TemplateCatalogPreview.kt; report/BuiltInTemplates.kt
  - Verification: Compose gallery search/filter and preview tests; thumbnail vs generated sample PDF visual check
  - Approval dependency: D01.
- R18: New built-in revisions SHALL implement distinct photo-centric document structures appropriate to their purposes, with readable type, balanced spacing, visual hierarchy, print-safe accents and mandatory branding; style SHALL not be limited to recoloring the same generic layout.
  - Source: report/BuiltInTemplates.kt; report/ReportPreviewCompiler.kt; layout/DocumentDesignTokens.kt; layout/LayoutPlan.kt
  - Verification: Golden fixture PDFs for all eight; owner review 4 families; actual 100% zoom/print proof; pagination matrix
  - Approval dependency: D01 D06.
- R19: The library SHALL publish redesigned templates as new content revisions without replacing the definition or renderer semantics required by older reports. Existing custom entitlement, archived revisions and import behavior SHALL be preserved.
  - Source: report/BuiltInTemplates.kt; template/TemplateDocumentStore.kt; report/TemplateSelectionFlow.kt
  - Verification: BuiltInTemplatesTest, TemplateDocumentStoreTest, legacy/new report parity and entitlement instrumentation
  - Approval dependency: D06.
- R20: New template designs SHALL support mixed image orientation, optional field omission, caption wrapping, and continuation rules. Evidence images SHALL default to contain or an explicitly shown crop, with no stretching or loss of mandatory content.
  - Source: layout/LayoutPlan.kt; report/ReportPreviewCompiler.kt; docx/PhotoGridStyle.kt
  - Verification: 0/1/2/3/4/5/17 fixtures; long text, Unicode, mixed dimensions; actual PDF visual & content assertions
  - Approval dependency: D06.

## Risks / Trade-offs

- Run a reproducible failing test before fixing each suspected defect; no runtime finding is considered confirmed by this planning document alone.
- Enforce legacy baseline, exact snapshot and data ownership; do not relax error checks to make a test pass.
- Separate CPU-intensive work from UI; inspect memory, failure and interruption cases using the shared QA matrix.
- Rollout / rollback: Old revisions remain selectable by existing reports; new catalog versions can be disabled without deleting old content. Roll back by selecting old revision for new reports only.
- Open questions and migration rules: see decision register and technical design. No changes to production data or deployment in this package.
