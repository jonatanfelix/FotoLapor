# FotoLapor V3 — Data Integrity Report

**Scope:** Design/source audit and historical fixture evidence; not a user-data migration or V3 end-to-end pass.

## Existing integrity boundaries to preserve

 - Room v9 candidate stores Project, Report, Photo, and report-scoped dynamic values. `Report.projectId` is restricted; each Photo remains owned by one Report through `Photo.reportId`.
 - Report pins template ID, schema version, immutable content revision, definition SHA-256 and display name.
 - `TemplateDocumentStore` writes immutable custom revisions and verifies pinned revision/hash; soft delete hides a template but retains revision files.
 - `activeReportId` remains DataStore capture authority. Do not replace it with a Project ID.
 - Source photos are app-private copies/originals; export uses derivatives/decoding without overwriting the source. PDF snapshot validates source report, order, placement and hashes.
 - `report_field_values` is keyed by `(reportId, fieldId)`, validates against pinned template field definitions, increments report revision in the same Room transaction, and cascades only when the owning Report is physically deleted after existing deletion flow.
 - Synthetic API36 fixture evidence: `app/build/outputs/androidTest-results/connected/debug/TEST-FotoLapor_API36(AVD) - 16-_app-.xml` for `ReportDynamicFieldsInstrumentedTest.fieldValuesAreTypedReportScopedRevisionCheckedAndPersistent` and the v8→v9 fixture. No real/user DB was migrated.

## V3 invariant table

| Object | Owner / key | Required integrity behavior |
|---|---|---|
| Template identity | Global stable `templateId` | Reusable across Projects. Free limit applies to active custom identities, not revisions or reports. |
| Template revision | `(templateId, contentRevision)` + schema version/hash | Immutable. Edit produces a new revision; old pin stays loadable. Definition includes fields and layout references in the same hash. |
| Report | `reportId`, exactly one `projectId`, pinned template revision/hash | Report data remains independent from template draft/editor state. |
| Report field value | `(reportId, fieldId)`, value type, canonical value | Scoped to one Report; must validate against the pinned revision; field-label edits do not change ID; incompatible type changes do not silently coerce. |
| Photo | `photoId`, `reportId`, ordered position, source path/hash | Report-owned; stable order/placement snapshot; original bytes unchanged. |
| Export job | report revision + template hash/revision + values + photo ordering/placements | Frozen snapshot; retry cannot mix a newer template or Report value state. |

## Failure/recovery risks

1. Template revision file succeeds but Room report value/association fails. Preserve the valid immutable revision and surface failed report action; reconcile unreferenced revisions only through an explicit safe process.
2. Room transaction succeeds but UI reports a storage failure. Reload by report ID/revision; never duplicate or falsely display saved state.
3. Field removed/type changed in revision N+1. Preserve N and its Report values; new revision validates independently.
4. Malformed stored field type/value. Show a recoverable report error; block export for required data, never replace with fabricated sample data.
5. Process death during template save or report update. Temporary file/transaction state must be detectable and reopen-safe.
6. Export mutation race. Freeze field values and revision/hash in the export snapshot; reject stale preview or retry rather than mixing state.

## Current V3 status

- Source and historical evidence confirm Project/Report/Photo/template-revision/PDF safeguards; see `CURRENT_STATE_AUDIT.md` and `docs/v2-execution/MIGRATION_POC_RESULTS.md`.
- Added V3 field definition persistence in immutable template revision schema 6 and Room v9 `report_field_values`; values remain scoped to a Report and validated by pinned field type.
- API36 synthetic instrumentation verifies field values are isolated by report, required/typed/choice validation rejects invalid input, stale revision writes reject, and stored values reopen from Room. Evidence above; this is not a migration on user data or full app E2E.
- Export request snapshot schema 5 freezes report field values; API36 export snapshot retry test verifies they survive save/load/retry.
- No user/default database, personal photo, or physical device was accessed or changed.

## Illustrative sample data leaking into real reports — fixed 2026-10-31

- **Defect:** `builtInTemplateDocument` was used for both the template preview and real report compilation and contained hard-coded rows (`Sistem pendingin ruangan`, `Pemeriksaan rutin`, inspection checklist values `Baik` / `Perlu tindak lanjut` / `Area tertata`, progress values `65%` / `80%` / `Berjalan`). A user's exported report therefore contained statements they never made.
- **Fix:** `sampleData: Boolean = true` parameter. Preview and duplication keep the illustrative rows; `ReportPreviewCompiler.compile` passes `false`, so real reports only render report-bound values.
- **Guard:** `BuiltInReportLayoutsTest#realReportDocumentsNeverCarryIllustrativeSampleValues` iterates every built-in template with `sampleData = false` and asserts none of the illustrative phrases appear.
- **Evidence:** preview vs real report screenshots in `test-results/v3/ui-reference-gallery/` (`inspection-preview-no-sample.png`, `real-report-no-fabricated-values.png`).
- **Residual:** empty sections still render their heading in real reports (`DOKUMENTASI FOTO`, `CATATAN & KESIMPULAN`). Both attempts to elide them broke documented layout contracts, so the behaviour is unchanged and escalated as a product decision rather than silently patched.

## Free template limit and revision immutability — data-level evidence — 2026-10-31

| Invariant | Evidence |
|---|---|
| A fourth custom template is refused and existing templates survive | `TemplateDocumentStoreTest#fourthCustomTemplateIsBlockedWithoutDeletingSavedTemplates` |
| Editing a template while the library is full keeps exactly three slots and the same identities, and the fourth save is still refused | `TemplateDocumentStoreTest#editingAFullLibraryDoesNotConsumeAnotherSlot` (new) |
| Deleting a template frees its slot | `TemplateDocumentStoreTest#deletingAnExplicitlySelectedTemplateFreesItsSlot` |
| Editing creates revision 2 while the pinned revision 1 stays loadable, and the library still lists one identity | `TemplateDocumentStoreTest#editedTemplateKeepsTheReportPinnedRevisionAndSeparatesSchemaFromContentRevision` |
| A stale edit cannot overwrite the latest revision | `TemplateDocumentStoreTest#staleTemplateRevisionCannotOverwriteTheLatestDefinition` |
| Real reports pin template id/schema/revision/hash and keep original photo bytes | `ImportedDocxReportFlowInstrumentedTest#savedImportedDocxCreatesPinnedReportPreviewAndPdf` (API36) |

- Full unit suite: 177 tests, 0 failures/errors. `TemplateDocumentStoreTest`: 24 tests, 0 failures.
- Not evidenced: the same limit and revision flows driven through the UI, because the editor sheet's name field cannot be typed into from the instrumented test (two Compose roots while the sheet is open; manual typing works).
