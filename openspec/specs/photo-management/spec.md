# photo-management Specification

## Purpose

Preserve original photo bytes, consent and ownership while supporting non-destructive organization and imports.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B07 Original preservation

The application SHALL retain the original photo bytes in app-private storage and SHALL NOT silently overwrite those bytes when cropping, watermarking or rendering.

#### Scenario: B07-S01 Existing contract
- **WHEN** the user changes crop or watermark
- **THEN** the original file hash remains unchanged

### Requirement: B08 Consent for location

The application SHALL use device GPS and imported EXIF GPS only according to their separate consent policies and SHALL not silently substitute one for the other.

#### Scenario: B08-S01 Existing contract
- **WHEN** device location permission is denied or EXIF consent is disabled
- **THEN** the disallowed source is not used for the report or watermark

### Requirement: B09 Non-destructive placement and ordering

The application SHALL support photo ordering, captions, orientation-aware placement and non-destructive crop. It SHALL distinguish imported photos from camera captures.

#### Scenario: B09-S01 Existing contract
- **WHEN** a portrait photo is imported and its crop is changed
- **THEN** orientation and placement are respected and the original is preserved

### Requirement: R31 Simple photo review and organization

The application SHALL allow the user to review recent photos, reorder, caption, categorize, pair and explicitly delete where supported without altering original bytes for non-destructive edits or moving a photo to another report silently.

#### Scenario: R31-S01 Photo corrections
- **WHEN** the user reorders and captions existing photos then crops one
- **THEN** the preview reflects order and metadata, and source hashes remain unchanged

#### Scenario: R31-S02 Delete and import
- **WHEN** a user explicitly deletes one photo or imports multiple photos
- **THEN** ownership and counts are accurate, pending deletion/recovery states are handled, and import origin remains distinct
