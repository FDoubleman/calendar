#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抓取官方 App 的黄历页日期选择器（点日期标题弹出）并 dump/截图。"""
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


def main(tag="orig_picker"):
    run("shell", "am", "force-stop", "com.vivo.pcsuite")
    run("shell", "am", "start", "-n", "cn.etouch.ecalendar/cn.etouch.ecalendar.module.main.ui.MainActivity")
    time.sleep(3.0)
    for _ in range(3):
        nodes = dump(f"{tag}_nav")
        if any(x["rid"] == "title_gtime" for x in nodes):
            break
        run("shell", "input", "tap", "472", "2630")
        time.sleep(2.0)
    nodes = dump(f"{tag}_almanac")
    t = next((x for x in nodes if x["rid"] == "title_gtime"), None)
    if not t:
        print("未进入黄历页")
        return
    b = t["bounds"]
    run("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(2.0)
    nodes = dump(tag)
    for n in nodes:
        bb = n["bounds"]
        if n["text"] or n["rid"]:
            print(f"[{bb[0]},{bb[1]}][{bb[2]},{bb[3]}] w={bb[2]-bb[0]} h={bb[3]-bb[1]} rid={n['rid']} text={n['text']!r}")
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "orig_picker")
