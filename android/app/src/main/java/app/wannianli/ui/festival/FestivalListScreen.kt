package app.wannianli.ui.festival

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen

/**
 * 节日节气列表：按年份列出全部节日与 24 节气，点击进入详情。
 *
 * 数据全部来自内置表：`festivals.tsv`（节日）+ 农历引擎（节气），无网络。
 */
@Composable
fun FestivalListScreen(
    onBack: () -> Unit,
    onOpenFestival: (String) -> Unit,
) {
    val today = remember { AppContainer.today() }
    var year by remember { mutableIntStateOf(today.year) }

    val festivals = remember(year) { AppContainer.festivals.festivalsOfYear(year) }
    val terms = remember(year) {
        buildList {
            for (k in 0 until 24) {
                val month = k / 2 + 1
                val day = runCatching { app.wannianli.lunar.LunarEngine.solarTermDay(year, k) }.getOrDefault(0)
                if (day in 1..28) {
                    add(
                        Triple(
                            app.wannianli.lunar.SolarDate(year, month, day),
                            app.wannianli.lunar.LunarEngine.SOLAR_TERMS[k],
                            k % 2 == 0,
                        ),
                    )
                }
            }
        }
    }
    val merged = remember(festivals, terms) {
        buildList {
            festivals.forEach { (f, date) -> add(Triple(date, f.name, false)) }
            terms.forEach { (date, name, isJie) -> add(Triple(date, name, true to isJie)) }
        }.sortedBy { it.first.epochDay }
    }

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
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
            Text("节日 · 节气", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "‹",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    modifier = Modifier.clickable { year -= 1 }.padding(horizontal = 6.dp),
                )
                Text("$year", color = Color.White, fontSize = 14.sp)
                Text(
                    text = "›",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    modifier = Modifier.clickable { year += 1 }.padding(horizontal = 6.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(merged) { (date, name, meta) ->
                val isTerm = meta is Pair<*, *>
                val isJie = (meta as? Pair<*, *>)?.second as? Boolean ?: false
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppColor.CardBg)
                        .clickable { if (!isTerm) onOpenFestival(name) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.width(64.dp)) {
                        Text(
                            text = "%02d-%02d".format(date.month, date.day),
                            fontSize = 13.sp,
                            color = AppColor.TextSecondary,
                        )
                        Text(weekNameOf(date), fontSize = 10.sp, color = AppColor.TextTertiary)
                    }
                    Text(
                        text = name,
                        fontSize = 14.sp,
                        color = when {
                            isTerm && isJie -> AppColor.SolarTermRed
                            isTerm -> AppColor.SolarTermRed.copy(alpha = 0.75f)
                            else -> AppColor.FestivalGreen
                        },
                        fontWeight = if (isTerm) FontWeight.Normal else FontWeight.Medium,
                    )
                    Spacer(Modifier.weight(1f))
                    if (date == today) {
                        Text("今天", fontSize = 10.sp, color = AppColor.Accent)
                    } else if (!isTerm) {
                        Text("详情 ›", fontSize = 11.sp, color = AppColor.TextTertiary)
                    }
                }
            }
        }
    }
}

/** SolarDate 的星期文案（周日=0 … 周六=6）。 */
private fun weekNameOf(date: app.wannianli.lunar.SolarDate): String =
    arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")[date.dayOfWeek % 7]
