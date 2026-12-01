#!/usr/bin/env python3
"""日出日落·月相卡：原版 vs 本机 逐项对齐表（单位：参考像素 1px≈0.648pt）。

原版基准（用户 iPhone 截图，卡片 589×445.5 参考像素；见 docs/36-R58）与本机 3x 模拟器截图
都归一到「卡片左上角为原点、卡片宽 589」的坐标系后逐项比较。每次改完布局跑一次，Δ 应 ≤1.5。
"""
import sys
import numpy as np
from PIL import Image
from scipy import ndimage

REF = {
    'card': (589.0, 445.5),
    'title': (23.5, 196.5, 24.0, 50.0),
    'icons': [(40.4, 109.3), (228.5, 109.2), (416.5, 109.4),
              (41.0, 205.8), (228.2, 205.9), (415.5, 205.8)],
    'r1c1l': (75.5, 106.5, 84.0, 100.0),
    'r1c1v': (72.5, 126.5, 114.0, 130.0),
    'r1c2l': (264.5, 295.5, 84.0, 101.0),
    'r1c2v': (261.5, 316.5, 114.0, 130.0),
    'r1c3l': (449.5, 483.5, 85.0, 100.0),
    'r1c3v': (449.5, 534.5, 112.0, 132.0),
    'r2c1l': (74.5, 106.5, 182.0, 197.0),
    'r2c1v': (72.5, 132.5, 211.0, 227.0),
    'r2c2l': (263.5, 295.5, 182.0, 197.0),
    'r2c2v': (261.5, 310.5, 211.0, 227.0),
    'r2c3l': (451.5, 483.5, 182.0, 198.0),
    'r2c3v': (449.5, 513.5, 209.0, 230.0),
    'sunArc': (157.5, 393.6, 121.0),
    'moonArc': (430.9, 394.3, 120.9),
    'dot': (248.5, 316.5, 13.0),
    'bottom': (40.5, 116.5, 199.5, 276.5, 313.5, 394.5, 476.5, 549.5, 406.0, 422.0),
}


def load_card(path):
    img = np.array(Image.open(path).convert('RGB')).astype(int)
    h, w, _ = img.shape
    bg = (img == np.array([241, 241, 241])).all(axis=2)
    mid = bg[:, w // 2]
    runs = []
    y = int(h * 0.3)
    while y < h:
        if not mid[y]:
            s = y
            gap = 0
            while y < h and gap < 5:
                if mid[y]:
                    gap += 1
                else:
                    gap = 0
                y += 1
            runs.append((s, y - gap - 1))
        else:
            y += 1
    cand = [r for r in runs if abs((r[1] - r[0] + 1) - 866) < 60]
    if not cand:
        raise SystemExit(f'找不到卡片: {runs}')
    y0, y1 = max(cand, key=lambda r: r[0])
    row = img[(y0 + y1) // 2]
    xs = np.where((np.abs(row - 241).sum(axis=1) > 6))[0]
    return img[y0:y1 + 1, xs.min():xs.max() + 1]


def main():
    path = sys.argv[1]
    card = load_card(path)
    h, w, _ = card.shape
    K = 589.0 / w
    R, G, B = card[:, :, 0], card[:, :, 1], card[:, :, 2]
    dark = (card < 200).all(axis=2)
    rows = []

    def add(name, ref, val):
        if val is None:
            rows.append((name, ref, None, None))
            return
        if isinstance(ref, tuple):
            rows.append((name, ref, tuple(round(v, 1) for v in val),
                         tuple(round(v - r, 1) for r, v in zip(ref, val))))
        else:
            rows.append((name, ref, round(val, 1), round(val - ref, 1)))

    add('card', REF['card'], (w * K, h * K))

    # 标题
    sub = dark[int(15 / K):int(60 / K), int(15 / K):int(300 / K)]
    ys, xs = np.where(sub)
    add('title', REF['title'], ((xs.min() + int(15 / K)) * K, (xs.max() + int(15 / K)) * K,
                                (ys.min() + int(15 / K)) * K, (ys.max() + int(15 / K)) * K))

    # 图标
    pale = (R >= 250) & (G >= 235) & (B >= 195) & (B <= 252) & ((R - B) >= 2)
    lab, _ = ndimage.label(pale)
    circles = []
    for i, sl in enumerate(ndimage.find_objects(lab)):
        ys_, xs_ = sl
        if (lab[sl] == i + 1).sum() > 2500 and (xs_.stop - xs_.start) > 60 and (ys_.stop - ys_.start) > 60:
            circles.append(((xs_.start + xs_.stop - 1) / 2 * K, (ys_.start + ys_.stop - 1) / 2 * K))
    circles.sort(key=lambda c: (round(c[1] / 55), c[0]))
    for i, (r, o) in enumerate(zip(REF['icons'], circles)):
        add(f'icon{i}', r, o)

    # 文本（按单元格区域测量 ink bbox）
    cells = {
        'r1c1l': (60, 160, 70, 105), 'r1c1v': (60, 160, 108, 140),
        'r1c2l': (245, 350, 70, 105), 'r1c2v': (245, 350, 108, 140),
        'r1c3l': (430, 565, 70, 105), 'r1c3v': (430, 565, 108, 140),
        'r2c1l': (60, 160, 168, 202), 'r2c1v': (60, 160, 205, 240),
        'r2c2l': (245, 350, 168, 202), 'r2c2v': (245, 350, 205, 240),
        'r2c3l': (430, 565, 168, 202), 'r2c3v': (430, 565, 205, 240),
    }
    for name, (xa, xb, ya, yb) in cells.items():
        sub = dark[int(ya / K):int(yb / K), int(xa / K):int(xb / K)]
        ys, xs = np.where(sub)
        if len(xs) == 0:
            add(name, REF[name], None)
            continue
        add(name, REF[name], ((xs.min() + int(xa / K)) * K, (xs.max() + int(xa / K)) * K,
                              (ys.min() + int(ya / K)) * K, (ys.max() + int(ya / K)) * K))

    # 弧线
    gold = ((R - B) > 25) & (B < 246) & (R > 150)
    purple = ((B - R) > 8) & (R < 245)

    def fit(mask, xa, xb, ya):
        pts = []
        for y in range(ya, h):
            xx = np.where(mask[y, xa:xb])[0]
            if len(xx) >= 2:
                pts.append((xa + xx.min(), y))
                pts.append((xa + xx.max(), y))
        if len(pts) < 20:
            return None
        P = np.array(pts, float)
        x, y = P[:, 0], P[:, 1]
        A = np.c_[2 * x, 2 * y, np.ones(len(x))]
        sol, *_ = np.linalg.lstsq(A, x * x + y * y, rcond=None)
        cx, cy, c = sol
        return (cx * K, cy * K, np.sqrt(c + cx * cx + cy * cy) * K)

    ya = int(h * 0.58)
    add('sunArc', REF['sunArc'], fit(gold, 0, int(w * 0.52), ya))
    add('moonArc', REF['moonArc'], fit(purple, int(w * 0.54), w, ya))

    # 进度点（#FFB500 实心圆；排除同色系虚线）
    dot = (R > 250) & (G > 165) & (G < 200) & (B < 45)
    dot[:ya] = False
    ys, xs = np.where(dot)
    add('dot', REF['dot'], ((xs.min() + xs.max()) / 2 * K, (ys.min() + ys.max()) / 2 * K,
                            (xs.max() - xs.min() + 1) * K) if len(xs) else None)

    # 底部时间文字
    band = dark[int(403 / K):, :]
    cols = band.sum(axis=0)
    runs = []
    inr = False
    for i, c in enumerate(cols):
        if c > 0 and not inr:
            s = i
            inr = True
        elif c == 0 and inr:
            runs.append((s, i - 1))
            inr = False
    if inr:
        runs.append((s, len(cols) - 1))
    merged = []
    for a, b in runs:
        if merged and a - merged[-1][1] <= 8:
            merged[-1] = (merged[-1][0], b)
        else:
            merged.append((a, b))
    for i, (lo, hi) in enumerate(zip([0, 2, 4, 6], [1, 3, 5, 7])):
        if i < len(merged):
            add(f'bottom{i}', (REF['bottom'][lo], REF['bottom'][hi]),
                (merged[i][0] * K, merged[i][1] * K))
    ys, xs = np.where(band)
    add('bottomY', (REF['bottom'][8], REF['bottom'][9]),
        ((int(403 / K) + ys.min()) * K, (int(403 / K) + ys.max()) * K))

    print(f'{"item":10s} {"ref":30s} {"ours":30s} delta')
    worst = 0.0
    for name, r, o, d in rows:
        print(f'{name:10s} {str(r):30s} {str(o):30s} {d}')
        if d is not None:
            if isinstance(d, tuple):
                worst = max(worst, max(abs(v) for v in d))
            else:
                worst = max(worst, abs(d))
    print(f'最大偏差 {worst:.1f} 参考像素 ({worst / 1.5429:.2f}pt)')


if __name__ == '__main__':
    main()
