package app.wannianli.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * 彩云天气客户端（Caiyun Weather API v2.6）。
 *
 * 原版「中华万年历」的天气数据来自彩云；本工程此前用和风，24h 模块的数值/逐小时 AQI
 * 与官方存在天然差异。这里按用户提供的 token 接入彩云：
 *
 * - 只负责 **实时 + 24 小时 + 实时空气质量**（24h 卡片和顶部 hero 所需）；
 * - 15 日/生活指数/预警仍由和风提供（彩云 v2.6 的 daily 有 skycon/life_index，
 *   但字段与现有 `DailyForecast` 差异较大，本轮不做全量替换）；
 * - 任何失败（含 429 限流）都返回 null，由仓库回退到和风。
 *
 * 彩云要求 `longitude,latitude`，所以构造时注入一个城市 ID → 经纬度的解析器
 * （复用和风 GeoAPI 的缓存）。
 */
class CaiyunClient(
    private val token: String,
    private val coordinates: suspend (String) -> Pair<Double, Double>?,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://api.caiyunapp.com"
        const val API_VERSION = "v2.6"
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** 一次彩云调用拿到的三块数据；hourly 为空时调用方应回退和风。 */
    data class CaiyunWeather(
        val now: WeatherNow,
        val hourly: List<HourlyForecast>,
        val air: AirQuality?,
        /** 彩云当日最高/最低；用于把「今天」的日高低温对齐 24h 同源数据。 */
        val todayMax: Int? = null,
        val todayMin: Int? = null,
        /** 彩云时区下的当前小时键（`yyyy-MM-ddTHH`），用于本地历史对齐。 */
        val nowKey: String? = null,
    )

    suspend fun load(cityId: String): CaiyunWeather? {
        if (token.isBlank()) return null
        val (lat, lon) = coordinates(cityId) ?: return null
        val url = "$baseUrl/$API_VERSION/$token/$lon,$lat/weather" +
            "?alert=false&dailysteps=1&hourlysteps=24&lang=zh_CN&unit=metric"
        val body = fetch(url)
        val dto = json.decodeFromString<CaiyunResponse>(body)
        if (dto.status != "ok") return null
        val result = dto.result ?: return null
        val realtime = result.realtime
        val hourly = parseHourly(result.hourly) ?: return null
        if (hourly.isEmpty()) return null

        val first = hourly.first()
        val rtSky = realtime?.skycon ?: "UNKNOWN"
        val now = WeatherNow(
            temp = realtime?.temperature?.roundToInt() ?: first.temp,
            feelsLike = realtime?.apparentTemperature?.roundToInt() ?: first.temp,
            text = skyconText(rtSky),
            icon = skyconCode(rtSky),
            windDir = windDirection(realtime?.wind?.direction ?: 0.0),
            windScale = windLevel(realtime?.wind?.speed).toString(),
            windSpeed = ((realtime?.wind?.speed ?: 0.0) * 3.6).roundToInt(),
            humidity = ((realtime?.humidity ?: 0.0) * 100).roundToInt(),
            pressure = ((realtime?.pressure ?: 0.0) / 100.0).roundToInt(),
            visibility = realtime?.visibility?.roundToInt() ?: 0,
            obsTime = formatObsTime(dto.serverTimeValue, dto.timezone),
        )
        val air = realtime?.airQuality?.let { aq ->
            val aqi = aq.aqi?.chn ?: -1
            if (aqi < 0) null else AirQuality(
                aqi = aqi,
                category = aq.description?.chn?.takeIf { it.isNotBlank() } ?: aqiCategory(aqi),
                pm25 = aq.pm25 ?: -1,
                pm10 = aq.pm10 ?: -1,
            )
        }
        val today = result.daily?.temperature?.firstOrNull()
        return CaiyunWeather(
            now = now,
            hourly = hourly,
            air = air,
            todayMax = today?.max?.roundToInt(),
            todayMin = today?.min?.roundToInt(),
            nowKey = localHourKey(dto.serverTime, dto.tzshift ?: 28_800),
        )
    }

    /**
     * 拉取「过去一天 + 今天」的逐小时历史（彩云 `dailystart=-1`）。
     *
     * 只在本地历史缺最近 2 小时时调用；返回结果会并入历史缓存，之后靠正常预报
     * 随时间自然沉淀，不再重复请求。
     */
    suspend fun loadHistory(cityId: String): List<HourlyForecast> {
        if (token.isBlank()) return emptyList()
        val (lat, lon) = coordinates(cityId) ?: return emptyList()
        val url = "$baseUrl/$API_VERSION/$token/$lon,$lat/hourly" +
            "?dailystart=-1&hourlysteps=48&lang=zh_CN&unit=metric"
        val body = fetch(url)
        val dto = json.decodeFromString<CaiyunResponse>(body)
        if (dto.status != "ok") return emptyList()
        // 历史接口一次给「过去一天 + 今天」，不能按普通预报截 24 条。
        return parseHourly(dto.result?.hourly, limit = 48).orEmpty()
    }

    private fun parseHourly(hourly: CaiyunHourly?, limit: Int = 24): List<HourlyForecast>? {
        if (hourly == null) return null
        val temps = hourly.temperature.orEmpty()
        if (temps.isEmpty()) return emptyList()
        val skycons = hourly.skycon.orEmpty()
        val winds = hourly.wind.orEmpty()
        val precs = hourly.precipitation.orEmpty()
        val aqis = hourly.airQuality?.aqi.orEmpty()
        return temps.take(limit).mapIndexedNotNull { i, t ->
            val dt = t.datetime ?: return@mapIndexedNotNull null
            if (dt.length < 16) return@mapIndexedNotNull null
            val hour = dt.substring(11, 13).toIntOrNull() ?: return@mapIndexedNotNull null
            val sky = skycons.getOrNull(i)?.value ?: "UNKNOWN"
            val wind = winds.getOrNull(i)
            val aqi = aqis.getOrNull(i)?.value?.chn ?: -1
            HourlyForecast(
                hour = hour,
                timeLabel = "%02d:00".format(hour),
                temp = t.value?.roundToInt() ?: 0,
                text = skyconText(sky),
                icon = skyconCode(sky),
                pop = precs.getOrNull(i)?.probability ?: 0,
                windScale = windLevel(wind?.speed).toString(),
                aqi = aqi,
                aqiCategory = if (aqi >= 0) aqiCategory(aqi) else "",
                timeKey = dt.take(13),
            )
        }
    }

    private suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        httpClient.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) throw IOException("Caiyun HTTP ${response.code}")
            text
        }
    }

    // ------------------------------------------------------------------ 映射

    private fun skyconText(sky: String): String = when (sky.uppercase()) {
        "CLEAR_DAY", "CLEAR_NIGHT" -> "晴"
        "PARTLY_CLOUDY_DAY", "PARTLY_CLOUDY_NIGHT" -> "多云"
        "CLOUDY" -> "阴"
        "LIGHT_HAZE", "MODERATE_HAZE", "HEAVY_HAZE" -> "霾"
        "LIGHT_RAIN" -> "小雨"
        "MODERATE_RAIN" -> "中雨"
        "HEAVY_RAIN" -> "大雨"
        "STORM_RAIN" -> "暴雨"
        "FOG" -> "雾"
        "LIGHT_SNOW" -> "小雪"
        "MODERATE_SNOW" -> "中雪"
        "HEAVY_SNOW" -> "大雪"
        "STORM_SNOW" -> "暴雪"
        "DUST" -> "浮尘"
        "SAND" -> "扬沙"
        "WIND" -> "大风"
        else -> "未知"
    }

    /** 映射到和风 icon code，复用现有 `WeatherArt` 的原版天气图标表。 */
    private fun skyconCode(sky: String): String = when (sky.uppercase()) {
        "CLEAR_DAY" -> "100"
        "CLEAR_NIGHT" -> "150"
        "PARTLY_CLOUDY_DAY" -> "101"
        "PARTLY_CLOUDY_NIGHT" -> "151"
        "CLOUDY" -> "104"
        "LIGHT_HAZE", "MODERATE_HAZE", "HEAVY_HAZE" -> "502"
        "LIGHT_RAIN" -> "305"
        "MODERATE_RAIN" -> "306"
        "HEAVY_RAIN" -> "307"
        "STORM_RAIN" -> "310"
        "FOG" -> "501"
        "LIGHT_SNOW" -> "400"
        "MODERATE_SNOW" -> "401"
        "HEAVY_SNOW" -> "402"
        "STORM_SNOW" -> "403"
        "DUST" -> "503"
        "SAND" -> "504"
        "WIND", "UNKNOWN" -> "999"
        else -> "999"
    }

    private fun windDirection(degrees: Double): String {
        val dirs = arrayOf("北风", "东北风", "东风", "东南风", "南风", "西南风", "西风", "西北风")
        val d = ((degrees % 360.0) + 360.0) % 360.0
        val index = (((d + 22.5) / 45.0).toInt()) % 8
        return dirs[index]
    }

    /** 米/秒 → 蒲福风级（显示为「N级」）。 */
    private fun windLevel(speed: Double?): Int {
        val s = speed ?: return 0
        return when {
            s < 0.3 -> 0
            s < 1.6 -> 1
            s < 3.4 -> 2
            s < 5.5 -> 3
            s < 8.0 -> 4
            s < 10.8 -> 5
            s < 13.9 -> 6
            s < 17.2 -> 7
            s < 20.8 -> 8
            s < 24.5 -> 9
            s < 28.5 -> 10
            s < 32.7 -> 11
            else -> 12
        }
    }

    private fun aqiCategory(aqi: Int): String = when {
        aqi <= 50 -> "优"
        aqi <= 100 -> "良"
        aqi <= 150 -> "轻度污染"
        aqi <= 200 -> "中度污染"
        aqi <= 300 -> "重度污染"
        else -> "严重污染"
    }

    private fun localHourKey(epochSeconds: Long?, shiftSeconds: Int): String? {
        if (epochSeconds == null) return null
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        c.timeInMillis = epochSeconds * 1000L + shiftSeconds * 1000L
        return "%04d-%02d-%02dT%02d".format(
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH) + 1,
            c.get(Calendar.DAY_OF_MONTH),
            c.get(Calendar.HOUR_OF_DAY),
        )
    }

    private fun formatObsTime(serverTime: Long?, timezone: String?): String {        val calendar = Calendar.getInstance(TimeZone.getTimeZone(timezone ?: "Asia/Shanghai"))
        if (serverTime != null) calendar.timeInMillis = serverTime * 1000L
        return "%04d-%02d-%02dT%02d:%02d".format(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
        )
    }

    // ------------------------------------------------------------------ DTO

    @Serializable
    private data class CaiyunResponse(
        val status: String? = null,
        @SerialName("server_time") val serverTime: Long? = null,
        val tzshift: Int? = null,
        val timezone: String? = null,
        val result: CaiyunResult? = null,
    ) {
        val serverTimeValue: Long? get() = serverTime
    }

    @Serializable
    private data class CaiyunResult(
        val realtime: CaiyunRealtime? = null,
        val hourly: CaiyunHourly? = null,
        val daily: CaiyunDaily? = null,
    )

    @Serializable
    private data class CaiyunRealtime(
        val temperature: Double? = null,
        val humidity: Double? = null,
        val skycon: String? = null,
        val visibility: Double? = null,
        val pressure: Double? = null,
        @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
        val wind: CaiyunWind? = null,
        @SerialName("air_quality") val airQuality: CaiyunAir? = null,
    )

    @Serializable
    private data class CaiyunWind(
        val speed: Double? = null,
        val direction: Double? = null,
    )

    @Serializable
    private data class CaiyunAir(
        val pm25: Int? = null,
        val pm10: Int? = null,
        val aqi: CaiyunAqi? = null,
        val description: CaiyunDescription? = null,
    )

    @Serializable
    private data class CaiyunAqi(val chn: Int? = null)

    @Serializable
    private data class CaiyunDescription(val chn: String? = null)

    @Serializable
    private data class CaiyunHourly(
        val temperature: List<CaiyunValue>? = null,
        val skycon: List<CaiyunSkycon>? = null,
        val wind: List<CaiyunHourlyWind>? = null,
        val precipitation: List<CaiyunPrecipitation>? = null,
        @SerialName("air_quality") val airQuality: CaiyunHourlyAir? = null,
    )

    @Serializable
    private data class CaiyunDaily(
        val temperature: List<CaiyunTemperatureRange>? = null,
    )

    @Serializable
    private data class CaiyunTemperatureRange(
        val max: Double? = null,
        val min: Double? = null,
    )

    @Serializable
    private data class CaiyunValue(
        val datetime: String? = null,
        val value: Double? = null,
    )

    @Serializable
    private data class CaiyunSkycon(
        val datetime: String? = null,
        val value: String? = null,
    )

    @Serializable
    private data class CaiyunHourlyWind(
        val datetime: String? = null,
        val speed: Double? = null,
        val direction: Double? = null,
    )

    @Serializable
    private data class CaiyunPrecipitation(
        val datetime: String? = null,
        val probability: Int? = null,
    )

    @Serializable
    private data class CaiyunHourlyAir(
        val aqi: List<CaiyunAqiValue>? = null,
    )

    @Serializable
    private data class CaiyunAqiValue(
        val datetime: String? = null,
        val value: CaiyunAqi? = null,
    )
}
