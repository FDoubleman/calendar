package app.wannianli.ui.weather

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import app.wannianli.R

/**
 * 天气页美术资源映射。
 *
 * 图标全部来自原版 APK `res/drawable-xxhdpi/new_weather_*.png`（天气页专用索引表
 * `d1.f5719e`，21 元素，见 docs/04 §4.1），生活指数图标来自原版
 * `res/drawable-xxhdpi/zs_ic_*.png` 与官方接口下发的同款 PNG（`zs_<name>.png`）。
 */
object WeatherArt {

    /**
     * 和风天气 icon code → 官方天气页 drawable。
     *
     * 原版按 `type ∈ [1,34]` 分组（`common/d1.java:325-372`）；和风码语义一一对应：
     * 100/150 晴、101-103 多云、104 阴、3xx 雨、4xx 雪、5xx 雾霾沙尘。
     */
    @DrawableRes
    fun icon(code: String, night: Boolean = false): Int {
        val c = code.toIntOrNull() ?: 999
        return when {
            c == 100 -> if (night) R.drawable.new_weather_sunny_n else R.drawable.new_weather_sunny
            c == 150 -> R.drawable.new_weather_sunny_n
            // 151 多云 / 152 少云 / 153 晴间多云（夜间）
            c in 151..153 -> R.drawable.new_weather_mostlycloudy_n
            c in 101..103 -> if (night) R.drawable.new_weather_mostlycloudy_n
            else R.drawable.new_weather_mostlycloudy
            c == 104 -> R.drawable.new_weather_cloudy
            c == 300 || c == 301 -> R.drawable.new_weather_lightrain
            c in 302..304 -> if (night) R.drawable.new_weather_chancestorm_n
            else R.drawable.new_weather_chancestorm
            c == 305 || c == 309 || c == 399 -> R.drawable.new_weather_lightrain
            c == 313 || c == 404 || c == 405 || c == 406 || c == 456 -> R.drawable.new_weather_icyrain
            c in 306..318 -> R.drawable.new_weather_rain
            c == 400 || c == 407 || c == 457 -> if (night) R.drawable.new_weather_chancesnow_n
            else R.drawable.new_weather_chancesnow
            c in 401..410 || c == 499 -> R.drawable.new_weather_snow
            c in 503..506 -> R.drawable.new_weather_dust
            c in 500..515 -> if (night) R.drawable.new_weather_fog_n else R.drawable.new_weather_fog
            else -> R.drawable.new_weather_no
        }
    }

    /**
     * 顶部插画：官方 `default_weather_bg` 或服务端 `bgPic` 的离线副本。
     *
     * 原版 1125×1686（`docs/04 §4.6`）；这里按「天气大类 × 昼夜」取原版同款插画，
     * 雨/雪没有线上样本时回落到 `default_weather_bg`。
     */
    @DrawableRes
    fun heroBackground(code: String, night: Boolean): Int {
        val c = code.toIntOrNull() ?: 999
        return when {
            c in 100..100 || c in 150..153 ->
                if (night) R.drawable.weather_bg_sunny_night else R.drawable.weather_bg_sunny_day
            c == 104 -> if (night) R.drawable.weather_bg_overcast_night else R.drawable.weather_bg_overcast_day
            c in 101..103 ->
                if (night) R.drawable.weather_bg_cloudy_night else R.drawable.weather_bg_cloudy_day
            c in 503..506 -> if (night) R.drawable.weather_bg_dust_night else R.drawable.weather_bg_dust_day
            c in 500..515 -> if (night) R.drawable.weather_bg_haze_night else R.drawable.weather_bg_haze_day
            else -> R.drawable.default_weather_bg
        }
    }

    /** AQI 等级文字色（原版 `d1.b()` + `colors.xml:1103-1113`）。 */
    fun aqiColor(level: Int): Color = when (level) {
        0 -> Color(0xFF5FC67B)
        1 -> Color(0xFFF0D238)
        2 -> Color(0xFFEC8E5D)
        3 -> Color(0xFFEE8585)
        4 -> Color(0xFFEE5858)
        else -> Color(0xFFA352DC)
    }

    /** 生活指数图标（原版 `zs_ic_*` / 官方接口下发 PNG）。 */
    @DrawableRes
    fun indexIcon(type: Int): Int = when (type) {
        1 -> R.drawable.zs_sport
        2 -> R.drawable.zs_carwash
        3 -> R.drawable.zs_dress
        4 -> R.drawable.zs_fishing
        5 -> R.drawable.zs_uv
        6 -> R.drawable.zs_travel
        7 -> R.drawable.zs_allergy
        8 -> R.drawable.zs_comfort
        9 -> R.drawable.zs_cold
        10 -> R.drawable.zs_pollution
        11 -> R.drawable.zs_comfort
        12 -> R.drawable.zs_uv
        13 -> R.drawable.zs_date
        14 -> R.drawable.zs_drying
        15 -> R.drawable.zs_road
        16 -> R.drawable.zs_uv
        else -> R.drawable.zs_ic_unknown
    }

    /** 生活提示（穿衣 / 雨具）图标。 */
    @DrawableRes
    fun lifeTipIcon(rain: Boolean): Int =
        if (rain) R.drawable.zs_raingear else R.drawable.zs_dress
}
