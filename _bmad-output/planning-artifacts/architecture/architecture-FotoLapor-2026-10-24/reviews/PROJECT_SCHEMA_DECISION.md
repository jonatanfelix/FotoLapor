# V2-G02 — Project schema decision record

**Decision status:** NOT APPROVED FOR PRODUCTION. The owner-approved relationship contract is retained; this record does not promote remaining engineering proposals into product decisions.

## Locked product invariants

- One Project has many Reports; each Report has exactly one Project in the final schema.
- Templates remain global/reusable. Each Report retains its exact pinned template revision and definition hash.
- Photo ownership remains `Photo.reportId`; do not add `Photo.projectId`.
- Existing Reports move visibly into `Laporan Sebelumnya`; archiving does not delete Reports or Photos.
- Local Project, Report, Photo, and PDF counts remain unlimited; no destructive migration.

## Verified technical facts

- The V1 baseline Room schema is v7 and has no `projects` table or `reports.projectId`; an isolated registered v8 candidate now exists in the workspace, as recorded below.
- `photos.reportId` is a restricted FK to `reports.id`; DataStore `activeReportId` is separate from Room.
- At this decision-record snapshot, test-only SQLite evidence did not validate Room v8. This technical fact was superseded by the isolated registered-candidate API36 run on 2026-10-28 06:38; see the follow-up section below. No production schema approval follows from that test.

## Proposed minimum shape — still provisional

```text
Project(id, name, createdAtEpochMs, updatedAtEpochMs, isArchived)
Report(...existing v7 fields..., projectId NOT NULL FK RESTRICT)
Photo(...unchanged v7 fields..., reportId FK RESTRICT)
```

The isolated Room-v8 candidate now uses this shape and has a generated/validated Room schema identity in UUID-fixture tests. The candidate is not approved for rollout; field/default/backfill policy and product-flow integration remain open.

## Legacy backfill candidate — still provisional

- For populated v7, create one stable-ID, visible Project named exactly `Laporan Sebelumnya`; assign every Report row regardless of status/delete state.
- Candidate timestamps use the earliest existing Report creation time.
- Candidate behavior for empty v7: create no empty legacy Project.

The name is owner-approved; the stable ID, timestamp rule, and empty-v7 behavior have not been separately approved. The fixture did not test empty v7. No production backfill occurred.

## Required before production schema work

1. Owner confirms the minimal Project fields and empty-v7/backfill policy.
2. Export Room schema v8 and verify exact defaults, indexes, FK and Room identity.
3. Run all supported v1–v7 migration fixtures, close/reopen, and fault/recovery cases.
4. A disposable API36 Room-v7 WAL checkpoint/close/copy/quick_check/Room-reopen fixture now passes; still verify the backup procedure as part of the approved migration flow, including separately preserved DataStore and file stores. No real database restore was tested.
5. Obtain specific approval for the Room migration story; V2-G02 remains open until all required acceptance criteria pass.

## Isolated Room 7→8 implementation evidence — 2026-10-28 06:38 +07

- Candidate files: `app/src/main/java/com/fotolapor/poc/report/data/ProjectEntity.kt`, `ProjectMigration7To8.kt`, `ReportRepository.kt`; exported schema `app/schemas/com.fotolapor.poc.report.data.ReportDatabase/8.json`.
- API36 `emulator-5560`, dedicated `FotoLapor_API36_Overnight`: build `BUILD SUCCESSFUL`; focused `ProjectRoomMigrationInstrumentedTest` `OK (3 tests)`. The tests use UUID `MigrationTestHelper` databases only and assert v1–v7 populated paths, empty-v7 no-project behavior, exact v8 identity `354efb9aaf5143c6e36b0cba5dd50664`, row/pin preservation, FK/index correctness, and injected rollback/retry. Evidence: `test-results/v2-g02/room-migration/0d251e7e369244e981591f41c2aa5df5/`.
- `Report.projectId` is non-null with `ON DELETE RESTRICT`; Photos remain Report-owned. Existing rows are assigned to `Laporan Sebelumnya` only if there are existing Reports. This implements the owner-approved grouping/retention requirements plus a provisional no-empty-legacy default; the exact target/backfill is still not approved for production.
- Independent review found P1: current `ReportDraft`/`createDraft()` has no Project assignment. On populated upgrades, new Reports use the schema default and silently join the legacy Project; fresh/empty databases have no parent and reject insertion. Do not launch or release this candidate. G03 must explicitly create/select a Project.
- Remaining: baseline-to-commit provenance; post-successful-v8 process restart and external-file checks; low-storage preflight and pre-swap failpoint; backup/recovery execution; final owner/schema approval. V2-G02 stays `IN_PROGRESS`; V1 Gate 2 stays `IN_PROGRESS`.
