#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抓取官方「黄历现代文」（白话文）页面：从官方黄历页底部点「查看白话文」进入，抓 dump+截图。

用法: ADB_SERIAL=emulator-5554 python orig_baihua.py [tag]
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


def main(tag="orig_baihua"):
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
    # 滚到底找「查看白话文」
    target = None
    for _ in range(6):
        nodes = dump(f"{tag}_scan")
        cand = [n for n in nodes if n["text"] == "查看白话文" or n["rid"] == "ll_almanac_fanyi"]
        if cand:
            target = cand[0]
            break
        run("shell", "input", "swipe", "630", "2200", "630", "800", "400")
        time.sleep(1.2)
    if not target:
        print("未找到「查看白话文」入口")
        return 2
    b = target["bounds"] if target.get("bounds") else None
    if not b:
        print("入口无 bounds")
        return 2
    run("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(3.0)
    nodes = dump(tag)
    texts = [n["text"] for n in nodes if n["text"]]
    print(f"[{tag}] texts={len(texts)}: " + " / ".join(texts[:8]))
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
    print("saved", tag)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "orig_baihua"))
