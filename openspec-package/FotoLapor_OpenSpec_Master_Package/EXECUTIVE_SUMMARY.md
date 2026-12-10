# Executive summary

## Recommendation

Keep the native Kotlin/Compose/CameraX/Room/LayoutPlan/PdfDocument foundation. Evolve the current template system instead of importing HyCanvas or pdfme as a second engine. Default to bounded semantic, directly editable templates; retain the existing limited canvas as an optional advanced route. Create four document art directions across eight current built-ins. Camera stays primary: clear destination, shutter, preview watermark settings, category when necessary, report action. Signed evidence pipeline is a first-class product requirement, not an optional photo-share button.

## Most consequential evidence

- Existing source already contains eight built-ins, three Studio presets, template schema, immutable revisions, a freeform canvas, report data codec, source hashes, optional ECDSA PhotoSeal, PDF WorkManager snapshot/recovery, and unique-photo benchmark infrastructure.
- Camera currently computes the source hash during commit, then shows thumbnail. PhotoSeal v1 signs a distributed JPEG only when exported explicitly; it is not a persisted capture-time proof. Watermarked derivatives can be regenerated from current Report settings. Automatic sealing requires capture snapshot, immutable derivative, proof state, trust policy and explicit pending handling.
- Potential defects: palette cache key omits palette identity, canvas mapping excludes canvas placeholders, pointerInput key restarts on geometry changes, snapping may lose small deltas, equal z-order reordering can be a no-op, geometry/footer validation differs. These are source risks, not emulator-confirmed defects.
- Historical tests: 143 PASS / 37 FAIL / 10 SKIP out of 190 per roadmap; not a fresh result. Gate 2 IN_PROGRESS; physical validation deferred. Source Room version is 10, not older v7 cited by historical audit.

## Roadmap

G00 baseline/owner decisions; C01 correctness; C02 camera; C03 evidence; C04 catalog; C05 editor; C06 app navigation; C07 report review/export; final validation. C01 and C02 can run in parallel after baseline if no shared-file conflict. See dependency graph. All tasks unchecked.

The package includes actual baseline and delta specs, designs, task checklists, scenario-linked CSVs, proposed editable design assets and validation evidence. Official validation and runtime readiness are separate. Owner visual sign-off, proof/trust policy and historical decision reconciliation are not inferred from the earlier high-level goal.
