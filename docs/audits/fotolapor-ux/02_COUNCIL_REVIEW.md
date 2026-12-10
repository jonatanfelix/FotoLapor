# FotoLapor — The Council Review

**Mode:** read-only evidence review, not implementation approval. Five perspectives were collected as independent read-only audits of current source and retained API36 artifacts. BMAD `core`/`bmm` v6.12.4 is installed; this document does not claim that a formal BMAD Party Mode workflow was invoked.

## Council positions

### Contrarian

- The claimed missing template preview is stale: Story 2.5 has a rendered preview and footer test. Do not replace it.
- The picker’s direct `Bawaan · gunakan` button does allow bypassing the preview. The narrow fix is changing the flow, not duplicating the template engine.
- A Project entity is reasonable because the owner explicitly requested it, but it is absent from canonical `todo.txt`, PRD, IA, and architecture. Do not treat the schema migration as already designed.
- Do not add bottom navigation just because the draft UX document mentions it. Current app is one phone-oriented flow and no evidence establishes bottom navigation as the simplest field workflow.
- Do not replace DOCX/PDF engines to solve a visual-style problem. Existing supported 20-photo PDF opens and validates all pages; PDF visual quality is a distinct gap.
- Settings were described by the owner as generally good and have 200% API36 evidence. Avoid redesigning Settings without a specific defect.

### First Principles

- **Project** answers “which job/site/customer does this work belong to?”
- **Report** is a single dated deliverable and the explicit camera session.
- **Template** is a reusable layout definition, not an owner of Project or Report.
- **Photo** is evidence belonging to exactly one Report; it should not be attached directly to a Project.
- The shortest useful path is “open current Project → add Report → choose/review Template → fill only required values → capture → review → export.” A user with an active Report should not be forced to create another Project or reselect photos.
- The smallest editor is a constrained block editor plus a preview using the existing layout model—not a Word/Canva clone.

### Risk Officer

- Project work adds a Room migration and a backfill for every existing report. A destructive migration is unacceptable; the transition must preserve IDs, photos, hashes, template pins, report revisions, export snapshots, and active-session behavior.
- The current photo index is unique on `(reportId, sortOrder)` while a pending-deletion row keeps its order and active-photo reorder excludes tombstones. This creates a plausible unique-index collision. It is a **source-level hypothesis**, not a reproduced data-loss incident; a transaction should roll back, but the user operation could fail.
- Capture file rename occurs before the Room transaction. A process stop in the narrow window may leave an unreferenced app-private file. No reproduced orphan or validated reconciliation test was found in this audit.
- PDF processing decodes/recycles photos one at a time, but `PdfDocument` accumulates pages before `writeTo`; measured 300-row PSS and output size are high. Do not claim constant-memory rendering.
- Template version pins and soft deletion are stronger than several old planning statements. Preserve them and reconcile documentation rather than replacing proven behavior.

### Operator

- The empty dashboard has several controls reaching the same picker. `Ambil foto` can lead to the picker when no Report exists, and can return only an error when reports exist but none is active. The new-report save returns to the list, where the active card has no camera CTA; a global camera shortcut still exists.
- The report form has a fixed title/date/staff/location set. Onboarding labels staff name “opsional”, but the repository requires a non-empty staff value to save. This is a concrete learnability inconsistency.
- The report-detail surface exposes most useful work: report metadata, photo import, camera, category/caption/order/placement, preview and deletion. The clear gaps are Project context and post-save template switching, not absence of the whole screen.
- Retained API36 camera images show the live image under status and action controls at 100%/200% font scale. The root cause is not established. Those source images include webcam surroundings, so they remain local and are not copied into this review.
- No worker field observation was found. Any claim that the revised step count is “easy” remains a hypothesis until a short task-based usability check.

### Evidence Keeper

- `UX-01`…`UX-12` are prompt-local audit labels, not repository/BMAD IDs.
- API36 Story 2.5 verified template preview for its bounded acceptance. Story 1.8 verified 20-photo product PDF, 11 pages, page count and every-page brand footer. Those are scoped historical results, not a fresh runtime test of this audit.
- This audit ran four focused JVM test classes: BuiltInTemplates 2, DOCX candidate preview 3, ReportPreviewCompiler 12, TemplateDocumentStore 18; 35 passed, 0 failures/errors/skips. No instrumentation was run in this audit.
- The API36 emulator shell was not responsive enough for a new launch/screenshot/logcat; no physical device was accessed. Fresh rotation behavior, camera overlap root cause, exact preview/PDF pixel parity, real backup transport, and field-user learnability remain unverified.
- Existing Gate 2 stays `IN_PROGRESS`, and physical testing stays `DEFERRED — OWNER APPROVED`.

## Proposal → Criticism → Revision → Re-evaluation

### Decision 1 — Project → Report → Template Snapshot → Photo

**Proposal:** Add Project as a parent group for one or more Reports. Keep templates global/reusable. A report pins its exact template revision/hash; photos remain report-scoped.

**Criticism:** The current source-of-truth docs have no Project. Adding `projectId` is not a screen-only change; it requires a migration, backfill for existing reports, active-session changes, and explicit behavior when a Project is archived or deleted. “One Project per report” migration may create a user-visible legacy group, so its name is a product choice. Project may add friction if users must choose one on every capture.

**Revision:** Treat Project as an optional organizational context selected when creating a Report, not as a required step on every photo. Keep `activeReportId` as the capture authority. Store `Project → many Reports`; keep templates outside Project ownership; preserve immutable template snapshots. Backfill existing reports into one clearly named legacy Project only after owner approves the label and migration behavior. Use archive-first semantics; do not cascade-delete Reports/Photos.

**Re-evaluation:** This is the simplest model consistent with the owner’s latest product instruction. **Not approved for implementation yet:** `todo.txt`/PRD/IA/ADR conflict must be resolved, and migration/backfill/archive decisions remain open.

### Decision 2 — Navigation and quick-add flow

**Proposal:** Use Project list/detail and Report detail as explicit contexts; surface “Lanjutkan laporan aktif” and “Buat laporan di Project ini.”

**Criticism:** A bottom bar or new Navigation Compose dependency does not solve context ambiguity by itself. Current UI is a state-routed, single Activity and has no navigation graph; introducing a navigation framework would widen scope and state migration.

**Revision:** Specify the routes and back behavior first. Keep the project list as the top-level entry and use a minimal route/state model unless deep links or multi-back-stack needs are demonstrated. Camera opens only from an explicit active Report; if none is active, offer Report selection rather than a dead-end message. Quick Add Report inherits the current Project and requires no new Project.

**Re-evaluation:** Accepted as a proposed IA direction; no bottom navigation/library decision is required by current evidence.

### Decision 3 — Template selection and in-app builder

**Proposal:** Make design visible before use; add a live preview to the block builder.

**Criticism:** A full canvas editor is complex, hard to make accessible, and risks preview/PDF divergence. Requiring a separate preview for familiar templates can add friction. The existing block editor already satisfies a bounded Screen H model.

**Revision:** Keep a constrained builder. A template row opens one preview page flow with sample data; `Gunakan template` lives there. In editor mode, retain a readable block list with move-up/down controls, property editing, and a live page preview generated by the existing `LayoutPlan` pipeline. No freeform coordinates, Word clone, or new dependency. Separate template definition edits from Report value entry.

**Re-evaluation:** Accepted as a focused design, conditional on matching preview/export and accessible controls. The owner’s “preview before use” requirement is stronger than the current optional-preview path.

### Decision 4 — PDF visual quality

**Proposal:** Improve typography, spacing, photo density/captions, and template-specific structure.

**Criticism:** “Professional” has no supplied brand identity or measurable definition. Existing renderer has validated footer, page count and offline export. A renderer replacement risks regression and does not automatically improve fidelity. Performance evidence at 300 rows is already costly.

**Revision:** Keep Android `PdfDocument`, shared `LayoutPlan`, page pagination, footer band and existing export snapshot contract. Define a small neutral style-token system and page-density rules, then revise template structures. Compare one representative preview/PDF page pair and all edge pages. Record memory/latency; do not promise constant RAM.

**Re-evaluation:** Accepted as the least risky route. The existing engine is retained; visual quality remains partially confirmed, not passed.

### Decision 5 — Camera layout and portrait behavior

**Proposal:** Separate live preview, report context, status and actions; keep the product UI portrait-first.

**Criticism:** The overlap root cause is not known; applying `clipToBounds` or changing PreviewView implementation blindly could hide the symptom while damaging camera rendering/capture. “Stable portrait” and “photo orientation” are separate requirements; force-locking the entire app can affect larger screens.

**Revision:** First reproduce with privacy-safe emulator input at normal and 200% text, inspect AndroidView/Compose bounds/z-order/insets, and capture layout-only evidence without recording real surroundings. Then isolate the preview region and controls, while keeping camera capture rotation/EXIF logic independently verified. Do not change physical-device configuration.

**Re-evaluation:** The user-visible overlap is supported by retained screenshots; implementation/root cause and rotation behavior require focused technical evidence before a fix.

## Council outcome

**Recommendation: REVISE.** The reusable-template snapshot, engine preservation, preview-first selection, and constrained builder direction are accepted in principle. The Project schema change is not ready to implement until its conflict with canonical planning and its legacy-report/archive semantics are recorded. This recommendation is not approval to code; the owner’s audit prompt explicitly requires a hard stop after the artifacts.

### Unresolved objections / evidence

1. The latest owner prompt requires Project but `todo.txt`, PRD, UX IA, data model, ADRs, and epics do not. `todo.txt` must remain unchanged during this audit.
2. “Proyek sebelumnya” versus “Laporan lama” as the migration destination label; Project archive/delete semantics; whether empty Projects may be deleted.
3. Exact custom dynamic field types/validation and how values survive template revisions.
4. PDF brand palette/logo and objective visual acceptance baseline are absent; do not invent an identity.
5. Camera overlap root cause and screen rotation are not freshly tested; camera evidence includes real webcam surroundings and must remain private.
6. Reorder/tombstone unique-index scenario and file/Room orphan window are unverified risks, not confirmed production failures.
7. No worker usability study, physical-device test, real backup/restore transfer test, or preview/PDF pixel-diff was conducted in this audit.