# ADR-001: DOCX Import Strategy

- **Status:** Approved for the documented bounded MVP profile; representative-template validation and broader security coverage remain open
- **Date:** 2026-10-24
- **Scope:** DOCX template import into FotoLapor's internal report model
- **Owners:** Product/Architecture; the owner delegated autonomous technical approval. Changes to the declared profile remain explicit decisions.

## Context

At decision time (2026-10-24), the workstation lacked JDK/Gradle/Android SDK/ADB/emulator. As of 2026-11-06 the API36 toolchain is operational and a bounded importer/PDF experiment has run; the experiment is evidence for this documented subset, not a final production compatibility claim.

A broad Java library can increase APK/dependency size, runtime memory, and compatibility risk, yet may still fail to preserve Word layout. A static template or positional PDF does not satisfy the editable DOCX requirement.

## Decision (Provisional)

For the POC, use a **bounded OOXML importer** that parses a documented subset and converts it into FotoLapor's schema-versioned internal block model. The internal layout/pagination engine, not Word, places repeated photos. The 20-photo API36 experiment passed for the BMAD fixture. Runtime probes now show poi-tl1.12.2/POI5.4.1 can insert 20 generated images into a simple table on API33, but it supplies no PDF renderer and does not test BMAD-template fidelity; docx4j17.3.4 reached Android XSL-FO then failed at Xalan `ExtensionsTable`; POI6.0.0 failed D8. No candidate runtime/library is selected or integrated. Keep the bounded profile provisional pending full transitive-license audit and representative-template validation; see `docs/setup/COMPATIBILITY-MATRIX.md`.

This decision authorizes an experiment, not a release claim or a silent requirement reduction.

## Alternatives Considered

| Alternative | Benefit | Cost / risk | Current decision |
|---|---|---|---|
| Apache POI / XWPF | Mature OOXML tooling; Apache-2.0 | Full/lite schema JARs are about 16/6 MB before transitive APK size; current POI requires Java 17; XWPF coverage described as still in development; Android and repeat-pagination behavior untested | Do not select before same-emulator compatibility and size test |
| poi-tl | High-level Word-template loops, images, and table features documented; Apache-2.0 | Built on POI; inherits dependency/Android uncertainty; template manipulation is not Word/PDF rendering | Candidate only if its repeat semantics materially reduce code and it builds/tests on emulator |
| docx4j | Rich OOXML/JAXB manipulation and OpenDoPE repeat concepts; Apache-2.0 | Java/JAXB and transitive footprint; current Android compatibility and offline PDF path not established | Defer; evaluate only if bounded parser misses required structures and emulator evidence justifies it |
| Bounded OOXML → internal blocks | Minimal third-party DOCX dependency; precise allowlist, security caps, deterministic layout | High custom parser/security maintenance; intentionally limited Word fidelity; requires comprehensive fixtures | POC recommendation; production decision after Gate 2 evidence |
| Internal JSON blocks only | Smallest, most deterministic engine; ideal canonical model | Cannot import editable Word templates by itself | Use as canonical target, never as a hidden replacement for DOCX |
| Positional PDF template | Fixed page coordinates can preserve a supplied PDF's geometry | Not an editable Word source; placeholder editing/user workflow is different | Not a substitute; revisit only with explicit product approval |

## Consequences

### Positive

- Built-in templates and DOCX templates share one schema and layout engine.
- Security boundaries are explicit and no full Word-renderer fidelity is implied.
- The app can remain offline and avoid cloud conversion services.
- Unsupported package parts can be rejected before persistence.

### Negative / Risk

- The parser must handle relationship resolution, text-run splitting, XML limits, package abuse, and Word-version variation.
- The user may need to simplify an existing Word document.
- Layout will be semantically similar, not pixel-identical; fonts and page breaks may differ from Word.
- Historical proposal-time gap: no APK delta, importer timing, PDF, or emulator evidence existed at proposal time. The recorded API36 experiments now retain a 20-photo DOCX/PDF, rendered pages, screenshots, build/test logs, and 10/50/100/300 AVD characterizations; see `DOCX-COMPATIBILITY.md` and `test-results/gate-2/benchmark-20261024.md`. These runs do not measure continuous peak/app-only memory, candidate-library runtime, or broad Word fidelity.

## Revisit Conditions

Return to alternatives if the bounded parser cannot pass the POC's 20 mixed-orientation photos, simple table/logo/header, known placeholders, pagination, offline PDF, or invalid-file security cases; or if actual user templates require unsupported Word structures. If every candidate fails, report the evidence and request a product decision. Do not silently replace DOCX with static templates or PDF positional layout.

## Evidence Links

- [Microsoft Open XML SDK overview](https://learn.microsoft.com/en-us/office/open-xml/about-the-open-xml-sdk)
- [Apache POI components](https://poi.apache.org/components) · [FAQ](https://poi.apache.org/help/faq.html) · [license](https://poi.apache.org/legal.html)
- [poi-tl upstream](https://github.com/Sayi/poi-tl)
- [docx4j upstream](https://github.com/plutext/docx4j) · [downloads](https://www.docx4java.org/docx4j/)
- [FotoLapor compatibility subset](DOCX-COMPATIBILITY.md)

## Historical Evidence Update — 2026-11-06 (superseded by host-clock final run)

- `DocxImporter` read the sample DOCX offline on API36; metadata, simple tables/header logo, and 20 synthetic photos resolved into a schema-versioned model and 8-page PDF. `PdfRenderer` opened the PDF and manual review checked all footers/no visible overlap.
- The bounded parser → internal blocks → `PdfDocument` remains the provisional Gate 2 baseline, not a claim of general Word compatibility. Candidate Android builds are recorded in [`COMPATIBILITY-MATRIX.md`](../../../../docs/setup/COMPATIBILITY-MATRIX.md): POI6.0.0 has a D8 nest-host failure at minSdk26; poi-tl1.12.2 + POI5.4.1 builds at minSdk26 with temporary license merges (23,038,987-byte APK); docx4j17.3.4 builds at minSdk26 after notice/metadata merges (31,291,520-byte APK). Neither candidate APK was run; no candidate runtime/RAM/template-fidelity result exists.
- API36 tests cover DTD, malformed packages/XML, external/traversal relationships, unknown placeholders, XML caps, high ZIP expansion ratio, corrupt PNG IDAT, exact/over-limit image dimensions/pixels, and a valid ZIP64 package that returns `UNSUPPORTED_ELEMENT`. The first ZIP64 assertion reproduced the incorrect `PACKAGE_CORRUPT` classification; the red/green evidence is saved. Persistence rollback and the broader load/failure matrix remain untested.
- At that historical update, the 2026-11-06 run was the latest evidence. The final host-clock run is now `test-results/gate-2/avd-20261024-final-confirmed/`; see the latest [compatibility evidence](DOCX-COMPATIBILITY.md) and [test status](TEST-STRATEGY.md). Gate 1 remains approved with conditions; formal Gate 2 remains in progress.

## Previous Evidence Update — final host-clock run 2026-10-24

- The bounded importer read the BMAD sample offline and mapped 20 mixed synthetic photos into a 9-page, 154,876-byte PDF. Import took 25 ms; export took 153 ms. `PdfRenderer`, exact-phrase footer assertion, and manual review covered all pages. Source hashes remained unchanged.
- The final API36 run passed 29 JVM unit tests and 9/9 instrumentation tests. Invalid/corrupt package, ZIP64, and image-boundary cases were exercised; broader package abuse and persistence rollback remain open.
- The synthetic 10/50/100/300 AVD runs and sampled PSS are recorded in `test-results/gate-2/avd-20261024-final-confirmed/`. They characterize one emulator profile only; they do not establish continuous peak memory, user-template fidelity, or device-fleet performance.
- Physical Infinix Wi-Fi ADB install, launch, screenshot, and minimal Compose UI test passed 1/1. Physical DOCX/PDF and offline validation remain untested; the USB large-transfer fault remains unisolated. Candidate POI/poi-tl/docx4j runtime and fidelity remain untested.

## Follow-up Evidence — physical API33 and final API36 run (2026-10-25 status update)

- The latest full API36 `Gate2InstrumentedTest` passed 15/15 in 10.574 s; JVM tests passed 31/31. Tests include duplicate central-directory part-name rejection, forged DEFLATED central-size rejection, STORED trailing-data rejection, valid STORED exact-extent acceptance, and over-limit package classification.
- Physical Infinix API33: the 20-photo engine-only POC, 513-entry rejection, and duplicate central-directory part-name rejection passed; a separate 10/50/100-photo stress test passed with airplane mode off. Exports took 364/1,379/2,729 ms, produced 5/20/39 pages and 245,689/495,915/805,526-byte PDFs; maximum sampled process PSS was 97,188/158,789/236,012 KiB. All rendered pages passed automated PDF/footer checks; the 100-photo first/last pages were manually reviewed. This does not prove offline behavior, continuous peak memory, or product UI.
- Keep the bounded profile provisional for release claims. Broader package/recovery cases and representative user-template fidelity remain open; formal Gate 2 remains `IN_PROGRESS`. Evidence: `test-results/physical-device/gate2-poc-infinix-20261024/` and `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/`.

## Follow-up Evidence — unsupported structure regression (host clock 2026-10-24)

- `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --rerun-tasks` exited 0; 37 JVM tests passed. Full API36 instrumentation passed 22/22 in 14.03 s, including text-box, floating-image, nested-table, and multiple-section rejection.
- The same four negative tests passed independently on physical Infinix API33 over Wi-Fi ADB (1/1 each); no handset networking setting changed. Logs are retained at `test-results/gate-2/api36-regression-20261106/unsupported-structure-full-suite.log` and `test-results/physical-device/docx-negative-api33-20261106.log`.
- This improves unsupported-feature rejection evidence only. It does not implement DOCX-P01 preview/confirmed save, reusable product templates, persistence recovery, representative-user-template coverage, or physical offline validation; Gate 2 remains IN_PROGRESS.

## Follow-up evidence — bounded body-inline images — 2026-11-06

- The bounded OOXML decision remains unchanged and has now been exercised for internal PNG/JPEG images in body paragraphs and simple table-cell paragraphs. The normalized model uses schema v2 only when body-inline images occur; the versioned local store continues to read schema v1.
- Focused physical API33 and offline API36 importer/layout tests passed, including preserved surrounding text/order and source payload identity. An offline API36 full instrumentation run passed 54/54; affected JVM tests passed 45/45. Current build/APK/PDF details: `test-results/gate-2/template-review-20261106/android-body-inline-image-evidence.md`.
- No POI, poi-tl, or docx4j dependency was selected or added. This evidence does not prove general Word layout fidelity, floating/linked images, table-cell/JPEG PDF raster fidelity, physical offline operation, product recovery, or formal Gate 2 completion.

## Follow-up evidence — Microsoft Word-saved representative — 2026-11-06

- A Microsoft Word 16.0-saved copy of the non-sensitive AC-maintenance fixture initially exposed six standard ancillary package parts missing from the exact allowlist. The importer now permits only those declared optional paths/types/targets, while rejecting actual footnote/endnote content and retaining the existing package bounds and external-relationship rejection.
- Focused JVM importer tests passed 42/42; the API36 offline Word-saved 20-photo run passed, producing a 10-page PDF with all-page footer, ordering, raster visibility, non-overlap, and source-identity assertions. Exact output and limitations are recorded at `test-results/gate-2/representative-word-template-20261106/verification.md`.
- No third-party DOCX/PDF library or renderer was added. This is one bounded Word-saved fixture, not general Word fidelity or user-template release evidence. Candidate-engine comparison, physical offline behavior and formal Gate 2 remain open.

