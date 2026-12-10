# ADR-002: PDF Rendering Backend for the MVP

- **Status:** Approved scoped MVP backend; performance/recovery claims remain unverified
- **Date:** 2026-10-24
- **Scope:** Offline PDF generation from a shared Layout Plan

## Context

The product needs local PDF output with page-flowing repeated photos and an unremovable per-page footer. Android's native `PdfDocument` is available from API 19 and draws one page at a time, but it is not thread-safe and the API does not promise constant-memory behavior for a completed multi-page document. The WorkManager candidate is stable 2.12.0, but that library does not make a live PDF object resumable.

## Decision (Approved MVP Baseline; Resource Limits Open)

Use Android `PdfDocument` as the first MVP backend because it avoids a separate PDF runtime dependency and can draw native text, images, tables, and the mandatory footer. The API36 20-photo offline fixture passed; render in a worker, consume sampled images one at a time, serialize access to each document, and write only to a private temporary output until generation completes. Measure total process memory as well as image decode memory before setting scale claims.

If a measured resource or fidelity budget fails, evaluate a separately licensed/compatible backend before shipping. Do not interpret per-page API calls as proof of bounded total memory.

## Consequences

- The layout/render interface remains backend-neutral so the PDF backend can be replaced without changing template semantics.
- The export job stores status/progress and regenerates from a stable report revision after process death; it does not resume an open document.
- A user-started export continues when the app is backgrounded through a WorkManager foreground worker; its notification carries progress and a cancel action where notifications are permitted. Local PDF generation fits Android's documented `dataSync` FGS use cases for local file processing/export. Declare the target-appropriate type/permissions; if the OS stops the worker, preserve the snapshot and resume only through explicit recovery/retry.
- A verified private PDF waits for a destination in `AWAITING_DESTINATION`; picker dismissal is recoverable. For deferred SAF copy, retain only returned read/write flags via `takePersistableUriPermission` when the provider granted persistability; if not, copy promptly while the temporary grant is valid and do not queue a deferred copy. A lost/revoked URI grant becomes `DESTINATION_PERMISSION_REQUIRED`, and a failed copy is not success. Retain the private PDF, release retained grants at terminal completion/cancellation, and require destination reselection where needed.
- Historical proposal-time gap: no actual PDF or emulator evidence existed before the initial API36 experiment. The 2026-11-06 run below is an earlier 8-page fixture result; the final host-clock run is documented at the end of this ADR.

## Revisit Conditions

Revisit after running 10/50/100/300 photo tests on a named emulator profile. Replace this candidate only with recorded evidence that the chosen backend passes the footer/layout tests and the numeric RAM/time/file-size limits established before Gate 5. Preserve the user's offline requirement and mandatory footer in any replacement.

## Evidence

- [Android PdfDocument API](https://developer.android.com/reference/android/graphics/pdf/PdfDocument)
- [WorkManager persistent-work guide](https://developer.android.com/develop/background-work/background-tasks/persistent)
- [Android long-running WorkManager and foreground notification guidance](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) · [foreground service type `dataSync`](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Template Engine](TEMPLATE-ENGINE.md) · [Test Strategy](TEST-STRATEGY.md)

## Historical Evidence Update — 2026-11-06 (superseded by host-clock final run)

- `PdfDocument` produced an offline 8-page, 153,360-byte PDF from 20 mixed-orientation fixtures; `PdfRenderer` opened/rendered each page; the mandatory `Generated with FotoLapor` footer was manually visible on all pages.
- A regression check reproduced transparent page background (`0` pixel) before the renderer was corrected to paint white. The new instrumentation assertion now requires an opaque white page background.
- Earlier run note: Gradle removed that run's app-scoped output path, so its benchmark JSON/PDF/screenshots were not retained at that point. The later host-clock API36 AVD run saved its PDFs, screenshots, benchmark JSON, and logs under `test-results/gate-2/`; PSS remains sampled process memory, not continuous peak or app-only.
- The engine still writes a temporary PDF then verifies it with `PdfRenderer`; export cancellation, low storage, SAF copy, and restart recovery are not implemented/tested in this POC.
- At that historical update, the API36 10/50/100/300 scale had been characterized, but device-independent resource limits were not set; cancellation, low-storage, SAF copy, and restart recovery remained unverified. The final host-clock measurements and current status are recorded in the latest section below.

## Historical Evidence Update — 2026-10-24 host-clock checkpoint (superseded by final run)

- After direct APK/test-APK installation on the API36 AVD, the complete instrumentation run passed 9/9 in airplane mode. The 20-photo DOCX fixture produced an 8-page, 153,360-byte PDF; `PdfRenderer` opened every page and all eight rendered screenshots showed the required footer without visible overlap.
- Durable 10/20/50/100/300 PDFs, page renders, and measurements are under `test-results/gate-2/avd-20261024-*`; benchmark summary is `test-results/gate-2/benchmark-20261024.md`. The 10/50/100/300 max sampled process PSS values were 135,130/178,335/165,980/294,398 KB after per-photo decode samples. This is not a continuous peak or Java-heap measurement.
- At this checkpoint, physical handset installation was not verified and only the API36 AVD had run Gate 2. This was superseded later on 2026-10-24: the Infinix passed Wi-Fi APK transfer/install, launch, screenshot, and minimal UI test. Physical DOCX/PDF/offline, low-storage, cancellation, SAF-copy, and restart recovery remain open.

## Previous Evidence Update — final host-clock run 2026-10-24

- Final strict-footer API36 AVD instrumentation passed 9/9 in airplane mode. The BMAD 20-photo DOCX produced a 9-page, 154,876-byte PDF; import 66 ms and export 377 ms. Every page passed exact binary footer-mask comparison with zero pixel mismatches and manual review.
- Latest 10/50/100/300 synthetic exports took 189/754/1,389/4,869 ms and produced 5/20/39/114 pages. PDF sizes: 93,734/344,134/654,208/2,113,439 bytes. Maximum sampled process PSS: 141,368/179,329/170,751/298,531 KiB; discrete PSS is not continuous peak or Java heap.
- Final strict artifacts: `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/`. The same current APK passed Wi-Fi transfer/install/launch and physical minimal UI validation; the handset’s DOCX/PDF flow and offline mode remain untested.
- Formal Gate 2 remains IN_PROGRESS. No low-storage/cancel/restart/SAF recovery or target-device resource budget is claimed; API page-at-a-time behavior does not prove constant memory.


## Follow-up Evidence — physical API33 and final API36 run (2026-10-25 status update)

- The final API36 instrumentation suite passed 15/15 in 10.574 s; the offline 20-photo BMAD DOCX produced a 9-page PDF with the required footer verified on every page. Synthetic 10/50/100/300 AVD exports completed in 189/754/1,389/4,869 ms; maximum sampled process PSS was 141,368/179,329/170,751/298,531 KiB. These are discrete samples, not continuous peak or Java-heap measurements.
- Physical API33: 10/50/100 synthetic exports took 364/1,379/2,729 ms and produced 5/20/39 pages, 245,689/495,915/805,526-byte PDFs; maximum sampled process PSS was 97,188/158,789/236,012 KiB. The 513-entry limit and duplicate central-directory name rejection tests also passed (1/1 each). All PDF pages were opened and footers checked; 100-photo first/last pages were manually reviewed. The earlier 20-photo engine POC passed. Airplane mode remained off; physical offline, app-only/peak memory, cancellation, low-storage, SAF copy, and restart recovery remain unverified.
- Retain `PdfDocument` as the measured POC backend, not as proof of constant memory or production recovery. Formal Gate 2 remains `IN_PROGRESS`; evidence is under `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/` and `test-results/physical-device/gate2-poc-infinix-20261024/`.

## Follow-up template-image resource evidence — 2026-11-06

- The scoped `PdfDocument` backend is unchanged. Template-image rendering now uses an LRU cache capped at 4,000,000 retained pixels, a 4,000,000-pixel maximum per decoded bitmap, and a 32,000,000-pixel cumulative decode budget per export. LRU refresh/eviction, cumulative-budget rejection, bitmap recycling on eviction/close, and temporary-PDF removal after a render exception have instrumented coverage.
- Latest synthetic 20-photo API36 offline output: 9 pages, 149,486 bytes; 22 ms import, 150 ms export. Physical API33 output: 9 pages, 301,697 bytes; 60 ms import, 323 ms export. Each benchmark records only two PSS snapshots; neither is a continuous or app-only peak measurement. Evidence: `test-results/gate-2/template-review-20261106/android-body-inline-image-evidence.md`.
- At this earlier template-image-resource checkpoint, the injected failure occurred in the photo callback before the template-image cache was populated; finalization/rename/close failure injection remained untested at that time. `PdfDocument` page sequencing and these cache caps do not establish constant total process memory. The physical run remained online; formal Gate 2 remains `IN_PROGRESS`.

## Follow-up finalization-failure evidence — 2026-11-06

- `PdfExportEngine.export` was not changed. `Gate2InstrumentedTest#deletesTemporaryPdfWhenFinalDestinationCannotBeReplaced` verified that, after serialization and page-count validation, a forced rename/finalization failure preserves a pre-existing destination directory and its regular sentinel file (path/name/bytes) and removes the sibling temporary PDF.
- The focused case passed 1/1 and the complete offline API36 instrumentation suite passed 57/57; JVM tests passed 47/47. APK identities and raw build/install/preflight/postflight/test logs are in `test-results/gate-2/template-review-20261106/export-finalize-sentinel-filetype-*`. Fresh adversarial review found no findings.
- This does not test close failure, low storage, cancellation/restart, durable product recovery, physical API33 finalization or constant-memory behavior. Formal Gate 2 remains `IN_PROGRESS`. The dedicated one-photo synthetic PDF regression is verified on offline API36 only; realistic field-photo coverage is the next bounded test.

## Follow-up one-photo PDF evidence — 2026-11-06

- `PdfExportEngine` and the `PdfDocument` backend were unchanged. The API36 instrumentation POC now exports exactly one synthetic `P01` photo, asserts one plan placement, one bitmap callback and one exported page, opens the PDF via `PdfRenderer`, checks source-derived glyph/background raster pixels, checks the mandatory footer, and verifies unchanged source bytes and bitmap recycling.
- Blank-marker and one-bright-pixel negative controls pass after a red-before review fix. Focused cases passed 1/1, full offline API36 instrumentation passed 60/60, JVM tests passed 47/47, and fresh adversarial review found no actionable findings. Output/benchmark and APK identities: `test-results/gate-2/template-review-20261106/single-photo-source-raster-evidence.md`.
- Export took 29 ms for this synthetic fixture; sampled PSS maximum was 124,208 KiB, which is not continuous peak memory. The run does not establish real-photo performance or physical-device behavior. Next: characterize the recorded CC0 field-work photos and pagination offline on API36; preserve formal Gate 2 `IN_PROGRESS`.
