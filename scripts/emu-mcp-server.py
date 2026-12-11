"""OAuth-gated MCP front-end for the FotoLapor Android emulator (Windows host).

Streams /mcp to the supergateway+mobile-mcp backend reachable only over the
Tailscale network; public traffic terminates at the Cloudflare tunnel and must
carry an opaque bearer token minted by oauth.py.

Hardening notes:
- Only the local Cloudflare tunnel can reach this listener, so CF-Connecting-IP
  is trusted; it replaces the socket address for OAuth rate limiting and audit.
- Request bodies are capped before buffering.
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
PORT = int(os.environ.get("EMU_PORT", "8104"))
DATA_DIR = Path(os.environ.get("EMU_DATA_DIR", "/srv/lab/fotolapor-emu-mcp/data")).resolve()
TIMEOUT = float(os.environ.get("EMU_UPSTREAM_TIMEOUT", "900"))
MAX_BODY_BYTES = int(os.environ.get("EMU_MAX_BODY_BYTES", str(4 * 1024 * 1024)))

HOP_BY_HOP = {
    "host", "connection", "keep-alive", "transfer-encoding", "upgrade",
    "proxy-authenticate", "proxy-authorization", "te", "trailer", "content-length",
}


class TrustedClientIp:
    """Use Cloudflare's real client IP for rate limiting and the audit trail.

    Without this every caller looks like 127.0.0.1, so a single attacker could
    exhaust the login-attempt budget and lock the owner out.
    """

    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        if scope["type"] in {"http", "websocket"}:
            headers = dict(scope.get("headers") or [])
            forwarded = headers.get(b"cf-connecting-ip") or headers.get(b"x-forwarded-for")
            if forwarded:
                host = forwarded.decode("latin-1").split(",")[0].strip()
                if host:
                    scope = dict(scope)
                    scope["client"] = (host, scope.get("client", ("", 0))[1])
        await self.app(scope, receive, send)


async def proxy(request: Request) -> Response:
    declared = request.headers.get("content-length")
    if declared and declared.isdigit() and int(declared) > MAX_BODY_BYTES:
        return Response("payload too large", status_code=413)
    body = await request.body()
    if len(body) > MAX_BODY_BYTES:
        return Response("payload too large", status_code=413)

    target = BACKEND + request.url.path + (f"?{request.url.query}" if request.url.query else "")
    headers = {k: v for k, v in request.headers.items() if k.lower() not in HOP_BY_HOP}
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
app = TrustedClientIp(app)

if __name__ == "__main__":
    uvicorn.run(app, host="127.0.0.1", port=PORT, log_level="info")
