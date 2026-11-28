#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抓官方 App 的「黄历现代文」页（黄历页底部 → 查看白话文）。

带重试与前台校验：只在前台是 cn.etouch.ecalendar 且页面标题为「黄历现代文」时保存。
用法: ADB_SERIAL=emulator-5554 python orig_baihua_shot.py [tag]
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


def focus_pkg():
    r = run("shell", "dumpsys", "window")
    for line in (r.stdout or "").splitlines():
        if "mCurrentFocus" in line and "Window{" in line:
            part = line.split("Window{", 1)[1]
            if " " in part:
                win = part.split(" ", 1)[1]
                if "/" in win:
                    return win.split("/")[0].strip().split(" ")[-1]
    return ""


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
        time.sleep(0.8)
    return []


def main(tag="orig_baihua"):
    run("shell", "am", "force-stop", "app.wannianli")
    run("shell", "am", "start", "-n", "cn.etouch.ecalendar/cn.etouch.ecalendar.module.main.ui.MainActivity")
    time.sleep(3.5)
    nodes = []
    for _ in range(5):
        nodes = dump(f"{tag}_n")
        if any(n["rid"] == "title_gtime" for n in nodes):
            break
        run("shell", "input", "tap", "472", "2650")
        time.sleep(2.0)
    if not any(n["rid"] == "title_gtime" for n in nodes):
        print("未进入官方黄历页")
        return 2
    t = next(n for n in nodes if n["rid"] == "title_gtime")
    print("官方黄历页日期:", t["text"])
    for _ in range(6):
        nodes = dump(f"{tag}_s")
        hit = [n for n in nodes if n["text"] == "查看白话文"]
        if hit:
            b = hit[0]["bounds"]
            run("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
            time.sleep(2.5)
            break
        run("shell", "input", "swipe", "630", "2200", "630", "700", "300")
        time.sleep(1.0)
    nodes = dump(tag)
    title = [n["text"] for n in nodes if n["text"]]
    ok = any(x == "黄历现代文" for x in title) and focus_pkg() == "cn.etouch.ecalendar"
    print("page:", "OK" if ok else "MISSING", (title[:3]))
    if ok:
        run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
        run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
        print("saved", tag)
    return 0 if ok else 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "orig_baihua"))
