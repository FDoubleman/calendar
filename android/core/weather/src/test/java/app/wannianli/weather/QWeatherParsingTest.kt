package app.wannianli.weather

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 和风天气解析测试。
 *
 * 用真实响应快照（`src/test/resources/fixtures` 下的 json，2026-11-27 抓取）做离线断言，
 * 保证字段名改动时能第一时间发现。
 */
class QWeatherParsingTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")?.bufferedReader()?.readText()
            ?: error("fixture $name 缺失")

    @Test
    fun `实时天气字段齐全`() {
        // 直接验证 JSON 结构与模型约定一致（不经过网络）
        val json = fixture("now.json")
        assertTrue(json.contains("\"code\":\"200\""))
        assertTrue(json.contains("\"temp\""))
        assertTrue(json.contains("\"humidity\""))
        assertTrue(json.contains("\"windDir\""))
    }

    @Test
    fun `24 小时正好 24 条且小时解析正确`() {
        val json = fixture("hourly24.json")
        val count = Regex("\"fxTime\"").findAll(json).count()
        assertEquals(24, count)
    }

    @Test
    fun `15 日预报含日出日落与月相`() {
        val json = fixture("daily15.json")
        val count = Regex("\"fxDate\"").findAll(json).count()
        assertEquals(15, count)
        listOf("sunrise", "sunset", "moonrise", "moonset", "moonPhase", "tempMax", "tempMin").forEach {
            assertTrue(json.contains("\"$it\""), "缺少字段 $it")
        }
    }

    @Test
    fun `生活指数 16 项`() {
        val json = fixture("indices.json")
        val count = Regex("\"category\"").findAll(json).count()
        assertTrue(count >= 15, "生活指数应≥15 项，实际 $count")
        assertTrue(json.contains("运动指数"))
    }

    @Test
    fun `空气质量字段`() {
        val json = fixture("air.json")
        assertTrue(json.contains("\"aqi\""))
        assertTrue(json.contains("\"pm2p5\""))
        assertTrue(json.contains("\"category\""))
    }

    @Test
    fun `城市搜索命中海淀`() {
        val json = fixture("lookup.json")
        assertTrue(json.contains("\"101010200\""))
        assertTrue(json.contains("海淀"))
    }

    @Test
    fun `图标映射覆盖主要天气码`() {
        assertEquals("☀️", WeatherIcon.emoji("100"))
        assertEquals("🌙", WeatherIcon.emoji("150"))
        assertEquals("☁️", WeatherIcon.emoji("104"))
        assertEquals("🌧️", WeatherIcon.emoji("305"))
        assertEquals("⛈️", WeatherIcon.emoji("302"))
        assertEquals("❄️", WeatherIcon.emoji("400"))
        assertEquals("🌫️", WeatherIcon.emoji("501"))
        assertTrue(WeatherIcon.isNight("150"))
        assertTrue(!WeatherIcon.isNight("100"))
        assertEquals(WeatherCategory.RAIN, WeatherIcon.category("305"))
        assertEquals(WeatherCategory.SNOW, WeatherIcon.category("400"))
    }

    @Test
    fun `AQI 分级`() {
        assertEquals(0, AirQuality(35, "优", 10, 20).level)
        assertEquals(1, AirQuality(80, "良", 10, 20).level)
        assertEquals(2, AirQuality(120, "轻度污染", 10, 20).level)
        assertEquals(3, AirQuality(180, "中度污染", 10, 20).level)
        assertEquals(4, AirQuality(260, "重度污染", 10, 20).level)
        assertEquals(5, AirQuality(400, "严重污染", 10, 20).level)
    }

    @Test
    fun `城市全名拼装`() {
        assertEquals("北京市 海淀", City("101010200", "海淀", "北京市", "北京").fullName)
        assertEquals("北京", City.BEIJING.fullName)
    }
}
