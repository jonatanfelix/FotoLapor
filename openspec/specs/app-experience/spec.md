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

### Requirement: R28 Clear navigation and actions

The application SHALL provide consistent Home, Projects, Camera, Templates and Settings destinations, recognizable controls with labels or accessibility names, one dominant task action per screen, and predictable Back behavior without discarding unsaved data.

#### Scenario: R28-S01 Primary action
- **WHEN** a user opens Home, camera, template gallery, editor or report preview
- **THEN** the relevant primary action is visually distinct and accessible

#### Scenario: R28-S02 Back with unsaved changes
- **WHEN** the user attempts to leave a dirty editor or report form
- **THEN** the app preserves or explicitly confirms discarding changes

### Requirement: R29 Accessible responsive states

Interactive controls SHALL have a reachable 48dp target or equivalent accessible alternative; primary content and actions SHALL remain usable on supported small screens, large font scales, dark/light settings and system insets. Loading, empty, error and success states SHALL have clear feedback.

#### Scenario: R29-S01 Small screen large font
- **WHEN** the app runs on a 320dp-wide test profile at 2.0 font scale
- **THEN** primary controls are reachable without overlapping and text is not silently clipped

#### Scenario: R29-S02 Permission or empty state
- **WHEN** a user opens a screen with no data or denied permission
- **THEN** the app provides a meaningful next action and understandable status without relying only on color
