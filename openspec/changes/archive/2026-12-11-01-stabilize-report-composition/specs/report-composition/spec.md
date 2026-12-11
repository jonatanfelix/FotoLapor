# Spec Delta: report-composition

## ADDED Requirements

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
