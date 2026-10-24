# FotoLapor Architecture Spine — Adversarial Seam Review

**Review lens:** second configured `finalize_reviewers` entry in `.agents/skills/bmad-architecture/customize.toml` (construct pairs of one-level-down units that comply with every AD but can still build incompatibly).

**Target:** `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/ARCHITECTURE-SPINE.md` and the linked planning contracts cited below.

**Verdict: Material seams remain.** The spine establishes useful boundaries, but it does not yet close six concrete one-level-down divergences concerning deletion of the active report, template-definition identity, total photo order, watermark configuration, export handoff state, and SAF grant lifetime. These are design-level counterexamples, not claims about implemented behavior: the project artifacts say there is no application/APK yet and the Android POC is blocked. No build, test, emulator run, or POC is claimed.

## Findings

### High — Deleting the active report can leave a live session pointing at a deleted row

**Evidence (facts):** `ARCHITECTURE-PROPOSAL.md`, “Proposed Boundaries and Data Flow” item 2, assigns active-report identity to `ReportSessionManager`. `DATA-MODEL.md`, “Relationships,” says `ActiveReportId` is stored in DataStore and stale IDs are cleared at startup. `EXPERIENCE.md`, “Interaction Primitives,” permits report deletion after confirmation; FR-3 in the PRD requires captures to be committed to the active report.

**Adversarial pair / incompatible outcome (constructed):** `ReportRepository` implements confirmed deletion of a report row, while `ReportSessionManager` follows only the documented startup stale-ID check and retains its current ID until another session transition. If the deleted row was active, `CameraCore` can still start a capture for that ID; committing `Photo.reportId` then fails its foreign-key relation (or leaves an orphan source file), whereas an implementation that clears/deactivates the session during deletion proceeds with no active capture target. The next camera action therefore fails or behaves differently based only on which unit reacts to deletion.

**Smallest enforceable rule:** Make active-report deletion a serialized `ReportSessionManager` transition: deactivate/clear the selected session before deleting its report, prevent new captures against it, and commit a capture only against the report ID pinned for that capture and still valid at metadata commit. If deletion fails, expose a defined inactive/recovery state rather than silently restoring a stale ID.

**Where to close:** tighten AD-1 or its state/mutation convention; define deletion behavior in the report-session use-case contract.

### High — An export pins the template schema format, not the template meaning

**Evidence (facts):** AD-3 and `TEMPLATE-ENGINE.md`, “Internal Template Model,” define `schemaVersion` as the internal model format. `DATA-MODEL.md` gives `Template` a `schemaVersion` and mutable `normalizedDefinition`, but no content-revision identity; `Report` and `ExportJob` retain `templateSchemaVersion`. The export snapshot is described as report metadata/order/category/layout metadata and the retry is from the same report revision; no immutable template definition is included or referenced.

**Adversarial pair / incompatible outcome (constructed):** `TemplateRepository` edits a saved custom template’s blocks while retaining schema version 1 (a content edit does not require a schema migration). `ExportJob`/`WorkManager` later retries a job pinned to the same report revision and schema version, but resolves the current normalized definition. A second valid worker implementation resolves the template definition that was in use when the job was enqueued. Those workers generate different content/layout for the same `ExportJob` and report revision; a removed or changed template may make the first retry fail or alter its pages.

**Smallest enforceable rule:** Separate format `schemaVersion` from immutable template-content revision. Pin a template-definition revision/hash in both the report snapshot and `ExportJob`, retain that definition through all retries, and require preview/export to resolve that pinned revision. A hash alone is insufficient unless the matching definition remains retrievable.

**Where to close:** AD-3 plus AD-6; add the content revision to `DATA-MODEL.md`’s `Template`, `Report`, and `ExportJob` contract.

### Medium — Photo order is not a total order for missing timestamps or later additions

**Evidence (facts):** `DATA-MODEL.md`, `Photo`, makes `captureTimeUtc` nullable, records `importedAt` separately, and describes `sortOrder` as an explicit order defaulted from capture time plus stable ID. AD-1 conventions and `TEMPLATE-ENGINE.md`, “Photo-flow tokens,” say chronological order by capture instant then stable ID until a manual reorder is saved, with manual order thereafter. Neither contract says how to order a photo with no capture instant or where to insert a new photo after a manual order exists.

**Adversarial pair / incompatible outcome (constructed):** For the same report containing an imported photo without capture metadata, a photo query can place null timestamps first and tie-break by ID, while the layout builder can use `importedAt` (or place nulls last); both still follow the stated capture-time order for photos that have timestamps. After a manual reorder, the repository can append a newly captured photo while the layout builder re-merges it into capture chronology. The visible photo list and eventual PDF can consequently disagree about page/order for the same report.

**Smallest enforceable rule:** Define one complete ordering function consumed by both repository queries and layout snapshots. For example: before manual ordering, use `(captureTimeUtc ?? importedAt, photoId)`; when the user reorders, persist a complete ordered photo-ID sequence; append later photos to that sequence in commit order until the user reorders again. The chosen null and insertion policy should be explicit rather than inferred by each comparator.

**Where to close:** AD-1 consistency convention and the `Photo.sortOrder`/snapshot contract; require LayoutEngine to consume the persisted total order without a second sort.

### Medium — Watermark configuration has no canonical owner or precedence

**Evidence (facts):** The proposed Template JSON in `TEMPLATE-ENGINE.md` contains `photoWatermark.enabled` and `fields`; the UX places watermark controls in “Pengaturan”; PRD FR-7 says the user can configure watermark fields. The Template Engine says the export snapshot contains watermark options and preview/PDF should use the same options, but neither `Report` nor `ExportJob` names the authoritative setting or whether a template value is a default or an override.

**Adversarial pair / incompatible outcome (constructed):** A template editor stores `photoWatermark.enabled=true` in the normalized template, while the settings flow persists a user/report preference disabling it. If `PreviewRenderer` resolves the preference and the export snapshot builder resolves the template property, preview omits the watermark but the PDF includes it. The inverse precedence produces the opposite mismatch. Both preserve the AD-7 requirement that photo watermarking is separate from mandatory PDF branding.

**Smallest enforceable rule:** Specify one precedence and owner (for example, template default plus report-level override), persist the resolved value as part of the report revision, and put that exact value in the immutable layout/export snapshot. Preview and PDF must consume the snapshot value and may not reread settings/template defaults independently.

**Where to close:** AD-5/AD-7 and the `Report`/snapshot fields in `DATA-MODEL.md`.

### Medium — The durable export state machine has no state for “PDF ready, destination not yet selected”

**Evidence (facts):** `EXPERIENCE.md`, “Interaction Primitives,” specifies `preview → generate with progress → choose/save PDF through SAF → share`. `DATA-MODEL.md` allows nullable `destinationUri` “after rendering,” but its `ExportJob.status` values are only `QUEUED`, `RENDERING`, `COPYING`, `SUCCEEDED`, `FAILED`, and `CANCELED`. `TEMPLATE-ENGINE.md`, “PDF Export Contract,” verifies the private PDF before SAF copy and offers sharing only after the destination copy succeeds.

**Adversarial pair / incompatible outcome (constructed):** After rendering and verification, the SAF picker is dismissed or the process dies before it returns a URI. The worker cannot truthfully set `SUCCEEDED` (the destination copy did not succeed), but no persisted status represents a verified private PDF awaiting user input. One implementation leaves the job `RENDERING` indefinitely; another marks it canceled/failed and discards or regenerates a valid PDF; a third marks it successful before save. Each yields a different retry/progress result for the same interruption.

**Smallest enforceable rule:** Add a persisted `AWAITING_DESTINATION`/`OUTPUT_READY` state after verification. Retain the verified private PDF while waiting; a selected URI transitions the job to `COPYING`, successful closed copy alone transitions to `SUCCEEDED`, and picker cancellation/process restart must leave a defined recoverable state. Do not rerender solely because destination selection has not happened.

**Where to close:** AD-6 and the `ExportJob` state-transition table; align the UX flow with the persisted state machine.

### Medium — WorkManager can outlive the unpersisted SAF URI grant

**Evidence (facts):** The architecture proposal relies on WorkManager durability across app exit/restart/device reboot and stores the SAF destination as an opaque URI in `ExportJob`. Neither AD-8 nor the export contract says to persist the URI permission or reacquire a destination. Android’s official SAF guide says the URI grant lasts until device restart and that an app must take a persistable grant to preserve access across restarts: [Access documents and other files from shared storage — “Persist permissions”](https://developer.android.com/training/data-storage/shared/documents-files#persist-permissions).

**Adversarial pair / incompatible outcome (constructed):** The UI stores the returned `destinationUri` and queues a durable worker, but does not call `takePersistableUriPermission`; another implementation persists the granted read/write flags. If the device reboots before a queued/retried copy, WorkManager can run with the same stored URI but the first implementation no longer has permission, so it fails the copy while the second can complete it. A generic “copy failed” status also cannot distinguish a permanently unavailable URI from a retryable I/O error.

**Smallest enforceable rule:** Before committing a URI for durable background work, take and persist the grant flags the provider returned. If the provider does not offer a persistable grant or access is later revoked, transition to an explicit destination-permission-required state and ask the user to choose again; do not claim success. Release retained grants after terminal completion/cancellation.

**Where to close:** tighten AD-8 and AD-6; add permission-acquisition/recovery behavior to the SAF adapter contract and export error states.

## Seams checked; no additional finding

- **Offline source availability:** The PRD FR-4 and `EXPERIENCE.md` (“No local source bytes while offline”) explicitly require a clear failure and retry with a local file when a selected provider cannot supply bytes offline. This closes the external-provider/offline ambiguity; the app must not pretend the imported photo exists. Local-only processing/export is also explicit in AD-1/AD-8 and PRD FR-17.
- **Footer geometry:** AD-5/AD-7 require a reserved, non-template-controlled footer; `TEMPLATE-ENGINE.md`, “Shared Layout and Pagination,” further says footer position/size are constants shared with preview and gives a 24pt POC reserve. That companion rule prevents separate preview/PDF geometry choices. The exact brand geometry remains provisional, but the documents do not presently allow two consumer-specific footer layouts.
- **General export/error outcome:** the template contract requires SAF copy failure to remain failed, sharing only after copy close, and PRD/UX explicitly prohibits marking corrupt/incomplete output successful. I found no further concrete success/failure contradiction beyond the missing pre-destination state and URI-grant lifetime above.

## Review limits

This is a static review of a draft architecture and its linked contracts; it is not an implementation audit. The project’s own artifacts state that no Android POC, APK, generated PDF, or emulator run exists and the toolchain gate is blocked. No such execution is claimed here.