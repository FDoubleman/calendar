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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import app.wannianli.almanac.ShichenRow
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.ChineseNumber
import app.wannianli.ui.CalligraphyFont
import app.wannianli.ui.calligraphy
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import kotlin.math.cos
import kotlin.math.sin

/**
 * 黄历页：一屏长卡片，字段全部离线计算（公式 + 三张查表）。
 *
 * 布局对照官方 `view_almanac.xml` + `layout_huangli_item.xml`（见 docs/03）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlmanacScreen(
    date: SolarDate,
    onDateChange: (SolarDate) -> Unit,
    onOpenCompass: () -> Unit = {},
    onOpenShichen: () -> Unit = {},
    onOpenBaihua: () -> Unit = {},
) {
    val context = LocalContext.current
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    var explaining by remember { mutableStateOf<String?>(null) }
    var pickingDate by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        AlmanacTopBar(
            date = date,
            onPrev = { onDateChange(AppContainer.clamp(date.plusDays(-1))) },
            onNext = { onDateChange(AppContainer.clamp(date.plusDays(1))) },
            onToday = { onDateChange(AppContainer.today()) },
            onOpenCompass = onOpenCompass,
            onOpenShichen = onOpenShichen,
            onShare = { context.shareText(detail.toShareText()) },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DateHeader(detail, onClick = { pickingDate = true })
            YiJiCard(detail, onTermClick = { explaining = it }, onSpeak = { speakToday(detail) })
            ListenBar(onSpeak = { speakToday(detail) })
            BaihuaEntryCard(onOpen = onOpenBaihua)
            HuangDiCard(detail)
            ShichenCard(detail)
            Spacer(Modifier.height(8.dp))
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

@Composable
private fun AlmanacTopBar(
    date: SolarDate,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onOpenCompass: () -> Unit,
    onOpenShichen: () -> Unit,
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
                Text("黄历", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "好运",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 18.sp,
                )
            }
            Spacer(Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White),
            )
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
        NavButton("今", onToday)
        NavButton("›", onNext)
    }
}

@Composable
private fun NavButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 16.sp)
    }
}

@Composable
private fun DateHeader(detail: AlmanacDetail, onClick: () -> Unit) {
    val day = detail.day
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "%d年%d月%d日".format(day.date.year, day.date.month, day.date.day),
                fontSize = 14.sp,
                color = AppColor.TextSecondary,
            )
            Text(" ⌄", fontSize = 11.sp, color = AppColor.TextTertiary)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("❧", fontSize = 20.sp, color = AppColor.AccentSoft.copy(alpha = 0.45f))
            Spacer(Modifier.width(16.dp))
            Text(
                text = calligraphy(day.lunarDisplay),
                fontSize = 44.sp,
                color = AppColor.AccentSoft,
                fontFamily = CalligraphyFont,
            )
            Spacer(Modifier.width(16.dp))
            Text("❧", fontSize = 20.sp, color = AppColor.AccentSoft.copy(alpha = 0.45f))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${day.ganzhi.year}年 ${day.ganzhi.month}月 ${day.ganzhi.day}日[属${day.zodiac}]  " +
                "${day.weekName} 第${day.weekOfYear}周",
            fontSize = 13.sp,
            color = AppColor.TextPrimary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YiJiCard(
    detail: AlmanacDetail,
    onTermClick: (String) -> Unit,
    onSpeak: () -> Unit,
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PillButton("日程", AppColor.JiRed, AppColor.JiBg) { onSpeak() }
                Spacer(Modifier.height(8.dp))
                PillButton("问问", Color(0xFF8A6D3B), AppColor.WarmCardBg) { onSpeak() }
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

/** 「白话解读」入口卡。 */
@Composable
private fun BaihuaEntryCard(onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .border(1.dp, AppColor.WarmCardBorder, RoundedCornerShape(AppDimen.CardRadius))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("📖", fontSize = 15.sp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("白话解读", fontSize = 14.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
            Text("用现代汉语解释宜忌与神煞", fontSize = 11.sp, color = AppColor.TextTertiary)
        }
        Text("›", fontSize = 16.sp, color = AppColor.TextTertiary)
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

@Composable
private fun HuangDiCard(detail: AlmanacDetail) {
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
        Spacer(Modifier.height(10.dp))
        Compass(detail)
        Spacer(Modifier.height(4.dp))
        KeyValueRow("今日胎神", detail.taiShen)
        KeyValueRow("建除十二神", detail.jianChuDay)
        Divider()
        KeyValueRow("彭祖百忌", detail.pengZu)
        Divider()
        KeyValueRow("吉神宜趋", detail.jiShen.joinToString(" "))
        KeyValueRow("凶神宜忌", detail.xiongShen.joinToString(" "))
    }
}

@Composable
private fun QuadCell(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 14.sp, color = AppColor.Accent)
        Spacer(Modifier.height(5.dp))
        Text(value, fontSize = 14.sp, color = AppColor.TextPrimary)
    }
}

@Composable
private fun KeyValueRow(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Text(key, fontSize = 13.sp, color = AppColor.Accent, modifier = Modifier.width(88.dp))
        Text(value, fontSize = 13.sp, color = AppColor.TextPrimary)
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(0.6.dp).background(AppColor.Divider))
}

/**
 * 方位区：罗盘圆盘（Canvas 重绘官方 `huangli_img_luopan.png`）+ 五个方位神文字。
 *
 * 盘面：外圈 24 刻度、内圈 12 地支、中心 8 卦；方位值用文字网格呈现，
 * 避免多个神同方位（如财神/福神都在西南）时标签互相压盖。
 */
@Composable
private fun Compass(detail: AlmanacDetail) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(150.dp), contentAlignment = Alignment.Center) {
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
                radius = 52.dp,
                fontSize = 9.sp,
                color = AppColor.TextTertiary,
            )
            RingLabels(
                labels = listOf("☰", "☱", "☲", "☳", "☴", "☵", "☶", "☷"),
                radius = 24.dp,
                fontSize = 9.sp,
                color = AppColor.Accent.copy(alpha = 0.45f),
            )
        }

        Spacer(Modifier.height(8.dp))
        val dirs = listOf(
            "财神" to detail.directions.caiShen,
            "喜神" to detail.directions.xiShen,
            "福神" to detail.directions.fuShen,
            "阳贵" to detail.directions.yangGui,
            "阴贵" to detail.directions.yinGui,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            dirs.chunked(3).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    row.forEach { (name, dir) ->
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, fontSize = 12.sp, color = AppColor.TextSecondary)
                            Spacer(Modifier.width(4.dp))
                            Text(dir, fontSize = 12.sp, color = AppColor.AccentSoft)
                        }
                    }
                }
            }
        }
    }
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

@Composable
private fun ShichenCard(detail: AlmanacDetail) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("时辰吉凶", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = AppColor.TextPrimary)
            Spacer(Modifier.weight(1f))
            Text("左右滑动查看 ›", fontSize = 10.sp, color = AppColor.TextTertiary)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            detail.shichen.forEach { row ->
                Column(
                    modifier = Modifier
                        .width(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (row.lucky) AppColor.YiBg else Color(0xFFF7F7F7).let {
                            if (AppColor.isDark) AppColor.PageBg else it
                        })
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = row.ganzhi,
                        fontSize = 12.sp,
                        color = AppColor.TextPrimary,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (row.lucky) AppColor.YiGreen else AppColor.JiRed),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = row.range.take(5),
                        fontSize = 8.sp,
                        color = AppColor.TextTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShichenCell(row: ShichenRow, modifier: Modifier = Modifier) {
    val luckColor = if (row.lucky) AppColor.YiGreen else AppColor.JiRed
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(AppColor.PageBg)
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.ganzhi, fontSize = 13.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (row.lucky) "吉" else "凶",
                fontSize = 10.sp,
                color = luckColor,
            )
            Spacer(Modifier.weight(1f))
            Text(row.range, fontSize = 10.sp, color = AppColor.TextTertiary)
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = buildString {
                if (row.yi.isNotEmpty()) append("宜 ").append(row.yi.take(3).joinToString(" "))
                if (row.yi.isNotEmpty() && row.ji.isNotEmpty()) append("  ")
                if (row.ji.isNotEmpty()) append("忌 ").append(row.ji.take(3).joinToString(" "))
                if (isEmpty()) append("—")
            },
            fontSize = 10.sp,
            color = AppColor.TextSecondary,
            maxLines = 2,
        )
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
