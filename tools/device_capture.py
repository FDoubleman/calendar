#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""真机抓取 + 视图树对照工具（黄历页还原用）。

子命令:
  cap <pkg> <tag> [--tap x,y] [--marker title_gtime] [--tries 12]
      启动/切换应用到指定页面后抓 uiautomator dump + 截图；
      由于黄历页有常驻动画，dump 常报 "could not get idle state"，这里自动重试直到
      dump 内容命中 marker。
  rids <dump.xml>            输出所有带 resource-id 的节点（UTF-8）
  tree <dump.xml> [depth]    输出整棵视图树
  cmp <orig.xml> <ours.xml>  按资源ID/文本对齐两个 dump 的 bounds 差

依赖: adb (ADB 环境变量或默认路径), 标准库。
"""
import os
import re
import subprocess
import sys
import time
from xml.etree import ElementTree as ET

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
SHOTS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "work", "shots")


def run(*args, **kw):
    return subprocess.run([ADB, *args], capture_output=True, text=True, encoding="utf-8", errors="replace", **kw)


def bounds(s):
    m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", s or "")
    return tuple(int(v) for v in m.groups()) if m else None


def load(path):
    root = ET.parse(path).getroot()
    out = []

    def walk(n, d=0):
        out.append({
            "depth": d,
            "class": n.get("class") or "",
            "text": n.get("text") or "",
            "rid": (n.get("resource-id") or "").replace("cn.etouch.ecalendar:id/", "").replace("app.wannianli:id/", ""),
            "desc": n.get("content-desc") or "",
            "click": n.get("clickable") == "true",
            "bounds": bounds(n.get("bounds")),
        })
        for c in n:
            walk(c, d + 1)

    for c in root:
        walk(c)
    return out


def cap(pkg, tag, tap=None, marker="title_gtime", tries=12):
    os.makedirs(SHOTS, exist_ok=True)
    run("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(0.6)
    main = run("shell", "cmd", "package", "resolve-activity", "--brief", pkg)
    m = re.search(r"[\w.]+/[\w.$]+", main.stdout)
    if m:
        run("shell", "am", "start", "-n", m.group(0))
        time.sleep(2.5)
    if tap:
        x, y = tap
        run("shell", "input", "tap", str(x), str(y))
        time.sleep(2.0)
    xml_local = os.path.join(SHOTS, f"{tag}.xml")
    got = False
    for i in range(tries):
        dev = f"/sdcard/{tag}_{i}.xml"
        run("shell", "rm", "-f", dev)
        r = run("shell", "uiautomator", "dump", "--compressed", dev)
        if "dumped" in (r.stdout + r.stderr):
            run("pull", dev, xml_local)
            if os.path.exists(xml_local):
                try:
                    txt = open(xml_local, encoding="utf-8", errors="replace").read()
                except OSError:
                    txt = ""
                if marker in txt:
                    got = True
                    break
        time.sleep(1.0)
    run("shell", "screencap", "-p", "/sdcard/shot.png")
    run("pull", "/sdcard/shot.png", os.path.join(SHOTS, f"{tag}.png"))
    print(f"[cap] {tag}: xml={'ok' if got else 'MISSING'} png saved")
    return got


def cmd_rids(path):
    for n in load(path):
        b = n["bounds"]
        if n["rid"]:
            print(f"{n['rid']}\t{n['class'].split('.')[-1]}\t[{b[0]},{b[1]}][{b[2]},{b[3]}]\tw={b[2]-b[0]}\th={b[3]-b[1]}\ttext={n['text']!r}")


def cmd_tree(path, depth=99):
    for n in load(path):
        if n["depth"] > depth:
            continue
        b = n["bounds"]
        label = n["text"] or n["desc"]
        print(f"{'  '*n['depth']}{n['class'].split('.')[-1]} [{b[0]},{b[1]}][{b[2]},{b[3]}] "
              f"w={b[2]-b[0]} h={b[3]-b[1]} rid={n['rid']}"
              + (f" text={label!r}" if label else ""))


def cmd_cmp(a, b):
    na, nb = load(a), load(b)
    byrid_b = {}
    bytext_b = {}
    for n in nb:
        if n["rid"]:
            byrid_b.setdefault(n["rid"], []).append(n)
        if n["text"]:
            bytext_b.setdefault(n["text"], []).append(n)
    print(f"--- compare {os.path.basename(a)} (原版) -> {os.path.basename(b)} (本机) ---")
    for n in na:
        if not n["rid"]:
            continue
        cand = byrid_b.get(n["rid"])
        if not cand:
            print(f"MISSING  {n['rid']:24s} orig={n['bounds']} text={n['text']!r}")
            continue
        o = cand.pop(0)
        ba, bb = n["bounds"], o["bounds"]
        d = tuple(x - y for x, y in zip(bb, ba))
        flag = "" if all(abs(v) <= 2 for v in d) else "  <=="
        print(f"{n['rid']:24s} orig=[{ba[0]},{ba[1]}][{ba[2]},{ba[3]}] "
              f"ours=[{bb[0]},{bb[1]}][{bb[2]},{bb[3]}] delta={d}{flag}")


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "cap":
        pkg, tag = sys.argv[2], sys.argv[3]
        tap = None
        if "--tap" in sys.argv:
            tap = tuple(int(v) for v in sys.argv[sys.argv.index("--tap") + 1].split(","))
        marker = sys.argv[sys.argv.index("--marker") + 1] if "--marker" in sys.argv else "title_gtime"
        cap(pkg, tag, tap, marker)
    elif cmd == "rids":
        cmd_rids(sys.argv[2])
    elif cmd == "tree":
        cmd_tree(sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 99)
    elif cmd == "cmp":
        cmd_cmp(sys.argv[2], sys.argv[3])
    else:
        print(__doc__)
