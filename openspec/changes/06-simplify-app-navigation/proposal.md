# Proposal: 06-simplify-app-navigation

## Why

The current main navigation is broadly sound, but inactive-camera selection is a modal detour and several entry routes expose more decisions than needed. Prioritize continuation and template-first setup.

## What Changes

- R26: Resume existing work.
- R27: Guided first report creation.
- R28: Clear navigation and actions.
- R29: Accessible responsive states.

Scope: Onboarding, home, report/project selection, template entry, screen states, accessibility and responsive UI. No removal of existing features or destructive data change is authorized. Non-goals: No project hierarchy rewrite, new login or settings overhaul; no automatic wrong destination or silent required-field changes.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `project-report`: R26, R27.
- `app-experience`: R28, R29.

## Impact

- Source: `report/OnboardingScreen.kt`, `report/ReportHomeActivity.kt`, `report/TemplateSelectionFlow.kt`, `report/AppSettingsScreen.kt`, `report/ReportHomeViewModel.kt`.
- Dependencies: 02-streamline-camera-workflow, 04-professional-template-catalog, 05-smart-template-editor
- Owner gate: OWNER DECISION D01/D07: first-run fields and navigation visual approval; preserve required fields until confirmed.
- Problems: P19 P20 P21; see audit register and trace matrix.
- Compatibility: preserve historical report/template and original-file contracts. No deployment.
- Success: all requirement scenarios and task evidence for this change pass on real Android emulators; unresolved owner decisions or baseline defects are explicit blockers.
