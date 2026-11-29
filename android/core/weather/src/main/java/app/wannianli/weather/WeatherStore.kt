package app.wannianli.weather

import app.wannianli.lunar.SolarDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 天气快照的磁盘缓存。
 *
 * 官方 App 把每个城市的天气写进 SQLite（`ecalendar_weather_cache`）并带 6h TTL；
 * 断网时先渲染缓存，刷新失败也不清空页面。本项目用同样的策略：
 * 每次成功刷新写一份 JSON 到 SharedPreferences，冷启动/断网时先读它。
 *
 * 读写实现由调用方注入（Android 侧是 SharedPreferences，单测里可以是内存 Map），
 * 这样 core:weather 不依赖 Android API。
 */
class WeatherStore(
    private val readRaw: () -> String?,
    private val writeRaw: (String) -> Unit,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    fun save(snapshot: WeatherSnapshot) {
        runCatching { writeRaw(json.encodeToString(StoredSnapshot.from(snapshot))) }
    }

    fun load(): WeatherSnapshot? = runCatching {
        readRaw()?.takeIf { it.isNotBlank() }?.let { raw ->
            json.decodeFromString<StoredSnapshot>(raw).toModel()
        }
    }.getOrNull()

    // ------------------------------------------------------------------ DTO

    @Serializable
    private data class StoredSnapshot(
        val city: StoredCity,
        val now: StoredNow,
        val hourly: List<StoredHourly> = emptyList(),
        val daily: List<StoredDaily> = emptyList(),
        val daily30: List<StoredDaily> = emptyList(),
        val indices: List<StoredIndex> = emptyList(),
        val air: StoredAir? = null,
        val warnings: List<StoredWarning> = emptyList(),
        val updateTimeMillis: Long,
        val yesterday: StoredDaily? = null,
    ) {
        fun toModel(): WeatherSnapshot = WeatherSnapshot(
            city = city.toModel(),
            now = now.toModel(),
            hourly = hourly.map { it.toModel() },
            daily = daily.map { it.toModel() },
            daily30 = daily30.map { it.toModel() },
            indices = indices.map { it.toModel() },
            air = air?.toModel(),
            warnings = warnings.map { it.toModel() },
            updateTimeMillis = updateTimeMillis,
            yesterday = yesterday?.toModel(),
        )

        companion object {
            fun from(s: WeatherSnapshot) = StoredSnapshot(
                city = StoredCity.from(s.city),
                now = StoredNow.from(s.now),
                hourly = s.hourly.map { StoredHourly.from(it) },
                daily = s.daily.map { StoredDaily.from(it) },
                daily30 = s.daily30.map { StoredDaily.from(it) },
                indices = s.indices.map { StoredIndex.from(it) },
                air = s.air?.let { StoredAir.from(it) },
                warnings = s.warnings.map { StoredWarning.from(it) },
                updateTimeMillis = s.updateTimeMillis,
                yesterday = s.yesterday?.let { StoredDaily.from(it) },
            )
        }
    }

    @Serializable
    private data class StoredCity(
        val id: String,
        val name: String,
        val adm1: String,
        val adm2: String,
    ) {
        fun toModel() = City(id, name, adm1, adm2)

        companion object {
            fun from(c: City) = StoredCity(c.id, c.name, c.adm1, c.adm2)
        }
    }

    @Serializable
    private data class StoredNow(
        val temp: Int, val feelsLike: Int, val text: String, val icon: String,
        val windDir: String, val windScale: String, val windSpeed: Int,
        val humidity: Int, val pressure: Int, val visibility: Int, val obsTime: String,
    ) {
        fun toModel() = WeatherNow(
            temp, feelsLike, text, icon, windDir, windScale, windSpeed,
            humidity, pressure, visibility, obsTime,
        )

        companion object {
            fun from(n: WeatherNow) = StoredNow(
                n.temp, n.feelsLike, n.text, n.icon, n.windDir, n.windScale,
                n.windSpeed, n.humidity, n.pressure, n.visibility, n.obsTime,
            )
        }
    }

    @Serializable
    private data class StoredHourly(
        val hour: Int, val timeLabel: String, val temp: Int, val text: String,
        val icon: String, val pop: Int, val windScale: String,
        val aqi: Int = -1, val aqiCategory: String = "",
    ) {
        fun toModel() = HourlyForecast(hour, timeLabel, temp, text, icon, pop, windScale, aqi, aqiCategory)

        companion object {
            fun from(h: HourlyForecast) = StoredHourly(
                h.hour, h.timeLabel, h.temp, h.text, h.icon, h.pop, h.windScale,
                h.aqi, h.aqiCategory,
            )
        }
    }

    @Serializable
    private data class StoredDaily(
        val year: Int, val month: Int, val day: Int,
        val tempMax: Int, val tempMin: Int, val textDay: String, val iconDay: String,
        val textNight: String, val iconNight: String, val windDirDay: String,
        val windScaleDay: String, val sunrise: String, val sunset: String,
        val moonrise: String, val moonset: String, val moonPhase: String,
        val uvIndex: Int, val humidity: Int, val precip: Double,
        val windDirNight: String = "", val windScaleNight: String = "", val aqi: Int = -1,
    ) {
        fun toModel() = DailyForecast(
            date = SolarDate(year, month, day),
            tempMax = tempMax, tempMin = tempMin,
            textDay = textDay, iconDay = iconDay,
            textNight = textNight, iconNight = iconNight,
            windDirDay = windDirDay, windScaleDay = windScaleDay,
            sunrise = sunrise, sunset = sunset,
            moonrise = moonrise, moonset = moonset, moonPhase = moonPhase,
            uvIndex = uvIndex, humidity = humidity, precip = precip,
            windDirNight = windDirNight, windScaleNight = windScaleNight, aqi = aqi,
        )

        companion object {
            fun from(d: DailyForecast) = StoredDaily(
                d.date.year, d.date.month, d.date.day,
                d.tempMax, d.tempMin, d.textDay, d.iconDay,
                d.textNight, d.iconNight, d.windDirDay, d.windScaleDay,
                d.sunrise, d.sunset, d.moonrise, d.moonset, d.moonPhase,
                d.uvIndex, d.humidity, d.precip,
                d.windDirNight, d.windScaleNight, d.aqi,
            )
        }
    }

    @Serializable
    private data class StoredIndex(
        val type: Int, val name: String, val level: Int, val category: String, val text: String,
    ) {
        fun toModel() = LifeIndex(type, name, level, category, text)

        companion object {
            fun from(i: LifeIndex) = StoredIndex(i.type, i.name, i.level, i.category, i.text)
        }
    }

    @Serializable
    private data class StoredAir(
        val aqi: Int, val category: String, val pm25: Int, val pm10: Int, val primary: String,
    ) {
        fun toModel() = AirQuality(aqi, category, pm25, pm10, primary)

        companion object {
            fun from(a: AirQuality) = StoredAir(a.aqi, a.category, a.pm25, a.pm10, a.primary)
        }
    }

    @Serializable
    private data class StoredWarning(
        val title: String, val severity: String, val text: String,
        val type: String, val typeName: String, val level: String,
        val severityColor: String, val sender: String,
        val startTime: String, val endTime: String, val pubTime: String,
    ) {
        fun toModel() = WeatherWarning(
            title, severity, text, type, typeName, level,
            severityColor, sender, startTime, endTime, pubTime,
        )

        companion object {
            fun from(w: WeatherWarning) = StoredWarning(
                w.title, w.severity, w.text, w.type, w.typeName, w.level,
                w.severityColor, w.sender, w.startTime, w.endTime, w.pubTime,
            )
        }
    }
}
