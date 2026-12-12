#!/usr/bin/env bash
# Packages the UI/UX redesign deliverables (source is the git HEAD).
# Strict: any required artifact missing => explicit failure listing what is
# missing. Nothing is silently skipped.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=artifacts/ui-redesign-deliverables
APK=app/build/outputs/apk/debug/app-debug.apk

missing=()
[ -f "$APK" ] || missing+=("APK not built: $APK (run ./gradlew :app:assembleDebug)")
[ -f docs/ui-audit/README.md ] || missing+=("docs/ui-audit/README.md")
[ -f DESIGN.md ] || missing+=("DESIGN.md")
[ -f openspec/changes/08-ui-ux-simplification/tasks.md ] || missing+=("openspec/changes/08-ui-ux-simplification/tasks.md")
[ -d docs/ui-audit/before ] && [ "$(find docs/ui-audit/before -name '*.png' | wc -l)" -gt 0 ] || missing+=("docs/ui-audit/before/*.png (before screenshots)")
[ -d docs/ui-audit/after ] && [ "$(find docs/ui-audit/after -name '*.png' | wc -l)" -gt 0 ] || missing+=("docs/ui-audit/after/*.png (after screenshots)")
[ -d artifacts/built-in-samples ] && [ "$(find artifacts/built-in-samples -name '*.pdf' | wc -l)" -ge 8 ] || missing+=("artifacts/built-in-samples/*.pdf (run TemplateFamilySamplesInstrumentedTest and pull c04-samples)")
if [ "${#missing[@]}" -gt 0 ]; then
  echo "PACKAGING FAILED - missing required artifacts:" >&2
  printf ' - %s\n' "${missing[@]}" >&2
  exit 1
fi

mkdir -p "$OUT/screenshots/before" "$OUT/screenshots/after" "$OUT/logs" "$OUT/openspec"
cp -r docs/ui-audit/before/*.png "$OUT/screenshots/before/"
cp -r docs/ui-audit/after/*.png "$OUT/screenshots/after/"
cp docs/ui-audit/README.md "$OUT/"
cp DESIGN.md "$OUT/"
cp -r openspec/changes/08-ui-ux-simplification "$OUT/openspec/"
cp "$APK" "$OUT/FotoLapor-debug.apk"
mkdir -p "$OUT/pdf-samples"
cp artifacts/built-in-samples/*.pdf artifacts/built-in-samples/*.png "$OUT/pdf-samples/"
for f in artifacts/ui-redesign-*.log; do [ -f "$f" ] && cp "$f" "$OUT/logs/" || true; done
sha256sum "$OUT/FotoLapor-debug.apk" | awk '{print $1}' > "$OUT/APK_SHA256.txt"
git rev-parse HEAD > "$OUT/GIT_HEAD.txt"
git log --oneline -8 > "$OUT/GIT_LOG.txt"
rm -f artifacts/ui-redesign-deliverables.zip
if command -v zip >/dev/null 2>&1; then
  (cd "$OUT" && zip -qr ../ui-redesign-deliverables.zip .)
else
  python -c "
import sys, zipfile
from pathlib import Path
out = Path('artifacts/ui-redesign-deliverables.zip')
root = Path('artifacts/ui-redesign-deliverables')
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
    for p in sorted(root.rglob('*')):
        if p.is_file():
            z.write(p, p.relative_to(root).as_posix())
print('zipped via python zipfile')
"
fi
echo "wrote artifacts/ui-redesign-deliverables.zip"
ls -la artifacts/ui-redesign-deliverables.zip
cat "$OUT/APK_SHA256.txt"
