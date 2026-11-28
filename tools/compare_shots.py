#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""两张同尺寸截图的「结构数值」对照（文字行带 + 每带 x 范围 + 色块边界）。"""
import sys
from PIL import Image


def is_dark(c, thr=150):
    return c[0] < thr and c[1] < thr and c[2] < thr


def is_red(c):
    return c[0] > 150 and c[1] < 115 and c[2] < 115


def rows_with(px, w, y, pred, x0=0, x1=None, step=2, min_count=2):
    x1 = x1 or w
    cnt = 0
    for x in range(x0, x1, step):
        if pred(px[x, y]):
            cnt += 1
            if cnt >= min_count:
                return True
    return False


def row_extent(px, w, y, pred, x0=0, x1=None, step=1):
    x1 = x1 or w
    xs = [x for x in range(x0, x1, step) if pred(px[x, y])]
    return (min(xs), max(xs)) if xs else None


def bands(px, w, y0, y1, pred, x0=0, x1=None, min_count=2):
    out, start, prev = [], None, None
    for y in range(y0, y1):
        hit = rows_with(px, w, y, pred, x0, x1, 2, min_count)
        if hit and start is None:
            start = y
        elif not hit and start is not None:
            out.append((start, prev))
            start = None
        if hit:
            prev = y
    if start is not None:
        out.append((start, prev))
    return out


def structure(path, y_min=290, y_max=2800):
    im = Image.open(path).convert("RGB")
    px, (w, h) = im.load(), im.size
    print(f"== {path.split(chr(92))[-1]} {w}x{h}")
    red = [y for y in range(0, 620) if is_red(px[10, y])]
    print(f"top red bar: {(min(red), max(red)) if red else None}")
    tb = bands(px, w, y_min, min(y_max, h), is_dark, 0, w)
    print(f"text bands: {len(tb)}")
    for (a, b) in tb:
        ext = None
        for y in range(a, b + 1):
            e = row_extent(px, w, y, is_dark, 0, w)
            if e:
                ext = e if ext is None else (min(ext[0], e[0]), max(ext[1], e[1]))
        print(f"   y {a:5d}..{b:5d} h={b-a+1:3d}  x {ext}")
    orange = [y for y in range(0, min(y_max, h)) if 220 <= px[100, y][0] <= 255 and 100 <= px[100, y][1] <= 175 and px[100, y][2] < 115]
    if orange:
        print(f"orange bar (x=100): {(min(orange), max(orange))}")
    return tb


if __name__ == "__main__":
    a, b = sys.argv[1], sys.argv[2]
    print("################ 原版 ################")
    structure(a)
    print()
    print("################ 本机 ################")
    structure(b)
