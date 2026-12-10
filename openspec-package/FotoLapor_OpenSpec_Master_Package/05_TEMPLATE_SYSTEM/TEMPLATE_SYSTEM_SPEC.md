# Template system specification — photo-led professional report

## Chosen structure and visual catalog

Eight existing built-in IDs remain. New revisions only after D01/D06. Template design is different from watermark preset: template controls document composition; watermark controls captured image overlay. User chooses real example page before entering data. Sample thumbs derive from actual same renderer once implemented; mockup SVG is art direction only. No downloaded art assets or Word-style default.

| Existing built-in | New proposed family | Document layout (first / continuation) | Requiredness |
|---|---|---|---|
| builtin.general | Editorial | strong title, compact identity, hero + gallery; continuation simple section header and consistent photo grid | preserve existing summary fields; optional hide |
| builtin.progress | Timeline | compact project/date and progress summary, chronologically grouped photos with captions; repeat timeline | existing area/capaian/kendala/rencana, do not invent progress percentage |
| builtin.ac | Comparison | service identity, before-after paired evidence, diagnosis/action/result blocks; repeat pair/process section | existing required ac-keluhan/ac-tindakan/ac-hasil until D07 |
| builtin.cleaning | Comparison | before/after categories with explicit pair where applicable; maintain unmatched status | no implied pair just by order; preserve existing values |
| builtin.maintenance | Structured record | asset facts, condition photos and action notes; continuation photo blocks | use existing fields |
| builtin.installation | Timeline/steps | device/location then stage photo evidence, handover notes; no fabricated acceptance signature | preserve existing |
| builtin.inspection | Structured inspection | checklist, findings rows with evidence IDs, photo gallery, severity text | existing checklist/repeatable fields |
| builtin.sales | Editorial visit | visit identity, concise purpose/outcome, gallery, follow-up | preserve existing fields |

## Design guidelines in physical points

A4 default (existing 595×842pt approximate), portrait and existing landscape options; use existing margins 36/36/36/42pt unless new approved revision, 1pt=1/72in. Header first page: display 26–34pt, kicker 8–10pt, body 10.5–12pt, captions 9.5–11pt; continuation header 12–16pt. One restrained accent, sufficient contrast on white, sparse hairlines, no dense boxed grid unless genuinely tabular. Photo occupies meaningful area, default contain, maintain ratio. Cover optional only when chosen; short reports not forced cover. Footer always `Generated with FotoLapor`, page number if template policy, no collision. Branding is small and cannot be removed. No tiny illegible proof hash printed on images; optional short reference plus detail proof. Actual dimensions and text wrap measured by shared renderer.

## Semantic template data contract

Use existing `TemplateDocument`, `TemplateBodyBlock`, `TemplateFieldDefinition`, `CanvasPage` model and versioned store. Stable template ID, contentRevision, schemaVersion, definition SHA; immutable old revisions. New visual profile/renderer policy must be versioned if needed, never alter old definitions. Components: Header/Logo, title, metadata section, paragraph, repeatable table/checklist, photo flow/grid/list/hero/timeline/pair, footer, existing fixed canvas. Field `fieldId` stable; label editable, supported types short/long text, date, options/checklist, repeatable rows. Requiredness follows actual template contract; optional empty values collapse if safe. No arbitrary field conversion without migration. Report owns field values; no template data mutation. Built-in duplicating counts as new custom identity. Free 3 selectable custom identities; draft not deleted on limit, archive/revision behavior as existing.

## Layout behavior

Allocate eligible photos by report ID, stable photo ID, category and deterministic order. For fixed canvas, assign exactly to named frames; if more photos than slots, policy is explicit continuation/appendix or blocked until assigned (D06). Do not silently drop or double place. Existing `allowRepeat` only permits explicit repeats, counted separately. Flow grid 1/2/3/4 supported according to actual existing constraints; proposed 6-photo grid if approved and legible (do not promise unsupported count). For simple fixed 4-photo layout, 5 photos → 2 pages and 17 → 5 pages excluding cover/variable text. Page counts for real layouts determined by measured header, text and page rules, not arbitrary formula. Long required text flows/continues rather than truncating, optional section omitted when empty; unsupported overflow gives actionable error. Pair matching via stable `pairId`; unmatched clearly shown, no fabricated pairing. Photo portrait/landscape honored, no stretching. Evidence derivative policy in EVIDENCE_PROTOCOL. `LayoutPlan` shared by preview/PDF; compare actual placement manifest and raster.

## Visual artifacts

`VISUAL_TEMPLATE_SAMPLES/` contains editable A4 SVG first and continuation pages with synthetic worksite illustrations and plausible dummy data. Examples cover distinct art directions, landscape/portrait slots, long/empty optional fields, incomplete last page. They are art direction proposals, not exported PDFs or actual screenshots. Use the existing licensed repo fixtures with attribution to render actual PDF after implementation. Owner D01 must approve real PDF quality and D06 approve new layout semantics. Catalog and editor must show what the engine can actually render; no fake previews.
