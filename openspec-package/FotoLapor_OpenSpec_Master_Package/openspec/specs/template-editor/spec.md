# template-editor Specification

## Purpose

Separate reusable template design from report data entry and preserve editable drafts and safe custom template operations.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B16 Reusable design and report fill modes

The application SHALL distinguish reusable template editing from report filling and SHALL allow custom templates to be created within the application.

#### Scenario: B16-S01 Existing contract
- **WHEN** a user changes template structure versus a report value
- **THEN** the template editor saves a reusable definition while report fill saves only report data

### Requirement: B17 Editor draft recovery

The template builder SHALL preserve a local draft according to its existing draft recovery behavior and SHALL warn before replacing the draft.

#### Scenario: B17-S01 Existing contract
- **WHEN** a new template draft is opened while one exists
- **THEN** the user can keep or explicitly replace the previous draft

### Requirement: B18 Existing fixed canvas editing

The application SHALL retain the existing fixed page editing path for supported text, photo and box elements, with validation before saving.

#### Scenario: B18-S01 Existing contract
- **WHEN** a supported canvas page is saved
- **THEN** the page is stored with its supported objects and bounds validated
