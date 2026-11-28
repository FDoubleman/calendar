package app.wannianli.ui.day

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.CalligraphyFont
import app.wannianli.ui.calligraphy
import app.wannianli.ui.common.shareText
import app.wannianli.ui.common.toShareText
import app.wannianli.ui.theme.AppColor
import app.wannianli.weather.WeatherIcon
import app.wannianli.weather.WeatherSnapshot

/**
 * 日历里点某天进入的「今日一览」。
 *
 * 官方 `header_today_list.xml` / `include_today_*` 的结构：插图头图 → 农历宜忌卡 →
 * 今日天气 → 今日美好。完整黄历仍由黄历 Tab / 「查看完整黄历」承担。
 */
@Composable
fun DayOverviewScreen(
    date: SolarDate,
    weather: WeatherSnapshot?,
    onBack: () -> Unit,
    onOpenAlmanac: () -> Unit,
    onOpenWellness: () -> Unit,
) {
    val context = LocalContext.current
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    val today = remember { AppContainer.today() }
    val isToday = date == today

    Column(Modifier.fillMaxSize().background(Color(0xFFF4F5F7))) {
        // 顶部红条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColor.Primary)
                .statusBarsPadding()
                .height(46.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "←",
                color = Color.White,
                fontSize = 26.sp,
                modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 4.dp),
            )
            Spacer(Modifier.weight(1f))
            Text("今日一览", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(
                "分享",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier.clickable {
                    context.shareText(detail.toShareText(), "今日一览")
                },
            )
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            Hero(
                date = date,
                lunar = detail.day.lunarDisplay,
                day = detail.day.date.day.toString(),
            )
            DateCard(detail, Modifier.padding(horizontal = 12.dp).padding(top = 12.dp))
            WeatherCard(weather, Modifier.padding(horizontal = 12.dp).padding(top = 12.dp))
            TodayBeauty(detail, onOpenWellness, Modifier.padding(horizontal = 12.dp).padding(top = 12.dp))
            Text(
                text = "查看完整黄历 ›",
                color = AppColor.Accent,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
                    .clickable(onClick = onOpenAlmanac),
            )
            Spacer(Modifier.height(76.dp))
        }

        // 底部固定「分享今日」
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFF4F5F7))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(AppColor.Primary)
                    .clickable { context.shareText(detail.toShareText(), "今日一览") },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("分享今日", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Hero(date: SolarDate, lunar: String, day: String) {
    Box(Modifier.fillMaxWidth().height(214.dp)) {
        Image(
            painter = painterResource(R.drawable.day_hero_pavilion),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        // 左侧压暗，保证白字可读
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0x66000000), Color(0x22000000), Color(0x00000000)),
                    ),
                ),
        )
        Column(Modifier.padding(start = 18.dp, top = 18.dp)) {
            Text("今日一览", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x33FFFFFF))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    "${date.year}年${date.month}月${date.day}日 ${weekName(date)}",
                    color = Color.White,
                    fontSize = 12.sp,
                )
            }
        }

        // 桌面日历插画（用 Compose 画的同构小图）
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 20.dp, end = 16.dp)
                .rotate(7f)
                .size(width = 112.dp, height = 124.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFDF8F0))
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp)),
        ) {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(Color(0xFFCB4A3E)),
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp)) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFFE9C89A)))
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFFE9C89A)))
                    }
                }
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(day, fontSize = 26.sp, color = Color(0xFF3A2A1E), fontWeight = FontWeight.Medium)
                    Text(lunar, fontSize = 10.sp, color = Color(0xFF9A7A5A))
                }
            }
        }
    }
}

@Composable
private fun DateCard(detail: AlmanacDetail, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = calligraphy(detail.day.lunarDisplay),
            fontSize = 35.sp,
            color = Color(0xFFC7442F),
            fontFamily = CalligraphyFont,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${detail.day.ganzhi.year}年 ${detail.day.ganzhi.month}月 ${detail.day.ganzhi.day}日【属${detail.day.zodiac}】",
            fontSize = 13.sp,
            color = Color(0xFF222222),
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            Badge("宜", Color(0xFF3E9B56), Color(0xFFEAF6EC))
            Spacer(Modifier.width(8.dp))
            Text(
                text = detail.yi.take(9).joinToString("  "),
                fontSize = 13.sp,
                color = Color(0xFF222222),
                lineHeight = 22.sp,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            Badge("忌", Color(0xFFC94A3F), Color(0xFFFBEDEB))
            Spacer(Modifier.width(8.dp))
            Text(
                text = detail.ji.take(6).joinToString("  "),
                fontSize = 13.sp,
                color = Color(0xFF222222),
                lineHeight = 22.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Badge(text: String, color: Color, bg: Color) {
    Box(
        Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 12.sp, color = color) }
}

@Composable
private fun WeatherCard(weather: WeatherSnapshot?, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFF8FBFE), Color(0xFFF1F6FC)),
                ),
            )
            .padding(16.dp),
    ) {
        Text("今日天气", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Color(0xFF222222))
        Spacer(Modifier.height(10.dp))
        if (weather == null) {
            Text("天气加载中…", fontSize = 13.sp, color = Color(0xFF8A8A8A))
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) { Text("📍 ${weather.city.name}", fontSize = 12.sp, color = Color(0xFF555555)) }
            Spacer(Modifier.weight(1f))
            Text(WeatherIcon.emoji(weather.now.icon), fontSize = 40.sp)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${weather.now.temp}°", fontSize = 46.sp, color = Color(0xFF2D7FF9), fontWeight = FontWeight.Light)
            Text(
                "/${weather.today?.tempMin ?: weather.now.temp}°C",
                fontSize = 16.sp,
                color = Color(0xFF2D7FF9),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(weather.now.text, fontSize = 15.sp, color = Color(0xFF222222))
            Spacer(Modifier.width(8.dp))
            val air = weather.air
            if (air != null) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF4CAF50))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(air.category, fontSize = 10.sp, color = Color.White)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "${weather.now.windDir} ${weather.now.windScale}级  |  湿度${weather.now.humidity}%  |  紫外线${uvText(weather)}",
            fontSize = 12.sp,
            color = Color(0xFF777777),
        )
        if (weather.indices.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                weather.indices.take(4).forEach { index ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(indexEmoji(index.type), fontSize = 22.sp)
                        Text(index.category, fontSize = 11.sp, color = Color(0xFF333333))
                        Text(index.shortName, fontSize = 10.sp, color = Color(0xFF999999))
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayBeauty(detail: AlmanacDetail, onOpenWellness: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .clickable(onClick = onOpenWellness)
            .padding(16.dp),
    ) {
        Text("今日美好", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Color(0xFF222222))
        Spacer(Modifier.height(8.dp))
        Text(
            text = "今日${detail.day.weekName}，${detail.jianChuDay}。宜${detail.yi.take(2).joinToString("、")}；忌${detail.ji.take(2).joinToString("、")}。",
            fontSize = 13.sp,
            color = Color(0xFF555555),
            lineHeight = 22.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text("时历养生 ›", fontSize = 12.sp, color = Color(0xFFC7442F))
    }
}

private fun weekName(date: SolarDate): String = date.dayOfWeek.let {
    when (it) {
        1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
    }
}

private fun uvText(weather: WeatherSnapshot): String =
    weather.indices.firstOrNull { it.name.contains("紫外") }?.category ?: "—"

private fun indexEmoji(type: Int): String = when (type) {
    1 -> "👕"; 2 -> "☔"; 3 -> "👟"; 5 -> "🎣"; 6 -> "🧴"; 8 -> "🚗"; else -> "🌿"
}
