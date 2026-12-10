# FotoLapor Local Data Model — Draft

**Status:** proposed; no database has been created.  
**Authority:** PRD FR-1–FR-18; Architecture Spine AD-1–AD-8 and AD-9–AD-12.

## Storage Boundary

- Room stores structured report/template/photo/export metadata and provides observable local queries.
- App-private files store immutable original photos, generated derivatives, normalized template JSON when needed, export snapshots, and temporary PDF output. Images are not Room BLOBs.
- DataStore Preferences stores only small application settings and the selected active report ID. It does not own report data.
- SAF URIs are boundary references for user-selected external files and exported PDFs. Imported photo bytes are copied to app-private storage before becoming durable report data. Do not assume a provider URI remains readable forever or offline.
Report photos, metadata, templates, export snapshots, temporary outputs, and settings are excluded from Android cloud backup **and device-to-device transfer by default** until an explicit owner-approved transfer policy exists. Release verification must inspect concrete backup/data-extraction rules for Room databases/sidecars and every app-private data directory; `allowBackup` alone is not evidence of the full policy.

## Entities

### `Report`

| Field | Type | Rule |
|---|---|---|
| `id` | UUID string | Primary key, stable for report lifetime |
| `templateId` | stable string | References a built-in or saved custom template |
| `templateSchemaVersion` | integer | Internal format version of the resolved template definition; not its content revision |
| `templateContentRevision` | integer | Immutable semantic template revision selected for this report |
| `templateDefinitionSha256` | text | Hash of the canonical normalized definition pinned by this report |
| `title` | text | User-editable; escaped at rendering boundary |
| `jobDate` | epoch-day / ISO date | Separate from capture timestamp |
| `staffName` | nullable text | Empty when not supplied |
| `locationText` | nullable text | User-entered or opt-in location label |
| `notes` | text | User-authored report-level note; empty when unset; resolves `{{CATATAN}}` from the report revision in preview and PDF. |
| `allowDeviceGps` | boolean | Per-report opt-in; default `false`; device location is read only while enabled and Android permission is granted |
| `readExifGps` | boolean | Separate per-report opt-in; default `false`; imported/captured EXIF GPS is not extracted into metadata unless enabled |
| `watermarkGps` | boolean | Separate per-report opt-in; default `false`; never implies permission to read GPS |
| `locationPolicyVersion` | integer | Consent semantics version captured with report snapshots |
| `photoOrderMode` | enum | `AUTO` or `MANUAL`; shared source of truth for list, preview, and export |
| `photoWatermarkConfigVersion` | integer | Version of the resolved photo-watermark configuration |
| `photoWatermarkConfigJson` | JSON text | Template watermark defaults are copied at report creation; user edits are stored here and override that report only |
| `createdAt`, `updatedAt` | UTC instant | Persisted timestamps |
| `revision` | monotonic integer | Incremented transactionally for every report/photo/order/placement/watermark mutation included in an export snapshot; template content revisions are pinned independently |
| `status` | enum | `DRAFT`, `READY`, `ARCHIVED`; not a deletion marker |
| `deleteState` | enum | `ACTIVE` or `DELETE_PENDING`; tombstone persists until confirmed app-private cleanup succeeds |

### `Template`

| Field | Type | Rule |
|---|---|---|
| `id` | stable string | Built-in IDs are deterministic; custom IDs are UUIDs |
| `name` | text | User-visible name |
| `sourceKind` | enum | `BUILT_IN`, `IN_APP`, `DOCX` |
| `schemaVersion` | integer | Internal serialization format version; explicit migrations are separate from template content revisions |
| `normalizedDefinition` | JSON text/file reference | Canonical validated blocks for one immutable content revision; no runtime reparsing of DOCX |
| `photoWatermarkDefaultsJson` | JSON text | Suggestion copied into a new report; never re-read as an override after report creation |
| `sourceName`, `sourceSha256` | nullable text | Import provenance only; not a durable external URI |
| `contentRevision` | integer | Monotonic immutable semantic revision; editing creates a new revision rather than replacing content referenced by reports/jobs |
| `definitionSha256` | text | Hash of canonical normalized definition for this content revision |
| `createdAt`, `updatedAt` | UTC instant | For custom templates |
| `isDeleted` | boolean / deletion timestamp | Soft state until user confirms data cleanup |

Built-ins ship in app assets and do not count against the Free limit. At most three non-deleted custom templates may be saved in MVP. No Pro entitlement or payment state exists yet.

### `Photo`

| Field | Type | Rule |
|---|---|---|
| `id` | UUID string | Primary key |
| `reportId` | UUID string | Foreign key/index; capture is committed to the active report |
| `sourceRelativePath` | app-private relative path | Immutable original or app-owned imported copy; never an arbitrary absolute path |
| `sourceKind` | enum | `CAMERA`, `PICKER_IMPORT` |
| `sourceSha256` | text | Exact-byte duplicate warning; not a uniqueness constraint |
| `mimeType`, `byteSize` | text / integer | Validated from actual file bytes |
| `pixelWidth`, `pixelHeight` | integer | Source dimensions when readable |
| `captureTimeUtc` | nullable instant | EXIF/camera capture time when available; AUTO order falls back to `importedAt` |
| `importedAt` | instant | Always recorded for lifecycle/debug |
| `orientationDegrees` | integer | Canonical display orientation (0/90/180/270), derived from EXIF; original unchanged |
| `sortOrder` | integer | Unique contiguous order per report; AUTO is `(captureTimeUtc ?? importedAt, photoId)`; MANUAL stores the complete photo-ID sequence |
| `categoryId` | nullable string | Stable ID from selected template; unknown categories are not invented |
| `caption` | nullable text | User-authored description |
| `layoutPlacementJson` | versioned JSON | `PhotoPlacementV1`: validated fit mode, normalized focal point, and zoom on EXIF-oriented coordinates; exact fields/ranges are defined below |
| `deleteState` | enum | `ACTIVE` or `DELETE_PENDING`; a tombstoned photo is excluded from new layout/capture/export and retained until confirmed file cleanup succeeds |
| `latitude`, `longitude` | nullable decimal | Present only when matching report-level source opt-in permits `locationSource` |
| `locationSource` | nullable enum | `DEVICE`, `EXIF`, or absent; only set when the matching report-level opt-in is enabled |
| `locationAccuracyMeters`, `locationCapturedAt` | nullable numeric/instant | Present only when a consented device provider reports them; EXIF-derived coordinates have no provider accuracy |
| `processingStatus` | enum | `SOURCE_SAVED`, `DERIVATIVE_READY`, `FAILED` |
| `derivativeRelativePath` | nullable path | Cache/derivative; may be regenerated without touching source |
| `createdAt`, `updatedAt` | instant | Audit/lifecycle |

#### `PhotoPlacementV1`

Persist a versioned value with each Photo and copy it unchanged into export snapshots:

- `version`: integer `1`.
- `fitMode`: `CONTAIN` or `COVER`; default `CONTAIN`.
- `focalX`, `focalY`: integer `0..10000` on the EXIF-oriented source plane; default `5000,5000`.
- `zoomPermille`: integer `1000..4000`; default `1000`.
- `CONTAIN` renders the entire source with aspect ratio preserved and requires centered 1× defaults. `COVER` derives a frame-aspect crop around the focal point, applies zoom, clamps to source bounds, and never stretches.
- Unsupported versions, out-of-range coordinates, and invalid combinations fail validation; preview and PDF call the same pure crop resolver.


Derivatives are re-encoded without embedded EXIF GPS by default. An explicit `watermarkGps` choice may render coordinates visibly in the derivative/PDF but does not copy GPS into image metadata. If a report-level GPS source opt-in is revoked, clear the app's cached coordinate fields and regenerate affected derivatives; never modify or strip metadata from the immutable original, which may still contain its source EXIF GPS.

Indexes: unique `reportId + sortOrder`, `reportId + captureTimeUtc`, and non-unique `sourceSha256`. AUTO order uses capture time or importedAt fallback and stable photo ID; MANUAL reindexes the complete sequence atomically. An identical hash triggers a user-facing duplicate warning; both rows remain valid.

### `ExportJob`

| Field | Type | Rule |
|---|---|---|
| `id` | UUID string | Primary key and unique WorkManager work name/tag |
| `reportId` | UUID string | Source report |
| `reportRevision` | integer | Revision captured at enqueue |
| `templateSchemaVersion` | integer | Internal format version used by the job |
| `templateContentRevision` | integer | Immutable template meaning pinned by the job; independent of `templateSchemaVersion` |
| `templateDefinitionSha256` | text | Hash of the exact normalized definition retained in the job snapshot |
| `status` | enum | `QUEUED`, `RENDERING`, `AWAITING_DESTINATION`, `DESTINATION_PERMISSION_REQUIRED`, `COPYING`, `SUCCEEDED`, `FAILED`, `CANCELED` |
| `completedUnits`, `totalUnits` | integer | Persisted progress; unit is page once layout is known |
| `snapshotRelativePath`, `snapshotSha256` | nullable text | Stable report revision, exact canonical template definition/hash, complete photo ID/order/category/caption/`PhotoPlacementV1` records, mappings, and resolved watermark config; no copied source image bytes |
| `temporaryPdfRelativePath` | nullable path | Private output for this job; verified PDF is retained while awaiting a destination or permission |
| `destinationUri` | nullable opaque URI | SAF-selected destination after rendering; revocable capability, never an app-private path |
| `destinationPersistedGrantFlags` | nullable integer | Exact read/write mode flags successfully persisted through Android; null when no grant is retained. Used to reopen/release only the grant the provider returned |
| `destinationReselectionRequired` | boolean | Set when a retry cannot reopen the URI or its grant was revoked; user must choose a new destination |
| `outputBytes`, `pageCount` | nullable integer | Set only after generation validation |
| `errorCode`, `errorDetailSafe` | nullable text | Stable code plus sanitized user-readable detail; no stack trace/PII |
| `createdAt`, `updatedAt`, `finishedAt` | instant | Progress and recovery |
| `attemptCount` | integer | Retry diagnostics; no arbitrary user quota |

An export retry regenerates from the same stable report revision, immutable template content revision/hash, complete photo sequence and per-photo `PhotoPlacementV1`, and resolved watermark settings. It does not resume a live `PdfDocument`. If report content changed, the user chooses whether to export the current revision; an old job never silently mixes revisions. A SAF URI is a revocable capability: intersect the returned intent flags with read/write flags; call `takePersistableUriPermission` only when the provider granted persistability, then store the exact successfully retained mode flags before queuing a deferred copy. Reopen the URI before each copy/retry; if persistence is unavailable/fails, copy promptly while the temporary grant is valid and do not enqueue deferred copy. If access is lost, require a new destination and retain the verified private PDF.

## Relationships

```mermaid
erDiagram
  TEMPLATE ||--o{ REPORT : selected_by
  REPORT ||--o{ PHOTO : contains
  REPORT ||--o{ EXPORT_JOB : exported_as
```

`ActiveReportId` is a small DataStore setting. At startup, resolve it against Room; clear a stale ID and return to the report list if the referenced report is absent. Confirmed deletion of the active report is serialized by `ReportSessionManager`: deactivate first, set `DELETE_PENDING`, then reject new capture/export. Do not offer deletion while any related Export Job is nonterminal; require it to finish or be explicitly canceled first. Each capture pins its report ID, which must remain `ACTIVE` at metadata commit. If deletion or commit fails, retain/reconcile the source file and surface an inactive/recovery state rather than restoring a stale session.

## File Layout Proposal

```text
files/
  reports/{reportId}/photos/{photoId}/original.{ext}
  reports/{reportId}/photos/{photoId}/derivative-{profile}.jpg
  templates/{templateId}/definition-v{schemaVersion}-r{contentRevision}.json
  exports/{exportJobId}/snapshot.json
  exports/{exportJobId}/output.part.pdf
```

All paths are app-private and derived from validated IDs, never from DOCX ZIP entry names. Temporary/derivative files may be regenerated or removed only after checking that no active job references them. Originals are never part of automatic cleanup; user-confirmed delete is a separate durable workflow and includes the exact app-owned files listed in its confirmation.
## Write and Recovery Rules

1. Capture/import writes source to a unique temporary file; flush/close and atomically rename into the report-owned path where the filesystem supports it.
2. Commit `Photo` metadata only after source bytes are durable. If metadata commit fails, surface the failure and retain/reconcile an orphan source; do not delete it silently.
3. Each accepted report/photo/watermark/order/placement mutation increments `Report.revision` transactionally. AUTO order is exactly `(captureTimeUtc ?: importedAt, stable photoId)`; first manual reorder stores the complete photo-ID sequence as unique contiguous `sortOrder` values and switches to MANUAL. New captures/imports append in commit order while MANUAL remains enabled; neither repository nor layout applies a second sort. `PhotoPlacementV1` changes are validated and saved per photo; the same value is consumed by preview and export.
4. Custom template edits create a new immutable `contentRevision` and canonical definition hash; older revisions remain while referenced by a report/export job. A report pins its selected template ID, content revision, schema format version, and definition hash.
5. Export creation writes a stable snapshot containing the exact normalized template definition/hash, report revision, photo IDs/order/category/captions/`PhotoPlacementV1`, resolved watermark config, and photo paths/hashes. Snapshot file uses temporary/rename discipline and is referenced only after its checksum is recorded; media bytes are not bulk-copied or decoded into memory.
6. Export transitions `QUEUED → RENDERING → AWAITING_DESTINATION → COPYING → SUCCEEDED`; picker cancellation leaves `AWAITING_DESTINATION`, while lost/revoked URI access enters `DESTINATION_PERMISSION_REQUIRED`. Explicit user cancellation enters `CANCELED`; errors enter `FAILED`. A partial private output is never exposed as successful.
7. Before a SAF copy/retry, reopen the destination capability and verify access. If permission/provider access is lost, persist `DESTINATION_PERMISSION_REQUIRED`, retain the completed private PDF and all report sources, and ask the user to choose a destination again.
8. If the provider did not grant persistable URI access, or retaining the returned read/write flags fails, do not enqueue deferred SAF copy; attempt the copy promptly while the temporary grant is valid. If the process/provider interrupts that copy or access is lost, persist `DESTINATION_PERMISSION_REQUIRED`, retain the verified private PDF, and ask the user to choose again. After terminal completion/cancellation, release any successfully persisted grant using its stored mode flags.
9. Photo/report deletion requires explicit confirmation naming FotoLapor-owned originals, derivatives, snapshots, and private outputs. External source files and PDFs already copied through SAF remain untouched. Block deletion while related jobs are nonterminal; after cancellation/finish, mark the photo/report `DELETE_PENDING`, hide it from normal use, and run idempotent cleanup. Keep the tombstone and user-visible recovery state on IO failure; remove Room rows and release unreferenced template revisions only after all app-private files are confirmed absent.

## Schema Migration Policy

- Room database schema version is independent from `Template.schemaVersion`.
- Export snapshots include report revision, template schema/content revision/hash, complete photo order and placement values, resolved watermark config, and the immutable definition needed to reproduce layout.
- Every Room migration has a deterministic test from previous schema to current schema.
- Schema v7 adds `Report.notes`; migration 6→7 defaults existing reports to `''` and preserves all other report metadata.
- Every template migration has fixtures for each supported prior version and an unknown-version rejection test.
- Export files are external deliverables; internal DB migrations do not rewrite an already-exported PDF.