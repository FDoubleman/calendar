#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""uiautomator dump / 截图 数值对照工具（黄历页 UI 走查用）。

用法:
  python ui_tree.py tree  <dump.xml> [--max-depth N]
  python ui_tree.py diff  <orig.xml> <ours.xml> [--tol N]
  python ui_tree.py probe <shot.png> x,y [x,y ...]
  python ui_tree.py rows  <shot.png> [--y0 N] [--y1 N]   # 逐行平均色，找分割线/卡片边界
依赖: 仅标准库 + Pillow。
"""
import sys, re, json
from xml.etree import ElementTree as ET

def parse_bounds(s):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", s or "")
    if not m:
        return None
    return tuple(int(v) for v in m.groups())

def walk(node, depth=0, out=None):
    if out is None:
        out = []
    b = parse_bounds(node.get("bounds"))
    out.append({
        "depth": depth,
        "class": node.get("class"),
        "text": node.get("text") or "",
        "rid": node.get("resource-id") or "",
        "desc": node.get("content-desc") or "",
        "clickable": node.get("clickable") == "true",
        "bounds": b,
    })
    for ch in node:
        walk(ch, depth + 1, out)
    return out

def load(path):
    tree = ET.parse(path)
    root = tree.getroot()
    nodes = []
    for n in root:
        walk(n, 0, nodes)
    return nodes

def cmd_tree(path, max_depth=99):
    for n in load(path):
        if n["depth"] > max_depth:
            continue
        x0, y0, x1, y1 = n["bounds"] or (0, 0, 0, 0)
        label = n["text"] or n["desc"]
        print(f"{'  '*n['depth']}{n['class'].split('.')[-1]} "
              f"[{x0},{y0}][{x1},{y1}] w={x1-x0} h={y1-y0} rid={n['rid']}"
              + (f" text={label!r}" if label else "")
              + (" *click*" if n["clickable"] else ""))

def cmd_diff(a, b, tol=0):
    na, nb = load(a), load(b)
    ta = [(n["text"], n["bounds"]) for n in na if n["text"] or n["desc"]]
    tb = [(n["text"], n["bounds"]) for n in nb if n["text"] or n["desc"]]
    print(f"orig leaf-visible nodes: {len(ta)}, ours: {len(tb)}")
    setb = {}
    for t, bb in tb:
        setb.setdefault(t, []).append(bb)
    for t, bb in ta:
        if t in setb:
            ob = setb[t].pop(0)
            if ob and bb:
                d = tuple(o - n for o, n in zip(bb, ob))
                flag = "" if all(abs(v) <= tol for v in d) else "  <== DIFF"
                print(f"{t!r:28} orig={bb} ours={ob} delta={d}{flag}")
            else:
                print(f"{t!r:28} orig={bb} ours={ob} (bounds missing)")
        else:
            print(f"{t!r:28} orig={bb} ours=MISSING")
    for t, bbs in setb.items():
        for bb in bbs:
            if bb:
                print(f"{t!r:28} orig=MISSING ours={bb}")

def cmd_probe(path, points):
    from PIL import Image
    im = Image.open(path).convert("RGB")
    print(f"image {im.size}")
    for p in points:
        x, y = [int(v) for v in p.split(",")]
        print(f"({x},{y}) = {im.getpixel((x, y))}")

def cmd_rows(path, y0=0, y1=None, step=1):
    from PIL import Image
    im = Image.open(path).convert("RGB")
    w, h = im.size
    y1 = y1 or h
    prev = None
    for y in range(y0, min(y1, h), step):
        px = [im.getpixel((x, y)) for x in range(0, w, 4)]
        avg = tuple(sum(c[i] for c in px) // len(px) for i in range(3))
        if prev is None or avg != prev:
            print(f"y={y:5d} avg={avg}")
            prev = avg

if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "tree":
        depth = 99
        if "--max-depth" in sys.argv:
            depth = int(sys.argv[sys.argv.index("--max-depth") + 1])
        cmd_tree(sys.argv[2], depth)
    elif cmd == "diff":
        t = 0
        if "--tol" in sys.argv:
            t = int(sys.argv[sys.argv.index("--tol") + 1])
        cmd_diff(sys.argv[2], sys.argv[3], t)
    elif cmd == "probe":
        cmd_probe(sys.argv[2], sys.argv[3:])
    elif cmd == "rows":
        y0 = 0
        y1 = None
        if "--y0" in sys.argv:
            y0 = int(sys.argv[sys.argv.index("--y0") + 1])
        if "--y1" in sys.argv:
            y1 = int(sys.argv[sys.argv.index("--y1") + 1])
        cmd_rows(sys.argv[2], y0, y1)
    else:
        print(__doc__)
