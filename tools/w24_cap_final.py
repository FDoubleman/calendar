#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""24h 天气卡片取证：打开本机天气 Tab → 滚到 24 小时 → 截 6 个横向滚动位。

特点：每一步都用 uiautomator dump 校验「24小时预报」仍在当前页；若被并行会话切走，
会自动返回主界面并重开天气 Tab 重试。输出到 work/w24_final/。

用法:
  python tools/w24_cap_final.py emulator-5560
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
SERIAL = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("ADB_SERIAL", "emulator-5554")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "work", "w24_final")
PKG = "app.wannianli"
TAB_WEATHER = (788, 2628)


def run(*args):
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True,
                          encoding="utf-8", errors="replace")


def dump(tag):
    os.makedirs(OUT, exist_ok=True)
    dev = f"/sdcard/wf_{tag}.xml"
    local = os.path.join(OUT, f"{tag}.xml")
    for _ in range(8):
        run("shell", "rm", "-f", dev)
        r = run("shell", "uiautomator", "dump", "--compressed", dev)
        if "dumped" in (r.stdout + r.stderr):
            run("pull", dev, local)
            if os.path.exists(local):
                try:
                    return ET.parse(local).getroot()
                except Exception:
                    pass
        time.sleep(1.0)
    return None


def texts(root):
    out = []
    if root is None:
        return out
    for n in root.iter("node"):
        t = (n.get("text") or "").strip()
        d = (n.get("content-desc") or "").strip()
        if t or d:
            out.append((t, d, n.get("bounds") or ""))
    return out


def find(root, needle):
    for t, d, b in texts(root):
        if t == needle or d == needle:
            m = re.match(r"\[(-?\d+),(-?\d+)\]", b)
            if m:
                return int(m.group(1)), int(m.group(2))
    return None


def shot(tag):
    os.makedirs(OUT, exist_ok=True)
    run("shell", "screencap", "-p", f"/sdcard/wf_{tag}.png")
    run("pull", f"/sdcard/wf_{tag}.png", os.path.join(OUT, f"{tag}.png"))


def reset_to_main():
    run("shell", "am", "force-stop", PKG)
    run("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    time.sleep(3.5)
    for _ in range(4):
        root = dump("reset")
        if root is None:
            time.sleep(1.0)
            continue
        if find(root, "天气") and find(root, "日历"):
            return root
        run("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.2)
    return None


def open_weather():
    for _ in range(6):
        root = reset_to_main()
        if root is None:
            continue
        run("shell", "input", "tap", *TAB_WEATHER)
        time.sleep(2.5)
        root = dump("open")
        if root is not None and find(root, "24小时预报"):
            return root
        time.sleep(1.0)
    return None


def scroll_to_24h():
    for _ in range(10):
        root = dump("scroll")
        t = find(root, "24小时预报") if root is not None else None
        if t is not None and 300 <= t[1] <= 1050:
            return root
        if root is not None and not find(root, "天气"):
            return None
        run("shell", "input", "swipe", "630", "2200", "630", "1500", "700")
        time.sleep(1.6)
    return None


def main():
    root = open_weather()
    if root is None:
        print("!! 打不开天气页")
        sys.exit(2)
    root = scroll_to_24h()
    if root is None:
        print("!! 滚不到 24 小时卡片")
        sys.exit(2)
    shot("top")
    t = find(root, "24小时预报")
    chart_y = t[1] + int(110 * 3.5)
    for i, dx in enumerate([120, 240, 360, 500, 650]):
        run("shell", "input", "swipe", "1000", str(chart_y), str(1000 - dx), str(chart_y), "900")
        time.sleep(1.5)
        root = dump(f"h{i+1}")
        if root is None or find(root, "24小时预报") is None:
            print(f"!! h{i+1} 页面被切走")
            continue
        shot(f"h{i+1}")
        print(f"h{i+1} ok")
    print("done ->", OUT)


if __name__ == "__main__":
    main()
