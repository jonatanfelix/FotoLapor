# FotoLapor V2 — Requirement Traceability

**Source:** `todo-v2.md` in the isolated workspace (execution copy), the owner-provided `C:\Users\jonatan\Downloads\todo-v2.md` location (source provenance; not modified here), V1 `todo.txt`, existing BMAD artifacts, prior UX/data/PDF/regression audits, and current source inspection. This matrix records deltas; it does not replace V1 acceptance or mark features complete.

Status terms: `UNCHANGED`, `CLARIFIED`, `NEW`, `DEFERRED`, `CONFLICT / NEEDS DECISION`. Implementation state is separately labelled `VERIFIED IN SOURCE`, `RETAINED TEST EVIDENCE`, `PARTIAL`, `ABSENT`, or `UNVERIFIED`.

## Product contract crosswalk

| V2 ID | V1/BMAD relationship | Delta classification | Current implementation/evidence | Remaining work / boundary |
|---|---|---|---|---|
| V2-CONTRACT-01 — see example → select → fill → photo → preview → PDF | Existing V1 core flow, but not all steps and entry routes are integrated | CLARIFIED | Current report, camera, preview, PDF product flows have retained API36 story evidence; UX audit found template direct-use route can bypass preview | Project parent and all-product E2E are absent; do not infer completion from bounded story tests. |
| V2-CONTRACT-02 — Project → Reports → Photos; one pinned template revision/report; global template library | Template pin/reuse and Report→Photo exist; Project is absent from V1 PRD, schema and epics | NEW + PRESERVED INVARIANTS | Room v7 has Report/Photo only; Report stores template identity/version/revision/hash; Photo references Report | Project/FK schema, legacy mapping and migration are not implemented. Never add `Photo.projectId` or make Template Project-owned. |
| V2-CONTRACT-03 — reuse Project; no project-per-photo | Project behavior absent from V1 | NEW | No Project model or route | Quick Add/context rules need explicit Project selection and an active-report invariant. |
| V2-CONTRACT-04 — capture goes to visible active Report; Photo is not Project child | Active report and Report-owned photo are existing core invariants | CLARIFIED | `activeReportId` persists independently; Photo FK is Report-scoped | Revalidate after Project navigation/restart in V2-G03/G09; retain active report as camera authority. |
| V2-CONTRACT-05 — separate Template Design and Report Fill modes | V1 has custom template editing and report forms but boundaries are incomplete | CLARIFIED | Existing custom editor and report-fill flows are separate screens; no live page tied to editor state | Preserve separation and test that design edits do not mutate Report values. |
| V2-CONTRACT-06 — sample page before Report; live preview while editing | Catalog sample preview exists; editor does not render draft state | CLARIFIED + NEW BUILDER CAPABILITY | UX audit: `TemplateCatalogPreview` exists; editor preview is a textual block list | Do not duplicate renderer; connect draft state to shared layout only after G00/G01 approval and G04/G05 authorization. |
| V2-CONTRACT-07 — in-app custom builder; advanced DOCX later | V1 bounded DOCX requirement remains; new prompt changes priority, not compatibility obligation | CLARIFIED / DOCX IMPROVEMENTS DEFERRED | Bounded importer/validator exists; 4 import-related historical failures remain unknown pending focused reproduction | Preserve bounded importer behavior and current Gate 2 requirements; defer advanced Word fidelity only. |
| V2-CONTRACT-08 — professional PDF | V1 requires PDF export and branding, but not owner-approved visual baseline | NEW ACCEPTANCE DETAIL | A 20-photo PDF was opened and inspected historically; it was simple with whitespace; “professional” not accepted | Owner must select/approve four actual exporter outputs; no cosmetic redesign claim before inspection. |
| V2-CONTRACT-09 — portrait-first camera; honor EXIF | CameraX capture exists; camera overlap is retained audit finding | CLARIFIED | API36/webcam capture evidence exists; UX audit screenshot showed overlap | Reproduce against a responsive emulator before changing layout; no hardware-camera claim. |
| V2-CONTRACT-10 — retain adequate Settings | V1 Settings scope exists | CLARIFIED / OUT OF SCOPE REDESIGN | Settings implementation exists; no current runtime review in this audit | Change only a specifically reproduced defect. |
| V2-CONTRACT-11 — local Project/Report/Photo/PDF unlimited | V1 explicitly protects unlimited report/photo/export; Project is added | UNCHANGED + NEW PROJECT SCOPE | V1 requirement is recorded; app storage remains a physical limit | Verify Project path has no artificial cap; do not treat disk capacity as app quota. |
| V2-CONTRACT-12 — Free up to 3 selectable custom-template identities | V1 custom-template limit exists | CLARIFIED | File-backed store and isolated limit evidence exist; historical aggregate failure remains triaged separately | Count selectable identities, not revisions; confirm UI behavior when builder changes. No payments in V2. |
| V2-CONTRACT-13 — offline/no login/cloud/paid API/AI/LLM | V1 offline/no-AI/no-backend baseline | UNCHANGED | POC manifest/no-INTERNET and selected offline product tests are retained evidence; not all V2 E2E is tested | Maintain offline operation and verify whole product later; no cloud or AI scope. |
| V2-CONTRACT-14 — mandatory `Generated with FotoLapor` every PDF page | V1 locked PDF-footer rule | UNCHANGED | Product Story 1.8 and bounded PDF checks retain all-page footer evidence | Keep footer outside user-editable template blocks; no fresh export in this audit. |
| V2-CONTRACT-15 — metadata watermark distinct; GPS permission-based | V1 watermark/GPS consent baseline | CLARIFIED | Report-level watermark config and consent code/tests are present; UX audit references current code | No synthetic GPS; verify no location permission when unused. |
| V2-CONTRACT-16 — originals never silently overwritten/deleted | V1 source-preservation rule | UNCHANGED | Camera originals are private; prior tests check hash/source preservation for bounded flows | Re-run only focused relevant checks when a file-processing path changes. |

## Requirement change classes

- **Unchanged:** offline-first/no AI, no cloud/login, unlimited local report/photo/PDF, 3 selectable custom-template limit, mandatory page footer, original-photo preservation, Report-owned Photos, immutable template revisions.
- **Clarified:** active Report remains camera authority; report template is pinned; template design is separate from report entry; custom DOCX advances are deferred but bounded importer compatibility remains; camera UI is portrait-first; Settings redesign is excluded.
- **New:** reusable Project parent for Reports; legacy grouping; Project-aware navigation/Quick Add; live rendered preview of a draft visual block design; owner-accepted visual quality baseline for four report shapes.
- **Deferred:** expanded DOCX/Word fidelity, cloud/team, AI/LLM, payment engine, freeform canvas editor, and Settings redesign absent a confirmed defect.
- **Conflict / needs decision:** V1 report form currently treats staff name as required in tested source path, while V2 says requiredness follows the selected template; existing template selection exposes a direct-use route while V2 requires preview-first; V1 mentions local backup/export conditionally but V2 asks an explicit backup/recovery decision. Resolve via owner decision/change record; do not silently choose.

## UX audit status mapping

| Audit ID | Retained status | V2 gate | Evidence / V2 action |
|---|---|---|---|
| UX-01 template preview | NOT REPRODUCED (preview exists) | G03/G04 | Reuse `TemplateCatalogPreview`; verify the required route, not rebuild preview. |
| UX-02 selection skips preview | PARTIALLY CONFIRMED | G03 | Direct-use entry exists; require preview before form per V2. |
| UX-03 builder confusing | PARTIALLY CONFIRMED | G04/G05 | Existing block controls, no live editor page; prototype then integrate only after approvals. |
| UX-04 Project absent | CONFIRMED | G01/G02/G03 | No Project source/schema/route. |
| UX-05 ownership/version | PARTIALLY CONFIRMED | G02/G05 | Template pin exists; Project absent; preserve historical pinning. |
| UX-06 PDF quality | PARTIALLY CONFIRMED | G04/G06 | Valid historical PDF but no approved professional visual baseline. |
| UX-07 camera overlap | PARTIALLY CONFIRMED | G07 | Reproduce at API36 and font scales before focused fix. |
| UX-08 built-in structures generic | CONFIRMED | G04/G06 | Eight names exist; structures largely similar in retained audit. |
| UX-09 learnability | PARTIALLY CONFIRMED | G03/G09 | Field study absent; avoid usability claims. |
| UX-10 Report Detail | PARTIALLY CONFIRMED | G03 | Existing detail has report data/photo actions; no Project parent. |
| UX-11 generic UI | PARTIALLY CONFIRMED | G04/G06/G09 | No global redesign; resolve only accepted visual baseline. |
| UX-12 DOCX | DEFERRED | G09 regression only | Preserve bounded importer and existing Gate 2 obligations; do not expand importer now. |

## V2 gate/story traceability and implementation boundary

| V2 gate | Existing BMAD relation | Evidence/status | Authorization boundary |
|---|---|---|---|
| G00 baseline/traceability | Existing V1 planning/stories remain source history; this V2 checkpoint is a traceable supplement | This package plus retained V1 docs; emulator guest shell currently unresponsive | Documentation-only; owner scope review is required to exit G00. |
| G01 decisions/BMAD alignment | Existing Epic 1/2 and PRD/architecture remain history; Project has no official BMAD story ID | Approved ownership/template/builder requirements and reversible defaults are now separated from open decisions in the addendum; no Project story ID is invented | Overnight goal authorizes safe local work on disposable fixtures; unresolved product/owner decisions and story mapping remain open. |
| G02 migration | Existing Room v7/Photo migration chain | WAL/copy, rollback and selected v7 fixtures have test-only evidence; there is no app Room v8 schema yet | Local migration code and disposable fixture work are authorized; no real/user DB or production rollout until G02 and the specific rollout approval pass. |
| G03 Project UX | Existing Report Home/detail and template preview components can be reused | Project model/screens absent; direct-use route bypass documented | Wait for G02 PASS and story authorization. |
| G04 template/PDF prototype | Existing shared layout/preview path | Existing catalog preview; no builder-live page; no owner PDF sign-off | Isolated prototype only after prerequisite gate/review. |
| G05 custom fields/builder | Existing file-backed immutable template revisions | Field persistence strategy unresolved; current editor not live-rendered | No schema or UI implementation before decision. |
| G06–G10 | Existing PDF/camera/test infrastructure | Requirements and retained evidence in prior traceability; acceptance incomplete | Follow TODO dependency graph; no gate skip. |

**V1 formal Gate 0/1/2 status is unchanged.** The product implementation is not declared complete, and no historical result is promoted to current HEAD PASS.

## Owner decision reconciliation — 2026-10-28

This is a traceable addendum; it does not overwrite V1/BMAD history or treat decisions as runtime evidence.

| Subject | Classification | Owner/source basis | V1/BMAD relationship and implementation boundary |
|---|---|---|---|
| Project → Report → Photo ownership | OWNER-APPROVED REQUIREMENT | Owner post-audit decision alignment; `todo-v2.md` §§01.1/02; overnight goal §2 | New Project parent requirement; preserve Report-owned Photos, pinned global Template revision and `activeReportId`. No Project schema exists in v7. |
| Existing Reports / archive | OWNER-APPROVED REQUIREMENT + PROVISIONAL DEFAULT | Post-audit decision alignment: existing Reports appear under `Laporan Sebelumnya`; archive retains Reports/Photos. Overnight goal §3: create the legacy Project only when Reports exist; the label remains correctable. | New behavior beyond V1. Empty-v7 handling and Project reassignment/deletion remain provisional; test only on disposable fixtures until G02. |
| Project fields and report requiredness | OWNER-AUTHORIZED ENGINEERING DEFAULT | Overnight goal §3: name required; avoid optional client/location/reference fields absent a concrete use; `staffName` required only if Template marks it required. | Use as a planning default, not proof of implementation; reconcile old form behavior and preserve existing values before changing code/schema. |
| Quick Add and active Project | TODO V2 owner-designated planning rule; execution unverified | `todo-v2.md` V2-01-02; owner goal §2 requires reusable Projects/no project-per-report and a Project-first flow | Reuse only a clearly selected current Project; require explicit selection without context. Keep `activeReportId` as the camera's sole authority. Verify the flow in G03. |
| Builder / DOCX / PDF footer | OWNER-APPROVED REQUIREMENT | Owner post-audit alignment and overnight goal §2; `todo.txt` Screens H/I/footer contract | Use bounded blocks and live page preview; keep legacy bounded DOCX/Gate 2 obligations and immutable footer. No builder/PDF implementation is implied by this record. |
| Custom Report field storage | ENGINEERING EXPERIMENT REQUIRED | Overnight goal §3 authorizes comparing Room rows vs versioned JSON and selecting the smallest option after fixtures. | No storage schema chosen; defer until representative migration/query/immutability fixture exists. |
| Template switch, backup/release policy, PDF visual bar | OWNER DECISION / VISUAL SIGN-OFF PENDING | `todo-v2.md` V2-DEC-05/06/08; V1 template-switch/backup rules; owner visual acceptance criteria | Preserve current behavior and data. Do not add manual backup, implicit field/photo mapping, or claim professional visual acceptance without a decision and evidence. |

### Reconciliation result

- Requirements unchanged from V1 include offline/no-AI/no-login, unlimited local Reports/Photos/PDF, three saved custom templates, source-photo preservation, pinned immutable template revisions and mandatory page footer.
- New owner-approved requirement: each Report belongs to one reusable Project; Project must not own Template or Photo.
- Planning-only defaults remain labeled provisional. No V1 Gate 0/1/2 state, existing BMAD story, implementation result, or user-data behavior is changed by this addendum.
- The explicit owner authorization in `FOTOLAPOR_OMP_OVERNIGHT_GOAL.md` permits isolated local work; it does not close G01/G02 or authorize real-data migration, release, visual sign-off or physical-device testing.

- The overnight goal supersedes the older planning text's blanket “no code” restriction for safe isolated local work. It does not remove TODO dependencies, approve unresolved product semantics, or authorize real-data migration/release.