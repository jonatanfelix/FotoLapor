#!/usr/bin/env python3
"""FotoLapor QA MCP server (stdio JSON-RPC).

Exposes exactly the tools needed to test the FotoLapor Android build and nothing
more: no arbitrary shell, no /data access, package/path/device allowlists,
destructive operations behind an explicit confirmation string, every call
appended to an audit log.

Transport: newline-delimited JSON-RPC 2.0 on stdin/stdout (wrapped by
supergateway into streamable HTTP; OAuth terminates on the MiniPC).
"""
from __future__ import annotations

import base64
import json
import os
import re
import shlex
import subprocess
import sys
import time
from pathlib import Path

ADB = os.environ.get("QA_ADB", r"C:\Android\Sdk\platform-tools\adb.exe")
REPO = Path(os.environ.get("QA_REPO", r"C:\Users\jonatan\Documents\FotoLapor-overnight")).resolve()
AUDIT = REPO / "artifacts" / "qa-mcp" / "audit.jsonl"
PULL_DIR = REPO / "artifacts" / "qa-mcp" / "pulled"

ALLOWED_SERIALS = {"emulator-5554", "emulator-5556", "emulator-5558"}
APP_PKG = "com.fotolapor.poc"
TEST_PKG = "com.fotolapor.poc.test"
ALLOWED_PACKAGES = {APP_PKG, TEST_PKG}
ALLOWED_PERMISSIONS = {
    "android.permission.CAMERA",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.READ_MEDIA_IMAGES",
}
DEVICE_PULL_PREFIXES = (
    f"/sdcard/Android/data/{APP_PKG}/files",
    "/sdcard/Download/fotolapor-qa",
    "/data/local/tmp/fotolapor-qa",
)
LOCAL_PUSH_PREFIXES = (
    REPO / "app" / "src" / "androidTest" / "assets",
    REPO / "docs" / "fixtures",
    REPO / "artifacts" / "qa-mcp" / "fixtures",
)
APK_PREFIXES = (REPO / "app" / "build" / "outputs",)
CONFIRM_APP_DATA = "yes-delete-app-data"

_current_serial = os.environ.get("ANDROID_SERIAL", "emulator-5554")


class ToolError(Exception):
    pass


def audit(tool: str, args: dict, status: str, detail: str = "", ms: int = 0) -> None:
    try:
        AUDIT.parent.mkdir(parents=True, exist_ok=True)
        with AUDIT.open("a", encoding="utf-8") as fh:
            fh.write(json.dumps({
                "ts": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
                "serial": _current_serial, "tool": tool, "args": args,
                "status": status, "detail": detail[:300], "ms": ms,
            }, ensure_ascii=False) + "\n")
    except Exception:
        pass


def adb(*args: str, serial: str | None = None, timeout: int = 120, binary: bool = False):
    cmd = [ADB, "-s", serial or _current_serial, *args]
    proc = subprocess.run(cmd, capture_output=True, timeout=timeout)
    out = proc.stdout if binary else proc.stdout.decode("utf-8", "replace")
    err = proc.stderr.decode("utf-8", "replace")
    if proc.returncode != 0:
        raise ToolError(f"adb {' '.join(args[:2])} failed ({proc.returncode}): {(err or '').strip()[:400]}")
    return out


def shell(*args: str, timeout: int = 120) -> str:
    return adb("shell", *args, timeout=timeout)


def require_serial(serial: str) -> str:
    if serial not in ALLOWED_SERIALS:
        raise ToolError(f"device not allowlisted: {serial}")
    return serial


def mode(serial: str) -> None:
    global _current_serial
    _current_serial = require_serial(serial)


def int_in(value, name: str, lo: int, hi: int) -> int:
    try:
        n = int(value)
    except Exception:
        raise ToolError(f"{name} must be an integer")
    if not lo <= n <= hi:
        raise ToolError(f"{name} out of range {lo}..{hi}")
    return n


def safe_pkg(pkg: str) -> str:
    if pkg not in ALLOWED_PACKAGES:
        raise ToolError(f"package not allowlisted: {pkg}")
    return pkg


def safe_local(path: str, prefixes) -> Path:
    resolved = Path(path).resolve() if os.path.isabs(path) else (REPO / path).resolve()
    if not any(resolved == p or p in resolved.parents for p in prefixes):
        raise ToolError(f"path outside allowlist: {resolved}")
    if not resolved.exists():
        raise ToolError(f"path missing: {resolved}")
    return resolved


def safe_remote(path: str) -> str:
    if ".." in path or not any(path.startswith(p) for p in DEVICE_PULL_PREFIXES):
        raise ToolError(f"device path outside allowlist: {path}")
    return path


# --------------------------------------------------------------------------- tools

def t_init(a):
    serial = require_serial(a.get("serial") or _current_serial)
    state = adb("get-state", serial=serial).strip()
    if state != "device":
        raise ToolError(f"device not ready: {state}")
    mode(serial)
    return f"initialized {serial} (API {shell('getprop ro.build.version.sdk').strip()})"


def t_device_info(a):
    return "\n".join([
        f"serial={_current_serial}",
        f"avd={shell('getprop ro.boot.qemu.avd_name').strip()}",
        f"api={shell('getprop ro.build.version.sdk').strip()}",
        f"model={shell('getprop ro.product.model').strip()}",
        f"abi={shell('getprop ro.product.cpu.abi').strip()}",
        f"size={shell('wm size').strip()}",
        f"density={shell('wm density').strip()}",
        f"font_scale={shell('settings get system font_scale').strip()}",
        f"rotation={shell('settings get system user_rotation').strip()}",
        f"wifi={shell('settings get global wifi_on').strip()}",
        f"airplane={shell('settings get global airplane_mode_on').strip()}",
        f"ram={shell('cat /proc/meminfo | head -1').strip()}",
        f"storage={shell('df /data | tail -1').strip()}",
        f"boot_completed={shell('getprop sys.boot_completed').strip()}",
    ])


def t_list_devices(a):
    lines = adb("devices", "-l").strip().splitlines()[1:]
    out = []
    for line in lines:
        parts = line.split()
        if not parts:
            continue
        serial = parts[0]
        avd = ""
        if serial.startswith("emulator-"):
            try:
                avd = adb("shell", "getprop ro.boot.qemu.avd_name", serial=serial, timeout=20).strip()
            except ToolError:
                avd = "?"
        out.append(f"{serial} state={parts[1]} avd={avd or '-'} allowlisted={serial in ALLOWED_SERIALS}")
    return "\n".join(out) or "no devices"


def t_select_device(a):
    serial = require_serial(a.get("serial", ""))
    if adb("get-state", serial=serial).strip() != "device":
        raise ToolError(f"device not online: {serial}")
    mode(serial)
    return f"active device = {serial}"


def t_dump_ui(a):
    shell("rm -f /sdcard/window_dump.xml")
    shell("uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1")
    xml = shell("cat /sdcard/window_dump.xml")
    if not xml.strip():
        raise ToolError("uiautomator produced no dump")
    nodes = []
    for node in re.finditer(r"<node ([^>]*?)/?>", xml):
        attrs = dict(re.findall(r'([\w-]+)="([^"]*)"', node.group(1)))
        text = attrs.get("text") or attrs.get("content-desc") or ""
        cls = attrs.get("class", "").rsplit(".", 1)[-1]
        bounds = attrs.get("bounds", "")
        if not (text or attrs.get("clickable") == "true" or "EditText" in cls):
            continue
        nodes.append(f"{cls} {bounds} clickable={attrs.get('clickable')} text={text!r}"
                     + (f" desc={attrs.get('content-desc')!r}" if attrs.get("content-desc") and text else ""))
    header = f"{len(nodes)} interactive nodes on {_current_serial}"
    return header + "\n" + "\n".join(nodes[:400])


def t_screenshot(a):
    png = adb("exec-out", "screencap", "-p", binary=True, timeout=60)
    if not png:
        raise ToolError("empty screenshot")
    return {"__image__": base64.b64encode(png).decode()}


def t_tap(a):
    x = int_in(a.get("x"), "x", 0, 4000)
    y = int_in(a.get("y"), "y", 0, 4000)
    shell("input", "tap", str(x), str(y))
    return f"tapped {x},{y}"


def t_swipe(a):
    sx = int_in(a.get("startX"), "startX", 0, 4000)
    sy = int_in(a.get("startY"), "startY", 0, 4000)
    ex = int_in(a.get("endX"), "endX", 0, 4000)
    ey = int_in(a.get("endY"), "endY", 0, 4000)
    dur = int_in(a.get("duration", 300), "duration", 20, 5000)
    shell("input", "swipe", str(sx), str(sy), str(ex), str(ey), str(dur))
    return f"swiped {sx},{sy} -> {ex},{ey} in {dur}ms"


def t_type(a):
    text = str(a.get("text", ""))
    if not text or len(text) > 2000:
        raise ToolError("text must be 1..2000 chars")
    shell("input", "text", text.replace(" ", "%s"))
    return f"typed {len(text)} chars"


def t_key(a):
    key = str(a.get("key", "")).upper()
    if not re.fullmatch(r"[A-Z0-9_]{2,30}", key):
        raise ToolError("key must look like ENTER/BACK/HOME")
    shell("input", "keyevent", key)
    return f"pressed {key}"


def t_list_packages(a):
    flt = str(a.get("filter", "")).lower()
    out = shell("pm list packages -f").strip().splitlines()
    lines = [l for l in out if flt in l.lower()]
    return "\n".join(lines[:300]) or "no packages matched"


def t_open_app(a):
    pkg = safe_pkg(str(a.get("packageName", "")))
    shell("monkey", "-p", pkg, "-c", "android.intent.category.LAUNCHER", "1")
    return f"opened {pkg}"


def t_app_info(a):
    pkg = safe_pkg(str(a.get("packageName", APP_PKG)))
    lines = shell("dumpsys package %s" % pkg).splitlines()
    keep = [l.strip() for l in lines if re.search(
        r"versionName|versionCode|firstInstallTime|lastUpdateTime|targetSdk|minSdk|"
        r"POST_NOTIFICATIONS:|CAMERA:|ACCESS_FINE_LOCATION:", l)]
    return "\n".join(keep[:40]) or "no package info"


def t_logcat(a):
    lines = int_in(a.get("lines", 300), "lines", 10, 2000)
    tag = str(a.get("tag", "")).strip()
    text = str(a.get("filter", "")).strip()
    if a.get("clear"):
        adb("logcat", "-c")
        return "logcat cleared"
    cmd = ["logcat", "-d", "-t", str(lines), "-v", "threadtime"]
    raw = adb(*cmd, timeout=60)
    if tag:
        raw = "\n".join(l for l in raw.splitlines() if tag in l)
    if text:
        raw = "\n".join(l for l in raw.splitlines() if text.lower() in l.lower())
    return raw.strip()[-40000:] or "no log lines matched"


def t_install_apk(a):
    apk = safe_local(str(a.get("path", "")), APK_PREFIXES)
    if apk.suffix != ".apk":
        raise ToolError("only .apk files may be installed")
    out = adb("install", "-r", str(apk), timeout=300)
    m = re.search(r"(Success|Failure[^\n]*)", out)
    return f"{apk.name}: {m.group(1) if m else out.strip()[:200]}"


def t_run_instrumentation(a):
    klass = str(a.get("class", "")).strip()
    if klass and not re.fullmatch(r"com\.fotolapor\.poc[\w.]*(#[A-Za-z_][\w]*)?", klass):
        raise ToolError("class must be a com.fotolapor.poc instrumentation target")
    runner = f"{TEST_PKG}/androidx.test.runner.AndroidJUnitRunner"
    args = ["am", "instrument", "-w", "-r"]
    if klass:
        args += ["-e", "class", klass]
    for key, value in (a.get("args") or {}).items():
        if not re.fullmatch(r"[A-Za-z][\w.]{0,40}", key):
            raise ToolError(f"bad instrumentation arg name: {key}")
        if not re.fullmatch(r"[\w.:/#-]{1,200}", str(value)):
            raise ToolError(f"bad instrumentation arg value for {key}")
        args += ["-e", key, str(value)]
    args.append(runner)
    out = shell(*args, timeout=int_in(a.get("timeoutSeconds", 900), "timeoutSeconds", 30, 1800))
    summary = re.search(r"(OK \(\d+ tests?\)|Tests run: .*|FAILURES!!!)", out)
    return (summary.group(1) if summary else "instrumentation finished") + "\n" + out.strip()[-6000:]


def t_force_stop(a):
    pkg = safe_pkg(str(a.get("packageName", APP_PKG)))
    shell("am", "force-stop", pkg)
    return f"force-stopped {pkg}"


def t_clear_app_data(a):
    pkg = safe_pkg(str(a.get("packageName", APP_PKG)))
    if a.get("confirm") != CONFIRM_APP_DATA:
        raise ToolError(f'set confirm="{CONFIRM_APP_DATA}" to delete app data')
    shell("pm", "clear", pkg)
    return f"cleared data for {pkg}"


def t_set_permission(a):
    pkg = safe_pkg(str(a.get("packageName", APP_PKG)))
    perm = str(a.get("permission", ""))
    if perm not in ALLOWED_PERMISSIONS:
        raise ToolError(f"permission not allowlisted: {perm}")
    grant = bool(a.get("grant", True))
    shell("pm", "grant" if grant else "revoke", pkg, perm)
    return f"{'granted' if grant else 'revoked'} {perm} for {pkg}"


def t_set_font_scale(a):
    scale = float(a.get("scale", 1.0))
    if not 0.85 <= scale <= 2.0:
        raise ToolError("scale must be within 0.85..2.0")
    shell("settings", "put", "system", "font_scale", f"{scale:g}")
    return f"font_scale={scale:g} (applies to new processes)"


def t_set_orientation(a):
    value = str(a.get("orientation", "portrait")).lower()
    mapping = {"portrait": "0", "landscape": "1", "reverse_portrait": "2", "reverse_landscape": "3"}
    if value not in mapping:
        raise ToolError("orientation must be portrait|landscape|reverse_portrait|reverse_landscape")
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    shell("settings", "put", "system", "user_rotation", mapping[value])
    return f"orientation={value}"


def t_set_network(a):
    state = str(a.get("state", "offline")).lower()
    if state == "offline":
        shell("svc", "wifi", "disable")
        shell("svc", "data", "disable")
        return "wifi+data off"
    if state == "online":
        shell("svc", "wifi", "enable")
        shell("svc", "data", "enable")
        return "wifi+data on"
    if state == "airplane_on":
        shell("cmd", "connectivity", "airplane-mode", "enable")
        return "airplane mode on"
    if state == "airplane_off":
        shell("cmd", "connectivity", "airplane-mode", "disable")
        return "airplane mode off"
    raise ToolError("state must be offline|online|airplane_on|airplane_off")


def t_performance_stats(a):
    pkg = safe_pkg(str(a.get("packageName", APP_PKG)))
    seconds = int_in(a.get("seconds", 3), "seconds", 1, 30)
    mem = shell("dumpsys", "meminfo", pkg)
    total = re.search(r"TOTAL\s+(\d+)", mem)
    java_heap = re.search(r"Java Heap:\s+(\d+)", mem)
    native = re.search(r"Native Heap:\s+(\d+)", mem)
    gfx = shell("dumpsys", "gfxinfo", pkg)
    frames = re.search(r"Total frames rendered:\s*(\d+)", gfx)
    janky = re.search(r"Janky frames:\s*(\d+)", gfx)
    p95 = re.search(r"95th percentile:\s*(\d+ms)", gfx)
    time.sleep(min(seconds, 5))
    load = shell("cat", "/proc/loadavg").strip()
    return "\n".join([
        f"package={pkg}",
        f"pss_total_kb={total.group(1) if total else '?'}",
        f"java_heap_kb={java_heap.group(1) if java_heap else '?'}",
        f"native_heap_kb={native.group(1) if native else '?'}",
        f"frames={frames.group(1) if frames else '?'}",
        f"janky_frames={janky.group(1) if janky else '?'}",
        f"frame_p95={p95.group(1) if p95 else '?'}",
        f"loadavg={load}",
    ])


def t_pull_artifact(a):
    remote = safe_remote(str(a.get("remotePath", "")))
    name = str(a.get("name") or remote.rstrip("/").rsplit("/", 1)[-1])
    if not re.fullmatch(r"[\w.-]{1,120}", name):
        raise ToolError("name must be a simple file name")
    PULL_DIR.mkdir(parents=True, exist_ok=True)
    local = PULL_DIR / name
    adb("pull", remote, str(local), timeout=180)
    size = local.stat().st_size if local.exists() else 0
    return f"pulled {remote} -> {local} ({size} bytes)"


def t_push_fixture(a):
    local = safe_local(str(a.get("localPath", "")), LOCAL_PUSH_PREFIXES)
    dest = str(a.get("devicePath") or "")
    if not dest.startswith("/sdcard/Download/fotolapor-qa/"):
        raise ToolError("devicePath must be under /sdcard/Download/fotolapor-qa/")
    if local.stat().st_size > 64 * 1024 * 1024:
        raise ToolError("fixture larger than 64 MiB")
    # Device paths are POSIX; never run them through Windows Path.
    parent = dest.rstrip("/").rsplit("/", 1)[0]
    shell("mkdir", "-p", parent)
    adb("push", str(local), dest, timeout=180)
    return f"pushed {local.name} -> {dest}"


def t_record_screen(a):
    seconds = int_in(a.get("seconds", 20), "seconds", 3, 120)
    name = time.strftime("screenrecord-%Y%m%d-%H%M%S.mp4")
    remote = f"/data/local/tmp/fotolapor-qa/{name}"
    shell("mkdir", "-p", "/data/local/tmp/fotolapor-qa")
    adb("shell", "screenrecord", "--time-limit", str(seconds), remote, timeout=seconds + 60)
    PULL_DIR.mkdir(parents=True, exist_ok=True)
    local = PULL_DIR / name
    adb("pull", remote, str(local), timeout=180)
    shell("rm", "-f", remote)
    return f"recorded {seconds}s -> {local} ({local.stat().st_size} bytes)"


def t_camera_fixture(a):
    """Deterministic camera input through the emulator's virtual scene image.

    `virtualscene-image <wall|table> <png>` replaces the scene texture the
    emulated back camera renders, so camera captures are reproducible without a
    real webcam. Pass no image to restore the default scene.
    """
    target = str(a.get("target", "wall")).lower()
    if target not in {"wall", "table"}:
        raise ToolError("target must be wall|table")
    image = a.get("imagePath")
    if image:
        local = safe_local(str(image), LOCAL_PUSH_PREFIXES)
        if local.suffix.lower() not in {".png", ".jpg", ".jpeg"}:
            raise ToolError("camera fixture must be a PNG/JPEG")
        if local.stat().st_size > 8 * 1024 * 1024:
            raise ToolError("camera fixture larger than 8 MiB")
        scene = REPO / "artifacts" / "qa-mcp" / "fixtures" / ("vscene-" + local.name)
        scene.parent.mkdir(parents=True, exist_ok=True)
        scene.write_bytes(local.read_bytes())
        out = adb("emu", "virtualscene-image", target, str(scene))
    else:
        out = adb("emu", "virtualscene-image", target, "void")
    return f"virtual scene {target}: {out.strip()[:160]}"


TOOLS = {
    "mobile_init": (t_init, "Initialize/verify the active device (allowlisted emulators only).", {}),
    "mobile_device_info": (t_device_info, "API level, AVD, resolution, font scale, network, RAM, storage.", {}),
    "mobile_list_devices": (t_list_devices, "List adb devices with AVD names and allowlist status.", {}),
    "mobile_select_device": (t_select_device, "Switch the active allowlisted emulator.", {"serial": {"type": "string"}}),
    "mobile_dump_ui": (t_dump_ui, "Interactive UI hierarchy (text, bounds, clickable) of the current screen.", {}),
    "mobile_screenshot": (t_screenshot, "PNG screenshot of the current screen.", {}),
    "mobile_tap": (t_tap, "Tap coordinates.", {"x": {"type": "number"}, "y": {"type": "number"}}),
    "mobile_swipe": (t_swipe, "Swipe between two points.", {
        "startX": {"type": "number"}, "startY": {"type": "number"},
        "endX": {"type": "number"}, "endY": {"type": "number"},
        "duration": {"type": "number"}}),
    "mobile_type": (t_type, "Type text into the focused field.", {"text": {"type": "string"}}),
    "mobile_key_press": (t_key, "Press a system key (ENTER, BACK, HOME, ...).", {"key": {"type": "string"}}),
    "mobile_list_packages": (t_list_packages, "Installed packages, optional filter.", {"filter": {"type": "string"}}),
    "mobile_open_app": (t_open_app, "Launch an allowlisted package.", {"packageName": {"type": "string"}}),
    "mobile_app_info": (t_app_info, "Version/build identity of an allowlisted package.", {"packageName": {"type": "string"}}),
    "mobile_logcat": (t_logcat, "Buffered logcat, capped lines, optional tag/text filter or clear.", {
        "lines": {"type": "number"}, "tag": {"type": "string"}, "filter": {"type": "string"},
        "clear": {"type": "boolean"}}),
    "mobile_install_apk": (t_install_apk, "Install an APK from the repo build outputs.", {"path": {"type": "string"}}),
    "mobile_run_instrumentation": (t_run_instrumentation, "Run FotoLapor instrumentation tests and return the summary.", {
        "class": {"type": "string"}, "args": {"type": "object"}, "timeoutSeconds": {"type": "number"}}),
    "mobile_force_stop": (t_force_stop, "Force-stop an allowlisted package.", {"packageName": {"type": "string"}}),
    "mobile_clear_app_data": (t_clear_app_data, f'Delete app data; requires confirm="{CONFIRM_APP_DATA}".', {
        "packageName": {"type": "string"}, "confirm": {"type": "string"}}),
    "mobile_set_permission": (t_set_permission, "Grant/revoke an allowlisted runtime permission.", {
        "packageName": {"type": "string"}, "permission": {"type": "string"}, "grant": {"type": "boolean"}}),
    "mobile_set_font_scale": (t_set_font_scale, "Set system font scale 0.85..2.0.", {"scale": {"type": "number"}}),
    "mobile_set_orientation": (t_set_orientation, "Lock orientation.", {"orientation": {"type": "string"}}),
    "mobile_set_network": (t_set_network, "offline|online|airplane_on|airplane_off.", {"state": {"type": "string"}}),
    "mobile_performance_stats": (t_performance_stats, "PSS/heap/frames/jank for a package.", {
        "packageName": {"type": "string"}, "seconds": {"type": "number"}}),
    "mobile_pull_artifact": (t_pull_artifact, "Pull a file from the app's external dir or QA temp dir.", {
        "remotePath": {"type": "string"}, "name": {"type": "string"}}),
    "mobile_push_fixture": (t_push_fixture, "Push a repo fixture (<=64 MiB) to the device QA folder.", {
        "localPath": {"type": "string"}, "devicePath": {"type": "string"}}),
    "mobile_record_screen": (t_record_screen, "Record the screen 3..120 s and pull the MP4.", {"seconds": {"type": "number"}}),
    "mobile_camera_fixture": (t_camera_fixture, "Set the deterministic virtual-scene camera image (wall|table); omit imagePath to reset.", {
        "target": {"type": "string"}, "imagePath": {"type": "string"}}),
}


def tool_list():
    return [{
        "name": name,
        "description": meta[1],
        "inputSchema": {"type": "object", "properties": meta[2], "additionalProperties": False},
    } for name, meta in TOOLS.items()]


def call_tool(name: str, args: dict):
    fn = TOOLS.get(name)
    if not fn:
        raise ToolError(f"unknown tool: {name}")
    return fn[0](args or {})


def respond(msg_id, result=None, error=None):
    payload = {"jsonrpc": "2.0", "id": msg_id}
    if error is not None:
        payload["error"] = error
    else:
        payload["result"] = result
    sys.stdout.write(json.dumps(payload) + "\n")
    sys.stdout.flush()


def main() -> None:
    for raw in sys.stdin:
        raw = raw.strip()
        if not raw:
            continue
        try:
            msg = json.loads(raw)
        except Exception:
            continue
        method = msg.get("method")
        msg_id = msg.get("id")
        if method == "initialize":
            respond(msg_id, {
                "protocolVersion": (msg.get("params") or {}).get("protocolVersion", "2025-06-18"),
                "capabilities": {"tools": {"listChanged": False}},
                "serverInfo": {"name": "fotolapor-qa-mcp", "version": "1.0.0"},
                "instructions": (
                    "FotoLapor QA tools. Start with mobile_init. Destructive data deletion requires "
                    f'confirm="{CONFIRM_APP_DATA}". Only allowlisted emulators, packages and paths are accepted.'
                ),
            })
        elif method == "notifications/initialized":
            continue
        elif method == "tools/list":
            respond(msg_id, {"tools": tool_list()})
        elif method == "tools/call":
            params = msg.get("params") or {}
            name = params.get("name", "")
            args = params.get("arguments") or {}
            started = time.monotonic()
            try:
                result = call_tool(name, args)
                elapsed = int((time.monotonic() - started) * 1000)
                audit(name, args, "ok", "", elapsed)
                if isinstance(result, dict) and "__image__" in result:
                    content = [{"type": "image", "data": result["__image__"], "mimeType": "image/png"}]
                else:
                    content = [{"type": "text", "text": str(result)}]
                respond(msg_id, {"content": content, "isError": False})
            except ToolError as exc:
                audit(name, args, "error", str(exc), int((time.monotonic() - started) * 1000))
                respond(msg_id, {"content": [{"type": "text", "text": f"error: {exc}"}], "isError": True})
            except subprocess.TimeoutExpired:
                audit(name, args, "timeout", "", 0)
                respond(msg_id, {"content": [{"type": "text", "text": "error: adb command timed out"}], "isError": True})
            except Exception as exc:  # noqa: BLE001 - report, never crash the server
                audit(name, args, "exception", repr(exc), 0)
                respond(msg_id, {"content": [{"type": "text", "text": f"error: {exc}"}], "isError": True})
        elif method in {"resources/list", "prompts/list"}:
            respond(msg_id, {"resources": []} if "resources" in method else {"prompts": []})
        elif method == "ping":
            respond(msg_id, {})
        elif msg_id is not None:
            respond(msg_id, error={"code": -32601, "message": f"method not found: {method}"})


if __name__ == "__main__":
    main()
