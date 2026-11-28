package app.wannianli.weather

/**
 * 「异常天气详情」页的数据结构，字段对齐官方 `WeatherAnomalyBean`：
 *
 * - `desc` / `detail`：官方 `anomaly_desc_txt` / `anomaly_detail_txt`；
 * - `bigIcon`：官方 `big_icon_img`（20dp 圆角图，这里用本地 APK 天气图标 key）；
 * - `shortDesc` / `icon`：天气页预警滚动条里的一项（`u0.f101306l` / `f101303i`）；
 * - `defenses`：官方 `WeatherDefenseAdapter` 的防御建议（图标 + 多行文案）；
 * - `weekly`：官方 `WeatherAnomalyAdapter` 的「本周其他异常天气」（图标 + 次数 + 名称）。
 *
 * 官方数据来自中华万年历私有接口的 `anomaly` 对象；本项目按 D2 决策改用和风天气，
 * 因此由 [WeatherAnomalyBuilder] 用和风预警 + 15 日预报推导出同构数据。
 */
data class WeatherAnomaly(
    val desc: String,
    val detail: String,
    val shortDesc: String,
    val icon: String,
    val bigIcon: String,
    val defenses: List<AnomalyDefense>,
    val weekly: List<WeeklyAnomaly>,
    val url: String = "",
)

/** 官方 `WeatherAnomalyBean.Defense`：`icon` 为图标，`suggests` 为逐行防御建议。 */
data class AnomalyDefense(
    val icon: String,
    val suggests: List<String>,
)

/** 官方 `WeatherAnomalyBean.WeeklyAnomaly`：本周同类异常出现的次数。 */
data class WeeklyAnomaly(
    val name: String,
    val value: Int,
    val icon: String,
)

/**
 * 把和风天气快照转换成官方「异常天气详情」页所需的数据。
 *
 * 和风 `/v7/warning/now` 的 `title` 就是官方 `desc`（如「江苏省气象台发布寒潮蓝色预警」），
 * `text` 是官方 `detail`；`typeName` 用于匹配图标和防御建议。
 * 官方 `weekly_anomaly` 由服务端下发，这里按 15 日预报统计未来 7 天的异常天气次数。
 */
object WeatherAnomalyBuilder {

    fun from(snapshot: WeatherSnapshot): List<WeatherAnomaly> =
        snapshot.warnings.map { fromWarning(it, snapshot.daily) }

    fun fromWarning(warning: WeatherWarning, daily: List<DailyForecast>): WeatherAnomaly {
        val typeName = warning.typeName.ifBlank { inferTypeName(warning.title) }
        val level = warning.level.ifBlank { inferLevel(warning.title) }
        val shortDesc = when {
            typeName.isBlank() -> warning.title.ifBlank { "天气异常" }
            level.isBlank() -> "${typeName}预警"
            else -> "${typeName}${level}预警"
        }
        return WeatherAnomaly(
            desc = warning.title.ifBlank { shortDesc },
            detail = warning.text,
            shortDesc = shortDesc,
            icon = iconKeyOf(typeName),
            bigIcon = iconKeyOf(typeName),
            defenses = defensesOf(typeName),
            weekly = weeklyOf(daily),
        )
    }

    // ------------------------------------------------------------------ 图标

    private fun iconKeyOf(typeName: String): String = when {
        typeName.contains("台风") -> "typhoon"
        typeName.contains("大风") -> "wind"
        typeName.contains("暴雨") -> "rain"
        typeName.contains("暴雪") -> "snow"
        typeName.contains("雷电") || typeName.contains("雷暴") -> "storm"
        typeName.contains("冰雹") -> "hail"
        typeName.contains("寒潮") || typeName.contains("低温") ||
            typeName.contains("冰冻") || typeName.contains("霜冻") -> "cold"
        typeName.contains("高温") || typeName.contains("干旱") ||
            typeName.contains("火险") -> "hot"
        typeName.contains("沙尘") -> "dust"
        typeName.contains("雾") || typeName.contains("霾") -> "fog"
        typeName.contains("结冰") -> "snow"
        typeName.contains("降水") || typeName.contains("雨") -> "rain"
        else -> "cloudy"
    }

    // -------------------------------------------------------------- 防御建议

    private fun defense(icon: String, vararg lines: String) =
        AnomalyDefense(icon, lines.toList())

    private fun defensesOf(typeName: String): List<AnomalyDefense> = when {
        typeName.contains("台风") -> listOf(
            defense("🏠", "尽量停留在室内，避免外出", "加固门窗和阳台上的易坠物品"),
            defense("🌊", "远离海边、江边和低洼地带", "不要在临时建筑、大树下躲避"),
            defense("🚗", "驾车避开积水路段和强风区", "关注交通管制和停运信息"),
        )

        typeName.contains("暴雨") -> listOf(
            defense("🏠", "避开地下通道、涵洞等低洼处", "切断低洼地带有危险的电源"),
            defense("🚶", "不要在积水中行走", "远离围墙、老旧房屋和广告牌"),
            defense("🚗", "驾车减速慢行，保持车距", "遇到深水路段不要强行通过"),
        )

        typeName.contains("暴雪") -> listOf(
            defense("🏠", "减少外出，注意防寒防滑", "加固棚架等易被雪压的临时搭建物"),
            defense("🚗", "驾车安装防滑链，低速行驶", "车辆不要停放在大树和广告牌下"),
            defense("🌾", "做好农作物和牲畜防冻", "及时清除大棚、屋顶积雪"),
        )

        typeName.contains("寒潮") || typeName.contains("低温") -> listOf(
            defense("👕", "注意添衣保暖，老人小孩减少外出", "外出戴好帽子、围巾和手套"),
            defense("🏠", "关好门窗，固定室外物品", "检查水管、水表防冻措施"),
            defense("🌾", "做好农作物、水产养殖防寒", "牲畜圈舍注意保温"),
        )

        typeName.contains("大风") -> listOf(
            defense("🏠", "关好门窗，收好阳台物品", "远离广告牌、临时搭建物和大树"),
            defense("🚗", "驾车注意横风，减速慢行", "不要在高楼、广告牌下停留"),
            defense("🚢", "海上船只回港避风", "停止高空、水上等户外作业"),
        )

        typeName.contains("沙尘") -> listOf(
            defense("😷", "关闭门窗，减少外出", "外出佩戴口罩、护目镜"),
            defense("🚗", "驾车开启雾灯，减速慢行", "注意保持车距，谨慎驾驶"),
            defense("🏠", "妥善安置易受风沙影响的物品", "及时清理室内积尘"),
        )

        typeName.contains("高温") -> listOf(
            defense("💧", "多补充水分和盐分", "避免午后高温时段外出"),
            defense("🧢", "外出做好防晒，戴遮阳帽", "穿浅色、透气衣物"),
            defense("👷", "户外作业缩短连续工作时间", "关注老人、儿童和慢性病人"),
        )

        typeName.contains("干旱") -> listOf(
            defense("💧", "节约用水，合理灌溉", "优先保障生活用水"),
            defense("🌾", "加强田间管理，减少水分蒸发", "做好抗旱保苗工作"),
            defense("🔥", "注意森林和野外防火", "不要随意丢弃烟头"),
        )

        typeName.contains("雷电") || typeName.contains("雷暴") -> listOf(
            defense("🚫", "避免在空旷地、大树下停留", "不要在雷雨中奔跑"),
            defense("🏠", "关闭电器，拔掉电源插头", "不要使用太阳能热水器"),
            defense("🚗", "驾车关好车窗，停在安全处", "远离金属栏杆和高压线"),
        )

        typeName.contains("冰雹") -> listOf(
            defense("🏠", "迅速进入坚固建筑内", "远离玻璃门窗和简易棚屋"),
            defense("🧢", "保护头部，避免被冰雹砸伤", "妥善安置室外物品"),
            defense("🌾", "做好农作物和设施农业防护", "及时覆盖大棚和幼苗"),
        )

        typeName.contains("大雾") || typeName.contains("霾") -> listOf(
            defense("🚗", "驾车减速，开启雾灯", "保持车距，不要随意变道"),
            defense("😷", "外出佩戴口罩", "减少户外活动和剧烈运动"),
            defense("🏠", "关好门窗，开启空气净化器", "呼吸道疾病患者尽量留在室内"),
        )

        typeName.contains("结冰") || typeName.contains("冰冻") ||
            typeName.contains("霜冻") -> listOf(
            defense("🚶", "步行注意防滑，穿防滑鞋", "老人小孩尽量减少外出"),
            defense("🚗", "驾车低速行驶，避免急刹", "车辆加装防滑链"),
            defense("🌾", "做好农作物、水管防冻", "夜间覆盖保温，防止冻害"),
        )

        typeName.contains("火险") -> listOf(
            defense("🔥", "严禁野外用火", "不要在林区吸烟、烧纸"),
            defense("🏠", "注意排查家中火灾隐患", "检查电器线路和燃气"),
            defense("🚨", "发现火情及时报警", "牢记逃生路线"),
        )

        else -> listOf(
            defense("📢", "关注最新天气预报和预警", "及时了解天气变化"),
            defense("🏠", "减少不必要的外出", "关好门窗，注意安全"),
            defense("🚗", "出行注意交通安全", "随身携带雨具和保暖衣物"),
        )
    }

    // ---------------------------------------------------------- 本周其他异常

    private fun weeklyOf(daily: List<DailyForecast>): List<WeeklyAnomaly> {
        val week = daily.take(7)
        if (week.isEmpty()) return emptyList()
        val items = mutableListOf<WeeklyAnomaly>()
        fun add(name: String, icon: String, count: Int) {
            if (count > 0) items += WeeklyAnomaly(name, count, icon)
        }

        add("大风", "wind", week.count { windLevel(it.windScaleDay) >= 6 })
        add(
            "降水", "rain",
            week.count {
                it.precip > 0.1 || it.textDay.contains("雨") || it.textDay.contains("雪")
            },
        )
        add("高温", "hot", week.count { it.tempMax >= 35 })
        add("低温", "cold", week.count { it.tempMin <= -8 })
        add("雾霾", "fog", week.count { it.textDay.contains("雾") || it.textDay.contains("霾") })
        return items.sortedByDescending { it.value }.take(6)
    }

    /** 「3-4」→ 4；官方风级文本也可能是「3~4」。 */
    private fun windLevel(scale: String): Int =
        scale.split('-', '~', '～').mapNotNull { it.trim().toIntOrNull() }.maxOrNull() ?: 0

    // ------------------------------------------------------------------ 兜底

    internal fun inferTypeName(title: String): String {
        val known = listOf(
            "台风", "暴雨", "暴雪", "寒潮", "大风", "沙尘暴", "高温", "干旱",
            "雷电", "冰雹", "霜冻", "大雾", "霾", "道路结冰", "森林火险", "雷暴大风",
            "冰冻", "低温", "海上大风",
        )
        return known.firstOrNull { title.contains(it) } ?: ""
    }

    internal fun inferLevel(title: String): String =
        listOf("红色", "橙色", "黄色", "蓝色", "黑色").firstOrNull { title.contains(it) } ?: ""
}
