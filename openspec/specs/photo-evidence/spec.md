# photo-evidence Specification

## Purpose

Represent integrity and signer trust accurately, from locally stored source hashes to independently verifiable signed assets.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B10 Source digest

The application SHALL compute and persist a SHA-256 digest of the original file and SHALL refuse to export a source whose stored size or digest does not match.

#### Scenario: B10-S01 Existing contract
- **WHEN** the source file bytes are modified after capture
- **THEN** PDF source decoding fails instead of accepting the changed bytes

### Requirement: B11 Explicit photo seal verification

The application SHALL support explicit signing of a distributed JPEG and verification of its signature, distinguishing a valid trusted key, an unknown key, and invalid evidence.

#### Scenario: B11-S01 Existing contract
- **WHEN** a recipient opens a signed photo package
- **THEN** a valid signature with a trusted fingerprint is verified; an unknown key is distinguished from invalid content

### Requirement: R11 Capture evidence before readiness

For a new camera capture in the evidence-enabled workflow, the application SHALL preserve original bytes, compute SHA-256, persist the selected watermarked derivative and its SHA-256, and produce a valid signature binding the capture record before marking the photo eligible for report layout. A pending or failed seal SHALL remain visible as a recoverable item, not a ready photo.

#### Scenario: R11-S01 Successful capture
- **WHEN** the camera returns a valid image and signing succeeds
- **THEN** the original and derivative hashes and signature verify and the photo becomes report-ready exactly once

#### Scenario: R11-S02 Seal failure
- **WHEN** the original is committed but Keystore or derivative generation fails
- **THEN** the photo is shown as pending or failed; original bytes are preserved and final new-evidence export cannot silently omit or mislabel it

### Requirement: R12 Immutable signed capture record

A signed evidence record SHALL bind a format version, origin, photo ID, report ID, capture time and its source, permitted metadata, watermark configuration identity, original hash, derivative hash and signer identity using an unambiguous canonical encoding. Verification SHALL fail if any signed field or referenced asset bytes change.

#### Scenario: R12-S01 Metadata tamper
- **WHEN** a valid evidence record is copied and report ID, timestamp or location is changed
- **THEN** the signature no longer verifies

#### Scenario: R12-S02 Asset tamper
- **WHEN** a source or derivative byte changes after signing
- **THEN** the verifier identifies the mismatching asset and does not present it as intact

### Requirement: R13 Honest signer trust

The verifier SHALL distinguish intact signature from trusted signer status, unknown signer, invalid signature or missing asset. Local signing SHALL NOT imply verified location, verified time, real-world truth or hardware-backed attestation.

#### Scenario: R13-S01 Unknown key
- **WHEN** a valid package contains a public key not in the trusted set
- **THEN** the verifier reports intact signature but untrusted signer and does not auto-trust the key

#### Scenario: R13-S02 Trusted key
- **WHEN** a recipient explicitly confirms the signer fingerprint through an independent trusted channel
- **THEN** the verifier may mark an intact package trusted for that key only

#### Scenario: R13-S03 Invalid proof
- **WHEN** an asset is changed or proof is malformed
- **THEN** the verifier reports invalid evidence, not trusted

### Requirement: R14 Versioned watermark derivatives

The application SHALL preserve signed capture evidence when report watermark settings or non-destructive crop change. A new derivative SHALL have its own hash and proof linked to the earlier source and SHALL NOT be represented as the original sealed capture derivative.

#### Scenario: R14-S01 Change watermark
- **WHEN** the user changes watermark settings after photo A was sealed and captures B
- **THEN** A retains its signed snapshot; B uses the new settings

#### Scenario: R14-S02 Crop or restamp
- **WHEN** the user explicitly creates a derivative of A
- **THEN** the new derivative is labeled as derived and linked to A, whose proof remains verifiable

### Requirement: R15 Origin and historical integrity status

Imported photos and legacy captures SHALL retain their true source origin and SHALL NOT be presented as signed at capture when evidence did not exist. Existing report data SHALL remain readable after upgrade.

#### Scenario: R15-S01 Import
- **WHEN** a gallery photo is added to a new report
- **THEN** the app labels it as imported and any signing is described as import-time proof, not camera capture

#### Scenario: R15-S02 Upgrade
- **WHEN** a v10 report contains source-hashed photos with no capture signatures
- **THEN** the app labels them as legacy/unsealed and preserves access; it does not fabricate capture-time signatures

### Requirement: R16 Durable seal processing

The application SHALL use recoverable, bounded evidence processing with idempotent state transitions, explicit retry, and safe handling of missing keys, corruption and low storage. It SHALL never mark a half-written package as sealed.

#### Scenario: R16-S01 Process death
- **WHEN** the process is killed between source commit, derivative write and evidence commit in separate runs
- **THEN** restart reconciles complete artifacts or retries pending items without duplicate photo IDs

#### Scenario: R16-S02 Key unavailable
- **WHEN** the key is invalidated or lost before pending work can be signed
- **THEN** the app preserves original data, reports failure, and never rewrites proof with a replacement key without a new version
