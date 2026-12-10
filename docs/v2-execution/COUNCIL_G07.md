# Council review — V2-G07 Camera UX evidence

**Latest status:** focused API36 tests verify the 480×854 / 200% overlap fix, portrait/landscape EXIF, runtime landscape capture and capture cancellation after rotation. V2-G07 remains partial.

- **Contrarian:** A 200% font-scale screenshot is not proof for every viewport or device. The large report-context card takes a substantial part of the camera image; avoid shrinking text or rewriting CameraX without a demonstrated defect and owner visual review.
- **First Principles:** Keep capture bound to the active Report and make shutter/back/count usable. Preserve original images and let CameraX/EXIF handle source orientation.
- **Risk Officer (initial review):** `CameraPreview` is 240dp, uses `PreviewView.ScaleType.FILL_CENTER`, and binds lifecycle camera resources. The camera child has no separate inset modifier; its `report-home-list` parent applies `WindowInsets.safeDrawing` and 12dp camera-mode padding (`ReportHomeActivity.kt`). Orientation, alternate navigation modes, rapid multiple captures, and physical hardware remain unverified.
- **Operator (initial review):** At 200% text scale on 720×1280, active template/report context, shutter, photo count and return action were visible and controls met focused test’s 56dp shutter / 48dp back checks. That viewport alone did not reveal the smaller-screen overlap.
- **Evidence Keeper (initial review):** `ReportHomeFontScaleInstrumentedTest#cameraControlsRemainAccessibleAt200PercentFontScale` passed on API36 at 720×1280. The earlier 480×854 attempt stopped before CameraX because the test waited for an off-screen empty-state label; later scroll-aware test interaction reached CameraX and reproduced the actual overlap.

**Initial decision:** retain CameraX and layout; no camera bug fix applied at the 720×1280-only checkpoint. Physical testing remains `DEFERRED — OWNER APPROVED`.
 
## Follow-up Council review — 2026-10-28

**Observed defect:** on API36 at 480×854 / 200% font scale, the report-context surface overlaid nearly the entire camera preview. The failing assertion recorded preview bounds `Rect(24,268–456,748)` and context bounds `Rect(40,284–440,732)` in `camera-context-overlap-red-instrumentation.log`. Pre-fix screenshot: `camera-small-viewport-live.png`; post-fix screenshots: `camera-small-viewport-live-after-fix.png` and `camera-standard-viewport-live-after-fix.png`.

- **Contrarian:** Do not reduce system font scale or truncate the report identity. Moving the context below the preview consumes vertical space and may put controls below the fold; the camera page is already scrollable, and the shutter/back controls must remain reachable.
- **First Principles:** Keep the live scene unobscured; show template and photo count as readable content adjacent to the preview rather than over it.
- **Risk Officer:** No CameraX binding, capture, lifecycle, EXIF, preview crop, schema, or stored data changed. `CameraPreview` remains 240dp/FILL_CENTER. The host already applies safe-drawing insets. Layout risk is limited to vertical scrolling.
- **Operator:** At 480×854/200%, preview and context no longer overlap; capture and return controls remain accessible by scrolling. The 720×1280/200% screenshot also shows the full controls after scroll.
- **Evidence Keeper:** The geometric regression test failed before the layout change, then `cameraControlsRemainAccessibleAt200PercentFontScale` passed at both 480×854 and 720×1280. `cameraCaptureIsCommittedToPinnedActiveReportWithoutRewritingSource`, `leavingCameraDuringCaptureLeavesNoPendingFileOrBrokenPhotoRow`, and `cameraCaptureStatusUsesSharedAutoOrderAfterCommit` each passed after using the test suite’s explicit `open-camera` tag/scroll path and waiting for async preview state. Initial direct-text attempts failed before camera streaming; treat those as test-sequence failures, not proven product regressions. See the named result logs under `test-results/v2-g07/` and before/after screenshots.

**Decision:** move `CameraReportContext` out of the `CameraPreview` Box and render it immediately below the preview. Preserve full text size; do not change CameraX or the 240dp preview. This targeted change is verified, not a V2-G07 gate approval.

**Unresolved:** Project context awaits Project integration; full 07-05 one-hand/photo-review acceptance, navigation-mode/accessibility matrix, rapid multi-capture/report switch/reopen, physical hardware and owner visual sign-off remain open. V2-G07 remains partial.
 
## Follow-up Council review — landscape rotation and capture cancellation — 2026-10-28

- **Contrarian:** The first timeout was not proof of a stopped camera stream. It asked whether a status label was on-screen; the landscape screenshot showed the preview surface while lower content was outside the viewport.
- **First Principles:** The production status tag is composed only when `previewStreaming` is true. `assertExists()` verifies that state without requiring the node to be on-screen. The test then scrolls to the shutter, observes a pending capture, exits during capture, and checks cleanup/data integrity.
- **Risk Officer:** No CameraX production code, lifecycle binding, image data, or database changed in this follow-up. The `dumpsys media.camera` snapshot was taken after instrumentation termination; its empty output-stream state is not evidence about the live timeout.
- **Operator:** API36 landscape capture screenshot shows the active template/Report context, streaming state, one captured photo and shutter after scrolling. The 480×854/720×1280 200%-font tests separately cover small-screen controls; navigation modes and full TalkBack usage remain outstanding.
- **Evidence Keeper:** `leavingCameraDuringCaptureLeavesNoPendingFileOrBrokenPhotoRow` passed on `emulator-5560` (API36), `OK (1 test)`, 13.695 s. Build and both update installs succeeded. Earlier `assertIsDisplayed()` timeout evidence remains in `test-results/v2-g07/landscape-cancel-preview-diagnostic-20261028-030908/`; corrected run is in `camera-landscape-cancel-semantic-20261028-0316/`. Separate orientation tests verify source EXIF, dimensions, hash and Report association.
- **Camera environment:** AVD config uses `webcam0` for the back camera and `none` for front; the host webcam enumerates as `NYK NEMESIS`. CameraX validator warnings remain. These emulator checks do not prove physical camera compatibility.

**Decision:** classify the earlier timeout as a test visibility false negative, supported by the corrected test’s successful capture/cancel assertions. Keep the landscape/cancel scenario and failure evidence. Mark only V2-07-06 complete; do not mark V2-G07 PASS.

## Follow-up Council review — navigation modes and accessibility matrix — 2026-10-28

- **Contrarian:** Passing a large-font test in two navigation modes does not prove one-handed physical ergonomics, real-device insets, or actual spoken TalkBack output. Keep those distinct from the matrix result.
- **First Principles:** Camera input has no editable field; entering it explicitly clears focus and hides the software keyboard. Test the actual differences that affect camera controls: viewport/font scale, system navigation affordance, and exposed semantic actions.
- **Risk Officer:** Only disposable `emulator-5560` was changed. Baseline gesture setting was `navigation_mode=2`; three-button testing used `navigation_mode=0`; afterward `enable-exclusive` restored gestural mode, verified by setting `2` and `[x] gestural` / `[ ] threebutton`. No physical device, app data reset, or production source change.
- **Operator:** The 720×1280 / 200% camera controls and 56dp shutter / 48dp Back targets passed in both navigation modes. The side-by-side capture shows the camera controls above the gesture pill versus three-button system bar. Controls may require scrolling at large text.
- **Evidence Keeper:** The focused `ReportHomeFontScaleInstrumentedTest#cameraControlsRemainAccessibleAt200PercentFontScale` returned `OK (1 test)` in gesture and three-button modes. Existing post-fix 480×854 and 720×1280 / 200% runs remain the viewport evidence; default 1.0 camera runtime evidence is retained separately. The test verifies Compose Button roles and `OnClick` accessibility semantics, not spoken TalkBack. Paired PNG, raw screenshots, mode-state captures and logs are under `test-results/v2-g07/camera-nav-modes-api36-20261028-032310/`.

**Decision:** mark only V2-07-07 complete against its emulator matrix. Keep 07-04/05/08 and V2-G07 open; physical tests stay `DEFERRED — OWNER APPROVED`, and no gate is promoted.

## Follow-up Council review — multi-capture, Report switch, and process restart — 2026-10-28

- **Contrarian:** Two successful captures followed by a Report switch do not establish burst latency, universal device behavior, or camera-hardware compatibility. This is a scoped integrity test, not proof that all camera UX is complete.
- **First Principles:** The critical invariant is one correct `reportId` per captured photo and a stable active Report. The focused scenario created Report A/B, captured 2/1 photos, switched to B and back to A, force-stopped the app process, reopened both, and rechecked the records.
- **Risk Officer:** The test used a unique debug database, active-report key, and template directory. Original source files were preserved and their stored SHA-256/byte sizes/paths were compared before and after restart; the instrumented cleanup ran, and all isolated fixture paths were verified absent. No product database/schema or physical device changed.
- **Operator:** Emulator UI screenshots show the real CameraX virtual preview/count, the dashboard with both synthetic Reports, and each Report reopened with its own photos. This does not test one-handed use on physical hardware or owner visual acceptance.
- **Evidence Keeper:** Capture and verify phases each returned `OK (1 test)` on explicit API36 `emulator-5560`. `before-restart.tsv` and `after-restart.tsv` are byte-identical; the verifier also checked source files against their hashes and report association. Exact commands, logs, screenshots, environment, cleanup and retained earlier test-selector failures are indexed in `test-results/v2-g07/camera-multi-report-restart-api36/5697f0b4da974a838962eacc57fc5b80/verification.md`. Earlier selector/lazy-list failures were test-navigation false negatives; no product regression was reproduced.

**Decision:** mark only V2-07-08 complete for the API36 emulator scenario. Keep V2-G07 `PARTIAL`; Project context and V2-07-05 remain open, and physical testing remains `DEFERRED — OWNER APPROVED`. V1 Gate 2 remains `IN_PROGRESS`. No independent reviewers were represented by this structured Council pass.
## Follow-up Council review — V2-07-05 camera controls and photo review — 2026-10-28

**Confirmed UX gap:** The existing API36 camera screenshot exposed the shutter and count, but the only return button was after status/latest-photo content in the scrollable camera column. A focused pre-change test failed because no direct photo-review action was present. The existing Report detail already renders the saved photo preview.

- **Contrarian:** A second action returning to the same Report could clutter the camera. Keep the existing explicit `Kembali ke laporan` button and add only a compact action beside the count; it addresses the demonstrated offscreen path without adding a new screen.
- **First Principles:** Reviewing a captured photo means returning to the same Report’s existing photo list. Reuse `onBack`; do not add a new navigation state or duplicate photo viewer.
- **Risk Officer:** Change is limited to the camera context UI. It does not touch CameraX binding, the shutter/save path, preview size, database, photo source, PDF or permissions. Existing cancellation cleanup remains; no user data was used.
- **Operator:** At standard API36 viewport, the count and direct action are visible while the shutter remains available. The label is `Kembali` at zero photos and `Lihat foto` after capture. Small-screen/200% accessibility regression passed. Actual physical one-hand reach/comfort remains untested and deferred.
- **Evidence Keeper:** TDD RED failed on the missing `camera-review-photos` action; the focused GREEN returned `OK (1 test)` and verified that it opens the saved photo preview. The 480×854/200% focused camera accessibility check also returned `OK (1 test)`. Screenshots and logs are under `test-results/v2-g07/camera-photo-review-api36/verification.md`. This is a structured review by one orchestrator, not five independent reviewers.

**Decision:** retain the minimal visible review/back affordance; do not alter CameraX or the 240dp preview. Emulator-testable controls are verified for this flow, but V2-07-05 remains `PARTIAL`/unchecked until physical one-hand ergonomics are reviewed. V2-G07 remains partial; V1 Gate 2 remains `IN_PROGRESS`; no gate is promoted.

## Owner clarification — Timestamp Camera-style in-app viewfinder — API36

**Owner-approved behavior:** Camera entry remains a FotoLapor screen using CameraX. It must not launch Android's system camera. The user expects a real-time viewfinder with a visible date/time watermark and familiar capture controls, similar in interaction to the supplied Timestamp Camera references. GPS remains optional and consent-gated; a location/map/speed/compass feature was not requested by this clarification.

- **Contrarian:** Importing every Timestamp Camera feature or adding a camera library would increase scope and dependency risk. The existing CameraX capture path already works; only its presentation and live overlay need adaptation.
- **First Principles:** Keep the active Report as the capture authority. Render a live metadata overlay over the preview, save the original through the existing capture transaction, and let the existing watermark derivative/export pipeline render metadata without overwriting the source.
- **Risk Officer:** New built-in Report snapshots include time by default; existing Reports keep their saved watermark snapshot. GPS settings are not broadened. Capture, Room, EXIF, PDF and DOCX engines were not rewritten.
- **Operator:** The final API36 screenshots show a full-bleed preview, active Project/Report, date and time, large shutter, review/count controls, and a compact back affordance. At 200% font scale the tested project/report titles and controls remain within the viewport.
- **Evidence Keeper:** API36 focused build succeeded; 100% and 200% camera layout tests each completed 1/1; portrait/landscape capture and EXIF/report association test completed 1/1. Screenshots, logs and APK identity are in `test-results/v2-g07/timestamp-camera-api36/verification.md`. CameraX emitted its expected missing-front-camera validator warning on the single-camera AVD; tests still bound and captured through the available virtual back camera. No physical handset test was performed.

**Decision:** adapt the existing CameraX screen to the owner-provided Timestamp Camera interaction pattern; no external intent, new dependency, database migration or camera engine replacement. Keep V2-G07 partial, physical ergonomics deferred, and V1 Gate 2 `IN_PROGRESS`. This is one orchestrator's structured Council pass, not five independent reviewer sign-offs.

## Follow-up Council — Project/Report camera context and ownership — API36

- **Evidence Keeper:** `ReportHomeProjectInstrumentedTest#cameraLayoutBoundsDoNotOverlapAt100PercentFontScale` and `#cameraLayoutBoundsDoNotOverlapAt200PercentFontScale` each returned `OK (1 test)` in `test-results/v2-g07/camera-overlap-recheck-20261028/test-project-context-green2-{100,200}.log`. Their assertions verify exact Project/Report titles, active Report identity, camera view/control semantics and in-viewport bounds.
- The new `CameraMultiReportRestartInstrumentedTest` run `e0a66d70cab443a79f901c3c94a7342a` separately verifies CameraX capture rows remain assigned to the correct active Report, A=2/B=1, including after host-forced process restart and byte-identical database/file snapshots.
- **Decision:** V2-07-04 is now evidence-complete for the tested API36 emulator contexts. This does not close V2-G07: V2-07-05's physical one-hand ergonomics remains deferred, its remaining physical/hardware checks are not tested, and the gate acceptance checklist still contains other open criteria. Physical testing stays `DEFERRED — OWNER APPROVED`; V1 Gate 2 stays `IN_PROGRESS`. One orchestrator, not five independent reviewer sign-offs.
