#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""读取 9-patch PNG 的拉伸/内容边距标记（黑线像素）。"""
import sys
from PIL import Image


def analyze(path):
    im = Image.open(path).convert("RGBA")
    w, h = im.size
    px = im.load()

    def black(x, y):
        r, g, b, a = px[x, y]
        return a > 0 and r < 20 and g < 20 and b < 20

    # 上边：y=0，x 1..w-2 -> 水平拉伸段；左边：x=0，y 1..h-2 -> 垂直拉伸段
    # 下边：y=h-1 -> 水平内容区；右边：x=w-1 -> 垂直内容区
    def runs(vals):
        out, start = [], None
        for i, v in enumerate(vals):
            if v and start is None:
                start = i
            elif not v and start is not None:
                out.append((start, i - 1)); start = None
        if start is not None:
            out.append((start, len(vals) - 1))
        return out

    top = runs([black(x, 0) for x in range(1, w - 1)])
    left = runs([black(0, y) for y in range(1, h - 1)])
    bottom = runs([black(x, h - 1) for x in range(1, w - 1)])
    right = runs([black(w - 1, y) for y in range(1, h - 1)])
    print(f"{path}")
    print(f"  size={w}x{h}")
    print(f"  stretch-x(top)   : {[(a+1, b+1) for a, b in top]}  -> cap-left={top[0][0]+1 if top else 0} cap-right={w-1-(top[-1][1]+1) if top else 0}")
    print(f"  stretch-y(left)  : {[(a+1, b+1) for a, b in left]}")
    print(f"  content-x(bottom): {[(a+1, b+1) for a, b in bottom]}")
    print(f"  content-y(right) : {[(a+1, b+1) for a, b in right]}")


if __name__ == "__main__":
    for p in sys.argv[1:]:
        analyze(p)
