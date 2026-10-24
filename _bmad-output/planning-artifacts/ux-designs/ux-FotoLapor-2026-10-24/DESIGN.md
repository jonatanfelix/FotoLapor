---
name: FotoLapor
description: Visual contract for a native Android field-reporting camera; inherits Material 3 without an unvalidated custom brand palette.
status: draft
created: 2026-10-24
updated: 2026-10-24
sources:
  - ../../prds/prd-FotoLapor-2026-10-24/prd.md
typography:
  screen-title:
    note: Android Material 3 title role; honor system font scaling.
  body:
    note: Android Material 3 body role; honor system font scaling.
  metadata:
    note: Android Material 3 supporting-text role; never reduce below legible platform defaults.
---

# FotoLapor — Design Spine

## Brand & Style

A practical documentation tool, not a social camera or a productivity dashboard. The visual hierarchy gives the active report and its photos priority. Use native Android Material 3 components and platform typography. No custom brand palette, logo asset, or photography treatment was supplied; do not invent one. The in-app visual identity remains intentionally neutral until the owner supplies brand assets.

## Colors

Inherit Material 3 semantic roles from the app theme. Use `primary` for the primary action, `surface`/`surfaceContainer` for report surfaces, and `onSurface`/`onSurfaceVariant` for text. Use semantic error roles for failures. Do not encode category, export status, or permission state by color alone. System dynamic color may be used only through Material 3's standard color scheme; a stable fallback scheme must exist for devices without dynamic color.

## Typography

Use Android Material 3 typography roles (`screen-title`, `body`, and `metadata` tokens above). Preserve user font scaling. Keep photo captions and error messages readable; do not truncate report identity, capture time, or export status when they determine where evidence belongs.

## Layout & Spacing

Use a single-column phone layout with platform-safe insets. Keep the active report context visible on capture and photo-review surfaces. Use Material 3 spacing conventions, a minimum 48dp touch target, and predictable vertical rhythm. A report preview should read as a document page; controls stay outside the page content. On camera surfaces, keep capture controls distinct from system navigation and the active-report indicator.

## Elevation & Depth

Use Material 3 surface elevation only to distinguish transient sheets/dialogs from the current work surface. Do not layer decorative cards over the photo preview or imitate paper shadows that could be mistaken for PDF output.

## Shapes

Inherit Material 3 component shapes. Photo thumbnails use the same shape as their container. Document-page geometry remains rectangular; do not round the page or the mandatory PDF footer into an app-card treatment.

## Components

- **Active report header:** report title and selected template remain identifiable during capture; tapping returns to report details without silently changing the active report.
- **Primary capture action:** Material 3 primary action; disabled only while capture is unavailable; permission denial has an explicit recovery path.
- **Photo item:** thumbnail plus order, category, and caption affordances; orientation is normalized for display, original is not visually replaced by a watermarked file.
- **Template item:** name and short purpose; built-in and custom state is textual, not color-only.
- **Validation/error message:** specific cause and next action (unsupported DOCX feature, unknown token, no space, source unavailable offline, permission denied).
- **Export progress:** visible phase and progress; cancel never deletes a report or original photo.

## Do's and Don'ts

| Do | Don't |
|---|---|
| Inherit native Material 3 controls and semantic colors | Invent a brand palette or logo before assets are supplied |
| Keep active report context visible at capture | Hide whether a capture belongs to a report |
| Show text labels for categories and failures | Rely on color alone for meaning |
| Let system text scaling work without losing actions | Shrink captions or controls to fit more items |
| Keep PDF page, editable controls, and app chrome distinct | Make the PDF footer look like a removable template block |
| Explain unsupported DOCX structures and preserve the source | Claim Word-layout fidelity for untested structures |

## Open Visual Decisions

Brand palette/logo, final light/dark default, and field-user validation of photo-review density remain open. Visual mockups are intentionally omitted in this headless planning run; the documented behavior is the current handoff contract.