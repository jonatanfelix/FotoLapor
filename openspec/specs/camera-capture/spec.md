# camera-capture Specification

## Purpose

Capture documentation photos inside the active report with clear camera and watermark controls and reliable failure handling.

Baseline contract at dccdffc. Runtime verification status is tracked in `01_EXISTING_APPLICATION_AUDIT/BASELINE_TRACE.csv`; this is not a test-pass claim.

## Requirements

### Requirement: B05 Camera lifecycle and capture guard

The camera SHALL require camera permission and a valid active report and SHALL prevent concurrent shutter commits from creating ambiguous photo ownership.

#### Scenario: B05-S01 Existing contract
- **WHEN** camera permission is denied or capture is in progress
- **THEN** the camera provides feedback and no invalid record is created

### Requirement: B06 Report-owned watermark settings

The application SHALL support a configurable photo metadata watermark with independent report settings and authorized location values.

#### Scenario: B06-S01 Existing contract
- **WHEN** the user enables selected metadata and captures photos in a report
- **THEN** the watermark derives from the report configuration and available permitted metadata

### Requirement: R05 Clear camera destination

The camera SHALL display the active report title and SHALL bind every accepted capture to the report ID selected at shutter time, even if navigation or the active selection changes while processing.

#### Scenario: R05-S01 Existing report
- **WHEN** a user opens camera for a report and takes three photos
- **THEN** all accepted photos belong to that report and no repeated report selection is required

#### Scenario: R05-S02 Destination changes
- **WHEN** report B becomes active while a capture for report A commits
- **THEN** the accepted photo remains owned by A; a deleted or invalid A is handled explicitly

### Requirement: R06 Familiar capture controls

The camera SHALL provide a large labeled shutter, a clear report action and accessible last-photo review. Flash, focus and zoom SHALL be available only where supported and SHALL not cause overlapping controls or change photo ownership.

#### Scenario: R06-S01 Normal capture
- **WHEN** the camera preview becomes ready on a supported device
- **THEN** the shutter is available; the report and last-photo actions are distinct and labeled

#### Scenario: R06-S02 Unsupported hardware
- **WHEN** a device lacks flash or a camera capability
- **THEN** the unavailable control is hidden or disabled with a clear explanation

### Requirement: R07 Live watermark settings

The application SHALL expose watermark settings from the camera, display a live sample of the selected settings, and clearly communicate the scope of changes. For new evidence-enabled photos the selected settings SHALL be frozen at shutter; existing sealed derivatives SHALL not be silently modified.

#### Scenario: R07-S01 Edit before capture
- **WHEN** the user opens the watermark control, selects date/time and changes its corner
- **THEN** the viewfinder sample updates and the next captured photo uses the selected version

#### Scenario: R07-S02 Location denied
- **WHEN** the user selects GPS but permission is denied
- **THEN** the app shows location unavailable and captures without fabricating coordinates

### Requirement: R08 Template-aware photo category

A template requiring multiple photo categories SHALL allow the user to select a clearly labeled active category before capture; a general template SHALL not require category selection. Capture SHALL store the selected category without asking again for each photo.

#### Scenario: R08-S01 General report
- **WHEN** the selected template has only ALL photos
- **THEN** no category selector is required and photos enter the general flow

#### Scenario: R08-S02 Before after
- **WHEN** the user selects Before then After while photographing two distinct assets
- **THEN** each photo records its selected category; no pairing is inferred solely from arrival order

### Requirement: R09 Capture framing and orientation

The camera SHALL provide a viewfinder whose documented visible framing matches the captured content and SHALL honor rotation and EXIF orientation without stretching or undisclosed cropping.

#### Scenario: R09-S01 Orientation and crop
- **WHEN** the same test scene is framed on portrait and landscape source fixtures
- **THEN** the preserved capture and derivative orientation are correct and intended viewfinder content is retained

#### Scenario: R09-S02 Rotation during capture
- **WHEN** the device orientation changes while capturing
- **THEN** the captured orientation is recorded consistently or capture fails safely

### Requirement: R10 Reliable shutter and recovery

The application SHALL acknowledge a committed source without waiting for nonessential preview rendering, prevent duplicate commits, and retain recoverable source data after interruption. It SHALL provide explicit failure and retry when capture, storage or permission fails.

#### Scenario: R10-S01 Rapid capture
- **WHEN** the user repeatedly taps shutter while storage and thumbnail jobs are delayed
- **THEN** each accepted capture is counted once; rejected taps are clear; preview work cannot corrupt source ownership

#### Scenario: R10-S02 Interrupted or full storage
- **WHEN** the app is killed during commit or cannot write a complete source
- **THEN** the restored report has only durable records or recoverable pending work, and no corrupt photo is reported ready

#### Scenario: R10-S03 Permission revoked
- **WHEN** camera permission is revoked on resume
- **THEN** capture is disabled and the existing report remains intact
