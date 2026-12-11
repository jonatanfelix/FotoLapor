# Proposal: 02-streamline-camera-workflow

## Why

The current camera already captures directly to a report, but watermark editing is outside the camera, category placement is not integrated at shutter, and the shutter waits for nonessential thumbnail work.

## What Changes

- R05: Clear camera destination.
- R06: Familiar capture controls.
- R07: Live watermark settings.
- R08: Template-aware photo category.
- R09: Capture framing and orientation.
- R10: Reliable shutter and recovery.

Scope: Familiar camera, live watermark controls, report destination, optional category and resilient capture pipeline. No removal of existing features or destructive data change is authorized. Non-goals: No manual professional camera controls, filter effects, mandatory GPS, cloud or AI.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `camera-capture`: R05, R06, R07, R08, R09, R10.

## Impact

- Source: `report/CameraCaptureScreen.kt`, `report/ReportHomeActivity.kt`, `report/data/PhotoRepository.kt`, `watermark/ReportPhotoWatermarkConfig.kt`, `watermark/PhotoWatermarkRenderer.kt`.
- Dependencies: Baseline verification only.
- Owner gate: APPROVAL: screen direction and camera category interaction; owner has confirmed camera-first goal.
- Problems: P05 P06 P07 P08; see audit register and trace matrix.
- Compatibility: preserve historical report/template and original-file contracts. No deployment.
- Success: all requirement scenarios and task evidence for this change pass on real Android emulators; unresolved owner decisions or baseline defects are explicit blockers.
