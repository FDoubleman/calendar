package app.wannianli.lunar

/**
 * 中国传统时令段：**数九** 与 **三伏**。
 *
 * 这两者都不是节气，而是从节气「起算」的区间，官方 App 会把它作为月历格子的小字显示
 * （如「二九」「初伏」）。规则如下：
 *
 * **数九**：从冬至日起，每 9 天一个「九」，共 81 天。
 *  - 冬至当天为「一九」第 1 天；第 10 天进入「二九」，依此类推，
 *  - 第 82 天出九（之后不再标注）。
 *
 * **三伏**（按干支日推）：
 *  - 初伏：夏至后第 3 个「庚日」起，10 天；
 *  - 中伏：夏至后第 4 个「庚日」起，到立秋后第 1 个庚日前一天（10 或 20 天）；
 *  - 末伏：立秋后第 1 个「庚日」起，10 天。
 */
object SeasonalPeriods {

    private val JIU_NAMES = arrayOf("一九", "二九", "三九", "四九", "五九", "六九", "七九", "八九", "九九")

    /** 庚在十天干中的下标。 */
    private const val GENG = 6

    /** 冬至对应的节气下标（0 = 小寒）。 */
    private const val WINTER_SOLSTICE = 23

    /** 夏至。 */
    private const val SUMMER_SOLSTICE = 11

    /** 立秋。 */
    private const val START_OF_AUTUMN = 14

    /** 数九：返回该日所属的「九」（如「二九」）；不在数九期间返回 null。 */
    fun shuJiu(date: SolarDate): String? {
        val days = daysSinceWinterSolstice(date) ?: return null
        if (days !in 0..80) return null
        return JIU_NAMES[days / 9]
    }

    /** 距冬至already过的天数：找不到（早于表起点）返回 null。 */
    private fun daysSinceWinterSolstice(date: SolarDate): Int? {
        // 冬至在 12 月，故先看今年，再回看去年
        for (year in intArrayOf(date.year, date.year - 1)) {
            val day = runCatching { LunarEngine.solarTermDay(year, WINTER_SOLSTICE) }.getOrNull() ?: continue
            if (day !in 1..28) continue
            val solstice = SolarDate(year, 12, day)
            if (solstice <= date) {
                return (date.epochDay - solstice.epochDay)
            }
        }
        return null
    }

    /** 三伏：返回该日所属的伏段（「初伏」「中伏」「末伏」）；不在伏天返回 null。 */
    fun sanFu(date: SolarDate): String? {
        val year = date.year
        val start = fuStart(year) ?: return null
        val (chuFu, zhongFu, moFu) = start
        val d = date.epochDay
        return when {
            d in chuFu.epochDay until zhongFu.epochDay -> "初伏"
            d in zhongFu.epochDay until moFu.epochDay -> "中伏"
            d in moFu.epochDay..(moFu.epochDay + 9) -> "末伏"
            else -> null
        }
    }

    /** 三伏三段的起始日：初伏 / 中伏 / 末伏。 */
    fun fuStart(year: Int): Triple<SolarDate, SolarDate, SolarDate>? {
        val xiaZhiDay = runCatching { LunarEngine.solarTermDay(year, SUMMER_SOLSTICE) }.getOrNull() ?: return null
        val liQiuDay = runCatching { LunarEngine.solarTermDay(year, START_OF_AUTUMN) }.getOrNull() ?: return null
        if (xiaZhiDay !in 1..28 || liQiuDay !in 1..28) return null

        val xiaZhi = SolarDate(year, 6, xiaZhiDay)
        val liQiu = SolarDate(year, 8, liQiuDay)

        // 夏至后第 3、第 4 个庚日
        val gengDays = ArrayList<SolarDate>(8)
        var cursor = xiaZhi
        while (gengDays.size < 4 && cursor.epochDay - xiaZhi.epochDay < 60) {
            if (isGeng(cursor)) gengDays += cursor
            cursor = cursor.plusDays(1)
        }
        if (gengDays.size < 4) return null
        val chuFu = gengDays[2]
        val zhongFu = gengDays[3]

        // 立秋后第一个庚日
        var moFu = liQiu
        while (!isGeng(moFu) && moFu.epochDay - liQiu.epochDay < 20) {
            moFu = moFu.plusDays(1)
        }
        return Triple(chuFu, zhongFu, moFu)
    }

    /** 是否为庚日（日干为庚）。 */
    private fun isGeng(date: SolarDate): Boolean {
        val dayNum = LunarEngine.dayOf(date).dayNum
        return ((dayNum % 10) + 10) % 10 == GENG
    }

    /** 供 UI 使用：该日的时令标签（优先三伏，再数九）。 */
    fun labelOf(date: SolarDate): String? = sanFu(date) ?: shuJiu(date)

    /**
     * 月历格子专用：官方**只在「交九 / 交伏」当天**标时令，其余日子仍显示农历日。
     *
     * 证据（APK 10.1.0）：
     * - `CnJieQiManager.getShuJiuOrShufu(day)` 只有在该段第 1 天（`day % 9 == 0` /
     *   初伏·中伏·末伏首日）才给 `strArr[0]`，其余返回空串；
     * - `n.java:820-821` 把它写进 `CnDayBean.f4662u`，月历格只渲染这个字段；
     * - 渲染时 `MyMonthView.java:2770-2776` 把「二九」改写成「冬二九」。
     *
     * 例：2026-12-31 → 冬二九；2027-01-09 三九；01-18 四九；01-27 五九，
     * 中间的 01-10、01-19 等显示农历日（官方真机/干净安装一致）。
     * 「时令」详情（日期计算、日详情）仍用 [labelOf]，任何一天都给段名。
     */
    fun gridLabelOf(date: SolarDate): String? = when (date.month) {
        7, 8 -> fuStartLabel(date)
        12, 1, 2, 3 -> jiuStartLabel(date)
        else -> null
    }

    private fun fuStartLabel(date: SolarDate): String? {
        val (chuFu, zhongFu, moFu) = fuStart(date.year) ?: return null
        return when (date) {
            chuFu -> "初伏"
            zhongFu -> "中伏"
            moFu -> "末伏"
            else -> null
        }
    }

    private fun jiuStartLabel(date: SolarDate): String? {
        val days = daysSinceWinterSolstice(date) ?: return null
        if (days !in 0..80 || days % 9 != 0) return null
        val name = JIU_NAMES[days / 9]
        // 官方把「二九」写成「冬二九」，避免与农历日「二九」混淆。
        return if (name == "二九") "冬二九" else name
    }
}
