# V2-G04 PDF Visual Baseline — Synthetic API 36 Samples

**Status:** Evidence collected; owner visual baseline selection is pending. This is not a “professional PDF PASS”.  
**Workspace:** `C:\Users\jonatan\Documents\FotoLapor-overnight` (isolated copy)  
**Device:** API 36 AVD `FotoLapor_API36_Overnight`, explicit serial `emulator-5560`; virtual camera was not used.  
**Renderer:** Existing `LayoutPlanner` → `LayoutPlan` → `PdfExportEngine`; PDF pages were reopened/rendered with Android `PdfRenderer`. No production exporter or template contract changed.

## Generated outputs

All input imagery is synthetic geometric PNG generated locally and labeled `DATA CONTOH`; 20 unique source files alternate portrait and landscape. No customer, gallery, webcam, or personal image was used. Every multi-page sample contains 20 distinct photo IDs. Compact samples use two photos except Construction Progress, which uses four to exercise its 4-column row.

| Design | Compact pages / photos / bytes | 20-photo pages / bytes | Inspected page images |
|---|---:|---:|---|
| Sales Visit | 1 / 2 / 72,992 B | 6 / 293,880 B | `sales-compact-page-1.png`; multi-page first and last |
| AC Service | 1 / 2 / 73,302 B | 8 / 298,176 B | `ac-service-compact-page-1.png`; multi-page first and last |
| Site Inspection | 1 / 2 / 72,939 B | 6 / 294,382 B | `inspection-compact-page-1.png`; multi-page first and last |
| Construction Progress | 1 / 4 / 96,536 B | 4 / 289,880 B | `construction-progress-compact-page-1.png`; multi-page first and last |

PDFs: `test-results/v2-g04/template-prototype-api36/final-output/pdf/`. Rendered pages: `.../final-output/pages/` (28 page PNGs total). Synthetic fixtures: `.../final-output/fixtures/` (20 PNGs). Generator test verified 8 PDFs, one-page compact samples, matching PDF/planned page counts, 20 unique fixture hashes, exactly the requested number of unique planned/drawn photo IDs per multi-page sample, nonempty files, and footer-region ink on every rendered page. All eight PDFs reopened through `PdfRenderer`.

## Visual inspection findings

- Sales: summary table, follow-up, two-column photo grid, long caption, notes and signature are distinct. The inspected compact and first/last multi-page pages show no overlap; footer is visible.
- AC Service: before/after table cells and process-photo section are structurally distinct. The 20-photo final page contains only the signature line and footer with substantial unused page area. This is an observed pagination/layout defect in this sample; the exact cause has not been isolated. Keep-with-next behavior is not demonstrated. Do not treat this as approved quality.
- Inspection: checklist table precedes photo evidence; long caption wraps. Inspected compact and first/last multi-page pages show no collision; footer is visible.
- Construction Progress: work-package table and four-column photos are distinct. The four-column thumbnails are visibly small, consistent with the existing fixed photo-row geometry; no image distortion or overlap was observed on inspected pages. This is a trade-off, not an approved layout.
- Across samples, typography and table treatment remain simple and uniform. The samples demonstrate structural variety and pagination, not final brand typography, color, spacing, or “premium/professional” quality.
- Manual visual inspection covered all four compact PDFs and the first and last page of each multi-page PDF (12 pages). The instrumentation rendered every page and checked footer-region ink on all 28 pages; it did not manually inspect every intermediate page.
- Test-only preview uses the same `LayoutPlan` and `TemplatePagePreviewRenderer` geometry but `previewImages = emptyMap()`; therefore preview photo placeholders and PDF photo pixels are not image-identical. Pixel-level preview/PDF parity is not claimed.
## V2-04-08 small-viewport interaction evidence

- On API36 `emulator-5560`, the test-only flow passed at 480×854: catalog selection → Sales sample preview → title/follow-up property edits → layout-plan text/order verification → Move Up and Move Down actions → read-back of a local test artifact. Full command/build/install logs and captured screens are listed in `G04_PROTOTYPE_EVIDENCE.md`.
- Inspected `flow-final-evidence/g04-design-flow-1793138589555/design-catalog.png` and `sample-preview.png`: the four choices are visible and the Sales sample is marked `DATA CONTOH`; its rendered page includes the mandatory footer. `after-title-edit.png` shows the changed sample page. `after-block-reorder-screen.png` is the editor viewport scrolled to the property field; the preview requires scrolling and is not concurrently visible there. The Canvas-only reorder capture is partial, so no full-page post-reorder visual-parity claim is made.
- The saved `saved-template.txt` is 273 bytes and records the edited sample properties/order. It is test output in the instrumentation app’s external-files area, not a reusable product template or persistent Room record.


## Evidence and commands

- `test-results/v2-g04/template-prototype-api36/build-ui-fix2.log` — `:app:assembleDebugAndroidTest --no-daemon --console=plain`, `BUILD SUCCESSFUL`.
- `.../install-test-ui-fix2.log` — update install to `emulator-5560`, `Success`.
- `.../instrumentation-generator-fix2.log` — `fourDesignsProduceOnePageAndTwentyPhotoEngineBackedPdfSamples`, `OK (1 test)`, 3.792 s test-method time (includes fixture generation, PDF generation, rendering and assertions; not an isolated exporter benchmark).
- `.../instrumentation-ui-fix2.log` — bounded live-edit/reorder UI test, `OK (1 test)`.
- `.../final-output/` — pulled emulator-generated PDFs, all page renders and synthetic fixtures.
- `.../ui-fix2-latest/` — actual API 36 Compose preview-node screenshots before edit, after title edit and after block reorder.

No app database, existing report, production template, original photo, or user data was read or changed. No Gate is promoted. V2-04-08 is verified only for the isolated Sales prototype flow; V2-04-10 owner visual selection remains open. V2-G04 remains `IN PROGRESS`.