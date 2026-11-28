#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抓官方 App 黄历页「滚动到底」状态（含每日黄历指南卡）。

用法: ADB_SERIAL=emulator-5554 python orig_almanac_bottom.py [tag]
"""
import os
import subprocess
import sys
import time

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
SERIAL = os.environ.get("ADB_SERIAL", "")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = os.path.join(ROOT, "work", "shots")
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402


def run(*a, timeout=120):
    base = [ADB] + (["-s", SERIAL] if SERIAL else []) + list(a)
    return subprocess.run(base, capture_output=True, text=True, encoding="utf-8",
                          errors="replace", timeout=timeout)


def dump(tag):
    dev = f"/sdcard/{tag}.xml"
    local = os.path.join(SHOTS, f"{tag}.xml")
    for _ in range(8):
        run("shell", "rm", "-f", dev)
        if os.path.exists(local):
            os.remove(local)
        r = run("shell", "uiautomator", "dump", "--compressed", dev)
        if "dumped" in (r.stdout + r.stderr):
            run("pull", dev, local)
            if os.path.exists(local):
                try:
                    return load(local)
                except Exception:
                    pass
        time.sleep(0.9)
    return []


def main(tag="orig_emu_bottom"):
    run("shell", "am", "force-stop", "app.wannianli")
    run("shell", "am", "start", "-n", "cn.etouch.ecalendar/cn.etouch.ecalendar.module.main.ui.MainActivity")
    time.sleep(3.5)
    nodes = []
    for _ in range(4):
        nodes = dump(f"{tag}_nav")
        if any(n["rid"] == "title_gtime" for n in nodes):
            break
        run("shell", "input", "tap", "472", "2650")
        time.sleep(2.2)
    for _ in range(8):
        run("shell", "input", "swipe", "630", "2200", "630", "700", "250")
        time.sleep(0.55)
    time.sleep(1.0)
    nodes = dump(tag)
    hit = [n for n in nodes if n["rid"] == "etTodayAlmanac" or n["text"] == "每日黄历指南"]
    print("guide:", [(n["rid"], n["text"], n["bounds"]) for n in hit])
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
    print("saved", tag)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "orig_emu_bottom")
