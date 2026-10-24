# Architecture Spine Rubric Review — Findings Summary

**Source:** independent Good-Spine rubric review at `local://review-rubric.md` (2026-10-24). The reviewer's verdict was **Revise before Gate 1**; deterministic spine lint had 0 mechanical findings, but semantic gaps remained. This file summarizes findings and the planning changes made; it is not a verbatim copy of the full reviewer report.

## Findings and disposition

1. **Photo placement was absent from persistence/export snapshots (Medium).** Added versioned `PhotoPlacementV1` (`CONTAIN`/`COVER`, normalized focal point, bounded zoom) to photo data, report revision, shared Layout Plan, and immutable export snapshot. Added restart/retry/preview-PDF acceptance tests in PRD, Template Engine, and Test Strategy. **Planning fix applied; implementation untested.**
2. **No-AI/ads/analytics exclusions were not enforceable in the spine (Medium).** AD-1 and dependency conventions now prohibit AI/ML/LLM, advertising, analytics/telemetry, including local/offline paths and SDKs, unless product scope changes explicitly. Updated capability map and additional requirements. **Planning fix applied.**
3. **Accessibility NFR was not bound to all Compose surfaces (Medium).** Added AD-12 and a cross-cutting capability row binding NFR-8/UX-DR1–UX-DR14; shared contract includes TalkBack, 48dp, non-color states, scalable text, focus order, accessible reorder/crop, and concise announcements. **Planning fix applied.**
4. **API 37 OS release was confused with SDK package stability (Medium).** Official Android 17 setup currently installs a Preview SDK platform and Build-Tools 37; SDK platform release notes list API 36 as stable. Changed the candidate to stable API 36 + Build-Tools 35.0.0 + AGP 8.13.2 + Gradle 8.13.0 + KGP 2.4.21 + Compose BOM 2026.06.01 (Compose 1.11.4 / Material 3 1.4.0). API 37 remains a future re-evaluation after stable SDK release. **Source-checked candidate; not built.**
5. **Background export continuation/notification was undefined (Medium).** Product and architecture drafts now specify user-started WorkManager foreground execution when backgrounded, progress/cancel notification, target-appropriate `dataSync` service type, and snapshot-based recovery after stop. Added notification-denial, cancel, process-death, and retry tests. **Planning decision applied; manifest/Play/runtime behavior untested.**
6. **Confirmed report/photo deletion cleanup was undefined (Medium).** Added explicit confirmation scope for FotoLapor-owned originals/derivatives/snapshots/private PDFs; external picker sources and PDFs already copied through SAF remain; block deletion while related jobs are nonterminal; durable `DELETE_PENDING` cleanup retries and retains tombstones until app-private files are confirmed absent. **Planning decision applied; storage recovery untested.**
7. **Capability map omitted AD-9–AD-11 (Low).** Refreshed FR/NFR governance rows and added AD-12 accessibility row. **Planning fix applied.**

## Evidence and limits

- Official Android 17 SDK setup: https://developer.android.com/about/versions/17/setup-sdk
- SDK platform release notes: https://developer.android.com/tools/releases/platforms
- AGP 8.13.2 compatibility: https://developer.android.com/build/releases/agp-8-13-0-release-notes
- WorkManager long-running workers: https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running
- Foreground service types: https://developer.android.com/develop/background-work/services/fgs/service-types
- No Android build, Android tests/lint, emulator session, APK, PDF, or DOCX/PDF POC was run. The architecture remains draft and Gate 1 is not approved.

## Follow-up disposition — adversarial seam review

The full static review remains at `reviews/review-adversarial-seams.md`. Its six findings describe the architecture revision it reviewed, not runtime behavior. Current planning disposition:

1. **Active-report deletion:** serialized deactivation/`DELETE_PENDING`, capture ID pinning, commit revalidation, and recovery are in the data model and AD-9; `CORE-12` covers the race.
2. **Template meaning:** schema version is separate from immutable content revision/hash; reports/jobs retain exact definitions; `PDF-P05` and `CORE-13` cover edits/retries.
3. **Photo order:** AUTO uses `(captureTimeUtc ?: importedAt, photoId)`; MANUAL persists the full sequence and later additions append by commit order; `CORE-04` covers restart and preview/retry identity.
4. **Watermark precedence:** template defaults copy once to the report, whose resolved config is snapshot authority; `DOCX-P05` and `CORE-14` cover preview/PDF consistency.
5. **Destination handoff:** verified private output persists in `AWAITING_DESTINATION`; permission loss is explicit; only a closed successful SAF copy is success.
6. **SAF grant lifetime:** deferred copy requires `takePersistableUriPermission` using only returned read/write flags; exact retained flags are tracked/released. Without persistence, copy promptly while the temporary grant is valid or require reselection. `PDF-P07` covers persistence, reboot/reopen, non-persistable grants, interruption, and release.

**Disposition:** all six design seams now have explicit planning contracts; none is implemented or verified on Android. The source review's original verdict is preserved as historical evidence for its reviewed revision. Official SAF guidance: https://developer.android.com/training/data-storage/shared/documents-files#persist-permissions.
