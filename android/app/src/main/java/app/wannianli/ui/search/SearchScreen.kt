package app.wannianli.ui.search

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.R
import app.wannianli.AppContainer
import app.wannianli.data.Schedule
import app.wannianli.data.ScheduleRepository
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen

/** 搜索结果条目。 */
private sealed interface Hit {
    val title: String
    val subtitle: String
}

private data class FestivalHit(override val title: String, override val subtitle: String, val date: SolarDate) : Hit
private data class ScheduleHit(override val title: String, override val subtitle: String, val item: Schedule) : Hit
private data class DateHit(override val title: String, override val subtitle: String, val date: SolarDate) : Hit

/**
 * 全局搜索：节日 / 节气 / 日程 / 日期（yyyy-MM-dd 或 MM-dd）。
 *
 * 数据全部本地（节日表 + 农历引擎 + 本地日程），无需网络。
 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenFestival: (String, SolarDate) -> Unit,
    onOpenDate: (SolarDate) -> Unit,
    onOpenSchedule: () -> Unit,
) {
    var keyword by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val today = remember { AppContainer.today() }
    val schedules by ScheduleRepository.schedules.collectAsState()

    val hits: List<Hit> = remember(keyword, schedules) {
        val q = keyword.trim()
        if (q.isEmpty()) return@remember emptyList()
        val result = ArrayList<Hit>()

        // 1) 日程：标题/备注包含关键字
        schedules.filter { it.title.contains(q, true) || it.note.contains(q, true) }
            .take(10)
            .forEach {
                result += ScheduleHit(
                    title = it.title,
                    subtitle = "日程 · ${it.date} ${it.time.ifBlank { "全天" }}",
                    item = it,
                )
            }

        // 2) 节日 / 节气：查今年的节日表 + 24 节气
        val year = today.year
        AppContainer.festivals.festivalsOfYear(year)
            .filter { it.first.name.contains(q, true) }
            .take(6)
            .forEach { (festival, date) ->
                result += FestivalHit(
                    title = festival.name,
                    subtitle = "${date.year}-${"%02d".format(date.month)}-${"%02d".format(date.day)} · 节日",
                    date = date,
                )
            }
        LunarEngine.SOLAR_TERMS.filter { it.contains(q) }.take(4).forEach { term ->
            val k = LunarEngine.SOLAR_TERMS.indexOf(term)
            val day = LunarEngine.solarTermDay(year, k)
            if (day in 1..28) {
                val date = SolarDate(year, k / 2 + 1, day)
                result += FestivalHit(
                    title = term,
                    subtitle = "${date.month}月${date.day}日 · 节气",
                    date = date,
                )
            }
        }

        // 3) 日期：yyyy-MM-dd / MM-dd / MM月dd日
        parseDate(q, today)?.let { date ->
            val info = LunarEngine.dayOf(date)
            result.add(
                0,
                DateHit(
                    title = "${date.year}年${date.month}月${date.day}日",
                    subtitle = "${info.lunarDisplay} · ${info.ganzhi.day}日 · ${info.weekName}",
                    date = date,
                ),
            )
        }
        result
    }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .statusBarsPadding()
                .height(56.dp)
                .padding(start = 3.dp, end = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.icon_back),
                    contentDescription = "返回",
                    colorFilter = ColorFilter.tint(Color(0xFF222222)),
                    modifier = Modifier
                        .size(30.5.dp)
                        .offset(y = (-4.86).dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
                    .height(44.dp)
                    .offset(y = (-9.14).dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFFF4F4F4))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = keyword,
                    onValueChange = { keyword = it.take(20) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = 15.sp,
                        color = Color(0xFF222222),
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    decorationBox = { inner ->
                        if (keyword.isEmpty()) {
                            Text("在这里输入搜索内容", fontSize = 15.sp, color = Color(0xFF999999))
                        }
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            Spacer(Modifier.width(8.3.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.Bottom)
                    .width(58.3.dp)
                    .height(46.dp)
                    .background(Color.White)
                    .clickable { focusManager.clearFocus() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "搜索",
                    color = Color(0xFF222222),
                    fontSize = 15.sp,
                    modifier = Modifier.offset(x = 0.86.dp, y = (-10.57).dp),
                )
            }
        }

        if (keyword.isBlank()) {
            Spacer(Modifier.height(1.dp))
        } else if (hits.isEmpty()) {
            Text(
                text = "没有找到「$keyword」相关内容",
                fontSize = 13.sp,
                color = AppColor.TextSecondary,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(hits) { hit ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppDimen.CardRadius))
                            .background(AppColor.CardBg)
                            .clickable {
                                when (hit) {
                                    is FestivalHit -> onOpenFestival(hit.title, hit.date)
                                    is DateHit -> onOpenDate(hit.date)
                                    is ScheduleHit -> onOpenSchedule()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(hit.title, fontSize = 15.sp, color = AppColor.TextPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(hit.subtitle, fontSize = 11.sp, color = AppColor.TextSecondary)
                        }
                        Text("›", fontSize = 14.sp, color = AppColor.TextTertiary)
                    }
                }
            }
        }
    }
}

/** 支持 2026-12-01 / 12-01 / 12月1日 三种写法；非法返回 null。 */
private fun parseDate(text: String, today: SolarDate): SolarDate? = runCatching {
    val normalized = text.replace("月", "-").replace("日", "").replace("/", "-").replace(".", "-")
    val parts = normalized.split("-").filter { it.isNotBlank() }.map { it.toInt() }
    when {
        parts.size == 3 -> SolarDate(parts[0], parts[1], parts[2])
        parts.size == 2 -> SolarDate(today.year, parts[0], parts[1])
        else -> null
    }
}.getOrNull()
