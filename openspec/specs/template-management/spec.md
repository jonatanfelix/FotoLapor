# template-management Specification

## Purpose

Discover reusable templates, preserve pinned revisions, enforce the existing entitlement policy and protect historical reports.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B12 Template preview before report creation

The application SHALL allow the user to view a labeled sample of a template before creating a report.

#### Scenario: B12-S01 Existing contract
- **WHEN** the user selects a template in the library
- **THEN** a sample preview is available before the report metadata is entered

### Requirement: B13 Immutable template revisions

The application SHALL preserve template revisions referenced by reports and reject a conflicting save against a stale revision.

#### Scenario: B13-S01 Existing contract
- **WHEN** a template is edited while an older report uses its previous revision
- **THEN** the report retains its pinned revision and stale editor saves are rejected

### Requirement: B14 Custom template entitlement

The Free experience SHALL allow at most three selectable saved custom template identities; built-ins and historical revisions SHALL not consume additional slots.

#### Scenario: B14-S01 Existing contract
- **WHEN** the user attempts to save a fourth distinct custom identity in Free
- **THEN** the app rejects the save without deleting the draft or other templates

### Requirement: B15 Bounded document import

The application SHALL keep existing bounded DOCX import as an optional path and SHALL reject unsupported or malformed input without damaging saved templates.

#### Scenario: B15-S01 Existing contract
- **WHEN** a malformed or unsupported DOCX is selected
- **THEN** import fails with an explanation and existing templates remain unchanged

### Requirement: R17 Visual template discovery

The template library SHALL offer clear preview thumbnails of the actual template structure, grouped by purpose, with search and access to personal templates; the user SHALL be able to choose a built-in without entering an editor.

#### Scenario: R17-S01 Find a maintenance template
- **WHEN** a new user searches or browses by work purpose
- **THEN** the matching template displays a representative sample and a clear Use action

#### Scenario: R17-S02 Sample not report
- **WHEN** the user previews a template
- **THEN** dummy values are clearly labeled and are not saved into a real report

### Requirement: R19 Revisions for redesigned templates

The library SHALL publish redesigned templates as new content revisions without replacing the definition or renderer semantics required by older reports. Existing custom entitlement, archived revisions and import behavior SHALL be preserved.

#### Scenario: R19-S01 Catalog update
- **WHEN** an existing report pins built-in revision 2 and revision 3 becomes available
- **THEN** the old report resolves revision 2 while a newly created report can select revision 3

#### Scenario: R19-S02 Custom limit
- **WHEN** a Free user with three saved custom identities chooses a new built-in
- **THEN** the built-in is usable without consuming a slot
