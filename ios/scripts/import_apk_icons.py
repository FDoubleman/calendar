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
    # —— 天气 15 日卡（iOS 原版新一套彩色图标，24pt 渲染）——
    ("new_weather_sunny", "15 日卡天气图标"),
    ("new_weather_sunny_n", "15 日卡天气图标"),
    ("new_weather_mostlycloudy", "15 日卡天气图标"),
    ("new_weather_mostlycloudy_n", "15 日卡天气图标"),
    ("new_weather_cloudy", "15 日卡天气图标"),
    ("new_weather_lightrain", "15 日卡天气图标"),
    ("new_weather_rain", "15 日卡天气图标"),
    ("new_weather_chancerain", "15 日卡天气图标"),
    ("new_weather_chancerain_n", "15 日卡天气图标"),
    ("new_weather_chancestorm", "15 日卡天气图标"),
    ("new_weather_chancestorm_n", "15 日卡天气图标"),
    ("new_weather_storm", "15 日卡天气图标"),
    ("new_weather_snow", "15 日卡天气图标"),
    ("new_weather_chancesnow", "15 日卡天气图标"),
    ("new_weather_chancesnow_n", "15 日卡天气图标"),
    ("new_weather_icyrain", "15 日卡天气图标"),
    ("new_weather_fog", "15 日卡天气图标"),
    ("new_weather_fog_n", "15 日卡天气图标"),
    ("new_weather_dust", "15 日卡天气图标"),
    ("new_weather_no", "15 日卡天气图标"),
]

# 第二批：与 Android 版功能补齐相关的资源（原版 Material 位图）
EXTRA_ICONS: list[tuple[str, str]] = [
    # 通用导航 / 复选 / 加日程
    ("icon_back", "返回箭头 30dp"),
    ("check_true", "「只看周末」选中位图 56×32dp"),
    ("check_false", "「只看周末」未选中位图 56×32dp"),
    ("icon_yiji_add", "黄历/择吉「加日程」18dp"),
    ("home_summary_schedule", "日历摘要卡「日程查询」图标 20dp"),
    ("home_summary_yi", "日历摘要卡「宜」印章 18dp"),
    ("home_summary_ji", "日历摘要卡「忌」印章 18dp"),
    ("ic_home_yi_ji_more", "日历摘要卡「宜忌更多」箭头 11dp"),
    ("ic_almanac_ji", "时辰宜忌·吉 21dp"),
    ("ic_almanac_xiong", "时辰宜忌·凶 21dp"),
    ("ic_yi", "时辰宜忌·宜 20dp"),
    ("ic_ji", "时辰宜忌·忌 20dp"),
    ("icon_box", "日期计算·单选未选中 13dp"),
    ("icon_box_filled", "日期计算·单选选中 13dp"),
    # 底部 Tab（官方 label 位图 105×57px@xxhdpi → 36×19dp；中间音频入口）
    ("tab_button_calendar", "底部 Tab 日历"),
    ("tab_button_calendar_selected", "底部 Tab 日历选中"),
    ("tab_button_huangli", "底部 Tab 黄历"),
    ("tab_button_huangli_selected", "底部 Tab 黄历选中"),
    ("tab_button_tianqi", "底部 Tab 天气"),
    ("tab_button_tianqi_selected", "底部 Tab 天气选中"),
    ("tab_button_mine", "底部 Tab 我的"),
    ("tab_button_mine_selected", "底部 Tab 我的选中"),
    ("tab_audio_cover", "中间「听日历」封面 126px"),
    ("ic_tabbar_btn_pause", "中间「听日历」暂停 41dp"),
    ("ic_tabbar_btn_play", "中间「听日历」播放 41dp"),
    # 天气插画 / 人物 / 语音
    ("weather_bg_sunny_day", "天气插画·晴（日）"),
    ("weather_bg_sunny_night", "天气插画·晴（夜）"),
    ("weather_bg_cloudy_day", "天气插画·多云（日）"),
    ("weather_bg_cloudy_night", "天气插画·多云（夜）"),
    ("weather_bg_overcast_day", "天气插画·阴（日）"),
    ("weather_bg_overcast_night", "天气插画·阴（夜）"),
    ("weather_bg_dust_day", "天气插画·沙尘（日）"),
    ("weather_bg_dust_night", "天气插画·沙尘（夜）"),
    ("weather_bg_haze_day", "天气插画·雾霾（日）"),
    ("weather_bg_haze_night", "天气插画·雾霾（夜）"),
    ("default_weather_bg", "天气插画·默认（雨雪）"),
    ("weather_character_xl", "天气页右侧人物"),
    ("weather_icon_qipao", "天气语音气泡"),
    ("weather_icon_tianjia", "天气顶栏「添加城市」14dp"),
    ("weather_icon_arrow1", "天气预警胶囊箭头 10dp"),
    ("weather_img_zhezhao", "天气插画底部白色渐变 108dp"),
    ("ic_weather_xh_tip", "生活服务·限行尾号图标"),
    # 时历养生（日历卡 + 养生页）
    ("shili_wellness_card_bottom", "时历养生卡底部装饰 345×74"),
    ("shili_wellness_dial_body", "养生表盘·盘面"),
    ("shili_wellness_dial_outer", "养生表盘·外圈"),
    ("shili_wellness_dial_hour", "养生表盘·时针"),
    ("shili_wellness_dial_minute", "养生表盘·分针"),
    ("shili_wellness_dial_second", "养生表盘·秒针"),
    ("shili_wellness_dial_selected", "养生表盘·当前段高亮"),
    ("shili_wellness_dial_wuxing", "养生表盘·五行环"),
    ("img_slys_yi", "养生「宜」徽章 27dp"),
    ("img_slys_ji", "养生「忌」徽章 27dp"),
    ("weather_icon_sound", "天气语音图标"),
    # 天气卡片
    ("weather_img_tem", "40日卡温度图标"),
    ("weather_img_umb", "40日卡降水图标"),
    ("weather_typhoon_vip_icon", "高级功能 VIP 角标"),
    ("home_img_tyhphoon", "台风灾害预警配图"),
    ("home_img_weekly_weather", "天气周报配图"),
    ("img_weather_empty", "天气失败空态 102×58dp"),
    ("home_icon_yuechu", "月出 29dp"),
    ("home_icon_yueluo", "月落 29dp"),
    ("home_icon_yuexiang", "月相 29dp"),
    ("home_icon_zouchang", "昼长 29dp"),
    # 异常天气白色图标（顶部 20dp）
    ("icon_weather_calendar_white_storm", "异常天气·台风/雷暴"),
    ("icon_weather_calendar_white_cloudy", "异常天气·大风"),
    ("icon_weather_calendar_white_rain", "异常天气·暴雨"),
    ("icon_weather_calendar_white_snow", "异常天气·暴雪/寒潮"),
    ("icon_weather_calendar_white_chancesnow", "异常天气·冰雹"),
    ("icon_weather_calendar_white_sunny", "异常天气·高温"),
    ("icon_weather_calendar_white_dust", "异常天气·沙尘"),
    ("icon_weather_calendar_white_fog", "异常天气·雾霾"),
    # 生活指数图标 36dp
    ("zs_dress", "生活指数·穿衣"),
    ("zs_raingear", "生活指数·雨具"),
    ("zs_road", "生活指数·路况"),
    ("zs_date", "生活指数·约会"),
    ("zs_sport", "生活指数·运动"),
    ("zs_cycling", "生活指数·骑行"),
    ("zs_fishing", "生活指数·钓鱼"),
    ("zs_uv", "生活指数·紫外线"),
    ("zs_drying", "生活指数·晾晒"),
    ("zs_mood", "生活指数·心情"),
    ("zs_comfort", "生活指数·舒适度"),
    ("zs_travel", "生活指数·旅游"),
    ("zs_carwash", "生活指数·洗车"),
    ("zs_morning", "生活指数·晨练"),
    ("zs_cold", "生活指数·感冒"),
    ("zs_allergy", "生活指数·过敏"),
    ("zs_pollution", "生活指数·污染"),
    ("zs_heat", "生活指数·中暑"),
    ("zs_ic_unknown", "生活指数·缺省"),
    # 查吉日·事项分组头 + 金色格底
    ("icon_remen", "查吉日·热门"),
    ("icon_hunyin", "查吉日·婚姻"),
    ("icon_shenghuo", "查吉日·生活"),
    ("icon_gongshang", "查吉日·工商"),
    ("icon_jianzhu", "查吉日·建筑"),
    ("icon_jisi", "查吉日·祭祀"),
    ("yiji_img_kuang", "查吉日·格子金框 315×123px"),
]

SOURCE_DIRS = [
    ROOT / "android/app/src/main/res/drawable-xxhdpi",
    ROOT / "android/app/src/main/res/drawable-nodpi",
    ROOT / "jadx_out/resources/res/drawable-xxhdpi",
    ROOT / "jadx_out/resources/res/drawable-nodpi",
]

CONTENTS = {"info": {"author": "xcode", "version": 1}}


def source_for(name: str) -> Path:
    for directory in SOURCE_DIRS:
        for suffix in (".png", ".webp"):
            p = directory / f"{name}{suffix}"
            if p.exists():
                return p
    raise FileNotFoundError(f"{name} not found in {SOURCE_DIRS}")


def main() -> None:
    ASSETS.mkdir(parents=True, exist_ok=True)
    (ASSETS / "Contents.json").write_text(json.dumps(CONTENTS, indent=2) + "\n")

    icons = ICONS + EXTRA_ICONS
    missing = []
    for name, _note in icons:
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
    print(f"\n完成：{len(icons)} 个图标 -> {ASSETS}")


if __name__ == "__main__":
    main()
