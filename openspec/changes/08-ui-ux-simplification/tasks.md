# Tasks: 08-ui-ux-simplification

## 1. Observation and design

- [x] 1.1 Drive the real debug build on `emulator-5554` (API 36, 720×1280) through Home,
      project, report detail (all scroll states), preview, watermark settings, camera sheet,
      Template Studio and the canvas editor; capture `docs/ui-audit/before/*.png` and
      `uiautomator` dumps. Evidence: 14 before screenshots, `docs/ui-audit/README.md` table.
- [x] 1.2 Compare three information architectures (photo-first / editorial / guided) and
      record the chosen hybrid with tradeoffs. Evidence: `docs/ui-audit/README.md` §2.

## 2. Report experience

- [x] 2.1 Workspace header + action pair + single `Detail laporan` entry + overflow menu.
      Evidence: `after/03-workspace.png`, `quickBuilderRevisionCreatesProjectReportAndBrandedPdf` PASS.
- [x] 2.2 2-up photo grid with order/category badges; per-photo controls move to the viewer
      (order, `Tampilan` sheet, category, caption, pair, delete).
- [x] 2.3 Single data-entry screen with section grouping, always-visible examples, pinned save,
      ordered combined write (details then fields on the new revision).
      Evidence: `after/05-detail-form.png`, save assertions in the Quick Builder test.
- [x] 2.4 Empty state: `Belum ada foto` + one sentence + `Ambil foto`.
- [x] 2.5 Report row: one title, one meta line, status pill; `DRAFT` → `Draf`.

## 3. Preview and export

- [x] 3.1 Document-first layout: metadata card removed, title in the bar, `1 / N`, zoom stepper,
      technical metadata in `⋯`.
- [x] 3.2 Single warnings review panel with `Terima semua peringatan`; per-warning ids,
      acceptance state and revision binding preserved (no implicit acceptance).
- [x] 3.3 Copy: `PDF siap · N halaman.`, `PDF tersimpan aman di perangkat ini.`,
      `Buat ulang PDF`; byte counts removed from the default surface.
- [x] 3.4 Pin the export/share action to a fixed bottom bar so it never needs scrolling on
      long reports. Evidence: pinned bar with `preview-primary-action` reflects ready/exporting
      state via `rememberUpdatedState` (no recomposition loop); inline export controls remain
      below the document for destination/evidence actions.

## 4. Consistency, camera and studio

- [x] 4.1 Watermark positions as a 2 × 2 chip grid (fourth label visible at 360dp).
- [x] 4.2 Studio vocabulary pass: `Susunan halaman`, `Tambah`, `Simpan`, `Pratinjau isi`.
- [x] 4.3 Watermark settings prose trimmed; dropdown positions kept.

## 5. Document output

- [x] 5.1 Letterbox tone `#F7F8FA` instead of gray blocks in PDF and preview rendering.
- [x] 5.2 Portrait-dominant rows use 3:4 frames when the template pins no explicit style;
      explicit styles keep precedence (unit tests enforce both).
- [ ] 5.3 Replace table-style metadata blocks in built-in templates where plain metadata
      layout reads better (open; needs per-template art review with owner).

## 6. Verification

- [x] 6.1 `:app:testDebugUnitTest` — 252 tests PASS.
- [x] 6.2 Focused instrumented: Quick Builder revision, full user journey, destination
      provider failure — PASS after migrating the assertions to the new tags.
- [ ] 6.3 Full `ReportHomeInstrumentedTest` class + FontScale suite on API 36 (in progress).
- [ ] 6.4 Re-run API 24 font-scale suite.
- [x] 6.5 After screenshots captured (`docs/ui-audit/after/*.png`).

## 7. Records

- [x] 7.1 `docs/ui-audit/README.md` (audit, directions, before/after measurements, limitations).
- [x] 7.2 `DESIGN.md` updated with the implemented component contract.
- [ ] 7.3 Owner visual acceptance on the device (required before calling the redesign done).
