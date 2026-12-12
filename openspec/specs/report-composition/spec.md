# report-composition Specification

## Purpose

Bind photo and field data into deterministic paginated layouts that preserve evidence and remain readable and printable.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B19 Report composition and coverage

The application SHALL compose reports from the selected template and report data, and SHALL detect missing photo coverage before final export.

#### Scenario: B19-S01 Existing contract
- **WHEN** the report has a photo not placed in its layout
- **THEN** export is rejected or an explicit mapped fallback places the photo; no successful incomplete output is presented

### Requirement: B20 Shared layout and document furniture

The application SHALL use shared layout geometry for report preview and export and SHALL reserve page bounds for text, photos and mandatory footer furniture.

#### Scenario: B20-S01 Existing contract
- **WHEN** a report with multiple pages is previewed and exported
- **THEN** pages have consistent geometry and branding does not overlap content

### Requirement: B21 Photo orientation and template content

The application SHALL honor source orientation, report fields, category mapping and the available template layout rules.

#### Scenario: B21-S01 Existing contract
- **WHEN** a report contains mixed photo orientations and categories
- **THEN** the planned layout represents those items with their corresponding metadata

### Requirement: R01 Palette isolation

A rendered template SHALL use its selected palette independent of other templates rendered earlier or concurrently.

#### Scenario: R01-S01 Render alternating palettes
- **WHEN** the same document is rendered green, blue, monochrome and green again in one process
- **THEN** the section and accent colors match each selected palette; the first and last green renders have equivalent content pixels

#### Scenario: R01-S02 Concurrent preview and export
- **WHEN** two palette variants render concurrently
- **THEN** neither output adopts colors of the other

### Requirement: R02 Explicit photo allocation

The application SHALL assign each eligible photo by stable identity, category and explicit repeat policy. A photo SHALL appear exactly once unless a defined intentional repeat rule applies; unallocated photos SHALL be clearly surfaced and never silently discarded.

#### Scenario: R02-S01 Canvas category matching
- **WHEN** a canvas-only template has BEFORE and AFTER frames and matching photos
- **THEN** each frame receives the intended eligible category and the remaining photos are surfaced in a clearly labeled continuation

#### Scenario: R02-S02 Mixed fixed and flow
- **WHEN** a report has 17 photos in a template with canvas and flow blocks
- **THEN** the emitted placement manifest accounts for all 17 IDs with no unapproved duplicate

#### Scenario: R02-S03 Unmapped category
- **WHEN** a required category has no matching slot
- **THEN** the report lists the affected photos and blocks final export or uses an explicit appendix policy approved for the template

### Requirement: R03 Shared geometry validation

The application SHALL apply consistent page, margin, reserved footer and text-fit constraints when editing, saving, previewing and exporting a template. Intentional overlap of background or decoration is permitted; obstructive content overlap SHALL be rejected or explicitly resolved.

#### Scenario: R03-S01 Invalid bounds
- **WHEN** a photo element crosses the reserved footer or content text cannot fit
- **THEN** the editor identifies the affected element and prevents saving an invalid definition

#### Scenario: R03-S02 Allowed decoration
- **WHEN** a permitted background overlaps a content area without obscuring it
- **THEN** the preview and export accept it and place the content above it

### Requirement: R04 Deterministic continuation and parity

The application SHALL use one version-aware layout contract for preview and export, include every eligible photo and preserve the pinned historical template behavior unless an explicitly approved correction is applied.

#### Scenario: R04-S01 Variable photo counts
- **WHEN** 0, 1, 4, 5, 17, 100 and 300 eligible photos are composed under each applicable layout
- **THEN** page count, ordered IDs, geometry and footer placement are deterministic and no photos disappear

#### Scenario: R04-S02 Historical revision
- **WHEN** a stored report using an older definition is rendered after installing new template code
- **THEN** its pinned definition remains readable and historical layout behavior is retained or the approved correction is explicitly recorded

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

### Requirement: R30 Continuously available report preview

The application SHALL present an up-to-date report preview from the current committed eligible photo and field data without requiring manual photo placement or PDF regeneration after every capture.

#### Scenario: R30-S01 Capture sequence
- **WHEN** the user adds 1, then 4, then 17 eligible photos
- **THEN** the preview automatically reflects the current ordered content and page count; no manual placement is required

#### Scenario: R30-S02 Pending evidence
- **WHEN** a new source exists but signing has not completed
- **THEN** the preview clearly displays the pending count separately and does not describe the report as complete
