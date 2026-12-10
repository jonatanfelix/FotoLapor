# Phase 9 — Independent Critique (Template Editor candidates)

Method: impeccable critic stance + mobile-design Critique mode on actual FigCraft renders
(`editor-candidate-A/B/C.png`, round 2 after fixes). Scores are review aids, not proof of quality.

## Round 1 defects found visually & fixed in round 2
- A: misplaced selection tint overlapping photos; white toolbar pill invisible on white page; "Duplikat blok" button borderless/invisible.
- B: stray drag-handle glyphs ('= %s', ':'); "Sesudah" chip text clipped ("Sesuda"); "Simpan template" label clipped.
- C: mini-page content overflowed its card (chips overlapped preview lines); badge overlapped a photo; preview card border invisible (white-on-white); toggle had no knob.
All fixed and re-rendered (see round-2 PNGs). Remaining known imperfections are listed per candidate below — not hidden.

## Scores (weighted per protocol; /10 per criterion)

| Criterion (weight) | A Canvas-first | B Inspector-first | C Flow-first |
|---|---:|---:|---:|
| Visual craft & aesthetics (25%) | 8 | 7 | 8 |
| Usability & efficiency (25%) | 8 | 7 | 9 |
| Visual hierarchy (15%) | 9 | 7 | 8 |
| Brand identity & originality (10%) | 7 | 6 | 8 |
| Design consistency (10%) | 7 | 9 | 9 |
| Mobile platform suitability (10%) | 8 | 6 | 9 |
| Motion & interaction feedback (5%) | 6 | 5 | 6 |
| **Weighted total (/10)** | **7.85** | **6.90** | **8.35** |

## Candidate notes (strengths / weaknesses)
**A — Canvas-first (dark stage, floating toolbar, rising sheet).**
Strengths: canvas is unmistakable hero; emerald selection frame + dark contextual pill (Pindah/Duplikat/Hapus) read instantly; sheet keeps properties in thumb zone. Weaknesses: sheet hides lower page while open; Urung/Ulang in low-contrast grey; dark stage is a new pattern for this light-system app (consistency cost); whitespace at sheet bottom.
**B — Inspector-first (segmented Outline/Properti/Pratinjau).**
Strengths: most consistent with existing app patterns; outline rows scannable; explicit Simpan template. Weaknesses: preview hidden behind a tab — breaks the live-feedback loop that is core to the current editor; properties below fold; drag handles are text glyphs (in real build use proper handle + 48dp targets); least distinctive.
**C — Flow-first (sticky preview, inline block editing, chip rail).**
Strengths: preview always visible while editing inline (preserves current tap-to-edit model); one-thumb flow; sections/chips reuse Beranda language; toggle + Naik/Turun keep reorder accessible without drag-only dependency. Weaknesses: preview card consumes ~200dp (must collapse/shrink on small screens during implementation); chip rail cuts off 4th chip at 390 width (scrollable in build); expanded card is long (needs scroll on small heights).

## Recommendation
**C as primary direction**, borrowing two proven elements: A's emerald selection frame on the preview page, and A's contextual action handling for destructive actions (Hapus separated, red text only). B's segmented density is a good future "Pro" mode, not the default. Motion scores stay low across all three because no prototype motion is implemented yet — to be prototyped in FigCraft before implementation approval if desired.
