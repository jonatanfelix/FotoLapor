# Council Review — V2-G04 Template/PDF Prototype

**Decision:** `EXPERIMENT EVIDENCE READY — OWNER VISUAL DECISION REQUIRED`. This is not approval of the visual baseline and does not close V2-G04. One orchestrator applied five perspectives; no independent agent review is claimed.

## Proposal

Use four synthetic, structurally distinct report samples and an isolated bounded-block Compose prototype, while retaining the current `LayoutPlan`, preview renderer, and `PdfExportEngine`. Keep all work test-only until the owner selects visual baselines and the remaining V2 gates authorize product changes.

## Proposal → challenge → revision → re-evaluation

- **Contrarian:** A second editor or PDF renderer would duplicate existing components. Four sample PDFs could also be mistaken for professional-ready deliverables. **Revision:** use the existing renderer/exporter only; label every output `DATA CONTOH`; keep the prototype under `androidTest`; explicitly deny G06/professional approval.
- **First Principles:** The core uncertainty is whether different work types need different document structures and whether changing a block updates the page. Rebuilding an editor or importing Word is not needed to answer that. **Revision:** sample Sales, AC Service, Inspection, Construction Progress; edit only a bounded in-memory sample and test the shared plan/render path.
- **Risk Officer:** Product database, immutable template revisions, source photos, Room schema, dependencies, and existing PDF contracts must remain untouched. Pagination defects could be hidden by hand-tuned fixtures. **Re-evaluation:** no production data/code changed; all 20 images are synthetic. The AC 20-photo output visibly leaves only the signature line on its last page; keep this finding and do not tune the exporter or conceal it. Construction 4-up photos are small under current geometry. These are unresolved visual risks.
- **Operator:** Clear sample names and report-specific tables/photos help field users compare styles. **Revision:** the bounded prototype now demonstrates catalog→preview→edit→live plan→reorder→save on API36 at 480×854, but only for Sales. The editor requires scrolling between controls and preview; no real users tested learnability, and the saved file is not reusable product state.
- **Evidence Keeper:** Emulator instrumentation and generated files support only the measured scope. The final full-flow test returned `OK (1 test)` at 480×854; existing focused tests cover the sample generator and immediate edit/reorder. Every sample PDF reopened with `PdfRenderer`; all-page footer-region ink checks and prior manual inspections are documented. Physical, owner, full intermediate-page, and product-persistence claims remain unverified.

## Decision and unresolved dissent

Retain the existing PDF engine and shared layout plan. Continue only bounded G04 design/prototype work. The test-only proof establishes that the current engine can produce the four sample structures and that title/block changes update the sample preview; it does not establish professional quality, complete product UX, or cross-device behavior.

Unresolved, material:
1. Owner has not selected/approved the four visual baselines.
2. AC Service’s multi-page ending has an orphaned signature line; no root cause was isolated.
3. Construction’s four-column thumbnails are visibly small.
4. V2-04-08 is now demonstrated by the isolated Sales-only test prototype, not production UI or durable template persistence. Only Sales has editable blocks; the editor scrolls between property controls and preview; other sample designs are preview-only. Product builder usability remains untested.
5. Preview placeholder photos and exported photo pixels differ; pixel-level preview/PDF parity is not established.

**Next permitted action:** keep V2-G04 `IN PROGRESS`; request owner selection of the four sample baselines before G05/G06 product changes. Continue independent migration-fixture or other TODO work only where its prerequisites are met. V1 Gate 2 remains `IN_PROGRESS`; physical tests remain `DEFERRED — OWNER APPROVED`.