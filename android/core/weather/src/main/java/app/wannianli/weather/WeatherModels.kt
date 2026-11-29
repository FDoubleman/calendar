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

/**
 * 原版生活指数条目。
 *
 * 对应 `basic_life_indexes`（穿衣/雨具两条生活提示）与 `all_life_indexes`（生活服务 4×4 宫格），
 * 字段名与 `e0.e1` 一一对应：
 *
 * | 原版字段 | 本类 |
 * |---|---|
 * | `name` (f100983a) | [name] |
 * | `value` (f100984b) | [value] |
 * | `desc` (f100985c) | [desc] |
 * | `link` (f100986d) | [link] |
 * | `valueV2` (f100987e) | [valueV2] |
 * | `ext.icon` (f100988f) | [iconUrl] |
 * | `short_name` (f100992j) | [shortName] |
 * | `background_color` (f100993k) | [backgroundColor] |
 * | `button_color` (f100994l) | [buttonColor] |
 *
 * 注意：原版 `e1` 的 `name/value/desc` 来自 Gson 自动映射（`e0.a1` 直接反序列化 API JSON），
 * `short_name` 在代码里写成了 `shortName`（`e1.a()` 的 `put("shortName", …)`），
 * 所以这里统一用驼峰命名，解析层负责 `@SerialName`。
 */
data class LifeIndexItem(
    val name: String = "",
    val shortName: String = "",
    val value: String = "",
    val valueV2: String = "",
    val desc: String = "",
    val link: String = "",
    val iconUrl: String = "",
    val backgroundColor: String = "",
    val buttonColor: String = "",
    /** 是否为「限行尾号」替换项（原版 `xianhao` 覆盖 `all_life_indexes[0]`）。 */
    val xianhao: Boolean = false,
) {
    /** 原版 `WeatherLifeTipView.getTipTitle`：`name` → `short_name` → 「生活指数」。 */
    val displayTitle: String
        get() = name.ifBlank { shortName.ifBlank { "生活指数" } }

    /** 原版 `WeatherIndexAdapter` 的 `tv_text`：`valueV2` 非空取它，否则 `value`。 */
    val displayValue: String
        get() = valueV2.ifBlank { value }

    /**
     * 原版 `WeatherLifeTipView.getTipValue` 的完整回退链：
     * `valueV2` → `value` → `short_name` → `desc` → 「--」。
     */
    val tipValue: String
        get() = valueV2.ifBlank { value }.ifBlank { shortName }.ifBlank { desc }.ifBlank { "--" }

    /** 生活服务宫格的副标题：原版 `tv_life_tip`，限行项为 `new_title`（「限行尾号」）。 */
    val gridLabel: String
        get() = if (xianhao) shortName.ifBlank { "限行尾号" } else shortName
}

/** 原版 `xianhao[]` 的一条限行数据（`e0.z0`）。 */
data class XianhaoItem(
    val date: SolarDate? = null,
    val number: String = "",
    val title: String = "",
    val newTitle: String = "",
    val clickUrl: String = "",
    val iconUrl: String = "",
    val actionType: String = "",
    val itemId: String = "",
    val postId: String = "",
)

/**
 * 原版未来 40 日趋势统计（`a1.P` = `WeatherForecastBean`）。
 *
 * 原版 40 日卡的两行文案来自接口汇总字段，而不是客户端按 30 天重算：
 * `future_remind` 实测「未来40天无降温、2天升温、1天降雨」→
 * 温度「2天升温」、降水「1天有雨」。用服务端汇总才能和原版逐字一致。
 */
data class FortyDayTrend(
    val upDays: Int = 0,
    val downDays: Int = 0,
    val rainDays: Int = 0,
    val snowDays: Int = 0,
) {
    /** 原版 `weather_temp_up_trend` / `weather_temp_down_trend` / `weather_temp_stable_trend`。 */
    val tempText: String
        get() {
            val parts = buildList {
                if (upDays > 0) add("${upDays}天升温")
                if (downDays > 0) add("${downDays}天降温")
            }
            return if (parts.isEmpty()) "预计近期气温平稳" else parts.joinToString("/")
        }

    /** 原版 `weather_rain_day_trend` / `weather_snow_day_trend` / `weather_rain_none_trend`。 */
    val rainText: String
        get() {
            val parts = buildList {
                if (rainDays > 0) add("${rainDays}天有雨")
                if (snowDays > 0) add("${snowDays}天有雪")
            }
            return if (parts.isEmpty()) "预计近期无雨水" else parts.joinToString("/")
        }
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
    /**
     * 原版 `basic_life_indexes`（穿衣 + 雨具）。
     *
     * 24 小时预报上方的两条生活提示直接用这里的 `name/value/title`，
     * 文字颜色由条目下标决定（第一条蓝、第二条雨具橙），与原版
     * `WeatherLifeTipView.bindFirstItem/bindSecondItem` 一致。
     */
    val lifeTips: List<LifeIndexItem> = emptyList(),
    /**
     * 原版 `all_life_indexes`（生活服务 16 项，首项可能被 `xianhao` 替换）。
     *
     * 为空时页面回退到和风 `indices`（见 `WeatherRepository`），宫格自身不隐藏。
     */
    val lifeIndexes: List<LifeIndexItem> = emptyList(),
    /** 原版 `weatherUrls.w_life_index_more`；为空时「更多指数」按原版 GONE。 */
    val moreIndexUrl: String = "",
    /**
     * 原版未来 40 日趋势汇总（`a1.P`，来自接口 `future_remind`）。
     *
     * 原版 40 日卡的「N天升温 / N天有雨」是服务端按 40 天统计的；和风只有 30 天，
     * 本地重算会少 10 天，因此优先使用该汇总。
     */
    val trend40: FortyDayTrend? = null,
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
