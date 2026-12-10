# FotoLapor V3 — Template Builder PRD

**Status:** Owner-authorized V3 scope; product baseline, not visual approval or release sign-off.  
**Basis:** Current V3 owner prompt, V1 `todo.txt`, current UX contract, BMAD PRD/architecture, and source audit in `CURRENT_STATE_AUDIT.md`.

## Problem and outcome

Workers should define what they need to collect, then reuse a report layout that presents the same information. They should not learn JSON, placeholders, IDs, or PDF coordinates. FotoLapor must turn a saved template into a report form, live report preview, and offline PDF while keeping the selected revision immutable.

## Scope

### In scope

- Template Library with **Template Bawaan** and **Template Saya**; preview before use; use, duplicate/edit, create new.
- Quick Builder as the default path: job type/starter, template/document name, required information, photo groups, checklist/findings as supported, document preset, preview, try-fill, save.
- Advanced Builder using the same schema: sections, custom fields, text, photos/grid, checklist, table, reorder, preview, validate, save revision.
- Synthetic `Coba Isi` isolated from persisted Report, Photos, and user data.
- Template revisions remain immutable and report pins remain stable.
- Free stores at most three selectable custom template identities; editing an existing identity creates another revision without consuming a slot. A fourth identity is rejected without losing the draft.
- Offline operation and system-owned `Generated with FotoLapor` footer on every exported page.
- Existing Project→Report→Photo model, CameraX, bounded DOCX importer, PDF engine, and `LayoutPlan` remain intact.

### Out of scope for this phase

- DOCX compatibility expansion; retain the existing bounded importer as a separate route.
- Payment/Pro entitlement, cloud sync, login, AI/LLM, arbitrary scripts/formulas, freeform canvas coordinates, full Word/Canva editor, new PDF engine, destructive database changes, release readiness.
- Signature, conditional fields, dependent fields, and calculated values until explicit implementation story and validation exist.

## User outcomes

1. Build a usable template without technical terminology.
2. Preview the document before saving or creating a real report.
3. Add an information field once; it appears in both the Report form and document output.
4. Reuse a template across projects/reports without changing historical reports.
5. Test a template with synthetic values without creating persistent data.
6. Keep working offline and export through the current product renderer.

## Logical contract

`TemplateRevision = FormSchema + DocumentLayoutSchema + StyleTokens + schemaVersion + contentHash`.

- `FormSchema` contains stable field IDs, typed field definitions, required flags, defaults/options and bounded validation.
- `DocumentLayoutSchema` contains ordered sections/blocks and may reference a field by stable ID. It does not duplicate the field definition.
- `ReportFieldValues` belong to one Report and are validated against that report’s pinned template revision.
- Preview and PDF use the same compiled `LayoutPlan` and resolved values.
- Template edit creates a new immutable revision. Report A on revision 1 must continue using revision 1 after the library advances to revision 2.

## Field rollout

- Vertical slice: short text with stable `fieldId`, required validation, generated form input, persistence, preview/PDF mapping.
- P0 after the vertical slice: long text, number, date, single choice, checklist, boolean.
- P1: multiple choice, repeatable row, photo category, structured observation.
- P2 / deferred: conditional visibility and calculations, only through a deterministic allow-listed rule model. No executable user expressions.

Changing a field label retains its ID and values. Changing type requires explicit conversion or a new field ID; no silent coercion. Removing a field affects only a new revision; historical reports continue rendering from their pinned revision.

## Acceptance criteria

### TB-01 — create/edit/save
- A user can start blank or duplicate a built-in template, name it, and save a valid custom template.
- Invalid schema or failed persistence never displays success.
- Saving a new revision preserves the previous immutable revision and content hash.

### TB-02 — shared field
- A stable-ID short-text field added in the builder produces an input in report-fill mode.
- A value entered for a Report appears in the layout and exported product PDF.
- Value storage is report-scoped; other Reports and template design state remain unchanged.

### TB-03 — live preview and try-fill
- Changing a field label, order, or layout property updates the preview before save.
- `Coba Isi` shows synthetic local values and a document preview; it creates no Room Report/Photo rows and writes no user data.

### TB-04 — revision integrity
- Edit to revision 2 does not mutate revision 1.
- Reports pinned to each revision render their own definition/hash/field values after restart.

### TB-05 — limit and failure states
- Three saved custom identities are selectable; a fourth save is rejected safely.
- Editing one identity does not consume another slot.
- Cancel, invalid input, storage failure, or process restart does not silently discard a saved revision or claim unsaved data as saved.

### TB-06 — PDF and privacy invariants
- Existing `LayoutPlan`/PDF engine render the fields; exact mandatory footer stays on every page.
- Original photo bytes are unchanged.
- No internet, AI, login, or cloud dependency is introduced.

## Evidence policy

A source class or unit test alone does not make a user-visible feature complete. Required proof includes build + focused tests, isolated API36 runtime interaction, actual PDF opened/rendered and inspected, persistence/revision checks, and screenshot evidence for visual behavior. Owner visual approval and physical-device verification are separate statuses.
