# FotoLapor — Proposed UX/Data Backlog

**Status:** proposed backlog only; IDs below are audit-local labels, not official BMAD Epic/Story IDs. Do not copy into `epics.md` or advance sprint status until the owner accepts the requirement delta. No code was changed in this audit.

## Dependency order

```mermaid
flowchart TD
    A[Owner reviews audit and resolves Project scope] --> B[Align canonical requirements / architecture]
    B --> C[Approve additive Project + legacy backfill design]
    C --> D[Room migration and data-integrity proof]
    D --> E[Project list/detail and report grouping]
    E --> F[Quick-add report / report-template assignment]
    F --> G[Template-driven report fields and explicit switch flow]
    G --> H[Live block preview and immutable template revisions]
    H --> I[Distinct built-in report structures]
    I --> J[PDF style/layout implementation and visual review]
    J --> K[Milestone E2E, recovery, accessibility, usability review]
    A --> L[Camera overlap/inset correction can be scoped independently]
    L --> K
    A --> M[DOCX remains deferred; preserve importer]
```

The currently verified camera overlap is a narrow UI defect and may be addressed independently after owner ends the audit-only freeze. Project schema and Project navigation are blocked until the new Project requirement is reconciled with `todo.txt`/canonical BMAD planning. Keep Gate 2 statuses and all original acceptance criteria unchanged.

## Proposed work items

### AUD-DEC-01 — Resolve and record Project requirement delta
- **Priority:** P0, owner decision / planning alignment; no implementation.
- **Dependency:** none.
- **Scope:** decide whether the latest owner UX prompt makes Project hierarchy a permanent product requirement. If yes, reconcile `todo.txt`, PRD, architecture, ADR, data model, epics and acceptance criteria with explicit change history; if no, revise the UX proposal before code work.
- **Acceptance:** one canonical decision exists; no duplicate contradictory requirement remains; no old Gate/test criterion is removed; Project scope, deletion/archive and legacy backfill policy are explicit.

### AUD-UX-01 — Correct Camera UI overlap/insets
- **Priority:** P0, narrow user-visible blocker.
- **Dependency:** owner authorizes implementation after audit; no Project migration dependency.
- **Evidence:** retained API36 webcam screenshots show preview imagery overlaps camera context/control regions at 100% and 200% font scales. Root layout cause is not yet verified.
- **Acceptance:** on API36 emulator, capture screen shows the full active Report context and shutter/back controls unobscured; 100% and 200% font scale, portrait, system bar insets and smaller viewport pass; capture and cancel remain functional; screenshot/log evidence stored; hardware camera remains unclaimed.
- **Risk/control:** change Compose constraints/insets only if hierarchy/layout inspection confirms cause; avoid camera contract or orientation lock changes without evidence.

### AUD-DATA-01 — Add Project relation and safe migration (conditional)
- **Priority:** P0 if Project requirement is approved.
- **Dependency:** AUD-DEC-01; owner-approved legacy labeling and archive semantics.
- **Scope:** additive Project table + Report FK; deterministic legacy Project assignment; no template ownership; no photo file rewrite.
- **Acceptance:** migration tested from every supported historical Room schema; all IDs, report/photo values/order/files, template hashes/revisions and active report preserved; no destructive fallback; process restart passes; no cascade delete; fixture diff shows no row loss.
- **Risk/control:** database is user data. Require backup/fixture restore path and migration review before touching any installed user database.

### AUD-UX-02 — Project list/detail and report grouping (conditional)
- **Priority:** P0.
- **Dependency:** AUD-DATA-01.
- **Acceptance:** create/open/archive Project; one Project contains at least two Reports; each row identifies template/date/status; reports remain after archive/restart; no Project action creates or deletes a Report silently.

### AUD-REPORT-01 — Report flow and template assignment clarity
- **Priority:** P0.
- **Dependency:** AUD-DEC-01; Project detail if Project is approved, otherwise use current Report collection.
- **Scope:** explicit template preview before using, create draft only after `Gunakan template`, clarify fixed/optional field requiredness, retain active reportId as camera source.
- **Acceptance:** canceling preview creates no Report; selecting a template creates exactly one draft; missing required values identify the field; optional values may remain blank; opening camera targets that report; restart reopens the same draft.

### AUD-TEMPLATE-01 — Builder rendered live preview and typed report fields
- **Priority:** P1.
- **Dependency:** field persistence decision and AUD-REPORT-01; if Project info is a block, also AUD-DATA-01.
- **Scope:** implement the bounded block specification in `04_TEMPLATE_BUILDER_SPEC.md`, separate design mode and fill mode, immutable revision save.
- **Acceptance:** block change updates preview before save; saved revision survives reopen; old Report preview remains unchanged; required fields derive from pinned template; template fill values remain per Report; screen remains operable at 200% text scale; existing Free maximum of three templates and all Gate 2 DOCX/PDF contracts remain intact.

### AUD-TEMPLATE-02 — Structurally distinct built-in templates
- **Priority:** P1.
- **Dependency:** AUD-TEMPLATE-01 layout primitives and owner-approved content definitions.
- **Scope:** make built-ins task-specific through sections/fields/photo categories/checklist rather than rename/color alone.
- **Acceptance:** each of the eight built-ins has documented unique section/field/category structure; a test proves at least one structural difference per template; template preview clearly shows the structure; existing reports retain old revisions.

### AUD-PDF-01 — Improve visual hierarchy and page density in existing engine
- **Priority:** P1.
- **Dependency:** AUD-TEMPLATE-01/02 structure and approved visual tokens. Keep `Android PdfDocument` and current `LayoutPlan` unless evidence disproves them.
- **Scope:** add bounded typography/spacing/photo-grid styling; fixed footer band remains outside template content; do not touch DOCX compatibility without a failure.
- **Acceptance:** same input renders preview/PDF with matched page count, order, content bounds and footer geometry; all selected photos occur exactly once, aspect ratio/orientation preserved; no text/photo/footer overlap/clipping in first, middle, overflow and final pages; inspect actual rendered PDF pages and store screenshots; confirm original hashes unchanged.

### AUD-RECOVERY-01 — Resolve only reproduced data edge cases
- **Priority:** P1 data safety.
- **Dependency:** before/with schema or file lifecycle change, or after reproducing existing failure.
- **Scope:** test pending-deletion order collision, capture rename-before-DB crash window, export temp/final interruption, and low-storage behavior. Fix only an observed failure.
- **Acceptance:** deterministic test reproduces any claimed bug; after fix, same scenario succeeds or safely preserves prior data; no unknown/original file is automatically deleted; focused regression passes.

### AUD-QUALITY-01 — Milestone E2E and field usability validation
- **Priority:** P1.
- **Dependency:** core Report → Camera → preview → PDF path and any accepted Project work.
- **Scope:** API36 emulator E2E, 100%/200% text, supported small viewport, TalkBack target/semantics spot checks, restart and offline flows. Do not repeat independent review/full suite for every small change.
- **Acceptance:** one end-to-end report flow creates a Project/Report as approved, adds fixture photos to the correct report, edits/order persists, preview/PDF agree, footer appears on all pages, app restarts with data intact; run once per milestone and preserve evidence. Physical hardware remains pending until separately authorized.

### AUD-DOCX-01 — Reassess bounded Word support later
- **Priority:** deferred, not a blocker to the proposed built-in/custom-builder UX work.
- **Dependency:** owner approves resuming DOCX scope after Builder/PDF quality milestone.
- **Acceptance:** existing supported-profile tests remain passing through earlier work; no claim of universal Word fidelity; unsupported Word structures surface clear diagnostics.

## Scope and status controls

- These proposals do not mark a BMAD story complete or change Gate 0–6.
- Keep Gate 2 `IN_PROGRESS` until its actual original mandatory criteria pass; visual redesign is not a reason to invent Gate 2 criteria.
- Current owner prompt requires audit-only. No backlog item starts before owner review ends that freeze.
- Preserve `todo.txt`, existing staged/unstaged/untracked changes, all PDF/DOCX evidence and the existing Room migration history.
- Do not implement optional page numbering, cloud backup, freeform canvas, or a new PDF engine without a verified requirement and owner-approved architectural change.