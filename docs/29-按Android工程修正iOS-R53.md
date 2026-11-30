# 29 · 按 Android 工程修正 iOS（R53）

> 反馈：**iOS 不应按原版 APK 复刻，而应参考 `android/` 工程当前已实现的功能**；
> 另外**点日历日期有明显卡顿**。
>
> 本轮以 Android 代码（`android/app/**`、`android/core/**`）为唯一规范，逐页对齐功能与结构，
> 并修掉点日期卡顿。iOS `v1.1.0`，模拟器 iPhone 17 Pro / iOS 26.5。

---

## 一、卡顿：根因与修复

### 1.1 现象

模拟器实测：点日历某天 → 摘要卡更新耗时 **5.6s**（真机同量级）。

### 1.2 根因

`MonthGridView.body` 里重复访问计算属性：

```swift
ForEach(Array(rows.enumerated()) …) { … }   // rows 是计算属性 → 每行重算整月网格
compact: rows.count >= 6                     // 再算一次
.frame(height: rowHeight)                    // rowHeight 又依赖 rows.count
```

`rows` → `cells` → `LunarEngine.monthGrid(...)` 会为 42 格逐格算农历/节气/节日；
一页在每次重建时被调用 **40+ 次**，而选中日期变化会让当前页 + 相邻两页一起重建。

### 1.3 修复

| 位置 | 改动 |
|---|---|
| `MonthGridView.body` | 每页只算一次 `cells` / `rows` / `rowHeight` / `compact` |
| `AlmanacRepository` | 新增详情缓存（容量 512，超出清空），`detailOf` 不再重复构建 12 时辰 |
| `CalendarScreen` | 去掉临时埋点，保持选中日期写入顺序（先方向、再日期、再全局） |

### 1.4 验证

- 新增 UI 回归 `testCalendarTapUpdatesSummary`：点 11/26 → 摘要卡「十月十八」在 5s 内出现（修复前 5.6s 超时，修复后 <1s）。
- XCTest 全量：单测 28/28、UI 15/15。

---

## 二、按 Android 工程逐页修正

### 2.1 节日与节气：单列表 → 三 Tab（Android `FestivalListScreen`）

| Android | iOS 修正 |
|---|---|
| 48dp 红导航「节日与节气」+ 返回 | `AndroidNavBar` 同规格 |
| 40dp 三 Tab：公众节日 / 节气 / 节假日，选中 18sp、未选 16sp、红色 15×2 下划线 | 同 |
| 公众节日 = 系统大节 + 清明 + 官方 151 条公众节日（`public_festivals.tsv`），12 个月滚动窗口、按年分组 | 新增 `PublicFestivalRepository.swift` + 数据文件，逻辑逐条照搬 |
| 节气：3 列宫格 90dp、名称 18sp、日期 11sp、高亮首个未来节气 | 同 |
| 节假日：2027 法定节假日（`national_holidays.tsv`），日期块 9/14sp、假期/共 N 天/调休 | 同 |

### 2.2 日期计算：单页三模式 → 三 Tab 三页（Android `DateCalcScreen`）

| Android | iOS 修正 |
|---|---|
| 46dp 红导航 + 30dp 三段 Tab（选中实心、未选描边、外角 4dp） | 同 |
| A 日期间隔：两个日期 + 查询 → 间隔文案 | 新增 `dateIntervalText`，逐字照搬 `a.p()`（含 1 周年特例、2/29 平年滚 3/1） |
| B 日期计算：起始日 + 天数 + 向前/向后 + 查询 → 结果卡（日期/干支生肖/农历/宜忌/新建） | 同，含 1901–2100 越界提示 |
| C 阴阳转换：日期 + 公历转农历/农历转公历 + 查询 → 星期 + 结果 + 新建 | 同 |
| 单选位图 `icon_box` / `icon_box_filled` | 导入原图 |

### 2.3 天气：按 `WeatherTopBar` + `HeroSection` 重排

| Android | iOS 修正 |
|---|---|
| 顶栏：`weather_icon_tianjia` 14dp + 城市名 15sp bold；多城市为 **6pt/4pt 指示点**（不是 chips）；右侧分享 | 同 |
| hero 大温度 75sp Avenir（x22,y0）、天气 20sp + AQI 标签（y80）、风向风力/湿度 14sp（y112）、预警胶囊（y140） | 同 |
| 插画 478.3pt、人物/语音固定层 | 同 |
| 降水卡（y318.3）、今明卡 74dp（y370.3）、生活提示 70dp（y454.3）**绝对定位在 hero 内** | 同（此前是顺序流式排列，导致整页节奏与 Android 不同） |
| 24h / 15d / 40d / 高级功能 / 生活服务 / 日月 / 来源 | 保留，外边距改 10pt（同 Android） |

### 2.4 日历摘要卡：按 R32 之后的 Android 实现

| Android | iOS 修正 |
|---|---|
| 纯色 `#FFF8EC`、内边距 10/10/10/6 | 同（此前是渐变 + 描边） |
| 大字农历 30pt（此前 33pt） | 同 |
| 干支 13sp `#888` | 同 |
| 周次 `第N周 周X [N天后/N天前]` 13sp `#222`，单空格 | 同（此前是 `第N周  周X`，无天数差） |
| 宜/忌用 18dp 官方印章位图 + 13sp 文本 | 同（此前是文字 tag「宜」「忌」） |
| 宜忌取词：今天 3 词/6 码点，其它 2 词/4 码点，单字词跳过 | 同 |
| 日程查询：`home_summary_schedule` 20dp 位图 | 同（此前是 emoji 📅） |

### 2.5 二级页导航栏统一（Android `AppDimen.TitleBarHeight`）

新增 `AndroidNavBar`（红底 46pt、40pt 圆形「‹」、居中 16sp Medium 标题、右侧 40pt 动作槽），
替换 iOS 原先使用系统 `navigationTitle` 的页面：

- 节日/节气详情、白话解读、罗盘、完整黄历日页、十二时辰（改标题「时辰宜忌」）、日程列表。

### 2.6 时辰宜忌页：按 `ShichenScreen` 重做

| Android | iOS 修正 |
|---|---|
| 行：左 81dp（书法干支 17sp bold + 吉/凶 21dp 图标）、1px 竖线、右栏 时段/冲煞 16sp + 神煞 12sp `#999` + 宜/忌 14sp 两行 | 同（此前是卡片 + 「宜」「忌」文字） |
| 当前时辰行底色 `#F9F7F3`、主色 `#D03F3F` | 同 |
| Core 补 `ganzhiIndex` / `chongSha` / `zhuShen` | 同名同公式实现 |

---

## 三、验证

```bash
cd ios
ruby project.rb
xcodebuild -project WanNianLi.xcodeproj -scheme WanNianLi \
  -sdk iphonesimulator -destination 'platform=iOS Simulator,name=iPhone 17 Pro' \
  -derivedDataPath build test
```

| 套件 | 结果 |
|---|---|
| CoreTests | 9/9 |
| FeatureParityTests | 12/12 |
| FortuneEngineTests | 5/5 |
| LiveApiTests | 2/2 |
| **单测合计** | **28/28** |
| AlmanacShots / CalendarScroll / TodayButton | 1 + 2 + 2 |
| FeatureParityUITests | 10/10（新增 3 个：点日期、节日三 Tab、日期计算三 Tab） |
| **UI 合计** | **15/15** |

新增截图：`ios/screenshots/feature_festival_{public,terms,holidays}.png`、
`feature_datecalc_{interval,add,yinyang}.png`；Tab 首屏 `tab0–tab3.png` 已刷新。

---

## 三补 · 天气数据层按 Android `core:weather` 移植（R53.1）

iOS 此前的天气是「只调和风」的简化实现，与 Android 的取数策略差距最大。本轮把 Android 天气数据层整套搬到 Swift：

| Android | iOS 新增 | 说明 |
|---|---|---|
| `CaiyunClient` | `Core/CaiyunClient.swift` | 彩云 v2.6 实时 + 24h + 逐小时 AQI + 当日高低温；`skycon` 文案/图标映射、风向、`wp` 粗分级阈值与 Android 完全一致 |
| `EtouchWeatherClient` | `Core/EtouchWeatherClient.swift` | 原版接口补齐：`forecast15[].aqi`（16 天）、`basic_life_indexes`、`all_life_indexes`、`xianhao`、`w_life_index_more`、`future_remind` |
| `WeatherRepository` | `Core/WeatherRepository.swift` | 彩云优先、和风兜底；10 分钟 TTL；15d→30d 取数；昨天优先复用缓存再拉历史；逐日 AQI 覆盖；生活提示/宫格/限行替换；40 日趋势优先服务端汇总 |
| `WeatherStore` | `Core/WeatherStore.swift` | 整套快照落盘（Codable），冷启动/断网先渲染，刷新失败保留旧数据 |
| `QWeatherClient.hourlyAir` / `coordinates` | 同名方法 | 彩云不可用时用和风逐小时空气补 24h 空气轴；GeoAPI 经纬度缓存 |

界面随之对齐：

- 24h 卡片增加 **逐小时空气轴**（按每小时 AQI 上色，当前小时不透明、其余 40%）与 **风力轴**（按风力等级分段）；
- 生活提示改用原版 `basic_life_indexes`（文案/取值与官方一致）；
- 生活服务 16 项改用原版 `all_life_indexes`，当天 `xianhao` 覆盖第 1 项（显示「限行尾号 / 5，0」），
  「更多指数」仅在 `w_life_index_more` 非空时出现；
- 40 日卡温度/降水文案改用 `future_remind` 服务端汇总（如「1天升温」「1天有雨」）；
- 15 日卡逐日 AQI 覆盖到 16 天（含昨天）。

新增单测 `WanNianLiTests/WeatherDataTests.swift`（7 个）：彩云 skycon 映射、风力阈值、AQI 分级、
`future_remind` 解析、限行条目组装、生活指数回退、磁盘缓存往返。

## 四、仍存差异（诚实记录）

1. 大字农历、时辰干支使用 `iconfont.ttf` 的书法的字形已与 Android 同源，但 iOS 渲染度量不同，
   行盒高度需逐页微调；本轮未做像素级 MAE。
2. 天气数据源仍统一走和风（Android 实时/24h 优先彩云），同刻数值可能不同；
   逐小时 AQI 轴、生活服务「限行/更多指数」仍未接。
3. iOS 底栏保留系统 Home Indicator 安全区（Android 为黑色导航栏）。
4. 状态栏图标在红/蓝页仍为系统深色（Android 为白色）。
5. 日历「养生」入口、三小卡、实用工具宫格沿用上一轮实现，未在本轮逐项复核像素。
