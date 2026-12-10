# FotoLapor V2 — Open Gates and Decisions

Updated: 2026-10-28 05:48 +07:00. This is a working blocker register, not a gate waiver.

## Owner decision required

- **V2-G04 / V2-04-10 — visual baseline selection:** Four synthetic report designs and eight existing-engine PDFs are available under `test-results/v2-g04/template-prototype-api36/`. The Sales-only interaction proof is test code, not a product template builder. The owner has not selected/approved the four design baselines. G04 remains `IN PROGRESS`; G05/G06 product work stays gated. No visual approval is inferred from test results.

## Technical work still open

- **V2-G01 — requirements/architecture reconciliation:** owner-approved invariants and authorized defaults are now separated from unresolved decisions in `DECISIONS.md`, `REQUIREMENT_TRACEABILITY_V2.md`, and `COUNCIL_G01.md`. Still open: full PRD/architecture/UX/epic/story delta, official Project story mapping, template switching, backup release policy, PDF visual approval, and unresolved Project mutation rules. G01 remains `IN PROGRESS`.
- **V2-G02 — non-destructive Room migration proof:** WAL checkpoint/close/copy/quick_check/Room-v7-reopen and selected v7 rollback/order fixtures now have isolated API36 evidence. V2-02-01 still cannot match current Room files to a commit baseline; app Room v8 identity/all supported-version upgrades, low-storage preflight and integrated recovery remain untested. Local candidate migration/test work on disposable fixtures is authorized by the overnight goal; no real database/rollout. No destructive fallback.
- **V2-G03 — Project/Report integration:** Depends on G02; no production Project integration is started until its gate permits it.
- **V2-G08 — PDF performance:** A historical 300-row output used only four repeated source images, so it is not a valid unique-photo performance benchmark. Current unique-photo product-export measurements are not available.

## Deferred, not a current coding blocker

- Physical Infinix verification is `DEFERRED — OWNER APPROVED`; use only API36 emulator until the owner explicitly reauthorizes physical-device access.
- V1 Gate 2 remains `IN_PROGRESS`; no V1 acceptance criterion or DOCX/PDF gate is waived by V2 work.

## G04 verification boundary

`V2-04-08` is evidenced for a test-only Sales flow at 480×854 on API36: catalog → sample preview → title/follow-up edit → both reorder directions → local text artifact save/read. It does not prove product persistence, all-design editing, a durable custom template, or owner-approved PDF quality. No new technical blocker was found in this focused flow; G04 is still open for owner selection and remaining acceptance criteria.
