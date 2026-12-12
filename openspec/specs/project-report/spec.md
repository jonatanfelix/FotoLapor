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

### Requirement: R26 Resume existing work

The application SHALL expose the active report and recent reports with unambiguous project context and permit one-action camera entry for an already active valid report.

#### Scenario: R26-S01 Continue work
- **WHEN** a report has been selected as active and the user returns to Home
- **THEN** the primary Continue photo action opens the camera for that report

#### Scenario: R26-S02 Archived or deleted report
- **WHEN** the stored active report ID is no longer valid
- **THEN** the app explains the issue and requests an explicit replacement destination

### Requirement: R27 Guided first report creation

The application SHALL offer a template sample before collecting report details, reuse a selected project when valid, prefill only safe defaults, and SHALL enforce required fields at the approved stage without requiring irrelevant optional data.

#### Scenario: R27-S01 New user
- **WHEN** the user starts a first report from a simple built-in
- **THEN** the user sees sample, selects project, confirms required metadata and proceeds to camera without opening design editor

#### Scenario: R27-S02 Existing project
- **WHEN** the user creates a report from a selected active project
- **THEN** the project is reused and the user is not asked to create a duplicate

#### Scenario: R27-S03 Required details missing
- **WHEN** a template requires a field that has not been provided at its approved validation stage
- **THEN** the app identifies the field and allows correction without losing the draft
