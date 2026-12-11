# Emulator MCP for GPT — FotoLapor (public endpoint)

`https://mcp.projectnkmtop.my.id/mcp` — OAuth 2.1 protected MCP server that drives the
`FotoLapor_API36` Android emulator and, for tools that request screenshots/source, the
FotoLapor debug build installed there.

## Topology

| Hop | Where | Notes |
|---|---|---|
| GPT / ChatGPT connector | internet | HTTPS, OAuth 2.1 (`client_credentials` + authorization code + PKCE S256) |
| Cloudflare tunnel `fotolapor-emu-mcp` | MiniPC, `/etc/cloudflared/fotolapor-emu-mcp.yml` | `mcp.projectnkmtop.my.id` → `127.0.0.1:8104` |
| OAuth gate + MCP proxy `fotolapor-emu-mcp.service` | MiniPC, `/srv/lab/fotolapor-emu-mcp` | reuses the AKM/lab `oauth.py`; opaque tokens in `data/oauth.db`, login rate limit, CSRF |
| `supergateway` (streamable HTTP) | Windows workstation | `127.0.0.1:39282`, publishing stdio `mobile-mcp` |
| `mobile-mcp` | Windows workstation | `ANDROID_SERIAL=emulator-5554`, adb from `C:\Android\Sdk\platform-tools` |

The MiniPC reaches the Windows backend only over Tailscale (`100.94.87.56:39282`, published
by `tailscale serve --tcp`, tailnet-only). Nothing on the Windows host listens publicly.

## Credentials

- Owner login: username `owner`, password in `sudo cat /srv/lab/fotolapor-emu-mcp/password` (MiniPC).
  Only the PBKDF2 hash is used by the service (`password.hash`); both files are `chmod 600`.
- Rotate: write a new password, then
  `venv/bin/python oauth.py --password "$(cat password)" > password.hash && sudo systemctl restart fotolapor-emu-mcp`.
  Existing tokens stay valid until they expire (1 h); delete `data/oauth.db` to revoke all.

## Operations

Windows host (auto-start at logon via `%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup\FotoLapor-emu-mcp.cmd`):

- Restart bridge: kill the `supergateway` process, then run `scripts\start-emu-mcp-host.cmd`.
- Emulator must be running before the bridge is useful; `mobile_init` fails otherwise.
- One adb target only: the script disconnects `127.0.0.1:5555` / tailnet entries so
  `mobile-mcp` never hits "more than one device/emulator".

MiniPC services:

- `sudo systemctl status fotolapor-emu-mcp cloudflared-fotolapor-emu-mcp`
- Logs: `sudo journalctl -u fotolapor-emu-mcp -u cloudflared-fotolapor-emu-mcp -f`
- Health: `curl -s https://mcp.projectnkmtop.my.id/.well-known/oauth-protected-resource`


## Tool surface (27 tools, `scripts/qa_mcp_server.py`)

Interaction: `mobile_init`, `mobile_device_info`, `mobile_list_devices`, `mobile_select_device`,
`mobile_dump_ui`, `mobile_screenshot`, `mobile_tap`, `mobile_swipe`, `mobile_type`,
`mobile_key_press`, `mobile_list_packages`, `mobile_open_app`.

Diagnosis and regression: `mobile_app_info`, `mobile_logcat` (capped, filter/clear), `mobile_install_apk`
(repo build outputs only), `mobile_run_instrumentation` (FotoLapor classes only), `mobile_force_stop`,
`mobile_clear_app_data` (needs `confirm="yes-delete-app-data"`), `mobile_set_permission`
(allowlisted permissions), `mobile_set_font_scale` (0.85–2.0), `mobile_set_orientation`,
`mobile_set_network` (offline/online/airplane), `mobile_performance_stats` (PSS/heap/frames/jank),
`mobile_pull_artifact` (app external dir + QA temp only), `mobile_push_fixture` (repo fixtures ≤64 MiB),
`mobile_record_screen` (3–120 s), `mobile_camera_fixture` (virtual-scene wall/table texture).

No tool accepts a shell string: every call maps to a fixed adb invocation with validated
arguments. Guards: device allowlist (`emulator-5554/5556/5558`), package allowlist
(`com.fotolapor.poc`, `com.fotolapor.poc.test`), repo-scoped APK/fixture paths, device path
prefix allowlist, output caps, 4 MiB proxy body cap, and an append-only audit trail at
`artifacts/qa-mcp/audit.jsonl` (tool, args, status, duration, device).

## Security posture

Verified 2026-12-11:

| Control | State | Evidence |
|---|---|---|
| `/mcp` without token | `401` + `WWW-Authenticate` + resource metadata | public curl |
| Tokens | opaque, SHA-256 at rest, bound to `mcp:emu`, 1 h TTL, refresh 30 d | `oauth.db` `tokens` rows store hashes only |
| Login brute force | 10 tries / 15 min **per real client IP**, constant-time compare, CSRF | audit row records `203.0.113.7`, not `127.0.0.1` |
| Spoofed client IP | Cloudflare strips client-supplied `CF-Connecting-IP` (`403` on spoof attempt) | public test |
| Oversized bodies | rejected before buffering (`413`/reset, 4 MiB cap) | 5 MiB POST rejected; `initialize` still 200 |
| Tunnel | outbound-only from MiniPC, no inbound port on either host | `cloudflared` connections to 4 CF edges |
| Windows exposure | supergateway bound `127.0.0.1`, published to tailnet only via `tailscale serve` | `ss`/bind args |
| Accept negotiation | proxy forces `application/json, text/event-stream`; backend returns 406 for other combinations | ChatGPT-style `Accept: application/json` now gets 200 + 9 tools |
| Auth scheme case | proxy canonicalises `bearer` → `Bearer` and logs rejected token fingerprints | 401 log shows scheme + hash prefix only |
| Raw script UA | zone bot protection blocks `Python-urllib` (`1010`) | probe |
| Emulator data | no Google account signed in, test fixtures only | `dumpsys account` shows authenticator definitions, no `Account{}` |

Residual risks (accepted, with remedy):

1. **Tailnet bypass.** `100.94.87.56:39282` (MCP) and `:5555` (adb shell) are reachable by every
   device in the tailnet, skipping OAuth. All four devices belong to the same owner. Remedy:
   Tailscale ACL `"dst": ["fotolapor-ws:39282"]` for the MiniPC node only, and drop the `5555`
   publish when no longer needed (`tailscale serve --tcp 5555 off`).
2. **Single shared password, no MFA.** Leak = full emulator control until rotation. Rotate via
   the password/hash + restart recipe above; delete `data/oauth.db` to revoke every token.
3. **No per-token revocation UI.** Deleting the DB is the blunt switch; the 1 h TTL bounds exposure.
4. **Debug build on the AVD.** `run-as com.fotolapor.poc` yields app-private files; keep this AVD
   free of personal accounts or media.

## Verifying without a browser

```bash
B=https://mcp.projectnkmtop.my.id
PW=$(ssh -i ~/.ssh/mini-pc jonatan@192.168.18.95 'cat /srv/lab/fotolapor-emu-mcp/password')
V=abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJK
C=$(printf '%s' "$V" | openssl dgst -sha256 -binary | openssl base64 -A | tr '+/' '-_' | tr -d '=')
CID=$(curl -s -X POST $B/oauth/register -H 'content-type: application/json' \
  -d '{"redirect_uris":["https://chatgpt.com/connector_platform_oauth_redirect"],"grant_types":["authorization_code"]}' \
  | sed -n 's/.*"client_id":"\([^"]*\)".*/\1/p')
CS=$(curl -s "$B/oauth/authorize?client_id=$CID&redirect_uri=https://chatgpt.com/connector_platform_oauth_redirect&response_type=code&code_challenge=$C&code_challenge_method=S256&state=s1&resource=$B/mcp" \
  | sed -n 's/.*name="csrf" value="\([^"]*\)".*/\1/p')
CODE=$(curl -s -o /dev/null -w '%{redirect_url}' -X POST $B/oauth/authorize \
  --data-urlencode response_type=code --data-urlencode "client_id=$CID" \
  --data-urlencode "redirect_uri=https://chatgpt.com/connector_platform_oauth_redirect" \
  --data-urlencode state=s1 --data-urlencode "code_challenge=$C" \
  --data-urlencode code_challenge_method=S256 --data-urlencode "resource=$B/mcp" \
  --data-urlencode "scope=mcp:emu" --data-urlencode "csrf=$CS" \
  --data-urlencode username=owner --data-urlencode "password=$PW" | sed -n 's/.*[?&]code=\([^&]*\).*/\1/p')
AT=$(curl -s -X POST $B/oauth/token --data-urlencode grant_type=authorization_code \
  --data-urlencode "code=$CODE" --data-urlencode "client_id=$CID" \
  --data-urlencode "redirect_uri=https://chatgpt.com/connector_platform_oauth_redirect" \
  --data-urlencode "code_verifier=$V" | sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p')
curl -s -X POST $B/mcp -H "authorization: Bearer $AT" -H 'content-type: application/json' \
  -H 'accept: application/json, text/event-stream' \
  -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"mobile_init","arguments":{}}}'
```
