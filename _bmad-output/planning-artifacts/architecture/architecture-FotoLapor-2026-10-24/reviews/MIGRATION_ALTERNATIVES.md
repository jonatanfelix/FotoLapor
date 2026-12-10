# V2-G02 — Project migration alternatives

**Status:** the alternatives and earlier SQLite/API36 evidence are a planning baseline. A registered Room-v8 candidate was subsequently added only in the isolated workspace; see the dated follow-up below. This file does not approve production rollout.

## Verified baseline

- Room v7 exports contain `reports` and `photos`; Report has no Project key.
- `photos.reportId` references `reports.id` with `ON DELETE RESTRICT`; immutable pinned template ID/revision/hash remain on Report. `activeReportId` is in DataStore.
- Exact v7 SQL and migration chain were inspected from `app/schemas/com.fotolapor.poc.report.data.ReportDatabase/1.json` through `7.json` and `ReportRepository.kt`.
- API36 disposable emulator: `emulator-5560`, SQLite runtime previously observed as 3.44.3. Physical phone was not accessed.

## Candidate A — direct `reports.projectId` FK with table rebuild

Create the minimal `projects` table, stage `reports_v8` with `projectId TEXT NOT NULL REFERENCES projects(id) ON DELETE RESTRICT`, copy all Report fields and IDs, stage `photos_v8` with the original Report FK and all Photo columns, validate staging, drop child before parent, rename, and recreate the Room index names.

The test-only implementation is in `app/src/androidTest/java/com/fotolapor/poc/report/ProjectMigrationDesignInstrumentedTest.kt`. On a real isolated Room-v7 fixture, API36 instrumentation verified:

- 3 Reports and 3 Photos preserved exactly by column/value comparison, including draft, completed, pending-delete, Unicode/null metadata, ordered photos and distinct pinned template revisions/hashes.
- Exactly one candidate `Laporan Sebelumnya` Project; every Report has a non-null Project FK; `PRAGMA foreign_key_check` is empty; original Photo FK/index names and `RESTRICT` delete actions remain.
- Synthetic source-photo, template-revision and export-snapshot hashes remain unchanged. The separate test DataStore `activeReportId` remains unchanged and still resolves to a Report ID.
- Injected failure after staging but before swap rolls back the transaction; no Project/staging tables remain, user_version stays 7, and the v7 Room database reopens with all fixture rows.

Logs and limitations: `test-results/v2-g02/migration-red-instrumentation.log`, `migration-candidate-build.log`, `migration-candidate-instrumentation.log`, and `final-migration-instrumentation.log`.

**Important:** this is not a Room `Migration(7, 8)`. The test-only SQL leaves `PRAGMA user_version=7` and Room's v7 identity hash untouched. A separate disposable API36 Room-v7 WAL checkpoint/close/copy/quick_check/reopen fixture now passes; it is not a full app backup, real restore, or migration integration. Room v8 schema validation, historical v1–v6 paths, low-storage preflight, active-transaction process-death, post-commit recovery, and the empty-v7 policy remain untested.

## Candidate B — Project plus `report_projects` association

A test-only association table used `reportId` as its primary key and FKs to Reports and Projects. A populated v7 fixture retained valid foreign keys while one Report intentionally had no association row: the orphan count was 1 and `PRAGMA foreign_key_check` remained empty.

A bare association table therefore does not enforce “exactly one Project per Report.” Triggers or mandatory transactional application writes would add enforcement and more moving parts; they were not implemented or tested.

## Comparison / recommendation

The direct FK better expresses the owner-approved invariant in SQLite and uses fewer runtime joins. Its table rebuild is more delicate, so the test is evidence for further isolated Room migration work—not production readiness. The bare association alternative is insufficient without additional enforcement.

**Recommendation:** continue the direct-FK candidate through Room v8 schema generation and every supported-version fixture, then obtain owner approval for the final schema/backfill decision before touching production source or data. Do not mark V2-G02 PASS from this POC.

## Sources

- [Room migration guide](https://developer.android.com/training/data-storage/room/migrating-db-versions)
- [SQLite ALTER TABLE](https://www.sqlite.org/lang_altertable.html)
- [SQLite foreign keys](https://www.sqlite.org/foreignkeys.html)
- [SQLite transactions](https://www.sqlite.org/lang_transaction.html)

## Additional fixture evidence — V2-02-06 — 2026-10-28 05:12 +07

The API36-only test candidate now exercises an empty v7 Room fixture and preserves extreme `Photo.sortOrder` values (`Int.MIN_VALUE`, `Int.MAX_VALUE`) across the test-only direct-FK rebuild. The candidate does not seed an unassociated legacy Project when the fixture has no Reports; this is **observed behavior only**, not an owner-approved product policy. A post-copy write attempting a duplicate per-report sort order fails with `SQLiteConstraintException`, and the FK check remains empty. See `MIGRATION_POC_RESULTS.md` and `test-results/v2-g02/migration-g02-02-06-instrumentation-final.log` (`OK (5 tests)`). This remains SQLite candidate evidence, not a Room v8 migration/identity test.

## V2-02-01 baseline inventory — PARTIAL — 2026-10-28 05:16 +07

The project copy contains schema exports `1.json`–`7.json`, each with matching `database.version` and recorded `identityHash`. `ReportDatabase` is Room v7; `open()` registers the continuous 1→2→3→4→5→6→7 chain. KSP writes to `app/schemas`; current catalog declares Room 2.8.5/KSP 2.3.12; the inspected instrumentation declarations include AndroidX/Compose tests but no `room-testing`. The selected Room source/config contains no `fallbackToDestructiveMigration`.

The audit cannot satisfy the requirement to match schema/config/test hashes to a committed baseline: current HEAD is `05411087d4d045bf61b6ad76f21ee18447a71d60`, the relevant Room source and seven schema files are untracked, and `app/build.gradle.kts` plus `gradle/libs.versions.toml` are staged additions with different worktree contents. Exact identities/hashes/status are in `test-results/v2-g02/v2-02-01-baseline-inventory.txt`. No index/commit mutation was attempted. V2-02-01 remains incomplete; this finding does not block safe synthetic tests, but no current Room source/schema is called a committed baseline.

## Registered Room 7→8 candidate follow-up — API36 — 2026-10-28 06:38 +07

- Provisional choice for further isolated testing: direct `Report.projectId NOT NULL FK RESTRICT` and rebuild; the association table does not enforce exactly one Project without additional triggers/write coordination.
- The candidate now exists in the isolated app source (`ProjectEntity.kt`, `ProjectMigration7To8.kt`, `ReportRepository.kt`) and exported Room schema v8. This supersedes the earlier statement that no Room v8 identity was tested, but is not a production schema decision.
- API36 `emulator-5560` runner `scripts/test-v2-g02-room-migration.ps1` built/installed app + AndroidTest APKs and returned `OK (3 tests)` for all v1–v7 populated migrations, empty v7, and injected transactional rollback/retry. Exact identity `354efb9aaf5143c6e36b0cba5dd50664`; evidence: `test-results/v2-g02/room-migration/0d251e7e369244e981591f41c2aa5df5/`.
- The first actual Room-open test exposed that SQLite left the final Photos FK targeting staging table `reports_v8` after rename. The migration was revised to stage copied photo rows without an FK, swap Reports, then create final `photos` against final `reports`. The exported schema and runtime FK assertions now agree.
- Independent code review confirmed FK/schema identity, but found P1: report creation lacks Project assignment. Populated upgrades silently route new reports to the legacy Project; fresh/empty DB inserts fail. G03 must wire explicit Project create/select. The review is recorded in canonical `COUNCIL_G02.md`.
- Decision remains `REVISE / EXPERIMENT REQUIRED`: safe only for isolated UUID-fixture validation. Owner approval of final schema/backfill, low-storage/pre-swap/restart recovery and backup proof remain open. No default/user database was opened; no app activity was launched.
