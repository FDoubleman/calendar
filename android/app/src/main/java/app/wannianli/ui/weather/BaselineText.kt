package app.wannianli.ui.weather

import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 与原生 TextView 基线对齐的文本。
 *
 * Compose 的 `Text` 在同一个固定行盒里算出的基线比 TextView 低 2–7px（同一字体、同一字号；
 * 例：15sp/71px 行盒，TextView 基线 56，Compose 61）。天气 15 日卡和单日弹窗是按
 * TextView 的 px 位置逐行复刻的，这里在首次布局后用 `onTextLayout` 读出实际基线，
 * 再用 `offset` 把整段文字上移到 TextView 的基线：
 *
 * - `includeFontPadding = true`  → 基线 = `-fontMetrics.top`
 * - `includeFontPadding = false` → 基线 = `-fontMetrics.ascent`
 *
 * 只影响绘制位置，不改变测量尺寸；偏移量稳定后不会重复触发重组。
 */
@Composable
internal fun BaselineText(
    text: String,
    style: TextStyle,
    includeFontPadding: Boolean,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    softWrap: Boolean = true,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    adjust: Dp = Dp.Unspecified,
    fixedShift: Dp? = null,
    factor: Float = 1f,
) {
    val density = LocalDensity.current
    val weight = style.fontWeight
    val typeface = remember(weight) {
        when {
            weight == null -> Typeface.DEFAULT
            weight.weight >= 600 -> Typeface.DEFAULT_BOLD
            weight.weight >= 500 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else -> Typeface.DEFAULT
        }
    }
    val paint = remember(style.fontSize, typeface) {
        Paint().apply {
            textSize = with(density) { style.fontSize.toPx() }
            this.typeface = typeface
        }
    }
    val wantBaseline = remember(paint, includeFontPadding) {
        val fm = paint.fontMetricsInt
        (if (includeFontPadding) -fm.top else -fm.ascent).toFloat()
    }

    var shiftPx by remember(wantBaseline) { mutableFloatStateOf(0f) }
    Text(
        text = text,
        style = style,
        modifier = modifier.offset { IntOffset(0, shiftPx.roundToInt()) },
        maxLines = maxLines,
        softWrap = softWrap,
        overflow = overflow,
        textAlign = textAlign ?: TextAlign.Unspecified,
        onTextLayout = { result ->
            // factor：自动高度行盒（弹窗）里 Compose 与 TextView 的高度差会让基线差
            // 表现为「计算差的一半」（Roboto/vivo Sans 实测都是 0.5 倍），
            // 卡片固定行盒则用 1 倍。
            val target = if (fixedShift != null) {
                with(density) { fixedShift.toPx() }
            } else {
                val extra = if (adjust != Dp.Unspecified) with(density) { adjust.toPx() } else 0f
                -(result.firstBaseline - wantBaseline) * factor + extra
            }
            if (abs(shiftPx - target) > 0.01f) shiftPx = target
        },
    )
}
