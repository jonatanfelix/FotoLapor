# FotoLapor Gate 1 — Evidence Packet

**State:** Independent Council review complete; Gate 1 approved with conditions by delegated authority. This does not imply Gate 2, product implementation, or release PASS.

## Decision question

Approve the existing, scoped Android architecture as the baseline for FotoLapor MVP implementation, using a bounded DOCX compatibility profile and native offline PDF renderer, with unresolved release/performance questions assigned explicit verification gates? This is not approval of general Microsoft Word fidelity, release readiness, or any untested runtime behavior.

## Baseline facts

- Existing source of truth is `_bmad-output/planning-artifacts/` and `implementation-artifacts/sprint-status.yaml`; no PRD, UX, architecture, ADR, or epic is regenerated.
- Current app is a one-module Kotlin/Compose feasibility harness (`com.fotolapor.poc`), not the product core. It has no CameraX, Room, DataStore, WorkManager, report persistence, or full product UI.
- The official API 36 x86_64 AVD ran with airplane mode enabled. A prior clean build passed 22 unit test methods per Debug and Release (44 executions) plus an earlier 3-test instrumentation run. The final Debug suite passed 29/29 unit tests and the strict full instrumentation suite passed 9/9; APK build/install/launch also passed. A physical Infinix X6528B/Android 13 passed minimal app launch/UI test 1/1 over Wi-Fi ADB; both `pm install -r` and the `--no-streaming --no-incremental` alternative succeeded on that Wi-Fi endpoint. Neither instrumented environment implements the product's camera/report workflows.
- The BMAD example DOCX (SHA-256 `ad6c5f7a1c6a6d7d59976e1679ffe54f69dcd7b45f44fcbee269dca65b6774a`) imported offline. Twenty synthetic mixed-orientation photos mapped once and in order to a 9-page PDF; all pages opened via `PdfRenderer`, strict footer pixel-mask comparison reported zero mismatches on all pages, all nine screenshots were manually reviewed, and source hashes stayed unchanged. Latest fixture: import 66 ms, export 377 ms, PDF 154,876 bytes, APK 11,467,716 bytes. PSS snapshots were 117,225/126,666 KiB; not peak or app-only memory.
- The exercised DOCX profile is deliberately narrow: simple paragraphs, non-nested/non-merged tables, header logo/text, known scalar/photo placeholders, ordered repeated photos, grid/category placement, A4 pagination. Unsupported Word features are not claimed compatible.
- The API36 POC stack KGP2.3.21 / AGP8.13.2 / Gradle8.13 / JDK17 built successfully. A KGP2.4.21 trial failed in D8/R8 metadata processing; the tested tuple is a POC pin, not release approval.
- Candidate build probes exist: Apache POI 6 failed D8; poi-tl and docx4j APK deltas were measured. Candidate runtime, RAM, repeated-photo behavior, PDF fidelity, and full transitive-license review remain unmeasured. The 10/50/100/300 synthetic matrix is now characterized on the API 36 AVD. No physical-device DOCX/PDF, high-resolution adversarial corpus, low-storage, cancel/restart, or backup/restore result exists.

## Primary sources and what they establish

1. AndroidX WorkManager releases: https://developer.android.com/jetpack/androidx/releases/work — Android Developers; version 2.12.0 stable release dated 2026-09-23; release notes state `minSdk` changed to API24. Establishes compatibility floor if this version is selected, not user device-market fit.
2. Android long-running workers: https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running — Android Developers; page last updated 2026-10-23; describes foreground notification/cancel support and states API34+ targets must declare an FGS type. Establishes platform mechanism, not FotoLapor's tested implementation.
3. Android Auto Backup: https://developer.android.com/identity/data/autobackup — Android Developers; living page, update date not exposed in the extracted page. Documents that app databases, internal files, and preferences are backed up by default; API31+ uses separate cloud and device-transfer rules, and omitting a transfer section enables that transfer mode by default. Establishes why `allowBackup=false` in the empty POC is not a complete future-data-policy test.
4. Android `PdfDocument`: https://developer.android.com/reference/android/graphics/pdf/PdfDocument — Android API reference; added in API19; allows only one page at a time to be written/drawn, is not thread-safe, and does not promise constant total memory. Establishes API constraints, not performance.
5. Latest local runtime evidence: `test-results/gate-2/avd-20261024-final-confirmed/` (20-photo DOCX/PDF, 9 page renders, exact footer assertion, manual review, stress matrix 10/50/100/300, raw benchmarks, screenshots/logs). It is one synthetic fixture and one official emulator profile.
6. Existing architecture and contracts: `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/{ARCHITECTURE-SPINE.md,ARCHITECTURE-PROPOSAL.md,ADR-001-docx-import.md,ADR-002-pdf-rendering.md,ADR-003-local-storage.md,DATA-MODEL.md,DOCX-COMPATIBILITY.md,TEST-STRATEGY.md,RISK-REGISTER.md}`; architecture is APPROVED WITH CONDITIONS, while unapproved/proposed decisions remain provisional. Approval and contracts are not runtime proof.
7. Product constraints: user's FotoLapor master prompt in this conversation; offline-first, DOCX import as a bounded supported feature (not a static replacement), no AI/network in core, immutable originals, unlimited photos/reports/exports, mandatory per-page brand footer.

## Data quality and limits

- Valid DOCX sample count: 1. Synthetic photo counts: 20-photo fixture plus separate 10/50/100/300 stress runs. Emulator profile count: 1. This does not estimate a user-template population or device fleet.
- Image sizes were small; instrumentation PSS points are sparse and include test process overhead. APK size is total POC APK, not an incremental parser/library delta.
- Product API/device-fleet data, representative customer templates, continuous native peak-memory profiler traces, physical-device DOCX/PDF, backup/restore behavior, low-storage/cancel/restart recovery, and candidate-library runtime/RAM/fidelity are absent.
- Facts above distinguish source evidence and observed POC from hypotheses. Claims of general Word compatibility, bounded memory, production-ready storage, or release support are not supported.

## Metric and decision rule

- **Primary Gate 1 metric:** number of unresolved *critical architecture contradictions* across the existing PRD, UX, architecture spine, ADRs, model, compatibility contract, test strategy, and risk register. Pass threshold: zero unmitigated contradictions; every deferred matter has a named downstream gate, concrete test/decision trigger, and conservative default.
- **Functional basis:** the existing API36 experiment passes the defined 20-photo fixture behavior. It is a scoped feasibility result only, not a proxy for 300-photo scale or all Word files.
- Council recommendation may approve the scoped baseline only if all three independent reviewers find no unmitigated critical contradiction. Any critical unknown yields a targeted measurement plan; do not vote missing evidence into existence.
- Resource budgets, 10/50/100/300 limits, and device fleet remain explicitly assigned to the existing Gate 5 measurement plan; define numeric thresholds before those performance runs, not after seeing outcomes.

## Alternatives

1. **Bounded OOXML parser → versioned internal block model → shared layout plan → Android `PdfDocument`.** The path actually ran successfully on the required sample; third-party dependency/APK burden for this path is zero beyond Android platform APIs and existing app code. Security/performance breadth remains open.
2. **Apache POI/XWPF or poi-tl.** Upstream docs describe OOXML manipulation, tables/images/repeats, and Apache-2.0 licensing; no Android build/runtime, APK delta, RAM, Word-layout fidelity, or offline PDF conversion has been measured here. Do not select based on popularity or README claims.
3. **docx4j.** Upstream documents DOCX processing/repeats and PDF export strategies; no Android runtime, APK delta, RAM, layout fidelity, or fully offline PDF path has been measured in this project.
4. **Do not implement DOCX / use JSON-only or positional-PDF templates.** Lower engineering scope, but does not satisfy the user's explicit DOCX requirement; not an allowed silent substitution. Revisit only after explicit product-scope change or evidence that the bounded path cannot safely meet the documented profile.

## Risks, rollback, and ownership

- The selected parser may reject legitimate user templates; keep the compatibility subset documented and surface actionable rejection reasons. Falsify/expand support only with an explicit fixture and test.
- PDF memory may grow with page count despite sequential bitmap decode; run the existing 10/50/100/300 matrix with a profiler and pre-registered limits before Gate 5 claims.
- Parser, storage, SAF, backup, WorkManager, and deletion code are not production-ready; each remains a story/gate requirement. No user data migration exists in the POC, so parser/backend decisions are reversible before persistent template/report data ships.
- Architecture approval authority was explicitly delegated by the user in the latest message (“saya kasih kamu kebebasan sebagai autonomus”); record the final decision and conditions in the existing decision log rather than editing frozen product intent.

## Falsifiers

Reopen the baseline if a representative supported template cannot be parsed without unsafe or ambiguous behavior; any of the 20 fixture photos is missing/misordered; footer/layout invariants fail; offline operation requires network; originals change; a parser security test bypasses a cap; or measured resource limits fail at a named target profile. A failed DOCX profile must produce a clear rejection or an architecture change, never an undocumented static-template fallback.

## Council Outcome

All three independent reviewers support **APPROVE WITH CONDITIONS** for the scoped architecture baseline only. The architecture reviewer required the tested KGP2.3.21 tuple, explicit provisional API24 minimum, and correction of stale result text. The security red-team required conservative backup rules plus deeper image/ZIP, stress, persistence, and recovery tests. The product-contract reviewer first returned MEASURE FIRST because representative user templates were absent; after the user's explicit autonomous delegation and existing contract that unsupported Word structures may be rejected, the reviewer confirmed that the bounded profile can be approved, provided representative-template validation remains a release condition and no broad compatibility is claimed.

**Decision:** approve the existing bounded DOCX → internal model → shared layout → native PDF architecture as the MVP baseline. Keep Gate 2 formal verification IN_PROGRESS; finish the required compatibility/security/scale evidence before marking it PASS. No frozen product intent or DOCX requirement was changed.
