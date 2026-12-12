# pdf-export Specification

## Purpose

Create, validate, recover and share local PDF files using a frozen report snapshot without silently losing assets.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B22 Snapshot export and recovery

The application SHALL generate PDF from a validated report snapshot and SHALL support failure recovery without discarding report data.

#### Scenario: B22-S01 Existing contract
- **WHEN** a PDF export is interrupted or the underlying report revision changes
- **THEN** the app recovers or rejects stale work and preserves the report

### Requirement: B23 Local share and mandatory branding

The application SHALL support local PDF export and sharing, and each page SHALL display the mandatory FotoLapor branding footer.

#### Scenario: B23-S01 Existing contract
- **WHEN** a report is exported with a custom template
- **THEN** every page includes Generated with FotoLapor and the file is available for authorized local sharing

### Requirement: R32 Single clear export action

The application SHALL expose a clear local PDF export/share workflow with visible progress, cancel or retry where appropriate, and no partial file reported as a completed PDF. A completed output SHALL correspond to the displayed validated snapshot.

#### Scenario: R32-S01 Export successful report
- **WHEN** a user selects Share PDF or Export PDF from a valid preview
- **THEN** the validated document is generated and made available through an authorized destination or share action

#### Scenario: R32-S02 Stale or cancelled job
- **WHEN** report contents change during export or the user cancels
- **THEN** the application rejects stale output as current, retains report data, and provides recovery or re-export

### Requirement: R33 Final document evidence status

The application SHALL distinguish an ordinary exported PDF from a separately verifiable evidence package. If evidence-package export is enabled after owner approval, it SHALL include the exact final PDF digest and a signed manifest binding the report revision, template revision, ordered eligible evidence IDs and relevant render/placement data; modification SHALL be detectable.

#### Scenario: R33-S01 Ordinary share
- **WHEN** a user exports a normal report
- **THEN** the PDF is usable and no unverified final-document signature is claimed

#### Scenario: R33-S02 Evidence package
- **WHEN** the user selects the approved proof export and a recipient verifies the unchanged package
- **THEN** the PDF digest and signature validate and the referenced evidence status is reported

#### Scenario: R33-S03 Altered PDF
- **WHEN** a recipient changes one PDF byte or substitutes a referenced proof
- **THEN** the verification fails or identifies missing evidence and never reports trusted complete evidence

### Requirement: R34 Export completeness and pending evidence

A final evidence-enabled report export SHALL account for every report photo, refuse a silent omission of pending, failed or corrupted required evidence, and identify any imported or legacy records according to their actual status. It SHALL preserve mandatory branding on each page.

#### Scenario: R34-S01 Pending seal
- **WHEN** one newly captured required photo is still pending
- **THEN** the user sees the blocked final export and can retry sealing; no apparently complete PDF silently excludes it

#### Scenario: R34-S02 Legacy and imported items
- **WHEN** a report contains legacy and imported photos
- **THEN** the export follows the approved legacy/import policy and never labels them signed at capture

#### Scenario: R34-S03 Missing original
- **WHEN** a source hash or file fails verification
- **THEN** the export fails with a meaningful error and existing successful outputs remain protected
