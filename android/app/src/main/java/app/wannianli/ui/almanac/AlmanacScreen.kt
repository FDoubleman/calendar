package app.wannianli.ui.almanac

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.ui.common.shareText
import app.wannianli.ui.common.toShareText
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.almanac.FortuneDay
import app.wannianli.almanac.FortuneEngine
import app.wannianli.almanac.ShichenRow
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.ChineseNumber
import app.wannianli.ui.CalligraphyFont
import app.wannianli.ui.calligraphy
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * 黄历 Tab：官方为「黄历 | 好运」双页 ViewPager（`fragment_almanac_main` + MagicIndicator）。
 *
 * 第 1 页黄历：日期行（⌄ 选择器 + 今）→ 大字农历（‹ › 翻日 + 节气角标）→ 干支行 →
 * 宜忌卡（chips + 日程/问问）→ 收听条 → 大卡（黄帝纪元 + 四宫格 + 罗盘方位 +
 * 胎神/彭祖/建除 + 时辰宜忌 12 列 + 查看白话文）→ 查看更多（每日黄历指南）。
 * 第 2 页好运：心情指数卡（综合分 + 爱情/财富/事业/学习/人际 五维）+ 幸运指引 + 快速咨询。
 * 官方好运数据为服务端 AI 下发；本项目由 [FortuneEngine] 离线确定性生成（docs/11 R20）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlmanacScreen(
    date: SolarDate,
    onDateChange: (SolarDate) -> Unit,
    onOpenCompass: () -> Unit = {},
    onOpenShichen: () -> Unit = {},
    onOpenBaihua: () -> Unit = {},
    onOpenSchedule: (String) -> Unit = {},
    onOpenAuspicious: () -> Unit = {},
) {
    val context = LocalContext.current
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    val fortune = remember(date) { FortuneEngine.of(detail) }
    var explaining by remember { mutableStateOf<String?>(null) }
    var pickingDate by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        AlmanacTopBar(
            page = pagerState.currentPage,
            onSelectPage = { p -> scope.launch { pagerState.animateScrollToPage(p) } },
            onShare = { context.shareText(detail.toShareText()) },
        )

        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            if (page == 0) {
                AlmanacPage(
                    detail = detail,
                    onDateChange = onDateChange,
                    onPickDate = { pickingDate = true },
                    onOpenCompass = onOpenCompass,
                    onOpenShichen = onOpenShichen,
                    onOpenBaihua = onOpenBaihua,
                    onOpenSchedule = onOpenSchedule,
                    onOpenAuspicious = onOpenAuspicious,
                    onAsk = { scope.launch { pagerState.animateScrollToPage(1) } },
                    onTermClick = { explaining = it },
                )
            } else {
                FortunePage(fortune)
            }
        }
    }

    if (pickingDate) {
        AlmanacDatePickerDialog(
            initial = date,
            onDismiss = { pickingDate = false },
            onPick = { picked ->
                pickingDate = false
                onDateChange(picked)
            },
        )
    }

    explaining?.let { term ->
        val text = AppContainer.almanac.explain(term)
        AlertDialog(
            onDismissRequest = { explaining = null },
            confirmButton = {
                TextButton(onClick = { explaining = null }) { Text("知道了") }
            },
            title = { Text(term, fontWeight = FontWeight.Medium) },
            text = { Text(text ?: "暂无解释", fontSize = 14.sp) },
        )
    }
}

/** 顶栏：居中「黄历 | 好运」双标题（可点击切换、下划线跟随）+ 右侧分享。 */
@Composable
private fun AlmanacTopBar(
    page: Int,
    onSelectPage: (Int) -> Unit,
    onShare: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(52.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(6.dp))
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DualTitle("黄历", selected = page == 0) { onSelectPage(0) }
                Spacer(Modifier.width(14.dp))
                DualTitle("好运", selected = page == 1) { onSelectPage(1) }
            }
            Spacer(Modifier.height(3.dp))
            // 下划线跟随当前页（对齐官方 LinePagerIndicator）
            Row(Modifier.width(120.dp), horizontalArrangement = Arrangement.Center) {
                Box(
                    modifier = Modifier
                        .offset(x = if (page == 0) (-20).dp else 20.dp)
                        .width(26.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .clickable { onShare() }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("🔗", fontSize = 13.sp)
            Spacer(Modifier.width(3.dp))
            Text("分享", color = Color.White, fontSize = 12.sp)
        }
    }
}

@Composable
private fun DualTitle(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        color = if (selected) Color.White else Color.White.copy(alpha = 0.55f),
        fontSize = if (selected) 19.sp else 17.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

// ------------------------------------------------------------------ 第 1 页 · 黄历

@Composable
private fun AlmanacPage(
    detail: AlmanacDetail,
    onDateChange: (SolarDate) -> Unit,
    onPickDate: () -> Unit,
    onOpenCompass: () -> Unit,
    onOpenShichen: () -> Unit,
    onOpenBaihua: () -> Unit,
    onOpenSchedule: (String) -> Unit,
    onOpenAuspicious: () -> Unit,
    onAsk: () -> Unit,
    onTermClick: (String) -> Unit,
) {
    val date = detail.day.date
    val today = remember { AppContainer.today() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DateTitleRow(date = date, isToday = date == today, onPick = onPickDate, onToday = { onDateChange(today) })
        BigLunarRow(detail, onPrev = { onDateChange(AppContainer.clamp(date.plusDays(-1))) },
            onNext = { onDateChange(AppContainer.clamp(date.plusDays(1))) })
        YiJiCard(
            detail = detail,
            onTermClick = onTermClick,
            onSchedule = {
                onOpenSchedule("%04d-%02d-%02d".format(date.year, date.month, date.day))
            },
            onAsk = onAsk,
        )
        ListenBar(onSpeak = { speakToday(detail) })
        HuangDiCard(detail, onOpenCompass = onOpenCompass, onOpenShichen = onOpenShichen, onOpenBaihua = onOpenBaihua)
        ExpandMoreCard(detail, onPickDate = onPickDate, onOpenAuspicious = onOpenAuspicious)
        Spacer(Modifier.height(8.dp))
    }
}

/** 日期行：「2026年11月28日 ⌄」居中 + 右侧「今」（非今日才显示，对齐官方 btn_jin）。 */
@Composable
private fun DateTitleRow(date: SolarDate, isToday: Boolean, onPick: () -> Unit, onToday: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            modifier = Modifier.align(Alignment.Center).clickable(onClick = onPick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "%d年%02d月%02d日".format(date.year, date.month, date.day),
                fontSize = 15.sp,
                color = AppColor.TextPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(" ⌄", fontSize = 12.sp, color = AppColor.TextTertiary)
        }
        if (!isToday) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .border(1.dp, AppColor.Primary, CircleShape)
                    .clickable(onClick = onToday),
                contentAlignment = Alignment.Center,
            ) { Text("今", fontSize = 13.sp, color = AppColor.Primary) }
        }
    }
}

/** 大字农历 + 左右翻日箭头（官方 img_pre_date / img_next_date）+ 节气角标。 */
@Composable
private fun BigLunarRow(
    detail: AlmanacDetail,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val day = detail.day
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        DayArrow("‹", onPrev)
        Spacer(Modifier.width(14.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = calligraphy(day.lunarDisplay),
                fontSize = 44.sp,
                color = AppColor.AccentSoft,
                fontFamily = CalligraphyFont,
            )
            day.solarTerm?.let { term ->
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppColor.SolarTermRed.copy(alpha = 0.1f))
                        .padding(horizontal = 8.dp, vertical = 1.dp),
                ) {
                    Text(term, fontSize = 11.sp, color = AppColor.SolarTermRed)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        DayArrow("›", onNext)
    }
    Text(
        text = "${day.ganzhi.year}年 ${day.ganzhi.month}月 ${day.ganzhi.day}日［属${day.zodiac}］" +
            " ${day.weekName} 第${day.weekOfYear}周",
        fontSize = 13.sp,
        color = AppColor.TextPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}

@Composable
private fun DayArrow(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 22.sp, color = AppColor.AccentSoft.copy(alpha = 0.6f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YiJiCard(
    detail: AlmanacDetail,
    onTermClick: (String) -> Unit,
    onSchedule: () -> Unit,
    onAsk: () -> Unit,
) {
    Card {
        Row(verticalAlignment = Alignment.Top) {
            TagMark("宜", AppColor.YiGreen)
            Spacer(Modifier.width(10.dp))
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                detail.yi.forEach { term ->
                    TermChip(term, AppColor.YiGreen, AppColor.YiBg) { onTermClick(term) }
                }
            }
            Spacer(Modifier.width(8.dp))
            // 官方 ll_jiri_search：日程（select_day_query）+ 问问（almanac_test_jiXon）
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PillButton("日程", AppColor.JiRed, AppColor.JiBg) { onSchedule() }
                Spacer(Modifier.height(8.dp))
                PillButton("问问", Color(0xFF8A6D3B), AppColor.WarmCardBg) { onAsk() }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            TagMark("忌", AppColor.JiRed)
            Spacer(Modifier.width(10.dp))
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                detail.ji.forEach { term ->
                    TermChip(term, AppColor.JiRed, AppColor.JiBg) { onTermClick(term) }
                }
            }
        }
    }
}

/** 「日程」「问问」这类描边小按钮。 */
@Composable
private fun PillButton(text: String, color: Color, bg: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(0.8.dp, color.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 12.sp, color = color) }
}

/** 橙色「今日宜忌，点击收听」条（用系统 TTS 真实朗读）。 */
@Composable
private fun ListenBar(onSpeak: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.horizontalGradient(listOf(Color(0xFFE8863C), Color(0xFFE0702E))),
            )
            .clickable(onClick = onSpeak)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) { Text("▶", fontSize = 9.sp, color = Color(0xFFE0702E)) }
        Spacer(Modifier.width(8.dp))
        Text("今日宜忌，点击收听", color = Color.White, fontSize = 14.sp)
    }
}

/** 用系统 TTS 朗读当日宜忌（无可用 TTS 时静默失败）。 */
private fun speakToday(detail: AlmanacDetail) {
    val context = app.wannianli.AppContainer.applicationContext
    val text = "农历${detail.day.lunarDisplay}。宜：${detail.yi.joinToString("，")}。忌：${detail.ji.joinToString("，")}。"
    runCatching {
        val tts = android.speech.tts.TextToSpeech(context) { status ->
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                // 初始化回调里拿不到实例，这里由外层对象处理
            }
        }
        tts.language = java.util.Locale.CHINESE
        tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "almanac")
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tts.stop(); tts.shutdown() }, 25_000)
    }.onFailure {
        android.widget.Toast.makeText(context, "朗读不可用", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun TagMark(text: String, color: Color) {
    Box(
        modifier = Modifier.size(24.dp).clip(CircleShape).border(1.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = color, fontSize = 12.sp)
    }
}

@Composable
private fun TermChip(text: String, color: Color, bg: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .border(0.8.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(text, fontSize = 14.sp, color = color)
    }
}

/**
 * 黄历大卡（官方 `huangli_guide`）：黄帝纪元标题 → 四宫格 → 罗盘方位 →
 * 胎神/吉神 | 彭祖 | 建除/凶神 三列 → 时辰宜忌 12 列（干/支/吉凶 三段）→ 查看白话文。
 */
@Composable
private fun HuangDiCard(
    detail: AlmanacDetail,
    onOpenCompass: () -> Unit,
    onOpenShichen: () -> Unit,
    onOpenBaihua: () -> Unit,
) {
    Card {
        Text(
            text = "黄帝纪元${ChineseNumber.of(detail.huangDiYear)}年",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
            color = AppColor.TextPrimary,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            QuadCell("五行", detail.wuxing, Modifier.weight(1f))
            QuadCell("值神", detail.zhiShen, Modifier.weight(1f))
            QuadCell("冲煞", detail.chongSha, Modifier.weight(1f))
            QuadCell("星宿", detail.xingXiu, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Divider()
        Spacer(Modifier.height(10.dp))
        CompassSection(detail, onOpenCompass)
        Spacer(Modifier.height(10.dp))
        Divider()
        DetailColumns(detail)
        Divider()
        ShichenSection(detail, onOpenShichen)
        Divider()
        // 官方 ll_almanac_fanyi：📖 查看白话文
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenBaihua)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("📖", fontSize = 14.sp)
            Spacer(Modifier.width(6.dp))
            Text("查看白话文", fontSize = 14.sp, color = AppColor.AccentSoft, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun QuadCell(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 14.sp, color = AppColor.Accent)
        Spacer(Modifier.height(5.dp))
        Text(value, fontSize = 14.sp, color = AppColor.TextPrimary, textAlign = TextAlign.Center)
    }
}

/** 方位区：财神/喜神 | 罗盘 | 福神/阳贵（对齐官方 layout_compass 三列）。 */
@Composable
private fun CompassSection(detail: AlmanacDetail, onOpenCompass: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DirItem("财神", detail.directions.caiShen)
            DirItem("喜神", detail.directions.xiShen)
        }
        Box(
            modifier = Modifier
                .size(132.dp)
                .clickable(onClick = onOpenCompass),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2, size.height / 2)
                val r = size.minDimension / 2 - 2
                drawCircle(AppColor.WarmCardBorder, radius = r, center = center, style = Stroke(width = 1.5f))
                drawCircle(AppColor.WarmCardBorder, radius = r * 0.78f, center = center, style = Stroke(width = 1f))
                drawCircle(AppColor.WarmCardBorder, radius = r * 0.42f, center = center, style = Stroke(width = 1f))
                repeat(24) { i ->
                    val angle = Math.toRadians(i * 15.0 - 90)
                    val outer = Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat())
                    val inner = Offset(center.x + (r * 0.9f * cos(angle)).toFloat(), center.y + (r * 0.9f * sin(angle)).toFloat())
                    drawLine(AppColor.WarmCardBorder, inner, outer, strokeWidth = if (i % 6 == 0) 1.6f else 1f)
                }
            }
            RingLabels(
                labels = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥"),
                radius = 46.dp,
                fontSize = 8.sp,
                color = AppColor.TextTertiary,
            )
            RingLabels(
                labels = listOf("☰", "☱", "☲", "☳", "☴", "☵", "☶", "☷"),
                radius = 21.dp,
                fontSize = 8.sp,
                color = AppColor.Accent.copy(alpha = 0.45f),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DirItem("福神", detail.directions.fuShen)
            DirItem("阳贵", detail.directions.yangGui)
        }
    }
}

@Composable
private fun DirItem(name: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, fontSize = 12.sp, color = AppColor.TextSecondary)
        Spacer(Modifier.width(5.dp))
        Text(value, fontSize = 13.sp, color = AppColor.AccentSoft, fontWeight = FontWeight.Medium)
    }
}

/** 三列明细：胎神+吉神宜趋 | 彭祖百忌 | 建除十二神+凶神宜忌（对齐官方 ll_taishen 区）。 */
@Composable
private fun DetailColumns(detail: AlmanacDetail) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            DetailBlock("今日胎神", detail.taiShen)
            Spacer(Modifier.height(10.dp))
            DetailBlock("吉神宜趋", detail.jiShen.joinToString(" "))
        }
        VerticalLine()
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            DetailBlock("彭祖百忌", detail.pengZu.split(" ").joinToString("\n"))
        }
        VerticalLine()
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            DetailBlock("建除十二神", detail.jianChuDay)
            Spacer(Modifier.height(10.dp))
            DetailBlock("凶神宜忌", detail.xiongShen.joinToString(" "))
        }
    }
}

@Composable
private fun DetailBlock(title: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 12.sp, color = AppColor.Accent)
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            color = AppColor.TextPrimary,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp,
        )
    }
}

@Composable
private fun VerticalLine() {
    Box(Modifier.width(0.6.dp).height(88.dp).background(AppColor.Divider))
}

/** 时辰宜忌：官方三段式 12 列（干 / 支 / 吉凶），整卡点击进时辰详情。 */
@Composable
private fun ShichenSection(detail: AlmanacDetail, onOpenShichen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("时辰", fontSize = 13.sp, color = AppColor.Accent, lineHeight = 16.sp)
                Text("宜忌", fontSize = 13.sp, color = AppColor.Accent, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(10.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                detail.shichen.forEach { row ->
                    ShichenColumn(row)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "点击查看十二时辰详情 ›",
            fontSize = 10.sp,
            color = AppColor.TextTertiary,
            modifier = Modifier.fillMaxWidth().clickable { onOpenShichen() },
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun ShichenColumn(row: ShichenRow) {
    val gan = row.ganzhi.first().toString()
    val zhi = row.ganzhi.last().toString()
    Column(
        modifier = Modifier
            .width(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (row.lucky) AppColor.YiBg else Color.Transparent)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(gan, fontSize = 12.sp, color = AppColor.TextSecondary)
        Spacer(Modifier.height(2.dp))
        Text(zhi, fontSize = 14.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (row.lucky) "吉" else "凶",
            fontSize = 11.sp,
            color = if (row.lucky) AppColor.YiGreen else AppColor.JiRed,
        )
    }
}

/** 「点击查看更多 / 收起更多」→ 每日黄历指南（收听 / 挑日子 / 查吉日）。 */
@Composable
private fun ExpandMoreCard(
    detail: AlmanacDetail,
    onPickDate: () -> Unit,
    onOpenAuspicious: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (expanded) "收起更多" else "点击查看更多",
                fontSize = 13.sp,
                color = AppColor.TextSecondary,
            )
            Spacer(Modifier.width(6.dp))
            Text(if (expanded) "⌃" else "⌄", fontSize = 12.sp, color = AppColor.TextTertiary)
        }
        if (expanded) {
            Divider()
            Spacer(Modifier.height(10.dp))
            Text("每日黄历指南", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AppColor.TextPrimary)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val day = detail.day
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp)) {
                    Text(
                        text = day.date.day.toString(),
                        fontSize = 34.sp,
                        color = AppColor.Accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(day.lunarDisplay, fontSize = 11.sp, color = AppColor.TextSecondary)
                    Text(day.weekName, fontSize = 11.sp, color = AppColor.TextSecondary)
                }
                Spacer(Modifier.width(12.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GuideButton("🔊", "收听") { speakToday(detail) }
                    GuideButton("📅", "挑日子") { onPickDate() }
                    GuideButton("🎯", "查吉日") { onOpenAuspicious() }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.GuideButton(icon: String, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(AppColor.WarmCardBg)
            .border(0.8.dp, AppColor.WarmCardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, fontSize = 16.sp)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 11.sp, color = AppColor.TextPrimary)
    }
}

// ------------------------------------------------------------------ 第 2 页 · 好运

/**
 * 好运页（官方 `DayFortuneView` 心情指数卡 + 幸运项 + 快速咨询）。
 * 分数与文案由 [FortuneEngine] 离线生成；AI 问答/社区运营类内容不在复刻范围（docs/07 §5）。
 */
@Composable
private fun FortunePage(fortune: FortuneDay) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
    Card {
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
        Divider()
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
    Card {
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
    Card {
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
private fun Card(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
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
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(0.6.dp).background(AppColor.Divider))
}

/** 沿圆周均匀排布一组文字（每个字保持正立）。 */
@Composable
private fun RingLabels(
    labels: List<String>,
    radius: androidx.compose.ui.unit.Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    color: Color,
) {
    labels.forEachIndexed { index, label ->
        val rad = Math.toRadians(index * (360.0 / labels.size) - 90.0)
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (radius.toPx() * cos(rad)).toInt(),
                        (radius.toPx() * sin(rad)).toInt(),
                    )
                }
                .size(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, fontSize = fontSize, color = color)
        }
    }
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
    var year by remember { mutableStateOf(initial.year) }
    var month by remember { mutableStateOf(initial.month) }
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
