package app.wannianli.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 设计 token —— 取自官方 APK 的 `res/values/colors.xml` 与截图采样。
 *
 * 官方主色：`i0.B` / `R.color.color_d03d3d = #D03D3D`（`i0.java:87`、`colors.xml:910`），
 * 顶栏、Tab 选中胶囊、今日描边都用它；`i0.A = #D03F3F` 用于周末日号。
 *
 * **深色模式**：所有颜色都是 `get()`，读取 [isDark] 状态；主题里切换 [isDark] 会让
 * 全界面自动重组，无需在每个页面写两套色值。
 */
object AppColor {

    /** 由主题在组合期写入；变化会触发所有读取颜色的 Composable 重组。 */
    var isDark by mutableStateOf(false)

    // 品牌色（深色下略微提亮，保证在深底上的对比度）
    /** 官方默认主题红：`i0.B` / `color_d03d3d = #D03D3D`（sources/…/common/i0.java:87、colors.xml:910）。 */
    val Primary: Color get() = if (isDark) Color(0xFFB5433C) else Color(0xFFD03D3D)
    val PrimaryDark: Color get() = if (isDark) Color(0xFF8E332E) else Color(0xFFA83C37)
    val Accent: Color get() = if (isDark) Color(0xFFE4554B) else Color(0xFFD03D3D)
    val AccentSoft: Color get() = if (isDark) Color(0xFFE3705A) else Color(0xFFD64E2F)

    val FestivalGreen: Color get() = if (isDark) Color(0xFF4FC46F) else Color(0xFF24A44F)
    val SolarTermRed: Color get() = if (isDark) Color(0xFFFF6B6B) else Color(0xFFEB3C3C)
    val WeekendRed: Color get() = if (isDark) Color(0xFFE9695F) else Color(0xFFD03F3F)

    val TextPrimary: Color get() = if (isDark) Color(0xFFE9E9E9) else Color(0xFF222222)

    /** 月历格公历号：官方 `color_gongli = #000000`（深色模式取浅色）。 */
    val MonthDay: Color get() = if (isDark) Color(0xFFE9E9E9) else Color(0xFF000000)

    /** 月历格农历小字：官方 `color_nongli = #000000`。 */
    val MonthLunar: Color get() = if (isDark) Color(0xFFA0A0A0) else Color(0xFF000000)

    /** 星期行：官方 `WeekTitleView` 用 `gray5 = #333333`（11dp）。 */
    val WeekTitle: Color get() = if (isDark) Color(0xFFB0B0B0) else Color(0xFF333333)
    val TextSecondary: Color get() = if (isDark) Color(0xFFA0A0A0) else Color(0xFF8A8A8A)
    val TextTertiary: Color get() = if (isDark) Color(0xFF6E6E6E) else Color(0xFFB5B5B5)
    /** 非本月：官方 `argb(38,0,0,0)`（#000 15%）叠白 ≈ #D9D9D9。 */
    val OutOfMonth: Color get() = if (isDark) Color(0xFF4A4A4A) else Color(0xFFD9D9D9)

    val PageBg: Color get() = if (isDark) Color(0xFF121212) else Color(0xFFF6F6F6)
    val CardBg: Color get() = if (isDark) Color(0xFF1E1E1E) else Color(0xFFFFFFFF)
    val WarmCardBg: Color get() = if (isDark) Color(0xFF2A2019) else Color(0xFFFDF6EE)
    val WarmCardBorder: Color get() = if (isDark) Color(0xFF3A2E24) else Color(0xFFF2E3D2)
    val Divider: Color get() = if (isDark) Color(0xFF2C2C2C) else Color(0xFFEDEDED)

    /**
     * 底部 Tab 栏顶部细线：官方 `layout_main_tab.xml` 的 `tab_line_view`
     * （`layout_height="1px"`、`@color/color_e6e6e6` = #E6E6E6）。
     */
    val TabBarLine: Color get() = if (isDark) Color(0xFF2C2C2C) else Color(0xFFE6E6E6)

    val YiGreen: Color get() = if (isDark) Color(0xFF5FD07E) else Color(0xFF3E9B56)
    val JiRed: Color get() = if (isDark) Color(0xFFE9695F) else Color(0xFFC94A3F)
    val YiBg: Color get() = if (isDark) Color(0xFF1B2B1F) else Color(0xFFEAF6EC)
    val JiBg: Color get() = if (isDark) Color(0xFF2E1C1A) else Color(0xFFFBEDEB)
}

object AppDimen {
    val TabBarHeight = 56.dp
    val TitleBarHeight = 48.dp
    val CardRadius = 14.dp
    val PillRadius = 18.dp

    /** 月历格基准行高（5 行月份）：官方 `MONTH_HEIGHT=320dp` → 5 行 64dp。 */
    val MonthRowHeight = 64.dp

    /**
     * 月历区固定高度：对齐官方 `MyMonthView`（月历区恒为 320dp，行高 = 区高 / 行数）。
     * 取 5 行基准，5 行月保持原样、6 行月压缩，翻月时下方卡片不跳动。
     */
    val MonthAreaHeight = MonthRowHeight * 5
}
