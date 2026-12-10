# FotoLapor V3 Engineering Package

Owner-authorized V3 work in the isolated `FotoLapor-overnight` workspace. This package supplements rather than rewrites V1 BMAD or V2 history.

## Audit and product
- `CURRENT_STATE_AUDIT.md` — source and historical evidence inventory.
- `OPEN_SOURCE_ADAPTATION_MATRIX.md` — six reference reviews, bounded to what was inspected.
- `TEMPLATE_BUILDER_V3_PRD.md` — product behavior and acceptance criteria.
- `BUILDER_INTERACTION_SPEC.md` — screen and state contracts.
- `UI_DESIGN_CONTRACT_V3.md` — visual/accessibility contract; not owner visual approval.
- `COUNCIL_REVIEW.md` — integrated five-lens decision and dissent.

## Architecture and integrity
- `TEMPLATE_SCHEMA_ADR.md` — selected hybrid direction for isolated POC; not production rollout approval.
- `MIGRATION_SAFETY_PLAN.md` — additive Room v8→v9 design; no user DB migration.
- `PDF_LAYOUT_ARCHITECTURE.md` — shared `LayoutPlan` contract and parity criteria.
- `DATA_INTEGRITY_REPORT.md` — existing invariants and V3 failure boundaries.

V1 Gate 2 remains `IN_PROGRESS`. Historical evidence is not a fresh V3 run. Physical testing remains deferred by owner approval. No default/user database migration has been performed.

## Deliverable and current evidence map — 2026-10-31

| Required deliverable | Artifact | Current evidence / status |
|---|---|---|
| Current-state audit | `CURRENT_STATE_AUDIT.md` | Source-path/status inventory; bounded API36 addenda include Quick Builder, actual PDF, migration fixtures and typed Coba Isi. Historical rows remain historical; audit is not a whole-app fresh run. |
| Open-source research | `OPEN_SOURCE_ADAPTATION_MATRIX.md` | pdfme, Form.io, FormsOffline, Reorderable, Reporter and PhotoReport; repository/file or official-doc basis, license/source limits, adoption decision. No repository was cloned or run. |
| V3 PRD | `TEMPLATE_BUILDER_V3_PRD.md` | Quick/Advanced Builder, data/presentation separation, scoped field rollout and acceptance; not owner visual approval. |
| Interaction specification | `BUILDER_INTERACTION_SPEC.md` | Template design vs Report fill, sandbox/no-write and preview contracts; runtime proof is only for named focused paths. |
| UI design contract | `UI_DESIGN_CONTRACT_V3.md` | Tokens, components and accessibility targets; proposed contract, not approval of final appearance. |
| Template schema ADR | `TEMPLATE_SCHEMA_ADR.md` | Existing immutable-revision hybrid and bounded test direction; production schema/rollout remains gated. |
| Migration safety | `MIGRATION_SAFETY_PLAN.md` | Additive Room path and disposable-fixture evidence; no default/user database migration or rollout. |
| PDF architecture | `PDF_LAYOUT_ARCHITECTURE.md` | Shared `LayoutPlan`/renderer contract and parity criteria; no engine replacement. |
| Implementation plan | `IMPLEMENTATION_PLAN.md` | Verticals and tested slices; latest typed-sandbox evidence appended; next product/UI work remains subject to V2 gates. |
| Test traceability | `TEST_TRACEABILITY_MATRIX.md` | Requirement-to-source/test/evidence mapping; latest typed sandbox is 1/1 API36 with explicit limits. |
| Preview/PDF parity | `PREVIEW_PDF_PARITY.md` | `PARTIAL`; actual PDF and preview evidence exist, but comparable full-page/multipage geometry parity is not verified. |
| Full E2E verification | `FULL_E2E_VERIFICATION.md` | Named bounded journeys, including typed Coba Isi; not a complete end-to-end product sign-off. |
| Data integrity | `DATA_INTEGRITY_REPORT.md` | Report/template/photo ownership and migration/revision evidence; production migration and full rollback/recovery remain gated. |
| Visual review | `VISUAL_REVIEW.md` | Captured screens/output and known sparse PDF; not owner-approved. |
| Next safe action | `NEXT_SAFE_ACTION.md` | Latest focused evidence and dependency-safe next action; Gate 2 and physical-device statuses preserved. |

### Current dependency decision

- The V3 typed Coba Isi acceptance is verified for one synthetic schema; no product behavior defect was found in that slice.
- `todo-v2.md` still records V2-G01 unresolved and V2-G04 owner visual selection pending; V2-G05/G06 are downstream. V2-G03 remains dependent on the G02 migration/owner decisions. These are authorization dependencies, not emulator/tool failures.
- Existing independent camera/API36 work and migration fixtures are already evidenced; physical one-hand testing remains `DEFERRED — OWNER APPROVED`. Do not repeat those runs without a regression trigger.
- No additional product code or PDF style change is authorized until the relevant decision/gate is resolved. This package does not mark any gate or MVP complete.
