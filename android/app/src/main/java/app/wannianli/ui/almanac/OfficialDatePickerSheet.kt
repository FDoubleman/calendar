package app.wannianli.ui.almanac

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.R
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import kotlin.math.roundToInt

/**
 * 官方 `CalendarHomeDatePickerDialog`（黄历页点日期弹出的底部选择器）。
 *
 * 完全按 `apktool_out/res/layout/dialog_calendar_home_date_picker.xml` 复刻：
 * - 底部弹层，顶部圆角 24dp，底色 `#f4f5f7`
 * - 头部 52dp：「选择日期」18sp/#222/sans-serif-medium 居中（paddingTop 10dp）+ 右上 44dp 关闭按钮
 *   （32dp 白色圆 + 20dp `icon_home_city_close`，padding 6dp，右外边距 9dp）
 * - 内容左右 15dp：公历/农历 分段控件（39dp、#E5E6E8、内边距 2dp、圆角 20.5dp、选中白色、15sp）
 * - 日期卡 209dp 白色圆角 15dp（marginTop 14dp）：摘要 16sp（`%1$s [%2$d周] %3$s`）+ 1dp 分隔线
 *   + 3 列滚轮 155dp（选中行 45dp、#F8F9FA、圆角 12dp、左右 32dp；文字 16sp/选中 18sp）
 * - 动作区：「回到今天」白色 52dp 胶囊 + 「确定」主题色 52dp 胶囊（17sp medium）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficialDatePickerSheet(
    initial: SolarDate,
    onDismiss: () -> Unit,
    onPick: (SolarDate) -> Unit,
) {
    val initialLunar = remember { LunarEngine.dayOf(initial).lunar }
    var isSolar by remember { mutableStateOf(true) }

    var year by remember { mutableIntStateOf(initial.year) }
    var month by remember { mutableIntStateOf(initial.month) }
    var day by remember { mutableIntStateOf(initial.day) }

    var lunarYear by remember { mutableIntStateOf(initialLunar.year) }
    var lunarMonthIdx by remember { mutableIntStateOf(0) }   // 该农历年内的月份序号（含闰月）
    var lunarDay by remember { mutableIntStateOf(initialLunar.day) }

    // 农历年的月份列表（含闰月），monthIdx -> (month, isLeap)
    fun lunarMonths(y: Int): List<Pair<Int, Boolean>> {
        val leap = LunarEngine.leapMonth(y)
        val list = ArrayList<Pair<Int, Boolean>>(13)
        for (m in 1..12) {
            list.add(m to false)
            if (leap == m) list.add(m to true)
        }
        return list
    }

    val lunarMonthList = remember(lunarYear) { lunarMonths(lunarYear) }
    LaunchedEffect(lunarYear) {
        // 切年时把序号夹到合法范围
        if (lunarMonthIdx >= lunarMonthList.size) lunarMonthIdx = lunarMonthList.size - 1
        val (m, leap) = lunarMonthList[lunarMonthIdx]
        val maxDay = LunarEngine.daysOfLunarMonth(lunarYear, m, leap)
        if (lunarDay > maxDay) lunarDay = maxDay
    }

    /** 当前选择对应的公历日（用于摘要与确定）。 */
    fun currentSolar(): SolarDate? = runCatching {
        if (isSolar) {
            SolarDate(year, month, day.coerceAtMost(SolarDate.daysInMonth(year, month)))
        } else {
            val (m, leap) = lunarMonthList[lunarMonthIdx]
            LunarEngine.lunarToSolar(lunarYear, m, lunarDay, leap)
        }
    }.getOrNull()

    val solar = currentSolar()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 官方 renderSummary()：摘要显示「另一个历法」的日期
    //   公历模式 → x.y(农历年,月,日,false,true,leap) = 「2026年十月二十」
    //   农历模式 → x.x(公历年,月,日,true,false)      = 「2026-11-28」
    // 再套 home_date_picker_summary = "%1$s [%2$d周] %3$s"
    val summary = remember(solar, isSolar) {
        if (solar == null) {
            ""
        } else {
            val info = LunarEngine.dayOf(solar)
            val desc = if (isSolar) {
                "${info.lunar.year}年${info.lunar.monthName}${info.lunar.dayName}"
            } else {
                "%d-%02d-%02d".format(solar.year, solar.month, solar.day)
            }
            "$desc [${LunarEngine.weekOfYear(solar)}周] ${info.weekName}"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFF4F5F7),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth()) {
            // ---- 头部 52dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    text = "选择日期",
                    color = Color(0xFF222222),
                    fontSize = 18.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        // 官方 TextView：高 52dp、gravity=center、paddingTop=10dp
                        // → 文本中心 = 10dp + (52-10)/2 = 31dp（相对头部顶），即再下移 5dp
                        .offset(y = 5.dp)
                        .fillMaxWidth()
                        .padding(start = 60.dp, end = 60.dp),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 9.dp)
                        .size(44.dp)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.icon_home_city_close),
                            contentDescription = "关闭",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // ---- 内容
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 15.dp),
            ) {
                // 公历 / 农历 分段
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(39.dp)
                        .clip(RoundedCornerShape(20.5.dp))
                        .background(Color(0xFFE5E6E8))
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SegmentTab("公历", selected = isSolar, Modifier.weight(1f)) {
                        if (!isSolar) {
                            isSolar = true
                            solar?.let {
                                year = it.year; month = it.month; day = it.day
                            }
                        }
                    }
                    Spacer(Modifier.width(2.dp))
                    SegmentTab("农历", selected = !isSolar, Modifier.weight(1f)) {
                        if (isSolar) {
                            solar?.let {
                                val l = LunarEngine.dayOf(it).lunar
                                lunarYear = l.year
                                val list = lunarMonths(l.year)
                                lunarMonthIdx = list.indexOfFirst { p -> p.first == l.month && p.second == l.isLeapMonth }
                                    .coerceAtLeast(0)
                                lunarDay = l.day
                            }
                            isSolar = false
                        }
                    }
                }

                // 日期卡
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .height(209.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color.White),
                ) {
                    Text(
                        text = summary,
                        color = Color(0xFFD03F3F),
                        fontSize = 16.sp,
                        maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 15.dp)
                            .height(23.dp),
                    )
                    Spacer(Modifier.height(15.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .height(1.dp)
                            .background(Color(0xFFF4F5F7)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(155.dp),
                    ) {
                        // 选中行底
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .height(45.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF8F9FA)),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(155.dp)
                                .padding(start = 32.dp, end = 32.dp),
                        ) {
                            if (isSolar) {
                                Wheel(
                                    count = 200,
                                    index = year - 1901,
                                    label = { (1901 + it).toString() },
                                    onSelect = { year = 1901 + it },
                                    modifier = Modifier.weight(1f),
                                )
                                Wheel(
                                    count = 12,
                                    index = month - 1,
                                    label = { (it + 1).toString() },
                                    onSelect = {
                                        month = it + 1
                                        day = day.coerceAtMost(SolarDate.daysInMonth(year, month))
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                Wheel(
                                    count = SolarDate.daysInMonth(year, month),
                                    index = day - 1,
                                    label = { (it + 1).toString() },
                                    onSelect = { day = it + 1 },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Wheel(
                                    count = 200,
                                    index = lunarYear - 1901,
                                    label = { (1901 + it).toString() },
                                    onSelect = { lunarYear = 1901 + it },
                                    modifier = Modifier.weight(1f),
                                )
                                Wheel(
                                    count = lunarMonthList.size,
                                    index = lunarMonthIdx,
                                    label = { i ->
                                        val (m, leap) = lunarMonthList[i]
                                        (if (leap) "闰" else "") + LunarEngine.MONTH_NAMES[m - 1]
                                    },
                                    onSelect = { lunarMonthIdx = it },
                                    modifier = Modifier.weight(1f),
                                )
                                Wheel(
                                    count = run {
                                        val (m, leap) = lunarMonthList[lunarMonthIdx]
                                        LunarEngine.daysOfLunarMonth(lunarYear, m, leap)
                                    },
                                    index = lunarDay - 1,
                                    label = { LunarEngine.DAY_NAMES[it] },
                                    onSelect = { lunarDay = it + 1 },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // ---- 动作区
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 15.dp, end = 15.dp, top = 5.dp, bottom = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SheetButton(
                    text = "回到今天",
                    textColor = Color.Black,
                    bg = Color.White,
                    modifier = Modifier.weight(1f),
                ) {
                    onPick(app.wannianli.AppContainer.today())
                    onDismiss()
                }
                Spacer(Modifier.width(15.dp))
                SheetButton(
                    text = "确定",
                    textColor = Color.White,
                    bg = Color(0xFFD03D3D),
                    modifier = Modifier.weight(1f),
                ) {
                    solar?.let { onPick(it) }
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun SegmentTab(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(35.dp)
            .clip(RoundedCornerShape(20.5.dp))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) Color(0xFF222222) else Color(0xFF444444),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun SheetButton(
    text: String,
    textColor: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * 滚轮（官方 `cn.etouch.ecalendar.tools.wheel.WheelView` 的 Compose 等价实现）：
 * 单项高 46dp、可视高 155dp、上下留白使首项居中、吸附滚动；选中项 18sp/中等字重，其余 16sp/30% 黑。
 */
@Composable
private fun Wheel(
    count: Int,
    index: Int,
    label: (Int) -> String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val itemHeight = 46.dp
    val state = rememberLazyListState(initialFirstVisibleItemIndex = index.coerceIn(0, (count - 1).coerceAtLeast(0)))
    val fling = rememberSnapFlingBehavior(state)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val itemPx = with(density) { itemHeight.toPx() }
    var selected by remember { mutableIntStateOf(index) }

    LaunchedEffect(count) {
        if (state.firstVisibleItemIndex > count - 1) {
            state.scrollToItem(count - 1)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (i, off) ->
                val target = (i + (off / itemPx).roundToInt()).coerceIn(0, count - 1)
                if (target != selected) {
                    selected = target
                    onSelect(target)
                }
            }
    }

    LazyColumn(
        state = state,
        flingBehavior = fling,
        modifier = modifier.height(155.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = (155.dp - itemHeight) / 2),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(count) { i ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(i),
                    color = if (i == selected) Color(0xFFD03D3D) else Color(0x4D000000),
                    fontSize = if (i == selected) 18.sp else 16.sp,
                    fontWeight = if (i == selected) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}
