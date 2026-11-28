#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""黄历页交互回归：逐项点击并抓状态，与原版行为对照。

输出每一步之后的页面文本摘要与关键元素几何。
"""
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


def shot(tag):
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))


def summary(nodes, n=8):
    return " / ".join(x["text"][:14] for x in nodes if x["text"])[:220]


def tap(x, y, wait=1.6):
    run("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)


def find(nodes, text):
    for x in nodes:
        if x["text"] == text:
            return x
    return None


def main(prefix="it"):
    steps = []
    # 先确保停留在本机 App 的黄历 Tab
    run("shell", "am", "force-stop", "com.vivo.pcsuite")
    run("shell", "am", "start", "-n", "app.wannianli/.MainActivity")
    time.sleep(2.5)
    for _ in range(3):
        nodes = dump(f"{prefix}_nav")
        if any(x["text"] == "黄帝纪元四千七百二十三年" for x in nodes):
            break
        tap(472, 2650, 2.0)
    nodes = dump(f"{prefix}_0")
    steps.append(("初始", summary(nodes)))

    # 1) 点日期标题 → 日期选择器
    t = find(nodes, "2026年11月28日") or find(nodes, "2026年11月29日")
    if t:
        b = t["bounds"]
        tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
        nodes = dump(f"{prefix}_1")
        steps.append(("点日期标题", summary(nodes)))
        # 取消
        for x in nodes:
            if x["text"] == "取消":
                b = x["bounds"]
                tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
                break
        nodes = dump(f"{prefix}_1b")

    # 2) 右箭头 → 下一天
    nodes = dump(f"{prefix}_2pre")
    arrows = [x for x in nodes if x["desc"] == "后一天"]
    if arrows:
        b = arrows[0]["bounds"]
        tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
        nodes = dump(f"{prefix}_2")
        steps.append(("点后一天", summary(nodes)))
        shot(f"{prefix}_2_next_day")
        # 3) 「今」按钮出现后点击
        jin = [x for x in nodes if x["desc"] == "回到今天"]
        steps.append(("「今」按钮存在", str(bool(jin))))
        if jin:
            b = jin[0]["bounds"]
            tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
            nodes = dump(f"{prefix}_3")
            steps.append(("点回到今天", summary(nodes)))

    # 4) 收起更多
    more = find(nodes, "收起更多")
    if more:
        b = more["bounds"]
        tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
        nodes = dump(f"{prefix}_4")
        steps.append(("点收起更多", summary(nodes)))
        shot(f"{prefix}_4_collapsed")
        more = find(nodes, "点击查看更多")
        if more:
            b = more["bounds"]
            tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
            nodes = dump(f"{prefix}_5")
            steps.append(("点点击查看更多", summary(nodes)))

    for (k, v) in steps:
        print(f"{k}: {v}")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "it")
