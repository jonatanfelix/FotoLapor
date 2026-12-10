# FotoLapor UI Design Contract — Owner Reference Lock

**Status:** Approved design direction for isolated implementation; final visual approval remains pending.  
**Reference:** `docs/design-reference/OWNER_UI_REFERENCE.png` (latest owner board; supersedes the older five-tab experiment).  
**Scope:** Template Library, starter flow, bounded visual builder, full template preview, saved templates, and primary navigation. This file is imported by `.omp/AGENTS.md` so future OMP sessions do not need the owner to repeat the contract.

## Product invariants

1. The app stays native Kotlin + Compose, offline-first, and deterministic.
2. Four primary destinations, in order: **Beranda | Proyek | Template | Pengaturan**. The middle camera control is a contextual action, not a fifth destination. The internal report list remains reachable from Home/Project but is not a fifth tab.
3. A camera action must identify the active Report target. It must not silently create or select a different Report.
4. Template design and Report fill are separate: changing a template label/layout edits a template revision; entering Budi Santoso or a job title is Report data.
5. Previewing a template creates no Report and changes no user data.
6. Keep the existing `LayoutPlan`, `TemplatePagePreviewRenderer`, `ProductPdfExporter`, CameraX, Room schema, immutable template revisions and mandatory exporter-owned footer. No destructive migration, PDF-engine swap, or camera rewrite.
7. Keep the existing Free limit: at most three stored custom templates available for selection; templates and Reports remain reusable as currently implemented. Never delete existing templates automatically.
8. DOCX remains a separate bounded-import route; compatibility expansion is deferred. Settings content is out of redesign scope.
9. Do not expose unsupported editor controls as if they worked. Current supported block kinds: Header, Logo, Text, Field, Photo List, Photo Grid, Table, Notes, Signature and Company Footer. The FotoLapor footer remains system-owned and cannot be removed. `Checklist` is not currently a custom block and must not be represented as working.

## Visual system

- Material 3; white/off-white surfaces; emerald primary; navy/dark-slate text. No new blue primary.
- Consistent 8dp spacing rhythm, rounded cards (12–20dp), calm elevation and readable contrast.
- Minimum interactive target 48dp; expandable containers at 200% font scale; respect safe drawing insets and keyboard.
- Use Indonesian labels throughout. Prefer `Proyek`, not `Project`; use `Pratinjau`, `Gunakan template`, `Duplikasi & edit`, `Simpan template`, `Tambah blok`, `Naik`, `Turun`, `Hapus`.
- Show loading, empty, success, and failure states. Never announce save success before store persistence and reload succeed.

## Single synthetic preview dataset

Use only for template-preview/builder UI and tests; label `DATA CONTOH — tidak disimpan sebagai laporan`.

- Template: **Inspeksi Gudang**
- Document title: **LAPORAN INSPEKSI GUDANG**
- Petugas: **Budi Santoso**
- Tanggal: **29 Oktober 2026**
- Lokasi: **Gudang A, Palembang**
- Photo captions: **Area Masuk**, **Rak Penyimpanan**, **Area Pengepakan**
- Checklist concept labels (display only where the underlying built-in template supports it): **Kebersihan**, **Keamanan**, **Kondisi Rak**
- Notes: **Ada 1 temuan minor untuk ditindaklanjuti.**
- Every actual PDF page footer: **Generated with FotoLapor**, rendered by the exporter, not by a removable template block.

This synthetic dataset must never be inserted into the user's Room database or used as a production default.

## Screen contract

### 1. Template Library

- Two clear collections: **Template Bawaan** and **Template Saya** (tabs or equivalent one-tap segmented switch).
- Search is available; category filters apply to built-ins and do not hide custom templates unexpectedly.
- Each item exposes name, purpose, design cues and a document thumbnail rendered from the same supported layout/preview path rather than generic “Foto” boxes.
- Free counter reflects persisted, selectable custom templates, `0/3` through `3/3`.
- Tapping an item opens preview first. A user can use a template or duplicate/edit it from its preview or the create flow.
- DOCX import remains a separately labelled action and is not represented as a replacement for the in-app builder.

### 2. Start a custom template

- Explicit choices: **Mulai dari kosong** and **Duplikasi template bawaan**.
- Blank start creates only an unsaved editor draft; it does not persist a template until the user saves.
- Duplication creates an editable custom draft based on supported headings/fields/layout. Disclose if source-specific category automation is not preserved; never claim a full behavioral clone when the schema cannot represent it.

### 3. Visual Template Builder

- The real rendered document page is the dominant element, about 75–85% of available content width in portrait, with readable page navigation and a persistent save action.
- Show `DATA CONTOH`; the page derives from the current unsaved editor state via existing `LayoutPlan`/`TemplatePagePreviewRenderer`.
- A block can be selected through an accessible block list. Page hit-testing is not required unless stable source-block IDs are added to layout elements in a future, separately tested change.
- Block list and properties open in bounded bottom sheets. Provide supported properties, `Tambah Blok`, `Naik`, `Turun`, `Hapus`, cancel/back and unsaved-change handling.
- All editing remains within existing `CustomTemplateDocumentFactory` validation. Invalid/unsupported blocks give an actionable error; no arbitrary canvas/JSON UI.
- Editing a saved template persists a new immutable revision. Existing Reports remain pinned to their original revision.

### 4. Full Template Preview

- Larger readable page, page `N / total`, bounded zoom controls, previous/next, sample values/photos, `DATA CONTOH` label, `Gunakan template` action.
- Use the same `LayoutPlan` and `TemplatePagePreviewRenderer` as export; no parallel layout rules.
- Preview is read-only and does not create a Report.

### 5. Template Saya / saved templates

- Existing persisted templates show real document thumbnail, name/revision, and working `Gunakan`, `Pratinjau`, `Edit`, `Duplikasi`, and `Hapus` where supported.
- Use existing store and revision API. Re-read storage before showing saved-state confirmation.
- `3/3` disables creation/import that would add another saved template, but does not affect built-ins, existing Reports, or historical pinned revisions.
- Soft delete must not break reports pinned to the deleted source revision.

## Evidence and scope boundaries

- Final acceptance requires actual API36 emulator screenshots at 100% and 200% font scale and focused UI/instrumentation tests. A successful build alone is insufficient.
- Capture screenshots of the five target flows and inspect them visually. `test-results/ui-quality/before/` contains baseline runtime screenshots; after screenshots must come from the current APK running on the API36 AVD.
- Inspect a PDF only when generated through the current real product exporter with a known fixture. Do not substitute a static mockup or template-page screenshot for PDF output.
- Final visual approval, formal V1 Gate 2 closure, physical-device validation and other BMAD gates are separate statuses and remain open unless their own evidence and approvals exist.
