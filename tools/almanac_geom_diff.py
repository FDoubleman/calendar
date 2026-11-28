#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""真机基线 vs 本机：按文本匹配节点，输出 y 偏差（已扣除状态栏差）。

真机 dump：work/shots/orig_almanac.xml（1260x2800，状态栏 147）
本机 dump：work/shots/ours_1128.xml（模拟器，状态栏 182）
对齐基准：本机 - 真机 = +35px（状态栏差）
用法: python almanac_geom_diff.py [phone_xml] [ours_xml]
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402

STATUS_DELTA = 35


def match(phone, ours):
    idx = {}
    for n in ours:
        t = n["text"]
        if t:
            idx.setdefault(t, []).append(n)
    rows = []
    for p in phone:
        t = p["text"]
        if not t:
            continue
        cand = idx.get(t)
        if not cand:
            rows.append((t, p["bounds"], None, None, None))
            continue
        o = cand.pop(0)
        # 用中心点比较：真机节点常是整宽 TextView（含内边距），本机是纯文本节点，
        # 直接比左边缘会被节点宽度差污染
        pcy = (p["bounds"][1] + p["bounds"][3]) / 2
        ocy = (o["bounds"][1] + o["bounds"][3]) / 2
        pcx = (p["bounds"][0] + p["bounds"][2]) / 2
        ocx = (o["bounds"][0] + o["bounds"][2]) / 2
        dy = round(ocy - pcy - STATUS_DELTA)
        dx = round(ocx - pcx)
        rows.append((t, p["bounds"], o["bounds"], dy, dx))
    return rows


def main(phone_xml, ours_xml):
    rows = match(load(phone_xml), load(ours_xml))
    bad = 0
    for t, pb, ob, dy, dx in rows:
        if ob is None:
            print(f"MISSING  {t[:22]!r:26s} phone={pb}")
            continue
        flag = ""
        if abs(dy) > 2:
            flag = "  <== "
            bad += 1
        print(f"dy={dy:+4d} dx={dx:+4d} {t[:24]!r:28s} phone={pb} ours={ob}{flag}")
    print(f"\n共 {len(rows)} 条，超差(>2px) {bad} 条")
    return 0 if bad == 0 else 3


if __name__ == "__main__":
    r = r"D:\project\calendar\work\shots"
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(r, "orig_almanac.xml"),
                  sys.argv[2] if len(sys.argv) > 2 else os.path.join(r, "ours_1128.xml")))
