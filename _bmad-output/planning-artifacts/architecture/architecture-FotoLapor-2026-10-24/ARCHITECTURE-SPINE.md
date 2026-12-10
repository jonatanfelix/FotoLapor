---
name: FotoLapor Android
type: architecture-spine
purpose: build-substrate
altitude: initiative
paradigm: Offline-first layered architecture with ports at Android platform boundaries
scope: FotoLapor native Android MVP, FR-1 through FR-18
status: approved
created: 2026-10-24
updated: 2026-11-06
binds:
  - "FR-1–FR-18"
  - "NFR offline, memory, privacy, integrity, security, accessibility, and product-scope exclusions"
sources:
  - ../prds/prd-FotoLapor-2026-10-24/prd.md
  - ../ux-designs/ux-FotoLapor-2026-10-24/DESIGN.md
  - ../ux-designs/ux-FotoLapor-2026-10-24/EXPERIENCE.md
companions:
  - ARCHITECTURE-PROPOSAL.md
  - ADR-001-docx-import.md
  - ADR-002-pdf-rendering.md
  - ADR-003-local-storage.md
  - TEMPLATE-ENGINE.md
  - DOCX-COMPATIBILITY.md
  - WORD-TEMPLATE-GUIDE.md
  - examples/FotoLapor-Contoh-Template.docx
  - DATA-MODEL.md
  - RISK-REGISTER.md
  - TEST-STRATEGY.md
  - IMPLEMENTATION-ROADMAP.md
  - DECISION-LOG.md
  - reviews/review-spine-rubric-summary.md
---

# Architecture Spine — FotoLapor Android

## Design Paradigm

Offline-first layered Android application. UI observes application/domain state; use cases coordinate mutations; domain rules do not depend on Android or storage; Room/file and Android CameraX/SAF/WorkManager adapters implement the boundaries. There is no network/synchronization layer. The single-process app is one Gradle module until code proves a module boundary useful.

## Invariants & Rules

### AD-1 — Local data is the only source of truth [ADOPTED]

- **Binds:** FR-1–FR-4, FR-8–FR-18
- **Prevents:** UI screens reading different copies or adding accidental network dependence.
- **Rule:** Reports, templates, photo metadata, and export state are read from local repositories backed by Room or app-private files. No network, account, cloud, sync, AI/ML/LLM, advertising, analytics, or telemetry path/SDK exists in MVP, including local/offline implementations. Changing these exclusions requires explicit product-scope approval. UI observes repository state; it never reads files/Room directly.

### AD-2 — Foto Asli is immutable [ADOPTED]

- **Binds:** FR-3–FR-7, FR-16, NFR reliability/integrity
- **Prevents:** compression, rotation, watermark, retry, or cleanup from corrupting evidence.
- **Rule:** Capture/import writes a durable source file and records its reference. Decode/EXIF correction, compression, and optional metadata watermark produce separate Turunan Foto. No automatic path overwrites or deletes Foto Asli. A failed DB link is surfaced/reconciled; it is not hidden by deleting source bytes.

### AD-3 — Template meaning is a versioned internal model

- **Binds:** FR-1, FR-8–FR-12
- **Prevents:** built-ins, imported DOCX, preview, and export interpreting template rules differently.
- **Rule:** Built-ins and imported templates compile to the same internal Template schema with `schemaVersion` as format version. Semantic template content has a separate immutable `contentRevision` and canonical-definition hash; edits create a new revision. Reports/jobs pin and retain the exact revision/hash, and export snapshots contain or resolve that exact normalized definition. Preview/export never reparse DOCX or resolve a mutable “latest” template.

### AD-4 — DOCX import is a bounded adapter, not a Word renderer

- **Binds:** FR-10–FR-12, NFR DOCX security
- **Prevents:** claims of universal Word compatibility and unbounded ZIP/XML processing.
- **Rule:** `TemplateImporter` accepts only the declared OOXML subset. One strict canonical ASCII OPC resolver is used for entry-name validation, relationship resolution, and ZIP lookup; do not extract arbitrary paths. Meter actual bytes, reject external relationships/entities, and preflight raster dimensions before sampled decode. Apply documented package/XML/media/decode limits; return a validated model or sanitized structured errors and never persist a partial template. Library choice remains provisional until Gate 2 emulator evidence.

### AD-5 — One Layout Plan drives preview and PDF

- **Binds:** FR-6, FR-11, FR-13–FR-15
- **Prevents:** preview/export divergence, duplicate pagination rules, and template-controlled branding.
- **Rule:** `TemplateEngine` creates content blocks; `LayoutEngine` and `PaginationEngine` produce one immutable Layout Plan for Compose preview and PDF. Per-photo placement/crop choices are resolved from persisted `PhotoPlacementV1` in that same plan. Layout reserves the footer band on every page; the app footer is emitted after template content and is not user-editable. `Report.photoWatermarkConfig` is authoritative: template defaults are copied once at report creation, and preview/PDF consume that same resolved snapshot.

### AD-6 — Export is a durable job over a stable report revision

- **Binds:** FR-16, NFR responsiveness/reliability
- **Prevents:** main-thread image/PDF work, lost progress, or a half-written file marked successful.
- **Rule:** Export runs off the main thread with persisted status/progress and a stable snapshot of report revision, exact template definition/revision/hash, complete photo order, per-photo placement, and resolved watermark settings. WorkManager promotes a user-started export to a long-running foreground worker when it continues outside the app, with a progress/cancel notification and the `dataSync` service type where required; force-stop/OS interruption is recovered from the saved snapshot. Render sampled images sequentially into private output; verify before `AWAITING_DESTINATION`. Picker dismissal preserves output; lost SAF access enters `DESTINATION_PERMISSION_REQUIRED`; only successful closed destination copy is `SUCCEEDED`.

### AD-7 — Branding and photo metadata watermark are separate [ADOPTED]

- **Binds:** FR-7, FR-15
- **Prevents:** user template or photo-watermark options removing mandatory PDF branding.
- **Rule:** PdfExportEngine unconditionally draws `Generated with FotoLapor` once on every final PDF page in reserved space. Photo metadata watermark is a separate optional renderer applied only to a Turunan Foto. No template setting or user preference can disable the branding footer.

### AD-8 — Android file and permission boundaries are narrow

- **Binds:** FR-2, FR-4, FR-18, NFR privacy
- **Prevents:** broad storage access, accidental location capture, and backup of private work evidence.
- **Rule:** Use Photo Picker/SAF for user-selected input and SAF `CreateDocument` for output. Treat each SAF URI as a revocable capability; never treat a URI string as authorization. For deferred destination copy, call `takePersistableUriPermission` only when the result grants persistability, using only returned read/write flags; store the exact mode flags successfully retained and release them on terminal completion/cancellation. If persistence is unavailable/fails, do not enqueue a deferred copy: copy promptly while the temporary grant is valid or request a new destination. Re-open before durable retry and require a new destination if access is lost. Request camera only when opened. Exclude reports, photos, templates, Room/files, export snapshots, settings, and private outputs from cloud backup and device-to-device transfer by default until explicit owner-approved policy; verify concrete rules. Do not request broad storage or internet permission.

### AD-9 — Active report changes serialize with capture

- **Binds:** FR-1, FR-3, FR-16
- **Prevents:** captures committing to a deleted/stale report or two units disagreeing about active session state.
- **Rule:** `ReportSessionManager` owns active-report changes and serializes deletion with capture/export. Confirmed delete deactivates/marks the report `DELETE_PENDING` before rejecting new capture/export. Do not offer delete while a job is nonterminal; cancel/wait for it first. The confirmation explicitly names FotoLapor-owned originals, derivatives, snapshots, and private output to be removed; external source files and PDFs already copied through SAF remain untouched. A durable cleanup queue retries file failures while retaining the tombstone; only after all app-owned references are removed are report/photo/job rows and unreferenced template revisions released. Never perform this cleanup automatically.

### AD-10 — GPS sources and visible watermark require separate consent

- **Binds:** FR-5, FR-7, FR-18, NFR privacy
- **Prevents:** permission denial being bypassed by EXIF GPS or location leaking through derivatives/PDF by default.
- **Rule:** Per-report device-GPS and EXIF-GPS source opt-ins are independent and default off; device GPS additionally requires Android permission. GPS watermarking is a separate default-off choice. Re-encoded derivatives strip EXIF GPS; revocation clears cached coordinates and regenerates derivatives, never modifying the immutable original.

### AD-11 — Diagnostics use a safe allowlisted boundary

- **Binds:** FR-10, FR-16, FR-18, NFR security/privacy
- **Prevents:** parser/provider exceptions leaking filenames, URIs, paths, XML, user tokens, coordinates, captions, or report data into logs/history.
- **Rule:** A central `SafeDiagnosticMapper` emits stable error codes, allowlisted package-part IDs, and sanitized user actions. Raw exception strings/stack traces are not persisted or release-logged; debug traces are build-gated and redacted. Exact unknown placeholder text may appear only transiently in the import preview for user correction.

### AD-12 — Compose surfaces meet the accessibility floor

- **Binds:** NFR-8, UX-DR1–UX-DR14
- **Prevents:** a screen or reusable component bypassing accessibility contracts carried only by UX copy.
- **Rule:** Every Compose surface and interactive component uses meaningful TalkBack labels/roles, minimum 48dp targets, textual/non-color-only state, scalable system text, visual/focus/read order, and non-drag alternatives for reorder/crop. Capture/export announcements are concise and non-repetitive; verify critical flows with accessibility checks and TalkBack exploration.

## Consistency Conventions

| Concern | Convention |
|---|---|
| IDs / ordering | Stable IDs; AUTO photo order is `(captureTimeUtc ?: importedAt, photoId)`; MANUAL persists a complete unique contiguous sequence, and new photos append by commit order. Layout consumes this order without sorting again. |
| Data & files | Room stores structured metadata; app-private files store immutable originals, derivatives, exact immutable template revisions, snapshots, and temporary exports. Explicit user deletion is a durable, confirmed cleanup state; no automatic original deletion. Persist relative app-owned paths, not transient external content URIs as the only durable copy. |
| State & mutation | Repository/use-case boundary owns writes; `ReportSessionManager` serializes active-report changes/capture/delete; every placement mutation increments report revision; deletion waits for export references and retains a tombstone until cleanup succeeds; no UI direct DB/file access. |
| Templates | Schema version is format only; content revisions/hashes are immutable and pinned by reports/jobs; unknown tokens and unsupported blocks are structured validation findings. |
| Layout | Page units/content geometry, `PhotoPlacementV1`, and per-report watermark config resolve once into the immutable Layout Plan/export snapshot; preview/PDF do not paginate, crop, or resolve watermark precedence independently. Branding footer geometry is reserved and fixed by export engine. |
| Errors / logs | `SafeDiagnosticMapper` maps to stable codes and allowlisted part IDs; no raw user/file/provider data in persisted errors or release logs. |
| Location | Device GPS and EXIF GPS are distinct default-off report opt-ins; GPS watermark is separately default off; derivatives are re-encoded without EXIF GPS. |
| Preferences | DataStore is limited to small settings; Room owns reports/templates/photos/jobs. |
| Dependencies | Add only a measured need; review licenses, transitive graph, merged manifest, APK delta, and runtime compatibility before adoption. No AI/ML/LLM, ads, analytics, or telemetry SDK/path is allowed in MVP. |

## Stack

Stable-channel candidate stack checked 2026-10-24; versions are provisional and not built or locked in a project version catalog.

| Name | Version |
|---|---|
| Kotlin Gradle Plugin / Kotlin | 2.3.21 |
| Android Gradle Plugin | 8.13.2 |
| Gradle Wrapper | 8.13.0 |
| JDK | 17 |
| Android SDK Platform (compile candidate) | API 36 stable |
| Android SDK Build Tools | 35.0.0 |
| Jetpack Compose BOM | 2026.06.01 |
| Compose UI / Material 3 | 1.11.4 / 1.4.0 (BOM-managed) |
| CameraX | 1.6.2 |
| Room | 2.8.5 |
| DataStore Preferences | 1.3.0 |
| WorkManager | 2.12.0; minimum supported API24 (provisional pending device-fleet validation) |
| PDF POC backend | Android `PdfDocument` (API 19+) |

Compatibility evidence: AGP8.13.2 + Gradle8.13 + JDK17 + API36 built and passed the project test suite with KGP2.3.21. KGP2.4.21 was tried and failed in D8/R8 Kotlin-metadata processing; it is not the selected baseline. Compose BOM2026.06.01 resolves Compose UI1.11.4 and Material3 1.4.0. API36 is the stable SDK baseline; API37 is not selected until its SDK channel is stable. Revalidate target API and release toolchain before distribution.

## Structural Seed

```text
app/src/main/java/.../fotolapor/
  ui/                # Compose screens, navigation, state rendering
  application/       # use cases, session and export orchestration
  domain/            # report/template/photo/layout rules and ports
  data/local/        # Room database, DAOs, entities, migrations
  data/files/        # immutable originals, derivatives, temp export
  platform/camera/   # CameraX adapter
  platform/docx/     # bounded OOXML importer and validator
  platform/pdf/      # PdfDocument renderer and SAF handoff
  platform/work/     # WorkManager worker/status observer
```

```mermaid
flowchart TD
  UI[Compose UI] --> App[Application use cases]
  App --> Domain[Domain rules and ports]
  Data[Room and private-file repositories] -. implements .-> Domain
  Platform[CameraX, SAF, WorkManager adapters] -. implements .-> Domain
  Domain --> Template[Versioned template blocks]
  Template --> Layout[Shared layout and pagination plan]
  Layout --> Preview[Compose preview renderer]
  Layout --> PDF[PDF renderer plus mandatory footer]
  PDF --> SAF[Android SAF destination]
  Data --> Local[(Room and app-private files)]
```

```mermaid
erDiagram
  TEMPLATE ||--o{ REPORT : selected_by
  REPORT ||--o{ PHOTO : contains
  REPORT ||--o{ EXPORT_JOB : snapshots
  TEMPLATE ||--o{ TEMPLATE_VERSION : migrates
```

## Capability → Architecture Map

| Capability / Area | Lives in | Governed by |
|---|---|---|
| FR-1–FR-3: report/session/offline | Application, domain, Room repositories | AD-1, AD-2, AD-9 |
| FR-4–FR-7: camera/photo/metadata/placement | CameraX adapter, PhotoRepository, WatermarkRenderer, LayoutEngine | AD-2, AD-5, AD-8, AD-10 |
| FR-8–FR-12: templates/DOCX | TemplateEngine, TemplateImporter, TemplateValidator | AD-3, AD-4, AD-11 |
| FR-13–FR-15: preview/pagination/footer | LayoutEngine, PaginationEngine, PreviewRenderer, PdfExportEngine | AD-5, AD-7 |
| FR-16: progress/recovery/export | ExportJob repository, WorkManager, PDF/SAF adapters | AD-6, AD-9, AD-11 |
| FR-17–FR-18: offline/privacy | app manifest, local repositories, SAF/permission adapters | AD-1, AD-8, AD-10, AD-11 |
| NFR-8 / UX-DR1–UX-DR14: accessibility | All Compose surfaces and shared components | AD-12 |

## Deferred

- Gate 2 formal evidence for the approved bounded OOXML profile and `PdfDocument` baseline: adversarial media/package boundaries, candidate-library measurement where needed, template fidelity, and output recovery.
- Exact DOCX structures beyond the demonstrated subset and representative user-template suitability; reject unsupported content clearly and validate before product/release compatibility claims.
- Numeric export time/RAM/PDF-size budgets after measuring a named emulator/device profile; define limits before Gate 5 runs.
- Final targetSdk/Play policy, device fleet, backup/data-extraction verification, and physical-device behavior.
- Compression quality/dimensions, fonts, paper sizes beyond the POC's A4 portrait sample, advanced layout builder, Pro billing, and multi-user/team work.
- CI, signing-key custody, release automation, and production distribution; no production deployment is in scope for this planning gate.

## Gate 1 Approval Record

Approved with conditions by the delegated Technical Project Lead after three independent Council reviews. The owner explicitly delegated autonomous decisions in this conversation. This approval covers the existing MVP architecture baseline only; it does not mark Gate 2, product implementation, quality, or release readiness complete.

Conditions: use API24 as a provisional minimum because WorkManager 2.12.0 requires API24; validate the fleet before release. Keep the DOCX importer restricted to the documented semantic profile and reject unsupported Word features; representative templates must be checked before compatibility claims. Keep backup/device-transfer exclusion as the conservative default and verify concrete rules before product data is persisted. Complete Gate 2 security/fidelity evidence and Gate 5 resource budgets before claiming those behaviors.