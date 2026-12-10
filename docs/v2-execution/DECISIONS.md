# FotoLapor V2 Decisions and Boundaries

**As of:** 2026-10-28 05:05 +07. This log records decisions and evidence status; it does not manufacture owner approval, change product requirements, or replace the existing BMAD decision history.

## Confirmed scope and authorization

| ID | Decision / constraint | Authority and status |
|---|---|---|
| D-V2-01 | Implement only in isolated `FotoLapor-overnight`; local source, tests, docs, synthetic fixtures, debug builds, and disposable-fixture/emulator migrations are authorized. | `FOTOLAPOR_OMP_OVERNIGHT_GOAL.md` §§0, 3; owner-authorized local work. |
| D-V2-02 | No real user DB/data migration, physical-phone access, private-data exposure, remote push, publication, paid service, or backup/restore behavior without its required approval. | Execution spec frozen intent and owner goal; binding safety boundary. |
| D-V2-03 | Preserve V1 requirements/history and current dirty work; V1 Gate 2 remains `IN_PROGRESS`; no PASS from historical test results. | Execution spec; `todo-v2.md`; `todo.txt`; current sprint/execution records. |
| D-V2-04 | Owner-approved ownership invariants: Project groups many Reports; each Report has one Project and pins one immutable revision of a global reusable Template; Photos remain Report-owned; `activeReportId` remains camera authority; archiving never deletes Reports/Photos. | Owner post-audit decision alignment; `POST_AUDIT_DECISIONS.md` PA-01–PA-03; `todo-v2.md` §§01/02; overnight goal §2. Requirement only; no production schema is implied. |
| D-V2-05 | Owner-approved: keep the in-app Template Builder block-based with live page preview; defer DOCX improvements without removing the existing bounded importer requirement; preserve the mandatory `Generated with FotoLapor` footer. | Owner post-audit decision alignment; `todo.txt` Screens H/I and footer rule; overnight goal §2. |
| D-V2-06 | Keep owner-only visual sign-off, physical testing, real-user study, release backup policy and release approval pending. | Overnight goal §0/§3; current execution boundaries. |
| D-V2-07 | Owner-authorized reversible engineering defaults: Project name required; add location/client/reference only for a demonstrated use; `staffName` required only when the selected Template marks it required; do not create an empty legacy Project when no v7 Reports exist. The empty-v7 rule remains provisional. | `FOTOLAPOR_OMP_OVERNIGHT_GOAL.md` §3. Defaults authorize local experiments, not final product sign-off or real-data migration. |
| D-V2-08 | Compare Room rows and versioned JSON for custom Report fields; select the smallest option only after migration/query/immutability fixtures. No storage design is selected yet. | Owner-authorized engineering direction, overnight goal §3; `V2-DEC-04` remains experiment-required. |

## Open / provisional decision boundaries (approved portions are recorded above)

| Spec ID | Question | Current evidence/status | Constraint on implementation |
|---|---|---|---|
| V2-DEC-01 | Legacy Project name/visibility/archive, empty-v7 behavior, Report reassignment and deletion | Existing Reports must appear under `Laporan Sebelumnya`; archive retains Reports/Photos. The exact label is owner-specified but may be corrected per the later overnight goal. No empty legacy Project is the owner-authorized provisional default. Reassignment and hard-delete behavior are not decided. | Use the approved grouping/archive invariant; keep empty-v7 and Project mutation behavior explicitly provisional. No real migration before G02 approval. |
| V2-DEC-02 | Project fields | Owner-authorized default: stable ID, required name, created/updated timestamps, archived state; no other stored fields absent a concrete need. | May be used in disposable schema experiments; persisted app schema remains subject to G02 review. |
| V2-DEC-03 | Template-dependent `staffName` requiredness | Owner-authorized default: required only when the selected Template marks it required; preserve existing values. Existing form/onboarding behavior still needs compatibility verification. | Reconcile validation and copy only after tests; do not discard or silently rewrite V1 values. |
| V2-DEC-04 | Typed custom-field storage: Room rows vs versioned JSON | Experiment required; owner permits a reversible engineering choice after comparison and fixture validation. | Do not select or migrate storage until the comparison and schema compatibility evidence exist. |
| V2-DEC-05 | PDF visual baseline for four layouts | Owner must inspect actual product-export PDFs; no visual sign-off exists. | No “professional” PASS; use `VISUAL SIGN-OFF PENDING`. |
| V2-DEC-06 | Manual local backup/restore in release scope | Pending owner release-data-lifetime decision. | Do not add backup/restore. Preserve existing backup exclusions. |
| V2-DEC-07 | 48 MiB working raster / 512 MiB sampled PSS | Experimental guardrails only, not approved global NFRs. | Report measured values/caveats; do not assert a product budget. |
| V2-DEC-08 | Switching a template on an existing Report | Pending; explicit preview/mapping is proposed, may be deferred. | No implicit template switching or data remapping. |

## G00/G01 review state

Existing G00 baseline and Council documents are `EVIDENCE READY / OWNER REVIEW PENDING`, not PASS. Their recorded five-lens discussion was conducted by one orchestrator, not five independent agents or a formal BMAD Party Mode.

G01 has now recorded the owner-approved invariants and owner-authorized reversible defaults in this file and the canonical requirement crosswalk. This is a traceable requirements update, not a code test, architecture approval, or gate PASS. Remaining product decisions are explicitly held. No project-specific official BMAD story identifiers exist in the current epic breakdown; none are invented. The overnight goal authorizes safe local implementation on disposable fixtures, but does not approve real-data migration, final visual design, release policy, or a change to V1 Gate 2.

## Decision procedure

For each material change, record alternatives, evidence, trade-offs, Council review scope/participants, explicit decision state, follow-up tests, and any owner approval needed. Use `PROPOSED`, `EXPERIMENT REQUIRED`, `BLOCKED`, or `OWNER SIGN-OFF PENDING` honestly. A design decision is not a test PASS; a test PASS is not owner approval or gate closure.
## G04 evidence update — no visual/product decision

- The isolated V2-04-08 test flow passed on API36 at 480×854 for the Sales sample, including both move controls and a local text artifact.
- This evidence does not resolve V2-DEC-05. The four PDF baselines remain `OWNER SIGN-OFF PENDING`; the test artifact is not product persistence. No decision was made about PDF style, G05/G06 implementation, or persistent template schema.

## G01 reconciliation status — 2026-10-28

This existing `DECISIONS.md` is the canonical V2 decision log; no duplicate `V2_DECISION_LOG.md` was created. The execution copy is root `todo-v2.md` in the isolated workspace; the original owner-provided Downloads file was not changed by this update. The BMAD requirement delta is recorded in `REQUIREMENT_TRACEABILITY_V2.md`.

### Owner-approved requirements, not implementation evidence

- Project → multiple Reports; each Report has one parent Project and pins exactly one immutable Template revision.
- Templates are global/reusable, never Project-owned. Photos remain Report-owned.
- Existing Reports migrate to a visible `Laporan Sebelumnya` Project; archiving cannot delete Reports or Photos.
- Local Projects/Reports/Photos/PDF exports have no artificial application quota; Free allows at most three saved selectable custom-template identities.
- The Builder is bounded visual block editing with live page preview; advanced DOCX improvements are deferred, while the existing bounded DOCX compatibility obligation remains.
- `Generated with FotoLapor` remains an immutable Export Engine footer on every PDF page.

### Owner-authorized engineering defaults, not permanent product sign-off

- Project has a stable ID, required name, created/updated times, and archived state. Add client/location/reference fields only if a concrete use case justifies them.
- `staffName` is required only when the selected Template marks it required; existing values and V1 behavior must be reconciled before changing product forms.
- Create no empty legacy Project when a v7 database contains no Reports. This is provisional, to be verified in isolated fixtures.
- Local test-fixture migration and implementation are authorized; real/user database migration is not.

### Still pending or experiment-required

- Project reassignment and hard-delete behavior; owner-specified legacy label remains subject to the later goal's “provisional/correctable” wording.
- Custom Report field persistence: compare typed Room rows and versioned JSON with fixtures before choosing.
- Existing-Report Template switching and value/photo mapping.
- Four PDF visual baselines and owner acceptance.
- Manual offline backup/restore release scope and data-loss warning.
- Official BMAD story IDs and full PRD → architecture → UX → epics/story delta. The current epics have no Project-specific story.

**Council status:** the five-lens review is recorded in canonical `COUNCIL_G01.md`; it was one orchestrator's structured review, not independent agents or a formal BMAD Party Mode.

## Owner-approved parallel execution exception

The owner explicitly selected “Boleh paralel” for G03 Project–Report work in the isolated workspace while G02 remains in progress. This changes execution order only: testing is restricted to disposable fixtures/emulator, no user database migration or rollout is authorized, and G02, V1 Gate 2 and all acceptance criteria remain open until their evidence and required approvals exist. This is not approval of the provisional schema/backfill or visual baselines.