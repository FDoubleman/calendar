# 03 · 「黄历」Tab 实现分析（中华万年历 v10.1.0 / cn.etouch.ecalendar）

> 证据约定
> - 源码路径相对 `jadx_out/sources/`，资源路径相对 `jadx_out/resources/res/`。
> - `X.java:123` 为 jadx 反编译文件行号（jadx 插入了 `/* JADX DEBUG ... */` 注释行，与原 class 行号不完全相等，但同文件内可稳定定位）。
> - SQL 结论均在 `/tmp/ecal/etouch_ecalendar.db` 上实测，命令与输出原文贴出。
> - 未经代码/数据证实的推断，一律标注 **未确认**。

---

## 0. 结论速览

1. 「黄历」Tab 是**双层 Fragment + 单一大自定义 View** 结构：`HuangLiFragment`（Tab 壳，含「黄历/好运」两个子页）→ 第 0 页 `AlmanacMainFragment` → 唯一内容控件 `AlmanacView`（1800 行，一个 RelativeLayout 里 inflate 了整张黄历卡）。
2. 整张黄历卡的布局文件是 `view_almanac.xml`（476 行）+ `layout_huangli_item.xml`（400 行，被 `view_almanac.xml:324` 以 `<include>` 引入），**没有 RecyclerView**，所有字段是一次性 `findViewById` + `setText` 硬绑定的。
3. 字段来源只有两条：① SQLite（`/tmp/ecal/etouch_ecalendar.db`，来自 `assets/etouch_ecalendar.zip`）提供宜/忌、吉神、凶神、时辰宜忌；② 纯 Java 常量表（`tools/almanac/d.java`）推算五行纳音、值神、冲煞、星宿、方位、胎神、彭祖、建除。
4. 中间那个「罗盘」**不是 CompassView，是一张静态 PNG**（`layout_huangli_item.xml:143-146`，`@drawable/huangli_img_luopan`）；点击才进 `CompassActivity`，那里才是真正的 `CompassView`（传感器驱动）。
5. 「今日宜忌，点击收听」的文案来自**广告位 JSON**（孔雀 `getCommonADJSONData(ctx, 31, "almanac_audio_guide")`，`AlmanacView.java:518`），不是固定字符串；点击后请求 `GET {host}/post/playDetail?start_time=&type=ALMANAC`（`AlmanacRoomModel.java:95`）拿到 `PlayItemBean` 再进音频播放器。
6. 页面**没有任何上下/左右滑动手势改日期**（`AlmanacView.java` 全文无 `onTouchEvent`/`GestureDetector`/`onFling`）。改日期只有 5 条路径：左右箭头、点日期开日期选择器、回今天按钮、外部 Intent、Tab 切回时的 Extra。
7. 全部字符串分隔符是**半角空格** `" "`（`PPSLabelView.Code`，`com/huawei/openalliance/ad/views/PPSLabelView.java:36` 字节级确认为 `0x20`），不是 `\u000b`；方位串用 `&` 分项、`—` 分名值。
8. 2026-11-27 全链路可复现：`jx=8,gz=41` → 宜「祭祀 解除 破屋 坏垣 求医 治病 馀事勿取」/ 忌「嫁娶 安葬」，与截图逐字一致（见 §5.4）。
9. 建除十二神由 `(日干支序号 − 月干支序号) mod 12` 得出；宜忌表的 `jx` 维度是 `建除索引 + 2 (mod 12)`，两套编码都出现在同一屏里，是复刻最大的坑。
10. 时辰表的「干支」由 **五鼠遁** 由日干推 12 个时干（`CnNongLiManager.java:53-90`），「吉/凶」是 **6 条硬编码 12 位数组**按日支奇偶选取（`CnNongLiManager.java:91-117`），与任何数据库无关。

---

## 1. 页面结构与视图层级

### 1.1 三层结构

| 层 | 类 | 布局 | 职责 | 证据 |
|---|---|---|---|---|
| L1 Tab 壳 | `HuangLiFragment` (364 行) | `fragment_huang_li.xml` | 顶部标题栏（广告位 + MagicIndicator「黄历/好运」+ 分享）、ViewPager 两个子页、埋点 | `module/main/ui/HuangLiFragment.java:208-220`、`:85-123` |
| L2 第 0 页 | `AlmanacMainFragment` (553 行) | `fragment_almanac_main.xml` | 垂直滚动容器 + `AlmanacView` + 「今日黄历解读」广告卡 + 传统内容流容器 | `module/main/ui/AlmanacMainFragment.java:452-465` |
| L2 第 1 页 | `FortuneMainFragment` | — | 「好运」页（运势），与本 Tab 数据无关 | `HuangLiFragment.java:97-102` |
| L3 内容控件 | `AlmanacView` (1800 行, RelativeLayout) | `view_almanac.xml` + `layout_huangli_item.xml` | 整张黄历卡：日期头、宜忌、八宫格、罗盘、时辰表、白话文入口 | `tools/almanac/AlmanacView.java:762-912` |

`HuangLiFragment` 的 Tab 标题来自资源数组，两个页面 id 因此绑定：

```java
// HuangLiFragment.java:103-108
String[] stringArray = getResources().getStringArray(R.array.almanac_fortune_type);
this.mViewPager.setOffscreenPageLimit(1);
this.mViewPager.setAdapter(commonFragmentAdapter);
```
```xml
<!-- res/values/arrays.xml:72-75 -->
<array name="almanac_fortune_type"><item>黄历</item><item>好运</item></array>
```

### 1.2 视图树（截图中黄历页的完整骨架）

```
HuangLiFragment
└─ RelativeLayout ll_root                     fragment_huang_li.xml:4
   ├─ RelativeLayout ll_title                 :9    ← 顶部（沉浸式，topMargin=状态栏高）
   │  ├─ ETADLayout ad_layout (gone)          :12   ← 标题栏左侧大广告（showToolbarBean 显示）
   │  ├─ ETADLayout et_jx_ad (gone)           :27   ← 备选小图标广告（32dp）
   │  ├─ MagicIndicator magic_tab             :35   ← 「黄历 / 好运」，字号 19，白 80%→白，下划线指示器
   │  └─ include llAlmanacShare               :39-45 ← 右上分享按钮
   └─ ViewPager view_pager                    :48   ← bg = color_f4f5f7
      └─ [page 0] AlmanacMainFragment  →  fragment_almanac_main.xml
         └─ ObservableNestedScrollView scroll_view            :6
            └─ LinearLayout(vertical)
               ├─ AlmanacView almanac_view                    :14-17
               │  └─ LinearLayout(vertical) view_almanac.xml:2（paddingBottom 22px）
               │     ├─ LinearLayout llAlmanacContainer       :10  ← bg = shape_white_bottom_r12
               │     │  ├─ RelativeLayout (25dp)              :14  ← 标题行
               │     │  │  ├─ TextView title_gtime             :22  14dp/gray2「2026年11月27日」
               │     │  │  ├─ ImageView title_arrow            :29  huangli_time_arrow_down
               │     │  │  └─ ImageView btn_jin (gone)         :37  「回到今天」15dp 图标
               │     │  ├─ RelativeLayout layout_time          :48
               │     │  │  ├─ ETAlmanacTextView tv_date        :57  41dp/#d03d3d ← 大字「十月十九」
               │     │  │  ├─ FrameLayout life_luck_jq_layout  :62  18x30dp jieqi_bg ← 「小雪」
               │     │  │  ├─ ImageView img_pre_date           :80  btn_huangli_left
               │     │  │  └─ ImageView img_next_date          :89  btn_huangli_right
               │     │  ├─ TextView tv_year                    :102 15dp/#666666 单行
               │     │  ├─ LinearLayout (bg=huangli_img_kuang, 10dp 边距)   :109
               │     │  │  ├─ ConstraintLayout ll_yi_ji        :122  ← 宜忌（普通版）
               │     │  │  │  ├─ img_yi + ChipGroup tx_yi      :132/:139
               │     │  │  │  ├─ img_ji + ChipGroup tx_ji      :152/:159
               │     │  │  │  └─ LinearLayout ll_jiri_search   :174（「日程」入口）
               │     │  │  ├─ ConstraintLayout ll_yi_ji_new    :217  ← 宜忌（带「每日一签/择吉」版）
               │     │  │  ├─ View ad_line_view                :302
               │     │  │  ├─ HuangLiPoffAdView                :311
               │     │  │  ├─ AlmanacAudioEntranceView audioEntranceView :319 ← 橙色收听条
               │     │  │  ├─ ETADLayout et_expand_more        :333  ← 「点击查看更多」
               │     │  │  ├─ ETADLayout etExpendAi            :363  ← AI 问黄历（含 ViewFlipper 问题轮播）
               │     │  │  └─ <include layout_huangli_item>    :324  ← ★整张黄历细节卡
               │     │  ├─ AlmanacIconBannerView almanac_icon_banner_view :445
               │     │  └─ BannerAndItemPoffAdView huangli_yunshi_poff_view :455
               │     └─ LinearLayout ll_hot_big_ads            :467
               ├─ ETADLayout etTodayAlmanac                    fragment_almanac_main.xml:19  ← 「今日黄历解读」图文卡（315:120）
               └─ FrameLayout almanac_tradition_container      :69  ← 传统内容流（服务端下发时 inflate AlmanacContentsFragment）
```

`layout_huangli_item.xml` 内部（这是「黄帝纪元 → 时辰表」全部内容，行号见上表 §1.3）。

### 1.3 卡片分块与字段对应（核心表）

`layout_huangli_item.xml` 的根就是 `ll_bg_2`（`AlmanacView` 的展开态开关），内部两个大块：`huangli_guide`（L10，带 32px 左右内边距）与时辰/白话文块（L266 起）。

| # | 容器 id | 标题（string） | 值来源字段 | 布局高度 | 设置代码 |
|---|---|---|---|---|---|
| 1 | `huang_di_txt` (L20) | 无标签，直接整行文本 | `h1.b(y,m,d)` | 单行 16dp/#333 | `AlmanacView.java:799-801`、`:995` |
| 2 | `ll_wuxing` (L44) | 五行 `about3` | `d.k(月,日).split(" ")[0]` → `f100902c` | 行高 58dp，四列各 weight=1 | `:1476`、`:1707-1708` |
| 3 | `ll_zhishen` (L58) | 值神 `about10` | `d.h(月,日)` → `f100911l` | 同上 | `:1481`、`:1711-1712` |
| 4 | `ll_chongsha` (L72) | 冲煞 `about2` | `d.b(日)` → `f100903d` | 同上 | `:1474`、`:1709-1710` |
| 5 | `ll_xingxiu` (L86) | 星宿 `about6` | `d.m(日)` 取前 3 字 → `f100907h` | 同上 | `:1479`、`:1487-1491` |
| 6 | `ll_dirct_cai` (L112) | 财神 `caishen` | `zhushen[0].split("—")[1]` | 行高 74dp，左右各两行 | `:1699-1700` |
| 7 | `ll_dirct_xi` (L125) | 喜神 `xishen` | `zhushen[1]` | 同上 | `:1701-1702` |
| 8 | `ll_direct_compass` (L139) | — | **静态图** `huangli_img_luopan` 65dp | 同上 | 无数据绑定 |
| 9 | `ll_dirct_fu` (L162) | 福神 `fushen` | `zhushen[2]` | 同上 | `:1703-1704` |
| 10 | `ll_dirct_sheng` (L175) | 阳贵 `yanggui` | `zhushen[3]` | 同上 | `:1705-1706` |
| 11 | `ll_taishen` (L199) | 今日胎神 `taishen` | `d.j(日)` → `f100901b` | 59dp | `:1478`、`:1532-1534` |
| 12 | `ll_jishen` (L212) | 吉神宜趋 `almanac_jishen` | `huanglijixiong.js` → `f100909j` | 104dp | `:1483-1484`、`:1510-1520` |
| 13 | `ll_pengzu` (L226) | 彭祖百忌 `pengzu` | `d.g(日)` → `f100904e` | 整列 match_parent | `:1477`、`:1492-1509` |
| 14 | `ll_shieshen` (L245) | 建除十二神 `about11` | `d.f(月,日)` → `f100912m` | 59dp | `:1482`、`:1486` |
| 15 | `ll_xiongshen` (L258) | 凶神宜忌 `almanac_xiongshen` | `huanglijixiong.xs` → `f100910k` | 104dp | `:1483`、`:1485`、`:1521-1531` |
| 16 | `ll_time_jixiong` (L280) | 表头 `shichen`=「时辰\n宜忌」 | 12 个 `<include layout_view_almanac_yiji>` | wrap（内含 padding 5dp） | `:1052-1085` |
| 17 | `ll_almanac_fanyi` (L382) | 「查看白话文」35dp | — | 点击进 `AlmanacModernChineseActivity` | `:1333`(onClick case `ll_almanac_fanyi`) |

**二维排布**：`#2~#5` 是一行四等分；`#6~#10` 是一行三栏（左栏财神/喜神、中栏罗盘图、右栏福神/阳贵）；`#11~#15` 是一行 163dp 高的三栏（左：胎神 59 + 吉神 104；中：彭祖；右：建除 59 + 凶神 104）；`#16` 是 12 等分横排。字段持有类 `AlmanacView.h`（`AlmanacView.java:305-323`）只有两个 `TextView`：`tv_title` / `tv_value`，两个 `<merge>` 子布局 `layout_huangli_wuxing_item.xml`（上下两行、居中对齐）与 `layout_huangli_luopan_item.xml`（左右两列、`marginStart 5px`）。

### 1.4 关键自定义 View

| 类 | 行数 | 类型 | 职责 / 复刻要点 |
|---|---|---|---|
| `tools/almanac/AlmanacView` | 1800 | `RelativeLayout` | 黄历页全部逻辑。一个 view 承担 layout-inflate、数据拉取、展示、跳转、埋点。 |
| `tools/almanac/ETAlmanacTextView` | 30 | `TextView` | 仅做一件事：`setTypeface(Typeface.createFromAsset(assets, "iconfont.ttf"))`（`:18`）。所以 `tv_date` 的「十月十九」**不是普通汉字，是 iconfont 私有区码点**，见 §7。 |
| `tools/almanac/CompassView` | 351 | `ImageView` 子类 | 罗盘页专用（不在黄历卡内）。见 §1.5。 |
| `module/audio/view/AlmanacAudioEntranceView` | 400+ | `ConstraintLayout` | 橙色收听条：入场扫光动画 + 呼吸缩放 + 首次「手指引导」Lottie 弹窗（`lottie/almanac_finger_guide_2.json`，每日一次，key=`almanac_finger_yyyy-MM-dd`，`:400-430`）。 |
| `module/main/component/widget/HuangLiPoffAdView` | — | 广告容器 | 宜忌下方「直客/dsp」广告位（slotid 31，`AlmanacView.java:1172`）。 |
| `AlmanacIconBannerView` / `BannerAndItemPoffAdView` | — | 广告 | 卡片底部横幅 + 运势位。 |
| `common/component/widget/ObservableNestedScrollView` | — | `NestedScrollView` | 只多一个 `OnScrollListener`，用于曝光埋点（`AlmanacMainFragment.java:234-240` → `j.h(scrollView,0,i0.f5851w)`）。 |

### 1.5 CompassView 绘制逻辑（罗盘页）

`CompassView extends ImageView`，构造 `new CompassView(ctx, w, h)` 后 `setData(zhushenStrArray)`：

- **资源**（`CompassView.java:77-91`）：表盘 `img_round`、指针 `img_needle`（都按 `w - iconHeight` 缩放）、水平仪 `img_level` 10dp、五神图标 `img_round_small_{cai,xi,fu,yang,yin}_{normal,selected}` 各 28dp。
- **方位解析**（`:147-174`）：把 `"财神—东北&喜神—正北&..."` 按 `&` 拆、按 `—` 拆名值，把方位串映射成 0..7 索引：`正北=0, 东北=1, 正东=2, 东南=3, 正南=4, 西南=5, 正西=6, 西北=7`；`getSizeInEveryPos()` 统计每个方位有几个神，决定同方位并排 1/2/3 个图标（`drawIcon`，`:115-137`）。
- **绘制顺序**（`onDraw`，`:260-313`）：`canvas.rotate(mDegrees)` → 画表盘 → 反旋 → 画指针（指针永远指北）→ 再正旋 → 按 8 方位画神位图标（斜方位用 `f18519wh = (w/4)*√2` 定位，图标自身再反旋 `-angle - mDegrees` 保持正立，`:139-146`）→ 最后反旋画水平仪（`offsetX/offsetY` 由 `rotateYZ` 用重力角度正弦算出，`:337-343`）。
- **驱动**（`CompassActivity.java:354-420`）：`SensorManager.getDefaultSensor(TYPE_ORIENTATION=3)`，采样率 `SENSOR_DELAY_FASTEST=1`；对 `values[0]` 取负（`-Math.round(v[0])`）补偿磁偏/屏幕方向，`AccelerateInterpolator` 插值做平滑（阈值 1°，差值 >100° 直接跳变）；`values[1]/values[2]` 驱动水平仪。
- **入口**：`CompassActivity.startCompass(ctx, y, m, d, zhushen, direction)`（`:197-206`），`direction` 0=财神/1=喜神/2=福神/3=阳贵，用于打开后自动选中对应按钮；页内 4 个方向块点击都传同一份 `zhushen`（`AlmanacView.java:1333-1347`），所以黄历页点击财神/喜神/福神/阳贵/中间罗盘图，进入的是**同一页**，只是预选不同。

---

## 2. 关键类与调用链

### 2.1 职责划分

| 类 | 职责 | 不负责 |
|---|---|---|
| `HuangLiFragment` | Tab 内标题、ViewPager 切换、分享按钮、页曝光/停留时长埋点、把外部 Intent 的日期透给 `AlmanacMainFragment` | 一切黄历数据 |
| `AlmanacMainFragment` | 滚动骨架、`AlmanacView` 创建/广告态检查/引导弹窗、把 `almanac_tradition_container` 填成 `AlmanacContentsFragment` | 黄历字段 |
| `AlmanacView` | 所有字段计算 + 绑定 + 跳转 + 分享文案 | 无 |
| `OtherDataDBManager` | 打开 `etouch_ecalendar.db`，提供 5 个黄历查询方法 | 无 |
| `tools/almanac/d`（单例，`d.e()`） | 全部「表外算法」常量表：冲煞、胎神、彭祖、建除、值神、纳音五行、星宿、诸神方位 | 不碰数据库 |
| `CnNongLiManager` | 农历/干支/节气换算、时辰干支与时辰吉凶 | 不碰数据库 |
| `e0.d` | 黄历结果 DTO（13 个 String + 4 个 int），`AlmanacView` 直接改它的字段 | 无 |

### 2.2 初始化时序（首次进入）

```
AlmanacMainFragment.onCreateView                 :452
 ├─ inflate(fragment_almanac_main)               :455
 ├─ ButterKnife.d(...)                           :457
 ├─ initView()                                   :459
 │   ├─ mHeaderView.setOnExpandAlmanacPanListener → prepareAlmanacAudioGuideCheck :233
 │   ├─ mScrollView.addOnScrollListener(曝光)    :234
 │   ├─ mHeaderView.setOnChipClickListener(cb)   :241
 │   └─ onAdShowCheckState()                     :248/:441
 └─ initData()                                   :460/:200
     ├─ 读 arguments(year/month/date)，缺省取今天   :203-220
     ├─ setAlmanacTime(y,m,d)                    :221
     ├─ presenter.requestVideoFeed()             :222
     ├─ isYunshiEnable()? requestAlmanacRoomList :223-227
     └─ loadAlmanacTodayInfo()                   :228

AlmanacView.setAlmanacTime(y,m,d)                :1422
 ├─ 相同日期直接 return（**这是防重复刷新的唯一闸门**） :1423-1425
 ├─ refreshTime()          → 标题「2026年11月27日」+ 回今天按钮显隐 :1429
 ├─ setAlmanacData()       → 大字农历、干支行、周、第N周、黄帝纪元、节气角标 :1430
 ├─ setTimeJiXiong()       → 12 时辰干支 + 吉凶 :1431
 ├─ setTraditionalAlmanacData() → 宜忌 + 八宫格 + 时辰之外全部 :1432
 └─ mHandler.sendEmptyMessageDelayed(106, 300) → tongjiView()（曝光埋点） :1433-1436
```

`AlmanacView` 的构造在 `init()`（`:762-912`）里完成：`inflate(R.layout.view_almanac, this)`（`:770`）→ 逐个 `findViewById` 建 13 个 `h` 持有者 → 给 `ll_almanac_info[0..8]`（`new View[9]`，构造器 `:1784-1786`）数组写上"可点击格"的 view 与埋点 id（`:840-859`，`ll_almanac_cid = {-11205 冲煞, -11210 值神, -11208 五行, -11212 建除, -11211 彭祖, -11206 星宿, -11204 胎神, -11207 吉神, -11209 凶神}`）→ 挂点击 → `initAudioEntrance()`（`:915`）。

构造器收尾（`:1781-1790`）依次是 `init()` → `getAdFromNet()` → `checkExpandStatus()`。**展开/折叠的默认状态由 `checkExpandStatus()` 决定**（`:437-452`）：

```java
if (iconBanner.getVisibility()==0 || bannerPoff.getVisibility()==0 || ll_hot_big_ads.getVisibility()==0) {
    mExpand = false; mEntranceView.setExpandVisibility(0); almanacContainer.removeView(mEntranceView); ...
} else { mExpand = true; mEntranceView.setExpandVisibility(8); }
initHuangliExpand();   // mExpand? ll_bg_2 可见 + "收起更多" : ll_bg_2 隐藏 + "点击查看更多"
```
三个广告容器在布局里默认都是 `android:visibility="gone"`（`view_almanac.xml:445/455/467`），所以**冷启动默认是展开态**（`ll_bg_2` 可见，「黄帝纪元」到「时辰表」全部可见，`tv_view_more` 文案为"收起更多"），这与截图一致；一旦广告位回包并置为可见，卡片会**自动折叠**并把收听条挪到卡片外。音频条自身可见性不在这个判断里（只影响 `:503-506` 是否隐藏「点击查看更多」）。

### 2.3 日期切换时如何刷新

**结论：整页重算，不做增量。** `setAlmanacTime` 把四个 set 方法按固定顺序全跑一遍，每个方法内部再各自去查库/查表。因此：

- 切日期只影响 `now_*` 三个字段，`today_*` 与 `mExpand` 保留（`:437-452` 的展开态逻辑据此判断）。
- 切日期会触发 `getCurrentOldTimeIndex()` 重新判定「当前时辰」红色高亮（`:1059-1073`）。
- 切日期**不会**重新请求网络（音频/广告/AI 问题都是 attach 时异步拉的）。
- 弱网/DB 缺失时 `searchAlmanac` 返回「暂无」，`setChipGroupText` 把「暂无」渲染成**无边框、不可点**的灰字（`:1033-1035`），这是线上降级形态。

### 2.4 改日期的 5 条路径

| 路径 | 入口 | 代码 |
|---|---|---|
| 前一天/后一天 | `img_pre_date` / `img_next_date` | `onClick` case → `calAndAddPreDay/NextDay`（`:407-434`），`Calendar.add(5,±1)`，年份越界回绕到 `UtilsManager.minYear/maxYear`，并调 `mEntranceView.showFingerGuidePopup()` |
| 日期选择器 | 点 `title_gtime` 或 `tv_date` | `showAlmanacDatePicker()`（`:1088-1122`），弹 `CalendarHomeDatePickerDialog(ctx,y,m,d)`，`onDateSelected(y,m,d,boolean)` → `setAlmanacTime`（`:455-460`） |
| 回到今天 | `btn_jin`（非今天时才显示，`:959-963`） | `:397-404`，`setAlmanacTime(today_*)` 后隐藏按钮；另起线程 `new Thread(new f(...)).start()` 刷新广告（`:1277`） |
| 外部 Intent | 其它页面 `startActivity(MainActivity)` 时带 `tab_id=99` + `year/month/date` | `HuangLiFragment.onFragmentShow`（`:235-256`）读 Intent，`mCurrentPage=0` 并 `mAlmanacFragment.setAlmanacTime(...)` |
| Fragment 参数 | `AlmanacMainFragment.newInstance(y,m,d)` | `:288-296`；`initData` 读 `arguments`（`:203-220`） |

**没有手势改日期**：`grep -n "onTouch|GestureDetector|onFling"` 在 `AlmanacView.java` 无命中；父容器只是一个普通 `NestedScrollView`。用户在黄历页上下滑动 = 页面滚动，日期不变。**未确认**：是否存在其它入口（如桌面小组件 `widget_almanac_4x1`）间接改日期——`widget_*` 布局存在，但与本页无直接调用关系。

### 2.5 Fragment / 主题 / 埋点的旁路

- `HuangLiFragment.onPageScrolled(1, …)` → `mAlmanacFragment.hideHuangLiGuideDialog()`（`:284-289`）：右滑去「好运」页时关掉音频引导弹窗。
- `onThemeColorChanged()` → `AlmanacView.onThemeColorChange()` → `setColorByTheme()`（**方法体为空**，`AlmanacView.java:1439-1440`），即当前版本黄历卡不跟随主题变色，颜色全部写死在布局里。
- `AlmanacView.getShareContent()`（`:1184-1198`）拼分享文案：`日期 + 农历 + 干支行 + 宜：<chips> + 忌：<chips> + @中华万年历`，chips 用 `getChipGroupText`（`:585-602`，用 `" "` 连接）。分享卡片源是 `http://yun.rili.cn/wnl/index.html?d=yyyyMMdd`（`AlmanacMainFragment.java:339`）。

---

## 3. 黄历字段逐个溯源

`e0.d` 的字段（`e0/d.java:11-53`）是理解一切的钥匙：

| 字段 | 语义 | 填充位置 |
|---|---|---|
| `f100900a` | 未使用（仅 `noData` 兜底） | `d.a(ctx)` |
| `f100901b` | 今日胎神 | `:1478` |
| `f100902c` | 五行（纳音+五行） | `:1476` |
| `f100903d` | 冲煞 | `:1474` |
| `f100904e` | 彭祖百忌（2 句，空格分隔） | `:1477` |
| `f100905f` | 宜 | `searchAlmanac` SQL |
| `f100906g` | 忌 | `searchAlmanac` SQL |
| `f100907h` | 星宿 | `:1479` |
| `f100908i` | 诸神方位（5 项，`&` 分隔） | `:1480` |
| `f100909j` | 吉神宜趋 | `searchJiXiongShen` |
| `f100910k` | 凶神宜忌 | `searchJiXiongShen` |
| `f100911l` | 值神 | `:1481` |
| `f100912m` | 建除十二神 | `:1482` |
| `f100913n` | 未使用 | — |
| `f100914o/p/q` | 月/日/日（月历流用） | `addAlmanacToList` |
| `f100917r` | 冲煞白话长句（主卡不用，白话页用） | `:1475` |

> 记法：下文中 `M = calGongliToNongli(y,m,d)[4]`（月建计数，**不是** 0-11 索引）、`D = [5]`（绝对干支日序，**不是** 0-59）、`yGz = [3]`、`lunarMonth=[1]`、`lunarDay=[2]`、`leap=[6]`。

### 3.1 宜 / 忌（Chip）

```java
// AlmanacView.java:1465-1473（变量名沿用原文；arr 即 calGongliToNongli 返回值）
long[] arr = this.nongliManager.calGongliToNongli(this.now_year, this.now_month, this.now_date);
e0.d dVarSearchAlmanac = otherDataDBManager.searchAlmanac((int) arr[4], (int) arr[5], this.context);
String string2 = !TextUtils.isEmpty(dVarSearchAlmanac.f100905f.trim()) ? dVarSearchAlmanac.f100905f : getString(R.string.zanwu);
String string3 = !TextUtils.isEmpty(dVarSearchAlmanac.f100906g.trim()) ? dVarSearchAlmanac.f100906g : getString(R.string.zanwu);
setChipGroupText(this.tx_yi, string2, true);   // 宜
setChipGroupText(this.tx_ji, string3, false);  // 忌
```
`setChipGroupText`（`:1016-1049`）的行为必须照抄：
- `str.trim().split("\\s+")` 切词，**空串直接 return**（清空后不加任何 chip）。
- 每个词现场 `new TextView`，`setTextSize(1, 13f)`，颜色：宜 `#389929`、忌 `#444444`。
- 文本等于 `R.string.zanwu`（"暂无"）时：**无背景、无边框、不可点**（点它没反应，`:1033-1035`）。
- 否则：`GradientDrawable` 1px 描边（同文字色）+ 4dp 圆角 + 透明填充 + padding(4dp,0,4dp,1dp)，点击 → `handleChipClick(word, isYi)`（`:731-745`）。
- 点击 chip = 进 `AlmanacModernChineseActivity`（`jumpToItem=1, from="yiji"`），即"白话文-宜忌"页，而不是弹窗；`QueryYiJiActivity` 是另一个入口（`tv_jiri_search` / `iv_ze_ji`）。

两套 id 复用同一份文本：`tx_yi/tx_ji`（旧版）与 `tx_yi_new/tx_ji_new`（新版，右侧多了「每日一签」「择吉」图标）。切换条件 `isYunshiEnable() && getIsOpenEveryDailySign()`（`:811-813`，后者对华为渠道返回 false，`:654-660`）。

### 3.2 五行 = 纳音三字

```java
// d.java:124-126  五行
public String k(int i10, int i11) {           // i10=M, i11=D
  return NA_YIN[(i11 % 60) / 2]                            // 30 项纳音（2 字，如"覆灯"）
       + WU_XING[( E[i11%10] + Z[i11%12] ) % 5]            // 五行 1 字，如"火"
       + " " + JIANCHU2[(i11 - ((i10 - 2) % 12)) % 12] + "执位";
}
```
- `E = {1,1,2,2,3,3,4,4,5,5}`（甲乙木火土金水…的五行序号）、`Z = {1,1,2,2,3,3,1,1,2,2,3,3}`（子丑寅卯…）。
- 主卡只取空格前那段：`dVar.f100902c = k(M,D).split(" ")[0]`，所以值是 **3 个字**（如 `覆灯火`、`沙中金`），后面的「破执位」被丢弃。
- 30 项纳音表是"六十甲子纳音"的每两个干支一项，索引 `D%60/2` 直接对应，无需再算。

### 3.3 值神

```java
// d.java:69-71
public String h(int i10, int i11) {           // i10=M, i11=D
  return {"青龙","明堂","天刑","朱雀","金匮","天德","白虎","玉堂","天牢","玄武","司命","勾陈"}
         [ ((i11 + 4) - ((i10 % 60) * 2)) % 12 ];
}
```
- 因 `D` 是绝对日序（2026 年约 9800+），被减数远大于减数，Java 的 `%` 不会出负号；化简后等价于经典黄黑道规则：
  `idx = (日支 + 4 − 2×(M mod 6)) mod 12`，其中 `2×(M mod 6)` 与 `(青龙起日偏移)` 一一对应。
- 实测 2026-11-27：`M=335, D=9821` → `(9825 − 70) % 12 = 11` → **勾陈**（黑道），与 `huanglijixiong` 里凶神含"勾陈"互相印证（`sqlite3 … where jx=9 and gz=41`）。
- ⚠️ 只有 `M` 极小（1900 年前后早期日期）时 `(D+4) − 2M` 可能为负，Java 取模为负 → 数组越界；`D` 在该算法里恒为 40000+ 量级，实际不会触发。

### 3.4 冲煞

```java
// d.java:40-42
public String b(int i10) {                     // i10 = D
  return "冲" + SX[(i10 + 6) % 12] + " 煞" + FW[(i10 + 3) % 4];
}
```
- `SX` 生肖、`FW = {东,北,西,南}`（注意顺序不是东西南北，是**东北西南**）。
- 主卡用 `b()`：`冲猪 煞东`（生肖 + 方位，无干支）。
- 完整版 `a()`（`:26-37`）会给干支：`冲X(干干)煞Y`；白话长句用 `c()/d()`（`:45-56`）：`本日对属X的人不太有利，煞神方位在Y，向Y行事要小心。` → 存 `f100917r`，主卡不显示，白话页用。
- 实测 `D=9821`：`(9821+6)%12=11`→猪，`(9821+3)%4=0`→东，干 `(9821+4)%10=5`→己，支亥 → `冲猪(己亥)煞东`（乙巳日冲己亥，天克地冲，正确）。

### 3.5 星宿

```java
// d.java:129-136
public String l(int i10) { return XING_XIU28[(i10 - 6) % 28]; }   // "西方娄金狗-吉"
public String m(int i10) { return l(i10).substring(2, 5) + "宿星"; } // "娄金狗宿星"
```
- 28 项常量自带「方位+三星名+动物+吉凶」，如 `"东方角木蛟-吉"`、`"西方娄金狗-吉"`。
- `m()` 取 `[2:5)` = 三星名（角木蛟/娄金狗/…），再拼「宿星」。
- 主卡再截前 3 字显示（`:1487-1491`）：`"娄金狗宿星".substring(0,3)` = **娄金狗**；若长度 ≤3 则原样。**这一层截断很容易漏，复刻时注意"宿星"后缀其实永远不可见。**
- 实测 `(9821−6)%28 = 15` → `西方娄金狗-吉` → 显示「娄金狗」。

### 3.6 财神 / 喜神 / 福神 / 阳贵（+阴贵）

```java
// d.java:144-148
String[] names = {"财神","喜神","福神","阳贵","阴贵"};
int k = i10 % 10;                              // i10 = D，取日干
return "财神—"+CAI[k]+"&喜神—"+XI[k]+"&福神—"+FU[k]+"&阳贵—"+YANG[k]+"&阴贵—"+YIN[k];
```
四张 10 项方位表（`k=0..9` 对应 甲乙丙丁戊己庚辛壬癸）：

| k | 干 | 财神 | 喜神 | 福神 | 阳贵 | 阴贵 |
|---|---|---|---|---|---|---|
| 0 | 甲 | 东北 | 东北 | 正北 | 西南 | 东北 |
| 1 | 乙 | 西南 | 西北 | 西南 | 西南 | 正北 |
| 2 | 丙 | 正西 | 西南 | 西北 | 正西 | 西北 |
| 3 | 丁 | 正西 | 正南 | 东南 | 西北 | 正西 |
| 4 | 戊 | 正北 | 东南 | 东北 | 东北 | 西南 |
| 5 | 己 | 正北 | 东北 | 正北 | 正北 | 西南 |
| 6 | 庚 | 正东 | 西北 | 西南 | 东北 | 西南 |
| 7 | 辛 | 正东 | 西南 | 西北 | 东北 | 正南 |
| 8 | 壬 | 正南 | 正南 | 东南 | 正东 | 东南 |
| 9 | 癸 | 正南 | 东南 | 东北 | 东南 | 正东 |

（表内容全部来自 `d.java:147` 五个内联数组，已逐项转写。）

- 主卡只显示前 4 个（`zhushen[0..3]`），**阴贵不显示**，但在 `CompassActivity` 里有第 5 个按钮。
- 解析方式（`:1535-1561`）：`f100908i.split("&")` → `zhushen[]`，每项 `split("—")[1]` 取值；`zhushen.length <= 4` 时全部降级为空串（`:1680-1684`）。
- 实测 `D=9821`，日干 = `9821%10 = 1` → 乙 → 财神西南、喜神西北、福神西南、阳贵西南、阴贵正北。

### 3.7 今日胎神

```java
// d.java:80-121
String[] A = {"占门","碓磨","厨灶","仓库","房床"};     // 外卦位（i10%5）
String[] B = {"碓","厕","炉","门","栖","床"};         // 内卦位（i10%6）
i11 = i10 % 60;   // 用 60 甲子序号，不是日支
if (i11 >= 2) { if (i11<7) "外正南"; else if (i11<14) "外西南"; ... else if (i11<56) "外正东"; }
// 区间表（按 60 甲子序号）：<2 外东南 / 2-6 外正南 / 7-13 外西南 / 14-15 外正南 /
// 16-17 外正西 / 18-23 外西北 / 24-28 外正北 / 29-33 房内北 / 34-39 房内南 /
// 40-44 房内东 / 45-50 外东北 / 51-55 外正东 / ≥56 外东南
boolean 特例: "占门"+"门"="占门门"→"占大门"; "碓磨"+"碓"→"占碓磨"; "房床"+"床"→"占房床"; "占门"+"栖"→"门鸡栖";
return A[i10%5] + B[i10%6] + 方位串;
```
- 输出形如 `碓磨床房内东`（实测 `D=9821`：`i11 = 9821%60 = 41`，落在 `40 ≤ i11 < 45` 区间 → `房内东`；`9821%5=1`→碓磨，`9821%6=5`→床，拼接 `碓磨`+`床`+`房内东`）。
- ⚠️ 该函数的 4 个"特例改写"是纯字符串补丁，移植时必须逐个带上，否则会出现"占门门"这种脏数据。

### 3.8 建除十二神

```java
// d.java:59-61
public String f(int i10, int i11) {            // i10=M, i11=D
  return {"建","除","满","平","定","执","破","危","成","收","开","闭"}[ (i11 - (i10 % 12)) % 12 ] + "日";
}
```
- 即 `建除 = (日支 − 月支) mod 12`（`M%12` 就是月支，见 §4.2）。实测 `(9821 − 11) % 12 = 6` → **破日**，与截图该日「破」相符（若你的日历实现是 `(日支-月支+12)%12` 结果一致）。
- 同一含义在 `k()` 里用**错位数组**实现：`{"开","闭","建","除","满","平","定","执","破","危","成","收"}` 配 `(D − ((M−2)%12)) % 12`，两者数学等价（差值 2 被数组错位吸收），但 num 上不同 —— 这是复刻最容易写错的地方：**DB 的 `jx` 用的是错位那套（`建除+2`）**。

### 3.9 彭祖百忌

```java
// d.java:64-66
G[(i10 % 10)] + " " + Z[(i10 % 12)];
// G: 甲不开仓财物耗散 / 乙不栽植千株不长 / 丙不修灶必见灾殃 / 丁不剃头头必生疮 /
//    戊不受田田主不祥 / 己不破券二比并亡 / 庚不经络织机虚张 / 辛不合酱主人不尝 /
//    壬不汲水更难提防 / 癸不词讼理弱敌强
// Z: 子不问卜自惹祸殃 / 丑不冠带主不还乡 / 寅不祭祀神鬼不尝 / 卯不穿井水泉不香 /
//    辰不哭泣必主重丧 / 巳不远行财物伏藏 / 午不苫盖屋主更张 / 未不服药毒气入肠 /
//    申不安床鬼祟入房 / 酉不会客醉坐颠狂 / 戌不吃犬作怪上床 / 亥不嫁娶不利新郎
```
- 展示时（`AlmanacView.java:1492-1509`）把两句各自**从中间劈成两半**，拼成 4 行：`str5.substring(0, len/2)` + `\n` + 其余，并设 `maxLines=4`、`lineSpacing 0`。
- 实测 `D=9821`：干 乙、支 巳 → `乙不栽植千株不长` + `巳不远行财物伏藏` → 4 行 `乙不栽植 / 千株不长 / 巳不远行 / 财物伏藏`。

### 3.10 吉神宜趋 / 凶神宜忌

- 数据：`huanglijixiong.js` / `.xs`，空格分隔的**任意长度**词表（实测该项 2~7 个词）。
- 展示（`:1510-1531`）：按空格切词，`maxLines=3`，每行 2 个词：
  - 词数 ≤2 → 原样输出（1 行）。
  - 3 → `w0 w1\newline w2`。
  - 4~5 → `w0 w1\newline w2 w3`。
  - ≥6 → 只取前 6 个拼 3 行，**其余丢弃**（2026-11-27 的 7 个吉神只显示 6 个，"敬安"被吞）。
- 复刻若要"完整显示"，需改成可换行/可展开，否则与线上视觉不一致。

### 3.11 时辰表（12 列）

结构：`ll_time_jixiong`（`layout_huangli_item.xml:280-369`）= 左侧标签 `tv_time_yiji`（文本 `R.string.shichen` = `"时辰\n宜忌"`，16dp/#d03d3d）+ **12 个 `<include layout="@layout/layout_view_almanac_yiji">`**（`layout0..layout11`，各 `layout_width=0dp`、`weight=1`）。单元格模板只有三个 `TextView`：`tv_gan` / `tv_zhi` / `tv_bottom`（16dp/#333333，纵向居中）。

绑定（`AlmanacView.java:1052-1085`）：

```java
ArrayList<int[]> list = nongliManager.calDayTimeCyclical(y, m, d);  // 12 项 {时干支序号, 吉凶}
if (list.size() < 12) { ll_time_jixiong.setVisibility(8); return; }
for (int i = 0; i < 12; i++) {
  String gz = nongliManager.cyclicalm(list.get(i)[0]);   // "丙子"
  tv_gan.setText(gz.charAt(0)); tv_zhi.setText(gz.charAt(1));
  tv_bottom.setText(list.get(i)[1] == 1 ? "吉" : "凶");
}
```
- **只有查看"今天"时**，当前时辰那一列整列变红 `#d03d3d`（`:1065-1073` + `getCurrentOldTimeIndex()`，`:604-641`）。
- 单列点击/整行点击 → `TimeJiXiongActivity`（`:1351-1358`），那里才有 12 行"时干支 + 吉凶 + 冲煞 + 神煞方位 + 时辰宜忌 + 时段 23:00-00:59"的完整列表（`TimeJiXiongActivity.java:177-205`，行布局由 `g1` 适配器 + `layout_calendar_time_yiji` 提供）。
- 时辰宜忌查表：`huanglishichen(sc=i, gz=D%60)`，`searchTimeYiJi` 返回 `[yi, ji]`；空则显示「暂无」（`TimeJiXiongActivity.java:189-198`）。**主卡不显示时辰宜忌文字，只显示吉/凶。**

### 3.12 黄帝纪元

```java
// h1.java:30-37
public static String b(int y,int m,int d){ return "黄帝纪元" + e(c(y,m,d)+"") + "年"; }
public static int c(int y,int m,int d){ return (int) new CnNongLiManager().calGongliToNongli(y,m,d)[0] + 2697; }
// e(): 数字逐位转中文，位权数组 {"十","百","千","万","十","百","千","亿",...}
```
- 用**农历年**而非公历年（春节前后会差一年）。
- 2026 农历年 → `2026+2697=4723` → `四千七百二十三`，与截图一致。
- 坑：`e()` 对中间/尾部 0 的处理是"逐位补零"，如 4700 → `四千七百零零`，非标准中文数字；复刻若追求观感需自行修正。
- 点击 `huang_di_txt` → 白话页第 0 项「黄帝纪元」（`:1298-1307`）。

### 3.13 日期头（截图第 2、3、4 行）

```java
// setAlmanacData()  :967-1013
String week = getWeek(y,m,d);                       // R.array.zhouX → "周五"
sb.append(cyclicalm(arr[3]) + "年")                 // 丙午年
  .append(" ").append(cyclicalm(arr[4]) + "月")      // 己亥月
  .append(" ").append(cyclicalm(arr[5]) + "日")      // 乙巳日
  .append("[属").append(AnimalsYear(arr[0])).append("]")  // [属马]
  .append(" ").append(week)
  .append(" ").append("第" + intTo2String(getWeekOfYear(...)) + "周");
tv_year.setText(sb);                                 // 单行，可能被裁
// 大字农历：q1 私有区字形（iconfont）
sb3.append(arr[6]==1 ? "\ue699" : "").append(q1.f18804a[arr[1]-1]).append(q1.f18807d[arr[2]-1]);
```
- `getWeek`（`:675-702`）用 `Calendar.DAY_OF_WEEK` 映射 `R.array.zhouX` = 周日…周六。
- `getWeekOfYear`（`:705-716`）：`setFirstDayOfWeek(用户设置 ? 2 : 1)`、`setMinimalDaysInFirstWeek(1)`、取 `Calendar.WEEK_OF_YEAR`。2026-11-27 → 48（与 ISO 周号一致，实测 `date.isocalendar() = (2026, 48, 5)`）。
- 属相：`AnimalsYear(lunarYear) = Animals[(lunarYear-4)%12]`（`CnNongLiManager.java:34-36`）。
- 节气角标 `life_luck_jq_txt`：只有当"今天正好是节气当天"才显示 18×30dp 的 `jieqi_bg` 小竖条（`:996-1012`），值取 `jieqi[(m-1)*2]` 或 `+1`。
- **大字农历不是文本**：`q1.f18804a`（12 个月）与 `q1.f18807d`（30 天）是 `fonts/iconfont.ttf` 的私有区码点（`q1.java:6-12`），`ETAlmanacTextView` 只干换字体这件事。复刻应直接用「十月十九」汉字（若要 1:1 视觉，需从 APK 取该 ttf 或换等价字体）。

---

## 4. 六十甲子与建除十二神计算

### 4.1 年干支

`arr[3] = 农历年 − 1864`，`cyclicalm(i) = Gan[i%10] + Zhi[i%12]`（`CnNongLiManager.java:290-292`）。2026−1864=162 → `Gan[2]=丙`, `Zhi[6]=午` → 丙午。**以农历年为界（春节换年），不是立春。**

### 4.2 月建计数（`arr[4]`）与月支

`calGongliToNongli` 的两条分支（公历 y>2000 / y≤2000）用**累加计数器**表示月干支，不用公式：

```java
// CnNongLiManager.java:133-155（y>2000 分支；变量名已简化，原文用 jArr[4] / i14 / i15 / j10）
jArr[4] = 14; jArr[4] += 10;                            // base = 24
for (int yy = 2001; yy < y; yy++) jArr[4] += 12;        // 每年 +12
for (int mm = 1; mm < m; mm++)   jArr[4] += 1;          // 每月 +1
if (d >= getJieqi(y, (m-1)*2))   jArr[4] += 1;          // 过"节"再加 1
```
- 结构：`M = 24 + 12·(y−2001) + (m−1) + [d ≥ 本月节]`，模 60 得到月干支（2026-11：`24+300+10+1=335`，`335%60=35` → 己亥 ✓）。
- **月支 = M % 12**（335%12=11 → 亥）。**不要**再减 2：`(M−2)%12` 只用于 `jx`/`k()` 的错位索引（`(M−2)` 恰好等于"上一个月建"，是历史实现的偏移）。
- 节气边界：只判断**节**（`jieqi[(m−1)*2]`，即立春/惊蛰/清明/立夏/芒种/小暑/立秋/白露/寒露/立冬/大雪/小寒），中气不参与。所以"交节当天"就换月建 → 月建与农历月不对齐（农历十五也可能已经换月），这是与市面上"按农历月排建除"的 App 差异根源。
- 闰月：闰月不产生独立的月建，`[1]` 返回 `i18`（闰月时 `i18` 被 `i18--` 回退，靠 `arr[6]=1` 标记，`:199-221`），即闰四月仍算"四月"的月建。月历流里闰月日序靠 `arr[6]` 判断。

### 4.3 日干支（`arr[5]`）——绝对日序

```java
// CnNongLiManager.java:136,154,181（两条分支的绝对值不同，别混）
// y>2000 : daysFromEpoch = getGongliOneYearDays(2000) - 36;  jArr[5] = 29 + 累计天数
// y<=2000: daysFromEpoch = getGongliOneYearDays(minYear) - 31; jArr[5] = 40 + 累计天数
// 累计天数 = 整年天数 + 本年整月天数 + 日
```
- 所以 `arr[5]` 是**约 4 万~7 万的整数**，不是 0-59。`arr[5]%60` 才是干支序号，`arr[5]%12` 是日支，`arr[5]%10` 是日干。
- 实测 2026-11-27：`330 + Σ(2001..2025) + Σ(1..10 月) + 27 = 9792`，`arr[5] = 9821`，`9821%60 = 41` → 乙巳，`%12 = 5` → 巳 ✓。
- 复刻时**必须保留这两个魔法基数（36/31 与 29/40）**，否则整体偏移。

### 4.4 时干支（五鼠遁）

```java
// CnNongLiManager.java:58-90
int dGz = (int) arr[5] % 60;
int base = switch (dGz % 10) { case 0,5 -> 0; case 1,6 -> 12; case 2,7 -> 24; case 3,8 -> 36; default -> 48; };
for (int h = 0; h < 12; h++) list.get(h)[0] = base + h;   // → cyclicalm
```
- 即"甲己还加甲、乙庚丙作初、丙辛从戊起、丁壬庚子居、戊癸何方发、壬子是真途"；子时 = `base+0`。
- ⚠️ 不区分早晚子时（23:00–23:59 归当日），不处理跨日；`getCurrentOldTimeIndex()` 把 23 点映射到索引 0（子时）。
- 2026-11-27 日干乙 → base=12 → 丙子、丁丑、戊寅…与截图 `丙子、丁丑…` 一致。

### 4.5 建除十二神

- 名称索引：`建(0) 除(1) 满(2) 平(3) 定(4) 执(5) 破(6) 危(7) 成(8) 收(9) 开(10) 闭(11)`。
- 公式：`idx = (D − M%12) mod 12`（`d.f`，§3.8），等价于 `(日支 − 月支 + 12) mod 12`；`建` 日 = 日支与月支相同之日。
- **DB 的 `jx` = `idx + 2`**：`jx = (D − ((M−2)%12)) % 12`（`OtherDataDBManager.java:248`），与 `k()` 的错位数组同源。两者关系：`jx = (建除索引 + 2) mod 12`，2026-11-27 `idx=6 → jx=8`。
- 与节气的耦合：`M` 在交节当天 +1，月支随之变化，**建除会在交节当天整体前移一位**（这才是"建除与节气月不匹配"这一常见坑的真正来源：多数第三方库按农历月初换建，本 App 按节换建）。

---

## 5. 数据库使用方式

### 5.1 打包与打开

- 资产：`assets/etouch_ecalendar.zip`（429,312 B），内含**单个** `etouch_ecalendar.db`（10,736,640 B）。
- 解压：`MainActivity.java:416`
  ```java
  OtherDataDBManager.getInstance(ctx).close();
  cn.etouch.ecalendar.common.e1.b(getAssets().open("etouch_ecalendar.zip"), cn.etouch.ecalendar.common.i0.f5829a);
  ```
  `e1.b`（`common/e1.java:20-55`）是裸 `ZipInputStream` 逐 entry 写到目标目录，**不解压到 files/ 私有目录**，而是：
  `i0.f5829a = "storage/emulated/0/Android/data/cn.etouch.ecalendar/etouch/"`（`common/i0.java:16`，外置私有目录）。
- 打开：`OtherDataDBManager.java:42-55`
  ```java
  if (new File(i0.f5829a + "etouch_ecalendar.db").exists()) {
      f9659db = SQLiteDatabase.openDatabase(i0.f5829a + "etouch_ecalendar.db", null, 0); // OPEN_READONLY
  }
  ```
  只读打开、单例、`close()` 后可重开。文件缺失时所有查询返回 `"暂无"`（`:251-254`）。
- 版本表：`version(id, versioncode)`，实测 `1|42`（`getDbVersion()`，`:121-139`）。

### 5.2 表结构与规模（`.schema` 实测）

```sql
CREATE TABLE [huangli2012] (jx integer,gz integer,ji TEXT,yi TEXT,PRIMARY KEY (jx,gz));
CREATE TABLE huanglijixiong(id integer primary key autoincrement,jx integer,gz integer,js text,xs text);
CREATE TABLE huanglishichen(id integer primary key autoincrement,gz integer,sc integer,ji text,yi text);
CREATE TABLE huanglibaihua(key text,value text);
CREATE TABLE huangdaxianqian(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, num, qianNum, xiongJi,
        title, qianci, beijing, liunian, shiye, caifu, zishen, jiating, yinyuan, yiju, mingyu, jiankan, youyi);
CREATE TABLE festivalDetail2016(festival_name TEXT, festival_desc TEXT);
```
行数实测：`huangli2012=720`（12×60，无缺）、`huanglijixiong=720`、`huanglishichen=720`、`huanglibaihua=416`、`huangdaxianqian=100`、`festivalDetail2016=153`。

### 5.3 索引键计算与 SQL

| 方法 | 计算 | SQL（代码原文） | 位置 |
|---|---|---|---|
| `searchAlmanac(M,D)` | `jx=(D−((M−2)%12))%12`、`gz=D%60` | `query("huangli2012", {jx,gz,ji,yi}, " jx = "+jx+" and gz="+gz, ...)` | `:245-274` |
| `searchAlmanacYiJi(M,D)` | 同上 | 同上（月历流用，只取宜忌） | `:89-105` |
| `searchAlmanacJustYiJi(M,D)` | 同上 | 同上，返回 `String[]{yi,ji}` | `:310-342` |
| `searchJiXiongShen(M,D)` | `jx=(M+10)%12`（= 上一个月建）、`gz=D%60` | `query("huanglijixiong", {js,xs}, " jx = "+jx+" and gz="+gz, ...)` | `:345-386` |
| `searchTimeYiJi(D,sc)` | `gz=D%60` | `query("huanglishichen", null, " sc = "+sc+" and gz="+gz, ...)`（取 col4=yi, col3=ji） | `:389-420` |
| `getModernChinese(key)` | 词条名 | `query("huanglibaihua", {value}, " key = ? ", {key})` | `:209-228` |
| `getResultById(id)` | 签号 | `query("huangdaxianqian", c1.f100892h, "id=?")` | `:231-242` |
| `getFestivalDetails(name)` | 节日名 | `query("festivalDetail2016", {festival_desc}, " festival_name = ? ")` | `:187-206` |

> 注意：宜忌与吉凶神的 `jx` 公式**不同**（前者带 `−2` 错位，后者用 `(M+10)%12`）；`gz` 都是 `D%60`。字符串用拼接而非参数绑定，属 SQL 注入风格但输入全为 int。

### 5.4 实测查询样例（原文输出）

```bash
$ sqlite3 /tmp/ecal/etouch_ecalendar.db "select * from huangli2012 where jx=8 and gz=41;"
8|41|嫁娶 安葬|祭祀 解除 破屋 坏垣 求医 治病 馀事勿取

$ sqlite3 -line /tmp/ecal/etouch_ecalendar.db "select * from huanglijixiong where jx=9 and gz=41;"
   id = 582
   jx = 9
   gz = 41
   js = 天德 月恩 四相 驿马 天后 天仓 敬安
   xs = 月破 大耗 重日 勾陈

$ sqlite3 -line /tmp/ecal/etouch_ecalendar.db "select sc,yi,ji from huanglishichen where gz=41 order by sc;" | head
   sc = 0
   yi = 祈福 求嗣 出行 求财 嫁娶 安葬
   ji = 上梁 盖屋 入殓
```
- 宜/忌与截图**逐字一致**；吉神 7 个但主卡只显示前 6（见 §3.10）；凶神里的"勾陈"正好是本日值神（§3.3），交叉验证成立。
- 抽查 `gz=41` 的 12 个 `jx`，`js/xs` 各不相同，说明 `huanglijixiong` 的 `jx` 维度确实参与取值（并非冗余）。

### 5.5 `huanglibaihua` 的用途

- 键 = 黄历词条（吉神/凶神/建除/星宿/节气/神煞名），值 = 一段现代白话解释，如 `天刑 → "指上天的法则，天降的刑罚…"`、`八专 → "忌行军、出阵、安营。"`。
- 调用点只有两处：**白话页** `AlmanacModernChineseActivity`（把 `searchJiXiongShen` 的每个词、建除名、星宿名、冲煞、胎神、彭祖等逐个 `getModernChinese(word)` 补一段解释，`:320/:330/:353/:364/:377/:390/:402/:414/:426/:437`），以及**择吉结果详情弹层** `c2.java:550`（`tv_detail.setText(词 + "：" + 解释)`，即 `QueryYiJiActivity` 那条链路）。
- **不是**主卡的"点击词语弹解释"：主卡的点词交互没有走 baihua（点 chip / 八宫格一律跳整页，`AlmanacView.java:731-759`）。416 条覆盖不全，查不到返回 `""`（空行）。

### 5.6 `huangdaxianqian` 的用途

- 100 支黄大仙灵签，与黄历页**无数据耦合**：`ResultActivity` 用 `getResultById(qianId+"")` 取签文（`qianci/beijing/liunian/shiye/caifu/zishen/jiating/yinyuan/yiju/mingyu/jiankan/youyi` 12 段，`tools/wongtaisin/ResultActivity.java:194`），并参与上报（`:452`）与分享（`:706-726`，落地页 `https://yun.zhwnl.cn/daxian.html`）。
- 入口：深链 `zhwnl://tools/fortunetelling[?id]`（`manager/UtilsManager.java:878-903`，带 1-100 的 id 直接进结果页，否则进 `WongTaiSinActivity` 求签）+ `ETHuangDaXian` 广告类型（`tools/life/ETADLayout.java:496`、`:635`）。**黄历卡内没有它的固定入口。**

---

## 6. 网络 / 服务端依赖

| 用途 | 接口 | 参数 | 位置 |
|---|---|---|---|
| 音频（收听条点击） | `GET {H}/post/playDetail` | `start_time=<当日 0 点毫秒>`、`type=ALMANAC` | `AlmanacRoomModel.java:95-100`（`getAlmanac`）、`:170`（`getAlmanacInfo`） |
| 音频条文案 / 广告 | 孔雀广告位 31，key `almanac_audio_guide` | 曲库返回的 `AdDex24Bean.title` 直接当文案 | `AlmanacView.java:514-529`、`:491-511` |
| AI 问黄历 | `{H}/v1/chat/almanac`（`o0.b.U1`） | `yi/ji/taishen/date/wuxing/chongsha/pengzu/xingxiu/...` 十个字段 + 公共参数 | `AlmanacView.java:553-583`、`o0/b.java:756` |
| 传统内容流 | `AlmanacContentsFragment.loadCategories()`（`scopeNetLife`） | 分类 → ViewPager2 分页 | `AlmanacContentsFragment.java:271-282` |
| 语音房列表 | `AlmanacRoomModel.requestAlmanacRoomList` | `lastTime/pageSize` | `AlmanacRoomModel.java`（`REQUEST_ALMANAC_ROOM_LIST`） |
| 今日黄历解读卡 | `presenter.getAlmanacTodayInfo()`（广告位） | — | `AlmanacMainFragment.java:263-285` |

- 域名 `H = o0.b.f105601i`：默认 `https://client-lz.rili.cn/lizhi/api`，测试环境 `http://test-lz.zhwnl.cn/lizhi/api`（`o0/b.java:531`），运行时可能被配置中心覆盖（`common/helper/l.java:107`）。
- **黄历字段本身不依赖网络**：宜忌/五行/… 全部本地可算。断网只会缺广告、音频、AI 问题、内容流。
- 「今日宜忌，点击收听」的完整链路：
  1. `AlmanacAudioEntranceView` 默认文本 `"今日指南已更新，点击收听"`（`view_almanac_audio_entrance.xml:30-34`，`visibility=gone`）；
  2. attach 时异步取广告位 31 的 `almanac_audio_guide`，有数据则 `setAudioText(ad.title)` + `setVisibility(0)` + 扫光动画 + 首次手指引导（`AlmanacView.java:491-511`、`AlmanacAudioEntranceView.java:388-430`）；
  3. 点击 → `LoadingDialog` + `AlmanacRoomModel.getAlmanac(当日0点)`（`AlmanacAudioEntranceView.java:245-265`，日历字段被清零到 00:00:00）→ `PlayItemBean` → `AudioPlayLauncher.INSTANCE.launch(ctx, bean, AudioPlayType.ALMANAC, "huangli", false)`（同文件 `:87`）；
  4. 拿不到 `PlayItemBean`（无音频/接口失败）→ 回落到 `mJumpAction`，即 `AlmanacModernChineseActivity(from="huangli")`（`AlmanacView.java:139-157`）。
  5. 所以截图里那条橙色条的**文案是服务端下发的**，硬编码复刻时用「今日宜忌，点击收听」这类文案需自行决定。

---

## 7. 复刻要点

### 7.1 数据层三方案对比

| 方案 | 做法 | 优点 | 代价/风险 |
|---|---|---|---|
| A. 内嵌原 SQLite | 直接打包 `etouch_ecalendar.db`（10.7 MB），照抄 5 个查询 | 与线上**逐字**一致（宜忌词表/吉神凶神/时辰宜忌零风险）；改动最小 | 包体 +10.7 MB；SQL 是 `jx/gz` 两列复合键，必须原样复制两套 `jx` 公式；DB 只到 v42、内容截止 2025-10（`zip` 内 mtime 2025-10-15） |
| B. 导出 JSON | 把 4 张表导出成 `{ "huangli": {"8|41": {yi:[...], ji:[...]}}, "jixiong": {...}, "shichen": {...}, "baihua": {...} }` | 720+720+720 条 ≈ 1-2 MB；前端可直接按 `jx,gz` 取值；便于 diff | 需要自己写导出脚本（见下）；注意 `忌` 为空串、词表含空格切分要保留原顿号风格 |
| C. 纯算法生成 | 只保留 `d.java` 的常量表（纳音 30、值神 12、星宿 28、方位 5×10、胎神 12+5、彭祖 22、建除 12） | 体积几乎为 0；黄历"骨架"字段可算 | **宜忌/吉神/凶神/时辰宜忌无法算**（是 720 行专家数据，非公式），必须回落到 A/B |

**建议**：A + B 混合 —— 算法字段（五行/值神/冲煞/星宿/方位/胎神/彭祖/建除/黄帝纪元）用 §3 的公式现算（代码量 ~400 行），仅把 `huangli2012`/`huanglijixiong`/`huanglishichen`/`huanglibaihua` 导出为 JSON（压缩后 ~400 KB）。

导出脚本要点（可直接复用本文件 SQL）：
```sql
.mode json
SELECT jx, gz, yi, ji FROM huangli2012;           -- 宜忌
SELECT jx, gz, js, xs FROM huanglijixiong;       -- 吉神/凶神
SELECT gz, sc, yi, ji FROM huanglishichen;       -- 时辰宜忌
SELECT key, value FROM huanglibaihua;            -- 白话词条
```

### 7.2 坑清单（按踩坑概率排序）

1. **两套建除编码**：`d.f()` 用 `(D − M%12)%12` 得「破」，DB `jx` 用 `(D − ((M−2)%12))%12` 得 8，二者差 2。混用 → 宜忌全错但"看起来像对的"。
2. **`M` 不是月支**：`M%12` 才是。`M` 是 1900/2001 起的累计计数器（2026 年 ≈ 335），任何地方拿 `M` 当 0-11 用都会炸。
3. **`D` 不是 0-59**：是绝对日序（2026 年 ≈ 9821）。`D%60` 才是干支；`(D−6)%28` 才是星宿；`D%5/D%6` 才是胎神内外卦。若先把 `D` 归一到 0-59，`(D+4)−2M` 会变负 → 值神数组越界。
4. **节气换月建**：`d >= getJieqi(y,(m−1)*2)` 当天就 +1。与"农历月初换建"的库对比会整天错位；跨节当天尤其明显。
5. **闰月**：`arr[6]=1` 标记闰月，`arr[1]` 仍是本月序（闰四月 = 4），月建不额外 +1；月度列表渲染农历日时要按 `arr[6]` 区分。
6. **宜忌词表长度**：`huangli2012` 的 `yi` 最多 8~9 个词、`ji` 可能为空串；主卡 ChipGroup 自动换行，但 `tv_year`/吉神/凶神是**单行/限行**，吉神 >6 会被截断（§3.10）。
7. **分隔符**：全部是半角空格（`0x20`），不是 `\u000b`、不是全角空格。方位串 `&` + `—`（U+2014 长破折号），不是 `-`。
8. **时辰干支**：由**日干**推 12 时干（五鼠遁），不是由日支；23:00 归子时且不换日；`getCurrentOldTimeIndex` 的 `if (h>=23 && h<1)` 是死代码，实际靠末尾三元表达式兜底。
9. **时辰吉凶**是 6 条硬编码 12 位数组（按日支 `%12` 的偶奇取），换成"青龙明堂"推导会不一致 —— 必须原样搬运：
   ```
   0/6 : 1 1 0 1 0 0 1 0 1 1 0 0
   1/7 : 0 0 1 1 0 1 0 0 1 0 1 1
   2/8 : 1 1 0 0 1 1 0 1 0 0 1 0
   3/9 : 1 0 1 1 0 0 1 1 0 1 0 0
   4/10: 0 0 1 0 1 1 0 0 1 1 0 1
   5/11: 0 1 0 0 1 0 1 1 0 0 1 1
   ```
10. **方位图标**：黄历卡的罗盘是**静态 PNG**（`huangli_img_luopan`），四角标的图标是 `layout_huangli_luopan_item` 的两个 TextView（16dp/#C28237 名 + 15dp/#333 值），不是图片；真正的罗盘页才需要 8 方位定位 + 传感器平滑（§1.5）。
11. **值神 = 黑道时**，`huanglijixiong.xs` 里通常会再出现同名凶神（如"勾陈"），要检查是不是重复渲染。
12. **黄帝纪元**用农历年 + 2697，且中文数字转换是非标准的"逐位补零"实现。
13. **大字农历是字体字形**（iconfont 私有区），不是文字；直接抄字符串会得到 `\ue687\ue685` 这种不可读字符。
14. **`setAlmanacTime` 有幂等短路**（同日期直接 return）：如果复刻时把"回到今天"也走这个入口，日期未变时不会刷新任何内容（线上就是如此，`btn_jin` 因此先置 `setVisibility(8)` 再另起线程刷广告）。
15. **`searchAlmanac` 的 `jx` 可能为负**：`(D − ((M−2)%12))` 在 `M%12 ∈ {0,1}` 时内层为负、且 `D` 很小时（1900–1901 交界）会得到负 `jx` → 查不到 → 显示「暂无」。复刻建议统一用 `((x % 12) + 12) % 12` 归一，但要注意这会与线上在极早期日期上的表现不同。

---

## 8. 与截图对照（2026-11-27，乙巳日）

| 截图元素 | 提供者 | 实测/公式结果 |
|---|---|---|
| 顶部 Tab「黄历 / 好运」 | `R.array.almanac_fortune_type` + `WeCommonNavigator`（19sp，白 80%→白） | 两页 ViewPager |
| 「2026年11月27日」 | `title_gtime`（14dp，`getString` 拼接，补零到两位） | `refreshTime()`，`:935-963` |
| 大字「十月十九」 | `tv_date`（41dp/#d03d3d，iconfont 字形） | `arr[1]=10, arr[2]=19` → `q1.f18804a[9]+q1.f18807d[18]` |
| 「丙午年 己亥月 乙巳日」 | `tv_year`，`cyclicalm(arr[3]/[4]/[5])` | 162→丙午；335→己亥；9821→乙巳 |
| 「[属马]」 | `AnimalsYear(arr[0])` | `(2026−4)%12=6` → 马 |
| 「周五」 | `getWeek` + `R.array.zhouX` | `DAY_OF_WEEK=6` → 周五 |
| 「第48周」 | `getWeekOfYear`（`WEEK_OF_YEAR`, minDays=1） | 48（`isocalendar` 亦为 48） |
| 宜 chips（7 个） | `huangli2012.yi` → `tx_yi`，13sp 绿 #389929、1px 描边 4dp 圆角 | `祭祀 解除 破屋 坏垣 求医 治病 馀事勿取` |
| 忌 chips（2 个） | `huangli2012.ji` → `tx_ji`，13sp #444444 | `嫁娶 安葬` |
| 橙色条「今日宜忌，点击收听」 | `audioEntranceView`（40dp，`huangli_img_btn` 底，白字 14dp） | 文案来自广告位 31 的 `title`（§6） |
| 卡片「黄帝纪元四千七百二十三年」 | `huang_di_txt` + `h1.b()` | `2026+2697=4723` → `四千七百二十三` |
| 五行 | `ll_wuxing` ← `d.k(335,9821).split(" ")[0]` | `覆灯火`（纳音覆灯 + 火） |
| 值神 | `ll_zhishen` ← `d.h(335,9821)` | `(9825−70)%12=11` → **勾陈** |
| 冲煞 | `ll_chongsha` ← `d.b(9821)` | `冲猪 煞东`（完整版 `冲猪(己亥)煞东`） |
| 星宿 | `ll_xingxiu` ← `d.m(9821)` 前 3 字 | `(9821−6)%28=15` → `娄金狗` |
| 中间罗盘图 | 静态 `@drawable/huangli_img_luopan` 65dp | 无数据绑定 |
| 财神 / 喜神 / 福神 / 阳贵 | `ll_dirct_*` ← `d.o(9821)` `&` 分项取 `—` 右侧 | 日干乙(k=1)：西南 / 西北 / 西南 / 西南 |
| 今日胎神 | `ll_taishen` ← `d.j(9821)` | 碓磨床房内东（区间 40≤41<45） |
| 建除十二神 | `ll_shieshen` ← `d.f(335,9821)` | `(9821−11)%12=6` → **破日** |
| 彭祖百忌（4 行） | `ll_pengzu` ← `d.g(9821)` 两句各劈两半 | 乙不栽植 / 千株不长 / 巳不远行 / 财物伏藏 |
| 吉神宜趋（3 行 6 个） | `ll_jishen` ← `huanglijixiong.js` jx=9,gz=41 | 天德 月恩 / 四相 驿马 / 天后 天仓（第 7 个「敬安」被截） |
| 凶神宜忌（3 行 6 个） | `ll_xiongshen` ← `.xs` | 月破 大耗 / 重日 勾陈（共 4 个，铺 2 行） |
| 时辰表「丙子、丁丑…」 | `calDayTimeCyclical`（五鼠遁）+ `huanglishichen`（仅详情页用） | 乙日 → 丙子 丁丑 戊寅 己卯 庚辰 辛巳 壬午 癸未 甲申 乙酉 丙戌 丁亥；吉凶取自日支巳(5)模式 `0 1 0 0 1 0 1 1 0 0 1 1` |
| 时辰红色高亮 | 仅"今天"且 `getCurrentOldTimeIndex()` 命中 | 非今天时全列 #333333 |
| 「查看白话文」 | `ll_almanac_fanyi` 35dp，`icon_huangli_book` + 15dp/#A34E1D | 跳白话页（11 个分区：黄帝纪元/宜忌/冲煞/值神/五行/吉神/凶神/胎神/彭祖/建除/星宿，`AlmanacModernChineseActivity.java:73`） |

---

## 附：本文新增/复核过程中实际执行的关键命令

```bash
sqlite3 /tmp/ecal/etouch_ecalendar.db ".tables"
sqlite3 /tmp/ecal/etouch_ecalendar.db ".schema huangli2012"
sqlite3 /tmp/ecal/etouch_ecalendar.db "select count(*) from huangli2012; select count(*) from huanglijixiong;
                                      select count(*) from huanglishichen; select count(*) from huanglibaihua;"
sqlite3 /tmp/ecal/etouch_ecalendar.db "select * from huangli2012 where jx=8 and gz=41;"
sqlite3 /tmp/ecal/etouch_ecalendar.db "select jx,gz,js,xs from huanglijixiong where gz=41 order by jx;"
sqlite3 /tmp/ecal/etouch_ecalendar.db "select sc,yi,ji from huanglishichen where gz=41 order by sc;"
sqlite3 /tmp/ecal/etouch_ecalendar.db "select * from version;"          # → 1|42
unzip -l raw/assets/etouch_ecalendar.zip                                # → etouch_ecalendar.db 10736640 B
grep -n "onTouch\|GestureDetector\|onFling" .../AlmanacView.java        # → 无命中（无手势改日期）
sed -n '36p' com/huawei/openalliance/ad/views/PPSLabelView.java | xxd    # → Code = " " (0x20)
```
