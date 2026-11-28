package app.wannianli.ui.weather

import android.app.Activity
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.wannianli.R
import app.wannianli.weather.AnomalyDefense
import app.wannianli.weather.WeatherAnomaly
import app.wannianli.weather.WeeklyAnomaly

/**
 * 「异常天气详情」页：1:1 对齐官方 `WeatherAnomalyActivity`（`activity_weather_anomaly.xml`）。
 *
 * 参数全部来自反编译资源（360dp 宽设备，560dpi）：
 *
 * - 页面底色 `@color/color_4F9DFF`（`activity_weather_anomaly.xml:2`）；
 * - 标题栏高 `@dimen/common_len_96px` = 46dp，返回键左右 padding
 *   `@dimen/common_len_18px` = 8dp（ImageView 自带 18px padding），标题 42px = 20sp 粗体白；
 * - 头图 `big_icon_img` 42px = 20dp，圆角 5dp，左边距 32px = 15dp；
 * - 描述 42px = 20sp 粗体白、单行；详情 30px = 14sp、`white_80`、上边距 15dp、
 *   左右 14dp、最多 4 行；
 * - 防御建议 RecyclerView 4 列，左右 margin 19px = 8.5dp、上 15dp；
 *   每个 item 高 290px = 138dp、黑 7% 圆角 6dp、图标 45dp 圆形、文案 28px = 13sp 白色；
 * - 「本周其他异常天气」32px = 15sp 粗体，右侧「查看更多」28px = 13sp、`white_60`；
 * - 本周异常 3 列，item 同样 138dp 高，数值 50px = 24sp 粗体 + 「次」14sp、名称 14sp。
 *
 * 官方广告位（`WeatherBigAdLayout`）按项目「不做广告」的既定范围跳过，其余布局与交互保持一致。
 */
@Composable
fun WeatherAnomalyScreen(anomaly: WeatherAnomaly, onBack: () -> Unit) {
    // 蓝底页面：状态栏图标用白色（官方 Theme.Translucent + 蓝底）
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val old = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { old?.let { controller?.isAppearanceLightStatusBars = it } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AnomalyBlue)
            .statusBarsPadding(),
    ) {
        AnomalyTopBar(onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = 20.dp, bottom = 32.dp),
        ) {
            AnomalyHeader(anomaly)
            DefenseGrid(anomaly.defenses)
            if (anomaly.weekly.isNotEmpty()) {
                WeeklySection(anomaly.weekly, anomaly.url)
            }
        }
    }
}

private val AnomalyBlue = Color(0xFF4F9DFF)
private val White80 = Color(0xCCFFFFFF)
private val White60 = Color(0x90FFFFFF)
private val Black7 = Color(0x12000000)

@Composable
private fun AnomalyTopBar(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.icon_back),
            contentDescription = "返回",
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 18.dp)
                .size(30.dp)
                .clickable(onClick = onBack),
        )
        Text(
            text = "异常天气详情",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun AnomalyHeader(anomaly: WeatherAnomaly) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(anomalyBigIconRes(anomaly.bigIcon)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(5.dp)),
        )
        Spacer(Modifier.width(15.dp))
        Text(
            text = anomaly.desc,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
    Text(
        text = anomaly.detail,
        color = White80,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 15.dp),
    )
}

@Composable
private fun DefenseGrid(defenses: List<AnomalyDefense>) {
    if (defenses.isEmpty()) return
    Spacer(Modifier.height(15.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.5.dp),
    ) {
        defenses.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { item ->
                    DefenseCell(item, Modifier.weight(1f))
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DefenseCell(item: AnomalyDefense, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(horizontal = 8.5.dp)
            .height(138.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Black7),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(13.dp))
            Box(
                modifier = Modifier
                    .size(45.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(item.icon, fontSize = 20.sp)
            }
            Spacer(Modifier.height(13.dp))
            Text(
                text = item.suggests.joinToString("\n"),
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun WeeklySection(weekly: List<WeeklyAnomaly>, url: String) {
    Spacer(Modifier.height(15.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "本周其他异常天气",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.weight(1f))
        if (url.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("查看更多", color = White60, fontSize = 13.sp)
                Spacer(Modifier.width(2.5.dp))
                Image(
                    painter = painterResource(R.drawable.home_icon_arrow_small),
                    contentDescription = null,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(15.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
    ) {
        weekly.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { item ->
                    WeeklyCell(item, Modifier.weight(1f))
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun WeeklyCell(item: WeeklyAnomaly, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(horizontal = 9.dp)
            .height(138.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Black7),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(13.dp))
            Image(
                painter = painterResource(anomalyWeeklyIconRes(item.icon)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(45.dp),
            )
            Spacer(Modifier.height(2.5.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "${item.value}",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(2.5.dp))
                Text("次", color = Color.White, fontSize = 14.sp)
            }
            Spacer(Modifier.height(1.25.dp))
            Text(
                text = item.name,
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
