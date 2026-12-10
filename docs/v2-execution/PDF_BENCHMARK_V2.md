# V2-G08 — Product PDF Benchmark

**Status: IN PROGRESS / evidence update only. Not a gate pass.** The benchmark evidence below is real API 36 emulator evidence. G08 still depends on unresolved G01; no PDF engine or production quality setting was changed. `todo.txt` (V1) remains untouched and V1 Gate 2 remains `IN_PROGRESS`.

## Scope and environment

- Exact product path: `ReportPreviewCompiler` → shared `LayoutPlan` → `ProductPdfExporter`; this is not the document-engine POC.
- Device: `emulator-5560`, AVD `FotoLapor_API36_Overnight`, API 36. The other emulator was not targeted. No phone, USB/Wireless ADB, or Android MCP was used.
- Reports, Project rows, and images were synthetic and isolated under token `b6f2c88174e842a1a29d8df0530c7e1a`. No personal media or default/user database was used. The original fixture files remained unchanged.
- One fixed manifest seed (`2026102801`); 300 JPEGs, 300 source SHA-256 values, 300 distinct dimension pairs, 139 landscape / 161 portrait, 150 detailed / 150 simple images, and 2,000,000–11,904,000 source pixels per image. The separate decoded-pixel check hashes sampled ARGB pixels and confirms 300/300 unique signatures. Detailed inputs use the attributed CC0 sources; source/license notes are in `app/src/androidTest/assets/realistic/ATTRIBUTION.md`; remaining inputs are procedural panels.
- Existing product options only: Economy 1200 px, Standard 1600 px, High 2400 px maximum long edge. No new JPEG quality, compression default, dependency, PDF engine, or production code was introduced.

## Product-path matrix

All 15 cases use the same seed, template revision/hash, deterministic report/photo ordering, and product exporter. PDF size is binary MiB; PSS is the sampled maximum in MiB (`sampledPssPeakKb / 1024`); Java heap is sampled separately. The raw NDJSON retains exact byte values, output hashes, free-cache bytes before/after, interval, and sample counts.

| Photos | Tier | PDF MiB | Pages | Export ms | Sampled PSS MiB* | Sampled Java heap MiB | Samples | Main-looper ping max ms** |
|---:|---|---:|---:|---:|---:|---:|---:|---:|
| 10 | Economy | 2.1 | 6 | 597 | 145.1 | 12.3 | 3 | 3 |
| 10 | Standard | 3.5 | 6 | 821 | 151.6 | 12.2 | 3 | 5 |
| 10 | High | 6.5 | 6 | 1,386 | 178.3 | 12.2 | 6 | 0 |
| 20 | Economy | 4.9 | 11 | 1,187 | 169.8 | 18.3 | 5 | 2 |
| 20 | Standard | 8.4 | 11 | 1,690 | 184.5 | 18.3 | 7 | 3 |
| 20 | High | 15.2 | 11 | 3,084 | 235.5 | 18.4 | 12 | 3 |
| 50 | Economy | 12.2 | 26 | 2,562 | 203.8 | 35.6 | 10 | 1 |
| 50 | Standard | 20.4 | 26 | 4,122 | 230.4 | 35.6 | 16 | 3 |
| 50 | High | 38.6 | 26 | 7,227 | 345.7 | 35.2 | 27 | 1 |
| 100 | Economy | 25.3 | 51 | 5,145 | 253.9 | 63.1 | 19 | 2 |
| 100 | Standard | 42.8 | 51 | 8,250 | 331.4 | 63.9 | 31 | 4 |
| 100 | High | 80.7 | 51 | 14,744 | 553.2 | 63.7 | 54 | 3 |
| 300 | Economy | 73.5 | 151 | 15,267 | 460.2 | 3.7 | 56 | 4 |
| 300 | Standard | 125.1 | 151 | 31,103 | 721.0 | 4.0 | 110 | 4 |
| 300 | High | 232.2 | 151 | 58,792 | 1,375.8 | 3.9 | 204 | 4 |

\* PSS is a 250 ms requested-interval sample, not a true peak. Java heap is not total process memory. The 300-photo cases have fewer heap bytes than smaller cases; this is not evidence of low total/native memory.

\** The instrumentation's sampled `runOnMainSync` no-op ping is not a full interaction-latency, frame-jank, or UI-responsiveness benchmark.

## Focused Perfetto measurement — 300 High

A single additional 300-High run was recorded because the matrix showed material resource risk; it did not rerun the matrix. A direct-stdin Perfetto configuration probe was validated first. The earlier remote `cat | perfetto` attempt was rejected as an empty config and did not start the PDF test; its diagnostic is retained.

- Focused instrumentation: `ProductPdfUniqueBenchmarkInstrumentedTest#runRequestedPhase`, `phase=run`, `count=300`, `quality=HIGH`, `caseId=300-high-perfetto` → `OK (1 test)`, instrumentation transcript exit 0, 87.808 s total test; exporter row reports 60,714 ms.
- Perfetto: official `linux.process_stats` source, 250 ms polling, 150 s configured duration. Trace has 358 `mem.rss` samples for `com.fotolapor.poc` over about 89.25 s. Trace size 2,196,073 bytes; SHA-256 `2ba0daa891dd88eb1203c40d20fd0b176d6164e3241290c94544b155bd94a65a`.
- Raw `mem.rss` maximum: 1,539,637,248 bytes = 1,503,552 KiB = **1,468.3 MiB RSS**. `mem.rss.anon` maximum: 1,386.3 MiB; file: 85.6 MiB; shared: 9.5 MiB. The same run's exporter sampler recorded **1,407,527 KiB sampled PSS** (about 1,374.5 MiB) and 6,108,192 sampled Java-heap bytes. RSS and PSS are distinct measurements; neither is a true peak.
- Unit handling was checked against Perfetto's official SQL example, which converts counter values to MiB by dividing by 1,048,576. `perfetto-memory-query.txt` is preserved as the initial query whose column alias incorrectly said `_kb`; it is superseded by `perfetto-memory-query-corrected.sql/.txt`. Do not use the initial alias as KiB evidence.
- The official prebuilt Trace Processor v58.2 was downloaded outside the project and its SHA-256 was checked against the official wrapper manifest: `adfa6bad3d72be3ba9b83fa2b17b69fa13b3ab1cad0f42e52b86188bd5f0f997`. It is a local analysis tool, not an app dependency.

## Correctness and visual evidence

For each of the 15 PDF results, the instrumented product-path test asserted:

- persisted photo order exactly equals the shared layout plan's photo IDs, with no duplicate ID;
- generated PDF page count equals the layout plan; every page opens in `PdfRenderer`;
- every page has visible pixels in the mandatory FotoLapor footer region;
- each layout photo resolves to a fixture and is raster-visible with at least 72 of 81 sampled source pixels within the test color tolerance;
- oriented photo aspect ratio differs by less than 2.5%; all source-file hashes remain unchanged.

The 300 Standard PDF was retained at `test-results/v2-g08/product-pdf-benchmark/b6f2c88174e842a1a29d8df0530c7e1a/device-artifacts/pdfs/standard-300.pdf` (131,181,161 bytes; SHA-256 `5597a153a815be17bd90d6602cd313ba3862abe4b6ef2b6bce293c53ddd9a758`). Selected rendered pages were visually inspected; this is a sample, not a manual inspection of all 151 pages. The 15-case automated checks did open/render all pages.

## Share, failure recovery, and related existing product evidence

- The 20-photo API36 offline product save/share flow is `VERIFIED PASS` in `test-results/story-1-10/api36/picker-save-20-photos-20261028-090937/summary.txt`: DocumentsUI saved the PDF, destination SHA matched the verified private PDF, grant release/success gating were exercised, and the actual Android Sharesheet is shown in `screenshots/sharesheet.png`. Instrumentation says `OK (1 test)`; wrapper field `adbProcessExitCode=UNAVAILABLE` is retained as a limitation. The final screenshot is the system chooser, not the app's preceding PDF-ready screen.
- Low-storage retry/source-preservation evidence is `test-results/story-1-11/api36/story111-final-verification.md` and its referenced API36 evidence. Interrupted export/restart/explicit-retry and cancellation/temporary-output behavior are covered by `test-results/story-1-9/api36/story19-final-verification.md`. These are related product-story tests, not new benchmark cases.

The initial 15-case runner summary remains `FAIL` for `300-standard` and `300-high`; preserved instrumentation shows `java.io.SyncFailedException` at test-only `FileDescriptor.sync()` while writing a sampled rendered-page PNG (`validatePdfPages`, not the product export call). Host evidence relocation verified 158 generated benchmark files / 317,432,788 bytes by SHA before removing only the verified C: duplicate; C: free space afterward was 648,089,600 bytes. After this host-space recovery, only the two failed cases were rerun; both passed and the recovered `results.ndjson` contains all 15 cases. The exception did not report a low-level `ENOSPC` code, so host-space pressure is the supported diagnosis, not an asserted syscall error code. The initial failure remains preserved.

The separate 20-photo E2E runner initially built from `%TEMP%` and Gradle correctly failed because it could not find a project. `-WorkingDirectory $projectRoot` was added to the runner; the same required 20-photo save scenario then passed. That is a test-harness correction, not an app-code change.

## Evidence index

- Product matrix, original failed attempt, instrumentation logs, retained PDFs/renders, and manifest: `test-results/v2-g08/product-pdf-benchmark/b6f2c88174e842a1a29d8df0530c7e1a/`.
- Recovered canonical matrix JSONL / unique fixture inputs: `F:\Fotolapor-overnight-storage-recovery-b6f2c88174e842a1a29d8df0530c7e1a\device-artifacts-after-host-space-recovery\{results.ndjson,fixture-manifest.json,pdfs/,renders/}`. `test-results` evidence is stored on F: via the verified junction recorded in `test-results/v2-g08/storage-relocation-verification.json`.
- Pixel-content uniqueness check: `test-results/v2-g08/pixel-content-validation-b6f2c88174e842a1a29d8df0530c7e1a/` (`OK (1 test)`; 300 signatures).
- Perfetto trace, config, start/stop, focused run, raw/corrected SQL, and corrected metrics: `test-results/v2-g08/perfetto-300-high-b6f2c88174e842a1a29d8df0530c7e1a/`.
- 20-photo offline save/share, low-storage retry, interrupted export/retry references: Story 1.10 and Story 1.11 paths above; Story 1.9 path above.

## Decision and open criteria

**Keep the existing PDF engine and all current quality defaults for now.** The tier matrix records a clear size/time/resource trade-off; it does not prove that a new encoder is safe or that a quality change is acceptable. No compression change was made. The 300-High result (232.2 MiB output and sampled RSS 1,468.3 MiB) is a significant risk signal for lower-memory devices; the emulator result is not a device-independent limit or device-performance guarantee.

V2-08-07/08 are still open: no separate JPEG 82/88/92 export-only candidate, before/after compression comparison, or associated visual-quality acceptance was run. This remains behind unresolved G01 and must not be converted into a product default change. No formal numeric performance budget is owner-approved. V2-G08 remains `IN PROGRESS`; no V2 gate or V1 Gate 2 is promoted by this report.