# FotoLapor — Design System (DESIGN.md)

Single source of truth for design decisions in every session/agent.
Sync: FigCraft native styles in `figcraft-mcp-test/home-c-revision/FotoLapor-Full-App-Redesign-HOME-C-Revision.figcraft`
(paint: Color/Emerald, Color/Navy, Color/Muted, Color/White, Color/EmeraldSoft, Color/Canvas, Color/Border;
text: Type/ScreenTitle, Type/ReportTitle, Type/Section, Type/Body, Type/Metadata, Type/Caption, Type/Button,
Type/CompactButton, Type/Status, Type/Nav) and companion `figcraft-mcp-test/home-c-revision/review/design-tokens-v2.json`.
Implemented in Android via `TemplateWorkspaceTheme.kt` (FigCraftShapes + FigCraftTypography + palette below).

## Brand identity
FotoLapor: field-work photo reporting. Personality: calm, competent, paper-like order.
One accent (emerald). No gradients-as-decoration, no shadow stacks, no card-in-card.

## Color tokens (light)
| Role | Hex | FigCraft style | Usage |
|---|---|---|---|
| Primary | #0F7B5A | Color/Emerald | Primary actions, selected states, active nav |
| OnPrimary | #FFFFFF | Color/White | Text/icons on primary |
| PrimaryContainer | #E8F5F0 | Color/EmeraldSoft | Selected chips, soft icon discs, header washes |
| OnPrimaryContainer | #0B3D2E | — | Text on primaryContainer |
| Background (Canvas) | #F5F8F6 | Color/Canvas | Screen background |
| Surface | #FFFFFF | Color/White | Cards, sheets, nav bar |
| OnSurface (Navy) | #101828 | Color/Navy | Primary text |
| OnSurfaceVariant (Muted) | #475467 | Color/Muted | Secondary text, metadata |
| SurfaceVariant / SampleBadge | #F0F4F2 | Color/EmeraldSoft family | Badge fills, subtle containers |
| Outline | #D0D5DD | — | Interactive borders |
| OutlineVariant (Border) | #E4E7EC | Color/Border | Card borders, dividers |
| Error | Material default | — | Destructive/error only; never decorative |

Dark theme: analogous deep-green scale defined in `TemplateWorkspaceTheme.kt` (background #101B17 family). Same roles.

## Typography (Android sp; design px at 390 canvas)
| Role | Size/Weight | Material slot |
|---|---|---|
| ScreenTitle | 22 Bold | headlineMedium |
| ReportTitle | 18 Bold | titleLarge |
| Section (uppercase, tracked) | 11 Bold | labelSmall, manual case |
| Title (card headings) | 16 SemiBold | titleMedium |
| Body | 14 regular (16 large) | bodyMedium/bodyLarge |
| Metadata | 12 regular | bodySmall |
| Caption | 12 regular | bodySmall |
| Button | 14 Bold | labelLarge |
| CompactButton | 12 Bold | labelMedium |
| Status | 11 Bold | labelSmall |
| Nav label | 11 (Bold when active) | labelSmall |

Floor: no body/metadata below 12sp on Android (11sp only for uppercase section labels, badges, nav labels).

## Spacing
Screen padding X 20dp; card padding 16dp; section gap 14dp; row gap 8dp; list vertical rhythm 12dp.
In-code rhythm comes from lazy-list spacedBy + 16/20 paddings as implemented per screen.

## Corner radius
Card 20dp (galeri template, laporan, onboarding); Button 12dp; Chip/pill fully round (999dp role);
text fields 12–16dp per existing components; logo mark squircle 14dp.

## Elevation
Flat by default: cards = white surface + 1dp outlineVariant border, elevation 0.
Elevation reserved for true overlays (dialogs, menus, bottom sheets from Material defaults).

## Iconography
Material Symbols / Compose Icons preferred for new work. Existing screens use a consistent glyph set
(text glyphs in bottom nav, emoji camera in nav center). Icons are functional, never decorative-only.
Badge icons 14dp inside soft discs (primaryContainer).

## Component variants (implemented)
- Primary button: emerald fill, white label, radius 12, min height 48dp (52 on hero CTAs).
- Soft/secondary button: primaryContainer fill or outlined (1dp outline), min height 48dp.
- Contextual camera button: soft fill, full width, 48dp (Beranda "Ambil foto · …").
- Filter chips: pill; selected = primaryContainer + onPrimaryContainer label.
- Cards: white, radius 20, 1dp border; active report card carries a left emerald accent/label "LAPORAN BARU" (radar: HOME_C).
- Bottom nav: flat surface, 1dp top divider, 5 slots (Beranda, Proyek, Kamera center disc, Template, Pengaturan); active = primary color + primaryContainer indicator.
- Section eyebrow: uppercase labelSmall primary (e.g. "PROYEK", "LAPORAN BARU").

## Interaction states
Pressed/selected/disabled come from Material 3 defaults with the palette above.
Selected nav/chip uses primaryContainer indicator. Disabled uses Material defaults (onSurface 38%).

## Motion guidelines
Material defaults (no custom choreography yet). No animation may block task completion.
Future motion (Phase 8+ candidates): short, purposeful, tool-contextual only (editor panels), respecting reduced-motion via system settings.

## Accessibility
Touch targets >= 48dp (primary actions, nav items, list actions); text contrast: navy/muted on canvas and white pass WCAG AA for their sizes;
status badges never the sole carrier of meaning (text always present); font-scale 200% must not clip critical actions
(verified per-screen at implementation; extended FAB collapses to icon at large font scale in gallery).

## Layout rules
- Sticky primary footer CTA above bottom nav on creation flows (FigCraft HOME_C: content scrolls, CTA pinned, nav fixed).
- One job per screen; primary action visible without hunting; destructive actions separated and confirmed.
- Manual canvas pages vs automatic overflow must stay visually distinct in the template editor/preview.

## Governance
Any visual change updates this file, the FigCraft styles, and `TemplateWorkspaceTheme.kt` together.
Business logic, navigation destinations and feature set do not change from design work without explicit approval.
- Editor block chip rail: horizontal FilterChip per blok (label = fieldLabel/content/kind), selected = primaryContainer, tap = selectFromPage (membuka Properti elemen). TestTag `editor-block-chip-rail`, `editor-block-chip-{id}`.
- Preview selection frame (from FigCraft EDITOR_A/C2): selected block region gets primaryContainer-alpha tint fill + 2.5dp primary stroke with 4dp padding (CustomTemplateDraftPreview).

## Report experience (2026-12-12 redesign)

Implemented in `report/ui/WorkspaceUi.kt`, `report/ui/ReportDetailScreen.kt`,
`report/ReportHomeActivity.kt`, `report/ReportPreviewScreen.kt`.

- **Workspace header**: back (48dp) + report title (`headlineSmall`, 600) + one context line
  (`project · dayLabel`) + status pill (`Draf` / `Tersimpan`, `surfaceContainerHighest`).
  Overflow `⋯` holds watermark, import, activate, delete.
- **Action pair**: one filled `Ambil foto` (or `Jadikan aktif` when another report is active)
  and one outlined `Lihat laporan`; both 48dp, radius 14dp, first in the scroll body.
- **Single detail entry** (`DetailEntryRow`): `surfaceContainerLow`, radius 14dp, title +
  completeness summary (`N informasi belum diisi` in `error` colour), trailing `Isi`.
- **Photo grid**: 2 columns, `3:4` tiles, radius 12dp, 8dp gap, order badge top-left
  (`CC000000` disc), category chip bottom-left (`CC0B4D3B`), tap opens the viewer.
  Caption/category/order/crop live in the viewer, not on the tile.
- **Detail form**: three sections (`Informasi dasar`, `Informasi pekerjaan`, `Catatan`),
  helper text always visible under free-text fields, errors at the top in `error`,
  pinned `Simpan detail` (surface + tonal elevation 3dp) that saves details and template
  fields in one ordered write.
- **Preview**: title bar (back, report title, `⋯`), document edge-to-edge with `fit-to-width`
  letterbox `#F7F8FA`, compact `‹ Sebelumnya · 1 / 1 · Berikutnya ›` row, `− 100% +` stepper,
  one inline warnings panel with `Terima semua peringatan`, all technical metadata behind `⋯`.
- **Empty state**: `Belum ada foto` + one sentence + `Ambil foto` (+ `Impor dari galeri`).
- **Watermark positions**: 2 × 2 `FilterChip` grid; never a 4-across row.
- **Copy floor**: no raw UUIDs, revisions, byte counts or `{{…}}` in default surfaces;
  `Draf`, `Pratinjau`, `Buat ulang PDF`, `1 / N`.
