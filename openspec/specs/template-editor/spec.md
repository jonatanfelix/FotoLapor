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

### Requirement: R21 Visual personalization default

The application SHALL make bounded, visual, context-specific personalization the default for editing a template: the user can select a visible title, logo, metadata section or photo layout and change relevant supported properties without needing coordinates or placeholder syntax.

#### Scenario: R21-S01 Simple edit
- **WHEN** a user chooses Edit on a template and taps its title or photo layout
- **THEN** the appropriate controls appear and live sample layout updates

#### Scenario: R21-S02 No selected object
- **WHEN** the user dismisses contextual controls
- **THEN** the canvas is visible and unrelated advanced settings are not displayed

### Requirement: R22 Separate design and fill

The application SHALL label Template Design Mode and Report Fill Mode clearly and SHALL persist edits to the correct entity. It SHALL NOT change a reusable template when entering report values or alter historical reports when saving a new template revision.

#### Scenario: R22-S01 Fill report
- **WHEN** a user changes the actual report title or caption
- **THEN** only that report changes

#### Scenario: R22-S02 Edit template
- **WHEN** a user changes reusable field label or layout and saves
- **THEN** a new template revision is written and existing report field values remain unchanged

### Requirement: R23 Unified editing transaction and recovery

The application SHALL provide undo/redo for completed editor transactions and shall preserve a recoverable draft for supported edits, including canvas changes. It SHALL distinguish cancel, discard, and save; replacement of an existing draft SHALL require confirmation.

#### Scenario: R23-S01 Undo and redo
- **WHEN** a user changes layout, edits a title and drags a canvas element
- **THEN** undo restores each committed transaction and redo restores the exact resulting model

#### Scenario: R23-S02 Interrupted edit
- **WHEN** the process is killed after an acknowledged draft update inside canvas editing
- **THEN** the last durable draft reopens without losing previously acknowledged edits

#### Scenario: R23-S03 Stale revision
- **WHEN** another editor saves a newer revision
- **THEN** the stale save is blocked and the local draft is not destroyed

### Requirement: R24 Reliable existing canvas interaction

The existing advanced canvas SHALL support stable drag, resize, selection and layer order within supported elements, without changing document geometry during preview-only interaction. Advanced editing SHALL remain optional.

#### Scenario: R24-S01 Fine drag
- **WHEN** the user drags an element in several sub-grid movements
- **THEN** total displacement accumulates and the resulting position matches the defined snap policy

#### Scenario: R24-S02 Layer order
- **WHEN** two overlapping elements with the same initial layer are reordered
- **THEN** display and hit testing reflect the new deterministic order

#### Scenario: R24-S03 Read-only preview
- **WHEN** the user swipes or zooms sample preview
- **THEN** no document object is mutated

### Requirement: R25 Human-readable dynamic fields

The editor SHALL let the user add supported automatic information and photo layout components by human-readable names without entering implementation tokens. Stable field identifiers SHALL be preserved across supported label edits.

#### Scenario: R25-S01 Add field
- **WHEN** the user chooses Nama proyek or Tanggal from the field picker
- **THEN** a bound field appears in sample preview and resolves actual report data after use

#### Scenario: R25-S02 Rename label
- **WHEN** an existing custom field label is changed
- **THEN** the stable field identity remains unchanged and existing data is not silently remapped
