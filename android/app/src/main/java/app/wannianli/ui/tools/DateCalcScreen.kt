package app.wannianli.ui.tools

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.almanac.OfficialDatePickerSheet

/**
 * 日期计算（原版 `cn.etouch.ecalendar.tools.calculate.CalculateActivity` + `a`）。
 *
 * 版式逐项取自：
 * - `calculate_activity.xml`：46dp 导航 + 白底三段 Tab（30dp 高、上 15dp、左右 16dp，
 *   选中实心 #D03D3D、未选 1px #D03D3D 空心、外角 4dp，无动画）；
 * - `calculate_view.xml`：三个子页共用 20dp 内缩；日期行 padding 12dp、标签 16dp #999、值 17dp #222、
 *   箭头 13dp #A1A1A1；分隔线 0.5dp #F0F0F0；查询按钮 200×48dp 圆角 3dp；
 * - 结果卡：白底 + 1px #22000000 描边 + 3dp 圆角（`button_bg`）。
 *
 * 三个子页状态全部提升到本函数，切换 Tab 不重建（对应原版只改 visibility）。
 * 日期选择沿用工程内官方风格的 [OfficialDatePickerSheet]（支持公历/农历/闰月）。
 */
private val CToolbar = Color(0xFFD03D3D)
private val CAccent = Color(0xFFD03F3F)
private val C222 = Color(0xFF222222)
private val C333 = Color(0xFF333333)
private val C666 = Color(0xFF666666)
private val C999 = Color(0xFF999999)
private val CF0 = Color(0xFFF0F0F0)
private val CD8 = Color(0xFFD8D8D8)
private val CWhite = Color.White
private val CCardBorder = Color(0x22000000)
private val CArrow = Color(0xFFA1A1A1)

private const val YEAR_MIN = 1901
private const val YEAR_MAX = 2100
private const val LF = 1.343f

private fun tx(size: Int, color: Color, align: TextAlign = TextAlign.Start, weight: androidx.compose.ui.text.font.FontWeight? = null) =
    TextStyle(color = color, fontSize = size.sp).copy(
        lineHeight = (size * LF).sp,
        textAlign = align,
        fontWeight = weight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )

private data class PickerTarget(val kind: Int, val initial: SolarDate)

private data class CalcResult(
    val date: SolarDate,
    val offsetDays: Int,
    val detail: AlmanacDetail,
)

private data class YinYangResult(val week: String, val text: String)

@Composable
fun DateCalcScreen(
    onBack: () -> Unit,
    onOpenAdd: (SolarDate) -> Unit = {},
) {
    val context = LocalContext.current
    val today = remember { AppContainer.today() }
    var tab by remember { mutableIntStateOf(0) }

    // A · 日期间隔
    var aStart by remember { mutableStateOf(today) }
    var aEnd by remember { mutableStateOf(today) }
    var aResult by remember { mutableStateOf<String?>(null) }
    var aQueried by remember { mutableStateOf(false) }

    // B · 日期计算（某日前后 N 天）
    var bStart by remember { mutableStateOf(today) }
    var bDays by remember { mutableStateOf("") }
    var bForward by remember { mutableStateOf(false) } // false = 向后（默认），true = 向前
    var bError by remember { mutableStateOf(false) }
    var bResult by remember { mutableStateOf<CalcResult?>(null) }

    // C · 阴阳转换
    var cDate by remember { mutableStateOf(today) }
    var cSolarToLunar by remember { mutableStateOf(true) }
    var cResult by remember { mutableStateOf<YinYangResult?>(null) }

    var picker by remember { mutableStateOf<PickerTarget?>(null) }

    fun recomputeA() {
        aResult = intervalText(aStart, aEnd)
    }

    Column(Modifier.fillMaxSize().background(CWhite)) {
        CalcNavBar("日期计算", onBack)
        CalcTabs(selected = tab, onSelect = { tab = it })
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            when (tab) {
                0 -> IntervalPage(
                    start = aStart,
                    end = aEnd,
                    result = aResult,
                    onPickStart = { picker = PickerTarget(0, aStart) },
                    onPickEnd = { picker = PickerTarget(1, aEnd) },
                    onQuery = {
                        aQueried = true
                        recomputeA()
                    },
                )

                1 -> DateAddPage(
                    start = bStart,
                    days = bDays,
                    forward = bForward,
                    error = bError,
                    result = bResult,
                    onPickStart = { picker = PickerTarget(2, bStart) },
                    onDaysChange = { bDays = it.filter { c -> c.isDigit() }.take(5); bError = false },
                    onDirection = { bForward = it },
                    onQuery = {
                        if (bDays.isBlank()) {
                            bError = true
                        } else {
                            val n = bDays.toIntOrNull() ?: 0
                            val signed = if (bForward) -n else n
                            val target = bStart.plusDays(signed)
                            if (target.year !in YEAR_MIN..YEAR_MAX) {
                                Toast.makeText(context, "天数超过查询范围", Toast.LENGTH_SHORT).show()
                                bResult = null
                            } else {
                                bResult = CalcResult(target, signed, AppContainer.almanac.detailOf(target))
                            }
                        }
                    },
                    onAdd = { bResult?.let { onOpenAdd(it.date) } },
                )

                else -> YinYangPage(
                    date = cDate,
                    solarToLunar = cSolarToLunar,
                    result = cResult,
                    onPickDate = { picker = PickerTarget(3, cDate) },
                    onDirection = { cSolarToLunar = it },
                    onQuery = {
                        val info = LunarEngine.dayOf(cDate)
                        val week = WEEK_FULL[info.date.dayOfWeek % 7]
                        val text = if (cSolarToLunar) {
                            "${info.lunar.year}年${info.lunar.monthName}${info.lunar.dayName}"
                        } else {
                            "${cDate.year}年%02d月%02d日".format(cDate.month, cDate.day)
                        }
                        cResult = YinYangResult(week, text)
                    },
                    onAdd = { onOpenAdd(cDate) },
                )
            }
        }
    }

    picker?.let { target ->
        OfficialDatePickerSheet(
            initial = target.initial,
            onDismiss = { picker = null },
            onPick = { picked ->
                when (target.kind) {
                    0 -> {
                        aStart = picked
                        if (aQueried) recomputeA()
                    }

                    1 -> {
                        aEnd = picked
                        if (aQueried) recomputeA()
                    }

                    2 -> bStart = picked
                    else -> cDate = picked
                }
                picker = null
            },
        )
    }
}

// ---------------------------------------------------------------- 外层

@Composable
private fun CalcNavBar(title: String, onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(CToolbar)
            .statusBarsPadding()
            .height(46.dp),
    ) {
        Text(title, style = tx(20, CWhite), modifier = Modifier.align(Alignment.Center))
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
private fun CalcTabs(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(CWhite)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 15.dp)
                .height(30.dp),
        ) {
            listOf("日期间隔", "日期计算", "阴阳转换").forEachIndexed { index, label ->
                val on = index == selected
                val shape: Shape = when (index) {
                    0 -> RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp)
                    2 -> RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)
                    else -> RectangleShape
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .then(
                            if (on) {
                                Modifier.background(CToolbar)
                            } else {
                                Modifier.border(0.29.dp, CToolbar, shape)
                            },
                        )
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = tx(16, if (on) CWhite else CAccent),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- A · 日期间隔

@Composable
private fun IntervalPage(
    start: SolarDate,
    end: SolarDate,
    result: String?,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
    onQuery: () -> Unit,
) {
    PageTitle("查询两个日期的间隔天数")
    DatePickRow("日期1", start, onPickStart, topMargin = 15.dp)
    Hairline()
    DatePickRow("日期2", end, onPickEnd, topMargin = 16.4.dp)
    Hairline()
    QueryButton(onQuery, topMargin = 38.dp)
    if (result != null) {
        ResultBox(result)
    }
}

// ---------------------------------------------------------------- B · 日期计算

@Composable
private fun DateAddPage(
    start: SolarDate,
    days: String,
    forward: Boolean,
    error: Boolean,
    result: CalcResult?,
    onPickStart: () -> Unit,
    onDaysChange: (String) -> Unit,
    onDirection: (Boolean) -> Unit,
    onQuery: () -> Unit,
    onAdd: () -> Unit,
) {
    PageTitle("某日期前后几天是什么日子")
    DatePickRow("起始日", start, onPickStart, topMargin = 15.dp)
    Hairline()
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("天数", style = tx(16, C999))
        BasicTextField(
            value = days,
            onValueChange = onDaysChange,
            singleLine = true,
            textStyle = tx(16, C222, TextAlign.End),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).padding(start = 8.dp, end = 5.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (days.isBlank()) {
                        Text("请输入", style = tx(16, C999))
                    }
                    inner()
                }
            },
        )
    }
    if (error) {
        Text("请输入天数", style = tx(12, CToolbar), modifier = Modifier.fillMaxWidth())
    }
    Hairline()
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 22.4.dp, bottom = 5.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioOption("向前", selected = forward) { onDirection(true) }
        Spacer(Modifier.width(29.dp))
        RadioOption("向后", selected = !forward) { onDirection(false) }
    }
    QueryButton(onQuery, topMargin = 34.dp)
    if (result != null) {
        CalcResultCard(result, onAdd)
    }
}

@Composable
private fun RadioOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(if (selected) R.drawable.icon_box_filled else R.drawable.icon_box),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
        )
        Text(label, style = tx(16, C333), modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun CalcResultCard(result: CalcResult, onAdd: () -> Unit) {
    val detail = result.detail
    val target = result.date
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 29.dp)
            .background(CWhite, RoundedCornerShape(3.dp))
            .border(0.29.dp, CCardBorder, RoundedCornerShape(3.dp))
            .padding(bottom = 11.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Column(
                modifier = Modifier.padding(start = 17.dp, top = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("%04d/%02d".format(target.year, target.month), style = tx(14, C333))
                Text(target.day.toString(), style = tx(50, C333))
                Text("${detail.day.ganzhi.year}${detail.day.zodiac}年", style = tx(13, C333))
            }
            Box(
                Modifier
                    .padding(start = 9.dp, top = 14.dp)
                    .width(0.5.dp)
                    .fillMaxHeight()
                    .background(CD8),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 9.dp, top = 14.dp, end = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        detail.day.lunarDisplay,
                        style = tx(15, C222),
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        if (result.offsetDays >= 0) "${result.offsetDays}天后" else "${-result.offsetDays}天前",
                        style = tx(12, C666),
                    )
                }
                Text(
                    "${detail.day.ganzhi.month}月  ${detail.day.ganzhi.day}日  ",
                    style = tx(15, C222),
                    modifier = Modifier.padding(top = 9.dp),
                )
                Text(
                    "宜：" + detail.yi.joinToString(" ").ifBlank { "暂无" },
                    style = tx(11, C666),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 9.dp, end = 6.5.dp),
                )
                Text(
                    "忌：" + detail.ji.joinToString(" ").ifBlank { "暂无" },
                    style = tx(11, C666),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp, end = 6.5.dp),
                )
            }
            NewButton(onAdd, Modifier.padding(end = 14.dp, start = 6.dp).align(Alignment.CenterVertically))
        }
    }
}

// ---------------------------------------------------------------- C · 阴阳转换

@Composable
private fun YinYangPage(
    date: SolarDate,
    solarToLunar: Boolean,
    result: YinYangResult?,
    onPickDate: () -> Unit,
    onDirection: (Boolean) -> Unit,
    onQuery: () -> Unit,
    onAdd: () -> Unit,
) {
    val lunar = remember(date) { LunarEngine.dayOf(date).lunar }
    PageTitle("公历和农历相互转换")
    DatePickRow(
        label = "选择日期",
        date = date,
        onClick = onPickDate,
        topMargin = 15.dp,
        value = if (solarToLunar) {
            "%04d年%02d月%02d日".format(date.year, date.month, date.day)
        } else {
            "${lunar.year}年${lunar.monthName}${lunar.dayName}"
        },
    )
    Hairline()
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 25.dp, bottom = 5.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioOption("公历转农历", selected = solarToLunar) { onDirection(true) }
        Spacer(Modifier.width(29.dp))
        RadioOption("农历转公历", selected = !solarToLunar) { onDirection(false) }
    }
    QueryButton(onQuery, topMargin = 38.dp)
    if (result != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 33.dp)
                .background(CWhite, RoundedCornerShape(3.dp))
                .border(0.29.dp, CCardBorder, RoundedCornerShape(3.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 14.dp, top = 14.dp, bottom = 14.dp),
            ) {
                Text(result.week, style = tx(17, C333))
                Text(
                    result.text,
                    style = tx(17, C333),
                    modifier = Modifier.padding(top = 9.dp),
                )
            }
            NewButton(onAdd, Modifier.padding(end = 14.dp))
        }
    }
}

// ---------------------------------------------------------------- 基础组件

@Composable
private fun PageTitle(text: String) {
    Text(
        text = text,
        style = tx(17, C222, TextAlign.Center),
        modifier = Modifier.fillMaxWidth().offset(y = (-1.4).dp),
    )
}

@Composable
private fun DatePickRow(
    label: String,
    date: SolarDate,
    onClick: () -> Unit,
    topMargin: androidx.compose.ui.unit.Dp,
    value: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topMargin + 9.7.dp, bottom = 12.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = tx(16, C999))
        Spacer(Modifier.weight(1f))
        Text(
            value ?: "%04d年%02d月%02d日".format(date.year, date.month, date.day),
            style = tx(17, C222),
        )
        Spacer(Modifier.width(5.dp))
        Image(
            painter = painterResource(R.drawable.arrow_gray),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            alpha = 0.63f,
        )
    }
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(CF0))
}

@Composable
private fun QueryButton(onClick: () -> Unit, topMargin: androidx.compose.ui.unit.Dp) {
    Box(Modifier.fillMaxWidth().padding(top = topMargin + 0.3.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .width(200.dp)
                .height(48.dp)
                .background(CToolbar, RoundedCornerShape(3.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text("查询", style = tx(16, CWhite))
        }
    }
}

@Composable
private fun ResultBox(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 29.dp)
            .background(CWhite, RoundedCornerShape(3.dp))
            .border(0.29.dp, CCardBorder, RoundedCornerShape(3.dp))
            .padding(18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = tx(20, C222, TextAlign.Center))
    }
}

@Composable
private fun NewButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(56.dp)
            .height(29.dp)
            .border(2.dp, CAccent, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text("新建", style = tx(15, CAccent))
    }
}

// ---------------------------------------------------------------- 算法

private val WEEK_FULL = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")

/** 「某年同月同日」；与原版 `Calendar.set(lenient)` 一致：2/29 遇平年滚到 3/1。 */
private fun anniversary(e: SolarDate, year: Int): SolarDate =
    if (e.month == 2 && e.day == 29 && !SolarDate.isLeapYear(year)) {
        SolarDate(year, 3, 1)
    } else {
        SolarDate(year, e.month, e.day)
    }

/**
 * 日期间隔文案，逐字照抄 `a.p()`：
 * 「间隔 N 天」；跨年追加 3 个空格 +「X年零M天」/「X年」。
 * 特例：正好 1 周年只显示天数（原版 `<=` 副作用）。
 */
internal fun intervalText(a: SolarDate, b: SolarDate): String {
    val e = if (a <= b) a else b
    val l = if (a <= b) b else a
    val days = l.epochDay - e.epochDay
    val yd = l.year - e.year
    if (yd == 0) return "间隔 $days 天"
    if (yd == 1) {
        if (l.month < e.month || (l.month == e.month && l.day <= e.day)) {
            return "间隔 $days 天"
        }
        val rem = l.epochDay - anniversary(e, l.year).epochDay
        return "间隔 $days 天   1年零${rem}天"
    }
    return if (l.month < e.month || (l.month == e.month && l.day < e.day)) {
        val rem = l.epochDay - anniversary(e, l.year - 1).epochDay
        "间隔 $days 天   ${yd - 1}年零${rem}天"
    } else if (l.month == e.month && l.day == e.day) {
        "间隔 $days 天   ${yd}年"
    } else {
        val rem = l.epochDay - anniversary(e, l.year).epochDay
        "间隔 $days 天   ${yd}年零${rem}天"
    }
}
