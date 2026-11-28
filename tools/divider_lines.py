#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""找出黄历卡内的水平分割线（官方 #C28237 alpha .5 / alpha .3 / #985F1C），输出行号。

官方 layout_huangli_item 的分割线颜色：
  color_C28237_50 (#7fc28237)  2dp 粗线，两处
  color_C28237_70 (#4dc28237)  1px 细线，多处分栏
  color_985F1C   (#ff985f1c)   1px，黄帝纪元下方与白话文上方
按 alpha 混合白底后的目标色做近似匹配（x=630 处取样，再统计整行命中率）。
"""
import sys
from PIL import Image

TARGETS = {
    "C28237_50": (225, 193, 156),
    "C28237_70": (237, 217, 195),
    "985F1C": (152, 95, 28),
}


def near(c, t, tol=10):
    return all(abs(a - b) <= tol for a, b in zip(c, t))


def scan(path, y0=300, y1=2800):
    im = Image.open(path).convert("RGB")
    px, (w, h) = im.load(), im.size
    out = []
    for y in range(y0, min(y1, h)):
        hits = {}
        for name, t in TARGETS.items():
            cnt = 0
            for x in range(80, 1190, 8):
                if near(px[x, y], t):
                    cnt += 1
            if cnt >= 60:
                hits[name] = cnt
        if hits:
            out.append((y, hits))
    # 合并相邻行为一条线
    merged = []
    for (y, hits) in out:
        if merged and y - merged[-1][1] <= 2:
            merged[-1] = (merged[-1][0], y, dict(merged[-1][2], **hits))
        else:
            merged.append((y, y, dict(hits)))
    return merged


if __name__ == "__main__":
    a, b = sys.argv[1], sys.argv[2]
    for p in (a, b):
        print("==", p.split("\\")[-1])
        for (y0, y1, hits) in scan(p):
            print(f"  y {y0:5d}..{y1:5d}  {sorted(hits)}")
