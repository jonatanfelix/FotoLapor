# FotoLapor Implementation Roadmap

**Status:** planned; current toolchain blocks implementation verification. Gates cannot be skipped or marked PASS based on documents alone.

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

## Gate 0 — Environment Ready (BLOCKED)

**Work:** install/activate JDK17; Android SDK command-line tools; stable API36 platform, Build Tools35.0.0, platform-tools/ADB; official Android Emulator with API36 system image. Candidate tuple: KGP2.4.21 + AGP8.13.2 + Gradle8.13.0 + Compose BOM2026.06.01 (Compose1.11.4). Run exact clean build/lint/tests, then build a minimal Kotlin/Compose APK, install, launch, capture screenshot, inspect logcat, and record exact versions.

**Exit:** APK visibly launches on official stable API36 emulator; ADB/SDK commands work; exact candidate build/lint/test output and screenshot/logcat are recorded. Current audit found the required binaries/env paths absent, so the gate is not passed. API37 SDK remains Preview-channel until Android's SDK release notes say stable; do not use the latest BOM unless taking that preview dependency deliberately.

## Gate 1 — Architecture Approved (DRAFT, NOT APPROVED)

**Work:** review PRD, UX, Architecture Spine, DOCX compatibility/model, ADRs, test/risk plans; resolve product/cross-document conflicts including persistent photo placement, accessibility contract, foreground export, and confirmed deletion cleanup; validate stable toolchain candidates on a sample build. Confirm material product decisions (target device/min API, backup behavior, numeric resource budget once baseline exists).

**Exit:** load-bearing architecture choices are reviewed and accepted, unresolved questions are either non-blocking with owner/revisit trigger or explicitly held; no unproven DOCX claim.

## Gate 2 — DOCX / PDF Feasibility (BLOCKED)

**Work:** create and import the editable example plus invalid fixtures; run 20 mixed photos in airplane mode; verify placeholder mapping, table/logo/header, manual placement/crop, pagination, every PDF page/footer, PDF open/readback; measure actual APK delta, import/export memory/time/PDF bytes. Exercise invalid package/XML/zip-bomb cases and background/cancel/restart behavior. Compare POI, poi-tl, docx4j, bounded parser, internal-block baseline, and positional-PDF alternative against the same metrics where candidates can be built.

**Exit:** evidence report with artifact, emulator details, logs/screenshot, page count, photo-order integrity, security-case behavior, measurements, and explicit decision. If DOCX import fails, report cause/alternatives/trade-offs and ask before any product-scope substitution. Current environment cannot run the APK; Gate 2 is blocked.

## Gate 3 — Core Functional

**Work order:**
1. Create Android project/version catalog/build and smoke test.
2. Implement local Room/file repositories, schema/migration tests, report/session lifecycle.
3. Implement CameraX capture to active report, metadata/EXIF orientation, safe import, and immutable originals.
4. Implement deterministic report/template engine, one Layout Plan, preview, basic export/footer.
5. Verify airplane-mode end-to-end capture → session → template → PDF on emulator.

**Exit:** core flow works offline, persists through app restart, and generated PDF opens with footer on every page. Do not start before Gate 2 chooses the viable document approach.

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

Resolve Gate 0 with a stable API36 toolchain and official emulator; then implement only the Gate 2 DOCX/PDF POC before full UI work. The first engineering story is environment smoke plus an Android POC harness, not the full application.