# Spec Delta: project-report

## ADDED Requirements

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
