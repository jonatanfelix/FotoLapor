# FotoLapor DOCX Compatibility Specification

**Status:** proposed subset for Gate 2; not emulator-verified.  
**Scope:** editable `.docx` import to FotoLapor's internal block model; no claim of general Word rendering compatibility.  
**Related:** [Template Engine](TEMPLATE-ENGINE.md), [Word authoring guide](WORD-TEMPLATE-GUIDE.md), [ADR-001](ADR-001-docx-import.md).

## Contract

FotoLapor treats DOCX as an untrusted Open Packaging Conventions (OPC) ZIP/XML package. Import reads the declared supported structures, validates relationships and placeholders, and converts them to a versioned internal template. It does not reopen or render the user's file through Microsoft Word. The original file is read-only; the persisted template is the normalized model plus source name/hash, not a live cloud reference to the DOCX.

A successful import means the supported semantic content was mapped to FotoLapor blocks. It does **not** mean pixel-identical rendering to Word. Unsupported content is never silently dropped.

## Proposed v1/Poc Support Profile

| DOCX element | Supported profile | Explicit boundary |
|---|---|---|
| File/package | `.docx` OOXML ZIP package with required content types, main document part, and internal relationships | Reject `.doc`, `.docm`, encrypted, corrupt, duplicate-entry, or incomplete packages |
| Sections/page | One section; A4 or Letter; portrait or landscape; explicit margins | POC uses one A4 portrait section. Mixed orientation, section-specific headers, or section breaks are unsupported |
| Body text | Paragraphs and ordinary text runs; basic bold/italic/underline; paragraph alignment; normal line breaks | Fonts are mapped to Android fallback fonts; exact Word line-wrap/kerning is not preserved |
| Tables | Simple non-nested tables with ordinary rows/cells and fixed/simple widths | Merged cells, nested tables, complex grid rules, vertical text, and repeating-header row semantics are unsupported unless POC explicitly proves them |
| Header | One default header containing simple paragraphs/table plus an inline PNG/JPEG logo related by an internal package relationship | Floating image, linked image, SmartArt, text box, and section-specific header variants are rejected |
| Body images | Inline PNG/JPEG within declared size cap | No external image URLs, SVG, EMF/WMF, floating anchors, image effects, or unsupported media types |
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
2. Verify extension/MIME as hints, then validate ZIP structure and required OPC parts; reject duplicate normalized entry names, absolute paths, `..`, drive paths, malformed central-directory metadata, and CRC failures.
3. Count actual bytes while decompressing. Never trust declared uncompressed sizes alone. Enforce package/entry/media/XML/node limits below.
4. Resolve only relationship targets inside the same package and within the allowed part set. Reject `TargetMode=External`, external images, unknown relationship types that affect layout, and path escapes.
5. Parse XML namespace-aware with DTD, external entities, external schema resolution, and XInclude disabled. Fail closed if the parser cannot establish these settings. Limit nesting and node count; do not build an unbounded whole-package object graph.
6. Walk body/header structures into a temporary candidate model; normalize text, table cells, supported inline media, and placeholders.
7. Return structured diagnostics: supported elements, known/unknown tokens, unsupported features, and category mapping needs. No Template is written yet.
8. Render a preview with representative data; user confirms Save. Only then persist the schema-versioned model in a transaction.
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
| Expansion ratio | Reject an entry above 200:1 only when actual expansion exceeds 1 MiB; verify during streaming |
| Raster image width or height | 8,192 pixels |
| Raster image pixel count before sampling | 16 megapixels |
| Sampled preview decode | At most 4 megapixels and one decoded bitmap at a time |


The parser must stop processing immediately on a cap breach, close streams, release temporary buffers, and surface a stable error code. The cap is not a promise that every file below it is safe or supported.
Before allocation, inspect supported PNG/JPEG dimensions with a bounds-only decode. Reject dimensions beyond the caps; decode only a sampled preview/derivative, one raster at a time, and never decode DOCX media at full resolution in the importer. The 4-megapixel output is a provisional POC cap, not a measured peak-RAM guarantee; measure decoder/process memory on the emulator and reduce the cap if needed.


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


## Compatibility Evidence Required at Gate 2

- Import the editable sample guide fixture and one deliberately invalid file on the official emulator, in airplane mode.
- Verify supported parts/tokens, exact diagnostics, no partial writes, and no outbound network use.
- Import 20 deterministic portrait/landscape photos through report mapping and prove all expected identifiers appear in the shared Layout Plan/PDF.
- Record APK delta, parser peak memory, import time, export memory/time, PDF size/page count, and layout/failure evidence. None is measured yet.
- Exercise canonical alias/traversal names and relationships from document/header parts, and oversized-dimension PNG/JPEG inputs; assert fail-closed rejection before template persistence.
- Do not claim Microsoft Word compatibility beyond this table. Any expansion requires new fixtures covering Microsoft Word's emitted OOXML variants.