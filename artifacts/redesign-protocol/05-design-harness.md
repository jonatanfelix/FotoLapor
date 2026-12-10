# Phase 5 — Integrated Mobile Design Harness (FotoLapor)

Persistent orchestration rules for this project. Load skills progressively by phase (paths under ~/.agents/skills/).

## Role map
| Role | Tool/Skill | Load when |
|---|---|---|
| Lead Product Designer | mobile-design (Modes: Shape/Design/Critique/Refine/Harden/Adapt) | Every design task start; reads DESIGN.md first |
| Visual Researcher | ui-craft (refs.py, sheets, recipes, measure.py) | Before drawing; screenshot reviews |
| Android Design Specialist | mobile-design-android + android-adaptive + android-edge-to-edge | Compose/M3 implementation & adaptation decisions |
| Design System Architect | DESIGN.md (repo root) + FigCraft styles/tokens | Any token/type/color change |
| Design Executor | FigCraft headless MCP (`artifacts/redesign-protocol/figcraft_mcp_driver.py`) | All candidate authoring/rendering |
| Independent Critic | impeccable + mobile-design Critique mode + visual model | Phase 9; must not be the same pass as designer (separate evaluation step, evidence screenshots) |
| Application Inspector | Mobile MCP (mobile-mcp) + ADB uiautomator | Live app exploration/verification |
| Implementation Specialist | android-adaptive/android-edge-to-edge + existing Compose codebase | Phase 13 only, after approval |
| Quality Assurance | Maestro (local) + ADB screenshots + instrumented tests | Phase 4 smoke, Phase 13 regression |

## Pipeline & handoffs
1. Context: read DESIGN.md + relevant skill references (progressive: only the reference files the mode needs).
2. Research: ui-craft refs.py query by pattern -> read 2-3 sheets -> measured recipes.
3. Audit: source + live app (Mobile MCP/ADB) -> inventory (Phase 6 doc); no feature may disappear in redesign.
4. Candidates: FigCraft editable frames with tokens/auto-layout -> PNG renders (Phase 8).
5. Critique: impeccable/mobile-design critique on renders, scored per protocol weights; fixes applied in FigCraft; re-render (Phase 9).
6. Approval gate: user picks direction (Phase 11). NO source edits before this.
7. Implementation: existing Compose stack only; tokens from DESIGN.md/TemplateWorkspaceTheme; verify screenshot parity + Maestro + tests (Phase 13).

## Conflict resolution priority
1. User requirement > 2. Functional parity > 3. Accessibility/usability > 4. Platform conventions (Material/Android) > 5. Approved design system (DESIGN.md) > 6. Individual skill visual preferences.

## Done criteria (per candidate round)
- Rendered PNG viewed by agent (not just exported), critique written with specific weaknesses, fix applied + re-rendered, scores recorded honestly (no inflated scores).
- All existing features/states represented or explicitly listed as out-of-scope for the round.
- Artifacts saved under artifacts/redesign-protocol/ for next-session reuse.
