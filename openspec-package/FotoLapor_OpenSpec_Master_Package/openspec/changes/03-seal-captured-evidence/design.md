# Design: 03-seal-captured-evidence

## Context

The owner wants automatic SHA-256 evidence before photos appear as report-ready. Existing code hashes original files and signs explicit share derivatives, but does not persist capture-time signed evidence. Source snapshot `dccdffc74191444cd7aad3d0ecacef72282622b0`; source-inferred risks require reproduction. See `01_EXISTING_APPLICATION_AUDIT/KNOWN_ISSUES.md` and `08_TECHNICAL_ARCHITECTURE/ARCHITECTURE_AND_DATA.md`.

## Goals / Non-Goals

**Goals:** Immutable capture evidence, signed watermark derivatives, pending/retry status, trustworthy verification, portable proof; report integrity manifest is a separately gated extension. Preserve all locked baseline contracts and make the user-visible behavior directly testable.

**Non-Goals:** No claim that images cannot be fabricated; no compulsory external authority, online timestamp, hardware attestation, legal e-sign, AI or blockchain.

## Decisions

Add a versioned evidence record linked to stable photo ID. Use a deterministic canonical representation with explicit domain separation, fixed binary/JSON encoding rules, full SHA-256 of exact source and derivative, signed permitted capture metadata, origin and report ID. Use Android Keystore ECDSA P-256 with SHA256withECDSA; never persist private key or auto-trust a supplied public key. Make immutable derivative and manifest durable before marking SEALED. Use a recoverable state machine and bounded queue. Preserve existing PhotoSeal v1 read/verify and legacy report exports; never backdate or claim historical captures were signed at shutter.

Alternatives: Hash only is not authenticated. Existing manual ZIP signing preserves exact JPEG but is too late and does not bind capture metadata. Versioned automatic signature selected. C2PA/remote attestation can improve provenance but adds interoperability/server work and is deferred.

Dependencies: 01-stabilize-report-composition, 02-streamline-camera-workflow.

Approval gate: OWNER DECISION D03/D04/D05: capture snapshot, export/evidence trust policy and retention/migration; security review required. These are proposals, not implementation authorization.

### Source impact and behavior contracts

- R11: For a new camera capture in the evidence-enabled workflow, the application SHALL preserve original bytes, compute SHA-256, persist the selected watermarked derivative and its SHA-256, and produce a valid signature binding the capture record before marking the photo eligible for report layout. A pending or failed seal SHALL remain visible as a recoverable item, not a ready photo.
  - Source: report/data/PhotoRepository.kt; watermark/PhotoSeal.kt; report/PhotoSealUi.kt; report/ReportPreviewCompiler.kt
  - Verification: Real Keystore instrumentation + injected failure + original/derivative hash comparison
  - Approval dependency: D03 D04 D05.
- R12: A signed evidence record SHALL bind a format version, origin, photo ID, report ID, capture time and its source, permitted metadata, watermark configuration identity, original hash, derivative hash and signer identity using an unambiguous canonical encoding. Verification SHALL fail if any signed field or referenced asset bytes change.
  - Source: watermark/PhotoSeal.kt; report/data/PhotoRepository.kt; report/data/ReportRepository.kt
  - Verification: Fixed cross-run signature-input vectors, independent verifier, mutation tests, malformed records
  - Approval dependency: D03 D05.
- R13: The verifier SHALL distinguish intact signature from trusted signer status, unknown signer, invalid signature or missing asset. Local signing SHALL NOT imply verified location, verified time, real-world truth or hardware-backed attestation.
  - Source: watermark/PhotoSeal.kt; report/PhotoSealUi.kt
  - Verification: JVM sign/verify with two distinct keys; unknown, wrong key, malformed/truncated/replay-context; UI strings
  - Approval dependency: D04.
- R14: The application SHALL preserve signed capture evidence when report watermark settings or non-destructive crop change. A new derivative SHALL have its own hash and proof linked to the earlier source and SHALL NOT be represented as the original sealed capture derivative.
  - Source: report/data/PhotoRepository.kt:936-1134; watermark/ReportPhotoWatermarkConfig.kt
  - Verification: Hash exact signed files before/after settings change; derivative ancestry and report render policy
  - Approval dependency: D03 D05.
- R15: Imported photos and legacy captures SHALL retain their true source origin and SHALL NOT be presented as signed at capture when evidence did not exist. Existing report data SHALL remain readable after upgrade.
  - Source: report/data/PhotoRepository.kt; report/data/ReportRepository.kt; report/PhotoSealUi.kt
  - Verification: Room migration from each supported historical schema; compare rows and source hashes; v1 seal compatibility
  - Approval dependency: D04 D05.
- R16: The application SHALL use recoverable, bounded evidence processing with idempotent state transitions, explicit retry, and safe handling of missing keys, corruption and low storage. It SHALL never mark a half-written package as sealed.
  - Source: report/data/PhotoRepository.kt; report/data/ReportRepository.kt; report/ProductPdfExportJob.kt; watermark/PhotoSeal.kt
  - Verification: State-transition tests + fault injection; fsync/rename and DB transaction reconciliation; process restart
  - Approval dependency: D05.

## Risks / Trade-offs

- Run a reproducible failing test before fixing each suspected defect; no runtime finding is considered confirmed by this planning document alone.
- Enforce legacy baseline, exact snapshot and data ownership; do not relax error checks to make a test pass.
- Separate CPU-intensive work from UI; inspect memory, failure and interruption cases using the shared QA matrix.
- Rollout / rollback: Add schema migration only after approval and test all schema paths to v10+; staged rollout, no destructive migration or re-sign old proof under a new key. If new seal unavailable retain original and explicit pending/failure; rollback at code release only with compatible DB, otherwise forward fix.
- Open questions and migration rules: see decision register and technical design. No changes to production data or deployment in this package.
