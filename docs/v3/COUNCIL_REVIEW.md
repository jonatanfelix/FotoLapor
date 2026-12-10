# FotoLapor V3 — Council Review

**Review type:** One integrated analysis using five lenses; not five independent agent reviews. Research agents independently inspected external references only.  
**Decision:** `EXPERIMENT REQUIRED` for schema/storage integration; `APPROVE DESIGN` for bounded product flow; no visual sign-off.

## Proposal

Use a single template revision to contain explicit typed FormSchema and presentation blocks referencing stable field IDs. Save Report values by Report ID and field ID. Generate report form, preview and PDF from the pinned revision; use the existing shared `LayoutPlan` and exporter. Add Quick Builder as default and bounded Advanced Builder with synthetic `Coba Isi`.

## Challenge → revision → re-evaluation

| Lens | Challenge | Revised decision / dissent |
|---|---|---|
| First Principles | A field must be collected once and shown once in the document; JSON/editor vocabulary is irrelevant to workers. | One field definition, referenced by one or more layout blocks; generate the form from that definition. Separate Report values from the shared template. Accepted. |
| Contrarian | Quick + Advanced can become two builders that drift or duplicate schema. | Both edit the same immutable revision model; Quick changes bounded settings and Advanced exposes supported structures only. No parallel models. Accepted, contingent on schema round-trip tests. |
| Risk Officer | A schema update can break old templates; a Room table can orphan values; current serializer is binary and version-gated. | Additive template schema version; retain old readers and fixtures. Room values table uses composite Report/field key and restricted Report FK. Design v8→v9 migration only for disposable fixtures; no default/user DB migration in this task. `EXPERIMENT REQUIRED` before integration. |
| Operator | Advanced editing, drag-only sorting and a technical form can overwhelm field workers. | Quick Builder default, one short stepper, plain-language labels, preview-led Advanced screen, explicit Move up/down actions, `Coba Isi` before saving. Accepted; real usability remains unverified. |
| Evidence Keeper | Existing screenshots/tests are historical and old audits contradict current live preview source. | Source confirms current rendered live preview; old “no live preview” finding is stale. Current focused JVM regression failed and was fixed; later user-visible V3 path has no current emulator proof. Historical tests remain historical. Accepted. |

## Dissent and unresolved questions

- It is not yet proven that a binary `TemplateDocument` serializer with another schema version is the best long-term schema store. JSON is easier to inspect/migrate, but would duplicate/rewrite the existing immutable revision store. Maintainability should be measured with compatibility fixtures before committing.
- A `ReportFieldValue` row with type-tagged canonical value text is simple, but a structured checklist/repeatable-row codec needs canonicalization, limits and malformed-value recovery rules. Do not treat it as ready until those are tested.
- A renderer `TokenBlock.ReportField(fieldId)` can reference a schema field, but the compiler must reject missing/duplicate/unused IDs deterministically and preserve current DOCX token behavior. This is a POC requirement.
- Layout limitations (table split/repeated headers, long text, 200% font scale) remain unverified for arbitrary dynamic fields. Existing built-in and DOCX results do not prove V3 parity.
- Final visual quality and field-worker learnability require owner review; no Council document can substitute for it.

## Decision boundary

The current V3 owner instruction authorizes safe isolated POC and implementation. This review does not authorize migrating the user's/default database, changing scope, switching PDF/CameraX engines, adding web runtimes, or claiming Gate 2/MVP/release readiness. V1 Gate 2 remains `IN_PROGRESS`; physical device remains deferred owner-approved.
