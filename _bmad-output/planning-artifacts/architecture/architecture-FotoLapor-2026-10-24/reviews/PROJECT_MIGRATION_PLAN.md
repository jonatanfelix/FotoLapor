# FotoLapor — Project Relationship and Room Migration Plan

**Status: Historical proposal; an isolated registered Room-v8 candidate and tests now exist. No real/default database was opened or migrated, and no rollout is approved. See §9 for current evidence and remaining gates.**

## 1. Verified starting state

- Room database `ReportDatabase` is **version 7**, with `ReportEntity` and `PhotoEntity` (`app/src/main/java/com/fotolapor/poc/report/data/ReportRepository.kt:46–79,154–242`).
- Report has no `projectId`. It already stores template ID, schema version, content revision, definition SHA-256 and template name.
- Photo has `reportId` FK to Report, `ON DELETE RESTRICT`, and indexes including unique `(reportId, sortOrder)` (`PhotoRepository.kt:74–117`). Do not add Project ownership to Photo.
- `activeReportId` lives in DataStore and is independent of the Room tables (`ReportRepository.kt:248–252`). Preserve its value and semantics.
- Templates are immutable, file-backed revisions; Reports pin them by revision/hash. Keep this global ownership.
- Exported Room schema JSON exists for versions 1 through 7 under `app/schemas/com.fotolapor.poc.report.data.ReportDatabase/`.

## 2. Owner-approved relationship contract

1. One Project contains zero or more Reports; every Report has exactly one Project.
2. A Project is reusable; new Reports do not force a new Project.
3. Template remains global and may be used by Reports in multiple Projects. Each Report keeps its exact pinned template revision.
4. Photo remains owned by Report. Project is resolved through Report, not a second `Photo.projectId`.
5. Existing Reports move into one visible Project named exactly `Laporan Sebelumnya`; they are not removed or rewritten beyond the required relationship.
6. Archiving a Project never deletes or hides access to its Reports/Photos; it changes list/filter state only.
7. Project, Report, Photo and PDF use no artificial local quotas.

## 3. Room v8 schema candidate (isolated; not owner-approved for rollout)

### `projects`

Minimal initial fields:

```text
id                 TEXT PRIMARY KEY
name               TEXT NOT NULL
createdAtEpochMs   INTEGER NOT NULL
updatedAtEpochMs   INTEGER NOT NULL
isArchived         INTEGER NOT NULL DEFAULT 0
```

Do not add description, color, sharing, team, billing, sync or cloud fields without a separately approved need.

### `reports`

- Add `projectId TEXT NOT NULL`.
- Foreign key: `projectId REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT`.
- Add an index on `projectId` (or `(projectId, createdAtEpochMs)` only if the approved project list query needs the compound order).
- Preserve every v7 column, default, primary key, report ID, template pin, `status`, `deleteState`, revision, watermark/GPS policy, notes and timestamps.

### `photos`

Keep current columns, primary key, `reportId` FK to `reports` with `ON DELETE RESTRICT`, unique `reportId/sortOrder`, other indexes, photo order, IDs, metadata and file paths unchanged. No Photo rows or originals move during a relationship-only migration.

### Legacy seed policy

- Create a stable-ID Project named `Laporan Sebelumnya`, with `isArchived=0`, and assign every existing v7 Report to it.
- Backfill all Report rows without filtering by status, including draft/archived or pending-cleanup rows. Preserve their states; do not clean or delete during migration.
- `createdAtEpochMs`/`updatedAtEpochMs` can be seeded deterministically from the earliest existing Report timestamp (and same value for both) so migration does not manufacture unrelated project history.
- **Proposed edge case, not owner-approved:** if the v7 database has zero Reports, create no empty legacy Project. Confirm this before implementation.

## 4. Migration shape: v7 → v8 manual rebuild

A populated SQLite table cannot gain a validated non-null FK safely through a simple nullable `ALTER TABLE`; a table rebuild is the proposed way to make “exactly one Project per Report” a database invariant. Adding an association table was considered but rejected provisionally: it needs extra trigger/application machinery to guarantee every Report has exactly one mapping.

Proposed transaction sequence (exact SQL must be generated/validated against the exported Room v7/v8 schemas before use):

1. Create `projects`; insert the stable legacy Project if any Report rows exist.
2. Create `reports_v8` with the complete v7 Report column set plus non-null `projectId` FK/index definition. Copy every Report field and ID, setting only `projectId` to the legacy Project ID.
3. Create `photos_v8` with the exact existing `PhotoEntity` schema/FK/index contract, referencing `reports_v8`. Copy every Photo column and row unchanged.
4. Verify staging row counts and staged FK references before dropping anything.
5. Drop old `photos` first, then old `reports` (child before parent); rename the staging Report table to `reports`, then staging Photo table to `photos`. Recreate the exact Room index names and definitions after the rename.
6. Run `PRAGMA foreign_key_check`; require zero rows. Let Room validate the final schema and set the new version to 8.
7. No `fallbackToDestructiveMigration`, `DROP`-and-recreate fallback, data filtering, or automatic cleanup.

At the time this proposal was written, the rebuild sequence had not been tested. Since then, the isolated candidate passed the supported Room v1–v7 fixtures and rollback/retry cases; see §9 and `test-results/v2-g02/room-migration/1ac46e9339e84336a9908318decb6a5b/`. The low-storage branch uses an injected zero-available-bytes provider; actual filesystem exhaustion remains untested.

## 5. Required isolated fixtures and assertions

Use current exported schemas and the project’s Room migration-test setup; never point migration tests at the installed app’s `reports.db`.

### Migration coverage

- Build v1, v2, v3, v4, v5, v6 and v7 databases from their exported schemas; migrate every supported version through the chain to v8 and validate Room’s schema.
- Seed v7 with at least three Reports: draft, completed/archived as supported, and pending-delete; include one with no Photos and others with multiple Photos; preserve Unicode, nullable location, notes, watermark/GPS consent, revisions and metadata.
- Seed different pinned template hashes/revisions, one reusable template ID across Reports, distinct ordered Photo IDs, source hashes, private relative paths and existing delete states.
- Seed DataStore `activeReportId` separately and verify it still resolves to the same Report after reopen.
- Include an empty v7 DB to settle the proposed no-empty-legacy-Project behavior.
- Verify exact row counts/IDs/serialized values for Report and Photo; every old Report maps exactly once; every Photo retains its old `reportId` and order; file hashes and template revision hashes are unchanged.
- `PRAGMA foreign_key_check` returns no rows; Room schema validation succeeds; close/reopen preserves the same results.
- Create two Projects in repository tests; reuse one template across both; assert no photo/report cross-link. Archive one Project and assert its Reports/Photos remain queryable through the archived-project route.

### Failure / rollback fixture

- Add a test-only migration phase hook or equivalent controlled failpoint after staging copies but before old-table drop/rename.
- Inject an exception. Assert v7 `user_version`, original schema, original IDs/values, photos/order and file hashes remain intact; no partially migrated staging tables are presented as the live schema.
- Reopen the fixture through the v7 database implementation and verify it remains usable. Do not run this failure test against the installed application database.
- Also exercise a constrained-storage failure before migration starts; migration must refuse/return a clear recoverable error rather than begin a partial destructive fallback.

## 6. Backup, recovery and rollback

Before any release that may open real v7 user data:

1. Run migration only on process startup, before any new v8 writes. Ensure the old Room instance is closed/quiescent.
2. Verify the v7 database with `PRAGMA quick_check`, checkpoint WAL, close the database, then create a consistent local backup and verify by reopening the copy and checking its schema/row counts. Do not raw-copy an active WAL database. Preserve `filesDir/photos`, template revisions, PDFs and DataStore; the schema migration itself must not rewrite them.
3. If a verified backup cannot be made or temporary free-space preflight fails, do not start the migration. No automatic fallback to destructive migration.
4. A transactional migration failure must leave the v7 database usable. Preserve the backup until v8 schema validation, first app reopen and report/photo/template checks all pass.
5. If post-commit startup validation fails before v8 accepts writes, retain the v7 backup and use a controlled recovery build/process. Do not silently discard v8 state.
6. A v7 APK cannot safely open a v8 schema. After users can write v8 data, do not claim automatic downgrade/rollback to v7; use a forward repair migration. Any restore of the v7 snapshot is only valid before v8 writes or after an explicitly designed, verified reconciliation. Never drop user edits to make downgrade easier.

This remains a rollout proposal. The isolated candidate now has bounded Room-v7 WAL-copy and Room-v8 fixture evidence; no complete app backup/restore, production rollback, real database, or post-commit user-data recovery was executed. See §9.

## 7. Data/UI invariants after implementation

- `Laporan Sebelumnya` initially appears in the Project list and its Reports can be opened.
- Quick Add reuses a clearly selected/current Project; a Project selection cannot silently diverge from the Report ID captured by Camera.
- Project archive is reversible and does not cascade to Reports, Photos, custom template revisions or PDFs.
- Existing Report preview/export keeps its pinned template revision/hash even after global template edit/hide/delete.
- Unchanged `activeReportId` remains valid because old Report IDs are retained.
- No additional Project-level ownership or quotas are introduced for Templates/Photos/Reports/PDFs.

## 8. Gate decision

**Candidate present only in the isolated workspace and tested on synthetic UUID fixtures. No real app database was opened or migrated.** V2-G02 is not PASS: exact target/backfill approval, committed-baseline provenance, complete backup/recovery proof, and the Project-assignment integration defect remain unresolved. Do not roll out until every gate criterion and owner approval are satisfied.

## 9. Follow-up verification — isolated Room 7→8 candidate — 2026-10-28

- Candidate files: `ProjectEntity.kt`, `ProjectMigration7To8.kt`, `ReportRepository.kt` and exported Room schema `8.json`; Room identity `354efb9aaf5143c6e36b0cba5dd50664`. Candidate backfills existing Reports to the stable legacy Project, keeps Photos owned by Report, and builds the final Photo FK against the final Report table.
- Latest focused run: `scripts/test-v2-g02-room-migration.ps1` → exit 0, build successful, `emulator-5560`/API36. `ProjectRoomMigrationInstrumentedTest` reports `OK (6 tests)`; detailed status codes show **five PASS and one intentional host-phase assumption SKIP**. The five include all v1–v7 fixtures, empty v7, post-body rollback/retry, failure immediately before the first table swap, and injected insufficient-space preflight refusal followed by a real-available-space retry. Evidence: `test-results/v2-g02/room-migration/1ac46e9339e84336a9908318decb6a5b/`.
- A separate host-orchestrated successful-v8 process-stop/reopen run returned `OK (1 test)` in each `prepare` and `verify` phase after force-stopping only FotoLapor/test packages. Report/Photo digests, pinned template values, active Report ID, source/template/export hashes, `user_version=8`, Room identity and foreign keys matched. Evidence: `test-results/v2-g02/room8-process-restart/99e68849bb31409fa6000da2b40cb927/`.
- Production preflight estimates `2 × max(page_count × pageSize, main DB file length) + WAL bytes + 16 MiB` using saturating arithmetic and `StatFs.availableBytes`. This is a conservative estimate, not a guarantee; free space may change after the check, so transactional rollback remains necessary. Zero-space injection proves the refusal path occurs before staging DDL; emulator storage was not filled and actual `ENOSPC` was not simulated.
- Remaining gates: owner approval of exact schema/backfill/empty-database policy, baseline provenance, full application backup and restore, project assignment in report creation, real low-storage behavior, and post-commit recovery after writes. No V2-G02 or V1 Gate 2 PASS is inferred.

