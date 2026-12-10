# ADR-003: Offline Local Data and Export Jobs

- **Status:** Approved local-first persistence/export architecture; implementation, backup rules, GPS handling, and recovery behavior remain unverified
- **Date:** 2026-10-24
- **Scope:** Report, template, photo, and export persistence

## Decision

The Android device is the source of truth. Room stores structured report/template/photo/export metadata; app-private files store immutable originals, derivatives, snapshots, and temporary output; DataStore is limited to small preferences. Repositories expose only local state. No network, account, sync, cloud-storage, AI/ML/LLM, advertising, analytics/telemetry (including local/offline), or backend adapter exists in MVP.

Use Android Photo Picker/SAF for user-selected input and SAF `CreateDocument` for PDF output. Copy imported photo bytes to app-private report storage for durable offline processing. Request only feature-specific camera/location permissions. Exclude reports, photos, templates, Room databases/sidecars, export snapshots, temporary outputs, and settings from both cloud backup and device-to-device transfer by default until an explicit owner-approved transfer policy exists; verify concrete Android backup/data-extraction rules. A user-started export continues in background through a WorkManager foreground worker with progress/cancel notification and target-appropriate `dataSync` service type; if stopped, recovery uses its saved snapshot. Per-report device-GPS and EXIF-GPS source opt-ins and GPS watermarking are separate and default off.

## Rationale

- This directly satisfies the product's offline/no-cloud requirement and avoids external state conflicts.
- App-private files avoid broad storage access while preserving the full-resolution original.
- Room and file storage fit distinct structured versus large-binary data; DataStore is only for small preferences.
- Persisted export jobs support app exit/reopen; retries regenerate from a stable revision instead of relying on in-memory state.

## Consequences

- Device loss, app removal, and excluded backup/transfer may lose unexported work. Explain this clearly and offer user-directed PDF export; device transfer requires a separate explicit product decision.
- Internal storage can fill; failure must preserve originals and never trigger silent cleanup.
- File and Room state cannot share one atomic transaction. File-first commit/status recovery and orphan handling must be tested.
- Device GPS, EXIF GPS extraction, and visible GPS watermarking each require their own per-report opt-in; runtime device location also requires Android permission. Derivative encodings strip embedded GPS by default, while the immutable original may still contain source EXIF.
- SAF destination URIs are revocable capabilities. Persist grants only when returned by Android; reopen before retry, request a new destination when access is lost, and keep completed private output until destination copy succeeds.
- Explicit report/photo deletion is a separate user-approved workflow. Confirm the app-owned originals, derivatives, snapshots, and private outputs in scope; external source files and completed SAF destination PDFs remain untouched. Block deletion while a related export job is nonterminal. After cancellation/finish, use a durable `DELETE_PENDING` tombstone and idempotent cleanup; remove rows/release unreferenced template revisions only after app-private files are confirmed absent. Storage pressure, export retries, and app exit never invoke this cleanup automatically.
- App-managed photo placement is persisted as a versioned `PhotoPlacementV1` value and included in the same report revision/export snapshot as order and watermark settings; the preview and PDF share one deterministic resolver.
- The backup default requires concrete release configuration and a backup/restore test covering Room and all app-private work files; app-private storage alone does not establish exclusion.

## Evidence

- [Android offline-first guidance](https://developer.android.com/topic/architecture/data-layer/offline-first)
- [Room](https://developer.android.com/training/data-storage/room) · [DataStore](https://developer.android.com/topic/libraries/architecture/datastore)
- [Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker) · [SAF](https://developer.android.com/training/data-storage/shared/documents-files)
- [WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent)
- [Android long-running WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) · [foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Data Model](DATA-MODEL.md)