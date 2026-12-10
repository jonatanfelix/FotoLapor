# FotoLapor Decision Log Index

Canonical architecture decisions, approval conditions and revisits: `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/DECISION-LOG.md`.

Current verified status and evidence links: `docs/EXECUTION_STATE.md`.

Current constraint: bounded OOXML parser → schema-versioned internal blocks → shared layout → Android `PdfDocument` remains the Gate 2 technical POC baseline. The documented body-inline PNG/JPEG subset now has schema-v2 importer/layout evidence; formal Gate 2 remains `in_progress`. No POI, poi-tl, or docx4j candidate is integrated. Gate 1 remains `approved_with_conditions`. Current dependency/license evidence is scoped to the debug app/test graphs at `docs/setup/DEPENDENCY-LICENSE-AUDIT.md`; it is not release legal clearance.

Do not record a product-story or gate approval here unless the canonical BMAD acceptance criteria and test evidence actually pass.

## Current verified decisions — 2026-10-25

- Keep the bounded OOXML → schema-versioned block model → shared layout → `PdfDocument` path as the POC baseline. The current Infinix API33 20-photo run passed; no DOCX library candidate was adopted.
- Keep official Wireless Debugging ADB plus `scripts/deploy-physical.ps1` as the primary deployment path. The current run passed without new pairing or handset-setting changes. The prior USB large-install root cause remains unisolated.
- Retain the focused `PdfExport.kt` fix that propagates output-stream callback write failures; the guarded API36 ENOSPC regression passed with no partial PDF and unchanged synthetic sources.
- These results do not close formal Gate 2 or mark a story complete. See `docs/engineering/GATE-2-FINAL-CHECKLIST.md` and `docs/EXECUTION_STATE.md`.
- The latest hybrid run `test-results/physical-device/hybrid-20261025-125002Z/` reverified build/install/test over pinned official Wireless ADB and used a fresh OMP child with the configured Android MCP for UI evidence. ADB client versions matched at 37.0.1; this does not identify the historical USB timeout. No helper alternative was installed and no phone setting changed.

## Owner-approved emulator-first execution — 2026-10-26

- **D-025 — Defer physical-device testing; use API36 AVD for development.** The project owner explicitly instructed that physical Infinix testing remain suspended until reauthorized. This changes scheduling only; physical-device requirements remain recorded and `DEFERRED — OWNER APPROVED`, not waived or passed. Formal Gate 2 remains `IN_PROGRESS`.
- `FotoLapor_API36` uses the detected `NYK NEMESIS` webcam as `webcam0` (`NV12`); AVD config sets `hw.camera.back=webcam0`. The live CameraX product path was manually exercised on API36 while airplane mode was enabled. Evidence: `test-results/story-1-2/api36/webcam-camera-verification.md`.
- Story 1.2 camera behavior remains scoped to API36 emulator evidence; no physical-camera claim follows.

## Story 1.2 capture-integrity disposition — 2026-10-26

- Implementation choice: once a validated CameraX JPEG is moved to its private destination, the Room insert/commit is non-cancellable; rollback restores the pending source only if the database transaction did not commit. Camera-scope cancellation removes only pending capture files, and stale `capture-*.jpg` files older than one hour are pruned when a new capture starts.
- After file/Room commit, success is surfaced before best-effort count/thumbnail refresh; a refresh error reports that the photo is saved rather than inviting a duplicate capture.
- Regression evidence: `test-results/story-1-2/api36/story12-focused-regression-suite.log` (`OK (6 tests)`); two-phase force-stop/reopen photo row/file/hash evidence is in `story12-photo-restart-*.log` and `photo-process-restart-verified.png`.
- This records implementation behavior, not a product-scope or Gate change. Gate 2 stays `IN_PROGRESS`; Story 1.2 remains in review pending targeted follow-up review; physical-device tests stay `DEFERRED — OWNER APPROVED`.

## Story 1.2 targeted review closure — 2026-10-26

- The independent follow-up reviewer found all four original Story 1.2 findings resolved and no new material defect inside the reviewed scope. Review evidence: `test-results/story-1-2/api36/independent-review-20261026-follow-up.md`.
- Record Story 1.2 `done` on API36 only; physical-device validation remains `DEFERRED — OWNER APPROVED`.
- This disposition does not close Story 1.1's review or formal Gate 2. Story 1.3 local-photo import is the dependency-next product story.

## Story 1.9 background export disposition — API36

- The product export uses the existing `ProductPdfExporter` renderer and a checksum-protected WorkManager job snapshot; foreground execution declares `dataSync`. The active API36 service dump confirmed `isForeground=true` and `types=0x00000001`; no renderer or DOCX contract was changed.
- Story 1.9 is VERIFIED PASS for the scoped API36 product acceptance; exact evidence and limits: `test-results/story-1-9/api36/story19-final-verification.md`.
- This implementation result does not close formal Gate 2 or waive its POC/Word/fidelity criteria. Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.