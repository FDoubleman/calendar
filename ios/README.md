# 万年历 iOS（SwiftUI）

按 Android 版（`../android/`，v0.8.46）的**全部已实现功能**复刻的 iOS 版本。核心历法与黄历引擎用 Swift 重写，
数据与 Android 版同源同格式；页面结构、入口与交互按 Android 源码逐项对齐，视觉复用反编译 APK 原图。

- 工程：`WanNianLi.xcodeproj`（`project.rb` 用 `xcodeproj` gem 生成，可重复再生）
- 目标：iOS 17.0+ / Swift 5 语言模式 / Xcode 26.5
- Bundle ID：`app.wannianli.ios`；版本 **1.1.0 (2)**
- 天气：24h = 原版接口 `hourfc[]`（`v2-zhwnlapi.etouch.cn`，与原版同源）+ 彩云/和风兜底；
  15 日/逐日/实时主数据 = 和风 + 彩云（与 Android 同 key、同接口机制）
- 本轮对齐记录：[docs/40-日历摘要卡与三小卡对齐-R62](../docs/40-日历摘要卡与三小卡对齐-R62.md)
- 上一轮：[docs/39-天气日出日落月相数据源与跨日修复-R61](../docs/39-天气日出日落月相数据源与跨日修复-R61.md)
- 再上一轮：[docs/38-天气24h数据源对齐-R60](../docs/38-天气24h数据源对齐-R60.md)
- 再上一轮：[docs/37-天气24h时间轴风力轴与折线收尾-R59](../docs/37-天气24h时间轴风力轴与折线收尾-R59.md)
- 再上一轮：[docs/36-天气日出日落月相像素复刻-R58](../docs/36-天气日出日落月相像素复刻-R58.md)
- 再上一轮：[docs/35-天气15日预报像素复刻-R57](../docs/35-天气15日预报像素复刻-R57.md)
- 再上一轮：[docs/33-天气24h像素复刻-R56](../docs/33-天气24h像素复刻-R56.md)
- 再上一轮：[docs/31-iOS深色侧滑与像素对齐-R55](../docs/31-iOS深色侧滑与像素对齐-R55.md)
- 再上一轮：[docs/30-iOS七项反馈修正-R54](../docs/30-iOS七项反馈修正-R54.md)

| 日历 | 黄历 | 天气 | 我的 |
|---|---|---|---|
| ![日历](screenshots/tab0.png) | ![黄历](screenshots/tab1.png) | ![天气](screenshots/tab2.png) | ![我的](screenshots/tab3.png) |

## 一、已完成

### 外壳
- **底部 4 槽**：日历 / 黄历 / 天气 / 我的；60pt = 10pt 透明 + 1 物理像素 `#E6E6E6` 线 + 50pt 白底；
  选中 53×30 红胶囊 + 官方 `tab_button_*` 位图。
- **语音播报**：天气页右上气泡按钮用 `AVSpeechSynthesizer` 朗读当前天气。
- **返回按钮统一**：所有二级页使用 APK `icon_back.png`（30pt），见 `UI/Theme.swift` 的 `BackButton`。
- **侧滑返回**：`AppRoute.appDestinations()` 统一挂 `enableSwipeBack()`，用透明 `UIViewControllerRepresentable`
  恢复被 `navigationBarBackButtonHidden(true)` 关掉的 `interactivePopGestureRecognizer`；根页不响应。
- **四栈路由**（`AppRouter`）：每个 Tab 独立 `NavigationPath`，二级页返回后保持 Tab 状态；
  当前栈非空时自动隐藏底栏（与 Android 一致）。
- **跨 Tab 共享日期**（`AppSelection`）：日历选中 11/26 后切黄历，黄历即显示 11/26；黄历翻日也会同步回日历。
- **主题三态**：跟随系统 / 浅色 / 深色，设置页切换后立即生效并持久化（`UserDefaults`）。
- 红顶栏沉浸式；底部安全区沿用 iOS 系统手势区。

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
| `Core/FortuneEngine.swift` | 「好运」页心情指数（FNV-1a 锚点与 Android 同分） |
| `Core/WeatherClient.swift` | `QWeatherClient`（和风兜底 + 逐小时空气 + 经纬度缓存） |
| `Core/CaiyunClient.swift` | `CaiyunClient`（彩云 v2.6：实时 + 24h + 逐小时 AQI，主数据源） |
| `Core/EtouchWeatherClient.swift` | `EtouchWeatherClient`（逐日 AQI / 生活提示 / 生活服务 / 限行 / 40 日汇总） |
| `Core/WeatherRepository.swift` | `WeatherRepository`（彩云优先 + 和风兜底 + 10 分钟 TTL + 昨天/生活指数/趋势合并） |
| `Core/WeatherStore.swift` | `WeatherStore`（快照落盘，冷启动/断网先渲染） |
| `Core/WeatherModels.swift` | 生活指数、异常天气 Builder、40 日趋势、天气工厂 |
| `Core/WeatherCityStore.swift` | 多城市（≤6）持久化 |
| `Core/SettingsStore.swift` | `data/SettingsStore.kt`（主题 / 提醒总开关） |
| `Core/NotificationScheduler.swift` | `notify/ReminderScheduler.kt`（UNCalendarNotification） |
| `Core/AppSelection.swift` | 根容器跨 Tab `date` |
| `Core/AppRouter.swift` | 根容器 `route` / `tab` |
| `Core/TabAudio.swift` | `ui/TabAudio.kt`（TTS 播放/暂停） |
| `Core/SearchEngine.swift` | `ui/search/SearchScreen.kt` 匹配逻辑 |
| `Core/ChooseDayEngine.swift` | `ui/tools/ChooseDayScreen.kt` 查询/校验 |
| `Core/AccountClient.swift` | `ApiClient` + `AuthStore` |
| `Core/ScheduleStore.swift` | `ScheduleRepository`（本地 JSON + 云同步 + 提醒排程） |

数据文件（`WanNianLi/Data/`）直接复用 Android 侧导出的 `almanac.tsv`、`festivals.tsv`、
`holidays.tsv`、`festival_details.json` —— 一套数据两端一致。

### 四页
- **日历**：自绘四页同款结构；月历 320pt 固定区高、5/6 行自适应、补位日期、左右翻月、整页上滑收起月历；
  日期四态、休班角标、书法摘要卡（360ms 平移切换；R62 起为原版结构：大字 29pt + 「·节日」列表/干支
  + 周次宜忌行 + 右上纹理，无广告位）、三小卡（R62：与摘要卡同处通栏白底，天气 186.2pt / 查吉日·时辰
  各 92.9pt，`new_weather_*` 图标、毛笔字时辰）、时历养生卡、实用工具、
  节日节气模块（R56：382×350pt 白卡 = 129pt 雪景头图 + 书法节气字/播放键/提醒胶囊/倒计时角标 +
  双节日行 + 查看更多 + 三入口，详见 [docs/33](../docs/34-iOS节日节气模块-R56.md)）、
  历史上的今天（原版 12/01 截图文案，整卡进「更多」页）。
- **黄历**：「黄历 | 好运」双页；日期行选择器 + 今；大字农历翻日；宜忌 chips（点词弹白话）；
  收听条（TTS 真朗读）；黄帝纪元/四宫格/罗盘方位/胎神/彭祖/建除/吉凶神/十二时辰；
  查看白话文、每日黄历指南；好运页心情指数 + 幸运指引 + 快速咨询。
- **天气**：固定插画 + 右侧人物 + 语音气泡；多城市 chips + 城市搜索/定位/删除；预警胶囊→异常天气详情；
  降水卡/分钟级降水；穿衣/雨具生活提示 + 弹窗；今明卡；24h 卡（R56 像素复刻 + R59 修正：
  横向滑动时间轴，首列锚定当前小时（和风 24h 从下一整点起时用实时补首列）；气泡随时轴移动并贴边翻转，
  行程 (n-1)·列宽、端态落在最后一列；空气/风力双轴与左侧标签逐像素对齐，风力只按 `wp` 相邻去重；
  曲线/面积补原版末尾复制列，滑到最右不再缺阴影；R60 起 24h 数据直接用原版 `hourfc[]`，
  竖轴 max/min、逐小时天气/图标/风力/AQI 与原版逐条一致）；
  15 日卡（R57 像素复刻：6 等分列 / 11 行 / 16 天横向滑动 / 双温曲线 Canvas / 今天渐变 / 昨天灰化 /
  AQI / 原版 `new_weather_*` 图标 / 点击任意一天弹详情）；40 日趋势 + 高级功能（会员提示）；
  生活服务 16 宫格 + 指数弹窗；日出日落月相（R58 像素复刻：标题 + 2×3 单元 +
  日/月 180° 虚线进度弧 + 8.6pt 进度点，逻辑按 APK `CalendarSunView`/`CalendarMoonView` 复刻：区间内部分填充+点、区间外整弧填满，月升落「昨/今/明」flag 显示 `-1天/+1天`；月升月落/月相改用原版 `moon_phases` 数据）；
  空气质量；来源页脚；下拉刷新、失败保留旧数据 + 重试条、空态页。
- **我的**：搜索 / 消息（角标）/ 设置入口；未登录 + 登录态头像/手机号；VIP 卡；数据卡；敲木鱼 Banner；
  常用工具 8 宫格（含日程安排）；登录/退出、设置、罗盘、关于。

### 设置 / 搜索 / 提醒 / 择吉
- **设置**：10 行分组列表 + 系统设置子页（皮肤、应用图标、桌面插件、通知栏、日历、提醒、天气、检查更新、
  清除缓存、隐私）；提醒设置弹窗含开关、10 秒测试提醒、权限状态与跳系统设置。
- **搜索**：日程 / 节日 / 节气 / 日期（`2026-12-01`、`12-01`、`12月1日`）；日期结果置顶，自动聚焦键盘。
- **提醒**：日程保存/编辑/删除与启动时幂等重建；全天日程 09:00、定时日程到点触发；
  通知中心前台的横幅/声音/列表展示由 `UNUserNotificationCenterDelegate` 处理。
- **消息中心**：我的消息/评论点赞双 Tab；列出设置了提醒的日程及「将于 MM-dd HH:mm / 已过期」；空态可跳日程。
- **节日与节气**：三 Tab（公众节日 / 节气 / 节假日），数据与 Android `PublicFestivalRepository` 同源
  （`public_festivals.tsv` 151 条 + `national_holidays.tsv` 2027 法定节假日）。
- **日期计算**：三 Tab（日期间隔 / 日期计算 / 阴阳转换），间隔文案逐字照搬 Android `a.p()`。
- **查吉日**：`QueryYiJiActivity` 同构的宜/忌双 Tab + 热门/婚姻/生活/工商/建筑/祭祀 6 组事项；
  点格子进入**择吉结果三级页**：开始/结束日期（默认 3 个月、上限 180 天）、只看周末、词条解释、
  命中天数、结果卡（分享/跳黄历/加日程）。

### 二级页面
日页（今日一览）、十二时辰、白话解读、节日·节气列表/详情、日期计算、罗盘、时历养生、
日程列表/编辑/新建、多类型新建、登录/注册、设置、搜索、消息中心、择吉三级页、异常天气详情。

## 二、构建与验证

```bash
cd ios
python3 scripts/import_apk_icons.py  # 从 APK 反编译资源重导图标（可选，当前 126 个）
ruby project.rb                      # 重新生成工程（新增文件后必须执行）
xcodebuild -project WanNianLi.xcodeproj -scheme WanNianLi \
  -sdk iphonesimulator -destination 'platform=iOS Simulator,name=iPhone 17 Pro' \
  -derivedDataPath build build

# 全量测试（单测 + UI）
xcodebuild -project WanNianLi.xcodeproj -scheme WanNianLi \
  -sdk iphonesimulator -destination 'platform=iOS Simulator,name=iPhone 17 Pro' \
  -derivedDataPath build test

# 安装到模拟器并截图（-tab N 直接落到指定 Tab）
xcrun simctl boot "iPhone 17 Pro"
xcrun simctl install booted build/Build/Products/Debug-iphonesimulator/WanNianLi.app
xcrun simctl launch booted app.wannianli.ios -tab 2
xcrun simctl io booted screenshot shot.png
```

### 安装到真机

见 [INSTALL.md](INSTALL.md)。已验证 iPhone 17 / iOS 27.2.1（Xcode 26.5，USB）：

```bash
TEAM_ID=<你的 Team ID> ./scripts/install_device.sh
```

首次启动需在手机「设置 → 通用 → VPN 与设备管理」信任开发者 App；免费 Personal Team 签名 7 天有效。

测试结果（2026-11-30）：

| 套件 | 结果 |
|---|---|
| CoreTests | 9/9 |
| FeatureParityTests（本轮新增） | 12/12 |
| FortuneEngineTests | 5/5 |
| LiveApiTests（真服务端） | 2/2 |
| **单测合计** | **28/28** |
| AlmanacShotsUITests / CalendarScrollUITests / TodayButtonUITests | 1+2+2 |
| FeatureParityUITests（本轮新增） | 7/7 |
| **UI 合计** | **12/12** |

新增用例覆盖：搜索日期/节日/节气/日程、择吉 180 天与周末过滤、提醒触发时刻/过期/文案、
逐日 AQI、异常天气 Builder、40 日趋势、生活提示/生活服务、城市全名、TTS 文案；
UI 覆盖天气下半屏、设置+深色、提醒设置、消息中心、搜索、择吉+加日程、
多城市+15 日单日详情+生活指数弹窗+语音播报、日历↔黄历共享日期。

本轮截图：`screenshots/feature_*.png`（设置/搜索/消息/择吉/节日三 Tab/日期计算三页/天气各卡/异常天气/共享日期）。

> 性能：月网格每页只计算一次网格与行高，黄历详情带缓存，点日期从 5.6s 降到 1s 内
> （`testCalendarTapUpdatesSummary` 回归）。详见 [docs/29](../docs/29-按Android工程修正iOS-R53.md)。

## 三、与 Android 版的功能对照

| 能力 | Android | iOS |
|---|---|---|
| 5 槽底栏 + 中间「听日历」TTS | ✅ | ✅ |
| 跨 Tab 共享日期 / 四栈路由 | ✅ | ✅ |
| 主题三态 + 持久化 | ✅ | ✅ |
| 日历（翻月/标签/休班/摘要卡/三小卡/工具格/养生/节日） | ✅ | ✅ |
| 黄历（全字段 + 白话 + 收听 + 罗盘 + 时辰 + 好运） | ✅ | ✅ |
| 天气（和风：实时/24h/15d/40d/指数/AQI/月相/搜索/多城市/预警/降水/生活提示/单日详情） | ✅ | ✅ |
| 我的（未登录/登录态、搜索/消息/设置、工具格、关于） | ✅ | ✅ |
| 设置 / 系统设置 / 提醒设置 | ✅ | ✅ |
| 全局搜索 | ✅ | ✅ |
| 日程 CRUD + 云同步 + 本地通知提醒 + 提醒中心 | ✅ | ✅ |
| 查吉日 6 组 + 择吉三级页 | ✅ | ✅ |
| 异常天气详情页 | ✅ | ✅ |
| 日期详情/节日列表/节日详情/白话/日期计算/吉日/罗盘 | ✅ | ✅ |
| 定位（CoreLocation + GeoAPI 反查） | ✅ | ✅ |
| 深色模式（跟随系统 + 手动三态） | ✅ | ✅ |
| 日程本地通知提醒 | ✅ | ✅ |
| 桌面小组件 | ⬜ | ⬜ |

## 四、调试启动参数

```bash
xcrun simctl launch booted app.wannianli.ios -tab 1 -route baihua
xcrun simctl launch booted app.wannianli.ios -tab 0 -month 2027-01      # 直接落到指定年月
xcrun simctl launch booted app.wannianli.ios -tab 0 -select 2026-11-20  # 预选某天
xcrun simctl launch booted app.wannianli.ios -tab 0 -scroll cards       # 卡片区滚到顶
xcrun simctl launch booted app.wannianli.ios -tab 3 -route settings     # 设置页
xcrun simctl launch booted app.wannianli.ios -tab 3 -route search       # 搜索页
xcrun simctl launch booted app.wannianli.ios -tab 3 -route reminders    # 消息中心
xcrun simctl launch booted app.wannianli.ios -tab 0 -route chooseDay    # 择吉结果（宜嫁娶）
xcrun simctl launch booted app.wannianli.ios -tab 2 -route anomaly      # 异常天气样例
xcrun simctl launch booted app.wannianli.ios -tab 2 -focusHourly       # 24h 卡居中（整卡截图）
xcrun simctl launch booted app.wannianli.ios -tab 2 -focusHourly -hourlyEnd  # 24h 卡居中并滑到最右
xcrun simctl launch booted app.wannianli.ios -tab 2 -focus15           # 15 日卡居中（整卡截图）
```

## 五、图标与资源：直接使用反编译 APK 原图

```bash
python3 scripts/import_apk_icons.py   # 146 个图集（含 15 日卡 new_weather_*）
ruby project.rb
```

- 源目录（按优先级）：`android/app/src/main/res/drawable-xxhdpi`、`drawable-nodpi`、
  `jadx_out/resources/res/drawable-xxhdpi`、`drawable-nodpi`。
- xxhdpi（3x）图集让 `UIImage` 的 pointSize 自动等于设计稿 dp；插画/人物按显式 frame 渲染。
- 本轮新增：5 槽底栏 label 位图、`tab_audio_cover`、暂停/播放、天气插画 10 张、右侧人物、
  语音气泡/声音、白色预警图标 8 张、生活指数 `zs_*` 19 张、择吉组头/金框、返回/复选/加日程、
  日月四图标、40 日温度/降水图标、台风/周报配图、空态图。

代码约定：`ApkIcon`（名称 + 官方 dp + 无障碍标签）、`ApkIconView`（原样渲染）、
`WeatherAsset.icon(code:night:)`（和风天气码 → `icon_weather_calendar_*`，20dp）。

## 六、已知差异

完整清单见 [docs/28 §5](../docs/28-iOS全功能对齐-R52.md)：

- iOS 天气统一用和风，Android 实时/24h 优先彩云 → 同刻数值可能不同；
- 逐日 AQI 仅前 5 天；24h 逐小时 AQI 走和风 Air Quality v1（彩云可用时优先彩云）；
- 生活服务来自和风 indices，无「限行 / 更多指数」；
- 40 日趋势由 30 日预报推导；
- 未做 iOS 像素级 MAE 对照；状态栏图标在红/蓝页仍为系统深色；底栏保留系统 Home Indicator 区；
- 通知需用户授权；TTS 依赖系统中文语音包；
- 两端均未做桌面小组件；好运页为本地确定性生成而非官方服务端市集。
