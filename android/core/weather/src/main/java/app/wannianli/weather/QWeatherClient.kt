package app.wannianli.weather

import app.wannianli.lunar.SolarDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/** 和风天气返回非 200 的 code 时抛出。 */
class QWeatherException(val code: String, message: String) : IOException("和风天气错误 $code: $message")

/**
 * 和风天气客户端（QWeather v7 API）。
 *
 * - 实时：`/v7/weather/now`
 * - 逐小时：`/v7/weather/24h`
 * - 逐日：`/v7/weather/3d|7d|15d`（套餐决定可用天数）
 * - 生活指数：`/v7/indices/1d?type=0`
 * - 空气质量：`/v7/air/now`
 * - 预警：`/v7/warning/now`
 * - 城市搜索：GeoAPI `/v2/city/lookup`
 *
 * 所有方法都是 `suspend`，内部切到 [Dispatchers.IO]；解析用 kotlinx.serialization，
 * 对未知字段与缺省值宽容（和风会按套餐增减字段）。
 */
class QWeatherClient(
    private val key: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val geoBaseUrl: String = DEFAULT_GEO_URL,
) {
    /** OkHttp 实例保持在模块内部，避免把 okhttp 泄漏到调用方（app）的编译类路径。 */
    private val httpClient: OkHttpClient = defaultHttpClient()

    companion object {
        /**
         * 和风的「公共 API Host」。新注册账号会分配专属 Host
         * （形如 `abc123xyz.re.qweatherapi.com`），届时通过构造参数覆盖即可。
         */
        const val DEFAULT_BASE_URL = "https://devapi.qweather.com"
        const val DEFAULT_GEO_URL = "https://geoapi.qweather.com"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    // ------------------------------------------------------------------ 公共 API

    suspend fun now(cityId: String): WeatherNow = request("/v7/weather/now", cityId).let { body ->
        val dto = json.decodeFromString<NowResponse>(body)
        checkCode(dto.code)
        dto.now?.toModel() ?: throw QWeatherException(dto.code ?: "?", "now 为空")
    }

    suspend fun hourly24(cityId: String): List<HourlyForecast> {
        val dto = json.decodeFromString<HourlyResponse>(request("/v7/weather/24h", cityId))
        checkCode(dto.code)
        return dto.hourly.orEmpty().mapNotNull { it.toModel() }
    }

    /**
     * 逐小时空气质量（和风 Air Quality API v1）。
     *
     * 原版 24h 图表的「空气状态轴」用的是接口下发的逐小时 AQI；和风 v7 只给实时 AQI，
     * 因此这里用 v1 的 `airquality/v1/hourly/{lat}/{lon}` 补齐，按本地小时对齐。
     * 任何一步失败都返回空表，24h 图表再回退到实时 AQI（不影响其它天气数据）。
     */
    suspend fun hourlyAir(cityId: String): Map<Int, HourlyAir> {
        val coords = coords(cityId) ?: return emptyMap()
        val url = (baseUrl + "/airquality/v1/hourly/${coords.lat}/${coords.lon}").toHttpUrl().newBuilder()
            .addQueryParameter("key", key)
            .build()
        val dto = json.decodeFromString<AirHourlyResponse>(fetch(url.toString()))
        return dto.hours.orEmpty().mapNotNull { h ->
            val index = h.indexes?.firstOrNull { it.code == "cn-mee" } ?: h.indexes?.firstOrNull()
            val aqi = index?.aqi?.takeIf { it >= 0 } ?: return@mapNotNull null
            val hour = utcToLocalHour(h.forecastTime ?: return@mapNotNull null, coords.offsetMinutes)
                ?: return@mapNotNull null
            hour to HourlyAir(hour, aqi, index.category.orEmpty())
        }.toMap()
    }

    /**
     * 城市 ID → 经纬度（Caiyun 等按 lon,lat 取数的接口用）。
     *
     * 复用 GeoAPI 结果并做进程内缓存；城市搜索里已经带 lat/lon 的结果也走同一缓存路径。
     */
    suspend fun coordinates(cityId: String): Pair<Double, Double>? {
        val c = coords(cityId) ?: return null
        val lat = c.lat.toDoubleOrNull() ?: return null
        val lon = c.lon.toDoubleOrNull() ?: return null
        return lat to lon
    }

    /**
     * 逐日空气质量（`/v7/air/5d`）。
     *
     * 原版 15 日卡的 AQI 徽标来自 `forecast15[i].aqi`（16 天都有）；和风 15d 不含 AQI，
     * 这里用 5 日空气预报补前 5 天，其余日期保持 `-1`（徽标 GONE，与原版空值分支一致）。
     */
    suspend fun airDaily(cityId: String): Map<SolarDate, Int> {
        val dto = runCatching { json.decodeFromString<AirDailyResponse>(request("/v7/air/5d", cityId)) }
            .getOrNull() ?: return emptyMap()
        if (dto.code != "200") return emptyMap()
        return dto.daily.orEmpty().mapNotNull { d ->
            val date = parseSolarDate(d.fxDate) ?: return@mapNotNull null
            val aqi = d.aqi?.toIntOrNull() ?: return@mapNotNull null
            date to aqi
        }.toMap()
    }

    /**
     * 昨天的实况日汇总（`/v7/historical/weather`）。
     *
     * 原版接口的 `forecast15` 首条是昨天，15 日卡因此会多画一列「昨天」；
     * 和风 15d 从今天开始，这里取昨天的实况（最高/最低温、昼/夜天气、风向风力、日出日落）
     * 拼一条 [DailyForecast]，用于补齐原版的「昨天」列。任何失败都返回 null。
     */
    suspend fun historicalDaily(cityId: String, date: SolarDate): DailyForecast? {
        val day = "%04d%02d%02d".format(date.year, date.month, date.day)
        val dto = runCatching {
            json.decodeFromString<HistoricalResponse>(
                request("/v7/historical/weather", cityId, mapOf("date" to day)),
            )
        }.getOrNull() ?: return null
        if (dto.code != "200") return null
        val d = dto.weatherDaily ?: return null
        val hours = dto.weatherHourly.orEmpty()

        fun HistoricalHourDto.hourOfDay(): Int? =
            time?.takeIf { it.length >= 13 }?.substring(11, 13)?.toIntOrNull()

        val dayHours = hours.filter { h -> h.hourOfDay()?.let { it in 8..17 } == true }
        val nightHours = hours.filter { h -> h.hourOfDay()?.let { it >= 20 || it < 6 } == true }

        fun pickWeather(list: List<HistoricalHourDto>): Pair<String, String> {
            val pairs = list.map { it.text.orEmpty() to it.icon.orEmpty() }
                .filter { it.first.isNotBlank() }
            return pairs.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ("" to "")
        }

        fun modeDir(list: List<HistoricalHourDto>): String = list
            .mapNotNull { it.windDir?.takeIf { v -> v.isNotBlank() } }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()

        fun modeScale(list: List<HistoricalHourDto>): String = list
            .mapNotNull { it.windScale?.takeIf { v -> v.isNotBlank() } }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()

        val (dayText, dayIcon) = pickWeather(dayHours.ifEmpty { hours })
        val (nightText, nightIcon) = pickWeather(nightHours.ifEmpty { hours })

        return DailyForecast(
            date = date,
            tempMax = d.tempMax?.toIntOrNull() ?: 0,
            tempMin = d.tempMin?.toIntOrNull() ?: 0,
            textDay = dayText,
            iconDay = dayIcon,
            textNight = nightText,
            iconNight = nightIcon,
            windDirDay = modeDir(dayHours.ifEmpty { hours }),
            windScaleDay = modeScale(dayHours.ifEmpty { hours }),
            sunrise = d.sunrise.orEmpty(),
            sunset = d.sunset.orEmpty(),
            moonrise = d.moonrise.orEmpty(),
            moonset = d.moonset.orEmpty(),
            moonPhase = d.moonPhase.orEmpty(),
            uvIndex = 0,
            humidity = d.humidity?.toIntOrNull() ?: 0,
            precip = d.precip?.toDoubleOrNull() ?: 0.0,
            windDirNight = modeDir(nightHours.ifEmpty { hours }),
            windScaleNight = modeScale(nightHours.ifEmpty { hours }),
        )
    }

    suspend fun daily(cityId: String, days: Int = 15): List<DailyForecast> {
        val path = when {
            days >= 30 -> "/v7/weather/30d"
            days >= 15 -> "/v7/weather/15d"
            days >= 7 -> "/v7/weather/7d"
            else -> "/v7/weather/3d"
        }
        val dto = json.decodeFromString<DailyResponse>(request(path, cityId))
        checkCode(dto.code)
        return dto.daily.orEmpty().mapNotNull { it.toModel() }
    }

    suspend fun indices(cityId: String, type: Int = 0): List<LifeIndex> {
        val dto = json.decodeFromString<IndicesResponse>(
            request("/v7/indices/1d", cityId, mapOf("type" to type.toString())),
        )
        checkCode(dto.code)
        return dto.daily.orEmpty().map {
            LifeIndex(
                type = it.type?.toIntOrNull() ?: 0,
                name = it.name.orEmpty(),
                level = it.level?.toIntOrNull() ?: 0,
                category = it.category.orEmpty(),
                text = it.text.orEmpty(),
            )
        }.filter { it.name.isNotBlank() }
    }

    suspend fun air(cityId: String): AirQuality? {
        val dto = json.decodeFromString<AirResponse>(request("/v7/air/now", cityId))
        if (dto.code != "200") return null
        val now = dto.now ?: return null
        return AirQuality(
            aqi = now.aqi?.toIntOrNull() ?: -1,
            category = now.category.orEmpty(),
            pm25 = now.pm2p5?.toIntOrNull() ?: -1,
            pm10 = now.pm10?.toIntOrNull() ?: -1,
            primary = now.primary.orEmpty(),
        )
    }

    suspend fun warnings(cityId: String): List<WeatherWarning> {
        val dto = json.decodeFromString<WarningResponse>(request("/v7/warning/now", cityId))
        if (dto.code != "200") return emptyList()
        return dto.warning.orEmpty().map {
            WeatherWarning(
                title = it.title.orEmpty(),
                severity = it.severityColor.orEmpty(),
                text = it.text.orEmpty(),
                type = it.type.orEmpty(),
                typeName = it.typeName.orEmpty(),
                level = it.level.orEmpty(),
                severityColor = it.severityColor.orEmpty(),
                sender = it.sender.orEmpty(),
                startTime = it.startTime.orEmpty(),
                endTime = it.endTime.orEmpty(),
                pubTime = it.pubTime.orEmpty(),
            )
        }
    }

    /** 城市搜索（支持中文名、拼音、经纬度 `lon,lat`）。 */
    suspend fun searchCity(keyword: String): List<City> {
        require(keyword.isNotBlank()) { "关键词不能为空" }
        val url = (geoBaseUrl + "/v2/city/lookup").toHttpUrl().newBuilder()
            .addQueryParameter("location", keyword)
            .addQueryParameter("number", "10")
            .addQueryParameter("key", key)
            .build()
        val body = fetch(url.toString())
        val dto = json.decodeFromString<GeoResponse>(body)
        if (dto.code != "200") {
            if (dto.code == "404") return emptyList()
            throw QWeatherException(dto.code ?: "?", "城市搜索失败")
        }
        return dto.location.orEmpty().map {
            City(
                id = it.id.orEmpty(),
                name = it.name.orEmpty(),
                adm1 = it.adm1.orEmpty(),
                adm2 = it.adm2.orEmpty(),
            )
        }.filter { it.id.isNotBlank() }
    }

    // ------------------------------------------------------------------- 内部

    private data class Coords(val lat: String, val lon: String, val offsetMinutes: Int)

    /** 城市 ID → 经纬度/时区（和风 Air Quality v1 只接受经纬度）。进程内缓存。 */
    private val coordsCache = HashMap<String, Coords>()

    private suspend fun coords(cityId: String): Coords? {
        coordsCache[cityId]?.let { return it }
        val url = (geoBaseUrl + "/v2/city/lookup").toHttpUrl().newBuilder()
            .addQueryParameter("location", cityId)
            .addQueryParameter("number", "1")
            .addQueryParameter("key", key)
            .build()
        val dto = json.decodeFromString<GeoResponse>(fetch(url.toString()))
        if (dto.code != "200") return null
        val loc = dto.location?.firstOrNull() ?: return null
        val lat = loc.lat?.takeIf { it.isNotBlank() } ?: return null
        val lon = loc.lon?.takeIf { it.isNotBlank() } ?: return null
        val offset = parseUtcOffset(loc.utcOffset) ?: 480
        return Coords(lat, lon, offset).also { coordsCache[cityId] = it }
    }

    /** `+08:00` → 480；无法解析时返回 null。 */
    private fun parseUtcOffset(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.length < 6 || (text[0] != '+' && text[0] != '-')) return null
        val sign = if (text[0] == '-') -1 else 1
        val hour = text.substring(1, 3).toIntOrNull() ?: return null
        val minute = text.substring(4, 6).toIntOrNull() ?: return null
        return sign * (hour * 60 + minute)
    }

    /**
     * 和风空气质量返回 UTC ISO8601（如 `2026-11-29T05:00Z`），转成本地小时。
     *
     * 只用 [Calendar]（API 1），避免 minSdk 24 上没有 `java.time`。
     */
    private fun utcToLocalHour(raw: String, offsetMinutes: Int): Int? {
        if (raw.length < 16 || raw[10] != 'T') return null
        val year = raw.substring(0, 4).toIntOrNull() ?: return null
        val month = raw.substring(5, 7).toIntOrNull() ?: return null
        val day = raw.substring(8, 10).toIntOrNull() ?: return null
        val hour = raw.substring(11, 13).toIntOrNull() ?: return null
        val minute = raw.substring(14, 16).toIntOrNull() ?: return null
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        calendar.clear()
        calendar.set(year, month - 1, day, hour, minute, 0)
        calendar.add(Calendar.MINUTE, offsetMinutes)
        return calendar.get(Calendar.HOUR_OF_DAY)
    }

    private suspend fun request(path: String, cityId: String, extra: Map<String, String> = emptyMap()): String {
        val builder = (baseUrl + path).toHttpUrl().newBuilder()
            .addQueryParameter("location", cityId)
            .addQueryParameter("key", key)
        extra.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return fetch(builder.build().toString())
    }

    private suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        // 不要手动设置 Accept-Encoding：交给 OkHttp 透明解压 gzip
        val request = Request.Builder().url(url).build()
        httpClient.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful && text.isBlank()) {
                throw QWeatherException(response.code.toString(), "HTTP ${response.code}")
            }
            text
        }
    }

    private fun checkCode(code: String?) {
        when (code) {
            "200" -> return
            "204" -> return // 该地区暂无数据
            "401" -> throw QWeatherException("401", "认证失败：key 无效或与 API Host 不匹配")
            "402" -> throw QWeatherException("402", "超过访问次数或余额不足")
            "403" -> throw QWeatherException("403", "无访问权限（当前套餐不含该接口）")
            "404" -> throw QWeatherException("404", "查询的地区不存在")
            "429" -> throw QWeatherException("429", "请求过于频繁")
            else -> throw QWeatherException(code ?: "?", "未知错误")
        }
    }

    /** `2026-11-29` → [SolarDate]。 */
    private fun parseSolarDate(text: String?): SolarDate? {
        val parts = text?.split('-') ?: return null
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return SolarDate(y, m, d)
    }

    // ------------------------------------------------------------------- DTO

    @Serializable
    private data class NowResponse(
        val code: String? = null,
        val updateTime: String? = null,
        val now: NowDto? = null,
    )

    @Serializable
    private data class NowDto(
        val obsTime: String? = null,
        val temp: String? = null,
        val feelsLike: String? = null,
        val icon: String? = null,
        val text: String? = null,
        val wind360: String? = null,
        val windDir: String? = null,
        val windScale: String? = null,
        val windSpeed: String? = null,
        val humidity: String? = null,
        val pressure: String? = null,
        val vis: String? = null,
    ) {
        fun toModel(): WeatherNow = WeatherNow(
            temp = temp?.toIntOrNull() ?: 0,
            feelsLike = feelsLike?.toIntOrNull() ?: 0,
            text = text.orEmpty(),
            icon = icon.orEmpty(),
            windDir = windDir.orEmpty(),
            windScale = windScale.orEmpty(),
            windSpeed = windSpeed?.toIntOrNull() ?: 0,
            humidity = humidity?.toIntOrNull() ?: 0,
            pressure = pressure?.toIntOrNull() ?: 0,
            visibility = vis?.toIntOrNull() ?: 0,
            obsTime = obsTime.orEmpty(),
        )
    }

    @Serializable
    private data class HourlyResponse(
        val code: String? = null,
        val hourly: List<HourlyDto>? = null,
    )

    @Serializable
    private data class HourlyDto(
        val fxTime: String? = null,
        val temp: String? = null,
        val icon: String? = null,
        val text: String? = null,
        val pop: String? = null,
        val windScale: String? = null,
    ) {
        fun toModel(): HourlyForecast? {
            val time = fxTime ?: return null
            val hour = time.substringAfter('T').take(2).toIntOrNull() ?: return null
            return HourlyForecast(
                hour = hour,
                timeLabel = "%02d:00".format(hour),
                temp = temp?.toIntOrNull() ?: 0,
                text = text.orEmpty(),
                icon = icon.orEmpty(),
                pop = pop?.toIntOrNull() ?: 0,
                windScale = windScale.orEmpty(),
            )
        }
    }

    @Serializable
    private data class DailyResponse(
        val code: String? = null,
        val daily: List<DailyDto>? = null,
    )

    @Serializable
    private data class DailyDto(
        val fxDate: String? = null,
        val tempMax: String? = null,
        val tempMin: String? = null,
        val iconDay: String? = null,
        val textDay: String? = null,
        val iconNight: String? = null,
        val textNight: String? = null,
        val windDirDay: String? = null,
        val windScaleDay: String? = null,
        val windDirNight: String? = null,
        val windScaleNight: String? = null,
        val sunrise: String? = null,
        val sunset: String? = null,
        val moonrise: String? = null,
        val moonset: String? = null,
        val moonPhase: String? = null,
        val uvIndex: String? = null,
        val humidity: String? = null,
        val precip: String? = null,
    ) {
        fun toModel(): DailyForecast? {
            val date = fxDate?.split('-')?.takeIf { it.size == 3 }?.mapNotNull { it.toIntOrNull() }
                ?.takeIf { it.size == 3 } ?: return null
            return DailyForecast(
                date = SolarDate(date[0], date[1], date[2]),
                tempMax = tempMax?.toIntOrNull() ?: 0,
                tempMin = tempMin?.toIntOrNull() ?: 0,
                textDay = textDay.orEmpty(),
                iconDay = iconDay.orEmpty(),
                textNight = textNight.orEmpty(),
                iconNight = iconNight.orEmpty(),
                windDirDay = windDirDay.orEmpty(),
                windScaleDay = windScaleDay.orEmpty(),
                sunrise = sunrise.orEmpty(),
                sunset = sunset.orEmpty(),
                moonrise = moonrise.orEmpty(),
                moonset = moonset.orEmpty(),
                moonPhase = moonPhase.orEmpty(),
                uvIndex = uvIndex?.toIntOrNull() ?: 0,
                humidity = humidity?.toIntOrNull() ?: 0,
                precip = precip?.toDoubleOrNull() ?: 0.0,
                windDirNight = windDirNight.orEmpty(),
                windScaleNight = windScaleNight.orEmpty(),
            )
        }
    }

    @Serializable
    private data class IndicesResponse(
        val code: String? = null,
        val daily: List<IndexDto>? = null,
    )

    @Serializable
    private data class IndexDto(
        val date: String? = null,
        val type: String? = null,
        val name: String? = null,
        val level: String? = null,
        val category: String? = null,
        val text: String? = null,
    )

    @Serializable
    private data class AirResponse(
        val code: String? = null,
        val now: AirDto? = null,
    )

    @Serializable
    private data class AirDto(
        val aqi: String? = null,
        val category: String? = null,
        @SerialName("pm2p5") val pm2p5: String? = null,
        val pm10: String? = null,
        val primary: String? = null,
    )

    @Serializable
    private data class AirHourlyResponse(
        val hours: List<AirHourDto>? = null,
    )

    @Serializable
    private data class AirHourDto(
        val forecastTime: String? = null,
        val indexes: List<AirIndexDto>? = null,
    )

    @Serializable
    private data class AirIndexDto(
        val code: String? = null,
        val aqi: Int? = null,
        val level: Int? = null,
        val category: String? = null,
    )

    @Serializable
    private data class AirDailyResponse(
        val code: String? = null,
        val daily: List<AirDayDto>? = null,
    )

    @Serializable
    private data class AirDayDto(
        val fxDate: String? = null,
        val aqi: String? = null,
        val level: String? = null,
        val category: String? = null,
        val primary: String? = null,
    )

    @Serializable
    private data class HistoricalResponse(
        val code: String? = null,
        val weatherDaily: HistoricalDailyDto? = null,
        val weatherHourly: List<HistoricalHourDto>? = null,
    )

    @Serializable
    private data class HistoricalDailyDto(
        val date: String? = null,
        val sunrise: String? = null,
        val sunset: String? = null,
        val moonrise: String? = null,
        val moonset: String? = null,
        val moonPhase: String? = null,
        val tempMax: String? = null,
        val tempMin: String? = null,
        val humidity: String? = null,
        val precip: String? = null,
        val pressure: String? = null,
    )

    @Serializable
    private data class HistoricalHourDto(
        val time: String? = null,
        val temp: String? = null,
        val icon: String? = null,
        val text: String? = null,
        val windDir: String? = null,
        val windScale: String? = null,
        val humidity: String? = null,
        val precip: String? = null,
    )

    @Serializable
    private data class WarningResponse(
        val code: String? = null,
        val warning: List<WarningDto>? = null,
    )

    @Serializable
    private data class WarningDto(
        val title: String? = null,
        val severityColor: String? = null,
        val text: String? = null,
        val type: String? = null,
        val typeName: String? = null,
        val level: String? = null,
        val sender: String? = null,
        val startTime: String? = null,
        val endTime: String? = null,
        val pubTime: String? = null,
    )

    @Serializable
    private data class GeoResponse(
        val code: String? = null,
        val location: List<GeoDto>? = null,
    )

    @Serializable
    private data class GeoDto(
        val name: String? = null,
        val id: String? = null,
        val adm1: String? = null,
        val adm2: String? = null,
        val lat: String? = null,
        val lon: String? = null,
        val utcOffset: String? = null,
    )
}
