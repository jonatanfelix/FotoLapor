# Design: 02-streamline-camera-workflow

## Context

The current camera already captures directly to a report, but watermark editing is outside the camera, category placement is not integrated at shutter, and the shutter waits for nonessential thumbnail work. Source snapshot `dccdffc74191444cd7aad3d0ecacef72282622b0`; source-inferred risks require reproduction. See `01_EXISTING_APPLICATION_AUDIT/KNOWN_ISSUES.md` and `08_TECHNICAL_ARCHITECTURE/ARCHITECTURE_AND_DATA.md`.

## Goals / Non-Goals

**Goals:** Familiar camera, live watermark controls, report destination, optional category and resilient capture pipeline. Preserve all locked baseline contracts and make the user-visible behavior directly testable.

**Non-Goals:** No manual professional camera controls, filter effects, mandatory GPS, cloud or AI.

## Decisions

Keep CameraX and PreviewView. Bind the preview/capture viewport consistently or choose a clearly bounded preview matching captured content. Add tap focus/zoom via supported CameraControl, optional flash controls, contextual watermark sheet and a direct Report action. Freeze destination, capture time, category and permitted metadata at shutter. Separate committed source success from asynchronous thumbnail generation; serialize or bound writes and maintain idempotent capture IDs.

Alternatives: Minimal polish leaves navigation and capture context gaps. Moderate camera UI plus state split selected. Full camera engine replacement is unjustified. Do not allow unassigned quick capture because V2-CONTRACT-04 forbids it.

Dependencies: None beyond baseline verification..

Approval gate: APPROVAL: screen direction and camera category interaction; owner has confirmed camera-first goal. These are proposals, not implementation authorization.

### Source impact and behavior contracts

- R05: The camera SHALL display the active report title and SHALL bind every accepted capture to the report ID selected at shutter time, even if navigation or the active selection changes while processing.
  - Source: report/ReportHomeActivity.kt; report/CameraCaptureScreen.kt; report/data/PhotoRepository.kt
  - Verification: CameraMultiReportRestartInstrumentedTest extension; 2 reports same title, rapid switch
  - Approval dependency: none.
- R06: The camera SHALL provide a large labeled shutter, a clear report action and accessible last-photo review. Flash, focus and zoom SHALL be available only where supported and SHALL not cause overlapping controls or change photo ownership.
  - Source: report/CameraCaptureScreen.kt; report/ReportHomeActivity.kt
  - Verification: Compose semantics + ADB screenshot small screen, supported/unsupported capabilities; physical camera verification
  - Approval dependency: none.
- R07: The application SHALL expose watermark settings from the camera, display a live sample of the selected settings, and clearly communicate the scope of changes. For new evidence-enabled photos the selected settings SHALL be frozen at shutter; existing sealed derivatives SHALL not be silently modified.
  - Source: report/CameraCaptureScreen.kt; report/ReportHomeActivity.kt; watermark/ReportPhotoWatermarkConfig.kt; watermark/PhotoWatermarkRenderer.kt
  - Verification: Compose watermark sheet tests; pixel/text checks; GPS consent cases
  - Approval dependency: D03.
- R08: A template requiring multiple photo categories SHALL allow the user to select a clearly labeled active category before capture; a general template SHALL not require category selection. Capture SHALL store the selected category without asking again for each photo.
  - Source: report/CameraCaptureScreen.kt; report/data/PhotoRepository.kt; report/ReportPreviewCompiler.kt
  - Verification: Instrumented capture for general and category templates; stable ID and pair tests
  - Approval dependency: none.
- R09: The camera SHALL provide a viewfinder whose documented visible framing matches the captured content and SHALL honor rotation and EXIF orientation without stretching or undisclosed cropping.
  - Source: report/CameraCaptureScreen.kt:639-702; report/data/PhotoRepository.kt
  - Verification: Emulator camera virtual scene markers, EXIF, rotation; physical device parity; document preview crop policy
  - Approval dependency: none.
- R10: The application SHALL acknowledge a committed source without waiting for nonessential preview rendering, prevent duplicate commits, and retain recoverable source data after interruption. It SHALL provide explicit failure and retry when capture, storage or permission fails.
  - Source: report/CameraCaptureScreen.kt; report/data/PhotoRepository.kt
  - Verification: Fault injection + repeated capture, process death, temp cleanup, permission denial, low storage
  - Approval dependency: none.

## Risks / Trade-offs

- Run a reproducible failing test before fixing each suspected defect; no runtime finding is considered confirmed by this planning document alone.
- Enforce legacy baseline, exact snapshot and data ownership; do not relax error checks to make a test pass.
- Separate CPU-intensive work from UI; inspect memory, failure and interruption cases using the shared QA matrix.
- Rollout / rollback: Use existing camera path with non-destructive test fixtures; keep prior controls reachable if new camera UI fails before release. Integrate C03 only when evidence store migrations pass.
- Open questions and migration rules: see decision register and technical design. No changes to production data or deployment in this package.
