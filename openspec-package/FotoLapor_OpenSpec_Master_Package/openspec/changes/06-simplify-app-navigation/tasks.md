# Tasks: 06-simplify-app-navigation

## 1. Preflight and baseline

- [ ] 1.1 Verify pinned checkout and dependency changes are reviewed; record commit, AVD details, source diff, current failing/passing/skipped tests, and affected before screenshots. Gate: no destructive user-data operation and no unresolved owner decision for the work being started.
- [ ] 1.2 Reproduce the relevant problem IDs (P19 P20 P21) on an isolated fixture or explicitly record inability. Record raw output and add a failing regression test before touching production behavior.

## 2. Behavior implementation and focused verification

- [ ] 2.1 **R26: Resume existing work.** Dependencies: C06/1.1-1.2; 02-streamline-camera-workflow, 04-professional-template-catalog, 05-smart-template-editor; owner gate none. Inspect `report/ReportHomeActivity.kt; report/data/ReportRepository.kt; report/ReportHomeViewModel.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R26: UI navigation + corrupt active preference, same-name reports, restart, archive/delete cases. Acceptance: all R26-S01, R26-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.2 **R27: Guided first report creation.** Dependencies: C06/1.1-1.2; 02-streamline-camera-workflow, 04-professional-template-catalog, 05-smart-template-editor; owner gate D07. Inspect `report/ReportHomeActivity.kt:3303-3350; report/TemplateSelectionFlow.kt; report/OnboardingScreen.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R27: UI first-run/reset in isolated DB, existing project and required field fixture; count interactions. Acceptance: all R27-S01, R27-S02, R27-S03 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.3 **R28: Clear navigation and actions.** Dependencies: C06/1.1-1.2; 02-streamline-camera-workflow, 04-professional-template-catalog, 05-smart-template-editor; owner gate D01. Inspect `report/ReportHomeActivity.kt:3587-3643; report/TemplateSelectionFlow.kt; report/AppSettingsScreen.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R28: Compose UI route tests; screen walkthrough; TalkBack semantics; process restoration. Acceptance: all R28-S01, R28-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.4 **R29: Accessible responsive states.** Dependencies: C06/1.1-1.2; 02-streamline-camera-workflow, 04-professional-template-catalog, 05-smart-template-editor; owner gate D01. Inspect `report/ReportHomeActivity.kt; report/CameraCaptureScreen.kt; report/CustomTemplateScreens.kt; report/ReportPreviewScreen.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R29: ReportHomeFontScaleInstrumentedTest + screenshots API24/36, light/dark, TalkBack; check 48dp semantics bounds. Acceptance: all R29-S01, R29-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

## 3. Integration and release gates

- [ ] 3.1 Run the affected existing suites plus new cases on API 36 and minimum-supported API 24 Android emulators. Run the screen-size and permission matrix, compare source/record hashes and report layout manifests where applicable. Record emulator configuration, exact commands, raw logs, screenshots and failures; fix/retest until mandatory cases pass.
- [ ] 3.2 Run the dependency and regression gates listed in the master test plan, including unique photo workloads where relevant. Reconcile each case with the traceability matrix. Preserve Gate 2 status unless separately authorized and supported by complete evidence.
- [ ] 3.3 Re-run OpenSpec strict validation and review delta/task coverage; collect owner-required visual/security decisions. Update task evidence only after actual verification. Archive only after implementation, approval and all required tasks pass; never archive during planning.
