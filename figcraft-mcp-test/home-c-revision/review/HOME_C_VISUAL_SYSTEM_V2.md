# HOME_C — Visual System V2 (attached FigCraft)

Status: **AWAITING_OWNER_REVIEW** · Android implementation **NOT_EXECUTED**.

## Before/after

- Before renders: `renders/before/HOME_C_EMPTY.png`, `...ACTIVE_SINGLE.png`, `...MULTIPLE.png` (rendered from `backup/source-before-home-c-revision.figcraft`).
- After renders: `renders/HOME_C_*.png` (same frame IDs 321/352/469; NO_PROJECT 535).
- Comparison: `renders/HOME_C_COMPARISON.png`.
- Active before/after composite: `renders/HOME_C_ACTIVE_SINGLE_BEFORE_AFTER.png`.

## Native design system

17 native styles now exist in the `.figcraft` file (previously `styles=[]`):

**Paint (7):** Color/Emerald, Color/Navy, Color/Muted, Color/White, Color/EmeraldSoft, Color/Canvas, Color/Border.

**Text (10):** Type/ScreenTitle, Type/ReportTitle, Type/Section, Type/Body, Type/Metadata, Type/Caption, Type/Button, Type/CompactButton, Type/Status, Type/Nav.

Readback proof: `review/style-readback.json`; 125 text nodes and 237 paint slots had style application from the final pass.

## Type scale (V2)

| Role | Size (design px) |
|---|---|
| Screen title | 22 Bold |
| Report title | 18 Bold |
| Section | 10.5 Bold uppercase |
| Body | 12 |
| Metadata | 11 |
| Caption | 11 |
| Button | 12 Bold |
| Compact button | 11 Bold |
| Status | 10.5 Bold |
| Nav label | 10.5 |
| Nav glyph | 15 |

No 7–9 px body/metadata remains. Status badge is 10.5 but not body copy.

## Touch targets

| Control | Size |
|---|---|
| Primary CTA | 48 high |
| Contextual camera | 48 high |
| Buat proyek / Jelajahi template | 48 high |
| Ganti proyek | 48 high |
| Lihat template | 48 high |
| Aktifkan | **72 × 48** (row also 58) |
| Report rows | 58 high |
| Bottom nav item | 86 high |

## Scroll / sticky / insets

Annotation in document: content scrolls **104–740**, primary footer CTA sticky **692–740**, bottom nav fixed **758–844**, safe drawing insets. This is a policy; Android runtime scroll/keyboard/inset behavior is NOT_EXECUTED.

## Phone-size variant

`HOME_C_ACTIVE_360` frame **606**: 360×800 baseline, same fixture/tokens, no clipping in FigCraft geometry check. This is a design baseline, not a device test.

## Limitations

- Android `sp`, dynamic type 200%, keyboard, gesture insets: **NOT_EXECUTED**.
- FigCraft geometry check is node-bounds based; pixel text-bbox clipping is manually inspected only.
- A global `Laporan` destination is still PROPOSED.
