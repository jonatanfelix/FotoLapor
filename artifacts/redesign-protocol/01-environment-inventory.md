# Phase 1 — Environment Inventory (2026-12-10)

| Component | Detail | Status |
|---|---|---|
| OS | Windows 11 (build 26300), x86_64, host TONTON-PC | AVAILABLE & WORKING |
| Agent harness | OMP (oh-my-pi), skills in ~/.agents/skills/, MCP config ~/.omp/agent/mcp.json | AVAILABLE & WORKING |
| MCP servers (config) | 9router, figcraft, bikinmotion | AVAILABLE & WORKING (9router/bikinmotion in session) |
| FigCraft MCP (session toolset) | Configured in mcp.json but not loaded into this session toolset; usable via figcraft-cli headless MCP (25 tools verified) | AVAILABLE BUT MISCONFIGURED |
| FigCraft app/CLI | C:\Program Files\ArtCraft\FigCraft\figcraft-cli.exe 0.20.0; GUI instances running; project figcraft-mcp-test/ (HOME_C V2 doc, 368 nodes, 17 styles) | AVAILABLE & WORKING |
| Craft Anything | Portable 0.1.0 installed + ArtCraft Launcher 0.7.0 in use at D:\app; backend Muse Ember 1.1 Free (ocg) default | AVAILABLE & WORKING |
| Screenshot/Vision | read tool renders PNG inline (model can see screenshots) | AVAILABLE & WORKING |
| Git 2.51.2 / Node 24.11 / npm 11.6 / Python 3.12.9 / JDK 17.0.20 | All on PATH | AVAILABLE & WORKING |
| Android SDK | C:\Android\Sdk; platform android-36; build-tools 35.0.0; emulator 37.2.12; AVD FotoLapor_API36 (google_apis x86_64, no Play Store) | AVAILABLE & WORKING |
| ADB devices | None attached at audit time (emulator service not running); AVD exists | AVAILABLE BUT MISCONFIGURED (needs start) |
| Maestro | Not installed | MISSING -> install Phase 3 |
| Mobile MCP (@mobile-next/mobile-mcp) | Not in mcp.json | MISSING -> install Phase 3 |
| Skills: mobile-design (RubenGlez) | Not present | MISSING -> install Phase 3 |
| Skills: ui-craft | Not present | MISSING -> install Phase 3 |
| Skills: mobile-design-skills (ivan-magda) | Not present | MISSING -> install Phase 3 |
| Skills: impeccable | Not present | MISSING -> install Phase 3 |
| Skills: android/skills (official) | Not present | MISSING -> install relevant Phase 3 |
| Skills: frontend-design | Installed (~/.agents/skills/frontend-design) | AVAILABLE & WORKING |
| Skills: ui-ux-pro-max (both, optional) | Not present; intentionally deferred (conflict risk) | NOT REQUIRED (initially) |
| DESIGN.md (google-labs-code/design.md spec) | Spec repo not present; FotoLapor tokens exist scattered (TemplateWorkspaceTheme.kt, design-tokens-v2.json) | MISSING -> create Phase 3/5 |
| App under redesign | FotoLapor: Kotlin, Jetpack Compose + Material 3, single-activity, Room, CameraX; repo C:\Users\jonatan\Documents\FotoLapor-overnight | AVAILABLE & WORKING |
| Physical device | None detected via ADB | NOT REQUIRED (emulator sufficient) |

Notes:
- FigCraft GUI attached mode (port 43123) times out; GUI not started with --control. Headless MCP is the working path.
- Emulator has no real Play Store (com.android.vending = LicenseChecker stub); APK installs via adb sideload.
- No component needs reinstall: FigCraft, SDK, JDK, Node, Python, Git all working.
