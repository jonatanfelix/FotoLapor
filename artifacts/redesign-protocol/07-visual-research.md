# Phase 7 — Deep Visual Research (Template Editor focus)

Method: ui-craft refs.py query "editor" -> 6 contact sheets + measured recipes; read 2 sheets visually this session; patterns/notes from refs output.

## References read (actual images viewed)
- **Denim (193)** — dark stage, artwork/canvas dominant; selection gets a rounded outline; properties rise as a white contextual sheet (type samples grid, slider, color discs, Font Size -/+ stepper); Cancel/Done pills appear only after an edit (dirty state is explicit); discard asks confirmation. Effective because: one job per screen (the canvas), tools are contextual to the selected element, commit/discard affordances never compete with the canvas.
- **Playground (243)** — light stage; selected object outlined in blue; floating mini-toolbar over the selection (color, align, duplicate, delete); bottom panel swaps per tool (Object Erase: name + Close + slider + action); name editing is a focused sheet with one field + Save. Effective because: feedback is local to the selection, panels are single-purpose, state text ("0 designs selected") is honest.

## Patterns extracted from ui-craft refs/notes (editor)
- "Light canvas + floating tool strip + rising panel" (Photoshop/Playground/Denim) — canvas hero, tools contextual.
- Editor commit state: Cancel/Done pills appear on change; preview mode swaps affordances explicitly.
- Tool panel structure: title + close, one explanatory line, one primary control family, destructive separated (trash/undo discs left, commit pill right).

## Translation to FotoLapor Template Editor
Current editor stacks preview + block list + properties in one scroll (competing hierarchies). Three legitimately different architectures follow from the references:
- A Canvas-first (Denim/Playground): page preview is the hero on a stage; tap block -> floating toolbar + rising properties sheet; dirty-state pills.
- B Inspector-first (pro-tool): segmented Outline/Properti/Pratinjau; dense structured list + form; explicit save bar. Density for power users.
- C Flow-first (mobile-native): sticky mini-preview on top, selected block expanded inline in the flow, block chip rail, sticky actions. One-thumb, low cognitive load.

Reference library (local, reusable): ~/.agents/skills/ui-craft/refs/sheets/ (760 sheets), refs/screens/ (4,536), refs/recipes.md (200 measured), refs/patterns.md, refs/lessons.md. License MIT (skill), app screenshots are reference-only (patterns learned, no assets copied).
