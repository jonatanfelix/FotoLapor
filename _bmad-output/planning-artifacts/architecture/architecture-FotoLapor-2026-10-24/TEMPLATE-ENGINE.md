# FotoLapor Template Engine Specification

**Status:** bounded OOXML parser → versioned internal blocks → shared `LayoutPlan` → Android `PdfDocument` is the approved scoped MVP baseline; the 20-photo engine POC passed on API36 offline and API33 online. Body-inline PNG/JPEG images are now represented in schema v2 and covered for paragraph/table-cell import/layout; formal Gate 2 remains in progress.
**Authority:** [Architecture Spine](ARCHITECTURE-SPINE.md) AD-3–AD-7 and PRD FR-8–FR-15.  
**DOCX limits:** [DOCX Compatibility Specification](DOCX-COMPATIBILITY.md).

## Purpose and Invariants

The engine turns a reusable Template plus one stable Report revision into the same deterministic Layout Plan for preview and PDF export.

1. Built-in, simple custom, and imported DOCX templates compile to one internal schema.
2. The internal schema has an integer `schemaVersion`; stored content is migrated explicitly.
3. Template compilation, placeholder resolution, ordering, and pagination are deterministic and contain no network, AI, or user-specific hidden rule.
4. The preview and PDF renderer consume the same immutable Layout Plan. Neither renderer owns a second pagination algorithm.
5. Template content cannot remove or reposition the mandatory `Generated with FotoLapor` page footer.
6. Source photos are immutable. Rotation, compression, and optional photo metadata watermark use derived representations.

## Internal Template Model — Schema Versions 1 and 2 (Bounded POC)

```json
{
  "id": "stable-template-id",
  "schemaVersion": 1,
  "name": "Teknisi AC",
  "sourceKind": "BUILT_IN | IN_APP | DOCX",
  "sourceName": "optional original filename",
  "sourceSha256": "optional import provenance",
  "page": { "size": "A4", "orientation": "PORTRAIT", "marginsPt": [36, 36, 36, 42] },
  "metadataFields": ["JUDUL", "TANGGAL", "PETUGAS", "LOKASI", "CATATAN"],
  "blocks": [
    { "type": "paragraph", "runs": [{ "text": "{{JUDUL}}", "style": "title" }] },
    { "type": "table", "columns": [0.35, 0.65], "rows": [] },
    { "type": "photoFlow", "mode": "LIST", "categoryIds": ["ALL"], "columns": 1 }
  ],
  "photoWatermarkDefaults": { "enabled": true, "fields": ["TANGGAL"] }
}
```

The JSON illustrates the semantic contract; it is not a frozen serialization format. The actual model is validated before persistence. `schemaVersion` describes the internal format, not the DOCX version or template semantic revision. Schema v1 remains the representation for templates without body-inline images; schema v2 adds typed body-inline `InlineImage` nodes and the normalized media references they use. The app-private template store reads v1 and v2. Unknown schema versions fail closed; migration code requires explicit from/to tests.

### Block types

- `paragraph`: text/runs, style role, alignment, and spacing from the supported style set.
- `table`: simple rows/cells with fixed relative columns; cell contents are supported text/image/photo-flow blocks.
- `image`: a bounded static image asset. A schema-v2 `InlineImage` token can occur in a body paragraph or simple table-cell paragraph and preserves its position among text tokens.
- `photoFlow`: ordered photo collection; `LIST`, `GRID`, `BEFORE`, or `AFTER` mode, explicit category mapping and optional column count.
- `spacer`: bounded vertical space, not an arbitrary page-position command.

Unsupported block types produce validation findings; there is no generic XML passthrough to the PDF renderer.

### Body-inline images — bounded schema v2

The importer supports internal PNG/JPEG relationships referenced by DrawingML inline images in ordinary main-document paragraphs and simple table-cell paragraphs. The parser keeps surrounding text order and records the image part plus declared width/height as a typed `TokenBlock.InlineImage`; the shared layout plan resolves its bounded frame. A template containing body-inline images uses schema v2; templates without them remain schema v1. The internal store preserves v1 readability and v2 image bytes/positions.

This does not include floating anchors, external or linked media, unsupported formats, complex Word drawing features, or general Word layout fidelity. Direct `PdfRenderer` source-sample assertions cover body PNG in a paragraph, body PNG in a simple table cell, and body JPEG `.jpg`/`.jpeg` in paragraphs on physical API33 and offline API36; each case also checks the mandatory footer. These are bounded sample points, not proof of pixel-identical or universal Word rendering. See `test-results/gate-2/template-review-20261106/android-body-inline-image-evidence.md`.

## Built-In Templates

Eight reusable templates ship as app assets and are validated against the same schema at build/test time:

1. Kunjungan Sales
2. Teknisi AC
3. Progres Proyek
4. Inspeksi Lokasi
5. Cleaning Service
6. Maintenance
7. Instalasi Perangkat
8. Dokumentasi Umum

Built-ins do not count against the three Free custom-template slots and are never fetched from the internet. User-created simple templates and DOCX imports share the same three-slot Free limit. Payment/Pro entitlement is outside MVP; there is no fake upgrade or purchase flow.

## Placeholder Parsing and Resolution

### Scalar tokens

`{{PETUGAS}}`, `{{TANGGAL}}`, `{{LOKASI}}`, `{{JUDUL}}`, and `{{CATATAN}}` resolve from the frozen report revision. Missing optional values resolve to blank and remain visible as warnings in preview; the engine never fabricates a value. Text is inserted as text, not interpreted as OOXML or HTML.

### Photo-flow tokens

- `{{FOTO_LIST}}`: one photo-flow block for the user-mapped categories.
- `{{FOTO_GRID:n}}`: photo-flow block with 1–4 columns; `n` outside the range is rejected.
- `{{FOTO_SEBELUM}}` / `{{FOTO_SESUDAH}}`: blocks bound to categories selected by the user; no automatic image classification.
- Effective photo order is one total order shared by repository queries and layout: in AUTO mode sort by `(captureTimeUtc ?: importedAt, stable photoId)`; in MANUAL mode consume the persisted complete contiguous sequence without re-sorting. New photos append in commit order while MANUAL remains active. For every photo tile, the same persisted `PhotoPlacementV1` controls fit/crop in preview and export.
- A photo matching multiple explicitly mapped blocks may appear more than once; preview lists this behavior. Otherwise each matched photo is laid out once.
- Unmapped photos, empty categories, and missing scalar fields appear as explicit preview diagnostics before export.

### Unknown tokens

The validator scans supported text in paragraphs and table cells. Recognized tokens are parsed into typed nodes; any well-formed placeholder-shaped token not in the registry is reported exactly and prevents saving. Malformed braces are reported as ordinary text plus a warning; they are never silently removed. A user corrects the DOCX externally and re-imports.

## Template Import Pipeline

`TemplateImporter` validates the OPC package and emits a candidate `TemplateDocument` plus diagnostics. `TemplateValidator` checks supported part relationships, schema shape, token registry, category requirements, media limits, and page bounds. A template is persisted only after preview and explicit confirmation. The imported DOCX is not reparsed for each report; the normalized model is the reusable source of truth.

Import implementation/security requirements are defined in the compatibility spec. The 2026-11-06 run demonstrated only the bounded parser → internal model → `PdfDocument` path on one fixture. Apache POI, poi-tl, and docx4j were not built/run on emulator; none is accepted into the production dependency graph without the compatibility, APK, memory, license, repeated-photo, layout, and offline-PDF evidence specified here.

## Shared Layout and Pagination

### Coordinates and page model

- Layout uses PDF points (`1/72 inch`) with page width/height and content margins resolved from the validated Template.
- POC default: A4 portrait; body content excludes a reserved 24pt branding-footer band plus bottom margin. These are candidate geometry values, not a final brand specification.
- Header blocks repeat per page only when the supported header model explicitly says so. The user's DOCX page-header extraction is limited to the compatibility profile.
- Photo fit preserves aspect ratio. `CONTAIN` displays the full oriented source; `COVER` may crop only according to the user's persisted placement choice. The template supplies frame geometry, not a second hidden crop override.

### Photo placement contract

`PhotoPlacementV1` is a versioned per-photo value consumed by the shared Layout Plan:

- `fitMode`: `CONTAIN` or `COVER`; default `CONTAIN`.
- `focalX`, `focalY`: integers `0..10000` on the EXIF-oriented source plane; default `5000,5000`.
- `zoomPermille`: integer `1000..4000`; default `1000`.
- For `CONTAIN`, render the whole oriented source with aspect ratio preserved. For `COVER`, resolve a crop matching the target frame aspect, zoom around the focal point, clamp the crop to image bounds, and never stretch. The UI exposes pan/zoom controls; the deterministic resolver returns the same crop geometry to Compose preview and PDF.
- A placement edit increments report revision. The export snapshot freezes each photo's placement alongside ID/order/category/caption; retries cannot recalculate from newer UI state. Invalid version/range values fail validation rather than silently defaulting.
### Pagination rules

1. Create a stable snapshot of report metadata/revision, immutable template content revision and exact canonical definition/hash, complete photo order/categories/`PhotoPlacementV1`, and the resolved per-report watermark configuration before layout.
2. Resolve scalar tokens and photo collections into a stream of semantic blocks.
3. Measure text and table blocks with bounded Android font metrics; wrap text inside available width.
4. Place an indivisible image/photo tile only if it fits; otherwise start a new page and scale within the image box. Never crop silently.
5. A grid row is kept together where it fits; if a grid row exceeds a full content area, emit a layout diagnostic instead of drawing off-page.
6. Table rows in the POC subset are kept together; an oversized row is diagnosed rather than allowed to overlap. Advanced row splitting is deferred.
7. Finish each page with content bounds validation. Any placement outside body bounds or into the reserved footer band fails preview/export validation.
8. Draw the fixed footer after template content on every page. Footer position/size are export-engine constants shared with preview; template coordinates cannot overlap the footer band.

## Image Compression and Watermarking

- Keep captured/imported Foto Asli byte-for-byte unchanged.
- Generate sampled derivatives on demand; decode one source image at a time off the main thread and release it before loading the next.
- Apply EXIF orientation to the derivative/display matrix, not to the source file.
- POC candidate: long edge around 1600 px and JPEG quality around 82 for photo derivatives. These are not release settings; compare readable detail, output size, time, and memory with the 20-photo fixture.
- Per-report `allowDeviceGps`, `readExifGps`, and `watermarkGps` controls are independent and default off. Device coordinates require the device-GPS opt-in plus runtime permission; EXIF GPS is not extracted unless `readExifGps` is on. GPS is rendered only when `watermarkGps` is explicitly on.
- Re-encoded derivatives contain no embedded EXIF GPS by default, even when a visible GPS watermark is requested. Source EXIF may remain inside the immutable private original; disclose this in the opt-in UI. Revoking a source opt-in clears cached coordinates and regenerates derivatives without GPS; never modify the original.
- Default timestamp watermark remains a product assumption; users may choose other supported fields. Missing/denied location remains absent and is never fabricated.
- Hash exact source bytes for duplicate warnings; never auto-delete or merge duplicates.

### Watermark configuration owner and precedence

`Template.photoWatermarkDefaults` is copied once when a report is created. The report's persisted `photoWatermarkConfig` is the only runtime authority; user changes affect that report and increment its revision. No later template edit, global preference, preview renderer, or PDF renderer may independently override it. Preview and PDF consume the same resolved snapshot. `watermarkGps` remains a separate explicit per-report opt-in and never implies permission to read GPS.


## PDF Export Contract

`PdfExportEngine` consumes Layout Plan and emits vector text/lines plus only needed sampled image data. Android `PdfDocument` is the first experiment backend. It draws one page at a time and is not thread-safe; completed pages may still retain memory until serialization, so sequential page creation alone is not proof of constant memory.

Render to a private temporary file. After the document closes, reopen/read output and verify nonzero bytes/page count; then persist `AWAITING_DESTINATION` and retain the verified private PDF while the user chooses a SAF destination. Dismissing the picker leaves this recoverable state, not success/cancel/failure. A returned URI is a revocable capability: intersect the picker result with read/write flags and call `takePersistableUriPermission` only if the provider granted persistability; store the exact mode flags successfully retained before queueing a deferred copy. If persistence is unavailable/fails, copy promptly while the temporary grant is valid and do not enqueue deferred copy; if access is lost, retain private output and transition to `DESTINATION_PERMISSION_REQUIRED`. Release a retained grant on terminal completion/cancellation. Only a successful destination write, flush, and close transitions to `SUCCEEDED` and enables sharing. A provider may leave a partial document; do not assume atomic rename/delete, and retain private output plus report/photos until completion or explicit user cleanup.

## Error and State Model

- Template states: `CANDIDATE`, `VALIDATED`, `SAVED`, `UNSUPPORTED`, `CORRUPT`.
- Photo processing states: `SOURCE_SAVED`, `DERIVATIVE_READY`, `FAILED`; source record remains inspectable when derivative creation fails.
- Export states: `QUEUED`, `RENDERING`, `AWAITING_DESTINATION`, `DESTINATION_PERMISSION_REQUIRED`, `COPYING`, `SUCCEEDED`, `FAILED`, `CANCELED`. Picker dismissal leaves `AWAITING_DESTINATION`; explicit user cancellation is separate; success requires a verified closed SAF copy.
- Persist only stable safe error codes and allowlisted part identifiers. A central diagnostic mapper must remove filenames, paths, URIs, XML/text/placeholder values, coordinates, and provider exception strings from persisted errors and all release logs. Exact unknown tokens may appear transiently in the import preview so the user can correct them, but never in logs or error history. Raw exception messages/stack traces are not logged in release builds; debug traces require redaction before logging.
- Temporary work files may be removed after a job is verified terminal; originals and saved Template models are never garbage-collected by an export retry.

## Acceptance Tests for the Engine

- Placeholder/schema: known scalar/photo tokens; unknown and malformed tokens; grid values 1, 2, 4 and rejected 0/5; split-run and table-cell tokens; schema-v2 body-inline PNG/JPEG in paragraphs and simple table cells; schema-v1 read and schema-v2 persistence.
- Ordering/mapping: stable total-order ties and missing timestamps; full manual reorder; append-after-manual behavior; empty categories; duplicate mapping; unmatched photos; list/preview/PDF order identity.
- Schema/content: unknown schema rejects; migration round-trip from each released version; built-in asset checks; immutable content revision/hash survives template edits, deletion, export retries, and report reopening.
- Layout: portrait/landscape photos, long captions, simple tables, page breaks, footer reserve, body-inline image ordering, 20 mixed photos, no overlap/out-of-bounds, identical preview/PDF page order.
- Placement: `CONTAIN` shows the whole source; `COVER` crop/zoom/focal point clamps to oriented source bounds; default/malformed values are deterministic; same geometry is used in preview/PDF and survives restart/export retry.
- Deletion: active report deactivates before capture commit; nonterminal export jobs block delete; explicit confirmation names app-owned files; injected cleanup failure leaves retryable `DELETE_PENDING`; external source/SAF output bytes remain unchanged.
- Background export: app background promotes user-started work to foreground notification with progress/cancel; notification denial leaves in-app state; cancel/system interruption/reopen produces no partial success and retry uses the original snapshot.
- Failure: missing/corrupt image, active-report deletion during capture, file permission revoked, low storage, export process death/cancel/retry, picker dismissal/reopen, revoked SAF grant, and failed destination copy.
- EXIF privacy: with each source opt-in off/on, verify database coordinates, derivative EXIF, visible watermark, and unchanged original hash/bytes; toggle/revoke consent and verify cached GPS clears and derivatives regenerate.
- SAF capability: for a provider returning a persistable grant, retain only the returned read/write flags and verify URI reopen/copy after process/device restart, then release the grant on terminal state. For non-persistable or failed retention, verify no deferred copy is queued, immediate copy is attempted while the temporary grant is valid, and interruption/revocation requests a new destination while retaining the private PDF.
- Diagnostics: inject exceptions containing filenames, content URIs, paths, XML/tokens, GPS, and provider messages; verify persisted and release-visible diagnostics contain only stable safe codes.

### Initial synthetic resource characterization — one API 36 x86_64 AVD run

| Photos | Layout (ms) | PDF export (ms) | Pages | PDF bytes | Max sampled process PSS (KiB) |
|---:|---:|---:|---:|---:|---:|
| 10 | 1 | 78 | 5 | 93,734 | 141,400 |
| 50 | 3 | 420 | 20 | 344,134 | 177,165 |
| 100 | 2 | 591 | 39 | 654,208 | 170,726 |
| 300 | 7 | 2,586 | 114 | 2,113,439 | 299,028 |

The 20-photo BMAD DOCX fixture imported in 25 ms and exported in 153 ms to a 9-page, 154,876-byte PDF; PSS snapshots after import/export were 117,575/126,810 KiB. The APK was 11,467,716 bytes. Stress runs verified PDF page counts, unchanged source-photo hashes, and a single-decoded-bitmap lifecycle. These are single-run synthetic results on one AVD profile; sampled process PSS is not continuous peak memory or Java heap. Evidence: `test-results/gate-2/avd-20261024-final-confirmed/`. Set target-profile budgets before Gate 5; do not infer performance on physical devices.

### Final strict-footer rerun — 2026-10-24

- BMAD DOCX + 20 synthetic mixed-orientation photos imported in 66 ms and exported in 377 ms to a 9-page, 154,876-byte PDF. Every page passed pixel-for-pixel binary footer-mask comparison against the PDF-rendered exact-phrase reference; the mismatch count was required to be zero. The final PDF is byte-identical to the manually reviewed copy.
- Stress rerun: 10/50/100/300-photo exports took 189/754/1,389/4,869 ms; output sizes 93,734/344,134/654,208/2,113,439 bytes; maximum sampled process PSS 141,368/179,329/170,751/298,531 KiB. PSS sampling is discrete, not continuous peak memory or Java heap.
- Artifacts: `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/`. This remains one API36 AVD synthetic characterization, not a device-independent performance guarantee.

## Follow-up body-inline image checkpoint — 2026-11-06

- The parser/model/layout path now represents PNG and JPEG inline images in ordinary body paragraphs and simple table-cell paragraphs. Schema v2 is selected only when a body-inline image is present; the schema-v1 store format remains readable.
- The latest body-inline correction build succeeded; JVM tests passed 45/45 and the full offline API36 instrumentation suite passed 54/54. Focused physical API33 and offline API36 cases cover paragraph PNG import/layout/PDF readback, simple table-cell PNG import/layout, `.jpg`/`.jpeg` import/layout, and LRU/cache-budget behavior. Evidence: `test-results/gate-2/template-review-20261106/android-body-inline-image-evidence.md`.
- The API36 offline BMAD 20-photo PDF is 9 pages/149,486 bytes and manually reviewed; physical API33 produced a byte-identical-to-prior-reviewed 9-page/301,697-byte PDF, but remained online. These 20-photo reports are a separate POC fixture from the body-inline image cases.
- Formal Gate 2 remains `IN_PROGRESS`; user-authored Word fidelity, table-cell/JPEG PDF raster assertions, continuous peak memory, recovery, physical offline, and product flows are not established.