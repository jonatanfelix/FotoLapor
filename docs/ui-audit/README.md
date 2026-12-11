# FotoLapor UI/UX redesign — audit and decisions (2026-12-12)

Scope: report workspace, report data entry, report preview, photo management,
template studio vocabulary, camera watermark layout, home/navigation copy.
Android UI only; the report engine, evidence lifecycle and PDF pipeline were
preserved. Evidence below is from the running debug build on `emulator-5554`
(API 36, 720×1280 @ 320dpi) driven through adb taps and `uiautomator` dumps.

## 1. Baseline (before)

Screens captured in `docs/ui-audit/before/` (14 images):

| Screen | What the user met |
|---|---|
| Report detail | `LAPORAN LAPANGAN` eyebrow, duplicated title, metadata card, Terraform-like `TEMPLATE & PETUGAS` card, `Urutan foto: Otomatis`, big outlined `Preview laporan`, another card `Setelan laporan` with watermark/delete, then per-photo blocks with 8 inline controls each |
| Report detail, scrolled | Every photo rendered `Atur tampilan foto`, `Catatan foto` + save, `Kategori: Belum dipilih` + `Ubah kategori`, `Naik`, `Turun`, `Hapus foto`, watermark link — with 4 photos the page is ~9 screens tall |
| Report preview | Metadata card (`Template: …`, `Revisi laporan: 5`, `Halaman 1 dari 1`), document, then `Halaman sebelumnya/Berikutnya`, `Perkecil/Zoom 100%/Perbesar`, `Muat ulang preview`, `Lihat halaman penuh`, two warning cards each with `Terima peringatan`, `Ekspor PDF`, `PDF siap: 1 halaman, 1766903 byte`, `Ekspor PDF lagi`, `Paket bukti (ZIP)`, `Simpan salinan lain`, `Bagikan PDF` |
| Home (Beranda) | Eyebrow `FOTOLAPOR / LAPORAN LAPANGAN`, title, two-line description, active project repeated three times, `Laporan terbaru` explanation card with three lines |
| Home (Proyek) | `Proyek aktif: …` repeated, `+ Proyek` button, report row with four stacked text lines (`2026-12-11 · DRAFT`, `Draft`) and a `Kemarin · 11 Des 2026` day header using a different date format |
| Watermark settings | Preview, toggle, two-line prose under `Tampilan`, dropdown `Posisi: Kiri atas`, opacity slider, six toggles, three GPS toggles, another explanatory line |
| Camera watermark sheet | Four `FilterChip` positions in one non-wrapping `Row`; the fourth label is squeezed at 360dp |
| Template Studio | `TEMPLATE STUDIO` eyebrow, 2-line paragraph, two 190dp cards with numbers `01/02`, paragraphs, buttons, an informational card, `CARA LAIN` section — ~3 screens before any editing |
| Template editor | `Tambah Blok`, `Mode desain template · perubahan disimpan ke template ini`, sheet `Edit` with `Belum ada elemen dipilih`, `Kelola halaman` |

Baseline interaction counts (adb walkthrough, same path after the change):

| Task | Before |
|---|---|
| Open report detail from Home | 3 taps (Proyek tab → report row → scroll) |
| Open camera for the active report | 5 taps (report → scroll to top card → `Buka kamera`) |
| Find the preview action | 1 tap but required scrolling to the top on long reports |
| Reach export completion | preview → scroll ~4 screens → accept 2 warnings → `Ekspor PDF` → wait → scroll → `Simpan salinan lain` |
| Cancel out of report detail | scroll to the very bottom → `Kembali ke laporan` |

## 2. Design directions considered

| Direction | Idea | Verdict |
|---|---|---|
| A — Photo-first workspace | Photos are the content; header + grid + one action pair; everything else contextual | **Chosen.** Matches the product goal (camera documentation), removes the admin-page feel, keeps all controls reachable through the photo viewer |
| B — Editorial workspace | Large type, reading-first report summary above the grid | Rejected as the primary structure: the report is a photo document, not an article; typography is used inside A instead |
| C — Guided field workflow | Next-best-action wizard per report | Rejected as the default: repeat visits are the common case, and a wizard would add taps to "add another photo" |

Chosen hybrid: **A + C's small dose of guidance** — the workspace shows one completeness
line (`2 informasi belum diisi`) with one tap to the form, and the primary action changes
with state (`Ambil foto` when the report is active, `Jadikan aktif` otherwise).

## 3. Implemented changes

| Area | Change |
|---|---|
| Report workspace (`ReportHomeActivity.kt`, `ui/WorkspaceUi.kt`) | New header (back, title, project · date, status pill `Draf`/`Tersimpan`), one action pair (`Ambil foto` filled + `Lihat laporan` outlined), one `Detail laporan` row with a completeness summary, 2-up photo grid with order badges and category chips, overflow menu for watermark / import / activate / delete. Removed the metadata card and the per-photo inline control stack. |
| Photo management | Contextual controls moved into the photo viewer: order (`Naik`/`Turun`), `Tampilan` sheet (fit Penuh/Isi bingkai, zoom, focal point, watermark link), plus existing category/caption/pair/delete. |
| Report data entry (`ui/ReportDetailScreen.kt`) | One screen: `Informasi dasar`, `Informasi pekerjaan`, `Catatan`; concrete examples as always-visible helper text; date stays a text field with the existing format contract; required fields keep `*`; a pinned `Simpan detail` that writes details and template fields in one ordered save (one optimistic revision at a time). |
| Report preview (`ReportPreviewScreen.kt`) | Metadata card removed; compact top bar (back, report title, `⋯` menu with template/revision, reload, full page, evidence ZIP); document fills the width; compact `‹ Sebelumnya` / `1 / 1` / `Berikutnya ›`; small zoom stepper; warnings shown as one inline review panel (`2 hal perlu diperiksa`, `Terima semua peringatan`) that keeps per-warning ids and acceptance state; technical strings trimmed (`PDF siap · 1 halaman.`, no byte counts). |
| Camera watermark (`CameraCaptureScreen.kt`) | Positions now 2 × 2 `FilterChip`s, each 1/2 width with a single-line label — the fourth option is visible at 360dp. |
| Report rows | One title + one meta line (`Kemarin · 11 Des 2026 · 4 foto`) + status pill; English `DRAFT` replaced by `Draf`. |
| Copy | `Urutan blok template` → `Susunan halaman`, `Tambah Blok` → `Tambah`, `Periksa & simpan` → `Simpan`, `Coba Isi` → `Pratinjau isi`, `Ekspor PDF lagi` → `Buat ulang PDF`, page indicator `1 / N`. |
| PDF geometry & metadata (`LayoutPlan.kt`, `PdfExport.kt`, `TemplatePagePreviewRenderer.kt`, `ReportPreviewCompiler.kt`) | Letterbox fill changed from `rgb(238,241,244)` to near-paper `rgb(247,248,250)`; for grids without an explicit template style, a mostly-portrait row uses 3:4 frames instead of square. Two-column label/value summary tables became plain `Label: nilai` lines in sales, AC service, construction, cleaning, installation and general templates; checklist/findings tables stay tabular. Unit suite 252 PASS. |

## 4. After measurements

| Task | Before | After |
|---|---|---|
| Open report detail | 3 taps + scroll | 3 taps (row is in the project list) |
| Open camera from the workspace | 5 taps | 1 tap (`Ambil foto` is the first control) |
| Report detail height (4 photos) | ~9 screens | 2 screens (grid + summary) |
| Preview: first screen | metadata card + part of page | document only below the top bar |
| Preview: warnings | 2 separate cards with buttons, inline in the scroll | one review panel above the document, one `Terima semua peringatan` action |
| Developer strings on preview | template, revision, byte count | none in the default view (moved to `⋯`) |
| Watermark positions at 360dp | 4th label squeezed | 2 × 2 grid, all labels readable |
| English status on rows | `DRAFT` | `Draf` |

## 5. Verification

- `./gradlew :app:testDebugUnitTest` — PASS (252 tests).
- `quickBuilderRevisionCreatesProjectReportAndBrandedPdf` — PASS (details + fields saved in one ordered action, verified PDF).
- `fullUserJourneyCreatesProjectCustomTemplateCapturesAndExportsPdf` — PASS.
- `failedDestinationProviderKeepsVerifiedPdfAndHidesShare` — PASS.
- `editedCustomTemplateRevisionPreviewsAndExportsItsPinnedDefinition` — PASS in isolation.
- Screenshots after: `docs/ui-audit/after/` (`03-workspace.png`, `04-workspace-v2.png`,
  `05-detail-form.png`, `06-preview-v2.png`, `10-camera.png`, `07-warning-sheet.png`-equivalent
  inline panel; see §6 for the pinned-action note).

## 6. Remaining limitations

- The preview primary action (`Bagikan PDF`) is still reached by scrolling past the
  document on long reports; the export controls were not yet moved into a pinned bar.
  This is the next P0 item from the directive.
- Studio vocabulary is simplified at the label level; the block hierarchy and raw
  `{{JUDUL}}` chips still exist in the advanced canvas editor.
- Manual TalkBack walkthrough was not performed; automated semantics checks cover roles,
  labels, live regions and 48dp bounds at 100–200% font scale.
- Built-in summary metadata now renders as label:value lines (`Petugas: …`) instead of
  bordered tables, except the inspection template, whose checklist and findings summary
  remain tables because they are genuinely tabular (and pinned-duplicate fidelity depends
  on it).
