# 15 · 天气 Tab 还原记录（R33）

> 范围：天气 Tab 的页面结构、尺寸/颜色/字号/间距、资源、交互。
> 参数唯一来源：`apktool_out/res/layout/*.xml` + `jadx_out/sources` + `android/` 已导入资源；
> 截图只用于最终像素校验，不作为参数来源。
>
> 本轮只改天气页，未动黄历/日历逻辑；R32 的黄历改动由另一会话负责，互不覆盖。

---

## 0. 结论速览

1. 天气页从「7 张简化卡片」重写为官方 `fragment_weather_page.xml` + `fragment_weather_view.xml`
   + `weather_today_view.xml` 的完整结构：**顶栏透明→滚动渐显红底、固定插画、今日概览、
   42dp 雨卡、74dp 今明卡、70dp 双生活提示、24h、15d、40d、高级功能、4×4 生活服务、
   日出日落月相、页脚**，共 10 个区块。
2. 原版右侧人物「小丽」用原版 res 立绘 `ic_ai_chat_xl_big` 还原到官方 380×656px 区域
   （109×187dp，x=217dp/y=121dp），并补上官方 40dp 语音气泡 + 24dp 麦克风；Spine 待机
   动画不在本轮范围（见 §5）。
3. 所有图标/插画/字体都来自原版 APK 或原版接口：
   - 天气图标 20 个 `new_weather_*.png`（原版 `d1.f5719e` 索引表）；
   - 生活指数 9 个 `zs_ic_*.png` + 18 个官方接口下发 PNG（`file.bjzhaxikj.net/weather/index/*.png`）；
   - 插画 10 张（晴/多云/阴/浮尘/霾 × 昼/夜，1125×1686，官方接口 `bgPic`）；
   - 温度大字 Avenir：`assets/Avenir-Medium-woff-7.ttf`；
   - 人物立绘 `ic_ai_chat_xl_big`、语音气泡 `weather_icon_qipao`、麦克风 `weather_icon_sound`；
   - 其余天气页专属 PNG/WebP（分享、加号、箭头、日出日落、月相、40 日插图、高级功能封面）。
4. 顶栏、今日大字、AQI 徽标、风力/湿度、雨卡、今明卡、生活提示、24h 标题等关键元素的
   **纵向位置与官方误差 ≤2px；15 日列宽 207px、列中心 157+207n（官方 156+207n，1px 取整）；
   24h→15d→40d 的卡片高度链为 901px/1758px，与官方公式 899px/1757px 相差 ≤2px**。
5. 数据源仍是和风；官方独有的逐日/逐小时 AQI、Spine 人物动画、40 日（和风 30 日）、
   生活服务首项「限行」没有等价数据，按「缺失即隐藏/降级」处理，见 §5。

---

## 1. 参数表（360dp×800dp / 560dpi，1dp=3.5px）

### 1.1 顶栏（`fragment_weather_page.xml`）

| 项 | 值 | 证据 |
|---|---|---|
| 顶栏总高 | 46dp + 状态栏 | `weather_top_view` / `initTitle()` |
| 城市文案 | 15sp 粗体白，左 14dp，上 12dp，右 14dp | `weather_city_txt`（`common_text_size_32px`=15dp） |
| 加号 | `weather_icon_tianjia` 14dp，与文字间距 9dp | `drawableStart` + `common_len_20px`=9dp |
| 分享 | `ic_home_weather_share` 30dp + 「分享」15sp 白，右 14dp | `llWeatherShare` |
| 城市圆点 | 选中 6dp / 其余 4dp，左 40dp，间距 6dp | `weather_city_indicator` |
| 红底渐显 | 滚动 0.5×`(插画高-78dp)` 开始，到 `插画高-78dp` 全红 `#D03D3D` | `WeatherFragment.handleScrollTopBar()` |

### 1.2 插画与今日概览（`fragment_weather_view.xml` / `weather_today_view.xml`）

| 项 | 值 | 证据 |
|---|---|---|
| 插画 | 1125×1686，`centerCrop`，高 `max(z.c-76dp, 710px+76dp)`；本机实测 1758px=502dp | `WeatherFragment.initTitle()`、`z.b()` |
| 今日底块 | 高 426dp（1492px） | `weatherTodayBaseView` = `z.f()` |
| 大字温度 | 75sp Avenir `#FFFFFF`，左 22dp，顶部 0，含「°」；本机宽 251px、高 357px | `tv_nowtemp`（`y.x()`：屏宽≥360dp 用 75sp） |
| 天气现象 | 20sp 白，左 22dp，上 82dp | `tv_nowweather` |
| AQI 徽标 | 高 17dp、最小宽 30dp、左右 padding 4dp、圆角 5dp、11sp 白；文字「优 16」 | `tv_aqi_tag` + `aqi_bg_new_*` + `d1.i()` |
| 风/湿度 | 14sp 白，左 22dp，上 114dp；中间 1dp×10dp 分隔线 `#F7F7F7` | `tv_feng` / `tv_shidu` / `center_view` |
| 预警条 | 高 26dp、圆角 14dp、`#33000000`、图标 22dp、文案 13sp、右边 10dp | `item_weather_alarm.xml` |
| 人物 | 官方 `spine_click_view` 380×656px（109×187dp），x=759px、y=731px（相对内容 217dp/121dp）；本轮用原版 `ic_ai_chat_xl_big` 静态立绘 | `weather_today_view.xml:7`、`WeatherFragment.java:614-660` |
| 语音入口 | 40dp 气泡 `weather_icon_qipao` + 24dp `weather_icon_sound`，人物左上 305dp/175dp | `fragment_weather_view.xml:30-55` |
| 底部白色渐变 | `weather_img_zhezhao`，高 108dp，贴插画底 | `ivWeatherShadow` |
| 雨卡 | 高 42dp、左右 10dp、白底 12dp 圆角、图标 30dp、文案 15sp、箭头 11dp | `WeatherRainCardView` / `view_weather_raining.xml` |
| 今明卡 | 高 74dp、左右 10dp、白底 12dp 圆角、上下 padding 8/10dp、左右 12dp | `weather_tow_day_layout` |
| 今明卡文字 | 「今天/明天」16sp 粗 #222；温度 15sp 粗（`10/0˚C`）；现象 14sp 粗，长度>4 时 12sp | `y.H()` / `t()` |
| 生活提示 | 高 70dp、左右 10dp、白底 12dp 圆角、内 padding 1dp；左右等分；图标 36dp、标题 14sp #aaa、值 16sp medium #222、箭头 21dp | `view_weather_life_tip.xml` |
| 提示渐变 | 左：白→`#EFF5FE`；右：白→`#FFF8F0`；中间 `ic_weather_remind_bg_mid` 30dp | 同上 |

### 1.3 24 小时（`view_weather_hour.xml` + `Today24HourView`）

| 项 | 值 |
|---|---|
| 卡片 | 左右 10dp、白底 12dp 圆角、上 12dp |
| 标题 | 18sp 粗 #222，高 25dp、左 12dp |
| 图表 | 高 195dp、列宽 26dp、总宽 24×26dp+30dp |
| 温度曲线 | 顶 50dp、底 79dp；线 2dp `#44CBFF`；面积 `#CCF1FF`→透明 |
| AQI 条 | y=129..141dp，圆角 3dp，当前列 100%、其余 40% alpha |
| 风力条 | y=141..158dp，圆角 3dp `#ECECEC`，连续同值合并，12sp 粗 |
| 点位/图标 | `weather_icon_point_blue1` 20dp；天气图标 20dp、y=85..105dp，同天气+同昼夜合并居中 |
| 时间轴 | 每 2 小时一个 14sp `#222`，基线约 185dp |
| 当前气泡 | `#44CBFF`、高 25dp、圆角 12dp、白字 14sp「H点 T°天气」 |

> **R41 更正**：风力条实为 **y=149..166dp**（源码 `mHeight-bottomText-mWindHeight`；
> 可视区再减 15dp 上移 = 134..151dp），上一版 141..158 记错。24h 图表还整体上移 15dp、
> 可视高 171dp，且气泡跟随横向滚动、空气/风力条与时间轴联动——完整实现与像素证据见
> [18-天气24小时时间轴还原-R41](18-天气24小时时间轴还原-R41.md)。

### 1.4 15 日（`weather_temperature.xml` + `weather_trend_view_item_up.xml`）

| 项 | 值 |
|---|---|
| 列宽 | `(屏宽 - 5dp) / 6` = 59.17dp = **207px**；左右再各 5dp padding |
| 列中心 | 156 + 207·n（官方实测 156/363/570/777/984/1181） |
| 每列 | 日期名 14sp #222 / 农历或节日 12sp #777 / 公历 13sp #777 / 白天图标 30dp / 白天现象 14sp 粗 |
| 曲线区 | 高 185dp（`TemperatureView4Detail`：start_y 10dp、7 条水平线、单位 = span/4） |
| 曲线 | 高温 `#44CBFF`、低温 `#FF5454`，2dp；点 `blue1`/`red2` 20dp；温度数字 16sp 粗 #333 |
| 夜间 | 现象 14sp 粗 / 图标 30dp / 风向 12sp / 风力 12sp |
| 列高 | 431dp（官方 1509px） |

### 1.5 40 日 / 高级功能 / 生活服务 / 日出日落 / 页脚

| 区块 | 关键参数 |
|---|---|
| 40 日 | 卡片左右 10dp、白底 12dp 圆角；标题 18sp 粗；两图 90dp 高、圆角 8dp，底色 `#FDF7EC` / `#E8F2FF`；图右/左 16dp 渐变边；温度/降水标题 12sp #777、值 16sp 粗 #222；按钮 49dp、圆角 10dp、`#E0433A`、16sp 粗白 |
| 高级功能 | 标题 18sp 粗；右侧「会员专享」14sp 粗 `#BA772D` + `weather_typhoon_vip_icon`；封面 316:228、圆角 8dp；下方 16sp 粗标题 + 14sp #aaa 副标题 |
| 生活服务 | 标题 18sp 粗 + 「更多指数」14sp #aaa；4 列，单元格 95dp；图标 36dp、值 14sp #444、名称 12sp #aaa；高 4dp 左右 padding |
| 日出日落 | 标题 18sp 粗；图标 29dp、标签 12sp #777、值 15sp medium #444、行距 25dp；弧高 125dp（`CalendarSunView/MoonView`：半径 0.43w、100° 虚线弧、`#E9B83C`/`#28165F`、填充 `#FFFAEE`/`#F8F6FF`、20dp 日月图标） |
| 页脚 | 12sp `#D4D4D4` 居中，上下 15/25dp，minHeight 57dp，底色 `#F1F1F1` |

---

## 2. 实现

| 文件 | 作用 |
|---|---|
| `android/app/src/main/java/app/wannianli/ui/weather/WeatherScreen.kt` | 页面骨架、顶栏、hero、今明卡、雨卡、生活提示、弹窗、错误/加载态 |
| `.../WeatherCards.kt` | 24h 自绘图表、15d 自绘曲线+列、40d、高级功能、生活服务宫格、日出日落月相、页脚 |
| `.../WeatherArt.kt` | 和风 icon code → 原版 `new_weather_*` 映射、插画选择、AQI 色、生活指数图标 |
| `android/app/src/main/res/drawable-*` | 本轮导入的原版资源（见 §3） |
| `android/app/src/main/res/font/avenir_weather.ttf` | 原版 `Avenir-Medium-woff-7.ttf` |
| `tools/weather_capture.py` | 真机/模拟器抓取 + 稳定性校验（截图前后各 dump 一次） |

交互：
- 城市标题 → 城市管理弹窗（搜索 / 已添加 / 定位）；
- 分享 → 文本分享；
- 雨卡 → 分钟级降水弹窗（取未来 4 小时）；
- 穿衣/雨具、生活服务单元格 → 指数详情弹窗；
- 40 日「开启提醒」/ 高级功能 → 官方同款会员提示（未接支付）；
- 下拉刷新（`PullToRefreshBox`）。

---

## 3. 资源清单（全部来自原版）

| 类别 | 文件 | 来源 |
|---|---|---|
| 天气图标 | `new_weather_*` 20 个 | `apktool_out/res/drawable-xxhdpi` |
| 插画 | `weather_bg_{sunny,cloudy,overcast,dust,haze}_{day,night}.png` | 原版接口 `observe.day/night.bgPic`（1125×1686） |
| 兜底插画 | `default_weather_bg.webp` | `res/drawable-xxhdpi` |
| 生活指数 | `zs_ic_*` 9 个 + `zs_{road,date,sport,cycling,fishing,uv,drying,mood,comfort,travel,carwash,morning,cold,allergy,pollution,heat,dress,raingear}.png` | `res/drawable-xxhdpi` + 官方接口 `ext.icon` |
| 顶栏/提示 | `weather_icon_tianjia`、`ic_home_weather_share`、`icon_weather_life_more`、`ic_weather_remind_bg_mid` | 同上 |
| 曲线点位 | `weather_icon_point_{blue1,blue2,red1,red2}` | 同上 |
| 40 日 | `weather_img_tem`、`weather_img_umb`、`weather_trend_temp_edge`、`weather_trend_rain_edge` | 同上 |
| 高级功能 | `home_img_tyhphoon`、`home_img_weekly_weather`、`weather_typhoon_vip_icon` | 同上 |
| 日出日落 | `home_icon_{richu,riluo,zouchang,yuechu,yueluo,yuexiang}`、`home_icon_riluo_img`、`home_icon_moon_calendar` | 同上 |
| 渐变/角标 | `weather_img_zhezhao`、`aqi_bg_new_*`（Compose 色值）、`icon_home_card_more_gray` | 同上 |
| 字体 | `avenir_weather.ttf` | `apktool_out/assets/Avenir-Medium-woff-7.ttf` |

> 资源授权：仅用于本项目的原版还原对照，未外发。

---

## 4. 验证（2026-11-28，1260×2800 / 560dpi）

### 4.1 结构测量（真机官方 vs 本机；本机内容区因模拟器状态栏多 21px，已对齐）

| 元素 | 官方 y | 本机 y（−21） | 差 |
|---|---|---|---|
| 大字温度 | 308..665 | 308..666 | +1px |
| 天气现象 | 595 | 595 | 0 |
| 风力/湿度 | 706 | 707 | +1px |
| 雨卡 | 1506..1653 | ~1505..1652 | −1px |
| 今明卡文字 | 1716 | 1715 | −1px |
| 生活提示文字 | 2028 | 2026 | −2px |
| 24h 标题 | 2304 | 2303 | −1px |
| 24h 最高/最低标签 | 2403 | 2424−21=2403 | 0 |
| 15d 列中心 | 156/363/570/777/984/1181 | 修正后 156+207n | 0 |
| 40d 面板标题 | 1858−1539=319 | 1591−1268=323 | +4px |
| 40d 面板数值 | 1929−1539=390 | 1663−1268=395 | +5px |
| 24h→15d 标题间距 | 公式 864+35=899 | 1544−643=901 | +2px |
| 15d→40d 标题间距 | 公式 1722+35=1757 | 2314−556=1758 | +1px |
| 15d 列中心（终版） | 156+207n | 157+207n | +1px（取整） |
| 日出→月出标签间距 | 222 | 224 | +2px |
| 人物区域渲染 | — | 与加人物前同区域像素变化 17.5%、stddev 26.0→33.3 | 已渲染 |

### 4.2 颜色/资源

- 主红 `#D03D3D`：顶栏滚动后实测 `(208,61,61)`；
- 页面底 `#F1F1F1`、卡片白 `#FFFFFF`、分割 `#F4F4F4`、页脚 `#D4D4D4`；
- AQI 分级 `#5FC67B / #F0D238 / #EC8E5D / #EE8585 / #EE5858 / #A352DC`；
- 天气图标/AQI 徽标/生活指数图标全部为原版位图（非 emoji）。

### 4.3 证据文件

| 文件 | 内容 |
|---|---|
| `android/screenshots/compare/R33/orig_weather_top.png` | 官方真机天气首屏 |
| `android/screenshots/compare/R33/dev_weather_top.png` | 本机首屏（同尺寸） |
| `android/screenshots/compare/R33/cmp_weather_top.png` | 官方/本机首屏并排 |
| `android/screenshots/compare/R33/cmp_weather_hero.png` | 首屏 hero 区 1x 并排（本机 +21px 对齐） |
| `android/screenshots/compare/R33/dev_weather_15d.png` | 本机 15 日（列宽 207px、列中心 157+207n） |
| `android/screenshots/compare/R33/dev_weather_40d.png` | 本机 40 日 + 高级功能 |
| `android/screenshots/compare/R33/dev_weather_sunmoon.png` | 本机生活服务 / 日出日落月相 / 页脚 |

---

## 5. 仍存差异（诚实记录）

| # | 差异 | 原因 / 处理 |
|---|---|---|
| 1 | 顶部人物用**静态立绘**而非 Spine 动画 | 原版是 libgdx Spine 骨骼动画（189 骨骼/386 槽位），Compose 无等价运行时；本轮改用原版 res 的 `ic_ai_chat_xl_big`（390×625 ink bbox）放到官方 380×656px 区域，位置/尺寸与静态帧一致，无待机呼吸动画 |
| 2 | 逐小时 AQI 条为单一颜色 | 和风 24h 无逐小时 AQI，用当前 AQI 近似 |
| 3 | 15 日列底部无 AQI 徽标 | 和风 15d 无逐日 AQI；官方无数据时该徽标也是 GONE |
| 4 | 今明卡只有「今天」有 AQI | 同上，明天无数据不伪造 |
| 5 | 40 日 → **30 日** | 和风免费套餐最长 30 天；标题随数据改为「未来30日天气」 |
| 6 | 生活服务宫格首项不是「限行尾号」 | 和风无尾号限行数据；按和风 16 项顺序展示，图标/版式同官方 |
| 7 | 页脚文案「天气信息来自和风天气」 | 数据源确实是和风，不冒充彩云 |
| 8 | 「开启提醒」「高级功能」只弹会员提示 | 未接会员支付与推送；官方非 VIP 同样是引导开通 |
| 9 | 15 日第一列是「今天」 | 官方 `forecast15[0]` 是昨天，和风无昨天数据；少一列历史不影响版式 |
| 10 | 暗色模式为近似配色 | 官方有独立深色皮肤；本轮卡片/文字跟随 App 深色，插画不变 |

---

## 6. 复现

```bash
# 构建
cd android && ./gradlew :app:assembleDebug

# 模拟器/真机抓图（自动校验前后都是本机天气页）
python tools/weather_capture.py --serial emulator-5554 --tag wt --scroll 4 --install
```

> 注意：如果同时有另一个会话占用同一台模拟器，抓图会被切页；脚本会在截图前后各 dump 一次，
> 两次都命中「24小时预报/15日预报」才落盘，否则重试。
