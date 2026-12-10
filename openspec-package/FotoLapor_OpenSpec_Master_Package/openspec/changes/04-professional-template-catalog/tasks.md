# Tasks: 04-professional-template-catalog

## 1. Preflight and baseline

- [ ] 1.1 Verify pinned checkout and dependency changes are reviewed; record commit, AVD details, source diff, current failing/passing/skipped tests, and affected before screenshots. Gate: no destructive user-data operation and no unresolved owner decision for the work being started.
- [ ] 1.2 Reproduce the relevant problem IDs (P13 P14 P03) on an isolated fixture or explicitly record inability. Record raw output and add a failing regression test before touching production behavior.

## 2. Behavior implementation and focused verification

- [ ] 2.1 **R17: Visual template discovery.** Dependencies: C04/1.1-1.2; 01-stabilize-report-composition; owner gate D01. Inspect `report/TemplateSelectionFlow.kt; report/TemplateCatalogPreview.kt; report/BuiltInTemplates.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R17: Compose gallery search/filter and preview tests; thumbnail vs generated sample PDF visual check. Acceptance: all R17-S01, R17-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.2 **R18: Professional document families.** Dependencies: C04/1.1-1.2; 01-stabilize-report-composition; owner gate D01 D06. Inspect `report/BuiltInTemplates.kt; report/ReportPreviewCompiler.kt; layout/DocumentDesignTokens.kt; layout/LayoutPlan.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R18: Golden fixture PDFs for all eight; owner review 4 families; actual 100% zoom/print proof; pagination matrix. Acceptance: all R18-S01, R18-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.3 **R19: Revisions for redesigned templates.** Dependencies: C04/1.1-1.2; 01-stabilize-report-composition; owner gate D06. Inspect `report/BuiltInTemplates.kt; template/TemplateDocumentStore.kt; report/TemplateSelectionFlow.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R19: BuiltInTemplatesTest, TemplateDocumentStoreTest, legacy/new report parity and entitlement instrumentation. Acceptance: all R19-S01, R19-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

- [ ] 2.4 **R20: Adaptable photo layout and optional fields.** Dependencies: C04/1.1-1.2; 01-stabilize-report-composition; owner gate D06. Inspect `layout/LayoutPlan.kt; report/ReportPreviewCompiler.kt; docx/PhotoGridStyle.kt`; implement only the behavior in the delta spec, following design.md and preserving baseline. Test T-R20: 0/1/2/3/4/5/17 fixtures; long text, Unicode, mixed dimensions; actual PDF visual & content assertions. Acceptance: all R20-S01, R20-S02 outcomes hold. Evidence: raw unit/instrumentation output, relevant screen/PDF/manifest artifact and exact commit; no skipped mandatory case.

## 3. Integration and release gates

- [ ] 3.1 Run the affected existing suites plus new cases on API 36 and minimum-supported API 24 Android emulators. Run the screen-size and permission matrix, compare source/record hashes and report layout manifests where applicable. Record emulator configuration, exact commands, raw logs, screenshots and failures; fix/retest until mandatory cases pass.
- [ ] 3.2 Run the dependency and regression gates listed in the master test plan, including unique photo workloads where relevant. Reconcile each case with the traceability matrix. Preserve Gate 2 status unless separately authorized and supported by complete evidence.
- [ ] 3.3 Re-run OpenSpec strict validation and review delta/task coverage; collect owner-required visual/security decisions. Update task evidence only after actual verification. Archive only after implementation, approval and all required tasks pass; never archive during planning.
