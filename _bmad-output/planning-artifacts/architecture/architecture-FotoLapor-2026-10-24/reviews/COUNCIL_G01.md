# Council review — V2-G01 requirement reconciliation

**Date:** 2026-10-28  
**Outcome:** `REVISE / EXPERIMENT REQUIRED`; G01 is not PASS.  
**Scope:** owner-approved requirements and authorized engineering defaults only; no application, schema, or user data changes in this review.

## Method and evidence boundary

This is one orchestrator applying five named review lenses. It is not five independent reviewers and does not claim a native BMAD Party Mode workflow. Sources: owner post-audit decisions recorded in `POST_AUDIT_DECISIONS.md`, `todo-v2.md`, `FOTOLAPOR_OMP_OVERNIGHT_GOAL.md`, V1 `todo.txt`, PRD, Architecture Spine, existing epics, `DECISIONS.md`, and `REQUIREMENT_TRACEABILITY_V2.md`.

- **Owner-approved requirement:** explicit product contract in the owner-provided decisions/goal.
- **Owner-authorized engineering default:** reversible default allowed for isolated implementation, not final owner sign-off.
- **Verified technical fact:** supported by the existing Room-v7 inventory or retained emulator fixture evidence; not a claim about production migration.
- **Unverified:** needs owner input, experiment, or runtime evidence.

## Proposal → criticism → revision → re-evaluation

**Proposal:** model `Project → Reports → Photos`, with one pinned reusable Template revision per Report; group existing Reports under `Laporan Sebelumnya`; keep Project fields minimal; use a bounded visual block Builder and shared live page preview.

| Lens | Challenge | Revision / disposition |
|---|---|---|
| Contrarian | Project adds navigation and risks forcing workers to create a container for each job. A full builder could recreate Word/Canva complexity. | Reuse Projects; never create one per photo/report. Keep the Builder bounded to blocks and preview, not a freeform canvas. The exact Quick Add interaction remains subject to G03 usability verification. |
| First Principles | Which object owns content? | Project groups Reports. A Report owns metadata, its pinned Template revision and Photos. Template definitions remain global/reusable. `activeReportId` remains the sole camera target. |
| Risk Officer | A non-null Project FK and legacy backfill can corrupt an existing v7 database if added without a versioned migration and recovery. | Keep the schema unchanged in this decision record. Use only disposable v7 fixtures for a candidate migration; require all supported migration paths, Room identity validation, rollback/reopen and low-storage evidence before any real rollout. No destructive fallback. |
| Operator | A visible legacy group and reusable project reduce re-entry, but permanently moving/deleting reports can surprise field workers. | Existing Reports stay visible under the owner-specified `Laporan Sebelumnya`; archiving cannot delete Reports/Photos. Do not add hard-delete or reassignment UI until policy is explicit. The empty-v7 rule is provisional: do not create an empty legacy Project in isolated candidate tests. |
| Evidence Keeper | Requirements, implementation, and test evidence are easy to conflate; historical V1 status is not current proof. | Record owner decisions separately from source/runtime evidence. Existing Room inventory says v7 has no Project; WAL/candidate tests prove SQLite fixture behavior only. G02 and V1 Gate 2 remain open. |

### Re-evaluation

The model is the smallest representation that preserves the explicit parent relationship and existing Report→Photo/Template-pin invariants. Direct non-null FK remains a **candidate** for migration testing, not an approved production SQL decision. The empty-v7 behavior and legacy label correction remain provisional where the later overnight goal says they can be revisited. No source-code implementation is justified by this review alone.

## Recorded decisions and status

### Owner-approved requirements

- One Project can contain multiple Reports; each Report belongs to exactly one Project.
- Each Report pins one immutable revision of a global reusable Template; Template is not Project-owned.
- Photos remain Report-owned; archiving Project retains Reports and Photos.
- Existing Reports are grouped visibly under `Laporan Sebelumnya`.
- Local Projects, Reports, Photos and PDF exports have no artificial app quota; Free stores at most three selectable custom-template identities.
- Template Builder uses bounded visual blocks and live page preview. DOCX improvements are deferred, not removed from the existing bounded-import requirement. Every final PDF page retains the non-removable `Generated with FotoLapor` footer.

### Owner-authorized engineering defaults

- Minimal Project fields: stable ID, required name, created/updated times and archive state; add other fields only for a demonstrated need.
- `staffName` is required only when the selected Template marks it required; preserve existing values and check form compatibility before changing it.
- Do not create an empty legacy Project for a v7 database with no Reports; provisional until owner review.
- Local implementation and migration experiments on synthetic/disposable fixtures are authorized; real/user databases are not.

### Unresolved / experiment-required

- Exact Quick Add route and no-context behavior need G03 verification against the TODO contract.
- Project reassignment and hard-delete policy are not defined; archive-only is the safe current boundary.
- Room rows versus versioned JSON for custom Report fields requires comparison and fixture evidence.
- Existing-Report Template switching and value/photo mapping remain unresolved.
- Four PDF visual baselines need owner review; manual local backup/restore release scope remains undecided.
- Official BMAD story IDs and complete PRD → architecture → UX → epics/story delta are absent; do not invent IDs.

## Outcome and gate boundary

- **Council:** approve the requirements reconciliation as a bounded record; require experiments for schema implementation.
- **G01:** `IN PROGRESS`; the full BMAD mapping, pending decisions, and owner review are not complete.
- **G02:** `IN PROGRESS`; no Room-v8 app schema or real-data migration was executed in this review. The owner goal separately authorizes local implementation/tests on disposable fixtures only; production rollout still requires G02 acceptance and its specific approval.
- **V1 Gate 2:** remains `IN_PROGRESS`; no criteria are waived.
- **Physical device:** `DEFERRED — OWNER APPROVED`; API36 emulator remains the only device used.
