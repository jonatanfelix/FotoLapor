# V2-G08 Council — PDF Measurement and Compression

**Review state:** evidence reviewed; **G08 is not approved/closed**. This is one orchestrator applying the five required perspectives, not five independent reviewers. API36 only; no physical-device claim.

## Evidence considered

- Exact `ProductPdfExporter` matrix: 10/20/50/100/300 unique-image reports × Economy/Standard/High; all 15 outputs validated by the product-path instrumentation.
- 300 source SHA-256 values and 300 unique sampled decoded-pixel signatures.
- 300-High focused Perfetto trace: 250 ms `linux.process_stats` sampling; 1,468.3 MiB sampled process RSS and 1,407,527 KiB sampled PSS. Both are sampled values, not true peaks.
- 20-photo offline DocumentsUI → Android Sharesheet product E2E; related Story 1.9 recovery/cancel/retry and Story 1.11 low-storage retry evidence.
- Retained host-space test failure and only the two failing 300-photo cases rerun after evidence storage recovery.

Detailed commands, inputs, all 15 rows, caveats, hashes and paths: `PDF_BENCHMARK_V2.md`.

## Perspectives and challenge loop

### Contrarian

**Challenge:** A large 300-row stress PDF is not, by itself, proof that the current engine is wrong. The three existing tiers already express an explicit resolution/size trade-off. Replacing `PdfDocument` or changing a default now would conflate a stress result with an owner-approved product budget.

**Revision:** Keep the renderer and tier defaults unchanged; treat 300-High as a resource-risk observation and preserve the current output-quality contract.

### First Principles

**Challenge:** The useful product question is whether reports can be produced, stored and shared offline, not whether every 300-photo report should be small. The owner requires unlimited local reports subject to device capacity; no numeric file-size threshold exists.

**Revision:** The 20-photo Standard save and system Sharesheet path is the representative share evidence; 300 photos remain stress characterization. No external platform size limit is inferred.

### Risk Officer

**Challenge:** 300-High reached 1,375.8 MiB sampled PSS in the matrix and 1,468.3 MiB sampled RSS in the focused trace. A 250 ms polling interval can miss shorter spikes, and one API36 emulator cannot characterize low-memory phones. Large output and memory pressure could cause export failure on some devices.

**Revision:** Record a real high-volume risk; do not claim bounded/constant memory or device safety. Keep the 300-High result visible and require a separately authorized, controlled compression/quality experiment before changing the production path. Do not fill storage or test on personal data.

### Operator

**Challenge:** A 20-photo report produced an 11-page PDF; actual offline save, grant release and Sharesheet presentation passed. At 300 High the PDF was 232.2 MiB and took 58.8 seconds in the matrix. These are materially different field-use cases.

**Revision:** Preserve Standard as current behavior. Explain the existing quality tiers truthfully; do not silently lower quality. No usability or physical-device conclusion is inferred from emulator-only evidence.

### Evidence Keeper

**Challenge:** The first matrix run is a real failed run, not a pass; an earlier Perfetto query also mislabeled raw byte counters as KiB. The 20-photo save wrapper does not expose an ADB process exit code.

**Revision:** Retain the first failure; report the later two-case rerun separately; use only the corrected Perfetto query (raw bytes converted to MiB using the official example); state `adbProcessExitCode=UNAVAILABLE` for the share run. Do not overwrite the raw diagnostic or miscount status.

## Decision

**Decision: KEEP CURRENT ENGINE / CURRENT QUALITY POLICY; NO PRODUCTION CHANGE. G08 EVIDENCE ONLY, NOT PASS.**

Reasons: the measured product engine successfully produces and validates the 15-case matrix, the 20-photo offline save/share path passed, and current tier behavior is measured. The evidence also identifies a substantial 300-High resource risk. No quality budget, compression acceptance, owner visual approval, or G01 closure authorizes a default change or rearchitecture.

A single export-only JPEG/resampling trial (V2-08-07/08) remains open. It should compare a named candidate against the same source fixture and product path, retain before/after PDF/page samples, measure output/time/memory, and explicitly assess image fidelity. Do not claim the current preset sweep is that experiment. G01 dependency and visual/quality sign-off remain unresolved.

## Dissent / unresolved

- No perspective recommends replacing the PDF engine now. Risk Officer dissent is limited to the high resource exposure: this should trigger a focused, approved follow-up before treating High as safe for constrained devices.
- True memory peak, frame-level UI responsiveness, low-memory physical-device performance and 300-photo behavior on real phones remain unverified.
- The initial `SyncFailedException` happened during test-only rendered-PNG `FileDescriptor.sync()`; host-space recovery followed by rerunning only the two failed cases supports host-space pressure, but no low-level `ENOSPC` errno was captured.
- The owner has not approved a numeric PDF size/memory budget or compression/quality loss. No JPEG candidate was implemented or measured.
- G01 decisions, required before/after compression sample, formal V1 PDF-P04–P07 Gate 2, and physical-device tests remain open. Physical testing stays `DEFERRED — OWNER APPROVED`.

**Council outcome:** `EVIDENCE READY FOR OWNER/DEPENDENCY REVIEW; G08 NOT APPROVED`. V1 Gate 2 stays `IN_PROGRESS`; no downstream gate status is changed.