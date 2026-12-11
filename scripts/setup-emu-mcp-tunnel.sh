#!/usr/bin/env bash
# Creates the named Cloudflare tunnel + DNS route for the emulator MCP.
set -euo pipefail
NAME=fotolapor-emu-mcp
HOSTNAME=mcp.projectnkmtop.my.id
PORT=8102

sudo -n cloudflared tunnel create "$NAME" 2>&1 | tail -2 || true
TUNNEL_ID=$(sudo -n cloudflared tunnel list --output json 2>/dev/null | python3 -c "import json,sys;print(next(t['id'] for t in json.load(sys.stdin) if t['name']=='$NAME'))")
echo "tunnel_id=$TUNNEL_ID"

sudo -n install -m 600 /dev/stdin "/etc/cloudflared/$NAME.yml" <<YML
tunnel: $TUNNEL_ID
credentials-file: /root/.cloudflared/$TUNNEL_ID.json
ingress:
  - hostname: $HOSTNAME
    service: http://127.0.0.1:$PORT
  - service: http_status:404
YML

sudo -n install -m 644 /dev/stdin "/etc/systemd/system/cloudflared-$NAME.service" <<UNIT
[Unit]
Description=Cloudflare tunnel $NAME ($HOSTNAME)
After=network-online.target
Wants=network-online.target

[Service]
User=root
ExecStart=/usr/local/bin/cloudflared --no-autoupdate --config /etc/cloudflared/$NAME.yml tunnel run
Restart=on-failure
RestartSec=5

[Install]
WantedBy=multi-user.target
UNIT

sudo -n systemctl daemon-reload
sudo -n cloudflared tunnel route dns "$NAME" "$HOSTNAME" 2>&1 | tail -2 || true
sudo -n systemctl enable --now "cloudflared-$NAME.service"
sleep 8
sudo -n systemctl is-active "cloudflared-$NAME.service"
curl -s -m 20 -o /dev/null -w "public_metadata=%{http_code}\n" "https://$HOSTNAME/.well-known/oauth-protected-resource"
curl -s -m 20 -o /dev/null -w "public_mcp_no_token=%{http_code}\n" -X POST "https://$HOSTNAME/mcp" -H 'content-type: application/json' -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"probe","version":"0"}}}'
