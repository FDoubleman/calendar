#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""R39 真机抓取：截图 + uiautomator dump（带重试，适配常驻动画页面）。

用法:
  python r39_cap.py <tag> [--start cmp] [--tap x,y[,x,y...]] [--wait ms]
                          [--retries N] [--out DIR] [--serial S]

- --start: am start -n <cmp>
- --tap:   依次 tap 多个坐标（每次间隔 --wait/2）
- 每次 dump 失败（could not get idle state）自动重试，最多 --retries 次
输出: <out>/<tag>.png, <out>/<tag>.xml, <out>/<tag>.txt
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
SERIAL = os.environ.get("ADB_SERIAL", "10AF4F22870026L")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "work", "shots", "r39")


def run(*args):
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True,
                          encoding="utf-8", errors="replace")


def cap(tag, start=None, taps=None, wait=1500, retries=8, out=OUT, shot_only=False):
    os.makedirs(out, exist_ok=True)
    if start:
        run("shell", "am", "start", "-W", "-n", start)
        time.sleep(2.0)
    for x, y in (taps or []):
        run("shell", "input", "tap", str(x), str(y))
        time.sleep(wait / 1000.0)
    dev = f"/sdcard/r39_{tag}.xml"
    got = False
    if not shot_only:
        for _ in range(retries):
            run("shell", "rm", "-f", dev)
            r = run("shell", "uiautomator", "dump", "--compressed", dev)
            if "dumped" in (r.stdout + r.stderr):
                pr = run("pull", dev, os.path.join(out, f"{tag}.xml"))
                if pr.returncode == 0:
                    got = True
                    break
            time.sleep(1.2)
    png = os.path.join(out, f"{tag}.png")
    # 设备侧写文件再 pull：exec-out 文本模式会破坏二进制
    run("shell", "screencap", "-p", "/sdcard/r39_shot.png")
    run("pull", "/sdcard/r39_shot.png", png)
    print(f"[cap] {tag}: xml={'ok' if got else 'FAIL'} png={os.path.exists(png)}")


if __name__ == "__main__":
    tag = sys.argv[1]
    start = None
    taps = []
    wait = 1500
    retries = 8
    out = OUT
    if "--start" in sys.argv:
        start = sys.argv[sys.argv.index("--start") + 1]
    if "--tap" in sys.argv:
        raw = sys.argv[sys.argv.index("--tap") + 1]
        vals = [int(v) for v in re.split(r"[,\s]+", raw.strip()) if v]
        taps = list(zip(vals[0::2], vals[1::2]))
    if "--wait" in sys.argv:
        wait = int(sys.argv[sys.argv.index("--wait") + 1])
    if "--retries" in sys.argv:
        retries = int(sys.argv[sys.argv.index("--retries") + 1])
    if "--out" in sys.argv:
        out = sys.argv[sys.argv.index("--out") + 1]
    if "--serial" in sys.argv:
        SERIAL = sys.argv[sys.argv.index("--serial") + 1]
    cap(tag, start, taps, wait, retries, out, "--shot-only" in sys.argv)
