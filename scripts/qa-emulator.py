#!/usr/bin/env python3
"""Capture evidence on an already-running, dedicated Android emulator."""
import os
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APP = "org.freeroots.app"
ACTIVITY = APP + "/.ui.MainActivity"
DEST = ROOT / "dist/screenshots"
ADB = os.getenv("FREEROOTS_ADB", str(Path(os.getenv("ANDROID_HOME", str(Path.home() / "Android/Sdk"))) / "platform-tools/adb"))

def adb(*args):
    return subprocess.check_output([ADB, *args], text=True)

def screen():
    adb("shell", "uiautomator", "dump", "/sdcard/freeroots-window.xml")
    return list(ET.fromstring(adb("shell", "cat", "/sdcard/freeroots-window.xml")).iter("node"))

def capture(name):
    file = DEST / f"{name}.png"
    with file.open("wb") as photo:
        subprocess.run([ADB, "exec-out", "screencap", "-p"], stdout=photo, check=True)

def tap(text, *, contains=False, optional=False):
    for _ in range(3):
        for node in screen():
            label = node.get("text", "") or node.get("content-desc", "")
            if node.get("clickable") == "true" and (label == text or (contains and text in label)):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
                adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))
                return True
        if optional:
            return False
    raise AssertionError(f"Control missing: {text}")

def launch():
    adb("shell", "am", "force-stop", APP)
    adb("shell", "am", "start", "-W", "-n", ACTIVITY)
    time.sleep(0.55)

def locale(tag):
    adb("shell", "cmd", "locale", "set-app-locales", APP, "--locales", tag)

def languages():
    results = []
    for tag in ("en", "pt-BR", "de", "sv", "da", "ar", "he", "hi", "ja", "zh-Hans", "ru", "th", "en-XA", "ar-XB"):
        locale(tag)
        launch()
        nodes = screen()
        titles = [node.get("text") for node in nodes if node.get("class") == "android.widget.TextView" and node.get("text")]
        buttons = [node for node in nodes if node.get("clickable") == "true"]
        assert any(APP in node.get("package", "") for node in nodes), f"{tag}: wrong app window"
        assert len(titles) >= 8 and len(buttons) >= 7, f"{tag}: missing title or navigation"
        assert tag in {"en", "en-XA"} or "Your field notebook" not in titles, f"{tag}: English fallback"
        capture("home-" + tag)
        rtl = next((node for node in nodes if node.get("resource-id") == APP + ":id/brand"), None)
        assert rtl is not None
        results.append((tag, titles[1:3]))
    return results

def main():
    DEST.mkdir(parents=True, exist_ok=True)
    results = languages()
    locale("en")
    launch()
    print("Locale initialization and visible navigation inspected:")
    for tag, titles in results:
        print(tag, *titles, sep=" | ")

if __name__ == "__main__":
    main()
