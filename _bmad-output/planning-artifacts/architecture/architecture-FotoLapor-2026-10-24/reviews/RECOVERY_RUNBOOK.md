# V2-G02 — Project migration recovery runbook

**Status:** design proposal with passing fixture-only WAL backup and rollback/process-stop experiments. No real app/user database or production backup/restore was used; this does not authorize migration rollout.

## Evidence already obtained

On API36 `emulator-5560`, the test-only direct-FK rebuild injected an exception after staging data was copied and before the live-table swap. The transaction rolled back: original Room-v7 schema/rows remained readable, no staging tables remained, `user_version` stayed 7, and the v7 Room implementation reopened the fixture. Synthetic photo/template/export file hashes and a test-specific `activeReportId` were unchanged. See `test-results/v2-g02/final-migration-instrumentation.log` and `app/src/androidTest/java/com/fotolapor/poc/report/ProjectMigrationDesignInstrumentedTest.kt`.

The earlier rollback fixture did not cover WAL backup, low storage, post-commit migration, Room v8 identity, or real data. A later isolated API36 Room-v7 fixture verifies only a WAL checkpoint/close/copy/reopen boundary; it is not a complete app-data backup or production restore.

## Additional fixture evidence — WAL backup boundary

- Test: `ProjectMigrationDesignInstrumentedTest#checkpointedClosedWalV7CopyReopensAndPreservesRows`; runner: `scripts/test-v2-g02-wal-backup.ps1`; target: API36 `emulator-5560`, AVD `FotoLapor_API36_Overnight`; run token `45bf7f95ea394e7481187780170e46a3`.
- The synthetic Room-v7 fixture explicitly entered WAL mode, disabled automatic checkpointing for the test connection, committed a Report update, and asserted a non-empty `-wal` file. It passed source `quick_check`/foreign-key checks, requested `wal_checkpoint(TRUNCATE)`, and asserted no busy reader and equality of logged/checkpointed frame counts.
- After closing the SQLite handle, the test copied only the main database file to a separate UUID backup name. The source/copy SHA-256 values matched. The copy passed `user_version=7`, `quick_check`, foreign-key, full Report/Photo row-digest checks, and reopened through the Room-v7 implementation; Report/Photo counts and the active Report ID were verified. Synthetic file references remained present.
- Focused build `:app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain` returned `BUILD SUCCESSFUL`; both update installs returned `Success`; instrumentation returned `OK (1 test)`. Evidence: `test-results/v2-g02/wal-copy/45bf7f95ea394e7481187780170e46a3/`.
- First attempt `test-results/v2-g02/wal-copy/7c83c9b1822c4d709a4d6e21918d27c0/` failed only at the test's expected photo count: `countForReport` excludes one fixture Photo in `DELETE_PENDING`. The assertion was corrected to count active and pending rows separately; no product defect was reproduced. The failed run and post-failure logcat are retained.
- Scope limit: this copies a disposable SQLite file, not DataStore, photo/template/PDF contents, or a complete app backup. It does not test restore to real data, low storage, a Room 7→8 migration, process death inside a transaction, or post-commit recovery.

## Required preflight before any future real migration

1. Open the database through the approved v7 app build; run `PRAGMA quick_check` and `PRAGMA foreign_key_check` and record row counts/IDs for Reports and Photos.
2. Close/quiesce the Room instance. Do not raw-copy an open database while `-wal`/`-shm` files may contain live changes. Checkpoint/truncate WAL using the supported SQLite API, close, then copy the database and related file stores needed for recovery.
3. Verify backup file hashes and reopen the copy using the v7 implementation; compare schema, counts, Report IDs, Photo IDs/order, pinned template hashes and `activeReportId`. If verification or free-space preflight fails, do not migrate.
4. Preserve original photo files, immutable template revision files, export snapshots and DataStore. SQLite and these files are not one transaction.

## Future migration transaction

1. Run the Room `Migration(7, 8)` only with a verified, quiesced v7 backup and sufficient measured temporary space.
2. Create/stage the new tables, copy all fields and rows, verify counts and FK integrity before dropping old tables. Drop child before parent. No destructive fallback.
3. Allow Room to validate the exported v8 schema and set its identity/version only after the migration callback succeeds.
4. On an exception before commit, rely on the Room migration transaction to roll back; reopen through v7 and verify the old backup/DB before retry. Surface a recoverable error; never silently start with an empty database.
5. After commit but before v8 accepts writes, retain the v7 backup until v8 startup, report/photo/template checks and close/reopen pass.
6. After v8 writes, do not claim downgrade to v7 is safe. Use a forward repair or a separately designed reconciliation; do not discard v8 edits by restoring an old snapshot.

## Still required for V2-G02

- API36 low-storage preflight/failure fixture.
- Safe process-stop/reopen: the post-rollback, post-close v7 fixture boundary passed under V2-02-09; no process death during an open transaction or registered Room migration has been tested.
- Test-only API36 Room-v7 WAL checkpoint/close/copy/quick_check/Room-reopen fixture: **passed** (details above). Still required before rollout: exercise the verified-backup preflight inside the approved migration flow and define handling for the separate DataStore/file stores; no real DB restore was attempted.
- Room v8 schema identity validation from every supported v1–v7 path.
- Post-commit validation/recovery test and approved empty-v7 policy.
