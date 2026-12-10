# NEXT SAFE ACTION — FotoLapor V3 (2026-10-31)

## Verified in the current worktree

- Block sheet: 5-per-row glyph tiles with product labels, inline `Pengaturan Photo Grid` (label, 1–4 columns, show-title), navigation-bar insets, 80% sheet height. `ReportHomeInstrumentedTest#customTemplateBlockPickerExplainsManualBlockTypes` green.
- `PHOTO_GRID.fieldLabel` + `showTitle` reach the document: the grid heading renders in the live preview; unit tests `CustomTemplateDocumentFactoryTest#photoGridEmitsItsOwnerFacingHeadingOnlyWhenRequested` and `QuickTemplateSchemaCompilerTest#quickBuilderPhotoLabelBecomesTheGridHeadingAndCanBeHidden`.
- `LayoutPlanner` clamps grid cell right edges: A4 landscape no longer throws for a full 3-column row (`LayoutPlanTest#fullLandscapeGridRowStaysInsideTheContentWidth`, red-before/green-after proven by temporarily removing the clamp).
- `Gate2InstrumentedTest` **OK (61)**, `AppLaunchTest` **OK (3)** on API36; unit suite 180/0/0.

## Next actions, in order

1. **Panel composition — done.** Steps 02/03 and the block-order list now render in the editor body; the sheet is the block panel (title, `Blok lainnya`/`Selesai`, 13 tiles, per-block editors). Verified by four green UI tests on API36. Open sub-decision: whether the save CTA should move inside the panel as the mockup shows, or stay in the body so it is reachable with the panel closed.
2. **Fold the grid heading on edit.** Opening a saved template reconstructs blocks from the normalized document, so a grid heading returns as a separate `Teks` block. Folding it back into `Label Nama` needs an explicit marker in the document (for example a heading paragraph immediately before a `PhotoGrid`), and that must be proven with a store round-trip test.
3. **Remaining instrumented classes.** `ReportHomeInstrumentedTest` is running under `am instrument`; the other classes (`ReportHomeFontScaleInstrumentedTest`, `QuickTemplateBuilderLogoInstrumentedTest`, `ReportDynamicFieldsInstrumentedTest`, `ProductPdf*`, `Project*`) still need a per-class green run, because the mass `connectedDebugAndroidTest` summaries are unreliable on this AVD.
4. **Parity sweep.** Landscape pages and the photo-grid column variants are unmeasured for preview/PDF parity; `PREVIEW_PDF_PARITY.md` covers only two portrait pages of one fixture.
5. **Owner visual review** of the document itself (header band, icon metadata boxes, photo captions, checklist and signature blocks) — still `PARTIAL / NOT OWNER-APPROVED`.

## Template aesthetics — analisis selesai, menunggu keputusan owner

- Dokumen: `docs/v3/DESIGN_MODERNIZATION_AND_CANVA_ANALYSIS.md` (diagnosis terukur, riset 6 sumber, Devil's Advocate, Council Review, proposal token v2 + 4 preset + model slot, kriteria penerimaan, roadmap A–E).
- Bukti diagnosis terkuat: 8 template bawaan identik secara struktur (`BuiltInTemplates.kt:36-42`), hierarki judul/body 1.73x, 6 warna teks, caption italic 9 pt, PDF halaman 1 hanya ~21% tinta.
- Keputusan owner yang dibutuhkan: (1) setuju arah preset+slot (menolak kanvas bebas), (2) izin serif untuk tema Editorial, (3) prioritas fase A (tokens + perabot halaman) vs C (slot kustomisasi).
