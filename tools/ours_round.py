#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""安装 + 启动 + 切到黄历 Tab + 抓 dump/截图（本机 app.wannianli）。

-vivo 安装确认弹窗会遮挡点击：进页面前先 BACK 掉系统弹窗；
- 切 Tab 后校验是否真的在黄历页（含「黄帝纪元」），否则重试。
"""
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


def dump_to(tag):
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
                    return [n for n in load(local) if n["text"]]
                except Exception:
                    pass
        time.sleep(1.0)
    return None


def focus_pkg():
    r = run("shell", "dumpsys", "window")
    for line in (r.stdout or "").splitlines():
        if "mCurrentFocus" in line and "Window{" in line:
            part = line.split("Window{", 1)[1]
            if " " in part:
                win = part.split(" ", 1)[1]
                if "/" in win:
                    return win.split("/")[0].strip()
    return ""


def capture(tag, install=True, tab=(472, 2650), wait=3.0):
    os.makedirs(SHOTS, exist_ok=True)
    if install:
        run("shell", "am", "force-stop", "app.wannianli")
        r = run("install", "-r", "-d", APK, timeout=300)
        ok = "Success" in (r.stdout + r.stderr)
        print("[install]", "ok" if ok else (r.stdout + r.stderr).strip()[-200:])
    run("shell", "am", "force-stop", "com.vivo.pcsuite")
    run("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(0.8)
    run("shell", "am", "start", "-n", "app.wannianli/.MainActivity")
    time.sleep(2.5)
    names = ""
    for attempt in range(4):
        pkg = focus_pkg()
        if pkg != "app.wannianli":
            run("shell", "am", "force-stop", "com.vivo.pcsuite")
            run("shell", "input", "keyevent", "KEYCODE_BACK")
            time.sleep(0.4)
            run("shell", "am", "start", "-n", "app.wannianli/.MainActivity")
            time.sleep(2.0)
        texts = dump_to(f"{tag}_try{attempt}")
        names = " ".join(n["text"] for n in texts) if texts else ""
        if "黄历" in names and "黄帝纪元" in names:
            break
        run("shell", "input", "tap", str(tab[0]), str(tab[1]))
        time.sleep(wait)
    final = dump_to(tag)
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
    if final:
        print(f"[{tag}] {len(final)} texts:", " / ".join(n["text"][:12] for n in final[:10]))
    print(f"[{tag}] saved")
    return final is not None


if __name__ == "__main__":
    tag = sys.argv[1] if len(sys.argv) > 1 else "ours"
    no_install = "--no-install" in sys.argv
    capture(tag, install=not no_install)
