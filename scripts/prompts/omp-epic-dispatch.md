# OMP dispatch — defect tickets from the read-only QC advisor

You are the owning session for **EPIC: Perbaiki UI Template dan Custom Template Laporan**.
An external read-only QC advisor has been observing `com.fotolapor.poc` on `emulator-5554`
and filed the attached defect report. It could not touch the device, the code, or this
session. The report is **observation evidence, not product requirements** — treat it the
way you would treat a bug report from a tester.

Resume your existing plan and todos. Do not restart discovery from scratch, and do not
re-derive the epic's scope: it is already established in this session.

## Rules

1. **Scope.** Fix only the defects in the attached report. A ticket outside this epic's
   scope gets the verdict `OUT OF SCOPE` and one line of reasoning — do not fix it.
2. **Re-observe before you act.** Each ticket carries `evidence` (foreground activity,
   logcat line, screen region). Confirm it on the live device with the project's own
   tooling before changing code. If you cannot reproduce it, say so; do not fix by guess.
3. **Test-first, per the project rules.** Reproduce, make the focused test fail, implement
   the smallest fix, run the focused test, then smoke the affected surface.
4. **Protected files.** `todo.txt` is the canonical product spec: never modify it without
   explicit user approval. Preserve every artifact in `_bmad-output`; do not rewrite,
   regenerate, or delete PRDs, ADRs, epics, stories, or approvals.
5. **Checkpoint.** Update `docs/EXECUTION_STATE.md` when a batch of tickets is done,
   including exact test results and any ticket you could not resolve.
6. **Forbidden without being asked:** git commit, push, branch changes, APK uninstall,
   clearing app data, dependency upgrades, and refactors or renames not required by a
   listed defect. Do not "clean up while you are in there".
7. **Ambiguity.** If a report contradicts the spec, contradicts your plan, or lacks enough
   evidence to act, stop on that ticket and record what you need. Guessing is worse than
   an unresolved ticket.

## Report back, per ticket

```
<ticket id> — fixed | not reproducible | needs more information | out of scope
  change: <files touched, one line>
  proof:  <exact command> -> <observed result>
```

End with one line: `RESOLVED n/m` plus anything still open. If you could not run the
emulator or the tests, say that plainly instead of reporting a pass.
