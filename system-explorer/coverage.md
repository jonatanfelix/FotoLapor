# Coverage Report — FotoLapor System Explorer

Total diagram: **9**, total node: **74**, catatan teknis: **6**.

| Diagram | Tipe | Level | Node | File |
|---|---|---|---|---|
| FotoLapor — Master Architecture | architecture | L0 | 17 | `diagrams/00-master.html` |
| Alur Laporan Lapangan | workflow | L1 | 9 | `diagrams/01-report-flow.html` |
| Alur Template & Kanvas | workflow | L1 | 8 | `diagrams/02-canvas-flow.html` |
| Preview → PDF (sequence) | sequence | L2 | 6 | `diagrams/03-export-sequence.html` |
| Dataflow Foto → PDF | dataflow | L2 | 7 | `diagrams/04-photo-dataflow.html` |
| Lifecycle laporan & foto | lifecycle | L2 | 6 | `diagrams/05-lifecycle.html` |
| Skema Room (ERD) | erd | L2 | 3 | `diagrams/06-erd.html` |
| Peta modul (tree) | tree | L1 | 12 | `diagrams/07-modules.html` |
| Impor DOCX | workflow | L3 | 6 | `diagrams/08-docx-flow.html` |

## Inventaris modul (paket kode)

| Modul | Terpetakan | Diagram |
|---|---|---|
| `report/ReportHomeActivity.kt` (UI shell, kamera, detail laporan, form, daftar harian) | ya | d00, d01, d05 |
| `report/CameraCaptureScreen.kt` | ya | d01, d03 |
| `report/ReportPreviewScreen.kt` + `ReportPreviewCompiler.kt` | ya | d03, d04 |
| `report/CanvasEditorScreen.kt` | ya | d02 |
| `report/TemplateSelectionFlow.kt`, `CustomTemplateScreens.kt` | ya | d02 |
| `template/TemplateDocumentStore.kt`, `CustomTemplateDocumentFactory.kt` | ya | d02, d06 |
| `docx/DocxImporter.kt`, `TemplateValidator.kt` | ya | d08 |
| `layout/LayoutPlan.kt` (planner + footer) | ya | d04 |
| `pdf/PdfExport.kt`, `ProductPdfExportJob.kt`, `ProductPdfDestination.kt` | ya | d03 |
| `report/data/*` (Room, repo, prefs, ordering, placement) | ya | d06 |
| `watermark/*` | ya | d01, d04 |
| `MainActivity.kt` (entry) + onboarding | ya | d01 |
| `TemplateImageRenderer`, `TemplatePagePreviewRenderer` | belum dipetakan sendiri | — |
| `DocxImportDiagnostics`, `DocxImportPresentation` | belum dipetakan sendiri | — |
| `RepeatableRowsFieldEditor`, `TemplateTryFill*` | belum dipetakan sendiri | — |

## Status bukti
- CONFIRMED: semua node diagram & catatan (file+line terverifikasi saat authoring).
- INFERRED: 0
- UNVERIFIED: 0
- NOT IMPLEMENTED (disebut sebagai rencana): HTML template editor, preview laporan fullscreen penuh, QR/tabel/tanda tangan di kanvas, zoom/pan/rotate kanvas.
