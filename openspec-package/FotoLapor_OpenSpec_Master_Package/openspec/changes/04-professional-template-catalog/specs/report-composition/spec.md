# Spec Delta: report-composition

## ADDED Requirements

### Requirement: R18 Professional document families

New built-in revisions SHALL implement distinct photo-centric document structures appropriate to their purposes, with readable type, balanced spacing, visual hierarchy, print-safe accents and mandatory branding; style SHALL not be limited to recoloring the same generic layout.

#### Scenario: R18-S01 Compare families
- **WHEN** the owner reviews sample Editorial, Comparison, Timeline and Structured Inspection PDFs
- **THEN** each family has a distinct composition and supports its work information without decorative clutter

#### Scenario: R18-S02 Printing and pagination
- **WHEN** each template is rendered with multiple pages, mixed aspect ratios and long captions
- **THEN** the first and continuation pages remain readable and printable without clipped required text or photo distortion

### Requirement: R20 Adaptable photo layout and optional fields

New template designs SHALL support mixed image orientation, optional field omission, caption wrapping, and continuation rules. Evidence images SHALL default to contain or an explicitly shown crop, with no stretching or loss of mandatory content.

#### Scenario: R20-S01 Long and empty values
- **WHEN** a required long note and several empty optional fields are rendered
- **THEN** the note wraps or continues visibly and optional empty elements do not create meaningless sections

#### Scenario: R20-S02 Last page incomplete
- **WHEN** a grid receives 5 photos for 4-photo pages
- **THEN** the fifth appears on the next page; unused slots are handled by the template rule without invented photos
