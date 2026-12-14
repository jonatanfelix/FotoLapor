# Contributing

1. Describe the problem and the smallest useful change. For UX issues include Android API, screen size, entry point, and reproduction steps.
2. Use a new branch. Keep UI, data migration, and build-system changes separate when possible.
3. Run `:app:testDebugUnitTest` and `:app:assembleDebug`. For camera, PDF, backup or database changes, run the relevant instrumentation tests on an isolated emulator. State anything not tested.
4. Use synthetic photos, names, and locations. Never upload customer reports, private logs, access tokens, keystores, or emulator snapshots.

For a new database schema, include its migration and tests against an old snapshot made from synthetic records. For report rendering, verify that previously saved reports can still be opened and exported.
