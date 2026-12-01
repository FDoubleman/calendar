#!/usr/bin/env python3
"""生成 iOS 日历页「节日节气」模块所需图片资源（R56）。

参数来源
--------
* 布局/文案：反编译 `view_calendar_festive_home_card.xml`
  （`cn.etouch.ecalendar.module.main.component.widget.CalendarFestiveHomeCard`）。
* 视觉基准：`compare/ios_festive_home_ref.png` —— 用户 iPhone 上官方 iOS 版
  「节日节气」模块的原生截图（640x576，1px ≈ 0.647pt；卡片左 x=15、右 x=604，
  宽 590px = 382pt，与 XML 的 `layout_marginHorizontal=10dp` 一致）。
* 高清缩略图：`compare/real_calendar_scroll2.png` —— 官方 Android 版同模块
  3.5x 截图（1260x2800，卡片左 x=35、白底区顶 y=498）。

产物（全部写入 `ios/WanNianLi/Assets.xcassets/`）
------------------------------------------------
1. `jieqi_hero_daxue`  —— 大雪节气头图背景（已抹掉文字/按钮/角标，3x）
2. `jieqi_name_daxue`  —— 大雪书法字（白字透明底，3x）
3. `festival_cover_gongjiri` / `festival_cover_aomen` —— 12/13、12/20 缩略图（3x）
4. `ic_calendar_festive_play` / `ic_calendar_festive_remind` /
   `ic_calendar_festive_more_line` —— 官方 APK 位图/矢量图（3x）

运行：python3 tools/gen_festive_assets.py
"""
from __future__ import annotations

import json
import os
import shutil
import subprocess
import tempfile

import cv2
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "ios/WanNianLi/Assets.xcassets")
REF = os.path.join(ROOT, "compare/ios_festive_home_ref.png")
ANDROID_REF = os.path.join(ROOT, "compare/real_calendar_scroll2.png")
APK_RES = os.path.join(ROOT, "jadx_out/resources/res")

# ---- 参考图 → pt 换算 --------------------------------------------------
# 卡片左/右/上（px，含抗锯齿外缘）：x=15..604 宽 590px；hero 可见高度 198px。
REF_CARD = (15, 20, 605, 218)
DP_PER_PX = 382.0 / (604 - 15 + 1)  # 382pt / 590px


def px(dp: float) -> float:
    return dp / DP_PER_PX


def save_imageset(name: str, image: Image.Image, scale: str = "3x") -> None:
    folder = os.path.join(ASSETS, f"{name}.imageset")
    os.makedirs(folder, exist_ok=True)
    image.save(os.path.join(folder, f"{name}.png"))
    contents = {
        "images": [
            {"filename": f"{name}.png", "idiom": "universal", "scale": scale}
        ],
        "info": {"author": "xcode", "version": 1},
    }
    with open(os.path.join(folder, "Contents.json"), "w") as f:
        json.dump(contents, f, ensure_ascii=False, indent=2)
    print(f"  {name}.imageset <- {image.size[0]}x{image.size[1]}px ({scale})")


# ---------------------------------------------------------------------------
# 1. 大雪头图背景
# ---------------------------------------------------------------------------
def build_hero_background() -> np.ndarray:
    src = Image.open(REF).convert("RGB")
    crop = np.asarray(src.crop(REF_CARD)).astype(np.float32)  # 590x198
    h, w, _ = crop.shape

    # 需要抹掉的覆盖层（px，绝对坐标）。依据 XML dp + 参考图实测：
    #   大雪书法字/播放键  x 12..134dp, y 25..80dp
    #   日期行             x 12..150dp, y 69..86dp
    #   文案行             x 12..200dp, y 94..114dp
    #   提醒按钮           x 292..382dp, y 82..114dp（压在树枝上）
    #   倒计时角标         x 300..382dp, y 0..29dp（压在树枝上）
    # 覆盖层矩形（px，绝对坐标）。依据 XML dp + 参考图实测：
    #   大雪书法字/播放键  x 12..134dp, y 25..80dp
    #   日期行             x 12..150dp, y 69..86dp
    #   文案行             x 12..200dp, y 94..114dp
    #   提醒按钮           x 292..382dp, y 82..114dp（压在树枝上）
    #   倒计时角标         x 300..382dp, y 0..29dp（压在树枝上）
    rects = [
        (28, 48, 206, 128),    # 大雪 + 播放键
        (26, 122, 250, 156),   # 12月7日·农历十月廿九
        (26, 156, 312, 201),   # 人间大雪至，岁寒情更暖
        (479, 140, 592, 198),  # 提醒胶囊
        (482, 16, 588, 68),    # 6天后角标
    ]

    def rel(rect):
        x0, y0, x1, y1 = rect
        return (max(0, x0 - REF_CARD[0]), max(0, y0 - REF_CARD[1]),
                min(w, x1 - REF_CARD[0]), min(h, y1 - REF_CARD[1]))

    # 1) 先 inpaint 去掉文字/按钮颜色，再高斯平滑成「干净背景」；
    #    2) 用羽化掩膜与原图混合，得到无接缝的天空/树枝底图。
    mask = np.zeros((h, w), dtype=np.uint8)
    for rect in rects:
        x0, y0, x1, y1 = rel(rect)
        mask[y0:y1, x0:x1] = 255
    # 掩膜外扩 2px，确保文字阴影/抗锯齿边缘也被抹掉
    mask = cv2.dilate(mask, np.ones((5, 5), np.uint8), iterations=1)
    inpainted = cv2.inpaint(cv2.cvtColor(crop.astype(np.uint8), cv2.COLOR_RGB2BGR),
                            mask, 12, cv2.INPAINT_TELEA)
    inpaintrgb = cv2.cvtColor(inpainted, cv2.COLOR_BGR2RGB).astype(np.float32)
    smooth = cv2.GaussianBlur(inpaintrgb, (0, 0), 14)
    feather = cv2.GaussianBlur(mask.astype(np.float32) / 255.0, (0, 0), 5.0)
    feather = np.clip(feather * 1.25, 0, 1)[:, :, None]
    out = crop * (1 - feather) + smooth * feather
    # 3) 树枝区用镜像枝条补回纹理：补丁用「椭圆形内缩羽化」贴入，
    #    边界不会出现直线接缝（矩形羽化会留下可见直边）。
    branch_fills = [
        ((482, 16, 588, 68), (376, 16, 482, 68), "h"),
        ((479, 140, 592, 198), (366, 140, 479, 198), "h"),
    ]
    for rect, src_rect, mode in branch_fills:
        x0, y0, x1, y1 = rel(rect)
        sx0, sy0, sx1, sy1 = rel(src_rect)
        patch = out[sy0:sy1, sx0:sx1].copy()
        if mode == "v":
            patch = patch[::-1, :, :]
        else:
            patch = patch[:, ::-1, :]
        hh = min(y1 - y0, patch.shape[0]); ww = min(x1 - x0, patch.shape[1])
        patch = patch[:hh, :ww].astype(np.float32)
        # 中心区域不透明，四周 35% 半径渐变到透明
        yy, xx = np.mgrid[0:hh, 0:ww]
        cy, cx = (hh - 1) / 2.0, (ww - 1) / 2.0
        ry, rx = max(hh * 0.38, 1), max(ww * 0.38, 1)
        d = np.sqrt(((yy - cy) / ry) ** 2 + ((xx - cx) / rx) ** 2)
        alpha = np.clip(1.35 - d, 0, 1)[:, :, None]
        region = out[y0:y0 + hh, x0:x0 + ww].astype(np.float32)
        out[y0:y0 + hh, x0:x0 + ww] = np.clip(
            region * (1 - alpha) + patch * alpha, 0, 255
        ).astype(np.uint8)

    # 放大到 382pt@3x = 1146px 宽；底部再补 12pt 供白卡圆角透出。
    out_w = 1146
    visible_h = round((REF_CARD[3] - REF_CARD[1]) * out_w / (REF_CARD[2] - REF_CARD[0]))  # ≈385
    full_h = 423  # 141pt @3x
    big = cv2.resize(out.astype(np.uint8), (out_w, visible_h), interpolation=cv2.INTER_LANCZOS4)
    pad = full_h - visible_h
    bottom = np.repeat(big[-1:, :, :], pad, axis=0)  # 向下 padding（被白卡遮住）
    big = np.concatenate([big, bottom], axis=0)
    save_imageset("jieqi_hero_daxue", Image.fromarray(big))
    return out


# ---------------------------------------------------------------------------
# 2. 大雪书法字（白字透明底）
# ---------------------------------------------------------------------------
def build_name_art(clean_card: np.ndarray) -> None:
    """从参考图提取「大雪」书法字。

    做法：`alpha = clamp((原图 - 干净底图) / (255 - 干净底图))`。
    干净底图由头图的 inpaint 结果得到（同一位置的天空），因此文字的白与
    柔和边缘都能按比例还原，不会像固定亮度阈值那样把笔画削断。
    """
    src = Image.open(REF).convert("RGB")
    orig = np.asarray(src.crop(REF_CARD)).astype(np.float32)  # 590x198
    h, w, _ = orig.shape

    # 书法字区域（卡片相对坐标）：官方 name 图从 x=12、y=25 起，墨迹约 100x49
    # 名称墨迹在卡片相对坐标约 x21..121 / y46..95，上下留一点余量，但避开日期行
    x0, y0, x1, y1 = 14, 38, 128, 100
    region_orig = orig[y0:y1, x0:x1]
    region_bg = clean_card[y0:y1, x0:x1].astype(np.float32)

    diff = region_orig - region_bg          # 白字为正、阴影为负
    bg_lum = region_bg.mean(axis=2, keepdims=True)
    alpha = np.clip(diff.mean(axis=2, keepdims=True) / np.maximum(255.0 - bg_lum, 1.0), 0, 1)
    alpha = np.squeeze(alpha, axis=2)
    # 轻微提升对比，避免文字边缘发灰
    alpha = np.clip((alpha - 0.06) / 0.9, 0, 1)
    # 去掉背景里的雪花点：只保留较大的连通域
    mask = (alpha > 0.06).astype(np.uint8)
    n, labels, stats, _ = cv2.connectedComponentsWithStats(mask, 8)
    keep = np.zeros_like(mask)
    for i in range(1, n):
        if stats[i, cv2.CC_STAT_AREA] >= 20:
            keep[labels == i] = 1
    alpha = alpha * keep

    rgba = np.zeros((alpha.shape[0], alpha.shape[1], 4), dtype=np.uint8)
    rgba[:, :, :3] = 255
    rgba[:, :, 3] = (alpha * 255).astype(np.uint8)
    ys, xs = np.where(rgba[:, :, 3] > 8)
    art = Image.fromarray(rgba[ys.min():ys.max() + 1, xs.min():xs.max() + 1])
    # 3x：墨迹显示高度 31.7pt → 95px
    target_h = 95
    target_w = round(art.width * target_h / art.height)
    art = art.resize((target_w, target_h), Image.LANCZOS)
    save_imageset("jieqi_name_daxue", art)


# ---------------------------------------------------------------------------
# 3. 两个近期节日缩略图（Android 官方 3.5x 截图，154px → 132px）
# ---------------------------------------------------------------------------
def build_festival_covers() -> None:
    src = Image.open(ANDROID_REF).convert("RGB")
    # 卡片：left=35、right=1225；白底区顶 y=498、内边距 12dp=42px；
    # 行高 44dp=154px、分隔线 marginTop 12dp、第二行 marginTop 12dp+0.5dp。
    cover1 = (77, 540, 231, 694)
    cover2 = (77, 780, 231, 934)
    for name, box in (("festival_cover_gongjiri", cover1), ("festival_cover_aomen", cover2)):
        img = src.crop(box).resize((132, 132), Image.LANCZOS)
        # 8dp 圆角由 SwiftUI 裁切，这里保留直角。
        save_imageset(name, img)


# ---------------------------------------------------------------------------
# 4. 官方图标（APK 资源）
# ---------------------------------------------------------------------------
def build_play_icon() -> None:
    for name in ("play", "pause"):
        src_path = os.path.join(APK_RES, f"drawable-xxhdpi/ic_calendar_festive_{name}.png")
        img = Image.open(src_path).convert("LA")
        # LA -> RGBA：白色 + 原 alpha
        rgba = Image.new("RGBA", img.size, (255, 255, 255, 0))
        rgba.putalpha(img.getchannel("A"))
        # 3x 显示 34pt = 102px
        rgba = rgba.resize((102, 102), Image.LANCZOS)
        save_imageset(f"ic_calendar_festive_{name}", rgba)


def svg_render(svg: str, out_png: str, size: tuple[int, int]) -> Image.Image:
    """用 Chrome headless 把 SVG 渲染成带 alpha 的 PNG（qlmanage 会丢透明通道）。"""
    chrome = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
    with tempfile.TemporaryDirectory() as td:
        svg_path = os.path.join(td, "icon.svg")
        with open(svg_path, "w") as f:
            f.write(svg)
        subprocess.run(
            [chrome, "--headless=new", "--disable-gpu", "--hide-scrollbars",
             f"--screenshot={out_png}", f"--window-size={size[0]},{size[1]}",
             "--default-background-color=00000000", svg_path],
            check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
        )
    return Image.open(out_png).convert("RGBA")


def build_vector_icons() -> None:
    remind_path = os.path.join(APK_RES, "drawable/ic_calendar_festive_remind.xml")
    more_path = os.path.join(APK_RES, "drawable/ic_calendar_festive_more_line.xml")

    # 时钟图标：36 viewBox，白色实心（Android VectorDrawable 非零环绕规则）。
    import re
    xml = open(remind_path).read()
    path = re.search(r'android:pathData="([^"]+)"', xml).group(1)
    svg = (
        '<svg xmlns="http://www.w3.org/2000/svg" width="54" height="54" '
        'viewBox="0 0 36 36"><path fill="#ffffff" d="%s"/></svg>' % path
    )
    tmp = tempfile.mkdtemp()
    out = os.path.join(tmp, "remind.png")
    img = svg_render(svg, out, (54, 54))
    save_imageset("ic_calendar_festive_remind", img)

    # 「查看更多」装饰线：168x14 viewBox，渐变填充 + 20% 灰描边。
    xml = open(more_path).read()
    paths = re.findall(r"<path(.*?)/>", xml, re.S)
    parts = []
    for p in paths:
        d = re.search(r'android:pathData="([^"]+)"', p).group(1)
        if "strokeColor" in p:
            parts.append(
                '<path fill="none" stroke="#222222" stroke-opacity="0.2" stroke-width="1.5" '
                'stroke-linecap="round" stroke-linejoin="round" d="%s"/>' % d
            )
        else:
            parts.append('<path fill="url(#g)" d="%s"/>' % d)
    svg = (
        '<svg xmlns="http://www.w3.org/2000/svg" width="168" height="14" viewBox="0 0 168 14">'
        "<defs><linearGradient id=\"g\" gradientUnits=\"userSpaceOnUse\" x1=\"9\" y1=\"7\" x2=\"167.794\" y2=\"7\">"
        '<stop offset="0" stop-color="#222222" stop-opacity="0.2"/>'
        '<stop offset="1" stop-color="#222222" stop-opacity="0"/>'
        "</linearGradient></defs>" + "".join(parts) + "</svg>"
    )
    out = os.path.join(tmp, "more_line.png")
    img = svg_render(svg, out, (252, 21))
    save_imageset("ic_calendar_festive_more_line", img)
    shutil.rmtree(tmp, ignore_errors=True)


def main() -> None:
    print("生成节日节气模块资源…")
    clean = build_hero_background()
    build_name_art(clean)
    build_festival_covers()
    build_play_icon()
    build_vector_icons()


if __name__ == "__main__":
    main()
