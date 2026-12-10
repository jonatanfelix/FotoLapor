# V2 custom-field storage — synthetic host experiment

**Status: EXPERIMENT IN PROGRESS.** Not a Room migration, Android test, product decision or gate approval.

## Evidence packet and protocol

- Decision: compare additive per-report typed rows against one versioned JSON value set per report. Existing `ReportEntity` has fixed metadata, a pinned template revision/hash and versioned watermark JSON; no typed custom-field store was found in main source.
- Primary success metric, specified before execution: for both candidates, retain two reports' distinct values and original template pins through additive migration, reopen, stable-ID label change, and rollback after a deliberately failed transaction. All specified checks must pass; one failure makes the candidate unsuitable without a fix. Do not infer performance superiority from this fixture.
- Data: two synthetic reports, two field IDs, one pinned template revision, and two label dictionaries; no user data. Alternatives include retaining existing fixed fields until a tested design exists. Invalid/unknown types, realistic device workload, Room identity validation and multi-version migrations remain outside this preliminary experiment.
- Risks: lost report fields or template pins, unintended template changes, and silent unsupported-version handling. Rollback: discard only the synthetic fixture. Do not modify the user database or production schema.
- Sources: [Android Room migration guidance](https://developer.android.com/training/data-storage/room/migrating-db-versions) requires preservation and migration tests; [SQLite atomic commit](https://www.sqlite.org/atomiccommit.html) describes transactional atomicity and its assumptions. Host SQLite is not Android Room.
- Council pre-review: Contrarian—avoid building an unnecessary subsystem; First Principles—values belong to reports and IDs must survive label changes; Risk Officer—failure and schema evolution must not silently discard values; Operator—forms must avoid re-entry; Evidence Keeper—host fixture can disprove basic correctness, not establish production readiness. Verdict: EXPERIMENT REQUIRED.

## Observed host result

Executed an ephemeral Python `sqlite3` fixture on F:, using Python 3.12.9 / SQLite 3.45.3. For both a keyed rows table and a versioned JSON column, assertions passed for additive schema change, close/reopen, independent A/B values, unchanged template ID/revision/hash, unchanged value after a label-dictionary change, rollback of an injected exception, and `foreign_key_check`. Temporary synthetic databases were removed by the fixture. No source, app database, APK or device was modified.

The two reports shared one pinned revision; the label change was a separate dictionary, **not** a test of stored immutable template revisions. No future-version handling, app-level validation, Android Room schema identity, crash recovery, query performance, or field-type compatibility was exercised. The ephemeral command was not saved as a reproducible script; this is exploratory host evidence, not a regression test.

Rows provide a composite-key uniqueness constraint and direct per-field query in the tested SQL; the JSON alternative stores one encoded report value set and requires application parsing in this fixture. This limited experiment cannot establish which design is smallest or safer in the actual app. **Decision: EXPERIMENT REQUIRED; neither candidate selected.** Next: exercise versioned schema/unknown types and Room migration on isolated Android fixtures after the applicable gate, then compare with real product queries and revision persistence. G01/G05 remain open.
