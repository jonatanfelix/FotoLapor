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
