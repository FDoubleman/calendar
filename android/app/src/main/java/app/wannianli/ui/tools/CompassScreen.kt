package app.wannianli.ui.tools

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import kotlin.math.cos
import kotlin.math.sin

/**
 * 罗盘：读取设备方向传感器，指针指向正北，并叠加当日「财神 / 喜神 / 福神」方位。
 *
 * 对应官方 `CompassActivity` / `CompassView`（见 docs/03 §1.5）。
 * 无方向传感器的设备会显示提示并保持静止指北。
 */
@Composable
fun CompassScreen(date: SolarDate, onBack: () -> Unit) {
    val context = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(0f) }
    var hasSensor by remember { mutableFloatStateOf(1f) }

    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotation = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ORIENTATION)
        if (sm == null || rotation == null) {
            hasSensor = 0f
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                        val rm = FloatArray(9)
                        SensorManager.getRotationMatrixFromVector(rm, event.values)
                        val orientation = FloatArray(3)
                        SensorManager.getOrientation(rm, orientation)
                        azimuth = ((Math.toDegrees(orientation[0].toDouble()) + 360) % 360).toFloat()
                    } else {
                        azimuth = (event.values[0] + 360) % 360
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sm.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
            onDispose { sm.unregisterListener(listener) }
        }
    }

    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    val directionName = remember(azimuth) { bearingName(azimuth) }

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
            Text("罗盘", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(40.dp))
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "${date.year}年${date.month}月${date.day}日 · ${detail.day.lunarDisplay}",
                fontSize = 12.sp,
                color = AppColor.TextSecondary,
            )
            Spacer(Modifier.height(16.dp))

            Box(modifier = Modifier.size(280.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val r = size.minDimension / 2 - 6

                    // 外圈
                    drawCircle(AppColor.WarmCardBorder, radius = r, center = center, style = Stroke(3f))
                    drawCircle(AppColor.WarmCardBorder, radius = r * 0.72f, center = center, style = Stroke(1.5f))

                    // 刻度随设备转动
                    rotate(-azimuth * 1f, center) {
                        repeat(72) { i ->
                            val angle = Math.toRadians(i * 5.0 - 90)
                            val long = i % 6 == 0
                            val outer = Offset(
                                center.x + (r * cos(angle)).toFloat(),
                                center.y + (r * sin(angle)).toFloat(),
                            )
                            val inner = Offset(
                                center.x + (r * (if (long) 0.88f else 0.93f) * cos(angle)).toFloat(),
                                center.y + (r * (if (long) 0.88f else 0.93f) * sin(angle)).toFloat(),
                            )
                            drawLine(
                                color = if (long) AppColor.Accent.copy(alpha = 0.55f) else AppColor.WarmCardBorder,
                                start = inner,
                                end = outer,
                                strokeWidth = if (long) 2.5f else 1.2f,
                            )
                        }
                    }

                    // 固定指针（始终指向屏幕上方的「北」表示手机朝向读数）
                    drawLine(
                        color = AppColor.Accent,
                        start = Offset(center.x, center.y - r * 0.7f),
                        end = Offset(center.x, center.y + r * 0.18f),
                        strokeWidth = 5f,
                    )
                    drawCircle(AppColor.Accent, radius = 6f, center = center)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "%d°".format(azimuth.toInt()),
                        fontSize = 30.sp,
                        color = AppColor.TextPrimary,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(directionName, fontSize = 15.sp, color = AppColor.Accent)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (hasSensor == 1f) "转动手机看方向" else "该设备无方向传感器",
                        fontSize = 10.sp,
                        color = AppColor.TextTertiary,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppDimen.CardRadius))
                    .background(AppColor.CardBg)
                    .padding(vertical = 14.dp),
            ) {
                listOf(
                    "财神" to detail.directions.caiShen,
                    "喜神" to detail.directions.xiShen,
                    "福神" to detail.directions.fuShen,
                    "阳贵" to detail.directions.yangGui,
                ).forEach { (name, dir) ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(name, fontSize = 11.sp, color = AppColor.TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text(dir, fontSize = 14.sp, color = AppColor.AccentSoft)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "把手机平放，指针方向即当前朝向；上方红色指针为「北」的参考方向。",
                fontSize = 10.sp,
                color = AppColor.TextTertiary,
            )
        }
    }
}

/** 0° = 正北，顺时针。 */
private fun bearingName(azimuth: Float): String {
    val names = arrayOf("正北", "东北", "正东", "东南", "正南", "西南", "正西", "西北")
    val index = (((azimuth + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
    return names[index]
}
