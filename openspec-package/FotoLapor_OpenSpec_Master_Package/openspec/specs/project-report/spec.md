# project-report Specification

## Purpose

Own report identity, active destination, project reuse and data entry without losing existing report content.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B01 Report ownership and template pinning

A Report SHALL belong to one Project and use one pinned template revision identified by template ID, schema version, content revision and definition hash. A Photo SHALL belong to one Report.

#### Scenario: B01-S01 Existing contract
- **WHEN** a report is created and a photo is captured
- **THEN** the stored report refers to its project and selected revision; the stored photo refers to that report

### Requirement: B02 Explicit active report

The application SHALL require an explicitly selected active Report before storing a captured photo and SHALL not silently redirect to another report.

#### Scenario: B02-S01 Existing contract
- **WHEN** the camera is requested with no valid active report
- **THEN** the application requests selection or creation and does not capture into a different report

### Requirement: B03 Project reuse

The application SHALL allow creating multiple Reports under an existing active Project and SHALL preserve existing report ownership when navigating.

#### Scenario: B03-S01 Existing contract
- **WHEN** a user selects an existing project and starts a new report
- **THEN** the new report belongs to the selected project without creating another project

### Requirement: B04 Report data and template separation

The application SHALL keep report field values, captions and report metadata separate from the reusable template definition.

#### Scenario: B04-S01 Existing contract
- **WHEN** a user saves a report field value
- **THEN** only that report changes and other reports and the template revision remain unchanged
