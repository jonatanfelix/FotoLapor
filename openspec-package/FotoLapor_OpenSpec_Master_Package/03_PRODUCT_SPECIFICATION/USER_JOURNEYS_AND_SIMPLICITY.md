# Personas, journeys and simplicity engineering

Personas are hypotheses, not user-interview findings: field technician (gloved or one-handed, intermittent connection; needs photos with timestamp and before/after), supervisor (reuse project/template, check status and report), small-business admin (create reusable branded template once), recipient (read report and optionally verify proof, not edit), accessibility user (large font/TalkBack). Confirm with representative users at G00. Common job: finish proof of work without assembling a document later.

## Before → proposed (not measured)

| Job | Source-derived existing path | Proposed path | Retained guard / benefit |
|---|---|---|---|
| First start | Onboarding → home → new report → template → preview → metadata → save → camera | Short optional onboarding; gallery → preview → select/reuse project + minimal required details → camera | Keep sample before data, valid Project and explicit Report. Prefill date/staff only allowed. |
| Continue | Home/project → active report/camera | Home primary Lanjutkan foto, or central Camera | One action when valid active report; destination visible. |
| No report | Camera → modal → choose reports/new → another route | Compact chooser with recent valid reports + New; confirmation for exact destination | Never auto-create anonymous report or silently switch. |
| Capture | Shutter → commit → thumbnail; edit category/watermark elsewhere | Shutter → source durable → automatic watermark/seal pipeline → eligible report; optional category chip and stamp tap | No repetitive confirmation; pending state distinct. |
| Import | Report details → import picker → commit → classify | Report photo tab → add/import multi-select → report auto placement | Import provenance/EXIF consent; no capture claim. |
| Create template | Multiple start modes, blocks, preview, canvas | Gallery → edit copy → tap visible component; advanced path secondary | Existing supported functionality, draft/undo and three-slot rule. |
| Fill report | Detail/form controls → preview | Report preview + Edit informasi contextual | Does not modify reusable definition. |
| Share | Preview → warnings/quality → export job → SAF/share | Primary Bagikan PDF → approved blockers/warnings only → progress/retry/share | Frozen snapshot, export validation, explicit destination. |
| Verify | Explicit photo-seal export / verifier | Detail evidence status; optional proof share separate from ordinary PDF | Trusted fingerprint independent, no false authenticity. |
| Recovery | State preferences/draft and job pointers | Restore active report, drafts, pending seals and job progress with one clear next action | No data deletion; explicit stale/missing item. |

Flow diagram:
```
New: Choose sample -> confirm Project/Report -> Camera -> saved pending source -> sealed photo -> automatic layout -> Preview -> Share PDF
Continue: Home/active project -> Camera -> more photos -> Preview
Template: Gallery -> sample -> Use OR Edit copy -> visible object edits -> save revision -> Use
Failure: Capture/Seal/Export error -> preserve durable source/data -> clear retry or explicit invalid item
```

## Measurable simplicity

At G00 measure actual clicks/taps (OS permission separate, backtrack counted), time-to-first-camera and time-to-first-report (end when PDF accessible), number of choices, completion without help, wrong-report assignment (zero), error count, and ability to find watermark/editor/share. Use counterbalanced before/candidate test with at least representative first-time and repeat operators; same tasks/data/device, no coaching; record raw time, errors and observed confusion. Do not present a small sample as statistically representative. Proposed goals: one tap to open active camera and one shutter per accepted photo; zero manual page placement; built-in use without editor; first simple report within 60 seconds is hypothesis not accepted numeric SLA until baseline, target and device are approved. Candidate should reduce median taps/time without worsening error rate; acceptance threshold signed off after baseline. If speed improves but misassignment or hidden proof failures increase, reject.

Principles: recognition over recall (visual thumbnails, readable dynamic field names); progressive disclosure (object sheet, not full property panels); sensible defaults; direct manipulation; 48dp targets and labeled icons; clear progress; avoid overuse of cards; prevent destructive errors with explicit confirmation; show only relevant category/permission. These principles shape R05–R10, R17–R29 and R30–R34. The benchmark plan is separate from functional hard gates.
