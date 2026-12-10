# ADR V3-T01 — Template form schema, report values, and presentation

**Status:** Accepted for isolated V3 POC and additive implementation; production rollout remains unapproved.  
**Context date:** 30 Oct 2026.  
**Supersedes:** none; supplements the existing template-revision and `LayoutPlan` contracts.

## Decision

Use a **hybrid** model:

1. Form definitions and ordered presentation blocks live together in each immutable `TemplateDocument` revision file. Form definitions are explicit; presentation blocks reference `fieldId`. The document/store remains the sole pinned template definition and existing content hash covers both form and layout.
2. Persist typed per-report values in a Room child table keyed by `(reportId, fieldId)`, with a `valueType` tag and validated canonical `valueText`. The table references `reports.id` using `ON DELETE RESTRICT`. Report values never modify the template file.
3. Build the report form from the report’s pinned definition; compile the same values + photos + definition into the existing `LayoutPlan`, used by Compose preview and the current `PdfDocument` exporter. Branding footer remains renderer-owned.
4. Introduce a versioned `TokenBlock.ReportField(fieldId)` for layout references. Existing DOCX scalar token parser and supported profile remain unchanged.

The initial vertical slice implements stable short-text field create/edit, required validation, persistence, preview and PDF mapping. Other owner-required P0 field kinds follow after that slice’s compatibility and export contract is proven.

## Alternatives considered

| Option | Benefits | Costs / risks | Decision |
|---|---|---|---|
| A. Room relational TemplateDefinition/Revision/Field/Layout tables and ReportFieldValues | Queryable structure, explicit FKs, typed schema and values. | Duplicates the existing immutable file-backed revision store and report pin/hash path; schema rollout and synchronization become multi-store transactions; many new tables without query need. | Reject for current scope. Revisit only if product queries require it. |
| B. Versioned JSON for both template and report values | Human-readable; easy to inspect and validate; flexible schema. | Current store is a bounded checksummed binary record with revisions; replacing it adds serializer/dependency and migration work, risks existing revision readers, and duplicates document assets/pinning. Report-value JSON needs canonical parsing and validation. | Reject as storage rewrite; JSON may remain an interchange/debug format only. |
| C. Existing file-backed immutable revision + Room typed value rows | Reuses current hash-pinned store for all template data; Room enforces report ownership and transactional value updates; minimal new DB shape. | Template schema is not SQL-queryable; custom binary format needs a schema-version extension and compatibility fixtures; file and Room writes are not one atomic transaction. | Select for POC/vertical slice; add explicit save/recovery steps and test each boundary. |

## Schema invariants

- `TemplateFieldDefinition(fieldId, type, label, required, options, validation)` is declared once; blocks reference it by stable `fieldId`.
- `fieldId` is immutable across label/order edits. New meaning gets a new ID.
- A revision cannot be saved if IDs duplicate, a block references a missing field, a required value has incompatible type, options are invalid, or unsupported field types appear.
- `ReportFieldValue` is validated against the Report’s pinned template revision/hash before mutation or rendering.
- Values are scoped to Report ID; no global/template value state.
- Existing reports with no dynamic fields have no rows and remain valid.
- Editing/removing a field in a later revision cannot rewrite old values or definitions.
- Type change: explicit conversion only if a tested converter exists; otherwise create a new field identity or require user confirmation and preserve old data.

## Hash and file compatibility

- Add a new `TemplateDocument` form/layout schema version; serialize fields only for that version and keep earlier-version readers unchanged.
- Canonical `contentSha256` includes definitions and block references. Loading a pinned older revision must continue returning its historical bytes/model/hash.
- DOCX imports remain in their supported prior schema and cannot contain `ReportField` blocks. Do not widen DOCX tokens as a side effect.
- Save failure must leave the prior revision and selectable identity intact; the temporary record is cleaned safely without deleting prior revisions.

## POC exit checks

1. Serialize/load a new form field and layout reference with exact field ID/type/label/required/options.
2. Load old binary template fixtures at every supported schema version.
3. Reject duplicate IDs, unknown block references, type mismatch, malformed value and schema-version corruption.
4. Save revision 1, edit to revision 2, and verify both revision hashes and content survive reopen.
5. Persist short-text value in a disposable Room v9 fixture, validate by pinned revision, compile layout, render through the product exporter and open/read the PDF.
6. Verify exact footer and unchanged fixture photo hashes, no internet, no default/user database use.

## Risks / limits

No template schema migration, Room v9 migration, or user database has been run yet. This ADR selects an engineering direction for isolated work, not a user-data rollout. Binary schema complexity and Room/file dual-store failure recovery remain the main unresolved technical risks. V1 Gate 2 remains `IN_PROGRESS`.

## Addendum — multiple-choice field capability in TemplateDocument schema 9

**Status:** Selected for isolated V3 implementation and compatibility testing; not a production rollout or owner visual approval.

### Context

The V3 PRD lists generic multiple-choice as P1. The current `CHECKLIST` already supports multiple checkbox selections, but represents an inspection list; the missing capability is a separately named, authorable answer field. The implementation will keep its stable field identity and option IDs distinct as `MULTIPLE_CHOICE`, while reusing the existing canonical selected-ID encoding, checkbox interaction, label-order display, shared LayoutPlan and PDF renderer. This avoids a second persistence format or a new Room table.

### Decision

- Add `MULTIPLE_CHOICE` as a new `ReportFieldType`.
- Set `TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION = 9`; normalize documents containing this type to schema 9 and reject it in older schema/source contracts.
- Preserve the binary field record shape: the type is already serialized as a bounded UTF-8 enum-name string. Schema 9 adds a capability, not a new payload field. Existing schema 1–8 records retain their existing layout and must continue loading.
- Current readers accept schema 9 only after the capability is implemented; an older app still rejects schema 9 explicitly via its existing maximum-version check. This is safer than storing a new enum string in schema 8, where old readers would misclassify the record as corrupt.
- Room remains v9; no database migration is required. Report rows continue pinning immutable revision/hash. The existing three-custom-template identity limit, Project/Report relationships, photos and PDF exporter are unchanged.

### Council review

- **First Principles:** a generic “Pilih beberapa” answer and an inspection “Checklist” use the same low-level checkbox/value mechanics but have different author intent. Keep one shared mechanics path and a distinct type/label rather than duplicating the codec or inventing a second UI.
- **Contrarian:** the new type is behaviorally adjacent to `CHECKLIST`; if tests show no user-facing distinction, do not add redundant renderer behavior. The distinct ID exists only because the owner-authored V3 PRD explicitly lists `MULTIPLE_CHOICE`.
- **Risk Officer:** schema 9 gates the type; schema-8 files and revisions must remain readable, no Room migration or destructive data change occurs, and choice IDs remain report-scoped.
- **Operator:** Quick Builder uses simple “Pilih beberapa” language; Report entry uses checkboxes and displays selected labels in template option order.
- **Evidence Keeper:** decision is provisional until red/green codec/schema/report/PDF tests pass. A passing one-page no-photo flow does not establish visual quality, all revisions after process restart, or V3 completion.

### Required proof

1. Codec canonicalizes selected stable IDs, rejects unknown IDs, and displays labels in template order.
2. Quick Builder creates the field with stable option IDs and emits schema 9.
3. Immutable schema-9 revision round-trips; existing schema-8 fixture remains readable and unchanged.
4. Report creation accepts and pins schema 9 without Room schema change.
5. API36 user flow selects multiple options, persists, previews, exports through the existing product PDF, opens the PDF, and verifies the mandatory footer.

No code or test result is implied by this ADR addendum alone.
## Verification addendum — MULTIPLE_CHOICE schema 9 — API36 — 2026-10-31

- Required codec, Quick Builder compiler, form validation, schema-8/schema-9 store, Report creation, selection/persistence, preview and product-PDF checks passed in the bounded evidence listed at `test-results/v3/multiple-choice-schema-20261031/README.md`.
- The schema-8 revision fixture loaded with its original field definition; the new multiple-choice revision normalized and reopened as schema 9. The existing Room database version remains v9; no migration occurred.
- Council reassessment: shared checkbox/value mechanics were sufficient; no separate storage format or renderer was justified. The one-page no-photo PDF is functionally verified but visibly sparse; visual quality and owner approval remain open.
- This does not prove broader revision restart behavior, multipage/photo parity, all-template compatibility, Gate 2 closure or full V3/MVP.
