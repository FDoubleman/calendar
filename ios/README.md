# 万年历 iOS（SwiftUI）

按 Android 版（`../android/`）的功能与视觉复刻的 iOS 版本。核心历法与黄历引擎用 Swift 重写，
数据与 Android 版**同源同格式**，四页视觉按抖音/官方截图对齐。

- 工程：`WanNianLi.xcodeproj`（`project.rb` 用 `xcodeproj` gem 生成，可重复再生）
- 目标：iOS 17.0+ / Swift 5 语言模式 / Xcode 26.5
- Bundle ID：`app.wannianli.ios`
- 天气：和风天气（与 Android 同 key、同接口）

| 日历 | 黄历 | 天气 | 我的 |
|---|---|---|---|
| ![日历](screenshots/tab0.png) | ![黄历](screenshots/tab1.png) | ![天气](screenshots/tab2.png) | ![我的](screenshots/tab3.png) |

## 一、已完成

### 核心层（纯 Swift，XCTest 覆盖）
| 文件 | 对应 Android |
|---|---|
| `Core/SolarDate.swift` | `core/lunar/SolarDate.kt` |
| `Core/LunarTables.swift` | `LunarTables.kt`（脚本从同一份 JSON 生成） |
| `Core/LunarEngine.swift` | `LunarEngine.kt`（农历/节气/干支/月建/反向换算/月网格） |
| `Core/SeasonalPeriods.swift` | 数九 / 三伏 |
| `Core/AlmanacEngine.swift` | `AlmanacEngine.kt`（建除/值神/纳音/星宿/冲煞/彭祖/胎神/方位/时辰） |
| `Core/AlmanacRepository.swift` | `AlmanacRepository.kt`（解析 `almanac.tsv`） |
| `Core/FestivalRepository.swift` | 节日 / 调休 / 月格标签 / 节日详情 |
| `Core/WeatherClient.swift` | `QWeatherClient` + `WeatherRepository`（async/await 版） |

数据文件（`WanNianLi/Data/`）直接复用 Android 侧导出的 `almanac.tsv`、`festivals.tsv`、
`holidays.tsv`、`festival_details.json` —— 一套数据两端一致。

### 界面
- **日历**：自绘四 Tab（白底文字 + 选中红胶囊）、养生头图 / 年月选择 / **今** / ＋、**顶栏固定 + 其下整页纵向滚动**（顶栏红 `#D03D3D`；「今」选中今天时隐藏、点击归位今天并回顶部，docs/11 R23）
  （星期行与月历随内容上滑整块收起，对齐官方 `VerticalPagerView`；卡片区至少一屏高，月历可 100% 滚出）、
  横向翻月（LazyHStack + 分页滚动，1901–2100）、
  每格公历 + 农历/节日/节气/数九三伏、日期四态（今日实心红块 + 白字 / 今日未选中 50% 透明 / 选中非今日红描边 / 普通）、
  休班角标、书法摘要卡（干支 + 周次 + 宜忌）、三小卡（实时天气 / 查吉日 / 当前时辰）、实用工具宫格、时历养生卡、近期节日卡；
  小字优先级同官方：重要节日/节日（绿）> 节气（红）> 数九三伏（仅交九/交伏当天，二九写作冬二九）> 初一月名（红）> 农历日
  长节日名按官方短名表缩写（南京大屠杀…→公祭日、消费者权益日→消费者日），表外名称硬截断到 4 字（澳门回归纪念日→澳门回归）
  格子排版对齐官方：日号 Avenir-Medium **25pt/#000**、小字 **12pt/#000**，基线 33/47pt，行高 320pt/行数，高亮块 49×51pt，非本月同色 15% alpha，星期行 11pt/#333（docs/11 R21）
  月历格左右各 **2pt** 外边距（官方 `marginLeftAndRigh=2dp`）；星期行仍整宽 7 等分（docs/11 R22）
  翻月动效对齐官方（docs/11 R25）：**红框在翻页动画开始前就画好**（相邻月页预置 1 号 / 今天；点补位先选中再翻页、到站不跳变），
  翻月全程按官方 `MyFlowViewHorizontal` 公式做整页 alpha 渐变（`max(0.1, 1-|页偏移|)`，星期行/顶栏不动；`.scrollTransition(.interactive)`）
  摘要卡（书法农历 + 日程查询）日期切换 = 官方 ViewFlipper 式 **360ms 左右平移**（按新旧日期方向，旧卡滑出/新卡滑入，纯平移无淡入淡出）
- **新建**：右上「＋」进入 6 Tab 多类型新建（记事/日程/记账/生日/纪念日/记上班），前四类可保存
- **今日一览**：点选中日期进入，亭台头图 + 日历卡 + 书法农历/宜忌 + 今日天气 + 今日美好 + 分享今日
- **时历养生**：12 时辰表盘（APK 四层素材）+ 当前时辰宜忌 + 养生建议
- **黄历**：「黄历 好运」双标题、大字农历、干支、宜忌 chips（点词弹白话）、日程/问问、橙色收听条
  （**AVSpeechSynthesizer 真朗读**）、黄帝纪元 + 四宫格 + 罗盘（24 刻度 + 12 地支 + 五神方位）、
  胎神/建除/彭祖/吉凶神、十二时辰
- **天气**：和风实时（大温度 + 体感 + 风向风力湿度能见度）、预警、今明双卡、24h 横滑、15 日温度带、
  生活指数 4×4、空气质量、日出日落月相、城市搜索（GeoAPI）
- **我的**：红渐变头部、立即登录、VIP 金卡、数据卡、敲木鱼 Banner、常用工具 8 宫格、关于

## 二、构建与验证

```bash
cd ios
python3 scripts/import_apk_icons.py  # 从 APK 反编译资源重导图标（可选）
ruby project.rb                      # 重新生成工程（可选）
xcodebuild -project WanNianLi.xcodeproj -scheme WanNianLi \
  -sdk iphonesimulator -destination 'platform=iOS Simulator,name=iPhone 17 Pro' \
  -derivedDataPath build build

# 单元测试（CoreTests 9 个：8 个黄历黄金用例 + 数九/三伏交九首日制）+ UI 手势测试（日历整页滚动 2 个）
xcodebuild -project WanNianLi.xcodeproj -scheme WanNianLi \
  -sdk iphonesimulator -destination 'platform=iOS Simulator,name=iPhone 17 Pro' \
  -derivedDataPath build test

# 安装到模拟器并截图（-tab N 可直接落到指定 Tab，便于自动化截图）
xcrun simctl boot "iPhone 17 Pro"
xcrun simctl install booted build/Build/Products/Debug-iphonesimulator/WanNianLi.app
xcrun simctl launch booted app.wannianli.ios -tab 0
xcrun simctl io booted screenshot shot.png
```

测试结果：`CoreTests` 9/9、`LiveApiTests` 2/2、`CalendarScrollUITests` 2/2 全绿。
`CoreTests` 覆盖 2026-11-27 黄历全字段、2027-03-15、1900/2000/2024/2020 闰月/2033 闰冬月、
1901–2100 农历⇄公历往返、2025 三伏、2027 春节调休；`CalendarScrollUITests` 用真实手势验证
「月历随页上滑整块收起 / 下滑恢复 / 横向翻月仍可用」。

## 三、与 Android 版的功能对照

| 能力 | Android | iOS |
|---|---|---|
| 日历（翻月/标签/休班/摘要卡/三小卡/工具格） | ✅ | ✅ |
| 黄历（全字段 + 白话 + 收听 + 罗盘 + 时辰） | ✅ | ✅ |
| 天气（和风：实时/24h/15d/指数/AQI/月相/搜索） | ✅ | ✅ |
| 我的（未登录态完整版式） | ✅ | ✅ |
| 日期详情页 / 节日列表 / 节日详情 / 白话解读页 | ✅ | ✅ |
| 日期计算 / 吉日查询 / 罗盘页 | ✅ | ✅ |
| 深色模式 | ✅ | ✅ |
| 定位（CoreLocation + GeoAPI 反查） | ✅ | ✅ |
| 天气页版式（AQI 色带 / 风力条 / 15 日双折线 / 30 日趋势 / 指数配色） | ✅ | ✅ |
| 我的页细节（图标 / 数据卡 / Banner / 宫格） | ✅ | ✅ |
| 日程安排（本地 + 云同步） | ✅ | ✅ |
| 账号（手机号 + 密码注册登录） | ✅ | ✅ |
| 日程本地通知提醒 | ⬜ | ⬜ |
| 桌面小组件 | ⬜ | ⬜ |

## 四、二级页面（已补齐）

| 页面 | 文件 | 入口 |
|---|---|---|
| 日期详情 | `UI/DayDetailView.swift` | 日历摘要卡 / 吉日结果 |
| 十二时辰 | `UI/DayDetailView.swift`（`ShichenView`） | 日页「查看详情 ›」、黄历快捷入口 |
| 白话解读 | `UI/Tools/FestivalViews.swift`（`BaihuaView`） | 日页按钮、黄历快捷入口 |
| 节日 · 节气列表 | `UI/Tools/FestivalViews.swift` | 日历工具格、我的工具格 |
| 节日/节气详情 | `UI/Tools/FestivalViews.swift` | 节日列表、日页 chips |
| 日期计算 | `UI/Tools/DateCalcView.swift` | 日历/我的工具格 |
| 吉日查询 | `UI/Tools/DateCalcView.swift`（`AuspiciousView`） | 日历「查吉日」、我的工具格 |
| 罗盘 | `UI/Tools/CompassRoseView.swift`（CoreLocation 磁力计） | 日历工具格、我的「罗盘」、黄历快捷入口 |

深色模式：`AppColor` 全部改为 `UIColor` 动态色，跟随系统外观（截图见 `screenshots/dark_calendar.png`）。

调试启动参数（自动化截图用）：

```bash
xcrun simctl launch booted app.wannianli.ios -tab 1 -route baihua
xcrun simctl launch booted app.wannianli.ios -tab 0 -month 2027-01      # 直接落到指定年月
xcrun simctl launch booted app.wannianli.ios -tab 0 -select 2026-11-20  # 预选某天（截"今日未选中"状态）
xcrun simctl launch booted app.wannianli.ios -tab 0 -scroll cards       # 把卡片区滚到顶（月历整块收起）
```

## 五、已与 Android 对齐的细节（第 3 轮）

- **底部 Tab 栏顶线**：1 物理像素 `#E6E6E6`（官方 `layout_main_tab.xml` 的 `tab_line_view`，`1px` + `@color/color_e6e6e6`），深色模式 `#2C2C2C`
- 24h 卡下方：**AQI 色带**（按等级配色）+ **逐时风力条**（用每小时 windScale 归一化）
- 15 日预报：**横向双折线图**（高温 `#44CBFF` / 低温 `#FF5454`），温度数字用 `Canvas` 的 `context.draw(Text…)` 随曲线绘制
- **未来 30 日**趋势卡：升温/降温/降水天数 + 30 日温度区间条（和风免费套餐最长 30 天）
- 生活指数：彩色圆底 + 名称/值两行，16 项各自配色
- 我的页：顶部图标 21pt 无圆底、数据卡 24/13pt、Banner 100pt、宫格渐变圆角方块
- 顶栏：定位（CoreLocation → GeoAPI `lon,lat` 反查）+ 分享（系统分享面板）

## 六、剩余

- 桌面小组件（两端都未做，非核心）
- iOS 模拟器无 GPS，「定位」只能验证到权限流程与失败提示；真机可用

## 七、图标：直接使用反编译 APK 原图

> 以前 iOS 用 emoji / SF Symbols / 文字字形（▾、＋、›）临摹图标，尺寸散落在各个视图里，
> 导致「日历页标题的下拉按钮」等位置与官方不一致。现在统一改为 APK 原图。

### 1. 资源管线

```bash
python3 scripts/import_apk_icons.py   # jadx_out/resources/res/drawable-xxhdpi → Assets.xcassets
ruby project.rb                       # 工程已自动引用 Assets.xcassets
```

- 源：`../jadx_out/resources/res/drawable-xxhdpi/`（xxhdpi = 3x）
- 目标：`WanNianLi/Assets.xcassets/<原名>.imageset`，`Contents.json` 标为 **3x**
- 效果：`UIImage` 的 `pointSize` 自动等于设计稿 dp（px ÷ 3），**代码不再手写图标 size**
- 当前导入 53 个：顶栏、我的宫格、天气、黄历、列表箭头等

### 2. 代码约定

| 类型 | 用途 |
|---|---|
| `ApkIcon` | 图标名 + 官方 dp 尺寸 + 无障碍标签，一处定义 |
| `ApkIconView` | 从 Assets 原样渲染（默认按 `ApkIcon.size`） |
| `WeatherAsset.icon(code:night:)` | 和风天气码 → `icon_weather_calendar_*`（20dp） |

关键尺寸（均取自反编译布局 / 资源）：

| 位置 | 资源 | 尺寸 |
|---|---|---|
| 日历顶栏下拉 | `ic_home_calendar_more` | 14dp 位图；按官方 iOS 观感渲染 **20pt**（`CalendarScreen.monthDropDiameter`） |
| 日历顶栏「今」/「＋」 | `icon_home_jin` / `icon_home_notehub` | 30dp |
| 顶栏标题 | — | 18sp，栏高 46dp |
| 我的搜索/消息/设置 | `mine_icon_*` / `ic_mine_team_msg` | 30dp |
| 常用工具宫格 | `tool_*` / `tools_*` | 48dp |
| 天气图标 | `icon_weather_calendar_*` | 20dp |
| 列表行箭头 | `arrow_gray` | 13dp |
| 黄历宜/忌 | `huangli_img_yi` / `huangli_img_ji` | 24dp |

> 还没有本地原图的：底部 Tab 图标（官方当前为纯文字 + 红胶囊，需自绘 TabBar）、
> 生活指数 16 项（官方从服务端下发素材包）。详见 `../docs/11-UI走查与优化.md` R10。
