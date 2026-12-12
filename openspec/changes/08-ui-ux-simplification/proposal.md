# Proposal: UI/UX simplification of the report experience

## Why

Owner review of the running build (independent walkthrough on API 36) rejected the
report surfaces: the detail page reads like an admin page (stacked cards, per-photo
inline controls, English `DRAFT`), the preview reads like a renderer configuration page
(template/revision/byte chips, warning cards, scattered export buttons), and the
watermark position selector clips its fourth option at 360dp.

## What changes

1. Report workspace: one header, one action pair, one `Detail laporan` entry, a 2-up photo
   grid, secondary actions in an overflow menu.
2. Photo management: category, caption, order, fit/zoom/focal point and watermark move into
   the photo viewer as contextual controls.
3. Report data entry: a single form screen with three sections, contextual example placeholders,
   and one atomic save for basic details plus template fields.
4. Report preview: document-first layout, compact page indicator and zoom stepper,
   metadata behind the overflow menu, one collapsible warning summary that preserves explicit
   per-warning acceptance, technical strings removed from the default view.
5. Camera watermark positions: 2 × 2 chip grid.
6. Copy and vocabulary pass (Draf, Pratinjau, Buat ulang PDF, Susunan halaman, Tambah).
7. PDF geometry: near-paper letterbox tone; portrait-dominant rows use 3:4 frames when the
   template does not pin an explicit style.

## Non-goals

- No change to the report composition engine, export verification, evidence lifecycle,
  SHA-256/signature contracts, template revision pinning, or offline behaviour.
- No removal of any validation, permission, privacy or acknowledgement requirement.
- No Rust migration, no backend work.

## Impact

- `ReportHomeActivity.kt`, `ReportPreviewScreen.kt`, `CameraCaptureScreen.kt`,
  `CustomTemplateScreens.kt`, `layout/LayoutPlan.kt`, `pdf/PdfExport.kt`,
  `TemplatePagePreviewRenderer.kt`, plus `report/ui/WorkspaceUi.kt` and
  `report/ui/ReportDetailScreen.kt` (new).
- Instrumented tests that asserted the old inline tags were migrated to the new single
  entry point and preview sheet; no assertion was deleted to hide a regression.
