# V2-G04 Prototype and Runtime Evidence

**Status:** Isolated prototype checks PASS on API 36; G04 remains IN PROGRESS.  
**Scope:** Test-only Compose prototype and synthetic sample output. Not a production builder, not an owner-approved visual design, and not a Gate PASS.

## Implementation boundary

- Prototype code: `app/src/androidTest/java/com/fotolapor/poc/report/G04TemplatePrototype.kt` and `G04TemplatePrototypeInstrumentedTest.kt`.
- Uses existing `LayoutPlanner`, `LayoutPlan`, `TemplatePagePreviewRenderer`, `PdfExportEngine`, and `PdfRenderer`.
- The editor state is in-memory. It edits a bounded title/text property and moves named blocks up/down; a single page is previewed at a time with `1 / N` and previous/next controls.
- The preview-node uses generated layout geometry and placeholder photos (`previewImages = emptyMap()`). PDF generation uses distinct synthetic PNGs. No Room, saved template revision, existing report, product navigation, production source, dependency, PDF contract, or DB was changed.
- This **test-only** prototype demonstrates the V2-04-08 sequence for the Sales sample: catalog selection, sample preview, block selection/property edits, live plan/page update, Move Up and Move Down, and a local test artifact. Other designs are preview-only. Saving writes a text file in the instrumentation app's external-files area; this is not Room, a product template revision, reusable product persistence, or a production editor.

## Executed API 36 verification

Device: selected `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API 36. No physical device or USB/Wireless ADB was accessed.

| Action | Exact command | Result / evidence |
|---|---|---|
| Build test APK | `gradlew.bat :app:assembleDebugAndroidTest --no-daemon --console=plain` | `BUILD SUCCESSFUL` in 15 s; `test-results/v2-g04/template-prototype-api36/build-ui-fix2.log` |
| Install update | `adb -s emulator-5560 install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk` | `Success`; `.../install-test-ui-fix2.log` |
| Live edit/reorder | `adb -s emulator-5560 shell am instrument -w -e class com.fotolapor.poc.report.G04TemplatePrototypeInstrumentedTest#boundedBlockEditAndMoveUpdateTheRenderedLayoutPlanImmediately com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` | `OK (1 test)`, 4.387 s; `.../instrumentation-ui-fix2.log`. Verifies page 1/N navigation, title edit changes rendered pixels and plan text, actual Move Up action changes block order and rendered pixels. |
| Four sample exports | `adb -s emulator-5560 shell am instrument -w -e class com.fotolapor.poc.report.G04TemplatePrototypeInstrumentedTest#fourDesignsProduceOnePageAndTwentyPhotoEngineBackedPdfSamples com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` | `OK (1 test)`, 3.792 s; `.../instrumentation-generator-fix2.log`. Verifies four distinct sample IDs, 8 readable nonempty PDFs, compact one-page output, automatic multi-page 20-photo output, unique source/photo IDs, plan/PDF page-count agreement, and footer-region ink for every page. |
| Small-screen full flow | `adb -s emulator-5560 shell am instrument -w -r -e class com.fotolapor.poc.report.G04TemplatePrototypeInstrumentedTest#selectedDesignCanBePreviewedEditedReorderedAndSavedLocally com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner` | `OK (1 test)`, 6.245 s at 480×854; verifies catalog→Sales sample→preview→title/follow-up edits→rendered plan/order→Move Up/Down controls→local test artifact. Build/install/run logs and screenshots are under `test-results/v2-g04/template-prototype-api36/`. |

Actual visual outputs:
- PDFs and all rendered pages: `test-results/v2-g04/template-prototype-api36/final-output/`.
- Preview captures: `.../ui-fix2-latest/live-edit-before.png`, `live-edit-after.png`, `live-edit-reordered.png`.
- Failure history: `.../instrumentation-ui-fix1.log` showed the expected order assertion fail because the test had not clicked the Move Up control. The test was corrected to perform the real UI action; the final focused test passes. This was a test-sequence omission, not evidence of a production defect.
- Prior compact-layout failure evidence remains in `instrumentation-fix2.log`; fixture-only compact composition was adjusted to keep the one-page scenario within the sample, without changing production layout/export code.
## Small-viewport interaction evidence and limits

- The test ran on explicit API36 `emulator-5560` at 480×854; it restored the emulator to 720×1280 afterward. `design-catalog.png` shows four selectable design examples; `sample-preview.png` shows the selected Sales page with `DATA CONTOH` and the fixed FotoLapor footer. The flow captured before/after title edits, block reordering, and an editor viewport.
- The test used a unique timestamp in the edited values, asserted both move directions and the final order, then read back the saved test artifact. The file is only a text artifact from the test harness; no user template or product persistence was involved.
- The editor is vertically scrollable: the property controls and page preview are not simultaneously visible at the tested viewport. `after-block-reorder-screen.png` is captured while scrolled to the property editor; `after-block-reorder.png` is a Canvas capture and is visually partial. These do not establish full-page visual parity after reorder.
- Two diagnostic failures are preserved: `instrumentation-flow-diagnostic.log` exposed that wrapped `LayoutElement.Text` content is split into adjacent fragments; `instrumentation-flow-480x854-final2.log` exposed that the report title also occurs in header metadata before the body title. The final assertions join the wrapped text and compare the exact body title element; no product assertion or acceptance criterion was weakened.


## Requirement status

- V2-04-01: existing preview route and bypasses traced; see `G04_TEMPLATE_PREVIEW_AUDIT.md`.
- V2-04-02..04: four structurally distinct synthetic designs and 20 unique generated images; see `G04_SAMPLE_DESIGN.md` and `final-output/`.
- V2-04-05..06: named initial design tokens and sample-output coverage are recorded in `PDF_VISUAL_BASELINE.md`; final font/color/spacing remain owner decisions. AC has an orphaned signature line on its final multi-page page; Construction 4-up thumbnails are small.
- V2-04-07: isolated bounded live-preview prototype built and focused test passed.
- V2-04-08: **VERIFIED for the isolated Sales-only test prototype at 480×854**, not the production app. The full interaction test passed and saved/reads the local test artifact; the limits above apply.
- V2-04-09: single-page preview and 1/N next/previous behavior passed.
- V2-04-10: **OWNER DECISION PENDING**; no baseline design selected or approved.
- V2-04-11: five-lens structured review is in `COUNCIL_G04.md`; it is one orchestrator’s review, not five independent agents.

G04 remains `IN PROGRESS`: the owner-selection criterion is still open. V2-04-08 is demonstrated only by an isolated test prototype, not a production Builder. Do not start dependent G05/G06 product implementation, do not label PDFs professional, and do not change V1 Gate 2 (`IN_PROGRESS`).

## Subsequent synthetic variant — API36

The previous output and findings remain preserved. A test-only variant moves the AC signature ahead of the photo sections and uses a two-column construction grid for 20 photos, retaining the four-column compact comparison. Focused tests and the eight-PDF generator each returned `OK (1 test)` on `emulator-5560`. The earlier AC text-only final page became a seven-page sample ending with photos; selected construction pages show larger frames. Logs, original failed assertions and final PDF/page renders: `test-results/v2-g04/sample-layout-refinement-20261028-095749/`.

This is a sample-specific change, not a fix to production pagination or a universal guarantee; only selected pages received visual inspection. Owner visual approval, product integration and preview/photo pixel parity remain open. G04 stays IN PROGRESS.