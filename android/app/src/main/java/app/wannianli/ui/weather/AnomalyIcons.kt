package app.wannianli.ui.weather

import androidx.annotation.DrawableRes
import app.wannianli.R

/**
 * 「异常天气详情」图标映射。
 *
 * 官方 `big_icon` / `weekly_anomaly.icon` 都是服务端下发的网络图片；这里统一用
 * APK 自带的 `icon_weather_calendar_*` 位图（顶部 20dp 用白色版、本周异常 45dp 用彩色版），
 * 避免引入网络图片加载，同时保持官方图标风格。
 */
@DrawableRes
internal fun anomalyBigIconRes(key: String): Int = when (key) {
    "typhoon" -> R.drawable.icon_weather_calendar_white_storm
    "wind" -> R.drawable.icon_weather_calendar_white_cloudy
    "rain" -> R.drawable.icon_weather_calendar_white_rain
    "snow" -> R.drawable.icon_weather_calendar_white_snow
    "storm" -> R.drawable.icon_weather_calendar_white_storm
    "hail" -> R.drawable.icon_weather_calendar_white_chancesnow
    "cold" -> R.drawable.icon_weather_calendar_white_snow
    "hot" -> R.drawable.icon_weather_calendar_white_sunny
    "dust" -> R.drawable.icon_weather_calendar_white_dust
    "fog" -> R.drawable.icon_weather_calendar_white_fog
    else -> R.drawable.icon_weather_calendar_white_cloudy
}

@DrawableRes
internal fun anomalyWeeklyIconRes(key: String): Int = when (key) {
    "typhoon" -> R.drawable.icon_weather_calendar_storm
    "wind" -> R.drawable.icon_weather_calendar_cloudy
    "rain" -> R.drawable.icon_weather_calendar_rain
    "snow" -> R.drawable.icon_weather_calendar_snow
    "storm" -> R.drawable.icon_weather_calendar_storm
    "hail" -> R.drawable.icon_weather_calendar_chancesnow
    "cold" -> R.drawable.icon_weather_calendar_snow
    "hot" -> R.drawable.icon_weather_calendar_sunny
    "dust" -> R.drawable.icon_weather_calendar_dust
    "fog" -> R.drawable.icon_weather_calendar_fog
    else -> R.drawable.icon_weather_calendar_cloudy
}
