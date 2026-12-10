# Deep research and alternative selection

## Method and evidence boundaries

Reviewed source anchors in audit and public official documentation/README/code referenced below and in REFERENCES.md. Products were not installed or interactively benchmarked; flows are document-derived observations. Do not claim exact competitor task times, usability superiority or unique market invention. Research is used to choose features and avoid unnecessary scope.

| Reference | Document-derived start / interaction / output | Useful pattern | Do NOT copy / decision |
|---|---|---|---|
| Timemark (R01 ref) | Camera watermark tap or Templates/pencil; select fields/logo, capture; Reports → PDF → select photos. Photo Code links capture record; network time and record availability for verification | Direct stamp edit, visible presets, quick capture | Do not require internet/sign-in or claim same online trust; eliminate repeat photo selection through active report. C02 C03. |
| CompanyCam (R02) | Project → Documents → + Photo Report → Gallery/List sizes; add photos/sections/branding; share/export | Clear photo-layout choices; project context; report as useful record | Don't adopt cloud/AI or manual report assembly after capture. C04 C06 C07. |
| Canva (R03) | Templates tab → category/search → tap template to customize; recent designs accessible | Template-first selection, visual recognition and personalization | Not full Canva; no complex art tools or AI dependency. C04 C05. |
| Solocator (R04) | Separate original and stamped image saves; configurable autosave | Keep source and derived image distinct | Do not expose file management or cloud setup in normal capture. C03. |
| Site Audit Pro (R05) | Inspection photo, notes and report themes; organized output | Purpose-specific themes and structured evidence | Not inspection-only form or mandatory lengthy checklist. C04. |
| SafetyCulture (R06) | Structured template inspections; offline execution with prior sync in its service model | Only required fields, explicit offline/recovery | No mandatory sync/login; not full enterprise workflow. C06. |
| Adobe Scan (R07) | Capture documents → preview/edit pages → PDF; recognizes scan tasks | Capture-to-document feedback, page preview, clear export | No OCR or auto edge crop that removes documentation context. C02 C07. |
| Google Photos / Drive (R08/R09) | Familiar thumbnail grids, recent files/search, simple share | Familiar gallery, recent work, explicit destinations | No forced cloud or import-all; avoid generic file manager UI. C06 C07. |
| Notion (R10) | Template starts, structured blocks and editing | Semantic blocks under the hood | Don't expose block terminology or turn editor into scrolling form. C05. |
| HyCanvas (R11) | Canvas object and template fill packages, `applyFill`, locked regions, bulk create, web mobile touch | Object selection, transformations, bindings; design concepts | AGPL-3.0 obligations; do not fork into closed app, no web server stack. C05. |
| pdfme (R12) | JSON template, Designer, dynamic PDF generator, image plugin contain/cover | Named fields and dynamic page behavior | Existing native engine superior reuse; browser/WebView POC ignored, no tested win. C01 C04. |
| Canvix (R13) | Touch editor with contextual sheet, long press, vector PDF; smart text field | Context controls and interaction | Do not port second editor/rendering engine; prior code read showed image binding gap. C05. |
| OpenDesign (R14) | Named field bindings, image substitutions and export | Stable reusable field IDs | Prior review found image stretch risk and rasterized PDF path; no server dependency. C05. |

Lens/CamScanner not selected for additional detailed comparisons: document scan workflow is adjacent rather than photo-report automation, not installed/reviewed here. Google Photos, Drive, Notion and Adobe Scan references are high-level interaction patterns, not feature-complete audits. Competition already includes watermark-to-PDF; positioning is efficiency, quality, offline and integrity — not first-of-kind claim.

## Alternatives and trade-offs

| Decision | Minimal | Moderate (selected) | Fundamental / why rejected |
|---|---|---|---|
| Editor | Keep all existing routes, visual polish only; cheap but confusing | One semantic-first default, context sheets, existing advanced supported; small state separation | Full freeform native or HyCanvas clone: costly, risky, violates simplicity |
| Template | Recolor existing V2; fast but visually generic | Four art directions + eight versioned built-ins; shared native layout | HTML/pdfme engine: duplicate renderer, new WebView bridge and parity risk |
| Camera | Icons and labels only | CameraX controls + viewport + capture state + watermark sheet and optional category | Custom camera stack unnecessary, hardware complexity |
| Evidence | Keep source hash/manual ZIP; insufficient goal | Versioned Keystore signed capture proof and honest status | C2PA/full PKI/remote timestamp/attestation service would expand scope; revisit interoperability later |
| App navigation | Keep five positions exactly | Optimize active report and first-use paths; clearer icons | Auto-create report from shutter or new IA hierarchy conflicts with active ownership |
| Export | Leave as-is | Clear report-ready status, shared plan and on-demand PDF; optional proof ZIP | Generate PDF on every shutter or use external rendering: CPU/memory/privacy risk |

## Editor comparative model

Property-guided editor: lowest learning curve, great safe defaults, insufficient for some custom fields. Structured semantic visual blocks: moderate implementation complexity, strong PDF pagination and safety, selected as default with direct manipulation and contextual controls. Freeform canvas: greatest freedom, highest layout/gesture/overflow complexity, existing limited implementation preserved as optional; advanced expansion deferred. Hybrid WebView/Konva/Fabric would offer mature transforms but introduce bridge, offline assets, accessibility and duplicate truth; benchmark only if native can't meet an approved feature. Existing pdfme test is ignored (requires external bundle) so no performance ranking claimed. Preserve Kotlin/Compose/CameraX/Room/PdfDocument. Licenses: HyCanvas AGPL-3.0; pdfme, Canvix, OpenDesign MIT per prior repository metadata; verify licenses pinned before reuse; implement concepts independently rather than copy code/assets.

## UX / Android rationale

Progressive disclosure and recognition reduce choices; use contextual bottom sheets and sample gallery. Large 48dp touch targets recommended by Android; keep semantic names and alternative controls. CameraX viewport aligns crop areas; keep original bytes and document capture framing. Keystore-backed signing protects key operations but not truth, sensor/time authenticity or all compromised systems; explicit unknown/trusted states. C2PA describes provenance limits; no claim of compliance. Macrobenchmark/Profiler should measure actual devices; emulator for functional and comparable lab measurements only. OpenSpec brownfield guidance supports bounded changes and baseline only on touched capabilities; user requested broader preservation contract, so nine cohesive domains instead of line-by-line specs. See references and QA for trace.
