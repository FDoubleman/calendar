package app.wannianli.weather

import app.wannianli.lunar.SolarDate

/**
 * 15 日预报的数据窗口 —— 逐行对应原版 `cn.etouch.ecalendar.tools.weather.WeatherTrendView.m()`：
 *
 * ```java
 * int iH = h(a1Var.D);                    // 今天在接口 15 日数组里的下标
 * this.f23099w.clear();
 * if (iH == -1) { this.f23099w.addAll(a1Var.D); }
 * else {
 *     int i13 = Math.max(iH - 1, 0);      // 从「昨天」开始（接口首条通常就是昨天）
 *     this.f23099w.addAll(a1Var.D.subList(i13, a1Var.D.size()));
 *     if (this.f23099w.size() < 6) {      // 不足 6 列时退化为接口最后 6 天
 *         if (a1Var.D.size() > 6) this.f23099w.addAll(a1Var.D.subList(size - 6, size));
 *         else this.f23099w.addAll(a1Var.D);
 *     }
 * }
 * ```
 *
 * 和风 15d 从今天开始（没有昨天），列表自然变成「今天 → 今天+14」，与原版 `iH == 0` 的
 * 分支结果一致；若能补到昨天，则与接口 `forecast15`（16 条，昨天开头）完全一致。
 */
object TrendDays {

    fun build(raw: List<DailyForecast>, today: SolarDate): List<DailyForecast> {
        if (raw.isEmpty()) return raw
        val todayIndex = raw.indexOfFirst { it.date == today }
        if (todayIndex < 0) return raw
        val start = (todayIndex - 1).coerceAtLeast(0)
        val window = raw.subList(start, raw.size).toList()
        if (window.size >= 6) return window
        return if (raw.size > 6) raw.subList(raw.size - 6, raw.size).toList() else raw.toList()
    }

    /** 今天在窗口里的下标（-1 表示窗口里没有今天，此时不画「今天」高亮）。 */
    fun todayIndex(days: List<DailyForecast>, today: SolarDate): Int =
        days.indexOfFirst { it.date == today }
}
