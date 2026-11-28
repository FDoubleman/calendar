#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""安装 + 启动 + 切到黄历 Tab + 抓 dump/截图，一次完成（本机 app.wannianli）。"""
import os
import subprocess
import sys
import time

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = os.path.join(ROOT, "work", "shots")
APK = os.path.join(ROOT, "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk")
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402


def run(*a, timeout=120):
    return subprocess.run([ADB, *a], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", timeout=timeout)


def capture(tag, install=True, tab=(472, 2650), wait=4.0):
    os.makedirs(SHOTS, exist_ok=True)
    if install:
        r = run("install", "-r", APK, timeout=300)
        print("[install]", "ok" if "Success" in (r.stdout + r.stderr) else (r.stdout + r.stderr))
    run("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(0.8)
    run("shell", "am", "start", "-n", "app.wannianli/.MainActivity")
    time.sleep(3.0)
    if tab:
        run("shell", "input", "tap", str(tab[0]), str(tab[1]))
        time.sleep(wait)
    dev_xml = f"/sdcard/{tag}.xml"
    run("shell", "rm", "-f", dev_xml)
    for _ in range(8):
        r = run("shell", "uiautomator", "dump", "--compressed", dev_xml)
        if "dumped" in (r.stdout + r.stderr):
            run("pull", dev_xml, os.path.join(SHOTS, f"{tag}.xml"))
            break
        time.sleep(1.0)
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
    xml = os.path.join(SHOTS, f"{tag}.xml")
    if os.path.exists(xml):
        ns = [n for n in load(xml) if n["text"]]
        print(f"[{tag}] {len(ns)} texts:", " / ".join(n["text"][:12] for n in ns[:10]))
    print(f"[{tag}] saved {tag}.xml / {tag}.png")


if __name__ == "__main__":
    tag = sys.argv[1] if len(sys.argv) > 1 else "ours"
    no_install = "--no-install" in sys.argv
    capture(tag, install=not no_install)
