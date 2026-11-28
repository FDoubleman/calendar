package app.wannianli.weather

import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 真实接口联调（默认跳过）。
 *
 * 运行方式：
 * ```
 * ./gradlew :core:weather:test -PliveApi=true -PqweatherKey=<你的 key>
 * ```
 * 会真实请求和风天气，校验各接口的解析结果，不写入任何缓存。
 */
class QWeatherLiveTest {

    private val live: Boolean = System.getProperty("liveApi") == "true"
    private val key: String = System.getProperty("qweatherKey").orEmpty()

    @Test
    fun `真实接口全链路`() {
        assumeTrue("未开启 liveApi 或未提供 key", live && key.isNotBlank())
        val client = QWeatherClient(key)
        val repo = WeatherRepository(client)
        runBlocking {
            val city = City.BEIJING
            val snapshot = repo.load(city, force = true)

            println("城市: ${snapshot.city.fullName}")
            println("实时: ${snapshot.now.temp}° ${snapshot.now.text} ${snapshot.now.windDir}${snapshot.now.windScale}级 湿度${snapshot.now.humidity}%")
            println("24h: ${snapshot.hourly.size} 条, 首条 ${snapshot.hourly.first()}")
            println("15d: ${snapshot.daily.size} 天, 首日 ${snapshot.daily.first()}")
            println("指数: ${snapshot.indices.size} 项 -> ${snapshot.indices.take(4).map { it.name }}")
            println("空气: ${snapshot.air}")
            println("预警: ${snapshot.warnings.size} 条")

            assertTrue(snapshot.now.temp in -60..60)
            assertEquals(24, snapshot.hourly.size)
            assertTrue(snapshot.daily.size >= 3)
            assertTrue(snapshot.indices.size >= 6)
            assertTrue(snapshot.air != null && snapshot.air!!.aqi >= 0)

            val found = repo.searchCity("海淀")
            println("搜索「海淀」-> $found")
            assertTrue(found.any { it.name.contains("海淀") })
        }
    }
}
