#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""黄历 Tab 交互自检：翻日（左右箭头）、回今天、展开收起、日期选择器、白话文入口。

仅做「点击 → dump 前后文本变化」的行为验证，不改动被测页面参数。
用法: python almanac_interact_check.py
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
SERIAL = os.environ.get("ADB_SERIAL", "emulator-5554")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = os.path.join(ROOT, "work", "shots")
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402

DATE_RE = re.compile(r"^\d{4}年\d{1,2}月\d{1,2}日$")


def run(*a, timeout=120):
    base = [ADB] + (["-s", SERIAL] if SERIAL else []) + list(a)
    return subprocess.run(base, capture_output=True, text=True, encoding="utf-8",
                          errors="replace", timeout=timeout)


def dump(tag):
    dev = f"/sdcard/{tag}.xml"
    local = os.path.join(SHOTS, f"{tag}.xml")
    for _ in range(6):
        run("shell", "rm", "-f", dev)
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


def date_of(nodes):
    for n in nodes:
        if n["text"] and DATE_RE.match(n["text"]):
            return n["text"]
    return None



def node_by_desc(tag, desc):
    """从 dump 的 content-desc 找可点击节点（Compose 图标按钮没有 text）。"""
    import xml.etree.ElementTree as ET
    path = os.path.join(SHOTS, f"{tag}.xml")
    if not os.path.exists(path):
        return None
    root = ET.parse(path).getroot()
    for n in root.iter("node"):
        d = n.get("content-desc") or ""
        if desc in d:
            b = n.get("bounds")
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                return {"bounds": (x1, y1, x2, y2), "text": d}
    return None


def tap(x, y, wait=1.2):
    run("shell", "input", "tap", str(int(x)), str(int(y)))
    time.sleep(wait)


def center(n):
    b = n["bounds"]
    return ((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)


def main():
    run("shell", "am", "force-stop", "app.wannianli")
    run("shell", "am", "start", "-n", "app.wannianli/.MainActivity")
    time.sleep(3)
    tap(473, 2628, 2.2)  # 黄历 Tab
    nodes = dump("act0")
    d0 = date_of(nodes)
    print("初始:", d0)
    ok = {}

    # 1) 左右箭头翻日（每次点击后重新定位：大字农历宽度变化会让箭头位移）
    def arrows_of(nodes):
        out = []
        for n in nodes:
            b = n["bounds"]
            if n["text"] == "" and b[2] - b[0] == 168 and b[3] - b[1] == 168:
                out.append(n)
        return sorted(out, key=lambda n: n["bounds"][0])

    arrows = arrows_of(nodes)
    if len(arrows) >= 2:
        tap(*center(arrows[0]), 1.8)          # 前一天
        nodes1 = dump("act1")
        d1 = date_of(nodes1)
        arrows = arrows_of(nodes1)
        if len(arrows) >= 2:
            tap(*center(arrows[-1]), 1.8)     # 后一天
        d2 = date_of(dump("act2"))
        print("前一天:", d1, "后一天:", d2)
        ok["翻日"] = (d1 is not None and d1 != d0 and d2 == d0)
    else:
        print("未找到左右箭头节点:", len(arrows))
        ok["翻日"] = False

    # 2) 回今天：先翻到非今天
    nodes = dump("act3")
    arrows = [n for n in nodes if n["text"] == "" and
              n["bounds"][2] - n["bounds"][0] == 168 and n["bounds"][3] - n["bounds"][1] == 168]
    arrows = sorted(arrows, key=lambda n: n["bounds"][0])
    if arrows:
        tap(*center(arrows[-1]), 1.8)  # 后一天 -> 非今天
    nodes = dump("act3b")
    print("翻到:", date_of(nodes))
    today_btn = node_by_desc("act3b", "回到今天")
    if today_btn is None:
        for n in nodes:
            t = n["text"] or ""
            if t == "今":
                today_btn = n
                break
    if today_btn:
        tap(*center(today_btn), 1.8)
        d3 = date_of(dump("act4"))
        print("回今天:", d3, "按钮:", today_btn["bounds"])
        ok["回今天"] = (d3 == d0)
    else:
        print("未找到「今」按钮")
        ok["回今天"] = False

    # 3) 展开/收起
    expand = None
    for _ in range(10):
        nodes = dump("act5")
        expand = next((n for n in nodes if n["text"] in ("点击查看更多", "收起更多")), None)
        if expand:
            break
        run("shell", "input", "swipe", "630", "2200", "630", "700", "250")
        time.sleep(0.6)
    if expand:
        before_text = expand["text"]
        tap(*center(expand), 1.8)
        after = None
        for _ in range(4):
            nodes2 = dump("act6")
            after = next((n for n in nodes2 if n["text"] in ("点击查看更多", "收起更多")), None)
            if after and after["text"] != before_text:
                break
            time.sleep(0.8)
        print("展开按钮:", before_text, "->", after["text"] if after else None)
        ok["展开收起"] = bool(after and after["text"] != before_text)
    else:
        print("未找到展开按钮")
        ok["展开收起"] = False

    # 4) 日期选择器：点顶部日期标题
    run("shell", "input", "swipe", "630", "700", "630", "2400", "200")
    time.sleep(0.8)
    run("shell", "input", "swipe", "630", "700", "630", "2400", "200")
    time.sleep(0.8)
    nodes = dump("act7")
    title = None
    for n in nodes:
        if n["text"] and DATE_RE.match(n["text"]):
            title = n
            break
    if title:
        tap(*center(title), 1.6)
        nodes8 = dump("act8")
        picker = [n["text"] for n in nodes8 if n["text"] and any(
            k in n["text"] for k in ("取消", "确定", "公历", "农历"))]
        print("选择器标记:", picker[:5])
        ok["日期选择器"] = len(picker) > 0
        run("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.0)
    else:
        ok["日期选择器"] = False

    # 5) 白话文入口（收起状态下白话文入口不渲染，先确保展开）
    for _ in range(2):
        nodes = dump("act8b")
        more = next((n for n in nodes if n["text"] == "点击查看更多"), None)
        if more:
            tap(*center(more), 1.6)
            break
        run("shell", "input", "swipe", "630", "2200", "630", "700", "250")
        time.sleep(0.6)
    for _ in range(3):
        run("shell", "input", "swipe", "630", "700", "630", "2400", "180")
        time.sleep(0.4)
    entry = None
    for _ in range(12):
        nodes = dump("act9")
        entry = next((n for n in nodes if n["text"] and "白话" in n["text"]), None)
        if entry:
            break
        run("shell", "input", "swipe", "630", "2200", "630", "700", "250")
        time.sleep(0.6)
    print("白话入口:", entry["text"] if entry else None, entry["bounds"] if entry else None)
    if entry:
        tap(*center(entry), 2.2)
        nodes10 = dump("act10")
        ok["白话文入口"] = any(n["text"] == "黄历现代文" for n in nodes10)
        run("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.0)
    else:
        ok["白话文入口"] = False

    print("\n结果:")
    for k, v in ok.items():
        print(f"  {'PASS' if v else 'FAIL'}  {k}")
    return 0 if all(ok.values()) else 3


if __name__ == "__main__":
    sys.exit(main())
