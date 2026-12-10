# Spec Delta: report-composition

## ADDED Requirements

### Requirement: R30 Continuously available report preview

The application SHALL present an up-to-date report preview from the current committed eligible photo and field data without requiring manual photo placement or PDF regeneration after every capture.

#### Scenario: R30-S01 Capture sequence
- **WHEN** the user adds 1, then 4, then 17 eligible photos
- **THEN** the preview automatically reflects the current ordered content and page count; no manual placement is required

#### Scenario: R30-S02 Pending evidence
- **WHEN** a new source exists but signing has not completed
- **THEN** the preview clearly displays the pending count separately and does not describe the report as complete
