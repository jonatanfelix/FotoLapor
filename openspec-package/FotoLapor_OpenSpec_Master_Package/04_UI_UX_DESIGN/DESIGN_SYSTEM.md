# Design system — proposed, not approved

Art direction: Field Professional base, Photo Minimal camera, curated template studio. Use Compose Material3 for semantics/insets and interactions, but create intentional hierarchy rather than default card dashboard. System font Roboto or bundled properly licensed font only if required; use single coherent sans family in app. Theme independent of PDF palette; dark mode changes app chrome, never printed page colors. Preserve existing theme preference.

| Token | Light proposal | Dark proposal | Use |
|---|---|---|---|
| Surface | #F7F9F7 | #101714 | background |
| Paper | #FFFFFF | #19241F | app cards/sheets; PDF paper remains white |
| Primary | #14634E | #86D6B6 | one primary CTA, selected controls |
| Ink | #162923 | #EAF4ED | headings/body |
| Secondary text | #52665D | #BACAC2 | metadata |
| Line | #D8E2DC | #34443C | sparse separators |
| Error | #B42318 | #FFB4AB | failed state with text/icon |
| Warning | #8A4D11 | #FFCF8E | pending/missing, with text/icon |

Typography: title 28sp semibold, screen heading 22sp, section 16sp semibold, body 14–16sp, metadata 12–14sp; don't shrink touch labels to fit. Spacing 4/8/12/16/24/32dp, 16dp phone gutters, 12dp common corner, avoid stacking card within card. Main action 52–56dp tall, secondary outline/text, disabled explained where needed. Icon vector with consistent stroke; 24dp visible icons inside >=48dp hit area, text/semantics. Camera shutter ~76dp, separate review/report buttons. Bottom sheet default wrap content, cap at ~35–45% height when editing so preview visible; use full-screen fallback for keyboard/large fonts. No inert controls. Keyboard, system navigation/insets and focus handled. Avoid dependence on color for status.

Accessibility: TalkBack labels/order, contentDescription, semantics for icon-only, focus states, live region for capture/export status without announcement spam, minimum 48dp target except equivalent accessible handle alternatives, contrast WCAG 4.5:1 normal text target (validate actual), large text 3:1, controls 3:1, 1.0/1.3/2.0 font scale, 320dp min width fixture, landscape if supported, no clipped or unreachable controls. Motion short feedback only; respect reduced motion. Provide alternate button/numeric control for advanced gestures. Use real screenshot tests and owner evaluation, not mockup alone.

Editable SVG mockups in `MOCKUPS/`, wireflows in `WIREFRAMES/`, visual review HTML and PNG contact sheets. All artwork is synthetic; no live app screenshots included. Owner approval D01 required. Actual FigCraft design file not produced (no FigCraft MCP connection in this planning environment); SVGs are editable design assets.
