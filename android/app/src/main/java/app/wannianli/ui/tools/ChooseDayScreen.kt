package app.wannianli.ui.tools

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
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
import app.wannianli.ui.common.shareText
import app.wannianli.ui.theme.AppColor

/**
 * 择吉结果三级页（原版 `cn.etouch.ecalendar.tools.almanac.ChooseDayActivity` + `c2`）。
 *
 * 版式来源：
 * - `activity_chooseday.xml`：46dp 红底导航（返回 + 居中 20sp 标题「宜嫁娶」+ 30dp 分享图标 + 15sp「分享」）；
 * - `view_chooseday.xml`：白底区间条（开始/结束各 50dp、16sp #F5521F 前缀、16sp #222 日期、1px #DEDEDE 分隔线；
 *   右列 110×100dp「只看周末」，56×32dp 原版勾选位图）；
 * - `view_chooseday_head.xml`：16sp #222 词条解释 + 16sp #888 文案 + 24sp monospace #F5521F 数量 + 16sp「天」；
 * - `choose_day_result_item.xml`：白底 + 1px #F5521F + 3dp 圆角卡片，外 6dp/上 8dp、内 15dp；
 *   左列 14sp/36sp/14sp，1px×86dp 竖线；右列 15sp 农历/干支/值神/十二神/星宿，14sp 倒计时，18dp 加日程。
 *
 * 查询算法照抄 `c2.java`：start=今天、end=start+3 个自然月（上限 180 天），
 * 按 `yi/ji` 文本子串匹配（`String.contains`），可选只看周末，结果按公历升序。
 */
private val CAccent = Color(0xFFF5521F)
private val C222 = Color(0xFF222222)
private val C333 = Color(0xFF333333)
private val C666 = Color(0xFF666666)
private val C888 = Color(0xFF888888)
private val C999 = Color(0xFF999999)
private val CDedede = Color(0xFFDEDEDE)
private val CPage = Color(0xFFF7F7F7)
private val CWhite = Color.White

private const val MAX_RANGE_DAYS = 180

@Composable
fun ChooseDayScreen(
    term: String,
    isYi: Boolean,
    onBack: () -> Unit,
    onOpenAlmanac: (SolarDate) -> Unit,
    onOpenAdd: (SolarDate) -> Unit,
) {
    val context = LocalContext.current
    val today = remember { AppContainer.today() }
    var start by remember { mutableStateOf(today) }
    var end by remember { mutableStateOf(defaultEnd(today)) }
    var weekendOnly by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Int?>(null) }

    val explain = remember(term) { AppContainer.almanac.explain(term) }
    val prefix = if (isYi) "宜" else "忌"

    val results = remember(start, end, term, isYi, weekendOnly) {
        val list = ArrayList<Pair<SolarDate, AlmanacDetail>>()
        var d = start
        while (d <= end) {
            val detail = AppContainer.almanac.detailOf(d)
            val text = (if (isYi) detail.yi else detail.ji).joinToString(" ")
            if (text.contains(term) && (!weekendOnly || d.dayOfWeek >= 6)) {
                list += d to detail
            }
            d = d.plusDays(1)
        }
        list
    }

    Column(Modifier.fillMaxSize().background(CPage)) {
        ChooseDayTopBar(
            title = prefix + term,
            onBack = onBack,
            onShare = {
                context.shareText(
                    "近期${prefix}${term}的日子（${rangeText(start)} 至 ${rangeText(end)}）共 ${results.size} 天\n" +
                        "—— 来自「万年历」"
                )
            },
        )

        Column(Modifier.fillMaxWidth().background(CWhite)) {
            Row(Modifier.fillMaxWidth().height(100.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    RangeRow(label = "开始", date = start, onClick = { picking = 0 })
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 15.dp)
                            .height(0.29.dp)
                            .background(CDedede),
                    )
                    RangeRow(label = "结束", date = end, onClick = { picking = 1 })
                }
                Box(Modifier.width(0.29.dp).height(100.dp).background(CDedede))
                Column(
                    modifier = Modifier.width(110.dp).height(100.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Image(
                        painter = painterResource(
                            if (weekendOnly) R.drawable.check_true else R.drawable.check_false
                        ),
                        contentDescription = "只看周末",
                        modifier = Modifier
                            .width(56.dp)
                            .height(32.dp)
                            .clickable { weekendOnly = !weekendOnly },
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("只看周末", fontSize = 16.sp, color = C888)
                }
            }
            Box(Modifier.fillMaxWidth().height(0.29.dp).background(CDedede))
        }

        LazyColumn(Modifier.fillMaxSize().background(CPage)) {
            item {
                ChooseDayHeader(
                    term = term,
                    explain = explain,
                    prefix = prefix,
                    total = results.size,
                )
            }
            items(results, key = { it.first.epochDay }) { (date, detail) ->
                ChooseDayResultCard(
                    date = date,
                    detail = detail,
                    today = today,
                    onClick = { onOpenAlmanac(date) },
                    onAdd = { onOpenAdd(date) },
                )
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    picking?.let { which ->
        val initial = if (which == 0) start else end
        OfficialDatePickerSheet(
            initial = initial,
            onDismiss = { picking = null },
            onPick = { picked ->
                picking = null
                if (which == 0) {
                    start = picked
                    end = defaultEnd(picked)
                } else {
                    val diff = picked.epochDay - start.epochDay
                    when {
                        diff < 0 -> Toast.makeText(
                            context, "结束时间不能在开始时间之前，请重新选择", Toast.LENGTH_SHORT
                        ).show()

                        diff > MAX_RANGE_DAYS -> Toast.makeText(
                            context, "抱歉，只能查询180天之内的信息，请重新选择", Toast.LENGTH_SHORT
                        ).show()

                        else -> end = picked
                    }
                }
            },
        )
    }
}

private fun defaultEnd(start: SolarDate): SolarDate {
    val e = start.plusMonths(3)
    return if (e > LunarEngine.MAX_DATE) LunarEngine.MAX_DATE else e
}

@Composable
private fun ChooseDayTopBar(title: String, onBack: () -> Unit, onShare: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(46.dp),
    ) {
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.width(46.dp))
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    color = CWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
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
                Text("分享", fontSize = 15.sp, color = CWhite, maxLines = 1)
            }
        }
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
private fun RangeRow(label: String, date: SolarDate, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clickable(onClick = onClick)
            .padding(start = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 16.sp, color = CAccent)
        Spacer(Modifier.width(6.dp))
        Text(
            text = rangeText(date),
            fontSize = 16.sp,
            color = C222,
            maxLines = 2,
        )
    }
}

@Composable
private fun ChooseDayHeader(term: String, explain: String?, prefix: String, total: Int) {
    Column(Modifier.fillMaxWidth().background(CWhite)) {
        Text(
            text = "$term：${explain ?: "暂无解释"}",
            fontSize = 16.sp,
            color = C222,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, top = 15.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 14.1.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (total > 0) "近期${prefix}${term}的日子共有" else "近期没有${prefix}${term}的日子",
                fontSize = 16.sp,
                color = C888,
            )
            if (total > 0) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = total.toString(),
                    fontSize = 24.sp,
                    color = CAccent,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.width(4.dp))
                Text("天", fontSize = 16.sp, color = C888)
            }
        }
    }
}

@Composable
private fun ChooseDayResultCard(
    date: SolarDate,
    detail: AlmanacDetail,
    today: SolarDate,
    onClick: () -> Unit,
    onAdd: () -> Unit,
) {
    val weekend = date.dayOfWeek >= 6
    val shape = RoundedCornerShape(3.dp)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 8.dp)
            .background(CWhite, shape)
            .border(0.29.dp, CAccent, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(18.8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "${date.year}.%02d".format(date.month),
                        fontSize = 14.sp,
                        color = if (weekend) CAccent else C333,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Box(Modifier.height(48.35.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "%02d".format(date.day),
                        fontSize = 36.sp,
                        color = if (weekend) CAccent else C222,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Box(Modifier.height(18.8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = detail.day.weekName,
                        fontSize = 14.sp,
                        color = if (weekend) CAccent else C888,
                    )
                }
            }
            Spacer(Modifier.width(15.dp))
            Box(Modifier.width(0.29.dp).height(86.dp).background(CAccent))
            Spacer(Modifier.width(15.dp))
            Box(Modifier.weight(1f)) {
                Column {
                    Box(Modifier.height(20.15.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            text = detail.day.lunarDisplay,
                            fontSize = 15.sp,
                            color = C222,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Box(Modifier.height(20.15.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            text = "${detail.day.ganzhi.year}年 ${detail.day.ganzhi.month}月 " +
                                "${detail.day.ganzhi.day}日[属${detail.day.zodiac}]",
                            fontSize = 15.sp,
                            color = C222,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.height(20.15.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            text = "值神：${detail.zhiShen}    十二神：${detail.jianChuDay}",
                            fontSize = 15.sp,
                            color = C666,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Box(Modifier.height(20.15.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            text = "星宿：${detail.xingXiuFull}",
                            fontSize = 15.sp,
                            color = C666,
                        )
                    }
                }
                Text(
                    text = relativeDay(date, today),
                    fontSize = 14.sp,
                    color = C999,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
                Image(
                    painter = painterResource(R.drawable.icon_yiji_add),
                    contentDescription = "添加日程",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clickable(onClick = onAdd),
                )
            }
        }
    }
}

private fun relativeDay(date: SolarDate, today: SolarDate): String {
    val diff = date.epochDay - today.epochDay
    return when {
        diff < 0 -> ""
        diff == 0 -> "今天"
        diff == 1 -> "明天"
        else -> "${diff}天后"
    }
}

private fun rangeText(date: SolarDate): String {
    val info = LunarEngine.dayOf(date)
    return "%04d.%02d.%02d %s %s".format(
        date.year, date.month, date.day, info.weekName, info.lunarDisplay
    )
}
