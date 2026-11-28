#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""天气页抓取 + 稳定性校验（模拟器/真机通用）。

背景：模拟器可能同时被人/其他进程操作，导致抓图瞬间切到别的 Tab。
这里在截图前后各 dump 一次，两次都必须是本机天气页才认为有效，否则重试。

用法:
  python tools/weather_capture.py --serial emulator-5554 --tag wt --scroll 4 [--install]
"""
import argparse
import os
import subprocess
import sys
import time
from xml.etree import ElementTree as ET

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = os.path.join(ROOT, "work", "shots")
APK = os.path.join(ROOT, "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk")
PKG = "app.wannianli"
OFFICIAL = "cn.etouch.ecalendar"
MARKERS = ("24小时预报", "15日预报")


def run(serial, *args, timeout=120):
    cmd = [ADB]
    if serial:
        cmd += ["-s", serial]
    cmd += list(args)
    return subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8",
                          errors="replace", timeout=timeout)


def focus_pkg(serial):
    r = run(serial, "shell", "dumpsys", "window")
    for line in (r.stdout or "").splitlines():
        if "mCurrentFocus" in line and "Window{" in line:
            part = line.split("Window{", 1)[1]
            if " " in part:
                win = part.split(" ", 1)[1]
                if "/" in win:
                    return win.split("/")[0].strip().split(" ")[-1]
    return ""


def dump(serial, tag):
    dev = f"/sdcard/{tag}.xml"
    local = os.path.join(SHOTS, f"{tag}.xml")
    for _ in range(8):
        run(serial, "shell", "rm", "-f", dev)
        if os.path.exists(local):
            os.remove(local)
        r = run(serial, "shell", "uiautomator", "dump", "--compressed", dev)
        if "dumped" in (r.stdout + r.stderr):
            run(serial, "pull", dev, local)
            if os.path.exists(local):
                try:
                    root = ET.parse(local).getroot()
                    return [
                        (n.get("text") or "", n.get("bounds") or "")
                        for n in root.iter("node")
                    ]
                except Exception:
                    pass
        time.sleep(0.7)
    return []


def is_weather(nodes, pkg):
    return pkg == PKG and any(t in MARKERS for t, _ in nodes)


def shot(serial, tag):
    run(serial, "shell", "screencap", "-p", f"/sdcard/{tag}.png")
    r = run(serial, "pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
    return "1 file pulled" in (r.stdout + r.stderr)


def stable_capture(serial, tag, tries=8):
    """截图前后两次 dump 都必须是天气页。"""
    for i in range(tries):
        nodes = dump(serial, f"{tag}_probe")
        if not is_weather(nodes, focus_pkg(serial)):
            run(serial, "shell", "input", "tap", "787", "2650")
            time.sleep(1.2)
            continue
        ok_shot = shot(serial, tag)
        nodes2 = dump(serial, tag)
        if ok_shot and is_weather(nodes2, focus_pkg(serial)):
            return True
        time.sleep(0.8)
    return False


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default="emulator-5554")
    ap.add_argument("--tag", default="wt")
    ap.add_argument("--scroll", type=int, default=0)
    ap.add_argument("--install", action="store_true")
    args = ap.parse_args()
    s = args.serial
    os.makedirs(SHOTS, exist_ok=True)

    run(s, "shell", "svc", "power", "stayon", "true")
    run(s, "shell", "input", "keyevent", "KEYCODE_WAKEUP")
    if args.install:
        run(s, "shell", "am", "force-stop", PKG)
        r = run(s, "install", "-r", "-d", APK, timeout=300)
        print("[install]", "ok" if "Success" in (r.stdout + r.stderr) else (r.stdout + r.stderr)[-300:])
    for p in (OFFICIAL, PKG):
        run(s, "shell", "am", "force-stop", p)
    run(s, "shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(0.6)
    run(s, "shell", "am", "start", "-n", f"{PKG}/.MainActivity")
    time.sleep(2.5)
    run(s, "shell", "input", "tap", "787", "2650")
    time.sleep(1.5)
    if not stable_capture(s, args.tag):
        print("!! 截图前后状态不稳定，抓取失败")
        sys.exit(2)
    print(f"[capture] {args.tag} ok")
    for i in range(args.scroll):
        run(s, "shell", "input", "swipe", "630", "2000", "630", "1200", "400")
        time.sleep(1.2)
        tag = f"{args.tag}_s{i + 1}"
        if not stable_capture(s, tag):
            print(f"!! {tag} 状态不稳定")
            sys.exit(2)
        print(f"[scroll] {tag} ok")
    print("done")


if __name__ == "__main__":
    main()
