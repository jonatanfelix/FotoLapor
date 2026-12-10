# FotoLapor — Execution Plan

## Goal
Start the new FotoLapor Android project with the actual stable BMAD Method v6.12 workflow, establish an evidence-backed product/architecture plan, then prove the highest-risk offline DOCX → PDF path on an Android emulator before building the full UI.

## Workspace decision
No FotoLapor repository or Android project was present at the provided working directory; the directory was a Windows Temp location and was not a Git worktree. No Android Gradle project was found under Documents. Created a dedicated new workspace at `C:\Users\jonatan\Documents\FotoLapor`. This location is a non-product assumption; keep all project files here.

## Phases
| Phase | Status | Exit evidence |
|---|---|---|
| A. Environment/project audit | complete | Toolchain, repository state and BMAD status recorded. |
| B. Install real BMAD v6.12 | complete | Official package v6.12.4 installed with core+BMM and Codex target; installed manifest/config/skills verified. |
| C. Select project planning workflow | complete | Installed `bmad-help` procedure/catalog checked; project-sized plan selected and actual roles recorded. |
| D. Create product/UX/architecture/DOCX planning artifacts | complete | Non-empty draft artifacts under `_bmad-output/planning-artifacts`; DOCX example package smoke checked. |
| E. Devil's advocate + evidence review | complete | Planning rubric/seam reviews and three independent Gate 1 Council reviewers completed; architecture approved with conditions. Gate 2 remains in progress. |
| F. Epic/story/test breakdown | complete | `epics.md` contains 2 epics/15 stories; FR/NFR/UX coverage and `sprint-status.yaml` validated. |
| G. DOCX/PDF emulator POC | technical experiment passed; formal Gate 2 in progress | API36 rendered the BMAD DOCX with 20 mixed-orientation photos and per-page branding; security boundaries and 10/50/100/300 stress assertions pass. Preserve outputs locally, finish candidate-library comparison and remaining risk evidence before Gate 2 closeout. |
| H. Android toolchain + APK | verified | JDK17, API36 SDK/official emulator and wrapper build are operational; APK build/install/launch/screenshot/logcat evidence exists in `test-results/gate-0/`. Re-run after final source edits. |
 
## BMAD help/status result

- Installed stable BMM project path: `bmad-product-brief` (optional) → `bmad-prd` → `bmad-ux` (recommended) → `bmad-architecture` → `bmad-create-epics-and-stories` → `bmad-sprint-planning` → `bmad-build` per story.
- `bmad-help` was applied using its installed procedure, project config resolver, installed catalog, and output inventory. Current project artifacts are draft; the actual sprint-status action was run and reported that `_bmad-output/implementation-artifacts/sprint-status.yaml` does not exist, as expected before stories/sprint planning. No standalone `bmad status` CLI is claimed for v6.12.
- Installed role skills: Business Analyst, Product Manager, UX Designer, System Architect and Developer. No dedicated Product Owner or Test Architect role is installed; use the actual epics/stories and QA automation skills plus explicit independent analysis, without claiming those missing personas ran.


## Known constraints
- Verified Windows toolchain: JDK 17.0.20.101 at `C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot`; Android SDK `C:\Android\Sdk`, API36 rev2, Build Tools 35, Platform Tools 37.0.1, Emulator 37.2.12; Gradle Wrapper 8.13; AGP 8.13.2; Kotlin 2.3.21; official `FotoLapor_API36` x86_64 AVD on serial `emulator-5554`.
- The current project is a Git repository with an Android app module and BMAD artifacts under `_bmad-output`. POC app ID `com.fotolapor.poc`; current product application flows (CameraX/session/Room/template persistence) remain unimplemented.
- BMAD v6.12.4 Core+BMM is configured for Codex. OMP can read the project-local rendered `bmad-build` workflow through its renderer/path, but the named `skill://bmad-build` alias is not discoverable; do not claim native OMP skill registration.
- The application must remain fully offline; no AI, cloud, login, backend, ads or analytics in core scope.
- Word import is a compatibility promise, not assumed universal DOCX support. A failed POC must not be relabeled as a static-template substitute.

## Errors encountered
| Error | Attempt | Resolution/next action |
|---|---|---|
| First PowerShell environment probe had quoting loss in an inline script. | Used a double-quoted `-Command` string through the shell. | Re-ran with a single-quoted PowerShell script; environment results were obtained. |
| Recursive glob across the whole user profile timed out. | Searched all of `C:\Users\jonatan` for Android Gradle manifests. | Scoped searches to Documents and conventional workspace folders; Documents yielded no Android Gradle manifests. Do not repeat a profile-wide scan. |
| Git status at the supplied working directory returned “not a git repository”. | `git rev-parse --show-toplevel` from the Temp working directory. | Treat the provided directory as a non-project; created a dedicated FotoLapor workspace under Documents. |
| Interactive BMAD installer waited for directory input and timed out. | Ran `npx bmad-method install` in a non-interactive pty. | Read CLI help; used supported `--tools codex --yes --channel stable` invocation; v6.12.4 installation completed. |

## Decisions to record
- Stable BMAD v6.12.4 was installed in this project with the official Codex target. Use the installed v6 workflows, not the v7 Skills CLI/status behavior.
- Use project-sized planning: product brief + PRD + UX + architecture + epics/stories + sprint plan. Start Build only after planning and after the high-risk DOCX/PDF feasibility gate is unblocked.
- DOCX implementation remains undecided until Android/emulator evidence exists.
## Continuation scope

- Use existing `_bmad-output` documents as source of truth. Do not regenerate brief, PRD, UX, architecture, ADRs, or epics.
- Current app/tool audit: no Android project source was listed at the project root. BMAD project skills are present under `.agents/skills`; the `skill://bmad-build` alias is not in OMP's registered skill list, but the installed local skill and `render_skill.py` workflow can be read/executed from the project path.
- Last observed toolchain check: JDK, Gradle, Android SDK/ADB/emulator executables not found; `winget` and ~33.2 GB free on C: are available. Hypervisor detected. Microsoft OpenJDK 17 and official Android Studio installers are discoverable; installation/build/launch are not yet verified.
- Next: follow the rendered BMAD build steps, prepare the official API36 toolchain, record results/errors, and do not report Gate 0/2 PASS without installed APK and emulator evidence.

## Current BMAD build checkpoint

- Draft implementation spec: `_bmad-output/implementation-artifacts/spec-fotolapor-gate0-gate2-poc.md`, `status: draft`, `route: dispatch`, 1,582 `o200k_base` tokens, no open questions. It plans the user-requested Gate 2 feasibility experiment while explicitly keeping Gate 1 unapproved and preventing a Gate 2 PASS until all formal criteria are met.
- The installed `bmad-build` workflow requires a human checkpoint before implementation. No Android source code or project files have been created. JDK17 installation job `bg_9` was still running at the last observation; no Android SDK/ADB/emulator installation or build has been verified.

## Continuation errors

| Error | Attempt | Resolution |
|---|---|---|
| Targeted Gradle build exited before Gradle startup: `JAVA_HOME is not set and no 'java' command could be found.` | Invoked the wrapper from a fresh `cmd` process; the earlier PowerShell environment update was not inherited. | Set `JAVA_HOME` and prepend its `bin` in the same `cmd` invocation, then retry the targeted build. |
| Second targeted build could not locate Android SDK (`sdk.dir`/`ANDROID_HOME` missing in fresh `cmd`). | Set JDK but not SDK environment for the new process. | Set `ANDROID_HOME` and `ANDROID_SDK_ROOT` explicitly beside `JAVA_HOME` for every wrapper invocation. |
| Initial truncated-PNG fixture was already rejected by bounds parsing; corrupt IDAT payload was accepted because only image bounds were checked. | API36 instrumented the first fixture (1/1 passed), then a CRC/deflate-payload mutation produced the intended red failure. | Fully decode each imported media image at a power-of-two sample size capped at 1 MP, recycle immediately, and verify the corrupt-payload regression passes. |

## Gate 2 continued — 2026-10-24

- Council review is complete; all three reviewers approved the existing bounded architecture with conditions. Gate 1 is approved with conditions; Gate 2 remains in progress.
- API36 image boundary run passed 6/6 `Gate2InstrumentedTest` cases, including valid PNG at 8,192px, rejection above the dimension cap, rejection above 16MP, and corrupt IDAT regression. Initial boundary build had a Kotlin type error in the CRC fixture; fixed with `CRC32.update(byteArray, offset, length)`.
- Fresh API36 instrumentation after explicit test APK install passed `OK (9 tests)` offline. The 20-photo PDF (8 pages, 153,360 bytes) and all rendered pages were reviewed; the 10/50/100/300 PDFs, screenshots, and sampled PSS benchmark are now retained under `test-results/gate-2/avd-20261024-*` and `benchmark-20261024.md`.
- Physical Infinix USB RSA authorization succeeded, but first install timed out; after the user's restart, ADB briefly recovered and shell/package checks worked. The second install timed out, later shell calls stalled, and host ADB restart left the device offline; latest PnP shows WPD only. Package state is unknown; no physical app launch/screenshot/logcat. Next manual action: select USB Preferences → File transfer, verify USB debugging, reconnect and approve RSA; do not enable extra security options. Then test ADB shell/package state before one non-streaming install attempt. AVD evidence does not replace physical verification; formal Gate 2 remains in progress.

- ZIP64 review: the Android `ZipFile` accepts the constructed valid package. The first importer assertion exposed an incorrect `PACKAGE_CORRUPT` classification; the bounded parser now recognizes the ZIP64 locator and returns `UNSUPPORTED_ELEMENT` for this unsupported valid format. Targeted API36 red/green logs: `zip64-unsupported-red.log` and `zip64-unsupported-green.log`; green passed 1/1.

## Hybrid Android test automation — 2026-11-07

- Canonical `todo.txt` was reread in full; its SHA-256 is to be rechecked at closeout and the file remains unchanged.
- Current ADB discovery shows the authorized Infinix X6528B on both USB and Wireless ADB, plus API36 emulator `emulator-5554`. Use only wireless serial `adb-112353743N009882-srw2MF._adb-tls-connect._tcp`; the current mDNS endpoint is `192.168.18.96:44137`. Do not pair again or choose USB/emulator.
- OMP 18.12.6 documents project MCP config at `.omp/mcp.json`; its schema supports stdio command/args/env/cwd, but no per-tool allowlist.
- `qalvinahmad/android-mcp` is a relevant MIT, TypeScript, ADB-only server at commit `04f3bf02096e4e0a9809edf3a57c213a94cb1d8b`; it provides UI hierarchy, screenshot, launch, input, and logcat tools without a companion APK. Source also exposes installation, uninstallation, notifications, orientation, and recording tools; only the scoped FotoLapor UI/read operations are permitted for this task.
- Do not install NPM's package named `android-mcp`: registry metadata resolves to a different ISC/uiautomator2 project (`growvv/Android-Automation-MCP`), not the requested GitHub repository.
- Next: build the reviewed upstream source locally with scripts disabled during dependency installation, configure OMP with the official SDK ADB and exact wireless Infinix serial, validate tool discovery, then run the existing focused 20-photo DOCX→PDF instrumentation test and MCP-only UI/screenshot/logcat checks.
- PowerShell owns Gradle build, data-preserving APK updates, targeted instrumentation, and test/PDF evidence. Android MCP owns app launch, UI hierarchy, screenshots, and app-filtered logcat. Gate 2 stays IN_PROGRESS until actual current-build physical evidence and PDF visual review are recorded.
 
## Current continuation — Story 1.11 report/photo deletion safety

- Source of truth remains `todo.txt` (unchanged); Story 1.11 acceptance criteria are `_bmad-output/planning-artifacts/epics.md:440-455`, plus `todo.txt` report-editor line 400 and security/privacy lines 968-983.
- Story 1.10 artifacts are recorded and under the already-started targeted review. Do not close 1.10 or start dependent work until that review result is received and any substantive findings are resolved.
- Gate 2 remains `IN_PROGRESS`; this story is an independent product backlog item, not a substitute for Gate 2 criteria. Physical-device tests remain `DEFERRED — OWNER APPROVED`; use only API36 emulator.
- Story 1.11 implementation plan:
  1. Inspect actual report/photo persistence, PDF job lifecycle, UI confirmation patterns, and current tests.
  2. Add test-first coverage for deletion lifecycle, active-report/capture exclusion, app-owned versus external files, low-storage/retry safety, and Android backup/device-transfer exclusions.
  3. Implement report/photo delete confirmation and a durable, idempotent `DELETE_PENDING` cleanup lifecycle; preserve external source URIs and SAF-copied PDFs.
  4. Add explicit API31+ cloud/device-transfer exclusions and legacy backup exclusions while preserving `allowBackup=false`.
  5. Run focused JVM/instrumentation tests and API36 UI smoke; record exact evidence before updating BMAD status.
  6. After Story 1.11 is verified/reviewed, continue with the next dependency-ready story; do not call the application or Gate 2 complete.
- Technical constraints: cleanup may delete only paths rooted in FotoLapor-owned directories; never use low storage as a trigger to reclaim other files. FK `RESTRICT` requires child records removed before a report tombstone. Recovery must keep the tombstone until no owned files remain.
- Active follow-up: targeted Story1.10 review remains the transition gate; report/photo repositories, UI, export jobs, and instrumentation patterns have been inspected. Resolve remaining lifecycle/storage design before source edits.

## Immediate correction — Story 1.10 review findings

- The scoped reviewer completed in 15m40s: no P0, two P2. Do not close Story 1.10 yet.
- P2-A: a successful DocumentsUI result can be lost when activity recreation clears the in-memory `pendingDestination`; persist its job ID and reload the awaiting record before applying RESULT_OK/cancel.
- P2-B: actual deferred WorkManager latency was 224 seconds; the current 75-second picker runner and 120-second UI wait can reject healthy saves. Raise the bounded defaults/waits based on observed latency; retain strict emulator/API36 validation and nonzero exit checks.
- `picker-save-20261026-131852` is FAIL, not PASS. Passing evidence exists but some passing runs predate the current test metadata fields; rerun only cancel, save, and provider-failure with current sources.
- Story 1.11 is blocked to avoid edits overlapping destination code; Gate 2 remains `IN_PROGRESS`, physical-device testing remains `DEFERRED — OWNER APPROVED`.
- Current active work: write the regression test first, then implement result recovery, adjust test timeouts, and rerun the three focused scenarios. No Story1.10 review rerun is needed.
## Current task — post-audit decision alignment

- Source of truth: `todo.txt`; unchanged, SHA-256 verified as `EAD887E4974A138304887D742E9C2A05E613C6914DC350D896A9DDE8BBC2F344`.
- Scope: owner-approved Project/Report relationship delta, failure triage, Room v7→v8 proposal, and PDF unique-photo performance plan. No product implementation authorized in this phase.
- Deliverables are in `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/`: `POST_AUDIT_DECISIONS.md`, `REQUIREMENTS_DELTA.md`, `REGRESSION_FAILURE_TRIAGE.md`, `PROJECT_MIGRATION_PLAN.md`, `PDF_PERFORMANCE_PLAN.md`, `IMPLEMENTATION_GATE.md`.
- Historic API36 full regression remains FAIL (190 tests, 37 failures, 10 skipped); classified as 18 stale tests, 14 harness/environment, 5 unknown, 0 confirmed product regression. No full suite rerun.
- Formal BMAD Gate 0/1/2 state unchanged; Gate 2 remains IN_PROGRESS. Physical tests remain DEFERRED — OWNER APPROVED.
- Current stop condition: owner review/approval of `IMPLEMENTATION_GATE.md`; do not edit app code, database, tests or product UI before approval.
## Post-audit decision alignment — evidence packet

- Current source: Room `ReportDatabase` v7 has Report/Photo only; Report pins template ID/schema/revision/hash/name; Photo FK points to Report with `ON DELETE RESTRICT`; active Report ID is in DataStore. No Project entity/`projectId` exists.
- Owner-approved delta keeps Template global, Photo Report-owned, legacy Reports visible under `Laporan Sebelumnya`, archive non-destructive, and all local Project/Report/Photo/PDF volumes unlimited. The existing custom-template 3-slot limit and mandatory footer remain.
- Existing template editor has block controls but only a text list preview; catalog sample preview is separate. DOCX improvements remain deferred without weakening the existing compatibility requirements.
- Historical full API36 run: 190 tests, 37 failures, 10 skipped, 143 passed, Gradle exit 1. Triage split is 18 stale test/fixture/selector, 14 harness/environment, 5 unknown root cause, 0 confirmed product regressions. One historical template-limit test later passed in isolation; its original aggregate cause remains unknown.
- PDF evidence is not comparable: Story 1.9 product path (300 rows, four reused photos) produced 310,543,877 bytes / 65.3 s / 708,778 KiB sampled PSS; separate Gate 2 stress produced 2,037,803 bytes / 4.066 s / 280,871 KiB sampled PSS. Unique-photo product baseline and cause remain unknown.
- Migration proposal is Room v7→v8 with non-null Report.projectId and a tested table rebuild of reports/photos; preserve IDs, files, all fields, template pins, active report selection; use a visible non-archived legacy Project. No migration, backup or real app data was touched.
- Proposed PDF guardrails (48 MiB one-photo raster working set; 512 MiB sampled PSS on API36) are not approved NFRs and not test results. Keep current PdfDocument/LayoutPlan engine until unique-photo evidence.
- Six decision artifacts are under the established BMAD architecture `reviews/` folder. Evidence references use current source, Room schema history, prior test reports and official Room/SQLite/Android docs.
- No build, test, emulator, physical device, source code, database, template or BMAD gate was changed for this docs-only task.
## V2 G00/G01 audit outcome

- V1 `todo.txt` was read fully. The requested `todo-v2.md` is absent (targeted glob found only `todo.txt`; literal PowerShell check returned `False`), so exact V2 acceptance criteria and dependency order cannot be checked. No V2 checklist/status was invented.
- Git read-only baseline: branch `master`, HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`, mixed 27 staged / 36 unstaged / 58 untracked. Existing work preserved.
- OMP 18.12.6 lists project `bmad-build` and `bmad-help`; BMAD v6.12.4 Core+BMM manifest is configured for Codex. No BMAD build workflow ran; implementation gate is unapproved.
- Source confirms Room v7 contains Report/Photo only; report pins template revision/hash; photo ownership is Report FK `RESTRICT`; Project schema/route/story is absent. PRD remains draft and has no Project requirement; epics/sprint reflect V1 only.
- Council: REVISE / NOT AUTHORIZED. Project/Report/Template/Photo product rules are clear; empty-v7 migration behavior and proposed PDF guardrails remain unapproved. No implementation or migration.
- G00: baseline evidence partially gathered, but no precise V2 acceptance to check; current emulator API/boot response unavailable because `adb shell getprop` timed out after 30s. G01: not complete; V2 canonical source is absent, Project delta is not reconciled into canonical BMAD planning, and `IMPLEMENTATION_GATE.md` remains not approved.
- No app code, DB, test, template, build, install, or test state changed. Safe next action: obtain the exact `todo-v2.md` and owner decision on the existing implementation gate; then continue only the permitted G00/G01 work.
## V2 source-path correction and G00 work

- Owner supplied the canonical checklist at `C:\Users\jonatan\Downloads\todo-v2.md`; it is 800 lines and has been read completely. It is absent only from the repository root. Earlier notes saying the canonical roadmap was unavailable are superseded by this correction; keep them as historical observations.
- V2-G00 criteria are explicit: baseline, traceability, evidence manifest, UX mapping and Council review; documentation-only, followed by owner scope review. V2-G01 and later implementation do not gain automatic authorization.
- Current ADB transport is `device`, but `adb shell echo FOTOLAPOR_PREFLIGHT_OK` timed out at 15 seconds. No API/boot/screenshot/logcat or app run verified in this checkpoint.
- Added V2 baseline, manifest, traceability and Council-G00 artifacts in the established BMAD `reviews/` directory. No app source, tests, database, template or BMAD V1 gate status changed; the V2-G00 log is recorded as `COUNCIL REVIEW`, owner scope review pending.
- Next: owner scope review of G00. Do not start G01 before that documented transition or edit product code.

## Current goal — UI/UX Quality Recovery (owner-approved isolated implementation)

**Authority:** Follow the latest owner-provided current-vs-target storyboard at `docs/design-reference/OWNER_UI_REFERENCE.png` (copied from Downloads), the exact five-screen request, and `todo-v2.md`; retain `todo.txt` V1 acceptance. Local source/test/document work is authorized only in `C:\Users\jonatan\Documents\FotoLapor-overnight`. The older V2 planning status `NOT AUTHORIZED` is superseded for this safe isolated implementation by the owner’s overnight authorization; no Gate or owner visual sign-off is implicitly passed.

**Latest visual lock:** four primary destinations `Beranda | Proyek | Template | Pengaturan`; Camera is a contextual center action/FAB tied to a clearly identified active Report, not a fifth navigation destination. White + emerald + navy/dark slate, Indonesian labels, one consistent synthetic example (`Inspeksi Gudang`, Budi Santoso, 29 Oktober 2026, Gudang A, Palembang), dominant page preview, bounded block editing, actual persistence feedback.

| Phase | Status | Exit evidence |
|---|---|---|
| 1. Provenance/source audit | complete | TODO/handoff/design reference, isolated source, current evidence, dirty worktree and OMP rules reviewed. |
| 2. Design contract and gap audit | complete | `docs/UI_DESIGN_CONTRACT.md`, `docs/UI_AUDIT_BEFORE_AFTER.md`, and Council decision recorded. |
| 3. Focused implementation | complete for authorized template UI slice | Library/start/editor/preview/saved-template routes implemented in the isolated workspace; six focused API36 tests passed. |
| 4. Verification/handoff | complete for first focused slice | API36 editor accessibility tests passed at 130% and 200%; the one-photo Project → custom Template → Report → CameraX → preview → product PDF journey also passed (`test-results/ui-quality/pass-2/full-user-journey-verification.md`). PDF is sparse and visual parity/owner approval remain unverified. V1 Gate 2 remains IN_PROGRESS; this is not MVP completion. |

**Safety:** Work remains isolated in `C:\Users\jonatan\Documents\FotoLapor-overnight`; no destructive Git operations, data migration, physical-device tests, or gate promotion.

**Current unresolved items:** The core PDF route now succeeds after fixing default custom photo-flow mappings. The one-photo PDF remains sparse, and pixel-level preview/PDF parity is unverified. Template Library and visual output still need owner review. The single API36 emulator remains the only authorized test device.

## Latest owner flow target — 2026-10-29

- Reconciled the owner-provided full-flow boards and prompt with the current source, screenshots, `todo-v2.md`, `todo.txt`, and existing contracts.
- Current navigation is already four primary destinations (Beranda, Proyek, Template, Pengaturan) plus a separate camera action; older storyboard copy showing Reports as a fifth destination is stale.
- Current Project/Report, custom-template, CameraX, and PDF features have focused tests. The added continuous API36 journey verifies Project creation → custom template edit/save/reuse → Report fill → CameraX capture → report preview → actual product PDF; XML reports 1 test, 0 failures/errors/skips.
- Root cause found in that flow: uncapped custom photo placeholders could lack `ALL` mappings, leaving report photos unmapped and causing product PDF validation to fail. The factory now defaults each custom photo placeholder to `ALL`; regression tests cover editable round-trip and actual UI/export use. Preserve earlier failure logs.
- The source includes a Room v7→v8 migration and Project schema now; historical notes claiming v7/no Project describe an older baseline. V2-G02 remains unchecked and is not passed by the implementation's existence.
- At audit time, `adb devices -l` returned no connected device while `emulator -list-avds` returned only `FotoLapor_API36`. Start that one AVD for authorized emulator verification; do not access the physical phone.

## Current task — refresh complete flow image and update docs
- [x] Read relevant skills, current flow/update docs, prior visual evidence and latest E2E evidence.
- [x] Define the end-to-end product flow and explicit evidence/provenance labels.
- [x] Create a readable complete flow image using actual screenshots, distinguishing separate UI tests from continuous E2E.
- [x] Update `flow.md` and `update.md` with the image, current flow, caveats, and evidence links.
- [x] Verify the image opens and document links/claims match actual files.

## Current goal — FotoLapor V3 Template UX/Architecture (supersedes earlier task scopes)

**Authority:** Owner’s V3 prompt, existing `todo.txt` V1, `todo-v2.md`, current source and runtime evidence. Work only in isolated `C:\Users\jonatan\Documents\FotoLapor-overnight`; audit the main workspace read-only. Preserve all existing dirty/staged/untracked work; no destructive Git operations, user-data migrations, publishing, external uploads of private data, or owner visual-approval claims.

**Current phase:** V3 has bounded API36 custom-text-field and configurable-checklist UI→product-PDF slices verified. Continue source-driven implementation; Quick Builder/`Coba Isi`, full block authoring, photo/multi-page parity, and visual sign-off remain open. No user database migration, Gate promotion, physical-device access, or owner visual-approval claim.

| Phase | Status | Exit evidence |
|---|---|---|
| 0. Audit/research | complete for current V3 source/evidence snapshot | `CURRENT_STATE_AUDIT.md` and `OPEN_SOURCE_ADAPTATION_MATRIX.md` cite source, prior evidence, and six selected references; prior results are not retested by the docs. |
| 1. Product/UX specification | complete as implementable specification | Quick/Advanced Builder, `Coba Isi`, schema boundaries, interaction flow, and Council risks are documented. This is not owner visual approval. |
| 2. Architecture/safety POC | complete for isolated schema/form/layout/revision scope | ADR, synthetic POC, and migration safety plan exist; no user DB migration or rollout. |
| 3. Vertical slice/product | partial — text and configurable checklist slices verified | API36 custom text and checklist authoring → pinned Report values → product PDF; no `Coba Isi`, photo-inclusive V3 report fixture, multipage V3 parity, or restart test for the checklist flow. |
| 4. Verification/delivery | in progress | `PREVIEW_PDF_PARITY.md`, `FULL_E2E_VERIFICATION.md`, `TEST_TRACEABILITY_MATRIX.md`, and `NEXT_SAFE_ACTION.md` record evidence/limits; visual approval and full V3 acceptance remain incomplete. |

**Latest verified artifacts:** `test-results/v3/checklist-builder-e2e-20261030/` and `test-results/v3/dynamic-field-export-20261030/device-output-pass/`. Checklist instrumentation 1/1 passed on `emulator-5554`; focused compiler/codec JVM tests passed. The synthetic checklist PDF is one page, no-photo, sparse; owner visual approval, preview/PDF parity, multi-page/photo flow, and V3 MVP remain NOT VERIFIED. `NEXT_SAFE_ACTION.md` records the authorized next tasks.

## V3 execution notes
- Preserve all previously completed task history above; this section is the active goal and supersedes their scope/status only for current execution.
### V3 milestone — configurable checklist field to product PDF — 2026-10-30

- API36 `ReportHomeInstrumentedTest.customFieldBuilderOffersChecklistTypeAndConfigurableOptions` passed 1/1 on `FotoLapor_API36` / `emulator-5554`; focused JVM compiler and value-codec tests passed.
- The test configures stable option IDs/labels, saves a template revision, creates a Report pinned to that revision, selects checklist values, verifies persistence, opens the report preview, and exports through the existing product WorkManager/PDF path. `PdfRenderer` opens the real output and the mandatory footer check passes.
- Evidence: `test-results/v3/checklist-builder-e2e-20261030/`; PDF SHA-256 `0BAFB1F7C1511D3DED21B83DBACE4C5F52E7188B4CDF6C1E0E582A02940898C6`.
- Product fixes: checklist display now uses user-facing labels in template option order while preserving canonical IDs in the frozen snapshot; the Report header no longer obscures the preview action. Existing historical failure evidence remains retained.
- Not established: photos, multi-page output, checklist-flow restart, visual parity, professional-quality layout, `Coba Isi`, Quick Builder, physical testing, Gate 2 or full V3.

- Next implementation: prove the missing Quick Builder / `Coba Isi` route with a no-persistence sandbox test, reusing existing template schema and Report field controls. Audit existing Photo List/Grid/Table authoring and export before changing those paths.
## Active continuation — V3 repeatable report rows

- [x] Preserve the verified Before/After photo-category slice and evidence; do not rerun it without regression cause.
- [x] Audit the existing form schema, Room value codec, custom TABLE editor, report-fill UI, shared LayoutPlan, and PDF path. Finding: `TABLE` currently authors static label/value or fixture rows; Report values support only scalar text/number/date/choice/checklist/boolean. There is no user-entered repeatable-row field path.
- [x] Add a bounded repeatable-row field without a Room migration or PDF-engine replacement. Use the existing versioned TemplateDocument field/options serialization, report-scoped `valueJson`, existing report form, pinned template revision, and LayoutPlan table rendering where compatible.
- [x] Test-first: codec validation/round-trip and compiler table expansion; verify red before implementation.
- [x] Integrate builder authoring → Report row input/edit → preview → actual product PDF → reopen value; verify footer and existing data/photo invariants on API36.
- [x] Save evidence and update V3 traceability, execution state, and safe next action; keep Gate 2/V3 visual approval/physical verification unchanged.
## V3 Quick Builder named-photo-area PDF extension — API36

- [x] Extend the named-area flow to a settled Report preview and actual product WorkManager PDF, asserting the selected area heading and category/source-category association.
- [x] Verify rendered PDF page count/footer and unchanged source photo bytes; preserve PDF, raster, preview, PDF-ready screenshot, XML, runner output and logcat.
- [x] Diagnose the first export timeout; fill the optional location field and wait for pointer-load/export-enabled state rather than accepting a warning the fixture should have avoided.
- [x] Refresh the named-area PDF evidence with a warehouse-matching local image fixture after checking the existing asset and attribution.
- [x] Historical next-action for P0 field integration; superseded by the API36 P0 field matrix evidence recorded below.

## V3 P0 dynamic field matrix evidence — API36 — 2026-10-31

- [x] Extend Report-form/persistence/preview/product-PDF verification to LONG_TEXT, DATE and BOOLEAN without changing Room or the PDF engine.
- [x] Give the Boolean input a stable field-specific semantics/test target; reproduce ambiguous toggle matching before correcting the focused instrumentation.
- [x] Run `quickBuilderLongTextDateAndBooleanReachTheProductPdf` on API36 and inspect actual PDF/raster/footer and settled UI screenshots.
- [x] Preserve red/failed diagnostics and document the exact command, XML, output hashes, scope and non-claims in `test-results/v3/p0-field-matrix-20261031/`.
- [x] Update V3 traceability, implementation plan, next safe action, execution state, progress and findings; keep V1 Gate 2 and physical-device state unchanged.
- [x] Audit remaining P1 field support and immutable TemplateDocument schema-version compatibility; choose one bounded implementation slice after the audit.
## V3 P1 multiple-choice schema-9 vertical slice — API36 — 2026-10-31

- [x] Add red codec, schema-validation, compiler/store compatibility and API36 user-flow tests before implementation; preserve expected-red logs.
- [x] Add `MULTIPLE_CHOICE` to Quick/Advanced Builder, immutable schema-9 TemplateDocument persistence, Report controls, report-scoped value codec, sandbox/sample preview, and product-layout path.
- [x] Verify four focused JVM tests pass and schema-8 stored template remains readable.
- [x] Verify API36 `quickBuilderMultipleChoiceReachesTheProductPdf` passes; inspect actual PDF/raster/footer and save screenshot/log/XML evidence.
- [x] Record limited result, failures/diagnostics, and boundaries without changing V1 Gate 2, V1 requirements, physical-test status, or Room schema.
- [x] Audit whether `STRUCTURED_OBSERVATION` is already covered by existing bounded primitives; do not invent an unspecified field/data contract.
## Next eligible verification — schema-9 pinned Report after process restart

- [x] Add a host-orchestrated isolated-fixture API36 test for a multiple-choice revision and Report values across a target-process stop/reopen; evidence: `test-results/v3/schema9-restart-5a2a9f677d7e456a8261fd0b7992511a/`.
- [ ] Confirm a failing test detects missing/corrupt revision or values; intentionally not run because altering fixture values would add no product proof beyond exact persisted definition/hash/value assertions. No production defect was reproduced, so no production code changed.
- [x] Run seed → force-stop → verify on API36, inspect Report state/screenshots, and update findings/checkpoints without changing gates.

## Restart verification errors and recovery

- First run: seed instrumentation passed; host evidence pull was successful but PowerShell treated ADB's stderr progress summary as a terminating error. Switched the helper to `Start-Process` with separate stdout/stderr capture.
- Second run: seed passed; target and instrumentation processes were force-stopped; DB and pinned TemplateDocument revision assertions passed; Compose UI timed out on a detail field text that had not been scrolled into view. No crash/fatal match was found in captured logcat. Added explicit lazy-list scrolling; retest pending.
- Generic Gradle XML/UTP output was confirmed stale (previous test timestamp) and removed from the run bundle. The actual failed host-instrumentation output remains in `verify-instrumentation.txt`.

- Attempt 3: dynamic multiple-choice Report A summary was found after restart; the next assertion failed because `project-detail-title` was offscreen after Back. Added an explicit scroll to that item; pending retest. This is test-navigation state, not reproduced product data loss.

## V2-07-08 CameraX multi-Report process-restart test — API36

- [x] Diagnose initial instrumentation termination from logcat: test `@After` revoked CAMERA inside the instrumented target process; Android killed that process before the runner could report completion.
- [x] Move permission setup/restoration to the host script and stop revoking within the test process. Host records initial state, pre-grants on emulator, force-stops app/test, then restores the original denied state after instrumentation.
- [x] Update stale test setup to create a token-scoped Project and persist two Reports through the current UI before capture.
- [x] Verify CameraX captures remain associated with the selected Reports through switching and host-forced target-process stop/reopen. Final API36 result: capture `OK (1 test)` + verify `OK (1 test)`; exact evidence is indexed in `test-results/v3/camera-report-restart-e0a66d70cab443a79f901c3c94a7342a/README.md`.
- Attempt `44f6c70ceb72448a8bb1e945968d14dd`: instrumentation process was killed by in-test permission revoke; evidence preserved.
- Attempt `a490d66763124a90a11f6a9196af92d1`: old `pm check-permission` invocation unsupported; switched to `dumpsys package`. Subsequent old `Buat laporan` selector showed the test did not create a Project-backed Report.
- Attempt `d6d6da4534b7413a9425375bd75e22f9`: project-backed Reports and two CameraX frames were captured; stale camera-back text selector failed. Current UI exposes `camera-back`.
- Attempt `e571972ce79048bf9c8527d86bee5dc2`: current camera path reached an active-report visibility timeout; test now explicitly navigates Home before opening Camera.
- Evidence folders are token-scoped under `test-results/v3/camera-report-restart-*`; do not infer product failure from test-selector errors.
- Final run `e0a66d70cab443a79f901c3c94a7342a`: two Project-backed Reports, CameraX captures A=2/B=1, source SHA/size/derivative and report IDs matched before/after process restart; synthetic fixture cleaned; CAMERA restored denied; fatal-app scan empty. Earlier c9 system_server watchdog and LazyColumn/test-selector failures are retained and described in `findings.md`. No product camera code changed; V1 Gate 2 remains IN_PROGRESS.

## Room migration chain and rollback follow-up

- [x] Reuse the pinned API36 emulator runner and verify populated Room v1–v7 fixtures reach v9.
- [x] Diagnose failed rollback harness assumptions; replace the malformed v7→v9 test setup with a valid v8→v9 failure injection and run rollback/retry on a disposable database.
- [x] Preserve failed attempts and link the technical diagnosis and successful output in the evidence README.
- [x] Update migration plan, traceability, execution state, status, and TODO evidence without marking any gate PASS.
- [ ] No further product change is currently eligible from this lane; defer to owner/dependency gates and continue only independent authorized work.
## Active goal — FotoLapor V3 completion

- Work only in isolated `FotoLapor-overnight`; preserve the existing mixed staged/unstaged/untracked tree and do not access the physical handset.
- Source requirements: `todo.txt`, `todo-v2.md`, owner V3 prompt, current BMAD artifacts and evidence. No gate is implicitly passed.
- Current evidence: populated Room v1–v7→v9 fixture chain and a separate v8→v9 rollback/retry probe passed on API36; the latter mirrors DDL and does not inject into the private production migration. Quick Builder, `Coba Isi`, typed fields, named photo categories, CameraX, revisions and the existing PDF path have bounded historical API36 evidence.
- Current gaps: V3 end-to-end PDF with several photos/pages and actual preview/PDF parity, professional PDF visual owner approval, complete Builder behaviors, whole-V3 E2E, formal V1 Gate 2, usability study and physical-device/release checks.
- Current authorized product slice selected: accessible Quick Builder custom-field ordering, keeping stable field IDs and validating ordering through a persisted immutable revision. This is a bounded additive V3 behavior; it does not close V2 gates or change any owner decision.
- Current environment: API36 emulator `emulator-5554` booted (`sys.boot_completed=1`, SDK 36). Git HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`; mixed worktree is dirty and must remain untouched except targeted source/test additions.

## Watermark tipografi transparan

- [x] Petakan renderer, pengaturan per laporan, pratinjau, PDF, dan foto tersegel.
- [x] Ganti panel gelap dengan teks tebal tembus pandang; simpan pilihan opasitas dan posisi per laporan.
- [x] Buktikan transparansi piksel dan perubahan posisi pada emulator; periksa pengaturan dan ekspor.
- RED API36: renderer lama gagal pada batas alfa piksel karena panel gelap.
- GREEN API36: empat pemeriksaan render/kamera dan satu pemeriksaan simpan/buka ulang pengaturan lulus.

## FigCraft Template Studio → Android

- [x] Compare both prototype routes, editor, try/check/save states, and photo rules against the existing Kotlin implementation.
- [x] Extend the existing template store/editor/rendering path and wire the Android entry, without a second template format.
- [x] Verify both routes and leave the emulator open at the implemented surface.
- Red: fixed a test selector that expected the FAB inside the scrolling list; the corrected API36 test reached the start page and failed on the missing `start-template-ready` node.
- Green: 63 targeted JVM tests; Studio preset/blank UI, canvas UI, typography PDF and full CameraX-to-PDF Android scenarios passed. Final APK and Studio screen opened on API36.

## Audit dan redesign Template Builder

- [x] Audit builder, renderer, persistensi, revisi lama, dan alur kamera sampai PDF; catat perbedaan antara kode dan pengalaman yang dilaporkan.
- [x] Integrasi galeri, editor dan preview; pengaturan komponen; penyimpanan dan pemulihan draf lokal.
- [x] Verifikasi Progres Proyek di API36: tiga foto uji dengan caption, 24 baris lintas halaman, header tabel berulang, dan PDF yang bisa dibuka.
- Delapan desain bawaan lulus round-trip melalui editor dan penyimpanan revisi. Tes JVM terfokus dan lima skenario integrasi Android lulus untuk build akhir, termasuk drag/undo, halaman manual versus overflow, pemulihan draf, dan ekspor PDF. Bukti tampilan: `test-results/template-builder-redesign-api36/`.
- APK debug terpasang dan dibuka di emulator API36. Tidak ada deployment produksi; alur kamera tidak diubah oleh redesign ini.
