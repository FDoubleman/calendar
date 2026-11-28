package app.wannianli.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SeasonalPeriods
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen

/**
 * 日期计算工具：公历⇄农历换算、日期间隔、N 天后。
 *
 * 全部离线计算（农历表 1900–2101），不依赖网络。
 */
@Composable
fun DateCalcScreen(onBack: () -> Unit) {
    var mode by remember { mutableStateOf(0) }
    val today = remember { AppContainer.today() }
    val tabs = listOf("公历转农历", "农历转公历", "日期间隔")

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        TopBar("日期计算", onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AppColor.CardBg)
                    .padding(4.dp),
            ) {
                tabs.forEachIndexed { index, label ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (index == mode) Modifier.background(AppColor.Primary)
                                else Modifier
                            )
                            .clickable { mode = index }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            color = if (index == mode) Color.White else AppColor.TextPrimary,
                        )
                    }
                }
            }

            when (mode) {
                0 -> SolarToLunarCard(today)
                1 -> LunarToSolarCard(today)
                else -> DateIntervalCard(today)
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SolarToLunarCard(today: SolarDate) {
    var y by remember { mutableStateOf(today.year.toString()) }
    var m by remember { mutableStateOf(today.month.toString()) }
    var d by remember { mutableStateOf(today.day.toString()) }

    Card {
        Text("输入公历日期", fontSize = 13.sp, color = AppColor.TextSecondary)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("年", y, Modifier.weight(1.2f)) { y = it }
            NumberField("月", m, Modifier.weight(1f)) { m = it }
            NumberField("日", d, Modifier.weight(1f)) { d = it }
        }

        val date = runCatching { SolarDate(y.toInt(), m.toInt(), d.toInt()) }.getOrNull()
        Spacer(Modifier.height(14.dp))
        if (date == null) {
            Hint("请输入合法的公历日期")
        } else if (date < LunarEngine.MIN_DATE || date > LunarEngine.MAX_DATE) {
            Hint("仅支持 1900-01-31 至 2101-12-31")
        } else {
            val info = remember(date) { LunarEngine.dayOf(date) }
            ResultRow("公历", "${date.year}年${date.month}月${date.day}日 ${info.weekName}")
            ResultRow("农历", info.lunarDisplay)
            ResultRow("干支", "${info.ganzhi.year}年 ${info.ganzhi.month}月 ${info.ganzhi.day}日")
            ResultRow("生肖", "${info.zodiac}年")
            ResultRow("节气", info.solarTerm ?: "—")
            ResultRow("时令", SeasonalPeriods.labelOf(date) ?: "—")
            ResultRow("周次", "第${info.weekOfYear}周")
        }
    }
}

@Composable
private fun LunarToSolarCard(today: SolarDate) {
    var y by remember { mutableStateOf(today.year.toString()) }
    var m by remember { mutableStateOf("1") }
    var d by remember { mutableStateOf("1") }
    var leap by remember { mutableStateOf(false) }

    Card {
        Text("输入农历日期", fontSize = 13.sp, color = AppColor.TextSecondary)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("年", y, Modifier.weight(1.2f)) { y = it }
            NumberField("月", m, Modifier.weight(1f)) { m = it }
            NumberField("日", d, Modifier.weight(1f)) { d = it }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (leap) AppColor.Primary else AppColor.PageBg)
                    .clickable { leap = !leap },
                contentAlignment = Alignment.Center,
            ) {
                if (leap) Text("✓", color = Color.White, fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            Text("闰月", fontSize = 12.sp, color = AppColor.TextPrimary)
            val yy = y.toIntOrNull()
            if (yy != null && yy in 1900..2101) {
                val leapMonth = LunarEngine.leapMonth(yy)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (leapMonth == 0) "该年无闰月" else "该年闰${LunarEngine.MONTH_NAMES[leapMonth - 1]}",
                    fontSize = 11.sp,
                    color = AppColor.TextTertiary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        val result = runCatching {
            LunarEngine.lunarToSolar(y.toInt(), m.toInt(), d.toInt(), leap)
        }.getOrNull()
        if (result == null) {
            Hint("请输入合法的农历日期（或该月没有这一天）")
        } else {
            val info = remember(result) { LunarEngine.dayOf(result) }
            ResultRow("公历", "${result.year}年${result.month}月${result.day}日 ${info.weekName}")
            ResultRow("干支", "${info.ganzhi.year}年 ${info.ganzhi.month}月 ${info.ganzhi.day}日")
            ResultRow("节气", info.solarTerm ?: "—")
            ResultRow("距今天", "${result.epochDay - today.epochDay} 天")
        }
    }
}

@Composable
private fun DateIntervalCard(today: SolarDate) {
    var y1 by remember { mutableStateOf(today.year.toString()) }
    var m1 by remember { mutableStateOf(today.month.toString()) }
    var d1 by remember { mutableStateOf(today.day.toString()) }
    var y2 by remember { mutableStateOf(today.year.toString()) }
    var m2 by remember { mutableStateOf(today.month.toString()) }
    var d2 by remember { mutableStateOf((today.day).toString()) }
    var offset by remember { mutableStateOf("100") }

    Card {
        Text("开始日期", fontSize = 13.sp, color = AppColor.TextSecondary)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("年", y1, Modifier.weight(1.2f)) { y1 = it }
            NumberField("月", m1, Modifier.weight(1f)) { m1 = it }
            NumberField("日", d1, Modifier.weight(1f)) { d1 = it }
        }
        Spacer(Modifier.height(10.dp))
        Text("结束日期", fontSize = 13.sp, color = AppColor.TextSecondary)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("年", y2, Modifier.weight(1.2f)) { y2 = it }
            NumberField("月", m2, Modifier.weight(1f)) { m2 = it }
            NumberField("日", d2, Modifier.weight(1f)) { d2 = it }
        }

        Spacer(Modifier.height(14.dp))
        val a = runCatching { SolarDate(y1.toInt(), m1.toInt(), d1.toInt()) }.getOrNull()
        val b = runCatching { SolarDate(y2.toInt(), m2.toInt(), d2.toInt()) }.getOrNull()
        if (a == null || b == null) {
            Hint("请输入两个合法日期")
        } else {
            val days = b.epochDay - a.epochDay
            ResultRow("相隔", "${kotlin.math.abs(days)} 天")
            ResultRow("约", "${kotlin.math.abs(days) / 7} 周 ${kotlin.math.abs(days) % 7} 天")
            if (a >= LunarEngine.MIN_DATE && b >= LunarEngine.MIN_DATE) {
                val ia = remember(a) { LunarEngine.dayOf(a) }
                val ib = remember(b) { LunarEngine.dayOf(b) }
                ResultRow("起", "${a.year}-${a.month}-${a.day}（${ia.lunarDisplay}）")
                ResultRow("止", "${b.year}-${b.month}-${b.day}（${ib.lunarDisplay}）")
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField("N", offset, Modifier.width(80.dp)) { offset = it }
            Spacer(Modifier.width(10.dp))
            Text("天后", fontSize = 12.sp, color = AppColor.TextSecondary)
        }
        val n = offset.toIntOrNull()
        if (a != null && n != null) {
            val target = a.plusDays(n)
            Spacer(Modifier.height(8.dp))
            if (target in LunarEngine.MIN_DATE..LunarEngine.MAX_DATE) {
                val it2 = remember(target) { LunarEngine.dayOf(target) }
                ResultRow("$n 天后", "${target.year}年${target.month}月${target.day}日（${it2.lunarDisplay} ${it2.weekName}）")
            } else {
                Hint("超出可计算范围（1900–2101）")
            }
        }
    }
}

// ---------------------------------------------------------------- 基础组件

@Composable
private fun TopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(AppDimen.TitleBarHeight)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Text("‹", color = Color.White, fontSize = 20.sp) }
        Spacer(Modifier.weight(1f))
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.size(40.dp))
    }
}

@Composable
private fun Card(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(14.dp),
        content = content,
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter { it.isDigit() }.take(4)) },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun ResultRow(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(key, fontSize = 12.sp, color = AppColor.TextSecondary, modifier = Modifier.width(64.dp))
        Text(value, fontSize = 13.sp, color = AppColor.TextPrimary)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 12.sp, color = AppColor.JiRed)
}
