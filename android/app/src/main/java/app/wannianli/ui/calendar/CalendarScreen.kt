package app.wannianli.ui.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
import app.wannianli.ui.wellness.WellnessData
import app.wannianli.weather.WeatherSnapshot
import kotlinx.coroutines.launch
import java.time.LocalTime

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
    val scrollState = rememberScrollState()
    var showMonthPicker by remember { mutableStateOf(false) }
    val wellnessRequester = remember { BringIntoViewRequester() }

    val shownYear = baseYear + pagerState.currentPage / 12
    val shownMonth = pagerState.currentPage % 12 + 1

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

    Column(Modifier.fillMaxSize().background(AppColor.CardBg)) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimen.MonthAreaHeight),
                ) { page ->
                    MonthGrid(
                        year = baseYear + page / 12,
                        month = page % 12 + 1,
                        weekStart = weekStart,
                        areaHeight = AppDimen.MonthAreaHeight,
                        selectedDate = selectedDate,
                        today = today,
                        onSelectDate = onSelectDate,
                        onOpenDay = onOpenDay,
                        onPickOutOfMonth = { date ->
                            // 与官方一致：点补位日期不是"选中一个看不见的日子"，而是翻到它所在的月
                            // 并把它设为选中（docs/02 §2.5）。
                            onSelectDate(date)
                            jumpTo(date.year, date.month)
                        },
                    )
                }

                Column(Modifier.fillMaxWidth().heightIn(min = viewportHeight)) {
                    Spacer(Modifier.height(2.dp))
                    AlmanacSummaryCard(
                        date = selectedDate,
                        onOpen = { onOpenDay(selectedDate) },
                        onOpenSchedule = { onOpenSchedule(selectedDate) },
                    )
                    Spacer(Modifier.height(10.dp))
                    MiniCardsRow(
                        date = selectedDate,
                        weather = weather,
                        onOpenWeather = onOpenWeather,
                        onOpenAuspicious = onOpenAuspicious,
                        onWellness = onWellness,
                    )
                    Spacer(Modifier.height(12.dp))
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
        // 左：养生入口（官方 `ivDailyFortune`，图片本身含「养生」二字）
        Image(
            painter = painterResource(R.drawable.ic_header_wellness),
            contentDescription = "养生",
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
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
    onSelectDate: (SolarDate) -> Unit,
    onOpenDay: (SolarDate) -> Unit,
    onPickOutOfMonth: (SolarDate) -> Unit,
) {
    val weeks = remember(year, month, weekStart) {
        LunarEngine.monthGrid(year, month, weekStart).chunked(7)
    }
    val cellHeight = areaHeight / weeks.size.coerceAtLeast(1)
    // 官方 `MyMonthView`：`marginLeftAndRigh = 2dp`，`cellWidth = (viewWidth - 2*2dp)/7`
    // （`MyMonthView.java:208`、`:2386`、绘制起点 `:1307`）。星期行仍是整宽 7 等分。
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth().height(cellHeight)) {
                week.forEach { cell ->
                    DayCell(
                        modifier = Modifier.weight(1f),
                        cell = cell,
                        selected = cell.info.date == selectedDate,
                        today = cell.info.date == today,
                        compact = weeks.size >= 6,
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
 * 官方格子几何（`MyMonthView.java:1330-1370`）：
 * 高亮块宽 `cell_ad_width(44dp) + 2.5*2dp = 49dp`，高 `51dp`（5 行月）/`50dp`（6 行月），
 * 距行顶 `2dp`，圆角 8dp。
 */
private val DayHighlightWidth = 49.dp
private val DayHighlightHeight = 51.dp
private val DayHighlightHeightCompact = 50.dp
private val DayHighlightTop = 2.dp
private val DayHighlightShape = RoundedCornerShape(8.dp)

/** 官方日号字体：`assets/avenir_medium.ttf`（`MyMonthView.Init()`），字号 25dp（大字号 26dp）。 */
private val AvenirMedium = FontFamily(Font(R.font.avenir_medium))
private val DayNumberFontSize = 25.sp

/**
 * 官方文字基线（`MyMonthView.drawRow`）：
 * - 公历号基线 = 行顶 + 3dp(行偏移) + 25dp(字号) + 5dp(padding) = 33dp；
 * - 农历小字基线 = 33dp + 12dp + 2dp = 47dp（6 行月 gongliToNongli=1dp → 46dp）。
 * 这里换算成 Text 行盒顶部偏移，数值经真机像素对照校准。
 */
private val DayNumberTopOffset = 14.dp
private val LunarLabelTopOffset = 33.dp
private val LunarLabelTopOffsetCompact = 32.dp
private val LunarLabelFontSize = 12.sp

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
    /** 6 行月格子更矮：高亮块 50dp、农历小字基线抬 1dp（官方 `gongliToNongli` 变化）。 */
    compact: Boolean,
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
        modifier = modifier.fillMaxHeight().clickable(onClick = onClick),
        contentAlignment = Alignment.TopCenter,
    ) {
        val highlightWidth = minOf(DayHighlightWidth, maxWidth - 2.dp)
        val highlightHeight = minOf(if (compact) DayHighlightHeightCompact else DayHighlightHeight, maxHeight)
        when {
            today -> {
                val tint = if (todaySelected) AppColor.Accent else AppColor.Accent.copy(alpha = 0.5f)
                Box(
                    modifier = Modifier
                        .offset(y = DayHighlightTop)
                        .size(width = highlightWidth, height = highlightHeight)
                        .clip(DayHighlightShape)
                        .background(tint)
                        .border(1.5.dp, tint, DayHighlightShape),
                )
            }
            selectedOnly -> Box(
                modifier = Modifier
                    .offset(y = DayHighlightTop)
                    .size(width = highlightWidth, height = highlightHeight)
                    .clip(DayHighlightShape)
                    .border(1.5.dp, AppColor.Accent, DayHighlightShape),
            )
        }

        // 官方是「行顶 + 固定基线」顶对齐，不随行高居中：5 行月与 6 行月的日号都落在 33dp 基线。
        Text(
            text = info.date.day.toString(),
            fontSize = DayNumberFontSize,
            fontFamily = AvenirMedium,
            color = dayColor,
            modifier = Modifier.offset(y = DayNumberTopOffset),
        )
        Text(
            text = label.text,
            fontSize = LunarLabelFontSize,
            maxLines = 1,
            color = labelColor,
            modifier = Modifier.offset(y = if (compact) LunarLabelTopOffsetCompact else LunarLabelTopOffset),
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

@Composable
private fun AlmanacSummaryCard(
    date: SolarDate,
    onOpen: () -> Unit,
    onOpenSchedule: () -> Unit,
) {
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFFDF7EF), Color(0xFFFBF1E4)),
                ).let { if (AppColor.isDark) Brush.verticalGradient(listOf(AppColor.WarmCardBg, AppColor.WarmCardBg)) else it },
            )
            .border(1.dp, AppColor.WarmCardBorder, RoundedCornerShape(AppDimen.CardRadius))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = calligraphy(detail.day.lunarDisplay),
                    fontSize = 33.sp,
                    color = AppColor.AccentSoft,
                    fontFamily = CalligraphyFont,
                    fontWeight = FontWeight.Normal,
                )
                Spacer(Modifier.weight(1f))
                // 「日程查询」按钮（官方为白底胶囊 + 日历图标）
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .clickable(onClick = onOpenSchedule)
                        .border(0.8.dp, AppColor.WarmCardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("📅", fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    Text("日程查询", fontSize = 12.sp, color = AppColor.TextPrimary)
                    Text(" ›", fontSize = 12.sp, color = AppColor.TextTertiary)
                }
            }

            Spacer(Modifier.height(5.dp))

            // 官方 `tv_festival`：干支 + 生肖（截图逐字为「丙午年 己亥月 丙午日[属马]」）
            Text(
                text = "${detail.day.ganzhi.year}年 ${detail.day.ganzhi.month}月 " +
                    "${detail.day.ganzhi.day}日[属${detail.day.zodiac}]",
                fontSize = 13.sp,
                color = AppColor.TextPrimary,
            )

            Spacer(Modifier.height(7.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "第${detail.day.weekOfYear}周  ${detail.day.weekName}",
                    fontSize = 12.sp,
                    color = AppColor.TextSecondary,
                )
                Spacer(Modifier.weight(1f))
                YiJiTag("宜", AppColor.YiGreen, AppColor.YiBg)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = detail.yi.take(3).joinToString(" "),
                    fontSize = 11.5.sp,
                    color = AppColor.YiGreen,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                YiJiTag("忌", AppColor.JiRed, AppColor.JiBg)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = detail.ji.take(3).joinToString(" "),
                    fontSize = 11.5.sp,
                    color = AppColor.JiRed,
                    maxLines = 1,
                )
                Text(" ›", fontSize = 12.sp, color = AppColor.TextTertiary)
            }
        }
    }
}

@Composable
private fun YiJiTag(text: String, color: Color, bg: Color) {
    Box(
        modifier = Modifier.size(17.dp).clip(RoundedCornerShape(4.dp)).background(bg),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 10.sp, color = color) }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 5.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        WeatherMiniCard(Modifier.weight(1f), weather, onOpenWeather)
        LuckyMiniCard(Modifier.weight(1f), onOpenAuspicious)
        ShichenMiniCard(Modifier.weight(1f), shichen, onWellness)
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
            .padding(start = 8.dp, end = 8.dp, top = topPadding, bottom = 6.dp),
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
                modifier = Modifier.height(30.dp).widthIn(max = 64.dp),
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
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = calligraphy(shichen.name),
                    fontSize = 22.sp,
                    color = Color(0xFF2B1A13),
                    fontFamily = CalligraphyFont,
                )
                Spacer(Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFCF3B2E))
                        .padding(horizontal = 2.dp, vertical = 1.dp),
                ) {
                    Text(shichen.name.first().toString(), fontSize = 7.sp, color = Color.White)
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .border(1.dp, AppColor.WarmCardBorder, RoundedCornerShape(AppDimen.CardRadius))
            .padding(vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("实用工具", fontSize = 16.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("更多 ›", fontSize = 11.sp, color = AppColor.TextTertiary)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            ToolItem(R.drawable.ic_tool_festival, "节日节气", Modifier.weight(1f), onOpenFestivalList)
            ToolItem(R.drawable.ic_tool_calculator, "日期计算", Modifier.weight(1f), onOpenDateCalc)
            ToolItem(R.drawable.ic_tool_ji, "吉日查询", Modifier.weight(1f), onOpenAuspicious)
            ToolItem(R.drawable.ic_tool_luopan, "罗盘", Modifier.weight(1f), onOpenCompass)
        }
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
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = label,
            modifier = Modifier.size(50.dp),
        )
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.5.sp, color = AppColor.TextPrimary, maxLines = 1)
    }
}

@Composable
private fun WellnessCard(
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val shichen = remember { currentShichen() }
    val period = remember(shichen.name) { WellnessData.periodOf(context, shichen.name) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(Color(0xFFFFF8EF))
            .border(1.dp, Color(0xFFF0DFC9), RoundedCornerShape(AppDimen.CardRadius))
            .clickable(onClick = onOpen)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("时历养生", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = AppColor.TextPrimary)
            Spacer(Modifier.weight(1f))
            Text("查看详情 ›", fontSize = 12.sp, color = AppColor.TextTertiary)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.wellness_dial_outer),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
                Image(
                    painter = painterResource(R.drawable.wellness_dial_body),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(3.dp),
                )
                Image(
                    painter = painterResource(R.drawable.wellness_dial_wuxing),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(0.48f),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${shichen.name} ${shichen.range.take(2).trimStart('0')}点-" +
                        "${shichen.range.substring(6, 8).trimStart('0')}点",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFA1301F),
                )
                Spacer(Modifier.height(6.dp))
                period.yi.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF09924D)))
                        Spacer(Modifier.width(6.dp))
                        Text(item, fontSize = 12.sp, color = AppColor.TextPrimary)
                    }
                }
                Spacer(Modifier.height(4.dp))
                period.ji.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFFC81F16)))
                        Spacer(Modifier.width(6.dp))
                        Text(item, fontSize = 12.sp, color = AppColor.TextPrimary)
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
            .background(AppColor.CardBg)
            .border(1.dp, AppColor.WarmCardBorder, RoundedCornerShape(AppDimen.CardRadius))
            .padding(vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("近期节日", fontSize = 16.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(
                "更多 ›",
                fontSize = 11.sp,
                color = AppColor.TextTertiary,
                modifier = Modifier.clickable(onClick = onOpenAll),
            )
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
