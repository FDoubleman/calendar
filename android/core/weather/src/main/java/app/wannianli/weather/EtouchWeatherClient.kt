package app.wannianli.weather

import app.wannianli.lunar.SolarDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 原版天气接口（`v2-zhwnlapi.etouch.cn/Ecalender/api/sign/weather`），**仅用于补齐逐日 AQI**。
 *
 * 背景：原版 15 日卡的 AQI 徽标来自 `forecast15[i].aqi`（16 天，含昨天）；和风免费套餐只有
 * `/v7/air/5d`（5 天）与 `airquality/v1/daily`（3 天），无法覆盖 16 天。这里按原版接口取
 * `forecast15` 的 `aqi`，正好与原版卡片一致；接口失败时静默回退和风 5 日。
 *
 * 注意：该接口是原版 App 的第三方私有接口（无鉴权、硬编码 app_key），仅作为本地还原的
 * 数据补齐；正式发布时应替换为有授权的逐日空气质量服务。城市 id 与和风 LocationID 一致
 * （如北京 101010100），不一致的城市会请求失败并回退。
 */
class EtouchWeatherClient(
    private val appKey: String = DEFAULT_APP_KEY,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    private val http: OkHttpClient = defaultHttpClient()

    companion object {
        const val DEFAULT_APP_KEY = "99817749"
        const val DEFAULT_BASE_URL = "https://v2-zhwnlapi.etouch.cn"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** 返回 `日期 → AQI`（原版 forecast15，通常 16 条：昨天 + 今天 + 14 天）。 */
    suspend fun aqiByDate(cityId: String, today: SolarDate): Map<SolarDate, Int> =
        withContext(Dispatchers.IO) {
            val url = (baseUrl + "/Ecalender/api/sign/weather").toHttpUrl().newBuilder()
                .addQueryParameter("app_key", appKey)
                .addQueryParameter("citykey", cityId)
                .addQueryParameter(
                    "date",
                    "%04d%02d%02d".format(today.year, today.month, today.day),
                )
                .addQueryParameter("pic_ver", "4")
                .addQueryParameter("alarm_ver", "2")
                .build()
            val body = runCatching {
                http.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyMap()
                    resp.body?.string().orEmpty()
                }
            }.getOrNull() ?: return@withContext emptyMap()
            if (body.isBlank()) return@withContext emptyMap()

            val dto = runCatching { json.decodeFromString<Response>(body) }.getOrNull()
                ?: return@withContext emptyMap()
            dto.forecast15.orEmpty().mapNotNull { item ->
                val date = parseDate(item.date) ?: return@mapNotNull null
                val aqi = runCatching { item.aqi?.jsonPrimitive?.content?.toInt() }.getOrNull()
                    ?: return@mapNotNull null
                if (aqi < 0) return@mapNotNull null
                date to aqi
            }.toMap()
        }

    private fun parseDate(text: String?): SolarDate? {
        if (text == null || text.length < 8) return null
        val y = text.substring(0, 4).toIntOrNull() ?: return null
        val m = text.substring(4, 6).toIntOrNull() ?: return null
        val d = text.substring(6, 8).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return SolarDate(y, m, d)
    }

    @Serializable
    private data class Response(
        val forecast15: List<ForecastDto>? = null,
    )

    @Serializable
    private data class ForecastDto(
        val date: String? = null,
        val aqi: JsonElement? = null,
    )
}
