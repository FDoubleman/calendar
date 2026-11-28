#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按文本序列对比两个 uiautomator dump 的节点几何（原版 vs 本机）。

对齐方式：以「文本 + 出现顺序」贪心匹配；输出每个匹配节点的 bounds delta，
以及缺失/多出的节点。用于黄历页逐块还原验证。
"""
import sys
import os

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402


def visible(path):
    out = []
    for n in load(path):
        if n["rid"] in ("calendar_local_img", "huang_li_local_img", "weather_local_img",
                        "mine_local_img", "huang_li_local_view", "calendar_local_view"):
            continue
        label = n["text"] or (n["desc"] if n["desc"] in ("分享", "回到今天", "前一天", "后一天", "罗盘") else "")
        if not label:
            continue
        out.append((label, n))
    return out


def main(a, b, tol=4):
    oa, ob = visible(a), visible(b)
    used = set()
    print(f"{'label':26s} {'原版':26s} {'本机':26s} delta(x0,y0)")
    for (la, na) in oa:
        hit = None
        for i, (lb, nb) in enumerate(ob):
            if i in used:
                continue
            if lb == la:
                hit = (i, nb)
                break
        if hit is None:
            print(f"{la[:26]:26s} {str(na['bounds']):26s} MISSING")
            continue
        used.add(hit[0])
        ba, bb = na["bounds"], hit[1]["bounds"]
        d = (bb[0] - ba[0], bb[1] - ba[1], (bb[2] - bb[0]) - (ba[2] - ba[0]), (bb[3] - bb[1]) - (ba[3] - ba[1]))
        flag = "" if all(abs(v) <= tol for v in d) else ("  <==" if max(abs(v) for v in d) > 12 else "  <~")
        print(f"{la[:26]:26s} {str(ba):26s} {str(bb):26s} d={d}{flag}")
    extra = [(lb, nb) for i, (lb, nb) in enumerate(ob) if i not in used]
    for (lb, nb) in extra:
        print(f"{lb[:26]:26s} {'-':26s} {str(nb['bounds']):26s} EXTRA")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
