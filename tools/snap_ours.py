#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""在指定设备上把本机 App 切到黄历页并回到顶部，抓 dump + 截图（带重试与自检）。

只做「抓取」，不做 MAE；用于快速人工/脚本核对坐标。
用法: ADB_SERIAL=emulator-5554 python snap_ours.py <tag>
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
    for _ in range(6):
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


def main(tag):
    for attempt in range(6):
        run("shell", "am", "force-stop", "app.wannianli")
        run("shell", "am", "start", "-n", "app.wannianli/.MainActivity")
        time.sleep(3.0)
        # 先回日历 Tab，再点黄历 Tab（避免依赖初始 Tab）
        # 等界面就绪（能 dump 到 Tab 文案）再点
        ready = False
        for _ in range(8):
            nodes = dump(f"{tag}_ready{attempt}")
            if any(n["desc"] == "黄历" for n in nodes):
                ready = True
                break
            time.sleep(1.0)
        if not ready:
            continue
        run("shell", "input", "tap", "157", "2650")
        time.sleep(1.0)
        run("shell", "input", "tap", "472", "2650")
        time.sleep(2.2)
        for _ in range(5):
            nodes = dump(f"{tag}_wait{attempt}")
            if any(n["text"].startswith("黄帝纪元") for n in nodes if n["text"]):
                break
            run("shell", "input", "tap", "472", "2650")
            time.sleep(1.8)
        for _ in range(2):
            run("shell", "input", "swipe", "630", "900", "630", "2400", "250")
            time.sleep(0.8)
        nodes = dump(f"{tag}_try{attempt}")
        texts = [n["text"] for n in nodes if n["text"]]
        ok = any(t.startswith("黄帝纪元") for t in texts)
        print(f"[try {attempt}] texts={len(texts)} ok={ok} head={' / '.join(texts[:6])}")
        if ok:
            run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
            run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
            keep = os.path.join(SHOTS, f"{tag}.xml")
            if os.path.exists(keep):
                os.remove(keep)
            os.rename(os.path.join(SHOTS, f"{tag}_try{attempt}.xml"), keep)
            hits = [n for n in nodes if n["text"] in ("祭祀", "嫁娶", "日程", "问问")]
            for n in hits:
                print("   ", n["text"], n["bounds"])
            print("saved", tag)
            return 0
        time.sleep(2.0)
    print("FAILED to reach almanac page")
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "ours_snap"))
