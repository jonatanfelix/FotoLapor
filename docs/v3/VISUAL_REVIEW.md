# FotoLapor V3 Visual Review

**Status:** `NOT OWNER-APPROVED`  
**Review basis:** actual API36 screenshots/PDF from the bounded dynamic custom-text-field journey and existing owner reference contracts. This is not a visual acceptance sign-off.

## Evidence classifications

| Classification | Evidence / status |
|---|---|
| Concept | Owner V3 direction: familiar Indonesian mobile workflow, visual template setup, readable full-page preview, professional PDF, consistent sample data. Concept is not an implementation screenshot. |
| Implemented | Existing Compose template library/editor, template preview, dynamic Report text-field form, current product PDF engine. Source implementation is in `app/src/main/java/com/fotolapor/poc/report/CustomTemplateScreens.kt`, `ReportHomeActivity.kt`, `ReportPreviewCompiler.kt`, and `app/src/main/java/com/fotolapor/poc/pdf/` / `report/` export code. |
| Tested in this milestone | API36 saved-field screenshot `test-results/v3/dynamic-field-export-20261030/device-output-pass/screenshots/v3-dynamic-report-field-saved.png`; report preview route screenshot; post-export page screenshot; actual rendered PDF page `.../v3-dynamic-field-export/dynamic-field-page-1.png`. The associated instrumented field→PDF test passed. |
| Owner-approved visual | None. No owner approval was requested or inferred. |
| Release-ready | Not established. Gate 2 remains `IN_PROGRESS`; physical testing is deferred with owner approval; the V3 MVP is incomplete. |

## Observed visual issues

1. The actual PDF page is valid and includes the saved custom field and branding footer, but the content occupies a small region at the top with substantial unused page space. The example does not meet a professional-layout claim.
2. The retained Report preview-route screenshot is dominated by report metadata, explicit warning cards, and navigation controls; it is not a full-page document raster suitable for direct comparison with the exported PDF.
3. The post-export PDF-ready screen and rendered PDF page show the document more clearly, but that only verifies PDF display/output, not parity with the pre-export layout preview.
4. This engineering fixture uses `Inspeksi Dinamis`, the date `2026-10-25`, and staff `Rina`; it is not the owner’s canonical sample `Inspeksi Gudang / Budi Santoso / 29 Oktober 2026 / Gudang A, Palembang`.
5. No image/photo appears in this test, so it cannot assess photo hierarchy, caption layout, aspect ratio, grid, or pagination.

## Decision

The custom text field is functionally present through the real product PDF path; visual quality is **PARTIAL / NOT APPROVED**. Do not call the PDF professional or claim preview/PDF parity. Next visual-quality work should use the owner’s consistent synthetic sample, nonpersonal local photo fixtures, and a like-for-like full-page preview/PDF page pair, without replacing the existing engine absent measured evidence.

## Checklist field / product PDF visual inspection — 2026-10-30

- Latest API36 screenshots are in `test-results/v3/checklist-builder-e2e-20261030/screenshots/`.
- Actual PDF and `PdfRenderer` raster are in `test-results/v3/checklist-builder-e2e-20261030/output/`. The one-page document visibly renders `Inspeksi Gudang A`, date, the selected checklist labels, and `Generated with FotoLapor` at the footer.
- The post-export screen screenshot and PDF raster have the same document content and single-page structure by visual inspection. This is not a pixel-diff or a full-screen pre-export preview/PDF comparison.
- `v3-checklist-report-preview.png` remains a warning/metadata-dominated app preview; it does not show the page itself at a useful scale. The PDF is sparse because the fixture contains only one custom checklist field and no photo blocks. That is an actual visual limitation of this fixture, not proof all templates are sparse.
- A full-size sticky Report header obscured the report preview action in the failed initial run. The source changed to a regular list item, and the subsequent API36 flow passed; this is functional navigation evidence, not owner design approval.
- **Status remains `PARTIAL / NOT OWNER-APPROVED`.** No visual approval, professional-quality claim, or preview/PDF parity PASS.
## Ephemeral Coba Isi preview inspection — API36, 2026-10-30

- Actual form and page screenshots: `test-results/v3/coba-isi-20261030/screenshots/v3-template-coba-isi-form.png` and `.../v3-template-coba-isi-preview.png`.
- The five-page sample preview renders the last page with four synthetic photo tiles, note text, `Kondisi Rak: Rak aman`, and the mandatory footer. This is a real Compose `Canvas` page from `LayoutPlan`, not a mockup or exported PDF.
- Emulator IME/stylus controls overlay the left side of both screenshots. The overlay is system UI and obscures some text/photo captions; it is retained as-is, not cropped or represented as app chrome.
- This verifies live ephemeral field composition and page navigation, not exporter parity or document professionalism. No pixel comparison, actual PDF from Coba Isi, saved Report, photos captured by CameraX, owner visual approval, or release sign-off.
- **Status remains `PARTIAL / NOT OWNER-APPROVED`.** The earlier ephemeral Coba Isi run still lacks typed-validation completeness; Quick Builder's new UI evidence is recorded below.

## Quick Builder UI inspection — API36 — 2026-10-30

- Actual instrumentation screenshots: `test-results/v3/quick-builder-20261030/screenshots/v3-quick-builder-document-preview-fixed.png`, `v3-quick-builder-try-fill-header-fixed.png`, and `v3-quick-builder-saved-template-fixed.png`.
- The four-step builder shows the document sample with the configured warehouse-photo fixture, metadata, and checklist; `Coba Isi` and `Simpan template` remain pinned while page content scrolls. Saved Template Saya shows the stored revision and `1/3` counter.
- The product change is limited to bounded step progress and pinned actions plus a shorter Coba Isi back label. The focused API36 test passed 1/1 (`instrumentation-final.xml`); no PDF was produced by this test.
- The Quick Builder preview viewport does not show the entire document/footer in the captured frame. This is not proof of preview/PDF parity, all fields, 130/200% font-scale behavior, or professional visual quality.
- **Classification:** UI is IMPLEMENTED and the pictured states are TESTED ON API36. Owner visual approval is NOT APPROVED / pending; release readiness is NOT ESTABLISHED.

## Quick Builder typed-choice Report and exported PDF — API36 — 2026-10-30

- Actual Compose report preview: `test-results/v3/quick-builder-typed-field-20261030/report-preview-settled.png`.
- Actual product-export screen after the status settled: `pdf-ready-screen-settled.png`. It shows `PDF siap`, not an active progress state.
- Actual exported PDF and raster: `quick-builder-inspeksi-gudang-settled.pdf`, `pdf-page-1-settled.png`; footer `Generated with FotoLapor` is visible. The API36 test also checked one-page count and footer glyph positions.
- The sample includes a local warehouse panorama, date, staff, a selected single-choice value, and checklist labels. Report location and notes are intentionally empty in this test; this is not the full owner sample dataset.
- Direct visual observation: preview and PDF have matching key content. The PDF page is sparse, uses one photo, and leaves substantial blank space. The full Compose page is presented smaller within the scrollable preview screen. No pixel diff, geometry tolerance, multi-page or photo-grid comparison was run.
- The first run screenshot taken before waiting for the terminal UI state showed transient export progress; no product bug was confirmed. The strengthened E2E now waits for the `product-pdf-ready` tag, and the settled screenshot displays the ready state.
- **Classification:** bounded implementation TESTED ON API36. Visual result `PARTIAL / NOT OWNER-APPROVED`; professional PDF and preview/PDF parity are not approved. Release readiness is not established.

## Before/After category UI and actual product PDF — API36 — 2026-10-30

- Actual evidence is under `test-results/v3/before-after-categorized-pdf-20261030/`: `builder-photo-category-before.png`, `report-preview.png`, `pdf-ready-screen.png`, the real product PDF, and both `PdfRenderer` page images.
- The category-editor capture shows the selected `Sebelum` category in the Advanced Builder and its live-page workspace. The captured preview area still shows a transient loading overlay; do not use this screenshot as evidence that the preview/PDF has settled or as a visual approval.
- The actual PDF raster shows the two groups structurally: `FOTO SEBELUM` and its image on page 1; `FOTO SESUDAH` and its image together at the start of page 2. The prior output placed the Sesudah heading at the end of page 1 with its image on page 2. The revised uppercase section headings engage existing LayoutPlanner keep-with-next behavior.
- The Report preview capture exposes the actual two-page page model but displays surrounding report controls and only part of page 1 in the viewport. It is not a full-page parity comparison.
- Visual defect remains: sparse content and generous blank space on the two-page PDF; the second page has only the Sesudah group and note section. This slice improves grouping, not document density/design quality.
- `Generated with FotoLapor` is visible on page 1 and confirmed on both pages by the page-level PDF glyph assertions; PDF text extraction contains the footer. No actual image/PDF content was omitted in the tested fixture.
- **Status: IMPLEMENTED AND TESTED ON API36; visual quality PARTIAL / NOT OWNER-APPROVED.** No professional-quality claim, pixel parity PASS, full V3 approval, or release readiness.

## Selected custom logo in product PDF — API36 — 2026-10-31

- The actual exporter output and `PdfRenderer` page rasters are in `test-results/v3/quick-builder-logo-api36/logo-product-pdf/`. A user-selected synthetic blue logo is clearly visible in the planned header bounds on page 1 and repeated on page 2; the required `Generated with FotoLapor` footer remains on both.
- The actual product-ready screenshot is included, but has a system overlay and is not clean UI evidence. The PDF pages retain substantial whitespace and remain visually sparse.
- **Classification:** custom logo picker → immutable revision → pinned Report → actual PDF image rendering is VERIFIED ON API36 for one fixture. Overall PDF quality, visual parity and owner approval remain `PARTIAL / NOT APPROVED`.
## Quick Builder large-font layout pass — API36 — 2026-10-31

- Red-before evidence showed the Quick Builder title constrained between Back and the Free counter at 200% font scale: title semantics width 288 px against a 720 px root viewport. The original failure XML, runner/logcat and screenshot are retained in `test-results/v3/font-scale-quick-builder/font-200/heading-red/`.
- `CustomTemplateScreens.kt` now places Back/counter in their own row and the title/step indicator in a full-width column. Actual 200% screenshot: `test-results/v3/font-scale-quick-builder/font-200/after-adb-recovery/screenshots/quick-builder-controls-font-scale-200-step-1.png`; the title now reads across the available width. At 200%, preview/save actions remain reachable and meet the measured 48dp action-target assertions.
- The actual 130% screen and full-page preview are under `test-results/v3/font-scale-quick-builder/font-130/screenshots/`; default-scale flow captures are under `.../font-100/screenshots/`.
- The default-scale flow and focused 130%/200% accessibility flows each passed 1/1 on API36. Exact XML, runner/logcat and the retained failed harness attempts are indexed in `test-results/v3/font-scale-quick-builder/README.md`.
- These captures show Quick Builder behavior only. They do not establish app-wide accessibility, TalkBack traversal, PDF parity/professional quality, owner approval, physical-device behavior, V1 Gate 2 closure, or full V3 completion. At 200%, preview and fixed-button text still wrap to multiple lines; they remained visible and the defined target checks passed.
- **Visual status remains PARTIAL / NOT OWNER-APPROVED.**

## Owner reference UI parity pass — template gallery, preview, builder — API36 — 2026-10-31

- Reference set: the ten owner screenshots in `C:\Users\jonatan\Downloads\ui` (onboarding, dashboard, project sheet, camera, template gallery, template preview, builder sheet, dashboard variants). They are concept references and were compared screen by screen against live API36 captures, not against mockups of my own.
- Actual after-captures (debug build, `com.fotolapor.poc`, emulator-5554, 720x1280): `test-results/v3/ui-reference-gallery/gallery-final-v3.png`, `preview-final-v3.png`, `editor-final-v3.png`. Earlier iterations of the same pass are kept as `gallery-v2.png`, `gallery-v3.png`, `gallery-limit-v9.png`, `preview-v3.png`, `editor-v6.png`…`editor-v8.png`, `editor-sheet-v8.png`, `editor-fullpreview-v8.png`, so the red-before/after sequence is auditable.
- Gallery now matches the reference structure: `Template` + `Gunakan template siap pakai untuk laporan lapangan`, circular search action that expands into a field, pill category chips (`Semua`, `Sales`, `Servis`, `Inspeksi`, `Proyek`, plus `Template Saya`), two-column cards whose thumbnail is the real planned document page (top-cropped), name, purpose, and a category badge, and a `Buat Template` extended FAB. `Kustom disimpan: n/3` stays as a small caption because the Free slot limit must remain visible.
- Preview now matches: circular back + `Preview Template`, summary card with page thumbnail, name, purpose, `Gunakan Template` and `Duplikasi`, a disclosure of the synthetic sample (`Data contoh · 20 foto portrait/landscape`, `Foto contoh ditempatkan: 20`, and revision/schema for custom templates), then every document page stacked at full width. Zoom/previous/next chrome was removed.
- Builder now matches the reference chrome: circular back + `Buat Template` (+`Edit Template`), `Pratinjau Penuh` pill that opens the real full-screen page, full-width live page without the previous `PRATINJAU LANGSUNG` header, and a bottom bar with `Tambah Blok`, `Coba isi`, and the primary `Simpan template`.
- Known remaining deltas against the references, deliberately not papered over: (1) the reference document page itself (emerald brand header with logo, icon info rows, captioned photo cards, checkbox checklist, signature block) is a **PDF renderer/design** change, not screen chrome; the current pages stay plainer and sparse. (2) The reference bottom navigation is four items without a centre camera button; the app still shows the camera slot, and the navigation contract requires owner sign-off before change. (3) Dashboard, project sheet, camera and onboarding screens were not part of this pass. (4) Six chips wrap to two rows on a 720 px device where the reference mockup fits five in one row.
- Tests on API36 with this build: `TemplateLibraryInstrumentedTest` 3/3 (gallery two-column layout, category filtering + custom template reuse, direct card → preview without creating a Report); `ReportHomeInstrumentedTest#customTemplateCanBeCreatedAndPinnedToOfflineReport` 1/1 (create → save → use → Report → preview keeps the pinned template); `ReportHomeFontScaleInstrumentedTest#customTemplateEditorControlsRemainAccessibleAt200PercentFontScale` 1/1. XML results are the current `app/build/outputs/androidTest-results/connected/debug/` files; each run replaced the previous XML, so the per-run pass/fail is recorded here rather than as one growing file.
- Behaviour kept: no Room schema, CameraX, photo-storage, template-revision or PDF-exporter change. Template duplication from the preview creates a new identity (`duplicateBuiltInTemplate` / new `duplicateCustomTemplate`) rather than mutating the source.
- **Status: gallery/preview/builder chrome IMPLEMENTED AND TESTED ON API36; visual quality still `PARTIAL / NOT OWNER-APPROVED`.** The reference document design, navigation contract, and the remaining screens are open.

## Template preview photo fidelity and section rule — API36 — 2026-10-31

- Before: `test-results/v3/ui-reference-gallery/preview-section-rule-2.png` shows a template preview where every photo is a grey placeholder (`DATA CONTOH · Area Pengemasan`), so the preview could not represent the reference document.
- After: `test-results/v3/ui-reference-gallery/preview-photos.png` shows the same template with real bundled sample photos, captions, the metadata table, the `DOKUMENTASI KUNJUNGAN` heading with its hairline rule, and the `Generated with FotoLapor` footer. Photos come from `TemplatePreviewPhotoCache` (bundled assets only, never user photos).
- The hairline rule under section headings is drawn by `LayoutCanvasStyles.drawTextDecoration` and invoked by both the Compose preview renderer and the PDF exporter, so preview and PDF share one styling path.
- Remaining visual gaps against the reference document: no branded header band or company block, metadata is plain text rows rather than icon boxes, checklist/checkbox and signature blocks are absent from these documents, and pages still leave substantial blank space.
- Page-count defect observed in a stress test (pre-existing): a one-photo plan produced two PDF pages (`Gate2InstrumentedTest#exportsOnePhotoOffline`). Recorded as a defect; not fixed here.
- **Status: preview fidelity IMPLEMENTED AND TESTED ON API36; document design and PDF page density remain `PARTIAL / NOT OWNER-APPROVED`.**

## Template gallery at 200% font scale — API36 — 2026-10-31

- Reference-parity chrome must still work when the user reads at 200%. The first 200% capture clipped every chip and let the extended FAB cover the `Template Saya` chip; after the fix the same screen (`test-results/v3/ui-reference-gallery/gallery-font-200.png`) shows six wrapped chips, an icon-only `+` FAB, and the `Kustom disimpan: 0/3` caption.
- Four font-scale checks now pass on API36 for the template area: editor sheet at 200%, template/save actions at 130% and 200%, custom-template editor at 130% and 200%.
- Remaining at 200%: bottom-navigation labels wrap and the camera slot overlaps them; the dashboard keeps requiring scrolling before its empty-state text is composed. Both are recorded, not fixed, because navigation is owner-gated and the dashboard was out of scope for this pass.

## Document typography tokens and PDF raster — API36 — 2026-10-31

- Shared tokens updated in `LayoutCanvasStyles`: title 19 pt, section 11.5 pt with 0.35 letter spacing, plus the section hairline rule. Both the Compose preview renderer and the PDF exporter use these paints, so no divergence is possible for these attributes.
- Evidence: `test-results/v3/ui-reference-gallery/preview-typography.png` (preview) and `test-results/v3/ui-reference-gallery/pdf-page-1-typography.png` (real exported PDF page, rasterized with `PdfRenderer`). Headings, letter spacing, rules, table styling and the `Generated with FotoLapor` footer match between the two.
- Still missing versus the owner reference document: a branded header band with company block, metadata rendered as icon boxes rather than a table, captions below photos in card form, checklist/checkbox and signature blocks, and page density (the fixture page ends around 40% height).
- **Status: shared tokens IMPLEMENTED AND VERIFIED in both renderers; document design remains `PARTIAL / NOT OWNER-APPROVED`.**

## Builder panel versus the owner "Buat Template" mockup — API36 — 2026-10-31

Comparison of the owner mockup (preview on top, bottom panel with a 2-row icon tile grid and an inline Photo Grid settings card) against the shipped screen. Evidence: `docs/v3/evidence/v3-builder-tiles-*.png`.

| Mockup element | State before this pass | State now |
|---|---|---|
| Live document preview above the panel | present (`CustomTemplateDraftPreview`) | unchanged |
| `Pratinjau Penuh` pill top-right | present | unchanged |
| 2-row icon tile grid of block kinds | glyph cards inside an `AlertDialog`, technical labels, 4-line rows | `CustomBlockTileGrid` inside the sheet: 5 tiles per row, glyph + product label (Judul, Info Petugas, Tanggal, Lokasi, Photo Grid, Before/After, Catatan, Checklist, Tanda Tangan, Logo, Teks, Tabel, Footer) |
| `Pengaturan Photo Grid` inline card | absent | present in the sheet and in the quick builder: `Label Nama`, `Jumlah Kolom Foto` 1–4 chips, `Tampilkan Judul` switch, `Tambahkan grid foto` |
| Grid heading in the document | impossible (block label ignored by the factory) | `FOTO DOKUMENTASI` renders above the grid in the live preview |
| Panel contains the identity/layout steps | identity, layout and block-order cards live in the same sheet | unchanged in this pass; the sheet now scrolls to 80% height so tiles and settings are reachable |

- Not yet matched: the mockup's panel is a persistent surface with the save CTA inside it, while this build still shows the steps and the CTA in the editor body around a `ModalBottomSheet`. Restructuring it is a layout change to a screen whose sheet currently hosts the identity cards, so it is recorded rather than partially done.
- Second known limitation: re-opening a saved template for edit returns a grid heading as a separate `Teks` block, because the editor reconstructs blocks from the normalized document.
- **Status: tile grid and Photo Grid settings `IMPLEMENTED AND VERIFIED ON API36`; panel composition `PARTIAL`, owner visual approval still outstanding.**

### Follow-up — sheet reachability on API36

- First captures of the panel looked like the sheet never opened; measurement showed the sheet needs ~3 s to animate in on this AVD, and the `Tambahkan grid foto` button was in fact clipped behind the navigation bar. Fix: navigation-bar insets on the sheet column and a 80% height limit. Evidence: `docs/v3/evidence/v3-log-3.png` shows the pre-fix state where the CTA sits on the navigation bar, `docs/v3/evidence/v3-gridsettings-d.png` the settings card with the CTA visible, and `docs/v3/evidence/after-grid-add-click.png` the post-click state with the sheet closed, the block added and the preview recompiling. A fresh post-inset screenshot of the open sheet is still missing; the inset change itself is verified only by the passing UI test and the add-path log.
- Tiles are glyph squares rather than icon fonts, so the mockup's icon row is approximated with the same visual rhythm; the labels themselves match the mockup wording.

### Panel composition — follow-up after the rebuild

- The previous table listed panel composition as `PARTIAL` because steps 02/03 and the block order lived inside the bottom sheet. They now live in the editor body, and the sheet is the block panel only (`docs/v3/evidence/v3-final-sheet.png`, `docs/v3/evidence/v3-final-editor-body.png`).
- Deviation from the mockup that remains: the mockup puts the save CTA inside the panel; here the CTA stays in the editor body so it is also reachable while the panel is closed. Recorded as an owner decision, not a defect.
