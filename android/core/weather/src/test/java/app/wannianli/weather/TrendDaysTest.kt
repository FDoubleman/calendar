package app.wannianli.weather

import app.wannianli.lunar.SolarDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 15 日窗口逻辑单测，对应原版 `WeatherTrendView.m()` 的三个分支：
 * 从「昨天」开始、找不到今天时用原数组、不足 6 列时退化为最后 6 天。
 */
class TrendDaysTest {

    private val today = SolarDate(2026, 11, 29)

    private fun day(offset: Int) = DailyForecast(
        date = today.plusDays(offset),
        tempMax = 10 + offset,
        tempMin = offset,
        textDay = "晴",
        iconDay = "100",
        textNight = "晴",
        iconNight = "150",
        windDirDay = "北风",
        windScaleDay = "1-3",
        sunrise = "07:00",
        sunset = "17:00",
        moonrise = "",
        moonset = "",
        moonPhase = "",
        uvIndex = 1,
        humidity = 30,
        precip = 0.0,
    )

    @Test
    fun `starts from yesterday when the list has it`() {
        // 和原版接口一致：昨天 .. 今天+14（16 条）
        val raw = (-1..14).map { day(it) }
        val window = TrendDays.build(raw, today)
        assertEquals(16, window.size)
        assertEquals(today.plusDays(-1), window.first().date)
        assertEquals(1, TrendDays.todayIndex(window, today))
    }

    @Test
    fun `starts from today when yesterday is missing`() {
        // 和风 15d：今天 .. 今天+14（15 条），等价于原版 iH == 0 分支
        val raw = (0..14).map { day(it) }
        val window = TrendDays.build(raw, today)
        assertEquals(15, window.size)
        assertEquals(today, window.first().date)
        assertEquals(0, TrendDays.todayIndex(window, today))
    }

    @Test
    fun `keeps list unchanged when today is absent`() {
        val raw = (3..9).map { day(it) }
        val window = TrendDays.build(raw, today)
        assertEquals(7, window.size)
        assertEquals(today.plusDays(3), window.first().date)
        assertEquals(-1, TrendDays.todayIndex(window, today))
    }

    @Test
    fun `falls back to last six days when the window is shorter than six`() {
        // 只有今天 + 2 天：原版会取接口数组最后 6 天
        val raw = (-3..2).map { day(it) }
        val window = TrendDays.build(raw, today)
        assertEquals(6, window.size)
        assertEquals(today.plusDays(-3), window.first().date)
        assertEquals(3, TrendDays.todayIndex(window, today))
    }
}
