# Structured adversarial review (not an independent subagent)

Inspired by Elephant Goldfish Model: inspect the written plan against source and product constraints without assuming recommendations are correct. No independent reviewer/subagent actually ran. Findings and refinements:

| Challenge | Counterargument / refinement | Remaining risk |
|---|---|---|
| "Canva-like" implies full freeform | Owner values ease, old roadmap defers full canvas. Default guided semantic editor, retain supported fixed canvas; advanced expansion gated D02. | need owner confirms advanced scope |
| "Hash makes impossible to fake" | Hash only integrity relative to trusted comparator; signatures and trusted keys don't prove scene/time/GPS. Add honest statuses and signed context, no absolute claim. | offline cannot provide independent time/trust |
| "Signing before report means discard if fails" | Source must survive; pending/failed visible, only eligible photos ready; block silent omission on final export; retry idempotent. | D04 policy for legacy/import, D05 retention |
| "Apply updated watermark to all" | breaks signed byte identity. Freeze new per-photo, new derivative only explicitly; no false capture proof. | D03 owner decision |
| "Change all templates" | old revisions pinned but renderer code can change. Version behavior, preserve old definition and content geometry, approved corrections explicit. | renderer history tests |
| "Cache key fix always safe" | needs reproduction, old palette correction may change historical output. Test alternation/concurrency, D06 compatibility policy. | prior output not observed |
| "Photo grid repeat automatically" | exact page count varies with text/header, pair semantics. Use deterministic allocator and actual layout, explicit overflow. | D06 page rule |
| "One tap camera without Report" | violates locked active destination. One tap only when valid active; otherwise explicit chooser. | first-use usability test |
| "Skip required fields for simplicity" | business requirements might be important, e.g. three AC fields. Prefill safe defaults, approve required-stage changes D07. | owner decision |
| "Beautiful thumbnails prove PDF quality" | mockups aren't renderer output. Owner approves actual rendered eight templates/four families, print/readability and mixed fixtures. | no runtime baseline yet |
| "35 JVM PASS means ready" | historical aggregate 37 failures, 10 skips, Gate2 IN_PROGRESS. Rerun actual emulator and isolate. | missing local evidence/hardware |
| "New engine more powerful" | duplicate renderer + WebView risks and no proven win. Keep native, no dependency without POC. | future scope changes |
| "Unlimited photos means no limits" | no artificial quotas, but physical storage/security bounds and resource errors. Use bounded decoding/queue, test 300 unique. | device budgets after baseline |
| "Can claim complete from OpenSpec validate" | format validation only, does not prove spec usability or app runtime. All future tasks unchecked. | owner decisions, runtime |

Contradiction control: Bxx baseline contracts are preserved; added requirements Rxx refine rather than remove old behavior; legacy report-owned watermark remains available for old records and new capture freeze is gated; photo ownership persists even pending evidence but readiness distinct; no manual placement required for standard templates; explicit unmatched handling preserves all photos; optional proof bundle distinct ordinary share; template revision remains fixed; no archive. Trace matrix covers each scenario. Further review by fresh human/agent before implementation required. No fabricated review transcript.
