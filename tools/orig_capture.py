#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""在指定设备上抓取官方 App（cn.etouch.ecalendar）的黄历页与日期选择器，作为对照基线。

用法: ADB_SERIAL=emulator-5554 python orig_capture.py [tag_prefix]
产出: work/shots/<prefix>_almanac.png/.xml、<prefix>_picker.png/.xml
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


def run(*a, timeout=180):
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


def shot(tag):
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))


def main(prefix):
    run("shell", "am", "force-stop", "app.wannianli")
    run("shell", "am", "start", "-n", "cn.etouch.ecalendar/cn.etouch.ecalendar.module.main.ui.MainActivity")
    time.sleep(3.5)
    nodes = []
    for _ in range(4):
        nodes = dump(f"{prefix}_nav")
        if any(n["rid"] == "title_gtime" for n in nodes):
            break
        run("shell", "input", "tap", "472", "2650")
        time.sleep(2.2)
    if not any(n["rid"] == "title_gtime" for n in nodes):
        print("未进入官方黄历页")
        sys.exit(2)
    # 确保是今天
    t = next((n for n in nodes if n["rid"] == "title_gtime"), None)
    print("官方黄历页日期:", t["text"] if t else "?")
    shot(f"{prefix}_almanac")
    dump(f"{prefix}_almanac")
    # 打开日期选择器
    b = t["bounds"]
    run("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(2.2)
    pnodes = dump(f"{prefix}_picker")
    has = any(x["rid"] == "tvDatePickerTitle" for x in pnodes)
    print("日期选择器:", "OK" if has else "MISSING")
    if has:
        shot(f"{prefix}_picker")
    print("done")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "orig")
