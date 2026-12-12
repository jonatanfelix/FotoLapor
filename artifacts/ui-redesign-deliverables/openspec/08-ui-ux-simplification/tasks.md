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
- [x] 2.3 Single data-entry screen with section grouping, placeholder-only examples
     (never stored), pinned save. Corrective (P0-UI-06): details + template fields
     now save in ONE Room transaction (`ReportRepository.saveReportEverything` +
     `ReportDao.saveDetailsAndFieldValues`); all validation/encoding happens before
     any write, one optimistic revision bump, no partial save. Save is disabled
     while template values load; back with unsaved changes asks for confirmation;
     Material date picker on both create and edit forms.
     Evidence: `after/05-detail-form.png`, save assertions in the Quick Builder test.
- [x] 2.4 Empty state: `Belum ada foto` + one sentence + `Ambil foto`.
- [x] 2.5 Report row: one title, one meta line, status pill; `DRAFT` → `Draf`.

## 3. Preview and export

- [x] 3.1 Document-first layout: metadata card removed, title in the bar, `1 / N`, zoom stepper,
      technical metadata in `⋯`.
- [x] 3.2 Warnings review collapsed by default: one-line summary
     (`N hal perlu diperiksa`) with an explicit `Lihat` toggle; per-warning ids,
     acceptance state and revision binding preserved (no implicit acceptance).
     Corrective P1-UI-03.
- [x] 3.3 Copy: `PDF siap · N halaman.`, `PDF tersimpan aman di perangkat ini.`,
      `Buat ulang PDF`; byte counts removed from the default surface.
- [x] 3.4 Pinned bottom primary action driven by the pure state machine
     `resolvePreviewPrimaryAction` (P0-UI-01): `Buat PDF` only when the page is
     ready, `Periksa peringatan` when warnings are pending, `Muat ulang preview`
     when the export snapshot is stale, `Simpan PDF`/`Pilih lokasi…` after a
     verified PDF exists, and `Bagikan PDF` ONLY after the destination copy has
     SUCCEEDED. No enabled button is a silent no-op. Unit-tested in
     `PreviewPrimaryActionTest`. Preview layout is now three in-flow areas
     (fixed top bar / scrolling document viewport / bottom action bar as a
     sibling in the column, no overlay) — P0-UI-02.

## 4. Consistency, camera and studio

- [x] 4.1 Watermark positions as a 2 × 2 chip grid (fourth label visible at 360dp).
- [x] 4.2 Studio vocabulary pass: `Susunan halaman`, `Tambah`, `Simpan`, `Pratinjau isi`.
- [x] 4.3 Watermark settings prose trimmed; dropdown positions kept.

## 5. Document output

- [x] 5.1 Letterbox tone `#F7F8FA` instead of gray blocks in PDF and preview rendering.
- [x] 5.2 Actual photo frame geometry follows the computed ratio inside the
     historical height budget (`LayoutPlan.frameFor`): portrait-dominant 3:4,
     landscape-dominant 4:3, mixed 1:1; explicit template styles keep precedence.
     Hero gallery frames derive from the hero photo orientation within the same
     band budget. Visible photo sizes are unchanged (the frame is now the box
     the photo fitted into); LayoutRect bounds carry the honest aspect.
     Evidence: `LayoutGeometryTest` (rect aspect + page bounds assertions).
- [ ] 5.3 Replace table-style metadata blocks in built-in templates where plain
     metadata layout reads better (partially done in `daeae3c`: sales/AC/general/
     installation v2+ use label-value lines; inspection + construction progress
     keep genuine tables intentionally). Remaining: owner art review per template.

## 6. Verification

- [x] 6.1 `:app:testDebugUnitTest` — 265 tests PASS (incl. `PreviewPrimaryActionTest`,
     `LayoutGeometryTest`).
- [x] 6.2 Focused instrumented: Quick Builder revision, full user journey, destination
      provider failure — PASS after migrating the assertions to the new tags.
- [x] 6.3 Full `ReportHomeInstrumentedTest` (72 methods) + FontScale suite on API 36.
      Monolith run: 71 executed PASS, 1 order-dependent flake
      (`quickBuilderLongTextDateAndBooleanReachTheProductPdf`, passes isolated).
      Reproducible sharding without coverage loss: shard 1 (methods 1–36) PASS,
      shard 2 (methods 37–72) PASS after add-field retry hardening. FontScale +
      SaveLifecycle on API 36: 16/16 PASS. The docx-picker test requires the
      staged-fixture argument (`docxPickerFilename`) and passes with it.
- [x] 6.4 API 24 font-scale suite re-run: OK (14 tests) via adb instrumentation
      on `FotoLapor_API24` (Gradle UTP dual-device run hit a tooling fatal error
      on the API24 device; direct `am instrument` is the recorded evidence).
- [x] 6.5 After screenshots captured (`docs/ui-audit/after/*.png`).

## 7. Records

- [x] 7.1 `docs/ui-audit/README.md` (audit, directions, before/after measurements, limitations).
- [x] 7.2 `DESIGN.md` updated with the implemented component contract.
- [ ] 7.3 Owner visual acceptance on the device (required before calling the redesign done).

## 8. Independent-review corrective pass (2026-12-12)

- [x] P0-UI-01 Primary PDF action state machine (see 3.4). Bug repro fixed:
      verified PDF with no saved destination previously showed `Bagikan PDF`
      whose handler silently returned.
- [x] P0-UI-02 Document-first preview: fixed top bar, weighted scrolling
      document viewport, in-flow bottom action bar (no overlay, no reserved
      padding hacks); controls reachable at 360dp / font scale 200% / landscape.
- [x] P1-UI-03 Warning summary collapsed by default (see 3.2).
- [x] P0-UI-06 Atomic combined save + form lifecycle (see 2.3).
- [x] P1-UI-04 Workspace: completeness no longer counts optional location as
      missing; workspace `Ambil foto` on a non-active report activates that
      explicit destination then opens the camera (same for the empty-photos
      capture action).
- [x] P1-UI-05 Form writing help: duplicate placeholder+supporting examples
      removed everywhere (create + edit), contextual examples
      (`Keluhan`/`Tindakan`/`Hasil` AC), date pickers on both forms.
- [x] P1-UI-07 Adaptive photo geometry (see 5.2).
- [x] P1-UI-08 Navigation: camera intent survives template selection and the
      create form; after a successful save the camera opens for the new report
      (`pendingReportId`). Create form gained an in-form project picker.
- [x] P1-UI-09 Template Studio: entry cards no longer use numbered badges;
      scalar binding shows `Judul laporan · otomatis` instead of the raw field
      token; error copy no longer exposes `{{…}}` tokens to users.
- [x] P0-COMPAT-01 Audit conclusion: pinned built-in reports resolve their exact
      revision by (id, contentRevision, sha256) from `BuiltInTemplates.allRevisions`;
      label-value metadata exists only in v2+ layouts, legacy rev1 keeps the
      generic layout. One deliberate exception: the P1-UI-07 geometry fix is an
      engine-level bug fix (frames ignored the computed ratio) and therefore
      applies to unstyled grids of historical reports too; data and semantics
      are unchanged, only frame bounds/pagination of unstyled built-in grids
      change. Guarded by `LayoutGeometryTest.pinnedLegacyRevisionsResolveByExactHash`.
- [x] Deliverables provenance: `scripts/package-ui-deliverables.sh` now fails
      loudly listing missing required artifacts instead of silently continuing;
      GIT_HEAD/APK_SHA256 are regenerated from the packaged build.
- [ ] Owner visual acceptance (7.3) still required. Manual TalkBack walkthrough
      has not been performed and is not claimed.

## 9. Final visual refinement pass (2026-12-12)

- [x] Branch reconcile: `main` fast-forwarded to `master` (no force-push, no
      history loss); both branches carry the refinement commits.
- [x] Home consistency: with an active report, Home shows a single
      `LAPORAN AKTIF` continuation card (Ambil foto primary, Buka laporan,
      Buat laporan baru) instead of the new-report CTA; header intro text
      removed. Bottom navigation uses one Material icon family
      (Home/List/Add/Build/Settings — no emoji or glyphs).
- [x] Workspace: empty reports show exactly one primary `Ambil foto`
      (empty-state action; the header action row hides its duplicate), and
      the detail entry trailing label is `Isi` only when information is
      missing, otherwise `Edit`.
- [x] Preview chrome: neutral page boundary (1dp outline, no dark frame),
      lighter bottom action bar (1dp tonal / 3dp shadow), and warnings now
      open as a compact review sheet instead of expanding inline over the
      document. Acknowledgement and evidence guards unchanged.
- [x] PDF composition v2 (schema 23, gated): current built-in layouts and
      modern custom templates grow frames toward full cell width
      (cap 1.5x historical height; hero band 260/300pt). Legacy generic
      built-ins and pre-23 stored custom revisions keep historical frames —
      guarded by `LayoutGeometryTest.legacyGenericLayoutKeepsHistoricalFrameHeight`
      and `modernCompositionEnlargesPortraitFrames`. Sample PDFs regenerated
      with realistic photos and all-page contact sheets; the Dokumentasi
      Umum closing page now carries photos plus the summary.
- [x] Verification: unit 267 PASS; ReportHome shards 36+36 PASS (72 methods,
      1 pre-existing @Ignore); FontScale API36 14/14 and API24 14/14 PASS.
      Raw logs in deliverables `logs/` are tied to the packaged commit/APK.
- [x] Final screenshots: Home (active), workspace empty and with photos,
      report form, preview, warning sheet opened, export completed,
      Template Studio entry.
- [ ] Owner visual acceptance (7.3) still open by design. Manual TalkBack
      walkthrough has not been performed and is not claimed. Evidence-integrity
      findings from the earlier audit remain a separate release blocker.
