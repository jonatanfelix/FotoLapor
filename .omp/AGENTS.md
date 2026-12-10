# FotoLapor project instructions

@../todo.txt
@../docs/UI_DESIGN_CONTRACT.md
@../docs/UI_AUDIT_BEFORE_AFTER.md

The imported `todo.txt` is the canonical product specification. Read the relevant requirements before each story and never modify the file without explicit user approval.

At every project-session start or context recovery, read `docs/EXECUTION_STATE.md` and verify its status against the current source, tests, and evidence. Maintain that checkpoint after milestones, including the current story, dependencies, exact test results, bugs, blockers, next action, and commit hash when available.

Use the existing `_bmad-output` planning artifacts and sprint status as the BMAD source of truth. Do not recreate or silently replace the existing PRD, UX, architecture, ADRs, epics, or stories. Preserve draft/conditional approvals and Gate status unless every acceptance criterion is evidenced.

Before production changes, use test-first development: observe the intended regression test fail, implement the smallest fix, run relevant unit/instrumentation/UI checks, and smoke the affected runtime surface. Missing or unverified behavior must remain explicitly NOT TESTED or UNVERIFIED, never a fake pass.