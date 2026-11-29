package app.wannianli.ui.almanac

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.almanac.FortuneDay
import app.wannianli.almanac.FortuneEngine
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.common.shareText
import app.wannianli.ui.common.toShareText
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import kotlinx.coroutines.launch

/**
 * 黄历 Tab：官方 `HuangLiFragment` = MagicIndicator「黄历 | 好运」+ ViewPager 两页。
 *
 * 第 1 页：[OfficialAlmanacPage]（逐项对齐 `view_almanac.xml` / `layout_huangli_item.xml`）。
 * 第 2 页：好运页（官方为服务端 AI 下发，本地由 [FortuneEngine] 确定性生成）。
 */
@Composable
fun AlmanacScreen(
    date: SolarDate,
    onDateChange: (SolarDate) -> Unit,
    onOpenCompass: () -> Unit = {},
    onOpenShichen: () -> Unit = {},
    onOpenBaihua: () -> Unit = {},
    onOpenSchedule: (String) -> Unit = {},
    onOpenAuspicious: () -> Unit = {},
    /** 黄历主页/好运页的滚动状态由 AppRoot 持有，保证从二级页返回后停在原位置（R40 用户反馈 #1）。 */
    almanacScrollState: ScrollState = rememberScrollState(),
    fortuneScrollState: ScrollState = rememberScrollState(),
) {
    val context = LocalContext.current
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    val fortune = remember(date) { FortuneEngine.of(detail) }
    var pickingDate by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val page = pagerState.currentPage
    val scope = rememberCoroutineScope()

    // 官方 getCurrentOldTimeIndex()：23 点归子时；仅查看今天时高亮
    val today = remember { AppContainer.today() }
    val nowHour = remember(date, today) {
        if (date == today) {
            val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            when {
                h >= 23 -> 0
                else -> ((h + 1) / 2) % 12
            }
        } else {
            -1
        }
    }

    Column(Modifier.fillMaxSize()) {
        AlmanacTopBar(
            page = page,
            onSelectPage = {
                scope.launch { pagerState.animateScrollToPage(it) }
            },
            onShare = { context.shareText(detail.toShareText()) },
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            if (index == 0) {
                OfficialAlmanacPage(
                    detail = detail,
                    isToday = date == today,
                    nowHourIndex = nowHour,
                    onPrevDay = { onDateChange(AppContainer.clamp(date.plusDays(-1))) },
                    onNextDay = { onDateChange(AppContainer.clamp(date.plusDays(1))) },
                    onPickDate = { pickingDate = true },
                    onToday = { onDateChange(today) },
                    onOpenCompass = onOpenCompass,
                    onOpenShichen = onOpenShichen,
                    onOpenBaihua = onOpenBaihua,
                    onOpenSchedule = onOpenSchedule,
                    onAsk = { scope.launch { pagerState.animateScrollToPage(1) } },
                    onOpenGuide = onOpenBaihua,
                    scrollState = almanacScrollState,
                )
            } else {
                FortunePage(fortune, scrollState = fortuneScrollState)
            }
        }
    }

    if (pickingDate) {
        OfficialDatePickerSheet(
            initial = date,
            onDismiss = { pickingDate = false },
            onPick = { picked ->
                pickingDate = false
                onDateChange(picked)
            },
        )
    }
}

/**
 * 顶栏（`fragment_huang_li.xml` + `HuangLiFragment.initView()`）：
 * 高 46dp 的红色标题栏（状态栏同色）、居中 MagicIndicator「黄历 | 好运」19sp、
 * 右侧分享（`include_almanac_share_action`：30dp 图标 + 15sp「分享」）。
 */
@Composable
private fun AlmanacTopBar(
    page: Int,
    onSelectPage: (Int) -> Unit,
    onShare: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(46.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center).height(35.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavigatorTitle("黄历", selected = page == 0) { onSelectPage(0) }
            NavigatorTitle("好运", selected = page == 1) { onSelectPage(1) }
        }
        if (page == 0) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(46.dp)
                    .clickable(onClick = onShare)
                    .padding(start = 4.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_almanac_daily_sign_share),
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(text = "分享", color = Color.White, fontSize = 15.sp, maxLines = 1)
            }
        }
    }
}

private val NavigatorCellWidth = 57.7.dp

/** MagicIndicator 单元：标题 19sp（选中白 / 未选中 80% 白）+ 底部 15x2dp 白色圆角下划线。 */
@Composable
private fun NavigatorTitle(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(NavigatorCellWidth)
            .fillMaxHeight()
            .clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else Color(0xCCFFFFFF),
            fontSize = 19.sp,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center),
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(15.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Color.White),
            )
        }
    }
}

// ------------------------------------------------------------------ 第 2 页 · 好运

/**
 * 好运页（官方 `DayFortuneView` 心情指数卡 + 幸运项 + 快速咨询）。
 * 分数与文案由 [FortuneEngine] 离线生成；AI 问答/社区运营类内容不在复刻范围（docs/07 §5）。
 */
@Composable
private fun FortunePage(
    fortune: FortuneDay,
    scrollState: ScrollState = rememberScrollState(),
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MoodIndexCard(fortune) {
            android.widget.Toast.makeText(context, "专属指南需填写生日信息，本地版未提供", android.widget.Toast.LENGTH_SHORT).show()
        }
        LuckyGuideCard(fortune)
        ConsultCard {
            android.widget.Toast.makeText(context, "AI 问答未包含在本复刻中", android.widget.Toast.LENGTH_SHORT).show()
        }
        Text(
            text = "以上内容由当日黄历离线生成，仅供娱乐参考",
            fontSize = 10.sp,
            color = AppColor.TextTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        )
    }
}

/** 心情指数卡：左侧综合分大字，右侧五维竖条，下方运势文案。 */
@Composable
private fun MoodIndexCard(fortune: FortuneDay, onGuide: () -> Unit) {
    FCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("心情指数", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AppColor.TextPrimary)
            Spacer(Modifier.weight(1f))
            Text(
                text = "点击获取专属指南 ›",
                fontSize = 11.sp,
                color = AppColor.TextTertiary,
                modifier = Modifier.clickable(onClick = onGuide),
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(86.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = fortune.overall.toString(),
                        fontSize = 40.sp,
                        color = AppColor.Accent,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("分", fontSize = 14.sp, color = AppColor.Accent, modifier = Modifier.padding(bottom = 6.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text("综合分数", fontSize = 12.sp, color = AppColor.TextSecondary)
            }
            Spacer(Modifier.width(10.dp))
            Row(
                modifier = Modifier.weight(1f).height(128.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom,
            ) {
                fortune.dimensions.forEach { (name, score) ->
                    DimensionBar(name, score)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        FDivider()
        Spacer(Modifier.height(10.dp))
        Text(fortune.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = AppColor.TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(fortune.content, fontSize = 13.sp, color = AppColor.TextSecondary, lineHeight = 21.sp)
    }
}

/** 单根五维竖条：分数在上、进度条居中、维度名在下。 */
@Composable
private fun DimensionBar(name: String, score: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(score.toString(), fontSize = 13.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(14.dp)
                .height(74.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(AppColor.Divider),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .fillMaxHeight(score / 100f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        Brush.verticalGradient(listOf(AppColor.AccentSoft, AppColor.Primary)),
                    ),
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(name, fontSize = 12.sp, color = AppColor.TextSecondary)
    }
}

/** 幸运指引：幸运颜色 / 幸运数字 / 幸运财位 / 桃花方位（官方运势模块 lucky 行）。 */
@Composable
private fun LuckyGuideCard(fortune: FortuneDay) {
    FCard {
        Text("今日幸运指引", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = AppColor.TextPrimary)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            LuckyCell("幸运颜色", Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(colorOf(fortune.luckyColor))
                            .border(0.6.dp, AppColor.Divider, CircleShape),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(fortune.luckyColor, fontSize = 13.sp, color = AppColor.TextPrimary)
                }
            }
            LuckyCell("幸运数字", Modifier.weight(1f)) {
                Text(fortune.luckyNumber.toString(), fontSize = 15.sp, color = AppColor.Accent, fontWeight = FontWeight.SemiBold)
            }
            LuckyCell("幸运财位", Modifier.weight(1f)) {
                Text(fortune.luckyDirection, fontSize = 13.sp, color = AppColor.TextPrimary)
            }
            LuckyCell("桃花方位", Modifier.weight(1f)) {
                Text(fortune.peachDirection, fontSize = 13.sp, color = AppColor.TextPrimary)
            }
        }
    }
}

@Composable
private fun LuckyCell(title: String, modifier: Modifier = Modifier, value: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 11.sp, color = AppColor.TextTertiary)
        Spacer(Modifier.height(6.dp))
        value()
    }
}

private fun colorOf(name: String): Color = when (name) {
    "白色" -> Color.White
    "绿色" -> Color(0xFF3E9B56)
    "黑色" -> Color(0xFF333333)
    "红色" -> Color(0xFFC94A3F)
    "黄色" -> Color(0xFFD9A53B)
    else -> Color(0xFFD9A53B)
}

/** 快速咨询卡：官方热门问题文案（AI 问答不在复刻范围，点击提示）。 */
@Composable
private fun ConsultCard(onAsk: () -> Unit) {
    val questions = listOf(
        "心情郁闷该如何疏解？",
        "不敢表白，胆小自卑怎么办？",
        "与恋人发生争执并陷入冷战，该如何解决？",
    )
    FCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("快速咨询", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = AppColor.TextPrimary)
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppColor.WarmCardBg)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) { Text("老师解答", fontSize = 10.sp, color = AppColor.AccentSoft) }
        }
        Spacer(Modifier.height(10.dp))
        questions.forEach { q ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AppColor.PageBg)
                    .clickable(onClick = onAsk)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("💬", fontSize = 12.sp)
                Spacer(Modifier.width(8.dp))
                Text(q, fontSize = 13.sp, color = AppColor.TextPrimary, modifier = Modifier.weight(1f))
                Text("›", fontSize = 13.sp, color = AppColor.TextTertiary)
            }
            Spacer(Modifier.height(6.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(listOf(AppColor.AccentSoft, AppColor.Primary)))
                .clickable(onClick = onAsk)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Text("我要提问", fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun FCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .border(1.dp, AppColor.WarmCardBorder, RoundedCornerShape(AppDimen.CardRadius))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        content = content,
    )
}

@Composable
private fun FDivider() {
    Box(Modifier.fillMaxWidth().height(0.6.dp).background(AppColor.Divider))
}

/**
 * 黄历页的日期选择器（对齐官方点击日期弹出 `CalendarHomeDatePickerDialog` 的交互）。
 *
 * 上方切换年月、下方按周排列当月日期，点哪天跳到哪天；选中日期用主色高亮。
 */
@Composable
private fun AlmanacDatePickerDialog(
    initial: SolarDate,
    onDismiss: () -> Unit,
    onPick: (SolarDate) -> Unit,
) {
    var year by remember { mutableIntStateOf(initial.year) }
    var month by remember { mutableIntStateOf(initial.month) }
    val cells = remember(year, month) {
        LunarEngine.monthGrid(year, month, app.wannianli.lunar.WeekStart.SUNDAY)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).clickable {
                        if (month == 1) { year -= 1; month = 12 } else month -= 1
                    },
                    contentAlignment = Alignment.Center,
                ) { Text("‹", fontSize = 18.sp, color = AppColor.Primary) }
                Spacer(Modifier.weight(1f))
                Text("%d年%d月".format(year, month), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).clickable {
                        if (month == 12) { year += 1; month = 1 } else month += 1
                    },
                    contentAlignment = Alignment.Center,
                ) { Text("›", fontSize = 18.sp, color = AppColor.Primary) }
            }
        },
        text = {
            Column {
                Row(Modifier.fillMaxWidth()) {
                    listOf("日", "一", "二", "三", "四", "五", "六").forEach {
                        Text(
                            text = it,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            color = AppColor.TextTertiary,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { cell ->
                            val selected = cell.info.date == initial
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(
                                        if (selected) Modifier.background(AppColor.Primary)
                                        else Modifier
                                    )
                                    .clickable { onPick(cell.info.date) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cell.info.date.day.toString(),
                                    fontSize = 13.sp,
                                    color = when {
                                        selected -> Color.White
                                        !cell.inCurrentMonth -> AppColor.OutOfMonth
                                        else -> AppColor.TextPrimary
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(AppContainer.today()) }) { Text("今天") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
