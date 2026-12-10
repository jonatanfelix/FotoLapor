# FotoLapor Implementation Roadmap

**Status:** Gate 0 PASS (official API36 AVD; historical physical-device smoke is separate); Gate 1 APPROVED WITH CONDITIONS; Gate 2 technical BMAD and bounded Word-saved 20-photo POCs PASS on API36, formal Gate 2 IN_PROGRESS. Product Stories 1.1–1.11 and 2.1–2.5 have API36 evidence; MVP and release readiness remain incomplete. Gates require runtime evidence, not documents alone.

## Gate Sequence

```mermaid
flowchart LR
  G0[Gate 0: Android toolchain] --> G1[Gate 1: reviewed architecture]
  G1 --> G2[Gate 2: DOCX/PDF emulator POC]
  G2 --> G3[Gate 3: local core flow]
  G3 --> G4[Gate 4: MVP features]
  G4 --> G5[Gate 5: quality/performance]
  G5 --> G6[Gate 6: release readiness]
```

## Gate 0 — Environment Ready (PASS — 2026-11-06)

**Completed:** Microsoft JDK17.0.20.1; Android SDK command-line tools22, platform-tools37.0.1, API36 rev2, Build Tools35.0.0, Emulator37.2.12, Google APIs x86_64; AVD `FotoLapor_API36` boot/restart and ADB transfer verified. POC build tuple: KGP2.3.21 + AGP8.13.2 + Gradle8.13 + Compose BOM2026.06.01. KGP2.4.21 trial failed in D8/R8 Kotlin metadata processing; the tested tuple is POC-only, not release approval.

**Exit evidence:** clean unit/build/instrumentation command passed; APK built, installed and launched on API36; screenshot/logcat recorded; merged APK has no INTERNET permission and `allowBackup=false`. See `docs/setup/ENVIRONMENT-AUDIT.md` and `test-results/gate-0/`.

## Gate 1 — Architecture Approved with Conditions

**Work completed:** PRD, UX, Architecture Spine, DOCX compatibility/model, ADRs, test/risk plans, persistent placement, accessibility, foreground export, confirmed deletion, and stable toolchain were reviewed. The delegated Technical Project Lead approved the existing architecture baseline after three independent Council reviews. Decisions: bounded DOCX profile with clear rejection; tested KGP2.3.21 build tuple; provisional minSdk API24 for WorkManager2.12.0; backup/device-transfer exclusion by default. Representative templates and release device fleet remain validation conditions.

**Exit:** load-bearing architecture choices are reviewed and accepted, unresolved questions are either non-blocking with owner/revisit trigger or explicitly held; no unproven DOCX claim.

## Gate 2 — DOCX / PDF Feasibility (TECHNICAL EXPERIMENT PASS; FORMAL IN PROGRESS)

**Completed:** bounded OOXML importer parsed the BMAD sample offline and mapped 20 mixed synthetic photos exactly once and in order through header/logo, table, scalar, list/grid/category, and repeated-photo structures. `PdfDocument` produced a 9-page, 154,876-byte PDF on the official API36 x86_64 AVD in airplane mode. `PdfRenderer` opened every page; final instrumentation compared each binary footer mask with a PDF-rendered reference and reported zero mismatched pixels on all pages. Manual review found no visible overlap; source-photo hashes remained unchanged. Invalid package/image cases were rejected. Final strict run passed 29 JVM unit tests and 9/9 instrumentation tests. Evidence: `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/`.

**Additional bounded Word profile:** Microsoft Word 16.0 saved a separate non-sensitive fixture copy. The offline API36 import→20-photo PDF test passed with 10 pages, all-page footer/order/visibility/non-overlap checks and unchanged source hashes. Evidence and limitations: `test-results/gate-2/representative-word-template-20261106/verification.md`. This does not prove arbitrary Word fidelity.


**Remaining before formal PASS:** the existing comparable candidate DOCX runtime/RAM/repeated-photo/PDF-layout-fidelity evidence and physical offline behavior. The bounded Word-saved representative above is verified only for its declared profile; it is not a universal Word compatibility claim. PDF-P02–P07 and bounded ENOSPC/ZIP/XML cases have named API36/POC evidence. PDF-P06's notification-denied process-death/reopen path passed (`test-results/gate-2/pdf-p06-product-screen-recovery-api36-20261106/verification.md`). Physical offline remains not tested and `DEFERRED — OWNER APPROVED`; no physical network settings were changed.

**Formal exit:** mark PASS only after the scoped DOCX/PDF criteria and required security/compatibility evidence pass on the official emulator. The architecture approval and successful 20-photo fixture do not imply product implementation or release readiness.

## Gate 3 — Core Functional

**Work order:**
1. Create Android project/version catalog/build and smoke test.
2. Implement local Room/file repositories, schema/migration tests, report/session lifecycle.
3. Implement CameraX capture to active report, metadata/EXIF orientation, safe import, and immutable originals.
4. Implement deterministic report/template engine, one Layout Plan, preview, basic export/footer.
5. Verify airplane-mode end-to-end capture → session → template → PDF on emulator.

**Exit:** core flow works offline, persists through app restart, and generated PDF opens with footer on every page. Owner-approved D-024 permits product stories to proceed while Gate 2 remains in progress; this scheduling exception does not waive or pass any Gate 3 criterion.

## Gate 4 — Feature Complete MVP

**Work:** eight built-ins; simple custom templates and three-template Free limit; validated DOCX subset if Gate 2 approves; photo ordering/categories/captions/placement; watermark options; compression derivatives; repeated-photo layout/pagination; SAF input/export/share; progress/background notification/retry; explicit deletion cleanup; privacy/backup/permission behavior.

**Exit:** every in-scope PRD FR has implemented acceptance evidence; unsupported DOCX files fail clearly; no billing/payment until core stable.

## Gate 5 — Quality

**Work:** pure JVM, Room, Android integration and Compose tests; invalid/security fixtures; permission denial; app kill/reopen/background stop; corrupt/duplicate/EXIF/crop photos; low-storage and `DELETE_PENDING` recovery; 10/50/100/300-photo memory/performance matrix; target numeric budgets before final runs; accessibility, adversarial, and dependency/license/manifest audit.

**Exit:** no critical test gaps, measured limits pass on named emulator profile and representative physical devices, no source photo deletion/overwrite, all PDF pages branded.

## Gate 6 — Release Readiness

**Work:** validate current Play target API policy; AAB and signing/release process; privacy policy and data safety declarations; permission rationale; backup exclusions; physical-device camera/storage checks; crash recovery and support instructions. No signing secrets in source control.

**Exit:** reproducible release build, complete Play/privacy artifacts, verified install/launch/share behavior, device testing and rollback plan. This planning phase does not create/sign/deploy a production release.

## Next Action

Next: complete only the existing comparative candidate-DOCX dimensions, then continue the next eligible product gap from `todo.txt`/BMAD on API36. The bounded Word 16.0-saved representative has passed; Gate 2 remains IN_PROGRESS for the candidate evidence and physical offline validation. Physical handset work remains `DEFERRED — OWNER APPROVED`; historical API33/USB results are not current physical tests. No requirements or planning artifacts were regenerated.