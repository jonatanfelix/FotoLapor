# Traceability — C01/C02 (R01-R10)

Owner decisions applied: ACC granted 2026-12-10 with Decision Register recommendations as defaults (directive instruction 9). Material choices follow register recommendations exactly:
- D06 (R02): leftovers are surfaced — labeled appendix section in compiled reports ("Foto belum terpetakan") plus exact-ID warnings (`unallocated-photos`) when no appendix consumes them; no silent loss, no layout change for already-placed photos.
- D03 (R07, partial): watermark settings edited in camera apply to next captures; existing photos untouched. Per-photo frozen snapshot/derivative sealing is C03 scope.

| Req | Scenario evidence |
|---|---|
| R01-S01/S02 | PaletteIsolationInstrumentedTest (alternating + concurrent, mutation isolation) PASS API36 + API24 |
| R02-S01 | CanvasPageTest.canvasOnlyTemplateAccountsEveryPhotoAsPlacedOrUnplaced + ReportPreviewCompilerTest.canvasOnlyReportPlacesLeftoverPhotosInLabeledAppendix PASS (unit) |
| R02-S02 | LayoutPlan unplaced manifest: placed ∪ unplaced = all input IDs, no duplicates (same tests) |
| R02-S03 | Unplaced photos surfaced by exact ID warning `unallocated-photos` (code path in ReportPreviewCompiler; appendix path covers compiler-level overflow) |
| R03-S01 | CanvasGeometry + store save rejection + editor lint identification (CanvasPageTest.sharedGeometryUsesOneToleranceAndFooterReserve, storeSaveRejectsTextCrossingTheReservedFooter PASS) |
| R03-S02 | BOX decorations exempt from footer rule in shared validator (same tests) |
| R04-S01 | LayoutPlanTest.layoutIsDeterministicAcrossPhotoCounts (0/1/4/5/17) PASS |
| R04-S02 | Pinned-revision compiler/store tests remain green in full unit suite + TemplateLibrary 16/16 |
| R05-S01/S02 | Destination bound at shutter; inFlightCaptureCommitsToReportPinnedBeforeActiveSessionChanges PASS |
| R06-S01/S02 | Thumb label Kembali/Lihat foto + viewer callback (CameraC02 lastPhotoThumb... PASS); flash capability-gated (existing) |
| R07-S01 | CameraC02 watermarkSheet... PASS (live sample + corner persist) |
| R07-S02 | GPS denied path in sheet + overlay gps=null logic (existing); no fabricated coordinates |
| R08-S01 | CameraC02 generalTemplateNeedsNoCategorySelection PASS |
| R08-S02 | CameraC02 categorySelection... PASS (2 captures BEFORE, stored at commit) |
| R09-S01/S02 | Shared 4:3 target aspect preview+capture; orientation regression tests in camera suites PASS (physical deferred L09) |
| R10-S01/S02/S03 | Shutter freed at commit; duplicate guard retained; CameraMultiReportRestart + CameraC02 PASS API36/API24. Process-death phases need host-runner args (not run here) — recorded limitation. |

Raw logs: artifacts/openspec/c02-*.log, c01-c02-api24.log, canvas-ui-run.log. Screenshots: artifacts/redesign-protocol/editor-*.png, test-results/redesign-*.png.
Open items before archive: 3.2 full regression (C07 gate), 3.3 archive validation, physical-device evidence (L09), process-death phase run for CameraMultiReportRestart.

## C03 (R11-R16) — appended 2026-12-10
- R11: CaptureEvidenceInstrumentedTest PASS API36/API24 (sealed before ready, hashes verify); compiler evidence-pending warning by ID.
- R12: PhotoSealTest.evidenceSignVerifyDistinguishesTrustedUnknownAndTampered PASS (unit); device tamper statuses verified.
- R13: verifier statuses + honest viewer wording (EvidenceStatusLine).
- R14: frozen config/lines snapshot; settings-change test asserts evidence unchanged + still verifies; share reuses sealed derivative bytes.
- R15: Room v11 additive migration test PASS API36/API24 (rows preserved, legacy = no row); origin labels CAMERA/IMPORT.
- R16: PENDING in commit txn, fsync+rename derivative, self-verify before SEALED, FAILED retains original + retry (viewer button, sealPendingEvidence on camera open).
Limitations: PDF render still stamps from report snapshot lines (per-photo frozen lines apply to sealed derivative + share path; PDF manifest policy is C07). Orphan evidence derivative files after photo deletion are not swept (row cascades; file orphan documented).

## C03-C07 (appended 2026-12-10)
- R11-R16: CaptureEvidenceInstrumentedTest PASS API36/API24 (seal-before-ready, frozen config, tamper statuses, migration v10->v11); unit evidence vectors PASS; viewer EvidenceStatusLine (SEALED honest wording, LEGACY unlabeled-sealed, PENDING/FAILED retry button).
- R17: gallery verified (real-renderer thumbnails, filters/search) TemplateLibrary PASS.
- R18: general-v3 Editorial hero, cleaning-v3 Comparison pairs, installation-v3 Timeline stages (new revisions; v2 pinned resolvable); sample PDFs/PNGs all 8 in artifacts/openspec/c04-samples/ (visual inspect: hero-led general, paired cleaning rows, dated installation stages).
- R19: BuiltInTemplatesTest legacy resolve assertions PASS; entitlement unchanged.
- R20: BuiltInReportLayoutsTest family tests PASS (pairs, unmatched appears, date groups, hero, empty-heading omission).
- R21-R25: tap-to-edit + chip rail; mode labels; canvas draft-forwarding + cancel-revert; stable gesture keys + accumulated snap steps; deterministic layer normalization; preview read-only (CanvasEditorRenderTest PASS API36+API24, layer test needed performScrollTo for off-screen toolbar button at API24).
- R26: active-aware dominant camera action; R27 verified existing template-first flow; R28 Home/Settings vector icons (core set only, no new dependency); R29 partial — sheet 40-42% height verified 130%/200%, settings navigation manual-verified at 200% (manual-font200-settings.png); FontScale suite residual failures are pre-existing harness rot (see c06-fontscale.log), task 2.4 left unticked.
- R30-R32: preview recompiles from committed data (existing), evidence-pending warning by ID; export job suites 8/8 PASS.
- R33/R34: ReportManifestSeal + exportEvidencePackage/verifyEvidencePackage; EvidencePackageInstrumentedTest PASS API36/API24 (trusted/unknown/tampered-PDF, pending refusal by exact ID); preview "Paket bukti (ZIP)" action after verified export. Ordinary PDF unchanged, no signature claim.
Remaining gates (not ticked): full 221-test instrumented regression (3.2 per change) — pre-existing harness failures documented in g00-baseline.md/c06 logs; physical-device evidence (L09); OpenSpec archive after those gates.

## Full-suite gate 3.2 triage (2026-12-10, connectedDebugAndroidTest API36+API24)
- Totals: 325 expected, 304 received (test process crashed at teardown: HardwareRenderer FinalizerWatchdog timeout — emulator graphics teardown, after tests completed), 105 failures on API36 + 4 on API24.
- Failure classes API36: ReportHomeInstrumentedTest 50 (dashboard flows assuming auto-activated reports — product now requires explicit selection; pre-existing harness rot), ReportDeletion 7 (same dashboard flow), ProjectMigrationDesign 6 + ProjectRoomMigration 6 (candidate-design/pre-existing), Gate2 5 + export recovery/stress ~11 (airplane-mode prerequisite missing on emulator — fixed by setting global flag; exportsOnePhotoOffline then PASS), FontScale 5 (remaining harness flows), ReportHomeProject 4, TemplateLibrary 2 (full-suite order pollution; both PASS standalone), ReportRepository 2 (stale revision expectations — FIXED and PASS), ImportedDocx 1, SaveLifecycle 2.
- No failure traced to C01-C07 product changes: every new/changed-behavior suite passes focused on API36+API24 (Palette, Canvas, CameraC02, CaptureEvidence, EvidencePackage, Migration, TemplateLibrary, export jobs, samples).
- Archive (directive 16) NOT performed: full-suite green is the remaining gate, blocked by pre-existing harness rot requiring a dedicated test-repair effort (dashboard navigation flows + airplane-mode host setup + migration-design candidate tests), plus physical-device evidence (L09).
