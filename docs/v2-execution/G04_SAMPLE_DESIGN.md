# V2-G04 — Synthetic sample layout plan

**Scope:** V2-04-02..06 prototype fixtures; no product template, source layout, database, or PDF contract changes. Uses only synthetic generated pixels and synthetic metadata.

## Shared fixture and output protocol

- Device: explicit API 36 emulator `emulator-5560`; use only after confirming it is the expected AVD and `device` state.
- Page: A4 portrait using the existing `595 × 842 pt` and existing margins. Source photos alternate portrait/landscape, without rotating or changing originals.
- Dataset: deterministic 20 distinct generated geometric scene images, each with a unique image pattern/ID, synthetic timestamp, staff, location, and caption. Include `DATA CONTOH` visibly. No webcam, gallery, customer, or personal image.
- Per design: one compact example (2 photos; Construction uses 4 to show one complete 4-column row) intended to fit one page, and one 20-photo example with automatic multi-page breaks. Export each PDF through the existing `LayoutPlanner` → `LayoutPlan` → `PdfExportEngine`; inspect exported pages by reopening with Android `PdfRenderer`.
- Footer is always rendered by the existing PDF engine, not a design block. No manual page-break token exists in the current layout contract; the multi-page case exercises automatic pagination.

## Four structural designs

| Design | Sections and fields | Photo structure | Distinctive report content |
|---|---|---|---|
| **Sales Visit** | Visit title; customer/location/date/staff summary table; purpose; result; next action; notes; signature | Two-column `PhotoGrid` for visit evidence | Decision and follow-up sections are primary; no service checklist or progress table |
| **AC Service** | Service identity table; inspection readings/checks; technician notes; signature | Separate `BEFORE`, `PROCESS`, and `AFTER` photo sections, single-column categories | Before/after sequence makes service state change explicit; flow photos stay between them |
| **Inspection** | Site metadata; multi-row inspection checklist table (item, observed result, status, note); findings; inspector signature | Two-column inspection evidence grid | Checklist/result table is primary; photo evidence follows checklist |
| **Construction Progress** | Project/work-package/date summary table; progress percentage and milestone notes; contractor/supervisor signature | Four-column progress photo grid | Work-package/milestone summary is primary; compact progress grid follows it |

Each design has the same two dataset sizes. Compact examples use two representative photos for Sales, AC Service, and Inspection, and four for Construction Progress so its 4-column grid is filled. The 20-photo cases use 20 unique source images. Captions include one deliberately long, wrapped example. The AC sample covers before/after categories; the inspection sample contains enough rows and photos to cause page transition; the construction sample exercises four columns. One-column photo rows are exercised by AC categories. This covers the G04 requested 1/2/4-column, mixed-orientation source, long caption, automatic page break, notes and signatures without changing the report or database.

## Design tokens to observe, not finalize

Use names only until owner review: `title`, `section`, `metadata-label`, `metadata-value`, `body`, `caption`, `divider`, `spacing`, `page-margin`, `photo-grid-gap`, `table-border`, `reserved-footer`. The existing renderer has a single ordinary text size and basic table/photo borders; sample outputs characterize that baseline, not a final typographic palette. Font, color and numeric spacing decisions remain pending visual review.

## Prototype boundary

- Test-only Compose screen with a bounded list of block kinds, editable title/text property, and Move up/Move down actions.
- Recompile an in-memory synthetic `TemplateDocument` and `LayoutPlan` on each edit; render with `TemplatePagePreviewRenderer` one page at a time with `1 / N` controls.
- No persistence, Room calls, existing template revision edits, freeform canvas, or changes to custom-template contracts.
- Product editor remains unchanged. The test-only screen demonstrates the interaction and renderer binding only; it is not a product builder or owner-approved design.

## Expected evidence

`test-results/v2-g04/template-prototype-api36/` contains synthetic fixture PNGs, eight PDFs, all rendered page PNGs, prototype screenshots, focused build/instrumentation logs, and a visual inspection record. Output bytes, page counts, PDF openability, photo IDs, and footer presence are checked from the actual artifacts. A technically valid PDF is not a “professional PDF PASS”. Owner baseline choice and sign-off remain pending.
