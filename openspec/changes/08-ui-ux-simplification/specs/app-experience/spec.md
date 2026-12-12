# Spec Delta: app-experience

## ADDED Requirements

### Requirement: R35 Photo-first report workspace

The report workspace SHALL present the report title, project context and status once, SHALL make
capturing a photo the single dominant action, and SHALL show collected photos as the primary
content. Secondary settings SHALL live behind an overflow menu or inside the object they affect.

#### Scenario: R35-S01 Opening a report with photos
- **WHEN** the user opens a report that already has photos
- **THEN** the header shows the title, project and status once
- **AND** the first interactive controls are `Ambil foto` (filled) and `Lihat laporan` (outlined)
- **AND** the photos are shown as a grid with order and category markers
- **AND** no per-photo caption, category, order or delete controls are rendered on the grid

#### Scenario: R35-S02 Empty report
- **WHEN** the report has no photos
- **THEN** one empty state states `Belum ada foto` with a single `Ambil foto` action
- **AND** the grid is not replaced by repeated explanations

### Requirement: R36 Single report information entry

All report information SHALL be edited from one entry point that summarises completeness and
opens one form. Required-field rules SHALL be unchanged.

#### Scenario: R36-S01 Completeness summary
- **WHEN** the report or its pinned template has required fields that are still empty
- **THEN** the entry row counts only missing required items; an optional location does not count
- **AND** the row opens a form containing basic details, template fields and notes

#### Scenario: R36-S02 One save writes both parts
- **WHEN** the user saves the form
- **THEN** validated basic details and template values are committed in one transaction against
  the same expected report revision; a successful change advances it once
- **AND** a failure commits neither part and leaves the form open with the error visible

### Requirement: R37 Document-first report preview

The preview SHALL present the document as the dominant surface, SHALL keep technical metadata out
of the default view, and SHALL keep every acknowledgement requirement.

#### Scenario: R37-S01 Opening the preview
- **WHEN** the preview is ready
- **THEN** the document occupies the viewport below a compact bar
- **AND** the page indicator is a compact `N / M`
- **AND** template name, report revision and file byte counts are not visible until the overflow
  menu is opened

#### Scenario: R37-S02 Warnings
- **WHEN** the composition reports warnings
- **THEN** a collapsed summary shows the pending count; opening it shows the warnings and
  an explicit `Terima semua peringatan` action for pending warnings
- **AND** opening or hiding the summary never implies acceptance
- **AND** each warning keeps its identifier and acceptance is bound to the report revision
- **AND** export stays disabled until every warning is accepted

### Requirement: R38 Stable controls at small widths

Controls SHALL remain fully labelled and reachable at 360dp width and 200% font scale.

#### Scenario: R38-S01 Watermark positions
- **WHEN** the camera watermark sheet is opened at 360dp
- **THEN** the four positions are shown in a 2 × 2 grid
- **AND** every label is fully visible
