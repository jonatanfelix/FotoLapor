# Smart Visual Editor — bounded by default

## Decision

Preserve existing semantic blocks and fixed canvas support. A user edits the visible report sample, not an opaque list of technical controls. Default use template; only Edit opens design. Three underlying approaches were compared in research: property-guided, structured blocks, freeform; combine first two in one default interface. Existing limited canvas advanced route remains reachable, but new rotation/grouping/arbitrary transforms/repeatable freeform pages are deferred unless D02 explicitly expands scope. This reconciles the roadmap's deferred full canvas and tracked current code.

## Modes / behavior

- **Template Design:** creates/duplicates reusable definition; sample values labeled, never save actual report values into template. Tap a sample region to select stable block ID; context sheet shows appropriate controls. Title text/style, logo replace/position/size, theme palette, metadata show/hide/reorder, photo layout/fit/caption, add supported named dynamic field, page management; optional advanced property/spacing controls. Add/Remove/Move are explicit commands. Footer locked branding; no deleting required content silently. Save validates; new revision only if changed; Free slot check applies identity not revision. Unsupported controls disabled with explanation. Use default existing supported field types, no placeholder syntax.
- **Report Fill:** data values, photo captions/order/pair/category, crop and notes; no template structural changes. Required field UI consistent with approved validation stage. Preview uses pinned template. Changing template on existing report remains decision D08; no silent remap or new revision use.
- **Sample preview:** read-only, real engine + dummy data, selectable only in design mode; no accidental gestures mutate model. Report preview read-only layout except explicit report data actions.

## State and commands

Proposed single session state around existing ViewModel: template identity + expected contentRevision + current immutable draft + selected block/element ID + undo/redo history + durable draft revision + errors. Keep history bounded by operation count/size, existing 20-step behavior at least; don't store full-resolution images in every undo state. Commands add/remove/reorder/change style/change field/resize/move, each with before/after or reversible patch. Gesture start captures original document coordinates; accumulate raw delta, apply snap to display/result, commit one command on release. Stable pointerInput key independent of changing object list; current model accessed with updated state; pinch viewport transform separate from document. Ordered layer list or normalized z indices; hit test topmost; equal z deterministic; decorative overlap allowed. Canvas dialog edits must be durable when acknowledged, apply/discard clearly, not silently lose state. `TemplateDraftFile` atomic persistence, coalesce writes but acknowledge only durable checkpoint; recover on process death and detect stale revision. Validation shared with C01.

## Source impact and tasks

`report/TemplateSelectionFlow.kt`, `CustomTemplateScreens.kt`, `CustomTemplateDraftPreview.kt`, `CanvasEditorScreen.kt`, `TemplateDraftFile.kt`, `ReportHomeViewModel.kt`, `template/CustomTemplateDocumentFactory.kt`, `TemplateDocumentStore.kt`, `docx/CanvasPage.kt`. Refactor into smaller logical components (session, commands, gestures, selection/validation, composables) without mandatory Gradle module splitting. R21–R25 define behavior. Existing tests CanvasEditorRenderTest, CanvasTemplateUiTest, CanvasPdfExportTest, TemplateDraftFileTest, TemplateLibraryInstrumentedTest, TemplateDocumentStoreTest, QuickTemplateBuilderLogoInstrumentedTest and ReportDynamicFieldsInstrumentedTest; add accurate delta movement and read-only tests. Test app process death while dialog open; verify undo exact model; verify existing custom template and reports after upgrade.

## Priority

Must: selection, simple title/logo/theme/photo layout, field name picker, preview, save/undo/draft, mode separation, existing supported functionality. Should: visual reorder/duplicate, accessibility controls, simple page and metadata toggles. Advanced only: supported freeform position/size/layer, precise controls. Out of scope: full Canva, arbitrary SVG paths, animation, grouping/rotation additions, DOCX fidelity. Owner may expand separately after core usability evidence.
