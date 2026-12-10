# Technical architecture, database and migration

## Retain and improve

Native stack from `app/build.gradle.kts` and version catalog: Kotlin 2.3.21, Compose BOM 2026.06.01, CameraX 1.6.2, Room 2.8.5, WorkManager 2.12.0, DataStore 1.3.0, Exif 1.4.2; SDK min24, target/compile36, JVM17. Verify actual tool resolution before editing; no dependency upgrades assumed. Keep source layout and PdfDocument. No new engine/framework/server. Compose state and ViewModel, coroutines/IO, existing repositories. Add only narrow editor session, allocation/validation and evidence state responsibility when justified. Avoid broad DI or multi-module rewrite.

```
UI (Home/Projects/Templates/Camera/Preview)
  -> state/controller -> existing repositories + new evidence coordinator (proposed)
  -> Room + private immutable assets + template revision files
  -> verified eligible photo list + report values + pinned template
  -> ReportPreviewCompiler / LayoutPlanner -> LayoutPlan
  -> preview renderer and ProductPdfExporter/PdfDocument -> job store -> SAF/share
```

## Room v10 actual schema

Source: [schema 10](https://github.com/jonatanfelix/FotoLapor/blob/dccdffc74191444cd7aad3d0ecacef72282622b0/app/schemas/com.fotolapor.poc.report.data.ReportDatabase/10.json), [ReportRepository](https://github.com/jonatanfelix/FotoLapor/blob/dccdffc74191444cd7aad3d0ecacef72282622b0/app/src/main/java/com/fotolapor/poc/report/data/ReportRepository.kt#L263).

- projects: id PK, name, createdAtEpochMs, updatedAtEpochMs, isArchived.
- reports: id PK, projectId FK RESTRICT; templateId/schema/contentRevision/definitionSha256/name, title/jobDate/staffName/locationText, created/updated, revision/status/deleteState/photoOrderMode, watermark config version/json, allowDeviceGps/readExifGps/watermarkGps/locationPolicyVersion, notes. Project migration legacy ID `legacy-previous-reports` (verify D legacy folder name). Report revision protects stale snapshots.
- photos: id PK, reportId FK RESTRICT, sourceRelativePath/sourceKind/sourceSha256/mimeType/byteSize/pixelWidth/pixelHeight, captureTimeUtcEpochMs nullable, importedAtEpochMs/orientationDegrees/sortOrder/processingStatus/categoryId/caption/pairId/layoutPlacementJson, latitude/longitude/accuracy/location timestamp/source, derivativeRelativePath/deleteState. Existing order unique index and source hash index; preserve exact migration schema. File and DB must reconcile; DB transaction cannot make file rename globally atomic; recovery required.
- report_field_values: composite (reportId,fieldId) PK, valueType/valueJson/updatedAtEpochMs; FK report CASCADE, index reportId. Current typed Room row implementation supersedes old architecture question but owner approval history unverified.
- Template revisions are local files, pinned by schema/revision/hash; DataStore active report and last project, settings preferences; export jobs have private checksum-protected snapshots and latest pointer. Original images in app-private photo paths, derivative/cache distinct, SAF/FileProvider URI grant for sharing. No forced cloud.

## Proposed migration for C03 (D05)

Prefer additive evidence table rather than overloading `processingStatus`: conceptual `photo_evidence` keyed by stable `evidenceId`, FK photoId, capturedReportId, version/kind (`CAPTURE`, `IMPORT`, `DERIVED`), state (`PENDING`, `SEALED`, `FAILED`, `LEGACY_UNSEALED` via migration/derived status), originalSha256, derivativeSha256 nullable until sealed, relative artifact path, canonical record bytes or immutable manifest reference/hash, public key fingerprint/encoded public key, signature, parentEvidenceId nullable, captured metadata/config snapshot, attempt/time/error fields. Do not store private key. Normalize exact columns after design review; schema version proposed 11 if v10 still current. Use separate status for signature validity/trust (verification result is not a mutable assertion of truth). Unique (photoId, version/kind) or stable idempotency key with explicit derivation sequence; no duplicate active capture proof. Deletion policy follows existing explicit delete and owner retention D05; do not make FK cascade silently delete evidence without approved cleanup. Avoid plaintext GPS beyond consent; sign only allowed values. Store immutable proof bytes atomically and reference transactionally after verified file digest. On startup reconcile pending file/DB cases; never label half-written evidence SEALED.

Migration: check actual current schema, export v11 schema if approved, implement explicit additive migration 10→11, no destructive fallback, test each supported 1→10→11 with fixtures and realistic existing v10 photos/templates/export jobs. Legacy photos get honest LEGACY/UNSEALED or derived absence, not re-signed as capture. Existing reports remain readable; imported proof not camera capture. Preserve all row counts, IDs, FK, hashes, template pin/revision, relative paths and existing export snapshot behavior. Use isolated copied DB and hash inventory; validate `PRAGMA foreign_key_check`, Room MigrationTestHelper, app upgrade on emulator. If current branch has new migrations rebase design; don't force schema number. Rollback pre-release via git/fixture restore; released DB cannot be blindly downgraded; forward compatible migration or forward fix. No real-user backup/restore until D05/D legacy approval.

## Performance and compatibility

Use bounded I/O worker and page-sized decoding, thumbnails not originals. Avoid holding full image collections in Compose state; stable IDs and lazy lists. PDF quality existing 1200/1600/2400 max long-edge, original unchanged. Seal derivative quality and evidence package retention need explicit policy (D05); never use cache as permanent proof. 12MP RGBA ≈48 MB, 300 full images simultaneously impossible on typical devices; stream per image/page. WorkManager foreground work limits and notification permission verify target36; keep current export job handling. API24 device capabilities differ; Photo Picker fallback existing platform/SAF as appropriate; no storage permission expansion. Native accessibility and test source preserved. Merged manifest must not add unnecessary permissions. See QA for benchmark protocol, physical hardware release gate and regression.
