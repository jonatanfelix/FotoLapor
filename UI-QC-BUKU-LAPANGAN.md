# FotoLapor UI review — Buku Lapangan

**Goal:** let a field worker take a photo into the correct report and send the finished PDF with minimal decisions. This branch changes the front end only relative to tested repair commit `11429788ce979b253920f8c34379db248448dbc5`. That commit also contains the preceding data/evidence repairs; review the comparison against that parent to separate UI work.

## What to review
- **Beranda:** prioritize one clear camera action and show its destination. Empty/selected-project cases should offer the next valid action, not route to a report in another project.
- **Workspace:** photos first; visible before/after and captions without obscuring the evidence watermark. Edit the details when needed and keep preview close.
- **Kamera:** dark, legible control surfaces; one clear shutter; report destination and capture state remain explicit. Do not weaken GPS permissions or evidence status.
- **Preview:** prioritize actual paper. Keep Back, zoom, warning review and the one relevant export action easy to reach. Creating, saving, and sharing are intentionally distinct states.
- **Template:** offer built-ins before Studio. Preserve existing revisions, old reports, and edit controls.

## QC card
1. At 320dp and 200% font scale, find the next action without clipped text or loss of access to the rest of the content. Check light and dark appearances and manual TalkBack if available.
2. Switch from an active report in synthetic project A to empty project B. A camera action must not silently shoot into A. Check progress, offline restart, and resuming the intended report.
3. In a native AC template, save three unique values plus two before/after photos; change watermark between captures. Preview should match the exported PDF, and the proof ZIP should contain the exact saved PDF. No relabeling/cropping should conceal evidence.
4. Cancel the system save chooser, retry, then open the share sheet without sharing externally. Check current vs stale export, warning focus, and zoom proportions.

Do not treat a build, screenshots or selected tests as complete release sign-off. No database/schema, PDF generation or evidence construction changes are expected in the UI-only diff.


## Device evidence for this candidate

- Application source: `eb37a07ac3512513c151ebeff928cf5df7b7b51f`; following documentation commit does not change APK source.
- Tested installed app SHA-256: `564aa0caa63db8b54549670a46e5206c1eb5b6b64c9c5b7c9554de2bc0e20fcb`.
- Offline Java 17 build: assembleDebug, assembleDebugAndroidTest and 274/274 unit tests passed.
- Synthetic API 36 visual passes: normal width plus 320dp at 200% font scale. Home has no unknown photo count reported as zero; five navigation destinations have intact icons and accessibility names. Home → All Reports → Workspace starts at the workspace header rather than inheriting scroll. Preview Back and Share button are visible without scrolling; Back was exercised. The normal Preview had all three AC values and both captions.
- Remaining visual QA note: status pill on the scrolled recent-report row is tight on the compact layout. This is not a TalkBack sign-off. PDF sharing itself was not triggered in the final visual retest; targeted instrumentation is logged separately.

Synthetic screenshots: [Home](docs/ui-qc/buku-lapangan/home.png) · [Workspace](docs/ui-qc/buku-lapangan/workspace.png) · [Preview](docs/ui-qc/buku-lapangan/preview.png) · [Preview 320dp/200%](docs/ui-qc/buku-lapangan/preview-small.png).

Targeted API 36 instrumentation: 11/11 camera/project/preview/field/evidence cases passed. Font-scale suite: 12/14 initially passed; the two remaining cases stopped in shared setup looking for the former + Proyek text, not at an accessibility assertion. Updated only the setup locator to the stable project-create tag, rebuilt the test APK, and reran those two: 2/2 passed against the unchanged application APK. This is 14/14 cases across the initial run and focused rerun, not a full-suite release run.
