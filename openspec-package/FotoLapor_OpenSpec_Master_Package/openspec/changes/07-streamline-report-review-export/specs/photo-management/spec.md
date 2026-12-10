# Spec Delta: photo-management

## ADDED Requirements

### Requirement: R31 Simple photo review and organization

The application SHALL allow the user to review recent photos, reorder, caption, categorize, pair and explicitly delete where supported without altering original bytes for non-destructive edits or moving a photo to another report silently.

#### Scenario: R31-S01 Photo corrections
- **WHEN** the user reorders and captions existing photos then crops one
- **THEN** the preview reflects order and metadata, and source hashes remain unchanged

#### Scenario: R31-S02 Delete and import
- **WHEN** a user explicitly deletes one photo or imports multiple photos
- **THEN** ownership and counts are accurate, pending deletion/recovery states are handled, and import origin remains distinct
