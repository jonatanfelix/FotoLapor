---
title: 'FotoLapor V2 — autonomous local execution'
type: 'feature'
created: '2026-10-27'
status: 'in-progress'
route: 'dispatch'
review_loop_iteration: 0
baseline_commit: '05411087d4d045bf61b6ad76f21ee18447a71d60'
context:
  - '{project-root}/todo-v2.md'
  - '{project-root}/todo.txt'
  - '{project-root}/_bmad-output/planning-artifacts/epics.md'
  - '{project-root}/_bmad-output/implementation-artifacts/sprint-status.yaml'
  - '{project-root}/docs/EXECUTION_STATE.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** V2 still needs Project–Report ownership, live template preview, PDF quality/performance work and runtime verification. Preserve existing code/dirty work; historical tests are not current evidence.

**Approach:** Follow `todo-v2.md` in isolated `FotoLapor-overnight`; preserve V1 and prior work. Reuse Room, pinned revisions, CameraX, shared `LayoutPlan`, bounded DOCX import and `PdfDocument`. Implement/test by dependency on API 36. Keep owner-only visual, physical and usability sign-offs pending.

## Boundaries & Constraints

**Always:** TODO V2 criteria/dependencies remain unchanged; V1 Gate 2 stays `IN_PROGRESS`. Projects own Reports; each Report pins one Template revision; Photos stay Report-owned. Group old reports under `Laporan Sebelumnya`; archive never deletes them. Local Projects/Reports/Photos/PDFs are unlimited; Free stores at most three selectable custom-template identities. Preserve mandatory per-page branding, offline behavior, source images and working engines. Use only the isolated copy and disposable fixtures.

**Never:** Modify the original/user database, delete requirements, use destructive migrations, wipe existing AVD data, access the phone, expose private data, add cloud/AI/payment services, replace proven engines without evidence, or claim unsupported PASS/approval/readiness. DOCX improvements stay deferred. Do not treat visual approval, release backup policy or real-user study as completed.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|---|---|---|---|
| Existing reports | Populated isolated Room v1–v7 fixture | IDs, values, pinned templates and photo references survive; legacy Project is visible | Transaction rollback; old fixture readable |
| Empty database | No reports/photos | No empty legacy Project under the recorded default | Valid migration; no destructive fallback |
| Project switch | Multiple Reports/templates | Active Report and report-scoped Photos never change implicitly | Explicit choice; cancel leaves no row |
| Template/PDF | Synthetic blocks and unique images | Preview/export share layout; footer persists; original hashes unchanged | Clear error; no partial final PDF |

</frozen-after-approval>

## Code Map

- `app/src/main/java/com/fotolapor/poc/report/data/ReportRepository.kt` — Room v7 schema/migrations/active report; preserve IDs and chain.
- `app/src/main/java/com/fotolapor/poc/report/data/PhotoRepository.kt` — report-scoped files; never add Project FK to Photo.
- `app/src/main/java/com/fotolapor/poc/report/CustomTemplateScreens.kt`, `TemplateCatalogPreview.kt` — builder and catalog.
- `app/src/main/java/com/fotolapor/poc/TemplatePagePreviewRenderer.kt` — shared-plan page preview and fixed footer.
- `app/src/main/java/com/fotolapor/poc/layout/LayoutPlan.kt`, `report/ProductPdfExport.kt`, `pdf/PdfExport.kt` — shared layout/export; retain engine.
- `app/src/main/java/com/fotolapor/poc/report/CameraCaptureScreen.kt` — CameraX; reproduce overlap before repair.
- `app/schemas/com.fotolapor.poc.report.data.ReportDatabase/` — Room v1–v7; test supported paths.

## Tasks & Acceptance

**Execution:**
- [ ] `docs/v2-execution/STATUS.md`, `DECISIONS.md`, `TEST_MATRIX.md` — record G00/G01 evidence, authorization and V2→BMAD mapping.
- [ ] `app/schemas/com.fotolapor.poc.report.data.ReportDatabase/`, `app/src/main/java/com/fotolapor/poc/report/data/ReportRepository.kt` — compare and test v1–v7 fixtures before adding the Project migration.
- [ ] `app/src/main/java/com/fotolapor/poc/report/ReportHomeActivity.kt`, `TemplateSelectionFlow.kt` — after G02, add Project/report navigation and preview-before-use.
- [ ] `app/src/main/java/com/fotolapor/poc/report/CustomTemplateScreens.kt`, `TemplateCatalogPreview.kt`, `app/src/main/java/com/fotolapor/poc/TemplatePagePreviewRenderer.kt` — after dependencies, connect draft edits to shared live preview.
- [ ] `app/src/main/java/com/fotolapor/poc/report/CameraCaptureScreen.kt`, `app/src/main/java/com/fotolapor/poc/report/ProductPdfExport.kt` — reproduce camera issue and benchmark unique photos; fix only confirmed/measured gaps.
- [ ] `test-results/` — preserve commands, emulator evidence, PDF pages, fixture hashes and limitations.
**Acceptance Criteria:**
- Given any V2 story, when implemented, then TODO criteria/dependencies stay unchanged and every PASS links to current command output and evidence.
- Given supported Room v1–v7 fixtures, when migrated, then rows/FKs/template pins/preferences/references survive and failures roll back without destructive fallback.
- Given the API 36 core flow, when Reports/Photos are edited, previewed, exported and reopened, then ownership, order, branding, offline behavior and source integrity are verified.
- Given owner-only acceptance is unavailable, its status remains pending; V1 Gate 2 and physical testing are never promoted by inference.

## Implementation Notes

- Authorization: owner goal permits safe local work only in this copy; not production migration, visual approval or requirement waiver.
- Defaults: Project name required; create legacy Project only when Reports exist; staff required only if its template requires it. Compare Room-table and versioned-JSON custom-field storage. Do not add backup/restore without the pending release decision.
- Audit evidence: builder is a form/list, not live page; catalog already has shared-plan preview; built-ins use similar photo-list structure. These remain gaps.
- ADB enumerates `emulator-5554` as `device`; current app runtime/build was not tested. Earlier shell trouble is not yet reproduced in a distinct disposable AVD.

## Spec Change Log

- 2026-10-27 — Draft captures owner-authorized isolated execution. No product source, schema, user database or requirement changed.

## Review Triage Log

- No review pass yet.

## Verification

**Commands (from workspace root):** `cmd /c gradlew.bat :app:assembleDebug`; `cmd /c gradlew.bat :app:testDebugUnitTest`; `adb -s <API36_SERIAL> shell getprop ro.build.version.sdk`; focused `adb shell am instrument`; actual `screencap` and `adb pull`.

**Manual checks:** Inspect PDF pages/footer, source hashes, migration row/FK diff and rollback. Owner visual and user-study acceptance remain pending.