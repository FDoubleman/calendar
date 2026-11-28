package app.wannianli.weather

import app.wannianli.lunar.SolarDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 「异常天气详情」数据推导单测。
 *
 * 对应官方 `WeatherAnomalyBean` 的字段：desc/detail/defenses/weekly_anomaly。
 */
class WeatherAnomalyTest {

    private val base = SolarDate(2026, 11, 28)

    private fun day(
        offset: Int,
        max: Int = 8,
        min: Int = -2,
        wind: String = "3-4",
        precip: Double = 0.0,
        text: String = "晴",
    ) = DailyForecast(
        date = base.plusDays(offset),
        tempMax = max,
        tempMin = min,
        textDay = text,
        iconDay = "100",
        textNight = text,
        iconNight = "150",
        windDirDay = "北风",
        windScaleDay = wind,
        sunrise = "07:00",
        sunset = "17:00",
        moonrise = "",
        moonset = "",
        moonPhase = "",
        uvIndex = 2,
        humidity = 40,
        precip = precip,
    )

    private fun snapshot(
        warnings: List<WeatherWarning>,
        daily: List<DailyForecast>,
    ) = WeatherSnapshot(
        city = City("101190101", "南京", "江苏省", "南京"),
        now = WeatherNow(2, 0, "晴", "100", "北风", "3", 5, 40, 1020, 20, "2026-11-28T21:00+08:00"),
        hourly = emptyList(),
        daily = daily,
        indices = emptyList(),
        air = null,
        warnings = warnings,
        updateTimeMillis = 0L,
    )

    private fun coldWave() = WeatherWarning(
        title = "江苏省气象台发布寒潮蓝色预警",
        severity = "Blue",
        text = "受冷空气影响，48 小时最低气温将下降 8～9℃。",
        type = "1004",
        typeName = "寒潮",
        level = "蓝色",
        severityColor = "Blue",
        sender = "江苏省气象台",
    )

    @Test
    fun `预警转换成官方异常详情字段`() {
        val anomalies = WeatherAnomalyBuilder.from(
            snapshot(listOf(coldWave()), listOf(day(0), day(1, min = -9), day(2, min = -10))),
        )
        assertEquals(1, anomalies.size)
        val a = anomalies.first()
        assertEquals("江苏省气象台发布寒潮蓝色预警", a.desc)
        assertEquals("受冷空气影响，48 小时最低气温将下降 8～9℃。", a.detail)
        assertEquals("寒潮蓝色预警", a.shortDesc)
        assertEquals("cold", a.icon)
        assertTrue(a.defenses.isNotEmpty(), "防御建议不能为空")
        assertTrue(a.defenses.all { it.suggests.isNotEmpty() })
        val low = a.weekly.firstOrNull { it.name == "低温" }
        assertEquals(2, low?.value, "未来 7 天有 2 天最低温 ≤ -8℃")
    }

    @Test
    fun `周异常只统计未来七天并给出次数`() {
        val daily = listOf(
            day(0, wind = "6-7"),
            day(1, wind = "7-8"),
            day(2, precip = 3.2, text = "中雨"),
            day(3, precip = 0.4, text = "小雨"),
            day(4, max = 36, text = "晴"),
            day(5, text = "霾"),
            day(6, wind = "2-3"),
            // 第 8 天不再计入「本周」
            day(7, max = 38, min = -15, wind = "9-10", precip = 20.0, text = "霾"),
        )
        val weekly = WeatherAnomalyBuilder.from(snapshot(listOf(coldWave()), daily)).first().weekly
        assertEquals(2, weekly.first { it.name == "大风" }.value)
        assertEquals(2, weekly.first { it.name == "降水" }.value)
        assertEquals(1, weekly.first { it.name == "高温" }.value)
        assertEquals(0, weekly.firstOrNull { it.name == "低温" }?.value ?: 0)
        assertEquals(1, weekly.first { it.name == "雾霾" }.value)
    }

    @Test
    fun `没有预警时不生成异常入口`() {
        val anomalies = WeatherAnomalyBuilder.from(snapshot(emptyList(), listOf(day(0))))
        assertTrue(anomalies.isEmpty())
    }

    @Test
    fun `缺少 typeName 时从标题兜底识别`() {
        val warning = WeatherWarning(
            title = "北京市气象台发布大风黄色预警信号",
            severity = "Yellow",
            text = "预计阵风 8 级。",
        )
        val a = WeatherAnomalyBuilder.from(snapshot(listOf(warning), listOf(day(0)))).first()
        assertEquals("大风黄色预警", a.shortDesc)
        assertEquals("wind", a.icon)
    }

    @Test
    fun `快照磁盘缓存可完整往返`() {
        var raw: String? = null
        val store = WeatherStore(readRaw = { raw }, writeRaw = { raw = it })
        val original = snapshot(
            listOf(coldWave()),
            listOf(day(0), day(1, min = -9)),
        )
        store.save(original)
        val restored = store.load()
        assertTrue(restored != null)
        assertEquals(original.city, restored!!.city)
        assertEquals(original.now, restored.now)
        assertEquals(original.daily, restored.daily)
        assertEquals(original.warnings, restored.warnings)
        assertNull(store.load()?.takeIf { it.warnings.isEmpty() })
    }
}
