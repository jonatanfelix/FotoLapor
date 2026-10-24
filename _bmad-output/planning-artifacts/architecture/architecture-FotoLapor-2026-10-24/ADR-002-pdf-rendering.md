# ADR-002: PDF Rendering Backend for the POC

- **Status:** Proposed experiment; not a production-performance decision
- **Date:** 2026-10-24
- **Scope:** Offline PDF generation from a shared Layout Plan

## Context

The product needs local PDF output with page-flowing repeated photos and an unremovable per-page footer. Android's native `PdfDocument` is available from API 19 and draws one page at a time, but it is not thread-safe and the API does not promise constant-memory behavior for a completed multi-page document. The WorkManager candidate is stable 2.12.0, but that library does not make a live PDF object resumable.

## Decision (Provisional)

Use Android `PdfDocument` as the first emulator POC backend because it avoids a separate PDF runtime dependency and can draw native text, images, tables, and the mandatory footer. Render in a worker, consume sampled images one at a time, serialize access to each document, and write only to a private temporary output until generation completes. Measure total process memory as well as image decode memory.

If a measured resource or fidelity budget fails, evaluate a separately licensed/compatible backend before shipping. Do not interpret per-page API calls as proof of bounded total memory.

## Consequences

- The layout/render interface remains backend-neutral so the PDF backend can be replaced without changing template semantics.
- The export job stores status/progress and regenerates from a stable report revision after process death; it does not resume an open document.
- A user-started export continues when the app is backgrounded through a WorkManager foreground worker; its notification carries progress and a cancel action where notifications are permitted. Local PDF generation fits Android's documented `dataSync` FGS use cases for local file processing/export. Declare the target-appropriate type/permissions; if the OS stops the worker, preserve the snapshot and resume only through explicit recovery/retry.
- A verified private PDF waits for a destination in `AWAITING_DESTINATION`; picker dismissal is recoverable. For deferred SAF copy, retain only returned read/write flags via `takePersistableUriPermission` when the provider granted persistability; if not, copy promptly while the temporary grant is valid and do not queue a deferred copy. A lost/revoked URI grant becomes `DESTINATION_PERMISSION_REQUIRED`, and a failed copy is not success. Retain the private PDF, release retained grants at terminal completion/cancellation, and require destination reselection where needed.
- No actual PDF, page count, memory, time, PDF size, screenshot, or open-file test exists yet because the Android build/emulator toolchain is absent.

## Revisit Conditions

Revisit after running 10/50/100/300 photo tests on a named emulator profile. Replace this candidate only with recorded evidence that the chosen backend passes the footer/layout tests and the numeric RAM/time/file-size limits established before Gate 5. Preserve the user's offline requirement and mandatory footer in any replacement.

## Evidence

- [Android PdfDocument API](https://developer.android.com/reference/android/graphics/pdf/PdfDocument)
- [WorkManager persistent-work guide](https://developer.android.com/develop/background-work/background-tasks/persistent)
- [Android long-running WorkManager and foreground notification guidance](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) · [foreground service type `dataSync`](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Template Engine](TEMPLATE-ENGINE.md) · [Test Strategy](TEST-STRATEGY.md)