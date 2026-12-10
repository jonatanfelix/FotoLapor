# Design: 06-simplify-app-navigation

## Context

The current main navigation is broadly sound, but inactive-camera selection is a modal detour and several entry routes expose more decisions than needed. Prioritize continuation and template-first setup. Source snapshot `dccdffc74191444cd7aad3d0ecacef72282622b0`; source-inferred risks require reproduction. See `01_EXISTING_APPLICATION_AUDIT/KNOWN_ISSUES.md` and `08_TECHNICAL_ARCHITECTURE/ARCHITECTURE_AND_DATA.md`.

## Goals / Non-Goals

**Goals:** Onboarding, home, report/project selection, template entry, screen states, accessibility and responsive UI. Preserve all locked baseline contracts and make the user-visible behavior directly testable.

**Non-Goals:** No project hierarchy rewrite, new login or settings overhaul; no automatic wrong destination or silent required-field changes.

## Decisions

Keep Project > Report > Photo, global templates and active report ID. Use existing bottom navigation with real vector icons and clear semantics. Home prioritizes active report and New report, recent work secondary. Inactive camera offers explicit report chooser/new template without misleading navigation. Use sensible defaults but validate required fields at the defined stage. Keep Settings as is except demonstrated defects.

Alternatives: Camera-first auto-created anonymous reports would conflict with existing contract; full IA rewrite unnecessary; preserve IA and improve action routing.

Dependencies: 02-streamline-camera-workflow, 04-professional-template-catalog, 05-smart-template-editor.

Approval gate: OWNER DECISION D01/D07: first-run fields and navigation visual approval; preserve required fields until confirmed. These are proposals, not implementation authorization.

### Source impact and behavior contracts

- R26: The application SHALL expose the active report and recent reports with unambiguous project context and permit one-action camera entry for an already active valid report.
  - Source: report/ReportHomeActivity.kt; report/data/ReportRepository.kt; report/ReportHomeViewModel.kt
  - Verification: UI navigation + corrupt active preference, same-name reports, restart, archive/delete cases
  - Approval dependency: none.
- R27: The application SHALL offer a template sample before collecting report details, reuse a selected project when valid, prefill only safe defaults, and SHALL enforce required fields at the approved stage without requiring irrelevant optional data.
  - Source: report/ReportHomeActivity.kt:3303-3350; report/TemplateSelectionFlow.kt; report/OnboardingScreen.kt
  - Verification: UI first-run/reset in isolated DB, existing project and required field fixture; count interactions
  - Approval dependency: D07.
- R28: The application SHALL provide consistent Home, Projects, Camera, Templates and Settings destinations, recognizable controls with labels or accessibility names, one dominant task action per screen, and predictable Back behavior without discarding unsaved data.
  - Source: report/ReportHomeActivity.kt:3587-3643; report/TemplateSelectionFlow.kt; report/AppSettingsScreen.kt
  - Verification: Compose UI route tests; screen walkthrough; TalkBack semantics; process restoration
  - Approval dependency: D01.
- R29: Interactive controls SHALL have a reachable 48dp target or equivalent accessible alternative; primary content and actions SHALL remain usable on supported small screens, large font scales, dark/light settings and system insets. Loading, empty, error and success states SHALL have clear feedback.
  - Source: report/ReportHomeActivity.kt; report/CameraCaptureScreen.kt; report/CustomTemplateScreens.kt; report/ReportPreviewScreen.kt
  - Verification: ReportHomeFontScaleInstrumentedTest + screenshots API24/36, light/dark, TalkBack; check 48dp semantics bounds
  - Approval dependency: D01.

## Risks / Trade-offs

- Run a reproducible failing test before fixing each suspected defect; no runtime finding is considered confirmed by this planning document alone.
- Enforce legacy baseline, exact snapshot and data ownership; do not relax error checks to make a test pass.
- Separate CPU-intensive work from UI; inspect memory, failure and interruption cases using the shared QA matrix.
- Rollout / rollback: Maintain existing destinations, deep state restoration and navigation tests; if visual approval fails retain existing screen structure and implement proven defects only.
- Open questions and migration rules: see decision register and technical design. No changes to production data or deployment in this package.
