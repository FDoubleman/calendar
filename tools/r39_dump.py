#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""R39 真机对照小工具：dump 摘要 / 文本对照，输出 UTF-8 文本文件（避免 Windows 控制台乱码）。

用法:
  python r39_dump.py summary <dump.xml> <out.txt> [--min-y N] [--clickable]
  python r39_dump.py texts   <dump.xml> <out.txt>          # 只列 text/desc（去重保序）
  python r39_dump.py diff    <orig.xml> <ours.xml> <out.txt> [--tol 2]
"""
import os
import re
import sys
from xml.etree import ElementTree as ET


def bounds(s):
    m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", s or "")
    return tuple(int(v) for v in m.groups()) if m else None


def load(path):
    root = ET.parse(path).getroot()
    out = []

    def walk(n, d=0):
        out.append({
            "depth": d,
            "class": (n.get("class") or "").split(".")[-1],
            "text": n.get("text") or "",
            "rid": (n.get("resource-id") or "").replace("cn.etouch.ecalendar:id/", "").replace("app.wannianli:id/", ""),
            "desc": n.get("content-desc") or "",
            "click": n.get("clickable") == "true",
            "bounds": bounds(n.get("bounds")),
        })
        for c in n:
            walk(c, d + 1)

    for c in root:
        walk(c, 0)
    return out


def w(path, lines):
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def cmd_summary(src, out, min_y=0, clickable=False):
    lines = []
    for n in load(src):
        b = n["bounds"]
        if not b or b[1] < min_y:
            continue
        if clickable and not n["click"]:
            continue
        label = n["text"] or n["desc"]
        lines.append(
            f"{n['class']:12s} [{b[0]:4d},{b[1]:4d}][{b[2]:4d},{b[3]:4d}] "
            f"w={b[2]-b[0]:4d} h={b[3]-b[1]:4d} rid={n['rid']:22s} "
            f"{'CLICK ' if n['click'] else '      '}{label!r}"
        )
    w(out, lines)


def cmd_texts(src, out):
    seen, lines = set(), []
    for n in load(src):
        for t in (n["text"], n["desc"]):
            if t and t not in seen:
                seen.add(t)
                lines.append(t)
    w(out, lines)


def cmd_diff(a, b, out, tol=2):
    na, nb = load(a), load(b)
    ta = [(n["text"], n["bounds"]) for n in na if n["text"]]
    tb = [(n["text"], n["bounds"]) for n in nb if n["text"]]
    lines = [f"orig text nodes: {len(ta)}, ours text nodes: {len(tb)}"]
    pool = {}
    for t, bb in tb:
        pool.setdefault(t, []).append(bb)
    for t, bb in ta:
        if t in pool and pool[t]:
            ob = pool[t].pop(0)
            if ob and bb:
                d = tuple(o - n for o, n in zip(ob, bb))
                flag = "" if all(abs(v) <= tol for v in d) else "  <== DIFF"
                lines.append(f"{t!r:30} orig={bb} ours={ob} delta={d}{flag}")
            else:
                lines.append(f"{t!r:30} orig={bb} ours={ob} (no bounds)")
        else:
            lines.append(f"{t!r:30} orig={bb} ours=MISSING")
    for t, bbs in pool.items():
        for bb in bbs:
            if bb:
                lines.append(f"{t!r:30} orig=MISSING ours={bb}")
    w(out, lines)


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "summary":
        min_y = int(sys.argv[sys.argv.index("--min-y") + 1]) if "--min-y" in sys.argv else 0
        cmd_summary(sys.argv[2], sys.argv[3], min_y, "--clickable" in sys.argv)
    elif cmd == "texts":
        cmd_texts(sys.argv[2], sys.argv[3])
    elif cmd == "diff":
        tol = int(sys.argv[sys.argv.index("--tol") + 1]) if "--tol" in sys.argv else 2
        cmd_diff(sys.argv[2], sys.argv[3], sys.argv[4], tol)
    else:
        print(__doc__)
