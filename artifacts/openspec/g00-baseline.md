# G00 Baseline (OpenSpec implementation, 2026-12-10)

## Checkout reconciliation
- Package pinned commit: `dccdffc74191444cd7aad3d0ecacef72282622b0` — **not present** in this repo's object store (`git cat-file` fails).
- Actual HEAD: `05411087d4d045bf61b6ad76f21ee18447a71d60` ("chore: snapshot FotoLapor BMAD baseline") plus a large uncommitted worktree (all post-baseline feature work: template builder redesign, FigCraft HOME_C implementation, editor chip rail, preview enlargement, Craft Anything/Inspector experiments at D:\app).
- Reconciliation method: package audit claims were re-verified against current source file-by-file (problem register P01-P23 cross-checked in code) rather than trusting the pinned tree. No source was reset; historical data untouched.
- Package integrity: ZIP extracted to `openspec-package/`; all 138 SHA-256 checksums verified OK. `openspec/` merged into repo root (no pre-existing openspec dir); official `@fission-ai/openspec@2.3.0` validates 16/16 strict.

## Tooling (verified, no installs needed except noted)
- Node 24.11.0 (>= 22.20 required), npm 11.6.1, Git 2.51.2, Python 3.12.9, JDK 17.0.20.1.
- Android SDK: platform android-36, build-tools 35.0.0. AVDs: FotoLapor_API36 (pre-existing), FotoLapor_API24 (created this session from system-images;android-24;google_apis;x86_64 rev27 via sdkmanager).
- Emulators booted for tests: emulator-5554 (API36, GUI), emulator-5556 (API24, headless).
- FigCraft 0.20.0 + headless MCP (25 tools, smoke PASS 2026-12-10 earlier session), mobile-mcp 0.0.7 (9 tools, PASS), Maestro 2.13.0 local at C:\Users\jonatan\tools\maestro (smoke PASS). Design skills installed under ~/.agents/skills (see artifacts/redesign-protocol/01-environment-inventory.md).

## Baseline test evidence (before C01/C02 changes)
- Focused unit suites (LayoutPlan, CanvasPage, PhotoFlowMapping, ReportPreviewCompiler, TemplateDocumentStore): PASS.
- Full unit suite: PASS (also re-run PASS after C01 and after C02).
- Instrumented focused: TemplateLibraryInstrumentedTest 16/16 PASS (API36, after FigCraft redesign; re-run PASS after C01), Palette/Canvas suites PASS on API36+API24 (post-C01, listed per-change).
- Maestro smoke (launch + assert FotoLapor + screenshot): PASS API36.
- Known pre-existing failures (not caused by C01/C02, verified by isolation runs): several ReportHomeInstrumentedTest camera/dashboard tests fail at "Lanjutkan laporan aktif"/active-session assumptions because current product behavior requires explicit active selection (select-active button) while those tests assume auto-activation on save; CanvasPdfExportTest.savedCanvasPageReachesThePdfAtItsNudgedPosition depends on CanvasTemplateUiTest running first in the same install (passes when ordered after it on clean storage). Package audit's historical count (143 PASS / 37 FAIL / 10 SKIP) was not re-measured in full; full instrumented regression is gated to C07 task 3.2.

## Limitations carried forward
- Physical-device camera/GPS/Keystore validation deferred per register L09 (emulator evidence only).
- API24 google_apis image has no Play Store (LicenseChecker stub only); APKs sideloaded via adb.
- Gate 2 remains IN_PROGRESS per BMAD records; this baseline does not change it.
