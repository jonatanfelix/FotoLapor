# Decision register — approvals and blockers

| ID | Status | Decision / alternatives / recommendation | Blocking scope |
|---|---|---|---|
| A01 | APPROVED | Owner: camera watermark → SHA-256 proof → automatic report, Canva-like ease, non-Word templates. Preserve as north star. | all |
| A02 | APPROVED (locked historical) | V2-CONTRACT-01–16, including Free custom identities 3, unlimited local report/photo/PDF, footer, offline/no login/AI, originals and consent. | all |
| A03 | APPROVED (planning scope) | Brownfield planning only; no implementation/deploy/archive. | all |
| D01 | NEEDS OWNER DECISION | Art direction and actual PDF examples. Options field-professional vs photo-minimal vs creative-heavy; recommendation consistent professional app, photo-first camera, four document families. Approve SVG direction then actual PDF screenshots; not generic Word. | C04 C05 C06 C07 visual |
| D02 | NEEDS OWNER DECISION | Default bounded visual editor, retain existing limited freeform optional vs full freeform expansion. Recommend bounded; defer arbitrary rotation/grouping/advanced repeat pages. Scope conflict: roadmap deferred full canvas, code already has limited canvas. | C05 |
| D03 | NEEDS OWNER DECISION | Capture-time frozen watermark vs report-global editable. Recommend frozen for new signed capture, settings apply future captures, explicit derived record for restamp. Never silently re-sign old. | C02 R07; C03 |
| D04 | NEEDS OWNER DECISION | New camera proof pending blocks evidence-complete export; imported/legacy accepted only honestly labeled; ordinary PDF vs proof ZIP. Recommend block silent omission, explicit pending retry, legacy access, optional proof package; trusted fingerprint independently confirmed. Offline no remote authority. | C03 C07 |
| D05 | NEEDS OWNER DECISION | Evidence format/retention, migration/backup/key lifecycle, privacy. Recommend additive evidence table, immutable derivative, canonical format and independent test vectors, no private key export; keep legacy v1 verifier; share original only with consent. Choose exact encoding, storage/retention & deletion policy. | C03 C07 migration/proof |
| D06 | NEEDS OWNER DECISION | Template version/layout semantics, unmatched overflow appendix vs explicit block, historical corrections. Recommend versioned new profiles, explicit appendix only if user-approved and visible; no silent changes. | C01 R02; C04 C05 |
| D07 | NEEDS OWNER DECISION | Required staff and metadata before camera vs before export. V2-DEC-03 not closed. Recommend requiredness template-driven; defaults; keep existing validation until approved, optional fields deferred; no project bypass. | C06 R27 |
| D08 | NEEDS OWNER DECISION | Change template after report creation, final report signed manifest. Recommend no in-place revision switch initially; if proof PDF bundle approved, use detached manifest. | C07 R33 |
| L01 (V2-DEC-01) | NEEDS OWNER DECISION / source implemented migration | Existing legacy project ID known; confirm visible name Laporan Sebelumnya and empty v7 behavior by test; don't rerun old migration. | G00 compatibility |
| L02 (V2-DEC-02) | NEEDS OWNER DECISION | Project required name vs extra optional fields; keep name-only default existing until approval. | C06 |
| L04 (V2-DEC-04) | SOURCE INFERRED; approval unverified | Typed Room report_field_values now exists, keep it. Don't redesign persistence just to close old decision. | G00 reconciliation |
| L05 (V2-DEC-05) | NEEDS OWNER DECISION | Covered by D01 four actual PDFs. | C04 visual |
| L06 (V2-DEC-06) | DEFERRED / NEEDS OWNER DECISION | Local backup/restore before release vs warning only; preserve backup disabled, disclose uninstall risks. | C03 D05 / release |
| L07 (V2-DEC-07) | PROPOSED | Historical experimental 48MiB raster / 512MiB sampled PSS, not global SLA. Establish device baseline then approve budgets. | QA |
| L08 (V2-DEC-08) | NEEDS OWNER DECISION | covered D08. | C07 |
| L09 | DEFERRED | Physical testing historically owner-deferred; need real device access and permission; not replaced by emulator. | production release |
| X01 | REJECTED | Full HyCanvas port, pdfme engine replacement without proof, full clone Canva/Word, cloud/login/AI/payment mandatory. | non-goals |
| V01 | VERIFIED (planning only) | GitHub snapshot/tree and source excerpts; OpenSpec release/schema documents; ZIP/checksum status in validation report. | not application PASS |

Owner decision record template: `ID / chosen option / approved by / date / affected requirement IDs / rationale / acceptance evidence`. Do not start dependent tasks until chosen. Baseline audit, defect reproduction, mockups and unaffected planning can proceed. No recommendation becomes APPROVED just because agent prefers it. Record partial approvals; update delta specs/tasks/trace consistently and revalidate.
