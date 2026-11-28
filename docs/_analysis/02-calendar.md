# 02 · 「日历」Tab（首页月历页）实现分析

目标：`cn.etouch.ecalendar` v10.1.0（中华万年历），jadx 全量反编译产物。
目的：为「用现代技术栈复刻该页面」提供可实现的事实依据。

**证据路径约定**（下文所有引用均相对于 `jadx_out/`）：

| 前缀 | 实际路径 |
|---|---|
| `sources/…` | `jadx_out/sources/…`（Java 反编译） |
| `resources/…` | `jadx_out/resources/…`（解码后的 manifest / res） |
| `assets/…` | `raw/assets/…`（未压缩 assets） |

**反编译局限声明**：`MyMonthView.initShowData()`（约 830 行）在 jadx 中被大量 `Code duplicated` 折叠，分支出现多份互相塌缩的副本，个别条件（尤其 `sub_catid == 998/999` 的取舍）无法 100% 还原。本文凡遇此类点，只写"代码中可确认的主干"，并明确标注"未完全确认"。

---

## 1. 页面结构与视图层级

### 1.1 顶层容器：`fragment_ecalendar2.xml`

`resources/res/layout/fragment_ecalendar2.xml`（220 行）根节点是自定义下拉刷新容器：

```xml
<cn.etouch.ecalendar.common.customviews.PullToRefreshImageBg
    android:id="@+id/root_parent" android:paddingBottom="50dp">   <!-- :2-6 -->
  <RelativeLayout android:id="@+id/linearLayout3">                <!-- :7-11 -->
    <RelativeLayout android:id="@+id/calendar_toolbar_layout"     <!-- :13-15 -->
        android:layout_height="@dimen/titlebar_height"/>          <!-- 46dp -->
    …
  </RelativeLayout>
  <cn.etouch.ecalendar.common.VerticalPagerView                   <!-- :192-196 -->
      android:id="@+id/verticalPagerView"
      android:layout_below="@+id/linearLayout3"/>
</cn.etouch.ecalendar.common.customviews.PullToRefreshImageBg>
```

要点：

- 根容器 `PullToRefreshImageBg`：`android:paddingBottom="50dp"` 给底部 4 Tab 导航让位（`fragment_ecalendar2.xml:4`）；底部 Tab 高度 `common_len_125px = 62.5dp`（`resources/res/layout/layout_main_tab_calendar.xml:4` + `resources/res/values/dimens.xml`，见 §1.5）。
- `linearLayout3` 的顶部 padding 由代码注入状态栏高度：`rl_toplayout.setPadding(0, q.d(activity), 0, 0)`（`sources/cn/etouch/ecalendar/ECalendarFragment.java:2262`），即导航栏是「沉浸式」，绘制在状态栏之下。
- 真正承载「月历」的是 `verticalPagerView` 这个 `VerticalPagerView`，它的子 View 是**运行时 addView 进去的**，XML 里没有任何日历格子。

### 1.2 导航栏（`calendar_toolbar_layout`）子 View 一览

| id / 类型 | 作用 | 证据 |
|---|---|---|
| `ivDailyFortune` (ImageView, 高 28dp) | 左侧运营位图标（默认 `gone`），由服务端 `HeaderLeftConfig` 下发 icon URL，Glide 加载 | `resources/…/fragment_ecalendar2.xml:16-25`；`sources/…/ECalendarFragment.java:1892-1904` |
| `rl_toutiao_img` (`ETADLayout`)+`iv_toutiao_img`(24dp)+`ccv_toutiao`(红点) | 左侧「头条/视频」运营位（默认 `gone`） | `fragment_ecalendar2.xml:26-50` |
| `calendar_left_banner` (`Banner`)+`ccv_banner_left` | 左侧轮播广告位（默认 `gone`） | `fragment_ecalendar2.xml:51-68` |
| `LinearLayout02` → `textView_year` + `tv_arrow_down`(`ETIconButtonTextView`, buttonType=36) | 中间标题「2027年03月 ▾」，点击弹出日期选择器 | `fragment_ecalendar2.xml:69-96`；点击逻辑 `ECalendarFragment.java:2376-2385` |
| `ivUgcAdd` (ImageView, `@drawable/icon_home_notehub`) | 右侧「+」按钮 → `UGCDataAddActivity`（记一笔/添加日程） | `fragment_ecalendar2.xml:97-106`；`ECalendarFragment.java:2396-2409` |
| `main_backToday_Button01` (`ETIconButtonTextView`, buttonType=18) | 右侧「今」按钮；查看今天时 `invisible`，否则 `visible` | `fragment_ecalendar2.xml:107-114`；显隐逻辑 `ECalendarFragment.java:669-708`；点击 `:2410-2435` |
| `rl_img`+`iv_img`+`ivRecallPrivilege`+`ccv_point_ad` | 另一运营位（召回/装扮），与「今」互斥 | `fragment_ecalendar2.xml:115-149`；`ECalendarFragment.java:670-673` |
| `feed_toolbar_layout`（`gone`） | 信息流模式下的第二套标题栏（返回日历 + 日期） | `fragment_ecalendar2.xml:151-178` |

**注意（对截图的修正）**：该工具栏内**没有任何 TextView 显示左侧文字标题**——左侧槽位只有 `ImageView` / `Banner` / `ETADLayout`。截图中「左侧养生图标 + 标题」若确实存在文字，则要么是图标图片本身含文字，要么来自 Activity 层（非本 Fragment）。此处**未确认**。

标题文本格式：`nowView_year + "年" + intTo2String(nowView_month) + "月"`，字体为 assets 中的 `etouch_cg.ttf`（`ECalendarFragment.java:1078`、`:2259`）→ 复刻时需注意是**字重偏细的中文美术字**，月份补零两位。

### 1.3 月历页（Pager 第 0 屏）：`main_monthview2.xml`

`sources/cn/etouch/ecalendar/h0.java:415-448` 中 `h0`（月历页控制器）inflate 了 `R.layout.main_monthview2`：

| View | 作用 | 证据 |
|---|---|---|
| `luck_list_layout`(`RelativeLayout`) + `calendar_type_view`(RecyclerView, 横向 `LinearLayoutManager`) + `calendar_luck_share_img` | 「查吉日」选择条（嫁娶/纳采/开市/…）+ 分享按钮；**仅 `calendarMode==4` 时可见** | `resources/…/main_monthview2.xml:7-32`；`h0.java:427-435`、`:745-762` |
| `calendar_line_view` | 1px 分割线 `#EAEAEA` | `main_monthview2.xml:33-37` |
| `weektitleview` (`WeekTitleView`, 高 18dp, paddingTop 6dp) | 星期行（自绘 7 等分文字） | `main_monthview2.xml:41-45`；`sources/cn/etouch/ecalendar/common/WeekTitleView.java:37-89` |
| `iv_calendar_bg` (`ETNetworkImageView`) | 皮肤背景图（仅 `bg_skin_` 皮肤显示） | `main_monthview2.xml:46-51`；`h0.java:742-750` |
| `myflowview` (`MyFlowViewHorizontal`) | **横向翻月 Pager**，内含 3 个 `MyMonthView` | `main_monthview2.xml:52-56`；`h0.java:439-441` |

`MyMonthView` 是 `RelativeLayout` 子类，但**所有格子都是 Canvas 自绘**：`dispatchDraw()` → `drawCalendarRow()`（`sources/cn/etouch/ecalendar/common/MyMonthView.java:2372-2401`、`:545-562`）。

### 1.4 关键更正：没有 `item_*.xml` 月格布局

任务线索中假设存在「月历网格单元 item 布局」，**实测不存在**。`resources/res/layout/` 下与本页相关的 `item_*` 只有 `item_calendar_func.xml`、`item_calendar_mode.xml` 等设置/功能项，与月格无关。月格完全由 `MyMonthView` 的 Canvas 绘制完成：

- 格子几何：`cellWidth = (viewWidth - 2*2dp)/7`，`cellHeight = 320dp / 行数`（`MyMonthView.java:2381-2386`，`MONTH_HEIGHT=320` 见 `:43`）。
- 每格文字/图标均由 5 个 `Paint` 轮换着色绘制（`paint1`=公历、`paint2`=农历、`paintToday`、`paintSelect`、`mUgcPointPaint`，初始化见 `:209-280`）。

> 复刻含义：这一页**不是 RecyclerView + item 布局**，而是「一块画布 + 一次 dispatchDraw 画 42 格」。选 DOM/Compose 实现时要自行决定：是沿用逐格绘制（Canvas/CustomPaint，性能最好、命中测试需自己算），还是改用 42 个格子组件（可访问性/动画更好，但要注意 6 行 × 每格 3+ 元素的重绘成本）。

### 1.5 底部 4 Tab

- Tab 容器：`MainTabLayout`（`sources/…/module/main/component/widget/maintab/MainTabLayout.java:33-40` 定义 `TAG_CALENDAR/TAG_HUANGLI/TAG_TODAY/TAG_TOOLS/TAG_MINE/TAG_VIP/TAG_WEATHER/TAG_AUDIO_PLAY`），布局 `R.layout.layout_main_tab`（`:552`）。
- 单个 Tab：`layout_main_tab_calendar.xml`（`ETNetworkImageView` + 文字，`common_len_125px` 高）。
- Tab 集合是**服务端/AB 可配**（`MainTabLayout.java:484-508` 按 tag 逐个 setTabStatus）→ 截图中「4 个 Tab」的具体组合**未确认**，代码可确认的候选为 日历/黄历/天气/我的/今日/VIP/音频。

### 1.6 月历页下方的「日页」= `VerticalPagerView` 第 1 屏

`VerticalPagerView` 纵向分两屏：0=月历屏，1=「今日/黄历」内容屏（见 §2.4）。内容屏结构：

```text
p0 (day page controller)                    sources/…/widget/p0.java:395-420
└─ FrameLayout  layout_main_data_list.xml
   ├─ share_content_layout (FrameLayout, gone)
   └─ list (OuterListView / ListView)      ← ListView，不是 RecyclerView
      ├─ header: 1px View
      ├─ header: v.p()  「星期行 + 周历条」  (flip_week_view)
      ├─ header: Life_JiluNoticeCard_item
      └─ adapter = t1.a                     （sources/t1/a.java:223-345）
         ├─ type 0 → LifeTimeLineAlmanacWeatherNewCard   ← 「黄历摘要卡」
         ├─ type 1 → MainCardScrollview                  ← 服务端配置的卡片流
         └─ type 2 → HomeWeatherFunctionCardView         ← 「天气功能卡」
```

证据：`sources/cn/etouch/ecalendar/module/calendar/component/widget/p0.java:397-420`；适配器 `sources/t1/a.java:223-345`。

> ⚠️ 命名冲突提醒：**存在两套 `type` 编号**。① ListView 适配器 `t1.a` 的 `type 0/1/2`（摘要卡 / 卡片流 / 天气功能卡）；② `MainCardScrollview` 内部 `CalendarCardBean` 的 `type 1..29`（工具/时辰宜忌/日月/…）。两者互不相干，复刻时建议改名（如 `section` 与 `cardKind`）。

`MainCardScrollview` 的卡片类型（`sources/…/widget/MainCardScrollview.java:101-290`，共 29 种）：

| type | 卡片 | type | 卡片 |
|---|---|---|---|
| 1 | `CalendarToolsCard`（工具宫格，`layout_calendar_tools_card.xml`） | 17 | `CalendarWeatherTrendCard`（天气趋势） |
| 2 | `CalendarTimeYiJiCard`（时辰宜忌） | 18 | `CalendarDataRemindCard` |
| 3 | `CalendarSunMoonCard`（日月） | 22 | `CalendarQuestionCard` |
| 4 | `CalendarTrafficLimitCard`（限行） | 23 | `CalendarArticleCard` |
| 5 | `CalendarFestiveHomeCard`（节日） | 24 | `CalendarHealthCalendarView`（健康日历） |
| 6 | `CalendarAstroCard`（星座） | 27 | `CalendarFortuneCard`（每日运势） |
| 10 | `CalendarHistoryTodayCard`（历史上的今天） | 28 | `CalendarBannerCard` |
| 11 | `CalendarActivityRemindCard` | 29 | `CalendarShiliWellnessCard`（时历养生） |
| 12/13 | 广告卡 | 14/15/16 | 编辑卡/签到/话题 |

> 「实用工具」宫格 = type 1 `CalendarToolsCard`（`layout_calendar_tools_card.xml` 内 `poff_ad_grid_view` + `poff_ad_title_tv` + `tools_more_txt`）。
> 「天气小卡」= type 2 `HomeWeatherFunctionCardView`；「仅可查询40天内天气」文案常量 `str_empty_weather_tip`（`resources/res/values/strings.xml:3233`）。

---

## 2. 关键类与调用链

### 2.1 类清单

| 类 | 角色 | 证据 |
|---|---|---|
| `ECalendarFragment` (3135 行) | 日历 Tab 的 Fragment；持有导航栏 + `VerticalPagerView`；转发日期选中事件 | `sources/cn/etouch/ecalendar/ECalendarFragment.java:105`（类声明） |
| `h0` (821 行) | **月历页控制器**（不是 View）：持有 `main_monthview2` 根 View、`WeekTitleView`、`MyFlowViewHorizontal`、3 个 `MyMonthView`、吉日 chips | `sources/cn/etouch/ecalendar/h0.java:415-448` |
| `MyMonthView` (3662 行) | **月格画布**：数据 → 42 格文字/颜色/图标，自绘 + 手势命中 | `sources/…/common/MyMonthView.java:38` |
| `MyFlowViewHorizontal` (459 行) | 横向 3 页无限 Pager（`Scroller` 手写，非 ViewPager） | `sources/…/common/MyFlowViewHorizontal.java:21` |
| `WeekTitleView` (111 行) | 星期行自绘 View，支持周日起/周一起 | `sources/…/common/WeekTitleView.java:12` |
| `VerticalPagerView` (707 行) | 纵向两屏（月历屏 ↔ 日页屏）翻页容器，兼「周历条吸附」 | `sources/…/common/VerticalPagerView.java:18` |
| `v` (626 行) | 「星期行 + 单周日期条」组件（`flip_week_view`），月历屏与日页共用/吸附 | `sources/…/common/v.java:351-375` |
| `CnDayBean` | 单个日期的数据模型（公历/农历/节气/数九/休班/日程） | `sources/cn/etouch/ecalendar/bean/CnDayBean.java:22-110` |
| `n` | 月数据装配器（农历 + 节气 + 节日 + 日程 + 休班） | `sources/…/common/n.java:690`、`:816-830` |
| `ApplicationManager` | 月数据缓存/异步加载/补位 | `sources/…/common/ApplicationManager.java:1581-1595`、`:1364-1398` |
| `p0` + `t1.a` | 日页 ListView 控制器 + 适配器 | `sources/…/widget/p0.java:390-420`、`sources/t1/a.java:223` |
| `LifeTimeLineAlmanacWeatherNewCard` | 黄历摘要卡（含 4 个可翻转子卡：黄历/天气/月相/吉日） | `sources/…/tools/life/LifeTimeLineAlmanacWeatherNewCard.java:477`、`:1050-1092` |

### 2.2 创建时序（`init()`，不是 `onCreateView`）

`ECalendarFragment.onCreateView()` 只是把 `init()` 里造好的 `rootView` 返回（`ECalendarFragment.java:2522-2528`）；真正的构建在 `init()`（`:2229-2330`）。关键行：

| 步骤 | 代码 | 行号 |
|---|---|---|
| inflate 布局 | `LayoutInflater.from(mActivity).inflate(R.layout.fragment_ecalendar2, null)` | `:2250-2251` |
| 绑定下拉刷新 | `PullToRefreshImageBg root_parent` + `setOnRefreshListener` | `:2252-2255` |
| 绑定标题 | `textView_year` + `etouch_cg.ttf` | `:2258-2259` |
| 状态栏 padding | `rl_toplayout.setPadding(0, statusBarHeight, 0, 0)` | `:2262-2263` |
| 绑定「今」按钮 | `main_backToday_Button01` → `btn_backToToady` | `:2264-2266` |
| 绑定纵向 Pager | `VerticalPagerView verticalPagerView` + `setOnPageChangeListener` | `:2267-2268` |
| 建月历页 | `new h0(activity, true, listener, y, m, d)` | `:2274-2276` |
| **月历页入 Pager** | `myMonthView.q().setTag("month");` `mVerticalPagerView.addView(myMonthView.q());` | `:2277-2279` |
| 建周历条 v2 | `new v(…, false)` → `flipWeekView2` | `:2281-2282` |
| 建日页 | `new p0(activity, listener, flipWeekView2, fm)` | `:2283` |
| **日页入 Pager** | `p0.e().setTag("day"); addView(day)` | `:2284-2286` |
| 建吸附周历条 | `new v(…, true)` → `flipWeekView`，`setFlipWeekView` | `:2290-2294` |

> 两份 `v` 实例（`flipWeekView` / `flipWeekView2`）是同一组件的两种用途：一份作为 ListView 的 header（随内容滚走），一份作为 Pager 的浮层（吸附在月历屏底部）。见 `p0.java:404-407`（`addHeaderView(flipWeekView2.p())`）与 `ECalendarFragment.java:2290-2294`。

### 2.3 月视图 Pager：`MyFlowViewHorizontal`（横向，3 页环形）

**没有「月 ViewPager 适配器」类**。它是手写的 `LinearLayout + Scroller`，固定 3 个同类型子 View，靠 `tag`（-1/0/+1）表示「相对当前页的月偏移」：

```java
// sources/…/common/MyFlowViewHorizontal.java:217-225
public void addItemView(View view, View view2, View view3) {
    view.setTag(-1); view2.setTag(0); view3.setTag(1);
    addView(view, lp); addView(view2, lp); addView(view3, lp);
}
```

- `getPreView()=getChildAt(0)`、`getNowSelectView()=getChildAt(1)`、`getNextView()=getChildAt(2)`（`:247-258`）。
- 翻页后 `OnScrollEnd()` 把滑出去的那页 `removeView` → `setTag(±1)` → `addView` 到另一端，形成环形复用（`:84-110`）。
- `h0.d()` 一次性创建 3 个 `MyMonthView` 并 `addItemView`（`h0.java:574-592`）。
- 翻页回调 `MyFlowViewHorizontal.a.a(boolean)` → `h0.B`（`h0.java:112-198`）：对「下一页」调 `m(y,m)`（下月）、对「上一页」调 `n(y,m)`（上月），各自走 `ApplicationManager.S(y, m, cb, handler, true)` 拉数据，回调里 `((MyMonthView)getNextView()).setData(list, 1)`（`h0.java:434-436`、`:608-618`）。
- 分页阈值：`changePageDistance = 30dp`（`:71`），松手位移超过阈值即翻页（`:341-360`）。

### 2.4 `VerticalPagerView`：**纵向翻的不是「月」，是「月历屏 ↔ 日页屏」**

这是对已知线索的更正。`VerticalPagerView` 只有两个屏位（`mCurScreen` 0/1），纵向滚动位置 = `theMaxScrollHeight = theMonthViewNowHeight - theFlipWeekViewHeight`：

```java
// sources/…/common/VerticalPagerView.java:365-375  onLayout
View month = findViewWithTag("month");  month.layout(0, 0, viewWidth, theMonthViewNowHeight);
View day   = findViewWithTag("day");    day.layout(0, theMonthViewNowHeight - theFlipWeekViewHeight,
                                                  viewWidth, theMonthViewNowHeight + viewheight);
```

- 高度：`theMonthViewNowHeight = 320dp + 星期行28dp (+ 吉日模式 48dp)`（`:632-648`）；`theFlipWeekViewHeight = 74dp`（`:633`）。
- 也就是说「日页」被上移 74dp 与月历屏重叠 —— 那 74dp 就是吸附的「星期行 + 周历条」。
- `scrollToScreen(0/1)` 用 `Scroller` 动画，时长按距离比例（80–350ms）（`:651-701`）。
- 翻到第 1 屏时若存在「运势卡」（`hasFortuneCard()`，卡片 id 27）则显示吸附条的额外位（`:179-183`、`:84-92`）。

> 复刻含义：主交互是「上滑月历收成一条周历 + 露出黄历内容」的经典结构。三套滚动（横向翻月 / 纵向两屏 / 列表内滚）互相拦截，是最容易翻车的地方，需按 `getIsCanFlip()`（`:143-176`）与 `onListScroll`（`:388-407`）的优先级重写。

### 2.5 月份切换的 4 条路径

| 入口 | 行为 | 证据 |
|---|---|---|
| 左右滑 `MyFlowViewHorizontal` | 相邻月数据按需加载，滑动即换页 | `h0.java:112-198`；`MyFlowViewHorizontal.java:341-360` |
| 点击「上月/下月」的补位日期 | `if (day > 15) scrollToNextScreen() else scrollToPreScreen()`（用日期在格中的位置判断方向） | `h0.java:277-286`（`e.a(int)` 内） |
| 点标题「2027年03月 ▾」 | 弹 `CalendarHomeDatePickerDialog` 选择年月日 | `ECalendarFragment.java:2376-2385`、`:1915-1954` |
| 点「今」 | 归位到今天 + 收起按钮 + 刷新 | `ECalendarFragment.java:2410-2435` |

周起始日变更会重建刷新：`h0.F()` → `WeekTitleView.setWeekFirstDay(0/1)`（`h0.java:527-533`）；`ECalendarFragment.doOnResume()` 中检测 `myPreferences.o0()` 变化（`:1125-1130`）。

### 2.6 点击日期的行为（不是跳详情页）

链：`MyMonthView.onSingleTapUp` → `MyMonthView.b.a(index)` → `h0.C`（`h0.java:341` 的 `new e()`）→ `ECalendarFragment.l.b(...)`。

1. **命中测试**（无子 View，纯坐标计算，向上取整）：
   ```java
   // sources/…/common/MyMonthView.java:3445-3448
   int col = (x / (int) cellWidth) + (x % (int) cellWidth > 0 ? 1 : 0);
   int row = (y / (int) cellHeight) + (y % (int) cellHeight > 0 ? 1 : 0);
   int index = (row - 1) * 7 + col;   // 1-based
   ```
2. 若是**本月**日期：更新 `nowView_date`，`invalidate()`（只重绘高亮），再回调 `b.a(index)`（`:3456-3462`）。
3. 若是**补位（相邻月）**日期：不选中，回调 `b.b(index)`（`:3453-3456`），由 `h0.e.a()` 判断翻页。
4. `h0.e.a(index)`（`h0.java:251-331`）：
   - 与当前选中相同 && 同月 → 走「二次点击」分支：交给广告 (`k0.q()`) / 详情入口（`k0.t(ctx).w(y,m,d)`）。
   - 跨月 → `setDate()` + `scrollToNextScreen()/scrollToPreScreen()`。
   - 同月不同日 → `f9269o.b(1, 1, y, m, d, 干支, 月名, 日名)` 通知 Fragment。
5. `ECalendarFragment.l.b()`（`:645-762`）：
   - 更新 `nowView_year/month/date`；`controlPageIndexShow()` 刷新标题（`:1078`）。
   - 与今天比较 → 显示/隐藏「今」按钮、切换右侧运营位（`:653-708`）。
   - `mainDataListView.c(y, m, d, true)` 刷新日页内容（`:717`）；同时 `flipWeekView.z(...)`（`:721`）。
6. **长按**：`Vibrator(100ms)` + `MyMonthView.c.a(index)` → `h0.E`（`:341` 附近 `new f()`），用于「长按记一笔」类入口（`MyMonthView.java:3395-3415`）。

> 结论：点击日期**留在本页**，只切换选中态并刷新下方黄历内容；不存在「跳到日期详情 Activity」的主路径（`k0.t(...).w(...)` 是「二次点击同一日期」的广告/详情兜底，是否命中取决于配置，未完全确认）。

### 2.7 数据加载链（本地为主）

```text
h0.c(y,m,d)                                    h0.java:554-571
└─ ApplicationManager.S(y, m, cb, handler, true) ApplicationManager.java:1581-1595
   ├─ 命中缓存 m<String yyyyMM, List<CnDayBean>>
   └─ 未命中 → 线程池执行 i(...) → n.c(ctx, y, m, false, true)  n.java:690-806
        ├─ CnNongLiManager.calNongliByMonth(y,m)        农历整月
        ├─ CnNongLiManager.getJieqi(y, idx*2 / idx*2+1) 本月两个节气
        ├─ HolidaysUtils.determinTheDayIsHoliday(...)   休/班
        └─ CnJieQiManager.getShuJiuOrShufu(day)         数九/三伏
   回调 J(y, m, list, flag) → 前后补位（相邻月真实日期）    ApplicationManager.java:1364-1398
   → MyMonthView.setData(list, date)                       MyMonthView.java:3511-3527
```

---

## 3. 月历渲染规则

### 3.1 数据模型：`CnDayBean` 字段语义

字段名被混淆成 `f46xx`，语义由赋值处确定（`sources/…/common/n.java:737-770`）：

| 字段 | 含义 | 证据 |
|---|---|---|
| `f4642a` | 公历年 | `n.java:737` |
| `f4643b` | 公历月 | `n.java:738` |
| `f4644c` | 公历日（`<=0` 视为空占位） | `n.java:740` |
| `f4645d` | 星期名（星期日…） | `n.java:742` |
| `f4646e` | 星期序号 `Calendar.DAY_OF_WEEK - 1`（0=周日） | `n.java:741` |
| `f4647f` | 农历年 | `n.java:743` |
| `f4648g` | 农历月（1-12，闰月同月号） | `n.java:744` |
| `f4649h` | 农历日（1-30） | `n.java:745` |
| `f4651j` | 农历月名（含「闰」前缀，如「闰四月」） | `n.java:752-755` |
| `f4652k` | 农历日名（初一…三十） | `n.java:755` |
| `f4653l` / `f4654m` / `f4655n` | 年 / 月 / 日 干支（`cyclicalm`） | `n.java:757-759` |
| `f4659r` | 是否闰月（由 `calGongliToNongli[6]`） | `n.java:746` |
| `f4661t` | 节气名（仅节气当天非空） | `n.java:764-770` |
| `f4662u` / `f4663v` | 数九/三伏 标题（如「二九」）/ 明细（如「二九第3天」） | `n.java:816-825` |
| `f4664w` | 休班标记：`0`=休、`1`=班、`-1`=无 | `n.java:792`（`HolidaysUtils.determinTheDayIsHoliday` + `q0.f`），绘制见 `MyMonthView.java:2056-2076` |
| `F` | 当天日程/节日列表 `ArrayList<EcalendarTableDataBean>` | `CnDayBean.java:103` |
| `D` | 「宜」字符串（吉日模式选词高亮用） | `MyMonthView.java:565-577` |

### 3.2 每格绘制的元素与顺序（默认 `calendarMode=1` → `drawRow`）

`calendar_mode` 默认值 1（`sources/u2/b.java:148-150`），`drawCalendarRow` 按模式分发（`MyMonthView.java:545-562`）：

| mode | 绘制方法 | 形态 |
|---|---|---|
| 1（默认） | `drawRow`（`:1279-1514`） | 公历大号 + 农历/节日小字 + 休班角标 + 日程条 |
| 2 | `drawWeatherRow`（`:1691-2055`） | 上方天气图标 |
| 3 | `drawAlmanacRow`（`:329-543`） | 黄历干支/宜忌 |
| 4 | `drawLuckRow`（`:584-831`） | 吉日选词高亮 + 分享 |
| 5 | `drawMoonRow`（`:912-1274`） | 月相/广告位 |

`drawRow` 单格内的绘制顺序（行号为 `:1279-1514` 区间内的实际绘制调用）：

1. **今日/选中的圆角矩形**：今日 = `paintToday`（`FILL_AND_STROKE`，1.5dp 描边，`#D03D3D`）圆角矩形，圆角半径 `4*2dp`；非今日但被选中 = `paintSelect`（纯 `STROKE`，1.5dp，`#D03D3D`）。`:140-198`
2. **公历日号**：居中，`paint1`，字号 25dp（大字号模式 26dp）；今日绘制改用 `mTodayPaint`（白字）。`:140`、`:162`
3. **农历/节日/节气小字**：`paint2`，字号 12dp（大字号 13dp），水平居中在公历号下方 `textSize_nongli + gongliToNongli` 处。`:173-191`
4. **休/班角标**：右上角（`cellWidth` 右侧对齐），`icon_month_jia`(休) / `icon_month_ban`(班)，尺寸 11dp；本月 `255` 透明、非本月 `64`；另有 `_other` 变体图。`:198` + `drawWorkOrSleepDay` `:2056-2076`
5. **日程条**：若 `isDrawDataOnMonthview` 开启，每格最多 2 条（大字号 1 条），黄底 `#FFF4AC` 或红 25% 圆角小条 + 9dp 文本；未开启时只画一个中心小圆点（半径 2dp）。`:221` + `drawTaskNum` `:1515-1597`
6. **今日广告位**：若 `k0.t(ctx).s(y,m,d) != null` 则画广告小图并覆写公历号 `mTodayPaint`。`:1103-1117`

### 3.3 小字文案优先级（`initShowData`）

`initShowData(list, selectDay)`（`MyMonthView.java:2508-3340`）为每格算出 `d{text, type, ...}`，`type` 决定颜色。主干（`:2603-2627`、`:2770-2777`）：

```text
1) important_festivals 命中（R.array.important_festivals 10 项） → type=1 节日
2) f4661t（节气名）非空                                        → type=2 节气
3) 数据库节日标题（sub_catid != 998，且非 999 生日类）           → type=1 节日
4) f4662u（数九/三伏）非空                                      → type=2（红），"二九" → "冬二九"
5) 农历初一（f4649h == 1）                                      → 月名 f4651j（含「闰」），type=2（红）
6) 其余                                                          → 农历日名 f4652k，type=0
```

- `important_festivals` 共 10 项：元旦/除夕/春节/元宵节/清明节/劳动节/端午节/中秋节/国庆节/重阳节（`resources/res/values/arrays.xml:405-416`）。
- 文案超 4 字会硬截断：`if (len > 4) text = text.substring(0, 4)`（`MyMonthView.java:2628-2630`）。
- **未完全确认点**：`sub_catid==998`（`festivals.txt` 中 flag≠1 的普通节日）在 jadx 折叠后可读到两条互斥路径，无法判断最终是否展示。复刻时建议按「重要节日 > 节气 > 普通节日 > 数九 > 初一月名 > 农历日」实现，这也符合观感。

### 3.4 颜色矩阵

初始值在构造函数（`MyMonthView.java:168-175`），`dispatchDraw` 会覆写 `color_week_other`（`:2376`）：

| 元素 | 本月 | 非本月（补位） | 证据 |
|---|---|---|---|
| 公历日号（周一~周五） | `#000000` | `rgba(0,0,0,15%)` | `:1024`、`:1043` |
| 公历日号（周六/周日） | `#D03F3F`（`i0.A`） | `rgba(#D03F3F,15%)` | `:1022`、`:1041`；`:2376` |
| 公历日号（今日/选中） | `#FFFFFF` | —（补位日不可能今日） | `:1035-1037`、`:1155-1156` |
| 农历小字（普通） | `#000000` | `rgba(0,0,0,15%)` | `:1047`、`:1028` |
| 农历小字（节日） | `#24A44F`（36,164,79） | `rgba(36,164,79,15%)` | `:1051`、`:1030` |
| 农历小字（节气/初一月名/数九） | `#EB3C3C`（235,60,60） | `rgba(235,60,60,15%)` | `:1053`、`:1032` |
| 今日高亮块 | `#D03D3D` 填充（非当月时 `alpha=128`） | — | `:958-987` |
| 选中框 | `#D03D3D` 描边 1.5dp（今日且非当月且非广告位时用 `#BEBEBE`） | — | `:959`、`:974`、`:992-1000` |
| 日程条 | `#FFF4AC`（`color_FFF4AC`）/ 红 25%（`getAlphaColor(i0.B,64)`），文字 `#3F3F3F` | alpha 38 | `:2724-2726`、`:1541-1553` |
| 休/班角标 | 不透明 255 | alpha 64 | `:317`、`:2056-2076` |

主题色来源：`i0.A = rgb(208,63,63) #D03F3F`、`i0.B = rgb(208,61,61) #D03D3D`（`sources/…/common/i0.java:86-87`）；主题切换只更新 `paintSelect`（`MyMonthView.java:3483-3488`）。

### 3.5 尺寸/布局公式（可直接照抄）

| 量 | 公式 | 证据 |
|---|---|---|
| 列宽 | `cellWidth = (viewWidth - 2 * 2dp) / 7` | `MyMonthView.java:2386` |
| 行高 | `cellHeight = 320dp / 行数`（大字号模式改 `(viewHeight-6dp)/行数`） | `:2381-2385` |
| 行数 | `ceil(listData.size() / 7)` → **5 或 6 行自适应，不强制 6 行** | `:2377` |
| 公历号字号 | 25dp（`textSize_gongli_m`）/ 26dp（`_b`） | `:282-285`、`:2334-2343` |
| 农历字号 | 12dp / 13dp | `:286-288` |
| 日程字号 | 9dp | `:297` |
| 角标尺寸 | 休班 11dp、天气 9dp、黄历 20dp、月相 20dp | `:290-296` |
| 公历↔农历行距 | 6 行时 `2dp/2`，5 行时 `2dp` | `:2390-2396` |
| 星期行 | 18dp 高 + 6dp paddingTop，字号 11dp，色 `#333333`（gray5），7 等分 | `main_monthview2.xml:41-45`；`WeekTitleView.java:30-34`、`:44-63` |

### 3.6 补位（非本月日期）规则

`ApplicationManager.J()`（`:1364-1398`）用**相邻月的真实日期对象**补首尾，而不是空白：

```java
// 简化伪代码（原码见 ApplicationManager.java:1364-1398）
firstDow = 该月 1 日的 Calendar.DAY_OF_WEEK;              // 1=周日
need = weekFirstDay == 0 ? firstDow - 1 : (firstDow == 1 ? 6 : firstDow - 2);
if (need > 0) 取上月最后 need 天前插;
tail = 7 - (list.size() % 7);
if (tail > 0 && tail < 7) 取下月前 tail 天追加;
```

- 因此每格**永远有真实公历/农历数据**，只是 `f4643b != nowView_month` 时按"非本月"降透明度绘制（`MyMonthView.java:1018-1037`）。
- `f4644c <= 0` 的空占位分支确实存在（`MyMonthView.java:955`、`:2557-2558`），用于异常/加载态，正常路径不会出现。

---

## 4. 农历与节气算法

### 4.1 数据表（可直接搬走的核心资产）

`sources/cn/etouch/ecalendar/nongliManager/CnNongLiData.java`：

| 常量 | 规模 | 说明 |
|---|---|---|
| `minYear` / `maxYear` | 1900 / 2101 | 支持区间（`:5-6`） |
| `lunarInfo` | **202 项** `long[]`（`:7`） | 经典 1900-2101 农历压缩表。低 4 位=闰月月份（0=无闰），bit0x10000=闰月是否 30 天，bit0x8000..0x10 = 12 个平月的 30/29 天标志 |
| `jieqi` | **1207 项** `long[]`（`:8`） | 每项打包 4 个节气"日"字节（大端），每 6 项覆盖一年 24 节气 |

验证（本次实测，脚本解包）：

- `lunarInfo[1900-1900] = 19416 = 0x4BD8` → 闰八月（1900 年确实闰八月）✓
- `lunarInfo[2025-1900] = 42726 = 0xA6E6` → 闰六月 ✓；`2028 = 60005 = 0xEA65` → 闰五月 ✓；`2026 = 42208 = 0xA4E0` → 无闰 ✓
- `jieqi` 解包 2026 年：小寒 1/5、大寒 1/20、**立春 2/4**、雨水 2/18、惊蛰 3/5、春分 3/20、**清明 4/5**、…、**冬至 12/22** ✓（与天文历一致）；2027 年立春 2/4、清明 4/5 ✓

> 结论：这两张表**准确且自洽**，是复刻时最值得原样搬运的部分（可直接生成 JSON/二进制资源）。注意 `lunarInfo` 里出现的项数是 202（含 2101 边界），`jieqi` 是 1207（1206 有效 + 1 冗余）。

### 4.2 `CnNongLiManager` 核心方法清单

| 方法 | 作用 | 行号 |
|---|---|---|
| `calGongliToNongli(y,m,d)` | 公历 → 农历，返回 `long[7]` | `:125-227` |
| `calNongliByMonth(y,m)` | 整月农历（月内逐日，含闰月/节气断点优化） | `:230-270` |
| `getJieqi(y, idx)` | 第 `idx` 个节气的"日"（1-31），`idx=0..23`，越界返回 5 | `:308-332` |
| `lYearDays(y)` / `leapDays(y)` / `leapMonth(y)` / `monthDays(y,m)` | 农历年天数/闰月天数/闰月月份/某月天数 | `:23-31`、`:340-363` |
| `nongliToGongli(y,m,d,isLeap)` | 农历 → 公历 | `:366-391` |
| `cyclicalm(i)` / `cyclical(i)` | 序号 → 干支（`Gan[i%10]+Zhi[i%12]`） | `:285-292` |
| `AnimalsYear(y)` | 生肖 | `:34-36` |
| `calChongSha(i)` | 冲煞文案（「冲鼠(甲子)煞东」） | `:39-50` |
| `calDayTimeCyclical(y,m,d)` | 12 时辰的干支/吉凶数组 | `:53-122` |
| `calNongliJiangeDays(...)` | 两个农历日相差天数 | `:273-282` |
| `getGongliOneMonthDays` / `getGongliOneYearDays` / `isGongliYearIsLeapYear` | 公历日历算术 | `:295-337` |

`calGongliToNongli` 返回数组语义（**复刻时的关键契约**）：

| 下标 | 含义 | 证据 |
|---|---|---|
| `[0]` | 农历年（如 2026） | `:194` |
| `[1]` | 农历月 1-12（闰月与同名月相同） | `:220` |
| `[2]` | 农历日 1-30 | `:221` |
| `[3]` | 年干支序号 = `农历年 - 1864` | `:193` |
| `[4]` | 月干支序号（按月累加，遇节气换月） | `:135-153`、`:165-180` |
| `[5]` | 日干支序号（`29+累计天数` 或 `40+累计天数`） | `:154`、`:181` |
| `[6]` | 闰月标记：`1`=该农历月是闰月，`0`=平月 | `:196`、`:203` |

> 注：`[5]` 的绝对基准（29/40 这两个偏移）在本仓库内没有说明，**干支绝对值正确性未验证**（月历页只显示"第几号/农历日/节气"，不依赖干支正确性；日页的干支文案依赖它）。

`calGongliToNongli` 可移植伪代码：

```text
days = 从 2000-01-01(或 1900) 起到该日的累计天数（含本年闰年/月长修正）
       —— 代码里为省循环，把"年累计"与"月累计"分别累加
lunarYear = 2000(或 1900)
while (days >= lYearDays(lunarYear)) { days -= lYearDays(lunarYear); lunarYear++ }
leap = leapMonth(lunarYear); isLeap = false; month = 1
while (month < 13) {
    if (leap > 0 && month == leap + 1 && !isLeap) {       // 进入闰月
        cur = leapDays(lunarYear)
        if (days < cur) { flag = 1; month--; break }
        days -= cur; month--; isLeap = true; month++
    } else {
        cur = monthDays(lunarYear, month)
        if (days < cur) break
        days -= cur; month++
    }
}
return [lunarYear, month, days+1, lunarYear-1864, monthGanZhi, dayGanZhi, isLeap]
```

### 4.3 闰月处理要点

- 判定：`leapMonth(y) = lunarInfo[y-1900] & 0xF`（`CnNongLiManager.java:348-350`）。
- 闰月天数：`leapDays(y) = (lunarInfo[y-1900] & 0x10000) != 0 ? 30 : 29`（`:340-345`）。
- 平月天数：`monthDays(y,m) = ((0x10000 >> m) & lunarInfo[y-1900]) == 0 ? 29 : 30`（`:353-363`）。
- 遍历时闰月**插在同名月之后**，且 `month` 会先 `--` 再 `++` 抵消，从而让 `[1]` 保持"同名月号"（`:199-219`）。
- DIY 显示：月名 = `("闰" if isLeap else "") + lunarMonth[month-1]`（`n.java:751-755`）；黄历摘要卡里**闰月日期字号从 30sp 降到 24sp**，并前置私用区字形 `\ue699` 表示"闰"（`LifeTimeLineAlmanacWeatherNewCard.java:1059-1063`）。

### 4.4 节气算法（查表 + 打包解包，无天文计算）

```java
// sources/…/nongliManager/CnNongLiManager.java:308-332
int idx = ((year - 1900) * 6) + (n / 4);     // n = 0..23
int packed = CnNongLiData.jieqi[idx];        // 4 个字节装 4 个节气
switch (n % 4) {
  case 0: return (packed & 0xFF000000) >> 24;
  case 1: return (packed & 0x00FF0000) >> 16;
  case 2: return (packed & 0x0000FF00) >> 8;
  default: return packed & 0xFF;
}
```

- 节气名表：`{"小寒","大寒","立春",…,"冬至"}`（`:18`），索引与 `n` 一一对应，全年 24 个。
- 只在**节气当天**给 `CnDayBean.f4661t` 赋值：`if (day == getJieqi(y, (m-1)*2)) f4661t = jieqi[(m-1)*2]`（`n.java:764-770`），即每月最多 2 个节气日。
- `calNongliByMonth` 用 `getJieqi(y, (m-1)*2)` 作为"必须重算"的断点，其余日子用 `day+1` 增量推算（`:235-264`）——这是它的性能设计，复刻时若非逐日算可忽略。

### 4.5 数九 / 三伏（`CnJieQiManager`）

| 能力 | 说明 | 证据 |
|---|---|---|
| `isHaveShuJiuOrShufu(m)` | 只有 12/1/2/3/7/8 月需要算 | `:55-57` |
| 三伏起点 | 初伏 = 夏至后第 3 个庚日（代码用 `calGongliToNongli(...)[5] % 10` 判庚日）；末伏 = 立秋后第 1 个庚日 | `:37-52` |
| `getShuJiuOrShufu(day)` | 返回 `[标题, 明细]`，标题只在每"九/伏"第 1 天非空（如「初伏」「二九」），明细形如「二九第3天」 | `:70-127` |
| 数九起点 | 冬至当日 = 一九第 1 天，共 81 天 | `:119-125` |

月历格里的表现：`f4662u` 非空时**优先于农历日显示**，且 `"二九"` 会被改写成 `"冬二九"`（`MyMonthView.java:2770-2776`，避免与"二月"混淆）。

### 4.6 移植建议

- **不要自己实现天文历**：`lunarInfo` + `jieqi` 两张表（1900-2101）已验证可用，直接导出为 JSON/`Uint32Array` 即可，体积约 202×4B + 1207×4B ≈ 5.6KB。
- 现成库替代：`lunar-javascript` / `lunar-java`(6tail)、`chinese-lunar`、`solarlunar` 都能给"农历日/节气/干支/宜忌"，但**节气精确到"日"的取法与这两张表可能相差 1 天**（表是压缩近似，个别年份与天文值有 ±1 天风险），复刻需与截图/原 App 逐月对拍。
- 干支/冲煞/时辰宜忌属"日页"范畴，可后置。

---

## 5. 数据来源

### 5.1 `festivals.txt`（本地，节日，导入到 SQLite）

| 项 | 内容 | 证据 |
|---|---|---|
| 文件 | `assets/festivals.txt`，55 行，UTF-8 带 BOM | `raw/assets/festivals.txt` |
| 格式 | `历法/起始年/月/日/名称/重要标记`，以 `/` 分隔；历法∈{`农历`,`阳历`} | `assets/festivals.txt:1`（`农历/1949/01/01/春节/1`） |
| 读取 | `new BufferedReader(new InputStreamReader(assets.open("festivals.txt")))` 逐行 | `sources/…/common/FirstStartInit.java:37-46` |
| 解析 | `str.split("/")`：`[0]`→`isNormal`(阳历=1)，`[1..3]`→`syear/smonth/sdate`，`[4]`→`title`，`[5]=="1"` → `sub_catid=999` 否则 `998` | `FirstStartInit.java:88-134` |
| 落库 | 写入 `EcalendarTableData`（`lineType=2`、`flag=5`、`isSyn=1`），带版本号 `sysFestivalVersion` 做增量 | `FirstStartInit.java:37-62` |
| 生效 | 月数据装配时按"农历/阳历 + 年月日"匹配，挂到 `CnDayBean.F`，并 `a(title, sub_catid, id)` 记录到 `f4665x` | `n.java:560-580`、`CnDayBean.java:140-148` |

### 5.2 `holidays.json`（本地，法定节假日/调休）

| 项 | 内容 | 证据 |
|---|---|---|
| 文件 | `assets/holidays.json`（9.9KB） | `raw/assets/holidays.json` |
| 结构 | `{"holidays":{"cn":[{date:20250101,status:0},…],"hk":…,"tw":…,"ma":…}}`，`date`=yyyyMMdd，`status`=`0`休/`1`补班 | `assets/holidays.json:1-14` |
| 读取 | `FileManager.readFileByLines(assets.open("holidays.json"))` | `sources/…/manager/HolidaysUtils.java:104-113` |
| 解析 | `HolidayInfoBean.convert2DataBean(json)`，四地区分别 `insertHoliday2DB(..., "cn"/"hk"/"tw"/"ma")` | `HolidaysUtils.java:120-137` |
| 存储 | SQLite `serverData.db` 表 `holiday(id, year, month, date, status, fromWhere, data)` + `nationalHoliday` + `updateInfo` | `sources/…/common/q0.java:35-38` |
| 查询 | `q0.f(y,m,d,region)` → `SELECT status FROM holiday WHERE year=? AND month=? AND date=? AND fromWhere=?`，无记录返回 `-1` | `q0.java:113-131` |
| 对外 | `HolidaysUtils.determinTheDayIsHoliday(...)` → 写入 `CnDayBean.f4664w` | `HolidaysUtils.java:176-178`；`n.java:792` |

> 环境变量 `S1()`（`m0.W(ctx).S1()`）决定用哪个地区的节假日（`n.java:716` → `HolidaysUtils.determinTheDayIsHoliday(..., str)`），默认 `cn`。**复刻时只需一份 `yyyyMMdd → 0/1` 的 map**。

### 5.3 SQLite `etouch_ecalendar.db`（本地，黄历/解梦/黄大仙签）

| 项 | 内容 | 证据 |
|---|---|---|
| 打包方式 | `assets/etouch_ecalendar.zip`（内含 10.7MB 的 `etouch_ecalendar.db`），首次启动由 `e1.b(zipStream, dir)` 解压到私有目录 | `sources/…/module/main/ui/MainActivity.java:416`、`sources/…/common/e1.java:18` |
| 打开 | `SQLiteDatabase.openDatabase(dir + "etouch_ecalendar.db", null, 0)` | `sources/…/manager/OtherDataDBManager.java:43-53` |
| 表 | `huangli2012(720)`、`huanglishichen(720)`、`huanglijixiong(720)`、`huanglibaihua(416)`、`huangdaxianqian(100)`、`festivalDetail2016(153)`、`version` | 本次实解压核对 |
| 宜忌 schema | `CREATE TABLE huangli2012 (jx integer, gz integer, ji TEXT, yi TEXT, PRIMARY KEY(jx,gz))` | 同上 |
| 宜忌查询 | `jx = (日干支 - ((月干支 - 2) % 12)) % 12`，`gz = 日干支 % 60` → `query("huangli2012", {"jx","gz","ji","yi"}, "jx=? and gz=?")` | `OtherDataDBManager.java:93-113` |
| 样例 | `(0,0)` → 宜「嫁娶 祭祀 开光 祈福 …」忌「入宅 安葬 伐木 …」；宜忌词以空格分隔 | 同上实查 |
| 其他用法 | `addAlmanacToList()` 批量取一个月的宜忌 + 吉神宜趋(`dVarE.h`) + 凶煞宜忌(`dVarE.f`) | `OtherDataDBManager.java:56-71` |

> 复刻含义：宜忌**不是一个公式，而是一张 720 行的查表**（12 月支 × 60 日干支）。这张表可以直接导出成 JSON（约 200KB 文本）。`festivalDetail2016`（153 行）是节日详情文案。

### 5.4 本地设置项（决定渲染形态）

| 设置 | 键/方法 | 影响 | 证据 |
|---|---|---|---|
| 月视图样式（大/中字号） | `l0.f()` | 字号 25/26dp、12/13dp，格子高度模式 | `MyMonthView.java:2334-2343` |
| 月视图显示模式 1-5 | `m0.X("calendar_mode", 1)` | 走 `drawRow`/`drawWeatherRow`/… | `sources/u2/b.java:148-150`；`MyMonthView.java:545-562` |
| 周起始日 | `l0.o0()`（0=周日，1=周一） | 星期行顺序 + 补位数量 | `h0.java:527-533`；`ApplicationManager.java:1365-1371` |
| 是否在月格显示日程 | `l0.t()` | 日程条 vs 单圆点 | `MyMonthView.java:303`、`:1515-1530` |
| 日程/生日/节日的显示开关 | `l0.u(94/95/96)` | 过滤 `lineType`/`sub_catid` | `MyMonthView.java:2544-2546` |
| 主题/皮肤 | `i0.A`、`i0.B`、`l0.e()`(`bg_skin_*`) | 主色、背景图 | `i0.java:86-87`；`h0.java:742-750` |
| 「宜」默认词 | `m0.v1("day_yi","嫁娶")` | 吉日模式高亮词 | `u2/b.java:153-155` |

### 5.5 网络接口（本页只有"装饰/运营"走网，核心日历全本地）

| 用途 | 常量/URL | 证据 |
|---|---|---|
| 业务主网关（生产） | `https://client-lz.rili.cn/lizhi/api` | `sources/o0/b.java:531` |
| 业务主网关（测试） | `http://test-lz.zhwnl.cn/lizhi/api` | 同上 |
| 另一主网关 | `EcalendarLib.e().ab()` / `http://test-zhwnl.zhwnl.cn/api` | `o0/b.java:527` |
| 天气 API | `https://zhwnlapi.etouch.cn/Ecalender/api`（`/v2/weather?date=&citykey=&app_key=`） | `o0/b.java:532`；`sources/…/settings/NetCheckActivity.java:104` |
| 天气 v2 域名 | `https://v2-zhwnlapi.etouch.cn` | `o0/b.java:535` |
| 头条/时间线 feed | `…/lizhi/api/zhwnl/v1/headline?…&timeline_version=v3` | `NetCheckActivity.java:122` |
| 首页卡片流（`MainCardScrollview` 数据） | `CalendarCardBean` 列表，来自主网关（具体 path 未确认） | `MainCardScrollview.java:101-290` |
| 首页左侧图标（`HeaderLeftConfig`） | `VoiceRoomListModel.getDailyFortuneConfig()` | `ECalendarFragment.java:1239-1244` |
| 首页运营位/浮层广告 | `PeacockManager.getCommonADJSONData(ctx, 14/75/90, "home_vip_icon"/"today_video_icon")` | `ECalendarFragment.java:1264-1317` |
| 黄历/运势卡 | `…/v1/chat/almanac`、`…/v1/chat/weather` | `o0/b.java:755-756` |

---

## 6. 复刻要点

### 6.1 组件清单

| 区块 | 自研 or 现成 | 说明 |
|---|---|---|
| 月历网格 | **自研（建议）** | 42 格 × (公历号 + 农历小字 + 休班角标 + 日程条/圆点)。可用 CSS Grid/`LazyVerticalGrid`；若沿用原版"一画布画完"，需自己写命中测试（见 §2.6 公式） |
| 农历/节气/数九/干支 | **移植原表 + 少量自研** | `lunarInfo`/`jieqi` 直接搬（§4.1）；或用 `lunar-javascript` 并对拍 |
| 横向翻月（3 页环形） | 自研或用 Pager | 3 页 + `tag` 偏移的环形复用（§2.3）。现代栈可直接用「虚拟列表 + 无限滚动」替代，无需复刻 3 页 hack |
| 纵向两屏（月历↔日页） | **自研（关键）** | 需要一个"折叠头"：上滑时月历高度从 320dp 收成 74dp 周历条并吸附（§2.4）。现代栈可用 `CoordinatorLayout`-like 折叠 AppBar 思路；Web 用 scroll-snap / transform |
| 吸附周历条 | 自研 | `WeekTitleView` + 7 天行（`v`，`flip_week_view`），复用月格的渲染函数（同一套颜色规则） |
| 星期行 | 自研极轻 | 7 等分居中文字，11dp，`#333333`；周日起/周一起可切 |
| 黄历摘要卡 | 自研 | 大号农历（30sp/闰月24sp）+ 节气 chip + 节日 + 「第N周 周X M天后」+ 宜/忌；原版是 4 个可竖向翻转的子卡（`ViewFlipper`），可先只做黄历子卡 |
| 宜忌数据 | **导出 SQLite 为 JSON** | 720 行 `(jx,gz) → yi/ji`（§5.3） |
| 休班角标 | 自研 | 两个小图 `icon_month_jia`(休)/`icon_month_ban`(班)，右上角 |
| 节日/节假日数据 | 现成 | `festivals.txt` + `holidays.json` 可直接转 JSON（§5.1、§5.2） |
| 卡片流（工具/天气/运势…） | 前端组件 + 配置驱动 | 原版 29 种卡片由服务端下发（§1.6）；复刻建议定义 `cardType` 联合类型 + 注册表 |
| 4 Tab 导航 | 现成 | 常规底部 TabBar |

### 6.2 状态管理要点

最少需要的状态（对应原版字段）：

```ts
type CalendarState = {
  today: { y: number; m: number; d: number };        // 每次可见前重取，跨零点要刷新
  view: { y: number; m: number };                    // 当前显示的月（标题 "2027年03月"）
  selected: { y: number; m: number; d: number };     // 选中日
  weekFirstDay: 0 | 1;                               // 0=周日 1=周一
  mode: 1 | 2 | 3 | 4 | 5;                           // 月视图样式
  bigText: boolean;                                  // 字号档位
  monthCache: Map<"yyyyMM", DayCell[]>;               // 已算好的月（含补位）
  holidayMap: Map<"yyyyMMdd", 0 | 1>;                // 休/班
  scheduleMap: Map<"yyyyMMdd", Event[]>;             // 当天日程（月格条数 + 日页）
  theme: { accent: string; navBg: string };
};
```

- **月缓存 key 用 `yyyyMM`**（原版就是 `y + pad2(m)`，`ApplicationManager.java:1583`），值含补位，所以「滑动到相邻月」不需重算。
- **补位日期要保留真实 y/m/d**（不要置 0/空），这样点击可判定"跨月"→ 直接跳月（§2.5）。
- 选中态与"今天"是两个独立高亮，不要合并成一个 `isActive`（§3.4）。
- 「今」按钮显隐 = `selected != today`（`ECalendarFragment.java:669-708`）。

### 6.3 坑清单（按踩坑概率排序）

1. **补位不是空白格**：前后补的是相邻月的**真实日期**，且数量由周起始日决定（`ApplicationManager.java:1364-1398`）。行数是 5 或 6 行自适应（`MyMonthView.java:2377`），不要写死 6 行 42 格。
2. **周起始日**影响两处：星期行顺序（`WeekTitleView.java:44-89`）与补位数量（`ApplicationManager.java:1371`）。切换时必须整月重算。
3. **农历跨年**：公历 1 月常落在农历十一月/十二月，`f4642a(公历年) != f4647f(农历年)`；干支、生肖、"腊月/正月"都按农历年走（`n.java:737-760`）。
4. **节日 vs 节气冲突**：一格只显示一个文案，优先级见 §3.3；清明既在 `important_festivals` 又是节气 → 显示为"节日"色（绿）而非"节气"色（红），复刻时别按"节气优先"直觉写。
5. **闰月显示**：`"闰" + 月名`，且初一的月名要跟普通日子区分颜色（`MyMonthView.java:2770-2777`）；摘要卡闰月要缩字号（`LifeTimeLineAlmanacWeatherNewCard.java:1063`）。
6. **数九/三伏优先于农历日**：`f4662u` 非空时格子里显示"二九/初伏"，且 `"二九"→"冬二九"`（`MyMonthView.java:2770-2776`）。
7. **"今天"要在渲染时判定，不要在数据层判定**：原版 `getToday()` 在 `Init()` 里取一次（`MyMonthView.java:2455-2460`），跨零点靠 `ECalendarFragment` 的 handler 消息刷新。现代栈建议把 `today` 放 store，并在 `visibilitychange`/定时器里更新。
8. **命中测试必须用 `cellWidth/cellHeight` 向上取整**（`MyMonthView.java:3445-3448`），否则边缘 1px 点不中；`cellWidth` 未测量时为 0 要直接 return。
9. **纵向/横向滚动冲突**：`VerticalPagerView.getIsCanFlip()` 与 `MyFlowViewHorizontal.onMove()` 用 `touchSlop` 判方向（`VerticalPagerView.java:434-497`），Web 复刻要用 `touch-action` + 主轴锁定，否则斜滑会误触发翻月。
10. **性能**：原版每格要测 5 次文字宽度（`getTheTextNeedWidth`）并画多张 Bitmap；Web 端应把"农历文案+颜色"预计算进月缓存，渲染层只做纯展示。
11. **文字截断**：小字超过 4 字直接截断（`MyMonthView.java:2628-2630`）；日程标题 15 字截断（`:2717-2720`），且按像素宽度逐字裁剪（`:2728-2750`）。
12. **非本月日期也可点**：点击后是"翻月"而不是"选中"（`h0.java:277-286`），这是最容易被忽略的交互差异。
13. **时区**：原版全用系统本地时区 `Calendar.getInstance()`；跨时区旅行会导致"今天"和农历日边界偏移，复刻需明确用设备本地时区。
14. **节气表精度**：压缩表个别年份与天文值可能差 1 天，若要求"严格正确"需换天文算法（VSOP87/寿星历），否则保持与原 App 一致优先。

---

## 7. 与截图对照

截图（2027年03月，6 行网格）逐元素映射：

| 截图元素 | 提供者（View / 数据） | 证据 |
|---|---|---|
| 顶部红棕/红色导航栏 | `calendar_toolbar_layout`（46dp，沉浸到状态栏下）；背景色来自主题/皮肤（`i0.A=#D03F3F` 系），灰度模式显式设 `color_d03d3d` | `fragment_ecalendar2.xml:13-15`；`ECalendarFragment.java:2262`、`:1518`；`i0.java:86` |
| 左侧「养生」图标（+可能的标题） | `ivDailyFortune`（28dp 高，默认 `gone`），icon URL 由 `HeaderLeftConfig` 下发，Glide 加载；备选是 `rl_toutiao_img`/`calendar_left_banner` 运营位。**注意：布局左侧没有文字控件，标题文字来源未确认** | `fragment_ecalendar2.xml:16-25`、`:26-50`、`:51-58`；`ECalendarFragment.java:1892-1904` |
| 中间「2027年03月 ▾」 | `textView_year`（18sp 白字，字体 `etouch_cg.ttf`）+ `tv_arrow_down`（`ETIconButtonTextView` buttonType=36）；文本 `year+"年"+pad2(month)+"月"` | `fragment_ecalendar2.xml:77-95`；`ECalendarFragment.java:1078`、`:2259` |
| 「今」按钮 | `main_backToday_Button01`（`ETIconButtonTextView` buttonType=18，图标字体）；`selected != today` 时 visible | `fragment_ecalendar2.xml:107-114`；`ECalendarFragment.java:669-708`、`:2410-2435` |
| 「+」按钮 | `ivUgcAdd`（`icon_home_notehub`）→ `UGCDataAddActivity` | `fragment_ecalendar2.xml:97-106`；`ECalendarFragment.java:2396-2409` |
| 星期行（日一二三四五六） | `WeekTitleView`（18dp 高、11sp、`#333333`、7 等分居中） | `main_monthview2.xml:41-45`；`WeekTitleView.java:44-89` |
| 6×7 月历网格 | `MyFlowViewHorizontal` 内的 `MyMonthView`（Canvas 自绘，无 item 布局）；行数 = `ceil(天数/7)` | `main_monthview2.xml:52-56`；`MyMonthView.java:2372-2401` |
| 每格上方公历日号 | `drawRow` 中 `drawText(String.valueOf(f4644c), paint1)`，25dp/26dp | `MyMonthView.java:140`、`:282-285` |
| 每格下方农历/节气/节日小字 | `d.f5034b`（`initShowData` 按优先级算出的文案），12dp/13dp | `MyMonthView.java:173-191`、`:2603-2627` |
| 今日红色高亮 | 今日：`paintToday` 圆角矩形**填充+1.5dp 描边** `#D03D3D`，文字转白；若今日不在当前月则 `alpha=128` | `MyMonthView.java:958-987`、`:1155-1156` |
| 红框（选中非今日） | `paintSelect` 纯描边圆角矩形 1.5dp `#D03D3D`；若同时是今日且非当月，描边变 `#BEBEBE` | `MyMonthView.java:959`、`:974`、`:992-1000` |
| 周末红色 | 本月周末公历号 `i0.A=#D03F3F`；非本月周末 `rgba(#D03F3F,15%)` | `MyMonthView.java:1040-1044`、`:1020-1025`、`:2376` |
| 休/班 小角标 | `f4664w`（`0`休→`icon_month_jia`，`1`班→`icon_month_ban`），右上角 11dp | `MyMonthView.java:2056-2076`；`q0.java:113-131` |
| 「黄历摘要卡」大号「二月初八」 | `tv_time_nongli`，30sp（闰月 24sp），颜色 `#D64E2F`，内容 = `月名 + 日名`（由 `calGongliToNongli` 得来） | `resources/…/life_timeline_almanac_weather_new.xml:540-558`；`LifeTimeLineAlmanacWeatherNewCard.java:1055-1063` |
| 右侧「日程查询」 | **未确认**。解码资源里检索不到该字符串；同名/近义候选：`select_day_query`(日程，`strings.xml:2972`)、`jirichaxun`(吉日查询，`:1885`)、卡片右上 `img_share`(分享)。布局中该卡顶部没有文本按钮 | `resources/res/values/strings.xml:1885`、`:2972`；`life_timeline_almanac_weather_new.xml:600-660` |
| 节气 chip（「小雪」样式小方块） | `fl_jieqi` + `tv_jieqi`（`jieqi_bg` 背景，10sp 白字，ems=1 竖排两字） | `life_timeline_almanac_weather_new.xml:559-578` |
| 节日名 | `tv_festival`（14sp `#888888`，单行）/ `ll_festival`（多节日时为横向容器） | `life_timeline_almanac_weather_new.xml:617-630`；`LifeTimeLineAlmanacWeatherNewCard.java:1086-1095` |
| 「第12周 周一108天后」 | `tv_more_info`（14sp `#222222`），拼接 = `"第"+weekOfYear+"周"+" "+周X+天数描述` | `LifeTimeLineAlmanacWeatherNewCard.java:1075-1084`；`life_timeline_almanac_weather_new.xml:637-651` |
| 宜 / 忌（各若干词） | `iv_home_yi`+`tv_cs_yi`、`iv_home_ji`+`tv_cs_ji`（14sp，词来自 `huangli2012.yi/ji`，空格分隔取前若干） | `life_timeline_almanac_weather_new.xml:652-700`；`OtherDataDBManager.java:93-113` |
| 天气小卡 +「仅可查询40天内天气」 | 日页 ListView `type 2` → `HomeWeatherFunctionCardView`；空态文案 `str_empty_weather_tip` | `sources/t1/a.java:283-296`；`strings.xml:3233` |
| 「查吉日」块 | 两种可能：① 月历页吉日条（`calendar_luck_list` 嫁娶/纳采/开市/出行…，**仅 calendar_mode=4 显示**）；② 日页卡片流里的 `CalendarToolsCard`（工具宫格）。**未确认截图属于哪一种** | `h0.java:745-762`、`:711-727`；`resources/res/values/arrays.xml:174-186`；`MainCardScrollview.java:108-118` |
| 「固肾」块 | **未确认**。资源中无此串；猜测属「时历养生」(`CalendarShiliWellnessCard`, type 29 / `shili_wellness_*` 文案) 的养生建议词，或工具宫格某个工具名 | `MainCardScrollview.java:283-289`；`strings.xml:3091-3105` |
| 「实用工具」图标网格 | 日页卡片流 `type 1` → `CalendarToolsCard`（`poff_ad_grid_view` 为 GridView + `poff_ad_title_tv` 标题 + `tools_more_txt`「更多」） | `MainCardScrollview.java:108-118`；`resources/…/layout_calendar_tools_card.xml` |
| 底部 4 Tab | `MainTabLayout`（`layout_main_tab_calendar.xml` 等单 Tab 布局，高 125px=62.5dp）；具体 Tab 组合服务端/AB 可配 | `MainTabLayout.java:33-40`、`:484-508`、`:552`；`layout_main_tab_calendar.xml:4` |

### 截图未覆盖但原版存在的元素（复刻时可选）

- 下拉刷新（`PullToRefreshImageBg`，`fragment_ecalendar2.xml:2`）。
- 月历页右上「记录气泡」`ivRecordBubble`（`:180-191`，297×26.5dp）。
- 悬浮广告 `CalendarFloatAdView`（`:197-203`）、AI 引导 `ViewStub`（`:204-210`）。
- 月格内"今日广告"小图（`drawTodayAdBitmap`，`MyMonthView.java:1598-1646`）。
- 日页 4 个子卡竖向翻转（黄历/天气/月相/吉日，`ViewFlipper`，`LifeTimeLineAlmanacWeatherNewCard.java:797-810`）。

---

## 附录 A · 关键常量速查

| 常量 | 值 | 位置 |
|---|---|---|
| 导航栏高 | 46dp | `resources/res/values/dimens.xml:1902` |
| 月历区高 | 320dp | `MyMonthView.java:43` |
| 星期行高 | 18dp(+6dp padding) | `main_monthview2.xml:41-45` |
| 吸附周历条高 | 74dp | `VerticalPagerView.java:633` |
| 吉日条高 | 48dp（`common_len_100px`） | `dimens.xml:163`；`main_monthview2.xml:10` |
| 底部 Tab 高 | 62.5dp（`common_len_125px`） | `layout_main_tab_calendar.xml:4` |
| 主题红 A | `#D03F3F`（208,63,63） | `i0.java:86` |
| 主题红 B | `#D03D3D`（208,61,61） | `i0.java:87` |
| 节气色 | `#EB3C3C` | `MyMonthView.java:171` |
| 节日色 | `#24A44F`（36,164,79） | `MyMonthView.java:173` |
| 非本月文字 | 黑 15%（alpha 38） | `MyMonthView.java:170` |
| 摘要卡农历色 | `#D64E2F` | `life_timeline_almanac_weather_new.xml:551` |
| 日程色块 | `#FFF4AC` | `MyMonthView.java:204` |
| 农历支持区间 | 1900-2101 | `CnNongLiData.java:5-6` |
| 宜忌表规模 | 12×60=720 行 | 实解 DB |

## 附录 B · 本次确认/未确认清单

**已确认（有代码或数据实证）**

1. 月历格不是 item 布局，是 `MyMonthView` 的 Canvas 自绘（§1.4）。
2. `VerticalPagerView` 是"月历屏 ↔ 日页屏"的纵向两屏容器，**不是纵向翻月**；翻月由 `MyFlowViewHorizontal`（横向 3 页环形）完成（§2.3、§2.4）。
3. 补位用相邻月**真实日期**，行数 5/6 自适应，周起始日可变（§3.6）。
4. 小字优先级：重要节日 > 节气 > 普通节日 > 数九/三伏 > 农历初一月名 > 农历日；节气红、节日绿（§3.3、§3.4）。
5. 农历/节气为**本地压缩表**（`lunarInfo` 202 项 + `jieqi` 1207 项），实测 2026/2027 节气正确；宜忌为本地 SQLite 720 行查表（§4.1、§5.3）。

**未确认（需真机或更多素材）**

1. 截图左侧「养生」标题文字的来源（布局左侧无 TextView）。
2. 截图摘要卡右侧「日程查询」的确切控件与文案来源。
3. 截图「固肾」块归属（养生卡 or 工具宫格）。
4. 「查吉日」是吉日模式 chips 还是工具卡。
5. `initShowData` 中 `sub_catid==998/999` 分支的最终取舍（jadx 折叠）。
6. `calGongliToNongli[5]` 日干支绝对基准的正确性。
7. 底部 4 Tab 的具体组合（服务端可配）。
