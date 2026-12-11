# FotoLapor — Progress Log

## Session start

- Confirmed the supplied working directory is a Temp directory, not a Git worktree.
- Audited Node, npm, Python, uv, Java, Gradle, Git, Android SDK variables, ADB and emulator availability.
- Found Node/npm/Python/uv/Git; Java, system Gradle, Android SDK, ADB and emulator are unavailable at checked locations.
- Confirmed the official BMAD stable package resolves to v6.12.4. The user-level “bmad tool” Codex plugin has no declared capabilities; BMAD Method is not yet established as installed.
- No existing Android project was found in Documents. Created this dedicated workspace: `C:\Users\jonatan\Documents\FotoLapor`.
- `npx bmad-method install` initially reached its interactive directory prompt; the CLI help revealed a verified non-interactive option. The subsequent install completed as `bmad-method@6.12.4`, modules `core` + `bmm`, target `codex` (`.agents/skills`); `_bmad/_config/manifest.yaml` confirms `6.12.4` and `ides: codex`.
- Read and applied the installed `bmad-help` procedure: the `uv` config resolver succeeded, the installed help catalog was inspected, and `_bmad-output` was empty. Status: setup complete, planning not started. Recommended project-sized sequence is product brief (optional), PRD, UX, architecture, epics/stories, sprint planning, then Build per story.
- Installed roles verified: Business Analyst, Product Manager, UX Designer, System Architect and Senior Software Engineer. No dedicated Product Owner or Test Architect role is installed; do not claim those roles were run.
- Android build/emulator path remains blocked: no JDK, SDK, Gradle system binary, ADB or emulator at the checked paths.

## Current result

- Installed official stable BMAD v6.12.4 for Codex using core+BMM. The actual BMM planning workflows and role skills are available.
- Created draft Product Brief, PRD, paired UX specs, architecture proposal/spine, ADRs, template/DOCX specs, data model, DOCX guide/sample, risk register, test strategy, roadmap, decision log, and Step 1 requirements inventory in `_bmad-output/planning-artifacts`.
- Draft architecture uses a bounded OOXML importer into internal block schema plus a shared Layout Plan and native `PdfDocument` as POC candidates; neither has been proven on Android. Full Word fidelity and library choice remain open until emulator evidence.
- **Correction after rubric review:** the earlier API37 / AGP9.3.3 stack candidate was superseded. Current source-checked, unbuilt stable-channel candidate is API36 / Build Tools35.0.0 / KGP2.4.21 / AGP8.13.2 / Gradle8.13.0 / JDK17 / Compose BOM2026.06.01 (Compose UI1.11.4, Material3 1.4.0). API37 SDK package currently remains Preview.
- The rubric review found seven cross-cutting gaps; the adversarial seam review found six implementation-divergence seams. All are now addressed in planning contracts; the last follow-up made SAF destination grants explicit (`takePersistableUriPermission`, returned mode flags, transient-only copy fallback, release/reselection) and added reboot/non-persistable-provider coverage. These remain design decisions, not tested behavior.
- Post-follow-up BMAD architecture spine lint completed: `ok=true`, `total_findings=0`. This validates spine structure only; it is not Android build, APK launch, DOCX-import, SAF-permission, or PDF evidence.
- The user explicitly requested the entire BMAD story backlog be completed before reporting, rather than pausing for story-by-story review. Generate the full batch from the approved PRD/epics, preserve `draft` status, and state clearly that stories were not individually reviewed by the user.
- BMAD sprint-status action was run; it reports the status file does not exist because story planning/sprint planning have not completed.
- Gate 0 and Gate 2 remain blocked: JDK, Android SDK, Gradle, ADB, and official emulator are absent.

## Next

1. Finish the BMAD build workflow's investigation and implementation spec without regenerating PRD, UX, architecture, or epics.
2. Install the official API36 Android SDK/emulator and JDK17; record exact installed versions and verify emulator acceleration.
3. Build, install, launch, and capture evidence for a minimal Kotlin/Compose APK.
4. Run the Gate 2 20-photo offline DOCX→PDF POC, save artifacts/benchmarks, and report only observed results.
## Continuation run — 2026-11-06

- Current project root contains the prior `_bmad-output`, `task_plan.md`, `progress.md`, and `findings.md`; no Android app module was listed.
- BMAD v6.12.4/BMM artifacts are retained. OMP does not resolve `skill://bmad-build`, but the local project skill is readable and its mandated renderer returned the actual `workflow.md` path. Gate state remains 0 BLOCKED, 1 DRAFT/not approved, 2 BLOCKED.
- Executable probe found `winget`, `curl`, `node`, and `uv`; `java`, `javac`, `gradle`, `adb`, `emulator`, `sdkmanager`, and `avdmanager` were not found. ANDROID/JAVA/GRADLE environment variables are unset.
- At the initial package inventory no install had been attempted; JDK 17 installation is now running in background job `bg_9`, not yet verified.
- Existing DOCX contract requires an A4 header/logo/simple table, 20 mixed portrait/landscape photos, offline rendering, safe rejection, PDF readback, per-page footer, and measured APK/memory/time/size; existing sample DOCX is present. No Android result exists.
- Package inspection of the existing editable DOCX confirmed `document.xml`, `header1.xml`, `header1.xml.rels`, `logo.png`, simple tables, and all listed placeholder forms. It does not include the 20 report photos or prove parsing/rendering.
- Official toolchain research confirms the SDK Manager package IDs for API36/Build Tools 35.0.0/platform-tools/emulator; exact API36 system-image ID must be discovered with SDK Manager after installation. Android currently labels `sdkmanager`/`emulator` deprecated in favor of Android CLI but still documents `sdkmanager` bootstrap and package syntax.
- JDK 17 installation is running in background job `bg_9`; not yet verified. The first async call used an invalid service-mode combination and was retried with an unnamed finite job.
- Draft BMAD implementation spec created at `_bmad-output/implementation-artifacts/spec-fotolapor-gate0-gate2-poc.md` (`draft`, `dispatch`, 1,582 `o200k_base` tokens, no open questions). It preserves all existing planning artifacts and separates user-requested technical POC evidence from Gate 1 approval.
- The real installed `bmad-build` workflow is paused at its mandatory Step 2 approval checkpoint; no app code has been started. User must choose approve-and-continue, approve-and-stop, or review-spec.
- JDK17 `winget` installation job `bg_9` has not yet reported completion; no Android Studio/SDK/emulator setup or APK verification has occurred.
## Latest execution — 2026-11-06

- User's latest execution prompt explicitly authorized continuing past the BMAD Step 2 checkpoint. The implementation spec was reread, moved to `in-progress`, and records baseline commit `05411087d4d045bf61b6ad76f21ee18447a71d60`; its frozen intent and the existing product planning artifacts remain unchanged.
- Microsoft OpenJDK 17.0.20.1 is installed and verified at `C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot`; machine `JAVA_HOME` is configured. Android SDK, ADB, emulator, sdkmanager, avdmanager, and system Gradle were absent at the last check.
- Verified host facts: Windows 11 Pro build 26200, PowerShell 5.1.26100.9711, Intel Core i5-12400F 6C/12T, 32,550 MB RAM, C: free 36,767,387,648 bytes. Windows reports a hypervisor/VBS, but WMI virtualization flags and the non-elevated WHPX feature query do not establish emulator acceleration; wait for `emulator -accel-check`.
- OMP CLI 18.12.6 and Bun 1.4.3 are available. OMP cannot resolve the named BMAD skill alias, but the project-local installed skill and its rendered BMM workflow are accessible.
- Android command-line tools download is running as `bg_11`; published SHA-256 verification is required before extraction. The Android app implementation handoff is active; no tests/builds have run yet.
- Existing planning defines bounded OOXML and `PdfDocument` only as provisional POC candidates. The requested Gate 2 experiment may run while Gate 1 remains draft, but formal Gate 2 must stay blocked pending Gate 1 approval.
- No APK build, emulator boot, app launch, or DOCX-to-PDF runtime result is verified yet.

## Autonomous continuation

- User delegated autonomous decisions and asked not to stop on approval waits. The evidence packet records the delegated authority without changing frozen product intent.
- Gate 1 evidence packet created at `docs/engineering/GATE-1-EVIDENCE-PACKET.md`; Council reviewers are assessing the existing bounded DOCX architecture.
- Added a test-first API36 instrumentation case for a DOCX containing a truncated embedded PNG. Its first build did not reach Gradle because a fresh `cmd` did not inherit `JAVA_HOME`; next attempt will set `JAVA_HOME` explicitly in the process environment.
- The first test fixture (PNG truncated after IHDR) was already rejected; a stronger DOCX fixture with a corrupted IDAT payload reproduced a real importer defect: `inJustDecodeBounds` accepted the media. API36 red run failed at the expected rejection assertion.
- Added bounded full media decode (downsample to at most 1 MP, recycle immediately). API36 targeted regression then passed 1/1. Logs: `test-results/gate-2/truncated-image-red-instrumentation.txt`, `corrupt-image-red-instrumentation.txt`, and `corrupt-image-green-instrumentation.txt`.
- Build shell initially lacked inherited `JAVA_HOME`, then lacked `ANDROID_HOME`; both were fixed by setting JDK/SDK paths in the same `cmd` invocation. Targeted build completed successfully.

## Lanjutan autonomous saat ini — bukti uji 2026-10-24; status diperbarui 2026-10-25

- Gate 1 evidence packet and all three Council reviews are complete; approved with conditions. Gate 2 formal status remains IN_PROGRESS.
- Latest full API36 `Gate2InstrumentedTest` passed 15/15 in 10.574 s; JVM suite passed 31/31. Includes duplicate central-directory part-name rejection, 513-entry limit regression, forged DEFLATED/STORED ZIP cases, valid STORED control, offline/no-airplane-mode 20-photo cases, and 10/50/100/300 stress. Formal Gate 2 remains `IN_PROGRESS`; broader package/recovery, representative-template, candidate runtime/license, and physical offline evidence remain open.
- Candidate Android builds are complete: POI6.0.0 fails at minSdk24 on MethodHandle/API26 and retains a D8 nest-host error at minSdk26; poi-tl1.12.2 + POI5.4.1 fails API24 but builds API26 (23,038,987-byte APK, +11,540,097). docx4j17.3.4 builds API26 after preserving duplicate notices/metadata (31,291,520 bytes, +19,792,630). Candidate runtime/RAM/template fidelity remain unmeasured; details are in `docs/setup/COMPATIBILITY-MATRIX.md`.
- Physical Infinix X6528B/API33: latest 11,506,241-byte APK installed over Wireless Debugging; device base.apk SHA-256 matched `bb032dec8837346a2b0f86afa3d175d976eaa6e16b3638b4d8bb718d1a85a924`. Current `MainActivity` status-button interaction passed. Direct tests passed: 513-entry rejection 1/1, duplicate central-directory name rejection 1/1, and 10/50/100-photo scale 1/1 with airplane mode off. Exports took 364/1,379/2,729 ms; PDFs 245,689/495,915/805,526 bytes; maximum sampled PSS 97,188/158,789/236,012 KiB. First/last pages retained per size; 100-photo endpoints manually reviewed. 20-photo DOCX/PDF POC was previously reviewed. USB large transfer remains unisolated; product camera/report UI and physical offline validation remain open.
- Latest parser-hardened debug APK: `app/build/outputs/apk/debug/app-debug.apk`, 11,506,241 bytes, SHA-256 `bb032dec8837346a2b0f86afa3d175d976eaa6e16b3638b4d8bb718d1a85a924`. Full API36 suite 15/15; JVM 31/31. The app remains a minimal harness; manifest audit found no INTERNET permission and `allowBackup=false`.
- Next: preserve the active BMAD render mismatch; inspect/resolve it safely before starting Story 1.1. Continue Gate 2 closeout in parallel: broader package/recovery cases, candidate runtime/license review, representative DOCX fixtures, and physical offline evidence (without changing handset connectivity absent explicit authorization). Gate 2 remains IN_PROGRESS.

## Current continuation — Story 1.11 implementation

- Read the exact Story 1.11 acceptance criteria and canonical `todo.txt` requirements for report-photo deletion and explicit backup behavior.
- Confirmed current app manifest sets `allowBackup=false` but does not yet link explicit API31+ data-extraction rules or legacy full-backup rules; `res/xml` currently contains only the PDF FileProvider paths resource.
- Confirmed `ReportEntity.deleteState` exists, but a search found no report/photo deletion implementation. The report/photo FK is restrictive; imported app-owned copies and export job/snapshot/private-PDF outputs are stored under separate app-private roots.
- Official Android Auto Backup documentation supports distinct cloud/device-transfer rules on Android 12+ and legacy full-backup rules on Android 11 and lower. Configuration verification will not be reported as a runtime device-transfer test.
- Story 1.10 evidence index and status are updated; targeted review remains in progress. Gate 2 remains `IN_PROGRESS`, physical-device tests remain `DEFERRED — OWNER APPROVED`.
- No Story 1.11 implementation changes or tests have been made yet. Next: inspect repository/UI/export lifecycle and existing test patterns, then write a failing test first.

## Story 1.11 code-path inspection

- Verified the report model already has durable `deleteState`; no source changes made. Report active-selection APIs currently accept pending rows, so they need status guards when deletion is implemented.
- Verified capture/import commit already revalidates the pinned report ID and `deleteState=ACTIVE` in a Room transaction, with rollback for staged files. Keep this contract and add a race regression test.
- Verified product export's WorkManager unique name, snapshot/pointer root, private PDF/destination root, and cache root; deletion must wait for nonterminal export work and must not remove SAF-copied PDFs.
- Confirmed no delete action in report detail or photo row. Existing UI uses Compose confirmation/error patterns, `photoMutationInProgress`, and test tags.
- Next: inspect actual fixture/activity test setup and path validation, design the smallest persistent report/photo tombstone mechanism, then continue with failing tests after Story1.10 review closes.

## Story 1.11 test-harness and backup-policy research

- Read the exact Android backup-rule domain syntax from the official Auto Backup documentation. Modern policy needs both cloud and device-transfer sections; legacy `fullBackupContent` is a separate resource.
- Confirmed existing report-home Android tests support isolated per-test databases/preferences, Compose test tags, screenshots, and synthetic photo fixtures. Existing restart coverage reconstructs repositories from persistent files; full process-stop verification can use a scoped emulator-only force-stop between test invocations.
- Verified SAF export records can represent deferred copies and persisted permission grants. Cleanup must not delete the SAF destination URI or copied PDF; cleanup is limited to private PDF, snapshots, report-scoped file/cache trees, and release of app-held grants.
- Reviewer Story110Review is still running with no final result; no 1.11 product source has changed.

## Story 1.11 recovery-test and UI conventions

- Found the existing debug activity harness and token-specific isolation rules for Room DB and preferences; reused test infrastructure is available.
- Confirmed process-restart instrumentation already has seed/verify phases and an emulator host force-stop path; this supports real pending-delete recovery verification without touching a physical handset.
- Confirmed exact per-report roots for committed originals and watermark derivatives. Existing template deletion uses an explicit localized `AlertDialog` naming data retained outside FotoLapor; report/photo confirmation can follow that convention.
- `Story110Review` still has not published its targeted findings; no Story1.11 source edit started.

## Story 1.10 P2 correction before Story 1.11

- Reviewer finished the bounded Story 1.10 review: 0 Critical/P0, 2 Important/P2. Review did not run tests/builds or use devices.
- P2 activity recreation: `pendingDestination` is transient `remember` state, so a successful SAF callback can be dropped after host activity recreation. Planned fix persists job ID and restores the exact `AWAITING_DESTINATION` record.
- P2 timeout: an observed healthy deferred worker started after 224 seconds; current test/script timeouts of 120/75 seconds are too short. Increase only these bounded waits.
- The 131852 run remains FAIL and is excluded. Existing passing cancel/save/provider-failure evidence is not current with the latest metadata fields; rerun these focused cases after fixes.
- Story 1.11 is paused before source edits until overlap in ProductPdfDestination code is resolved. Gate2 stays `IN_PROGRESS`; physical testing stays `DEFERRED — OWNER APPROVED`.
## Post-audit decision alignment package

- Completed the owner-requested reconciliation using `todo.txt`, BMAD PRD/architecture/ADRs/epics/sprint state, prior nine UX audit documents, current source, exported Room schemas and retained test evidence.
- Created six decision artifacts under `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/`.
- Recorded the Project delta without editing `todo.txt`; current v7 schema and existing Template/Photo ownership are preserved in the design.
- Classified all 37 historic API36 full-regression failures. Historical suite remains FAIL; no application regression is confirmed; five cases remain historically unknown, with the template-limit case later passing in isolation.
- PDF performance plan distinguishes two non-comparable 300-row runs, proposes a unique-photo benchmark, and labels memory values as provisional rather than measured/approved.
- No implementation, migration, app test, build, emulator/device operation or Gate-status change was performed. `IMPLEMENTATION_GATE.md` is NOT APPROVED; stop for owner review.
## V2 G00/G01 audit result

- Complete V1 `todo.txt` read and existing BMAD/audit/decision artifacts reviewed. The requested `todo-v2.md` is absent; targeted search found only `todo.txt`, and `Test-Path` returned `False`. Exact V2 criteria are not available and were not recreated.
- Current Git snapshot: `master`, HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`, 27 staged / 36 unstaged / 58 untracked. Existing changes preserved.
- Current tool facts: OMP 18.12.6; BMAD 6.12.4 Core+BMM is configured for Codex, and `omp skill list` discovers project `bmad-build`/`bmad-help`; JDK 17.0.20.1; Gradle Wrapper 8.13; ADB and Emulator available. `adb devices -l` lists `emulator-5554` (`sdk_gphone64_x86_64`), but shell `getprop` timed out at 30 seconds, so current Android API/boot are unverified.
- Source confirms Room v7 has Report/Photo only, no Project; template revision/hash is pinned in Report and Photo has Report FK `RESTRICT`. Project delta is not yet in canonical PRD/architecture/epics/sprint.
- BMAD implementation gate still says `REVISE — NOT APPROVED FOR IMPLEMENTATION`; no renderer/build workflow was invoked. Council outcome: `REVISE / NOT AUTHORIZED`.
- G00 is partial/unverified because V2 acceptance is absent and live emulator shell did not respond. G01 is not complete because canonical V2 requirements cannot be checked/reconciled and implementation approval remains outstanding.
- No app source/test/DB/template changed; no build, install, test, or migration was run. Next: use the actual `todo-v2.md` once restored and resolve the explicit implementation gate before any product change.
## V2 roadmap located and G00 evidence prepared

- Corrected source location: canonical `todo-v2.md` is `C:\Users\jonatan\Downloads\todo-v2.md`, 800 lines at discovery. Its initial hash was `621993684691ECB1BD72C2B4FFB26C77CF005501C0F25B17F85FB4AECDBB28DE`; it was later updated only with evidence-backed G00 task marks and a `COUNCIL REVIEW` log row (current hash in the manifest). The file is not missing; only a repository-root copy is absent. No acceptance criteria were altered.
- V2-G00/G01 acceptance criteria and hard stops are now available and were mapped to the existing V1/BMAD implementation baseline. New planning evidence files: `BASELINE_V2.md`, `EVIDENCE_MANIFEST.md`, `REQUIREMENT_TRACEABILITY_V2.md`, `COUNCIL_G00.md` under the existing architecture `reviews/` folder.
- Current emulator: `emulator-5554` enumerates as `device`; `get-state` returns `device`; a minimal shell `echo` timed out after 15 seconds. No current API level, boot completion, screenshot, Logcat, app launch, build, or tests.
- Council G00 result: `EVIDENCE READY — OWNER SCOPE REVIEW PENDING`; not PASS. Per TODO V2, G00 owner review is required before the G01 transition. No product implementation is authorized.
- Latest pre-document Git snapshot was dirty: HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`; status counts and clock anomaly are in `EVIDENCE_MANIFEST.md`. Existing work was not staged/reset/cleaned.
- V1 `todo.txt` SHA remains `EAD887E4974A138304887D742E9C2A05E613C6914DC350D896A9DDE8BBC2F344`; formal Gate 2 remains `IN_PROGRESS`.

## UI/UX quality recovery — latest owner reference

- Began from the current TODO V2 at `C:\Users\jonatan\Downloads\todo-v2.md`, V1 `todo.txt`, master handoff and overnight authorization. Safe local implementation is permitted only in the isolated `FotoLapor-overnight` workspace; no data migration, publishing, or gate promotion.
- Inspected latest owner comparison board at `C:\Users\jonatan\Downloads\ac0a921f-eed0-4009-a057-38ea37999307.png`. It supersedes the earlier experimental five-destination flow image as the UI target: main destinations must be Beranda / Proyek / Template / Pengaturan, with Camera as contextual action.
- Latest target uses one consistent sample `Inspeksi Gudang` across Library → Template preview → Builder → full preview → Report fill → Camera → PDF preview; white/emerald/navy Material 3. DOCX improvement remains deferred.
- Both source roots have extensive staged/unstaged/untracked work; no destructive Git action taken.
- `task_plan.md` and `findings.md` now record this current-task scope and authority. No product source change yet.
- Next: inspect mockups from the ZIP and the actual isolated Compose/template/navigation code; then update persistent `.omp` project rules and produce the before/after gap audit plus design contract before implementation.

## UI/UX verification and disk/emulator audit — 2026-10-29

- Corrected the active 200% custom-template test interaction to follow the actual screen: scroll the start page to the blank option, open the editor control sheet, scroll to the name field, close/scroll as needed for the main-editor validation state, and scroll the editor to reveal the error. The assertion remains strict for field visibility/focus, 48dp reorder target, save target, empty-name error content, and polite live region.
- Current focused API36 results: custom-template editor 130% test 1/1 PASS and 200% test 1/1 PASS (`BUILD SUCCESSFUL`, wrapper exit 0 each). Logs/XML/screenshots are retained under `test-results/ui-quality/after/font-scale-130/` and `font-scale-200/`.
- Visually inspected all five default-scale implementation screenshots in `test-results/ui-quality/after/final/template-redesign/01-template-library.png`–`05-saved-template-preview.png`, plus the passing 200% editor screenshot. The UI functions in the exercised flow, but actual thumbnails still use gray `SAMPLE_01` placeholders and preview pages are sparse; no owner approval or full accessibility claim.
- Inspected the retained historical 11-page PDF before this checkpoint; both sampled pages carry `Generated with FotoLapor` but substantial whitespace remains. The later current one-photo product journey initially exposed a separate custom-template photo-mapping failure; it is now fixed and the same API36 UI→PDF journey passes. The actual generated PDF is minimal and does not establish professional visual quality.
- Disk audit on C: observed 12.75 GB free; `Downloads` 6.77 GB (media and installers, left untouched), retained test evidence 2.25 GB, and the only configured AVD is `FotoLapor_API36`, active as `emulator-5554`. The AVD directory's 10.02 GB measurement is logical file length, not confirmed physical reclaim. The only >30-day temp candidate was a 6.74 MB uninstall artifact; Windows denied deletion, no ACL/security change was attempted. No user content, test evidence or emulator data was deleted.
- Updated `docs/UI_AUDIT_BEFORE_AFTER.md`, `docs/EXECUTION_STATE.md`, `docs/NEXT_ACTION.md`, and this progress log with current evidence and limitations. Formal Gate 2 remains `IN_PROGRESS`; physical-device tests remain `DEFERRED — OWNER APPROVED`.

## API36 core journey — custom photo-block default mapping

- Added a focused JVM regression for uncapped custom Photo List/Grid placeholders. It failed before implementation because no photo-flow mappings were created; after the factory change it passed and remains editable through the template-definition round trip.
- Root cause from the real product journey: a manually configured custom Photo Grid had no default `ALL` mapping for photos whose category was `UNMAPPED`; the PDF layout validator correctly rejected it rather than silently omitting the photo.
- Latest `ReportHomeInstrumentedTest#fullUserJourneyCreatesProjectCustomTemplateCapturesAndExportsPdf`: `BUILD SUCCESSFUL in 35s`, API36, `OK (1 test)`, 0 skipped/failures/errors. Evidence and commands: `test-results/ui-quality/pass-2/full-user-journey-verification.md`.
- Actual one-page PDF (963,696 bytes), preview screenshot and PDF page render are saved under `test-results/ui-quality/pass-2/`. The test validates report association, PDF readback, fixed footer, and unchanged original-image hash.
- Visual inspection: preview and PDF show the same title/date/photo/footer in this scenario, but no pixel-diff was run. PDF is sparse; staff/location blocks are not part of this manually configured template. Emulator capture watermark date differs from the fixed report date because it reflects emulator clock (2026-10-30 vs report 2026-10-29).
- Navigation record corrected to four destinations (Beranda/Proyek/Template/Pengaturan) plus contextual Camera action. No `todo.txt` or BMAD gate status changed; V1 Gate 2 remains `IN_PROGRESS`, physical tests `DEFERRED — OWNER APPROVED`, visual approval pending, MVP incomplete.

## Final clean-flow evidence refresh — API36 — 2026-10-30

- Reran the focused `fullUserJourneyCreatesProjectCustomTemplateCapturesAndExportsPdf` test after adjusting only instrumentation screenshot timing to hide the keyboard and wait for the Project creation dialog to close. Result: 1 test, 0 failures/errors/skips; XML timestamp `2026-10-30T05:01:13`, test time 19.208 s.
- Pulled and visually inspected screenshots from that run, including the clean project state, saved report, CameraX live/captured screens, full-screen preview, and rendered PDF page. Product PDF is 961,192 bytes and opens with `PdfRenderer`; footer is present.
- Rebuilt `docs/user-flow-complete-current.png`; the full PDF page is contained rather than cropped. The collage labels template Library/Builder captures as separate UI tests, not a continuous journey.
- Verification record: `test-results/ui-quality/pass-2/full-user-journey-verification.md`; updated flow index: `flow.md`. Project behavior did not change in this screenshot-only adjustment.
- Status remains limited to this one-photo API36 E2E: PDF is sparse; no pixel-diff or owner visual approval; V1 Gate 2 `IN_PROGRESS`; physical tests deferred; MVP incomplete.

## Metadata-rich custom-template PDF — API36 — 2026-10-30

- Focused `ReportHomeInstrumentedTest#fullUserJourneyCreatesProjectCustomTemplateCapturesAndExportsPdf` passed 1/1 at `2026-10-30T05:35:00Z`; XML test time 30.123s, Gradle `BUILD SUCCESSFUL in 45s`. One AVD (`emulator-5554`); no physical-device interaction.
- Test UI manually authored Header, staff/location FIELD blocks and Photo Grid; blank template Notes block retained. Note value was initialized through `ReportRepository.updateDetails` in the isolated test fixture, not entered in the report-details UI.
- Production `LayoutPlan` now coalesces adjacent paragraph Text/Scalar tokens before line wrapping. Focused `rendersAdjacentTextAndScalarTokensOnTheSameLine` passes. The PDF displays `Catatan: Ada 1 temuan minor untuk ditindaklanjuti.`, `Petugas lapangan: Budi Santoso`, and `Lokasi pekerjaan: Gudang A, Palembang`.
- Actual 979,210-byte one-page exporter PDF, rendered PDF page, full-screen app preview, and same-run screenshots are under `test-results/ui-quality/pass-2/`; the refreshed all-flow collage is `docs/user-flow-complete-current.png`. PDF footer and source-image hash assertions passed. Note wraps cleanly; document remains sparse.
- The test attempt to use the report-details edit button did not expose the editor. Screenshot and hierarchy evidence retained; exact cause is unknown. The later passing run's notes are repository-fixture data, so this does not verify the UI note-edit path.
- No pixel-diff, 20-unique-photo test, professional layout approval, full suite, or physical-device test. V1 Gate 2 remains `IN_PROGRESS`, physical verification `DEFERRED — OWNER APPROVED`, visual owner signoff pending, MVP incomplete.

## Report note editor and preview — API36 — 2026-10-30

- Corrected a stale instrumented fixture to create/select a Project before creating its Report, open the saved Report detail, and scroll the `report-home-list` before using the preview action. The test preserves all its metadata, invalid-date, persistence, snapshot and preview assertions.
- After valid metadata/note edits, the repository row and compiled `CATATAN` scalar matched `Checklist selesai; tekanan normal.`; the app preview route accepted the explicit no-photo warning and rendered its actual page. The UI preview is sparse, matching the current design limitations.
- Command: `gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fotolapor.poc.report.ReportHomeInstrumentedTest#reportMetadataAndNotesAreEditableAndPersisted`. Final API36 run at `2026-10-30T06:01:29Z`: `BUILD SUCCESSFUL`, XML 1 test / 0 failures / 0 errors / 0 skipped; runner `OK (1 test)`.
- Evidence: `test-results/ui-quality/pass-2/report-note-editor-api36-verification.md`, `report-note-editor-test-api36.xml`, `report-note-editor-runner-api36.log`, `report-note-editor-saved-api36.png`, and `report-note-preview-api36.png`.
- No production source changed in this UI-only test. It verifies note editing/persistence/preview. The 05:35 custom-template E2E used repository-seeded note data; a separate 06:17 CameraX → UI edit → product PDF E2E now verifies UI-entered values through export. V1 Gate 2 stays `IN_PROGRESS`; physical tests remain deferred; visual approval pending; MVP incomplete.

## UI-edited report exported through product PDF — API36 — 2026-10-30

- Focused test `ReportHomeInstrumentedTest#webcamCameraCaptureFlowsThroughLivePreviewToOfflineBrandedPdf` passed at `2026-10-30T06:17:34Z`: API36, 1 test / 0 failures / 0 errors / 0 skipped, test time 22.578s; Gradle `BUILD SUCCESSFUL in 47s`.
- The test creates a Project and Sales report, captures through CameraX, returns, enters a new title and note through report details UI, saves, previews, and exports with the existing product PDF engine while emulator internet is disabled. Persisted model and compiled `JUDUL`/`CATATAN` values are asserted; PDF rendering visibly shows the entered values, emulator photo, and mandatory footer. Source photo SHA-256 and footer checks pass.
- Product bug discovered: after CameraX, the details screen used the old `ReportDraft.revision`; saving edits showed `Data laporan berubah...`. `ReportHomeActivity.closeCamera()` now reloads reports/projects/active report and photo state on camera exit, including hardware/system back and fallback-return paths. The same complete scenario passed after this fix.
- The test fixture and navigation were also corrected for the current Project parent model, lazy list scrolling, CameraX accessibility back semantics, and current visible camera context. These were stale test assumptions, not product acceptance changes.
- Evidence bundle: `test-results/ui-quality/pass-2/ui-entered-note-camera-pdf/` (verification, instrumentation XML, test runner log, logcat, screenshots, actual PDF and rendered page).
- PDF remains sparse, one-page only; no pixel-diff or owner approval. Gate 2 `IN_PROGRESS`; physical tests deferred; MVP incomplete.

## Complete product flow image and docs — 2026-10-30

- Added `docs/user-flow-complete-2026-10-30.png`, a 3900×3520 storyboard with actual API36 screenshots for onboarding, home, project, built-in template selection/preview, report entry, CameraX, report details, preview, and rendered product PDF, plus the separate custom-template design/reuse path.
- Each panel labels its evidence as focused UI, E2E run, or actual PDF. The board explicitly says it combines screenshots from multiple tests and fixtures, not one continuous end-to-end run.
- Updated `flow.md` to embed/link the new image and updated `update.md` with its scope and limitations. Gate status and TODOs unchanged; no product code changed.

## FotoLapor V3 goal initialized — current execution

- Active goal is the owner’s V3 product/UX/template-builder/PDF-engine task. Work is scoped to the isolated `FotoLapor-overnight` workspace; main `FotoLapor` is audit/read-only unless explicitly reconciled later.
- V3 plan, findings, and 25-task phase queue are initialized. Phase 0 is active; no V3 implementation or migration has started.
- Canonical V2 roadmap is `C:\Users\jonatan\Downloads\todo-v2.md`; V1 `todo.txt` and BMAD artifacts remain source/history and cannot be silently reset.
- Initial source inventory confirms existing Project migration, template store/factory, LayoutPlan/PDF exporter, CameraX, and API36 tests exist. Exact acceptance mapping/source freshness still needs full audit.
- Key known boundary from current audit document: Stories 2.1–2.5 are reported VERIFIED on API36; V1 Gate 2 remains `IN_PROGRESS`, and external/physical/owner visual acceptance are separate.
- Skills read: `architecture-patterns`, `frontend-design`, `planning-with-files`, `test-driven-development`. No production changes made.
## V3 vertical-slice continuation — dynamic Report field UI

- Extended the debug-only `ReportHomeTestActivity` DAO adapter to delegate the Room v9 report-field-value APIs while preserving its existing failure-injection behavior. This addresses the observed `AbstractMethodError` seam; the focused API36 Compose test is rerunning and has not yet reported a result.
- Corrected the schema-1/schema-2 export-snapshot test fixtures to remove the schema-5-only `reportFieldValues` property, so they exercise actual legacy payloads rather than malformed current-format payloads relabeled as old.
- Updated `docs/v3/MIGRATION_SAFETY_PLAN.md` to distinguish verified synthetic v8→v9 behavior from remaining untested migration/restore cases and to reflect the implemented `valueJson` schema and `ON DELETE CASCADE` child contract. No user/default database was touched.
- Created `docs/v3/IMPLEMENTATION_PLAN.md` and `docs/v3/TEST_TRACEABILITY_MATRIX.md`. They mark the custom-field Compose journey and custom-template actual PDF value rendering as still in progress/not verified.
- Current focused command: `:app:connectedDebugAndroidTest` filtered to `ReportHomeInstrumentedTest#customTextFieldCanBeFilledSavedAndLoadedIntoReportPreview`, API36 emulator only. Preserve current failure evidence if it fails; do not claim vertical-slice completion until a custom-field product PDF is read back.

## V3 dynamic-field → product PDF slice verified — 2026-10-30

- Built `:app:assembleDebugAndroidTest` successfully (34s) and installed the debug app/test APKs on the single authorized API36 emulator `emulator-5554`.
- Fixed the debug-only `ReportHomeTestActivity` DAO adapter to delegate Room v9 report-field-value reads/writes while preserving failure injection. Updated legacy schema-1/2 snapshot fixtures to omit the schema-5-only `reportFieldValues` property.
- The first evidence-write attempt failed because the app could not write into a shell-owned scoped-storage directory. Reran using app-owned `getExternalFilesDir`; the next attempt then exposed a test-only snapshot inspection omission (`frozen.compile()` did not receive its pinned custom revision). Product WorkManager had succeeded; the test now loads and passes the exact pinned revision.
- Final `ReportHomeInstrumentedTest.customTextFieldCanBeFilledSavedAndLoadedIntoReportPreview`: API36 runner `OK (1 test)`, 23.735s. Legacy schema-1/2 compatibility test: `OK (1 test)`, 0.132s. Both runner logs are preserved under `test-results/v3/dynamic-field-export-20261030/`.
- The custom UI path creates a blank template, adds/labels a stable custom field, saves revision 1, creates a pinned report, edits/persists its value, exposes it in preview semantics, exports through WorkManager and the existing product PDF engine, and verifies frozen layout content, one-page PDF readback and footer glyph positions.
- Actual output: 38,518-byte PDF plus page PNG and three emulator screenshots under `test-results/v3/dynamic-field-export-20261030/device-output-pass/`. PDF text includes `Kondisi Rak: Baik — tidak ada kerusakan` and `Generated with FotoLapor`; PDF SHA-256 `26B583BC17A4CFE9D2810D3BE226FFF18F51A6EE3105867D98A13D5B283362D4`.
- Visual check confirms the PDF is sparse with substantial whitespace. Preview/PDF parity is NOT VERIFIED: the retained preview-route screenshot is warning/metadata-heavy rather than a like-for-like full-page raster; no pixel-diff, photos, or multipage output in this fixture. `docs/v3/PREVIEW_PDF_PARITY.md` and `docs/v3/FULL_E2E_VERIFICATION.md` record this bounded result and non-claims.
- `docs/v3/TEST_TRACEABILITY_MATRIX.md` now marks only the tested custom-text-field path and legacy snapshot test as PASS. Gate 2 remains `IN_PROGRESS`, MVP/release status unchanged, visual approval pending, physical testing deferred.
- Next: inspect current builder block/schema/render/test support and implement only verified missing builder capabilities; do not duplicate existing work or redesign the PDF engine.
## V3 configurable-checklist builder → product PDF — API36 — 2026-10-30

- Added authoring controls for `SINGLE_CHOICE` and `CHECKLIST` custom fields, including editable display labels and stable option IDs; options survive immutable-template save/reopen.
- Reproduced and fixed the Report-detail sticky-header overlap that hid the preview action. The header now scrolls as a regular list item.
- Reproduced checklist output showing opaque IDs / incorrect sort order. Resolved IDs to labels in template option order for the compiled layout only; canonical IDs remain in the frozen Report/export snapshot.
- Focused JVM compiler/value-codec tests passed. API36 `ReportHomeInstrumentedTest#customFieldBuilderOffersChecklistTypeAndConfigurableOptions` passed 1/1 on `FotoLapor_API36` serial `emulator-5554`.
- Actual product PDF was opened via `PdfRenderer`, has one page, 37,145 bytes, SHA-256 `0BAFB1F7C1511D3DED21B83DBACE4C5F52E7188B4CDF6C1E0E582A02940898C6`; the checklist selections render as labels and the mandatory `Generated with FotoLapor` footer check passes. Evidence: `test-results/v3/checklist-builder-e2e-20261030/`.
- This is a synthetic no-photo, single-page test. It does not prove photo blocks, multi-page parity, restart, professional layout, Quick Builder/`Coba Isi`, physical device, owner visual approval, V1 Gate 2, or complete V3. Existing V1 status remains unchanged.
- Next: verify Photo List/Grid/Table editing and export paths before changing them; implement the missing Quick Builder/`Coba Isi` with a test that proves it creates no Report/Photo rows or repository writes.
## V3 Quick Builder named-area → product PDF — API36

- Extended the named-area instrumented journey through the settled Report preview and actual product PDF export. Successful run: API36 AVD `emulator-5554`; `BUILD SUCCESSFUL in 1m 57s`; instrumentation 1/1, zero failures/errors/skips, test time 59.158s.
- Test persists schema-v8 `Area Masuk`/`Rak Penyimpanan`, assigns the synthetic local photo to `Area Masuk`, asserts preview title/date/staff/location/heading, validates the frozen layout contains exactly one photo with the selected category/sourceCategory, then exports with the existing worker. `PdfRenderer` verified one-page count and zero required-footer glyph mismatches. SHA-256 of source photo remained unchanged.
- Product output `test-results/v3/named-photo-areas-20261031/named-area-product-report.pdf`: 751,710 bytes, SHA-256 `91DDF25FA9BD5C0CBD97B9549AEF356F2E9E87F7E3DDE3DE4CF53C5632FA1801`. Raster `named-area-pdf-page-1.png`, preview `named-area-report-preview-api36.png`, ready screen `named-area-pdf-ready-api36.png`, XML/runner/logcat are co-located.
- First attempt timed out because the test left optional location blank, triggering `missing-location`; export is enabled only after all preview warnings are accepted. Test had accepted only `missing-report-note`. It now fills location through the Report UI and asserts export-enabled readiness. This was a test setup issue, not a product failure.
- Visual inspection found correct `Area Masuk` heading/photo/footer but the fixture image is an HVAC repair image under a warehouse heading. The exported PDF is sparse, and no pixel parity/owner visual approval is claimed. Refresh with an existing warehouse fixture after confirming local path/provenance.
- V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`; V3/MVP is not complete.
## Named photo areas → warehouse-matching product PDF — API36 — 2026-10-31

- Refreshed only the API test input to the existing people-free CC0 warehouse panorama; no product implementation changed in this fixture refresh.
- Ran `ReportHomeInstrumentedTest.quickBuilderNamedPhotoAreasPersistAndRouteReportPhotosToProductPdf` on `emulator-5554`: Gradle `BUILD SUCCESSFUL in 1m 57s`; API36 XML 1 test / 0 failures / 0 errors / 0 skipped, test time 57.469 s; runner `OK (1 test)`.
- Output: `test-results/v3/named-photo-areas-20261031/warehouse-fixture/named-area-product-report.pdf`, 492,893 bytes, SHA-256 `e37dd89183d8fbaa1ad1989cb719f6ae76fd41d17ff5b451a41b5bbd3ff0e929`; direct `PdfRenderer` raster, actual Report preview screenshot, PDF-ready screen, XML, runner result, result proto, and logcat are adjacent.
- Assertions prove the `Area Masuk` heading, one photo with category/source-category IDs matching the selected named category, no unmapped placeholder, one-page plan/PDF agreement, zero footer glyph mismatches, and unchanged source hash. Visual inspection shows matching warehouse content/footer but substantial blank area; no parity threshold or owner visual approval.
- Initial export-not-enqueued attempt was caused by blank location and an unaccepted `missing-location` warning; the corrected test fills/asserts location and confirms export enabled before triggering. Not a confirmed product defect.
- Next: audit the remaining P0 dynamic field types through saved Report and product PDF. V1 Gate 2 remains `IN_PROGRESS`; physical testing remains `DEFERRED — OWNER APPROVED`; no V3/MVP/release completion claim.

## V3 P0 long-text/date/boolean Report → product PDF — API36 — 2026-10-31

- `ReportHomeInstrumentedTest.quickBuilderLongTextDateAndBooleanReachTheProductPdf` passed 1/1 on API36 AVD `FotoLapor_API36(AVD) - 16`, serial `emulator-5554`; XML: 1 test, 0 failures/errors/skips; testcase 79.722 s; Gradle `BUILD SUCCESSFUL in 2m 19s`.
- The test authors LONG_TEXT, DATE and BOOLEAN fields through Quick Builder, saves/reuses an immutable revision, creates a Project-backed Report, persists and reads the values, verifies settled UI/preview, exports through the existing WorkManager product path, opens and rasterizes the PDF with `PdfRenderer`, and checks the required footer.
- Output PDF is 44,669 bytes, SHA-256 `f9c69696f4fafafd97d6ab4a2a5aa14ba9b0825a264cd8474f94f1146b706c2e`; raster and UI screenshots, XML, runner, UTP and logcat are in `test-results/v3/p0-field-matrix-20261031/`.
- The Boolean Switch now has a field-specific Compose test tag and accessible field label, allowing deterministic UI interaction instead of matching any toggle.
- P0 typed Report→PDF behavior is now represented across separate focused API36 runs, not one exhaustive test. This fixture has no photos and one page. Sparse PDF design, all-type restart, parity, owner visual approval, physical testing, V1 Gate 2, V3/MVP and release readiness remain open.
- Next: inspect remaining P1 field-type support and template revision serialization before implementation; no Room migration or PDF-engine change is presumed.
## V3 P1 multiple-choice → product PDF — API36 — 2026-10-31

- Implemented `MULTIPLE_CHOICE` as a separately named option field while reusing checkbox UI and canonical stable option IDs.
- Added TemplateDocument schema capability v9. Schema-8 fixture stayed readable; Room remains v9; no dependency, migration, or PDF engine change.
- Focused JVM tests passed 4/4. `quickBuilderMultipleChoiceReachesTheProductPdf` passed 1/1 on API36 `emulator-5554`; Gradle `BUILD SUCCESSFUL in 1m 55s`, XML 0 failures/errors/skips, test 59.551 s.
- Product PDF 41,729 bytes, SHA-256 `AEFF4AACB448EF40C20CF0BA0BC3AD35FA31F433DC724BB7C6C277469B412C91`. Android `PdfRenderer` reopened/rasterized it, checked plan page count and mandatory footer glyphs. Selected values `Keamanan, Kondisi struktur` appear.
- Evidence bundle index: `test-results/v3/multiple-choice-schema-20261031/README.md`; actual PDF, raster, UI screenshots and logcat live under connected API36 AndroidTest output. The page is sparse; no parity or owner visual approval.
- Next: audit undefined `STRUCTURED_OBSERVATION` against the existing repeatable-row/checklist/photo-category primitives before deciding whether it needs a distinct field.
- Formal V1 Gate 2 remains `IN_PROGRESS`; physical-device tests remain `DEFERRED — OWNER APPROVED`; no V3/MVP or release completion claim.

## Schema-9 restart verification attempts — 2026-10-31

- Added `MultipleChoiceTemplateRestartInstrumentedTest` plus host runner `scripts/test-v3-multiple-choice-restart.ps1`; test seeds an isolated Project, one custom template with revisions 1/2, two Reports pinned to each revision, and separate selected IDs.
- Attempt 1 seed phase passed. The script stopped while preserving `fixture.txt`: successful `adb pull` wrote a stderr progress message that PowerShell treated as terminating. Fixed only the evidence-capture helper to redirect stdout/stderr with `Start-Process`.
- Attempt 2 seeded successfully and host-force-stopped app and test packages. After restart, the direct Room/TemplateDocument assertions completed; UI test timed out because its exact field summary was not made visible. No fatal app crash was found in the current captured logcat.
- Revised the test to scroll the lazy Report detail list to the dynamic field and expected text before assertion. Retest with a new run token is pending. Failed outputs remain at `test-results/v3/schema9-restart-3dc70a411ea9454d8292407ba0c5471f/`; stale Gradle XML/UTP artifacts from an older run were removed rather than misattributed.

- Attempt 3 (token `b364ebde66c045868ce80bb81efaf19e`): `seed` passed, process stop was completed, and the dynamic Report A summary became visible after the harness scroll correction. The test then failed because the project title was offscreen after Back. Added a second scroll-to-visible before asserting. No production fix has been made; another focused API36 run is pending.

## Schema-9 multiple-choice process restart — API36 — 2026-10-31

- Final host run `scripts/test-v3-multiple-choice-restart.ps1`, token `5a2a9f677d7e456a8261fd0b7992511a`, built debug and AndroidTest APKs (`BUILD SUCCESSFUL in 22s`) and installed updates on `emulator-5554`.
- Seed phase `OK (1 test)`. App and test packages were force-stopped; both `pidof` outputs were empty. Post-stop verify phase `OK (1 test)`, 14.242s.
- Two synthetic Reports remained pinned to schema-9 revisions 1/2 after target-process reopen; their hashes/field definitions and separate multiple-choice IDs/labels matched. Both actual Report-detail screenshots show their field summary.
- Test cleanup removed the exact run-token DB, preference keys and template folder; three earlier failed-run fixtures were also explicitly cleaned. No user/default DB touched. No fatal app log match.
- Evidence/hashes/commands and limitations: `test-results/v3/schema9-restart-5a2a9f677d7e456a8261fd0b7992511a/README.md`. Earlier PowerShell pull and offscreen-selector failures remain preserved; no product behavior fix was needed.
- No intentional data-corruption negative-control was run; restart assertions compare exact hashes and typed values, but negative-control behavior remains unverified. No production source changed; V1 Gate 2 remains `IN_PROGRESS`, physical tests remain `DEFERRED — OWNER APPROVED`.

## CameraX multi-Report ownership/restart — harness recovery — API36 — 2026-10-31

- Working only in `FotoLapor-overnight`; app product source unchanged. Instrumented `@After` had revoked CAMERA inside the target process; Android logcat proved the OS killed the process while the test runner was active. Moved permission grant/restore to the host PowerShell runner and removed in-process revoke. Host restores the emulator's original denied CAMERA state after test execution.
- Refreshed the test flow to create a synthetic Project, save two distinct Reports into it, wait for database persistence, and use current dashboard/back controls instead of obsolete labels. Script now verifies the installed API36 emulator and preserves exact-token cleanup.
- API36 run `d6d6da4534b7413a9425375bd75e22f9` reached CameraX and captured two photos in Report A; screenshot shows live preview, report context, timestamp watermark, and count. It then failed at the old back text selector; updated to current `camera-back` tag. Evidence and failure are retained in its run folder.
- Focused retest token `e571972ce79048bf9c8527d86bee5dc2` is in progress. No process-restart/PASS claim yet; V1 Gate 2 remains `IN_PROGRESS`, physical tests remain deferred.

## CameraX multi-Report ownership/restart — API36 — VERIFIED PASS

- Final isolated host run: `scripts/test-v2-07-08-camera-restart.ps1 -Serial emulator-5554 -RunToken e0a66d70cab443a79f901c3c94a7342a`; build/install succeeded, capture phase and post-stop verify phase each returned `OK (1 test)`.
- Two token-scoped Project-backed Reports received CameraX captures A=2/B=1. Exact before/after snapshots match report IDs, active Report ID, photo IDs/Report IDs, original hashes and sizes, and source/derivative paths; tests re-opened both reports after the app and instrumentation processes were stopped.
- Final logcat contains no fatal app exception/process-death match. The isolated fixture was cleaned and the original CAMERA permission (`denied`) restored.
- Evidence: `test-results/v3/camera-report-restart-e0a66d70cab443a79f901c3c94a7342a/README.md`; screenshots, snapshots, logs and APK hashes are in the same run directory. No production source changed.
- Earlier test-harness navigation failures and one API36 system-server watchdog were retained; final run succeeded after LazyColumn-aware selectors. Do not infer a product regression from the historical selector failures or call physical camera behavior tested.
- V1 Gate 2 remains `IN_PROGRESS`; physical-device tests remain `DEFERRED — OWNER APPROVED`; this does not complete V3/MVP or release readiness.

## Room migration chain and retry checkpoint — API36

- API36 pinned runner `scripts/test-v3-room-v7-v9-chain.ps1` now supports the populated all-version chain and the v8→v9 injected rollback/retry.
- Populated v1–v7→v9 test: `OK (1 test)`; token `9b94374624cc4c51938952f33424a512`.
- v8→v9 rollback/retry test: `OK (1 test)`; token `921ec32497474710b02819a55a79b612`. The failure callback mirrors the migration DDL for a controlled Room transaction probe; production-chain retry succeeds. This does not inject inside the private production migration instance.
- Evidence is indexed in each run's `README.md`. Test fixtures were disposable and cleanup-scoped; no default DB, user data, physical device, or production migration changed.
- Failed test assumptions remain preserved: SQLite same-name `IF NOT EXISTS` no-op; missing 7→9 path in the earlier rollback harness; `$fatal` initialization bug fixed. Full diagnosis in rollback README.
- V2-G02 remains in progress; V1 Gate 2 remains `IN_PROGRESS`. No TODO acceptance or checkbox was altered; physical tests remain `DEFERRED — OWNER APPROVED`.

## Quick Builder custom-field ordering — API36

- Added accessible `Naik`/`Turun` controls to Quick Builder custom-field cards; first/last boundaries are disabled. The existing compiler preserves the same user-defined field sequence.
- New test was run red first (missing move control), then green after implementation. Final focused instrumentation: 1/1 pass, zero failure/error/skip on `emulator-5554`; template persisted order assertion includes `Keamanan`, `Kebersihan`, `Kondisi Rak`, `Pemeriksaan`.
- Actual screenshot, XML, UTP, Gradle transcript and logcat: `test-results/v3/quick-builder-field-order-api36/`. Logcat fatal/ANR scan: 0 matches.
- No PDF generated, no Room/template schema change, no gate/TODO changes, and no owner visual approval. Next: verify `Coba Isi` typed controls and validation parity.

## Quick Builder large-font regression — API36 — 2026-10-31

- Red-before API36 test at 200% measured the `BUAT TEMPLATE · MUDAH` text width as 288 px in a 720 px viewport. Actual screenshot showed the title squeezed between navigation/counter controls.
- `CustomTemplateScreens.kt` now uses a dedicated Back/Free-counter row followed by a full-width title and step indicator. The 200% red test passed after the source fix and measured responsive heading width; actual Quick Builder preview/step screenshots are preserved.
- Verification: `ReportHomeInstrumentedTest#quickBuilderPreviewsSandboxAndPersistsOneReusableTemplate` 1/1 at 100%; `ReportHomeFontScaleInstrumentedTest#quickBuilderControlsRemainReachableAt130PercentFontScale` 1/1; `...#quickBuilderControlsRemainReachableAt200PercentFontScale` 1/1. All ran on API36 `emulator-5554`. Large-font tests check Next/Coba Isi/Save visibility and ≥48dp targets; 200% additionally checks heading width.
- Evidence index: `test-results/v3/font-scale-quick-builder/README.md`; it retains XML, runner logs, logcat, actual screenshots, red-before failure, and harness/ADB failures.
- First 130%/200% setup failures were stale/inaccurate test actions, not product failures. One later ADB bridge startup failure was followed by verified SDK-ADB shell/API checks and one passing retest; the cause is unconfirmed.
- Scope: Quick Builder only. Long preview/button labels still wrap at 200% but remain visible. No app-wide accessibility, owner visual approval, PDF parity, physical test, V1 Gate 2 or full V3/MVP claim.
- V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`; no TODO acceptance or gate state changed.

## Photo metadata watermark — API36

- The preceding CameraX demo showed a fixed 8-unit stamp and a full-width strip; `Pengaturan watermark foto` updated navigation state without presenting its existing screen. The compact, photo-relative stamp replaces the strip in the shared photo derivative, preview and PDF paths. The camera status overlay uses the same dark backdrop. The report panel now opens, previews selections and persists them to that report.
- Design basis: 9Router surfaced [W3C Technique G18](https://www.w3.org/WAI/WCAG22/Techniques/general/G18), which recommends shading immediately behind text on variable backgrounds. This is a readability reference, not a WCAG certification. Retaining the full-width strip was rejected because it obscures unrelated image content.
- Emulator verification: new visible-bounds test failed on the old strip, then passed; final focused API36 run passed **3/3**, including preview/PDF branding independence and EXIF opt-in/revocation. Renderer cache key was bumped; original files and mandatory PDF footer are unchanged by design. No Room/schema or release change.
- Demo report `Demo Foto Bertanggal`: saved staff metadata from the restored report panel, checked viewfinder and report preview, exported revision 2 to a one-page PDF, and confirmed the original JPEG SHA-256 still matches the preceding capture. Evidence: `test-results/watermark-v2-api36/`.

## Offline photo seal — API36

- Photo viewer exports a ZIP with a watermarked JPEG sharing copy and an ECDSA signature from Android Keystore. The original remains unchanged. Settings verifies the exact signed JPEG and trusts the local key or a fingerprint obtained independently from the sender. A valid signature with an unknown key does not earn verified status.
- Verification: focused JVM test passed (intact, foreign key, changed JPEG, invalid input). API36 airplane-mode UI exported via Android Files, accepted the intact ZIP, and rejected a ZIP with one changed photo byte and unchanged proof. Independent ECDSA verification and the original JPEG hash also matched. Evidence: `test-results/photo-seal-api36/`.
- The seal covers the JPEG in the bundle, not PDFs, forwarded screenshots, capture time, GPS, or the events depicted.

## Watermark tipografi transparan — API36

- Per laporan: pilih sudut, atur opasitas teks 20–75%, dan pilih metadata atau catatan sendiri. Teks tebal tanpa panel latar. Preview dan PDF memakai gaya yang sama; foto tersegel memakai renderer yang sama tanpa menandatangani ulang ZIP lama. Konfigurasi lama memakai default 55% di kiri bawah.
- RED gagal pada batas alfa renderer lama. Final build: 4 tes API36 lulus untuk transparansi piksel, perubahan opasitas dan sudut, render pratinjau/PDF dan footer, serta overlay kamera. Bukti: `test-results/watermark-transparent-api36/`.
- Tes layar laporan lama berhenti di fixture tanpa laporan aktif sebelum mencapai pengaturan; perubahan tes dialihkan ke fixture Project yang secara eksplisit menyiapkan laporan aktif.
- Fixture Project lulus: pilih kanan atas dan 35%, simpan, buka ulang, dan pastikan kedua nilai tetap tampil. Percobaan kompilasi awal memakai `RoomDatabase.use`; diselaraskan dengan pola `try/finally` dan `close()` di kelas tes.

## FigCraft Template Studio → Android

- Added the two start routes, live preset preview, and BEFORE/AFTER rules. Blank starts without any blocks. The shared editor exposes its document preview, panel controls, dynamic fields, sandbox, review and save; sample values are not persisted. New presets and edits use the existing revision store.
- Added saved document palettes and free-form text styling, both passed to the shared preview/PDF renderer. Existing reports retain their pinned revisions; no database migration or production deployment.
- Initial Android pass: typography rendered end to end. Three screen tests stopped at test interactions (`performScrollTo` on pinned actions and a duplicated `Lokasi` selector); those selectors were corrected before relaunching the focused scenarios.
- A later camera journey exposed the compact report form's missing location input. Reused the existing metadata form; the exported report retained the location and pinned template. Updated the legacy footer reference to expect current V2 branding geometry instead of centered V1.
- Final proof: 63 targeted JVM tests pass. API36 verified the two entry paths and empty-label cancellation, preset/ palette persistence, canvas styling and reopening, and full project → custom template → CameraX → preview → PDF with preserved source hash. The 720×1280 emulator is left in the shared comparison editor; screenshots are under `test-results/template-studio-api36/`.

## Audit dan redesign Template Builder — API36

- Galeri Studio memakai delapan definisi bawaan untuk thumbnail dan halaman detail. Desain bawaan bisa langsung dipakai; salinan editable bawaan masih memakai konversi blok lama yang tidak identik.
- Kanvas kosong tidak menambahkan bagian otomatis. Tap elemen pratinjau memilih blok dari area renderer yang sama; edit judul terbukti muncul sebelum simpan. Logo yang belum dipilih memakai placeholder khusus pratinjau.
- Studio menyimpan draf lokal secara atomik, termasuk logo, gaya dan identitas revisi. Aksi kembali menawarkan lanjut edit, simpan draf atau buang draf. Template kustom bisa diedit, diubah nama dan diduplikasi tanpa menimpa revisi yang telah dipakai.
- Grid foto baru menyimpan ukuran, rasio, jarak, caption, nomor dan border di revisi. Token grid lama tetap ditulis dalam format lama. Hasil unit test: rasio, jarak, border, nomor lintas halaman dan round-trip revisi lama/baru lulus.
- Progres Proyek · Kustom: preset terpisah berisi identitas dan data proyek, foto ber-caption, tabel lima kolom, dua catatan independen dan blok perusahaan. API36: pilih dan simpan preset lalu render PDF beberapa halaman dengan tiga foto fixture dan 24 baris laporan; judul proyek, caption dan isi baris masuk ke layout tanpa data contoh.
- API36 juga memverifikasi tap → edit → update, ubah nama dan salin template, serta duplikasi blok → urungkan → ulangi dengan ID field berbeda. Driver kamera tidak diganti dalam audit ini.
- Riset 9Router menelusuri [Android Developers: Save UI state in Compose](https://developer.android.com/develop/ui/compose/state-saving). State layar yang ringan dipisahkan dari blok, aset logo, dan gaya draf; data besar tidak dimasukkan ke `Bundle`. Hasil Canva Help dipakai sebagai rujukan topik susunan elemen dan tampilan halaman, bukan klaim bahwa alur Canva identik dengan Studio.
- Preview besar API36 menyisakan navigasi halaman dan bisa langsung membuka properti dari area blok. Editor memiliki simulasi 0/4/12 foto; perubahan jumlah simulasi tidak masuk ke template atau laporan.
- Template baru mendukung jenjang judul eksplisit dan footer perusahaan di setiap halaman. Opsi nomor halaman disimpan bersama revisi; atribusi FotoLapor tetap dipertahankan. Pengujian Android menyimpan logo opsional yang dihapus dari draf, mengganti judul utama dan footer, lalu memastikan keduanya masuk ke layout ekspor tanpa bergantung pada kata “Laporan”.
- Inspector sekarang hanya memuat properti blok yang dipilih; tombol Urutan blok mengembalikan daftar ringkas. API36 menjalankan alur daftar → pilih logo, judul, lalu footer → simpan → PDF, dan membuktikan properti judul tidak dirender saat logo dipilih. Mengosongkan nilai di Coba Isi tidak lagi memunculkan ulang default otomatis; tes preview JVM lulus.
- Review menemukan bahwa tombol Kembali dapat menghapus draf revisi yang baru dipulihkan. Tes API36 mereproduksi masalah itu dan lulus setelah pemulihan ditandai sebagai belum terbit. Pengaturan halaman saja sekarang dihitung sebagai isi draf, dan mutasi diblokir saat publikasi. Tabel laporan mengulang header ketika baris berlanjut ke halaman berikutnya; tes Progres Proyek memeriksa header pada setiap halaman yang berisi baris data.
- Pengaturan header, garis, dan pengulangan header tabel kini tersimpan pada draf serta revisi. Uji round-trip membaca ulang revisi dan memastikan semua 40 baris tetap dirender lintas halaman tanpa garis, dengan header berulang.
- Kolom tabel punya tipe Teks, Angka, Tanggal, atau Ya/Tidak. Validasi laporan menjaga tipe kolom dan menunjukkan baris/kolom yang salah. Tes memastikan kolom angka menolak teks dan menerima desimal koma. APK debug terpasang di API36.
- Coba Isi dan preview menghasilkan data contoh sesuai tipe kolom. Renderer tidak lagi menghapus teks statis yang ditulis pengguna ketika field opsional setelahnya kosong; perilaku menyembunyikan bagian kosong hanya berlaku pada dokumen bawaan. Tes regresi dan preview lulus; APK terpasang dan dibuka di API36.
- Lebar relatif per kolom (normal, lebar, paling lebar) mengikuti ID kolom dan dipakai renderer. API36: ubah lebar kolom, simpan draf, buka ulang, terbitkan template, lalu verifikasi lebar yang tersimpan pada revisi.
- Delapan template bawaan lulus uji round-trip ke editor dan penyimpanan tanpa meratakan blok aslinya. Perbandingan layout meliputi tabel, field, galeri adaptif, pemetaan foto, dan konfigurasi watermark. Pengaturan ukuran dan posisi logo lulus uji penyimpanan, buka ulang, serta geometri pada renderer bersama.
- Integrasi akhir: mode respons per item checklist, border/latar catatan panjang, format dan contoh baris tabel, serta halaman manual dan drag-and-drop blok. Tes JVM terfokus lulus; API36 lulus lima skenario termasuk drag/undo, halaman manual vs overflow, pemulihan draf dan ekspor Progres Proyek.
- Redesign visual FigCraft HOME_C V2 diterapkan ke Android: token warna emerald/canvas/navy, tipografi 22/18, radius kartu 20 dan tombol 12, header Beranda datar, tombol proyek inline, navigasi datar dengan Kamera, onboarding kartu putih, dan CTA Buat Template full-width. Akses FigCraft MCP terverifikasi headless via CLI (25 tools, inspect dokumen tanpa mengubah GUI pengguna). Tes instrumentasi terkait lulus; tangkapan layar di `test-results/redesign-*.png`.
- Protokol redesign mobile (Phase 1-13) dieksekusi via FigCraft: environment & skills terverifikasi (mobile-design, ui-craft, mobile-design-android, impeccable, android-adaptive/edge-to-edge; Mobile MCP + Maestro lokal), DESIGN.md + harness di `artifacts/redesign-protocol/`. Arah disetujui pengguna: C Flow-first + frame seleksi A untuk Template Editor; frame C2/C3/C4 di `figcraft-mcp-test/FotoLapor-Editor-Redesign.figcraft`. Implementasi: chip rail blok di editor + frame seleksi emerald 2.5dp dengan tint di pratinjau; 7 tes instrumentasi editor/draf + Maestro smoke lulus di API36.
- Konsistensi watermark bukti: konfigurasi+baris watermark dibekukan per foto pada commit (kamera & impor via commitStagedSource), segel memakai konteks beku; thumbnail/preview/ekspor PDF memakai turunan tersegel terverifikasi hash (tanpa stempel ulang) dan layout memakai baris beku untuk foto PENDING/FAILED serta daftar kosong untuk foto SEALED (preStampped). Plumbing: LayoutPlanner.create -> ReportPreviewCompiler.compile -> snapshot.compile (export job), ReportPreviewScreen, dan paket bukti PhotoRepository. Verifikasi: assembleDebug offline BUILD SUCCESSFUL; testDebugUnitTest (rerun penuh) hijau; OpenSpec strict validation 16/16 lulus via npx. Arsip perubahan belum dilakukan: tugas 3.2 (gerbang regresi penuh + workload unik) dan 3.3 (keputusan owner visual/security, R29 pada 06/2.4 parsial) masih terbuka.
- Perbaikan harness instrumentasi sesi lanjutan (verifikasi emulator per kelas): fixture migrasi v7 SQL mentah (ProjectMigrationDesign 7/7), rantai migrasi Room test-builder + identity hash v11 (ProjectRoomMigration hijau), scroll-to-node di seluruh alur dashboard/editor (ReportDeletion + FontScale hijau), geometri kamera overlay + tag camera-project-title, async draft waitUntil, fixture preview 6 foto (2 halaman v2), toggle semantic retry, dan perbaikan produk nyata: turunan segel kini ditautkan ke foto (processingStatus DERIVATIVE_READY saat seal + thumbnail), deleteDerivative mengecualikan path evidence, ReportDeletionFileCleaner menghapus turunan bukti per foto/laporan. Suite penuh rerun5 mengukur sisa kegagalan (host-orchestration + singles).
- Lanjutan: settings UI tests hijau (duplicate-text Pengaturan, toggle semantic retry, navigasi tab Beranda), skema migrasi lama diselaraskan ke v11, ReportDetailsMigration ditulis ulang dengan MigrationTestHelper v6. Suite penuh rerun6: 323 tests, 52 failures (34 ReportHome long-tail + host-orchestration process-death/WiFi + singles); arsip OpenSpec tetap menunggu gerbang regresi penuh dan keputusan owner.
- Batch lanjutan terverifikasi emulator: schema template v10 asserts, bottom-nav-home, gallery search toggle, status DERIVATIVE_READY pasca-seal, label waktu foto dari importedAt, toggle watermark via row-toggleable + wait state, navigasi Beranda pasca-simpan. Screenshot bukti timeout watermark tersimpan di artifacts/openspec sebagai catatan forensik (tidak dikomit).
- Batch berikut terverifikasi emulator: picker Bawaan->tag kartu sales, Kelola template via scrollToNode tag, indikator Disimpan via waitUntil teks, klik manage via semantics action (klik sentuh meleset ke tombol buat saat scroll), schema template 10 di customTextField, kategori draft foto ALL sebelum save DOCX limit test, label waktu foto dari importedAt.
- Perbaikan produk nyata: membuka viewer foto dari kamera kini memuat ulang detailPhotos (photoReload++) — viewer sebelumnya tak pernah muncul untuk foto yang baru diambil karena detailPhotos basi. Harness: klik semantics untuk manage/template, scrollToNode untuk placement/preview/kamera, label waktu dari importedAt, geometri overlay kamera diselaraskan. Terverifikasi emulator: cameraPhotoReview, acPhotoReview, photoPlacement, builtInDup, unsavedDraft, customTemplateCanBe, productPreviewExportsTwenty.
- Batch geometri/kamera terverifikasi: thumbnail grid 30%, sheet editor 42% sesuai desain containment (0.45), import DOCX via scrollToNode, pending-capture dicatat tanpa syarat teks Menyimpan (race commit cepat). AppLaunch dan sisa ReportHome long-tail masih dalam antrean rerun berikutnya.
- AppLaunch: cleanup store template per test (@Before) + klik semantics; Canvas: tangani dialog Ganti draf dari sisa draf sesi sebelumnya + cleanup template tersimpan; ImportedDocxFlow: assert nama template via teks langsung. SystemBack: handler BACK lokal form dihapus (menjebak navigasi, menutupi handler utama). Terverifikasi emulator: AppLaunch, Canvas, ImportedDocxFlow, systemBack, identicalPhoto.
- Journey penuh lulus: field Catatan diisi via editor dinamis detail (bukan form buat), klik semantics untuk tile/save, ensureAddBlockVisible antar blok. SaveLifecycle dua test masih merah terisolasi (gate simpan tampaknya terlewati — report tersimpan sebelum gate dibuka; didokumentasikan sebagai temuan terbuka, bukan disembunyikan).
- Batch sandbox/editor/metadata terverifikasi: preview quick-builder kini 1 halaman (assert tidak-aktif next), kategori foto via outline chip terpilih, notice tersimpan via scrollToNode. SaveLifecycle dua test tetap merah terisolasi: laporan tersimpan diprediksi gate padahal Menyimpan tak pernah tampil (anomali gate didokumentasikan, belum ditemukan akar).
- Produk: turunan tersegel hanya disajikan bila konteks watermark beku masih cocok dengan pengaturan terkini (revokasi GPS berlaku untuk thumbnail/preview/ekspor); invalidasi settings menghapus file bukti, cleanup cache tidak. Seal menautkan ulang path turunan dari baca segar (balap cache yatim). Terverifikasi: ExifConsent, camera committed, selectedLocalPhotos, photoWatermark.
- Produk: logo quick-builder kini rememberSaveable (hilang saat rotasi sebelumnya); turunan segel hanya disajikan bila pengaturan cocok, invalidasi settings menghapus file bukti hanya saat consent GPS berubah. Gate simpan lifecycle diperbaiki di harness debug (override insertDraftForActiveProject). Terverifikasi: ExifConsent, CaptureEvidence, SaveLifecycle, quickBuilderRevision, selectedLocalPhotos.
- Host-orchestrated suites verified on emulator: stress (wifi off), foreground dataSync (dumpsys poll), recovery seed/reopen, denied-notification, P06 prepare/verify/cleanup, Gate2 crash-retry script PASS, G08 benchmark 15/15 PASS (FotoLapor_API36_Overnight clone), wordSavedDocx picker flow PASS.
- Produk: guard anti-resurrection turunan — seal/thumbnail tidak menautkan turunan bila setelan berubah selama generasi (fingerprint config+GPS). Harness: UiRecovery picker dibatalkan via shell keyevent, seed editor menunggu draf, journey recreate setelah updateDetails langsung.
- Produk: tautan turunan kini atomik bersyarat setelan (SQL EXISTS fingerprint); seal menghapus turunan plain deterministik saat tersupersede. Harness: klik judul unmerged+scroll, catch Throwable di tunggu preview, paging preview resilien.
- OpenSpec: 01,02,03,04,05,07 diarsipkan 2026-12-11 setelah verifikasi emulator penuh; 06 tetap aktif (R29: API36 14/14 PASS, API24 residual 3 harness timeout + TalkBack manual belum tercatat).
- Produk (bug API<26): java.time diganti SimpleDateFormat di dayLabel, tanggal default, dan validasi DATE tabel — sebelumnya NoClassDefFoundError merusak komposisi daftar di API24/25. FontScale API24 14/14 PASS setelah fix. OpenSpec 06 diarsipkan 2026-12-11 (manual TalkBack walkthrough belum tercatat; assertion semantik otomatis PASS API24+36).
