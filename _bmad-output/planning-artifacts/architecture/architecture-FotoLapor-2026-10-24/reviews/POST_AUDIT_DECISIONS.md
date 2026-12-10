# FotoLapor — Post-Audit Decisions

**Status: REVISE — architecture alignment package for owner review. No implementation authorization.**

## Classification

- **OWNER-APPROVED REQUIREMENT** — explicitly stated by the project owner; not inferred from current code.
- **VERIFIED TECHNICAL FACT** — observed in the current source, schema, prior test report, or official documentation cited below.
- **PROPOSED IMPLEMENTATION** — an engineering choice for owner review; not yet approved or implemented.
- **UNVERIFIED RISK** — evidence is missing or inconclusive.

## Decision summary

| ID | Classification | Decision | Basis / status |
|---|---|---|---|
| PA-01 | OWNER-APPROVED REQUIREMENT | One Project is the parent of many Reports; each Report belongs to exactly one Project. A Project can be reused; users must not create one for every report. | New scope in the owner prompt; absent from `todo.txt`, PRD, current Room schema and epics. Record as a delta; do not edit `todo.txt` in this task. |
| PA-02 | OWNER-APPROVED REQUIREMENT | Templates remain global and reusable across Projects. Each Report pins one immutable template revision. A template edit or removal cannot silently alter an old Report. | Existing AD-3 and current Report template ID/schema/revision/hash/name fields already support the pin; Project must not own Template. |
| PA-03 | OWNER-APPROVED REQUIREMENT | Existing Reports migrate visibly to a Project named **Laporan Sebelumnya**; archiving a Project must retain all Reports and Photos. | Newly clarified owner decision. Historical UX audit recommendation of an archived legacy project is superseded; migration target must be initially visible. |
| PA-04 | OWNER-APPROVED REQUIREMENT | Local Photos, Reports, Projects and PDF exports have no artificial quota. Free has at most three saved custom templates available for selection; built-ins are outside that limit. | `todo.txt` §3.1 and §9 cover photo/report/PDF and custom-template limits; unlimited Projects are also explicit in the owner’s product rules. Device capacity remains the physical limit. |
| PA-05 | OWNER-APPROVED REQUIREMENT | Custom Template Builder is visual block editing with live preview. DOCX improvements remain deferred; preserve the existing bounded importer. Preserve the mandatory `Generated with FotoLapor` footer. | Owner direction; `todo.txt` Screens H/I, `ARCHITECTURE-SPINE.md` AD-3/AD-5/AD-7 and existing importer/PDF design remain in force. Deferral is scheduling only, not deletion of existing DOCX requirements. |
| PA-06 | VERIFIED TECHNICAL FACT | Current Room database is v7 and contains `ReportEntity` and `PhotoEntity`, but no Project entity or `projectId`. Report template pins exist; Photo has `reportId` FK with `ON DELETE RESTRICT`. | `ReportRepository.kt:46-79,154-242`; `PhotoRepository.kt:74-117`; schema exports `app/schemas/.../1.json` through `7.json`. |
| PA-07 | PROPOSED IMPLEMENTATION | Add a Project table and non-null `Report.projectId` FK using a tested v7→v8 table rebuild. Do not add Project ownership to Template or Photo. Use a non-archived `Laporan Sebelumnya` for existing rows. | Strongest direct database invariant for exactly one parent, with migration risk contained by fixtures and recovery tests. Not implemented or approved. |
| PA-08 | PROPOSED IMPLEMENTATION | Keep `activeReportId` as the capture authority. A remembered/last Project may help Quick Add, but must not become a second source of truth for camera association. | Current active report is persisted separately in DataStore (`ReportRepository.kt:248-252`); photo capture/import already associates by `reportId`. |
| PA-09 | VERIFIED TECHNICAL FACT | Keep the current PDF engine and `LayoutPlan` contract while measuring unique-photo performance. Current PDF quality options bound decoded long edge (1,200/1,600/2,400 px), not an explicit PDF JPEG-quality control. | `PdfImageQuality.kt`; `ProductPdfExport.kt`; `PdfExport.kt:62-117,130-171`; `PhotoRepository.kt:880-901,1029-1053`. |
| PA-10 | UNVERIFIED RISK | The 300-row product PDF result is 310,543,877 bytes and sampled PSS 708,778 KiB, but its four CC0 photos repeat round-robin. A separate Gate 2 benchmark is much smaller and is not a comparable product-path fixture. Cause of the difference is unknown. | `test-results/story-1-9/api36/story19-final-verification.md:18-29`; `test-results/gate-2/continuous-pss-gate2-run/benchmark.md:7-23`. |

## Verified current architecture to preserve

1. **Report and Photo ownership:** `ReportEntity` has no Project field. `PhotoEntity.reportId` is an FK to Report, with unique `(reportId, sortOrder)` and `ON DELETE RESTRICT`. Preserve photo IDs, order, metadata, source paths, source hashes and files.
2. **Template revisions:** a Report stores `templateId`, schema version, content revision, definition SHA-256 and pinned name. Custom revisions are file-backed and immutable; they are global rather than Project-owned. Preserve this model.
3. **Capture authority:** `activeReportId` is held in DataStore. Camera and imports use a Report ID. Add Project context around Reports; do not route captured photos directly to a Project.
4. **Preview/PDF:** preview and PDF share `LayoutPlan`; `PdfExportEngine` draws the mandatory footer in reserved space and validates a temporary PDF before finalization. Do not replace it without comparative evidence.
5. **Builder gap:** `CustomTemplateScreens.kt` edits blocks but its “Pratinjau susunan blok” is a textual list. `TemplateCatalogPreview` renders a separate sample preview; it is not a live editor preview. This is a verified gap, not a claim that the existing builder is nonfunctional.
6. **DOCX:** keep the existing bounded importer and its documented compatibility profile. Do not expand, replace or remove it in this phase.

## Council review — five analysis lenses

This Council is an explicit review by five perspectives in this document, not five independent agents or a claim that a BMAD workflow was executed.

| Lens | Challenge | Revision / disposition |
|---|---|---|
| Contrarian | Does Project add needless hierarchy and one extra step to every report? | Owner has approved Project. Keep the model minimal and reuse the active/last Project for Quick Add; no forced Project creation per report. Do not add Project ownership to Templates or Photos. |
| First Principles | What is each object’s job? | Project groups work; Report owns its metadata, pinned Template revision and Photos; Template remains a reusable definition. The camera continues to attach to the active Report. |
| Risk Officer | A non-null FK cannot be safely added to populated `reports` with a blind schema edit; `photos` already references `reports`. | Propose a versioned rebuild of both tables in one tested migration; copy every v7 field and row; verify foreign keys and keep a recoverable v7 backup before release. Never use destructive fallback. |
| Operator | Will workers have to create/select a Project every time? | Provide an obvious current Project and Quick Add Report path. Keep old Reports visible under `Laporan Sebelumnya`; archiving filters, not deletes, their contents. |
| Evidence Keeper | Are the reported UX/PDF problems proven and are prior PASS claims current? | Separate source facts from retained runtime evidence. The 37-failure aggregate remains FAIL historically; 18 stale-test cases, 14 harness/environment cases, and 5 unknown-cause cases are classified in `REGRESSION_FAILURE_TRIAGE.md`. No product regression is confirmed by that aggregate. |

### Unresolved dissent / owner-review points

- The direct FK table rebuild is the preferred proposal, but it carries more migration risk than an additive association table. An association table is rejected provisionally because it cannot enforce exactly one Project per Report without additional trigger/consistency machinery.
- **Proposed, not owner-approved:** if a v7 database has zero Reports, do not create an empty “Laporan Sebelumnya” Project. Create it only when there are legacy rows. Confirm this edge case at the implementation gate.
- The proposed memory limits in `PDF_PERFORMANCE_PLAN.md` are engineering guardrails for API36 characterization, not product NFRs or measured PASS criteria.
- Four historical Photo/import UI failures still need focused reproduction before those paths are changed. The historical template-limit failure later passed in isolation, but its aggregate-run cause is unknown.
- Project fields beyond stable ID, name, timestamps and archived state are not approved. Avoid description, color, billing or sharing fields in the first schema.

## BMAD and gate status

BMAD v6.12.4 core+BMM artifacts are used as the planning source. The installed configuration is Codex-oriented; OMP can read the local artifacts, but no native OMP BMAD workflow was available or claimed as executed here. No PRD, architecture, ADR, epic, sprint status, gate or `todo.txt` was changed. Current formal status remains Gate 0 `pass`, Gate 1 `approved_with_conditions`, Gate 2 `in_progress`; physical-device requirements remain `DEFERRED — OWNER APPROVED`.

## Recommendation

**REVISE — owner review required before implementation.** The requirement direction is clear. The v7→v8 contract, empty-database edge, migration recovery and proposed PDF guardrails must be reviewed before code. This is an authorization/design gate, not a claim that Android tooling is blocked.

## Evidence references

- `todo.txt` §§3.1, mandatory branding, Screens C–I, §9, §10 and §11 (especially lines 129–184, 365–484, 633–660, 680–690).
- `_bmad-output/planning-artifacts/prds/prd-FotoLapor-2026-10-24/prd.md` (FR-1–FR-18; no Project requirement).
- `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/ARCHITECTURE-SPINE.md` AD-2–AD-7.
- `_bmad-output/planning-artifacts/epics.md` FR mapping and Epic 1/Epic 2 ordering; no Project story.
- `_bmad-output/implementation-artifacts/sprint-status.yaml` readiness and unchanged formal gates.
- `docs/audits/fotolapor-ux/01_AUDIT_REPORT.md`, `04_TEMPLATE_BUILDER_SPEC.md`, `05_PDF_QUALITY_REVIEW.md`, `06_DATA_INTEGRITY_REVIEW.md`.
- Official Room migration guidance: https://developer.android.com/training/data-storage/room/migrating-db-versions .
- Official SQLite transactions and FK constraints: https://www.sqlite.org/lang_transaction.html and https://www.sqlite.org/foreignkeys.html .
