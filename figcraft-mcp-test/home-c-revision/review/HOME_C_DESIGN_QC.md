# HOME_C — Design QC (actual results)

Status: **AWAITING_OWNER_REVIEW — VISUAL_SYSTEM_V2**. Evidence is FigCraft renders, not Android screenshots.

## Q1 — Data consistency

Automated text readback (`review/qc-raw-v3.json`): **9/9 checks pass** across six frames.

- NO_PROJECT: no project name, no report, no Draft/active context, no camera.
- EMPTY: `Gudang A`, `Palembang · Belum ada laporan`, CTAs present, no Draft/active/list.
- ACTIVE_SINGLE: header `1 laporan`, only `Inspeksi Gudang A`, separate `Tanggal 29 Okt 2026` and `Petugas Budi Santoso`, camera target to same report, no other report rows.
- MULTIPLE: header `3 laporan · 1 konteks aktif`, active strip, exactly two other rows, no `1 aktif · 2 draft`, Draft label on all three report presentations.
- ACTIVE_360: 360×800 baseline with the same single-report fixture.

## Q2 — Visual geometry

Automated bounds check (`review/qc-raw-v3.json`): **0 out-of-frame nodes** in all six frames. Manual render inspection: no button cut off, nav inside frame, cards aligned, no text visibly overflowing at baseline.

Touch-target readback (`qc-raw-v3.json`): primary/secondary buttons 48 high, `Aktifkan` 72×48, report rows 58, nav 86. **No interactive control below 48.**

NOT_EXECUTED: pixel-level text bbox overflow detection; Android system inset behavior.

## Q3 — Content hierarchy

- Project identity is first (eyebrow + Gudang A + location line).
- Active report is the only accent card (left emerald rule, DRAFT chip, title > metadata).
- Primary CTA (emerald) is visually dominant over secondary contextual camera.
- Other reports are plain rows with secondary `Aktifkan`, visually below active workspace.
- Draft and active context are separate: DRAFT chip + “LAPORAN AKTIF” heading; MULTIPLE header says “konteks aktif”.

Subjective weakness: large whitespace in ACTIVE/EMPTY below content. The sticky footer CTA is intentional; scroll behavior must be confirmed in Android.

## Q4 — Responsive, typography, styles

- `HOME_C_ACTIVE_360` (frame 606): 360×800; no clipping in FigCraft geometry check.
- `HOME_C_STRESS_LONG_TEXT` (frame 564): long project name and two-line report title wrap without clipping at baseline.
- Type scale V2: body 12, metadata/caption 11, buttons 12, compact button 11, status 10.5, nav 10.5, section 10.5, screen title 22, report title 18. No 7–9 px body copy.
- Native styles: **17** (7 paint + 10 text). Readback: `review/style-readback.json`; 125 text nodes and 237 paint slots applied in the final pass.
- Font scaling 200%: **NOT_EXECUTED**. No pass claimed.
- Dynamic many-report list beyond 3: not tested.
- Status: `DESIGN_REVIEW_ONLY`.

## Q5 — Evidence integrity

- Distinct renders with SHA-256 in `review/SHA256_MANIFEST.json`.
- `renders/HOME_C_COMPARISON.png` is a composite of four actual renders.
- `renders/HOME_C_ACTIVE_SINGLE_BEFORE_AFTER.png` is built from a backup-source render and a revised render.
- FigCraft window evidence: `renders/figcraft-window.png`.
- No Android screenshots are claimed.

## Acceptance criteria

| AC | Status | Evidence |
|---|---|---|
| AC01 frames | PASS | 321, 352, 469, 535; stress 564; 360 variant 606 |
| AC02 consistent data | PASS | Q1 9/9 |
| AC03 targeted edit, not rebuild | PASS | frame IDs kept; changelog |
| AC04 editable nodes/styles | PASS | native FigCraft tree + 17 styles |
| AC05 hierarchy | PASS | render + hierarchy notes |
| AC06 camera target explicit | PASS | ACTIVE target text; MULTIPLE strip target |
| AC07 Draft vs active separated | PASS | Q1 MULTIPLE checks |
| AC08 action docs | PASS | `HOME_C_ACTION_MATRIX.md` |
| AC09 no clipping/overlap | PASS (baseline) | geometry 0; visual check |
| AC10 save/reopen | PASS | `open_file` dirty:false |
| AC11 renders actual | PASS | render hashes |
| AC12 no Kotlin/DB/PDF change | PASS | no source edits |
| AC13 touch targets | PASS | QC readback; no interactive <48 |
| AC14 phone-width baseline | PASS (design) | 360 frame geometry 0 |
| AC15 Android 200% font scale | NOT_EXECUTED | no claim |

Open defects: none blocking baseline review. Unverified: Android font scaling, dynamic many-report list, real insets, keyboard behavior, and exact report-tap vs activate semantics.
