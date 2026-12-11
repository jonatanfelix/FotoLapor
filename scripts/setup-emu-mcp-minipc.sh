#!/usr/bin/env bash
# Sets up the OAuth-gated MCP front-end for the Windows FotoLapor emulator,
# mirroring the AKM/absen lab-testing pattern (oauth.py + systemd + cloudflared).
set -euo pipefail

ROOT=/srv/lab/fotolapor-emu-mcp
PUBLIC=https://mcp.projectnkmtop.my.id
BACKEND=http://100.94.87.56:39282
PORT=8102
HOSTNAME=mcp.projectnkmtop.my.id

mkdir -p "$ROOT/data" "$ROOT/logs"
cd "$ROOT"

install -m 644 /srv/lab/testing/oauth.py "$ROOT/oauth.py"
sed -i 's/^SCOPE = "mcp:akm"$/SCOPE = "mcp:emu"/' "$ROOT/oauth.py"
grep -q 'SCOPE = "mcp:emu"' "$ROOT/oauth.py"

cat > "$ROOT/server.py" <<'PY'
"""OAuth-gated MCP front-end for the FotoLapor Android emulator (Windows host).

Streams /mcp to the supergateway+mobile-mcp backend reachable only over the
Tailscale network; public traffic terminates at the Cloudflare tunnel and must
carry an opaque bearer token minted by oauth.py.
"""
import os
from pathlib import Path

import httpx
import uvicorn
from starlette.applications import Starlette
from starlette.requests import Request
from starlette.responses import Response, StreamingResponse
from starlette.routing import Route

from oauth import build_app

PUBLIC = os.environ["EMU_PUBLIC_URL"].rstrip("/")
BACKEND = os.environ["EMU_BACKEND"].rstrip("/")
PORT = int(os.environ.get("EMU_PORT", "8102"))
DATA_DIR = Path(os.environ.get("EMU_DATA_DIR", "/srv/lab/fotolapor-emu-mcp/data")).resolve()
TIMEOUT = float(os.environ.get("EMU_UPSTREAM_TIMEOUT", "900"))

HOP_BY_HOP = {
    "host", "connection", "keep-alive", "transfer-encoding", "upgrade",
    "proxy-authenticate", "proxy-authorization", "te", "trailer", "content-length",
}


async def proxy(request: Request) -> Response:
    path = request.url.path
    query = request.url.query
    target = BACKEND + path + (f"?{query}" if query else "")
    headers = {k: v for k, v in request.headers.items() if k.lower() not in HOP_BY_HOP}
    body = await request.body()
    client = httpx.AsyncClient(timeout=httpx.Timeout(TIMEOUT, connect=20.0))
    upstream = await client.send(
        client.build_request(request.method, target, headers=headers, content=body),
        stream=True,
    )
    passthrough = {k: v for k, v in upstream.headers.items() if k.lower() not in HOP_BY_HOP}

    async def stream():
        try:
            async for chunk in upstream.aiter_raw():
                yield chunk
        finally:
            await upstream.aclose()
            await client.aclose()

    return StreamingResponse(
        stream(),
        status_code=upstream.status_code,
        headers=passthrough,
        media_type=upstream.headers.get("content-type"),
    )


app = Starlette(routes=[
    Route("/mcp", proxy, methods=["GET", "POST", "DELETE"]),
    Route("/mcp/{rest:path}", proxy, methods=["GET", "POST", "DELETE"]),
])

password_hash = Path(os.environ["EMU_OAUTH_PASSWORD_HASH_FILE"]).read_text().strip()
app = build_app(
    app, PUBLIC, DATA_DIR / "oauth.db",
    os.environ["EMU_OAUTH_USERNAME"], password_hash, os.environ["EMU_OAUTH_SECRET"],
)

if __name__ == "__main__":
    uvicorn.run(app, host="127.0.0.1", port=PORT, log_level="info")
PY

if [ ! -x "$ROOT/venv/bin/python" ]; then
  python3 -m venv "$ROOT/venv"
fi
"$ROOT/venv/bin/pip" install --quiet --upgrade pip
"$ROOT/venv/bin/pip" install --quiet "starlette>=0.41" "uvicorn>=0.30" "httpx>=0.27"

if [ ! -s "$ROOT/password" ]; then
  openssl rand -base64 24 | tr -d '\n' > "$ROOT/password"
  chmod 600 "$ROOT/password"
fi
OWNER_PASSWORD=$(cat "$ROOT/password")
"$ROOT/venv/bin/python" "$ROOT/oauth.py" --password "$OWNER_PASSWORD" > "$ROOT/password.hash"
chmod 600 "$ROOT/password.hash"

if [ ! -s "$ROOT/credentials.env" ]; then
  SECRET=$(openssl rand -base64 48 | tr -d '\n')
  cat > "$ROOT/credentials.env" <<ENV
EMU_PUBLIC_URL=$PUBLIC
EMU_BACKEND=$BACKEND
EMU_PORT=$PORT
EMU_DATA_DIR=$ROOT/data
EMU_AUDIT_LOG=$ROOT/logs/audit.jsonl
EMU_OAUTH_USERNAME=owner
EMU_OAUTH_PASSWORD_HASH_FILE=$ROOT/password.hash
EMU_OAUTH_SECRET=$SECRET
ENV
  chmod 600 "$ROOT/credentials.env"
fi

sudo -n install -m 644 /dev/stdin /etc/systemd/system/fotolapor-emu-mcp.service <<'UNIT'
[Unit]
Description=FotoLapor emulator MCP (OAuth 2.1, mcp.projectnkmtop.my.id)
After=network-online.target
Wants=network-online.target

[Service]
User=jonatan
Group=jonatan
WorkingDirectory=/srv/lab/fotolapor-emu-mcp
EnvironmentFile=/srv/lab/fotolapor-emu-mcp/credentials.env
Environment=PYTHONUNBUFFERED=1
ExecStart=/srv/lab/fotolapor-emu-mcp/venv/bin/python /srv/lab/fotolapor-emu-mcp/server.py
Restart=on-failure
RestartSec=3
NoNewPrivileges=yes
PrivateTmp=yes
ProtectSystem=strict
ProtectHome=read-only
ReadWritePaths=/srv/lab/fotolapor-emu-mcp

[Install]
WantedBy=multi-user.target
UNIT

sudo -n systemctl daemon-reload
sudo -n systemctl enable --now fotolapor-emu-mcp.service
sleep 3
curl -sf -m 10 "http://127.0.0.1:$PORT/healthz" && echo " healthz=ok"
curl -s -m 10 -o /dev/null -w "metadata=%{http_code}\n" "http://127.0.0.1:$PORT/.well-known/oauth-protected-resource"
curl -s -m 10 -o /dev/null -w "mcp_no_token=%{http_code}\n" -X POST "http://127.0.0.1:$PORT/mcp" -H 'content-type: application/json' -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"probe","version":"0"}}}'
