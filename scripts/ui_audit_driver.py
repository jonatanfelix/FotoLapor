"""Drive the FotoLapor debug build on emulator-5554 for the UI audit.

Helpers only: dump the UI tree, find nodes by text/desc, tap, swipe, screenshot.
Keeps no state in the app; every step is a normal user interaction.
"""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ADB = r"C:\Android\Sdk\platform-tools\adb.exe"
SERIAL = "emulator-5554"
OUT = Path(r"C:\Users\jonatan\Documents\FotoLapor-overnight\docs\ui-audit\before")
OUT.mkdir(parents=True, exist_ok=True)


def adb(*args, timeout=90, binary=False):
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, timeout=timeout).stdout if binary else \
        subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True, timeout=timeout).stdout


def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    try:
        root = ET.fromstring(xml)
    except Exception:
        return []
    nodes = []
    for n in root.iter("node"):
        if n.get("package") != "com.fotolapor.poc":
            continue
        text = (n.get("text") or "").strip()
        desc = (n.get("content-desc") or "").strip()
        bounds = n.get("bounds") or ""
        m = re.findall(r"\d+", bounds)
        if len(m) != 4:
            continue
        x1, y1, x2, y2 = map(int, m)
        nodes.append({
            "text": text, "desc": desc, "cls": n.get("class", ""),
            "clickable": n.get("clickable") == "true", "checked": n.get("checked"),
            "enabled": n.get("enabled") == "true",
            "cx": (x1 + x2) // 2, "cy": (y1 + y2) // 2, "bounds": (x1, y1, x2, y2),
            "h": y2 - y1, "w": x2 - x1,
        })
    return nodes


def find(nodes, text=None, desc=None, contains=False):
    for n in nodes:
        if text is not None:
            target = n["text"]
            if (text in target) if contains else (target == text or (not target and False)):
                return n
        if desc is not None and n["desc"] == desc:
            return n
        if desc is not None and contains and desc in n["desc"]:
            return n
    return None


def tap_text(text, contains=True, scroll=True, tries=4):
    for _ in range(tries):
        n = find(dump(), text=text, contains=contains)
        if n:
            adb("shell", "input", "tap", str(n["cx"]), str(n["cy"]))
            time.sleep(0.9)
            return True
        if scroll:
            adb("shell", "input", "swipe", "360", "1000", "360", "500", "250")
            time.sleep(0.6)
    return False


def tap_desc(desc, contains=True, tries=3):
    for _ in range(tries):
        n = find(dump(), desc=desc, contains=contains)
        if n:
            adb("shell", "input", "tap", str(n["cx"]), str(n["cy"]))
            time.sleep(0.9)
            return True
        time.sleep(0.5)
    return False


def tap_xy(x, y):
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(0.9)


def swipe_up(times=1):
    for _ in range(times):
        adb("shell", "input", "swipe", "360", "1050", "360", "420", "260")
        time.sleep(0.5)


def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(0.8)


def wait(text, contains=True, timeout=15):
    end = time.time() + timeout
    while time.time() < end:
        if find(dump(), text=text, contains=contains):
            return True
        time.sleep(0.7)
    return False


def shot(name):
    png = adb("exec-out", "screencap", "-p", binary=True)
    path = OUT / f"{name}.png"
    path.write_bytes(png)
    return path


def visible_texts():
    return sorted({n["text"] for n in dump() if n["text"]})
