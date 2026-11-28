# 万年历 Android（日历 / 黄历 / 天气 / 我的 + 6 个实用工具页）

用 Kotlin + Jetpack Compose 重写的「中华万年历」核心功能，四个 Tab 全部完成。

- **日历 / 黄历**：数据与算法全部离线，黄历字段与官方 App 真机截图**逐字一致**
- **天气**：和风天气（QWeather）实时数据，含预警 / 24h / 15d / 生活指数 / 空气质量 / 日出月相

- 包名：`app.wannianli`
- minSdk 24 / targetSdk 35 / compileSdk 35
- AGP 8.7.3 · Gradle 8.11.1 · Kotlin 2.0.21 · Compose BOM 2024.10.01
- 产物：`app/build/outputs/apk/release/app-release-signed.apk`（7.3 MB，v0.3.0，debug 签名可直装）
- 真机验证：Android 13（API 33）平板 + 手机均安装运行通过

| 日历 | 黄历 | 天气 | 我的 |
|---|---|---|---|
| ![日历](screenshots/calendar.png) | ![黄历](screenshots/almanac.png) | ![天气](screenshots/weather.png) | ![我的](screenshots/mine.png) |

| 日期详情（日页） | 天气细节 |
|---|---|
| ![日页](screenshots/day.png) | ![天气细节](screenshots/weather-detail.png) |

---

## 一、已实现

### 外壳与底部 Tab 栏
- 四个 Tab（日历 / 黄历 / 天气 / 我的）：**直接用官方位图** `tab_button_*.png`（105×57px@xxhdpi → 显示 36×19dp，普通 `#333333` / 选中白），选中时 53×30dp / 圆角 15dp / `#D03D3D` 红胶囊；无点击水波纹（对齐官方 `MainTabLayout`，docs/11 R27）
- Tab 栏总高 **60dp** = 10dp 透明（透出页面）+ **1 物理像素** `#E6E6E6` 线 + 50dp 白底（官方 `main_tab_layout.xml` + `layout_main_tab.xml`），深色模式线 `#2C2C2C`
- **页面内容铺满到白底带上沿、Tab 栏叠在内容之上**（官方 `content` 为 `ConstraintMatchParent` + `fragment_ecalendar2.xml` `paddingBottom=50dp`）：10dp 透明区透出的是页面内容而不是 App 背景，四页内容区底部 = 真机 2562px；docs/11 R29
- `enableEdgeToEdge`，Tab 白底带保持在导航栏之上（导航栏区域单独补白），红/白背景铺满状态栏与手势区

### 日历页
- 顶部红底月份栏（**#D03D3D**，官方 `i0.B/color_d03d3d`）：养生图片入口 + 年/月下拉 + **「今」+ ＋**；「今」选中今天时隐藏（占位保留），点击回到今天/收起/回月历顶部（docs/11 R23）
- **整页纵向滚动**：红顶栏固定，星期行 + 月历随内容上滑整块收起（对齐官方 `VerticalPagerView`，
  见 docs/11 R15）；卡片区至少一屏高，保证月历能 100% 滚出视野；纵向滚动与横向翻月手势互不干扰
- 月历网格：5/6 行自适应，**补位用相邻月真实日期**（灰显）
- 每格：公历日 + 农历/节气/节日小字；日期四态对齐官方（今日实心红块 + 白字、今日未选中 50% 透明、选中非今日红描边、普通）；周末红字；初一显示月名
- 格子排版对齐官方 `MyMonthView`：日号 Avenir Medium **25sp/#000**、小字 **12sp/#000**（节日绿/节气红），基线 33dp/47dp，行高 320dp/行数，高亮块 49×51dp；非本月用同色 15% alpha；星期行 11sp/#333（docs/11 R21）
- 月历格左右各 **2dp** 外边距（官方 `marginLeftAndRigh=2dp`，列宽 `(w-4)/7`）；星期行仍整宽 7 等分（docs/11 R22）
- 长节日名：先查官方短名表（`tools/notice/b.f21470a` 17 条：南京大屠杀…→公祭日、消费者权益日→消费者日），表外名称硬截断到 4 字（澳门回归纪念日→澳门回归、辛亥革命纪念日→辛亥革命），不缩放、不加省略号（docs/11 R19）
- 节日优先级：重要节日/节日（绿 #24A44F）> 节气（红 #EB3C3C）> 数九/三伏（仅交九/交伏当天，红）> 农历初一月名（红）> 农历日
- 数九/三伏**只在每段第 1 天标一次**（如 12/31 冬二九、1/9 三九、1/18 四九、1/27 五九；7/15 初伏、7/25 中伏），段中显示农历日 —— 对齐官方 `CnJieQiManager.getShuJiuOrShufu`（docs/11 R17）
- 「休 / 班」角标（读调休表，命中时才显示）
- 横向滑动翻月（`HorizontalPager`，1901–2100 共 2,400 页，两端各留一年余量避免补位越界）
- 翻月后默认选中该月 **1 号**（翻回今天所在月则选中今天，对齐官方 `h0.c()`），下方卡片同步刷新
- 翻月动效对齐官方（docs/11 R25）：**红框在翻页动画开始前就画好**（相邻月页预置 1 号 / 今天；点补位先选中再翻页、到站不跳变），
  翻月全程按官方 `MyFlowViewHorizontal` 公式做整页 alpha 渐变（`max(0.1, 1-|页偏移|)`，星期行/顶栏不动）
- 黄历摘要卡：大字农历 + 干支/生肖 + 周次 + 宜/忌各 3 词；日期切换 = 官方 ViewFlipper 式 **360ms 左右平移**
  （按新旧日期方向，旧卡滑出/新卡滑入，纯平移无淡入淡出，`AnimatedContent`）
- 三小卡：实时天气（温度/天气/城市）、查吉日、当前时辰养生（如「未时 / 清小肠」）
- 时历养生卡（表盘 + 当前时辰宜忌 + 详情）
- 近期节日卡（未来 3 个节日 + 倒计时，点进节日详情）
- 实用工具 4 宫格（图标取自 APK）

### 黄历页
- 日期头：`2026年11月27日` / 大字 `十月十九` / `丙午年 己亥月 乙巳日[属马] 周五 第48周`
- 宜 / 忌 分组 chips（**点击任一词弹出白话解释**，数据来自 `huanglibaihua` 416 条）
- 黄帝纪元（阿拉伯数字自动转中文大写：4723 → 四千七百二十三）
- 四宫格：五行（纳音）/ 值神 / 冲煞 / 星宿
- 罗盘（Canvas 重绘 24 山刻度）+ 财神 / 喜神 / 福神 / 阳贵 / 阴贵 方位
- 今日胎神、建除十二神、彭祖百忌、吉神宜趋、凶神宜忌
- 十二时辰：干支 + 吉/凶 + 时段 + 时辰宜忌（2 列 × 6 行）
- 顶部 ‹ 今 › 逐日切换，切换即整页重算

### 日期详情页（今日一览）
- 点日历里**已选中**的日期进入；新版按官方「今日一览」重做：插图头图 + 农历宜忌卡 + 今日天气 + 今日美好 + 分享今日
- 底部「查看完整黄历」跳黄历 Tab
- 日期头（农历大字 + 干支 + 生肖 + 周次）→ 节日/节气/时令 chips（可点进详情）→ 宜忌 chips（点词弹解释）
- 五行/值神/冲煞/星宿 + 胎神/建除/财神/彭祖 + 吉神宜趋/凶神宜忌
- 十二时辰缩略格（点进「十二时辰」详情页）
- 「查看完整黄历」跳黄历 Tab；「分享今日黄历」走系统分享

### 「我的」页
- 头部：搜索 / 消息角标 / 设置 → 未登录头像 + 立即登录 + 打卡胶囊 + 主页｜关注
- VIP 金卡四宫格、数据卡（好运值/福币/提问 + 迎锦鲤）、敲木鱼 Banner
- 常用工具 8 宫格：**节日节气 / 日期计算 / 吉日查询 / 罗盘** 已可点，其余为占位
- 关于区（罗盘入口 + 版本号）

### 多类型新建页
- 右上「＋」进入官方同构的 6 Tab：记事 / 日程 / 记账 / 生日 / 纪念日 / 记上班
- 记事、日程、生日、纪念日可保存到本地日程（记事存为全天日程，生日/纪念日带类型备注）
- 记账 / 记上班保留 Tab，暂显示未开放

### 实用工具页（6 个）
| 页面 | 能力 |
|---|---|
| 今日一览 | 见上 |
| 时历养生 | 12 时辰表盘 + 当令经络 + 宜忌建议（`health_time.json` + APK 表盘素材） |
| 节日·节气列表 | 按年份列出全年节日 + 24 节气，红/绿配色区分，点节日进详情 |
| 节日/节气详情 | 官方 152 条文案（简介/来历/习俗/标签） |
| 白话解读 | 宜忌 + 神煞逐条现代汉语解释（416 条词条） |
| 日期计算 | 公历⇄农历、日期间隔、N 天后（全部离线） |
| 吉日查询 | 16 种事项 × 未来 30/60/120 天筛选，点结果进日页 |
| 罗盘 | 传感器方位 + 当日五神方位，无传感器降级提示 |

### 天气页（和风天气）
- 顶部城市栏（点击搜索城市，支持中文/拼音/经纬度）+ 刷新
- 主卡：实时温度、体感、天气、风向风力、湿度、能见度、观测时间；背景按**天气大类 + 昼夜**渐变
- 气象预警条（有预警时显示，取 `warning/now`）
- 今天 / 明天双卡
- 24 小时预报：Canvas 温度曲线（渐变填充 + 节点）+ 逐时图标 + 降水概率
- 15 日预报：日期 / 星期 / 天气 / 最低最高温 + 温度区间条
- 生活指数：16 项 4×4 宫格（`indices/1d?type=0`）
- 空气质量：AQI + 等级配色 + PM2.5/PM10 + 首要污染物
- 日出日落月相：日出/日落/月升/月落/月相/紫外线/湿度
- **多城市**：收藏 ≤6 个城市，顶部 chips 切换；城市选择持久化到 SharedPreferences
- **定位**：📍 按钮 → 动态权限 → 系统定位 → 和风 GeoAPI `lon,lat` 反查城市
- 数据 10 分钟内存缓存（切 Tab 不重复请求）

### 和风天气配置

key 与 API Host 通过 `BuildConfig` 注入（`app/build.gradle.kts`）：

```kotlin
val qweatherKey  = findProperty("qweather.key")  ?: "5988e1…（内置）"
val qweatherHost = findProperty("qweather.host") ?: "https://devapi.qweather.com"
```

```bash
# 覆盖（推荐：把 key 放本地，不进仓库）
./gradlew :app:assembleRelease -Pqweather.key=你的key -Pqweather.host=https://xxx.qweatherapi.com
```

> ⚠️ 和风新注册账号会分配**专属 API Host**（形如 `abc123.re.qweatherapi.com`）。
> 若出现 `401 认证失败`，把 `qweather.host` 换成账号控制台里那个 Host 即可。
> 当前内置 key 走的是公共 Host `devapi.qweather.com`，实测可用。
> key 会编进 APK 的 `BuildConfig`，属于「客户端可见密钥」，请勿用于高配额场景；如泄露可在和风控制台重置。

---

## 二、工程结构

```
android/
├─ app/                          # UI 层（Compose）
│   └─ src/main/java/app/wannianli/
│       ├─ MainActivity.kt        单 Activity + 两 Tab（自绘 Tab 栏）
│       ├─ AppContainer.kt        仓库单例 + today()/clamp()
│       └─ ui/
│           ├─ theme/             设计 token（颜色取自 APK 资源）+ 主题
│           ├─ calendar/          CalendarScreen（月网格 / 摘要卡 / 速览卡 / 本月一览）
│           ├─ almanac/           AlmanacScreen（长卡片 + 时辰表 + 词条弹窗）
│           └─ ChineseNumber.kt   中文数字
├─ core/
│   ├─ weather/                   ★ 纯 JVM：QWeatherClient、WeatherRepository、模型与图标映射
│   │   └─ src/test/resources/fixtures/   真实响应快照（离线解析测试）
│   ├─ lunar/                     ★ 纯 JVM：SolarDate、LunarEngine、LunarTables
│   │   └─ src/main/resources/    （无：农历表编译进 LunarTables.kt）
│   ├─ almanac/                   ★ 纯 JVM：AlmanacEngine、AlmanacRepository
│   │   └─ src/main/resources/almanac.tsv     280 KB（官方 SQLite 四表导出）
│   └─ festival/                  ★ 纯 JVM：FestivalRepository、DayLabelResolver
│       └─ src/main/resources/    festivals.tsv / holidays.tsv
├─ gradlew, gradle/wrapper/       Gradle 8.11.1 wrapper
└─ local.properties               sdk.dir
```

四个 `core` 模块都是**纯 Kotlin/JVM**（零 Android 依赖），所以算法与网络层都能脱离设备跑单测，
将来也能直接给桌面端/服务端复用。

---

## 三、构建与验证

```bash
cd android
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"   # JDK 21
./gradlew :app:assembleDebug          # 10 MB
./gradlew test                        # 53 个单测（4 个模块）

# 真实接口联调（会消耗和风配额）
./gradlew :core:weather:test -PliveApi=true -Pqweather.key=<你的key>
./gradlew :app:assembleRelease        # 需自行签名
adb install -r app/build/outputs/apk/release/app-release-signed.apk
```

单测结果（当前，共 **53** 个用例全绿）：

| 模块 | 用例数 | 覆盖 |
|---|---|---|
| `core:lunar` | 20 | 截图日期、节气、干支、1900–2101 **逐日连续性**（7.3 万天）、闰月、2033 年问题、ISO 周次、月网格 |
| `core:almanac` | 5 | 截图 2026-11-27 **17 个字段全断言**、2027-03-15 宜忌、时辰干支、词条、400 天不崩 |
| `core:festival` | 18 | 节日命中/优先级、除夕小月兜底、浮动节日、起始年、调休查表、数据完整性 |
| `core:weather` | 10 | 真实响应快照的字段断言、图标映射、AQI 分级、城市名拼装；另有 1 个默认跳过的**真实接口联调用例** |

### 数据是怎么来的

三份都是**一次性生成**，仓库里已提交生成结果：

| 资源 | 源 | 生成方式 |
|---|---|---|
| `core/lunar/.../LunarTables.kt` | APK 中 `CnNongLiData`（lunarInfo / jieqi） | `data/lunar_tables.json` → 脚本生成 Kotlin 字面量 |
| `core/almanac/src/main/resources/almanac.tsv` | APK 的 `assets/etouch_ecalendar.zip` 内 SQLite | `sqlite3` 导出四表（宜忌/神煞/时辰/词条） |
| `core/festival/src/main/resources/*.tsv` | APK 的 `assets/festivals.txt` + `holidays.json` | 文本转换 |

---

## 四、与官方的差异（有意为之）

| 项 | 官方 | 本项目 | 原因 |
|---|---|---|---|
| 月格渲染 | `MyMonthView` Canvas 自绘 3,662 行 | Compose 逐格组件 | 可访问性/点击反馈更好，性能足够 |
| 外壳 | 单 Activity + Fragment `show/hide` + 自定义 TabLayout | 单 Activity + Compose 状态切换 | 结构更简单 |
| Tab label | 官方 PNG 位图（105×57） | 直接复用同一组位图（字节未改） | **已一致**（R27 逐像素 diff=0）；深色模式用 tint 提亮 |
| 罗盘 | 静态 PNG | Canvas 重绘 24 山 | 无需图片资源 |
| 天气数据源 | 彩云天气（私有接口） | 和风天气（官方 API） | 合规、可上架 |
| 天气背景 | 远程插画 + Spine 人物动画 | 按天气/昼夜的渐变 | 无美术资源依赖 |
| 天气图标 | 21 个 PNG（日/夜两套） | emoji 映射 | 零资源、跨平台 |
| 广告/VIP/社区 | 大量 | 无 | 非目标功能 |

---

## 五、已知缺口（Phase 1 有意不做 / 待办）

1. **调休数据** —— 已补 2026/2027（来源：国办发明电〔2025〕7号、〔2026〕10号）；2028 年起每年需更新一次。
2. **天气「40 日趋势 / 台风 / 周报」** —— 和风免费套餐没有对应数据，未做。
3. **「我的」页互动** —— VIP/支付/消息/设置均为占位（无后端）。
4. **深色模式** —— 已跟随系统；未做手动切换开关。
5. **节气表覆盖 1900–2100**（官方表长 1207，2101 年无节气数据），2101 年该格小字退化为农历日。
6. **数九/三伏**（官方格子会显示「二九」这类）未实现。
7. **时辰详情页**、日程/提醒、桌面小组件、分享图 —— 均未做。
8. 未做「深色模式」与字号无障碍适配（官方也以浅色为主）。
9. 月历只支持左右翻月，没有官方的「月↔日」上下两屏吸附交互。

---

## 六、下一步建议

1. 「我的」页静态骨架（约 3 人日）
2. 天气接系统定位（GeoAPI `lon,lat` 反查，约 0.5 人日）
3. 补 `数九/三伏` 与 2026+ 调休数据（约 0.5 人日）
4. 深色模式与字号适配（约 1 人日）
