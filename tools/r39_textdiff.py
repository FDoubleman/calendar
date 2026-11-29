#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""R39 文本集合对照：忽略 bounds，只看「原版有 / 本机有」的差异。

用法: python r39_textdiff.py <orig.xml> <ours.xml> <out.txt> [--ignore a,b,c]
"""
import sys
from xml.etree import ElementTree as ET


def collect(path):
    root = ET.parse(path).getroot()
    out = []
    seen = set()
    for n in root.iter():
        for key in ("text", "content-desc"):
            t = (n.get(key) or "").strip()
            if t and t not in seen:
                seen.add(t)
                out.append(t)
    return out


def main(a, b, out, ignore):
    ta, tb = collect(a), collect(b)
    ia, ib = set(ignore), set(ignore)
    only_a = [t for t in ta if t not in set(tb) and t not in ia]
    only_b = [t for t in tb if t not in set(ta) and t not in ib]
    lines = [f"== 原版有、本机没有 ({len(only_a)}) =="] + [f"  - {t}" for t in only_a]
    lines += [f"== 本机有、原版没有 ({len(only_b)}) =="] + [f"  + {t}" for t in only_b]
    common = len((set(ta) & set(tb)) - set(ignore))
    lines.append(f"== 共有 {common} 条 ==")
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    try:
        print("\n".join(lines))
    except UnicodeEncodeError:
        print(f"[written] {out}")


if __name__ == "__main__":
    ig = []
    if "--ignore" in sys.argv:
        ig = [s for s in sys.argv[sys.argv.index("--ignore") + 1].split(",") if s]
    main(sys.argv[1], sys.argv[2], sys.argv[3], ig)
