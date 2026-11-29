package app.wannianli.ui.weather

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.festival.HolidayStatus
import app.wannianli.lunar.LunarEngine
import app.wannianli.ui.theme.AppColor
import app.wannianli.weather.DailyForecast
import app.wannianli.weather.LifeIndexItem
import app.wannianli.weather.TrendDays
import app.wannianli.weather.WeatherSnapshot
import app.wannianli.weather.todaySolarDate
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val CARD_RADIUS = 12.dp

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
 * 15 日卡：官方 `weather_temperature.xml` + `weather_trend_view_item_up.xml` + `TemperatureView4Detail`。
 *
 * 结构和数值全部来自反编译资源（本机 3.5x：1dp = 3.5px）：
 * - 卡片白底 12dp 圆角，左右/上边距 10dp；标题「15日预报」18sp 粗体、高 25dp、左 12dp、上 12dp；
 * - 列表高 = 每列内容高（有 AQI 时 430.57dp / 无 AQI 408.57dp），左右 padding 5dp；
 * - 列宽 `(屏宽px - dip2px(5)) / 6`（`WeatherTrendView.a()`），一屏 6 天，横向滚动；
 * - 列内自上而下：星期 15sp / 农历 12sp / 日期 13sp + 假·班 11sp / 白天图标 30dp / 白天现象 14sp 粗体 /
 *   185dp 空白（温度曲线区）/ 夜间现象 / 夜间图标 / 风向 12sp / 风力 12sp / AQI 徽标 32x17dp；
 * - 温度曲线：`TemperatureView4Detail` 的 165dp 画布（有 AQI 时上边距 155dp，否则 128dp），
 *   7 条水平格线、三次贝塞尔控制点（`calculateControlPointCoordinate`，控制点取整）。
 */
@Composable
internal fun Daily15Card(snapshot: WeatherSnapshot, onOpenDay: (DailyForecast) -> Unit = {}) {
    val today = remember { todaySolarDate() }
    val days = remember(snapshot) {
        TrendDays.build(listOfNotNull(snapshot.yesterday) + snapshot.daily, today)
    }
    if (days.isEmpty()) return
    val todayIndex = remember(days) { TrendDays.todayIndex(days, today) }
    val hasAqi = days.any { it.aqi >= 0 }
    val density = LocalDensity.current
    // 列高必须按「每个元素各自四舍五入后的 px」累加：原版 LinearLayout 的子 View 高度是逐个取整的，
    // 若用 dp 总和（430.59dp）一次性换算会少 2px，最后一行 AQI 徽标会被裁掉底部。
    val itemHpx = with(density) { trendItemHeightPx(hasAqi) }
    val itemH = with(density) { itemHpx.toDp() }
    val curveTop = if (hasAqi) 155.dp else 128.dp

    val screenWpx = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val pad5px = with(density) { 5.dp.roundToPx() }
    // 官方：this.f23095s = (i0.f5850v - dip2px(5)) / 6，整数 px
    val colWpx = (screenWpx - pad5px) / 6
    val colW = with(density) { colWpx.toDp() }
    val totalW = colW * days.size
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(WP.card),
    ) {
        Spacer(Modifier.height(12.dp))
        AndroidTextView(
            text = "15日预报",
            sizeSp = 18f,
            color = WP.text,
            bold = true,
            includeFontPadding = false,
            gravity = Gravity.CENTER_VERTICAL,
            heightDp = 25.dp,
            modifier = Modifier.padding(start = 12.dp),
        )
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(itemH)) {
            Box(Modifier.fillMaxWidth().height(itemH).horizontalScroll(scroll)) {
                // 官方 `layout` 的 paddingStart/End = 5dp，列宽仍按整屏 / 6 计算
                Box(Modifier.width(totalW + 10.dp).height(itemH).padding(horizontal = 5.dp)) {
                    Box(Modifier.width(totalW).height(itemH)) {
                        TrendColumnsCanvas(
                            days = days,
                            todayIndex = todayIndex,
                            hasAqi = hasAqi,
                            itemH = itemH,
                            colWpx = colWpx.toFloat(),
                            viewportWidthPx = screenWpx.toFloat(),
                            scroll = scroll,
                            onOpenDay = onOpenDay,
                        )
                        // 原版 RelativeLayout 里 linearLayout1（列）先加、temperatureView1（曲线）后加，
                        // 曲线画在列之上；这里必须放在 Row 之后，否则「今天」列的渐变背景会盖住折线。
                        TrendCurve(
                            days = days,
                            todayIndex = todayIndex,
                            colWpx = colWpx.toFloat(),
                            scroll = scroll,
                            viewportWidthPx = screenWpx.toFloat(),
                            modifier = Modifier
                                .offset(y = curveTop)
                                .width(totalW)
                                .height(165.dp),
                        )
                    }
                }
            }
            TrendEdgeFade(start = true)
            TrendEdgeFade(start = false)
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** 一列的竖向尺寸（由原版 `weather_trend_view_item_up.xml` 的 3.5x 实测 px 换算）。 */
private val T_LABEL_H = 20.29.dp // text_1 71px
private val T_SUB_H = 16.29.dp // festival_txt 57px
private val T_DATE_H = 17.71.dp // text_2 行 62px
private val T_TEXT_H = 18.86.dp // text_3 / text_4 66px
private val T_WIND_H = 16.29.dp // tv_fengxiang / tv_fengli 57px
private val T_BADGE_H = 17.dp // tv_text 17dp

/** 有无 AQI 徽标时的列高（px 逐个累加，见 [Daily15Card] 注释）。 */
private fun Density.trendItemHeightPx(hasAqi: Boolean): Int {
    var h = 10.dp.roundToPx() + T_LABEL_H.roundToPx() + 4.dp.roundToPx() + T_SUB_H.roundToPx()
    h += 6.dp.roundToPx() + T_DATE_H.roundToPx() + 8.dp.roundToPx() + 30.dp.roundToPx()
    h += 3.dp.roundToPx() + T_TEXT_H.roundToPx() + 185.dp.roundToPx() + T_TEXT_H.roundToPx()
    h += 4.dp.roundToPx() + 30.dp.roundToPx() + 4.dp.roundToPx() + T_WIND_H.roundToPx()
    h += T_WIND_H.roundToPx()
    if (hasAqi) h += 5.dp.roundToPx() + T_BADGE_H.roundToPx()
    return h
}

// 说明：所有 Text 都必须把 fontSize/fontWeight/color 并进 style，否则
// `Text(fontSize=…)` 参数会丢掉 style 里的 platformStyle，文字在固定行盒里下移。
/** 原版 `bg_rd_14_gradent`：`#EAF9FF → #F4FCFF → white`，圆角 6dp（深色模式给同色系深色底）。 */
private fun trendTodayGradient(): Brush = if (AppColor.isDark) {
    Brush.verticalGradient(
        0f to Color(0xFF16232B),
        0.5f to Color(0xFF1B262D),
        1f to Color(0xFF1E1E1E),
    )
} else {
    Brush.verticalGradient(
        0f to Color(0xFFEAF9FF),
        0.5f to Color(0xFFF4FCFF),
        1f to Color.White,
    )
}

/** 曲线温度文案颜色（原版 #333 / #999；深色模式换成可读的浅灰）。 */
private fun trendCurveTextColor(pre: Boolean): Color = when {
    AppColor.isDark && pre -> Color(0xFF7A7A7A)
    AppColor.isDark -> Color(0xFFBDBDBD)
    pre -> Color(0xFF999999)
    else -> Color(0xFF333333)
}

private data class TrendColumnUi(
    val pre: Boolean,
    val label: TextLayoutResult,
    val lunar: TextLayoutResult,
    val date: TextLayoutResult,
    val badge: TextLayoutResult?,
    val badgeColor: Color,
    val dayWeather: TextLayoutResult,
    val nightWeather: TextLayoutResult,
    val windDir: TextLayoutResult,
    val windLevel: TextLayoutResult,
    val aqi: TextLayoutResult?,
    val aqiLevel: Int,
)

/**
 * 15 日卡的整列绘制（单 Canvas）。
 *
 * 原实现每列 3 个 AndroidView × 15 列 = 45 个原生 View，且外部 Column 每帧都会把
 * 所有离屏列录制进 draw 命令。这里把列背景/文字/图标/AQI 全部画在单个 Canvas 里，
 * 并只绘制横向可视范围的列；曲线仍由上层 [TrendCurve] 叠加。
 */
@Composable
private fun TrendColumnsCanvas(
    days: List<DailyForecast>,
    todayIndex: Int,
    hasAqi: Boolean,
    itemH: Dp,
    colWpx: Float,
    viewportWidthPx: Float,
    scroll: androidx.compose.foundation.ScrollState,
    onOpenDay: (DailyForecast) -> Unit,
) {
    val ctx = LocalContext.current
    val measurer = rememberTextMeasurer()
    val iconSizePx = with(LocalDensity.current) { 30.dp.roundToPx() }

    val dayIcons = remember(days) {
        days.map { drawableBitmap(ctx, WeatherArt.icon(it.iconDay, false)) }
    }
    val nightIcons = remember(days) {
        days.map { drawableBitmap(ctx, WeatherArt.icon(it.iconNight, true)) }
    }

    val items = remember(days, todayIndex, hasAqi, AppColor.isDark) {
        val labelStyle = TextStyle(
            fontSize = 15.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
        val lunarStyle = TextStyle(
            fontSize = 12.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
        val dateStyle = TextStyle(
            fontSize = 13.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
        val badgeStyle = TextStyle(
            fontSize = 11.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
        val weatherStyle = TextStyle(
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
        val windStyle = TextStyle(
            fontSize = 12.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
        val aqiStyle = TextStyle(
            fontSize = 10.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
        days.mapIndexed { index, day ->
            val info = LunarEngine.dayOf(day.date)
            val festival = AppContainer.festivals.festivalsOf(info).firstOrNull()?.name
            val holiday = AppContainer.festivals.holidayStatusOf(day.date)
            val lunarText = festival
                ?: if (info.lunar.day == 1) info.lunar.monthName else info.lunar.dayName
            val label = when (index) {
                todayIndex -> "今天"
                todayIndex - 1 -> "昨天"
                else -> info.weekName
            }
            val pre = todayIndex >= 0 && index < todayIndex
            val badgeText = when (holiday) {
                HolidayStatus.REST -> "假"
                HolidayStatus.WORK -> "班"
                else -> null
            }
            TrendColumnUi(
                pre = pre,
                label = measurer.measure(AnnotatedString(label), labelStyle),
                lunar = measurer.measure(AnnotatedString(lunarText), lunarStyle),
                date = measurer.measure(
                    AnnotatedString("%02d/%02d".format(day.date.month, day.date.day)),
                    dateStyle,
                ),
                badge = badgeText?.let { measurer.measure(AnnotatedString(it), badgeStyle) },
                badgeColor = if (holiday == HolidayStatus.REST) Color(0xFFFF7E00) else Color(0xFFFCD300),
                dayWeather = measurer.measure(AnnotatedString(truncateWeather(day.textDay)), weatherStyle),
                nightWeather = measurer.measure(AnnotatedString(truncateWeather(day.textNight)), weatherStyle),
                windDir = measurer.measure(AnnotatedString(windDirText(day.windDirDay)), windStyle),
                windLevel = measurer.measure(AnnotatedString(windLevelText(day.windScaleDay)), windStyle),
                aqi = if (hasAqi && day.aqi >= 0) {
                    measurer.measure(AnnotatedString(day.aqiLabel), aqiStyle)
                } else {
                    null
                },
                aqiLevel = day.aqiLevel,
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(days, colWpx) {
                detectTapGestures { offset ->
                    val index = (offset.x / colWpx).toInt().coerceIn(0, days.lastIndex)
                    onOpenDay(days[index])
                }
            },
    ) {
        val colW = colWpx
        val labelH = T_LABEL_H.toPx()
        val subH = T_SUB_H.toPx()
        val dateH = T_DATE_H.toPx()
        val textH = T_TEXT_H.toPx()
        val windH = T_WIND_H.toPx()
        val badgeH = T_BADGE_H.toPx()
        val gap10 = 10.dp.toPx()
        val gap4 = 4.dp.toPx()
        val gap6 = 6.dp.toPx()
        val gap8 = 8.dp.toPx()
        val gap3 = 3.dp.toPx()
        val gap5 = 5.dp.toPx()
        val icon30 = 30.dp.toPx()

        val scrollPx = scroll.value.toFloat()
        val first = (scrollPx / colW).toInt().coerceIn(0, days.lastIndex)
        val last = ((scrollPx + viewportWidthPx) / colW).toInt().coerceIn(0, days.lastIndex)

        if (todayIndex in first..last) {
            drawRoundRect(
                brush = trendTodayGradient(),
                topLeft = Offset(todayIndex * colW, 0f),
                size = Size(colW, size.height),
                cornerRadius = CornerRadius(6.dp.toPx()),
            )
        }

        for (i in first..last) {
            val item = items[i]
            val x = i * colW
            val pre = item.pre
            val mainColor = if (pre) Color(0xFF999999) else WP.text
            val subColor = if (pre) Color(0xFF999999) else WP.sub
            val windColor = if (pre) Color(0xFF999999) else WP.text3

            fun centered(layout: TextLayoutResult, color: Color, top: Float, boxH: Float) {
                drawText(
                    textLayoutResult = layout,
                    color = color,
                    topLeft = Offset(
                        x + (colW - layout.size.width) / 2f,
                        top + (boxH - layout.size.height) / 2f,
                    ),
                )
            }

            var y = gap10
            centered(item.label, mainColor, y, labelH)
            y += labelH + gap4
            centered(item.lunar, subColor, y, subH)
            y += subH + gap6

            // 日期行：日期居中，假/班紧贴其右侧
            val dateW = item.date.size.width
            val badgeW = item.badge?.size?.width ?: 0
            val dateX = x + (colW - dateW) / 2f
            val dateY = y + (dateH - item.date.size.height) / 2f
            drawText(item.date, subColor, topLeft = Offset(dateX, dateY))
            item.badge?.let { b ->
                drawText(
                    b,
                    item.badgeColor,
                    topLeft = Offset(
                        x + (colW - dateW - badgeW) / 2f + dateW,
                        y + (dateH - b.size.height) / 2f + 1.dp.toPx(),
                    ),
                )
            }
            y += dateH + gap8

            val iconX = x + (colW - icon30) / 2f
            drawImage(
                image = dayIcons[i],
                dstOffset = IntOffset(iconX.toInt(), y.toInt()),
                dstSize = IntSize(iconSizePx, iconSizePx),
                alpha = if (pre) 0.6f else 1f,
            )
            y += icon30 + gap3
            centered(item.dayWeather, mainColor, y, textH)
            y += textH + 185.dp.toPx()
            centered(item.nightWeather, mainColor, y, textH)
            y += textH + gap4
            drawImage(
                image = nightIcons[i],
                dstOffset = IntOffset(iconX.toInt(), y.toInt()),
                dstSize = IntSize(iconSizePx, iconSizePx),
                alpha = if (pre) 0.6f else 1f,
            )
            y += icon30 + gap4
            centered(item.windDir, windColor, y, windH)
            y += windH
            centered(item.windLevel, windColor, y, windH)
            y += windH

            item.aqi?.let { aqi ->
                y += gap5
                val badgeWpx = 32.dp.toPx()
                val bx = x + (colW - badgeWpx) / 2f
                drawRoundRect(
                    color = aqiColor(item.aqiLevel),
                    topLeft = Offset(bx, y),
                    size = Size(badgeWpx, badgeH),
                    cornerRadius = CornerRadius(5.dp.toPx()),
                )
                drawText(
                    aqi,
                    Color.White,
                    topLeft = Offset(
                        bx + (badgeWpx - aqi.size.width) / 2f,
                        y + (badgeH - aqi.size.height) / 2f,
                    ),
                )
            }
        }
    }
}

@Composable
private fun TrendColumn(
    day: DailyForecast,
    index: Int,
    todayIndex: Int,
    hasAqi: Boolean,
    itemH: Dp,
    colW: Dp,
    onClick: () -> Unit,
) {
    val info = remember(day.date) { LunarEngine.dayOf(day.date) }
    val festival = remember(day.date) { AppContainer.festivals.festivalsOf(info).firstOrNull()?.name }
    val holiday = remember(day.date) { AppContainer.festivals.holidayStatusOf(day.date) }
    val lunar = remember(info, festival) {
        festival ?: if (info.lunar.day == 1) info.lunar.monthName else info.lunar.dayName
    }
    // 原版 i10 = 今天下标 - 1；下标小于今天的列整体灰化、图标 alpha 0.6
    val pre = todayIndex >= 0 && index < todayIndex
    val label = when (index) {
        todayIndex -> "今天"
        todayIndex - 1 -> "昨天"
        else -> info.weekName
    }
    val mainColor = if (pre) Color(0xFF999999) else WP.text
    val subColor = if (pre) Color(0xFF999999) else WP.sub
    val windColor = if (pre) Color(0xFF999999) else WP.text3
    val dateText = "%02d/%02d".format(day.date.month, day.date.day)

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val dateStyle = remember(subColor) {
        TextStyle(
            fontSize = 13.sp,
            color = subColor,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
    }
    val dateWidthPx = remember(day.date, subColor) { measurer.measure(AnnotatedString(dateText), dateStyle).size.width }
    val badgeText = when (holiday) {
        HolidayStatus.REST -> "假"
        HolidayStatus.WORK -> "班"
        else -> null
    }
    val badgeWidthPx = remember(badgeText) {
        if (badgeText == null) 0 else measurer.measure(AnnotatedString(badgeText), TextStyle(fontSize = 11.sp)).size.width
    }
    // 日期文案居中，徽标紧贴其右侧（RelativeLayout: text_2 centerHorizontal + tv_banjia toRightOf）
    val badgeOffsetX = with(density) { ((dateWidthPx + badgeWidthPx) / 2f).toDp() }
    val todayGradient = trendTodayGradient()

    Column(
        modifier = Modifier
            .width(colW)
            .height(itemH)
            .then(
                if (index == todayIndex) {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(todayGradient)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        TrendText(label, 15.sp, mainColor, T_LABEL_H)
        Spacer(Modifier.height(4.dp))
        TrendText(lunar, 12.sp, subColor, T_SUB_H)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(T_DATE_H)) {
            Text(dateText, style = dateStyle, modifier = Modifier.align(Alignment.Center))
            if (badgeText != null) {
                BaselineText(
                    text = badgeText,
                    style = TextStyle(
                        fontSize = 11.sp,
                        color = if (holiday == HolidayStatus.REST) Color(0xFFFF7E00) else Color(0xFFFCD300),
                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                    ),
                    includeFontPadding = true,
                    modifier = Modifier.align(Alignment.Center).offset(x = badgeOffsetX, y = 1.dp),
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Image(
            painter = painterResource(WeatherArt.icon(day.iconDay, false)),
            contentDescription = null,
            modifier = Modifier.size(30.dp).alpha(if (pre) 0.6f else 1f),
        )
        Spacer(Modifier.height(3.dp))
        // 原版 text_3/text_4 是 TextView + bold；Compose 粗体在 vivo 上偏重 28%，改用原生 TextView
        AndroidTextView(
            text = truncateWeather(day.textDay),
            sizeSp = 14f,
            color = mainColor,
            bold = true,
            heightDp = T_TEXT_H,
        )
        Spacer(Modifier.height(185.dp))
        AndroidTextView(
            text = truncateWeather(day.textNight),
            sizeSp = 14f,
            color = mainColor,
            bold = true,
            heightDp = T_TEXT_H,
        )
        Spacer(Modifier.height(4.dp))
        Image(
            painter = painterResource(WeatherArt.icon(day.iconNight, true)),
            contentDescription = null,
            modifier = Modifier.size(30.dp).alpha(if (pre) 0.6f else 1f),
        )
        Spacer(Modifier.height(4.dp))
        TrendText(windDirText(day.windDirDay), 12.sp, windColor, T_WIND_H)
        TrendText(windLevelText(day.windScaleDay), 12.sp, windColor, T_WIND_H)
        if (hasAqi && day.aqi >= 0) {
            Spacer(Modifier.height(5.dp))
            AqiBadgeView(
                level = day.aqiLevel,
                label = day.aqiLabel,
                height = T_BADGE_H,
                width = 32.dp,
            )
        }
    }
}

/** 原版单行 TextView（高 = 3.5x 实测值，水平居中、垂直居中）。 */
@Composable
private fun TrendText(
    text: String,
    size: TextUnit,
    color: Color,
    height: Dp,
    bold: Boolean = false,
) {
    // 注意：fontSize/fontWeight/color 必须并进同一个 style。若用 Text(fontSize=…) 参数再叠加
    // style，Compose 会丢掉 style 里的 platformStyle(includeFontPadding=true)，文字在固定行盒里
    // 会整体下移 4–6px（真机对照时 15sp 星期行低了 6px）。
    val style = remember(size, color, bold) {
        TextStyle(
            fontSize = size,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = color,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
    }
    Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        BaselineText(
            text = text,
            style = style,
            includeFontPadding = true,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** 原版 `if (str.length() > 5) str.substring(0, 4) + "…"`。 */
private fun truncateWeather(text: String): String =
    if (text.length > 5) text.take(4) + "…" else text

/** 原版 `tv_fengxiang`：空→「--」，「无持续风向」→「风向不定」。 */
internal fun windDirText(dir: String): String = when {
    dir.isBlank() -> "--"
    dir == "无持续风向" -> "风向不定"
    else -> dir
}

/** 原版 `tv_fengli`：空→「--」；和风给「1-3」，补上单位「级」。 */
internal fun windLevelText(scale: String): String {
    val v = scale.trim()
    if (v.isBlank()) return "--"
    return if (v.endsWith("级")) v else "${v}级"
}

/** 单日弹窗里的「风」文案：原版 `v0.e + v0.f`（如「西南风1级」）。 */
internal fun windText(dir: String, scale: String): String = windDirText(dir) + windLevelText(scale)

/** 原版 `d1.f(int)` + `colors.xml`（environment_*_new）。 */
internal fun aqiColor(level: Int): Color = when (level) {
    0 -> Color(0xFF5FC67B)
    1 -> Color(0xFFF0D238)
    2 -> Color(0xFFEC8E5D)
    3 -> Color(0xFFEE8585)
    4 -> Color(0xFFEE5858)
    5 -> Color(0xFFA352DC)
    else -> Color(0xFF5FC67B)
}

/** 滚动区左右渐隐：4dp 纯色 + 12dp 渐变（官方 `weather_temperature.xml` 的两个 ShapeView）。 */
@Composable
private fun BoxScope.TrendEdgeFade(start: Boolean) {
    val solid = WP.card
    // 渐隐到「同色的 0 透明度」而不是 Color.Transparent，避免插值发灰
    val clear = solid.copy(alpha = 0f)
    Box(
        Modifier
            .align(if (start) Alignment.CenterStart else Alignment.CenterEnd)
            .fillMaxHeight()
            .width(16.dp),
    ) {
        Box(
            Modifier
                .align(if (start) Alignment.CenterStart else Alignment.CenterEnd)
                .fillMaxHeight()
                .width(4.dp)
                .background(solid),
        )
        Box(
            Modifier
                .align(if (start) Alignment.CenterEnd else Alignment.CenterStart)
                .fillMaxHeight()
                .width(12.dp)
                .background(
                    if (start) {
                        Brush.horizontalGradient(listOf(solid, clear))
                    } else {
                        Brush.horizontalGradient(listOf(clear, solid))
                    },
                ),
        )
    }
}

/** 曲线控制点（原版 `TemperatureView4Detail$c`）。 */
private class Bezier(
    val x1: Float, val y1: Float,
    val x2: Float, val y2: Float,
)

/**
 * 逐段三次贝塞尔控制点，逐行复刻 `TemperatureView4Detail.calculateCircleCoordinate()` +
 * `calculateControlPointCoordinate()`：
 * - 首段左端补 `(x0 - step_x, height/2)`，末段右端补 `(xLast, height/2)`；
 * - `k1 = d1/(d1+d2)`、`k2 = d2/(d2+d3)`，t1/t2 在 m1→m2 / m2→m3 上插值；
 * - 控制点 `c1 = p1 + 0.6*(m2 - t1)`、`c2 = p2 + 0.6*(m2 - t2)`，并 `(int)` 截断。
 */
private fun curveControls(points: List<Offset>, stepX: Float, viewH: Float): List<Bezier> {
    val n = points.size
    if (n < 2) return emptyList()
    val out = ArrayList<Bezier>(n - 1)
    for (i in 0 until n - 1) {
        val p1: Offset
        val p2 = points[i]
        val p3 = points[i + 1]
        val p4: Offset
        if (i == 0) {
            p1 = Offset(points[0].x - stepX, viewH / 2f)
            p4 = points.getOrElse(2) { points[1] }
        } else if (i == n - 2) {
            p1 = points[i - 1]
            p4 = Offset(points[i + 1].x, viewH / 2f)
        } else {
            p1 = points[i - 1]
            p4 = points[i + 2]
        }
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
        out += Bezier(
            x1 = (0.6f * (m2.x - t1.x) + p2.x),
            y1 = (0.6f * (m2.y - t1.y) + p2.y),
            x2 = (0.6f * (m2.x - t2.x) + p3.x),
            y2 = (0.6f * (m2.y - t2.y) + p3.y),
        )
    }
    return out
}

/** 温度曲线画布：`TemperatureView4Detail.onDraw()` 的逐行复刻。 */
@Composable
private fun TrendCurve(
    days: List<DailyForecast>,
    todayIndex: Int,
    colWpx: Float,
    scroll: androidx.compose.foundation.ScrollState,
    viewportWidthPx: Float,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val measurer = rememberTextMeasurer()
    val blueNormal = remember { marker(ctx, R.drawable.weather_icon_point_blue1) }
    val bluePre = remember { marker(ctx, R.drawable.weather_icon_point_blue2) }
    val redNormal = remember { marker(ctx, R.drawable.weather_icon_point_red2) }
    val redPre = remember { marker(ctx, R.drawable.weather_icon_point_red1) }
    val normalStyle = remember { TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    // 温度文字在组合阶段一次性测量：原实现放在 Canvas.onDraw 里，15 日卡第一次进入可视区
    // 时要现做 12 次文本布局，滚动到这里会出现一次明显顿挫。
    val lowTexts = remember(days, normalStyle) {
        days.map { measurer.measure(AnnotatedString("${it.tempMin}°"), normalStyle) }
    }
    val highTexts = remember(days, normalStyle) {
        days.map { measurer.measure(AnnotatedString("${it.tempMax}°"), normalStyle) }
    }

    Canvas(modifier) {
        if (days.size < 2) return@Canvas
        // screenHeight = dip2px(165) → 578px @3.5；start_y = 10*density；textPianyi = 20*density
        val viewH = 165.dp.roundToPx().toFloat()
        val startY = 10.dp.toPx()
        val textPianyi = 20.dp.toPx()
        val textSize = 16.dp.toPx().toInt()
        val stepY = ((viewH - startY * 2f) - textPianyi) / 6f
        val stepX = colWpx
        val startX = stepX / 2f

        val maxHigh = days.maxOf { it.tempMax }
        val minLow = days.minOf { it.tempMin }
        val unit = (maxHigh - minLow).toFloat() / 4f
        if (unit <= 0f) return@Canvas
        val baseY = startY + stepY * 5f
        fun yFor(t: Int): Float = baseY - ((t - minLow) / unit) * stepY

        val highs = days.mapIndexed { i, d -> Offset(startX + stepX * i, yFor(d.tempMax)) }
        val lows = days.mapIndexed { i, d -> Offset(startX + stepX * i, yFor(d.tempMin)) }
        val highCtrls = curveControls(highs, stepX, viewH)
        val lowCtrls = curveControls(lows, stepX, viewH)

        val n = days.size
        val firstVisible = (scroll.value / stepX).toInt().coerceIn(0, n - 1)
        val lastVisible = ((scroll.value + viewportWidthPx) / stepX).toInt().coerceIn(0, n - 1)
        for (i in 0 until n) {
            if (i < firstVisible - 1) continue
            if (i > lastVisible + 1) break
            val inView = i in firstVisible..lastVisible
            val pre = todayIndex >= 0 && i < todayIndex
            if (i < n - 1) {
                val lowPath = Path().apply {
                    moveTo(lows[i].x, lows[i].y)
                    cubicTo(
                        lowCtrls[i].x1.toInt().toFloat(), lowCtrls[i].y1.toInt().toFloat(),
                        lowCtrls[i].x2.toInt().toFloat(), lowCtrls[i].y2.toInt().toFloat(),
                        lows[i + 1].x, lows[i + 1].y,
                    )
                }
                drawPath(
                    lowPath,
                    color = if (pre) Color(0x7FFF5454) else Color(0xFFFF5454),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                val highPath = Path().apply {
                    moveTo(highs[i].x, highs[i].y)
                    cubicTo(
                        highCtrls[i].x1.toInt().toFloat(), highCtrls[i].y1.toInt().toFloat(),
                        highCtrls[i].x2.toInt().toFloat(), highCtrls[i].y2.toInt().toFloat(),
                        highs[i + 1].x, highs[i + 1].y,
                    )
                }
                drawPath(
                    highPath,
                    color = if (pre) Color(0x7F44CBFF) else Color(0xFF44CBFF),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            if (inView) {
            val textColor = trendCurveTextColor(pre)
            // 低温：红点 + 点下方 20dp 处的温度文案
            val red = if (pre) redPre else redNormal
            drawImage(
                image = red.bitmap,
                dstOffset = IntOffset(lows[i].x.toInt() - red.w / 2, lows[i].y.toInt() - red.h / 2),
                dstSize = IntSize(red.w, red.h),
            )
            val lowText = lowTexts[i]
            drawText(
                textLayoutResult = lowText,
                color = textColor,
                topLeft = Offset(
                    lows[i].x - (textSize / 3) * 2,
                    lows[i].y + textPianyi - lowText.firstBaseline,
                ),
            )
            // 高温：蓝点 + 点上方 10dp（textPianyi/2）处的温度文案
            val blue = if (pre) bluePre else blueNormal
            drawImage(
                image = blue.bitmap,
                dstOffset = IntOffset(highs[i].x.toInt() - blue.w / 2, highs[i].y.toInt() - blue.h / 2),
                dstSize = IntSize(blue.w, blue.h),
            )
            val highText = highTexts[i]
            drawText(
                textLayoutResult = highText,
                color = textColor,
                topLeft = Offset(
                    highs[i].x - (textSize / 3) * 2,
                    highs[i].y - textPianyi / 2f - highText.firstBaseline,
                ),
            )
            }
        }
    }
}

/** 曲线端点图标：按 Android `Drawable` 的 intrinsic 尺寸绘制（xxhdpi 63px → 73px @3.5）。 */
private class CurveMarker(val bitmap: ImageBitmap, val w: Int, val h: Int)

private fun marker(ctx: Context, @DrawableRes id: Int): CurveMarker {
    val drawable = ContextCompat.getDrawable(ctx, id)!!
    val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 63
    val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 63
    return CurveMarker(drawable.toBitmap(w, h).asImageBitmap(), w, h)
}

// =================================================================== 40 日

/**
 * 40 日摘要：官方 `view_weather_40_day_trend.xml`。
 *
 * 关键几何（本机 3.5x）：
 * - 卡片左右/上 margin 10dp、白底 12dp 圆角、底部 12dp；
 * - 标题 18sp bold `#222`、上 12dp、start 12dp、minHeight 25dp；「查看详情」14sp `#aaa` + 11dp 箭头；
 * - 两块趋势图：高 90dp，左图 `[12dp, 中心+5dp]`、右图 `[中心−5dp, 宽−12dp]`（中间重叠 10dp），
 *   背景 `bg_weather_temperature_trend` / `bg_weather_precipitation_trend`（32dp 渐变边）；
 * - 图标 60dp，左图距右 18dp、右图距右 12dp；
 * - 左图文字 start 10dp/end 20dp，右图 start 25dp/end 12dp，标题 12sp bold `#777`、
 *   值 16sp bold `#222`；面板顶部 = 标题下 29dp，文字标题再下 37dp；
 * - 「开启提醒」高 49dp、圆角 10dp、`#E0433A`、16sp bold 白字，上距面板 15dp。
 */
@Composable
internal fun Trend40Card(snapshot: WeatherSnapshot, onRemind: () -> Unit) {
    val days = snapshot.daily30.ifEmpty { snapshot.daily }
    if (days.isEmpty()) return
    val warmUp = days.zipWithNext().count { (a, b) -> b.tempMax - a.tempMax > 0 }
    val coolDown = days.zipWithNext().count { (a, b) -> a.tempMax - b.tempMax > 0 }
    val rain = days.count { it.textDay.contains("雨") }
    val snow = days.count { it.textDay.contains("雪") }
    val tempText = snapshot.trend40?.tempText ?: when {
        warmUp == 0 && coolDown == 0 -> "预计近期气温平稳"
        warmUp >= coolDown -> "${warmUp}天升温"
        else -> "${coolDown}天降温"
    }
    val rainText = snapshot.trend40?.rainText ?: when {
        rain + snow == 0 -> "预计近期无雨水"
        snow > rain -> "${snow}天有雪"
        else -> "${rain}天有雨"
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
            // 原版是 TextView + DEFAULT_BOLD；Compose Bold 在 vivo 上偏重 28%，改用原生。
            AndroidTextView(
                text = "未来40日天气",
                sizeSp = 18f,
                color = WP.text,
                bold = true,
                includeFontPadding = false,
                gravity = Gravity.CENTER_VERTICAL,
                heightDp = 25.dp,
            )
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.height(25.dp).clickable(onClick = onRemind),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AndroidTextView(
                    text = "查看详情",
                    sizeSp = 14f,
                    color = WP.faint,
                    includeFontPadding = false,
                    gravity = Gravity.CENTER_VERTICAL,
                    heightDp = 25.dp,
                )
                Image(
                    painter = painterResource(R.drawable.icon_home_card_more_gray),
                    contentDescription = null,
                    modifier = Modifier.padding(start = 1.dp).size(11.dp),
                )
            }
        }
        // 原版两块趋势图的相对位置：左图 [12dp, 中心+5dp]、右图 [中心−5dp, 宽−12dp]。
        // 以卡片内容宽为基准（本机 340dp）：每块 163dp、中间重叠 10dp。
        // 图标不是画在面板里：`weather_img_tem/umb` 约束在标题下方 10dp，比面板顶高 19dp，
        // 因此需要把图标放在面板 Box 之外、压在面板上沿（原版 ConstraintLayout 后加图标）。
        Box(Modifier.fillMaxWidth().height(119.dp)) {
            TrendPanel(
                title = "温度趋势",
                value = tempText,
                background = Color(0xFFFDF7EC),
                edge = R.drawable.weather_trend_temp_edge,
                edgeAtEnd = true,
                textStart = 10.dp,
                textEnd = 20.dp,
                shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp),
                modifier = Modifier.align(Alignment.TopStart).offset(x = 12.dp, y = 29.dp).width(163.dp),
            )
            TrendPanel(
                title = "降水趋势",
                value = rainText,
                background = Color(0xFFE8F2FF),
                edge = R.drawable.weather_trend_rain_edge,
                edgeAtEnd = false,
                textStart = 25.dp,
                textEnd = 12.dp,
                shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                modifier = Modifier.align(Alignment.TopStart).offset(x = 165.dp, y = 29.dp).width(163.dp),
            )
            // 左图距面板右端 18dp，右图距面板右端 12dp；图标宽 60dp。
            Image(
                painter = painterResource(R.drawable.weather_img_tem),
                contentDescription = null,
                modifier = Modifier.offset(x = 97.dp, y = 10.dp).size(60.dp),
            )
            Image(
                painter = painterResource(R.drawable.weather_img_umb),
                contentDescription = null,
                modifier = Modifier.offset(x = 256.dp, y = 10.dp).size(60.dp),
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
    background: Color,
    @DrawableRes edge: Int,
    edgeAtEnd: Boolean,
    textStart: Dp,
    textEnd: Dp,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(90.dp)
            .clip(shape)
            .background(background),
    ) {
        // 原版边饰是 32dp 宽的 layer-list bitmap，不是 16dp。
        Image(
            painter = painterResource(edge),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .align(if (edgeAtEnd) Alignment.CenterEnd else Alignment.CenterStart)
                .width(32.dp)
                .fillMaxHeight(),
        )
        Column(Modifier.align(Alignment.TopStart).padding(start = textStart, top = 37.dp, end = textEnd)) {
            AndroidTextView(
                text = title,
                sizeSp = 12f,
                color = Color(0xFF777777),
                bold = true,
                includeFontPadding = false,
                gravity = Gravity.CENTER_VERTICAL,
                heightDp = 17.dp,
            )
            Spacer(Modifier.height(3.dp))
            AndroidTextView(
                text = value,
                sizeSp = 16f,
                color = Color(0xFF222222),
                bold = true,
                includeFontPadding = false,
                gravity = Gravity.CENTER_VERTICAL,
                heightDp = 23.dp,
            )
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

/**
 * 生活服务宫格：官方 `view_weather_zhishu_new.xml` + `view_weather_zhishu_item.xml`，4 列。
 *
 * 尺寸/间距逐项取自反编译资源：
 * - 卡片：白底、上下左右 margin 10dp、圆角 12dp；
 * - 标题行：marginTop 12dp、minHeight 25dp，标题 18sp bold `#222`、start 12dp；
 *   「更多指数」14sp `#AAAAAA` + 11dp 箭头，`w_life_index_more` 为空时整块 GONE；
 * - 宫格：左右 margin 4dp、上 4dp、下 3dp；单元格高 95dp（上下 padding 9dp），
 *   图标 36dp、取值 14sp `#444` 高 20dp、短名 12sp `#AAAAAA` 高 17dp。
 *
 * 注意：按用户要求，本卡不实现原版的「热门咨询」行（`hot_consult_layout`），
 * 宫格直接接在标题行下 4dp 处。
 */
/**
 * 生活服务 4×4 宫格：单 Canvas 绘制图标/数值/名称。
 *
 * 原实现 16 项 × 2 个 AndroidTextView = 32 个原生 View，外部 Column 每帧都会录制。
 * 这里一次 Canvas 画完，只保留标题与「更多指数」两个轻量节点。
 */
@Composable
private fun IndexGridCanvas(
    items: List<LifeIndexItem>,
    onPick: (LifeIndexItem) -> Unit,
) {
    if (items.isEmpty()) return
    val ctx = LocalContext.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val cellH = 95.dp
    val iconSize = 36.dp
    val iconPx = with(density) { iconSize.roundToPx() }
    val gridWpx = with(density) {
        (LocalConfiguration.current.screenWidthDp.dp - 28.dp).roundToPx()
    }
    val cellWpx = gridWpx / 4f
    val maxTextW = (cellWpx - with(density) { 2.dp.toPx() }).toInt().coerceAtLeast(1)
    val icons = remember(items) { items.map { drawableBitmap(ctx, LifeStyle.icon(it)) } }

    val labels = remember(items, gridWpx, AppColor.isDark) {
        val valueStyle = TextStyle(
            fontSize = 14.sp,
            color = WP.text4,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
        val labelStyle = TextStyle(
            fontSize = 12.sp,
            color = WP.faint,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
        items.map { item ->
            measurer.measure(
                AnnotatedString(item.displayValue),
                valueStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = maxTextW),
            ) to measurer.measure(
                AnnotatedString(item.gridLabel),
                labelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = maxTextW),
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(cellH * 4)
            .pointerInput(items, cellWpx) {
                detectTapGestures { offset ->
                    val col = (offset.x / cellWpx).toInt().coerceIn(0, 3)
                    val row = (offset.y / (cellH.toPx())).toInt().coerceIn(0, 3)
                    val index = row * 4 + col
                    if (index < items.size) onPick(items[index])
                }
            },
    ) {
        val cellW = size.width / 4f
        val rowH = cellH.toPx()
        val iconTop = 9.dp.toPx()
        val valueTop = iconTop + iconPx + 3.dp.toPx()
        val labelTop = valueTop + 20.dp.toPx() + 1.dp.toPx()
        for (i in items.indices) {
            val row = i / 4
            val col = i % 4
            val x = col * cellW
            val y = row * rowH
            drawImage(
                image = icons[i],
                dstOffset = IntOffset(
                    (x + (cellW - iconPx) / 2f).toInt(),
                    (y + iconTop).toInt(),
                ),
                dstSize = IntSize(iconPx, iconPx),
            )
            val (value, label) = labels[i]
            drawText(
                value,
                topLeft = Offset(
                    x + (cellW - value.size.width) / 2f,
                    y + valueTop + (20.dp.toPx() - value.size.height) / 2f,
                ),
            )
            drawText(
                label,
                topLeft = Offset(
                    x + (cellW - label.size.width) / 2f,
                    y + labelTop + (17.dp.toPx() - label.size.height) / 2f,
                ),
            )
        }
    }
}

@Composable
internal fun IndexGridCard(
    indices: List<LifeIndexItem>,
    moreUrl: String,
    onPick: (LifeIndexItem) -> Unit,
    onMore: () -> Unit,
) {
    if (indices.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(WP.card),
    ) {
        // 官方 index_tile_layout：marginTop 12dp、minHeight 25dp
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 25.dp)) {
            AndroidTextView(
                text = "生活服务",
                sizeSp = 18f,
                color = WP.text,
                bold = true,
                includeFontPadding = false,
                gravity = Gravity.CENTER_VERTICAL,
                heightDp = 25.dp,
                modifier = Modifier.padding(start = 12.dp),
            )
            if (moreUrl.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(25.dp)
                        .clickable(onClick = onMore)
                        .padding(start = 20.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("更多指数", fontSize = 14.sp, color = WP.faint)
                    Image(
                        painter = painterResource(R.drawable.icon_home_card_more_gray),
                        contentDescription = null,
                        modifier = Modifier.padding(start = 1.dp).size(11.dp),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 3.dp),
        ) {
            IndexGridCanvas(items = indices.take(16), onPick = onPick)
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
