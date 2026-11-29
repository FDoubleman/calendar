package app.wannianli.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.festival.DayLabelKind
import app.wannianli.festival.DayLabelResolver
import app.wannianli.festival.HolidayStatus
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.MonthCell
import app.wannianli.lunar.SolarDate
import app.wannianli.lunar.WeekStart
import app.wannianli.ui.CalligraphyFont
import app.wannianli.ui.calligraphy
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import app.wannianli.ui.wellness.WellnessDial
import app.wannianli.ui.wellness.WellnessSchedule
import app.wannianli.ui.wellness.rememberNow
import app.wannianli.weather.WeatherSnapshot
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * 日历页：顶部月份栏 + 星期行 + 横向翻月网格 + 黄历摘要卡 + 三小卡 + 实用工具。
 *
 * 版式对照官方截图 `compare/cmp_calendar.png`（见 docs/11）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(
    selectedDate: SolarDate,
    onSelectDate: (SolarDate) -> Unit,
    onOpenDay: (SolarDate) -> Unit,
    onOpenAlmanac: (SolarDate) -> Unit,
    onOpenWeather: () -> Unit = {},
    onOpenAuspicious: () -> Unit = {},
    onOpenFestivalList: () -> Unit = {},
    onOpenFestival: (String, SolarDate) -> Unit = { _, _ -> },
    onOpenDateCalc: () -> Unit = {},
    onOpenCompass: () -> Unit = {},
    onWellness: () -> Unit = {},
    onOpenWellness: () -> Unit = {},
    onAdd: () -> Unit = {},
    onOpenSchedule: (SolarDate) -> Unit = {},
    weather: WeatherSnapshot? = null,
    /**
     * 页面纵向滚动状态。
     *
     * 由 AppRoot 持有（而不是页面内部 `rememberScrollState()`）：进入日页/工具页等二级页面时
     * 本 Composable 会离开组合树，内部 remember 的状态随之丢失，返回后必然回到顶部
     * （R40 用户反馈 #1）。提升到整个 Tab 容器之上后，返回时沿用同一 ScrollState。
     */
    scrollState: ScrollState = rememberScrollState(),
) {
    val today = remember { AppContainer.today() }
    val weekStart = WeekStart.SUNDAY

    val baseYear = remember { 1901 }
    val pageCount = remember { 200 * 12 }
    val initialPage = remember(today) {
        ((today.year - baseYear) * 12 + (today.month - 1)).coerceIn(0, pageCount - 1)
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pageCount })
    val scope = rememberCoroutineScope()
    var showMonthPicker by remember { mutableStateOf(false) }
    val wellnessRequester = remember { BringIntoViewRequester() }

    // R25 边界修复：点「补位日期」时显式记录被点的相邻月日期。
    // 只有这条路径允许把红框画在本页的「补位格」上（官方 `h0.e.a:306-315` 先 setDate(f9266l)
    // 再启动翻页；`MyMonthView.onSingleTapUp:3443-3474` 先改 nowView_date）。
    // 普通翻月/回弹时必须为 null：否则「全局选中日」会误命中相邻月网格的补位格
    // （例如选中 11/30 滑到 12 月，12 月首行含 11/30 补位，红框会被画在补位格而不是 12/1）。
    var fillerPicked by remember { mutableStateOf<SolarDate?>(null) }

    // 顶栏年月用 settledPage：官方 `h0.java:118-190`（MyFlowViewHorizontal 的 OnScrollEnd 回调）
    // 到站后才 `m()/n()` 刷新标题，翻页/拖动过程中标题保持旧月份不变（`orig_swipe_next_late_f44.png`
    // 里翻页接近完成时标题仍是 11 月）——与「星期行/顶栏不动」的官方动画一致。
    val shownYear = baseYear + pagerState.settledPage / 12
    val shownMonth = pagerState.settledPage % 12 + 1

    // 翻月后的默认选中日：与官方一致 —— 默认选该月 1 号，回到「今天所在月」则选今天。
    // 官方证据（jadx `cn/etouch/ecalendar/h0.java`）：
    //   · 翻页回调先把日号置 0（:135-146），
    //   · `c()` 里 day==0 → 今天所在月取今天、否则取 1（:554-560），
    //   · 最后 `myMonthView.setDate(day)`（:170-189）。
    // 用 settledPage 而不是 currentPage：多个月跳转（年月选择器）时不会在途经月份上
    // 反复改选中日，滑到一半回弹也不会误触发。
    LaunchedEffect(pagerState.settledPage) {
        val page = pagerState.settledPage
        val year = baseYear + page / 12
        val month = page % 12 + 1
        if (selectedDate.year != year || selectedDate.month != month) {
            val day = if (year == today.year && month == today.month) today.day else 1
            onSelectDate(SolarDate(year, month, day))
        }
        // 补位点选只在「点补位 → 翻到目标月」这一轮有效：到站处理完选中日即清空，
        // 之后普通翻月/回弹不得再把补位格当选中（见 fillerPicked 声明处 R25 说明）。
        fillerPicked = null
    }

    fun jumpTo(y: Int, m: Int) {
        scope.launch {
            pagerState.animateScrollToPage(((y - baseYear) * 12 + (m - 1)).coerceIn(0, pageCount - 1))
        }
    }

    // 官方「今」按钮（`main_backToday_Button01`，ECalendarFragment.java:2410-2435）：
    // 把 nowView 归位到今天、隐藏按钮，若在日页则回到月历屏；这里等价为「选中今天 + 翻回本月 + 滚回顶部」。
    fun goToday() {
        onSelectDate(today)
        scope.launch {
            pagerState.animateScrollToPage(
                ((today.year - baseYear) * 12 + (today.month - 1)).coerceIn(0, pageCount - 1)
            )
            scrollState.animateScrollTo(0)
        }
    }

    // R46：官方日历页列表容器 `layout_main_data_list.xml` 的 `OuterListView`
    // `android:background="@color/color_f1f1f1"`（= #F1F1F1，由 `p0.java` 在日历模块 inflate）。
    // 之前用 #F7F7F7，真机原版灰缝实测 (241,241,241)，中性灰不经显示滤镜，故按 #F1F1F1 修正。
    Column(Modifier.fillMaxSize().background(if (AppColor.isDark) AppColor.PageBg else Color(0xFFF1F1F1))) {
        CalendarTopBar(
            year = shownYear,
            month = shownMonth,
            onPickMonth = { showMonthPicker = true },
            onWellness = { scope.launch { wellnessRequester.bringIntoView() } },
            onAdd = onAdd,
            // 官方逻辑：选中日期 == 今天 → INVISIBLE（占位保留），否则 VISIBLE。
            showToday = selectedDate != today,
            onToday = ::goToday,
        )

        // 与官方 `VerticalPagerView` 一致：顶栏（红条）固定，其下「星期行 + 月历网格 + 卡片」
        // 属于同一条纵向滚动流。上滑时月历整块跟着滚出顶部，而不是把月历钉死在顶上、
        // 只让下方卡片区在一条窄缝里滚。
        //
        // 官方是「月历屏 ↔ 日页屏」两屏结构（`VerticalPagerView`）：收起后日页占满整屏，
        // 所以月历能 100% 滚出视野。这里用「卡片区至少一屏高」等价实现：内容再短，
        // 也能把月历整块顶出去，而不是滚到一半卡住、顶上永远压着几行日期。
        BoxWithConstraints(Modifier.weight(1f)) {
            val viewportHeight = maxHeight
            Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
                WeekHeader(weekStart)

                HorizontalPager(
                    state = pagerState,
                    // R46：官方月历区是白底（`MyMonthView` 自绘在白底上）。之前只给星期行加了
                    // `AppColor.CardBg`，320dp 的月格区仍露出页面灰底 `#F7F7F7`，与官方白底不符。
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimen.MonthAreaHeight)
                        .background(if (AppColor.isDark) AppColor.CardBg else Color.White),
                ) { page ->
                    // 官方 `MyFlowViewHorizontal.scrollToCustom()`（jadx `common/MyFlowViewHorizontal.java:143-155`）：
                    // 拖动/回弹/滚动动画全程，旧页 alpha = 1 - 拖动比例、新页 alpha = 拖动比例；
                    // `setViewAlpha()` 把 alpha 下限钳到 0.1（`:169-190`），滚动结束当前页复位 1（`:99-101`）。
                    // 该 alpha 作用在整块 `MyMonthView`（月格内容）上——星期行在 Pager 外面，不参与渐变。
                    //
                    // 页相对视口的位置（单位：页）= page - currentPage - currentPageOffsetFraction。
                    // 偏移符号与 Compose 1.7 的约定一致：`PagerMeasure.kt:436-443` 里
                    // currentPageOffsetFraction = (snapOffset - 当前页 offset) / 页宽（向前拖时为正）。
                    Box(
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val pageOffset =
                                (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                            alpha = (1f - abs(pageOffset)).coerceAtLeast(0.1f)
                        },
                    ) {
                        MonthGrid(
                            year = baseYear + page / 12,
                            month = page % 12 + 1,
                            weekStart = weekStart,
                            areaHeight = AppDimen.MonthAreaHeight,
                            selectedDate = selectedDate,
                            today = today,
                            fillerPicked = fillerPicked,
                            onSelectDate = onSelectDate,
                            onOpenDay = onOpenDay,
                            onPickOutOfMonth = { date ->
                                // 与官方一致：点补位日期不是"选中一个看不见的日子"，而是翻到它所在的月
                                // 并把它设为选中（docs/02 §2.5）。fillerPicked 让旧页补位格 + 目标页
                                // 在翻页全程都带红框；到站后由 LaunchedEffect(settledPage) 清空。
                                fillerPicked = date
                                onSelectDate(date)
                                jumpTo(date.year, date.month)
                            },
                        )
                    }
                }

                Column(Modifier.fillMaxWidth().heightIn(min = viewportHeight)) {
                    // R46：官方「摘要卡 + 三小卡」同处一块**通栏白底**上——不是各自独立的白卡浮在
                    // 页面灰底上。证据：`view_home_weather_function_card.xml` 根节点
                    // `ShapeFrameLayout` 的 `shape_solidColor=@color/white` + 底部圆角 12dp，
                    // 其内才是 `llHomeBar`（marginLeft/Right 10dp、marginTop 5dp、高 62dp、
                    // paddingBottom 10dp）；`life_timeline_almanac_weather_new.xml` 根也以白色为底。
                    // 真机截图 `work/r46/orig_home.png`：卡外侧 x=5 在整个月历→三小卡区间恒为
                    // (255,255,255)，白底在 y≈2160 以 12dp 圆角结束，随后才是 10dp 灰缝 + 工具卡。
                    // 旧实现把三小卡直接铺在 #F7F7F7 上，卡外露灰，和原版差异明显。
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                            .background(if (AppColor.isDark) AppColor.CardBg else Color.White),
                    ) {
                        // 摘要卡上边距 15dp = 官方月历页底部留白 10dp + 卡片自身 marginTop 5dp。
                        // 证据：`VerticalPagerView.calculateTheValue()` 月历页高 = 320dp + 28dp
                        // （星期行 18dp + 底部 10dp）；`life_timeline_almanac_weather_new.xml`
                        // `life_content_layout` marginTop=5dp。本地月历区 = 18dp + 320dp，故留 15dp。
                        // 真机 1260px@3.5x 实测：官方卡顶 1542px，本地原为 1498px（差 44px≈12.6dp）。
                        Spacer(Modifier.height(15.dp))
                        // 日期变化时按官方 ViewFlipper 方式左右平移切换（不是原地改文字）。
                        AlmanacSummaryCardSwitcher(
                            date = selectedDate,
                            today = today,
                            onOpen = onOpenDay,
                            onOpenSchedule = onOpenSchedule,
                        )
                        // 摘要卡 ↔ 三小卡：官方 7dp = 三小卡行 marginTop 5dp + 列表项间隔 2dp。
                        // （真机实测卡底 1884px → 小卡顶 1909px，25px≈7.1dp。）
                        Spacer(Modifier.height(2.dp))
                        MiniCardsRow(
                            date = selectedDate,
                            weather = weather,
                            onOpenWeather = onOpenWeather,
                            onOpenAuspicious = onOpenAuspicious,
                            onWellness = onWellness,
                        )
                    }
                    // 官方 `layout_calendar_tools_card.xml` 自带 layout_marginTop=10dp；
                    // 白底在 y≈2160 结束，工具卡顶 y≈2195（35px=10dp）。
                    Spacer(Modifier.height(9.4.dp))
                    ToolsGrid(
                        onOpenFestivalList = onOpenFestivalList,
                        onOpenDateCalc = onOpenDateCalc,
                        onOpenAuspicious = onOpenAuspicious,
                        onOpenCompass = onOpenCompass,
                    )
                    Spacer(Modifier.height(10.dp))
                    WellnessCard(
                        modifier = Modifier.bringIntoViewRequester(wellnessRequester),
                        onOpen = onOpenWellness,
                    )
                    Spacer(Modifier.height(10.dp))
                    UpcomingFestivalsCard(
                        date = selectedDate,
                        onOpenAll = onOpenFestivalList,
                        onOpenFestival = onOpenFestival,
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }

    if (showMonthPicker) {
        MonthPickerDialog(
            year = shownYear,
            month = shownMonth,
            onDismiss = { showMonthPicker = false },
            onPick = { y, m ->
                showMonthPicker = false
                jumpTo(y, m)
            },
        )
    }
}

// ------------------------------------------------------------------ 顶部栏

/// 标题右侧「年月下拉」白圆直径。官方布局写的是 14dp，但真机/官方截图里白圆约 20dp
/// （与 18sp 标题几乎等高），按 14dp 铺会显得「太小、看不清三角」；与 iOS 端一致取 20。
private val MonthDropDiameter = 20.dp

@Composable
private fun CalendarTopBar(
    year: Int,
    month: Int,
    onPickMonth: () -> Unit,
    onWellness: () -> Unit,
    onAdd: () -> Unit,
    showToday: Boolean,
    onToday: () -> Unit,
) {
    // 官方 `fragment_ecalendar2.xml`：标题 `LinearLayout02` 用 layout_centerInParent 居中，
    // 右侧 `main_backToday_Button01`（今，buttonType=18）+ `ivUgcAdd`（＋，icon_home_notehub，46dp 槽位）。
    // 布局是 RelativeLayout，标题与两侧互不挤占，因此这里用 Box 的绝对对齐而不是 weight 中缝。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(46.dp),
    ) {
        // 左：养生入口（官方 `ivDailyFortune` 156×98px @ [53,178]，图片含「养生」二字）
        Image(
            painter = painterResource(R.drawable.ic_header_wellness),
            contentDescription = "养生",
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 15.1.dp)
                .width(44.6.dp)
                .height(28.dp)
                .clickable(onClick = onWellness),
        )

        // 中：年 + 月 + 下拉圆钮（始终在屏幕水平中心）
        Row(
            modifier = Modifier.align(Alignment.Center).clickable(onClick = onPickMonth),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "%d年%02d月".format(year, month),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.width(4.dp))
            Image(
                painter = painterResource(R.drawable.ic_home_calendar_more),
                contentDescription = null,
                modifier = Modifier.size(MonthDropDiameter),
            )
        }

        // 右：今 + ＋（今：选中今天时 alpha=0 但保留 46dp 槽位，＋ 不位移）
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .alpha(if (showToday) 1f else 0f)
                    .clickable(enabled = showToday, onClick = onToday),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.icon_home_jin),
                    contentDescription = if (showToday) "回到今天" else null,
                    modifier = Modifier.height(30.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.icon_home_notehub),
                    contentDescription = "新建",
                    modifier = Modifier.height(30.dp),
                )
            }
        }
    }
}

@Composable
private fun WeekHeader(weekStart: WeekStart) {
    val labels = if (weekStart == WeekStart.SUNDAY) {
        listOf("日", "一", "二", "三", "四", "五", "六")
    } else {
        listOf("一", "二", "三", "四", "五", "六", "日")
    }
    // 官方 `main_monthview2.xml:42-45`：WeekTitleView 高 18dp、paddingTop 6dp；
    // `WeekTitleView.init()` 字号 11dp、颜色 `gray5 = #333333`，文字在剩余 12dp 内垂直居中。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
            .background(AppColor.CardBg)
            .padding(top = 6.dp),
    ) {
        labels.forEach { label ->
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = AppColor.WeekTitle,
                    // 12dp 内容区里按字体墨迹垂直居中（官方 WeekTitleView 用 FontMetrics 居中），
                    // unbounded 避免行盒被 12dp 压扁裁掉笔画。
                    modifier = Modifier.wrapContentHeight(unbounded = true),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ 月历网格

@Composable
private fun MonthGrid(
    year: Int,
    month: Int,
    weekStart: WeekStart,
    /** 固定区高，行高按当月行数均分（官方 `MyMonthView.cellHeight = 320dp / 行数`）。 */
    areaHeight: Dp,
    selectedDate: SolarDate,
    today: SolarDate,
    /** 点「补位日期」路径下被点的相邻月日期；普通翻月时为 null（R25 边界修复）。 */
    fillerPicked: SolarDate?,
    onSelectDate: (SolarDate) -> Unit,
    onOpenDay: (SolarDate) -> Unit,
    onPickOutOfMonth: (SolarDate) -> Unit,
) {
    val cells = remember(year, month, weekStart) {
        LunarEngine.monthGrid(year, month, weekStart)
    }
    val weeks = remember(cells) { cells.chunked(7) }
    // 选中日按「页」预选，不对全局 selectedDate 做响应：
    // 官方相邻月 View 在翻出来之前就已 `setData(list, 1)`（选中 1 号）——
    // `h0.java:246-251`（上一月 View）/`:269-274`（下一月 View）；今天所在月取今天（`h0.java:144-146`、`c():554-560`）。
    // 这样翻月动画一开始，新月页就已经画好红框；OnScrollEnd 到站再改全局选中日时，视觉效果不跳变。
    val picked = fillerPicked
    val pageSelectedDate = remember(cells, selectedDate, today, year, month, picked) {
        when {
            // ① 本页月份 == 全局选中日的月份 → 用全局选中日（含本页内真实日期的月末/月初）。
            selectedDate.year == year && selectedDate.month == month -> selectedDate
            // ② 点「补位日期」：旧页补位格 + 目标页 42 格内都要立刻有红框
            //    （官方 `MyMonthView.onSingleTapUp:3443-3474` 先改 nowView_date，
            //     `h0.e.a:306-315` 先 setDate + 再启动翻页）。
            //    只有这条显式路径允许把红框画在补位格上——不能直接拿全局 selectedDate 匹配 42 格，
            //    否则选 11/30 滑到 12 月时，12 月首页会误把红框画在 11/30 补位格（R25 边界 bug）。
            picked != null && cells.any { it.info.date == picked } -> picked
            // ③ 本页是今天所在月 → 今天（翻回本月时选中今天，而不是 1 号）。
            year == today.year && month == today.month -> today
            // ④ 其它月 → 1 号。
            else -> SolarDate(year, month, 1)
        }
    }
    val cellHeight = areaHeight / weeks.size.coerceAtLeast(1)
    val compact = weeks.size >= 6
    val cellTextOffsets = rememberCellTextOffsets(compact)
    // 官方 `MyMonthView`：`marginLeftAndRigh = 2dp`，`cellWidth = (viewWidth - 2*2dp)/7`
    // （`MyMonthView.java:208`、`:2386`、绘制起点 `:1307`）。星期行仍是整宽 7 等分。
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth().height(cellHeight)) {
                week.forEach { cell ->
                    DayCell(
                        modifier = Modifier.weight(1f),
                        cell = cell,
                        selected = cell.info.date == pageSelectedDate,
                        today = cell.info.date == today,
                        compact = compact,
                        dateTop = cellTextOffsets.first,
                        lunarTop = cellTextOffsets.second,
                        onClick = {
                            when {
                                cell.info.date == selectedDate -> onOpenDay(cell.info.date)
                                !cell.inCurrentMonth -> onPickOutOfMonth(cell.info.date)
                                else -> onSelectDate(cell.info.date)
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 官方格子几何（`MyMonthView.java:1297`、`:1341`、`:1353`、`:1366`）：
 *
 * ```java
 * f16  = twodp * 1.5f + cellHeight * row;                    // 行顶 = 行首 + 3dp
 * f18  = cell_ad_width + twodp * 2.5f;                       // 宽 = 44 + 5 = 49dp
 * top  = twodp + f16;                                        // 框顶 = 行首 + 3 + 2 = 5dp
 * bot  = textSize_gongli + f16 + padding + textSize_nongli
 *        + gongliToNongli + padding + twodp * 2;              // 行首 + 3 + 51 + gongliToNongli
 * ```
 *
 * 即：框顶距行首 **5dp**（不是 2dp —— 2dp 只是粗心把 `twodp` 当成了全部偏移），
 * 高 `49 + gongliToNongli` = **51dp（5 行）/ 50dp（6 行）**，圆角 `twodp*4 = 8dp`。
 *
 * 由框底 − 小字基线可知：**小字基线到框底恒为 9dp**
 * （行首 + 54 + gongliToNongli − (行首 + 33 + 12 + gongliToNongli)）。
 * 之前把框顶写成 2dp（少 3dp），框整体偏上 3dp，小字距下边框只剩 6dp（少 1/3），
 * 选中非今日日期时「节日文字贴下边框」的观感差异即由此产生（R31）。
 */
private val DayHighlightWidth = 49.dp
private val DayHighlightHeight = 51.dp
private val DayHighlightHeightCompact = 50.dp

/** 框顶 = 行首 + `twodp * 1.5 + twodp` = 行首 + 5dp（`MyMonthView.java:1297`、`:1341`）。 */
private val DayHighlightTop = 5.dp

/** 圆角 = `twodp * 4` = 8dp（`MyMonthView.java:1342`、`:1354`、`:1367`）。 */
private val DayHighlightRadius = 8.dp

/** 描边宽 `dip2px(1.5f)`，`Canvas.drawRoundRect(..., STROKE)` 以路径为中心（`MyMonthView.java:249`、`:1343`）。 */
private val DayHighlightStroke = 1.5.dp

/** 官方日号字体：`assets/avenir_medium.ttf`（`MyMonthView.Init()`），字号 25dp（大字号 26dp）。 */
private val AvenirMedium = FontFamily(Font(R.font.avenir_medium))
private val DayNumberFontSize = 25.sp

/**
 * R32：官方摘要卡/工具卡在 XML 里统一 `includeFontPadding="false"`（+ 必要时显式 lineHeight），
 * Compose 默认会按系统字体度量加字体内边距，不同机型 CJK 字体度量不同会把后续卡片整体下推
 * （真机 vs 模拟器实测累计差 63px）。摘要卡/工具卡文本用此样式固定行盒。
 */
private val NoFontPadding = PlatformTextStyle(includeFontPadding = false)

/**
 * 官方文字基线（`MyMonthView.drawRow()`，jadx `common/MyMonthView.java`）：
 * - 行顶 `f16 = cellHeight * row + 1.5 * twodp`（`twodp` = 2dp）→ **行首 + 3dp**；`:1297`
 * - 公历号基线 `f27 = f16 + textSize_gongli + padding` = 行首 + 3 + 25 + 5 = **行首 + 33dp**；`:1414`
 * - 农历小字基线 `f11 = f27 + textSize_nongli + gongliToNongli`；`:1453`
 *   `gongliToNongli = size >= 6 ? twodp / 2 : twodp`（`:2390-2396`）→ 6 行月 1dp、5 行月 2dp
 *   ⇒ **行首 + 47dp（5 行）/ 行首 + 46dp（6 行）**
 *
 * 于是「日号底部 ↔ 农历/节日文字顶部」的视觉间距 = 12dp 基线距 − 小字上缘留白；
 * 真机 1260px@3.5x 实测 ink 间距 = **15px（≈4.3dp）**。
 *
 * ⚠️ 这里**只声明官方基线**，具体偏移一律由字体度量实时反算（见 [rememberCellTextOffsets]），
 * 不要再写死「行盒顶部偏移」的魔法数字 —— 之前写死 33dp 时行盒高度与基线不重合，
 * 日号与小字实际只差 6px（≈1.7dp），看起来贴在一起。
 */
private val OfficialDateBaseline = 33.dp

/** 农历小字基线（5 行月）。 */
private val OfficialLunarBaseline = 47.dp

/** 农历小字基线（6 行月，`gongliToNongli` 取 `twodp / 2`）。 */
private val OfficialLunarBaselineCompact = 46.dp

private val LunarLabelFontSize = 12.sp

/**
 * 由「官方基线」反算两个 Text 的 `Modifier.offset(y)`。
 *
 * `Text` 的布局盒顶到首行基线之间有一段字体上缘留白（随字号/字体变化），
 * 直接把基线值当 offset 用会短掉这一截。这里用 `TextMeasurer` 量出 `firstBaseline`，
 * 令 `offset + firstBaseline == 官方基线`，与官方 `canvas.drawText(..., baselineY, ...)`
 * 等价；字号或字体变了也会自动跟随，不会再出现「改别处把这个间距带偏」。
 */
@Composable
private fun rememberCellTextOffsets(compact: Boolean): Pair<Dp, Dp> {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val dateStyle = remember { TextStyle(fontSize = DayNumberFontSize, fontFamily = AvenirMedium) }
    val lunarStyle = remember { TextStyle(fontSize = LunarLabelFontSize) }
    return remember(measurer, density, compact) {
        with(density) {
            val dateFirstBaseline = measurer.measure(AnnotatedString("0"), dateStyle).firstBaseline
            val lunarFirstBaseline = measurer.measure(AnnotatedString("初"), lunarStyle).firstBaseline
            val lunarTarget = if (compact) OfficialLunarBaselineCompact else OfficialLunarBaseline
            (OfficialDateBaseline.toPx() - dateFirstBaseline).toDp() to
                (lunarTarget.toPx() - lunarFirstBaseline).toDp()
        }
    }
}

/**
 * 日期单元格 —— 视觉状态严格对齐官方 `MyMonthView.drawRow()`
 * （jadx 证据：`common/MyMonthView.java:1314-1392`，另见 docs/02 §3.2）。
 *
 * | 状态 | 底/框 | 公历号 | 农历小字 |
 * |---|---|---|---|
 * | 今日 + 选中 | `#D03D3D` 实心圆角块（1.5dp 同色描边） | 白 | 白 |
 * | 今日 + 未选中 | `#D03D3D` 50% 透明实心块（同色描边 50%） | 白 | 白 |
 * | 选中 + 非今日 | 无底，`#D03D3D` 1.5dp 描边圆角框 | 正常色（周末红/平日黑） | 正常色（节日绿/节气红） |
 * | 普通 | 无 | 同上 | 同上 |
 */
@Composable
private fun DayCell(
    modifier: Modifier = Modifier,
    cell: MonthCell,
    selected: Boolean,
    today: Boolean,
    /** 6 行月：高亮块 50dp、农历基线抬 1dp（官方 `gongliToNongli` 变化）。 */
    compact: Boolean,
    /** 公历号 Text 顶端偏移（由官方基线反算，见 [rememberCellTextOffsets]）。 */
    dateTop: Dp,
    /** 农历/节日 Text 顶端偏移（同上）。 */
    lunarTop: Dp,
    onClick: () -> Unit,
) {
    val info = cell.info
    val label = remember(info.date) { DayLabelResolver.resolve(info, AppContainer.festivals) }
    val holiday = remember(info.date) { AppContainer.festivals.holidayStatusOf(info.date) }

    // 官方把「今天」和「选中」画成两个互斥的框（今天优先），今日文字转白；
    // 选中非今日只画描边、文字保持原色（MyMonthView.java:1322-1392）。
    val todaySelected = today && selected
    val selectedOnly = selected && !today

    val weekend = info.date.dayOfWeek == 7 || info.date.dayOfWeek == 6

    // 非本月补位：官方用「同色 15% alpha」而不是统一灰（MyMonthView `color_*_other = argb(38, …)`）：
    // 周末日号 #D03F3F 15%、平日 #000 15%；节日 #24A44F 15%、节气/月名/数九 #EB3C3C 15%。
    val dayColor = when {
        today -> Color.White
        !cell.inCurrentMonth -> (if (weekend) AppColor.WeekendRed else AppColor.MonthDay).copy(alpha = 0.15f)
        weekend -> AppColor.WeekendRed
        else -> AppColor.MonthDay
    }

    val baseLabelColor = when {
        today -> Color.White
        label.kind == DayLabelKind.IMPORTANT_FESTIVAL || label.kind == DayLabelKind.FESTIVAL ->
            AppColor.FestivalGreen
        label.kind == DayLabelKind.SOLAR_TERM || label.kind == DayLabelKind.SEASONAL ->
            AppColor.SolarTermRed
        // 农历初一的月名：官方按节气红（type=2）绘制（MyMonthView.java:2619-2624、docs/02 §3.3）
        label.kind == DayLabelKind.LUNAR_MONTH -> AppColor.SolarTermRed
        else -> AppColor.MonthLunar
    }
    val labelColor = if (!today && !cell.inCurrentMonth) baseLabelColor.copy(alpha = 0.15f) else baseLabelColor

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            // 高亮块用 Canvas 画（而不是 `background + border`）：
            // 官方 `Canvas.drawRoundRect(rectF, r, r, paint)` 的 STROKE 是**以路径为中心**的，
            // 可见外沿比 rect 各向外扩 0.75dp；Compose 的 `Modifier.border` 画在布局内，
            // 直接用会小 1.5dp、且与官方边缘错位。这里按官方画法「先 fill 再居中 stroke」
            // 逐像素复刻（今日 = FILL_AND_STROKE，选中非今日 = 纯 STROKE）。
            .drawBehind {
                val tint = when {
                    today -> if (todaySelected) AppColor.Accent else AppColor.Accent.copy(alpha = 0.5f)
                    selectedOnly -> AppColor.Accent
                    else -> null
                } ?: return@drawBehind
                val w = minOf(DayHighlightWidth.toPx(), size.width - 2.dp.toPx())
                val h = minOf(
                    (if (compact) DayHighlightHeightCompact else DayHighlightHeight).toPx(),
                    size.height,
                )
                val topLeft = Offset((size.width - w) / 2f, DayHighlightTop.toPx())
                val corner = CornerRadius(DayHighlightRadius.toPx())
                if (today) {
                    drawRoundRect(color = tint, topLeft = topLeft, size = Size(w, h), cornerRadius = corner)
                }
                drawRoundRect(
                    color = tint,
                    topLeft = topLeft,
                    size = Size(w, h),
                    cornerRadius = corner,
                    style = Stroke(width = DayHighlightStroke.toPx()),
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {

        // 官方是「行顶 + 固定基线」顶对齐，不随行高居中：5 行月与 6 行月的日号都落在 33dp 基线。
        Text(
            text = info.date.day.toString(),
            fontSize = DayNumberFontSize,
            fontFamily = AvenirMedium,
            color = dayColor,
            modifier = Modifier.offset(x = (-0.29).dp, y = dateTop),
        )
        Text(
            text = label.text,
            fontSize = LunarLabelFontSize,
            maxLines = 1,
            color = labelColor,
            modifier = Modifier.offset(y = lunarTop),
        )

        if (holiday != null && cell.inCurrentMonth) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(13.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (holiday == HolidayStatus.REST) AppColor.WeekendRed else AppColor.TextTertiary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (holiday == HolidayStatus.REST) "休" else "班",
                    fontSize = 7.5.sp,
                    color = Color.White,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 黄历摘要卡

/**
 * Android View Animation 默认插值器 `AccelerateDecelerateInterpolator.getInterpolation()`：
 * `(cos((t+1)π) + 1) / 2`。
 *
 * 官方 `card_slide_*.xml` 只写了 `<translate>`、未指定 interpolator，
 * `Animation.ensureInterpolator()` 会取默认的 AccelerateDecelerateInterpolator
 * （jadx `tools/life/LifeTimeLineAlmanacWeatherNewCard.java:444-465`、`res/anim/card_slide_in_right.xml`）。
 */
private val ViewAnimationAccelerateDecelerate = Easing { t ->
    (cos((t.toDouble() + 1.0) * PI) / 2.0 + 0.5).toFloat()
}

/**
 * 摘要卡切换容器 —— 对齐官方 `ViewFlipper` 的左右平移动画
 * （jadx `tools/life/LifeTimeLineAlmanacWeatherNewCard.java:444-465`、`:844-860`、`:863-951`）：
 *
 * - 方向：按「新日期 vs 卡片当前显示日期」比较（官方 `isNextDate()`）：
 *   日期变大 → 旧卡向左滑出、新卡从右滑入；日期变小则反向。
 * - 时长 360ms、缓动 = AccelerateDecelerate；**纯平移、无透明度渐变**；
 * - 位移 = 100%p（ViewFlipper = 整行宽度，含卡片左右 10dp 留白），超出容器部分裁剪。
 *
 * 卡片内部回调使用 AnimatedContent 传进来的 `d`（该张卡自己的日期），不能用外部全局 selectedDate，
 * 否则旧卡在滑出过程中会被渲染成新日期的内容。
 */
@Composable
private fun AlmanacSummaryCardSwitcher(
    date: SolarDate,
    today: SolarDate,
    onOpen: (SolarDate) -> Unit,
    onOpenSchedule: (SolarDate) -> Unit,
) {
    AnimatedContent(
        targetState = date,
        modifier = Modifier.fillMaxWidth().clipToBounds(),
        transitionSpec = {
            val forward = targetState.epochDay > initialState.epochDay
            val spec = tween<IntOffset>(durationMillis = 360, easing = ViewAnimationAccelerateDecelerate)
            if (forward) {
                // 新日期更大：新卡从右侧滑入，旧卡向左滑出（card_slide_in_right / card_slide_out_left）。
                slideInHorizontally(spec) { width -> width } togetherWith
                    slideOutHorizontally(spec) { width -> -width }
            } else {
                // 新日期更小：新卡从左侧滑入，旧卡向右滑出（card_slide_in_left / card_slide_out_right）。
                slideInHorizontally(spec) { width -> -width } togetherWith
                    slideOutHorizontally(spec) { width -> width }
            }
        },
        label = "AlmanacSummaryCard",
    ) { d ->
        AlmanacSummaryCard(
            date = d,
            today = today,
            onOpen = { onOpen(d) },
            onOpenSchedule = { onOpenSchedule(d) },
        )
    }
}

@Composable
private fun AlmanacSummaryCard(
    date: SolarDate,
    today: SolarDate,
    onOpen: () -> Unit,
    onOpenSchedule: () -> Unit,
) {
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    // 官方 `setLuckYiJiData`：今天与其它日期的宜忌取词上限不同（见 homeYiJiDescription 注释）。
    val isToday = date == today

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            // R32：官方 `life_content_layout` 为纯色 `#fff8ec`（shape_solidColor），无描边；
            // 旧实现用了 #FDF7EF→#FBF1E4 渐变 + 1dp 边框，真机采样卡内底色 (254,248,237)，
            // 纯色 #FFF8EC 与之一致（截图色彩偏移前）。
            .background(if (AppColor.isDark) AppColor.WarmCardBg else Color(0xFFFFF8EC))
            .clickable(onClick = onOpen)
            // R32：官方卡内左右内边距 10dp（真机大字 ink 起点 78px = 卡左 35 + 43≈12.3dp，
            // 含字形左侧留白），底部 padding 6dp（官方 inner paddingBottom 20px≈5.7dp）。
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = calligraphy(detail.day.lunarDisplay),
                    // R32：官方大字行 ink 高 97px@3.5x ≈ 27.7dp，字号 30dp；旧实现 33sp 实测 ink 107px。
                    style = TextStyle(
                        fontSize = 30.sp,
                        color = AppColor.AccentSoft,
                        fontFamily = CalligraphyFont,
                        fontWeight = FontWeight.Normal,
                        platformStyle = NoFontPadding,
                    ),
                    modifier = Modifier.offset(y = 0.57.dp),
                )
                Spacer(Modifier.weight(1f))
                // 「日程查询」按钮：官方为白底圆角矩形（不是胶囊）+ 日历图标。
                // 真机 1260px@3.5x 实测（`compare/R23/orig_calendar_202612_settled.png`）：
                // 容器 346×101px ≈ 99×29dp，圆角 ~3dp，填充 #FFFDF8、1px 描边 #F5EDE1，
                // 图标 ~20dp、文字 14sp #5C423A（实测 ink 45px≈12.9dp）、右侧 chevron 同色。
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFFFFFDF8))
                        .clickable(onClick = onOpenSchedule)
                        .border(0.5.dp, Color(0xFFF5EDE1), RoundedCornerShape(3.dp))
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // R32：官方按钮左侧是位图日历图标（从原版真机截图抠出，深棕色线性图标），
                    // 不是 emoji；emoji 在部分机型渲染成彩色/黑白字形，尺寸也不稳定。
                    Image(
                        painter = painterResource(R.drawable.home_summary_schedule),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp).offset(x = (-5.14).dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "日程查询",
                        fontSize = 14.sp,
                        color = Color(0xFF5C423A),
                        modifier = Modifier.offset(x = (-5.14).dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "›",
                        fontSize = 14.sp,
                        color = Color(0xFF5C423A),
                        modifier = Modifier.offset(x = (-4.dp)),
                    )
                }
            }

            // 行距对齐官方卡内节奏（真机 ink：大字底 1681 → 干支顶 1725 = 44px≈12.6dp；
            // 干支底 1768 → 周次顶 1808 = 40px≈11.4dp）。
            Spacer(Modifier.height(7.6.dp))

            // 官方 `tv_festival`：干支 + 生肖，原版 ink 545×45px（13sp、#888888），
            // 比大字行多缩进 2dp。
            Text(
                text = "${detail.day.ganzhi.year}年 ${detail.day.ganzhi.month}月 " +
                    "${detail.day.ganzhi.day}日[属${detail.day.zodiac}]",
                style = TextStyle(
                    fontSize = 13.sp,
                    letterSpacing = 0.25.sp,
                    color = if (AppColor.isDark) AppColor.TextSecondary else Color(0xFF888888),
                    platformStyle = NoFontPadding,
                ),
                modifier = Modifier.padding(start = 2.dp),
            )

            Spacer(Modifier.height(7.4.dp))

            Row(
                modifier = Modifier.padding(start = 2.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    // 官方「第N周 周X [N天后]」：见 summaryWeekLine 注释（段间单空格、0 天不显示）。
                    text = summaryWeekLine(
                        detail.day.weekOfYear,
                        detail.day.weekName,
                        LunarEngine.daysBetween(today, date),
                    ),
                    // 官方 `tv_more_info`：13dp / #222222；TextView 行高 54px=15.4dp。
                    style = TextStyle(
                        fontSize = 13.sp,
                        lineHeight = 15.4.sp,
                        lineHeightStyle = LineHeightStyle(
                            LineHeightStyle.Alignment.Center,
                            LineHeightStyle.Trim.Both,
                        ),
                        color = AppColor.TextPrimary,
                        platformStyle = NoFontPadding,
                    ),
                    modifier = Modifier.offset(x = 0.29.dp, y = (-2.57).dp),
                )
                // 原版 `tv_more_info` → 宜图标：ink 间距约 33.7dp（周文字尾 324 → 宜文字 433）
                Spacer(Modifier.width(12.8.dp))
                // 官方 `iv_home_yi` / `iv_home_ji`：18dp 位图印章，不是文字 tag。
                Image(
                    painter = painterResource(R.drawable.home_summary_yi),
                    contentDescription = "宜",
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    // 官方：今天最多 3 词 / 6 码点；其它日期最多 2 词 / 4 码点（单字词跳过）。
                    text = homeYiJiDescription(detail.yi, if (isToday) 6 else 4, if (isToday) 3 else 2),
                    style = TextStyle(
                        fontSize = 13.sp,
                        color = AppColor.TextPrimary,
                        platformStyle = NoFontPadding,
                    ),
                    maxLines = 1,
                    modifier = Modifier.offset(y = (-2.57).dp),
                )
                Spacer(Modifier.width(12.3.dp))
                Image(
                    painter = painterResource(R.drawable.home_summary_ji),
                    contentDescription = "忌",
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = homeYiJiDescription(detail.ji, if (isToday) 6 else 4, if (isToday) 3 else 2),
                    style = TextStyle(
                        fontSize = 13.sp,
                        color = AppColor.TextPrimary,
                        platformStyle = NoFontPadding,
                    ),
                    maxLines = 1,
                    modifier = Modifier.offset(y = (-2.57).dp),
                )
                Spacer(Modifier.width(1.dp))
                Image(
                    painter = painterResource(R.drawable.ic_home_yi_ji_more),
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

/**
 * 官方摘要卡第一行「第N周 周X [N天后/N天前]」。
 *
 * 原文（jadx `LifeTimeLineAlmanacWeatherNewCard.setHuangLiData:1072-1084`）：
 * ```
 * sb.append("第").append(getWeekOfYear(y, m, d)).append("周")
 *   .append(" ")                       // PPSLabelView.Code == 一个普通空格
 *   .append(weekNameOf(y, m, d));      // R.array.zhouX：周日…周六
 * String desc = getDayIntervalDescription(y, m, d);   // "" / "N天后" / "N天前"
 * if (!TextUtils.isEmpty(desc)) sb.append(" ").append(desc);
 * ```
 * 要点：
 * ① 段间**只有 1 个空格**（旧实现写成 2 个）；
 * ② 天数差是「今天 → 选中日」的整日差，**不是**「距下一个节日」；
 * ③ 选中日就是今天时差为 0，官方不追加后缀。
 * 真机对照（1260x2800@560dpi）：今天「第48周 周六」、2026-11-30「第49周 周一 2天后」、
 * 2027-01-01「第1周 周五 34天后」。
 */
private fun summaryWeekLine(weekOfYear: Int, weekName: String, dayDelta: Int): String {
    val sb = StringBuilder()
    sb.append('第').append(weekOfYear).append('周').append(' ').append(weekName)
    if (dayDelta != 0) {
        sb.append(' ')
        sb.append(abs(dayDelta))
        sb.append(if (dayDelta < 0) "天前" else "天后")
    }
    return sb.toString()
}

/**
 * 官方 `getHomeYiJiDescription()`（jadx `LifeTimeLineAlmanacWeatherNewCard.java:588-609`）：
 * 宜/忌词按**码点数**截断 —— 单字词（码点 < 2）直接跳过，累计码点不超过 [maxCodepoints]，
 * 最多取 [maxWords] 个词，词间 1 个空格；没有可用词时返回「暂无」。
 *
 * 调用处（`setLuckYiJiData:1309-1316`）：
 * ```
 * boolean isToday = 选中日 == 今天;
 * int maxCodepoints = isToday ? 6 : 4;
 * int maxWords      = isToday ? 3 : 2;
 * ```
 * 真机对照：今天 →「祭祀 扫舍 破土」（3 词）；2026-11-30 →「祭祀 沐浴」（2 词）。
 */
private fun homeYiJiDescription(words: List<String>, maxCodepoints: Int, maxWords: Int): String {
    if (words.isEmpty()) return "暂无"
    val sb = StringBuilder()
    var used = 0
    for (w in words.take(maxWords)) {
        val cp = w.codePointCount(0, w.length)
        if (cp < 2) continue
        if (used + cp > maxCodepoints) continue
        if (sb.isNotEmpty()) sb.append(' ')
        sb.append(w)
        used += cp
    }
    return sb.toString()
}

// ------------------------------------------------------------------ 三小卡

@Composable
private fun MiniCardsRow(
    date: SolarDate,
    weather: WeatherSnapshot?,
    onOpenWeather: () -> Unit,
    onOpenAuspicious: () -> Unit,
    onWellness: () -> Unit,
) {
    val shichen = remember { currentShichen() }
    // 官方 `view_home_weather_function_card.xml`：白底容器 + 顶部 5dp + 三卡 62dp + 底部 10dp。
    // 白底由上层通栏容器绘制（R46），本行只负责内部间距；底部恢复官方的 10dp，
    // 使白底在卡底之下再延伸 10dp 后才出现工具卡前的灰缝。
    // 卡宽：`HomeWeatherFunctionCardView.setDefaultWeights()`（jadx `:1776-1793`）在 2 个功能卡时
    // 天气槽 weight=2、功能区 weight=2（`Math.max(1f, count)`），即天气占整行一半、每个功能卡再平分
    // 另一半；功能槽自带 5dp 左边距（`item_home_function_slot.xml` layout_marginStart）。
    // 真机实测（1260px@3.5x）：天气 595px=170dp、功能卡各 280px=80dp、卡间距 18px≈5dp。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 5.dp, bottom = 10.dp),
    ) {
        WeatherMiniCard(Modifier.weight(1f), weather, onOpenWeather)
        Row(Modifier.weight(1f)) {
            LuckyMiniCard(Modifier.weight(1f).padding(start = 5.dp), onOpenAuspicious)
            ShichenMiniCard(Modifier.weight(1f).padding(start = 5.dp), shichen, onWellness)
        }
    }
}

/** 官方三小卡：`#FFF8EC → #F5F8FD` 竖向渐变、10dp 圆角、无描边。 */
@Composable
private fun MiniCardBox(
    modifier: Modifier = Modifier,
    topPadding: Dp = 6.dp,
    onClick: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .height(62.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFFFFF8EC), Color(0xFFF5F8FD)))
                    .let { if (AppColor.isDark) Brush.verticalGradient(listOf(AppColor.WarmCardBg, AppColor.WarmCardBg)) else it },
            )
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 8.dp, top = topPadding, bottom = 9.dp),
        content = content,
    )
}

@Composable
private fun WeatherMiniCard(
    modifier: Modifier,
    weather: WeatherSnapshot?,
    onClick: () -> Unit,
) {
    MiniCardBox(modifier, topPadding = 6.dp, onClick = onClick) {
        Text(
            text = weather?.let { "${it.now.temp}°" } ?: "—°",
            fontSize = 24.sp,
            color = Color(0xFF007AFF),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart),
        )
        val iconRes = weather?.now?.icon?.let { weatherCardIconRes(it) }
        if (iconRes != null) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = "天气",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(30.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
        } else {
            Text(
                text = weather?.now?.icon?.let { app.wannianli.weather.WeatherIcon.emoji(it) } ?: "🌤️",
                fontSize = 26.sp,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Text(
            text = weather?.now?.text ?: "天气",
            fontSize = 13.sp,
            color = Color(0xFF222222),
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomStart),
        )
        Row(
            modifier = Modifier.align(Alignment.BottomEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (weather != null) {
                Image(
                    painter = painterResource(R.drawable.home_weather_location),
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = weatherCityLabel(weather.city.name),
                    fontSize = 13.sp,
                    color = Color(0xFF666666),
                    maxLines = 1,
                    modifier = Modifier.widthIn(max = 70.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Image(
                painter = painterResource(R.drawable.home_function_more),
                contentDescription = null,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}

@Composable
private fun LuckyMiniCard(modifier: Modifier, onClick: () -> Unit) {
    FunctionMiniCard(
        modifier = modifier,
        title = "查吉日",
        onClick = onClick,
        icon = {
            Image(
                painter = painterResource(R.drawable.ic_tile_ji),
                contentDescription = null,
                modifier = Modifier.height(32.dp).widthIn(max = 64.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
        },
    )
}

@Composable
private fun ShichenMiniCard(
    modifier: Modifier,
    shichen: ShichenMoment,
    onClick: () -> Unit,
) {
    FunctionMiniCard(
        modifier = modifier,
        title = shichen.action,
        onClick = onClick,
        icon = {
            // 官方为「时辰书法 + 红色小方角标」（真机实测：书法 ink 153×75px≈43.7×21.4dp，
            // 角标 23×27px≈6.6×7.7dp、红 #BA0C09、白字，垂直方向贴书法下沿）。
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = calligraphy(shichen.name),
                    fontSize = 23.sp,
                    color = Color(0xFF0D0C0C),
                    fontFamily = CalligraphyFont,
                )
                Spacer(Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .padding(bottom = 1.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(Color(0xFFBA0C09))
                        .padding(horizontal = 0.5.dp, vertical = 0.25.dp),
                ) {
                    Text(shichen.name.first().toString(), fontSize = 5.5.sp, color = Color.White)
                }
            }
        },
    )
}

/** 官方 `item_home_function_slot.xml`：8dp 左右、4dp 上、6dp 下；图标区 32dp；标题行 18dp。 */
@Composable
private fun FunctionMiniCard(
    modifier: Modifier,
    title: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    MiniCardBox(modifier, topPadding = 4.dp, onClick = onClick) {
        Column(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(32.dp),
                contentAlignment = Alignment.CenterStart,
            ) { icon() }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    color = Color(0xFF2B2B2B),
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Image(
                    painter = painterResource(R.drawable.home_function_more),
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

private val BEIJING_DISTRICTS = setOf(
    "海淀", "朝阳", "丰台", "石景山", "通州", "昌平", "大兴", "顺义", "房山", "门头沟", "怀柔", "平谷", "密云", "延庆",
)

private fun weatherCityLabel(name: String): String =
    if (name in BEIJING_DISTRICTS) "${name}区" else name

/** 和风 icon code → APK 官方天气图标（`icon_weather_calendar_*`）。 */
private fun weatherCardIconRes(code: String): Int? {
    val c = code.toIntOrNull() ?: return null
    val night = c in 150..153
    return when (c) {
        100, 150 -> if (night) R.drawable.icon_weather_calendar_sunny_n else R.drawable.icon_weather_calendar_sunny
        101, 102, 103, 151, 152, 153 ->
            if (night) R.drawable.icon_weather_calendar_mostlycloudy_n else R.drawable.icon_weather_calendar_mostlycloudy
        104, 154 -> R.drawable.icon_weather_calendar_cloudy
        300, 301, 305, 309, 310 -> R.drawable.icon_weather_calendar_chancerain
        302, 303, 304 -> R.drawable.icon_weather_calendar_storm
        306, 307, 308, 311, 312, 315, 316, 317, 318, 399 -> R.drawable.icon_weather_calendar_rain
        313 -> R.drawable.icon_weather_calendar_icyrain
        400, 401 -> R.drawable.icon_weather_calendar_chancesnow
        402, 403, 404, 405, 406, 407, 408, 409, 410, 456, 457, 499 -> R.drawable.icon_weather_calendar_snow
        500, 501, 509, 510, 511, 512, 513, 514, 515 -> R.drawable.icon_weather_calendar_fog
        503, 504, 507, 508 -> R.drawable.icon_weather_calendar_dust
        else -> null
    }
}

internal data class ShichenMoment(val name: String, val action: String, val range: String)

/** 十二时辰养生短句（官方卡片显示「未时 / 清小肠」这类两行结构）。 */
internal fun currentShichen(time: LocalTime = LocalTime.now()): ShichenMoment {
    val h = time.hour
    return when {
        h == 23 || h < 1 -> ShichenMoment("子时", "养胆", "23:00-01:00")
        h < 3 -> ShichenMoment("丑时", "养肝", "01:00-03:00")
        h < 5 -> ShichenMoment("寅时", "养肺", "03:00-05:00")
        h < 7 -> ShichenMoment("卯时", "通大肠", "05:00-07:00")
        h < 9 -> ShichenMoment("辰时", "养胃", "07:00-09:00")
        h < 11 -> ShichenMoment("巳时", "养脾", "09:00-11:00")
        h < 13 -> ShichenMoment("午时", "养心", "11:00-13:00")
        h < 15 -> ShichenMoment("未时", "清小肠", "13:00-15:00")
        h < 17 -> ShichenMoment("申时", "通膀胱", "15:00-17:00")
        h < 19 -> ShichenMoment("酉时", "固肾", "17:00-19:00")
        h < 21 -> ShichenMoment("戌时", "护心包", "19:00-21:00")
        else -> ShichenMoment("亥时", "养三焦", "21:00-23:00")
    }
}

// ---------------------------------------------------------------- 实用工具

@Composable
private fun ToolsGrid(
    onOpenFestivalList: () -> Unit,
    onOpenDateCalc: () -> Unit,
    onOpenAuspicious: () -> Unit,
    onOpenCompass: () -> Unit,
) {
    // R32：逐项对齐官方 `layout_calendar_tools_card.xml` / `view_calendar_tools_item.xml`：
    // - 卡片：左右 10dp、白底 r12、paddingBottom 12dp（官方无描边）
    // - 标题：18dp bold #222，行高 25dp，marginTop 12dp，marginStart 12dp
    // - 更多：14dp #aaa + 右箭头 11dp，槽高 44dp，paddingStart 10dp、marginEnd 10dp
    // - 格子：marginTop 14dp、左右 4dp；图标 48dp；文字 14dp / #222 60% / 行高 20dp / 距图标 5dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(Color.White),
    ) {
        // R46：官方标题是 25dp 高的 TextView（marginTop 12dp，文字垂直居中）；
        // 「更多」是 44dp 高的 TextView 上下约束到标题顶/底（即比标题上下各溢出 9.5dp，
        // 文字中心与标题中心对齐）。旧实现两者同处一条 44dp 行，标题行盒比原版低 9.5dp，
        // 导致工具卡内部整体压低、与白底/灰缝对不上。这里拆成固定 25dp 的 Box。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 10.dp, top = 12.dp)
                .height(25.dp),
        ) {
            Text(
                "实用工具",
                modifier = Modifier.align(Alignment.CenterStart),
                style = TextStyle(
                    fontSize = 18.sp,
                    color = Color(0xFF222222),
                    fontWeight = FontWeight.Bold,
                    platformStyle = NoFontPadding,
                ),
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd).height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "更多",
                    style = TextStyle(
                        fontSize = 14.sp,
                        color = Color(0xFFAAAAAA),
                        platformStyle = NoFontPadding,
                    ),
                    modifier = Modifier.offset(x = 0.86.dp, y = (-2.57).dp),
                )
                Spacer(Modifier.width(2.dp))
                Image(
                    painter = painterResource(R.drawable.ic_home_card_more_gray),
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            ToolItem(R.drawable.ic_tool_festival, "节日节气", Modifier.weight(1f), onOpenFestivalList)
            ToolItem(R.drawable.ic_tool_calculator, "日期计算", Modifier.weight(1f), onOpenDateCalc)
            ToolItem(R.drawable.ic_tool_ji, "吉日查询", Modifier.weight(1f), onOpenAuspicious)
            ToolItem(R.drawable.ic_tool_luopan, "罗盘", Modifier.weight(1f), onOpenCompass)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ToolItem(
    iconRes: Int,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = label,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            label,
            style = TextStyle(
                fontSize = 14.sp,
                color = Color(0x99222222),
                lineHeight = 20.sp,
                platformStyle = NoFontPadding,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WellnessCard(
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val now = rememberNow()
    val period = WellnessSchedule.at(now.hour)
    val cardShape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .height(211.4.dp)
            .clip(cardShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFEFD5), Color(0xFFFFE4C0))))
            .clickable(onClick = onOpen),
    ) {
        // 官方 `ivBottomDecoration`：345:74，底部对齐，裁到卡片圆角内。
        Image(
            painter = painterResource(R.drawable.shili_wellness_card_bottom),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.9.dp),
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
        )
        // `tvCardTitle`：18dp bold #222，marginTop/Start 12dp，高 25dp；固定行盒居中，避免设备字体度量差。
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 12.dp)
                .height(25.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = "时历养生",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF222222),
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
            )
        }
        // `tvViewDetail`：14dp #222，alpha 0.5，高 44dp，右 10dp，垂直居中对齐标题。
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 10.dp, top = 2.6.dp)
                .height(44.dp)
                .alpha(0.5f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "查看详情",
                fontSize = 14.sp,
                color = Color(0xFF222222),
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
            )
            Spacer(Modifier.width(1.dp))
            Image(
                painter = painterResource(R.drawable.ic_home_card_more_gray),
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFF222222)),
            )
        }
        // `shiliWellnessDial`：144dp，left 15dp，top = 标题下 15dp。
        WellnessDial(
            size = 144.dp,
            now = now,
            periodOrdinal = WellnessSchedule.ordinalOf(now.hour),
            modifier = Modifier.align(Alignment.TopStart).offset(x = 15.dp, y = 52.dp),
        )
        // `tvCurrentPeriod`：28dp 高胶囊，left = 表盘右 + 20dp，right 12dp。
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 179.dp, end = 12.dp)
                .offset(y = 52.dp)
                .height(28.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(Color(0x14A1301F)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "${period.name} ${period.homeRange}",
                fontSize = 16.sp,
                lineHeight = 21.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFA1301F),
                maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
            )
        }
        // 宜 / 忌：left = 表盘右 + 18dp，top = 胶囊底 + 15dp，右 12dp。
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 177.dp, end = 12.dp)
                .offset(y = 95.4.dp),
        ) {
            WellnessItems(
                badge = R.drawable.img_slys_yi,
                dot = Color(0xFF09924D),
                items = period.yi,
            )
            Spacer(Modifier.height(16.6.dp))
            WellnessItems(
                badge = R.drawable.img_slys_ji,
                dot = Color(0xFFC81F16),
                items = period.ji,
            )
        }
    }
}

@Composable
private fun WellnessItems(
    badge: Int,
    dot: Color,
    items: List<String>,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(badge),
            contentDescription = null,
            modifier = Modifier.size(27.dp),
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            items.take(2).forEachIndexed { index, item ->
                if (index > 0) Spacer(Modifier.height(2.dp))
                Box(Modifier.height(17.7.dp), contentAlignment = Alignment.CenterStart) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(dot))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = item,
                            fontSize = 15.sp,
                            color = Color(0xFF53140A),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = androidx.compose.ui.text.TextStyle(
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpcomingFestivalsCard(
    date: SolarDate,
    onOpenAll: () -> Unit,
    onOpenFestival: (String, SolarDate) -> Unit,
) {
    val upcoming = remember(date) {
        val list = ArrayList<Pair<app.wannianli.festival.Festival, SolarDate>>()
        list += AppContainer.festivals.festivalsOfYear(date.year)
        list += AppContainer.festivals.festivalsOfYear(date.year + 1)
        list.filter { it.second >= date }
            .distinctBy { it.first.name to it.second.epochDay }
            .sortedBy { it.second.epochDay }
            .take(3)
    }
    if (upcoming.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(Color.White)
            .padding(vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "近期节日",
                fontSize = 16.sp,
                color = Color(0xFF222222),
                fontWeight = FontWeight.Medium,
                style = TextStyle(platformStyle = NoFontPadding),
            )
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.clickable(onClick = onOpenAll),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "更多",
                    style = TextStyle(
                        fontSize = 14.sp,
                        color = Color(0xFFAAAAAA),
                        platformStyle = NoFontPadding,
                    ),
                )
                Spacer(Modifier.width(2.dp))
                Image(
                    painter = painterResource(R.drawable.ic_home_card_more_gray),
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        upcoming.forEach { (festival, day) ->
            val days = (day.epochDay - date.epochDay).toInt()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFestival(festival.name, day) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.width(56.dp)) {
                    Text(
                        "%02d-%02d".format(day.month, day.day),
                        fontSize = 13.sp,
                        color = AppColor.AccentSoft,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(LunarEngine.dayOf(day).weekName, fontSize = 10.sp, color = AppColor.TextTertiary)
                }
                Text(
                    text = festival.name,
                    fontSize = 14.sp,
                    color = AppColor.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (days == 0) "今天" else "${days}天后",
                    fontSize = 11.sp,
                    color = AppColor.TextSecondary,
                )
                Text(" ›", fontSize = 12.sp, color = AppColor.TextTertiary)
            }
        }
    }
}

// ------------------------------------------------------------ 年月选择器

@Composable
private fun MonthPickerDialog(
    year: Int,
    month: Int,
    onDismiss: () -> Unit,
    onPick: (Int, Int) -> Unit,
) {
    var pickerYear by remember { mutableIntStateOf(year) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { pickerYear = (pickerYear - 1).coerceAtLeast(1901) },
                    contentAlignment = Alignment.Center,
                ) { Text("‹", fontSize = 18.sp, color = AppColor.Primary) }
                Spacer(Modifier.weight(1f))
                Text("$pickerYear 年", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { pickerYear = (pickerYear + 1).coerceAtMost(2100) },
                    contentAlignment = Alignment.Center,
                ) { Text("›", fontSize = 18.sp, color = AppColor.Primary) }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in (1..12).chunked(4)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            val selected = m == month && pickerYear == year
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) AppColor.Primary else AppColor.PageBg)
                                    .clickable { onPick(pickerYear, m) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${m}月",
                                    fontSize = 13.sp,
                                    color = if (selected) Color.White else AppColor.TextPrimary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = AppContainer.today()
                onPick(t.year, t.month)
            }) { Text("回到本月") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
