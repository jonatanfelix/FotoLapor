# FotoLapor — Post-Audit Implementation Gate

## Current decision

**REVISE — NOT APPROVED FOR IMPLEMENTATION.** The owner’s current instruction explicitly requires stopping before code until this decision gate is approved. This is an authorization/design checkpoint, not a claim that Android tooling is blocked.

## Evidence and gate state

- Owner-approved product direction is captured in `POST_AUDIT_DECISIONS.md` and `REQUIREMENTS_DELTA.md`.
- Current Room v7 has no Project; a report-parent change requires a schema migration and legacy backfill. No migration was run.
- The historical full API36 regression is **FAIL**: 190 tests, 37 failures, 10 skipped. Triage: 18 stale test/fixture cases, 14 environment/harness cases, 5 unknown-cause cases, 0 confirmed product regressions. One unknown historical template-limit test later passed in isolation; four import/photo UI failures still need focused reproduction before those paths change.
- Current PDF engine and template revision model have useful evidence and should be preserved. 300-row product output is 310,543,877 bytes with 708,778 KiB sampled PSS, but the fixture reuses four photos; unique-photo behavior and root cause are not measured.
- BMAD status remains Gate 0 `pass`, Gate 1 `approved_with_conditions`, Gate 2 `in_progress`. No status was changed. Physical-device tests remain `DEFERRED — OWNER APPROVED`.
- `todo.txt`, code, tests, database/schema and user data were not modified by this decision package.

## Required owner decision before code

Review and approve or revise:

1. **Relationship implementation:** `Project` parent and non-null `Report.projectId`, template remains global/pinned, Photo remains Report-owned.
2. **Migration design:** proposed v7→v8 staged table rebuild, `ON DELETE RESTRICT`, verified backup, all-schema fixtures and failure recovery; no destructive fallback.
3. **Legacy behavior:** the `Laporan Sebelumnya` Project is initially unarchived/visible. Proposed empty-v7 behavior is no empty legacy Project; this edge is not yet owner-approved.
4. **Scope order:** visual block builder/live preview after Project/Report relationship, while DOCX improvements remain deferred but existing requirements/importer are retained.
5. **PDF budgets:** 48 MiB one-photo raster working set and 512 MiB sampled PSS on API36 are provisional engineering guardrails only. Owner may approve them as characterization limits or leave them explicitly nonbinding; do not present them as product guarantees.

The owner must explicitly approve this gate to start implementation. Existing owner approval to schedule Epic 1 Story 1.1 alongside Gate 2 does not override this newer audit-only stop instruction.

## Preconditions for implementation

These are implementation acceptance steps, not extra product requirements:

- Reconcile the approved delta into PRD/architecture/ADR/backlog/sprint tracking without altering `todo.txt` or erasing history; assign new story IDs rather than reuse stories marked `done`.
- Before the v8 migration: export/validate schema fixtures v1–v7, run exact copied-row/FK/file/hash assertions, and pass an injected-failure recovery test on isolated databases.
- Before changes to Photo import/batch UI: reproduce `corruptImageIsRejectedAndLaterBatchPhotosRemainUsable`, `selectedLocalPhotosAreCopiedPrivatelyAndPreserveMetadata`, `identicalPhotoImportWarnsAndKeepsBothRows`, and `unavailablePhotoProviderIsReportedAndRemainingBatchContinues` individually; fix only if current product behavior actually fails. Preserve the isolated template-limit test pass.
- Before PDF optimization: run the 10/50/100/300 unique-photo baseline through the product exporter. Do not change the PDF engine, compression or image-quality controls before that evidence.
- Focused tests during each story; full regression only at a meaningful integration milestone. Do not repeat the historic full run without changed code or a specific hypothesis.

## Safe story order after approval

1. **Canonical requirements and architecture alignment** — record the Project delta, migration contract and acceptance mapping in BMAD; keep `todo.txt` unchanged unless separately instructed.
2. **Room v7→v8 migration + repositories** — implement only after isolated migration/fault-recovery fixtures are designed; preserve old IDs, files, template pins and active-report selection.
3. **Project UX** — Project list/create/detail/archive and report listing; visible `Laporan Sebelumnya`; no archive cascade.
4. **Report creation/Quick Add integration** — select/reuse Project, assign exactly one parent, maintain active Report as camera authority; verify Report/Photo association after restart.
5. **Project-aware Report Detail and camera continuity** — retain existing CameraX and Photo ownership; address the audited camera UX only with a focused reproduction and test.
6. **Template library/design mode** — keep existing preview path; add block editing with live sample preview using the existing versioned template and shared layout model. Do not rewrite PDF/DOCX engines.
7. **PDF quality/performance** — unique-photo baseline first; then a minimal isolated export-only compression/style candidate if measurements justify it. Footer stays mandatory.
8. **Project→Report→camera/import→edit→preview→PDF E2E** — emulator API36 first; verify persistence and offline behavior. Physical testing remains deferred until the owner reauthorizes it.

This ordering does not mark any Epic or Gate complete and does not waive DOCX or physical-device requirements.

## Gate outcome

- **Design package:** READY FOR OWNER REVIEW.
- **Implementation:** NOT AUTHORIZED until owner approves/revises the decisions above.
- **Technical blocker:** none established for planning. Migration is a high-risk untested change; the historical PDF fixture and four unresolved import cases require focused evidence at the specified boundaries.
- **Formal BMAD Gate 2:** still `IN_PROGRESS`, independently of this implementation approval gate.
