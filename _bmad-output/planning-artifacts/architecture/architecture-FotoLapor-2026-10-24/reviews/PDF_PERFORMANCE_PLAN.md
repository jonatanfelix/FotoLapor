# FotoLapor — PDF Performance and Image Quality Plan

**Status: evidence-based proposal only. No PDF engine, photo, quality setting, dependency or application code was changed.**

## 1. Current verified implementation

- Product export is off the main thread and decodes each Report photo separately through `PhotoRepository.exportBitmapForPdf`; `PdfExport.kt` draws and recycles each photo bitmap before moving to the next photo (`ProductPdfExport.kt:108–183`; `PdfExport.kt:130–155`; `PhotoRepository.kt:880–901`).
- The photo decoder is sampled and uses `RGB_565`; maximum decoded long edge is bounded to 2,400 px. Orientation correction can briefly hold the source and transformed bitmap (`PhotoRepository.kt:1029–1053`). Original file hashes are verified before decode and original files are not overwritten.
- `PdfImageQuality` has Economy 1,200, Standard 1,600 (default), and High 2,400 px maximum long edge. These are decode-resolution choices, not an explicit JPEG-quality setting (`PdfImageQuality.kt:3–31`). `DERIVATIVE_JPEG_QUALITY=88` belongs to the separate watermark derivative path, not the PDF profile (`PhotoRepository.kt:51–55,1000–1016`).
- Template-image PDF cache is separately bounded to 32,000,000 decode pixels per export (`TemplateImageRenderer.kt:17–21`). Its actual peak contribution must be measured with the selected template.
- The current exporter finishes each page, then writes the whole `PdfDocument` to a temporary file, validates page count with `PdfRenderer`, and renames the verified output (`PdfExport.kt:62–117`). Android’s `PdfDocument` API supports a single active drawing page, is not thread-safe, and writes the document after pages are finished. It does **not** promise constant total-document memory. This is not proof that its native buffer caused the observed PSS.

## 2. Existing measurements — not comparable baselines

| Evidence | 300-row result | Fixture/method | What it proves / does not prove |
|---|---|---|---|
| Product Story 1.9 | 65,300 ms; 151 pages; 310,543,877 bytes (310.5 MB decimal / 296.1 MiB); max sampled app PSS 708,778 KiB (692.2 MiB); instrumented Java heap sample 4,876,304 bytes; handler ping 35 ms. | Product path; four bundled CC0 portrait/landscape JPEGs reused round-robin. Not 300 unique images. | Real resource-risk characterization, not a universal-device failure, unique-photo benchmark, continuous peak or numeric PASS. Source: `test-results/story-1-9/api36/story19-final-verification.md:18–29`. |
| Separate Gate 2 stress | 4,066 ms; 114 pages; 2,037,803 bytes; instrumentation sampled PSS 279,053 KiB; host 36-sample maximum 280,871 KiB (274.3 MiB), RSS 404,740 KiB, Java Heap 11,104 KiB. | `Gate2InstrumentedTest#exportsStressMatrixTenFiftyHundredAndThreeHundredPhotosOffline`; synthetic fixture, 36 variable-interval host samples. Current evidence does not establish that this is the same product renderer or that images are all unique. | Valid sampled characterization for that test only; not directly comparable to Story 1.9. Source: `test-results/gate-2/continuous-pss-gate2-run/benchmark.md:1–35`. |

The output-size and PSS difference has **no verified root cause**. Repeated embedded images, renderer/test-path differences, image encoding, page count, fixture complexity or measurement method are hypotheses only. Do not deduplicate images, switch engines or change compression based on the difference alone.

## 3. Provisional engineering budgets — not owner-approved product NFRs

These are proposed API36 test guardrails; they are not a claim of measured performance and do not create a user quota.

1. **One-photo raster working set: ≤48 MiB.** At the current 2,400×2,400 edge ceiling, two simultaneous ARGB_8888 bitmaps would require about 46.1 MB decimal / 43.9 MiB; 48 MiB is a conservative rounded cap for source plus orientation transform. The current decoder requests RGB_565, but transformed allocation/configuration and allocator overhead must be measured. Excludes separately bounded template images and the native PDF document buffer.
2. **Sampled process PSS: ≤512 MiB for a 300-unique-photo Standard export on the named API36 AVD.** This is a provisional stop/diagnostic threshold chosen below the historical 692 MiB sample; it is not a device-independent guarantee. A sampled maximum is not a continuous peak. Record sampling interval and pair host sampling with an Android Studio/Perfetto memory trace if available.
3. **PDF bytes:** no absolute product cap; user requirements allow unlimited local exports subject to physical storage. Record bytes and bytes/photo. Low storage must fail safely without changing source photos or publishing a partial final PDF.
4. **Duration:** record export duration and page count; do not invent a target before a same-path unique-photo baseline exists. A future numeric responsiveness target requires owner approval.

## 4. Reproducible unique-photo benchmark

Run only after the implementation gate is approved. Use the API36 emulator and the current production `ProductPdfExporter` path; do not substitute the separate POC renderer.

### Fixture

- Generate 300 deterministic, non-personal JPEG photos with unique pixel content and SHA-256 hashes; mix portrait/landscape, high-detail and smooth regions, and representative 2–12 MP source dimensions.
- Use distinct file bytes and pixel hashes; assert 300 unique source digests before import. Do not reuse a four-photo round-robin fixture.
- Keep fixture generation outside Git and include the generator/seed/hash manifest with evidence. Verify all original hashes before/after export.
- Execute 10, 50, 100 and 300 unique-photo reports with fixed metadata/template/order and the same API36 AVD profile.

### Measurements and output checks

- Record build commit/source state, Android API/AVD, input hashes/dimensions/orientation, quality profile, warm/cold cache, available storage, export duration, page count, PDF bytes, sampled PSS/RSS/Java heap and actual sample intervals, and main-thread responsiveness.
- Verify every input Photo ID occurs exactly once in saved order; open every PDF page via `PdfRenderer`; verify fixed footer on every page; verify source hashes unchanged.
- Raster-inspect first, content-heavy middle, page-transition and last pages for crop/orientation, missing/distorted images, footer collision and pagination. Preserve every failure artifact.
- Report sampling as a sampled maximum, never as an absolute instantaneous peak. No test should reclaim user files; use isolated emulator app data and test fixtures only.

## 5. Compression experiment — isolated candidate only

1. First capture the current-engine baseline on the unique fixture at Economy/Standard/High. Do not change any UI setting or engine during baseline.
2. If output remains excessive, compare one export-only sampled JPEG derivative per photo at the same Standard 1,600 px ceiling; candidate quality hints may be 82, 88 and 92. These are experiment values, not selected product defaults. Android documents `Bitmap.compress` quality as a format-dependent 0–100 hint and warns that it may take seconds; run it off-main.
3. Process sequentially; never hold 300 encoded or decoded images in memory. Use private temporary derivatives, delete them only after a successful/cancelled export state is resolved, and never overwrite original bytes/EXIF/source files.
4. Accept a compression candidate for further review only if the same unique fixture shows at least 30% fewer output bytes than the current Standard baseline, every page remains readable with no visible quality/layout defect, original hashes match, PDF validation passes, and measured PSS/duration are reported. This is a proposed experiment decision rule, not a product requirement or current result.
5. Reject a candidate if it changes crop/orientation, watermark placement, photo order, footer, page count unexpectedly, introduces a partial success, or worsens the 512 MiB provisional PSS guardrail. Do not silently lower quality to meet storage limits.

## 6. Engine and Gate decision

- **Keep Android `PdfDocument`, `LayoutPlan`, sequential photo decode/recycle, current footer, `PdfRenderer` validation and atomic finalization.** There is no evidence supporting an engine replacement.
- No explicit PDF JPEG quality currently exists. Do not relabel watermark derivative quality 88 as PDF quality.
- A unique-photo benchmark is the next evidence action before any optimization. If it confirms a product-path memory/size defect, test a single compression candidate in isolation; rearchitecture requires a separate evidence-backed decision.
- Gate 2 remains `IN_PROGRESS`. The prior 300-row benchmarks do not satisfy a unique-photo or device-independent performance guarantee. No PDF benchmark was run for this decision package.

## References

- `app/src/main/java/com/fotolapor/poc/pdf/PdfExport.kt:62–117,130–171`
- `app/src/main/java/com/fotolapor/poc/report/ProductPdfExport.kt:108–183`
- `app/src/main/java/com/fotolapor/poc/report/PdfImageQuality.kt:3–31`
- `app/src/main/java/com/fotolapor/poc/report/data/PhotoRepository.kt:51–55,880–901,1029–1053`
- `app/src/main/java/com/fotolapor/poc/TemplateImageRenderer.kt:17–21`
- [Android `PdfDocument`](https://developer.android.com/reference/android/graphics/pdf/PdfDocument)
- [Android `Bitmap.compress`](https://developer.android.com/reference/android/graphics/Bitmap)
