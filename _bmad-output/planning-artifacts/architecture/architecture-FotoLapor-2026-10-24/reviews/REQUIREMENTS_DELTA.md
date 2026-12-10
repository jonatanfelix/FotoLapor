# FotoLapor — Requirements Delta

**Status: owner-approved product requirements mapped; implementation-specific choices remain proposals.**

This document records scope explicitly approved in the owner’s post-audit decision. It does not rewrite `todo.txt`, assign native BMAD FR/story IDs, or change existing Gate/story status. Delta IDs below are local trace IDs only.

## Requirement mapping

| Delta ID | Classification and requirement | Canonical mapping / existing coverage | Verified current implementation | Proposed acceptance criteria (not yet implemented or approved as code design) |
|---|---|---|---|---|
| D-PRJ-01 | **OWNER-APPROVED REQUIREMENT** — One Project has many Reports; every Report has exactly one parent Project. Projects can be reused. | New requirement: no Project FR in current PRD or `epics.md`; `todo.txt` has no Project parent requirement. | Room v7 has only Report and Photo entities; `ReportEntity` has no `projectId`. | Every newly created Report persists one non-null `projectId`; project-scoped report list returns only its Reports; no Report is duplicated or orphaned. |
| D-PRJ-02 | **OWNER-APPROVED REQUIREMENT** — Template is global and reusable across Projects; each Report pins one exact template revision. | Existing `todo.txt` §9 template reuse/schema requirements; `ARCHITECTURE-SPINE.md` AD-3; existing report/template stories. | Report stores template ID, schema version, content revision, definition hash and name. Custom template revisions are file-backed and immutable. | Same template can be selected in Reports under different Projects; editing/deleting a selectable template does not change an older Report’s pinned preview/PDF. No Project→Template ownership FK. |
| D-PRJ-03 | **OWNER-APPROVED REQUIREMENT** — Existing Reports are grouped in a visible Project named exactly `Laporan Sebelumnya`; archiving a Project never removes its Reports or Photos. | New Project lifecycle behavior; no current Project story. | No Project archive or relationship exists. `PhotoEntity.reportId` already makes Photos Report-owned. | Migration maps every pre-existing Report exactly once to `Laporan Sebelumnya`, initially visible; archiving is a reversible flag/filter only; Report and Photo IDs, files and counts remain unchanged. |
| D-PRJ-04 | **OWNER-APPROVED REQUIREMENT** — Projects are created once and reused; no forced new Project for every Report. Local Project/Report/Photo/PDF volume has no application-made quota. | Photos, Reports and PDF unlimited in `todo.txt` §3.1; Projects unlimited in the owner’s product rules, but not in `todo.txt`. | Current app has no Project concept or quota. | Quick Add uses an explicit current Project or an obvious selector; stale/archived Project state cannot silently receive a new Report. Never introduce artificial project/report/photo/export caps. |
| D-PRJ-05 | **OWNER-APPROVED REQUIREMENT** — Free stores at most three custom templates available for selection; built-ins are not counted. Pinned old Reports remain usable. | `todo.txt` §§3.1 and 9; Epic 2 FR-9. | File-backed immutable template revisions and a three-slot limit exist; report pinning is separate from the picker identity. | User-visible count applies to selectable custom-template identities. Internal revisions retained for Reports/ExportJobs do not create extra selectable entries and are never purged while referenced. No payment flow. |
| D-PRJ-06 | **OWNER-APPROVED REQUIREMENT** — Custom builder uses visual block editing and live preview. | `todo.txt` Screen H (lines 450–478); existing Epic 2. | `CustomTemplateScreens.kt` has block editing and a textual block list; `TemplateCatalogPreview` renders a separate sample, not live editor state. | Supported block edit updates a sample page before Save; preview and PDF derive from one layout model; design edits create an immutable revision and never edit an existing Report’s values. No free-position Word/Canvas clone. |
| D-PRJ-07 | **OWNER-APPROVED REQUIREMENT** — DOCX improvements remain deferred; preserve the current bounded importer and its compatibility/error behavior. | `todo.txt` §§9–10 still require the existing compatible DOCX flow; this delta changes scheduling, not that contract. | Bounded importer, validator, placeholder mapping and preview are present. Gate 2 remains `IN_PROGRESS`. | Do not expand or replace the importer while implementing Project/template UI. Preserve current unsupported-format warnings and source DOCX bytes. Revisit improvements in a later approved phase; no compatibility claim is widened. |
| D-PRJ-08 | **OWNER-APPROVED REQUIREMENT** — Every PDF page retains the immutable `Generated with FotoLapor` footer. | `todo.txt` mandatory branding and Screen H; `ARCHITECTURE-SPINE.md` AD-5/AD-7. | PDF renderer draws the footer outside user template blocks, in reserved page geometry; bounded API36 evidence checks it on every page. | Project, custom block, template revision, settings and Free/Pro state cannot disable, cover or remove the footer. |
| D-PRJ-09 | **OWNER-APPROVED REQUIREMENT** — Photo remains owned by its Report; do not duplicate Project ownership onto Photo. | `todo.txt` Live Report and photo association; `ARCHITECTURE-SPINE.md` AD-2/AD-9. | `PhotoEntity.reportId` FK points to Report with `ON DELETE RESTRICT`; source files are immutable and Report-scoped. | Resolve Project from `Photo.reportId → Report.projectId`; capture/import remains pinned to active Report; no direct `Photo.projectId` or file move is required. |

## Status distinctions

### Verified facts

- `ReportDatabase` is Room v7; its entities are `ReportEntity` and `PhotoEntity` (`ReportRepository.kt:154`).
- Report has immutable template revision/hash fields (`ReportRepository.kt:46–79`).
- Photo references Report with `ON DELETE RESTRICT` (`PhotoRepository.kt:74–117`).
- `activeReportId` is stored separately in DataStore (`ReportRepository.kt:248–252`).
- Current builder has a block list, but not a live rendered page tied to editor state (`CustomTemplateScreens.kt:338–349`; `TemplateCatalogPreview.kt` is separate).
- The project management relationship is absent from schema, navigation and stories, as confirmed in `docs/audits/fotolapor-ux/01_AUDIT_REPORT.md` and `06_DATA_INTEGRITY_REVIEW.md`.

### Proposed details — not owner-approved

1. `ProjectEntity`: stable string ID, name, creation/update times, `isArchived`; no extra profile/billing/sharing fields.
2. `Report.projectId`: non-null Room FK to Project with `ON DELETE RESTRICT` plus an index. Archive mutates only `isArchived`.
3. `Laporan Sebelumnya` is inserted as non-archived and visible. **Open edge:** if the existing v7 database contains zero Reports, proposed behavior is to leave it without an empty legacy Project; owner confirmation is required before code.
4. A last-selected Project preference may streamline Quick Add, but `activeReportId` remains the only camera/capture authority.
5. New requirement IDs/story mapping must be assigned in BMAD after the owner approves the implementation gate. Do not reuse or silently change stories currently marked `done`.

## Non-change record

- `todo.txt` remains unchanged; its recorded SHA-256 at audit is `EAD887E4974A138304887D742E9C2A05E613C6914DC350D896A9DDE8BBC2F344`.
- PRD, architecture, ADRs, epics, sprint status, Room schema, app source, template data and database were not modified in this decision phase.
- Formal Gate 2 remains `IN_PROGRESS`; this delta neither closes nor expands Gate 2.
