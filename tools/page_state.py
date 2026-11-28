#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抓取当前页面 dump 并打印前若干文本（用于确认 App 停留在哪个 Tab）。"""
import subprocess
import sys
import time
import os

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
SHOTS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "work", "shots")
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402


def run(*a):
    return subprocess.run([ADB, *a], capture_output=True, text=True, encoding="utf-8", errors="replace")


def state(tag, n=6):
    dev = f"/sdcard/{tag}.xml"
    local = os.path.join(SHOTS, f"{tag}.xml")
    for _ in range(6):
        run("shell", "rm", "-f", dev)
        r = run("shell", "uiautomator", "dump", "--compressed", dev)
        if "dumped" in (r.stdout + r.stderr):
            run("pull", dev, local)
            if os.path.exists(local):
                ns = [x for x in load(local) if x["text"]]
                print(f"{tag}: " + " / ".join(x["text"] for x in ns[:n]))
                return ns
        time.sleep(0.8)
    print(f"{tag}: DUMP FAILED")
    return []


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "tap":
        x, y = sys.argv[2].split(",")
        run("shell", "input", "tap", x, y)
        time.sleep(1.8)
        state(sys.argv[3] if len(sys.argv) > 3 else "after_tap")
    else:
        state("state")
