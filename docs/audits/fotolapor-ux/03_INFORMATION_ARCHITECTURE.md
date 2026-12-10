# FotoLapor — Information Architecture

**Status:** proposal for owner review; no schema, navigation, or requirement was changed. The Project relationship is present in the latest owner audit prompt but absent from current `todo.txt`, PRD, `EXPERIENCE.md`, `DATA-MODEL.md`, ADRs, and BMAD epics. This IA makes that delta explicit rather than silently modifying those files.

## Concepts and ownership

```mermaid
erDiagram
    PROJECT ||--o{ REPORT : groups
    TEMPLATE_DEFINITION ||--o{ REPORT : selected_as_revision
    REPORT ||--o{ PHOTO : contains
    REPORT ||--o{ EXPORT_JOB : exported_as
```

| Concept | Meaning | Relationship and invariants |
|---|---|---|
| Project | Reusable organizational grouping, such as a site/customer/job context. | Owns many Reports. Does not own a template. Project deletion must not cascade-delete reports/photos. Proposed default: archive Project; permanent deletion is a separate approved data operation. |
| Report | One dated work document and camera session. | Belongs to one Project; chooses one reusable Template revision; has a stable ID and metadata. Project reports can use different templates. |
| Template definition | Reusable document layout, built-in or custom. | May be selected across many Reports and Projects. Editing produces a new immutable content revision/hash; it does not rewrite reports already pinned to an older revision. |
| Report template snapshot | The exact template meaning used by one Report. | Report records template ID, schema version, content revision, canonical hash, and display name. Export snapshot additionally freezes canonical definition and report/photo inputs. |
| Photo | Captured or imported evidence. | Belongs to exactly one Report by `reportId`; order, category, caption, placement and optional location remain report-scoped. It does not attach directly to Project. |
| Export job/PDF | A generated deliverable. | Belongs to the source Report and freezes the Report revision/template snapshot. A successful SAF copy is not deleted when Project is archived. |

This direction preserves the existing and tested `Template → Report → Photo/Export` contracts while adding a parent Project. It avoids copying template files per Project or changing ownership when a template is edited.

## User-facing navigation proposal

```mermaid
flowchart TD
    HOME[Project list / recent work] -->|Resume| PROJECT[Project detail]
    HOME -->|Create first project| NEWPROJECT[Create Project]
    HOME -->|Quick add with no context| PICKPROJECT[Select Project]
    PROJECT --> REPORTS[Reports in this Project]
    PROJECT -->|Add report| LIBRARY[Template library]
    REPORTS -->|Open| DETAIL[Report detail]
    LIBRARY --> PREVIEW[Template preview]
    PREVIEW -->|Use template| FILL[Fill Report fields]
    FILL --> DETAIL
    DETAIL -->|Continue capture| CAMERA[Camera for this Report]
    CAMERA -->|Capture committed to pinned reportId| DETAIL
    DETAIL -->|Review| PREVIEWREPORT[Report page preview]
    PREVIEWREPORT --> EXPORT[Export / save / share]
    DETAIL -->|Switch template, after compatibility check| SWITCH[Candidate preview + explicit confirm]
    SWITCH --> DETAIL
```

### Dashboard and Project context

- The top-level screen is a list of Projects and recent/active work, not a second report list that loses grouping context.
- Show the last opened Project prominently with `Lanjutkan Project` and `Buat laporan di Project ini` actions.
- `Quick Add Report` reuses the current/last Project. If no project context exists, ask the user to select or create one; never create a Project silently.
- Do not require a new Project for every report or every photo. A Project may contain many reports.
- A Project card can show title, optional site/customer label, and a compact report count/last activity; avoid introducing non-required project progress analytics.

### Project detail

- Header identifies Project and offers edit/archive actions.
- Report list shows title, job date/status, template name, and active-session state.
- `Buat laporan` starts a new report in this Project and opens Template Library.
- Opening an existing Report preserves its reportId and active/selected camera relationship.
- A report card may expose `Lanjutkan` and, for the active report, `Ambil foto` without requiring the user to navigate back to the global dashboard.

### Template library and preview

- Built-in/custom templates remain a global reusable library, not a Project subresource.
- Selecting a template opens its preview; show purpose, page layout, sample metadata, sample photo arrangement, notes/table if present, and fixed footer.
- `Gunakan template` then opens the report data form. Back returns to the library without creating a Report.
- Editing/renaming a template is separate from selecting it for a Report.

### Report fill and detail

- Fill mode captures user data: Project context, report title/date, and only the fields declared required by the selected template. Optional values stay optional.
- Once saved, Report detail shows a Project breadcrumb, report identity/status, selected template snapshot (human-readable name), photo count, editable photos/metadata, preview/export, and `Lanjutkan mengambil foto`.
- The current active Report remains the sole camera-association authority. Switching active Report is explicit and visible.
- A compatible template switch is a deliberate Report edit: preview candidate using current values/photos, list any value/category mapping that cannot be preserved, require confirmation, then pin a new template revision. Preserve old export snapshots.

## State and lifecycle rules

1. **Active capture:** `activeReportId` continues to identify the exact Report receiving captures. Project selection alone never redirects a capture.
2. **Current Project:** a separate `lastProjectId` preference may improve quick-add, but is not a substitute for the Report→Project relation and must be validated on resume. This is a proposal, not current implementation.
3. **Templates:** one global library; new Report selects a revision; template editor creates a new immutable revision. Deleting/hiding a custom template must not invalidate pinned reports or snapshots.
4. **Reports:** remain reopenable after app restart and after Project is archived. Editing a Report or changing its template increments the report revision and invalidates only derived preview/cache state, not originals or already pinned exports.
5. **Photos:** every photo row retains one Report FK. Moving a photo between reports, if ever allowed, is a separate operation with confirmation and source/file integrity checks; it is not part of this redesign.
6. **Project archive/delete:** archive is the recommended default; it hides from quick-add but preserves Reports. Project hard delete with Reports is disallowed unless a later owner-approved flow explicitly reassigns or deletes children.
7. **Legacy reports:** migration must assign every existing report to a deterministic legacy Project, preserve IDs and all other data, and expose a clear user-facing legacy label. Exact display name remains an owner decision.

## Current state versus proposal

- **Current verified model:** Room v7 has `reports` and `photos`; photo FK points to report with `ON DELETE RESTRICT`; no Project entity or `projectId`. Template revision fields are already on Report. Custom template definitions and revisions are app-private files; export job snapshots are file-backed.
- **Current screen model:** one launcher activity with manual state/boolean routing; no `NavHost`/Navigation Compose bottom bar. `EXPERIENCE.md` says Laporan is reached through app launch/bottom navigation, which does not match source.
- **Not implemented:** Project list/detail/CRUD/archiving, Report grouping, last-Project quick add, a post-save compatible template switch.
- **Risk:** All Project behavior requires a non-destructive schema migration and owner-reviewed backfill/archive policy. No code change is approved by this audit.

## Proposed acceptance criteria

1. One Project can contain at least two Reports; each Report retains its own template snapshot.
2. The same built-in/custom template can be selected for Reports in two different Projects without copying/duplicating the template definition.
3. Photos remain tied to the correct Report after switching active sessions, Project navigation, process restart, and export.
4. Template edits/deletion do not change old Report preview or queued/exported snapshots.
5. A user can create a second Report within the current Project without creating another Project.
6. Opening Camera from a Report captures only to that Report; absence of an active Report produces an explicit picker, never a silent context switch.
7. Migration from every supported existing Room version preserves report/photo IDs, order, bytes/hash, template revision/hash, notes, watermark consent, delete states, and active report.
8. Archiving a Project leaves all Reports, Photos, exports, and template snapshots readable; no cascade cleanup occurs.
9. No network, login, cloud, or new per-Project photo quota is introduced.