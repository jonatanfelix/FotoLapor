# Physical Android testing — FotoLapor

## Selected path

Use **official Android Wireless Debugging ADB + `scripts/deploy-physical.ps1`** for build, APK transfer/install, instrumentation, and evidence. Use the existing local `qalvinahmad/android-mcp` server in `.omp/mcp.json` for OMP UI actions when that MCP server is mounted in the active OMP session. Do not add a second wireless connector or a device-resident automation agent.

The runner reads the pinned Infinix TLS ADB service serial from `.omp/mcp.json`, requires `Infinix_X6528B`, uses the official SDK `adb.exe`, and reconnects only to the matching currently advertised `_adb-tls-connect._tcp` mDNS endpoint. It builds app and AndroidTest APKs, pushes each over the selected ADB transport, checks device-side SHA-256, installs with `pm install -r`, runs the single 20-photo DOCX→PDF instrumentation test, and pulls only the newly-created app-scoped synthetic evidence directory. It does not uninstall, clear app data, pair, change device settings, or attempt USB after a wireless target is selected.

Run from the project root:

```powershell
powershell.exe -NoProfile -File .\scripts\deploy-physical.ps1
```

Optional parameters are `-Serial` (the exact already-authorized wireless serial) and `-EvidenceRoot`; `-LibraryOnly` is for the runner's Pester test library. Do not use `-Serial` to target the USB transport. With no connected pinned physical phone, the runner only permits its deliberately constrained single-API36-emulator fallback; it refuses ambiguous devices.

## Manual action only when discovery fails

If the pinned wireless service is absent, the user must open Android **Developer options → Wireless debugging** and enable it on the trusted local network. The runner then uses mDNS to discover the current debugging endpoint; no IP/port is copied manually and no new pairing is requested while existing authorization remains. If Android has revoked/forgotten the host authorization, pairing requires the user to approve it on-device; the runner never bypasses that approval. No manual action was needed in the 2026-10-25 run.

## Tailscale transport — workstation side (2026-10-29)

When the handset is not on the workstation's LAN, mDNS advertisement of `_adb-tls-connect._tcp` never reaches the workstation and the pinned TLS service serial cannot be reconnected. Tailscale supplies a stable `100.64.0.0/10` address for both nodes, so ADB can be driven over a direct `IP:port` transport instead. This is the only reason Tailscale is used; it does not replace the local-network path when both devices share a LAN.

Prerequisites outside this repository, both required and both **user actions**:

- Workstation: Windows service `Tailscale` set to `Automatic` and `Running`, node logged into the tailnet. The node was brought up with `tailscale up --hostname=fotolapor-ws --unattended` and is now `fotolapor-ws` = `100.94.87.56`. `--unattended` is confirmed by `"ForceDaemon": true` in `tailscale debug prefs`, so the tunnel survives with no interactive Windows session, which the overnight runs require.
- Handset: Tailscale app installed and signed into the same tailnet with the VPN active, and excluded from XOS battery optimization (the OEM suspends background VPN sessions). Android **Developer options → Wireless debugging** must stay enabled; the app's port changes whenever that toggle or the handset restarts.

Project-local tooling, nothing written outside this directory:

```powershell
powershell.exe -NoProfile -File .\scripts\tailscale-adb.ps1 -Action Status
powershell.exe -NoProfile -File .\scripts\tailscale-adb.ps1 -Action Connect -Port 44137
powershell.exe -NoProfile -File .\scripts\tailscale-adb.ps1 -Action Pair -PairPort 40211 -Code 123456
powershell.exe -NoProfile -File .\scripts\tailscale-adb.ps1 -Action Pin
```

`Status` is read-only (`tailscale status --json` plus `adb devices -l`). `Connect` performs one `adb connect` to the Android peer and then asserts manufacturer `INFINIX`, model `Infinix X6528B`, and API ≥ 33 through the SDK `adb.exe`; it refuses ambiguous peers unless `-Peer` names one. `Pair` requires the ports and code shown on the handset. `-Json` emits one machine-readable object. The script exits non-zero with the backend state and any authentication URL when the workstation is not logged into a tailnet; it never starts, stops, or reconfigures the Tailscale service.

Deployment then uses the verified endpoint directly:

```powershell
powershell.exe -NoProfile -File .\scripts\deploy-physical.ps1 -Serial 100.64.0.9:44137
```

`Get-FotolaporWirelessCandidates` already accepts an IPv4 `IP:port` transport carrying `model:Infinix_X6528B`, so the runner needed no change; `scripts/tailscale-adb.Tests.ps1` pins that acceptance. Prefer passing `-Serial` per run. `-Action Pin` rewrites `ANDROID_MCP_DEVICE` in `.omp/mcp.json` to the endpoint, which makes the port a committed value that goes stale on the next handset restart: with a stale pinned endpoint and no explicit `-Serial`, the runner does not fail — it takes its emulator fallback, and the device kind recorded in the evidence will show `emulator-fallback`.

Verification state: the workstation service, the CLI plumbing, peer resolution, and endpoint acceptance are verified locally (16 Pester cases across both suites pass). End-to-end ADB over Tailscale is **UNVERIFIED** until the handset joins the tailnet; no evidence directory exists for it yet.

### Interaction with the OMP Android MCP

The MCP server resolves its target as `explicit device argument → ANDROID_MCP_DEVICE → single online device → first physical device`. Its value until 2026-10-29 was the mDNS serial `adb-112353743N009882-srw2MF._adb-tls-connect._tcp`, which never appears in `adb devices` on a tailnet-only path. Probed over stdio on 2026-10-29, `android_device_info` with no `device` argument returned `adb.exe: device 'adb-112353743N009882-srw2MF._adb-tls-connect._tcp' not found`, while the same call with `device: "emulator-5554"` succeeded — so the pin, not the tool, is the blocker.

Two workable shapes, chosen by intent:

1. **Emulator only** — pin `ANDROID_MCP_DEVICE` to the AVD serial (`emulator-5554`). Verified 2026-10-29: `android_device_info` and `android_take_screenshot` resolve the emulator with no `device` argument. `deploy-physical.ps1` then selects `emulator-fallback` and requires API 36, and if no emulator is running it throws instead of quietly using a connected phone. The serial shifts when more than one AVD runs.
2. **Handset over the tailnet** — pin via `-Action Pin`, which writes `100.x.y.z:port`; re-run it after each handset restart (the Wireless Debugging port changes), or pass `device: "100.x.y.z:port"` on every MCP call.

Leaving `ANDROID_MCP_DEVICE` empty is a third shape: auto-selection, which prefers a physical device over the emulator — the opposite of shape 1.

The MCP server is spawned per OMP session, so a changed `.omp/mcp.json` takes effect only in a new session started from this project root.

## Supervisor/QC inspection surface (read-only) — 2026-10-29

An external supervisor agent must observe the emulator. **OMP is not that surface**: `opencode serve` on `127.0.0.1:4096` answers `GET /` and `GET /doc` with 200 and no authentication, and it drives a shell tool — publishing it is remote code execution as the logged-in user. The same holds for a full `android-mcp` with install/uninstall tools: a deny-list still leaves a live agent able to act.

`scripts/emulator-inspector/server.js` is a separate, dependency-free process that exposes five read-only ADB observations and nothing else. The allowlist is enforced by absence: a tool that is not registered cannot be called, so no prompt, no jailbreak, and no upstream tool rename can reach a mutating action.

| Tool | Returns |
|---|---|
| `device_info` | manufacturer, model, release, SDK, ABI, boot state, `wm size`, foreground activity |
| `screenshot` | current screen as base64 PNG |
| `ui_tree` | `uiautomator` XML hierarchy |
| `logcat` | tail of the log buffer, `lines` capped at 500 |
| `foreground_app` | foreground package/activity or `null` |

Endpoints: `GET /health` (unauthenticated liveness), `GET /snapshot` (one bundle: device, PNG, UI tree, logcat tail), `POST /mcp` (MCP JSON-RPC: `initialize`, `ping`, `tools/list`, `tools/call`).

Start it with a bearer token, which must exist before the process will bind:

```powershell
node -e "const c=require('node:crypto'),f=require('node:fs');f.mkdirSync('.omp',{recursive:true});f.writeFileSync('.omp/inspector-token',c.randomBytes(32).toString('hex'),{mode:0o600})"
$env:ANDROID_MCP_DEVICE='emulator-5554'; node scripts/emulator-inspector/server.js --port 8787
```

Guards, all verified on 2026-10-29:

- No token configured → exits 1 (`An unauthenticated inspector is never started`).
- `--host 0.0.0.0` without `--allow-public` → exits 1, so a public bind is always a deliberate act.
- `/health` without a token → 200; `/snapshot` without or with a wrong token → 401; token comparison is length-checked `timingSafeEqual`.
- `tools/call` for `android_uninstall_app` or `android_save_screenshot` → JSON-RPC error `-32602`, tool not exposed.
- `screenshot` returns a real PNG (`\x89PNG\r\n\x1a\n`, 94,975 bytes on the current AVD); `device_info` reports `emulator-5554`, API 36, boot completed.
- Per-source rate limit 60 requests/minute; request bodies capped at 64 KiB; `logcat` capped at 500 lines.

Public reachability therefore does not go through OMP: point Tailscale Funnel at the inspector port (`tailscale funnel --bg 8787`), which publishes HTTPS for this node only. That path requires the `funnel` node attribute in the tailnet policy file, and it is genuinely internet-facing — the bearer token is the only gate, so treat a leak as full read access to the emulator screen and rotate `.omp/inspector-token`. `tailscale funnel reset` revokes it.

Current exposure as of 2026-10-29 11:35, after `tailscale serve --bg 8787`:

```
https://fotolapor-ws.taile1e97b.ts.net (tailnet only)
|-- / proxy http://127.0.0.1:8787
```

Tailnet-only, not Funnel. Verified through that hostname: `/health` 200, `POST /mcp` `tools/list` 200, `device_info` returns `emulator-5554`, `android_install_app` → `-32602`, and the same call without a token → 401. Reaching it requires membership in this tailnet, and the token.

The tailnet also gained a second node, `muse` at `100.70.125.90` (same account, no ACL tags, online via relay `nyc`). It reached `fotolapor-ws:22` and the SSH log records only a rejection:

```
10/29/2026 11:27:21 AM  sshd: banner exchange: Connection from 100.70.125.90 port 59662: invalid format
```

No `Accepted` event exists for that address; every accepted login is `jonatan` from `192.168.18.95` using the pre-existing ED25519 key. `sshd` itself predates this work (`sshd.exe` written 2026-10-14) and was not opened, configured, or given credentials here. Because the default tailnet policy allows all member nodes to reach all ports, `muse` can reach `sshd` on 22 — granting it a login is a separate, deliberate decision that has not been made.

### Enabling the advisor role

An MCP client needs `Authorization` headers, which a browser cannot send. `GET /watch?view=<view token>` closes that gap with a plain HTML page (5 s meta refresh) showing device identity, the current screen as a PNG data URI, and the logcat tail. Verified through the tailnet hostname on 2026-10-29:

| Request | Result |
|---|---|
| `/watch` without a token | 401 |
| `/watch?view=<view token>` | 200, 135,258 bytes, contains `<html>`, `data:image/png;base64,iVBOR`, `logcat tail` |
| `/watch?view=<api token>` | 401 |
| `/snapshot?view=<view token>` | 401 |
| `POST /mcp` with the view token | 401 |
| `POST /mcp` with the api token | 200 |

The two credentials are separate files and neither works on the other's routes: `.omp/inspector-token` (header-only, MCP + snapshot) and `.omp/inspector-view-token` (query string, watch page only). A view token in a URL ends up in browser history and proxy logs, which is why it cannot touch `/snapshot` or `/mcp`. Rotate it by rewriting the file and restarting the process.

`docs/setup/tailnet-acl-advisor.hujson` is the draft policy that keeps the advisor to `tcp:443` on `fotolapor-ws` and drops port 22. It depends on giving the Muse node `tag:advisor`, because a tagged node is owned by the tag instead of the user, which removes it from `autogroup:member`; without that tag the broad member grant still covers it. The policy is deny-by-default, so any additional owner device (phone, laptop) must be added explicitly. Use the console's "Preview rules" before saving — a bad grant list can lock out the admin surface.

### Defect queue: the only write path the advisor gets

The advisor cannot command OMP. `opencode serve` is unauthenticated and holds a shell
tool, so "let the advisor tell OMP to fix it" is remote code execution wearing a
report — the same objection as exposing port 4096 directly. What the advisor gets
instead is `scripts/defect-queue/server.js`: it validates a structured defect report
and appends it to `.omp/defects.jsonl`. It executes nothing, edits nothing, and has no
route that reaches another process.

- `POST /ticket` — schema-checked: `verdict` ∈ {PASS, FAIL, BLOCKED}, `severity` ∈
  {blocker, major, minor}, 1–40 findings, field lengths truncated, body ≤ 32 KiB,
  30 requests/minute.
- `GET /tickets` — JSON list; `GET /tickets?format=md` — markdown for handoff.
- Bearer token from `.omp/queue-token`; without it every route is 401.

Verified on 2026-10-29 against the local process and again through the tailnet proxy:

```
no-token GET      : 401
GET tickets       : 200 {"count":0,"tickets":[]}
POST valid        : 201 {"accepted":true,"id":"c3ce90d9-…","path":"defects.jsonl"}
POST bad severity : 400
POST empty finds  : 400
stored count      : 1
markdown bytes    : 347
tailnet POST      : 201 (via https://fotolapor-ws.taile1e97b.ts.net:8443/ticket)
```

Publishing it uses a second serve port, tailnet-only: `tailscale serve --bg --https=8443 http://127.0.0.1:8788`. The ACL draft therefore grants the advisor `tcp:443` and `tcp:8443` and nothing else.

The repair stays a separate, deliberate act. `scripts/dispatch-defects.ps1` reads the queue and invokes OMP once: a new session by default, or an existing session with `-Resume <id prefix>` (which maps to `omp -p -r`, back up the session file to `.omp\session-backups\`, and appends a single turn). Verified on 2026-10-29 by resuming an isolated scratch session by prefix: the file went from two user turns to three and the agent answered the ticket count, while the 785.9 MB target session stayed byte-identical. Whichever session runs, it runs with your authority; the advisor never touches it.

### Operating model going forward

Survives reboot and logout:

| Piece | How it persists | Verified |
|---|---|---|
| Tailscale node | Windows service `Tailscale`, `Automatic`, `ForceDaemon: true` | `tailscale status` → Running |
| Public-to-tailnet mapping | `tailscale serve` config (443 → 8787, 8443 → 8788) | `serve status` lists both |
| Inspector + defect queue | Scheduled Task `FotoLapor observability`, at logon, run level Limited (no elevation) | task started both, `ADVISOR_STACK_PASS` |
| SSH block | Firewall rule, profile `Any` | rule present, `-Rollback` tested |
| Credentials | `.omp/inspector-token`, `.omp/inspector-view-token`, `.omp/queue-token` (untracked) | read by each process at start |

`scripts/start-observability.ps1` is idempotent: a port already listening is skipped, so an extra logon run changes nothing (log shows `skip: port 8787 already listening`).

What breaks silently, and the symptom to look for:

- **Emulator not running or different AVD** → `/health` returns `ok:false` / `deviceReachable:false`; `pinned device online` fails. The pin `emulator-5554` is only valid for one running AVD.
- **Token rotated but prompt not updated** → advisor gets 401 and reports BLOCKED. Rotate, then re-paste the prompt block.
- **Node re-created** → tailnet IPs change and the ACL draft's `hosts` entry goes stale. Prefer `tag:advisor` targets over IP aliases once the ACL is applied.
- **Serve config dropped** (e.g. `tailscale serve reset`) → tailnet URLs 502 while loopback still works.
- **`tailscale` service stopped** → everything above disappears at once; nothing retries.
- **`.omp/defects.jsonl` grows without rotation** → no ticket retention policy exists yet; rotate or truncate weekly if the advisor runs continuously.

Daily loop, in order: `scripts/check-advisor-stack.ps1` → advisor files tickets → `GET /tickets?format=md` → `opencode run` → confirm the fix on `/watch`. The check script prints one PASS/FAIL line per dependency and exits non-zero on the first failure, so it is usable from a wrapper.

Not solved yet, ranked by risk reduced per effort:

1. **Apply the ACL** (`docs/setup/tailnet-acl-advisor.hujson` + `tag:advisor`). Until then the tailnet's default allow-all is the real boundary, and the firewall rule covers only port 22.
2. **Enable Tailnet Lock** — otherwise a compromised admin account can inject a node that looks like yours.
3. **Decide on auto-dispatch.** Today the repair is human-issued by design. Automating it means code changes without supervision; if that is wanted, scope it to a throwaway branch per ticket and no push.
4. **Muse product integration** — only through the Connector Platform submission, which is outside this repository.

### Local belt: inbound SSH from the tailnet is blocked

Air-gapping the ACL is a control-plane change that only takes effect once it is saved. `scripts/block-tailscale-ssh.ps1` adds the same restriction on the host, so the workstation does not depend on the policy being saved correctly.

- Exports the whole firewall policy to `.omp\firewall-policy-<utc>.wfw` first and refuses to continue if the export fails or looks empty.
- Creates `FotoLapor: block Tailscale inbound SSH (tcp 22)`: inbound, `Block`, TCP, port 22, remote `100.64.0.0/10`, profile `Any`, enabled.
- Idempotent: removes and recreates its own rule by display name. `-Rollback` removes it and confirms it is gone.
- Requires an elevated shell and throws otherwise.

Observed after applying on 2026-10-29:

```
BACKUP: .omp\firewall-policy-20261029-043718Z.wfw (479232 bytes)
PROFILE: Any | ACTION: Block | DIRECTION: Inbound
PORT: 22 | REMOTE: 100.64.0.0/255.192.0.0 | ENABLED: True
EXIT_CODE: 0
```

Regression checks after the rule: `sshd` still `Running`, LAN target `192.168.18.10:22` still reachable, and `https://fotolapor-ws.taile1e97b.ts.net/health` still 200. LAN access is unaffected because `192.168.18.0/24` lies outside the blocked range.

Windows Firewall evaluates block rules before allow rules, so this cannot be reopened by a more specific allow rule inside `100.64.0.0/10`. To permit one trusted tailnet device later, narrow `-RemoteRange` rather than adding an allow rule.

Verification limit: a connection from this host to its own tailnet address still succeeds, because same-host traffic is not filtered as inbound — so the rule's effect on a genuine tailnet peer is **UNVERIFIED** until a peer attempts it. Only two nodes exist, and the advisor is not under local control. If the advisor retries, `sshd` should record nothing at all (the packet is dropped before the handshake) rather than the previous `banner exchange: … invalid format`.

Outside this repository: Muse is Meta's agent running in a cloud Secure VM, and its only integration path is the Connector Platform, where an API or MCP connector is submitted with endpoint, credentials, and per-tool Read/Write classification, then reviewed by Meta. A private endpoint is not something Muse can attach to on its own, so "Muse watches the emulator" needs a submitted connector or a human/agent opening the tokenized snapshot URL — not a Tailscale route.

## OMP Android MCP

The existing Android MCP is a local ADB-backed server, pinned to an upstream commit and configured in `.omp/mcp.json`; no companion APK, cloud account, or external data upload is required. Its observed tool set includes UI hierarchy, screenshot, tap/swipe, launch, and logcat, but also includes install/uninstall and system-level actions. Use only the minimum read/UI tools for FotoLapor; do not use device-management/destructive tools. The server configuration has no per-tool allowlist, so capability restriction is operational, not enforced by the config.

The earlier 2026-10-25 19:27 run used ADB fallback because its OMP invocation did not expose the Android MCP action route. For the later run `hybrid-20261025-125002Z`, a fresh OMP child process loaded the existing `.omp/mcp.json` and used only the `fotolapor-android` MCP for app launch, UI hierarchy, screenshot, and logcat. Evidence is under that run directory. The MCP logcat filter is substring-based, not PID-scoped; one OEM recent-app-list line was redacted from the retained evidence. No destructive/system actions were used.

## Evaluated wireless/UI alternatives

| Project | Observed fit | Decision |
|---|---|---|
| [amitkhare/adb-wireless-connector](https://github.com/amitkhare/adb-wireless-connector) | MIT Go tray helper; reconnects against `_adb-tls-connect._tcp` mDNS and retries. It adds a resident host process and its README requires Go 1.26 for a local build. Its core behavior is already handled by the project runner plus official ADB. | **Not installed**; redundant for build/install/instrumentation and adds another process. |
| [deskbtm/android-adb-wlan](https://github.com/deskbtm/android-adb-wlan) | VS Code extension for Windows and Android 11+ wireless ADB, not an OMP integration. Repository README advertises MIT, while the checked-in LICENSE/GitHub metadata identify AGPL-3.0. | **Not installed**; IDE mismatch and unresolved license discrepancy. |
| [KnifeLemon/Droidline](https://github.com/KnifeLemon/Droidline) | MIT Go server plus Android agent, with accessibility service/custom keyboard and additional Android 13 settings/permissions. It offers broader UI automation, but the repository does not establish instrumentation-test execution or silent APK installation. | **Not installed**; unnecessary privilege and device-side footprint for the existing ADB/MCP workflow. |

Primary references: [Android Debug Bridge](https://developer.android.com/tools/adb), [wireless debugging](https://developer.android.com/tools/adb#wireless), and the repositories linked above. No candidate helper was installed.

## Verified run — 2026-10-25

Run evidence: `test-results/physical-device/hybrid-20261025-122709Z/`.

- `adb devices -l` showed the authorized Infinix over Wireless Debugging and the corresponding current mDNS service. USB enumeration was also present, but the runner selected the pinned wireless service; no USB install was repeated.
- `scripts/deploy-physical.ps1` returned `DEPLOYMENT_PASS`; build exit `0`, app/Test APK transfer hashes matched, and both `pm install -r` operations returned `Success` without clearing app data.
- On Infinix X6528B, Android 13/API 33, the focused `importsTwentyPhotosWithoutRequiringAirplaneMode` instrumentation case returned `OK (1 test)`.
- The synthetic DOCX produced a 9-page, 302,396-byte PDF; SHA-256 `d354759f7c38637ce52e3d7b42014437e6c6e09b61f634b5a678196e393c5ffe`. All 20 photos were asserted in order, source hashes stayed unchanged, and the mandatory footer was asserted on all pages. `manual-review.md` records inspection of all nine page rasters.
- Current app screenshot, UI hierarchy, and app-PID logcat are under the run directory. The UI visibly remains a Gate 2 DOCX-import POC, not the product dashboard. No fatal app exception appeared in the captured process log.
- The APK has no `INTERNET` permission, but the phone was not put into airplane mode and its Wi-Fi/mobile data were not changed. This proves a local physical DOCX/PDF flow with no network dependency in the tested app path; it does not claim a physical radio-off test.

The Wi-Fi run proves the selected wireless path works for the current APK. The earlier USB large-transfer timeout remains **unisolated**: no Package Manager result was returned in that failed attempt, so it does not establish a Package Manager defect. Do not repeat the timed-out USB install merely to classify the transport; prefer the verified wireless path.

## Latest hybrid execution — 2026-10-25

- `scripts/deploy-physical.ps1` returned `DEPLOYMENT_PASS` for `test-results/physical-device/hybrid-20261025-125002Z/`; build exit 0, app/Test APK hashes matched over Wi-Fi ADB, and both data-preserving `pm install -r` operations returned `Success`.
- The focused Infinix X6528B/API33 `importsTwentyPhotosWithoutRequiringAirplaneMode` test returned `OK (1 test)` in 2.65 s. PDF: 9 pages, 302,396 bytes, SHA-256 `d354759f7c38637ce52e3d7b42014437e6c6e09b61f634b5a678196e393c5ffe`; it is byte-identical to the previously visually reviewed PDF. All 20 photo IDs/order, source preservation, PDF page rendering and per-page branding footer were asserted.
- Fresh OMP child used the configured Android MCP to launch `com.fotolapor.poc`, observe `.MainActivity`, save a 720×1612 screenshot, capture the 10-node hierarchy and collect logcat. The UI is still the DOCX-import POC; no product dashboard exists. Screenshot: `mcp-app-screen.png`; details: `mcp/mcp-evidence.md`.
- Read-only ADB audit is `test-results/physical-device/hybrid-20261025-125002Z/adb-server-audit.md`. Both discovered ADB clients were version 37.0.1; the SDK server/mDNS endpoint and Wi-Fi path worked. The historical large USB install timeout remains unisolated; it was not retried. No pairing or handset setting change occurred.
- This run reproduced the same APK hashes as the preceding run; it verifies the requested hybrid deployment/UI path, not new product implementation. Formal Gate 2 remains `IN_PROGRESS`; remaining criteria are in `docs/engineering/GATE-2-FINAL-CHECKLIST.md`.
