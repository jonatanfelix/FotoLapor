# Single report entry contract and watermark guard

## Creation flow slot
```mermaid
flowchart TD
    C[Kamera: Foto untuk laporan] --> G[Shared Report Creation Gateway]
    F[Foto: retain selected photo IDs in order] --> G
    R[Laporan: Buat laporan baru] --> G
    G --> D[Same work defaults and stable design catalog]
    D --> E[Same editable grid, density, text and preview]
    E --> G
    G -->|Cancel| N[No committed draft; camera session unchanged]
    G -->|Confirm| T[One validated repository commit]
    T -->|Kamera or Laporan| A[Activate intended capture session]
    T -->|Foto| I[Attach selections in order; preserve current camera slot]
    A --> P[Existing report renderer and export rules]
    I --> P
```

This is the acceptance contract. Stable design ID plus resolved settings, not the thumbnail label, is the cross-entry parity key. Work preset recommendations are starting values; title, selection and compatible edits belong to the in-progress report. The report review and history surfaces are not alternate creation paths. The user may start without a specialized work preset.

## Visual research applied to existing styles
- [Timemark edit workflow](https://help.timemark.com/en/app/photo-template/edit-template/) and [template switching](https://help.timemark.com/en/app/photo-template/switch-template/): mode switch does not need to erase profile content or independently meaningful visibility choices.
- [Timestamp Camera by Bian Di](https://play.google.com/store/apps/details?id=com.jeyluta.timestampcamerafree): separate type, position, opacity and edge margins instead of one opaque universal plate.
- [GPS Map Camera stamp gallery](https://gpsmapcamera.com/stamps): group time/date separately from optional notes and location; use a strong primary line instead of giving everything equal weight.
- [Solocator logo overlay guide](https://solocator.com/article/how-to-add-a-company-logo-overlay-android/): evaluate the logo at its real size and in the actual photo orientation.
- [CompanyCam stamp guidance](https://help.companycam.com/en/articles/7045817-adding-date-time-and-gps-coordinate-stamps-to-photos): optional fields and new capture behavior should not rewrite existing photos.
- [W3C G18](https://www.w3.org/WAI/WCAG22/Techniques/general/G18): measure readable contrast on both white and black; use localized shading/halo when needed rather than expanding a plate over the subject.
- [CameraX configuration](https://developer.android.com/media/camera/camerax/configuration): when comparing preview and JPEG, account for crop, rotation/EXIF and normalization; do not compare screen coordinates as if they were JPEG coordinates.

The references are vendor docs/examples; competitor apps were not installed or benchmarked. Do not copy competitor labels/assets or add styles. Existing identities should stay recognizable. On Dua sisi, identity belongs to one column and available capture metadata to the other; a missing column can be omitted without redistributing the remaining column to an unintended anchor. Example values appear only in labeled examples, never in an actual camera render or signed photo.