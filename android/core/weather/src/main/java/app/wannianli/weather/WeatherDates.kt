package app.wannianli.weather

import app.wannianli.lunar.SolarDate
import java.util.Calendar

/**
 * 设备本地时区的「今天」。
 *
 * 原版用 `Calendar.getInstance()` 拼 `yyyyMMdd` 去找今天在 15 日列表里的下标
 * （`WeatherTrendView.h()`），这里保持同一口径（不依赖 java.time，minSdk 24 可直接用）。
 */
fun todaySolarDate(clock: () -> Long = { System.currentTimeMillis() }): SolarDate {
    val c = Calendar.getInstance()
    c.timeInMillis = clock()
    return SolarDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}
