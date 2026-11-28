#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抓取本机黄历页「滚动到底」状态（与原版同样的两次上滑手势）。"""
import os
import subprocess
import sys
import time

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = os.path.join(ROOT, "work", "shots")
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402


def run(*a, timeout=120):
    return subprocess.run([ADB, *a], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", timeout=timeout)


def main(tag):
    for _ in range(2):
        run("shell", "input", "swipe", "630", "2200", "630", "800", "500")
        time.sleep(1.2)
    time.sleep(1.5)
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
                ns = [n for n in load(local) if n["text"]]
                print(f"[{tag}] {len(ns)} texts:", " / ".join(n["text"][:10] for n in ns[:8]))
                break
        time.sleep(1.0)
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
    print(f"[{tag}] saved")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "r_bottom")
