# FotoLapor V2 — Overnight Handoff

**Checkpoint:** 2026-10-28 (host-reported; current G08 evidence and canonical TODO status recorded)
**Overall:** `IN PROGRESS — G00 owner review pending; G01 decisions unresolved; G08 evidence recorded but V2-08-07/08 remain open; V1 Gate 2 remains IN_PROGRESS; no V2 gate PASS`
**Workspace:** `C:\Users\jonatan\Documents\FotoLapor-overnight` (isolated copy)  
**Original:** `C:\Users\jonatan\Documents\FotoLapor` — not edited.
**Canonical TODO V2:** `C:\Users\jonatan\Downloads\todo-v2.md`. The `todo-v2.md` in this isolated workspace is a separate execution copy.

## 1. Baseline and safety

- Original and isolated workspace share HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`, branch `master`. The original had mixed staged/unstaged/untracked work; the isolated copy preserved it. No reset, clean, stash, rebase or commit was run.
- The source copy was verified by recursive file count and total byte size: 13,386 files / 2,039,533,381 bytes on both sides. The isolated workspace copy preserves the prior mixed Git state. Canonical TODO V2 is the Downloads file (802 lines, SHA-256 `D325D6359B1E2A074DB16DF6BEF8AC51335D1F140D48F8B4A9274CC83E593D07`); only evidence-backed V2-00-07/V2-08 status marks and log rows changed, with acceptance wording unchanged. V1 `todo.txt` was not modified.
- The owner authorization in `FOTOLAPOR_OMP_OVERNIGHT_GOAL.md` allows local source/tests/fixtures/debug builds only inside this isolated workspace. No physical phone, real database, push, publish, paid service or private-data upload is authorized.

## 2. BMAD and project rules

- Existing BMAD manifest: v6.12.4, Core + BMM; configured IDE `codex`. OMP observed version: 18.12.6. Do not claim OMP ran a BMAD agent.
- The actual installed `bmad-build` workflow rendered successfully once in the isolated copy using the official renderer; output was `_bmad/render/bmad-build/fotolapor-overnight-3bfc312ff197/6b5933bd922b51d7d15c/workflow.md`. Its plan step requires a draft feature spec and then a human checkpoint before `ready-for-dev`; the current draft is `docs/v2-execution/FOTOLAPOR-V2-AUTONOMOUS-EXECUTION-SPEC.md`.
- `todo-v2.md` received an append-only execution-authorization addendum; acceptance criteria and prior history were not edited. This is not evidence of any gate passing.
- V1 baseline remains unchanged: Gate 0 PASS (historical), Gate 1 APPROVED WITH CONDITIONS (historical), Gate 2 IN_PROGRESS (historical); physical tests remain deferred as owner-approved. Historical 190-test aggregate (143 pass, 37 fail, 10 skip) is not a current run.

## 3. Current implementation and environment findings

- Source already contains Kotlin/Compose, Room v7 (no Project entity), report-scoped photos, immutable pinned template revisions, CameraX, shared `LayoutPlan`, template catalog sample-page preview, bounded DOCX importer, and `PdfDocument` exporter. Do not rebuild these components.
- Current source audit confirms the in-app template builder offers block property controls and an ordered block list, but not a live rendered page. Built-in templates currently share generic list-photo structures. Catalog preview already renders a sample `LayoutPlan`; there is a direct-use path that can bypass it. These are implementation gaps, not completed UX acceptance.
- Camera overlap was reproduced at API36 480×854 / 200% font scale (pre-fix geometry assertion failed) and corrected by moving report context below the preview; focused camera tests pass at 480×854 and 720×1280. G07 remains partial: Project context and physical one-hand/owner review are still pending; see `docs/v2-execution/COUNCIL_G07.md`.
- Initial G00 preflight listed `emulator-5554` and its guest-shell probe timed out; that initial result remains a historical blocker record. Later API36 evidence used the disposable `emulator-5560`, including app-home screenshot/logcat, product-path PDF matrix and focused Perfetto run; see the G00 and G08 evidence paths below. No physical phone was accessed.

## 4. Work performed in this checkpoint

- Read the full overnight goal and `todo-v2.md`; read the V1 TODO, BMAD PRD/UX/architecture/ADRs/epics/sprint state, existing audits and current implementation areas relevant to Room, camera, templates and PDF.
- Verified the isolated workspace and relevant source artifacts; did not change product source, database, schema, dependencies or app data.
- Added a transparent authorization record to `todo-v2.md` in the isolated copy and prepared the BMAD execution spec. No tests were run, so there are no current PASS results.

## 5. Gates and next action

| Gate | Current status | Evidence / constraint |
|---|---|---|
| V1 Gate 0 | Historical PASS; not rerun | Existing Gate-0 evidence; no new APK proof |
| V1 Gate 1 | APPROVED WITH CONDITIONS | Existing Council/ADR record; do not upgrade |
| V1 Gate 2 | IN_PROGRESS | Existing checklist and execution state; keep unchanged |
| V2-G00 | EVIDENCE READY; owner review pending | Baseline and runtime evidence exists; required review remains open. |
| V2-G01 | IN PROGRESS | Product decision records and BMAD traceability remain incomplete; owner-only decisions are not inferred. |
| V2-G02 | IN PROGRESS — fixture-only candidate | V2-02-10 disposable Room-v7 WAL checkpoint/close/copy/quick_check/Room reopen passed (`OK (1 test)`); V2-02-12 recovery plan recorded. `user_version` remains 7; no Room v8 or real DB. V2-02-01 provenance, V2-02-09 low-storage, supported-version migrations, post-commit recovery, and owner schema/backfill decisions remain open. | Continue safe isolated fixtures only; no production schema/real DB. |
| V2-G03 | BLOCKED BY G02 | No production Project model/navigation; must follow safe migration acceptance. |
| V2-G04 | IN PROGRESS | Four synthetic layouts/eight PDFs and the test-only Sales small-screen flow are evidenced; V2-04-10 owner baseline selection remains open. |
| V2-G05 | BLOCKED BY G01/G03/G04 | Dynamic fields/product Builder remain gated. |
| V2-G06 | BLOCKED BY G04/G05 | No owner-approved visual baseline; no professional PDF claim. |
| V2-G07 | PARTIAL — API36 evidence | Camera flows are emulator-tested; Project integration, physical ergonomics and hardware tests remain open/deferred. |
| V2-G08 | NOT STARTED | Unique-photo product exporter benchmark not run; retain its G01 dependency. |
| V2-G09 | BLOCKED BY INTEGRATION | Historical 190-test aggregate remains 143 PASS/37 FAIL/10 SKIP; no current full regression claimed. |
| V2-G10 | BLOCKED BY G09 | Release/owner/external checks are pending. |

**Next exact action:** continue only remaining independent, non-destructive G02 evidence and source-of-truth traceability. Keep Room v7, no low-storage disk fill, no real database, no G03 rollout, and no schema v8 until the required acceptance/owner approval. Keep G04 `IN PROGRESS` pending owner baseline selection, G05/G06 gated, physical tests deferred, and V1 Gate 2 `IN_PROGRESS`.

## 6. Artifact state

- Product debug APK remained `UP-TO-DATE` in the latest G02 build: `app/build/outputs/apk/debug/app-debug.apk`, 19,215,078 bytes, SHA-256 `074e37e00836c9ad8f2d447cb39dfd64d46e91cae74d9604fc7d7d0f018a7be2`. AndroidTest APK rebuilt: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`, 3,438,326 bytes, SHA-256 `9b1d2c61a0867794d39cbe4ca36a2a33bf519de8764bb342c9266d272d49f5ac`. Both update installs returned `Success`.
- New synthetic PDFs: eight current-engine outputs and rendered pages remain under `test-results/v2-g04/template-prototype-api36/final-output/`; per-design page counts/bytes are in `docs/v2-execution/PDF_VISUAL_BASELINE.md`.
- New UI/runtime evidence: `test-results/v2-g04/template-prototype-api36/instrumentation-flow-480x854-final-evidence.log` (`OK (1 test)`); catalog, sample preview, title edit, block reorder/editor viewport screenshots and the saved text artifact are under `test-results/v2-g04/template-prototype-api36/flow-final-evidence/`. Raw `logcat-flow-final.txt` has no fatal-pattern matches.
- Build/install/viewport logs: `test-results/v2-g04/template-prototype-api36/{build-flow-final-evidence.log,install-flow-final-evidence.log,viewport-set-flow-final-evidence.txt,viewport-reset-flow-final-evidence.txt,viewport-after-flow-final-evidence.txt}`. Earlier assertion diagnostics remain retained.
- Migration test evidence: `test-results/v2-g02/migration-g02-02-06-{build-final.log,install-final.log,instrumentation-final.log,adb-devices.txt,api.txt,display.txt,adb-version.txt,logcat.txt}`; final class result `OK (5 tests)`. The first compile and first empty-fixture run failed for documented test-harness reasons; their logs remain beside the successful retry.
- V2-02-01 inventory: `test-results/v2-g02/v2-02-01-baseline-inventory.txt`; schema export identities/file hashes captured, but committed-baseline equivalence remains unverified because working files lack HEAD blobs and build config differs from the index.
- No Git commit was made; mixed existing work remains uncommitted and untouched. No reset, clean, push, publication, physical device or user data operation occurred.

## Latest checkpoint — 2026-10-28 01:37 +07 (host-reported)

### Actual execution

- Workspace remains `C:\Users\jonatan\Documents\FotoLapor-overnight`, isolated from the original `C:\Users\jonatan\Documents\FotoLapor`. Baseline HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`; pre-existing dirty work was preserved. No reset/clean/stash/rebase/commit/push.
- Used only `emulator-5560` for the current API36 run; it was API 36 x86_64 at 720×1280. Another emulator appeared in ADB listing but was not selected. Physical Infinix was not accessed.
- Built app and test APK successfully: `test-results/v2-g07/camera-context-layout-green-build.log`. Debug APK `app/build/outputs/apk/debug/app-debug.apk`; package `com.fotolapor.poc`; 18,514,832 bytes; SHA-256 `51bbd1cbb1093492f86453d75246c68bf1dd2761f0e8f07e7ed006661133f218`. Both installed via `adb install -r`, retaining app data.
- Launched actual `ReportHomeActivity`: `Status: ok`, cold launch 1043 ms (`test-results/v2-g07/final-app-launch.log`). Settled Home UI screenshot: `test-results/v2-g07/final-app-home-settled.png`. Captured logcat has no `FATAL EXCEPTION`, fatal signal, or `am_crash` matches.

### Verified camera work

- On API36 at 480×854 and 200% font scale, the pre-fix geometric assertion failed as expected: preview `Rect(24,268–456,748)` overlapped context `Rect(40,284–440,732)`. RED evidence: `test-results/v2-g07/camera-context-overlap-red-instrumentation.log`; pre-fix screenshot: `camera-small-viewport-live.png`.
- Minimal production change: `app/src/main/java/com/fotolapor/poc/report/CameraCaptureScreen.kt` now renders `CameraReportContext` below the camera preview instead of inside its Box. CameraX lifecycle/binding, 240dp/FILL_CENTER preview, permission, capture logic, database, template, and PDF engine are unchanged.
- Camera accessibility test `cameraControlsRemainAccessibleAt200PercentFontScale`: `OK (1 test)` at 480×854 and again at 720×1280. The geometry assertion proves preview/context separation; shutter/back semantic targets, count and live preview remain checked. Logs: `camera-streaming-visibility-instrumentation.log`, `camera-context-layout-standard-instrumentation.log`; screenshots: `camera-small-viewport-live-after-fix.png`, `camera-small-viewport-controls-after-fix.png`, `camera-standard-viewport-live-after-fix.png`, `camera-standard-viewport-controls-after-fix.png`.
- Camera capture/data integrity test `cameraCaptureIsCommittedToPinnedActiveReportWithoutRewritingSource`: `OK (1 test)`; cancellation test `leavingCameraDuringCaptureLeavesNoPendingFileOrBrokenPhotoRow`: `OK (1 test)`; photo auto-order test `cameraCaptureStatusUsesSharedAutoOrderAfterCommit`: `OK (1 test)`. Results: `camera-capture-scroll-regression-result.log`, `camera-cancel-selector-regression.log`, `camera-auto-order-selector-regression.log`. Corresponding current screenshots are in `test-results/v2-g07/`.
- Initial direct-text test flows failed before the stream state; tests now scroll using the existing `open-camera` tag and wait for async streaming. Failed logs are retained. Assertions were not removed or weakened; the suite reports failures as test-sequence issues only where evidence supports that classification.
- Earlier real one-photo product PDF remains `test-results/v2-g07/one-photo-report.pdf` (430,059 bytes, SHA-256 `585c2090b6c12b5ccf50b9470034392e129dcbd342b84a05cbb21f5a82c66c11`), with rendered page `one-photo-pdf-page-1.png` and `Generated with FotoLapor`. It predates the camera-only layout change; PDF code was not changed. It is not the 20-photo DOCX Gate 2 acceptance POC.

### Migration evidence and current gates

- `ProjectMigrationDesignInstrumentedTest`: `OK (3 tests)` on synthetic Room-v7 fixtures and test-only SQL, including injected rollback. This is **not** a registered Room `Migration(7,8)`, leaves Room identity/user_version at v7, and does not close G02 or V1 Gate 2.
- Historical API36 aggregate remains 190 tests: 143 PASS, 37 FAIL, 10 SKIP. It was not rerun. No full regression suite was run for this focused change.
- V1 Gate 2: `IN_PROGRESS`; physical tests: `DEFERRED — OWNER APPROVED`.
- V2-G00: evidence ready, owner review pending. V2-G01: decisions/mapping incomplete. V2-G02: fixture-only POC partial. V2-G03 blocked by G02/decisions. V2-G07: targeted camera layout defect fixed; gate remains partial. G04/G08 not started; downstream gates remain open/blocked. **No V2 gate is PASS.**
- `todo-v2.md` now marks only V2-00-07 and V2-07-01..03 evidence-backed tasks complete; acceptance text unchanged. V1 `todo.txt` unchanged. Updated Council evidence: `docs/v2-execution/COUNCIL_G07.md`; status: `docs/v2-execution/STATUS.md`; detailed run evidence: `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/EVIDENCE_MANIFEST.md`.

### Remaining permitted work / blockers

- Camera work still open: project context requires Project integration; rotation and portrait/landscape EXIF, alternate navigation modes, quick multi-capture/switch/reopen, one-hand review, and physical hardware are unverified. Owner visual sign-off is not inferred from emulator screenshots.
- V2 project migration cannot become production code until schema/backfill decisions and the required all-version fixture/backup/recovery evidence are complete. Keep Room v7 and real user databases untouched.
- Current next action: continue only eligible G07 checks or isolated decision-independent evidence; then reconcile remaining V2-G01 decisions before G02/G03/G04-dependent work. Do not call FotoLapor MVP complete or release-ready.

## Latest checkpoint — 2026-10-28 03:16 +07 (host-reported)

- Device: explicit `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API36 x86_64. Physical device was not accessed.
- App/test build succeeded; both update installs returned `Success`. APK `app/build/outputs/apk/debug/app-debug.apk`, 18,514,832 bytes, SHA-256 `B5D0A437CE8922A898757A2C8C06368DF439F2C4C13E4740B3550E77097EFABE`. Logs: `test-results/v2-g07/camera-landscape-cancel-semantic-20261028-0316/{build-log.txt,app-install.log,test-install.log}`.
- Focused `ReportHomeInstrumentedTest#leavingCameraDuringCaptureLeavesNoPendingFileOrBrokenPhotoRow` returned `OK (1 test)` in 13.695 s. It rotates during active camera, confirms the streaming-only state, scrolls to capture, observes pending capture, exits before commit, verifies temp cleanup/no broken row, and preserves active Report ID. Log: `test-results/v2-g07/camera-landscape-cancel-semantic-20261028-0316/instrumentation.log`.
- Earlier timeout was an offscreen `assertIsDisplayed()` false negative, not a confirmed CameraX stream failure. `camera-preview-streaming` is composed only when `previewStreaming == true`; the corrected test checks existence and still executes capture/cancel assertions. The failed screenshot/log remain in `test-results/v2-g07/landscape-cancel-preview-diagnostic-20261028-030908/`.
- Portrait/landscape EXIF and source-hash checks passed under `test-results/v2-g07/orientation-validation-20261028-030302/`; inspected landscape screenshot: `test-results/v2-g07/clean-focused-20261028-025617/screenshots/additional_test_output/camera-landscape-capture-api36.png`.
- No production behavior changed in this checkpoint. V2-G07 remains partial; V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`; no V2 gate PASS.
- Continue only eligible G07-05/G07-07 camera accessibility work. Project context awaits G02/G03; G08 is not eligible while G01 is unresolved.

## Latest checkpoint — 2026-10-28 03:29 +07 (host-reported)

- Used only explicit API36 emulator `emulator-5560`; physical phone remained untouched. `cameraControlsRemainAccessibleAt200PercentFontScale` passed under gesture (`navigation_mode=2`, `OK (1 test)`) and three-button (`navigation_mode=0`, `OK (1 test)`), both at 720×1280 / 200%.
- Saved mode screenshots, instrumentation logs, setting/overlay state and a side-by-side screenshot at `test-results/v2-g07/camera-nav-modes-api36-20261028-032310/`. System navigation was restored and verified as gestural mode `2` after testing.
- V2-07-07 is evidence-backed complete; 07-04 Project context, 07-05 one-hand/photo review and 07-08 multiple-capture/report-switch/reopen remain open. 07-06 remains complete. V2-G07 remains partial; V1 Gate 2 remains `IN_PROGRESS`; no V2 gate is PASS.
- Existing 480×854 and 720×1280 / 200% focused runs plus default-scale camera runtime evidence supply viewport/font coverage. Camera IME is N/A: there is no editable camera field and code clears focus/hides keyboard on entry. Compose semantics were tested, but actual spoken TalkBack and physical one-handed ergonomics were not.
- No product source, database, app data, V1 `todo.txt`, migration, dependency, physical device, Git index or remote changed. No full regression suite was rerun.
- **Next eligible work:** inspect existing coverage for 07-05 and 07-08, then run only missing camera tests that do not depend on Project integration; do not start G08 while G01 is unresolved.

## Latest checkpoint — V2-07-08 camera/report association after process restart — 2026-10-28 04:02 +07

### Verified result

- Completed only `todo-v2.md` V2-07-08; its acceptance text is unchanged. The focused API36 instrumented flow created two isolated Reports, captured two photos to A and one to B, switched between Reports, returned to A, force-stopped the app process, reopened both, and verified the same photo/report associations and active Report after restart.
- Device: explicit `emulator-5560`, API36, 720×1280. ADB also listed `emulator-5554`, but it was not targeted. Emulator virtual camera only; no physical phone/USB/Wireless ADB/Android MCP access.
- Build `:app:assembleDebugAndroidTest --console=plain`: `BUILD SUCCESSFUL`; evidence `test-results/v2-g07/camera-multi-report-restart-api36/dde06ad63ef44019aa5be21263645b63/build-lazy-list-verification.log`. Test APK update install: `Success`.
- Focused `capture` phase: `OK (1 test)`, 24.27 s. Focused `verify` phase after `adb -s emulator-5560 shell am force-stop com.fotolapor.poc`: `OK (1 test)`, 5.284 s. No full regression suite was run.
- The two snapshot TSV files are byte-identical; verified original SHA-256/byte sizes/paths and derivative existence after restart. All isolated DB/WAL/SHM/media/template fixture paths were absent after cleanup.
- Evidence index and results: `test-results/v2-g07/camera-multi-report-restart-api36/5697f0b4da974a838962eacc57fc5b80/verification.md`; screenshots, logs and before/after snapshots are beneath the same directory. Screenshots of the camera, dashboard and reopened Reports were visually inspected. `logcat-androidruntime.txt` retained.

### Implementation and audit

- Added test-only flow in `app/src/androidTest/java/com/fotolapor/poc/report/CameraMultiReportRestartInstrumentedTest.kt`. No production source, Room schema, PDF engine, app database, user data or dependency changed.
- Earlier test failures were selector/lazy-list navigation issues; the retained restart-failure screenshot showed Reports persisted, including Report A below the initially visible list row. Stable `report-row-<id>` scrolling fixed the test; no product regression was reproduced. A transient missing-import build failure was corrected. One unfiltered instrumentation launch was canceled after its missing class filter was noticed; it is not counted as a suite run. Failure logs remain in the `dde06...` diagnostic directory.
- Updated the project-copy `todo-v2.md` V2-07-08 checkbox with evidence, appended execution state and Council notes. V2-G07 remains `PARTIAL`; V2-07-04 Project context, V2-07-05 one-hand/photo review and physical checks remain open. V1 Gate 2 stays `IN_PROGRESS`; no V2 gate is PASS; physical tests are `DEFERRED — OWNER APPROVED`.
- No new product APK or PDF was generated in this milestone. The existing debug app APK was reused; the AndroidTest APK was rebuilt. No commit was made because the isolated checkout contains pre-existing mixed staged/unstaged/untracked work; current HEAD is `05411087d4d045bf61b6ad76f21ee18447a71d60`. The original project directory remains untouched.

**Next eligible work:** V2-07-05 emulator checks for camera controls and photo review; physical one-handed ergonomics stay deferred. V2-07-04 awaits G02/G03. Keep G07 partial, V1 Gate 2 in progress, and G08 pending its G01 dependency.
## Latest checkpoint — V2-07-05 camera controls / photo review — 2026-10-28 04:18 +07

### Verified emulator work

- Requirement: exact V2-07-05 acceptance wording is unchanged in `todo-v2.md`. A screenshot and source audit showed no direct photo-review action on the camera screen; the only existing `Kembali ke laporan` action followed dynamic content and required scrolling.
- TDD RED: `ReportHomeInstrumentedTest#cameraPhotoReviewIsReachableFromCaptureScreenWithoutScrolling` failed because `camera-review-photos` was absent (`test-results/v2-g07/camera-photo-review-api36/instrumentation-red.log`).
- Minimal product change: `app/src/main/java/com/fotolapor/poc/report/CameraCaptureScreen.kt` adds a 48dp-minimum return/review button beside the live photo count. It uses the existing `onBack` route, displays `Kembali` before a capture and `Lihat foto` after one, and does not overlay the camera preview. CameraX, capture/storage, Room, template and PDF code are unchanged.
- Build: `:app:assembleDebug :app:assembleDebugAndroidTest --console=plain` → `BUILD SUCCESSFUL`; app/test installs on explicit `emulator-5560` → `Success`. Debug APK: `app/build/outputs/apk/debug/app-debug.apk`, 19,215,378 bytes, SHA-256 `1124313ac2a65cd65b918e66af8e28816dcb6f08432a5c95fe6016da80103d13`.
- Focused UI: `ReportHomeInstrumentedTest#cameraPhotoReviewIsReachableFromCaptureScreenWithoutScrolling` → `OK (1 test)`, 14.319 s. A real virtual-camera capture increments count; the visible `Lihat foto` action returns to Report detail and the captured preview is found. The test asserts the action is displayed without scrolling, at least 48dp high, and below the live preview.
- Focused accessibility regression: `ReportHomeFontScaleInstrumentedTest#cameraControlsRemainAccessibleAt200PercentFontScale` → `OK (1 test)`, 14.078 s at 480×854 / 200%. Emulator `wm size reset` restored the 720×1280 baseline. Post-test logcat search found no fatal app exception/signal/process-death matches.
- Screenshots were visually inspected: `test-results/v2-g07/camera-photo-review-api36/screenshots/camera-photo-review-action.png`, `camera-photo-review-from-capture.png`, `camera-live-preview-font-scale-200-480x854.png`, `camera-controls-font-scale-200-480x854.png`. Detailed commands/logs/results: `test-results/v2-g07/camera-photo-review-api36/verification.md`.

### Limits and next work

- V2-07-05 is **PARTIAL**, not complete: emulator-visible controls, count, capture and photo review passed; real physical one-hand reach/comfort remains `DEFERRED — OWNER APPROVED`. Its TODO checkbox is deliberately unchecked. No physical Infinix/USB/Wi-Fi/Android MCP access.
- V2-G07 remains `PARTIAL`; Project context V2-07-04 awaits G02/G03. V1 Gate 2 remains `IN_PROGRESS`; no V2 gate is PASS. No PDF was made in this UI milestone; no full regression suite was run.
- Next eligible work: V2-G04 synthetic visual prototype. TODO explicitly marks it as the independent visual track; keep owner sample-design sign-off pending. G08 remains ineligible while G01 is unresolved.
- No commit, push, publish, destructive Git operation, DB/schema/migration/data/template/PDF change. Current HEAD remains `05411087d4d045bf61b6ad76f21ee18447a71d60`; preserve the existing mixed worktree.

## Latest checkpoint — V2-04-08 G04 interaction proof — 2026-10-28 05:07 +07

- Explicit emulator: `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API 36; the small-screen run used 480×854, then `wm size reset` restored 720×1280. The physical Infinix, USB/Wireless ADB, and Android MCP were not accessed.
- The AndroidTest build was `BUILD SUCCESSFUL` in 16 s and update install returned `Success`. `selectedDesignCanBePreviewedEditedReorderedAndSavedLocally` returned `OK (1 test)` in 6.245 s.
- V2-04-08 is checked only for this isolated Sales sample flow; the test saves a local text artifact, not a production template revision. The other three samples remain preview-only. The editor requires scrolling between editing controls and the page preview; the captured post-reorder canvas is partial.
- V2-G04 stays `IN PROGRESS` pending owner selection of the four baseline designs; no product Builder, Room, DB, dependency, or PDF engine was changed. V1 Gate 2 stays `IN_PROGRESS`; physical testing remains `DEFERRED — OWNER APPROVED`; no V2 gate PASS is claimed.
- Next independent work: continue G02 only with synthetic/disposable migration fixtures; do not run migrations on user data and do not begin G05/G06 product changes before their dependencies and owner criteria.

## Latest checkpoint — V2-02-06 fixture validation — 2026-10-28 05:12 +07

- Added and tested only fixture-side cases. API36 `emulator-5560`, 720×1280; the visible ADB inventory contained only two emulators and all commands pinned to `emulator-5560`. No phone, USB or Wireless ADB was used.
- Build `:app:assembleDebugAndroidTest --no-daemon --console=plain` → `BUILD SUCCESSFUL` in 18 s. Install → `Success`. `ProjectMigrationDesignInstrumentedTest` → `OK (5 tests)` in 0.925 s. See the per-command logs under `test-results/v2-g02/`.
- The initial compile failure was a test-source import replacement; the first empty-fixture attempt demonstrated `ReportDatabase.open` is lazy and does not create an empty file until a query. Both root causes were corrected in test setup and the earlier logs retained.
- V2-02-06 is checked only for candidate fixture behavior. Empty-v7 no-seed remains a provisional observation. No Room v8 identity, all-version migration, backup/recovery, production schema, user database, or gate PASS is asserted.
- Next action: audit schema export/version support for V2-02-01 and continue only safe G02 fixtures. Do not start G03 or perform real-data migration.

## Latest checkpoint — V2-02-01 inventory — 2026-10-28 05:16 +07

- Current Room source reports v7 and registers all six contiguous migration edges from v1 to v7. Seven exported JSON schemas were found; their version fields match filenames. Exact identities, SHA-256 and Git object state are in `test-results/v2-g02/v2-02-01-baseline-inventory.txt`.
- The audit found an actual provenance limitation: the Room source and schema exports are untracked, while the app build/version catalog are staged additions with unstaged differences; HEAD has no blobs for these files. V2-02-01 remains partial/unchecked. No index, staged work, or source baseline was altered.
- Next: continue only the already authorized isolated G02 recovery test work; the exact gate is not closed, no production migration ran, and V1 Gate 2 remains `IN_PROGRESS`.

## Latest checkpoint — V2-02-09 recovery boundary and low-storage assessment — 2026-10-28

- Ran `scripts/test-v2-g02-process-restart.ps1` on the explicitly selected API36 emulator `emulator-5560` (`FotoLapor_API36_Overnight`). App and AndroidTest APKs built successfully and installed with `-r`; no app data was cleared.
- The synthetic UUID Room-v7 fixture was populated with Reports, Photos, template revisions, active Report state and synthetic files. An injected failure after candidate staging rolled back; SQLite handles closed before the host force-stopped only the FotoLapor app/test packages. The host verified both process IDs empty before the second instrumentation launch.
- The `prepare` and `verify` phases each returned `OK (1 test)`. Reopen checks matched Report/Photo row digests, template-pin data, `activeReportId`, photo/template/export hashes, `user_version=7`, empty FK check and no candidate tables. A separate class run had five passes and one intentional phase-argument skip; the raw summary is `OK (6 tests)`, not six passed.
- No logcat fatal-pattern match was found. No screenshot or PDF was relevant to this DB-only test. Build/install/phase/process/logcat outputs and artifact hashes are in `test-results/v2-g02/process-restart/dee810d0ee204e8fb77330f6fbb096ac/`; overall evidence is indexed in `docs/v2-execution/MIGRATION_POC_RESULTS.md` and the architecture `EVIDENCE_MANIFEST.md`.
- Low-storage preflight remains untested: the production Room schema is v7, there is no 7→8 migration or available-space preflight, and a disk-fill/quota simulation would not test that missing code. No storage was consumed deliberately. V2-02-09 is still unchecked; V2-G02 and V1 Gate 2 remain `IN_PROGRESS`.
- Council decision: accept only the safe post-rollback/process-stop/reopen subcriterion from the earlier run. The new V2-02-10 WAL experiment accepts only the synthetic database-copy fixture; V2-02-12 records the recovery plan. Active-transaction crash behavior, v8 migration, real/full backup restore, low-storage, all historical migration paths, owner schema/backfill policy and baseline provenance remain unresolved. See `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G02.md`.
- The first harness attempt stopped on PowerShell's handling of Gradle's SDK XML v4 stderr warning; Gradle itself succeeded. Capturing build streams separately fixed the harness. The failed and successful runs are both retained.
- No product source, Room schema, real database, real user data, physical phone, dependency, V1 TODO, Git index, or remote was changed. No destructive or publishing action occurred.

**Next eligible work:** remain inside G02: continue WAL-consistent backup/recovery design and evidence using official SQLite/Room guidance; do not implement or roll out schema v8 without the explicit owner gate.

## Latest checkpoint — V2-02-10/12 WAL backup fixture and recovery plan — 2026-10-28 05:38 +07

- Explicit API36 target: `emulator-5560`, AVD `FotoLapor_API36_Overnight`. No physical device was accessed.
- `scripts/test-v2-g02-wal-backup.ps1` invoked `:app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain`; build succeeded in 16 s, app APK task was up-to-date, both app/test update installs returned `Success`, and focused instrumentation `checkpointedClosedWalV7CopyReopensAndPreservesRows` returned `OK (1 test)` in 0.331 s.
- The synthetic v7 fixture asserted a non-empty committed WAL, successful full checkpoint, close-before-main-file copy, exact source/copy SHA-256 equality, `quick_check=ok`, empty FK check, matching Report/Photo row digests, v7 version, Room-v7 reopen, and active Report ID preservation. Full logcat scan returned no fatal/crash/corruption/disk-full pattern matches.
- Successful evidence: `test-results/v2-g02/wal-copy/45bf7f95ea394e7481187780170e46a3/`; failed test-oracle run and its logcat retained at `test-results/v2-g02/wal-copy/7c83c9b1822c4d709a4d6e21918d27c0/`. Exact source, runner, APK, build, instrumentation and logcat SHA-256 values are in `docs/v2-execution/MIGRATION_POC_RESULTS.md` and the architecture `reviews/EVIDENCE_MANIFEST.md`.
- The assertion failure was corrected because `countForReport` returns active-only counts while one synthetic row is pending deletion. This was not a product bug. Final focused rerun passed.
- V2-02-10 and V2-02-12 task deliverables are checked; V2-G02 remains `IN_PROGRESS` because V2-02-01 provenance, owner decisions, low-storage and migration paths/identity, and post-commit recovery remain open. No Room v8 code or real database. V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`. No screenshot/PDF applies.
- Updated the pre-existing recovery/migration artifacts and canonical BMAD Council review; the duplicate `docs/v2-execution/COUNCIL_G02.md` created during this run was consolidated and removed.
- No production source/schema, real data, dependency, V1 `todo.txt`, Git index, physical device or remote changed. No reset, clean, commit, push or publication.

**Next eligible work:** G01 decision reconciliation is recorded; proceed with the authorized test-only Room 7→8 migration path on disposable fixtures after inspecting the exact Room source/schema and migration test tooling. No real/user database or rollout. Keep G01/G02 and V1 Gate 2 open.

## Latest checkpoint — V2-G01 decision reconciliation — 2026-10-28 05:48 +07

- Recorded the owner-approved Project/Report/Template/Photo invariants and bounded Builder/DOCX/footer scope, plus owner-authorized reversible defaults for minimal Project fields and template-dependent staff-name requiredness. Empty-v7 handling remains provisional; Project reassignment/hard delete, template switching, custom-field persistence, backup policy, and PDF visual approval remain open.
- Added the current owner-decision delta to `docs/v2-execution/DECISIONS.md` and the BMAD `REQUIREMENT_TRACEABILITY_V2.md`; created canonical `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G01.md`. The Council review used five lenses from one orchestrator, not independent reviewers.
- V2-01-01/02/04/06/12 are recorded as decision tasks; V2-01-03 is partial. G01 remains `IN PROGRESS`; no official BMAD Project story ID, ADR approval, or gate PASS is claimed.
- The WAL fixture from the previous checkpoint remains valid; no production source/schema or user data changed. V2-G02 remains `IN_PROGRESS`; V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.
- No Git reset/clean/index mutation/commit/push, physical-device access, publication, or external data upload occurred.

**Next eligible work:** inspect exact Room-v7 entities, generated schemas, migrations and AndroidTest tooling; then implement/test a candidate Room 7→8 migration only on disposable fixtures. Preserve no-real-database and no-rollout boundaries.
 
## Latest checkpoint — V2-G08 product PDF benchmark / 300-High Perfetto — 2026-10-28

### Verified results

- Target was only API36 `FotoLapor_API36_Overnight`, explicit `emulator-5560`; no physical phone, USB, Wireless ADB, or Android MCP was used.
- Fixed seed `2026102801` produced 300 input JPEGs with 300 unique file hashes and 300 unique sampled decoded-pixel signatures; 139 landscape, 161 portrait; 150 detailed and 150 simple; source dimensions span 2.0–11.904 MP.
- The exact product `ProductPdfExporter` matrix has 15 cases (10/20/50/100/300 photos × Economy/Standard/High). Each validates shared-plan order and uniqueness, page count/open of every page, footer pixels on every page, source raster matches for all photos, orientation ratio, and unchanged originals.
- At 300 photos: Economy 77,029,538 bytes / 15.267 s / sampled PSS 471,252 KiB; Standard 131,181,161 bytes / 31.103 s / 738,311 KiB; High 243,488,912 bytes / 58.792 s / 1,408,793 KiB. The 300-High row is an emulator stress result, not a device guarantee.
- A separate focused 300-High export with Perfetto completed `OK (1 test)`; 250 ms `linux.process_stats` sampling recorded 358 `mem.rss` points and a maximum raw counter of 1,539,637,248 bytes = 1,468.3 MiB RSS. The same run's exporter sampler recorded 1,407,527 KiB PSS. Neither is a true peak; RSS and PSS are not interchangeable.
- The 20-photo offline Story 1.10 run saved the PDF through DocumentsUI, matched destination/private PDF SHA, released the URI grant, and displayed the actual Android Sharesheet (`summary.txt`: `OK (1 test)`). The wrapper has `adbProcessExitCode=UNAVAILABLE`.

### Failures and recovery retained

- The initial 15-case run remains `FAIL` for `300-standard` and `300-high`: `SyncFailedException` occurred at test-only rendered-page PNG `FileDescriptor.sync()`, after the product export call. Generated evidence was relocated only after per-file SHA verification. Only the two failing cases were rerun afterward; both passed. No errno was captured, so the report does not assert a proven `ENOSPC`.
- The remote `cat | perfetto` config attempt was rejected as empty; it did not run a PDF case. A direct ADB-stdin config probe succeeded, followed by the actual focused profile.
- The first trace SQL named raw byte counter values `_kb`; this is retained as a diagnostic and superseded by the corrected query using the official bytes-to-MiB conversion.
- The initial Story 1.10 E2E runner launched Gradle from `%TEMP%`; `-WorkingDirectory $projectRoot` fixed the harness, and the same save scenario then passed.

### Artifacts

- Report and Council: `docs/v2-execution/PDF_BENCHMARK_V2.md`, `docs/v2-execution/COUNCIL_G08.md`.
- Matrix and retained failed attempt: `test-results/v2-g08/product-pdf-benchmark/b6f2c88174e842a1a29d8df0530c7e1a/`.
- Recovered benchmark fixture/results/PDFs are on F: as recorded by `test-results/v2-g08/storage-relocation-verification.json`; pixel-content test evidence: `test-results/v2-g08/pixel-content-validation-b6f2c88174e842a1a29d8df0530c7e1a/`.
- Perfetto trace/hash/config/corrected query: `test-results/v2-g08/perfetto-300-high-b6f2c88174e842a1a29d8df0530c7e1a/`.
- Share evidence: `test-results/story-1-10/api36/picker-save-20-photos-20261028-090937/`.

### Status and next work

- V2-08-01..06, 08-09 and 08-10 are marked from their evidence. V2-08-07/08 remain open; there was no compression before/after candidate or quality trial. No production PDF engine/default was changed.
- V2-G08 remains `IN PROGRESS` because G01 is unresolved and the conditional compression/visual comparison tasks and before/after sample remain open. V1 Gate 2 remains `IN_PROGRESS`; no gate was promoted. V2-G02/G03 and other dependencies remain as previously recorded.
- Product `Story 1.10` is separately verified on API36, but this does not close V1 Gate 2. Physical tests remain `DEFERRED — OWNER APPROVED`.
- No product main-source change, database/user-data operation, physical-device action, dependency, Git commit, push, or publication occurred in this checkpoint. Preserve the existing mixed Git state.

**Next permitted action:** obtain the G00 owner scope review, then resolve outstanding G01 product/architecture decisions. The dependency graph leaves no independent V2 implementation/test story currently eligible. V1 Gate 2 remains `IN_PROGRESS`: alternative PDF fidelity is unmeasured with no tested alternative PDF; physical offline verification remains `DEFERRED — OWNER APPROVED`. Do not repeat completed matrices or claim overnight completion/gate PASS.
 
## Resume-ready artifacts

- Existing debug APK in the isolated workspace: `app/build/outputs/apk/debug/app-debug.apk` — 18,635,944 bytes, SHA-256 `B15D9B2CC4BD213250D35423533D5AE065A39C7F47C8E3CF14628B7281F0116D`. This file was fingerprinted from disk, not rebuilt as part of the G08 checkpoint.
- Existing AndroidTest APK: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` — 3,710,439 bytes, SHA-256 `ACA718698079CBA33DFC314EAC3451A250B97C1E2B93CFF7CDC2D1CFAD8DF72A`.
- Product-path 300-photo Standard PDF sample: `F:\Fotolapor-overnight-storage-recovery-b6f2c88174e842a1a29d8df0530c7e1a\device-artifacts-after-host-space-recovery\pdfs\standard-300.pdf` — 151 pages, 131,181,161 bytes, SHA-256 `5597a153a815be17bd90d6602cd313ba3862abe4b6ef2b6bce293c53ddd9a758`. Synthetic benchmark output, not the Gate 2 DOCX fixture PDF; every page was opened by the instrumented validation, selected pages were visually inspected.
- Offline 20-photo save/share screenshot: `test-results/story-1-10/api36/picker-save-20-photos-20261028-090937/screenshots/sharesheet.png`. It is the actual Android Sharesheet, not the app home screen; synthetic fixture only.
- Product matrix/results, failed-run history, screenshots/renders and logs: `test-results/v2-g08/product-pdf-benchmark/b6f2c88174e842a1a29d8df0530c7e1a/`; canonical relocated outputs are on F: and the verified junction is recorded in `test-results/v2-g08/storage-relocation-verification.json`.
- Focused Perfetto trace: `test-results/v2-g08/perfetto-300-high-b6f2c88174e842a1a29d8df0530c7e1a/300-high.perfetto-trace` (SHA-256 `2ba0daa891dd88eb1203c40d20fd0b176d6164e3241290c94544b155bd94a65a`).

## Latest checkpoint — G04 synthetic visual refinement

- Scope: isolated AndroidTest prototype only. AC sign-off moved ahead of photo evidence; construction multi-page sample uses two columns while compact sample retains four. No production PDF engine, template, database, or user data changed.
- API36 `emulator-5560`: test APK build succeeded after storage recovery and update installation succeeded. `final-ac.log`, `final-construction.log`, and `final-generator.log` each report `OK (1 test)`; earlier red failures and the storage failure are retained. Generator verifies eight PDFs, 20 distinct photos per multipage sample, page reopening and footer-region ink; this is not proof of professional quality.
- Evidence: `test-results/v2-g04/sample-layout-refinement-20261028-095749/`; final PDFs and rendered pages under `output-final/g04-template-prototype-run-1793158320652/`. AC final page now includes photos instead of only a signature; construction frames are wider. Selected pages were visually inspected, not every page for visual quality. Owner visual sign-off remains pending.
- `C:` filled completely; `build-final.log` records Gradle `IOException: There is not enough space on the disk`. The ignored `app/build` tree was copied to `F:\Fotolapor-overnight-build-relocation-20261028` and all 4,280 files verified by path, size and SHA-256 before replacing the duplicate with an `app/build` junction. Approximately 119 MB remained free on C at the latest check: further builds risk failure. Preserve the F: target; do not remove it while the junction exists.
- G04 and V1 Gate 2 remain IN PROGRESS; physical testing remains DEFERRED — OWNER APPROVED. The independent eligibility audit noted a tension between the G01→G04 dependency and the overnight instruction explicitly allowing isolated visual prototypes; no downstream product gate is claimed or bypassed. The BMAD renderer integrity halt remains unresolved.
- Next: resolve host disk capacity safely, maintain the junction, reconcile G00/G01 decisions and BMAD workflow integrity, then continue only work allowed by dependencies. Owner visual selection, migration safety and Project assignment remain unresolved.

## Preliminary custom-field storage experiment

- Host-only Python/SQLite synthetic fixture compared keyed rows with versioned JSON using two Reports and two field IDs. Both preserved separate values and pinned identity on reopen and rollback; label change was represented only by an in-memory dictionary. This is not Android Room or real template-revision verification.
- Evidence and limitations: `docs/v2-execution/FIELD_STORAGE_EXPERIMENT.md`. Neither storage model was selected; unknown versions/types, Room migration and revision compatibility remain untested. G01/G05 remain open and no production code or user data changed.

## Storage recheck after owner cleanup

- `Get-PSDrive -Name C,F` reported 18,735,267,840 bytes free on C: and 100,988,751,872 bytes on F:. The disk-full blocker is cleared at this observation; preserve the existing `app/build` junction and its F: target.
- API36 `emulator-5560` responded with SDK 36 and AVD `FotoLapor_API36_Overnight`. No physical device was accessed.
- Rechecked formal gate dependencies and G02 evidence: candidate migration already covers v1–v7 synthetic fixtures, but Project assignment P1, owner schema/backfill approval, full app-data recovery and other documented criteria remain open. G03 still requires G02 PASS; do not launch the candidate against a default/user database or mark a gate PASS.

## Owner-approved Project–Report parallel work — IN PROGRESS

- Owner explicitly approved isolated G03 work in parallel with G02. Exception recorded in BMAD sprint status and `docs/v2-execution/DECISIONS.md`; no gate criteria waived and no real database migration authorized.
- Added explicit Project create/select and Project-scoped draft insertion; export snapshot schema 4 preserves project ID while older schemas decode without inventing a project. The isolated API36 run `project-focused-fix.log` reported 12 passing and one failing test: the UI test used nonexistent `new-report-title`; its actual field is labeled `Judul`. No Project UI PASS is claimed yet.
- On resume, `ReportHomeProjectInstrumentedTest.kt` unexpectedly contained 4,754 NUL bytes. The damaged file was preserved at `test-results/v2-g04/sample-layout-refinement-20261028-095749/project-test-corrupt.bin`; a source-tree scan found no other NUL-containing Kotlin/Java/XML files. The test was reconstructed from the previously read content and corrected to use the actual label. Cause of corruption is unknown. Rebuild/retest the reconstructed test before claiming UI behavior.
- Build logs, previous red snapshot test, instrumentation output and install logs are under `test-results/v2-g04/sample-layout-refinement-20261028-095749/`. G02, G03, V1 Gate 2 and release readiness remain open; no physical device or user database was accessed.

## Project–Report API36 focused evidence

- Owner-approved parallel slice remains **PARTIAL**, not G03 PASS. `ReportRepository.kt` now requires an explicit active Project for report creation, validates it transactionally and rejects report-ID reuse across Projects. `ReportHomeActivity.kt` provides Project creation/selection; `ReportHomeViewModel.kt` passes the selected ID. Historical PDF snapshot schema 1–3 decoding retains an unknown/null Project; schema 4 records it.
- API36 `emulator-5560`: app/test APK builds succeeded. `project-ui-cleanup.log` reports `OK (2 tests)`: an isolated UUID database refuses UI save without a Project, and a created Report references the selected Project. The actual rendered Project screen is `test-results/v2-g04/sample-layout-refinement-20261028-095749/project-ui-evidence.png`. `project-focused-fix.log` contains 10 passing repository tests and two passing export-snapshot tests alongside one earlier UI-test failure. `project-template-migration-regression.log` reports eight tests: seven passed and one expected host-phase assumption skip.
- The new snapshot round-trip failed before schema 4 (`snapshot-project-red.log`) and passed after the fix. Schema 1/2 compatibility tests passed; schema 3 compatibility and full export recovery are not freshly verified. Project UI tests were split into independent guard/create cases after navigation attempts timed out; `project-ui-sync.log` retains the `Ganti template` navigation timeout. Its cause is **unverified** and that navigation path is not claimed PASS.
- `app/build/outputs/apk/debug/app-debug.apk` SHA-256 `29d20eb486cdd1ac077cbda4328226965a8e4724710dec39f99e3bdf1154caf5`. This isolated candidate is not rollout-approved: Project detail, archive, Project-filtered report list, multi-Project switching/restart, comprehensive UI regression, and G02 backup/recovery remain unfinished. Existing v7-to-v8 migration must not run on user data. G02/G03 and V1 Gate 2 remain IN PROGRESS; physical tests deferred.
- Next: diagnose the retained template-navigation timeout with actual UI hierarchy; finish Project detail/filtered report list and archive safeguards, then focused multi-Project/report restart and camera-binding tests. Review the substantial changes before any rollout; preserve all existing dirty work.

## Project-filtered report list — API36 focused evidence

- `ReportHomeActivity.kt` now limits the dashboard report list to the selected Project; with no Project selected, the prior all-reports list remains available. Switching Project does not change `activeReportId`.
- TDD evidence: `project-filter-red.log` showed another Project's report was visible; after the change, `project-filter-green.log` reports `OK (3 tests)` on isolated API36 `emulator-5560`, including a two-Project fixture, no-project save guard and report creation. Build and APK update installations succeeded; logs are in `test-results/v2-g04/sample-layout-refinement-20261028-095749/`.
- Latest debug APK SHA-256 `e889331060d10349e723b2524b76e409b8f30d969e18f56d7332146b10d8dc4e`. This is a narrow dashboard filter, not Project Detail, archive, full restart/E2E, or gate completion. The template-navigation timeout and full G02 recovery/approval remain open; V1 Gate 2 remains IN PROGRESS.

## Template return diagnostic — API36

- Reproduced the previous `Ganti template` test failure with actual screenshot and Compose semantics: after the attempted click, the report form remained visible, the staff field was focused, and the error-feedback viewport had scrolled. Evidence: `template-navigation-diagnostic.log`, `template-navigation-semantics.log`, `project-template-return.png` in `test-results/v2-g04/sample-layout-refinement-20261028-095749/`.
- After waiting for the error, dismissing the keyboard, scrolling the lazy list to the visible button and clicking it, the picker appeared. `template-navigation-retest.log` reports `OK (1 test)`; `project-template-return-retest.png` was visually inspected. The full focused Project UI class returned `OK (4 tests)` in `project-ui-navigation-regression.log`.
- This isolates the test sequence/viewport interaction; the exact cause of the original missed click is not conclusively proven. No production navigation code was changed and this is not a general accessibility or UX PASS. Project Detail, archive, restart/E2E and G02 recovery remain open; V1 Gate 2 stays IN PROGRESS.

## G03 archive-first Project workflow — API36

- Added `ReportDao.archivedProjects`/`setProjectArchived` and repository wrappers; `ReportHomeActivity` now has explicit archive confirmation, archived-project listing/selection, restore, and refuses new Report creation while archived. Archive is only a Project flag change; no cascading deletes or schema/data migration.
- Isolated API36 `emulator-5560` build succeeded (`project-archive-photo-build.log`). The focused full `ReportHomeProjectInstrumentedTest` returned `OK (5 tests)` (`project-archive-photo-test.log`). The archive case verifies Report association, synthetic photo record + relative path remain, Report can be selected/seen under archived Project, restore works, and `activeReportId` is unchanged. Visual evidence inspected: `project-archive-access.png`.
- First red test did not find archive UI (expected before implementation). First green run exposed missing debug test DAO forwarding and then a temporary source placement error; both retained as evidence (`project-archive-red.log`, `project-archive-green.log`, `project-archive-rebuild.log`). Explicit forwards added; final build and focused class passed.
- Canonical Downloads `todo-v2.md` marks V2-03-11 implementation only with a note that the proof is partial. No G03 gate acceptance, V2-G02 migration, V1 Gate 2, or release status promoted. Owner-approved isolated parallel work only; no physical device/default DB touched.
- Remaining G03 work includes Project Detail, last-Project persistence/Quick Add, 10-Report/multiple-template cases, restart/back/capture flow and broader migration/E2E evidence. Next: implement Project Detail by reusing actual Report list/detail functions; avoid a duplicate report surface.

## Last Project, Project Detail, and nested Back — API36

- `PreferenceLastProjectStore` uses a separate `last_project_id` key in the existing local DataStore. Active Project selection/creation persists context; start/reload restores it only if still active; archiving clears last-project shortcut. `activeReportId` remains unchanged.
- Project Detail now includes the scoped, shared Report card list. Cards show pinned template name, date/status and asynchronously loaded photo count. Create action is disabled for archived Projects. Existing report rows open Report Detail.
- A focused nested Back test first failed on verified state ordering (Back closed Project Detail while Report Detail remained open). Reordered Back handling so first Back returns to Project Detail and second to Project list. Final API36 focused class `ReportHomeProjectInstrumentedTest` returned `OK (7 tests)`, exact log `test-results/v2-g04/sample-layout-refinement-20261028-095749/project-all-final.log`; build `project-all-final-build.log`; screenshot `project-detail.png`; filtered AndroidRuntime/application error capture empty. The screenshot shows the Project title, 1 report, create action and a scoped report card with template/date/photo count/status.
- `project-archive-access.png` shows an archived report accessible, and the same regression checks the synthetic photo record/path, restore, and unchanged active report. Archive review found no actionable defect. Project Detail reviewer withdrew a finding after confirming cards render in the shared LazyColumn.
- Canonical Downloads `todo-v2.md` now marks V2-03-04/05/11 implementation with explicit evidence/limitations; this does not pass G03. Cold process restart, Camera E2E, 10-report/template-revision case, G02 migration proof, Council G03 and V1 Gate 2 criteria remain open. Physical-device testing remains DEFERRED — OWNER APPROVED.
- Next: inspect actual V2-03-06/07 template preview flow; existing `TemplateCatalogPreviewScreen` may already satisfy much of it. Do not duplicate or rewrite the preview engine.
## Template selection must preview before report creation — API36

- `TemplateSelectionFlow.kt` now has one action per built-in/custom template row, labeled as an example/preview action. Tapping opens the existing `TemplateCatalogPreviewScreen`; only its `Gunakan template` CTA exits to Report Fill. Removed the previous parallel “use directly” picker action. Preview engine, DOCX importer, PDF renderer, database, templates and Settings were not changed.
- Red evidence: `template-direct-use-red4.log` timed out at the expected preview assertion on the pre-fix flow. Final debug + androidTest builds succeeded in `template-preview-final-build.log`; both APKs installed on API36 `emulator-5560`. `TemplateLibraryInstrumentedTest` returned `OK (2 tests)` in `template-preview-final-tests.log`; it covers built-in/custom preview, preview-back with no Report row, explicit Use reaching Report Fill without creating a Report, and category filtering. `ReportHomeProjectInstrumentedTest` returned `OK (7 tests)` in `template-preview-final-project-tests.log`, including Report creation tied to selected Project. Preview screenshots were pulled and visually inspected: `template-preview-screenshots/story25-builtin-template-preview.png`, `story25-builtin-template-preview-footer.png`, `story25-custom-template-preview.png`, `story25-custom-template-preview-footer.png`; the page/footer image visibly includes `Generated with FotoLapor`.
- Historical/related failures retained, not hidden: `report-home-preview-first-focused2.log` shows `emptyFlowCreatesOnePinnedDraftAndRendersItInTheList` still fails waiting for `Lanjutkan laporan aktif`; that legacy fixture does not establish a Project and needs requirement-aligned reproduction. The same run's `systemBackStepsThroughFormAndPickerBeforeLeavingList` failed expecting picker after back; `back-state-semantics.log` shows the form remained. Exact cause of this back-dispatch mismatch remains unverified. Template-preview explicit Back, no-Report invariant and explicit Use are covered by the passing TemplateLibrary tests. Do not claim general system-back acceptance or V2-03-12.
- Canonical `C:\\Users\\jonatan\\Downloads\\todo-v2.md` marks only V2-03-06/07 with these focused proof paths. No Gate is promoted. V2-G02, V2-G03 overall acceptance and V1 Gate 2 remain IN_PROGRESS; physical device remains `DEFERRED — OWNER APPROVED`.
- Final APK SHA-256: `app/build/outputs/apk/debug/app-debug.apk` = `914663e8d09b28d3ae587dd94b94f903573acd955d3b2b6404d903319838eac7`; AndroidTest APK = `915853bd5de5e2a648e2435b09c980b361168dc199616e3ee0409f8acf0a73de`. Install evidence: `template-preview-final-app-install.log`, `template-preview-final-test-install.log`.
- Next: inspect 03-08 creation/pinned-template behavior and 03-09 Report Detail scope with existing Project/Report screens; keep migration and PDF/DOCX engines untouched.
 
## Project-aware Report Detail — API36

- `ReportHomeActivity.kt` adds a parent Project breadcrumb to the existing Report Detail; selecting it opens Project Detail without changing the active report or data ownership.
- Focused API36 `ReportHomeProjectInstrumentedTest#openingProjectShowsItsReportContextAndCreateAction` passes `OK (1 test)` in `test-results/v2-g04/sample-layout-refinement-20261028-095749/report-detail-photos-test.log`. It verifies breadcrumb/back-to-parent route, report identity and metadata, two synthetic ordered rows, import action, preview and PDF-export surface. The focused test does not choose actual image files or create PDF; existing separate 20-photo PDF E2E evidence is cited in canonical `Downloads/todo-v2.md`.
- Build succeeded; test APK installed; emulator screenshot `report-detail-project-aware.png` inspected. APK hashes: debug `5343aa820763a92e877c6a507a27f1865a14d07ca4f850ad73d8593671ccaef1`, AndroidTest `0162d6b07712e844f0f4fc565638528b7b3933e479aea561da1b8d25108e63b6`.
- No schema/migration, camera, photo ownership, template snapshot, PDF engine or Settings changes. G03/G02 and V1 Gate 2 remain IN_PROGRESS; do not infer their completion from this screen.
 
## Project-bound Report creation and template pin — API36

- The existing creation flow now has stronger permanent instrumentation assertions; no product code changed. `ReportHomeProjectInstrumentedTest#createdReportUsesSelectedProject` verifies exactly one saved Report, its selected Project, and pinned template ID/schema/content revision/hash against the chosen built-in definition.
- API36 `emulator-5560`: `OK (1 test)`; test build succeeded and APK install succeeded. Evidence: `test-results/v2-g04/sample-layout-refinement-20261028-095749/report-create-pin-{build,test,install}.log`.
- Canonical TODO marks V2-03-08 implementation proof only. G03 and V1 Gate 2 remain open; no user/default DB or migration touched.
 
## Project switching preserves camera Report destination — API36

- Existing `openDashboardCamera()` routes using the active Report ID, not the selected Project. `ReportHomeProjectInstrumentedTest#selectingProjectShowsOnlyItsReportsWithoutChangingActiveReport` now verifies switching visible context to Alpha while Beta remains the active Report, then the dashboard camera opens with title `Report Beta` and the active ID remains Beta.
- API36 focused result `OK (1 test)`; build and update install succeeded. Evidence: `test-results/v2-g04/sample-layout-refinement-20261028-095749/project-camera-authority-final-{build,test,install}.log`; screenshot `project-switch-active-camera.png`.
- Screenshot shows the CameraX preview still connecting. This proves route identity only; no camera stream or capture PASS. No physical device was used.
 
## V2-03-12 Project/Report process restart — API36

- Final runner: `scripts/test-v2-03-12-project-report-restart.ps1 -Serial emulator-5554`; exit 0. Existing AVD `FotoLapor_API36_Overnight`, API36; no physical handset or app-data wipe.
- Isolated seed and verify instrumentation phases each returned `OK (1 test)`. The runner force-stopped the app and test packages, verified both PIDs absent, then relaunched verification. Persisted Project Alpha, active Report Beta, scoped Report visibility, camera destination and nested Back assertions passed.
- Evidence manifest, actual screenshots, logs and APK hashes: `test-results/v2-g03/project-report-restart/4ff962f7ec9b4fc3ac7b45571b22d37f/verification.md`. The camera preview still displays “Menghubungkan ke kamera…”; no CameraX capture claim.
- PowerShell/ADB stream handling was fixed after two retained runner failures; the final verified run is the one referenced above. The AVD required a nondestructive cold start and serial changed from 5560 to 5554.
- Canonical `C:\Users\jonatan\Downloads\todo-v2.md` marks only V2-03-12 complete. V2-G02/G03 and V1 Gate 2 remain open; physical checks remain deferred by owner approval. Next eligible work: V2-03-13, two Projects / ten Reports / distinct pinned templates / draft-cancel-edit isolation.

## V2-03-13 two-Project / ten-Report usability flow — API36

- Focused test `ReportHomeProjectInstrumentedTest#twoProjectsAndTenReportsKeepDraftCancellationAndEditsScoped`: `OK (1 test)` (20.244 s), with successful focused AndroidTest build/install on API36 emulator.
- Alpha contains ten synthetic Reports across multiple pinned built-in templates; Beta contains one. The test verifies project-scoped rows/counts, each Alpha revision pin (ID/schema/revision/hash), no row on canceled create, AC draft association/active selection, and edits confined to that draft.
- Inspected screenshots: `test-results/v2-g03/project-report-usability/retry2/two-projects-beta-one-report.png`, `two-projects-alpha-ten-reports-at-detail-entry.png`, `two-projects-alpha-ten-reports-list-scrolled.png`, `two-projects-ten-reports-after-draft-edit.png`. Logs and reproducible result are indexed at `test-results/v2-g03/project-report-usability/retry2/verification.md`. Log scan found no fatal crash or app-ANR matches.
- First run's uncomposed LazyColumn selector failure is preserved; test now scrolls the list into composition before querying and the unchanged behavioral assertions pass. No production code changed.
- Canonical `C:\\Users\\jonatan\\Downloads\\todo-v2.md` marks V2-03-13 verified for this scenario only. No gate transition: template sharing/source update stability, complete photo ownership/restart/capture flow, legacy migration, full archive coverage and Council G03 remain outstanding; V2-G02/G03 and V1 Gate 2 remain open. Physical testing remains owner-deferred.
- Next permitted work must be selected from the exact V2 dependency/authorization graph; no G03 or overall MVP completion claim.

## V2-07-04 active Project identity in Camera — API36

- `CameraCaptureScreen` now shows `Proyek: <name>` from the active camera Report's parent Project. `ReportHomeActivity` resolves by `cameraReport.projectId` across active/archived Project lists; missing lookup displays `Proyek tidak tersedia`. Camera destination/activeReportId and capture routing are unchanged.
- Red/green evidence: the new label assertion failed before implementation (`test-project-context-red.log`); a first build caught an unpropagated parameter in the permission-denied branch and that failure is retained. The corrected `:app:assembleDebug :app:assembleDebugAndroidTest` build succeeded; app and test APK update installs succeeded. 100% and 200% font-scale focused tests both `OK (1 test)`; active Report ID and expected Project label asserted.
- Refreshed API36 screenshots inspected at both scales, including controls/review. No preview/context overlap. At 200%, content wraps and scrolls; tested shutter/count/review remain reachable. Logcat scan found no fatal crash/ANR matches.
- Exact source, test files, APK hashes, commands and evidence: `test-results/v2-g07/camera-overlap-recheck-20261028/verification.md`. Council chose minimal label addition, not CameraX rewrite. No migration/schema/PDF changes.
- Canonical Downloads `todo-v2.md` marks V2-07-04 only. V2-07-05 (one-hand/useability), 07-06 orientation, 07-07 broader matrix and 07-08 multi-capture remain. No G07/G03/G02/V1 Gate 2 pass; physical tests remain owner-deferred.

## V2-07-05 partial — camera back navigation and target size

- Added focused assertions for the camera's `Kembali ke laporan`: visible, >=48dp, exits the camera screen, and leaves active Report ID intact. The tests also retain shutter >=56dp and photo count/review reachability checks at 100%/200% font scales.
- AndroidTest build succeeded, update install succeeded, both API36 tests `OK (1 test)`, latest controls screenshots inspected, and logcat scan has no fatal/app-ANR matches. Details: `test-results/v2-g07/camera-overlap-recheck-20261028/verification.md`.
- Partial only. Emulator cannot establish physical one-hand reach/comfort. Canonical V2-07-05 remains unchecked; no gate transition. Continue with remaining camera criteria only where emulator evidence is valid; physical ergonomics remain deferred.

## Owner clarification — in-app Timestamp Camera-style CameraX — API36

- Owner clarified the intended camera experience using Timestamp Camera screenshots: a real in-app CameraX viewfinder with live date/time overlay and familiar capture controls. Android's external camera app is not the target.
- `CameraCaptureScreen.kt` now uses a full-viewport `PreviewView`, Project/Report header, timestamp watermark overlay, shutter, photo review/count, compact back affordance and responsive status label. `BuiltInTemplates.kt` enables the time row for newly created built-in Reports; existing Report settings remain pinned. No additional dependency, system-camera intent, schema change or external camera feature was added.
- API36 build succeeded. Focused tests: 100% layout 1/1, 200% font-scale layout 1/1, portrait/landscape CameraX capture with EXIF/source-hash/active-Report checks 1/1. Screenshots: `test-results/v2-g07/timestamp-camera-api36/camera-layout-100-percent-final.png`, `camera-layout-200-percent-final.png`, `camera-capture-portrait-final.png`, `camera-capture-landscape-final.png`. Full commands, APK hash, logs and limitations: `test-results/v2-g07/timestamp-camera-api36/verification.md`.
- Inspected screenshots show date and live time on the preview; 200% font screenshot keeps titles and controls in the viewport. The AVD exposes only one virtual back camera; CameraX's missing-front-camera warning is expected and did not prevent streaming/capture. No physical handset test.
- Update the canonical `C:\\Users\\jonatan\\Downloads\\todo-v2.md` only for evidence-backed V2-07-03 implementation; leave V2-07-05/07 and all gate status unresolved where criteria remain. V2-G07 remains partial; V1 Gate 2 remains `IN_PROGRESS`; physical tests remain deferred. No commit, push or release.
