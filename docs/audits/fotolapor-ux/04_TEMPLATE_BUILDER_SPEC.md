# FotoLapor — In-App Template Builder Specification

**Status:** proposal only. This document does not implement or approve a schema migration. `todo.txt` remains unchanged. The specification separates **Template Design Mode** from **Report Fill Mode** and keeps the current DOCX importer/PDF engine outside the redesign.

## 1. Audit baseline

Current product editor in `CustomTemplateScreens.kt:193-349` can edit template name, A4 orientation, photos per page, 10 block kinds, content/field labels, optional logo, order, and save/reopen/reuse. The card titled `Pratinjau susunan blok` is a textual block list, not a rendered page. `CustomTemplateDocumentFactory.kt:14-25,53-149` maps its blocks into the existing `TemplateDocument`; supported scalar tokens are only `PETUGAS`, `TANGGAL`, `LOKASI`, `JUDUL`, `CATATAN`, and its `TABLE` currently creates one row/two cells. `TemplateCatalogPreview` renders a real sample page, but it is separate from editor state.

The baseline screen-level editor has API36 evidence for the bounded Screen H controls and pagination. The gap here is the owner-requested live visual edit experience and user-specific field model, not a claim that the existing editor is entirely nonfunctional.

## 2. Product contract

### Template Design Mode

Edits reusable document structure: starter design, title/section labels, blocks, ordering, photo layout, field definitions, logo, and company footer. A save creates a new immutable template content revision. It must not mutate data in any existing Report.

### Report Fill Mode

Edits values for exactly one Report: Project context, title/date/staff/location when required, user-defined fields, report notes, photos, captions/categories/order/placement. It must not mutate the source Template definition.

The shared template can be used repeatedly across Projects. A Report pins the selected template ID/schema/revision/hash. Footer `Generated with FotoLapor` stays outside user control.

## 3. Proposed user flow

1. **Choose a starting point:** select one of the existing built-ins or a blank/simple starter. Show purpose and a sample page before entry.
2. **See the document:** show a portrait/landscape page preview with clearly labeled sample data; page selector appears when pagination requires more than one page.
3. **Select a component:** tapping a preview component selects it and highlights its corresponding item in the accessible block list. The block list is the authoritative keyboard/TalkBack route; selection never requires canvas-only gestures.
4. **Edit properties:** edit the selected block in a bounded form/bottom sheet: text, field, category map, columns, photo count, logo, or simple table. Apply or cancel has a clear outcome.
5. **Add/reorder:** add a supported block from a menu; use labeled Move up/Move down actions (drag may be supplementary, never the only control).
6. **Review:** live preview recalculates the same `LayoutPlan` used by report preview/export. The UI labels sample values as examples and shows page count.
7. **Save:** validate, name the template, enforce the Free maximum of three custom templates, and save a new immutable revision. Do not auto-delete any existing template.
8. **Use later:** library preview → `Gunakan template` → Report fill form. Editing the template source is a separate action.

## 4. Block catalog

| Block | Proposed behavior | Current baseline |
|---|---|---|
| Header / Title | Document title and optional subtitle; style token, not arbitrary x/y. | `HEADER` exists. |
| Logo | User-selected local logo with bounded image size/aspect ratio; preserve file in template revision. | `LOGO` exists. |
| Text | Static explanatory paragraph. | `TEXT` exists. |
| Project Info | Displays selected Project fields only if the Project model is approved; no implicit online lookup. | Not implemented; depends on Project scope. |
| Staff Info / Date / Location | Show selected template fields and values; GPS is not requested by a template field alone. | Uses fixed scalar tokens. |
| Field | Defines a stable field key, label, value type, required/optional rule, and optional choices. | Current field references fixed token names; arbitrary report field persistence is absent. |
| Photo List / Grid | Category mapping, grid columns 1–4, caption visibility, orientation-safe fit/crop, pagination. | `PHOTO_LIST`/`PHOTO_GRID` exist; repeated flow is tested for bounded cases. |
| Before / After | Deterministic BEFORE/AFTER categories selected by user; never infer category from image content. | No dedicated visual block; AC template has category mapping. |
| Notes | Report-level or per-photo notes, explicitly distinguished in design. | `NOTES` exists for report notes. |
| Checklist | Ordered label + checked/unchecked value entered in the Report; deterministic rendering, no AI. | Not a current block. |
| Table | Simple rows/columns with fixed widths and page-break behavior. | Current factory emits a single label/value row; richer tables are a proposed extension. |
| Signature | Static signature line or local drawn mark only if separately approved; do not imply legal e-signature. | `SIGNATURE` currently emits a text line. |
| Company footer | User-controlled business footer text/logo. | `COMPANY_FOOTER` exists. |
| FotoLapor branding | Fixed footer outside template blocks on each PDF page. | Already enforced by PDF renderer; never appears as editable block. |

## 5. Field model proposal and open scope

The current `ReportEntity` has fixed `title`, `jobDate`, `staffName`, `locationText`, and `notes`. The new builder requires the form to follow the selected template. A minimal typed definition would be:

```text
TemplateFieldDefinition
  fieldId: stable ID within a template lineage
  label: user-visible label
  type: SHORT_TEXT | MULTILINE_TEXT | DATE | SINGLE_CHOICE | CHECKLIST_ITEM
  required: Boolean
  options: list, only for supported choices

ReportFieldValue
  reportId + fieldId + typed/local value
```

This is a **schema proposal**, not current implementation. Use stable `fieldId`s across revisions when meaning stays the same; a label change alone must not lose data. Template switch must map values by stable ID and ask about unmapped values rather than deleting them silently. A new field table versus versioned JSON must be decided during architecture review and migrated non-destructively. Existing fixed fields should be mapped/retained for old reports.

Requiredness is per field definition. An optional field left empty must not block report creation/export; warnings may explain a missing required field or unmapped photo. The current fixed `createDraft` requirement for non-empty `staffName` and fixed form are known gaps relative to `todo.txt:365-375` and onboarding copy.

## 6. Layout, preview, and pagination contract

- Use one canonical versioned block definition and one `LayoutPlan` builder for editor preview, catalog preview, Report preview, and PDF.
- Editor preview uses sample values/fixtures; it never writes a user Report or photo row.
- Recalculate only the affected preview state on a block/field edit; all rendering remains off main thread where current renderer requires it.
- Show one representative page at a time, with previous/next/page count and zoom; do not render a full multipage document into one huge view.
- Reserve a system footer band before layout. The FotoLapor footer is rendered independently after template content and cannot be hidden/overlapped by a block.
- Keep photo aspect ratio and selected `PhotoPlacementV1`; no stretched images. Test portrait/landscape, 1/2/4-column grids, captions, long text, tables, and a page break immediately before/after repeatable photo sections.
- Unknown block schema/version or unsupported field type fails with a clear message. No silent block dropping.

## 7. Template preview content

Preview sample values should be realistic but unmistakably non-user data, e.g. “Lokasi contoh”, “Petugas contoh”, `2025-01-01`, “Foto contoh 01”. A visible label states `Data contoh — tidak disimpan sebagai laporan`. Sample photos should be synthetic/CC0 local fixtures with portrait and landscape orientations; do not use a user's webcam/gallery photo.

Show only operator-facing details by default: purpose, document sections, photo placement, page count, mandatory footer. Hide schema/revision/hash IDs from normal users; retain them in diagnostics.

## 8. Data, versioning, and deletion rules

- Save uses the existing immutable revision/hash principle; editor edits create a new revision rather than overwrite.
- Reports and export snapshots continue to reference their pinned revisions; template rename/hide/delete cannot invalidate old report preview/export.
- Custom template save limit remains at most three stored custom templates, without a photo/report/PDF quota.
- Template deletion is explicit. Hiding a template only removes it from new selection; a later cleanup operation must retain revisions referenced by Reports/ExportJobs.
- Changing a Report's template is separate from editing a Template. A compatibility preview must preserve photos/order/captions/placement and list missing/incompatible fields/categories before confirmation.

## 9. Accessibility and learnability

- Minimum 48dp target for every interactive control; meaningful semantics for blocks, add/remove/reorder, preview page, save, and errors.
- All operations available without drag; keep move-up/down and property form.
- At 200% font scale, editor remains vertically scrollable, Save/Cancel accessible, preview can be opened without losing edits.
- Error messages name the block/field and safe corrective action; no raw template JSON/hash in normal copy.
- Separate labels and save actions make the distinction explicit: `Mengubah desain template` versus `Mengisi laporan`.

## 10. Acceptance criteria for owner review

1. A template can be previewed with sample content before saving or using it.
2. Editing a block updates the preview before Save and uses the same geometry/page-break rules as PDF.
3. Adding/removing/reordering blocks and changing page/photo layout persists as a new revision and survives close/reopen.
4. Required report fields are derived from the selected template; optional fields may remain blank.
5. Fill values are saved per Report and never leak into a reusable template.
6. Template changes do not change an older Report's pinned preview/PDF.
7. A compatible template switch shows a candidate preview and preserves data; an incompatible switch gives a precise reason and does not mutate the Report.
8. The three-custom-template Free limit is enforced without deleting stored templates or reports.
9. Built-in and custom samples are clearly example-only; no private device photos enter preview fixtures.
10. Fixed FotoLapor PDF branding remains visible on all pages and cannot be edited/removed by any block.