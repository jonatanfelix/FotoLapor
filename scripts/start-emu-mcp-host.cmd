@echo off
REM Starts the Android-side half of the FotoLapor emulator MCP bridge.
REM The public OAuth endpoint lives on the MiniPC (mcp.projectnkmtop.my.id ->
REM /srv/lab/fotolapor-emu-mcp); this host only exposes the raw MCP backend to
REM the tailnet via `tailscale serve --tcp 39282`.
setlocal
set PATH=C:\Program Files\nodejs;C:\Android\Sdk\platform-tools;C:\Program Files\Tailscale;%PATH%
set ANDROID_SERIAL=emulator-5554

REM Keep exactly one adb target so mobile-mcp never sees an ambiguous device.
adb disconnect 127.0.0.1:5555 >nul 2>&1
adb disconnect 100.94.87.56:5555 >nul 2>&1

REM Republish the adb port (idempotent) for remote ADB and the MCP backend.
tailscale serve --bg --tcp 5555 tcp://127.0.0.1:5555 >nul 2>&1
tailscale serve --bg --tcp 39282 tcp://127.0.0.1:39282 >nul 2>&1

REM Supergateway: stdio QA MCP -> streamable HTTP on loopback only.
REM scripts\qa_mcp_server.py exposes 27 audited tools (no raw adb shell).
cd /d C:\Users\jonatan\Documents\FotoLapor-overnight
set QA_REPO=C:\Users\jonatan\Documents\FotoLapor-overnight
set QA_ADB=C:\Android\Sdk\platform-tools\adb.exe
npx -y supergateway --stdio "python scripts\qa_mcp_server.py" --host 127.0.0.1 --port 39282 --outputTransport streamableHttp --sessionTimeout 3600000 >> artifacts\qa-mcp\supergateway.log 2>&1
