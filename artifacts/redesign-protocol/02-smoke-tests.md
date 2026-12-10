# Phase 4 — Capability Smoke Tests (actual evidence)

## FigCraft (headless MCP via figcraft-cli 0.20.0) — PASS
- Opened copy of test doc, created FRAME 390x844 (fill #F5F8F6), TEXT "Smoke OK — FigCraft MCP" 22px #101828, RECTANGLE button #0F7B5A r12.
- Screenshot render 1 saved: `figcraft-smoke-1.png` — visually confirmed (text + emerald button on canvas).
- Edited text via set_properties -> "Edited OK — v2", re-render saved `figcraft-smoke-2.png` — change visible. Save persisted to copy.
- Driver: `artifacts/redesign-protocol/figcraft_mcp_driver.py` (reusable for Phase 8).
- Attached-GUI mode (port 43123) unavailable (GUI not started with --control); headless is the working path. Original user doc untouched (smoke ran on a copy).

## Skills discovery/readability — PASS (6 installed)
- mobile-design (MIT) — SKILL.md + references/ (modes, critique, craft-floor, navigation, forms, states-edge-cases, platform-android, typography-color, visual-system...) readable.
- ui-craft (MIT) — SKILL.md, scripts/refs.py|sheet.py|measure.py|doctor.py, refs/ (760 sheets, 4,536 screens, patterns/recipes/lessons). `refs.py --list` and query "editor" executed successfully (returned Adobe Photoshop/Denim/Playground/Riverside sheets + measured recipes). Pillow 11.3 present.
- mobile-design-android (MIT, from ivan-magda) — SKILL.md readable (Material 3 Expressive, Compose patterns).
- impeccable (Apache-2.0) — SKILL.md + reference/ + scripts/ readable (independent critic role).
- android-adaptive + android-edge-to-edge (official android/skills, Apache-2.0) — SKILL.md readable.
- frontend-design (pre-existing) — already used in prior session.

## Mobile MCP (mobile-mcp 0.0.7, npm `mobile-mcp`; `@mobile-next/mobile-mcp` 404s) — PASS
- stdio probe: initialize ok, 9 tools (mobile_init, mobile_open_app, mobile_screenshot, mobile_dump_ui, mobile_tap, mobile_swipe, mobile_type, mobile_key_press, mobile_list_packages).
- mobile_init: "Successfully initialized mobile devices."
- mobile_screenshot on emulator-5554 returned image content (~61 KB b64). mobile_dump_ui returned live hierarchy JSON.
- Registered in ~/.omp/agent/mcp.json as `mobile-mcp` (npx -y mobile-mcp) for future sessions; current session uses stdio probe path.
- Note: mobile_open_app arg is `packageName` (not appId).

## Maestro (local CLI 2.13.0, C:\Users\jonatan\tools\maestro) — PASS
- Flow `artifacts/redesign-protocol/maestro/smoke.yaml`: launchApp com.fotolapor.poc, assertVisible "FotoLapor", takeScreenshot — all COMPLETED on FotoLapor_API36 (13.5s). Local only; analytics disabled via env.

## ADB / emulator — PASS (direct path, independent of Mobile MCP)
- emulator-5554 booted (sys.boot_completed=1), FotoLapor APK installed & launched in prior session; screencap + uiautomator dump verified.

## Not verified / deferred
- Maestro Cloud: not used (paid), per protocol.
- FigCraft GUI attached mode: unavailable (see above); not a blocker.
- ui-craft sheet.py/measure.py: refs.py verified; sheet/measure to be exercised in Phase 7/9 if needed.
- Optional UI/UX Pro Max skills: intentionally not installed initially (conflict avoidance).
