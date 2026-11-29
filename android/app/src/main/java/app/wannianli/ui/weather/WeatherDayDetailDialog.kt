package app.wannianli.ui.weather

import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.wannianli.weather.DailyForecast

/**
 * 单日天气详情弹窗 —— 官方 `WeatherOneDayDetailDialog` + `dialog_weather_onedaydetail.xml`。
 *
 * 只在天气页 15 日卡里点击某一天时弹出（原版 `WeatherTrendView.j(i)`）。
 *
 * 尺寸/颜色全部来自反编译资源（本机 3.5x）：
 * - 弹窗宽 `min(315dp, 屏宽 - 2*20dp)`，圆角 20dp，白描边 1dp，
 *   背景竖向渐变 `#ECF6FF → #FFFFFF → #FFFFFF`（`ShapeLinearLayout`），外部 dim 0.6；
 * - 顶部：日期 `M月d日` 17sp 中等、行高 24dp；AQI 徽标 10sp 白字、高 17dp、最小宽 27dp、圆角 5dp、左距 6dp；
 * - 主体两列等宽：图标 64dp / 「白天」13sp 60% / 天气 15sp 中等 / 风 12sp 40% /
 *   24x3dp 分隔条 / 日出（日落）16sp 中等、行高 23dp；
 * - 按钮「好的」16sp 中等、高 51dp、圆角 25dp、底色 `#F0F1F3`，左右 20dp、下 20dp。
 */
// 原版 `dialog_weather_onedaydetail.xml` 的文字样式。
// 注意：fontSize/fontWeight/color 必须并进同一个 style —— 若用 `Text(fontSize=…)` 参数再叠加
// `style`，Compose 会丢掉 style 里的 platformStyle(includeFontPadding=…)，文字在固定行盒里
// 整体下移 4–7px（同设备对照：标题 +6px、日出 +7px、按钮 +7px）。
private val DlgTitleStyle = TextStyle(
    fontSize = 17.sp,
    fontWeight = FontWeight.Medium,
    color = Color(0xFF222222),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)
private val DlgAqiStyle = TextStyle(
    fontSize = 10.sp,
    fontWeight = FontWeight.Medium,
    color = Color.White,
    platformStyle = PlatformTextStyle(includeFontPadding = true),
)
private val DlgLabelStyle = TextStyle(
    fontSize = 13.sp,
    color = Color(0x99222222),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)
private val DlgDescStyle = TextStyle(
    fontSize = 15.sp,
    fontWeight = FontWeight.Medium,
    color = Color(0xFF222222),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)
private val DlgWindStyle = TextStyle(
    fontSize = 12.sp,
    color = Color(0xFF222222).copy(alpha = 0.4f),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)
private val DlgAstroStyle = TextStyle(
    fontSize = 16.sp,
    fontWeight = FontWeight.Medium,
    color = Color(0xFF222222),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)
private val DlgButtonStyle = TextStyle(
    fontSize = 16.sp,
    fontWeight = FontWeight.Medium,
    color = Color(0xFF222222),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/**
 * 弹窗文字额外下移 1.8dp。
 *
 * 弹窗里的 Text 都放在 `height`/`heightIn(min)` 的自动高度行盒里，Compose 的基线修正
 * 会把文字多抬 6–7px（对照：标题/日出/按钮 -7px、白天 -6px）；统一补回 1.8dp（3.5x = 6.3px），
 * 真机实测墨迹与 TextView 基线一致。
 */
private val DLG_ADJUST = 1.8.dp

@Composable
internal fun WeatherDayDetailDialog(day: DailyForecast, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true),
    ) {
        val view = LocalView.current
        DisposableEffect(Unit) {
            val window = (view.parent as? DialogWindowProvider)?.window
            window?.setDimAmount(0.6f)
            window?.setGravity(Gravity.CENTER)
            // Compose 对 usePlatformDefaultWidth=false 默认铺满；这里恢复成 wrap，
            // 让 WindowManager 按原版那样在「状态栏下 + 导航栏上」的可用区域居中。
            view.post {
                window?.setLayout(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                )
            }
            onDispose {}
        }

        val screenW = LocalConfiguration.current.screenWidthDp.dp
        val dialogW = minOf(315.dp, screenW - 40.dp)
        val shape = RoundedCornerShape(20.dp)
        val hasAstro = day.sunrise.isNotBlank() && day.sunset.isNotBlank()

        Column(
            modifier = Modifier
                .width(dialogW)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFFECF6FF),
                        0.5f to Color.White,
                        1f to Color.White,
                    ),
                )
                .border(1.dp, Color.White, shape),
        ) {
            // 标题行：日期 + AQI 徽标
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 15.dp, bottom = 15.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                    BaselineText(
                        text = "${day.date.month}月${day.date.day}日",
                        style = DlgTitleStyle,
                        includeFontPadding = false,
                        adjust = DLG_ADJUST,
                    )
                }
                if (day.aqi >= 0) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .height(17.dp)
                            .widthIn(min = 27.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(aqiColor(day.aqiLevel))
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BaselineText(
                            text = day.aqiLabel,
                            style = DlgAqiStyle,
                            includeFontPadding = true,
                            maxLines = 1,
                            adjust = DLG_ADJUST,
                        )
                    }
                }
            }

            // 主体：白天 / 晚上 两列
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 15.dp, end = 15.dp, bottom = 20.dp),
                verticalAlignment = Alignment.Top,
            ) {
                DayNightColumn(
                    label = "白天",
                    iconRes = WeatherArt.icon(day.iconDay, false),
                    description = "${day.textDay} ${day.tempMax}℃",
                    wind = windText(day.windDirDay, day.windScaleDay),
                    astroLabel = "日出",
                    astroValue = day.sunrise,
                    showAstro = hasAstro,
                    modifier = Modifier.weight(1f),
                )
                DayNightColumn(
                    label = "晚上",
                    iconRes = WeatherArt.icon(day.iconNight, true),
                    description = "${day.textNight} ${day.tempMin}℃",
                    wind = windText(day.windDirNight, day.windScaleNight),
                    astroLabel = "日落",
                    astroValue = day.sunset,
                    showAstro = hasAstro,
                    modifier = Modifier.weight(1f),
                )
            }

            // 底部按钮
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
                    .height(51.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(Color(0xFFF0F1F3))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                BaselineText(
                    text = "好的",
                    style = DlgButtonStyle,
                    includeFontPadding = false,
                    adjust = DLG_ADJUST,
                )
            }
        }
    }
}

@Composable
private fun DayNightColumn(
    label: String,
    iconRes: Int,
    description: String,
    wind: String,
    astroLabel: String,
    astroValue: String,
    showAstro: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.Center) {
            BaselineText(
                text = label,
                style = DlgLabelStyle,
                includeFontPadding = false,
                adjust = DLG_ADJUST,
            )
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 21.dp), contentAlignment = Alignment.Center) {
            BaselineText(
                text = description,
                style = DlgDescStyle,
                includeFontPadding = false,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                adjust = DLG_ADJUST,
            )
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 17.dp), contentAlignment = Alignment.Center) {
            BaselineText(
                text = wind,
                style = DlgWindStyle,
                includeFontPadding = false,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                adjust = DLG_ADJUST,
            )
        }
        Spacer(Modifier.height(10.dp))
        if (showAstro) {
            Box(
                Modifier
                    .size(width = 24.dp, height = 3.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(Color(0xFFE5E6E8)),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(23.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BaselineText(
                    text = astroLabel,
                    style = DlgAstroStyle,
                    includeFontPadding = false,
                    adjust = DLG_ADJUST,
                )
                Spacer(Modifier.width(4.dp))
                BaselineText(
                    text = astroValue,
                    style = DlgAstroStyle,
                    includeFontPadding = false,
                    adjust = DLG_ADJUST,
                )
            }
        }
    }
}
