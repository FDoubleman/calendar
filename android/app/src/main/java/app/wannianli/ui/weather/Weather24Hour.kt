package app.wannianli.ui.weather

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.wannianli.R
import app.wannianli.weather.AirQuality
import app.wannianli.weather.DailyForecast
import app.wannianli.weather.HourlyForecast
import app.wannianli.weather.WeatherSnapshot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * 24 小时预报：逐行移植原版 `Today24HourView` + `view_weather_hour.xml`。
 *
 * 原版行为（反编译 `cn.etouch.ecalendar.tools.weather.Today24HourView`）：
 * - 图表本体高 195dp，但 `onDraw` 整体上移 15dp，控件实测高约 171dp；
 * - 列宽 26dp，温度曲线 50..79dp，空气条 129..141dp，风力条 149..166dp，时间轴基线约 185dp；
 * - 空气/风力状态轴属于时间轴（一起横向滚动），空气条只高亮当前小时并显示等级名；
 * - 当前小时气泡（`H点 T°天气`）画在滚动条位置 `scrollBarX`，随横向滚动移动，
 *   越过屏幕宽-80dp 后翻到左侧；首/末小时点位额外右移点位图宽度的 1/4。
 */

private val ITEM_WIDTH = 26.dp
private val CHART_HEIGHT = 195.dp
private val VIEW_HEIGHT = 172.dp
private val CONTENT_TOP_REDUCTION = 15.dp
private val BOTTOM_TEXT_HEIGHT = 29.dp
private val TEMP_BASE_TOP = 50.dp
private val AQI_HEIGHT = 12.dp
private val WIND_HEIGHT = 17.dp
private val VERTICAL_PADDING = 8.dp
private val LABEL_WIDTH = 36.dp

private val COL_LINE = Color(0xFF44CBFF)
private val COL_AREA_TOP = Color(0xFFCCF1FF)
private val COL_AREA_BOTTOM = Color(0x4CFFFFFF)
private val COL_WIND = Color(0xFFECECEC)
private val COL_TEXT_TITLE = Color(0xFF222222)
private val COL_TEXT_AXIS = Color(0xFF333333)

private class HourItem(
    val x: Float,
    val temp: Int,
    val time: String,
    val typeDesc: String,
    val wind: String,
    val aqi: Int,
    val aqiName: String,
    /** 原版置 -1 表示与上一小时同类型同昼夜，不重复画图标。 */
    val iconRes: Int,
)

/**
 * 24 小时卡：官方 `view_weather_hour.xml` + `Today24HourView`。
 *
 * - 卡片左右 10dp、白底 12dp 圆角、标题 18sp 粗体（上 12dp、左 12dp、高 25dp）；
 * - 图表可视高 171dp（内部 195dp 坐标系上移 15dp）；列宽 26dp；
 * - AQI / 风力状态轴与时间轴共用横向滚动，当前小时高亮；
 * - 右侧 12dp 白色渐变 + 4dp 白条遮罩（官方 `ShapeView` + `View`）。
 */
@Composable
internal fun HourlyCard(snapshot: WeatherSnapshot) {
    val hours = snapshot.hourly.take(24)
    if (hours.isEmpty()) return
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val high = hours.maxOf { it.temp }
    val low = hours.minOf { it.temp }
    val screenWidthPx = ctx.resources.displayMetrics.widthPixels
    val day = snapshot.today
    val fallbackAir = snapshot.air
    val colW = with(density) { ITEM_WIDTH.toPx() }

    val bluePoint = remember { drawableBitmap(ctx, R.drawable.weather_icon_point_blue1) }
    val hourIcons = remember(hours) {
        hours.map { h ->
            drawableBitmap(
                ctx,
                WeatherArt.icon(normalizeIconCode(h.icon), isNightHour(h.hour, day)),
            )
        }
    }
    val items = remember(hours, day, fallbackAir, colW) {
        buildItems(hours, day, fallbackAir, colW)
    }

    val paint14 = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 14.dp.toPx() }
            color = 0xFF222222.toInt()
            typeface = Typeface.DEFAULT
        }
    }
    val paintBubble = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 14.dp.toPx() }
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.DEFAULT
        }
    }
    val paint12 = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 12.dp.toPx() }
            color = 0xFF333333.toInt()
            typeface = Typeface.DEFAULT
        }
    }
    val paint12Bold = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 12.dp.toPx() }
            color = 0xFF333333.toInt()
            typeface = Typeface.DEFAULT_BOLD
        }
    }
    val contentWidth = with(density) {
        (hours.size * ITEM_WIDTH.toPx() + 100f).toDp()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 原版 24h 卡与生活提示之间的 10dp 间距已包含在 hero 总高里
            // （`rl_content` 到 24h 卡顶 534.3dp），这里不能再加 top padding。
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(WP.card),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 12.dp)
                .height(25.dp)
                .semantics { contentDescription = "24小时预报" },
        ) {
            // 官方 `tv_tag`：高 25dp、gravity=start|center，按 TextView 的基线居中绘制。
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 18.dp.toPx()
                typeface = Typeface.DEFAULT_BOLD
                color = WP.text.toArgb()
            }
            val fm = paint.fontMetricsInt
            // 与官方 TextView（25dp、gravity=center、includeFontPadding=false）逐像素对齐的
            // 基线修正：模拟器实测 Compose Canvas 基线低 3px（560dpi）。
            val baseline = 25.dp.toPx() / 2f - (fm.bottom + fm.top) / 2f - 0.86.dp.toPx()
            drawContext.canvas.nativeCanvas.drawText("24小时预报", 0f, baseline, paint)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 3.dp, bottom = 11.dp)
                .height(VIEW_HEIGHT),
        ) {
            Row(Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .width(LABEL_WIDTH)
                        .fillMaxHeight()
                        .semantics {
                            contentDescription = "最高$high 度，最低$low 度，空气，风力"
                        },
                ) {
                    drawAxisLabels(paint14, paint12, high, low)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds()
                        .horizontalScroll(scroll),
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(contentWidth)
                            .fillMaxHeight()
                            .clipToBounds(),
                    ) {
                        drawChart(
                            items = items,
                            icons = hourIcons,
                            bluePoint = bluePoint,
                            scrollOffset = scroll.value,
                            maxScrollOffset = scroll.maxValue,
                            paintTime = paint14,
                            paintBubble = paintBubble,
                            paint12 = paint12,
                            paint12Bold = paint12Bold,
                            screenWidthPx = screenWidthPx,
                        )
                    }
                }
            }
            // 官方右侧遮罩：12dp 白→透明渐变 + 4dp 白条
            Canvas(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(16.dp)
                    .fillMaxHeight(),
            ) {
                val fade = rpx(12.dp)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0x00FFFFFF), Color.White),
                        startX = 0f,
                        endX = fade,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fade, size.height),
                )
                drawRect(
                    color = Color.White,
                    topLeft = Offset(fade, 0f),
                    size = Size(size.width - fade, size.height),
                )
            }
        }
    }
}

/** 原版 `WeatherHourView.e()` 的数据整理（含末尾重复列与同值合并）。 */
private fun buildItems(
    hours: List<HourlyForecast>,
    day: DailyForecast?,
    air: AirQuality?,
    colW: Float,
): List<HourItem> {
    val out = ArrayList<HourItem>(hours.size + 2)
    val size = hours.size
    for (i in 0..size) {
        val h = hours.getOrElse(i) { hours.last() }
        val night = isNightHour(h.hour, day)
        val baseIcon = normalizeIconCode(h.icon)
        var iconRes = WeatherArt.icon(baseIcon, night)
        var wind = windText(h.windScale)
        if (i > 0) {
            val prev = hours.getOrElse(i - 1) { hours.last() }
            val prevNight = isNightHour(prev.hour, day)
            if (baseIcon == normalizeIconCode(prev.icon) && night == prevNight) iconRes = -1
            if (wind == windText(prev.windScale)) wind = ""
        }
        val aqi = h.aqi.takeIf { it >= 0 } ?: air?.aqi ?: -1
        val aqiName = when {
            h.aqiCategory.isNotBlank() -> h.aqiCategory
            h.aqi >= 0 -> aqiNameOf(h.aqi)
            else -> air?.category.orEmpty()
        }
        out += HourItem(
            x = i * colW,
            temp = h.temp,
            time = h.timeLabel,
            typeDesc = h.text,
            wind = wind,
            aqi = aqi,
            aqiName = aqiName,
            iconRes = iconRes,
        )
    }
    // 原版 `listItems.add(list.get(list.size()-1))`：末尾再复制一列（同一 x），仅供曲线收尾。
    out += out.last()
    return out
}

/** 和风 icon code 的昼夜后缀归一（与原版 `type` + `isDay` 的语义对齐）。 */
private fun normalizeIconCode(code: String): String {
    val c = code.toIntOrNull() ?: return code
    return when (c) {
        150 -> "100"
        151 -> "101"
        152 -> "102"
        153 -> "103"
        else -> code
    }
}

private fun windText(scale: String): String {
    if (scale.isBlank()) return ""
    // 和风回退时给的是区间（如「1-3」）；原版 `wp` 是单个值，取区间下限更接近
    // 原版轻风时的「1级」，避免把「1-3」显示成「3级」。
    val level = scale.split('-', '~', ' ')
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?.filter { it.isDigit() }
        .orEmpty()
    return if (level.isEmpty()) "" else "${level}级"
}

/** 和风 icon code 与官方 type 的昼夜判断：官方用当天日出/日落小时。 */
internal fun isNightHour(hour: Int, day: DailyForecast?): Boolean {
    if (day == null) return hour < 6 || hour >= 18
    val rise = day.sunrise.substringBefore(':').toIntOrNull() ?: 6
    val set = day.sunset.substringBefore(':').toIntOrNull() ?: 18
    return hour < rise || hour >= set
}

private fun aqiNameOf(aqi: Int): String = when {
    aqi <= 50 -> "优"
    aqi <= 100 -> "良"
    aqi <= 150 -> "轻度污染"
    aqi <= 200 -> "中度污染"
    aqi <= 300 -> "重度污染"
    else -> "严重污染"
}

private fun aqiColorOf(aqi: Int): Color = when {
    aqi <= 50 -> Color(0xFF5FC67B)
    aqi <= 100 -> Color(0xFFF0D238)
    aqi <= 150 -> Color(0xFFEC8E5D)
    aqi <= 200 -> Color(0xFFEE8585)
    aqi <= 300 -> Color(0xFFEE5858)
    else -> Color(0xFFA352DC)
}

/** 左列「最高 / 最低 / 空气 / 风力」：按官方 TextView 的行盒 + 字体基线定位。 */
private fun DrawScope.drawAxisLabels(paint14: Paint, paint12: Paint, high: Int, low: Int) {
    val fm14 = paint14.fontMetricsInt
    val fm12 = paint12.fontMetricsInt
    val line14 = (fm14.bottom - fm14.top).toFloat()
    val line12 = (fm12.bottom - fm12.top).toFloat()
    val startX = rpx(10.dp)
    val highBase = rpx(24.dp) - fm14.top
    val lowBase = rpx(24.dp) + line14 + rpx(12.dp) - fm14.top
    val airTop = rpx(24.dp) + line14 + rpx(12.dp) + line14 + rpx(38.dp)
    val airBase = airTop - fm12.top
    val windBase = airTop + line12 + rpx(8.dp) - fm12.top
    val canvas = drawContext.canvas.nativeCanvas
    canvas.drawText("$high°", startX, highBase, paint14)
    canvas.drawText("$low°", startX, lowBase, paint14)
    canvas.drawText("空气", startX, airBase, paint12)
    canvas.drawText("风力", startX, windBase, paint12)
}

/** `UtilsManager.dip2px` 的等价：`(dp * density + 0.5)` 取整（原版所有尺寸都走这一步）。 */
private fun DrawScope.rpx(value: androidx.compose.ui.unit.Dp): Float =
    (value.toPx() + 0.5f).toInt().toFloat()

/**
 * 原版 `Today24HourView.onDraw` 的逐行移植。
 *
 * 所有坐标都在 195dp 高的原版坐标系里，最后整体上移 15dp；
 * 横向滚动由 `scrollOffset` 参与计算（气泡/双状态轴共用同一条时间轴）。
 */
private fun DrawScope.drawChart(
    items: List<HourItem>,
    icons: List<ImageBitmap>,
    bluePoint: ImageBitmap,
    scrollOffset: Int,
    maxScrollOffset: Int,
    paintTime: Paint,
    paintBubble: Paint,
    paint12: Paint,
    paint12Bold: Paint,
    screenWidthPx: Int,
) {
    if (items.size < 3) return
    val colW = rpx(ITEM_WIDTH)
    val itemCount = items.size - 2
    val chartH = rpx(CHART_HEIGHT)
    val viewH = VIEW_HEIGHT.toPx()
    val reduction = rpx(CONTENT_TOP_REDUCTION)
    val bottomText = rpx(BOTTOM_TEXT_HEIGHT)
    val tempTop = rpx(TEMP_BASE_TOP)
    val aqiH = rpx(AQI_HEIGHT)
    val windH = rpx(WIND_HEIGHT)
    val vPad = rpx(VERTICAL_PADDING)
    val tempBottom = chartH - bottomText - tempTop - aqiH - windH - vPad
    val aqiTop = chartH - bottomText - aqiH - windH - vPad
    val aqiBottom = aqiTop + aqiH
    val windTop = chartH - bottomText - windH
    val windBottom = windTop + windH
    val areaBottom = chartH - bottomText - aqiH - windH - vPad
    val iconTop = chartH - bottomText - rpx(44.dp) - aqiH - windH - vPad
    val iconSize = rpx(20.dp)
    val maxTemp = items.take(itemCount).maxOf { it.temp }
    val minTemp = items.take(itemCount).minOf { it.temp }
    val span = (maxTemp - minTemp).coerceAtLeast(1)
    val fmTime = paintTime.fontMetricsInt
    // 原版用 int 运算：((((mHeight-bottomText)+mHeight)-fm.bottom-fm.top)/2)。
    // 这里保持同样的整数除法，避免浮点 0.5px 让时间文字整体低半像素、底部贴到裁剪边。
    val timeBaseline = (
        ((chartH.toInt() - bottomText.toInt()) + chartH.toInt() - fmTime.bottom - fmTime.top) / 2
        ).toFloat()
    val maxScroll = maxScrollOffset.coerceAtLeast(1)
    val scrollBarX = (((itemCount - 1) * colW) * scrollOffset / maxScroll).coerceAtLeast(0f)
    val currentIndex = calculateItemIndex(scrollBarX, colW, itemCount)

    fun tempY(t: Int): Float =
        tempBottom - (t - minTemp).toFloat() / span * (tempBottom - tempTop)

    val points = items.map { Offset(it.x, tempY(it.temp)) }
    val controls = buildControlPoints(points, chartH)

    clipRect(0f, 0f, size.width, viewH) {
        translate(top = -reduction) {
            // ---- 面积渐变（逐段填充，官方 onDrawArea）
            val areaBrush = Brush.verticalGradient(
                colors = listOf(COL_AREA_TOP, COL_AREA_BOTTOM),
                startY = 0f,
                endY = rpx(120.dp),
                tileMode = TileMode.Mirror,
            )
            val areaPath = Path()
            val pad2 = rpx(2.dp)
            for (i in items.indices) {
                val p = points[i]
                if (items[i].iconRes != -1 || i == items.lastIndex) {
                    val last = findLastItem(items, i)
                    val endPad = if (i == items.lastIndex) 0f else pad2
                    if (last > -1) {
                        areaPath.lineTo(p.x - endPad, areaBottom)
                        areaPath.lineTo(points[last].x, areaBottom)
                        areaPath.close()
                        drawPath(areaPath, areaBrush)
                    }
                    if (i != items.lastIndex) {
                        areaPath.reset()
                        areaPath.moveTo(p.x, p.y)
                    }
                }
                if (i != items.lastIndex) {
                    val nextPad = if (i + 1 == items.lastIndex) 0f else pad2
                    val c = controls[i]
                    areaPath.cubicTo(
                        c.first.x, c.first.y, c.second.x, c.second.y,
                        points[i + 1].x - nextPad, points[i + 1].y,
                    )
                }
            }

            // ---- 曲线、天气图标、空气/风力状态轴、时间轴
            for (i in items.indices) {
                val p = points[i]
                if (i < items.lastIndex) {
                    val c = controls[i]
                    val line = Path().apply {
                        moveTo(p.x, p.y)
                        cubicTo(
                            c.first.x, c.first.y, c.second.x, c.second.y,
                            points[i + 1].x, points[i + 1].y,
                        )
                    }
                    drawPath(line, COL_LINE, style = Stroke(width = rpx(2.dp)))
                }
                if (items[i].iconRes != -1) {
                    val next = findNextItem(items, i)
                    val cx = (points[next].x + p.x) / 2f
                    drawImage(
                        image = icons.getOrElse(i) { icons.last() },
                        dstOffset = IntOffset(
                            (cx - rpx(10.dp)).roundToInt(),
                            iconTop.roundToInt(),
                        ),
                        dstSize = IntSize(iconSize.roundToInt(), iconSize.roundToInt()),
                    )
                }
                drawAqiBar(
                    item = items[i],
                    index = i,
                    itemCount = itemCount,
                    currentIndex = currentIndex,
                    aqiTop = aqiTop,
                    aqiBottom = aqiBottom,
                    colW = colW,
                    paint = paint12,
                )
                drawWindBar(
                    items = items,
                    points = points,
                    index = i,
                    windTop = windTop,
                    windBottom = windBottom,
                    paint = paint12Bold,
                )
                if (i % 2 == 0 && i < itemCount) {
                    paintTime.color = 0xFF222222.toInt()
                    drawContext.canvas.nativeCanvas.drawText(
                        items[i].time, p.x, timeBaseline, paintTime,
                    )
                }
            }

            // ---- 当前小时点位 + 跟随滚动的气泡
            val item = items[currentIndex]
            val special = if (currentIndex == 0 || currentIndex == itemCount - 1) {
                (bluePoint.width / 4).toFloat()
            } else {
                0f
            }
            val barX = scrollBarX + special
            val pointY = tempBarY(scrollBarX, points, colW, itemCount)
            drawImage(
                image = bluePoint,
                dstOffset = IntOffset(
                    (barX - bluePoint.width / 2f).roundToInt(),
                    (pointY - bluePoint.height / 2f).roundToInt(),
                ),
                dstSize = IntSize(bluePoint.width, bluePoint.height),
            )

            val desc = item.typeDesc.let { if (it.length > 3) it.substring(0, 3) + ".." else it }
            val hourText = "${item.time.substringBefore(':').toIntOrNull() ?: 0}点"
            val bubbleText = "$hourText ${item.temp}°$desc"
            val textWidth = paintBubble.measureText(bubbleText).toInt().toFloat()
            val bubbleW = rpx(16.dp) + textWidth
            val bubbleTop = pointY - rpx(29.dp)
            val bubbleBottom = pointY - rpx(4.dp)
            val flipped = scrollBarX >= screenWidthPx - rpx(80.dp)
            val bubbleLeft = if (flipped) barX - bubbleW else barX
            val radius = (bubbleBottom - bubbleTop) / 2f
            val rect = Rect(bubbleLeft, bubbleTop, bubbleLeft + bubbleW, bubbleBottom)
            val bubblePath = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = rect,
                        topLeft = CornerRadius(radius),
                        topRight = CornerRadius(radius),
                        bottomRight = CornerRadius(if (flipped) 0f else radius),
                        bottomLeft = CornerRadius(if (flipped) radius else 0f),
                    ),
                )
            }
            drawPath(bubblePath, COL_LINE)
            val fmBubble = paintBubble.fontMetricsInt
            val textBaseline = (rect.top + rect.bottom - fmBubble.bottom - fmBubble.top) / 2f
            drawContext.canvas.nativeCanvas.drawText(
                bubbleText, bubbleLeft + rpx(8.dp), textBaseline, paintBubble,
            )
        }
    }
}

private fun DrawScope.drawAqiBar(
    item: HourItem,
    index: Int,
    itemCount: Int,
    currentIndex: Int,
    aqiTop: Float,
    aqiBottom: Float,
    colW: Float,
    paint: Paint,
) {
    if (item.aqi < 0) return
    if (index >= itemCount) return
    val left = index * colW
    val right = left + colW - rpx(2.dp)
    val color = aqiColorOf(item.aqi)
    val fill = if (index == currentIndex) color else color.copy(alpha = 0.4f)
    drawRoundRect(
        color = fill,
        topLeft = Offset(left, aqiTop),
        size = Size((right - left).coerceAtLeast(1f), aqiBottom - aqiTop),
        cornerRadius = CornerRadius(rpx(3.dp)),
    )
    if (index == currentIndex) {
        paint.color = 0xFF333333.toInt()
        val tw = paint.measureText(item.aqiName)
        drawContext.canvas.nativeCanvas.drawText(
            item.aqiName,
            (left + right - tw) / 2f,
            aqiTop - rpx(8.dp),
            paint,
        )
    }
}

private fun DrawScope.drawWindBar(
    items: List<HourItem>,
    points: List<Offset>,
    index: Int,
    windTop: Float,
    windBottom: Float,
    paint: Paint,
) {
    val text = items[index].wind
    if (text.isBlank()) return
    val next = findNextWindItem(items, index)
    val left = points[index].x
    val right = points[next].x - rpx(2.dp)
    drawRoundRect(
        color = COL_WIND,
        topLeft = Offset(left, windTop),
        size = Size((right - left).coerceAtLeast(1f), windBottom - windTop),
        cornerRadius = CornerRadius(rpx(3.dp)),
    )
    val fm = paint.fontMetricsInt
    val baseline = (windTop + windBottom - fm.bottom - fm.top) / 2f
    val tw = paint.measureText(text)
    drawContext.canvas.nativeCanvas.drawText(
        text, (left + right - tw) / 2f, baseline, paint,
    )
}

private fun calculateItemIndex(scrollBarX: Float, colW: Float, itemCount: Int): Int {
    var acc = 0f
    for (i in 0 until itemCount) {
        acc += colW
        if (scrollBarX < acc) return i
    }
    return itemCount - 1
}

private fun tempBarY(scrollBarX: Float, points: List<Offset>, colW: Float, itemCount: Int): Float {
    var acc = 0f
    var index = 0
    while (index < itemCount) {
        acc += colW
        if (scrollBarX < acc) break
        index++
    }
    if (index >= itemCount || index + 1 >= itemCount) return points[itemCount - 1].y
    val p = points[index]
    return p.y + ((scrollBarX - p.x) / colW) * (points[index + 1].y - p.y)
}

private fun findLastItem(items: List<HourItem>, index: Int): Int {
    var i = index - 1
    while (i >= 0) {
        if (items[i].iconRes != -1) return i
        i--
    }
    return -1
}

private fun findNextItem(items: List<HourItem>, index: Int): Int {
    var i = index + 1
    while (i < items.size) {
        if (items[i].iconRes != -1) return i
        i++
    }
    return items.size - 1
}

private fun findNextWindItem(items: List<HourItem>, index: Int): Int {
    var i = index + 1
    while (i < items.size) {
        if (items[i].wind.isNotBlank()) return i
        i++
    }
    return items.size - 1
}

/** 原版 `calculateControlPointCoordinate`：三次贝塞尔控制点。 */
private fun buildControlPoints(points: List<Offset>, height: Float): List<Pair<Offset, Offset>> {
    val out = ArrayList<Pair<Offset, Offset>>(points.size - 1)
    for (i in 0 until points.size - 1) {
        when {
            i == 0 -> out += controlPoint(points[0], points[0], points[1], points[2])
            i == points.size - 2 -> out += controlPoint(
                points[i - 1], points[i], points[i + 1],
                Offset(points[i + 1].x, height / 2f),
            )
            else -> out += controlPoint(
                points[i - 1], points[i], points[i + 1], points[i + 2],
            )
        }
    }
    return out
}

private fun controlPoint(
    p1: Offset,
    p2: Offset,
    p3: Offset,
    p4: Offset,
): Pair<Offset, Offset> {
    val m1 = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
    val m2 = Offset((p2.x + p3.x) / 2f, (p2.y + p3.y) / 2f)
    val m3 = Offset((p3.x + p4.x) / 2f, (p3.y + p4.y) / 2f)
    val l1 = distance(p1, p2)
    val l2 = distance(p2, p3)
    val l3 = distance(p3, p4)
    val k1 = if (l1 + l2 == 0f) 0f else l1 / (l1 + l2)
    val k2 = if (l3 + l2 == 0f) 0f else l2 / (l3 + l2)
    val t1 = Offset(m1.x + (m2.x - m1.x) * k1, m1.y + (m2.y - m1.y) * k1)
    val t2 = Offset(m2.x + (m3.x - m2.x) * k2, m2.y + (m3.y - m2.y) * k2)
    // 官方：p2 + 0.6·(m2 - t1)、p3 + 0.6·(m2 - t2)。
    // 注意是「m2 − t」而不是「t − p」——后者会破坏相邻段的切线连续性，曲线在每小时
    // 数据点处出现折角（R41 修正前的问题）。
    val c1 = Offset(p2.x + (m2.x - t1.x) * 0.6f, p2.y + (m2.y - t1.y) * 0.6f)
    val c2 = Offset(p3.x + (m2.x - t2.x) * 0.6f, p3.y + (m2.y - t2.y) * 0.6f)
    return c1 to c2
}

private fun distance(a: Offset, b: Offset): Float =
    sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
