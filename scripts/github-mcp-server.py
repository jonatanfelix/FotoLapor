"""OAuth-gated proxy to GitHub's remote MCP server (read-only PAT).

ChatGPT connectors cannot send a static bearer token, so this service terminates
OAuth 2.1 (same oauth.py gate as the emulator bridge) and injects the PAT for
the upstream GitHub MCP endpoint. The PAT never leaves this host.
"""
import hashlib
import logging
import os
from pathlib import Path

import httpx
import uvicorn
from starlette.applications import Starlette
from starlette.requests import Request
from starlette.responses import Response, StreamingResponse
from starlette.routing import Route

from oauth import build_app

logger = logging.getLogger("gh-mcp")

PUBLIC = os.environ["GH_PUBLIC_URL"].rstrip("/")
UPSTREAM = os.environ.get("GH_UPSTREAM_URL", "https://api.githubcopilot.com/mcp/").rstrip("/")
TOKEN_FILE = Path(os.environ["GH_TOKEN_FILE"])
PORT = int(os.environ.get("GH_PORT", "8105"))
DATA_DIR = Path(os.environ.get("GH_DATA_DIR", "/srv/lab/fotolapor-github-mcp/data")).resolve()
TIMEOUT = float(os.environ.get("GH_UPSTREAM_TIMEOUT", "300"))
MAX_BODY_BYTES = 4 * 1024 * 1024

DROP = {
    "host", "connection", "keep-alive", "transfer-encoding", "upgrade",
    "proxy-authenticate", "proxy-authorization", "te", "trailer", "content-length",
    "authorization", "accept-encoding",
}


class TrustedClientIp:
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


class BearerHeader:
    """Canonicalise the OAuth scheme; log rejected credentials by fingerprint."""

    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http" or not scope.get("path", "").startswith("/mcp"):
            await self.app(scope, receive, send)
            return
        rewritten = []
        for key, value in scope.get("headers") or []:
            if key.lower() == b"authorization":
                scheme, _, credential = value.decode("latin-1").strip().partition(" ")
                if scheme.lower() == "bearer" and credential.strip():
                    value = b"Bearer " + credential.strip().encode("latin-1")
            rewritten.append((key, value))
        scope = dict(scope)
        scope["headers"] = rewritten

        async def send_logged(message):
            if message["type"] == "http.response.start" and message.get("status") == 401:
                credential = next(
                    (v.decode("latin-1") for k, v in rewritten if k.lower() == b"authorization"), "<none>",
                )
                token = credential[7:] if credential.startswith("Bearer ") else ""
                logger.warning(
                    "mcp 401 scheme=%s token_len=%d hash=%s",
                    credential.split(" ")[0], len(token),
                    hashlib.sha256(token.encode()).hexdigest()[:12] if token else "-",
                )
            await send(message)

        await self.app(scope, receive, send_logged)


async def proxy(request: Request) -> Response:
    declared = request.headers.get("content-length")
    if declared and declared.isdigit() and int(declared) > MAX_BODY_BYTES:
        return Response("payload too large", status_code=413)
    body = await request.body()
    if len(body) > MAX_BODY_BYTES:
        return Response("payload too large", status_code=413)

    pat = TOKEN_FILE.read_text().strip() if TOKEN_FILE.exists() else ""
    if not pat:
        return Response("GitHub token not provisioned", status_code=503)

    target = UPSTREAM + request.url.path.removeprefix("/mcp") + (f"?{request.url.query}" if request.url.query else "")
    headers = {k: v for k, v in request.headers.items() if k.lower() not in DROP}
    headers["authorization"] = f"Bearer {pat}"
    headers["accept"] = "application/json, text/event-stream"
    headers.setdefault("x-mcp-readonly", "true")

    client = httpx.AsyncClient(timeout=httpx.Timeout(TIMEOUT, connect=20.0), follow_redirects=True)
    upstream = await client.send(
        client.build_request(request.method, target, headers=headers, content=body), stream=True,
    )
    passthrough = {k: v for k, v in upstream.headers.items() if k.lower() not in DROP}

    async def stream():
        try:
            async for chunk in upstream.aiter_raw():
                yield chunk
        finally:
            await upstream.aclose()
            await client.aclose()

    return StreamingResponse(
        stream(), status_code=upstream.status_code, headers=passthrough,
        media_type=upstream.headers.get("content-type"),
    )


app = Starlette(routes=[
    Route("/mcp", proxy, methods=["GET", "POST", "DELETE"]),
    Route("/mcp/{rest:path}", proxy, methods=["GET", "POST", "DELETE"]),
])

password_hash = Path(os.environ["GH_OAUTH_PASSWORD_HASH_FILE"]).read_text().strip()
app = build_app(
    app, PUBLIC, DATA_DIR / "oauth.db",
    os.environ["GH_OAUTH_USERNAME"], password_hash, os.environ["GH_OAUTH_SECRET"],
)
app = TrustedClientIp(BearerHeader(app))

if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO)
    uvicorn.run(app, host="127.0.0.1", port=PORT, log_level="info")
