# Council review — V2-G02 Project migration

**Outcome:** `EXPERIMENT REQUIRED`; direct-FK design is a provisional recommendation, not a production decision or gate approval.

- **Contrarian:** Rebuilding both Reports and Photos increases migration complexity. The association-table option avoids rebuilding Report rows, but the actual fixture showed it can leave a valid-FK Report without a Project mapping. Triggers or mandatory write transactions add enforcement complexity; no advantage is proven yet.
- **First Principles:** “Every Report has exactly one Project” is a core invariant. A non-null Report FK is the simplest database representation if it can be migrated safely.
- **Risk Officer:** API36 fixture covered one populated v7 shape and a post-staging transactional failure; direct copy, FK/index names, `RESTRICT`, file hashes and reopen were verified. It did not validate Room v8 identity, all v1–v7 paths, low storage, WAL backup, process death, or post-commit recovery. Real data remains untouched.
- **Operator:** A visible `Laporan Sebelumnya` parent preserves legacy reports without asking users to reselect photos. Project archiving must remain reversible and never cascade-delete reports/photos; no Project UI exists yet.
- **Evidence Keeper:** Three isolated instrumentation tests pass. The pre-migration invariant test was intentionally red because Room v7 has no `projectId`. The experiment leaves `user_version=7` and does not instantiate a Room-v8 database; it proves SQLite mechanics only. The association test produced one unmapped Report with no FK-check violations.

**Provisional recommendation:** keep the direct FK candidate for the next isolated Room migration stage. No production schema/entity code changed. Owner decisions V2-DEC-01/02 and the required recovery/schema tests remain open; V2-G02 is not PASS.

## Follow-up Council review — V2-02-10/12 WAL backup and recovery — 2026-10-28

**Proposal:** use an isolated Room-v7 fixture to prove the bounded database-only sequence: create committed WAL content, check integrity, checkpoint, close, copy the main DB file, verify the copy, then reopen it through Room v7.

- **Contrarian:** a one-connection fixture cannot establish safety under a concurrent writer, low storage, failed/partial copy, real app restore, or Room 7→8 execution. A passing copy test is not a release backup implementation.
- **First Principles:** a committed WAL frame must be folded into the main DB before copying only that file; the copy must contain the same rows and remain readable under the current Room-v7 identity.
- **Risk Officer:** all data was synthetic and UUID-scoped on the designated API36 emulator. No real app DB, device, filesystem fill, migration, or downgrade was attempted. Keep Room v7 and the original app state untouched.
- **Operator:** no user-facing behavior changes. The runbook fails closed when checkpoint/copy/verification or storage preflight fails; it forbids silent empty fallback and a v7 downgrade after v8 writes.
- **Evidence Keeper:** the focused instrumentation passed after an initial assertion-oracle error was corrected. Preserve both runs. The test verifies only a disposable SQLite main-file copy; it does not back up DataStore/media/template files or prove real restore/post-commit behavior.

**Observed result:** on API36 `emulator-5560`, build succeeded, both update installs returned `Success`, and `checkpointedClosedWalV7CopyReopensAndPreservesRows` returned `OK (1 test)`. It asserted WAL mode/non-empty WAL before checkpoint, `busy=0`, all frames checkpointed, post-close copy byte hash equality, `quick_check=ok`, empty FK check, identical Report/Photo digests, `user_version=7`, Room-v7 reopen, and unchanged active Report ID. Evidence: `test-results/v2-g02/wal-copy/45bf7f95ea394e7481187780170e46a3/`.

**Revision/decision:** accept the experiment as evidence for the V2-02-10 database-only fixture procedure. The existing recovery runbook satisfies the V2-02-12 written plan after its evidence/limits are updated. These task-level records do not close V2-G02 or authorize a Room 7→8 migration.

**Unresolved:** production migration integration, backup of non-database stores, low-storage preflight, process loss during an open transaction, every supported historical Room path, post-commit recovery, owner approval of schema/backfill, and current source/schema baseline provenance.

## Follow-up Council review — registered Room 7→8 candidate — 2026-10-28 06:38 +07

**Scope/evidence:** read-only review of the isolated Room entity/schema/migration, AndroidTest source and final API36 run `test-results/v2-g02/room-migration/0d251e7e369244e981591f41c2aa5df5/`. `ProjectRoomMigrationInstrumentedTest` reports `OK (3 tests)`; schema identity `354efb9aaf5143c6e36b0cba5dd50664`; the app activity/default DB was not opened. The five lenses below are one orchestrator’s structured review, supplemented by one independent read-only code review; this is not five independent reviewers or a native BMAD Council workflow.

- **Contrarian:** A non-null direct FK is simpler than an under-enforced association table, but the current default is not safe: `ReportEntity.projectId` silently falls back to `legacy-previous-reports`. Existing users would have new reports placed in the old-history bucket without explicit context.
- **First Principles:** Every new Report needs a deliberate Project parent. `ReportDraft`/`createDraft()` does not carry a Project ID. A legacy ID default cannot implement project selection.
- **Risk Officer:** v1–v7 populated migration, empty-v7, exact schema identity, FK/index/data invariants, and injected transaction rollback/retry passed on disposable UUID fixtures. The independent reviewer found a P1 rollout defect: populated upgrades misassign new reports to the legacy Project; empty/fresh databases reject Report inserts because the parent is absent. Low-storage preflight, pre-swap failure, successful-v8 process-stop/reopen and file-access checks remain open. No user/default DB is safe to exercise.
- **Operator:** A migrated user should see old work in `Laporan Sebelumnya`, but new work must use a Project they selected or created. A new install must be able to create its first Project before report capture. Neither path is wired.
- **Evidence Keeper:** Runtime evidence is API36 fixture-only, not an app-flow or real-data test. Final `photos.reportId` FK targets `reports` and matches exported schema; the exact Room identity is asserted. The independent reviewer confirmed this and reported the P1 at `ProjectMigration7To8.kt:49–51`, `ReportRepository.kt:92, 348–395`, and `ReportHomeViewModel.kt:397–455`.

**Decision:** `REVISE / EXPERIMENT REQUIRED`. Safe to continue isolated UUID-fixture testing only; **not approved for rollout, not G02 PASS**. Do not start G03 product integration or launch the candidate against the default DB before the migration gate and required story authorization. Resolve explicit Project assignment in G03.

**Task/gate status:** review performed for V2-02-13; its conclusion is not approval. V2-02-07 and P0 fixture/fault/isolation criteria now have passing evidence. Still open: owner approval of exact target/backfill, baseline provenance, successful-v8 restart/template/file integrity, low-storage/pre-swap failure/recovery and backup/recovery demonstration. V2-G02 and V1 Gate 2 remain `IN_PROGRESS`.

## Follow-up Council review — preflight, pre-swap failure and successful-v8 reopen — 2026-10-28

**Proposal:** retain a bounded Room 7→8 storage preflight plus deterministic failure injection in the isolated candidate; prove the successful-v8 fixture survives host process stop/reopen.

- **Contrarian:** `StatFs` is only a snapshot. The estimate can conservatively refuse a migration that might fit, and cannot prevent a later `ENOSPC` race; avoid calling it a guarantee or using it instead of SQLite rollback.
- **First Principles:** measure available bytes on the database filesystem before DDL; estimate space from the largest of SQLite page count × page size and main-file length, add WAL length, two copies, and fixed headroom. If insufficient, fail before staging.
- **Risk Officer:** zero-space provider injection verified no migration tables/row changes before refusal; separate pre-swap and post-body exceptions verified v7 rollback and retry. Successful v8 process stop/reopen verified only a disposable UUID fixture. Actual filesystem exhaustion, full backup restore, app startup recovery and user data remain untested.
- **Operator:** the exception identifies estimated/available bytes and says “Free space and retry”; user-visible startup recovery and the new-Project flow are not implemented. Existing report creation still has the P1 Project assignment defect.
- **Evidence Keeper:** final class log `1ac46e9339e84336a9908318decb6a5b/instrumentation.txt` has five PASS and one intentional phase-gated SKIP; separate process phases each returned `OK (1 test)` at `99e68849bb31409fa6000da2b40cb927/`. No activity/default DB or physical device was used.

**Revision/decision:** retain the conservative preflight as a candidate safety check, explicitly document it as an estimate with a race window, and keep transactional rollback mandatory. Continue fixture-only work; do not launch the Room-v8 candidate against app data or claim G02 PASS.

**Unresolved:** owner approval of target/backfill/empty policy; baseline provenance; full application backup/restore; actual low-storage exhaustion; post-commit recovery; and explicit Project assignment in Report creation.


