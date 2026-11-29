package app.wannianli.ui

import app.wannianli.lunar.SolarDate

/**
 * 应用内页面栈（极简路由）。
 *
 * 四个 Tab 之上是「二级页面」：日期详情、节日详情、时辰详情、罗盘、日期计算、吉日查询。
 * 用密封接口而不是导航库，是因为层级只有一层、且需要和 Tab 状态共享同一个 `selectedDate`。
 */
sealed interface Route {
    data object Tabs : Route
    data class Day(val date: SolarDate) : Route
    data class Festival(
        val name: String,
        val date: SolarDate,
        /** true = 从「节日与节气」列表进入，返回时回到列表（并保留 Tab/滚动位置）。 */
        val fromList: Boolean = false,
    ) : Route
    data class Shichen(val date: SolarDate) : Route
    data object Compass : Route
    data object DateCalc : Route
    data object Auspicious : Route
    /** 查吉日三级页：某事项的宜/忌日期列表（官方 `ChooseDayActivity`）。 */
    data class ChooseDay(val term: String, val isYi: Boolean) : Route
    data object FestivalList : Route
    data class Baihua(val date: SolarDate) : Route
    /** 日程列表；[date] 非空表示按某一天筛选（yyyy-MM-dd）。 */
    data class Schedule(val date: String? = null) : Route
    /** 新建（[uid] 为空）或编辑日程。 */
    data class ScheduleEdit(val uid: String?, val date: String) : Route
    data object Login : Route
    data object Settings : Route
    data object Search : Route
    /** 提醒中心：列出设置了提醒的日程。 */
    data object ReminderCenter : Route
    /** 时历养生：十二时辰表盘 + 当令经络 + 宜忌建议。 */
    data object Wellness : Route
    /** 天气「异常天气详情」页（官方 `WeatherAnomalyActivity`）。 */
    data class WeatherAnomaly(
        val anomaly: app.wannianli.weather.WeatherAnomaly,
    ) : Route
    /** 底部四个 Tab 之上的二级页面入口。 */
    data object AddEntry : Route
}

/** 底部四个 Tab（与官方一致：日历 / 黄历 / 天气 / 我的）。 */
enum class Tab(val label: String) {
    CALENDAR("日历"),
    ALMANAC("黄历"),
    WEATHER("天气"),
    MINE("我的"),
}
