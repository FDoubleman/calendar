package app.wannianli.ui.festival

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.festival.NationalHoliday
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.theme.AppColor
import kotlinx.coroutines.launch

/**
 * 「节日与节气」页（原版 `FestivalAndJieqiFragment`，工具页「节日节气」入口）。
 *
 * 版式逐项取自：
 * - `activity_ugc_data_list.xml`：48dp 导航栏、居中 20sp「节日与节气」；
 * - `fragment_fes_jieqi_list.xml` + `TabPageIndicator`：40dp Tab 条、三等分、
 *   未选 16sp #333333 / 选中 18sp #D03F3F、15×2dp 下划线（距底 4dp）、底部 1px #EFEFEF；
 * - `fragment_festival_item.xml`：公众节日行（45dp 日期块 + 18sp 标题 + 15sp 日期 + 14sp 倒计时）；
 * - `fragment_jieqi_item.xml`：节气 3 列宫格，格高 90dp，名称 18sp #333，日期 11sp；
 * - `fragment_holiday_item.xml`：节假日行（日期块 9sp/14sp、标题 18sp、假期 14sp、共 N 天 14sp）。
 *
 * 数据：`FestivalRepository`（系统大节）+ `PublicFestivalRepository`（官方静态接口 151 条）
 * + 2027 法定节假日表；全部离线。
 */
private val C222 = Color(0xFF222222)
private val C333 = Color(0xFF333333)
private val C666 = Color(0xFF666666)
private val C7F = Color(0xFF7F7F7F)
private val C888 = Color(0xFF888888)
private val C999 = Color(0xFF999999)
private val CD6 = Color(0xFFD6D6D6)
private val CDedede = Color(0xFFDEDEDE)
private val CEfefef = Color(0xFFEFEFEF)
private val CF7 = Color(0xFFF7F7F7)
private val CWhite = Color.White
private val COrange = Color(0xFFFF8600)
private val CSelected = Color(0xFFD03F3F)
private val CBrand = Color(0xFFD03D3D)

private val CountdownFont = FontFamily(Font(R.font.etouch_cg))

/** Android TextView 中文单行行盒系数（与官方 16sp→76px 等实测值一致）。 */
private const val LF = 1.343f

private fun style(size: Int, color: Color, weight: androidx.compose.ui.text.font.FontWeight? = null) = TextStyle(
    fontSize = size.sp,
    lineHeight = (size * LF).sp,
    color = color,
    fontWeight = weight,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

private data class FestivalEntry(
    val name: String,
    val date: SolarDate,
    val desc: String?,
)

private data class TermEntry(val name: String, val date: SolarDate, val upcoming: Boolean)

@Composable
fun FestivalListScreen(
    onBack: () -> Unit,
    onOpenFestival: (String, SolarDate) -> Unit,
    selectedTab: Int = 0,
    onSelectTab: (Int) -> Unit = {},
    publicState: LazyListState = rememberLazyListState(),
    termState: LazyListState = rememberLazyListState(),
    holidayState: LazyListState = rememberLazyListState(),
) {
    val today = remember { AppContainer.today() }
    val pagerState = rememberPagerState(initialPage = selectedTab, pageCount = { 3 })
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedTab) {
        if (pagerState.currentPage != selectedTab) pagerState.animateScrollToPage(selectedTab)
    }
    LaunchedEffect(pagerState.currentPage) { onSelectTab(pagerState.currentPage) }

    val entries = remember(today) { buildPublicEntries(today) }
    val terms = remember(today) { buildTerms(today) }
    val holidays = remember { AppContainer.publicFestivals.allNationalHolidays() }

    Column(Modifier.fillMaxSize().background(CF7)) {
        FestivalNavBar(title = "节日与节气", onBack = onBack)
        FestivalTabs(
            selected = pagerState.currentPage,
            onSelect = { scope.launch { pagerState.animateScrollToPage(it) } },
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = true,
        ) { page ->
            when (page) {
                0 -> PublicFestivalList(entries, publicState, today, onOpenFestival)
                1 -> TermGrid(terms, termState, onOpenFestival)
                else -> HolidayList(holidays, holidayState, onOpenFestival)
            }
        }
    }
}

@Composable
private fun FestivalNavBar(title: String, onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(CBrand)
            .statusBarsPadding()
            .height(48.dp),
    ) {
        Text(
            text = title,
            style = style(20, CWhite),
            modifier = Modifier.align(Alignment.Center),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(46.dp)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.icon_back),
                contentDescription = "返回",
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun FestivalTabs(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(CWhite)) {
        Row(Modifier.fillMaxWidth().height(40.dp)) {
            listOf("公众节日", "节气", "节假日").forEachIndexed { index, label ->
                val on = index == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = style(if (on) 18 else 16, if (on) CSelected else C333),
                    )
                    if (on) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 4.dp)
                                .width(15.dp)
                                .height(2.dp)
                                .background(CSelected),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(0.29.dp).background(CEfefef))
    }
}

// ---------------------------------------------------------------- 公众节日

private fun buildPublicEntries(today: SolarDate): List<FestivalEntry> {
    val end = today.plusMonths(12)
    val out = ArrayList<FestivalEntry>()
    val seen = HashSet<String>()

    fun add(name: String, date: SolarDate, desc: String?) {
        if (date < today || date > end) return
        val key = "$name@${date.epochDay}"
        if (!seen.add(key)) return
        out += FestivalEntry(name, date, desc)
    }

    // 系统大节（festivals.tsv），含农历/公历/浮动节日；跨年取两年再筛。
    for (y in today.year..today.year + 1) {
        AppContainer.festivals.festivalsOfYear(y).forEach { (f, d) -> add(f.name, d, null) }
    }
    // 清明节是节气，不在 festivals.tsv 内（官方按 -100 特殊日注入）。
    for (y in today.year..today.year + 1) {
        runCatching {
            val day = LunarEngine.solarTermDay(y, 6) // SOLAR_TERMS[6] = 清明
            add("清明节", SolarDate(y, 4, day), null)
        }
    }
    // 官方静态接口下发的现代公众节日（151 条，pop=1）。
    AppContainer.publicFestivals.upcoming(today).forEach { add(it.festival.name, it.date, it.festival.desc) }

    return out.sortedWith(compareBy({ it.date.epochDay }, { it.name }))
}

@Composable
private fun PublicFestivalList(
    entries: List<FestivalEntry>,
    listState: LazyListState,
    today: SolarDate,
    onOpen: (String, SolarDate) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().background(CF7), state = listState) {
        var lastYear = -1
        entries.forEach { entry ->
            if (entry.date.year != lastYear) {
                lastYear = entry.date.year
                item(key = "y-${entry.date.year}") { YearHeader(entry.date.year, startPadding = 16) }
            }
            item(key = "e-${entry.date.epochDay}-${entry.name}") {
                FestivalRow(entry, today) { onOpen(entry.name, entry.date) }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun YearHeader(year: Int, startPadding: Int) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(8.dp).background(CF7))
        Box(Modifier.fillMaxWidth().height(0.29.dp).background(CEfefef))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(CWhite)
                .padding(start = startPadding.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text("${year}年", style = style(13, C999))
        }
        Box(Modifier.fillMaxWidth().height(0.29.dp).background(CEfefef))
    }
}

@Composable
private fun FestivalRow(entry: FestivalEntry, today: SolarDate, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(CWhite).clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DateBadge(
                top = "%02d".format(entry.date.day),
                bottom = "${entry.date.month}月",
                topSize = 18,
                bottomSize = 10,
                topColor = COrange,
                bottomColor = C222,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = style(18, C222),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = festivalDateText(entry.date),
                    style = style(15, C666).copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            Text(
                text = countdownText(entry.date, today),
                style = TextStyle(
                    fontSize = 14.sp,
                    lineHeight = (14 * LF).sp,
                    color = COrange,
                    fontFamily = CountdownFont,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                modifier = Modifier.padding(start = 2.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp)
                .height(0.29.dp)
                .background(CEfefef),
        )
    }
}

// ---------------------------------------------------------------- 节气

private fun buildTerms(today: SolarDate): List<TermEntry> {
    val baseYear = if (today.month == 1) today.year - 1 else today.year
    val raw = ArrayList<Pair<String, SolarDate>>(24)
    for (i in 1..12) {
        val month = i % 12 + 1
        val year = if (i >= 12) baseYear + 1 else baseYear
        val k0 = (i % 12) * 2
        for (k in intArrayOf(k0, k0 + 1)) {
            val name = LunarEngine.SOLAR_TERMS[k]
            val day = runCatching { LunarEngine.solarTermDay(year, k) }.getOrDefault(0)
            if (day in 1..31) raw += name to SolarDate(year, month, day)
        }
    }
    // 只高亮「第一个未来节气」（官方 JieqiListFragment.java:144-153）。
    var flagged = false
    return raw.map { (name, date) ->
        val upcoming = !flagged && date > today
        if (upcoming) flagged = true
        TermEntry(name, date, upcoming)
    }
}

@Composable
private fun TermGrid(
    terms: List<TermEntry>,
    listState: LazyListState,
    onOpen: (String, SolarDate) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().background(CF7), state = listState) {
        item { Spacer(Modifier.height(8.dp)) }
        items(terms.chunked(3)) { rowTerms ->
            Row(Modifier.fillMaxWidth().height(90.dp)) {
                rowTerms.forEachIndexed { index, term ->
                    if (index > 0) {
                        Box(Modifier.width(0.29.dp).fillMaxSize().background(CEfefef))
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(CWhite)
                            .clickable { onOpen(term.name, term.date) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(term.name, style = style(18, C333))
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "%04d年%02d月%02d日".format(term.date.year, term.date.month, term.date.day),
                            style = style(11, if (term.upcoming) COrange else C7F),
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.29.dp).background(CEfefef))
        }
    }
}

// ---------------------------------------------------------------- 节假日

@Composable
private fun HolidayList(
    holidays: List<NationalHoliday>,
    listState: LazyListState,
    onOpen: (String, SolarDate) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().background(CF7), state = listState) {
        if (holidays.isEmpty()) {
            item { EmptyHint("获取节假日数据失败") }
        } else {
            var lastYear = -1
            holidays.forEach { holiday ->
                if (holiday.date.year != lastYear) {
                    lastYear = holiday.date.year
                    item(key = "hy-${holiday.date.year}") { YearHeader(holiday.date.year, startPadding = 15) }
                }
                item(key = "h-${holiday.date.epochDay}") {
                    HolidayRow(holiday) { onOpen(holiday.name, holiday.date) }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun HolidayRow(holiday: NationalHoliday, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(CWhite).clickable(onClick = onClick)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 83.dp)
                .padding(horizontal = 15.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DateBadge(
                top = "%02d月%02d日".format(holiday.date.month, holiday.date.day),
                bottom = LunarEngine.dayOf(holiday.date).weekName,
                topSize = 9,
                bottomSize = 14,
                topColor = COrange,
                bottomColor = CD6,
                width = 45,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = holiday.name,
                    style = style(18, C333),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "假期：" + holiday.rangeText.ifBlank { "无" },
                        style = style(14, C7F),
                    )
                    if (holiday.totalDays > 0) {
                        Spacer(Modifier.width(16.dp))
                        Text("共${holiday.totalDays}天", style = style(14, COrange))
                    }
                }
                if (holiday.workText.isNotBlank()) {
                    Text(
                        text = "调休：" + holiday.workText,
                        style = style(14, C7F),
                        maxLines = 2,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp)
                .height(0.29.dp)
                .background(CEfefef),
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(top = 107.dp), contentAlignment = Alignment.Center) {
        Text(text, style = style(14, Color(0xFFBABABA)))
    }
}

// ---------------------------------------------------------------- 公共组件

@Composable
private fun DateBadge(
    top: String,
    bottom: String,
    topSize: Int,
    bottomSize: Int,
    topColor: Color,
    bottomColor: Color,
    width: Int = 45,
) {
    Box(
        modifier = Modifier
            .width(width.dp)
            .height(45.dp)
            .border(0.29.dp, CDedede, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(top, style = style(topSize, topColor))
            Text(
                bottom,
                style = style(bottomSize, bottomColor),
                modifier = Modifier.padding(top = if (topSize >= 14) 0.dp else 4.dp),
            )
        }
    }
}

/** 「2026年12月01日  周二」（两个空格，官方 `PubliceFestivalFragment:420-425`）。 */
private fun festivalDateText(date: SolarDate): String {
    val info = LunarEngine.dayOf(date)
    return "%04d年%02d月%02d日  %s".format(date.year, date.month, date.day, info.weekName)
}

private fun countdownText(date: SolarDate, today: SolarDate): String {
    val diff = date.epochDay - today.epochDay
    return when {
        diff == 0 -> "今天"
        diff == 1 -> "明天"
        diff > 1 -> "${diff}天"
        else -> "${-diff}天前"
    }
}
