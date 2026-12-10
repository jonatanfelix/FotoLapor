# FotoLapor — UX Redesign Proposal

**Status:** proposal for owner review only. No screen, route, source, test, or product requirement was changed. Settings redesign is explicitly out of scope absent a confirmed defect.

## 1. Product experience

The owner’s target is **SEE IT → CUSTOMIZE IT → FILL IT → EXPORT IT**:

- **See it:** choose a template after viewing a labeled sample document.
- **Customize it:** edit reusable template design in a separate mode.
- **Fill it:** create one Report in a Project and enter only the selected template’s fields.
- **Export it:** preview the actual Report and create/share PDF with fixed FotoLapor footer.

Current code already supports several parts—template preview, report form, report detail, camera, template block controls, preview and PDF—but does not implement Project grouping or rendered live Builder preview. The proposal should preserve those working flows and address the confirmed/partial gaps in `01_AUDIT_REPORT.md`.

## 2. Proposed screen-by-screen behavior

| Screen | Proposed user purpose and primary action | Audit grounding / guardrail |
|---|---|---|
| Onboarding | Explain “buat laporan, ambil foto, ekspor PDF”; one primary `Mulai`, no long tutorial. | Current onboarding exists; current copy calls staff optional while report creation rejects blank staff. Align only after field-requiredness decision. |
| Home / Project list | Resume last Project, create/select Project, show recent reports within context. `Buat laporan` on active Project. | Project hierarchy is absent in current canonical requirements and code; this is a product delta needing owner decision before schema work. |
| Create Project | Minimal name; optional location/customer/reference; explain it groups reports and does not own templates/photos. | Do not add unnecessary required fields or per-Project template configuration. Never create silently. |
| Project detail | Project identity, report list with template/date/status, `Buat laporan`, `Lanjutkan` for existing reports. | No existing Project screen/model. Archive-first; never cascade-delete children. |
| Template library | Search/filter by task category; cards show purpose, representative sample, page/layout summary; custom and built-in visibly distinct. | Existing eight built-ins and selection list exist; do not count title-only differences as distinct design. |
| Template preview | Render realistic labeled sample pages with header, metadata, photo arrangement/captions, table where applicable, and fixed footer; `Gunakan template` is explicit. Back returns to library. | `TemplateCatalogPreview` already renders sample content. UX-01 user complaint was not reproduced; preserve and improve clarity rather than reimplementing it. |
| Template design mode | Choose starter → preview → select block → change bounded properties → live page preview → save as new revision. | Current editor is functional for bounded blocks but preview is textual. Keep no freeform canvas; use `04_TEMPLATE_BUILDER_SPEC.md`. |
| Report fill form | Fields are driven by pinned template; Project context shown but not mistaken for template ownership; distinguish required and optional values; save draft. | Current fixed `staffName` requirement conflicts with optional onboarding copy. Do not silently loosen data contract; choose policy in product/architecture review. |
| Report detail | Project breadcrumb, title/date/template, photo count, ordered photo list with category/caption/metadata, `Edit`, `Preview`, `Export`, `Lanjutkan mengambil foto`. | Existing detail already offers metadata, photos, import/camera, preview, deletion; missing Project parent/switch-template behavior. Avoid adding a parallel duplicate report screen. |
| Camera | Portrait app chrome; active Report and Project visible in safe header; stable camera viewport; unobstructed shutter; photo count; explicit close/back; no automatic context change. | Existing CameraX opens and captures; retained API36 webcam evidence shows image overlapping context/control regions. Fix the actual inset/constraint layering, not camera engine, after owner approves implementation. |
| Photo review | Thumbnails, selected category, caption, order actions; no original overwrite. `Move up/down` remains available even if drag is added. | Keep per-report association and order; protect tombstones/index behavior through focused tests. |
| Report preview | Same layout plan as export; readable page controls; no technical IDs/hashes in normal UI; warnings identify exact field/photo. | Existing preview and PDF share `LayoutPlan`; current technical template ID/revision/byte details leak into operator UI. |
| Export result | Confirm generated PDF, page count and local Save/Share options; show recoverable storage/error state; keep `Generated with FotoLapor` fixed. | Existing engine validates temporary output; UI must not imply success before final output exists. |
| Settings | Preserve current sections/design. Change only a confirmed functional inconsistency, not for cosmetic novelty. | User says Settings generally good; audit found one 44dp category chip versus 48dp target. No broad redesign. |

## 3. Primary user journeys

### First report

1. `Mulai` → Create/select Project (only if no existing context).
2. Template Library → sample preview.
3. `Gunakan template` → report form with context and required fields.
4. Save draft → Report detail.
5. `Ambil foto` → capture directly into that report; the screen displays which report receives photos.
6. Review/order/caption → report preview → Export/Share.

### Repeat visit/report in the same Project

1. Home → `Lanjutkan Project`.
2. `Buat laporan di Project ini` → select/preview a template.
3. Fill new Report; previous Report remains unchanged.

### Resume existing work

1. Home → Project → Report.
2. `Lanjutkan mengambil foto` reopens the exact reportId.
3. Preview/export reflects saved values, template revision and photo order.

### Change template design

1. Library → separate `Edit template` action.
2. Save produces new template revision.
3. Existing Report remains on its pinned revision.
4. If user changes a Report’s assigned template, show candidate preview and compatibility map before confirming; never mutate old PDF/export.

## 4. UI language and visual system

- Keep current Material 3 foundation; use semantic emphasis and coherent spacing rather than decorative redesign.
- Replace technical strings (`builtin.sales`, schema revision, raw byte count) in normal flows with task name/status. Keep technical details under diagnostics.
- Use Indonesian action labels that name outcomes: `Lihat contoh`, `Gunakan template`, `Edit desain`, `Buat laporan`, `Lanjutkan mengambil foto`, `Preview PDF`, `Simpan PDF`, `Bagikan`.
- Empty states explain the next action and whether it will create a Project, Report, or template.
- Always identify the active Report on the camera screen; toast alone is insufficient for context assurance.
- Maintain 48dp minimum targets and verify 100%/200% font scale, small emulator width, system bars/insets, and TalkBack semantics.

## 5. Scope constraints

- No cloud, login, AI, quota, monetization, or full Word-like editor.
- No Settings redesign.
- DOCX stays bounded/deferred; preserve importer and its compatibility limitations.
- No project-per-photo or project-per-report behavior.
- Templates remain reusable globally; Report pins its own revision.
- No silent template switch, data deletion, or source-photo mutation.
- No PDF-engine replacement based on a style complaint alone.

## 6. Proposed approval and implementation gate

Before implementation, owner should confirm whether Project hierarchy is now canonical and should be reconciled into `todo.txt`/PRD/architecture/epics. If approved, update planning artifacts with a traceable requirement delta; never rewrite history as if Project existed from the start. Then approve the additive schema/backfill and template-field strategy. Only after those product/architecture decisions should code work start. This audit itself remains strictly no-implementation.