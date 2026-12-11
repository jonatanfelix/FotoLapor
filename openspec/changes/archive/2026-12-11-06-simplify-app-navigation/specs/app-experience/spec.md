# Spec Delta: app-experience

## ADDED Requirements

### Requirement: R28 Clear navigation and actions

The application SHALL provide consistent Home, Projects, Camera, Templates and Settings destinations, recognizable controls with labels or accessibility names, one dominant task action per screen, and predictable Back behavior without discarding unsaved data.

#### Scenario: R28-S01 Primary action
- **WHEN** a user opens Home, camera, template gallery, editor or report preview
- **THEN** the relevant primary action is visually distinct and accessible

#### Scenario: R28-S02 Back with unsaved changes
- **WHEN** the user attempts to leave a dirty editor or report form
- **THEN** the app preserves or explicitly confirms discarding changes

### Requirement: R29 Accessible responsive states

Interactive controls SHALL have a reachable 48dp target or equivalent accessible alternative; primary content and actions SHALL remain usable on supported small screens, large font scales, dark/light settings and system insets. Loading, empty, error and success states SHALL have clear feedback.

#### Scenario: R29-S01 Small screen large font
- **WHEN** the app runs on a 320dp-wide test profile at 2.0 font scale
- **THEN** primary controls are reachable without overlapping and text is not silently clipped

#### Scenario: R29-S02 Permission or empty state
- **WHEN** a user opens a screen with no data or denied permission
- **THEN** the app provides a meaningful next action and understandable status without relying only on color
