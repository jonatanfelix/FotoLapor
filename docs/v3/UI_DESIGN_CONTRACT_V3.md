# FotoLapor V3 — UI Design Contract

**Status:** Proposed implementation contract derived from the owner-locked V2 reference and V3 requirements. Not owner visual approval.

## Product visual language

- Material 3 native Android; light neutral/white surfaces, emerald primary, navy/dark-slate text, restrained gray borders and semantic success/warning/error colors.
- Keep four primary destinations: Beranda, Proyek, Template, Pengaturan. Avoid a fifth Camera destination; camera is a contextual Report action.
- Maintain a coherent job context: selected Project, Report, pinned template revision and photo count are visible where relevant.
- Do not reuse the same form-looking template thumbnail. Use renderer-generated miniature documents showing each template’s actual sections/photos.
- Use one shared sample wherever template examples appear: **Inspeksi Gudang A**, **Inspeksi Gudang**, **Budi Santoso**, **29 Oktober 2026**, **Gudang A, Palembang**; checks Kebersihan / Keamanan / Kondisi Rak; note “Ada 1 temuan minor untuk ditindaklanjuti.” Footer: `Generated with FotoLapor`.
- Sample content is visibly labeled `DATA CONTOH`; fixture imagery is local, nonpersonal and unchanged.

## Tokens

Exact token values should reuse `docs/UI_DESIGN_CONTRACT.md` unless this V3 spec reveals a concrete conflict. Do not silently introduce a competing palette.

| Token | Rule |
|---|---|
| Primary | Existing FotoLapor emerald token from `docs/UI_DESIGN_CONTRACT.md`; use for primary action, selected tab and progress only. |
| Surface | White / existing neutral surface; avoid large tinted backgrounds. |
| Text primary | Existing navy/dark-slate token; body text must remain legible. |
| Text secondary | Existing secondary text token; never use as sole text for essential action. |
| Spacing | 8dp base rhythm; dense screen may use 4dp subdivisions only where already in the contract. |
| Shape | Existing rounded-card/button values; consistent across library, builder and report screens. |
| Elevation | Low, functional elevation; no floating controls that obscure the document preview. |
| Touch | At least 48dp for primary interactive targets; accessibility actions provided for reorder. |
| Typography | Reuse Material 3 type scale and existing FotoLapor overrides; visual hierarchy: page title > section > field label/body > caption. |

## Component contract

- Top app bar: concise Indonesian title, back/up behavior, no duplicate title inside the screen.
- Bottom navigation: exactly the four locked destinations and retained icon/label pairing.
- Template card: large renderer-backed document thumbnail, name, purpose, structural traits, clear selection/action.
- Primary action: one dominant CTA per screen; secondary actions outlined/text.
- Field: persistent visible label, type-aware input, required marker + accessible semantic, inline validation.
- Builder canvas: dominant document preview; selected block outline is visible and not color-only.
- Property editor: modal bottom sheet; adjusts for IME, is scrollable, preserves draft state.
- Block/field ordering: stable keys and explicit Move up/down controls; optional drag must not be the sole method.
- Feedback: loading, empty, draft, saved, validation error, storage error and revision conflict are distinct states.

## Layout and preview

- Preview page uses the same content geometry and `LayoutPlan` as PDF. Avoid a second independent coordinate system.
- Document preview must be large enough to read at phone width; provide fit-to-width/full-screen, page count, next/previous page.
- Do not pack all builder controls into one screen; use grouped steps and bottom sheets.
- Keep footer area fixed and system-rendered; no user template setting can hide it.
- UI orientation is portrait unless the existing product contract authorizes otherwise; landscape report pages remain supported as document orientation.

## Content and interaction consistency

- User-facing language is Indonesian; internal schema names never leak into UI.
- Use words users understand (Informasi, Pemeriksaan, Dokumentasi Foto), not JSON, token, schema, fieldId, block ID, or `LayoutPlan`.
- Distinguish template design from filling an actual Report.
- Every screen with a selected template shows its name and revision; every camera action names the destination Report.
- Do not show “Tersimpan” until file/repository persistence returns success.

## Validation matrix

Required before owner visual review: API36 screenshot per priority screen at a fixed viewport; small-screen clipping; font scales 100/130/200%; system insets; keyboard; TalkBack labels; no overlaps; live preview mutation; unsaved-change guard; persistence/revision state; document/PDF page comparison. Passing a build or taking a screenshot is insufficient to claim owner visual approval.
