package app.wannianli.ui.wellness

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.calendar.ShichenMoment
import app.wannianli.ui.calendar.currentShichen
import app.wannianli.ui.common.shareText
import app.wannianli.ui.theme.AppColor
import org.json.JSONArray
import java.time.LocalTime

/**
 * 时历养生：官方 `ShiliWellnessActivity` 的核心版式。
 *
 * - 表盘六层素材全部取自 APK（`shili_wellness_dial_*`）
 * - 十二时辰养生文案取自 APK `assets/health_time.json`，短句沿用官方卡片「未时 / 清小肠」
 * - 宜忌按官方页面固定为每侧两条
 */
@Composable
fun WellnessScreen(
    date: SolarDate = AppContainer.today(),
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val now = remember(tick) { LocalTime.now() }
    val shichen = remember(tick) { currentShichen(now) }
    val period = remember(shichen.name) { WellnessData.periodOf(context, shichen.name) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1_000)
            tick++
        }
    }

    val today = AppContainer.today()
    val day = remember(today) { AppContainer.almanac.detailOf(today).day }
    val hourBranch = ((now.hour + 1) / 2) % 12
    val hourGanzhi = app.wannianli.lunar.LunarEngine.GAN[(day.dayGanIndex * 2 + hourBranch) % 10] +
        app.wannianli.lunar.LunarEngine.ZHI[hourBranch] + "时"

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFFFAE9D3)),
    ) {
        WellnessTopBar(
            onBack = onBack,
            onShare = {
                val text = "【时历养生】${day.ganzhi.year}年 ${day.ganzhi.month}月 ${day.ganzhi.day}日 " +
                    "${shichen.name} ${shichen.range}\n" +
                    "宜：${period.yi.joinToString("、")}\n忌：${period.ji.joinToString("、")}\n" +
                    period.detail
                context.shareText(text, "时历养生")
            },
        )

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(12.dp))
            ClockBar(day.ganzhi.year, day.ganzhi.month, day.ganzhi.day, hourGanzhi, now)
            Spacer(Modifier.height(18.dp))
            WellnessDial(now)
            Spacer(Modifier.height(20.dp))
            YiJiCard(shichen, period)
            Spacer(Modifier.height(10.dp))
            AdviceCard(period)
            Spacer(Modifier.height(22.dp))
            RecommendDivider()
            Spacer(Modifier.height(12.dp))
            Text(
                text = "内容取自《中华万年历》时历养生资料，仅供日常参考，不能替代医疗建议。",
                fontSize = 10.sp,
                color = Color(0xFFB49771),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun WellnessTopBar(onBack: () -> Unit, onShare: () -> Unit) {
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
        Text("时历养生", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Text(
            "分享",
            color = Color.White,
            fontSize = 14.sp,
            modifier = Modifier.clickable(onClick = onShare),
        )
    }
}

@Composable
private fun ClockBar(
    year: String,
    month: String,
    day: String,
    shichen: String,
    now: LocalTime,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFFFF2E0))
            .border(1.dp, Color(0xFFE7CDAB), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${year}年 ${month}月 ${day}日 $shichen",
            fontSize = 14.sp,
            color = Color(0xFF53140A),
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        TimeCell(now.hour.toString().padStart(2, '0'))
        Text(":", fontSize = 14.sp, color = Color(0xFF53140A), modifier = Modifier.padding(horizontal = 2.dp))
        TimeCell(now.minute.toString().padStart(2, '0'))
        Text(":", fontSize = 14.sp, color = Color(0xFF53140A), modifier = Modifier.padding(horizontal = 2.dp))
        TimeCell(now.second.toString().padStart(2, '0'))
    }
}

@Composable
private fun TimeCell(text: String) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xFFFFE1BB)),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 14.sp, color = Color(0xFF53140A)) }
}

@Composable
private fun WellnessDial(now: LocalTime) {
    val hourAngle = ((now.hour % 12) + now.minute / 60f) * 30f
    val minuteAngle = now.minute * 6f
    val secondAngle = now.second * 6f
    // 当前时辰的 2 小时扇区中心；表盘 0 点在正上方，每小时 15°
    val selectedAngle = (now.hour % 24) * 15f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.wellness_dial_outer),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painter = painterResource(R.drawable.wellness_dial_selected),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(28.dp).rotate(selectedAngle),
        )
        Image(
            painter = painterResource(R.drawable.wellness_dial_body),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(28.dp),
        )
        Image(
            painter = painterResource(R.drawable.wellness_dial_wuxing),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(0.48f),
        )
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2f
            fun hand(angle: Float, length: Float, color: Color, width: Float) {
                val rad = Math.toRadians((angle - 90f).toDouble())
                drawLine(
                    color = color,
                    start = c,
                    end = Offset(
                        x = c.x + (r * length * kotlin.math.cos(rad)).toFloat(),
                        y = c.y + (r * length * kotlin.math.sin(rad)).toFloat(),
                    ),
                    strokeWidth = width,
                    cap = StrokeCap.Round,
                )
            }
            hand(hourAngle, 0.20f, Color(0xFF4A2412), 7.dp.toPx())
            hand(minuteAngle, 0.30f, Color(0xFF4A2412), 4.dp.toPx())
            hand(secondAngle, 0.34f, Color(0xFFF26B21), 2.dp.toPx())
            drawCircle(Color(0xFF4A2412), radius = 5.dp.toPx(), center = c)
            drawCircle(Color(0xFFFFF2E0), radius = 2.dp.toPx(), center = c)
        }
    }
}

@Composable
private fun YiJiCard(shichen: ShichenMoment, period: WellnessPeriod) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFFFF2E0))
            .border(1.dp, Color(0xFFE7CDAB), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        Text(
            text = "${shichen.name} ${shichen.range}",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFA1301F),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.wellness_badge_yi),
                        contentDescription = "宜",
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Column {
                        period.yi.forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF09924D)))
                                Spacer(Modifier.width(6.dp))
                                Text(item, fontSize = 13.sp, color = Color(0xFF53140A))
                            }
                            Spacer(Modifier.height(3.dp))
                        }
                    }
                }
            }
            Box(Modifier.width(1.dp).height(40.dp).background(Color(0x1ABD7D34)))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.wellness_badge_ji),
                        contentDescription = "忌",
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Column {
                        period.ji.forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFFC81F16)))
                                Spacer(Modifier.width(6.dp))
                                Text(item, fontSize = 13.sp, color = Color(0xFF53140A))
                            }
                            Spacer(Modifier.height(3.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdviceCard(period: WellnessPeriod) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFFFF2E0))
            .border(1.dp, Color(0xFFE7CDAB), RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("时辰养生建议", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA1301F))
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp))
                    .background(Color(0x14A1301F))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = period.tag,
                    fontSize = 10.sp,
                    color = Color(0xFFA1301F),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = period.detail,
            fontSize = 14.sp,
            color = Color(0xFF53140A),
            lineHeight = 23.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "宜：${period.detailYi}",
            fontSize = 13.sp,
            color = Color(0xFF3E7D4A),
            lineHeight = 21.sp,
        )
        Text(
            text = "忌：${period.detailJi}",
            fontSize = 13.sp,
            color = Color(0xFFB23B2E),
            lineHeight = 21.sp,
        )
    }
}

@Composable
private fun RecommendDivider() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.wellness_line_left),
            contentDescription = null,
            modifier = Modifier.height(7.dp).weight(1f),
        )
        Text(
            "十二时辰养生",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFA1301F),
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Image(
            painter = painterResource(R.drawable.wellness_line_right),
            contentDescription = null,
            modifier = Modifier.height(7.dp).weight(1f),
        )
    }
}

// ------------------------------------------------------------------ 数据

data class WellnessPeriod(
    val name: String,
    val range: String,
    val action: String,
    val detail: String,
    val detailYi: String,
    val detailJi: String,
    val tag: String,
    val yi: List<String>,
    val ji: List<String>,
)

object WellnessData {

    private var loaded = false
    private var raw: Map<String, WellnessPeriod> = emptyMap()

    private val fallback = mapOf(
        "子时" to WellnessPeriod("子时", "23:00-01:00", "养胆", "此时胆经当令，宜进入睡眠，让阳气初生。", "宜安静入睡，保护初生阳气。", "忌熬夜、剧烈用脑。", "胆经当令，五行属水", listOf("宜安睡养胆", "宜静心"), listOf("忌熬夜", "忌进食")),
        "丑时" to WellnessPeriod("丑时", "01:00-03:00", "养肝", "此时肝经当令，熟睡有助于肝脏修复与藏血。", "宜保持熟睡，让肝脏得到充足能量。", "忌饮酒、熬夜。", "肝经当令，五行属土", listOf("宜熟睡养肝", "宜深睡"), listOf("忌饮酒", "忌熬夜")),
        "寅时" to WellnessPeriod("寅时", "03:00-05:00", "养肺", "肺经当令，人体气血开始重新分配，宜处于深度睡眠。", "宜保持深度睡眠，注意保暖。", "忌过早起床晨练。", "肺经当令，五行属木", listOf("宜深度睡眠", "宜保暖"), listOf("忌早起晨练", "忌受凉")),
        "卯时" to WellnessPeriod("卯时", "05:00-07:00", "通大肠", "大肠经当令，喝杯温水有助于排便与排毒。", "宜喝温水、按时排便。", "忌久卧、憋便。", "大肠经当令，五行属木", listOf("宜喝温水", "宜排便"), listOf("忌久卧", "忌憋便")),
        "辰时" to WellnessPeriod("辰时", "07:00-09:00", "养胃", "胃经当令，是吃早餐、营养吸收最快的时间。", "宜按时吃温热早餐。", "忌空腹、生冷。", "胃经当令，五行属土", listOf("宜吃早餐", "宜温热饮食"), listOf("忌空腹", "忌生冷")),
        "巳时" to WellnessPeriod("巳时", "09:00-11:00", "养脾", "脾经当令，宜慢慢喝水，让脾脏保持活跃。", "宜多喝水、缓慢饮。", "忌辛辣燥热。", "脾经当令，五行属火", listOf("宜多喝水", "宜缓慢饮"), listOf("忌辛辣", "忌燥热")),
        "午时" to WellnessPeriod("午时", "11:00-13:00", "养心", "心经当令，适度午睡对养心大有好处。", "宜适度午睡、静心养神。", "忌剧烈运动、情绪激动。", "心经当令，五行属火", listOf("宜适度午睡", "宜静心"), listOf("忌剧烈运动", "忌情绪激动")),
        "未时" to WellnessPeriod("未时", "13:00-15:00", "清小肠", "未时为小肠经当令，小肠主受盛化物、分清泌浊。此时小肠正吸收午餐营养，宜静养、多喝水，帮助营养输布与代谢废物排出。", "宜消化午餐、梳理思虑。", "忌剧烈运动、油腻辛辣。", "小肠经当令，五行属土", listOf("宜消化午餐", "宜梳理思虑"), listOf("忌剧烈运动", "忌油腻辛辣")),
        "申时" to WellnessPeriod("申时", "15:00-17:00", "通膀胱", "膀胱经当令，是身体排毒与补水的时段。", "宜多喝水、适当活动。", "忌憋尿、久坐。", "膀胱经当令，五行属金", listOf("宜多喝水", "宜适当活动"), listOf("忌憋尿", "忌久坐")),
        "酉时" to WellnessPeriod("酉时", "17:00-19:00", "固肾", "肾经当令，宜注意休息，不宜过劳。", "宜休息、按摩肾经。", "忌过劳、大量饮水。", "肾经当令，五行属金", listOf("宜休息", "宜按摩肾经"), listOf("忌过劳", "忌大量饮水")),
        "戌时" to WellnessPeriod("戌时", "19:00-21:00", "护心包", "心包经当令，晚饭后散步有助于消化与护心。", "宜散步、保持心情舒畅。", "忌晚餐过饱、情绪波动。", "心包经当令，五行属土", listOf("宜散步", "宜心情舒畅"), listOf("忌晚餐过饱", "忌情绪波动")),
        "亥时" to WellnessPeriod("亥时", "21:00-23:00", "养三焦", "三焦经当令，睡前泡脚有助于排寒助眠。", "宜泡脚、尽早入睡。", "忌多喝水、熬夜。", "三焦经当令，五行属水", listOf("宜泡脚", "宜早睡"), listOf("忌多喝水", "忌熬夜")),
    )

    fun periodOf(context: Context, name: String): WellnessPeriod {
        if (!loaded) {
            loaded = true
            raw = runCatching { parse(context) }.getOrDefault(emptyMap())
        }
        return raw[name] ?: fallback.getValue(name)
    }

    private fun parse(context: Context): Map<String, WellnessPeriod> {
        val text = context.assets.open("health_time.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val arr = JSONArray(text)
        val result = HashMap<String, WellnessPeriod>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.getString("time_name")
            val fb = fallback.getValue(name)
            result[name] = fb.copy(
                range = normalizeRange(o.optString("time_range", fb.range)),
                detail = o.optString("health_detail", fb.detail),
                detailYi = o.optString("health_yi", fb.detailYi),
                detailJi = o.optString("health_ji", fb.detailJi),
                tag = "${o.optString("health_part", "")}经当令，五行属${elementOf(name)}",
            )
        }
        return result
    }

    private fun normalizeRange(s: String): String {
        val m = Regex("(\\d{1,2})[^\\d]*(\\d{1,2})").find(s) ?: return s
        val a = m.groupValues[1].toInt()
        val b = m.groupValues[2].toInt()
        return "%02d:00-%02d:00".format(a, b)
    }

    private fun elementOf(name: String): String = when (name) {
        "子时", "亥时" -> "水"
        "丑时", "辰时", "未时", "戌时" -> "土"
        "寅时", "卯时" -> "木"
        "巳时", "午时" -> "火"
        else -> "金"
    }
}
