# FotoLapor Test Strategy — Draft

**Status:** planned; no Android application or emulator is currently available.  
**Principle:** no Gate is PASS without an executable APK and observed changed-path behavior.

## Test Layers

| Layer | Purpose | Examples |
|---|---|---|
| Pure JVM unit tests | Deterministic domain logic without Android | placeholder recognition, unknown tokens, category mapping, sort precedence, schema migration, page-flow/pagination constraints, duplicate warnings |
| Room/file integration | Persistence invariants and failure recovery | report/photo relation, revision increments, transactional ordering, file-first commit, orphan handling, low-storage errors, Room migrations |
| Android component tests | Real platform behavior | CameraX capture, EXIF rotation, Photo Picker/SAF URI access, permission denial, `PdfDocument` output, `PdfRenderer` page readback, WorkManager retry/progress |
| Emulator end-to-end | User-visible acceptance | build/install/launch, airplane-mode report flow, import/preview/export, PDF opening, screenshots, `adb logcat` inspection |
| Device pre-release | Manufacturer and physical camera variability | camera lifecycle/orientation, storage pressure, background restrictions, actual photo detail, permission and sharing behavior |

## Gate 0 — Environment Smoke

1. Verify JDK17, Gradle wrapper 8.13.0, stable SDK API36 platform, Build Tools35.0.0, platform-tools/ADB, official API36 emulator/system image.
2. Build a minimal native APK with candidate KGP2.4.21 + AGP8.13.2 + Gradle8.13.0 + Compose BOM2026.06.01; exact clean build, lint, and tests must pass before pinning.
3. Install with ADB, launch, take screenshot, inspect logcat, and record versions, `adb devices`, emulator API/ABI, build logs, screenshot, and APK.
4. **Pass:** APK visibly launches on official stable emulator and shell/device commands work; exact candidate build/lint/test constraints are satisfied. Tool installation alone is not PASS.

## Gate 2 — DOCX/PDF Feasibility Cases

| Test | Input/action | Observable pass condition |
|---|---|---|
| DOCX-P01 valid import | Editable sample with header/logo, table, scalar/photo tokens | Emulator shows recognized tokens/blocks and preview; template saves only after confirmation |
| DOCX-P02 repeated photos | 20 deterministic mixed portrait/landscape images with categories and dummy metadata | All expected IDs appear exactly according to mappings and order; repeats cross pages without clip/overlap |
| DOCX-P03 footer | Open every generated PDF page through `PdfRenderer` and inspect the reserved band | `Generated with FotoLapor` is visibly present once on every page and never overlaps body/template content |
| DOCX-P04 offline | Enable airplane mode before import/capture/export | Import from local fixture, layout, export, and open PDF finish without network calls |
| DOCX-P05 watermark consistency | Set template defaults, create a report, override per-report config, then preview/export | Template default is copied once; report override in one frozen snapshot is identical in preview/PDF; mandatory footer remains independent |
| DOCX-N01 not a DOCX | Rename plain text or wrong ZIP to `.docx` | Clear `NOT_DOCX`/corrupt diagnostic; no template persisted |
| DOCX-N02 malformed package/XML | Missing required OPC part, corrupt XML, duplicate part | Clear rejection; app remains usable; source untouched |
| DOCX-N03 unknown token | Insert `{{CUSTOM_FIELD}}` | Exact token shown; save blocked until source is corrected/re-imported |
| DOCX-N04 unsafe ZIP/XML | traversal/canonical alias, external relationship/entity, excessive actual bytes/entries/expansion ratio | Reject before unbounded processing; no network access, crash, or partial template |
| DOCX-N05 unsupported Word feature | text box, floating image, nested table, multi-section layout | Specific unsupported feature shown; no silent drop or false fidelity claim |
| DOCX-N06 oversized embedded image | Tiny compressed PNG/JPEG with over-limit dimensions/pixels; malformed/truncated image; many media parts | Reject from bounds-only preflight or sampled decode within the provisional cap; controlled error, bounded measured memory, no template write |

| PDF-P01 real file | Generate and open PDF in Android viewer/PdfRenderer | All pages render; nonzero valid file and page count recorded |
| PDF-P02 crash/retry | Kill app during render; relaunch and retry | Report/photos remain; job state is visible; retry generates from one stable revision; no partial file is called successful |
| PDF-P03 SAF interruption | Fail destination stream during copy | Job reports failure; temporary/source data retained; no false share action |
| PDF-P04 revoked SAF capability | Kill/reopen or revoke destination URI grant before retry | Job enters `DESTINATION_PERMISSION_REQUIRED`; user can choose a new destination; private complete PDF and originals remain; no share/success state |
| PDF-P05 template revision pinning | Create report/export snapshot with photo order/placements, then edit custom template before retry | Retry and preview/export use the same immutable template content revision/hash, complete photo order, and `PhotoPlacementV1` values as the saved snapshot |
| PDF-P06 background/cancel/recovery | Start export with notifications allowed and background app; cancel from notification. Repeat with notification permission denied, then process death/reopen | WorkManager foreground execution follows declared API/target FGS type; visible notification includes progress/cancel when allowed; in-app state remains available; cancel/stop leaves no partial success; retry uses the same snapshot |
| PDF-P07 SAF grant lifetime | Select a destination whose result returns persistable read/write flags, retain only those flags with `takePersistableUriPermission`, reboot/reopen, copy, then release on terminal state. Repeat with a provider that returns no persistable grant or retention failure | Deferred copy is queued only after persistence succeeds; otherwise copy is attempted while the temporary grant is valid. Interruption/revocation enters `DESTINATION_PERMISSION_REQUIRED`, retains the verified private PDF, and never reports success/share |


The sample's existing ZIP/XML package check is only a local fixture smoke test. It is not DOCX-P01 and does not prove Microsoft Word or Android import compatibility.

## Core Functional Test Cases

- `CORE-01`: launch airplane-mode, create report from each of 8 built-ins, resume after app restart.
- `CORE-02`: capture multiple photos; every successful capture binds to current active report without reselecting.
- `CORE-03`: test EXIF orientations, missing EXIF, corrupt image, exact-hash duplicate; duplicates remain user-controllable.
- `CORE-04`: edit order/category/caption and `PhotoPlacementV1` crop/focal point with missing capture timestamps; close/reopen; AUTO uses importedAt fallback/stable ID; MANUAL stores complete order, later photos append by commit order, and crop/position is identical in preview/retry.
- `CORE-05`: import a local Photo Picker/SAF item and verify original source remains unchanged; simulate unavailable external provider.
- `CORE-06`: verify camera permission is just-in-time; deny camera and device location independently; capture continues without GPS; import geotagged images with EXIF-GPS opt-in off/on and verify behavior.
- `CORE-07`: save three custom templates; fourth is rejected with a clear choice; built-ins remain unlimited.
- `CORE-08`: export and inspect footer every page; attempt template/custom footer disable and verify branding remains.
- `CORE-09`: fill/deny storage where possible; verify visible error and no automatic original deletion.
- `CORE-10`: inspect merged manifest plus backup/data-extraction rules for every Room database/sidecar and app-private report/export path; cloud backup and device-to-device transfer stay excluded unless explicitly approved.
- `CORE-11`: inject parser/IO/provider errors containing filename, URI, path, XML/token text, GPS, and provider message; verify persisted and release-visible diagnostics contain only safe codes/allowlisted identifiers, while unknown placeholders remain visible only in the import preview.
- `CORE-12`: delete the active report while a capture is starting/finishing; active session deactivates first, no photo commits to deleted ID, any source is preserved/reconciled, and the UI exposes the inactive recovery state.
- `CORE-13`: edit a custom template after creating a report; the report and export job continue to resolve the exact pinned content revision/hash.
- `CORE-14`: change per-report watermark settings after template selection; preview and PDF use the same snapshot and template defaults do not override the report.
- `CORE-15`: confirm photo/report deletion while jobs are nonterminal and terminal; block until finish/cancel, then expose exact app-owned deletion scope; cleanup is idempotent and remains `DELETE_PENDING` after injected failure; external source bytes and completed SAF PDFs remain unchanged.

## Performance and Reliability Matrix

Run 10, 50, 100, and 300 photos with recorded image count, source dimensions, mixed orientation, emulator API/ABI/RAM, app/build versions, and airplane-mode state. For each run capture:

- peak Java heap and process PSS (including native/image memory);
- total export time and per-stage time (import, decode/derivative, layout, PDF, SAF copy);
- PDF page count and bytes;
- order/missing/duplicate-photo integrity;
- progress visibility, UI responsiveness, crash/ANR/logcat, cancellation, app restart, and recovery;
- behavior when available storage approaches zero.

Do not assign numeric pass budgets without a named device profile. Set RAM/time/PDF-size thresholds after the first baseline and before Gate 5, then repeat consistently. Test explicitly that no step retains all full-resolution bitmaps simultaneously.

## Test Tools and Evidence

- JUnit for pure JVM/core tests; Android instrumented tests for platform integration; Compose UI tests only for critical user-visible flow.
- Official Android Emulator + ADB is baseline. Maestro is not installed or required; assess only after emulator path is stable.
- Store logs/screenshots and fixture manifests outside production data; redact file paths, GPS, captions, photo bytes, raw DOCX tokens/XML, URIs, and provider exception text from persisted and release logs.
- Do not add test-only runtime SDKs unless they provide a specific tested capability. Audit license and APK impact.
- Keep a reproducible fixture manifest: file SHA-256, orientation, category, expected order, expected placeholder mapping, and generated PDF page checks.

## Current Verification Status

No APK build, Android test, emulator run, screenshot, logcat, PDF page rendering, memory/performance run, permission test, or POC import has occurred. Gate 0 is blocked by missing toolchain, so every Android acceptance case above remains unexecuted.