# FotoLapor DOCX Compatibility Specification

**Status:** bounded v1 profile approved as the Gate 1 implementation baseline; one BMAD fixture passed on API36, but representative templates and general Word compatibility are not proven.  
**Scope:** editable `.docx` import to FotoLapor's internal block model; no claim of general Word rendering compatibility.  
**Related:** [Template Engine](TEMPLATE-ENGINE.md), [Word authoring guide](WORD-TEMPLATE-GUIDE.md), [ADR-001](ADR-001-docx-import.md).

## Contract

FotoLapor treats DOCX as an untrusted Open Packaging Conventions (OPC) ZIP/XML package. Import reads the declared supported structures, validates relationships and placeholders, and converts them to a versioned internal template. It does not reopen or render the user's file through Microsoft Word. The original file is read-only; the persisted template is the normalized model plus source name/hash, not a live cloud reference to the DOCX.

A successful import means the supported semantic content was mapped to FotoLapor blocks. It does **not** mean pixel-identical rendering to Word. Unsupported content is never silently dropped.

## Approved Bounded v1 Support Profile

| DOCX element | Supported profile | Explicit boundary |
|---|---|---|
| File/package | `.docx` OOXML ZIP package with required content types, main document part, and internal relationships | Reject `.doc`, `.docm`, encrypted, valid ZIP64 (archive-level or per-entry central-directory ZIP64 extra `0x0001`/sentinels), corrupt, duplicate-entry, or incomplete packages. Structurally valid ZIP64 is `UNSUPPORTED_ELEMENT`; malformed/truncated ZIP metadata is `PACKAGE_CORRUPT`. |
| Word-generated ancillary parts | Exact `word/settings.xml`, `word/webSettings.xml`, `word/fontTable.xml`, `word/theme/theme1.xml`, and bounded `word/footnotes.xml` / `word/endnotes.xml` containing only Word's default separator records may be present. | Settings/theme/font metadata is ignored rather than rendered. Actual note content and note references are unsupported. Unknown parts, content types, external relationships, and noncanonical relationship targets remain rejected; no Word font/theme fidelity is claimed. |
| Sections/page | One section; A4 or Letter; portrait or landscape; explicit margins | POC uses one A4 portrait section. Mixed orientation, section-specific headers, or section breaks are unsupported |
| Body text | Paragraphs and ordinary text runs; basic bold/italic/underline; paragraph alignment; normal line breaks | Fonts are mapped to Android fallback fonts; exact Word line-wrap/kerning is not preserved |
| Tables | Simple non-nested tables with ordinary rows/cells and fixed/simple widths | Merged cells, nested tables, complex grid rules, vertical text, and repeating-header row semantics are unsupported unless POC explicitly proves them |
| Header | One default header containing simple paragraphs/table plus an inline PNG/JPEG logo related by an internal package relationship | Floating image, linked image, SmartArt, text box, and section-specific header variants are rejected |
| Body images | Inline PNG/JPEG within declared size/pixel/media caps, in ordinary body paragraphs and simple table-cell paragraphs | External/linked images, SVG, EMF/WMF, floating anchors, image effects, complex DrawingML, and unsupported media types are rejected |
| Footer | Empty or absent Word footer | Non-empty Word footer is rejected in v1. FotoLapor's own mandatory footer remains export-engine-owned |
| Placeholders | Known scalar tokens and photo-flow tokens listed below, inside supported paragraphs/table cells | Unknown or malformed tokens are shown verbatim and block save until corrected in Word or removed |
| Repeated photos | `FOTO_LIST`, `FOTO_GRID:n`, `FOTO_SEBELUM`, `FOTO_SESUDAH` map to internal repeat blocks | Repetition/pagination is FotoLapor behavior; it is not a Word mail-merge feature |

### Placeholder vocabulary

Case-sensitive. Tokens may be split across adjacent text runs only when their concatenated paragraph text forms one exact token with no structural boundary. The authoring guide recommends placing each token in one consistently formatted run.

| Token | Type | Resolution |
|---|---|---|
| `{{PETUGAS}}` | scalar | Report petugas value; blank when unset |
| `{{TANGGAL}}` | scalar | Report date; capture timestamp is not substituted unless mapped by template |
| `{{LOKASI}}` | scalar | User-supplied/opt-in location; blank when unavailable or permission denied |
| `{{JUDUL}}` | scalar | Report title |
| `{{CATATAN}}` | scalar | Report note; blank when unset |
| `{{FOTO_LIST}}` | repeating photos | User-mapped category set, ordered by report's effective photo order |
| `{{FOTO_GRID:n}}` | repeating grid | User-mapped category set; `n` is 1–4 columns; other values are rejected |
| `{{FOTO_SEBELUM}}` | category photo | Exactly the user-selected `BEFORE`-equivalent category; no auto-classification |
| `{{FOTO_SESUDAH}}` | category photo | Exactly the user-selected `AFTER`-equivalent category; no auto-classification |

No AI/ML classification. If a category has zero photos, preview shows an empty-slot warning. Unmapped photos and repeated use of the same photo are listed in preview; duplication only occurs when the user/template explicitly maps the same category to multiple blocks.

## Validation and Import Sequence

1. Read the selected URI through SAF with bounded streaming; do not extract arbitrary entry paths to disk.
2. Verify extension/MIME as hints, then validate ZIP structure and required OPC parts; reject duplicate normalized entry names, absolute paths, `..`, drive paths, malformed central-directory/extra-field metadata, valid archive-level or per-entry ZIP64, and CRC failures.
3. Count actual bytes while decompressing; never trust declared uncompressed sizes alone. After each entry closes, compare actual method, CRC, compressed size, and uncompressed size with the central-directory values. For STORED entries, additionally reject data descriptors and require local/central CRC and sizes plus the physical extent (next local header or central directory) to agree. Reject mismatches as `PACKAGE_CORRUPT`; enforce package/entry/media/XML/node limits below.
4. Resolve only relationship targets inside the same package and within the allowed part set. Reject `TargetMode=External`, external images, unknown relationship types that affect layout, and path escapes.
5. Parse XML namespace-aware with DTD, external entities, external schema resolution, and XInclude disabled. Fail closed if the parser cannot establish these settings. Limit nesting and node count; do not build an unbounded whole-package object graph.
6. Walk body/header structures into a temporary candidate model; normalize text, table cells, supported inline media, and placeholders.
7. Require every supported header and media part to be referenced by parsed document content. Reject unreferenced v1 headers or media as `UNSUPPORTED_ELEMENT`; never treat all package media as a logo by presence alone.
8. Return structured diagnostics: supported elements, known/unknown tokens, unsupported features, and category mapping needs. No Template is written yet. Cancellation propagates at bounded stream, ZIP-entry, XML-event, and placeholder-scan checkpoints; discard the temporary candidate and do not expose it as ready or save it.
9. Render a preview with representative data; user confirms Save. Only then persist the schema-versioned model in a transaction.
### Canonical OPC part names and relationships

The v1 subset deliberately accepts only simple ASCII package part names. Canonicalize once before any allowlist check or ZIP lookup:

- Decode ZIP entry names as strict UTF-8; reject non-ASCII names, control characters, NUL, backslashes, `%` escapes, `?`, `#`, and `:`. The v1 profile does not support URI-escaped part names.
- Reject leading `/`, empty interior path segments, `.` or `..` segments, and drive/absolute paths. Preserve case exactly; OPC part names are not case-folded.
- Reject duplicate canonical names, including aliases that normalize to the same name. Never extract a part to a filesystem path; use the validated canonical-name-to-entry map for bounded reads.
- Resolve an internal relationship target relative to its owning part's directory (the root relationships part resolves from package root). Apply the same strict checks; reject `TargetMode="External"`, query/fragment syntax, traversal, encoded separators, backslashes, and targets outside the exact supported-part allowlist.
- Reject ambiguous/missing relationship targets and unsupported relationship types before parsing dependent content. Do not send raw names or targets to filesystem APIs or a second URI resolver.

This is a deliberately narrow POC profile, not a general OPC URI implementation. Expand it only with fixtures and tests for the additional canonicalization behavior.


## Provisional Resource Limits

Initial safe caps for the POC only; tune against legitimate user templates and low-memory emulator/device runs before release. These limits apply to template import, not to the number of report photos or exports.

| Input | POC cap |
|---|---:|
| Compressed `.docx` bytes | 20 MiB |
| ZIP entries | 512 |
| Aggregate actual expanded bytes | 64 MiB |
| Any XML part | 4 MiB |
| Total embedded media | 32 MiB |
| Single image part | 12 MiB |
| XML nesting depth | 64 |
| XML nodes in supported parts | 100,000 |
| Expansion ratio | Reject an entry above 200:1 only when actual expansion exceeds 1 MiB; use actual stream compressed size and compare actual CRC and uncompressed size to central-directory values for DEFLATED entries; STORED entries also require local/central equality and verified physical extent |
| Raster image width or height | 8,192 pixels |
| Raster image pixel count before sampling | 16 megapixels |
| Sampled image integrity decode | At most 1 megapixel, one decoded bitmap at a time, immediately recycled |
| Distinct unknown placeholders reported | 64 |
| Characters per unknown placeholder (including `{{` and `}}`) | 128 |


The parser must stop processing immediately on a cap breach, close streams, release temporary buffers, and surface a stable error code. The cap is not a promise that every file below it is safe or supported.
Before allocation, inspect supported PNG/JPEG dimensions with a bounds-only decode. Reject width/height above 8,192 or pixel count above 16 megapixels; then perform a sampled full decode with a power-of-two sample size capped at 1 megapixel and recycle the bitmap before processing the next image. This verifies embedded payload integrity without retaining decoded media. It is not a measured peak-RAM guarantee; measure process/native memory on the emulator and reduce the cap if needed.


## Unsupported Structures (v1 proposal)

- `.doc`, `.docm`, macros, encrypted packages, embedded OLE/file payloads.
- `altChunk`, ActiveX, external relationships, web images, linked files.
- Text boxes, shapes/floating objects, SmartArt, charts, equations, drawing canvas, unsupported image encodings.
- Multiple/continuous section layouts, section-specific header/footer variants, non-empty Word footer content, page-number/field codes.
- Tracked changes, comments, footnotes/endnotes, content controls, form fields, nested/merged tables, complex lists, vertical text, custom fonts, unsupported theme/numbering rules.
- Placeholder-like syntax that is malformed, has an unsupported grid count, or appears where the parser cannot preserve order.

The exact supported list may grow only after a fixture test and documented compatibility decision; unsupported behavior is not inferred from the extension alone.

## User-Visible Error Contract

- `NOT_DOCX`, `PACKAGE_CORRUPT`, `PACKAGE_LIMIT_EXCEEDED`, `UNSAFE_RELATIONSHIP`, `XML_NOT_SUPPORTED`, `UNKNOWN_PLACEHOLDER`, `UNSUPPORTED_ELEMENT`, `MISSING_PHOTO_MAPPING`, and `PREVIEW_FAILED` are distinct internal error categories.
- User-facing preview may show the exact unknown placeholder transiently so the user can correct the source. Persisted errors and logs contain only stable codes and allowlisted part identifiers; never raw XML, token values, filenames, URIs, paths, coordinates, or provider exception text.
- Release logs never contain raw exception messages or stack traces. A central diagnostic mapper emits sanitized user text and stable codes; debug-only traces are permitted only after redaction.
- The existing template list and user source file remain unchanged on failure.
- Unknown tokens block template save; the importer does not strip or substitute them silently.


## Bukti Kompatibilitas Gate 2 — checkpoint evidence berlabel 2026-11-06

**Status:** bounded OOXML parser → versioned internal blocks/shared layout → Android `PdfDocument` remains **technical POC pass on API36 offline**; formal Gate 2 remains **IN_PROGRESS**. Run timestamps remain as recorded; directory labels are not normalized dates. Current JVM XML reports: 43/43. Latest API36 full instrumentation passed 32/32 in 29.422 s, including XML node/depth and >4 MiB XML-part rejection, DTD/no-disk-read, external relationships, STORED gap, expansion ratio and the 20 MiB + 1 stream package-byte sentinel. The XML-part test asserts actual expansion ratio ≤200:1 and whole package <20 MiB; focused test passed API33/API36. Adversarial review found no Critical/Important/Minor findings and confirmed the fixture is isolated from ratio/package, node/depth, and malformed-XML rejection paths; peak memory was not measured. The review did not rerun tests and scoped out other main-source working-tree edits. This is bounded parser evidence, not general Word fidelity. Physical offline remains untested; representative user-authored DOCX, production persistence…

**Subsequent image-cap checkpoint:** This later run supersedes the 32-test count and “latest” references in the preceding status paragraph and older detailed entries below. The AndroidTest APK is 1,227,999 bytes (SHA-256 `a74cf3040c185763d8ee4d9d5c6aeb8c2729660653ac83397957d0252919c674`); current offline API36 full instrumentation passed 33/33 in 29.819 s. The 12 MiB + 1 `word/media/logo.png` regression passed focused API33/API36 under measured ratio/package bounds. Read-only adversarial review found no Critical/Important/Minor findings, confirmed rejection before decode and isolation from aggregate/package limits, and did not rerun tests or measure peak heap; transient fixture allocations are tens of MiB. See `test-results/gate-2/template-review-20261106/android-single-image-byte-cap-evidence.md`. Exact-limit acceptance and formal Gate 2 remain open.

**Subsequent aggregate-media checkpoint:** This run supersedes earlier "latest" instrumentation counts in the image-cap checkpoint above. The valid synthetic DOCX contains three 11 MiB PNG media parts (33 MiB total), with each below the 12 MiB single-image cap and measured package, whole-expanded-size, entry-count, and per-entry ratio assertions below their independent limits. Focused API33/API36 importer tests passed (1/1 in 42.303/24.049 s); the offline API36 full suite passed 34/34 in 78.897 s. Adversarial review found no severity-rated findings and confirmed rejection at the aggregate guard before decoding the crossing media item; package parts are already materialized and earlier media may be decoded. Peak memory is unmeasured. Exact-32-MiB acceptance, atomic save/recovery, representative user-template fidelity, physical offline operation, and formal Gate 2 remain open. Evidence: `test-results/gate-2/template-review-20261106/android-aggregate-media-cap-evidence.md`.

**Subsequent exact aggregate-media boundary checkpoint:** The positive synthetic DOCX imports successfully at exactly 32 MiB aggregate media using 10+11+11 MiB valid PNG parts. Runtime checks keep each image below 12 MiB and the compressed package, whole expanded package, entry count, and actual ratios within their independent caps; parsed BMAD template structure fields match the baseline and expected media names/sizes are present. Earlier status prose had swapped the focused API33/API36 durations; fresh explicit-serial runs corrected the record: API33 `OK (1 test)` in 75.614 s, API36 offline `OK (1 test)` in 40.360 s. Full API36 offline instrumentation passed 35/35 in 104.393 s. Review found no test defects, but tens of MiB of transient copies mean peak memory remains unmeasured. Exact 12 MiB image acceptance, persistent save/recovery, representative user DOCX fidelity, physical offline operation, and formal Gate 2 remain open. Evidence: `test-results/gate-2/template-review-20261106/android-aggregate-exact-boundary-evidence.md` and linked explicit identity/reverified logs.

- Input BMAD: header, logo, tabel dan placeholder; 4.573 byte; SHA-256 `ad6c5f7a1c6a6d7d59976e1679ffe54f69dcd7b45f44fcbee269dca65b6774a9`. Berisi 10 kemunculan token: 6 scalar (5 nama unik; CATATAN dua kali) dan 4 placeholder foto.
- Engine POC offline API36 menempatkan P01–P20 tepat sekali dan berurutan dalam PDF 9 halaman/154.876 byte; semua halaman dibuka dengan `PdfRenderer`, strict footer-mask comparison melaporkan nol mismatch, dan sembilan halaman ditinjau manual. Artefak terbaru: `test-results/gate-2/api36-regression-20261106/twenty-photo-evidence/gate2-evidence-29428090/`; laporan: `manual-review.md`.
- UI POC offline API36 juga memilih DOCX melalui Android DocumentsUI/SAF, menampilkan token/block review dan preview 9 halaman, lalu hanya menyimpan schema-v1 setelah explicit confirmation; cold reopen menunjukkan template. Record test dihapus setelah verifikasi; source DOCX tidak diubah. Bukti/screenshot/XML: `test-results/gate-2/template-review-20261106/avd-saf-offline-flow.json`. Preview menunjukkan 20 metadata/slot dummy, bukan 20 gambar yang diimpor lewat UI; UI flow ini tidak membuat PDF.
- Physical API33 POC tests: import-review-confirm-save/reopen 1/1 dan template-management navigation 1/1; generated unknown-token fixture memberi error yang terlihat, tetap `0/3`, dan hash file test cocok setelah import. Lihat `test-results/physical-device/template-review-20261106/test-results.md`; phone offline tetap NOT TESTED.
- Current physical API33 engine evidence: `Gate2InstrumentedTest#importsTwentyPhotosWithoutRequiringAirplaneMode` passed 1/1 on the exact 11,585,900-byte APK without modifying handset networking. The BMAD DOCX and 20 synthetic mixed-orientation photos produced a 9-page, 307,000-byte PDF; all pages opened and passed exact footer-glyph verification, and the 9 rendered page images were manually reviewed. Import/export were 57/344 ms; PSS values are two snapshots (95,308/101,406 KiB), not peak. Report, PDF, benchmark, and page renders are under `test-results/physical-device/template-review-20261106/gate2-current-api33-evidence/`. The test's airplane-mode field was false; physical offline remains NOT TESTED. This proves engine compatibility on one API33 device, not product export or broad Word fidelity.
- Physical API33 XML node-count check: `Gate2InstrumentedTest#rejectsXmlAboveNodeLimitOnAndroid` passed 1/1; 25,001 simple runs exceeded the 100,000-event cap below the 4 MiB XML-part cap and returned `PACKAGE_LIMIT_EXCEEDED`. The same case passed on API36 in 0.306 s and is included in the latest full 33/33 API36 runner (29.819 s). Build/install/test evidence: `test-results/gate-2/template-review-20261106/xml-node-limit-evidence.md` and `xml-caps-api36-evidence.md`. Physical offline remains NOT TESTED; this parser-boundary evidence does not close formal Gate 2.
- Physical API33 XML nesting-depth check: `Gate2InstrumentedTest#rejectsXmlAboveDepthLimitOnAndroid` passed 1/1 using 65 nested `customXml` elements below the 4 MiB part cap and far below the event-count cap; importer returned `PACKAGE_LIMIT_EXCEEDED`. The same case passed on API36 in 0.049 s and is included in the latest full 33/33 API36 runner (29.819 s). Build/install/test evidence: `test-results/gate-2/template-review-20261106/xml-depth-limit-evidence.md` and `xml-caps-api36-evidence.md`. This one-device parser-boundary check does not establish physical offline operation or close formal Gate 2.
- Physical API33 DOCX-N01/N02 importer negative check: `Gate2InstrumentedTest#rejectsInvalidDocxInputs` passed `OK (1 test)` in 0.016 s; bundled `not-docx.docx` and `corrupt-package.docx` assert `NOT_DOCX` and `PACKAGE_CORRUPT`. Evidence: `test-results/gate-2/template-review-20261106/invalid-docx-api33-evidence.md` plus the physical run log. This proves importer classification on one Android profile, not user-visible UI recovery or all malformed inputs.
- Physical API33 DTD/external-entity check: `Gate2InstrumentedTest#rejectsDocumentTypeDeclarationsWithoutExternalDiskReadsOnAndroid` passed 1/1 in 0.058 s with `XML_NOT_SUPPORTED`; the API28+ StrictMode listener recorded no disk-read violations during the synchronous importer call. The same test is included in the latest API36 full 33/33 runner. Evidence: `test-results/gate-2/template-review-20261106/android-doctype-api33-evidence.md` and physical/API36 logs. This scoped check is not whole-process syscall tracing or user-facing UI recovery.
- Physical API33 external relationship check: header and root/main-document instrumentation methods each passed 1/1, asserting `UNSAFE_RELATIONSHIP` for otherwise-valid internal parts marked `TargetMode="External"`; both methods passed on API36 and are included in the latest 33/33 full runner. Evidence: `test-results/gate-2/template-review-20261106/android-external-relationship-evidence.md` and linked raw device logs. No external target was fetched.
- Physical API33 STORED-entry inter-entry gap check: `Gate2InstrumentedTest#rejectsStoredEntryGapBeforeFollowingLocalHeader` passed `OK (1 test)` with a valid no-gap control and a 32-byte gap returning `PACKAGE_CORRUPT`; the same focused case passed on API36 and is included in the current offline 33/33 runner (29.819 s). Evidence: `test-results/gate-2/template-review-20261106/android-stored-gap-evidence.md` and linked device logs. This is bounded parser validation, not product transaction/recovery evidence.
- Physical/API36 DOCX-N04 expansion-ratio check: `Gate2InstrumentedTest#rejectsHighlyCompressedXmlAboveExpansionRatioOnAndroid` passed 1/1 on API33 and API36; the case is in the latest offline 33/33 runner (29.819 s). The uncompressed valid control imported and remained ≤200:1; the deflated XML part measured 1,100,355 expanded / 1,355 compressed bytes = 812.070110701107:1 and returned `PACKAGE_LIMIT_EXCEEDED`. The ratio is measured from actual ZIP stream sizes, not forged metadata. Evidence: `test-results/gate-2/template-review-20261106/android-expansion-ratio-evidence.md` and linked logs. This is bounded importer validation, not full Word fidelity or Gate 2 closure.
- Physical/API36 DOCX-N04 streaming package-byte cap: `Gate2InstrumentedTest#rejectsInputStreamAbovePackageByteLimitWithoutReadingPastOverflowByteOnAndroid` supplies 20 MiB + 1 synthetic zero bytes; API33/API36 focused tests passed and the latest API36 offline suite passed 33/33 in 29.819 s. Its sentinel confirms no stream read occurred after the overflow byte, distinguishing the streaming guard from the downstream byte-array cap. Fresh read-only adversarial review found no Critical/Important/Minor findings (confidence 0.97) and did not rerun tests. Evidence: `test-results/gate-2/template-review-20261106/android-package-byte-limit-evidence.md` and linked final logs. This does not test an exactly-20-MiB valid document or close formal Gate 2.
- Physical/API36 DOCX-N04 XML-part byte cap: `Gate2InstrumentedTest#rejectsXmlPartAboveBoundedSizeOnAndroid` uses an in-memory BMAD fixture mutation with `word/document.xml` just over 4 MiB and `Deflater.NO_COMPRESSION`; runtime assertions require actual expansion ratio ≤200:1 and complete package <20 MiB, then assert `PACKAGE_LIMIT_EXCEEDED`. Focused tests passed API33 (1/1, 1.101 s) and API36 (1/1, 2.053 s); included in the latest offline API36 33/33 suite (29.819 s). Fresh read-only review found no Critical/Important/Minor findings; it confirmed isolation from competing ZIP/XML caps and did not rerun tests. Peak memory and exact-limit acceptance remain unmeasured. The reviewer noted that other working-tree changes under `app/src/main` were outside scope and unattributed. Evidence: `test-results/gate-2/template-review-20261106/android-xml-part-cap-evidence.md` and linked logs. General Word fidelity, physical offline, and formal Gate 2 remain open.
- **Pengukuran terbaru (run host 2026-10-24, strict-footer):** API 36 AVD, 10/50/100/300 foto mengekspor 189/754/1.389/4.869 ms, menghasilkan 5/20/39/114 halaman dan PDF 93.734/344.134/654.208/2.113.439 byte. Maksimum process PSS yang tersampel 141.368/179.329/170.751/298.531 KiB; sampling sesudah setiap decode, bukan peak kontinu atau heap Java. Run BMAD 20 foto: import 66 ms, ekspor 377 ms, 9 halaman/154.876 byte; dua snapshot PSS sesudah import/ekspor 117.225/126.666 KiB. APK debug 11.467.716 byte. Satu run sintetis pada satu profil AVD; data mentah: `test-results/gate-2/avd-20261024-final-confirmed/strict-footer/`.
- **Physical API33 scale (2026-10-25):** 10/50/100 foto diekspor dalam 364/1.379/2.729 ms; PDF 5/20/39 halaman, 245.689/495.915/805.526 byte; maximum sampled process PSS 97.188/158.789/236.012 KiB. Test membuka semua halaman, memverifikasi footer, hash sumber, dan siklus bitmap; hanya halaman pertama/terakhir yang disimpan dan ditinjau manual. Airplane mode off; bukan uji offline. `benchmark.json`/render ada di `test-results/physical-device/gate2-poc-infinix-20261024/stress-api33-10-50-100-1091630536/`. 300 foto tidak dijalankan pada HP pribadi.
- **Belum terukur atau belum lengkap:** continuous peak/app-only memory, numeric low-memory budget, responsivitas UI produk, low-storage/cancel/restart recovery, production report persistence/rollback, representative user-authored Word template, dan physical offline flow. Project DOCX inventory found only the BMAD example and invalid test fixtures, no separate user-authored representative sample; see `test-results/gate-2/template-review-20261106/docx-fixture-inventory.md`. Current app/test runtime dependency graph license audit ada di `docs/setup/DEPENDENCY-LICENSE-AUDIT.md`; lisensi transitif kandidat POI/poi-tl/docx4j belum diadopsi/audit untuk penggunaan produksi. POC SAF save/reopen bukan Room atau report persistence. Candidate results tetap terbatas: POI6 gagal D8; poi-tl berhasil hanya untuk insertion 20 gambar pada tabel sintetis tanpa PDF; docx4j Android XSL-FO gagal di Xalan.
- Jangan klaim kompatibilitas Microsoft Word universal. Hanya subset di atas yang didemonstrasikan; perlu fixture tambahan untuk memperluasnya.

## Subsequent exact single-image boundary checkpoint — 2026-11-06

- `Gate2InstrumentedTest#importsEmbeddedImageAtByteLimitOnAndroid` imports a valid synthetic PNG at exactly the 12 MiB per-image cap. Runtime assertions measure the ZIP part and aggregate media, require package <20 MiB, expanded package <64 MiB, <=512 entries and actual ratios <=200:1, then validate decoded/imported image identity, exact byte length, SHA-256 payload equality, and unchanged BMAD template structure.
- Focused explicit-target tests passed on physical API33 (1/1, 33.452 s) and offline API36 (1/1, 17.854 s); the offline API36 full instrumentation suite passed 36/36 in 121.474 s. APK: 1,237,741 bytes, SHA-256 `BA712BCE03270D59494E9D453C2866753B77107526D397550ED660590C196F5C`. Logs/run records: `test-results/gate-2/template-review-20261106/android-single-image-exact-boundary-evidence.md`.
- Read-only adversarial review found no findings (confidence 0.97); reviewer confirmed fixture validity, cap isolation, payload equality and the recorded run evidence, but did not run tests. Fixture and importer retain/copy multi-megabyte buffers; peak heap/PSS remains unmeasured. No production source changed. This is importer acceptance only; no general Word fidelity, persistence/recovery, or physical-offline claim. Formal Gate 2 remains `IN_PROGRESS`.

## Subsequent exact XML-part boundary checkpoint — 2026-11-06

- `Gate2InstrumentedTest#importsXmlPartAtByteLimitOnAndroid` imports the bundled BMAD DOCX after replacing `word/document.xml` with a well-formed part of exactly 4,194,304 expanded bytes. The baseline document is retained and legal XML spaces follow its root element.
- Runtime ZIP checks isolate the XML byte boundary: complete package <20 MiB, total expanded package <64 MiB, <=512 entries, actual ratio <=200:1 for each entry above 1 MiB. Ordered image part names are compared explicitly, both semantic models normalize only `ByteArray` payload references with a shared sentinel, and the actual logo payload is checked by SHA-256.
- Focused tests passed on physical API33 (1/1, 1.487 s) and offline API36 (1/1, 0.416 s); the full offline API36 instrumentation suite passed 37/37 in 134.073 s. Final AndroidTest APK: 1,240,027 bytes, SHA-256 `FA042B06A7B4AA21A918415A33BF7744248CE7D3787263A71690FF8D9DD43FE4`. Full evidence and raw logs: `test-results/gate-2/template-review-20261106/android-xml-exact-boundary-evidence.md`.
- Initial read-only review found that the first assertion omitted `TemplateImage.partName`; an intermediate one-sided byte-array normalization also failed. Both were corrected. Fresh follow-up review found no findings; the reviewer did not run tests.
- This is test-only importer acceptance for the bundled fixture. Peak memory, general Word fidelity, product recovery and physical offline behavior are not established. Formal Gate 2 remains `IN_PROGRESS`.

## Subsequent exact 100,000 XML-event acceptance checkpoint — 2026-11-06

- `Gate2InstrumentedTest#importsXmlAtNodeLimitOnAndroid` imports the bundled BMAD template with a valid `word/document.xml` whose Android `XmlPullParser` event count, using the importer’s parser configuration and count loop, is exactly 100,000. The fixture stays below the 4 MiB XML-part, 20 MiB compressed-package, 64 MiB expanded-package, 512-entry, 200:1 per-entry expansion-ratio, and depth-64 limits. It validates balanced well-formed XML and an unchanged imported model, ordered image-part names, and source logo SHA-256.
- The first fixture incorrectly relied on XML comments contributing events; focused API33/API36 runs disproved that assumption. Android `XmlPullParser.next()` skips comments. The fixture now reaches the exact count with valid empty WordprocessingML runs; the research and failed fixture are recorded in `android-xml-node-exact-boundary-evidence.md`.
- Final post-review AndroidTest APK: 1,269,358 bytes, SHA-256 `BD2E1237B63A117FA47F943346958E9E421C6A27F4921585B2FAC3C78EE84E8A`. Focused tests passed on physical API33 (1/1, 1.059 s) and offline API36 (1/1, 0.412 s); the full offline API36 suite passed 38/38 in 138.877 s. Build, run and preflight records are in `test-results/gate-2/template-review-20261106/android-xml-node-exact-boundary-evidence.md`.
- Initial review found a P2 gap because normalized model equality did not independently verify embedded bytes. The test added a source-vs-imported logo SHA-256 assertion; fresh follow-up review found no findings and did not run tests. This is test-only importer evidence. Peak memory, user-authored Word fidelity, product persistence/recovery and physical offline behavior remain unverified; formal Gate 2 remains `IN_PROGRESS`.

## Subsequent exact ZIP-entry boundary acceptance — 2026-11-06

- `Gate2InstrumentedTest#importsDocxAtExact512EntryLimitOnAndroid` imports a synthetic candidate built from the bundled BMAD template with exactly 512 streamed, uniquely named ZIP entries. Added header parts have matching content-type overrides and internal relationships; the test checks semantic template equality, ordered image part names, and source/imported logo SHA-256.
- Runtime fixture assertions keep compressed package <20 MiB, expanded package <64 MiB, XML/relationships parts <4 MiB, aggregate media <32 MiB, every image <12 MiB, and entries above 1 MiB at <=200:1. The existing >512-entry negative regression remains.
- Focused test passed on physical API33 (`OK (1 test)`, runner `Time: 0,9`) and offline API36 (`OK (1 test)`, 0.411 s); full offline API36 suite passed 39/39 in 130.737 s. Final AndroidTest APK: 1,274,489 bytes, SHA-256 `B54EEDC34BAC8129BFD573A146092A4D98097BD35AB809B89599535299037CF4`. Build/install/test records: `test-results/gate-2/template-review-20261106/android-entry-limit-evidence.md`.
- Read-only adversarial review found no findings (correctness `Correct`, confidence 0.96); reviewer did not execute tests. No production code changed. Peak memory, representative user-authored Word fidelity, physical offline operation, product persistence/recovery and formal Gate 2 completion remain unverified. Next eligible boundary candidate: successful import at exactly 16,000,000 decoded pixels; existing tests cover dimension 8,192 and reject above the pixel cap.
## Subsequent exact 16,000,000-pixel image acceptance checkpoint — 2026-11-06

- `Gate2InstrumentedTest#acceptsEmbeddedPngAtExactPixelLimitOnAndroid` imports a valid 4,000×4,000 PNG at exactly 16,000,000 pixels. Its streamed-row PNG fixture avoids allocating a full-resolution fixture bitmap. Package, expanded bytes, ZIP entry count, XML, aggregate media, single-image and applicable expansion-ratio limits are asserted independently; imported model, ordered image part and payload SHA-256 are preserved.
- Focused test passed on physical API33 (`OK (1 test)`, 1.228 s) and offline API36 (`OK (1 test)`, 0.448 s). Full offline API36 instrumentation passed 40/40 in 133.839 s. AndroidTest APK: 1,277,920 bytes, SHA-256 `C70445A05E7FD5DDB0BC41256127534AC847F2923D1B58B3F0A475F9DC8C8626`. Evidence: `test-results/gate-2/template-review-20261106/android-pixel-exact-boundary-evidence.md` and linked run logs.
- Read-only review found no findings (confidence 0.98); it did not execute tests. Importer source chooses sample size 4 for this case, decodes at 1 megapixel and recycles. No peak-memory measurement was made. This is a bounded importer acceptance case, not physical-offline, user-authored Word fidelity, PDF/product-flow, or formal Gate 2 evidence.


## Subsequent positive DOCX JPEG media import checkpoint — 2026-11-06

- The bundled BMAD header logo was represented in valid in-memory packages as both `word/media/logo.jpg` and `word/media/logo.jpeg`, with matching `image/jpeg` defaults and an internal header relationship. `Gate2InstrumentedTest#importsEmbeddedJpegPartsForJpgAndJpegExtensionsOnAndroid` verified actual JPEG bounds/decode, independent resource limits, model/media order and source/imported payload identity.
- Focused API33 physical import passed (`OK (1 test)`, 0.219 s); focused offline API36 passed (`OK (1 test)`, 0.12 s); full offline API36 instrumentation passed 41/41 in 149.723 s. Read-only review found no findings. This is header-media importer evidence only, not general Word fidelity or Gate 2 completion. Details: `test-results/gate-2/template-review-20261106/android-jpeg-import-evidence.md`.
- **Implementation gap found by source inspection:** the approved profile above allows body inline PNG/JPEG, but main-document parsing calls `parseDocument(... requirePageSettings = true)` while `allowInlineImage` defaults to `false`; `drawing`/`inline` then fail as `UNSUPPORTED_ELEMENT`. The JPEG test above covers only the header logo. Verify this declared body-image case with a bounded fixture before making any body-image support claim or changing production code.


## Follow-up body-inline image checkpoint — 2026-11-06

- The previously identified implementation gap is closed for the bounded profile: the main-document parser now resolves internal image relationships and represents inline PNG/JPEG content in ordinary paragraphs and simple table-cell paragraphs. Body-inline templates use internal schema v2; schema v1 remains the model for templates without body images and remains readable by the local store.
- At this body-inline checkpoint, the bounded schema-v2 paragraph/table-cell PNG and paragraph JPEG `.jpg`/`.jpeg` tests passed focused on physical API33 and offline API36. The API36 offline instrumentation suite passed 56/56 and JVM suite 47/47. Adversarial corrections reject relationship `TargetMode` values other than omitted/`Internal` and preserve table-cell photo-token order around text and inline images.
- Direct `PdfRenderer` source-sample raster assertions now cover body PNG paragraph, simple table-cell PNG, and body JPEG `.jpg`/`.jpeg` output on both API33 and offline API36, with footer checks retained. A multi-group/empty-category/cross-column offset regression passes; the follow-up reviewer found no findings. Evidence: `test-results/gate-2/template-review-20261106/android-body-inline-image-evidence.md`.
- These tests establish only the bounded supported subset. Floating/linked image support, general Word layout fidelity, representative user-authored DOCX, physical offline behavior, continuous peak memory, product persistence/recovery, and formal Gate 2 remain unverified/open.
## Word 16.0-saved representative profile — 2026-11-06

- The importer accepts only the exact ancillary paths and content types in the table above, with their matching internal document relationships. Existing package, expanded-size, entry-count, XML and image bounds remain in force.
- `footnotes.xml` and `endnotes.xml` are parsed with the secure bounded XML parser. Only empty `separator` and `continuationSeparator` entries are accepted; note text/structure and body references remain unsupported.
- A non-sensitive AC-maintenance template with tables, an inline header logo and FotoLapor placeholders was saved as a separate `.docx` by Microsoft Word 16.0. The API36 offline 20-photo test produced a 10-page PDF; `PdfRenderer`, ordering, photo visibility, non-overlap, source hashes, and `Generated with FotoLapor` on every page passed. Evidence: `test-results/gate-2/representative-word-template-20261106/verification.md`.
- This validates one bounded Word-saved fixture, not arbitrary or independently user-authored Word documents. Candidate-engine comparison, physical offline operation, and formal Gate 2 remain open.

