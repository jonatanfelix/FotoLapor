---
name: FotoLapor
status: draft
created: 2026-10-24
updated: 2026-10-24
sources:
  - ../../prds/prd-FotoLapor-2026-10-24/prd.md
---

# FotoLapor — Experience Spine

## Foundation

Native Android phone application using Kotlin, Jetpack Compose, and Material 3. `DESIGN.md` defines the visual identity; this document defines navigation, interaction, state, and accessibility. Capture, reports, templates, preview, and PDF work from local data without network access.

## Information Architecture

| Surface | Reached from | Purpose |
|---|---|---|
| Laporan | App launch / bottom navigation | Resume drafts, create a report, select an active session |
| Pilih Template | New Laporan | Choose one of eight built-ins or one of up to three saved custom templates |
| Detail Laporan | Laporan list / new report | Set title, date, petugas, optional location, and active report context |
| Kamera | Capture action on an active report | Take photos into that report; never ask the user to reselect the new captures |
| Foto Laporan | Active report / after capture | Review order, category, description, optional metadata watermark, and positions |
| Preview | Foto Laporan | Inspect pages and warnings before export |
| Ekspor | Preview | Generate, track, cancel/retry, save through SAF, and share a completed PDF |
| Template | Laporan / settings | Create a simple template, import DOCX, validate placeholders, preview, and save/reuse |
| Pengaturan | Navigation | Local privacy/data settings; watermark controls belong to the selected report's Foto Laporan surface |

A session belongs to a selected report. Returning from Camera preserves the same session. Switching reports is an explicit action, never an implicit side effect of opening the camera.

## Voice and Tone

Microcopy is short, direct Bahasa Indonesia. State what is saved and what action is available. Do not claim that a cloud sync, upload, or AI operation is in progress.

| Do | Don't |
|---|---|
| “Foto ditambahkan ke laporan ini.” | “Upload selesai.” |
| “Lokasi tidak ditambahkan. Anda dapat tetap mengambil foto.” | “Lokasi gagal.” |
| “Template tidak didukung: dokumen memakai objek Word yang belum didukung.” | “Format salah.” |
| “Ekspor gagal karena ruang penyimpanan tidak cukup. Foto asli tetap aman.” | “Terjadi kesalahan.” |
| “PDF tersimpan.” | “Berhasil diproses” without naming the result |

## Component Patterns

| Component | Use | Behavioral rules |
|---|---|---|
| Report row | Laporan | Shows title/date/status; tap opens detail; a draft is never removed by starting another report |
| Template selector | New report | Built-ins always available; custom count is visible; a fourth custom save is blocked with a replacement/delete choice |
| Active report header | Detail and Camera | Shows current report identity; explicit exit/switch action protects against accidental misassociation |
| Capture control | Camera | One tap captures; completed file and metadata commit to active report before success is announced |
| Photo row/grid | Foto Laporan | Reorder, category, caption, and delete are explicit; deleting a report reference never silently deletes the source file |
| Placeholder review | Template import | Lists recognized/unknown tokens and unsupported features; preview precedes Save |
| Page preview | Preview | Mirrors PDF page order and reserved footer area; warnings remain visible until resolved or explicitly accepted |
| Export status | Ekspor | Observes durable job state; success appears only after output is complete; cancel/retry preserves source data and verified output |

## State Patterns

| State | Surface | Treatment |
|---|---|---|
| No reports | Laporan | Explain how to create the first report; built-in templates remain available offline |
| Draft report | Laporan / Detail | Show saved state and return-to-session action |
| Active capture | Camera | Keep report title visible and confirm each stored capture |
| Camera permission denied | Camera | Explain permission is needed for capture; offer Android permission settings; preserve report |
| Location disabled/denied | Camera / Settings | Capture continues without GPS; never fabricate location |
| Import validating | Template | Show progress; keep source untouched; prevent duplicate submit |
| Unknown placeholder | Template preview | List exact token; do not silently drop; require correction or explicit decision before save |
| Unsupported DOCX feature | Template import | Name the feature and reject or warn according to compatibility rules; do not claim universal Word support |
| No local source bytes while offline | Photo import | Explain that this selected provider cannot supply the file offline; let user retry with a local file |
| Low storage / corrupt photo | Report / export | Identify affected item; retain originals; do not mark incomplete output successful |
| Export in progress | Ekspor | Show persisted stage/progress and cancel in-app. If the user backgrounds the app, continue through the WorkManager foreground notification with progress and cancel action; notification denial still leaves status/actions in-app |
| Export failed or interrupted | Ekspor | Persist safe error/status; after system stop/restart offer retry from the exact saved snapshot; never mark partial output successful or delete originals |
| PDF ready / awaiting destination | Ekspor | Keep verified private PDF and job state; picker dismissal returns here without rerendering |
| Destination permission required | Ekspor | Explain access was lost and request a new SAF destination; preserve the private PDF and report sources |
| Export complete | Ekspor | Show saved target and Android share action; PDF remains available through its chosen URI |

## Interaction Primitives

- Start the report before opening Camera; capture is bound to that explicit report.
- Capture is a direct action; category/caption can be completed after capture.
- Reorder/category/caption/crop changes are saved as report metadata. AUTO uses `(captureTimeUtc ?: importedAt, photoId)`; MANUAL stores a complete ordered sequence and later photos append in commit order. Photo placement uses the shared `PhotoPlacementV1`; expose pan/zoom plus accessible increment/reset controls, not gesture-only cropping.
- Back navigation from Camera/Foto Laporan returns to the same Sesi Laporan.
- Import flow is choose file → validate package/tokens → preview → save template. Failure leaves the existing template list unchanged.
- Export flow is preview → generate with progress → persist verified PDF in awaiting-destination state → choose/save through SAF → share only after successful copy. Background export has a visible progress/cancel notification; picker dismissal or lost URI permission has an explicit recoverable state.
- Deleting a photo/report requires explicit confirmation naming FotoLapor-owned originals, derivatives, snapshots, and private PDF copies to be removed; selected external source files and PDFs already copied through SAF remain untouched. Deletion waits until related export jobs are terminal/canceled. Active reports deactivate first; cleanup failures stay visible as `DELETE_PENDING` and can be retried.

## Accessibility Floor

- Every interactive control has a meaningful TalkBack label and role, including capture, reorder, category, export progress, and permission recovery.
- Touch targets are at least 48dp; critical status is communicated in text, not only color.
- System font scaling must preserve access to capture, save, cancel, and export actions.
- Focus/reading order follows the screen's visual order; dialogs and bottom sheets return focus to the initiating control.
- Do not make drag the only reorder/crop mechanism. Provide labeled move-up/move-down actions and focal-point/zoom increment/reset controls so TalkBack and keyboard users can reposition photos.
- Camera capture and export progress changes are announced without repeatedly interrupting the user.

## Key Flows

### Flow 1 — UJ-1: Raka captures and exports an offline AC-service report

1. Raka opens Laporan and selects Teknisi AC.
2. He creates a report with job title and date; the report becomes the active session.
3. He opens Camera from that report and captures before/process/after photos.
4. Each successful file appears in the same report; if location is unavailable, capture still succeeds and GPS remains empty.
5. In Foto Laporan, set categories/captions, move one photo and adjust its crop/focal point; the complete placement persists.
6. He opens Preview, reviews page boundaries and footer, then starts Ekspor with airplane mode enabled.
7. He saves the resulting PDF through SAF and shares it.
8. **Climax:** the saved PDF opens, preserves the chosen order, and contains `Generated with FotoLapor` on each page. If export is interrupted, the report/photos remain and the status offers retry.

### Flow 2 — UJ-2: Maya imports a bounded DOCX template

1. Maya opens Template and chooses Import DOCX.
2. She selects a local `.docx` through SAF.
3. FotoLapor validates the package and displays supported structure, recognized placeholders, unknown tokens, and any unsupported feature.
4. Maya maps the photo category for list/grid/before/after placeholders and checks a preview with sample metadata/photos.
5. She corrects unknown tokens or leaves the import without saving if the document is outside the supported subset.
6. **Climax:** after explicit Save, the normalized template is reusable offline and is counted against the Free limit of three custom templates.

## Open UX Questions

- No field-user observation confirms capture ergonomics, photo density, or the best default navigation.
- Brand palette/logo and light/dark default are not supplied.
- The final permission rationale and target Android API require implementation/device validation.
- Unknown placeholder handling must be tested with actual Word files; the UI must never silently replace unknown tokens.