# Refinement III: desktop and Android MCP QC

Kamera, Foto and Laporan now use one report creation flow. Check Servis AC > Preview & grid, change the grid, confirm it is retained, then export to PDF. Check that Dua sisi produces two distinct watermark areas with a blank profile and when switching from Lapangan. On desktop, check typing and retaining a synthetic title and caption with the physical keyboard.

Reference QA: 380 JVM tests, 37 selected emulator tests on API 24, 14 on API 36. Android 7 share chooser was confirmed manually; its automated chooser wait timed out. No physical Android device validation or public release.

Tested debug APK SHA-256: 0e3435872446c0e08bdd7f2b9e5012c0d0a8246c48678f5d3c3b7bbdf0cea45f. This identifies the tested file; it does not guarantee that another build is byte-identical. This branch adds source, OpenSpec and built-in fixtures, not the APK or raw QA evidence.
