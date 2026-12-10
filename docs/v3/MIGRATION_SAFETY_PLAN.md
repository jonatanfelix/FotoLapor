# V3 Migration Safety Plan — Room v8 to v9

**Status:** Implemented and verified only against isolated synthetic fixtures; not run against a user/default database.  
**Current database:** Room v9 candidate (`reports`, `projects`, `photos`, `report_field_values`); `ReportDatabase` declares version 9 and retains registered migrations through v8→v9.

## Minimum database delta

The implemented additive migration adds only `report_field_values`:

```text
reportId TEXT NOT NULL
fieldId TEXT NOT NULL
valueType TEXT NOT NULL
valueJson TEXT NOT NULL
updatedAtEpochMs INTEGER NOT NULL
PRIMARY KEY(reportId, fieldId)
FOREIGN KEY(reportId) REFERENCES reports(id) ON UPDATE NO ACTION ON DELETE CASCADE
INDEX(reportId)
```

Current synthetic upgrade coverage includes populated Room v1–v7 fixtures each migrated through the registered chain to v9, plus a controlled v8→v9 mid-callback failure with rollback and retry. Both run on the API36 emulator using disposable MigrationTestHelper databases.

No existing `reports`, `photos`, `projects`, template files, or `DataStore` rows are rewritten. Existing reports simply have zero dynamic field-value rows. No `projectId` change is part of V3.

## Implemented migration and verified behavior

1. Room v9 schema is generated from the actual annotated entity; its composite key, `reportId` index, non-null columns, and cascading report-child foreign key are recorded in `app/schemas/com.fotolapor.poc.report.data.ReportDatabase/9.json`.
2. `Migration(8, 9)` creates the child table and index without rebuilding existing tables or enabling destructive fallback.
3. The existing v7→v8 Project migration remains registered and unchanged by this v8→v9 field-value delta.
4. Repository validation checks active Report, field identity/type from pinned revision, and expected Report revision; replacement and revision bump occur in one transaction.
5. `ReportFieldValueEntity` rows cascade only with physical deletion of their owning report, after the report deletion lifecycle. Archiving a Project is non-destructive.
6. API36 fixture tests verify the populated v1–v7→v9 chain. A separate failure/retry probe mirrors the current v8→v9 DDL in a test-only migration callback and injects an exception; production-chain retry succeeds. This tests Room rollback semantics for matching operations but does not inject inside the private production migration object itself.

These tests do not prove backup restore or migration on a user/default database. The cascade choice differs from the earlier proposal's `RESTRICT`; the implementation relies on the existing report deletion lifecycle and Room transaction semantics. If deletion ordering changes, revise and test this contract before altering it.

## Synthetic fixture coverage and remaining cases

Verified on the API36 emulator using disposable databases:

- `ProjectRoomMigrationInstrumentedTest.everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV9`: loops Room v1 through v7; each populated fixture migrates to v9 and verifies retained Report/Photo rows, the `Laporan Sebelumnya` project assignment, active Report key, indexes, foreign keys, and Room identity.
- `ProjectRoomMigrationInstrumentedTest.injectedFailureAfterV8ToV9BodyLeavesFixtureReadableAndRetryable`: mirrors the current v8→v9 DDL in a test-only migration callback, throws after DDL, verifies Room rolls back to v8 without losing existing rows, then retries with production migrations and validates v9. The test does not invoke the private production migration instance for the failure phase.
- `ReportDynamicFieldsInstrumentedTest.fieldValuesAreTypedReportScopedRevisionCheckedAndPersistent`: typed values, report scope, pinned-field validation, optimistic revision check, persistence.
- `ProductPdfExportJobInstrumentedTest.persistedSnapshotAndRetryKeepPinnedReportInputsAndLayout`: field values survive frozen export snapshot save/load/retry.

Evidence: `test-results/v3/room-v7-v9-chain-9b94374624cc4c51938952f33424a512/README.md` and `test-results/v3/room-v8-v9-rollback-921ec32497474710b02819a55a79b612/README.md`.

Not established by these tests: post-delete cascade behavior as a separate assertion, backup/restore, low-storage behavior, migration against any default/user database, and real-device migration.

## Backup, rollback and recovery

- Before any future production rollout: verified backup coverage must include Room DB with WAL-consistent copy, DataStore `activeReportId`, all original photos/derivatives, immutable template revisions, and private exports. Existing synthetic migration evidence is not a real restore test.
- A successful v9 database is not downgraded by a reverse migration; SQLite value loss is prohibited. Recover a bad post-migration database from a verified full backup before new v9 writes, or ship a forward repair migration preserving values.
- Keep old template revision files and user source photos; do not use low-space recovery by deleting them.
- Never test migration by installing onto the current default emulator DB. Use named disposable database fixtures in instrumentation. Do not install to or operate on physical device.

## Verification evidence

API36 tests ran against `FotoLapor_API36(AVD)`, serial `emulator-5554`, with named disposable databases. The currently retained connected-test XML path is under `app/build/outputs/androidTest-results/connected/debug/`; reruns can overwrite that canonical test output, so final evidence must be copied to a timestamped `test-results/v3/` location. No APK/database/user-data digest was used as proof of a restore.

Focused API36 evidence: populated v1–v7→v9 chain and rollback/retry runs are recorded in the two evidence directories above. Each has command, device identity, build/install records, instrumentation output, APK hashes, logcat, and a statement that the default database was untouched. Earlier failed test-harness attempts are preserved and diagnosed in the rollback README; they are not product failures or PASS evidence.

## Not authorized / not claimed

No migration against a user database, no production rollout, no destructive fallback, no test that fills storage, and no claim of verified restore until an actual restore fixture is executed. V2 G02 and V1 Gate 2 remain separately tracked.
