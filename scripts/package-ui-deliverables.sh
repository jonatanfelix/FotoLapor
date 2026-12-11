#!/usr/bin/env bash
# Packages the UI/UX redesign deliverables (source is the git HEAD).
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=artifacts/ui-redesign-deliverables
mkdir -p "$OUT/screenshots/before" "$OUT/screenshots/after" "$OUT/logs" "$OUT/openspec"
cp -r docs/ui-audit/before/*.png "$OUT/screenshots/before/" 2>/dev/null || true
cp -r docs/ui-audit/after/*.png "$OUT/screenshots/after/" 2>/dev/null || true
cp docs/ui-audit/README.md "$OUT/"
cp DESIGN.md "$OUT/"
cp -r openspec/changes/08-ui-ux-simplification "$OUT/openspec/"
cp app/build/outputs/apk/debug/app-debug.apk "$OUT/FotoLapor-debug.apk" 2>/dev/null || true
for f in artifacts/ui-redesign-*.log; do [ -f "$f" ] && cp "$f" "$OUT/logs/" || true; done
(sha256sum "$OUT/FotoLapor-debug.apk" 2>/dev/null | awk '{print $1}') > "$OUT/APK_SHA256.txt" || true
git rev-parse HEAD > "$OUT/GIT_HEAD.txt"
git log --oneline -8 > "$OUT/GIT_LOG.txt"
(cd "$OUT" && zip -qr ../ui-redesign-deliverables.zip .)
echo "wrote artifacts/ui-redesign-deliverables.zip"
ls -la artifacts/ui-redesign-deliverables.zip
cat "$OUT/APK_SHA256.txt"
