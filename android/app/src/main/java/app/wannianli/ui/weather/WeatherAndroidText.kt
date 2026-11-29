package app.wannianli.ui.weather

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 直接用原生 TextView 渲染的文字。
 *
 * Compose 的粗体在 vivo Sans 上比 TextView 的 `Typeface.DEFAULT_BOLD` 明显更重
 * （「15日预报」同字号同位置：暗像素 7671 vs 5994，+28%），中文字形宽度也多 2–4px。
 * 15 日卡的标题、白天/夜间天气是原版固定样式的粗体，改用 TextView 后与反编译布局完全一致。
 */
@Composable
internal fun AndroidTextView(
    text: String,
    sizeSp: Float,
    color: Color,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    includeFontPadding: Boolean = true,
    gravity: Int = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
    heightDp: Dp? = null,
) {
    AndroidView(
        factory = { ctx ->
            TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                this.includeFontPadding = includeFontPadding
                this.gravity = gravity
                setTextColor(color.toArgb())
                this.text = text
            }
        },
        update = { tv ->
            tv.text = text
            tv.setTextColor(color.toArgb())
            tv.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tv.includeFontPadding = includeFontPadding
            tv.gravity = gravity
        },
        modifier = if (heightDp != null) modifier.height(heightDp) else modifier,
    )
}

/**
 * AQI 徽标：原版就是「TextView 本体 = 圆角徽标」（`tv_text` / `tvWeatherDayAqi`），
 * gravity=center、10sp 白字、圆角 5dp。
 *
 * 用原生 TextView 复刻后，文字在 17dp 高徽标里的垂直位置与 TextView 的 gravity=center
 * 完全一致（Compose Text 在 vivo 上会低 3px）。
 */
@Composable
internal fun AqiBadgeView(
    level: Int,
    label: String,
    modifier: Modifier = Modifier,
    height: Dp = 17.dp,
    width: Dp? = null,
    minWidth: Dp? = null,
    paddingHorizontal: Dp = 0.dp,
) {
    AndroidView(
        factory = { ctx ->
            TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTextColor(0xFFFFFFFF.toInt())
                includeFontPadding = true
                gravity = Gravity.CENTER
                text = label
                val dm = ctx.resources.displayMetrics
                val pad = (paddingHorizontal.value * dm.density).roundToInt()
                setPadding(pad, 0, pad, 0)
                if (minWidth != null) {
                    minimumWidth = (minWidth.value * dm.density).roundToInt()
                }
                background = GradientDrawable().apply {
                    cornerRadius = 5f * dm.density
                    setColor(aqiColor(level).toArgb())
                }
            }
        },
        update = { tv ->
            tv.text = label
            (tv.background as? GradientDrawable)?.setColor(aqiColor(level).toArgb())
        },
        modifier = buildList {
            add(modifier.height(height))
            if (width != null) add(Modifier.width(width))
        }.reduce { a, b -> a.then(b) },
    )
}
