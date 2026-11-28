#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按「干支行」自动对齐后，比较本机截图与官方基线的分区 MAE。

手机/模拟器状态栏高度可能不同（整页会整体下移），这里先用 dump 里的
`丙午年…` 干支行 y 坐标求出纵向偏移，再把本机截图平移对齐后比较。
用法: python aligned_diff.py <ours.png> <ours.xml> [orig.png] [orig_y]
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402
from PIL import Image  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = os.path.join(ROOT, "work", "shots")

REGIONS = {
    "topbar": (0, 0, 1260, 308),
    "date+lunar": (0, 308, 1260, 720),
    "yiji": (0, 720, 1260, 1110),
    "audio": (0, 1110, 1260, 1300),
    "huangdi+quad": (0, 1300, 1260, 1660),
    "compass": (0, 1660, 1260, 1930),
    "detail3col": (0, 1930, 1260, 2500),
}


def year_line_y(xml):
    for n in load(xml):
        if n["text"] and n["text"].startswith("丙午年"):
            return n["bounds"][1]
    return None


def main(ours_png, ours_xml, orig_png=None, orig_y=598):
    orig_png = orig_png or os.path.join(SHOTS, "orig_almanac.png")
    y_ours = year_line_y(ours_xml)
    if y_ours is None:
        print("未找到干支行，无法对齐")
        return 2
    dy = y_ours - orig_y
    print(f"干支行 y: ours={y_ours} orig={orig_y} -> dy={dy}")
    a = Image.open(orig_png).convert("RGB")
    b = Image.open(ours_png).convert("RGB")
    pa, pb = a.load(), b.load()
    tot = tn = 0
    for name, (x0, y0, x1, y1) in REGIONS.items():
        s = n = 0
        for y in range(y0, y1, 2):
            yy = y + dy
            if yy < 0 or yy >= b.size[1]:
                continue
            for x in range(x0, x1, 4):
                ca, cb = pa[x, y], pb[x, yy]
                s += abs(ca[0] - cb[0]) + abs(ca[1] - cb[1]) + abs(ca[2] - cb[2])
                n += 1
        if n:
            print(f"{name:16s} MAE={s/n:6.2f}")
            tot += s
            tn += n
    print(f"{'TOTAL':16s} MAE={tot/tn:6.2f}")
    # 输出对齐后的并排图（可选）
    return 0


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:]))
