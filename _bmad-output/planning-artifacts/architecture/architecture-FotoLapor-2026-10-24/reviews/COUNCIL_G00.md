# FotoLapor V2-G00 — Council Baseline Review

**Review mode:** one orchestrator applied five structured lenses; this is not five independent agents and not a BMAD Party Mode invocation.  
**Input:** downloaded canonical `todo-v2.md`, full V1 `todo.txt`, existing BMAD, UX audit, six post-audit decision files, current source references, retained test evidence, and current Git/emulator preflight.  
**Decision:** **EVIDENCE READY — OWNER SCOPE REVIEW PENDING; NOT PASS.**

## Proposal

Preserve V1 history and current code; add a V2 baseline, evidence manifest, and requirement traceability. Keep all implementation proposals separate from owner-approved requirements. Treat the Downloads file supplied by the owner as the canonical checklist; do not make a conflicting root copy. Continue only with planning until the owner reviews G00 and separately authorizes any implementation story.

## Challenge and revision

- **Contrarian:** A new roadmap could duplicate or silently replace existing requirements. Revision: retain `todo.txt`, PRD, architecture, ADRs, epics, and sprint status unchanged; use this V2 package as a delta/index only. Avoid repeating already-proven story tests.
- **First principles:** Project groups work; Report remains the active capture/session and template-pin owner; Photo remains Report-owned; Template remains globally reusable. Revision: the matrix records these invariants explicitly and does not introduce duplicate project ownership on Photo or Template.
- **Risk Officer:** Dirty tree, Room v7 data, unresolved empty-database behavior, and migration rollback are material risks. Revision: no DB/schema/source change, no migration or user-data access; require isolated fixtures and explicit story authorization before G02.
- **Operator:** Project reuse must not force project-per-photo or obscure the active Report. Revision: preserve explicit current Project selection/Quick Add and `activeReportId` camera authority as requirements; do not imply those flows exist today.
- **Evidence Keeper:** Historical PASS claims may not match current HEAD. The emulator transport enumerates `device`, while the guest shell probe times out; no fresh screenshot/logcat/build/test exists. Revision: label every retained result historical and leave current runtime unverified.

## Facts, requirements, proposals, and unknowns

- **Verified technical facts:** Room v7 has Report/Photo only; Report stores pinned template identity/revision/hash; Photo is Report-scoped; no Project model/relationship is present. The current Git tree is dirty. Emulator ADB transport is visible but guest-shell call timed out.
- **Owner-approved product requirements:** Project→Reports, reusable global pinned Template, Report-owned Photo, visible legacy grouping for existing Reports, non-destructive archive, visual block builder/live preview, DOCX improvement deferral, unlimited local operation, 3 selectable custom templates, fixed PDF footer, offline/no-AI/no-cloud.
- **Proposals or unresolved decisions:** empty-v7 legacy behavior, Project additional fields, template switching after Report creation, typed Room table versus versioned JSON for custom fields, backup policy, and the actual owner-approved PDF visual baseline.
- **Not verified in this run:** current Android API/boot, app launch, screenshots, logs, build, tests, physical device, current-code performance, current PDF visual quality.

## Dissent / unresolved items

No dissent to the owner-locked Project relationship or data ownership invariants. Material unresolved questions remain exactly those listed in V2-DEC-01…08; they are not resolved by this Council review. The G00 owner review is still required before the roadmap’s transition to G01. No implementation authorization follows from this `EVIDENCE READY` decision.