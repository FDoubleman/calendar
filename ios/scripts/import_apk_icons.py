#!/usr/bin/env python3
"""从反编译 APK（jadx_out/resources/res/drawable-xxhdpi）导入原始图标到 iOS 资源目录。

为什么要这个脚本：
- iOS 早期版本用 emoji / SF Symbols / 文字字形（▾、＋、›）临摹图标，大小与官方不一致。
- APK 里本来就有官方图标（xxhdpi = 3x），把它原样拷进 Assets.xcassets，
  以 3x 图集声明，UIImage 的 pointSize 就自动等于设计稿 dp（px / 3），
  从此不需要在代码里手写 size —— 这是「图标大小显示不对」的根因。

用法：`python3 ios/scripts/import_apk_icons.py`
产物：`ios/WanNianLi/Assets.xcassets/<name>.imageset/`
"""

from __future__ import annotations

import json
import shutil
from pathlib import Path

from PIL import Image

IOS_DIR = Path(__file__).resolve().parents[1]
ROOT = IOS_DIR.parent
SRC = ROOT / "jadx_out/resources/res/drawable-xxhdpi"
ASSETS = IOS_DIR / "WanNianLi/Assets.xcassets"

# 名称 -> 用途说明（名称保持 APK 原名，方便与反编译资源一一对应）
ICONS: list[tuple[str, str]] = [
    # —— 日历页顶栏（fragment_ecalendar2.xml）——
    ("ic_home_calendar_more", "年/月标题右侧下拉按钮，14dp"),
    ("icon_home_jin", "「今」回今天按钮，30dp"),
    ("icon_home_notehub", "右上「＋」新建按钮，30dp"),
    # —— 通用 ——
    ("icon_home_card_more_gray", "卡片「更多/›」灰色箭头，11dp"),
    ("arrow_gray", "列表行右侧灰色 ›，13dp"),
    ("icon_home_xiangxiajiantou", "顶栏下拉小箭头，15dp"),
    # —— 日历卡 ——
    ("ic_time_line_schedule", "「日程查询」小日历图标，16dp"),
    ("ic_cal_lucky", "「查吉日」吉字挂签（非正方形）"),
    # —— 我的页（layout_mine_header_view.xml）——
    ("mine_icon_search", "我的·搜索，30dp"),
    ("mine_icon_setting", "我的·设置，30dp"),
    ("ic_mine_team_msg", "我的·消息，30dp"),
    ("message_head_single", "未登录默认头像，38dp"),
    ("me_img_vip", "VIP 皇冠，22dp"),
    # —— 我的·常用工具（item_mine_fuc_view.xml，48dp）——
    ("tool_festival", "节日节气"),
    ("tool_calculator", "日期计算"),
    ("tool_ji", "吉日查询"),
    ("tool_shengli", "生理规律"),
    ("tool_lishi", "历史年代"),
    ("tools_mem", "许愿花园"),
    ("tools_desk", "桌面插件"),
    ("tools_feedback", "意见反馈"),
    # —— 黄历/天气页顶栏 ——
    ("ic_home_weather_share", "微信分享（黄历/天气顶栏），30dp"),
    ("home_almanac_audio_play", "黄历「点击收听」白色圆形播放键，24dp"),
    ("ic_wood_fish", "我的·敲木鱼 Banner 木鱼图（非正方形）"),
    # —— 天气·日出日落月相 ——
    ("home_icon_richu", "日出，29dp 圆底"),
    ("home_icon_riluo", "日落，29dp 圆底"),
    ("home_icon_moon_calendar", "月亮，15dp"),
    # —— 黄历快捷入口 ——
    ("icon_huangli_book", "白话解读·书，非正方形"),
    ("huangli_img_luopan", "罗盘，65dp"),
    ("health_time_img_clock", "十二时辰·时钟，17dp"),
    ("huangli_img_yi", "黄历「宜」绿色圆徽，21dp"),
    ("huangli_img_ji", "黄历「忌」黑色圆徽，21dp"),
    ("icon_refurbish", "天气刷新，30dp"),
    # —— 天气（icon_weather_calendar_*，20dp）——
    ("icon_weather_calendar_sunny", "天气图标 20dp"),
    ("icon_weather_calendar_sunny_n", "天气图标 20dp"),
    ("icon_weather_calendar_mostlycloudy", "天气图标 20dp"),
    ("icon_weather_calendar_mostlycloudy_n", "天气图标 20dp"),
    ("icon_weather_calendar_cloudy", "天气图标 20dp"),
    ("icon_weather_calendar_lightrain", "天气图标 20dp"),
    ("icon_weather_calendar_rain", "天气图标 20dp"),
    ("icon_weather_calendar_snow", "天气图标 20dp"),
    ("icon_weather_calendar_chancesnow", "天气图标 20dp"),
    ("icon_weather_calendar_chancesnow_n", "天气图标 20dp"),
    ("icon_weather_calendar_chancerain", "天气图标 20dp"),
    ("icon_weather_calendar_chancerain_n", "天气图标 20dp"),
    ("icon_weather_calendar_chancestorm", "天气图标 20dp"),
    ("icon_weather_calendar_chancestorm_n", "天气图标 20dp"),
    ("icon_weather_calendar_storm", "天气图标 20dp"),
    ("icon_weather_calendar_icyrain", "天气图标 20dp"),
    ("icon_weather_calendar_fog", "天气图标 20dp"),
    ("icon_weather_calendar_fog_n", "天气图标 20dp"),
    ("icon_weather_calendar_dust", "天气图标 20dp"),
    ("icon_weather_calendar_no", "天气图标 20dp"),
]

CONTENTS = {"info": {"author": "xcode", "version": 1}}


def source_for(name: str) -> Path:
    for suffix in (".png", ".webp"):
        p = SRC / f"{name}{suffix}"
        if p.exists():
            return p
    raise FileNotFoundError(f"{name} not found in {SRC}")


def main() -> None:
    ASSETS.mkdir(parents=True, exist_ok=True)
    (ASSETS / "Contents.json").write_text(json.dumps(CONTENTS, indent=2) + "\n")

    missing = []
    for name, _note in ICONS:
        try:
            src = source_for(name)
        except FileNotFoundError:
            missing.append(name)
            continue
        imageset = ASSETS / f"{name}.imageset"
        imageset.mkdir(parents=True, exist_ok=True)
        with Image.open(src) as im:
            im = im.convert("RGBA")
            if im.width != im.height:
                print(f"  ! {name} 非正方形 {im.size}，保留原始比例")
            im.save(imageset / f"{name}.png")
            points = round(im.width / 3, 2)
        (imageset / "Contents.json").write_text(json.dumps({
            "images": [{
                "filename": f"{name}.png",
                "idiom": "universal",
                "scale": "3x",
            }],
            "info": {"author": "xcode", "version": 1},
        }, indent=2) + "\n")
        print(f"  {name:34s} {im.width:>4}px -> {points:g}pt")

    if missing:
        raise SystemExit(f"缺少资源: {', '.join(missing)}")
    print(f"\n完成：{len(ICONS)} 个图标 -> {ASSETS}")


if __name__ == "__main__":
    main()
