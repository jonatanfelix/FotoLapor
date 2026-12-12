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
