#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""R39 截图结构测量：底部 Tab 栏槽位 / 红色带 / 深色图标簇。

用法:
  python r39_bands.py tabbar <shot.png> <out.txt> [--y0 N --y1 N]
  python r39_bands.py row    <shot.png> <out.txt> --y N [--x0 N --x1 N]
"""
import sys
from PIL import Image


def is_red(p):
    r, g, b = p[:3]
    return r > 150 and g < 110 and b < 110 and r - g > 60


def is_dark(p):
    r, g, b = p[:3]
    return (r + g + b) / 3 < 130


def clusters(cols, gap=6, minw=4):
    out, start, prev = [], None, None
    for x in cols:
        if start is None:
            start = prev = x
        elif x - prev <= gap:
            prev = x
        else:
            out.append((start, prev))
            start = prev = x
    if start is not None:
        out.append((start, prev))
    return [c for c in out if c[1] - c[0] + 1 >= minw]


def tabbar(path, out, y0, y1):
    im = Image.open(path).convert("RGB")
    w = im.width
    red_x, dark_x = [], []
    for x in range(w):
        rc = dc = 0
        for y in range(y0, min(y1, im.height)):
            p = im.getpixel((x, y))
            if is_red(p):
                rc += 1
            elif is_dark(p):
                dc += 1
        if rc > 8:
            red_x.append(x)
        if dc > 6:
            dark_x.append(x)
    lines = [f"image {im.size} band y={y0}..{y1}"]
    lines.append("red columns: " + str(clusters(red_x)))
    lines.append("dark columns: " + str(clusters(dark_x, gap=10, minw=10)))
    # 每个深色簇的重心
    for a, b in clusters(dark_x, gap=10, minw=10):
        lines.append(f"  dark cluster x=[{a},{b}] center={(a+b)/2:.1f} w={b-a+1}")
    for a, b in clusters(red_x, gap=10, minw=10):
        lines.append(f"  red  cluster x=[{a},{b}] center={(a+b)/2:.1f} w={b-a+1}")
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    try:
        print("\n".join(lines))
    except UnicodeEncodeError:
        print(f"[written] {out}")


def row(path, out, y, x0=0, x1=None):
    im = Image.open(path).convert("RGB")
    x1 = x1 or im.width
    lines = []
    prev = None
    for x in range(x0, x1):
        p = im.getpixel((x, y))
        if prev is None or p != prev:
            lines.append(f"x={x:5d} {p}")
            prev = p
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"[written] {out}")


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "tabbar":
        y0 = int(sys.argv[sys.argv.index("--y0") + 1]) if "--y0" in sys.argv else 2560
        y1 = int(sys.argv[sys.argv.index("--y1") + 1]) if "--y1" in sys.argv else 2740
        tabbar(sys.argv[2], sys.argv[3], y0, y1)
    elif cmd == "row":
        y = int(sys.argv[sys.argv.index("--y") + 1])
        x0 = int(sys.argv[sys.argv.index("--x0") + 1]) if "--x0" in sys.argv else 0
        x1 = int(sys.argv[sys.argv.index("--x1") + 1]) if "--x1" in sys.argv else None
        row(sys.argv[2], sys.argv[3], y, x0, x1)
