# FotoLapor: Owner Refinement III

## Why
Existing Camera/Reports work-preset and Photos selection paths diverge in the configuration UI and handoff even for the same stable design identity. Preset recommendation must be editable during creation without reselecting it. Profile previews can remain read-only. The owner separately observed bottom-center collapse when switching Lapangan to Dua sisi on an actual camera preview; signed outputs and field availability must not be conflated with sample artwork.

## Scope
Use one catalog, existing renderer, shared editable configuration, one creation transaction per confirmed destination, no extra required pages. Preserve selection, title, captions and stage/pair mappings; an uncommitted editor cannot create a draft or pause a report. Polish only the existing 16 watermark styles using primary visual references, preserve privacy and original/signed evidence, and verify the actual JPEG and live preview with the same settings. No DB destructive migration, new template editor, release or public deployment.

## Boundaries
- Inputs: origin and immutable selected photo identifiers/order (if applicable), plus optional defaults. Origin changes destination only, never design/config interpretation.
- Editable state: stable design/family, grid/density/text, work preset defaults with explicit overrides, title/context, selected photos and stages. Preview is read-only with respect to this state.
- Commit: existing repository/history and renderer. Photos attach to a non-camera draft; Camera/Reports may claim capture only after explicit confirmation and expected-session validation. Historical projects and snapshots never take the creation write route.
- Watermark: preset visuals versus identity, privacy and metadata remain distinct. Sample preview is labeled; actual preview never adds sample content. Capture shares resolved style/placement with actual preview.

## Verification
Bind evidence to exact APK and source hashes. Run real camera plus gallery/report entry, PDF and existing regressions on isolated API 24/API 36. No PASS from compilation alone. Record incomplete evidence and physical-device limitations. See tasks.md.