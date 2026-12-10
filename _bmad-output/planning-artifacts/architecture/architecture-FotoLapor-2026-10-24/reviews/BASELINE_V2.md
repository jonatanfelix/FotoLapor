# FotoLapor V2 — Baseline

**Status:** EVIDENCE READY FOR OWNER REVIEW — not a gate PASS.  
**Canonical V2 checklist:** `C:\Users\jonatan\Downloads\todo-v2.md` (800 lines at initial read; currently 802 lines; current SHA-256 is in `EVIDENCE_MANIFEST.md`). The original project root has no copy; the isolated workspace has a separate execution copy, but the Downloads file is authoritative. The canonical file was updated only with evidence-backed V2-00-07 and V2-08-01..06/09/10 marks plus G00/G08 progress rows; V2-08-07/08 and gate approvals remain open. No acceptance-criteria wording changed.
**V1 source:** repository-root `todo.txt`; unchanged SHA-256 `EAD887E4974A138304887D742E9C2A05E613C6914DC350D896A9DDE8BBC2F344`.

## Repository and preservation baseline

- Project root: `C:\Users\jonatan\Documents\FotoLapor`.
- Branch: `master`; HEAD: `05411087d4d045bf61b6ad76f21ee18447a71d60`.
- First `git status --short` snapshot before V2 evidence files: 101 porcelain rows, 27 paths staged in the index, 36 paths modified in the worktree, 58 untracked entries. The closeout snapshot after creating the four V2 files has 105 rows, 27 staged, 36 unstaged, 62 untracked; status categories overlap for `MM`/`AM` paths. Full times/counts are in `EVIDENCE_MANIFEST.md`. The tree is dirty; no reset, clean, checkout, stash, stage, or commit was performed.
- The initial G00 checkpoint created planning/evidence files and recorded the baseline; at that point no app source/test, Room schema/data, template, dependency, or runtime was changed. Later G08 test-only changes (pixel-signature verifier and Story 1.10 runner working-directory fix) are separately recorded in `EVIDENCE_MANIFEST.md` and `docs/v2-execution/PDF_BENCHMARK_V2.md`; no production PDF implementation/default changed.

## Toolchain and workflow

- Windows 11 Pro x64, build 26200; Microsoft OpenJDK 17.0.20.1; Gradle Wrapper 8.13.
- Android SDK: `C:\Android\Sdk`; ADB 37.0.1; Emulator 37.2.12. Installed AVD names: `FotoLapor_API36`, `FotoLapor_API36_LowStorage`.
- OMP 18.12.6. BMAD 6.12.4 with Core+BMM; manifest IDE configuration is `codex`. OMP lists the project-local `bmad-build` and `bmad-help` skills. This checkpoint did not invoke a BMAD workflow. The retained environment audit records a prior build-skill renderer hash mismatch; do not claim an official BMAD workflow ran.

## Current source inventory — inspected, not re-tested here

| Area | Verified implementation state | Evidence / boundary |
|---|---|---|
| Local data | Room v7 has `ReportEntity` and `PhotoEntity`; no Project entity or `Report.projectId`. | `app/src/main/java/com/fotolapor/poc/report/data/ReportRepository.kt`; `docs/audits/fotolapor-ux/06_DATA_INTEGRITY_REVIEW.md` |
| Report/template identity | Report stores template ID, schema version, content revision, definition hash and pinned name. | `ReportRepository.kt`; owner-approved immutable revision rule is retained. |
| Photo ownership | Photo is Report-scoped with restrictive Report FK; no Project ownership is present. | `app/src/main/java/com/fotolapor/poc/photo/data/PhotoRepository.kt`; no direct Project relation. |
| Active camera target | `activeReportId` is held separately and remains the V1 camera/session authority. | `ReportRepository.kt` / DataStore implementation; V2 must not repurpose it as Project ID. |
| Camera | CameraX capture implementation and API36 emulator/webcam evidence exist; UX audit reports overlap in retained camera screenshot. | `docs/engineering/REQUIREMENT-TRACEABILITY.md`; `docs/audits/fotolapor-ux/01_AUDIT_REPORT.md` UX-07. This checkpoint did not launch camera. |
| Preview/editor | Template catalog sample preview exists; editor has block controls but no live rendered page tied to draft editor state. A direct-use route can bypass preview. | `TemplateCatalogPreview.kt`, `CustomTemplateScreens.kt`, `TemplateSelectionFlow.kt`; UX-01–03. |
| PDF | Shared layout planning and Android `PdfDocument` product exporter exist; Story 1.8 has retained API36 product PDF/footer evidence. Visual quality is not owner-approved. | `LayoutPlan.kt`, `PdfExport.kt`, `ProductPdfExporter`/Story 1.8 evidence; UX-06. |
| DOCX | Bounded offline importer and compatibility/error profile exist. Advanced Word fidelity is deferred; existing bounded compatibility must not regress. | `DocxImporter.kt`, `DOCX-COMPATIBILITY.md`, `REQUIREMENT-TRACEABILITY.md`. |
| Settings | Existing settings are retained; V2 excludes a general redesign absent a confirmed defect. | V2 scope rule; no settings runtime review this checkpoint. |

## Historical evidence — not current-commit PASS

- A focused JVM audit recorded 35/35 tests passing; the test reports are historical and are not rerun in this checkpoint.
- Historical API36 aggregate: 190 tests, 143 passed, 37 failed, 10 skipped. Triage is 18 stale test/fixture/selector, 14 harness/environment, 5 unknown, and 0 confirmed product regressions. The aggregate is still FAIL; it has not been rerun.
- The 20-photo PDF evidence is a bounded prior run: 11 pages, readable, with branding footer inspected on each page. The PDF’s visual style was judged simple with excess whitespace; “professional” is not approved.
- 300-row export historical result is 310,543,877 bytes with sampled PSS about 708,778 KiB, using four repeated images. It is not a 300-unique-photo baseline.
- BMAD V1 sprint state remains historical: Gate 0 `pass`, Gate 1 `approved_with_conditions`, Gate 2 `in_progress`; physical-device checks `DEFERRED — OWNER APPROVED`. No V1 gate status was changed.
- Existing UX audit evidence classifies UX-01 not reproduced (sample preview exists), UX-02/03 partial, UX-04 Project absent, UX-05 partial, UX-06/07 partial, UX-08 confirmed generic structures, UX-09/10/11 partial, UX-12 deferred. Exact evidence is in `docs/audits/fotolapor-ux/01_AUDIT_REPORT.md`.

## Initial emulator preflight — 2026-10-27 baseline (later runtime evidence recorded below)

- `emulator -list-avds` returned `FotoLapor_API36` and `FotoLapor_API36_LowStorage`.
- `adb devices -l` returned `emulator-5554` (`sdk_gphone64_x86_64`, state `device`); `adb -s emulator-5554 get-state` returned `device`.
- A new minimal guest-shell probe, `adb -s emulator-5554 shell echo FOTOLAPOR_PREFLIGHT_OK`, timed out at 15 seconds. A prior `getprop` probe timed out at 30 seconds. These results distinguish a visible ADB transport from a responsive Android shell; they do not prove current API level or boot completion.
- At this initial preflight, no fresh screenshot, Logcat dump, build, APK install, app launch, or instrumentation test was obtained. Later API36 instrumentation evidence is recorded in the G08 checkpoint below; it does not retroactively change the emulator-5554 shell timeout or provide a fresh home-screen UI screenshot.
- Physical-device work was not performed; V2 preserves the previously owner-approved physical-test deferral.

## Requirement and scope boundary

- The V2 owner-locked contract is mapped, not implemented. Project → Reports, reusable global pinned Templates, Report-owned Photos, preview-before-use, visual block builder/live preview, professional PDF samples, portrait-first camera UX, unlimited local operation, three selectable custom templates, mandatory PDF footer, and original-photo preservation are retained as requirements.
- Existing owner instructions defer DOCX improvements, keep Settings redesign out of scope, and prohibit cloud/AI/payment work in core V2. “Deferred improvement” does not remove existing bounded DOCX regression obligations.
- Canonical BMAD PRD/architecture/epics do not yet contain the Project delta. Do not silently overwrite them or promote a proposal to an approved decision.

## Gate conclusion

V2-G00 baseline artifacts exist, but the gate is **EVIDENCE READY / OWNER REVIEW PENDING**, not PASS. The initial emulator-5554 shell timeout and dirty tree remain recorded. Later API36 G08 tests do not replace the required owner scope review; no code permission follows automatically.