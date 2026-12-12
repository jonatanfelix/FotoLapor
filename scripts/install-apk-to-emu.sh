#!/usr/bin/env bash
# Build -> install -> launch an APK on the FotoLapor QA emulator so the
# GPT-facing Android MCP (mobile-mcp on :39282) can inspect it right away.
#
# Usage:
#   scripts/install-apk-to-emu.sh app/build/outputs/apk/debug/app-debug.apk
#   scripts/install-apk-to-emu.sh --project /d/MyApp --apk app/build/outputs/apk/debug/app-debug.apk
#   scripts/install-apk-to-emu.sh app-debug.apk --clear-data
#   scripts/install-apk-to-emu.sh app-debug.apk --no-launch
#
# Options:
#   --project DIR   Run ./gradlew :app:assembleDebug in DIR first (default: repo root).
#   --serial NAME   adb serial (default emulator-5554). mobile-mcp only tolerates ONE device.
#   --clear-data    pm clear before launch (fresh first-run path, discards app data).
#   --no-launch     Install only.
set -euo pipefail

ADB=${ADB:-/c/Android/Sdk/platform-tools/adb.exe}
SDK=${ANDROID_HOME:-/c/Android/Sdk}
# Accept a Windows-style SDK path (C:\Android\Sdk) from the environment.
case "$SDK" in
  [A-Za-z]:[\\/]*)
    _drive=$(printf '%s' "$SDK" | cut -c1 | tr 'A-Z' 'a-z')
    _rest=$(printf '%s' "$SDK" | sed -E 's#^[A-Za-z]:[\\/]##; s#\\#/#g')
    SDK="/$_drive/$_rest"
    ;;
esac
SERIAL=emulator-5554
PROJECT=""
APK=""
CLEAR=0
LAUNCH=1

while [ $# -gt 0 ]; do
  case "$1" in
    --project) PROJECT="$2"; shift 2 ;;
    --serial) SERIAL="$2"; shift 2 ;;
    --clear-data) CLEAR=1; shift ;;
    --no-launch) LAUNCH=0; shift ;;
    -h|--help) sed -n '2,20p' "$0"; exit 0 ;;
    *) APK="$1"; shift ;;
  esac
done

[ -n "$PROJECT" ] || PROJECT="$(cd "$(dirname "$0")/.." && pwd)"
[ -n "$APK" ] || { echo "error: pass an APK path (or --help)" >&2; exit 2; }
[ -f "$APK" ] || { echo "error: APK not found: $APK" >&2; exit 2; }

step() { printf '\n== %s\n' "$1"; }

step "Building (optional step is skipped unless --project points at a gradle project)"
if [ -x "$PROJECT/gradlew" ] || [ -f "$PROJECT/gradlew.bat" ]; then
  if [ "${SKIP_BUILD:-0}" != "1" ]; then
    ( cd "$PROJECT" && ./gradlew :app:assembleDebug --offline ) | tail -3
  fi
fi

step "Checking emulator state"
mapfile -t DEVICES < <("$ADB" devices | awk 'NR>1 && $2=="device" {print $1}')
printf 'devices: %s\n' "${DEVICES[*]:-<none>}"
if [ "${#DEVICES[@]}" -ne 1 ]; then
  echo "error: mobile-mcp needs exactly ONE adb target (it has no device picker)." >&2
  echo "       Active: ${DEVICES[*]:-none}. Kill the extras: adb -s <serial> emu kill" >&2
  exit 3
fi
if [ "${DEVICES[0]}" != "$SERIAL" ]; then
  echo "error: only device is ${DEVICES[0]} but --serial=$SERIAL" >&2
  exit 3
fi

step "Reading manifest identity"
AAPT=$(ls -1 "$SDK"/build-tools/*/aapt2 "$SDK"/build-tools/*/aapt2.exe "$SDK"/build-tools/*/aapt "$SDK"/build-tools/*/aapt.exe 2>/dev/null | sort -V | tail -1 || true)
if [ -z "$AAPT" ]; then
  echo "error: aapt2 not found under $SDK/build-tools" >&2
  exit 4
fi
# Windows binaries cannot read MSYS-style /c/... paths.
if command -v cygpath >/dev/null 2>&1; then
  AAPT_WIN=$(cygpath -w "$AAPT"); APK_WIN=$(cygpath -w "$APK")
else
  AAPT_WIN=$(printf '%s' "$AAPT" | sed -E 's#^/([a-zA-Z])/#\U\1:/#')
  APK_WIN=$(printf '%s' "$APK" | sed -E 's#^/([a-zA-Z])/#\U\1:/#')
fi
BADGING=$("$AAPT_WIN" dump badging "$APK_WIN" 2>/dev/null || true)
PKG=$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -1)
ACT=$(printf '%s\n' "$BADGING" | sed -n "s/.*launchable-activity: name='\([^']*\)'.*/\1/p" | head -1)
[ -n "$PKG" ] || { echo "error: cannot read package name from $APK" >&2; exit 4; }
printf 'package: %s\nactivity: %s\n' "$PKG" "${ACT:-<none>}"

step "Installing $APK"
"$ADB" -s "$SERIAL" install -r "$APK"

if [ "$CLEAR" = "1" ]; then
  step "Clearing app data ($PKG)"
  "$ADB" -s "$SERIAL" shell pm clear "$PKG"
fi

if [ "$LAUNCH" = "1" ] && [ -n "$ACT" ]; then
  step "Launching $PKG/$ACT"
  "$ADB" -s "$SERIAL" shell am force-stop "$PKG" || true
  "$ADB" -s "$SERIAL" shell am start -n "$PKG/$ACT"
  sleep 3
  printf '\nforeground: %s\n' \
    "$("$ADB" -s "$SERIAL" shell dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity || echo unknown)"
fi

cat <<EOF

== Ready for GPT QC over MCP
The MCP backend on :39282 exposes: mobile_open_app, mobile_dump_ui, mobile_screenshot,
mobile_tap, mobile_swipe, mobile_type, mobile_key_press, mobile_list_packages, mobile_init.
Ask the QC agent to:
  1. mobile_open_app({"packageName":"$PKG"})
  2. mobile_dump_ui()            # read the real tree
  3. mobile_screenshot()         # visual state
  4. mobile_tap / mobile_type / mobile_key_press for the walkthrough
Note: installing needs adb or the QA MCP (mobile_install_apk); the mobile-mcp tool set above
has no install tool, so run this script again for the next build.
EOF
