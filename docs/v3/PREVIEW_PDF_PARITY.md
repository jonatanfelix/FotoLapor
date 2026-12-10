# FotoLapor V3 Preview / PDF Parity — focused dynamic-field fixture

**Result:** `PARTIAL — content/layout contract verified; visual parity not verified`  
**Device:** authorized `FotoLapor_API36`, serial `emulator-5554`  
**Test:** `ReportHomeInstrumentedTest.customTextFieldCanBeFilledSavedAndLoadedIntoReportPreview`  
**Run result:** API36 instrumentation `OK (1 test)`; WorkManager export `SUCCEEDED`.

## Evidence

All artifacts are local to `test-results/v3/dynamic-field-export-20261030/device-output-pass/`:

- UI field saved: `screenshots/v3-dynamic-report-field-saved.png`
- UI report preview route: `screenshots/v3-dynamic-report-preview.png`
- Post-export page display: `screenshots/v3-dynamic-report-pdf-ready.png`
- Product PDF: `v3-dynamic-field-export/dynamic-field-report.pdf` — 38,518 bytes, SHA-256 `26B583BC17A4CFE9D2810D3BE226FFF18F51A6EE3105867D98A13D5B283362D4`
- PDF raster: `v3-dynamic-field-export/dynamic-field-page-1.png` — SHA-256 `054FB3E7A45E21E1898B6BCD030021CD159594A06D3DE092C700BDDC26982696`
- Test runner: `test-results/v3/dynamic-field-export-20261030/instrumentation-fixed.log`
- PDF text extraction confirms: `Inspeksi Gudang A`, `Tanggal: 2026-10-25`, `Catatan:`, `Kondisi Rak: Baik — tidak ada kerusakan`, and `Generated with FotoLapor`.

The test verifies the saved field is present in the report preview page semantics and the frozen export layout, that the actual product PDF exists and opens in Android `PdfRenderer`, that rendered page count equals the layout-plan page count, and that footer glyph positions match the planned footer on each rendered page. This fixture has one page, so those checks cover that single page only.

## Comparison

| Aspect | Report preview route | Exported PDF | Assessment |
|---|---|---|---|
| Report title | `Inspeksi Gudang A` | `Inspeksi Gudang A` | Same content |
| Date | Fixture date is `2026-10-25` | `2026-10-25` | Same content |
| Custom field | `Kondisi Rak` value is asserted in preview semantics | `Kondisi Rak: Baik — tidak ada kerusakan` appears in extracted PDF text and rendered page | Data-to-layout path verified |
| Page count | Frozen layout plan has one page | `PdfRenderer` reports one page | Count agrees for this fixture |
| Branding | Planned footer in the shared layout | `Generated with FotoLapor` visible/extracted; glyph mismatch count is zero | Footer position agrees for this page |
| Visual geometry | Preview-route screenshot is dominated by report metadata and warning/controls; it is not a complete page raster for like-for-like review | PDF page raster is a full A4 page | **Not comparable from retained screenshots** |
| Photos / orientation / pagination | No photos | No photos, one page | Not tested |
| Pixel-level parity | No image-diff performed | Actual PDF raster exists | Not verified |

## Visual inspection and limitation

The inspected PDF is valid and the dynamic field appears, but the rendered page is sparse: the report content occupies only a small top area while most of the page is blank. This is direct evidence of a visual-quality gap, not a PDF-export failure. The preview screenshot does not provide the same full-page raster, so visual parity cannot be claimed. No pixel-diff, multi-page, photo, portrait/landscape, or page-break comparison was run.

This fixture's staff/date values do not match the owner-approved illustrative sample exactly; it is a synthetic engineering test, not an owner-approved design example. No photo source bytes exist in this test, so original-photo preservation is not in scope here.

## Provenance and non-claims

This is a focused V3 text-field and configurable-checklist vertical-slice record, not a full FotoLapor E2E or MVP sign-off. It does not verify Quick Builder, Advanced Builder completeness, photo blocks, Project-first owner sample, CameraX, image ordering, multi-page pagination, process restart, the 20-photo Gate 2 DOCX path, physical-device behavior, or owner visual approval. V1 Gate 2 remains `IN_PROGRESS`; physical-device tests remain `DEFERRED — OWNER APPROVED`.

## Additional bounded checklist field fixture — 2026-10-30

Test: API36 `ReportHomeInstrumentedTest.customFieldBuilderOffersChecklistTypeAndConfigurableOptions`, 1/1 passed. Evidence is under `test-results/v3/checklist-builder-e2e-20261030/`.

The UI creates a custom `CHECKLIST` field with stable option IDs and labels (`Kebersihan`, `Keamanan`, `Kondisi Rak`), saves a pinned template revision, selects `Keamanan` and `Kondisi Rak` in a Report, then previews and exports through the existing product PDF pipeline. The PDF raster and extracted text show `Pemeriksaan: Keamanan, Kondisi Rak` and `Generated with FotoLapor`. The PDF is one page, 37,145 bytes, SHA-256 `0BAFB1F7C1511D3DED21B83DBACE4C5F52E7188B4CDF6C1E0E582A02940898C6`; `PdfRenderer` page count and planned footer glyph checks passed.

This verifies content mapping and single-page document output for this synthetic no-photo case, not pixel parity. `screenshots/v3-checklist-report-preview.png` still shows preview metadata/warnings rather than a full document page; the post-export screen `screenshots/v3-checklist-report-pdf-ready.png` and `output/dynamic-checklist-page-1.png` show the same page content and footer by visual inspection. No pixel diff was performed. The PDF remains visually sparse, and the chosen test date/staff are not the owner’s canonical example.

The initial route test was blocked by an obscured preview action in a large sticky Report header; source/UI inspection showed a normal `item` header avoids the overlap. This focused correction made the exact flow pass and is not a PDF engine change.

## Quick Builder typed-field / one-photo case — API36 — 2026-10-30

Test `ReportHomeInstrumentedTest.quickBuilderRevisionCreatesProjectReportAndBrandedPdf` passed 1/1 on `emulator-5554`. Artifacts are in `test-results/v3/quick-builder-typed-field-20261030/`.

| Aspect | Report preview | Actual product PDF | Assessment |
|---|---|---|---|
| Title | `Laporan Inspeksi Gudang A` | Same | Content agrees |
| Date/staff | `2026-10-29`, `Budi Santoso` | Same | Content agrees |
| Typed choice/checklist | `Kondisi Rak: Baik`; selected checklist labels | Same labels | Value-to-layout mapping verified |
| Photo | One local warehouse panorama | Same photo, same ordering | One photo only; source SHA-256 unchanged after export |
| Page count | Layout and report preview show one page | `PdfRenderer` reports one page | Agreement for this fixture |
| Branding | Planned page footer | `Generated with FotoLapor` visible; glyph mismatch count zero | Footer verified on this one page |
| Geometry | Full document page is visible in a scrollable Compose preview capture | Full PDF page raster | Similar content, but no pixel or geometric diff |

The PDF is 493,004 bytes. It visibly has a large unused area because the test contains one photo and sparse metadata; this is evidence for additional PDF design work, not proof the renderer failed. This run did not populate report location/notes, compare font-scale variants, test additional photos/pages or approve the visual. **Result stays `PARTIAL — no parity PASS`.**

The first post-export capture was taken before the UI had rendered its terminal state and showed a transient progress message. The test now awaits the `product-pdf-ready` semantics tag; the final screenshot shows `PDF siap`. This was a test timing gap, not a confirmed product defect.

## Gate 2 page-count and footer assertions — inspection — 2026-10-31

- `Gate2InstrumentedTest#exportsOnePhotoOffline` fails on two independent expectations, neither of which is caused by the renderer:
  - **Page count.** An instrumented probe of the same fixture printed `pages=2` for one photo: page 1 carries the header, the metadata table, `RINGKASAN PEKERJAAN` and the `FOTO SEBELUM` block; page 2 carries only `DOKUMENTASI FOTO`, `Tampilan grid: ` and `FOTO SESUDAH`. The bundled DOCX declares three photo sections, so the second page exists because of the template, and the assertion "one photo ⇒ one page" does not match this fixture.
  - **Footer ink.** `footerInkPixels` counts pixels with `Color.red < 80`, but the footer is drawn with the `METADATA` paint colour `0xFF526575` (red 82). No page can satisfy that threshold with the current footer paint.
- An attempt to elide empty photo sections in `LayoutPlan` removed the spare page but broke `ReportPreviewCompilerTest#keepsUnmappedPhotosInTheLayoutAndReportsResolvableWarnings` and `LayoutPlanTest#keepsPhotoHeadingWithFirstPhotoWhenGridWouldPaginate`; it was reverted and unit tests are again 175/0/0.
- Both expectations need a QA decision before pagination or footer behaviour is touched. No parity PASS is claimed.

## Real-report PDF page pair after the sample-data split — 2026-10-31

- Exported through `PdfExportEngine` from the real report document (`sampleData = false`) for `builtin.inspection` with three captioned photos, then rasterized with `PdfRenderer`: `test-results/v3/ui-reference-gallery/real-report-page-1.png`, `real-report-page-2.png`.
- Page 1: title, user-entered date/staff/location/notes, `INFORMASI INSPEKSI` table with real values, `DOKUMENTASI FOTO` heading with two captioned photos. Page 2: third photo, `CATATAN & KESIMPULAN` with the user's note. Footer `Generated with FotoLapor` on both pages; emerald section headings and rules match the preview renderer because both read `LayoutCanvasStyles`.
- No fabricated checklist appears in the export (the earlier defect). Page count, pagination and footer placement are deterministic for this fixture.
- Not yet compared with a pixel diff, and the preview screenshot for this exact fixture was not captured at the same instant; parity is asserted from shared layout/style code plus matching raster content.

## Measured page comparison — preview renderer vs exported PDF — API36 — 2026-10-31

- **Method.** One instrumented probe (deleted afterwards) built the real report document for `builtin.inspection` (`sampleData = false`) with three captioned photos, planned it once with `LayoutPlanner`, then rendered the same `LayoutPage` twice at identical 595x842 raster size: (a) through `TemplatePagePreviewRenderer` into an ARGB bitmap with the same photo bitmaps, (b) through `PdfExportEngine` → `PdfRenderer`. Pixels were compared one-to-one.
- **Metrics.** `pages=2`; page 1: differing pixels (Σ|ΔRGB| > 48) **2.004%**; ink coverage (red < 200) preview **21.02%** vs PDF **21.58%**.
- **Threshold rationale.** For identical content the two backends may differ in glyph antialiasing but must agree on structure. A working threshold is: differing pixels < 5% of the page and ink coverage within 2 percentage points; both hold here (2.0% and 0.56 pp). The number is a measurement, not a target chosen to pass.
- **Scope.** One fixture, one of two pages, no photo-grid/landscape/multi-page sweep, no perceptual metric beyond pixel delta and coverage. Empty-section headings and the repeated page header appear in both renderers identically, so they do not create parity drift — they are a design issue, not a parity issue.
- **Status:** preview/PDF structural parity VERIFIED for this fixture by measurement; full parity suite and owner visual approval remain open.

### Extended measurement — every page of a two-page photo fixture

- Same method, fixture extended to six captioned photos so the plan paginates: `pages=2` at 595x842.
- Results: page 1 differing **1.973%** (ink 20.99% preview vs 21.54% PDF); page 2 differing **2.493%** (ink 40.23% vs 40.27%).
- Both pages stay under the 5% differing-pixel threshold and within 2 percentage points of ink coverage, so pagination and per-page content agree between the Compose preview and the exported PDF.
- Still not covered: landscape pages, photo-grid column variants, DOCX-imported templates, and a perceptual (SSIM) metric. The probe was temporary and removed; no product code changed for this measurement.
