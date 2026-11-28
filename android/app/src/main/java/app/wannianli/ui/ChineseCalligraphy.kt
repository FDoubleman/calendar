package app.wannianli.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import app.wannianli.R

/**
 * 官方 `iconfont.ttf`（`common/helper/d.b()`）里的农历书法字形。
 *
 * 官方「十月二十」「未时」等大字并不是普通中文字体，而是把农历/时辰字符映射到
 * 字体私有区（U+E684–U+E812）的书法字形。这里做同样的映射，保证大字笔形与官方一致。
 */
val CalligraphyFont = FontFamily(Font(R.font.iconfont))

private val GLYPHS: Map<Char, Char> = mapOf(
    '正' to '\uE687',
    '一' to '\uE694',
    '二' to '\uE69F',
    '三' to '\uE69A',
    '四' to '\uE68D',
    '五' to '\uE690',
    '六' to '\uE695',
    '七' to '\uE698',
    '八' to '\uE6AD',
    '九' to '\uE6A4',
    '十' to '\uE68B',
    '月' to '\uE685',
    '冬' to '\uE6B2',
    '腊' to '\uE6A7',
    '闰' to '\uE699',
    '初' to '\uE6B0',
    '廿' to '\uE6AC',
    '年' to '\uE812',
    '子' to '\uE6B3',
    '丑' to '\uE6B4',
    '寅' to '\uE6B5',
    '卯' to '\uE6B6',
    '辰' to '\uE6B7',
    '巳' to '\uE6B8',
    '午' to '\uE6B9',
    '未' to '\uE6BA',
    '申' to '\uE6BB',
    '酉' to '\uE6BC',
    '戌' to '\uE6A9',
    '亥' to '\uE6AB',
    '时' to '\uE69E',
)

/** 把普通农历/时辰文本转成官方书法字体私有区字符串；未收录字符原样保留。 */
fun calligraphy(text: String): String = buildString {
    for (ch in text) append(GLYPHS[ch] ?: ch)
}
