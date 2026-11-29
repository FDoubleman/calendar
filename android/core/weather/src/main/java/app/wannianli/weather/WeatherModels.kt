package app.wannianli.weather

import app.wannianli.lunar.SolarDate

/** 城市（和风 LocationID / GeoAPI 返回结构）。 */
data class City(
    val id: String,
    val name: String,
    val adm1: String = "",
    val adm2: String = "",
) {
    /** 「北京市 海淀」这类完整名称（自动去重，如 adm1=北京市 / adm2=北京 / name=海淀）。 */
    val fullName: String
        get() {
            if (adm1.isBlank() && adm2.isBlank()) return name
            val parts = LinkedHashSet<String>()
            if (adm1.isNotBlank()) parts += adm1
            if (adm2.isNotBlank() && !adm1.contains(adm2) && adm2 != name) parts += adm2
            if (name.isNotBlank() && !adm1.contains(name)) parts += name
            return if (parts.isEmpty()) name else parts.joinToString(" ")
        }

    companion object {
        val BEIJING = City("101010100", "北京", "北京", "北京")
    }
}

/** 实时天气。 */
data class WeatherNow(
    val temp: Int,
    val feelsLike: Int,
    val text: String,
    val icon: String,
    val windDir: String,
    val windScale: String,
    val windSpeed: Int,
    val humidity: Int,
    val pressure: Int,
    val visibility: Int,
    val obsTime: String,
) {
    /** 观测时间「HH:mm」（API 返回 ISO8601，如 2026-11-27T19:48+08:00）。 */
    val obsTimeLabel: String
        get() = obsTime.substringAfter('T', "").take(5).takeIf { it.length == 5 } ?: "--:--"
}

/** 逐小时预报。 */
data class HourlyForecast(
    val hour: Int,
    val timeLabel: String,
    val temp: Int,
    val text: String,
    val icon: String,
    val pop: Int,
    /** 风力等级文本，如「1-3」（用于 24h 风力条）。 */
    val windScale: String = "",
    /**
     * 逐小时 AQI（原版 `x0.aqi`，用于 24h 空气状态轴）。
     *
     * 原版由彩云接口直接下发；本工程用和风 `airquality/v1/hourly` 补齐。
     * -1 表示该小时没有 AQI 数据（页面会回退到当前空气质量，或隐藏状态条）。
     */
    val aqi: Int = -1,
    /** 逐小时空气质量等级名（原版 `x0.aqi_level_name`，如「优」「良」）。 */
    val aqiCategory: String = "",
)

/** 逐小时空气质量（和风 `airquality/v1/hourly`，已换算到本地小时）。 */
data class HourlyAir(
    val hour: Int,
    val aqi: Int,
    val category: String,
)

/** 逐日预报。 */
data class DailyForecast(
    val date: SolarDate,
    val tempMax: Int,
    val tempMin: Int,
    val textDay: String,
    val iconDay: String,
    val textNight: String,
    val iconNight: String,
    val windDirDay: String,
    val windScaleDay: String,
    val sunrise: String,
    val sunset: String,
    val moonrise: String,
    val moonset: String,
    val moonPhase: String,
    val uvIndex: Int,
    val humidity: Int,
    val precip: Double,
    /** 夜间风向（原版 `v0.m`；和风 `windDirNight`）。 */
    val windDirNight: String = "",
    /** 夜间风力（原版 `v0.n`；和风 `windScaleNight`）。 */
    val windScaleNight: String = "",
    /**
     * 当天 AQI（原版 `v0.w`，来自接口 `forecast15[i].aqi`）。
     *
     * 和风 15d 不含 AQI，由 `/v7/air/5d` 补前 5 天；-1 表示该天没有数据，
     * 15 日卡与单日弹窗会隐藏 AQI 徽标（与原版 `TextUtils.isEmpty(aqi)` 分支一致）。
     */
    val aqi: Int = -1,
) {
    /** AQI 等级 0…5（优/良/轻度/中度/重度/严重），-1 表示无数据。 */
    val aqiLevel: Int
        get() = when {
            aqi < 0 -> -1
            aqi <= 50 -> 0
            aqi <= 100 -> 1
            aqi <= 150 -> 2
            aqi <= 200 -> 3
            aqi <= 300 -> 4
            else -> 5
        }

    /**
     * AQI 等级文案（原版 `string-array/weather_enviroment_level`：优/良/轻度/中度/重度/严重）。
     *
     * 注意原版徽标用的是**短名称**（"轻度"），不是和风 `category` 的「轻度污染」。
     */
    val aqiLabel: String
        get() = AQI_LABELS.getOrElse(aqiLevel) { "" }

    companion object {
        val AQI_LABELS = listOf("优", "良", "轻度", "中度", "重度", "严重")
    }
}


/** 生活指数。 */
data class LifeIndex(
    val type: Int,
    val name: String,
    val level: Int,
    val category: String,
    val text: String,
) {
    /** 「运动指数」→「运动」。 */
    val shortName: String get() = name.removeSuffix("指数")
}

/** 空气质量。 */
data class AirQuality(
    val aqi: Int,
    val category: String,
    val pm25: Int,
    val pm10: Int,
    val primary: String = "",
) {
    /** AQI 分级（0 优 / 1 良 / 2 轻度 / 3 中度 / 4 重度 / 5 严重）。 */
    val level: Int
        get() = when {
            aqi <= 50 -> 0
            aqi <= 100 -> 1
            aqi <= 150 -> 2
            aqi <= 200 -> 3
            aqi <= 300 -> 4
            else -> 5
        }
}

/**
 * 气象预警。
 *
 * 字段对齐和风 `/v7/warning/now`（见 `QWeatherClient.WarningDto`）：
 * `type`/`typeName` 用于「异常天气详情」的图标与防御建议匹配，
 * `level`/`severityColor` 用于预警条配色，`sender`/`startTime`/`endTime` 用于详情页信息行。
 */
data class WeatherWarning(
    val title: String,
    val severity: String,
    val text: String,
    val type: String = "",
    val typeName: String = "",
    val level: String = "",
    val severityColor: String = "",
    val sender: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val pubTime: String = "",
)

/** 一次完整刷新拿到的天气快照。 */
data class WeatherSnapshot(
    val city: City,
    val now: WeatherNow,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>,
    /** 未来 30 日（用于「趋势」卡；和风免费套餐提供 30d）。 */
    val daily30: List<DailyForecast> = emptyList(),
    val indices: List<LifeIndex>,
    val air: AirQuality?,
    val warnings: List<WeatherWarning>,
    val updateTimeMillis: Long,
    /**
     * 昨天（原版 `forecast15` 首条就是昨天，`WeatherTrendView` 会多画一列「昨天」）。
     *
     * 和风 15d 从今天开始；本工程用 `/v7/historical/weather` 或前一天落盘的预报补齐。
     * 失败时为 null，15 日卡退化为「今天 → 今天+14」（与原版 `iH == 0` 分支一致）。
     */
    val yesterday: DailyForecast? = null,
) {
    val today: DailyForecast? get() = daily.firstOrNull()
    val tomorrow: DailyForecast? get() = daily.getOrNull(1)
}

/** 天气图标（和风 icon code → emoji 与语义）。 */
object WeatherIcon {

    /**
     * 和风天气图标码分组（见官方 docs：100x 晴/云、3xx 雨、4xx 雪、5xx 雾霾沙尘、9xx 冷热）。
     *
     * 返回 emoji，用于在没有美术资源时给出直观图标。
     */
    fun emoji(code: String, night: Boolean = false): String {
        val c = code.toIntOrNull() ?: 999
        return when (c) {
            100, 150 -> if (night || c >= 150) "🌙" else "☀️"
            101, 151 -> "🌤️"
            102, 152 -> "🌤️"
            103, 153 -> "⛅"
            104 -> "☁️"
            in 300..399 -> when (c) {
                304 -> "⛈️"
                302, 303 -> "⛈️"
                313 -> "🌧️"
                400 -> "🌨️"
                else -> "🌧️"
            }
            in 400..499 -> "❄️"
            in 500..515 -> "🌫️"
            900 -> "🔥"
            901 -> "🥶"
            else -> "🌡️"
        }
    }

    /** 白天 / 夜间（依据 icon code 区间）。 */
    fun isNight(code: String): Boolean = code.toIntOrNull()?.let { it in 150..153 } ?: false

    /** 天气大类，用于背景渐变。 */
    fun category(code: String): WeatherCategory {
        val c = code.toIntOrNull() ?: 999
        return when {
            c in 100..103 || c in 150..153 -> WeatherCategory.CLEAR
            c == 104 -> WeatherCategory.CLOUDY
            c in 300..399 -> WeatherCategory.RAIN
            c in 400..499 -> WeatherCategory.SNOW
            c in 500..515 -> WeatherCategory.HAZE
            else -> WeatherCategory.UNKNOWN
        }
    }
}

enum class WeatherCategory { CLEAR, CLOUDY, RAIN, SNOW, HAZE, UNKNOWN }
