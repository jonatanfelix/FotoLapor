# FotoLapor — Data Integrity Review

**Status:** read-only audit. No database/schema/data/template/file was modified. Risks below distinguish observed code/evidence from unverified failure hypotheses.

## 1. Existing persistence map

| Data | Current persistence | Verified behavior / evidence | Limitation |
|---|---|---|---|
| Reports | Room `ReportEntity`, schema version 7; report metadata includes fixed fields and pinned template identity/schema/revision/hash/name. | `app/src/main/java/com/fotolapor/poc/report/data/ReportRepository.kt`; exported Room schema `schemas/com.fotolapor.poc.report.data.ReportDatabase/7.json`; Story 2.4 report/template snapshot tests/evidence. | No Project/`projectId`. Several report fields are fixed, not driven by arbitrary template fields. |
| Photos | Room `PhotoEntity` + app-private source/derived files; each row references one Report. | `PhotoRepository.kt`; `PhotoEntity` FK is `ON DELETE RESTRICT`; unique `(reportId, sortOrder)` index; ordering, capture state and staged deletion paths exist. | Database row and local file cannot be one transaction. Recovery of every process-death/file-write window is not established by the inspected evidence. |
| Custom templates | App-private file-backed immutable document revisions, not Room. | `TemplateDocumentStore.kt` and `TemplateDocumentStoreTest`; content revision/hash and soft-delete retention are present. | `DATA-MODEL.md` describes template/export metadata in Room, which does not match the current source. File lifecycle and database rows are not one atomic transaction. |
| Exports | File-backed PDF/output/snapshot path with export metadata outside the Room entity set. | `PdfExport.kt`, current export tests and retained Story 1.8 evidence. | `ReportDatabase` schema has no ExportJob entity. No complete end-to-end process-death recovery proof for temp/final files was run here. |
| App preferences | DataStore/preferences for local settings/state. | Existing settings implementation and project config; no account/cloud layer is required. | Project “last selected” state does not exist as an approved relationship. |

`ReportDatabase` uses a versioned migration chain up to v7; schema history is represented in source and the current schema JSON. Do not translate this into “all historical upgrade paths were exercised in this audit”: no migration was run against user database data as part of the audit.

## 2. Confirmed integrity protections

- **Template pinning:** Reports retain template identity and a revision/content hash, and Story 2.4 records validation that an old Report remains tied to its prior revision when the reusable template changes. This is the key protection against silent historical layout drift.
- **Immutable template revisions:** the file store persists revisioned content; deleting/hiding a template is soft-retained so referenced history is not immediately discarded.
- **Photo/report association:** each Photo has one report FK. `ON DELETE RESTRICT` prevents Room from silently cascading a Report deletion into Photos.
- **Stable export output:** PDF export writes to a temporary output, validates with `PdfRenderer`, then finalizes; source photo hashes were verified unchanged in Story 1.8.
- **Bounded data backup surface:** the manifest disables Android backup and backup rules exclude app domains. This avoids silently promising cross-device backup, but also means uninstall/device loss can destroy local-only data. The test verifies configuration, not actual OEM restore behavior.
- **No cloud requirement:** local-only persistence fits the offline scope and avoids a new remote copy of sensitive field photos.

## 3. Risks and evidence status

| Risk | Evidence status | Impact | Safe follow-up |
|---|---|---|---|
| Project grouping is absent. | **CONFIRMED** relative to the latest owner prompt: no Project entity/`projectId`/screen/route in current source or schema. Requirement is new relative to `todo.txt`/PRD/architecture. | Implementing without owner-approved source-of-truth alignment risks an unplanned incompatible schema change. | Decide whether to add Project as a product requirement; preserve all current IDs and report data in a forward migration. |
| Project backfill policy for old reports is unspecified. | **UNVERIFIED decision**, not an implementation defect. | A blank/non-null FK migration needs deterministic handling; user-visible categorization could surprise users. | Approve “Legacy project”/archive behavior, then design migration and rollback evidence. Never silently drop or merge reports. |
| Photo file and DB transactions are separate. | **CONFIRMED architectural boundary; failure case UNVERIFIED.** Capture final file rename can precede DB transaction. | Process death can leave an orphan file; inverse ordering could leave a DB row without a valid file. | Add a narrowly scoped controlled process-death/reconciliation test before adding Project schema; do not delete unknown files automatically. |
| Reordering with tombstones may collide with unique sort-order index. | **UNVERIFIED hypothesis.** `stageManualOrder` reindexes ACTIVE rows while unique `(reportId, sortOrder)` covers persisted rows; no failing scenario was reproduced. | Reorder may transaction-fail or rollback when a deleted row retains a target order. | Add a deterministic fixture with active and pending-deletion rows, then confirm/fix only if reproduced. Preserve existing sort order on failure. |
| Export file/database reference can diverge. | **PARTIALLY CONFIRMED boundary; crash/recovery behavior UNVERIFIED.** Exports are file-backed and Room lacks ExportJob. | Orphan temporary/final PDFs or stale reference after process kill/storage exhaustion. | Define file ownership and recovery before adding export history; verify temp cleanup and finalization without deleting source reports/photos. |
| Template soft-delete and report references need lifecycle coordination. | **PARTIALLY CONFIRMED** by template revision/hash and retention tests; full cleanup/reference count behavior not audited as a destructive scenario. | Premature purge could make old report preview impossible. | Maintain revision retention while referenced by a Report/export; add integrity check before any purge feature. |
| Template revisions and existing report field values are fixed-schema. | **CONFIRMED.** Current Report form uses fixed fields; builder does not persist an arbitrary per-template typed-value set. | A future field builder or template switching may drop/ambiguously map values. | Stable field IDs and explicit compatibility preview; add new persistence additively and migrate legacy fixed values. |
| Android backup disabled. | **CONFIRMED configuration; actual device restore NOT TESTED.** | Device loss or uninstall can remove all local data. | Make local-only data lifetime explicit to users; owner decision required before changing privacy/backup policy. Do not silently enable cloud/OS backup. |
| Existing documentation disagrees with implementation. | **CONFIRMED.** `DATA-MODEL.md` describes no DB and Room-backed template/export metadata; actual code has Room v7 Report/Photo and file-backed templates/exports. | Future migration/design work may target a nonexistent persistence layout. | Correct stale design docs only after owner-approved audit and with a traceable change; do not rewrite them in this no-implementation audit. |

## 4. Project relationship proposal — migration gate

If owner approves Project as a canonical requirement, the narrowest additive model is:

- Add `ProjectEntity` with stable ID, display name, optional descriptive fields, creation/update timestamps, and archived state.
- Add non-null `ReportEntity.projectId` and FK with `RESTRICT` semantics; never cascade-delete Reports/Photos.
- Use a migration from current v7 that creates one deterministic archived/visible legacy Project as approved and assigns each existing Report exactly once. Preserve report/photo IDs, fields, sort order, file paths/hashes, delete states, pinned template revisions/hashes, and active-report selection.
- Keep templates globally reusable; Project does not own a template. Preserve current custom template files/revisions.
- Do not rewrite photo files during a relationship-only migration.
- Commit Room transactionally; version/backup the database before testing migration fixtures; never use destructive fallback.

This model is **not implemented or approved**. Backfill label, archive behavior, Project requiredness, hard-delete policy, and whether changing Projects is reversible remain owner decisions.

## 5. Required non-destructive integrity tests before any schema migration

1. Build fixture databases for every supported schema version, not just a fresh v7 database; migrate each to the new version and compare all pre-existing row IDs and serialized values.
2. Create two Projects with multiple Reports, distinct photo sets, and reused template revisions; verify FK association and no cross-project photo leakage after restart.
3. Edit/hide/delete a custom template after Reports reference it; verify old preview and PDF remain based on the pinned snapshot.
4. Exercise Report deletion with photos: Room RESTRICT must prevent silent cascade; explicit user-confirmed deletion must update files/rows safely and be recoverable on interruption.
5. Exercise photo reorder with pending deletions and duplicate sort orders; ensure either safe normalized ordering or unchanged state on failure.
6. Kill the process at controlled capture/export checkpoints; identify/retain orphaned files for diagnosis and never auto-delete unknown originals.
7. Simulate storage-full/error during temp PDF write; ensure no truncated “final” is exposed and Report/source files remain intact.
8. Reopen database/app after migration; verify active report/project, template revisions, notes, captions, photo order, and page preview.
9. Verify Android backup behavior on a supported emulator/device if the privacy policy requires it; current manifest assertions alone are insufficient evidence.

## 6. Decision and regression controls

- Keep current v7 Room DB and immutable/file-backed template revision strategy for this audit; no destructive migration is justified.
- Treat Project as a requirement delta, not permission to modify schema in this audit.
- Do not add Project as template owner; it conflicts with the owner’s cross-Project reusable-template rule.
- Preserve `ON DELETE RESTRICT`, photo originals, custom template revisions, PDF temp/final validation, and `todo.txt`.
- Any later migration requires approved schema design, migration fixtures for all supported versions, rollback/backup availability, targeted instrumentation, and a user-visible data-retention explanation.

**Audit result:** core report/photo/template snapshot protections exist, but Project grouping, arbitrary template field persistence, file/DB crash recovery, backup restore behavior, and the two identified transactional edge cases are not fully verified. This is not a finding of actual data loss.