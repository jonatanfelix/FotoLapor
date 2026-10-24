# DOCX/OOXML Import/Export and Data Model — Security Review

**Scope:** Draft architecture spine and directly relevant planning artifacts. This is a design review, not an implementation audit. No code, APK, DOCX/PDF proof of concept, or Android runtime behavior was inspected or executed. Findings identify design gaps/ambiguities, not confirmed vulnerabilities in shipped software.

## Verdict

**Needs security decisions and testable contract before implementation approval.** The draft has strong baseline controls: untrusted-input treatment; stream-based bounded reads; explicit ZIP/XML caps; rejection of external relationships; DTD/entities disabled; normalized app-private paths; immutable original photos; opt-in location; backup exclusion intent; and no-partial-template persistence. These are proposals only, without parser or test evidence. Material gaps remain in archive/relationship canonicalization, image decode limits, location/EXIF handling, backup scope, SAF job capabilities, and log redaction.

## Findings

### 1. High — ZIP/OPC name canonicalization and relationship resolution are not specified tightly enough to prevent parser disagreement

**Evidence:** `DOCX-COMPATIBILITY.md` §Validation and Import Sequence, steps 2 and 4, requires rejecting duplicate *normalized* names, absolute paths, `..`, drive paths, and path escapes, and resolving only internal relationships within an allowed part set. It does not define the normalization algorithm, URI decoding order, separator treatment, case handling, or whether relationship targets are resolved relative to the source part under OPC URI rules before allowlist lookup. Duplicate/canonical aliases can consequently be treated differently by ZIP enumeration and the relationship resolver (e.g. encoded separators/dot segments or backslash variants), allowing validation to approve a name while resolution opens a different entry. Never extracting arbitrary entry paths reduces filesystem traversal risk but does not eliminate package-part confusion.

**Smallest safeguard:** Define one canonical OPC part-name/relationship-target resolver: reject malformed percent escapes, encoded separators, backslashes, absolute/drive paths, unsupported fragments/queries, and traversal after URI decoding; resolve relative to the owning part; compare canonical names exactly; reject duplicate canonical names and every target outside the explicit part allowlist. Never pass raw relationship targets to ZIP lookup or filesystem APIs.

**Focused tests:** Table-driven names/targets covering `../`, encoded dot/separator forms, backslashes, absolute/drive paths, duplicate raw and canonical names, relationship-relative resolution from document/header parts, missing targets, and targets pointing to unapproved parts. Assert rejection before template persistence and no extraction outside memory/app-private staging.

### 2. High — Compressed image-byte caps do not bound decoded image memory or decoder work

**Evidence:** `DOCX-COMPATIBILITY.md` provisional limits cap a single media part at 12 MiB and aggregate embedded media at 32 MiB, but specify no decoded pixel/dimension limit or sampled/bounded image decode for DOCX logos/body images. A small compressed PNG/JPEG can describe extremely large dimensions; byte limits alone do not bound allocation or decode CPU. `TEMPLATE-ENGINE.md` says sampled derivatives are decoded one source photo at a time, but the import spec does not establish that image validation follows that path or that dimensions are rejected before allocation.

**Smallest safeguard:** Set maximum width, height, total decoded pixels, and decoded-byte budget per media part and aggregate; inspect dimensions before full decode, reject over-limit/unsupported images, and use sampled decode for preview. Add a decoder time/cancellation budget if the selected decoder can spend disproportionate work before returning dimensions.

**Focused tests:** Tiny highly-compressible oversized-dimension image; boundary dimensions/pixel counts; malformed/truncated image; many individually valid images at aggregate limit. Assert controlled `PACKAGE_LIMIT_EXCEEDED`/unsupported diagnostic, bounded peak memory, no crash, no template write.

### 3. High — Opt-in GPS does not define treatment of embedded EXIF GPS, derivative metadata, or export disclosure

**Evidence:** `DATA-MODEL.md` `Photo` stores nullable latitude/longitude only with user opt-in and permission/data; PRD FR-5 says location is recorded only after feature activation and permission. `TEMPLATE-ENGINE.md` says EXIF orientation is applied to derivatives, originals remain byte-for-byte unchanged, and GPS watermarking is omitted unless user opts in. It does not say whether EXIF GPS in a user-imported/camera original is read into the model only after opt-in, stripped from derivative/export encodings by default, or surfaced as an explicit disclosure. The model also has `locationText`, GPS fields, and metadata-watermark choices without a single consent scope/lifecycle. A user can deny runtime location permission while imported media still contains location metadata; permission denial alone does not protect against that path.

**Smallest safeguard:** Specify a default-deny policy for location extraction/use from both live location and image EXIF; make consent granular and explicit for reading/storing GPS and rendering it into derivative/PDF. Ensure derivatives do not unintentionally preserve EXIF GPS unless that specific export choice is enabled; keep originals immutable. Document whether location consent is per report/photo or global, and how revocation affects stored GPS and later exports.

**Focused tests:** Import a geotagged image with consent off/on and location permission denied/granted; inspect database fields and derivative metadata; toggle watermark/export choice and verify PDF content; verify original hash/bytes remain unchanged. Include location absent and stale consent/revocation cases.

### 4. Medium — Backup exclusion is an intent, not a complete policy for Room, app-private files, and device transfer

**Evidence:** `ARCHITECTURE-SPINE.md` AD-8 says exclude work from Android backup “by default pending device-transfer decision”; `DATA-MODEL.md` says report data is excluded “in the proposal”; PRD FR-18 requires explicit behavior and candidate exclusion. No concrete backup configuration or inventory establishes exclusion of both Room databases/sidecars and files (originals, derivatives, normalized templates, snapshots, temporary PDF, settings). Android backup/device-to-device transfer is explicitly open in `ADR-003-local-storage.md` and `RISK-REGISTER.md` R-08.

**Smallest safeguard:** Make release acceptance require an explicit backup matrix covering cloud backup and device transfer by Android version/target SDK, and concrete rules for database and file domains. Default deny for all work evidence until an owner-approved transfer decision; test actual merged manifest and backup-rule behavior rather than relying on private storage alone.

**Focused tests:** Inspect merged manifest and backup/data-extraction rules; enumerate included/excluded database and file paths; perform supported backup/restore or transfer test with marker report, photo, template and export. Verify no work data is restored when exclusion is policy.

### 5. Medium — SAF destination URI may not remain a usable capability across persisted export/retry

**Evidence:** `DATA-MODEL.md` `ExportJob.destinationUri` stores an opaque SAF URI; `ARCHITECTURE-SPINE.md` AD-6 and `TEMPLATE-ENGINE.md` describe process restart/retry and failed copy handling. Neither says whether the app persists the URI grant, verifies it before retry, or requires the user to select a new destination after process death/revocation. An opaque URI string is not itself durable authorization. The design correctly says a failed provider copy must remain failed and may leave an incomplete document, but does not identify which URI/capability recovery is expected.

**Smallest safeguard:** Treat destination URI as a revocable capability, not a path. Persist read/write grant when supported and permitted; on each copy/retry reopen and handle `SecurityException`/provider failure as failed with an actionable request to choose a destination again. Never report success before write, flush/close, and provider operation success. Define how partial provider-side documents are disclosed/cleaned up without assuming atomic delete/rename.

**Focused tests:** CreateDocument copy succeeds; provider fails after partial write; permission revoked/process killed before retry; URI no longer opens; user reselects destination. Assert failed state, no share action, and no loss of private completed PDF/source report.

### 6. Medium — “Debug logs without report content” and safe error details lack a redaction boundary

**Evidence:** `TEMPLATE-ENGINE.md` Error and State Model allows stack traces in local debug logs; `ARCHITECTURE-SPINE.md` logging convention forbids paths, GPS, captions, and user-entered report data; `DATA-MODEL.md` says `errorDetailSafe` contains sanitized detail. There is no rule to sanitize parser exceptions that can contain XML fragments, relationship targets, filenames, URIs, provider messages, or filesystem paths, nor a distinction between debug/release logging and retention. The user-visible error contract may name a part/feature/token (`DOCX-COMPATIBILITY.md`).

**Smallest safeguard:** Define a central safe diagnostic mapping: persist/display stable codes and allowlisted part identifiers only; strip URI, absolute/relative user paths, filename, XML text, placeholder values, captions, coordinates, and provider exception strings. Keep raw exception details out of release logs; if debug traces exist, gate to non-release builds and redact before logging.

**Focused tests:** Inject exceptions containing a user filename, content URI, path, XML/token text, coordinates, and provider message; assert none appears in persisted error detail, user-facing text, or release-log output while stable error code remains.

## Reviewed paths and evidence

- `ARCHITECTURE-SPINE.md`: AD-2, AD-4, AD-6, AD-8; consistency conventions for files, errors/logs, and data.
- `ADR-001-docx-import.md`: provisional bounded importer, unsupported/unsafe package risks, Gate 2 status.
- `DOCX-COMPATIBILITY.md`: supported OOXML profile, validation sequence, provisional caps, unsupported structures, errors and required tests.
- `TEMPLATE-ENGINE.md`: template normalization, photo/EXIF/watermark behavior, export/SAF failure behavior, error/log state model.
- `DATA-MODEL.md`: SAF URI boundary, backup intent, photo GPS/original fields, ExportJob destination URI, file layout and recovery.
- `RISK-REGISTER.md`: R-03 malicious DOCX, R-07 SAF partial copy, R-08 GPS/backup/logging risks.
- `TEST-STRATEGY.md`: DOCX-N04, permission/backup, SAF failure, photo and invalid-package cases; no execution evidence.
- `ARCHITECTURE-PROPOSAL.md`: invalid fixtures and explicit Gate 2 blocked status.
- PRD `prd-FotoLapor-2026-10-24/prd.md`: FR-5, FR-17/18, privacy/security NFRs and stated backup/location constraints.

## Coverage summary

Reviewed ZIP/XML validation and stated caps, relationship/path handling, XXE/external links, resource limits, SAF URI ownership/revocation and copy failures, immutable photo originals, GPS consent/EXIF implications, backup, and logs. Existing controls are design statements, not verified implementation. No DOCX/PDF POC was claimed or run; architecture artifacts explicitly say Android tooling and Gate 2 evidence are unavailable. No implementation source was in scope.