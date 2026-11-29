package app.wannianli.ui.wellness

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.wannianli.R
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import kotlin.math.roundToInt

private fun rint(v: Float): Float = Math.rint(v.toDouble()).toFloat()

/**
 * 时历养生 - 十二时辰数据（官方 `ShiliWellnessPeriod` + `health_time.json` + 线上卡片短句）。
 *
 * 顺序与官方枚举一致：子、丑、寅、卯、辰、巳、午、未、申、酉、戌、亥（index = ordinal）。
 * `homeRange` 用于首页卡片（「13点–15点」），`detailRange` 用于详情页（「13:00–15:00」）。
 */
data class WellnessShichen(
    val code: String,
    val name: String,
    val homeRange: String,
    val detailRange: String,
    val element: String,
    val meridian: String,
    val yi: List<String>,
    val ji: List<String>,
    val detail: String,
    val adviceYi: String,
    val adviceJi: String,
) {
    val tag: String get() = "${meridian}经当令，五行属$element"
}

object WellnessSchedule {
    private val list = listOf(
        WellnessShichen(
            "zi", "子时", "23点–01点", "23:00–01:00", "水", "胆",
            listOf("宜安睡养胆", "宜静心"), listOf("忌熬夜", "忌进食"),
            "子时为胆经当令，胆主决断。此时宜进入睡眠，让阳气初生，熬夜最伤胆气。",
            "宜安静入睡，保护初生阳气。", "忌熬夜、剧烈用脑。",
        ),
        WellnessShichen(
            "chou", "丑时", "01点–03点", "01:00–03:00", "土", "肝",
            listOf("宜熟睡养肝", "宜深睡"), listOf("忌饮酒", "忌熬夜"),
            "丑时为肝经当令，肝主藏血。熟睡有助于肝脏修复与藏血，长期熬夜易面色晦暗。",
            "宜保持熟睡，让肝脏得到充足能量。", "忌饮酒、熬夜。",
        ),
        WellnessShichen(
            "yin", "寅时", "03点–05点", "03:00–05:00", "木", "肺",
            listOf("宜深度睡眠", "宜保暖"), listOf("忌早起晨练", "忌受凉"),
            "寅时为肺经当令，人体气血开始重新分配，宜处于深度睡眠并注意保暖。",
            "宜保持深度睡眠，注意保暖。", "忌过早起床晨练。",
        ),
        WellnessShichen(
            "mao", "卯时", "05点–07点", "05:00–07:00", "木", "大肠",
            listOf("宜喝温水", "宜排便"), listOf("忌久卧", "忌憋便"),
            "卯时为大肠经当令，喝杯温水有助于排便与排毒，养成晨起排便的习惯。",
            "宜喝温水、按时排便。", "忌久卧、憋便。",
        ),
        WellnessShichen(
            "chen", "辰时", "07点–09点", "07:00–09:00", "土", "胃",
            listOf("宜吃早餐", "宜温热饮食"), listOf("忌空腹", "忌生冷"),
            "辰时为胃经当令，是吃早餐、营养吸收最快的时间，宜温热、清淡。",
            "宜按时吃温热早餐。", "忌空腹、生冷。",
        ),
        WellnessShichen(
            "si", "巳时", "09点–11点", "09:00–11:00", "火", "脾",
            listOf("宜多喝水", "宜缓慢饮"), listOf("忌辛辣", "忌燥热"),
            "巳时为脾经当令，宜慢慢喝水，让脾脏保持活跃，是工作学习的黄金时段。",
            "宜多喝水、缓慢饮。", "忌辛辣燥热。",
        ),
        WellnessShichen(
            "wu", "午时", "11点–13点", "11:00–13:00", "火", "心",
            listOf("宜适度午睡", "宜静心"), listOf("忌剧烈运动", "忌情绪激动"),
            "午时为心经当令，适度午睡对养心大有好处，不宜剧烈运动或情绪激动。",
            "宜适度午睡、静心养神。", "忌剧烈运动、情绪激动。",
        ),
        WellnessShichen(
            "wei", "未时", "13点–15点", "13:00–15:00", "土", "小肠",
            listOf("宜处理杂事", "宜慢走"), listOf("忌午睡过长", "忌剧烈运动"),
            "未时为小肠经当令，小肠主受盛化物、分清泌浊。此时小肠正吸收午餐营养，宜静养、多喝水，帮助营养输布与代谢废物排出。若吃油腻或辛辣食物，会增加小肠负担，导致消化不良、湿气堆积。此时别乱跑乱动，坐下来歇会儿，多喝温水，帮小肠“分拣”得更顺畅。不然小肠会“忙不过来”，容易拉肚子、肚子痛。",
            "宜消化午餐、梳理思虑。", "忌剧烈运动、油腻辛辣。",
        ),
        WellnessShichen(
            "shen", "申时", "15点–17点", "15:00–17:00", "金", "膀胱",
            listOf("宜多喝水", "宜适当活动"), listOf("忌憋尿", "忌久坐"),
            "申时为膀胱经当令，是身体排毒与补水的时段，宜多喝水、适当走动。",
            "宜多喝水、适当活动。", "忌憋尿、久坐。",
        ),
        WellnessShichen(
            "you", "酉时", "17点–19点", "17:00–19:00", "金", "肾",
            listOf("宜休息", "宜按摩肾经"), listOf("忌过劳", "忌大量饮水"),
            "酉时为肾经当令，宜注意休息，不宜过劳，可轻柔按摩肾经。",
            "宜休息、按摩肾经。", "忌过劳、大量饮水。",
        ),
        WellnessShichen(
            "xu", "戌时", "19点–21点", "19:00–21:00", "土", "心包",
            listOf("宜散步", "宜心情舒畅"), listOf("忌晚餐过饱", "忌情绪波动"),
            "戌时为心包经当令，晚饭后散步有助于消化与护心，保持心情舒畅。",
            "宜散步、保持心情舒畅。", "忌晚餐过饱、情绪波动。",
        ),
        WellnessShichen(
            "hai", "亥时", "21点–23点", "21:00–23:00", "水", "三焦",
            listOf("宜泡脚", "宜早睡"), listOf("忌多喝水", "忌熬夜"),
            "亥时为三焦经当令，睡前泡脚有助于排寒助眠，宜尽早入睡。",
            "宜泡脚、尽早入睡。", "忌多喝水、熬夜。",
        ),
    )

    fun all(): List<WellnessShichen> = list

    fun ordinalOf(hour: Int): Int = ((hour + 1) / 2) % 12

    fun at(hour: Int): WellnessShichen = list[ordinalOf(hour)]
}

/** 每秒刷新的当前时间，用于表盘与卡片。 */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            val ms = System.currentTimeMillis()
            delay(1000L - (ms % 1000L))
            now = LocalDateTime.now()
        }
    }
    return now
}

/**
 * 官方 `ShiliWellnessDialView` 的 Compose 复刻。
 *
 * 绘制顺序/比例/角度逐项照抄：
 * - outer 铺满；selected 内缩 0.07971015 / 0.84057975，按时辰 ordinal×30° 旋转；
 * - body 同 inner；wuxing 偏移 0.2768116 / 0.4463768；
 * - hour/minute/second 指针 rect 偏移 0.3115942 / 0.3768116，绕外圆中心旋转；
 *   角度分别为 (h+m/60)*15°、m*6°、s*6°（24 小时制表盘）。
 */
@Composable
fun WellnessDial(
    size: Dp,
    now: LocalDateTime,
    periodOrdinal: Int,
    modifier: Modifier = Modifier,
) {
    val outer = ImageBitmap.imageResource(R.drawable.shili_wellness_dial_outer)
    val selected = ImageBitmap.imageResource(R.drawable.shili_wellness_dial_selected)
    val body = ImageBitmap.imageResource(R.drawable.shili_wellness_dial_body)
    val wuxing = ImageBitmap.imageResource(R.drawable.shili_wellness_dial_wuxing)
    val hourHand = ImageBitmap.imageResource(R.drawable.shili_wellness_dial_hour)
    val minuteHand = ImageBitmap.imageResource(R.drawable.shili_wellness_dial_minute)
    val secondHand = ImageBitmap.imageResource(R.drawable.shili_wellness_dial_second)

    Canvas(modifier.size(size)) {
        val side = minOf(this.size.width, this.size.height)
        if (side <= 0f) return@Canvas
        val left = rint((this.size.width - side) / 2f)
        val top = rint((this.size.height - side) / 2f)
        val outerRect = Rect(left, top, left + side, top + side)

        fun relative(offset: Float, ratio: Float): Rect {
            val o = rint(outerRect.width * offset)
            val s = rint(outerRect.width * ratio)
            return Rect(outerRect.left + o, outerRect.top + o, outerRect.left + o + s, outerRect.top + o + s)
        }

        fun draw(bitmap: ImageBitmap, rect: Rect) {
            drawImage(
                image = bitmap,
                dstOffset = IntOffset(rect.left.toInt(), rect.top.toInt()),
                dstSize = IntSize(rect.width.toInt(), rect.height.toInt()),
                filterQuality = FilterQuality.Low,
            )
        }

        val pivot = outerRect.center
        draw(outer, outerRect)
        val inner = relative(0.07971015f, 0.84057975f)
        rotate(degrees = periodOrdinal * 30f, pivot = pivot) { draw(selected, inner) }
        draw(body, inner)
        draw(wuxing, relative(0.2768116f, 0.4463768f))

        val hour = now.hour
        val minute = now.minute
        val second = now.second + now.nano / 1_000_000_000f
        val minuteF = minute + second / 60f
        val hand = relative(0.3115942f, 0.3768116f)
        rotate(degrees = (hour + minuteF / 60f) * 15f, pivot = pivot) { draw(hourHand, hand) }
        rotate(degrees = minuteF * 6f, pivot = pivot) { draw(minuteHand, hand) }
        rotate(degrees = second * 6f, pivot = pivot) { draw(secondHand, hand) }
    }
}
