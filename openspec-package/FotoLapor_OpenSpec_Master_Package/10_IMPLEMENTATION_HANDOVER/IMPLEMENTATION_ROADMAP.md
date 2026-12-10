# Implementation roadmap and dependency graph

All steps are future work; no production implementation authorized by planning. `change-dependencies.json` is machine-readable DAG. G00 required for every change (build, baseline logs, source drift, decisions, fixture, before screenshots). Owner approvals at each scope gate.

```
G00 baseline
  ├─ C01 stabilize report composition ── C04 professional template catalog ── C05 smart template editor ─┐
  └─ C02 streamline camera ────────────┬─────────────────────────────────────────────────────────────── C06 simplify navigation
                                       └─ C03 seal captured evidence (also C01) ──────────────────────┐
C01 + C03 + C04 + C06 ─────────────────────────────────────────────────────────────────────────────── C07 review/export
All approved changes -> full emulator suite + owner visual/security review -> formal release gate
```

| Change | Order / dependency | Milestone and rollback |
|---|---|---|
| C01 | G00; D06 for overflow/historical correction | correctness reproduction, palette/geometry/allocation regression; version old behavior; no new engine |
| C02 | G00; D03 for snapshot scope | familiar camera and explicit destination/metadata; no data loss; can run parallel C01 except shared compiler/store files |
| C03 | C01 + C02; D03 D04 D05 | migrate isolated DB, seal/verify/failure/recovery; no destructive rollback, old proofs intact |
| C04 | C01; D01 D06 | four real PDF families and eight revised built-ins, owner approves; existing IDs/old revs remain |
| C05 | C01 + C04; D01 D02 | unified visual editing, preserve advanced existing functionality; autosave/undo tests |
| C06 | C02 + C04 + C05; D01 D07 | home/gallery/first-use/routes; usability comparison, preserve active guard |
| C07 | C01 + C03 + C04 + C06; D04 D05 D08 | complete review/export, optional evidence package if approved; no silent omissions |

For every change: read current baseline and source; identify task dependencies; create failing test where possible; small code commits; unit/instrumentation; emulator screenshot and artifacts; adversarial review; rerun affected and global suite; update only true statuses. Re-run strict OpenSpec validation. Archive change only when implemented and verified; merge deltas into main baseline according to official lifecycle, not planning. If later change conflicts, rebase specs and rerun validation rather than rewriting old history. Keep original evidence/failed tests too. No deployment.

## Checkpoint and DoD

Checkpoint record: commit/branch, active change/task, approved decisions, remaining blockers, tool versions, exact commands/exit/raw artifacts, fixture hashes, known issues/next action, spec hash, emulator config. Resume at last incomplete verified checkpoint; do not redo research unless source/requirements changed. DoD is all mandatory scenarios PASS, data integrity/source parity, zero known defects in approved scope, real emulator tests API24/36, no unexplained skip, owner visual approval, baseline gate reconciliation, performance/usability budgets validated, actual APK/source/raw test evidence. Physical hardware still separate; no release-ready claim without applicable physical validation. Failed or missing tests remain NOT_RUN/FAIL/BLOCKED, never PASS. Owner decisions remain pending until recorded.
