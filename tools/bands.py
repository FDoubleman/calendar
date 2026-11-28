#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按颜色分类提取截图中的「文字/线条带」，用于原版 vs 本机逐块对齐。

分类:
  dark  #333/#444/#666 文字
  red   #D03D3D/#E0433A/#A34E1D 文字（红/棕）
  green #389929 文字
输出: 每条 band 的颜色、y 范围、x 范围、高度。
"""
import sys
from PIL import Image


def classify(c):
    r, g, b = c
    if r > 140 and g < 115 and b < 115:
        return "red"
    if g > 110 and r < 115 and b < 115:
        return "green"
    if r < 150 and g < 150 and b < 150:
        return "dark"
    return None


def analyze(path, y_min=290, y_max=2800, min_count=2):
    im = Image.open(path).convert("RGB")
    px, (w, h) = im.load(), im.size
    print(f"== {path.split(chr(92))[-1]}")
    # 按行统计各颜色像素数
    rows = []
    for y in range(y_min, min(y_max, h)):
        counts = {"dark": 0, "red": 0, "green": 0}
        xs = {"dark": [], "red": [], "green": []}
        for x in range(0, w, 2):
            k = classify(px[x, y])
            if k:
                counts[k] += 1
                xs[k].append(x)
        rows.append((y, counts, xs))

    bands = []
    cur = None
    for (y, counts, xs) in rows:
        any_hit = any(v >= min_count for v in counts.values())
        if any_hit:
            if cur is None:
                cur = {"y0": y, "y1": y, "kinds": set(), "x0": w, "x1": 0}
            cur["y1"] = y
            for k, v in counts.items():
                if v >= min_count:
                    cur["kinds"].add(k)
                    cur["x0"] = min(cur["x0"], min(xs[k]))
                    cur["x1"] = max(cur["x1"], max(xs[k]))
        elif cur is not None:
            bands.append(cur)
            cur = None
    if cur:
        bands.append(cur)

    for bd in bands:
        kinds = "+".join(sorted(bd["kinds"]))
        print(f"  y {bd['y0']:5d}..{bd['y1']:5d} h={bd['y1']-bd['y0']+1:4d} "
              f"x {bd['x0']:4d}..{bd['x1']:4d}  [{kinds}]")
    return bands


if __name__ == "__main__":
    a, b = sys.argv[1], sys.argv[2]
    print("################ 原版 ################")
    analyze(a)
    print()
    print("################ 本机 ################")
    analyze(b)
