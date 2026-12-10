# Legacy BMAD reconciliation and test status

Primary historical document: [todo-v2.md](https://github.com/jonatanfelix/FotoLapor/blob/dccdffc74191444cd7aad3d0ecacef72282622b0/todo-v2.md#L35). README explicitly says no local emulator outputs, BMAD archive, machine `local.properties` or local credentials are included. BMAD v6.12.4 core+bmm is a historical report only; recover from authorized local worktree; do not invent archived docs.

| Item | Current status and action |
|---|---|
| Formal Gate 0 | Historical PASS; preserve history. |
| Formal Gate 1 | Historical APPROVED WITH CONDITIONS; recover exact conditions. |
| Formal Gate 2 | IN_PROGRESS; do not mark complete. |
| Physical device | DEFERRED — OWNER APPROVED; new authorization and hardware needed. |
| 35 focused JVM | Historical 35/35; no fresh execution. |
| API36 aggregate | Historical 190 total: 143 PASS, 37 FAIL, 10 SKIP. Triage 18 stale selector/fixture, 14 harness/environment, 5 unknown; four import cases need isolation. Do not discard failures as test noise. |
| 20 photos | Historical PDF 11 pages, opens, footer present. Visual not approved. |
| 300 rows | Historical 151 pages, 310,543,877 bytes, 65.3 sec, sampled PSS 708,778 KiB. Only four images repeated; not 300 unique images, not a target. |
| Previous emulator | Historical adb getprop timeout; no fresh launch. |
| Room schema | Earlier audit cited v7; current source v10, migration chain 1→10. D04 persistence decision has source implementation as typed Room rows, verify owner disposition. |
| Full canvas | Roadmap deferred full freeform; current code includes limited canvas. Preserve existing supported behavior, do not expand it until D02; reconcile scope in owner review. |
| Visual baseline 4 PDFs | Not approved in roadmap; owner latest says not Word-like. Four new proposed families; actual PDF visual gate mandatory. |
| PDFme POC | `PdfmeWebViewPocTest.kt` @Ignore requiring pushed bundle/font. Not comparative benchmark proof. Do not enable in normal product or count as PASS. |
| Existing settings | Preserve unless proven defect; camera watermark settings added contextually, not rewrite global settings. |

Missing local evidence named in roadmap: 01_AUDIT_REPORT.md–09_EXECUTIVE_SUMMARY.md, REQUIREMENTS_DELTA.md, IMPLEMENTATION_GATE.md, PDF_PERFORMANCE_PLAN.md, POST_AUDIT_DECISIONS.md, PROJECT_MIGRATION_PLAN.md, REGRESSION_FAILURE_TRIAGE.md, FOTOLAPOR_COUNCIL_DEEP_AUDIT_2026-10-27.md; historical BMAD epic/story/todo.txt referenced but not present in GitHub snapshot. Recover read-only at G00. Reconcile discrepancies with explicit owner decision, not by treating newer source as authorization. Locked V2-CONTRACT-01–16 reproduced in product contract. Pending V2-DEC-01–08 mapped in decision register.

## Baseline execution plan

Current environment lacks adb/emulator/SDK and direct DNS; no app run. On the authorized dev machine: JDK17, SDK API36/24, emulator with camera scene and isolated application data; `gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest`, `adb devices -l`, targeted instrumentation then `:app:connectedDebugAndroidTest`. Save exact stdout/stderr and JUnit XML. Compare with historical 190 counts by test ID (suite has evolved); separately triage the same 37 failures. Preserve skip reasons. Do not run `pm clear`, uninstall or destructive migration against user data. No production APK claims in this package.
