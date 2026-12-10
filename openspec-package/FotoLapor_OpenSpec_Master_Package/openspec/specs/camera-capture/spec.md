# camera-capture Specification

## Purpose

Capture documentation photos inside the active report with clear camera and watermark controls and reliable failure handling.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B05 Camera lifecycle and capture guard

The camera SHALL require camera permission and a valid active report and SHALL prevent concurrent shutter commits from creating ambiguous photo ownership.

#### Scenario: B05-S01 Existing contract
- **WHEN** camera permission is denied or capture is in progress
- **THEN** the camera provides feedback and no invalid record is created

### Requirement: B06 Report-owned watermark settings

The application SHALL support a configurable photo metadata watermark with independent report settings and authorized location values.

#### Scenario: B06-S01 Existing contract
- **WHEN** the user enables selected metadata and captures photos in a report
- **THEN** the watermark derives from the report configuration and available permitted metadata
