# app-experience Specification

## Purpose

Provide a coherent, accessible offline Android experience that makes the next meaningful action apparent.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B24 Offline local core

The core photo, project, report, template and PDF workflow SHALL operate offline without mandatory login, cloud, paid API or embedded AI.

#### Scenario: B24-S01 Existing contract
- **WHEN** the device is in airplane mode
- **THEN** the user can use built-in templates, capture supported photos and export local PDF

### Requirement: B25 Local storage and no report quotas

The application SHALL NOT impose an application quota on locally stored photos, projects, reports or PDF exports; physical storage and safe workload constraints still apply.

#### Scenario: B25-S01 Existing contract
- **WHEN** a user has many existing reports and sufficient storage
- **THEN** the app does not require an account or payment to create another local report

### Requirement: B26 Preserve settings and privacy

The application SHALL preserve existing local settings, keep photo data app-private and request permissions in context.

#### Scenario: B26-S01 Existing contract
- **WHEN** the app is installed or upgraded and a user has not enabled GPS
- **THEN** no location access is required for the core workflow; existing settings and backup exclusion remain respected
