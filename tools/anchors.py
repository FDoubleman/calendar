#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把原版与本地截图的「结构锚点」并排打印，输出逐项 delta，便于快速迭代。

锚点定义（按官方布局的可见分界，全部取像素行）：
  topbar_end      顶部红条最后一行
  card1_top/bottom 第一张米色卡（宜忌卡）
  audio_top/bottom 橙色收听条
  card2_top        第二张米色卡（黄历大卡）
  tabbar_top       底部 Tab 区上沿
以及彩色文字带（dark/red/green）的 y 起点列表。
"""
import sys
from PIL import Image


def scan(path):
    im = Image.open(path).convert("RGB")
    px, (w, h) = im.load(), im.size
    res = {}

    def col(y, x=100):
        return px[x, y]

    def is_red(c):
        return c[0] > 150 and c[1] < 115 and c[2] < 115

    def is_beige(c):
        return abs(c[0] - 254) <= 3 and abs(c[1] - 251) <= 4 and abs(c[2] - 246) <= 5

    def is_orange(c):
        return 230 <= c[0] <= 250 and 120 <= c[1] <= 160 and 60 <= c[2] <= 100

    def is_white(c):
        return c[0] > 250 and c[1] > 250 and c[2] > 250

    rows = [(y, col(y)) for y in range(0, h)]
    # topbar
    red = [y for y, c in rows if is_red(c)]
    res["topbar_end"] = max(red) if red else None
    # beige ranges
    beige = [y for y, c in rows if is_beige(c)]
    res["beige_ranges"] = []
    if beige:
        s = beige[0]; prev = beige[0]
        for y in beige[1:]:
            if y - prev > 3:
                res["beige_ranges"].append((s, prev)); s = y
            prev = y
        res["beige_ranges"].append((s, prev))
    orange = [y for y, c in rows if is_orange(c)]
    res["orange"] = (min(orange), max(orange)) if orange else None
    # 文字颜色带
    bands = {"dark": [], "red": [], "green": []}
    cur = {k: None for k in bands}
    for y in range(290, h):
        hits = {k: False for k in bands}
        for x in range(0, w, 4):
            r, g, b = px[x, y]
            if r < 150 and g < 150 and b < 150:
                hits["dark"] = True
            elif r > 140 and g < 115 and b < 115:
                hits["red"] = True
            elif g > 110 and r < 115 and b < 115:
                hits["green"] = True
        for k in bands:
            if hits[k]:
                if cur[k] is None:
                    cur[k] = y
            else:
                if cur[k] is not None and y - cur[k] > 2:
                    bands[k].append((cur[k], y - 1))
                cur[k] = None
    for k in bands:
        if cur[k] is not None:
            bands[k].append((cur[k], h - 1))
    res["bands"] = bands
    return res


def main(a, b):
    ra, rb = scan(a), scan(b)
    print(f"topbar_end      orig={ra['topbar_end']} ours={rb['topbar_end']}")
    print(f"beige ranges    orig={ra['beige_ranges'][:6]}")
    print(f"                ours={rb['beige_ranges'][:6]}")
    print(f"orange bar      orig={ra['orange']} ours={rb['orange']}")
    for k in ("dark", "red", "green"):
        oa = ra["bands"][k][:26]
        ob = rb["bands"][k][:26]
        print(f"--- {k} bands ---")
        for i in range(max(len(oa), len(ob))):
            x = oa[i] if i < len(oa) else None
            y = ob[i] if i < len(ob) else None
            d = (y[0] - x[0]) if (x and y) else None
            print(f"  {i:2d} orig={x} ours={y} dy={d}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
