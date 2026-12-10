# Tasks: 02-streamline-camera-workflow

## 1. Preflight and baseline

- [ ] 1.1 Verify pinned checkout and dependency changes are reviewed; record commit, AVD details, source diff, current failing/passing/skipped tests, and affected before screenshots. Gate: no destructive user-data operation and no unresolved owner decision for the work being started.
- [ ] 1.2 Reproduce the relevant problem IDs (P05 P06 P07 P08) on an isolated fixture or explicitly record inability. Record raw output and add a failing regression test before touching production behavior.

## 2. Behavior implementation and focused verification

- [ ] 2.1 **R05: Clear camera destination.** Dependencies: C02/1.1-1.2; none; owner gate none. Inspect `report/ReportHomeActivity.kt; report/CameraCaptureScreen.kt; report/data/PhotoRepository.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R05: CameraMultiReportRestartInstrumentedTest extension; 2 reports same title, rapid switch. Acceptance: all R05-S01, R05-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.2 **R06: Familiar capture controls.** Dependencies: C02/1.1-1.2; none; owner gate none. Inspect `report/CameraCaptureScreen.kt; report/ReportHomeActivity.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R06: Compose semantics + ADB screenshot small screen, supported/unsupported capabilities; physical camera verification. Acceptance: all R06-S01, R06-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.3 **R07: Live watermark settings.** Dependencies: C02/1.1-1.2; none; owner gate D03. Inspect `report/CameraCaptureScreen.kt; report/ReportHomeActivity.kt; watermark/ReportPhotoWatermarkConfig.kt; watermark/PhotoWatermarkRenderer.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R07: Compose watermark sheet tests; pixel/text checks; GPS consent cases. Acceptance: all R07-S01, R07-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.4 **R08: Template-aware photo category.** Dependencies: C02/1.1-1.2; none; owner gate none. Inspect `report/CameraCaptureScreen.kt; report/data/PhotoRepository.kt; report/ReportPreviewCompiler.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R08: Instrumented capture for general and category templates; stable ID and pair tests. Acceptance: all R08-S01, R08-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.5 **R09: Capture framing and orientation.** Dependencies: C02/1.1-1.2; none; owner gate none. Inspect `report/CameraCaptureScreen.kt:639-702; report/data/PhotoRepository.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R09: Emulator camera virtual scene markers, EXIF, rotation; physical device parity; document preview crop policy. Acceptance: all R09-S01, R09-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.6 **R10: Reliable shutter and recovery.** Dependencies: C02/1.1-1.2; none; owner gate none. Inspect `report/CameraCaptureScreen.kt; report/data/PhotoRepository.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R10: Fault injection + repeated capture, process death, temp cleanup, permission denial, low storage. Acceptance: all R10-S01, R10-S02, R10-S03 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

## 3. Integration and release gates

- [ ] 3.1 Run the affected existing suites plus new cases on API 36 and minimum-supported API 24 Android emulators. Run the screen-size and permission matrix, compare source/record hashes and report layout manifests where applicable. Record emulator configuration, exact commands, raw logs, screenshots and failures; fix/retest until mandatory cases pass.
- [ ] 3.2 Run the dependency and regression gates listed in the master test plan, including unique photo workloads where relevant. Reconcile each case with the traceability matrix. Preserve Gate 2 status unless separately authorized and supported by complete evidence.
- [ ] 3.3 Re-run OpenSpec strict validation and review delta/task coverage; collect owner-required visual/security decisions. Update task evidence only after actual verification. Archive only after implementation, approval and all required tasks pass; never archive during planning.
