# report-composition Specification

## Purpose

Bind photo and field data into deterministic paginated layouts that preserve evidence and remain readable and printable.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B19 Report composition and coverage

The application SHALL compose reports from the selected template and report data, and SHALL detect missing photo coverage before final export.

#### Scenario: B19-S01 Existing contract
- **WHEN** the report has a photo not placed in its layout
- **THEN** export is rejected or an explicit mapped fallback places the photo; no successful incomplete output is presented

### Requirement: B20 Shared layout and document furniture

The application SHALL use shared layout geometry for report preview and export and SHALL reserve page bounds for text, photos and mandatory footer furniture.

#### Scenario: B20-S01 Existing contract
- **WHEN** a report with multiple pages is previewed and exported
- **THEN** pages have consistent geometry and branding does not overlap content

### Requirement: B21 Photo orientation and template content

The application SHALL honor source orientation, report fields, category mapping and the available template layout rules.

#### Scenario: B21-S01 Existing contract
- **WHEN** a report contains mixed photo orientations and categories
- **THEN** the planned layout represents those items with their corresponding metadata
