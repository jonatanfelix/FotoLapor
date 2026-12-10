# Tasks: 01-stabilize-report-composition

## 1. Preflight and baseline

- [ ] 1.1 Verify pinned checkout and dependency changes are reviewed; record commit, AVD details, source diff, current failing/passing/skipped tests, and affected before screenshots. Gate: no destructive user-data operation and no unresolved owner decision for the work being started.
- [ ] 1.2 Reproduce the relevant problem IDs (P01 P02 P03 P04) on an isolated fixture or explicitly record inability. Record raw output and add a failing regression test before touching production behavior.

## 2. Behavior implementation and focused verification

- [ ] 2.1 **R01: Palette isolation.** Dependencies: C01/1.1-1.2; none; owner gate none. Inspect `layout/LayoutCanvasStyles.kt; layout/DocumentDesignTokens.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R01: JVM token/identity + instrumented pixel sampling on actual Canvas; alternating and concurrent order. Acceptance: all R01-S01, R01-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.2 **R02: Explicit photo allocation.** Dependencies: C01/1.1-1.2; none; owner gate D06. Inspect `docx/PhotoFlowMapping.kt; layout/LayoutPlan.kt; report/ReportPreviewCompiler.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R02: JVM allocation fixtures plus instrumented PDF unique ID fixture; order and category assertions. Acceptance: all R02-S01, R02-S02, R02-S03 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.3 **R03: Shared geometry validation.** Dependencies: C01/1.1-1.2; none; owner gate none. Inspect `report/CanvasEditorScreen.kt; template/TemplateDocumentStore.kt; layout/LayoutPlan.kt; layout/LayoutCanvasStyles.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R03: Boundary tests across portrait/landscape; long strings; intentional/obstructive overlap; preview and PDF assertions. Acceptance: all R03-S01, R03-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.4 **R04: Deterministic continuation and parity.** Dependencies: C01/1.1-1.2; none; owner gate none. Inspect `layout/LayoutPlan.kt; report/ReportPreviewCompiler.kt; TemplatePagePreviewRenderer.kt; pdf/PdfExport.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R04: Unit layout golden manifest; emulator PDF raster comparison; old version fixtures; no byte-identical promise for PDF metadata. Acceptance: all R04-S01, R04-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

## 3. Integration and release gates

- [ ] 3.1 Run the affected existing suites plus new cases on API 36 and minimum-supported API 24 Android emulators. Run the screen-size and permission matrix, compare source/record hashes and report layout manifests where applicable. Record emulator configuration, exact commands, raw logs, screenshots and failures; fix/retest until mandatory cases pass.
- [ ] 3.2 Run the dependency and regression gates listed in the master test plan, including unique photo workloads where relevant. Reconcile each case with the traceability matrix. Preserve Gate 2 status unless separately authorized and supported by complete evidence.
- [ ] 3.3 Re-run OpenSpec strict validation and review delta/task coverage; collect owner-required visual/security decisions. Update task evidence only after actual verification. Archive only after implementation, approval and all required tasks pass; never archive during planning.
