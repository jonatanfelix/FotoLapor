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
