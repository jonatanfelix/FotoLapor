# FotoLapor V2 — Evidence Manifest

**Purpose:** distinguish the initial G00 baseline snapshot from later evidence checkpoints. This manifest is not a product test report and grants no implementation permission.

## Initial G00 audit snapshot — 2026-10-27 (later checkpoints are appended below)

```yaml
roadmap:
  path: 'C:\Users\jonatan\Downloads\todo-v2.md'
  line_count: 802
  line_count_at_initial_read: 800
  sha256: 'D325D6359B1E2A074DB16DF6BEF8AC51335D1F140D48F8B4A9274CC83E593D07'
  sha256_before_g08_status_update: 'E452900444703E4D9BA02B436E75CE281F7419B582FF095D7A2BF2E12D4DA13F'
  sha256_before_v2_00_07_mark: 'AE5BB468924B299DEE1A822E0170C28A11F0D713297531232D657AB35BFB2234'
  sha256_before_g00_log_row: 'F9A96403E9373E68558C6EBFE43A70DB9A1105400C1F49304270EE5EDA01BD20'
  sha256_before_status_update: '621993684691ECB1BD72C2B4FFB26C77CF005501C0F25B17F85FB4AECDBB28DE'
  roadmap_status_update: 'marked V2-00-07 and V2-08-01..06/09/10 plus G08 acceptance items; added G00-07 and G08 progress rows; V2-08-07/08 and all gate approvals remain open; acceptance wording unchanged'
  repository_root_copy: 'absent in original project root; separate execution copy exists at C:\Users\jonatan\Documents\FotoLapor-overnight\todo-v2.md; canonical remains Downloads path'
  acceptance_criteria_changed: false
working_tree_pre_evidence_docs: 'dirty; 101 porcelain rows; 27 staged-index paths, 36 unstaged-worktree paths, 58 untracked entries; categories overlap (host capture 2026-10-27T15:17:44.8255684Z)'
working_tree_closeout: 'dirty; 105 porcelain rows; 27 staged-index paths, 36 unstaged-worktree paths, 62 untracked entries; categories overlap (host capture 2026-10-27T15:25:02.7293280Z)'
host_clock_caveat: 'Retained artifacts contain timestamps later than the observed host clock; recorded times are host-reported and not normalized chronology.'
prior_host_clock_reported_utc: '2026-10-27T15:17:44.8255684Z'
closeout_host_clock_reported_utc: '2026-10-27T15:25:02.7293280Z'
v1_requirement_source:
  path: 'C:\Users\jonatan\Documents\FotoLapor\todo.txt'
  line_count: 1216
  sha256: 'EAD887E4974A138304887D742E9C2A05E613C6914DC350D896A9DDE8BBC2F344'
  modified: false
project_root: 'C:\Users\jonatan\Documents\FotoLapor'
branch: master
commit_sha: '05411087d4d045bf61b6ad76f21ee18447a71d60'
os: 'Windows 11 Pro x64, build 26200 (retained environment audit)'
jdk: 'Microsoft OpenJDK 17.0.20.1'
gradle_wrapper: '8.13'
android_sdk: 'C:\Android\Sdk'
adb: '37.0.1'
emulator: '37.2.12'
avds_seen:
  - FotoLapor_API36
  - FotoLapor_API36_LowStorage
current_adb_device: 'emulator-5554 / sdk_gphone64_x86_64 / device'
current_android_api: 'UNVERIFIED: shell probe timed out'
current_boot_completed: 'UNVERIFIED: shell probe timed out'
build_variant: 'not run'
fixture_seed_or_hash: 'none generated in this audit'
current_test_command: 'none; no build/test run'
current_test_result: 'NOT RUN'
current_screenshot: 'none captured'
current_logcat: 'none captured'
current_pdf: 'none generated'
physical_device_test: 'DEFERRED — OWNER APPROVED; not accessed'
```

### Current commands and observed results

| Command / action | Result | Evidence classification |
|---|---|---|
| PowerShell `adb devices -l` | `emulator-5554`, product/model `sdk_gphone64_x86_64`, state `device` | Current transport enumeration. |
| `emulator -list-avds` | `FotoLapor_API36`, `FotoLapor_API36_LowStorage` | Current host-side AVD list; does not prove guest API/boot state. |
| `adb -s emulator-5554 get-state` | `device` | Current ADB transport state. |
| `adb -s emulator-5554 shell echo FOTOLAPOR_PREFLIGHT_OK` | Timed out after 15 seconds | Current guest-shell preflight failure. No retry of the same shell probe was made. |
| Earlier retained `adb shell getprop` probe | Timed out after 30 seconds | Historical current-project audit record; not a new run. |
| `Get-FileHash -Algorithm SHA256 todo-v2.md` | `E452900444703E4D9BA02B436E75CE281F7419B582FF095D7A2BF2E12D4DA13F` (hash before evidence-only status update: `621993684691ECB1BD72C2B4FFB26C77CF005501C0F25B17F85FB4AECDBB28DE`) | Current authoritative roadmap hash; only evidence-backed checklist marks, current G00 status and handoff log changed. |
| `Get-FileHash -Algorithm SHA256 todo.txt` | `EAD887E4974A138304887D742E9C2A05E613C6914DC350D896A9DDE8BBC2F344` | Current V1 source hash; unchanged. |
| `git branch --show-current`, `git rev-parse HEAD`, `git status --short` | `master`, `05411087d4d045bf61b6ad76f21ee18447a71d60`, dirty status as above | Current snapshot. Existing staged, unstaged, and untracked work was left untouched. |

## Retained test/evidence references (historical, not promoted to current HEAD)

- Focused JVM 35/35: XML under `app/build/test-results/testDebugUnitTest/`; details in `docs/audits/fotolapor-ux/01_AUDIT_REPORT.md`.
- Historical full API36 aggregate: `test-results/regression/api36-full-suite-failed-20261027/{verification.md,instrumentation.xml,test-results.log}` — 190 total, 143 passed, 37 failed, 10 skipped; remains FAIL.
- Failure classification and named tests: `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/REGRESSION_FAILURE_TRIAGE.md`.
- Prior 20-photo PDF and rendered pages: `test-results/story-screen-k/quality-e2e-output/pdf-output/output/` — 11 pages; retained visual review, not regenerated now.
- Prior 300-row characterization and caveats: `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/PDF_PERFORMANCE_PLAN.md`; four photos were reused, so it is not 300 unique images.
- V1 gate and story evidence index: `docs/engineering/REQUIREMENT-TRACEABILITY.md`, `docs/EXECUTION_STATE.md`, and `_bmad-output/implementation-artifacts/sprint-status.yaml`.

Historical evidence is not assumed to match the current dirty worktree/HEAD unless its own run record proves that relationship. No new APK, screenshot, PDF, instrumentation XML, or benchmark was produced for this V2 audit.

## Safe-work record

- No source/test/database/schema/template/dependency changes.
- No build, install, migration, emulator restart, or physical-device operation.
- No Git staging, cleanup, reset, commit, or push.
- Only requested planning/evidence artifacts and execution checkpoint records are changed/created.
- `todo-v2.md` received evidence-backed V2-G00 status marks/log only; its acceptance text is unchanged. V1 `todo.txt` remains byte-identical by SHA-256.

## Latest execution checkpoint — 2026-10-28 01:10 +07 (host-reported)

**Workspace:** `C:\Users\jonatan\Documents\FotoLapor-overnight`  
**Baseline:** `05411087d4d045bf61b6ad76f21ee18447a71d60`, dirty work preserved; original project not edited.  
**Device:** Disposable `FotoLapor_API36_Overnight`, serial `emulator-5560`, API 36, x86_64, 720×1280, 4 GB RAM; virtual environment camera. Physical phone was not accessed.

| Evidence | Command / observation | Result and artifact |
|---|---|---|
| Debug build | `gradlew.bat :app:assembleDebug --no-daemon --console=plain` | `BUILD SUCCESSFUL`; `test-results/v2-g00/api36-disposable/build.log`. APK `app/build/outputs/apk/debug/app-debug.apk`, package `com.fotolapor.poc`, 18,514,832 bytes, SHA-256 `f5363314cd4e89ac33f7e87dec06993faf951c245149ab84ed15fb94dc0bfb73`. |
| App launch / persistence | Installed and launched app on `emulator-5560`; synthetic report survived graceful emulator restart | Screenshots under `test-results/v2-g00/api36-disposable/` (onboarding, home, templates, preview, report form/detail); associated launch/log evidence retained there. |
| Camera capture | API36 virtual camera scene, synthetic report `DemoVisit`; captured one photo | `test-results/v2-g07/camera-after-capture.png`; report row count became 1. Original bytes remained unchanged, SHA-256 `54c093cf89116048ef32520a434406990c5a2a70af5de14cf4b6d47528a00852`. |
| Product PDF | Exported from the app’s report preview | `test-results/v2-g07/one-photo-report.pdf`, 430,059 bytes, SHA-256 `585c2090b6c12b5ccf50b9470034392e129dcbd342b84a05cbb21f5a82c66c11`; rendered page `test-results/v2-g07/one-photo-pdf-page-1.png`. One page; footer `Generated with FotoLapor` visually present. This is not the required 20-photo DOCX POC and has no owner visual sign-off. |
| Migration instrumentation build | `gradlew.bat :app:assembleDebugAndroidTest --no-daemon --console=plain` | `BUILD SUCCESSFUL`; `test-results/v2-g02/final-test-build.log`. Test APK installed successfully; `test-results/v2-g02/final-test-install.log`. |
| Candidate migration tests | `adb -s emulator-5560 shell am instrument -w -e class com.fotolapor.poc.report.ProjectMigrationDesignInstrumentedTest com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` | `OK (3 tests)`; `test-results/v2-g02/final-migration-instrumentation.log`. Tests execute only against synthetic fixture DB and test-only SQL, not a registered Room `Migration(7,8)`; SQLite `user_version` stays 7. |
| Camera accessibility focused test | `adb -s emulator-5560 shell am instrument -w -e class com.fotolapor.poc.report.ReportHomeFontScaleInstrumentedTest#cameraControlsRemainAccessibleAt200PercentFontScale com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` | `OK (1 test)` on 720×1280; `test-results/v2-g07/camera-font-scale-200-final-instrumentation.log`. Screenshots: `camera-font-scale-200-live-current.png` and `camera-font-scale-200-controls-current.png`. |
| Small viewport attempt | Emulator display temporarily `480×854`, then restored to `720×1280` | The Compose selector failed before entering CameraX; failure evidence preserved in `test-results/v2-g07/small-viewport-failure/`. Mark camera interaction at this size `NOT TESTED`; not a product defect/pass. |
| Final log scan | Captured final emulator logcat and searched for fatal exception/signal | `test-results/v2-g07/final-emulator-logcat.txt`; no matching fatal exception/signal observed in the recorded log. |

**Scope/result:** One test-only Android instrumentation source file was added: `app/src/androidTest/java/com/fotolapor/poc/report/ProjectMigrationDesignInstrumentedTest.kt`. No production Kotlin, Room schema, user database, production template, V1 `todo.txt`, or physical device changed. V1 Gate 2 remains `IN_PROGRESS`; no V2 gate is PASS. Historical 190-test aggregate was not rerun.

## Latest follow-up — 2026-10-28 01:37 +07 (host-reported)

**Workspace:** isolated `C:\Users\jonatan\Documents\FotoLapor-overnight`; baseline HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`; no destructive Git action/commit/push.  
**Device selected explicitly:** `emulator-5560`, API36, x86_64, 720×1280 restored after a temporary 480×854 run; system font scale `1.0` outside tests and test activity override `2.0` for accessibility checks. Another emulator was listed but not used in these commands. Physical device not accessed.

| Evidence | Command / observation | Result and artifact |
|---|---|---|
| App + instrumentation build | `gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain` | `BUILD SUCCESSFUL`; `test-results/v2-g07/camera-context-layout-green-build.log`. |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` | package `com.fotolapor.poc`; 18,514,832 bytes; SHA-256 `51bbd1cbb1093492f86453d75246c68bf1dd2761f0e8f07e7ed006661133f218`. Both app/test install logs report `Success`; install used `-r`, app data retained. |
| Actual app launch | `adb -s emulator-5560 shell am start -W -n com.fotolapor.poc/.report.ReportHomeActivity` | `Status: ok`, cold launch `TotalTime: 1043` ms; `test-results/v2-g07/final-app-launch.log`. Settled screenshot `test-results/v2-g07/final-app-home-settled.png`. Logcat `final-app-logcat-settled.txt`; no matches for `FATAL EXCEPTION`, fatal signal, or `am_crash`. |
| TDD RED: preview/context overlap | 200% font scale at 480×854 with geometric bounds assertion | Expected pre-fix failure: preview `Rect(24,268–456,748)` and report context `Rect(40,284–440,732)`, proving overlap. `camera-context-overlap-red-instrumentation.log`; pre-fix screenshot `camera-small-viewport-live.png`. |
| TDD GREEN: small viewport | `ReportHomeFontScaleInstrumentedTest#cameraControlsRemainAccessibleAt200PercentFontScale` at 480×854 | `OK (1 test)`; `camera-streaming-visibility-instrumentation.log`; screenshot pair `camera-small-viewport-live-after-fix.png`, `camera-small-viewport-controls-after-fix.png`. |
| TDD GREEN: standard viewport | Same focused test at 720×1280 | `OK (1 test)`; `camera-context-layout-standard-instrumentation.log`; screenshot pair `camera-standard-viewport-live-after-fix.png`, `camera-standard-viewport-controls-after-fix.png`. |
| Capture/persistence regression | `ReportHomeInstrumentedTest#cameraCaptureIsCommittedToPinnedActiveReportWithoutRewritingSource` | `OK (1 test)`; `camera-capture-scroll-regression-result.log`; validates one captured photo row attached to active report, persisted source hash/path metadata, and report photo preview. Screenshots `camera-capture-preview-regression.png`, `camera-capture-saved-regression.png`, `camera-report-photo-preview-regression.png`. |
| Cancel recovery regression | `ReportHomeInstrumentedTest#leavingCameraDuringCaptureLeavesNoPendingFileOrBrokenPhotoRow` | `OK (1 test)`; `camera-cancel-selector-regression.log`; pending-file cleanup and valid saved-row checks. |
| Auto-order regression | `ReportHomeInstrumentedTest#cameraCaptureStatusUsesSharedAutoOrderAfterCommit` | `OK (1 test)`; `camera-auto-order-selector-regression.log`; validates camera capture ordering relative to an imported fixture. |
| Test-path corrections | Existing instrumented flows were changed to scroll to the stable `open-camera` test tag and wait for asynchronous streaming; font-scale flow scrolls metadata/detail elements into view | Initial direct-selector/visibility failures remain in `camera-capture-regression-instrumentation.log`, `camera-capture-regression-fixed-test.log`, `camera-cancel-regression-result.log`, and `camera-auto-order-regression.log`. Corrected runs pass; no product capture assertions were removed or weakened. |

**Product change:** `CameraCaptureScreen.kt` now places `CameraReportContext` immediately after `CameraPreview`, instead of as an overlay in its Box. CameraX binding, 240dp/FILL_CENTER preview, permission, capture, source file, DB schema, PDF engine, and template behavior were not changed. The report context remains scrollable at 200% font on the small viewport; this does not close V2-G07.

**Current boundary:** focused camera tests and actual app launch passed; no full regression suite was rerun. V1 Gate 2 remains `IN_PROGRESS`; V2-G07 remains partial; V2-G02 remains a test-only SQLite candidate, not a Room v8 migration. No V2 gate is PASS. Physical testing remains `DEFERRED — OWNER APPROVED`.

## Focused camera rotation/cancel verification — API36 — 2026-10-28 03:16 +07 (host-reported)

- Device: explicit `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API 36, x86_64. Physical phone was not accessed.
- Build: `.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --console=plain` → `BUILD SUCCESSFUL`; `test-results/v2-g07/camera-landscape-cancel-semantic-20261028-0316/build-log.txt`.
- App/test APK update installs via `adb -s emulator-5560 install -r` both returned `Success`; `app-install.log` and `test-install.log`. App APK size 18,514,832 bytes, SHA-256 `B5D0A437CE8922A898757A2C8C06368DF439F2C4C13E4740B3550E77097EFABE`; test APK SHA-256 `1FB662BD9EED52A9E060FD770CCCA6185ACA90A600DCA0D8B7A1B4FCFB59030E`.
- Test: `adb -s emulator-5560 shell am instrument -w -r -e class com.fotolapor.poc.report.ReportHomeInstrumentedTest#leavingCameraDuringCaptureLeavesNoPendingFileOrBrokenPhotoRow -e additionalTestOutputDir /sdcard/Android/data/com.fotolapor.poc/files/v2-g07-camera-landscape-cancel-semantic com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` → `OK (1 test)`, 13.695 s. Full output: `test-results/v2-g07/camera-landscape-cancel-semantic-20261028-0316/instrumentation.log`.
- Verified: rotate display while camera active; streaming-only semantics node exists after rotation; scroll to shutter and capture; cancel during pending write; no pending capture remains, no broken photo row is created, and active Report ID stays the same.
- Separate portrait/landscape capture tests assert source SHA-256, EXIF rotation, persisted orientation, and EXIF-corrected dimensions. Logs under `test-results/v2-g07/orientation-validation-20261028-030302/`; inspected landscape capture screenshot `test-results/v2-g07/clean-focused-20261028-025617/screenshots/additional_test_output/camera-landscape-capture-api36.png`.
- False-negative evidence remains: earlier `assertIsDisplayed()` timed out for a status node below the landscape viewport although the screenshot showed the camera surface. The test now uses `assertExists()` for the state tag (only composed when `previewStreaming == true`) and continues through real capture/cancel assertions. See `test-results/v2-g07/landscape-cancel-preview-diagnostic-20261028-030908/`; the later media-camera dump was captured after test teardown and is not used as live-failure evidence.
- AVD config records `hw.camera.back=webcam0`, `hw.camera.front=none`; host `emulator -webcam-list` enumerated `NYK NEMESIS` as webcam0. This proves emulator configuration/detection, not physical-device camera behavior.
- No production code/schema/database/PDF/template changes in this focused follow-up. V1 Gate 2 remains `IN_PROGRESS`; V2-G07 remains partial; physical tests remain `DEFERRED — OWNER APPROVED`; no V2 gate was promoted to PASS.

## Camera navigation/accessibility matrix — API36 — 2026-10-28 03:29 +07 (host-reported)

**Requirement:** `todo-v2.md` V2-07-07. Explicit device: `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API36 x86_64. Physical Infinix was not accessed.

| Check | Command / conditions | Result and evidence |
|---|---|---|
| Baseline navigation | `adb -s emulator-5560 shell settings get secure navigation_mode` | Initial `2` (gesture); recorded in `test-results/v2-g07/camera-nav-modes-api36-20261028-032310/gestural-mode.txt`. |
| Gesture-mode camera accessibility | `adb -s emulator-5560 shell am instrument -w -r -e class com.fotolapor.poc.report.ReportHomeFontScaleInstrumentedTest#cameraControlsRemainAccessibleAt200PercentFontScale ...` | `OK (1 test)`, 13.998 s, at 720×1280 / 200%; `gesture-instrumentation.log`. Screenshot pair in `gesture-output/story-1-2/`. |
| Three-button camera accessibility | Enabled only the API36 emulator `com.android.internal.systemui.navbar.threebutton`; secure `navigation_mode=0`; same focused test | `OK (1 test)`, 14.377 s; `threebutton-instrumentation.log`, mode in `threebutton-mode.txt`, screenshot pair in `threebutton-output/story-1-2/`. |
| Visual comparison | Rendered the two actual camera-control screenshots side by side | `camera-controls-navigation-before-after.png` (1440×1324). Visual inspection shows the gesture pill versus three-button bar and the same camera actions. |
| Restore | `cmd overlay enable-exclusive --user 0 --category com.android.internal.systemui.navbar.gestural` | Verified secure mode `2`, gestural `[x]`, three-button `[ ]`; `restored-mode.txt` and `restored-overlays.txt`. |

**Matrix interpretation:** Existing post-fix API36 tests cover 480×854 and 720×1280 at 200%; default-scale camera runtime evidence is at 720×1280, and current host/device state reports system `font_scale=1.0` (`default-display-state.txt`). The focused test checks camera preview/context geometry, report/count, live-region state, Button roles, accessibility click actions, and 56dp/48dp targets. The camera has no editable input; its report-entry effect clears focus and hides the IME (`CameraCaptureScreen.kt:117-124`). This is Compose semantics evidence, not a live spoken TalkBack test. No physical ergonomics or hardware result is inferred.

**Status:** V2-07-07 complete with emulator evidence. V2-G07 remains partial; no gate status is promoted.

## Camera multi-Report restart verification — V2-07-08 — 2026-10-28 04:02 +07

- **Requirement:** unchanged `todo-v2.md` V2-07-08. Status applies to the API36 emulator scenario only.
- **Build/install:** `:app:assembleDebugAndroidTest --console=plain` → `BUILD SUCCESSFUL`; `test-results/v2-g07/camera-multi-report-restart-api36/dde06ad63ef44019aa5be21263645b63/build-lazy-list-verification.log`. Test APK install on explicit `emulator-5560` returned `Success`; current-run log is in `5697f0b4da974a838962eacc57fc5b80/test-install.log`. No new product APK was built.
- **Capture:** focused class `CameraMultiReportRestartInstrumentedTest#rapidCameraCapturesStayWithTheirReportAcrossSwitchAndProcessRestart`, phase `capture`, `OK (1 test)` in 24.27 s. Two Report A captures and one Report B capture were created by the API36 emulator virtual camera.
- **Restart/verify:** `adb -s emulator-5560 shell am force-stop com.fotolapor.poc`, then same focused class, phase `verify`, `OK (1 test)` in 5.284 s. Reopened both Reports; verified photo row ownership, 2/1 counts, active Report A, derivative readiness, original source hashes/byte sizes/paths.
- **Persistence evidence:** `evidence/before-restart.tsv` and `evidence/after-restart.tsv` under `test-results/v2-g07/camera-multi-report-restart-api36/5697f0b4da974a838962eacc57fc5b80/`; `fc /b` reported no differences. Isolated DB/WAL/SHM/photo/derivative/template paths were absent after test cleanup.
- **Visual/runtime evidence:** camera/dashboard/reopened-report PNGs in that run's `evidence/` directory were visually inspected. Instrumentation logs, device/API/display files, filtered AndroidRuntime log, exact command summary and retained earlier failed test-navigation diagnostics are indexed in the same directory's `verification.md`.
- **Device boundary:** only `emulator-5560` (API36, 720×1280) was targeted; `emulator-5554` was listed but not used. No physical Infinix, USB, Wireless ADB, or Android MCP access. No hardware-camera claim.
- **Corrections/limits:** early test attempts had selector ambiguity and a plain-text lookup of a lazy-list row below the fold; the failure screenshot showed both persisted reports. Replacing it with `performScrollToNode` on stable report-row tags passed. A transient test compilation/import error was fixed. One missing-class-filter instrumentation command was canceled, not counted as a full-suite run. No product regression was reproduced; no full regression suite was run.
- **Changes:** added `app/src/androidTest/java/com/fotolapor/poc/report/CameraMultiReportRestartInstrumentedTest.kt`; updated only the project-copy V2-07-08 checkbox and execution evidence. No product source, schema, user database, dependency, PDF engine, V1 `todo.txt`, or physical device changed.
- **Status:** V2-07-08 verified for emulator; V2-G07 remains `PARTIAL` (Project context, V2-07-05, and physical validation remain open). V1 Gate 2 remains `IN_PROGRESS`; no V2 gate is PASS; physical testing remains `DEFERRED — OWNER APPROVED`.
- **Git:** HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`; no commit because the isolated workspace contains pre-existing mixed staged/unstaged/untracked work. No destructive Git operation, push, or publication.
## V2-07-05 camera photo-review affordance — API36 — 2026-10-28 04:18 +07

- Requirement: unchanged `todo-v2.md` V2-07-05. The emulator portion is documented; the full requirement remains unchecked because physical one-hand ergonomics are deferred.
- TDD RED: `test-results/v2-g07/camera-photo-review-api36/instrumentation-red.log` failed because `camera-review-photos` was not displayed before the UI change.
- Implementation: `app/src/main/java/com/fotolapor/poc/report/CameraCaptureScreen.kt` renders the existing Report-return callback next to the camera photo count, with `Kembali`/`Lihat foto` labels. `app/src/androidTest/java/com/fotolapor/poc/report/ReportHomeInstrumentedTest.kt` now covers visible access, capture, review routing and preview geometry.
- Build/install: `:app:assembleDebug :app:assembleDebugAndroidTest --console=plain` → `BUILD SUCCESSFUL`; `build-green.log`. Both `adb -s emulator-5560 install -r` commands returned `Success`. Debug APK `app/build/outputs/apk/debug/app-debug.apk`, 19,215,378 bytes, SHA-256 `1124313ac2a65cd65b918e66af8e28816dcb6f08432a5c95fe6016da80103d13`.
- Focused test: `ReportHomeInstrumentedTest#cameraPhotoReviewIsReachableFromCaptureScreenWithoutScrolling` → `OK (1 test)`, 14.319 s; `instrumentation-evidence.log`. Checks count before/after CameraX capture, visible back/review labels, 48dp minimum and action position below preview, then opens the saved Report photo preview.
- Accessibility regression: `ReportHomeFontScaleInstrumentedTest#cameraControlsRemainAccessibleAt200PercentFontScale` → `OK (1 test)`, 14.078 s at 480×854 / 200%; `accessibility-480x854-200.log`. Emulator viewport was reset to 720×1280; see `viewport-state.txt`.
- Visual/log evidence: `test-results/v2-g07/camera-photo-review-api36/screenshots/camera-photo-review-action.png`, `camera-photo-review-from-capture.png`, `camera-live-preview-font-scale-200-480x854.png`, and `camera-controls-font-scale-200-480x854.png`; `logcat-after-accessibility.txt` had no fatal-error/signal/process-death matches. Screenshot inspection is limited to API36 virtual camera/UI.
- No database/schema/PDF/template/dependency/physical-device change; no full regression. V2-G07 remains `PARTIAL`; V1 Gate 2 remains `IN_PROGRESS`; no gate PASS. The structured Council note is in `docs/v2-execution/COUNCIL_G07.md`.

## V2-G04 V2-04-08 small-viewport interaction evidence — host-reported 2026-10-28 05:05 +07

- Workspace: isolated `C:\Users\jonatan\Documents\FotoLapor-overnight`; last recorded HEAD `05411087d4d045bf61b6ad76f21ee18447a71d60`. No new Git status/commit command was run for this test-only checkpoint; mixed prior work remains uncommitted and was not reset/stashed/cleaned.
- Device: explicit `emulator-5560`, `FotoLapor_API36_Overnight`, API 36. The focused run used 480×854; afterward `adb -s emulator-5560 shell wm size reset` returned the emulator to `Physical size: 720x1280`. No physical device was contacted.
- Build: `gradlew.bat :app:assembleDebugAndroidTest --no-daemon --console=plain` → `BUILD SUCCESSFUL` in 16 s; `test-results/v2-g04/template-prototype-api36/build-flow-final-evidence.log`.
- Install: `adb -s emulator-5560 install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk` → `Success`; `install-flow-final-evidence.log`. The AndroidTest APK is 3,426,037 bytes, SHA-256 `9bef0819fa5f4caffb1bb04d4b9f25b652e67ed134f363b54529caad8cfc6b96`. No product debug APK was rebuilt as part of the interaction flow.
- Test: `adb -s emulator-5560 shell am instrument -w -r -e class com.fotolapor.poc.report.G04TemplatePrototypeInstrumentedTest#selectedDesignCanBePreviewedEditedReorderedAndSavedLocally com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` → `OK (1 test)`, 6.245 s; `instrumentation-flow-480x854-final-evidence.log`. It selects Sales from the four-option synthetic test catalog, opens preview/editor, edits title/follow-up, verifies visible layout text/body order, clicks Move Up/Down, then saves/reads a local test artifact.
- Source fingerprints: `G04TemplatePrototype.kt` 33,077 bytes / SHA-256 `3394eba1db162ca3e5a25121059ac49a391cde4e67c44cea3d2f3b9a1011f3da`; `G04TemplatePrototypeInstrumentedTest.kt` 11,749 bytes / SHA-256 `a6ee2c198033b782fb8f61216e2ee9f5c52db59feec71af24c83c543267971db`.
- Screenshots/save: `test-results/v2-g04/template-prototype-api36/flow-final-evidence/g04-design-flow-1793138589555/{design-catalog.png,sample-preview.png,before-edit.png,after-title-edit.png,after-block-reorder.png,after-block-reorder-screen.png}` and `flow-final-evidence/saved-template.txt` (273 bytes, SHA-256 `2f9936fcc4cbe347603a9ef1f95f74300e72f07175ba290e9efe76bb312b9c48`). Catalog/sample preview were visually inspected; the editor viewport scrolls between properties and preview, and the post-reorder canvas capture is partial.
- `logcat-flow-final.txt` was captured after the run; regex search for `FATAL EXCEPTION|Fatal signal|am_crash` returned no matches. Failed assertion diagnostics `instrumentation-flow-diagnostic.log` and `instrumentation-flow-480x854-final2.log` are retained; they exposed wrapped layout text and repeated header/body title, corrected in the test matcher without weakening acceptance.
- This is test-only Sales prototype evidence. Saving is a text artifact in the instrumentation app external-files directory, not Room or reusable product template persistence. No production source, DB/schema, original photo, dependency, physical device, V1 `todo.txt`, or PDF engine changed. V2-04-08 is checked with the stated boundary; owner visual selection and V2-G04 remain open; V1 Gate 2 remains `IN_PROGRESS`; no gate is promoted.

## V2-02-06 empty-v7 / extreme-photo-order fixture evidence — API36 — 2026-10-28 05:12 +07

- Isolated workspace: `C:\Users\jonatan\Documents\FotoLapor-overnight`. Device inventory listed `emulator-5554` and `emulator-5560`; only the explicit serial `emulator-5560` was used. API level `36`; display `Physical size: 720x1280`; ADB binary `C:\Android\Sdk\platform-tools\adb.exe`, Android Debug Bridge version 1.0.41. The physical Infinix was not accessed.
- Build command `gradlew.bat :app:assembleDebugAndroidTest --no-daemon --console=plain` → `BUILD SUCCESSFUL` in 18 s; `test-results/v2-g02/migration-g02-02-06-build-final.log` (SHA-256 `039430F84F0D2754B1036B137EAB893B67D667B49F1B7F45666A75BA7E6CFE16`). Update install on `emulator-5560` → `Success`; `migration-g02-02-06-install-final.log`.
- Instrumentation: `adb -s emulator-5560 shell am instrument -w -r -e class com.fotolapor.poc.report.ProjectMigrationDesignInstrumentedTest com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` → `OK (5 tests)`, 0.925 s; `migration-g02-02-06-instrumentation-final.log` (SHA-256 `01D7FEE6FE3F74273748F58C347C144614E52C6E630E939C67F04B53FB8788DF`).
- Test APK: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`, 3,427,479 bytes, SHA-256 `3861B3DA9392D1CF02C3F24ABCD6B226C592CF21D435B1C821EA63BA90200B79`. Test source `ProjectMigrationDesignInstrumentedTest.kt`: SHA-256 `E4A36250E102F458A357498083BA22B6631B04157507DBE75FC24E0A8410E5E8`.
- The two new cases: (1) issue a Room DAO read to materialize the empty synthetic v7 DB, then run the isolated candidate and observe zero Projects/Reports/Photos; this does not select or owner-approve empty-v7 product policy; (2) preserve photo sort orders `Int.MIN_VALUE` and `Int.MAX_VALUE`, reject a duplicate `(reportId, sortOrder)` after candidate copy with `SQLiteConstraintException`, retain all photo-row values and an empty `PRAGMA foreign_key_check`. Existing three class tests also passed.
- `migration-g02-02-06-logcat.txt` search for `FATAL EXCEPTION|Fatal signal|am_crash` found no matches. The earlier failed compile and first empty-fixture run are preserved in `migration-g02-02-06-build.log` and `migration-g02-02-06-instrumentation.log`; the first was caused by a test edit replacing the Context import, the second by Room's lazy open requiring a query to materialize the DB file. Both were corrected without production changes.
- No production source/schema, Room migration, real/user database, photos, dependency, V1 `todo.txt`, physical device, or PDF engine changed; no full regression, commit, push or publication. `PRAGMA user_version` remains 7 and Room v8 identity is not tested. V2-02-06 has bounded fixture evidence; V2-G02 remains `IN PROGRESS`, V1 Gate 2 remains `IN_PROGRESS`, and physical testing remains `DEFERRED — OWNER APPROVED`.

## V2-02-01 schema/config baseline inventory — PARTIAL — 2026-10-28 05:16 +07

- Static source inspection verified Room v7 (`@Database` version 7), registered migration edges 1→2→3→4→5→6→7, KSP schema output `app/schemas`, and current dependency declarations Room 2.8.5/KSP 2.3.12. The selected instrumentation dependency block contains no `room-testing` entry; the inspected database source/config has no `fallbackToDestructiveMigration`.
- Schemas 1–7 exist; each JSON version equals its filename version. Identity hashes and each file SHA-256 are recorded in `test-results/v2-g02/v2-02-01-baseline-inventory.txt`. That inventory also records current Git blob/index hashes.
- HEAD is `05411087d4d045bf61b6ad76f21ee18447a71d60`. Room source/schema paths are untracked and absent from HEAD; `app/build.gradle.kts` and `gradle/libs.versions.toml` are staged additions with differing working copies. Therefore requested equality to a committed baseline could not be established. V2-02-01 remains unchecked/partial; no staging or commit was attempted.
- No test was run for this static audit; V2-02-06 API36 test evidence remains separate. No production migration or user database operation occurred.

## V2-02-09 synthetic rollback across host process stop — API36 — 2026-10-28

- Harness: `scripts/test-v2-g02-process-restart.ps1`; test code: `app/src/androidTest/java/com/fotolapor/poc/report/ProjectMigrationDesignInstrumentedTest.kt`. The harness accepted only an authorized emulator profile, pinned commands to `emulator-5560`, confirmed AVD `FotoLapor_API36_Overnight`/API36, and used a unique token `dee810d0ee204e8fb77330f6fbb096ac`.
- Build `:app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain` → `BUILD SUCCESSFUL`. Both APK update installs (`adb -s emulator-5560 install -r`) → `Success`. App APK: 19,215,078 bytes, SHA-256 `074E37E00836C9AD8F2D447CB39DFD64D46E91CAE74D9604FC7D7D0F018A7BE2`; AndroidTest APK: 3,433,973 bytes, SHA-256 `6BB78A2935DCDD1B6C6D1E505DF035A37062DE765783A86DF52579FDE83BBD22`.
- Test phases: `prepare` → `OK (1 test)` and `verify` → `OK (1 test)`. Between them the host force-stopped only `com.fotolapor.poc` and `com.fotolapor.poc.test`; `process-stop-verification.txt` records empty PIDs. A post-boundary reopen verified complete Report/Photo row digests, template revision/pin data, active Report ID, synthetic photo/template/export SHA-256, v7 user_version, empty FK check and no candidate staging tables. `cleanup-verification.txt` confirms the fixture DB/WAL/SHM and exact synthetic files were removed afterward.
- The later migration-class regression reported `OK (6 tests)` with five passed and one expected phase-gated assumption skip. Do not count it as six passes. Logcat pattern search returned no fatal/process-crash/corruption/disk-full/instrumentation-failure matches.
- Artifacts: `test-results/v2-g02/process-restart/dee810d0ee204e8fb77330f6fbb096ac/` (build, installs, phase transcripts, process-stop check, logcat, APK fingerprints); orchestration output `test-results/v2-g02/migration-g02-02-09-process-restart-orchestration-final.log`; class regression `test-results/v2-g02/migration-g02-02-09-regression-instrumentation.log`. Orchestration transcript SHA-256 `56DEFAD7928BF0F3D26F16290FB584A938AC34162900A782699933415616B6E5`; test source SHA-256 `A0BCEE71C398AE77724E02E98DA13574D329AEB16E1734BD5B61961C7FD3B7A0`; harness SHA-256 `0AE18FD4220AD969E2DED508CCCCE102EE8002E2F5B252132C224D4F7F8B0451`.
- Strict limit: injected rollback finished and all database handles closed before process stop. This is **not** a mid-transaction crash test, Room `Migration(7,8)`, WAL backup/restore, or user-data migration.
- Low-storage source audit found no Room 7→8 migration and no production available-space preflight; targeted search covered `StatFs`, `getAvailableBytes`, `availableBytes`, `freeSpace`, and related preflight symbols. No disk-fill/quota simulation was run because it would not prove a nonexistent production preflight and disk fill would be unsafe. V2-02-09 remains unchecked for this criterion.
- Harness failure and correction: first run terminated on PowerShell's native-command treatment of Gradle's SDK XML v4 stderr warning; Gradle itself succeeded. Separate stream capture fixed the harness; failed evidence stays under `test-results/v2-g02/process-restart/9ed62a4e61b24d49ba61e428134bb715/`.
- Only test code, test harness and evidence records changed; no product source/schema, user data, physical device, V1 `todo.txt`, Git index, remote, or publication action was touched. G02 remains `IN_PROGRESS`; V1 Gate 2 remains `IN_PROGRESS`; physical testing remains `DEFERRED — OWNER APPROVED`.
- Cleanup-check diagnostic: `test-results/v2-g02/process-restart/dee810d0ee204e8fb77330f6fbb096ac/cleanup-check-shell-error.txt` records the first shell-loop quoting error; the corrected exact-path checks passed.

## V2-02-10/12 WAL backup fixture and recovery plan — API36 — 2026-10-28 05:38 +07

- Workspace: isolated `C:\Users\jonatan\Documents\FotoLapor-overnight`; selected `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API 36. No physical device was accessed.
- Runner: `scripts/test-v2-g02-wal-backup.ps1`; test: `ProjectMigrationDesignInstrumentedTest#checkpointedClosedWalV7CopyReopensAndPreservesRows`; unique run token `45bf7f95ea394e7481187780170e46a3`.
- Build `:app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain` → `BUILD SUCCESSFUL` in 16 s; app APK was up-to-date. App/test `adb install -r` → `Success`. Focused instrumentation → `OK (1 test)`, 0.331 s. Logcat regex scan for `FATAL EXCEPTION|Fatal signal|am_crash|Database corruption|disk is full` returned no matches.
- Test source SHA-256 `2e2e130cf1a31ea26e988c836efcbd2198364c721dc31e352219f1c13bea5be8` (37,173 bytes); runner SHA-256 `4d2ea1e521c3af7bec453f7442210cd867181c02f81bfae3f273e773669a60d6` (5,785 bytes). App APK SHA-256 `074e37e00836c9ad8f2d447cb39dfd64d46e91cae74d9604fc7d7d0f018a7be2` (19,215,078 bytes); AndroidTest APK SHA-256 `9b1d2c61a0867794d39cbe4ca36a2a33bf519de8764bb342c9266d272d49f5ac` (3,438,326 bytes).
- Build log SHA-256 `829031620eaef3e8ea73663b1ca4bc28bbd81bbb39d5d27266d84c2207c65073`; instrumentation log SHA-256 `869677530676d53427a9a74c3777d0e85b9cd4c09f812f0552db8bb7778a2832`; logcat SHA-256 `e4451f1c4515ca47977ef912e62127ce1c860e6f97124b521a3afe7d78b50746`; summary SHA-256 `1d108c5a919ef88944893e6b8ac1e5d4c3a2f3c4ccc0679a6a4e9991fc3da61f`.
- The fixture asserted committed WAL presence, `wal_checkpoint(TRUNCATE)` success/no busy reader/all frames checkpointed, source `quick_check=ok`, close-before-copy, exact main DB file hash equality, copied DB `quick_check=ok`, empty FK check, matching Report/Photo row digests, `user_version=7`, Room-v7 reopen, expected rows, and active Report ID validity. It does not verify a complete app backup, non-SQLite stores, real restore, low storage, Room 7→8 or post-commit recovery.
- The first run remains visible at `test-results/v2-g02/wal-copy/7c83c9b1822c4d709a4d6e21918d27c0/`; the test oracle incorrectly counted one `DELETE_PENDING` Photo as active (`expected 3, actual 2`). The DAO correctly filters pending deletion; test assertion was fixed to count active + pending rows separately, and the focused rerun passed. No product defect was reproduced.
- Canonical review: `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/COUNCIL_G02.md`; runbook: `.../RECOVERY_RUNBOOK.md`. V2-02-10 database-fixture task and V2-02-12 written-plan task are marked complete, but Gate G02 and all other unproven criteria remain open. No production source/schema/database/user data or V1 `todo.txt` changed; no screenshot/PDF applies.

## Registered Room 7→8 migration candidate — API36 — 2026-10-28 06:38 +07

- Workspace: isolated `C:\Users\jonatan\Documents\FotoLapor-overnight`. No new commit was created; existing mixed Git work was not reset, cleaned, stashed, or committed. The last HEAD previously recorded in this manifest is `05411087d4d045bf61b6ad76f21ee18447a71d60`; HEAD was not re-read for this run.
- Environment target: explicit `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API 36, x86_64 emulator; no physical device. Runner `scripts/test-v2-g02-room-migration.ps1` rejects any device/AVD/API mismatch.
- Command: `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-v2-g02-room-migration.ps1` → exit 0. Gradle `:app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain` → `BUILD SUCCESSFUL`; app and AndroidTest `adb install -r` → `Success`; instrumentation `ProjectRoomMigrationInstrumentedTest` → `OK (3 tests)`.
- Evidence directory: `test-results/v2-g02/room-migration/0d251e7e369244e981591f41c2aa5df5/` (`build.log`, stdout/stderr, installs, selected device, device info, instrumentation, logcat, APK hashes, summary). Fatal/crash/corruption/disk-full/instrumentation-failure logcat search returned no matches.
- App APK: `app/build/outputs/apk/debug/app-debug.apk`, 18,633,911 bytes, SHA-256 `06633216aa53bd8354583a3855e43b9c006a00e10e8f75fe1a8b286ff7f58e52`. AndroidTest APK: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`, 3,653,837 bytes, SHA-256 `cbf09e5e02af4cedb61a4347d1f090e005c7ef0803aa44704468ebb7ead9620a`.
- Source/schema fingerprints: `ProjectEntity.kt` SHA-256 `4cf1de6c2175dde57879f9bf4a4ec439ab24920ab01c21732f0e29f3215359f0`; `ProjectMigration7To8.kt` `90540b36dc2755ac71e293759589460b0c5797d9371ca146e9031f607c481f59`; `ReportRepository.kt` `4c7fcab86479e33d7fb3de7fe03dbef191b946408f25fa03ad243a0db8bd0e90`; `ProjectRoomMigrationInstrumentedTest.kt` `3f67d02eb03c96db5338e1155c3bb0e25179fd74a8fdbeb550bac682e76f1224`; exported `8.json` `1c1ac71e494764d210f4fa1cff00edbddd80bb997ab615dea6ac1e355adc0f12`.
- Exact Room schema identity: `354efb9aaf5143c6e36b0cba5dd50664`. The runtime test exercised every exported Room v1–v7 fixture to v8; populated Report/Photo columns and template pins, active Report ID, row counts, FK parents/check, index names, and Room identity were asserted. Separate cases covered empty-v7 no-legacy-project behavior and injected failure/transaction rollback followed by retry.
- Corrective diagnostics retained in sibling run folders: build import error `d9c18b60b42c43a581aca648415a35e2`; initial Room FK-name mismatch `49f36bb8f1e24cfeb2ac492020ad78e4`; successful instrumentation misclassified by the earlier runner `461b7be67b3841669b9da68c2fce67ee`. The final run above includes the corrected FK construction and exact identity assertion.
- Runtime boundary: the app/test APKs were installed on the dedicated emulator, but no app activity was launched. Instrumentation accessed only UUID `MigrationTestHelper` databases. No default app DB, personal data, physical device, or real photos were accessed. No screenshot/PDF applies to this database-only test; prior visual/PDF evidence remains separately indexed under `test-results/v2-g04/`.
- Gate status unchanged: V2-G02 remains `IN_PROGRESS`; V1 Gate 2 remains `IN_PROGRESS`; G03 remains blocked. Candidate source/schema is isolated and not rollout-approved. Open G02 items: baseline provenance, low-storage/pre-swap failpoint, post-successful-v8 restart/recovery proof, and owner schema/backfill approval.
- Independent read-only review found P1 in `ProjectMigration7To8.kt:49–51`/`ReportRepository.kt:92, 348–395`: new Reports lack explicit Project assignment; populated upgrades silently use the legacy parent and fresh/empty DB insertions fail FK. The independent reviewer verified the final Photos FK/schema identity and the recorded `OK (3 tests)`, but verdict is not safe for rollout. Council review is recorded in canonical `COUNCIL_G02.md`; no code changes followed this review.

## Room 7→8 preflight, failure boundaries and successful-v8 reopen — 2026-10-28

- **Latest registered migration class:** `scripts/test-v2-g02-room-migration.ps1` → exit 0; `:app:assembleDebug :app:assembleDebugAndroidTest` `BUILD SUCCESSFUL`; explicit `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API36; app/test update installs succeeded. Evidence: `test-results/v2-g02/room-migration/1ac46e9339e84336a9908318decb6a5b/`.
- `ProjectRoomMigrationInstrumentedTest`: output `OK (6 tests)`, but status codes show **five passed and one intentional host-phase assumption skip**. Passing cases include every populated v1–v7 migration, empty v7, injected failure after migration body, injected failure immediately before table swap, and zero-available-bytes preflight refusal with v7 unchanged and successful retry using the real space provider.
- App APK SHA-256 `b15d9b2cc4bd213250d35423533d5ae065a39c7f47c8e3cf14628b7281f0116d`; AndroidTest APK SHA-256 `fd52a06cff0b78cce748120b2ff1d25c2288fb2a602e79cf3e229828f1dc6cc7`. Room identity remains `354efb9aaf5143c6e36b0cba5dd50664`.
- **Successful-v8 restart fixture:** `scripts/test-v2-g02-room8-process-restart.ps1` → prepare and verify each `OK (1 test)` after closing the migrated UUID fixture, host force-stop of only FotoLapor/test packages, and second-process reopen. Verified v8 schema identity, report/photo row digests, template pins, active Report ID, synthetic file hashes, and FK check. Evidence: `test-results/v2-g02/room8-process-restart/99e68849bb31409fa6000da2b40cb927/`.
- **Preflight limit:** available bytes are provided by `StatFs`; required estimate is two times the maximum of page-count×page-size and DB file length, plus WAL length and 16 MiB headroom, with saturating arithmetic. The estimate is not a guarantee and does not eliminate the race before write. The test injects zero bytes rather than filling storage; actual filesystem `ENOSPC` was not tested.
- No screenshot/PDF applies. No default/user database, real photo, physical device, or app activity was touched. V2-02-09 task evidence is complete, but V2-G02 remains `IN_PROGRESS` due owner schema/backfill approval, baseline provenance, full app backup/restore, actual low-storage behavior, post-commit recovery, and the Project assignment P1. V1 Gate 2 remains `IN_PROGRESS`.
 
## V2-G08 — product PDF matrix, unique pixels, sharing, and 300-High Perfetto — API36 — 2026-10-28

- **Requirements:** `todo-v2.md` V2-08-01..06, V2-08-09/10. Status is per measured evidence only. V2-08-07/08 and the G08 gate remain open; G01 dependency is unresolved.
- **Target / boundary:** `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API36. Only synthetic fixture databases and images were used. No physical phone, default/user DB, personal media, or V1 `todo.txt` was accessed or changed.
- **Fixture evidence:** `test-results/v2-g08/product-pdf-benchmark/b6f2c88174e842a1a29d8df0530c7e1a/device-artifacts/fixture-manifest.json` and recovered `F:\Fotolapor-overnight-storage-recovery-b6f2c88174e842a1a29d8df0530c7e1a\device-artifacts-after-host-space-recovery\fixture-manifest.json`. Seed `2026102801`; 300 unique source SHA-256 and dimensions; decoded-pixel verification returned 300 unique signatures in `test-results/v2-g08/pixel-content-validation-b6f2c88174e842a1a29d8df0530c7e1a/pixel-content-validation.json`. Mix: 139 landscape, 161 portrait, 150 detail / 150 simple, 2,000,000–11,904,000 source pixels.
- **Product path:** `ProductPdfUniqueBenchmarkInstrumentedTest` invokes `ReportPreviewCompiler` and `ProductPdfExporter`; exact result rows are in `F:\Fotolapor-overnight-storage-recovery-b6f2c88174e842a1a29d8df0530c7e1a\device-artifacts-after-host-space-recovery\results.ndjson`. All 15 combinations of 10/20/50/100/300 photos × Economy/Standard/High completed after recovery. Per case, plan order/unique IDs, page count, each page open, footer-region pixels each page, each photo's raster samples, orientation aspect and unchanged source hashes are asserted. The 300 Standard artifact is 131,181,161 bytes, SHA-256 `5597a153a815be17bd90d6602cd313ba3862abe4b6ef2b6bce293c53ddd9a758`, 151 pages.
- **Focused 300-High profile:** `ProductPdfUniqueBenchmarkInstrumentedTest#runRequestedPhase` with `phase=run`, `count=300`, `quality=HIGH`, `caseId=300-high-perfetto` returned `OK (1 test)` / instrumentation exit 0. `test-results/v2-g08/perfetto-300-high-b6f2c88174e842a1a29d8df0530c7e1a/profiler-run-metrics.json` reports 60,714 ms export, PSS 1,407,527 KiB, 6,108,192 sampled heap bytes, 151 pages, 300 photos validated, 151 footer pages, and unchanged originals. Perfetto trace `300-high.perfetto-trace`: 2,196,073 bytes, SHA-256 `2ba0daa891dd88eb1203c40d20fd0b176d6164e3241290c94544b155bd94a65a`. Corrected query at `perfetto-memory-query-corrected.sql/.txt` reports 358 RSS samples; raw `mem.rss` maximum 1,539,637,248 bytes = 1,468.3 MiB. Sampling is not a true peak. Official sources: `https://perfetto.dev/docs/data-sources/memory-counters` and `https://perfetto.dev/docs/visualization/extension-server-protocol` (official example divides raw counter value by 1,048,576 to obtain MiB). The first SQL output with `_kb` alias is retained but superseded.
- **Share:** separate Story 1.10 20-photo offline save run `test-results/story-1-10/api36/picker-save-20-photos-20261028-090937/summary.txt` → `OK (1 test)`; destination SHA equals private PDF, grant release and actual Sharesheet were exercised. Wrapper `adbProcessExitCode=UNAVAILABLE` remains a stated limit.
- **Related safe recovery:** Story 1.11 low-storage product export/retry evidence `test-results/story-1-11/api36/story111-final-verification.md`; Story 1.9 cancellation/process-restart/retry evidence `test-results/story-1-9/api36/story19-final-verification.md`.
- **Retained failure/recovery:** initial matrix summary remains `FAIL` for `300-standard` and `300-high`. Instrumentation identifies test-only PNG `FileDescriptor.sync()` after export; no low-level errno is present. Evidence relocation is SHA-verified in `test-results/v2-g08/storage-relocation-verification.json`; only these two cases were rerun and passed. Original diagnostics are not overwritten. Story 1.10's previous `%TEMP%` Gradle working-directory failure was fixed with `-WorkingDirectory $projectRoot`; final same scenario passed.
- **Changes:** the benchmark AndroidTest gained sampled-pixel uniqueness verification; the Story 1.10 PowerShell runner now sets Gradle working directory explicitly. New records are `docs/v2-execution/PDF_BENCHMARK_V2.md` and `COUNCIL_G08.md`. No production PDF engine/default, dependency, real database, personal data, physical device, Git index, or remote changed.
- **Decision / status:** keep existing PDF engine and quality policy; do not infer a numeric product limit or default change. 300-High 232.2 MiB / 58,792 ms and sampled 1,468.3 MiB RSS are risk signals, not a device guarantee. V2-08-01..06/09/10 are evidence-backed subtask marks; V2-08-07/08 and required before/after compression sample remain open. G08 is `IN PROGRESS`, V1 Gate 2 is `IN_PROGRESS`, and no V2 gate is PASS. Physical tests remain `DEFERRED — OWNER APPROVED`.

## V2-03-06/07 preview-first Template selection — API36 — 2026-10-28

- Workspace: isolated `C:\Users\jonatan\Documents\FotoLapor-overnight`; target `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API 36. Physical device, default/user DB, and personal media were not accessed. No new commit was created or claimed.
- Command: `gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain` → `BUILD SUCCESSFUL` (`test-results/v2-g04/sample-layout-refinement-20261028-095749/template-preview-final-build.log`). `adb -s emulator-5560 install -r` succeeded for both final APKs (`template-preview-final-app-install.log`, `template-preview-final-test-install.log`).
- `adb -s emulator-5560 shell am instrument -w -r -e class com.fotolapor.poc.report.TemplateLibraryInstrumentedTest com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` → `OK (2 tests)`, `template-preview-final-tests.log`. Project regression command for `ReportHomeProjectInstrumentedTest` → `OK (7 tests)`, `template-preview-final-project-tests.log`.
- Product source changed: `app/src/main/java/com/fotolapor/poc/report/TemplateSelectionFlow.kt`. Test fixture changes: `TemplateLibraryInstrumentedTest.kt`, `ReportHomeProjectInstrumentedTest.kt`, `CameraMultiReportRestartInstrumentedTest.kt`, `ReportHomeInstrumentedTest.kt`, `ReportHomeFontScaleInstrumentedTest.kt`, `ImportedDocxReportFlowInstrumentedTest.kt`, `ProductPdfExportUiRecoveryInstrumentedTest.kt`, `ProductPdfP06RecoveryInstrumentedTest.kt`, `ReportDeletionInstrumentedTest.kt`, `ReportHomeProcessRestartTest.kt`, `ReportHomeSaveLifecycleInstrumentedTest.kt`, plus `TemplateTestActions.kt`.
- Final app APK SHA-256 `914663e8d09b28d3ae587dd94b94f903573acd955d3b2b6404d903319838eac7`; final AndroidTest APK SHA-256 `915853bd5de5e2a648e2435b09c980b361168dc199616e3ee0409f8acf0a73de`. The picker has one preview row action per template source; existing preview engine is reused and the use CTA remains explicit.
- Visual evidence: four emulator PNGs under `test-results/v2-g04/sample-layout-refinement-20261028-095749/template-preview-screenshots/`. Inspected initial built-in/custom preview pages and their scrolled footer pages. The footer screenshots show `Generated with FotoLapor` and the `Gunakan template` CTA; the preview screenshots show sample data and page count. No PDF renderer/engine output was changed.
- Retained unrelated/adjacent failures: `report-home-preview-first-focused2.log` has 2 failures (`emptyFlowCreatesOnePinnedDraftAndRendersItInTheList` waiting for active Report despite no Project fixture; and `systemBackStepsThroughFormAndPickerBeforeLeavingList`). `back-state-semantics.log` confirms form remained after dispatched Back; exact cause is unverified. Template-preview Back/cancel and no-Report invariants pass, but general system Back/V2-03-12 is not claimed.
- Canonical Downloads `todo-v2.md` marks only V2-03-06/07 with exact focused proof. V2-G02/G03, V1 Gate 2 and release readiness remain open; physical tests remain `DEFERRED — OWNER APPROVED`.
