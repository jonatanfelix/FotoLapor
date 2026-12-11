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

## Security posture

- `/mcp` without a bearer token → `401` + `WWW-Authenticate` pointing at the protected-resource metadata.
- Tokens are opaque, hashed at rest, single-resource (`mcp:emu`), 1 h TTL; refresh tokens 30 days.
- Login: 10 attempts / 15 min per client IP, constant-time comparisons, CSRF token on the consent form.
- Raw Python/urllib user agents are blocked by the zone's bot protection (Cloudflare 1010); browsers,
  curl and ChatGPT's connector traffic are allowed. If ChatGPT gets 403 at connect time, add a WAF
  "Skip" rule for host `mcp.projectnkmtop.my.id` rather than disabling bot protection zone-wide.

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
