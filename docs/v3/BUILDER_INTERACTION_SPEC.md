# FotoLapor V3 — Builder Interaction Specification

**Status:** Implementable product contract. Screens below are design requirements, not screenshots or already-implemented UI.

## Navigation and modes

Main navigation remains four destinations: **Beranda · Proyek · Template · Pengaturan**. Camera remains a contextual action tied to a selected Report. Template design, Report fill, Report preview, and PDF export are separate modes.

### Template design mode

`Template → Bawaan/Saya → Template Detail → Gunakan | Duplikasi & Edit → Builder → Coba Isi → Simpan revisi`.

### Report fill mode

`Project → Buat Laporan → Pilih template revision → Form dari FormSchema → Foto pada Report aktif → Preview → Export PDF`.

No camera entry may create an unattached photo. Project grouping does not replace `activeReportId` as capture authority.

## Screen contracts

### 1. Template Gallery

- Tabs: Template Bawaan / Template Saya.
- Search and job categories; lazy thumbnails generated from the existing renderer/local fixtures.
- Each card shows a distinctive report thumbnail, name, intended job and a concise structural trait.
- Actions: preview, use, duplicate/edit. Tap opens preview, not an immediate form.
- Show saved custom identities `n/3`; built-ins do not count. Full-limit state explains how to edit/replace an existing identity; no silent overwrite.

### 2. Choose creation path

- `Mulai dari Template Siap Pakai` and `Mulai dari Kosong`.
- Built-in choice enters the same builder with a draft copy, not a mutation to the built-in.
- Quick Builder is the default. Advanced Builder is explicitly optional.
- DOCX remains a separate current bounded import route; it is not required for a new template.

### 3. Quick Builder — collect information

A short stepper (Identitas → Informasi → Foto & Pemeriksaan → Tampilan → Pratinjau) with good defaults and visible progress.

- Add information opens a plain-language field picker; each selection creates a stable field ID.
- Sections may be hidden/reordered without removing data from saved Reports.
- Photo groups ask for categories such as Umum / Sebelum / Proses / Sesudah or named areas; no image inference.
- Checklist items are typed values, not static sample text.
- The user can preview at any point and can choose the Advanced Builder without losing the draft.

### 4. Advanced Builder — document-first

- The page preview occupies the central area; selected block has a visible outline and selection semantics.
- A compact block/section navigator remains accessible. Drag reorder is optional; Up/Down actions are always available for accessibility.
- `Tambah` opens a bottom sheet with only supported block types.
- Tapping a preview block opens its property sheet. Editing changes the in-memory draft and rendered preview immediately.
- `Coba Isi` opens a synthetic sandbox; `Simpan` commits a new immutable revision only after validation/persistence.
- Back/navigation with unsaved edits shows Keep editing / Discard / Save Draft; no implicit data loss.
- Mandatory FotoLapor branding footer is renderer-owned and not an editable/removable block.

### 5. Coba Isi sandbox

- Uses deterministic fixture values, with visible `DATA CONTOH` label.
- Renders the same generated controls and validation rules as a real Report, but operates on an ephemeral in-memory `SandboxValues` object.
- Must not call Report creation, photo capture/import, repository writes, template save, active-report update, or exporter destination APIs.
- Optional PDF preview can render to a scoped temporary path only after the core preview is proven; temporary output is removed on exit and is never shown as a saved Report.

### 6. Report form

- Generated from the Report’s pinned revision; each control binds by `fieldId`.
- Existing standard metadata (title/date/staff/location/notes) retains current semantics and is not duplicated as arbitrary custom fields unless user explicitly adds a distinct field.
- Required/type errors appear beside the field; saving uses report ID and revision checks.
- Field values are persisted under the Report, never back into the shared Template definition.

### 7. Document preview

- Uses a shared compiler/`LayoutPlan`, with sample data for templates and actual Report values for reports.
- Page navigation, fit/zoom, clear page count. Warnings identify missing required values or unsupported layout; no silent truncation.
- Label sample content `DATA CONTOH`; use consistent nonpersonal fixture imagery.

### 8. Saved template list and revision actions

- A successful save produces a selectable entry with revision number and preview thumbnail.
- Use selects that exact revision for the new Report.
- Edit creates a new revision; duplicate creates a new identity; archive/delete must not invalidate pinned historical Reports.
- Saved status appears only after durable store success.

## State model

`DraftClean → DraftDirty → Validating → Persisting → Saved(revision,hash)`.

- Validation failure: `DraftDirty` plus actionable inline issue.
- Persistence failure: `DraftDirty`, visible retry; never `Saved`.
- Cancel from `DraftDirty`: confirm discard or return.
- Report values follow their own state and repository transaction; template save cannot mutate report data.
- Revision conflict: preserve the draft, show conflict, reload/duplicate options; never replace another revision.

## Accessibility and responsiveness

- 48dp minimum main controls; labels announced with field type/required state.
- Every drag action has Move up/down custom semantics.
- `Back`, keyboard, TalkBack and font scale do not rely on color alone.
- Validate 100%, 130%, and 200% font scale plus smallest supported viewport before declaring visual acceptance.

## Data-flow invariant

```text
TemplateRevision(FormSchema, LayoutSchema)
  ├── generated Report form → values scoped by reportId + fieldId
  └── shared layout compiler + values + ordered photos → LayoutPlan → preview / existing PDF exporter
```

Template editing never mutates Report values. `Coba Isi` never persists a Report. The PDF footer stays outside user-authored layout data.
