package app.wannianli.ui.weather

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.festival.HolidayStatus
import app.wannianli.lunar.LunarEngine
import app.wannianli.weather.AirQuality
import app.wannianli.weather.DailyForecast
import app.wannianli.weather.HourlyForecast
import app.wannianli.weather.LifeIndex
import app.wannianli.weather.WeatherSnapshot
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val CARD_RADIUS = 12.dp

// =================================================================== 24 小时

/**
 * 24 小时卡：官方 `view_weather_hour.xml` + `Today24HourView`。
 *
 * - 卡片左右 10dp、白底 12dp 圆角、标题 18sp 粗体（上 12dp、左 12dp、高 25dp）；
 * - 图表高 195dp、列宽 26dp（`Today24HourView.init()`）；
 * - 温度曲线顶 50dp、底 79dp；AQI 条 129..141dp；风力条 141..158dp；时间文字 14sp；
 * - 左侧「最高/最低/空气/风力」标签列宽 36dp（`ll_temp` padding 10/2 + 14sp 文案）。
 */
@Composable
internal fun HourlyCard(snapshot: WeatherSnapshot) {
    val hours = snapshot.hourly.take(24)
    if (hours.isEmpty()) return
    val high = hours.maxOf { it.temp }
    val low = hours.minOf { it.temp }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(WP.card),
    ) {
        Text(
            text = "24小时预报",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = WP.text,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp).height(25.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 3.dp, bottom = 12.dp)
                .height(195.dp),
        ) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .width(36.dp)
                        .fillMaxHeight()
                        .padding(start = 10.dp, end = 2.dp),
                ) {
                    Text("$high°", fontSize = 14.sp, color = WP.text3, modifier = Modifier.padding(top = 24.dp))
                    Text("$low°", fontSize = 14.sp, color = WP.text3, modifier = Modifier.padding(top = 12.dp))
                    Text("空气", fontSize = 12.sp, color = WP.text3, modifier = Modifier.padding(top = 38.dp))
                    Text("风力", fontSize = 12.sp, color = WP.text3, modifier = Modifier.padding(top = 8.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    HourlyChart(
                        hours = hours,
                        high = high,
                        low = low,
                        air = snapshot.air,
                        day = snapshot.today,
                        modifier = Modifier.width(26.dp * 24 + 30.dp).height(195.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlyChart(
    hours: List<HourlyForecast>,
    high: Int,
    low: Int,
    air: AirQuality?,
    day: DailyForecast?,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val measurer = rememberTextMeasurer()
    val icons = remember(hours) {
        hours.map { h -> drawableBitmap(ctx, WeatherArt.icon(h.icon, isNightHour(h.hour, day))) }
    }
    val pointIcon = remember { drawableBitmap(ctx, R.drawable.weather_icon_point_blue1) }
    val runStarts = remember(hours) {
        val out = ArrayList<Int>()
        var last = ""
        hours.forEachIndexed { i, h ->
            val key = h.icon + isNightHour(h.hour, day)
            if (i == 0 || key != last) out += i
            last = key
        }
        out
    }
    val windRuns = remember(hours) {
        val out = ArrayList<Pair<Int, String>>()
        hours.forEachIndexed { i, h ->
            if (h.windScale.isNotBlank() && (i == 0 || h.windScale != hours[i - 1].windScale)) {
                val level = h.windScale.split('-', '~').lastOrNull()?.trim().orEmpty()
                out += i to (level + "级")
            }
        }
        out
    }
    val timeStyle = TextStyle(fontSize = 14.sp, color = WP.text)
    val smallStyle = TextStyle(fontSize = 12.sp, color = WP.text3, fontWeight = FontWeight.Bold)
    val bubbleStyle = TextStyle(fontSize = 14.sp, color = Color.White)

    Canvas(modifier) {
        val colW = 26.dp.toPx()
        val top = 50.dp.toPx()
        val bottom = 79.dp.toPx()
        val areaBottom = 129.dp.toPx()
        val span = (high - low).coerceAtLeast(1)
        fun y(t: Int) = bottom - (t - low).toFloat() / span * (bottom - top)
        val pts = hours.mapIndexed { i, h -> Offset(i * colW, y(h.temp)) }
        val ctrl = bezierControls(pts, size.height / 2f)

        // 面积渐变：官方 `color_CCF1FF -> white_30`，MIRROR
        val area = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            ctrl.forEachIndexed { i, c ->
                cubicTo(c.first.x, c.first.y, c.second.x, c.second.y, pts[i + 1].x, pts[i + 1].y)
            }
            lineTo(pts.last().x, areaBottom)
            lineTo(pts.first().x, areaBottom)
            close()
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFCCF1FF), Color(0x00FFFFFF)),
                startY = top,
                endY = 120.dp.toPx(),
                tileMode = TileMode.Mirror,
            ),
        )

        // 曲线 2dp #44CBFF
        for (i in 0 until pts.size - 1) {
            val p = Path().apply {
                moveTo(pts[i].x, pts[i].y)
                cubicTo(
                    ctrl[i].first.x, ctrl[i].first.y,
                    ctrl[i].second.x, ctrl[i].second.y,
                    pts[i + 1].x, pts[i + 1].y,
                )
            }
            drawPath(p, Color(0xFF44CBFF), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }

        // 天气图标：同 type + 同昼夜合并，居中画在连续段上（20dp，y=85..105）
        runStarts.forEachIndexed { idx, start ->
            val end = if (idx + 1 < runStarts.size) runStarts[idx + 1] - 1 else hours.lastIndex
            val cx = ((start + end) / 2f) * colW
            drawImage(
                image = icons[start],
                dstOffset = IntOffset((cx - 10.dp.toPx()).toInt(), 85.dp.toPx().toInt()),
                dstSize = IntSize(20.dp.toPx().toInt(), 20.dp.toPx().toInt()),
            )
            // 曲线上的温度点位（官方 `weather_icon_point_blue1`）
            val px = pts[start].x
            drawImage(
                image = pointIcon,
                dstOffset = IntOffset((px - 10.dp.toPx()).toInt(), (pts[start].y - 10.dp.toPx()).toInt()),
                dstSize = IntSize(20.dp.toPx().toInt(), 20.dp.toPx().toInt()),
            )
        }

        // AQI 条：颜色按等级，当前列 100%，其余 40% alpha（和风无逐小时 AQI，用当前值）
        if (air != null) {
            val color = WeatherArt.aqiColor(air.level)
            hours.forEachIndexed { i, _ ->
                if (i < hours.size - 1) {
                    val x0 = i * colW
                    val x1 = (i + 1) * colW - 2.dp.toPx()
                    drawRoundRect(
                        color = if (i == 0) color else color.copy(alpha = 0.4f),
                        topLeft = Offset(x0, areaBottom),
                        size = Size((x1 - x0).coerceAtLeast(1f), 12.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                }
            }
        }

        // 风力条：同值合并，颜色 #ECECEC
        windRuns.forEachIndexed { idx, (start, text) ->
            val end = windRuns.getOrNull(idx + 1)?.first ?: hours.size
            val x0 = start * colW
            val x1 = end * colW - 2.dp.toPx()
            drawRoundRect(
                color = Color(0xFFECECEC),
                topLeft = Offset(x0, areaBottom + 12.dp.toPx()),
                size = Size((x1 - x0).coerceAtLeast(1f), 17.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            val layout = measurer.measure(text, smallStyle)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (x0 + x1 - layout.size.width) / 2f,
                    areaBottom + 12.dp.toPx() + (17.dp.toPx() - layout.size.height) / 2f,
                ),
            )
        }

        // 隔列时间文字（14sp），基线约 185dp
        hours.forEachIndexed { i, h ->
            if (i % 2 == 0) {
                val layout = measurer.measure(h.timeLabel, timeStyle)
                drawText(textLayoutResult = layout, topLeft = Offset(i * colW, 171.dp.toPx()))
            }
        }

        // 当前小时气泡（官方 `shape_weather_hour_bg`，#44CBFF）
        val cur = hours.first()
        val bubbleText = "${cur.hour}点 ${cur.temp}°${cur.text}"
        val layout = measurer.measure(bubbleText, bubbleStyle)
        val bw = 16.dp.toPx() + layout.size.width
        val by = (pts.first().y - 29.dp.toPx()).coerceAtLeast(2.dp.toPx())
        drawRoundRect(
            color = Color(0xFF44CBFF),
            topLeft = Offset(0f, by),
            size = Size(bw, 25.dp.toPx()),
            cornerRadius = CornerRadius(12.dp.toPx()),
        )
        drawText(
            textLayoutResult = layout,
            topLeft = Offset(8.dp.toPx(), by + (25.dp.toPx() - layout.size.height) / 2f),
        )
    }
}

/** 和风 24 小时点是否夜间（官方用当天 sunrise/sunset 的小时判断）。 */
private fun isNightHour(hour: Int, day: DailyForecast?): Boolean {
    if (day == null) return hour < 6 || hour >= 18
    val rise = day.sunrise.substringBefore(':').toIntOrNull() ?: 6
    val set = day.sunset.substringBefore(':').toIntOrNull() ?: 18
    return hour < rise || hour >= set
}

/** 官方三次贝塞尔控制点（`Today24HourView.calculateControlPointCoordinate`）。 */
internal fun bezierControls(points: List<Offset>, midY: Float): List<Pair<Offset, Offset>> {
    if (points.size < 2) return emptyList()
    val ext = ArrayList<Offset>(points.size + 2)
    ext += Offset(points.first().x - (points[1].x - points.first().x), midY)
    ext += points
    ext += Offset(points.last().x, midY)
    val out = ArrayList<Pair<Offset, Offset>>(points.size - 1)
    for (i in 0 until points.size - 1) {
        val p1 = ext[i]
        val p2 = ext[i + 1]
        val p3 = ext[i + 2]
        val p4 = ext[i + 3]
        val m1 = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
        val m2 = Offset((p2.x + p3.x) / 2f, (p2.y + p3.y) / 2f)
        val m3 = Offset((p3.x + p4.x) / 2f, (p3.y + p4.y) / 2f)
        val d1 = distance(p1, p2)
        val d2 = distance(p2, p3)
        val d3 = distance(p3, p4)
        val k1 = if (d1 + d2 == 0f) 0.5f else d1 / (d1 + d2)
        val k2 = if (d3 + d2 == 0f) 0.5f else d2 / (d3 + d2)
        val t1 = Offset(m1.x + (m2.x - m1.x) * k1, m1.y + (m2.y - m1.y) * k1)
        val t2 = Offset(m2.x + (m3.x - m2.x) * k2, m2.y + (m3.y - m2.y) * k2)
        val c1 = Offset(p2.x + (t1.x - p2.x) * 0.6f, p2.y + (t1.y - p2.y) * 0.6f)
        val c2 = Offset(p3.x + (t2.x - p3.x) * 0.6f, p3.y + (t2.y - p3.y) * 0.6f)
        out += c1 to c2
    }
    return out
}

private fun distance(a: Offset, b: Offset): Float = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))

// =================================================================== 15 日

/**
 * 15 日卡：官方 `weather_temperature.xml` + `temperatureView1` + `weather_trend_view_item_up.xml`。
 *
 * - 卡片左右 10dp；标题 18sp 粗体；
 * - 列宽 `(屏宽 - 5dp) / 6`（官方 `WeatherTrendView`），一屏 6 天；
 * - 每列自上而下：日期名 14sp / 农历 12sp / 公历 13sp / 白天图标 30dp / 白天现象 14sp 粗体 /
 *   曲线区 185dp / 夜间现象 / 夜间图标 30dp / 风向 12sp / 风力 12sp。
 */
@Composable
internal fun Daily15Card(snapshot: WeatherSnapshot) {
    val daily = snapshot.daily.take(15)
    if (daily.isEmpty()) return
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val colW = (screenW - 5.dp) / 6f
    val totalW = colW * daily.size
    val canvasH = 431.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(WP.card),
    ) {
        Text(
            text = "15日预报",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = WP.text,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp).height(25.dp),
        )
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp)) {
            Box(Modifier.fillMaxWidth().height(canvasH).horizontalScroll(rememberScrollState())) {
                // 官方 `layout` 有 paddingStart/End=5dp，列宽仍按整屏 / 6 计算
                Box(
                    Modifier
                        .width(totalW + 10.dp)
                        .height(canvasH)
                        .padding(horizontal = 5.dp),
                ) {
                    Box(Modifier.width(totalW).height(canvasH)) {
                        DailyCurve(
                            daily = daily,
                            colW = colW,
                            modifier = Modifier
                                .width(totalW)
                                .height(185.dp)
                                .offset(y = 131.dp),
                        )
                        Row(Modifier.fillMaxSize()) {
                            daily.forEachIndexed { index, day ->
                                DayColumn(day = day, index = index, colW = colW)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayColumn(
    day: DailyForecast,
    index: Int,
    colW: Dp,
) {
    val info = remember(day.date) { LunarEngine.dayOf(day.date) }
    val festival = remember(day.date) { AppContainer.festivals.festivalsOf(info).firstOrNull()?.name }
    val holiday = remember(day.date) { AppContainer.festivals.holidayStatusOf(day.date) }
    val lunar = remember(info) {
        festival ?: if (info.lunar.day == 1) info.lunar.monthName else info.lunar.dayName
    }
    val label = when (index) {
        0 -> "今天"
        1 -> "明天"
        else -> info.weekName
    }
    Column(
        modifier = Modifier.width(colW).fillMaxHeight().padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 14.sp, color = WP.text)
        Spacer(Modifier.height(4.dp))
        Text(lunar, fontSize = 12.sp, color = WP.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "%02d/%02d".format(day.date.month, day.date.day),
                fontSize = 13.sp,
                color = WP.sub,
            )
            if (holiday != null) {
                Spacer(Modifier.width(2.dp))
                Text(
                    text = if (holiday == HolidayStatus.REST) "休" else "班",
                    fontSize = 11.sp,
                    color = if (holiday == HolidayStatus.REST) Color(0xFFD03D3D) else WP.faint,
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Image(
            painter = painterResource(WeatherArt.icon(day.iconDay, false)),
            contentDescription = null,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(day.textDay, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = WP.text)
        Spacer(Modifier.height(185.dp))
        Text(day.textNight, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = WP.text)
        Spacer(Modifier.height(3.dp))
        Image(
            painter = painterResource(WeatherArt.icon(day.iconNight, true)),
            contentDescription = null,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(day.windDirDay, fontSize = 12.sp, color = WP.text3)
        Text(windLevelText(day.windScaleDay), fontSize = 12.sp, color = WP.text3)
        // 和风 15 日接口无逐日 AQI，官方徽标无数据时 GONE；列高由外层固定吸收。
        Spacer(Modifier.height(3.dp))
    }
}

private fun windLevelText(scale: String): String {
    val v = scale.split('-', '~').lastOrNull()?.trim().orEmpty()
    return if (v.isBlank()) "" else "${v}级"
}

@Composable
private fun DailyCurve(
    daily: List<DailyForecast>,
    colW: Dp,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val ctx = LocalContext.current
    val bluePoint = remember { drawableBitmap(ctx, R.drawable.weather_icon_point_blue1) }
    val redPoint = remember { drawableBitmap(ctx, R.drawable.weather_icon_point_red2) }
    val numStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = WP.text3)
    Canvas(modifier) {
        val w = colW.toPx()
        val h = size.height
        val high = daily.maxOf { it.tempMax }
        val low = daily.minOf { it.tempMin }
        val unit = ((high - low).toFloat() / 4f).coerceAtLeast(1f)
        val startY = 10.dp.toPx()
        val stepY = (h - 20.dp.toPx() - 20.dp.toPx()) / 6f
        fun y(t: Int) = (startY + stepY * 5) - ((t - low) / unit) * stepY
        val highs = daily.mapIndexed { i, d -> Offset(i * w + w / 2f, y(d.tempMax)) }
        val lows = daily.mapIndexed { i, d -> Offset(i * w + w / 2f, y(d.tempMin)) }

        fun drawSeries(points: List<Offset>, color: Color) {
            val ctrl = bezierControls(points, h / 2f)
            points.forEachIndexed { i, _ ->
                if (i < points.size - 1) {
                    val p = Path().apply {
                        moveTo(points[i].x, points[i].y)
                        cubicTo(
                            ctrl[i].first.x, ctrl[i].first.y,
                            ctrl[i].second.x, ctrl[i].second.y,
                            points[i + 1].x, points[i + 1].y,
                        )
                    }
                    drawPath(p, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
        drawSeries(lows, Color(0xFFFF5454))
        drawSeries(highs, Color(0xFF44CBFF))

        daily.forEachIndexed { i, d ->
            drawImage(
                image = redPoint,
                dstOffset = IntOffset((lows[i].x - 10.dp.toPx()).toInt(), (lows[i].y - 10.dp.toPx()).toInt()),
                dstSize = IntSize(20.dp.toPx().toInt(), 20.dp.toPx().toInt()),
            )
            drawImage(
                image = bluePoint,
                dstOffset = IntOffset((highs[i].x - 10.dp.toPx()).toInt(), (highs[i].y - 10.dp.toPx()).toInt()),
                dstSize = IntSize(20.dp.toPx().toInt(), 20.dp.toPx().toInt()),
            )
            val highText = measurer.measure("${d.tempMax}°", numStyle)
            drawText(
                textLayoutResult = highText,
                topLeft = Offset(highs[i].x - highText.size.width / 2f, highs[i].y - 26.dp.toPx()),
            )
            val lowText = measurer.measure("${d.tempMin}°", numStyle)
            drawText(
                textLayoutResult = lowText,
                topLeft = Offset(lows[i].x - lowText.size.width / 2f, lows[i].y + 10.dp.toPx()),
            )
        }
    }
}

// =================================================================== 40 日

/** 40 日摘要：官方 `view_weather_40_day_trend.xml`（和风套餐最长 30 天，文案改为 30 日）。 */
@Composable
internal fun Trend40Card(snapshot: WeatherSnapshot, onRemind: () -> Unit) {
    val days = snapshot.daily30.ifEmpty { snapshot.daily }
    if (days.isEmpty()) return
    val warmUp = days.zipWithNext().count { (a, b) -> b.tempMax - a.tempMax > 0 }
    val coolDown = days.zipWithNext().count { (a, b) -> a.tempMax - b.tempMax > 0 }
    val rain = days.count { it.textDay.contains("雨") }
    val snow = days.count { it.textDay.contains("雪") }
    val tempText = when {
        warmUp == 0 && coolDown == 0 -> "温度平稳"
        warmUp >= coolDown -> "$warmUp 天升温"
        else -> "$coolDown 天降温"
    }
    val rainText = when {
        rain + snow == 0 -> "无雨雪"
        snow > rain -> "$snow 天有雪"
        else -> "$rain 天有雨"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(WP.card)
            .padding(bottom = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "未来${days.size}日天气",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = WP.text,
            )
            Spacer(Modifier.weight(1f))
            Text("查看详情", fontSize = 14.sp, color = WP.faint)
            Image(
                painter = painterResource(R.drawable.icon_home_card_more_gray),
                contentDescription = null,
                modifier = Modifier.size(13.dp),
            )
        }
        Spacer(Modifier.height(29.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            TrendPanel(
                title = "温度趋势",
                value = tempText,
                icon = R.drawable.weather_img_tem,
                background = Color(0xFFFDF7EC),
                edge = R.drawable.weather_trend_temp_edge,
                edgeAtEnd = true,
                modifier = Modifier.weight(1f).padding(end = 5.dp),
            )
            TrendPanel(
                title = "降水趋势",
                value = rainText,
                icon = R.drawable.weather_img_umb,
                background = Color(0xFFE8F2FF),
                edge = R.drawable.weather_trend_rain_edge,
                edgeAtEnd = false,
                modifier = Modifier.weight(1f).padding(start = 5.dp),
            )
        }
        Spacer(Modifier.height(15.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(49.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFE0433A))
                .clickable(onClick = onRemind),
            contentAlignment = Alignment.Center,
        ) {
            Text("开启提醒", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TrendPanel(
    title: String,
    value: String,
    @DrawableRes icon: Int,
    background: Color,
    @DrawableRes edge: Int,
    edgeAtEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(90.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(background),
    ) {
        Image(
            painter = painterResource(edge),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .align(if (edgeAtEnd) Alignment.CenterEnd else Alignment.CenterStart)
                .width(16.dp)
                .fillMaxHeight(),
        )
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(60.dp),
        )
        Column(Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 37.dp, end = 20.dp)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF777777))
            Spacer(Modifier.height(3.dp))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222222))
        }
    }
}

// =================================================================== 高级功能

/** 高级功能：官方 `view_weather_typhoon.xml`（台风灾害预警 / 天气周报）。 */
@Composable
internal fun SeniorCard(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(WP.card)
            .padding(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("高级功能", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = WP.text)
            Spacer(Modifier.weight(1f))
            Image(
                painter = painterResource(R.drawable.weather_typhoon_vip_icon),
                contentDescription = null,
                modifier = Modifier.size(36.dp, 16.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text("会员专享", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBA772D))
        }
        Spacer(Modifier.height(15.dp))
        Row(Modifier.fillMaxWidth()) {
            SeniorItem(
                title = "台风灾害预警",
                subtitle = "实时追踪台风动态",
                icon = R.drawable.home_img_tyhphoon,
                modifier = Modifier.weight(1f).padding(end = 5.dp),
                onClick = onClick,
            )
            SeniorItem(
                title = "天气周报",
                subtitle = "及时了解一周天气",
                icon = R.drawable.home_img_weekly_weather,
                modifier = Modifier.weight(1f).padding(start = 5.dp),
                onClick = onClick,
            )
        }
    }
}

@Composable
private fun SeniorItem(
    title: String,
    subtitle: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier.clickable(onClick = onClick)) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(109.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = WP.text)
        Text(subtitle, fontSize = 14.sp, color = WP.faint)
    }
}

// =================================================================== 生活服务

/** 生活服务宫格：官方 `view_weather_zhishu_new.xml` + `view_weather_zhishu_item.xml`，4 列。 */
@Composable
internal fun IndexGridCard(indices: List<LifeIndex>, onPick: (LifeTipDialog) -> Unit) {
    if (indices.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(WP.card)
            .padding(bottom = 3.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("生活服务", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = WP.text)
            Spacer(Modifier.weight(1f))
            Text("更多指数", fontSize = 14.sp, color = WP.faint)
            Image(
                painter = painterResource(R.drawable.icon_home_card_more_gray),
                contentDescription = null,
                modifier = Modifier.size(13.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        indices.take(16).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                row.forEach { item ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(95.dp)
                            .clickable {
                                onPick(LifeTipDialog(item.shortName + "指数", item.category, item.text))
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(9.dp))
                        Image(
                            painter = painterResource(WeatherArt.indexIcon(item.type)),
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            item.category,
                            fontSize = 14.sp,
                            color = WP.text4,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            indexShortName(item),
                            fontSize = 12.sp,
                            color = WP.faint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// =================================================================== 日出日落

/** 日出日落·月相：官方 `view_weather_sun_moon.xml` + `CalendarSunView/CalendarMoonView`。 */
@Composable
internal fun SunMoonCard(snapshot: WeatherSnapshot) {
    val day = snapshot.today ?: return
    val moonName = day.moonPhase.ifBlank { "--" }
    val duration = dayLength(day.sunrise, day.sunset)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(WP.card),
    ) {
        Text(
            "日出日落·月相",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = WP.text,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp).height(25.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 15.dp),
        ) {
            AstroCell("日出", day.sunrise, R.drawable.home_icon_richu, Modifier.weight(1f))
            AstroCell("日落", day.sunset, R.drawable.home_icon_riluo, Modifier.weight(1f))
            AstroCell("昼长", duration, R.drawable.home_icon_zouchang, Modifier.weight(1f))
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 25.dp),
        ) {
            AstroCell("月出", day.moonrise, R.drawable.home_icon_yuechu, Modifier.weight(1f))
            AstroCell("月落", day.moonset, R.drawable.home_icon_yueluo, Modifier.weight(1f))
            AstroCell("月相", moonName, R.drawable.home_icon_yuexiang, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            SunArc(
                sunrise = day.sunrise,
                sunset = day.sunset,
                moon = false,
                modifier = Modifier.weight(1f).height(125.dp),
            )
            SunArc(
                sunrise = day.moonrise,
                sunset = day.moonset,
                moon = true,
                modifier = Modifier.weight(1f).height(125.dp),
            )
        }
    }
}

@Composable
private fun AstroCell(label: String, value: String, @DrawableRes icon: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(29.dp),
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(label, fontSize = 12.sp, color = WP.sub)
            Text(
                value.ifBlank { "--:--" },
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = WP.text4,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SunArc(sunrise: String, sunset: String, moon: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(moon) {
        drawableBitmap(ctx, if (moon) R.drawable.home_icon_moon_calendar else R.drawable.home_icon_riluo_img)
    }
    val labelStyle = TextStyle(fontSize = 12.sp, color = Color(0xFF666666))
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val angle = 100
        val r = w * 0.43f
        val sinV = sin(Math.toRadians(angle / 2.0)).toFloat() * r
        val cosV = cos(Math.toRadians(angle / 2.0)).toFloat() * r
        val startX = 8.dp.toPx()
        val startY = 12.dp.toPx() + 20.dp.toPx()
        val oy = h - startY + cosV
        val ox = w / 2f
        drawLine(
            color = Color(0x50E7E7E7),
            start = Offset(startX, oy - cosV),
            end = Offset(w - startX, oy - cosV),
            strokeWidth = 1.dp.toPx(),
        )
        val rect = Rect(ox - r, oy - r, ox + r, oy + r)
        drawArc(
            color = if (moon) Color(0xFF28165F) else Color(0xFFE9B83C),
            startAngle = ((180 - angle) / 2f) - 180f,
            sweepAngle = angle.toFloat(),
            useCenter = false,
            topLeft = rect.topLeft,
            size = rect.size,
            style = Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), 1f),
            ),
        )
        val now = Calendar.getInstance()
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val rise = parseMinutes(sunrise)
        val set = parseMinutes(sunset)
        if (rise != null && set != null && set > rise) {
            val fraction = ((nowMin - rise).toFloat() / (set - rise)).coerceIn(0f, 1f)
            if (fraction > 0f) {
                val startAngle = ((180 - angle) / 2f) + 180f
                val sweep = angle * fraction
                val endRad = Math.toRadians((startAngle + sweep).toDouble())
                val fill = Path().apply {
                    moveTo(startX, oy - cosV)
                    arcTo(rect, startAngle, sweep, false)
                    lineTo(ox + r * cos(endRad).toFloat(), oy - cosV)
                    close()
                }
                drawPath(fill, if (moon) Color(0xFFF8F6FF) else Color(0xFFFFFAEE))
            }
            if (nowMin in rise..set) {
                val a = ((180 - ((180 - angle) / 2f)) - angle * fraction)
                val px = ox + r * cos(Math.toRadians(a.toDouble())).toFloat()
                val py = oy + r * sin(Math.toRadians(a.toDouble())).toFloat()
                val sizeDp = 20.dp.toPx()
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset((px - sizeDp / 2).toInt(), (py - sizeDp / 2).toInt()),
                    dstSize = IntSize(sizeDp.toInt(), sizeDp.toInt()),
                )
            }
        }
        val leftText = if (moon) "月出 $sunrise" else "日出 $sunrise"
        val rightText = if (moon) "月落 $sunset" else "日落 $sunset"
        val left = measurer.measure(leftText, labelStyle)
        val right = measurer.measure(rightText, labelStyle)
        drawText(left, topLeft = Offset(startX, h - left.size.height - 2.dp.toPx()))
        drawText(right, topLeft = Offset(w - startX - right.size.width, h - right.size.height - 2.dp.toPx()))
    }
}

private fun parseMinutes(t: String): Int? {
    val p = t.split(":")
    if (p.size != 2) return null
    val h = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    return h * 60 + m
}

private fun dayLength(sunrise: String, sunset: String): String {
    val a = parseMinutes(sunrise) ?: return "--"
    val b = parseMinutes(sunset) ?: return "--"
    val d = (b - a).coerceAtLeast(0)
    return "${d / 60}时${d % 60}分"
}

// =================================================================== 页脚

/** 页脚：官方 `weather_source_view.xml`（12sp #D4D4D4 居中，paddingTop 15dp，minHeight 57dp）。 */
@Composable
internal fun SourceFooter() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(57.dp)
            .padding(top = 15.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            "天气信息来自和风天气",
            fontSize = 12.sp,
            color = Color(0xFFD4D4D4),
            textAlign = TextAlign.Center,
        )
    }
}

// =================================================================== 工具

/** 把 drawable 转成 ImageBitmap（Canvas 里画官方 PNG 图标）。 */
internal fun drawableBitmap(ctx: Context, @DrawableRes id: Int): ImageBitmap =
    ContextCompat.getDrawable(ctx, id)!!.toBitmap().asImageBitmap()
