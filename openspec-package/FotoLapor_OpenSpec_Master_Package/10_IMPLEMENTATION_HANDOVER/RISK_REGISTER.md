# Risk register

| Risk | Impact / probability hypothesis | Mitigation, owner and evidence |
|---|---|---|
| Wrong report/category assignment | Critical / conditional | frozen report ID, stable category/pair, explicit chooser; C02 tests two reports |
| Lost original / corrupt file | Critical / interruption/storage | retain original, durable staging/transaction/recovery, no destructive migration; C03/QA hash fixtures |
| False authenticity claim | Critical / common if vague | distinguish intact signature/key trust/origin/time claims, honest wording; D04/security review |
| Watermark retroactively changes seal | Critical / conditional | freeze capture metadata, versioned derivative and no silent overwrite; C03 R14 |
| Legacy revisions change rendering | High / upgrades | versioned renderer policy and old fixtures; D06 |
| Layout photo omission/duplicate | Critical / conditional | allocation manifest, explicit repeat/unmapped, export guard; C01 |
| Renderer palette cache | High / conditional | complete identity + concurrent tests; C01 |
| Editor complexity & draft loss | High / frequent/rare | bounded default, command history and durable acknowledged draft, owner D02, usability |
| AVD cannot prove hardware | High / device-dependent | API24/36 actual emulator, real hardware later; no claims without evidence |
| Performance 300 photos | High / large workloads | sampled decode/queue, unique realistic fixture, baseline and budgets; C01/C03/C07 |
| Legacy 37 failed tests unresolved | High / baseline | G00 reproduce/triage and rerun, not skip; Gate 2 unchanged |
| Unapproved scope creep | High / likely if broad | explicit non-goals, decision register, no source change during planning |
| Proof storage/privacy | High / retention/data | D05 explicit retention/deletion/consent, bounded parser, share originals only approved |
| OpenSpec CLI version mismatch | Medium | pin 2.3.0 Node >=22.20, log actual validation; do not archive incomplete |
| Test selector changes hide regression | High | behavior assertions and UI evidence, baseline compare |
| APK dependency/license footprint | Medium | no new production engine/dependency without license/benchmark/approval |
