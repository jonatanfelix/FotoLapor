# FotoLapor Architecture Proposal — Approved Baseline with Conditions

**Status:** Gate 1 approved with conditions by delegated authority after Council review; technical claims remain limited to the evidence recorded below.  
**Date:** 2026-10-24  
**Decision baseline:** [Architecture Spine](ARCHITECTURE-SPINE.md), [ADR-001](ADR-001-docx-import.md), [DOCX Compatibility](DOCX-COMPATIBILITY.md).

## Executive Decision

Use native offline-first Android with a schema-versioned internal template model and shared layout/pagination plan. The approved MVP baseline uses the emulator-proven bounded OOXML importer for the explicitly documented DOCX profile and Android `PdfDocument`; the 20-photo experiment demonstrates feasibility only, not general Word fidelity, resource limits, or release readiness.

Do not silently substitute a static or positional-PDF template if the DOCX experiment fails. A PDF fallback does not preserve the user's editable Word-template requirement and would require an explicit product decision.

## Evidence Packet

### Facts verified from primary sources

- A `.docx` is an OPC ZIP package containing XML parts and relationship files. WordprocessingML can include document body, headers/footers, text boxes, footnotes/endnotes, and other parts; opening the ZIP is not equivalent to rendering Word layout. [Microsoft Open XML SDK overview](https://learn.microsoft.com/en-us/office/open-xml/about-the-open-xml-sdk)
- Apache POI's DOCX support is XWPF over OOXML. Its project documentation says the XWPF feature set is still in development, and POI's current requirements specify Java 17. The POI FAQ lists schema JARs around 16 MB (full) and 6 MB (lite); those are raw dependency JAR sizes, not measured FotoLapor APK deltas. [Components](https://poi.apache.org/components) · [FAQ](https://poi.apache.org/help/faq.html) · [Legal](https://poi.apache.org/legal.html)
- `poi-tl` is an Apache-2.0 Java templating engine built on POI. Its README documents images, tables, loops/foreach and repeated structures. This is a documented template feature, not evidence of Android runtime compatibility or identical Word rendering. [Upstream](https://github.com/Sayi/poi-tl)
- `docx4j` is Apache-2.0, uses JAXB, documents content-control/merge and OpenDoPE repeats/conditionals, and lists PDF-export strategies. Its current Java version/support matrix and Android runtime compatibility were not established for this project; offline PDF export on Android has not been demonstrated. [Upstream](https://github.com/plutext/docx4j) · [Downloads](https://www.docx4java.org/docx4j/)
- Android `PdfDocument` draws one page at a time but is not thread-safe and does not guarantee constant-memory behavior across completed pages. It must be measured with realistic photo counts. [Android API](https://developer.android.com/reference/android/graphics/pdf/PdfDocument)
- WorkManager persists scheduled work across app exit/restart and device reboot; stable 2.12.0 raises minSdk to 24. It does not make a non-serializable open `PdfDocument` resumable; retry will regenerate from a saved report revision. [Guide](https://developer.android.com/develop/background-work/background-tasks/persistent) · [Release](https://developer.android.com/jetpack/androidx/releases/work)
- Android's official Photo Picker/SAF APIs grant user-selected file access; selected provider data may not be locally available offline. [Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker) · [SAF](https://developer.android.com/training/data-storage/shared/documents-files)

### Hypotheses, not facts

- A restricted semantic template model can provide a useful editable-DOCX path without implementing arbitrary Word layout. The exact supported subset is a product decision to validate with real user templates.
- The native PDF backend may meet the initial 20-photo POC while failing the 100/300-photo memory targets. No benchmark exists.
- A user-authored simple DOCX can express the required static tables/header/logo and photo placeholders without floating shapes or complex Word features. No sample has been imported yet.

### Alternatives and current evidence

| Option | Android compatibility | APK/dependency burden | RAM | License | Repeating photos | Layout fidelity | Offline PDF conversion |
|---|---|---|---|---|---|---|---|
| Apache POI / XWPF | Not verified on Android; current upstream requires Java 17; no emulator build | Full OOXML schemas ~16 MB JAR or lite ~6 MB JAR; actual transitive APK delta unknown | Not measured | Apache-2.0 | Low-level APIs can manipulate OOXML; required repeat/pagination behavior not POC-tested | Edits OOXML; not proof of Microsoft Word rendering fidelity; XWPF feature set described as still in development | No Android-compatible PDF conversion path verified |
| poi-tl | No Android runtime proof; built on POI | POI plus transitive graph; actual APK delta unknown | Not measured | Apache-2.0 | Upstream docs support loops/foreach and repeated images/tables; Android behavior untested | DOCX template engine, not a general Word layout renderer | Requires a separate DOCX-to-PDF renderer; no verified Android/offline path |
| docx4j | Current Java/JAXB requirements known; Android matrix not established | JAXB and transitive packages expected; actual APK delta unknown | Not measured | Apache-2.0 | OpenDoPE repeat/conditional feature documented; Android and page-flow behavior untested | Rich OOXML manipulation; fidelity depends on renderer and unsupported Word features | Several PDF paths documented upstream; none proven on Android offline |
| Bounded OOXML parser → internal blocks → `PdfDocument` | Uses Android/JVM ZIP/XML and platform APIs; still must compile/run on emulator | No third-party DOCX/PDF runtime dependency intended; actual APK delta still unmeasured | Not measured; ZIP/XML caps and per-photo decode required | Project-authored code; dependency licenses limited to AndroidX/platform | Explicit `FOTO_LIST`/grid blocks paginate in our engine; must be tested | Deliberately limited semantic subset; does not preserve arbitrary Word styling | Native PDF rendering, but whole-document memory behavior must be measured |
| Internal JSON/block template only | Strongest control over app-owned model | Smallest path; parser not included | Predictable, not measured | Project-authored | Straightforward through repeated blocks | Deterministic app-owned layout | Native PDF possible; **not** DOCX import on its own |
| PDF positional template | PDF backend dependent | Unmeasured | Unmeasured | Depends on selected PDF engine | Coordinates can be repeated by a custom engine | Can preserve chosen page geometry, but editable DOCX fields are lost | PDF writing is possible, but this is not an editable Word-template path |

**Conclusion:** No library has yet met the required Android, APK, memory, layout, offline, and licensing proof. The table distinguishes known upstream feature claims from unmeasured project compatibility. The internal schema is canonical only as the conversion target, not a replacement for DOCX import.

## Candidate Runtime and Toolchain

All candidates below were checked against official release/compatibility documents on 2026-10-24; none is built in this repository. This draft deliberately targets the stable SDK channel: API36 + Compose BOM 2026.06.01 (Compose 1.11.4), rather than current BOM 2026.09.00, which maps Compose 1.12.1 and requires the API37 Preview SDK package. Re-evaluate when API37's SDK package enters the stable channel.

| Candidate | Version | Evidence |
|---|---:|---|
| Kotlin Gradle Plugin / Kotlin | 2.4.21 | [Kotlin compatibility matrix](https://kotlinlang.org/docs/gradle-configure-project.html#apply-the-plugin) |
| Android Gradle Plugin | 8.13.2 | [AGP 8.13 release notes](https://developer.android.com/build/releases/agp-8-13-0-release-notes); supports API36.1, requires Gradle8.13/JDK17 |
| Gradle Wrapper | 8.13.0 | AGP8.13 minimum/default; within KGP 2.4.21's published Gradle range |
| JDK | 17 | AGP8.13 minimum/default |
| Compile SDK candidate | API36 stable | [SDK platform release notes](https://developer.android.com/tools/releases/platforms) |
| Android SDK Build Tools | 35.0.0 | AGP8.13 default |
| Compose BOM / Compose UI / Material 3 | 2026.06.01 / 1.11.4 / 1.4.0 | [Published BOM POM](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/2026.06.01/compose-bom-2026.06.01.pom) · [Material 3 releases](https://developer.android.com/jetpack/androidx/releases/compose-material3) |
| CameraX / Room | 1.6.2 / 2.8.5 | [CameraX](https://developer.android.com/jetpack/androidx/releases/camera) · [Room](https://developer.android.com/jetpack/androidx/releases/room) |
| DataStore Preferences / WorkManager | 1.3.0 / 2.12.0 | [DataStore](https://developer.android.com/topic/libraries/architecture/datastore) · [WorkManager](https://developer.android.com/jetpack/androidx/releases/work) |

Build evidence: AGP8.13.2 + Gradle8.13 + JDK17 + API36 passed with KGP2.3.21; the KGP2.4.21 trial failed in D8/R8 Kotlin-metadata processing and is not selected. Compose BOM2026.06.01 resolves Compose UI1.11.4 and Material3 1.4.0. WorkManager2.12.0 is stable and requires minSdk24; API24 is the provisional implementation floor, pending device-fleet validation. Keep targetSdk/Play policy open until release checks. Revalidate any dependency or target change before shipping.

## Proposed Boundaries and Data Flow

1. Compose screens observe state exposed by ViewModels/use cases; they do not call CameraX, Room, ZIP, Bitmap, or PDF APIs directly.
2. `ReportSessionManager` owns active report identity and serializes create/switch/delete with capture/export. A confirmed delete is blocked while a related job is nonterminal; after cancel/finish, mark `DELETE_PENDING`, remove named app-owned media/snapshots/private output idempotently, and retain tombstones on failure. External picker sources and completed SAF PDFs remain untouched. Each capture pins its report ID and the metadata commit rechecks that report.
3. `CameraCore` writes captured bytes to a private temporary source, finalizes the immutable file, then commits `Photo` metadata. The user sees success only after both source and metadata are durable.
4. `PhotoRepository` owns original, derivative, EXIF orientation, hash, processing status, order, and versioned `PhotoPlacementV1`. One sampled derivative is decoded at a time.
5. `TemplateImporter` validates the ZIP package through one strict canonical OPC-name/relationship resolver, enforces actual-byte/XML/image-dimension caps, bounds-only probes/sampled decodes supported images, and returns a normalized `TemplateDocument` or sanitized structured diagnostics.
6. `TemplateEngine` resolves scalar placeholders and photo-category rules to schema-versioned blocks. A separate immutable template content revision/hash is pinned by reports and exports. Report-level resolved watermark config is copied from template defaults at report creation. `LayoutEngine` and `PaginationEngine` create one immutable `LayoutPlan` including the saved per-photo placement, shared by Compose preview and PDF renderer.
7. `ExportJob` snapshots report revision, exact canonical template definition/content revision/hash, complete photo IDs/order/placement, mappings, and resolved watermark config. WorkManager runs user-started exports off-main and continues background work through a foreground progress/cancel notification with target-appropriate `dataSync` type. It writes/verifies private PDF and persists `AWAITING_DESTINATION` before the user selects a SAF target. For a deferred copy, retain only returned read/write flags after `takePersistableUriPermission` succeeds; if the provider does not grant persistence, copy promptly while its temporary grant is valid and do not queue that copy. Lost/revoked access enters `DESTINATION_PERMISSION_REQUIRED`; retain the verified PDF, and mark `SUCCEEDED` only after a successful closed copy.
8. `PdfExportEngine` adds the mandatory footer to each page after template content. A template cannot supply or remove it.

## DOCX-to-PDF POC Plan

The POC must test the actual Android package, not only a desktop conversion script.

### Valid fixture

- A generated editable `.docx` with a simple header, one small logo image relationship, a two-column metadata table, and scalar placeholders.
- Repeated photo placeholders: `{{FOTO_SEBELUM}}`, `{{FOTO_LIST}}`, `{{FOTO_GRID:2}}`, `{{FOTO_SESUDAH}}`.
- Twenty deterministic JPEGs: 10 portrait and 10 landscape, distinct image identifiers, EXIF-rotated examples, plus dummy report metadata and categories.
- Fixture includes enough content to force multiple pages; page size starts at A4 portrait. Complex Word features are not introduced by the POC.

### Invalid fixtures

- ZIP missing required OPC/Word parts; corrupt XML; unknown token; external relationship; path or encoded/canonical-name alias; excessive entries/expanded bytes; oversized-dimension/invalid image; malformed image relationship; unsupported floating/text-box object.
- Expected result: categorized rejection/warning, no partial template persisted, app remains usable, no external entity/network access, no raw file/token/XML/URI/coordinate data in persisted errors or release logs.

### Emulator evidence required

- Build/install/launch APK on official Android Emulator; import valid DOCX while airplane mode is on; map photo categories; preview; export; open PDF.
- Verify every expected photo ID/order and saved placement/crop; no overlapping photo/table/header/footer; each PDF page carries the required footer; invalid fixtures fail safely.
- Capture app screenshot, `adb logcat` evidence, output PDF bytes and page count, exact build/dependency tree/APK size, peak Java/native/PSS memory, elapsed time, and failure/cancel/restart behavior.
- Repeat performance runs at 10, 50, 100, and 300 photos. Compare candidate parser/runtime branches only when they can be compiled on the same emulator/toolchain. Record both raw library JAR sizes and actual APK deltas; do not infer one from the other.
- Keep numeric performance budgets open until a named emulator profile and baseline exist; then define pass limits before the run.

### Current POC result

**POC result (strict-footer run 2026-10-24):** official API36 x86_64 AVD, airplane mode on. The bounded importer parsed the BMAD sample and mapped 20 mixed synthetic photos into a 9-page, 154,876-byte PDF. Final 9/9 instrumentation verified page count and zero pixel mismatches between each PDF footer mask and the exact-phrase reference; manual review found no visible overlap. The 10/50/100/300 synthetic scale matrix was characterized on this one AVD. This proves one documented template profile only, not broad Word fidelity or device-independent performance. Physical Infinix testing is limited to minimal app UI; physical DOCX/PDF remains untested.

## Risks and Open Decisions

- Bounded OOXML parsing still has package-security, canonical-name/relationship resolution, image-dimension/decode, run-splitting, and layout edge cases; caps/compatibility are proposals until fixtures and emulator evidence exist.
- `PdfDocument` can retain page data until serialization; processing images sequentially does not prove bounded total PDF memory.
- A user-supplied template may depend on Word features outside the semantic subset; reject clearly rather than flatten silently.
- App-private media uses device storage. Storage exhaustion, cloud-backup and device-to-device exclusion, URI grant recovery, location/EXIF consent, and confirmed deletion cleanup require explicit tests; no automatic original deletion.
- Export continuation relies on WorkManager foreground execution and a target-appropriate `dataSync` service type/notification; manifest, notification-denial, cancel, system-stop, and restart behavior remain untested.
- The tested Android build stack is KGP2.3.21/AGP8.13.2/Gradle8.13/JDK17/API36/Build Tools35.0.0/Compose BOM2026.06.01. KGP2.4.21 failed in D8/R8; release toolchain and current Play target policy remain to be revalidated.
- No target-device profile, user-research metrics, or brand assets exist. These do not block POC design but do block final UX/release claims.