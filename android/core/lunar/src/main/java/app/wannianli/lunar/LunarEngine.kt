package app.wannianli.lunar

/** 农历日期。 [isLeapMonth] 为 true 表示闰月（此时 [month] 仍是主月序号）。 */
data class LunarDate(
    val year: Int,
    val month: Int,
    val day: Int,
    val isLeapMonth: Boolean,
) {
    /** 例如「闰四月」「正月」。 */
    val monthName: String
        get() = (if (isLeapMonth) "闰" else "") + LunarEngine.MONTH_NAMES[month - 1]

    /** 例如「初一」「廿三」。 */
    val dayName: String get() = LunarEngine.DAY_NAMES[day - 1]

    /** 例如「闰四月初一」。 */
    val displayName: String get() = monthName + dayName
}

/** 年、月、日三柱干支。 */
data class Ganzhi(val year: String, val month: String, val day: String)

/**
 * 某一天的完整历法信息（公历 + 农历 + 干支 + 节气）。
 *
 * [monthIdx] 与 [dayNum] 是黄历计算的输入，语义见 [LunarEngine]。
 */
data class DayInfo(
    val date: SolarDate,
    val lunar: LunarDate,
    /** 月建计数：`monthIdx % 12` 即月支索引（0=子 … 11=亥）。 */
    val monthIdx: Int,
    /** 干支日序号：`dayNum % 60` 为日干支索引，`dayNum % 12` 为日支。 */
    val dayNum: Int,
    val ganzhi: Ganzhi,
    /** 当日节气名（如「惊蛰」），无则为 null。 */
    val solarTerm: String?,
    /** 距下一个「节」还有多少天（0 表示今天就是节）。 */
    val daysToNextJie: Int,
) {
    val lunarMonthName: String get() = lunar.monthName
    val lunarDayName: String get() = lunar.dayName
    val lunarDisplay: String get() = lunar.displayName

    val yearGanzhiIndex: Int get() = (lunar.year - 1864).floorMod(60)
    val dayGanzhiIndex: Int get() = dayNum.floorMod(60)
    val monthZhiIndex: Int get() = monthIdx.floorMod(12)
    val dayZhiIndex: Int get() = dayNum.floorMod(12)
    val dayGanIndex: Int get() = dayNum.floorMod(10)

    val zodiac: String get() = LunarEngine.ZODIAC[(lunar.year - 4).floorMod(12)]

    /** 星期文案，如「周五」。 */
    val weekName: String get() = LunarEngine.WEEK_NAMES[date.dayOfWeek % 7]

    /**
     * 周次（官方口径，**不是** ISO 周次）。
     *
     * 官方三处实现完全一致（`LifeTimeLineAlmanacWeatherNewCard.getWeekOfYear`、
     * `AlmanacView.getWeekOfYear`、`common/utils/h.a`，见 jadx `:625-636`、`:705-716`、`h.java:11-21`）：
     * ```
     * calendar.setFirstDayOfWeek(周起始设置 == 0 ? SUNDAY : MONDAY);
     * calendar.setMinimalDaysInFirstWeek(1);   // ← 关键：不是 ISO 的 4
     * calendar.set(y, m - 1, d);
     * return calendar.get(WEEK_OF_YEAR);
     * ```
     * `minimalDaysInFirstWeek = 1` 使「含 1 月 1 日的那一周」恒为第 1 周，
     * 所以跨年附近与 ISO 口径会差一周：真机对照 —— 2027-01-01 原版显示「第1周 周五 34天后」，
     * 而 ISO 为 2026 年第 53 周。
     */
    val weekOfYear: Int get() = LunarEngine.weekOfYear(date)
}

/** 月历网格中的一格。 [inCurrentMonth] 为 false 表示这是相邻月的补位日期。 */
data class MonthCell(
    val info: DayInfo,
    val inCurrentMonth: Boolean,
)

enum class WeekStart { SUNDAY, MONDAY }

/**
 * 农历 / 节气 / 干支 引擎。
 *
 * 数据来源与算法说明见仓库 `docs/06-数据与算法.md`：
 *  - 农历与节气为纯表驱动（[LunarTables]）；
 *  - 干支日以 1900-01-31（农历 1900 年正月初一，日干支「甲辰」）为基准推算；
 *  - 月建计数 `monthIdx` 与官方实现同形，只有 `%12`、`%60` 会被下游消费。
 */
object LunarEngine {

    val MONTH_NAMES = arrayOf("正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月")
    val DAY_NAMES = arrayOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
    )
    val GAN = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    val ZHI = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    val ZODIAC = arrayOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")
    val WEEK_NAMES = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
    val SOLAR_TERMS = arrayOf(
        "小寒", "大寒", "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
        "立夏", "小满", "芒种", "夏至", "小暑", "大暑", "立秋", "处暑",
        "白露", "秋分", "寒露", "霜降", "立冬", "小雪", "大雪", "冬至",
    )

    /** 1900-01-31：农历 1900 年正月初一，日干支为「甲辰」(index 40)。 */
    private val EPOCH = SolarDate(1900, 1, 31)
    private const val EPOCH_GANZHI_INDEX = 40

    val MIN_DATE: SolarDate = EPOCH
    val MAX_DATE: SolarDate = SolarDate(2101, 12, 31)

    // ---------------------------------------------------------------- 基础表访问

    private fun info(year: Int): Long = LunarTables.LUNAR_INFO[year - LunarTables.MIN_YEAR]

    /** 该年的闰月序号（1..12），0 表示无闰月。 */
    fun leapMonth(year: Int): Int = (info(year) and 0xF).toInt()

    /** 闰月天数（无闰月返回 0）。 */
    fun leapDays(year: Int): Int {
        if (leapMonth(year) == 0) return 0
        return if (info(year) and 0x10000L != 0L) 30 else 29
    }

    /** 农历某月（非闰）的天数。 */
    fun lunarMonthDays(year: Int, month: Int): Int =
        if (info(year) and (0x10000L shr month) != 0L) 30 else 29

    /** 农历一年的总天数。 */
    fun lunarYearDays(year: Int): Int {
        var sum = 348 // 12 个月各按 29 天计的基准
        for (bit in 15 downTo 4) {
            if (info(year) and (1L shl bit) != 0L) sum++
        }
        return sum + leapDays(year)
    }

    /**
     * 第 [index] 个节气（0..23）在当月的日号。
     *
     * k 为偶数 = 「节」，奇数 = 「气」；`k / 2 + 1` 为其所在公历月。
     */
    fun solarTermDay(year: Int, index: Int): Int {
        require(year in LunarTables.MIN_YEAR..LunarTables.MAX_YEAR) { "节气表仅覆盖 1900–2101" }
        val idx = (year - LunarTables.MIN_YEAR) * 6 + index / 4
        // 官方表长 1207，仅够覆盖到 2100 年；2101 年没有节气数据，返回 0（当月无此节气）
        if (idx !in LunarTables.JIEQI.indices) return 0
        val packed = LunarTables.JIEQI[idx]
        return (packed shr (24 - 8 * (index % 4))) and 0xFF
    }

    /** 某公历月「节」的日号（用于判断是否已过月建分界）。 */
    fun jieDayOfMonth(year: Int, month: Int): Int = solarTermDay(year, (month - 1) * 2)

    /** 当日的节气名（若当天恰好是节气）。 */
    fun solarTermOf(date: SolarDate): String? {
        if (date.year !in LunarTables.MIN_YEAR..LunarTables.MAX_YEAR) return null
        for (k in 0 until 24) {
            if (k / 2 + 1 != date.month) continue
            val day = solarTermDay(date.year, k)
            if (day in 1..28 && day == date.day) return SOLAR_TERMS[k]
        }
        return null
    }

    // ------------------------------------------------------------------ 核心换算

    /** 公历 → 农历 + 干支。 */
    fun dayOf(date: SolarDate): DayInfo {
        require(date.year in LunarTables.MIN_YEAR..LunarTables.MAX_YEAR) {
            "农历表仅覆盖 1900–2101 年"
        }

        var offset = date.epochDay - EPOCH.epochDay
        require(offset >= 0) { "$date 早于农历表起点 1900-01-31" }

        // 1) 剥离整年
        var lunarYear = LunarTables.MIN_YEAR
        while (lunarYear < LunarTables.MAX_YEAR) {
            val yd = lunarYearDays(lunarYear)
            if (offset < yd) break
            offset -= yd
            lunarYear++
        }

        // 2) 剥离整月（含闰月）
        val leap = leapMonth(lunarYear)
        var month = 1
        var isLeap = false
        while (month <= 12) {
            if (leap in 1..12 && month == leap + 1 && !isLeap) {
                val ld = leapDays(lunarYear)
                if (offset < ld) {
                    isLeap = true
                    month -= 1
                    break
                }
                offset -= ld
                isLeap = true
                continue
            }
            val md = lunarMonthDays(lunarYear, month)
            if (offset < md) break
            offset -= md
            month++
        }

        val lunar = LunarDate(lunarYear, month, offset + 1, isLeap)

        // 3) 月建计数：过「节」+1（与官方同形，只有 %12 / %60 被下游使用）
        var monthIdx = 24 + 12 * (date.year - 2001) + (date.month - 1)
        val jieDay = jieDayOfMonth(date.year, date.month)
        if (jieDay in 1..28 && date.day >= jieDay) monthIdx++

        // 4) 干支日序号
        val dayNum = (date.epochDay - EPOCH.epochDay) + EPOCH_GANZHI_INDEX

        return DayInfo(
            date = date,
            lunar = lunar,
            monthIdx = monthIdx,
            dayNum = dayNum,
            ganzhi = Ganzhi(
                year = GAN[(lunarYear - 4).floorMod(10)] + ZHI[(lunarYear - 4).floorMod(12)],
                month = monthGanzhiOf(lunarYear, monthIdx),
                day = GAN[dayNum.floorMod(10)] + ZHI[dayNum.floorMod(12)],
            ),
            solarTerm = solarTermOf(date),
            daysToNextJie = daysToNextJie(date),
        )
    }

    /**
     * 月干支：五虎遁 —— 寅月干 = (年干 % 5) * 2 + 2，其后逐月 +1。
     *
     * [lunarYear] 取**农历年**（年柱以正月初一分界，与官方一致）；
     * [monthIdx] 为月建计数，`% 12` 即月支；月序以寅 = 1 计。
     */
    fun monthGanzhiOf(lunarYear: Int, monthIdx: Int): String {
        val zhi = monthIdx.floorMod(12)
        val order = (zhi - 2).floorMod(12) + 1
        val yearGan = (lunarYear - 4).floorMod(10)
        val gain = (yearGan % 5 * 2 + 2 + order - 1).floorMod(10)
        return GAN[gain] + ZHI[zhi]
    }

    /** 距下一个「节」（换月点）的天数，0 表示今天就是节。 */
    fun daysToNextJie(date: SolarDate): Int {
        var cursor = date
        for (i in 0..62) {
            if (isJie(cursor)) return i
            cursor = cursor.plusDays(1)
        }
        return 0
    }

    /** 当日节气是否为「节」（而非「气」）。 */
    fun isJie(date: SolarDate): Boolean {
        if (date.year !in LunarTables.MIN_YEAR..LunarTables.MAX_YEAR) return false
        for (k in 0 until 24 step 2) {
            if (k / 2 + 1 != date.month) continue
            val day = solarTermDay(date.year, k)
            if (day in 1..28 && day == date.day) return true
        }
        return false
    }

    /**
     * 周次 —— 官方口径：`Calendar.WEEK_OF_YEAR` + `minimalDaysInFirstWeek = 1`。
     *
     * 官方 `getWeekOfYear()` 原文（jadx `LifeTimeLineAlmanacWeatherNewCard.java:625-636`）：
     * ```
     * Calendar calendar = Calendar.getInstance();
     * calendar.setFirstDayOfWeek(l0.p(ctx).o0() == 0 ? 1 : 2); // 0 = 周日、其余 = 周一
     * calendar.setMinimalDaysInFirstWeek(1);
     * calendar.set(y, m - 1, d);
     * return calendar.get(3);
     * ```
     * 这里直接调用 `java.util.Calendar`，与官方**逐位一致**（包括年末最后一周边界的归属），
     * 因此不要改成 ISO 公式：两者在跨年附近会差一周。
     *
     * @param weekStart 每周起始日；对应官方设置项 `l0.o0()` 的默认值 0（周日）。
     */
    fun weekOfYear(date: SolarDate, weekStart: WeekStart = WeekStart.SUNDAY): Int {
        val c = java.util.Calendar.getInstance()
        c.firstDayOfWeek = if (weekStart == WeekStart.SUNDAY) {
            java.util.Calendar.SUNDAY
        } else {
            java.util.Calendar.MONDAY
        }
        c.minimalDaysInFirstWeek = 1
        c.set(date.year, date.month - 1, date.day)
        return c.get(java.util.Calendar.WEEK_OF_YEAR)
    }

    /**
     * 两个公历日期相差的天数（`to - from`）。
     *
     * 官方摘要卡 `getDayIntervalDescription()`（jadx `LifeTimeLineAlmanacWeatherNewCard.java:549-566`）
     * 口径是「今天 00:00 → 选中日 00:00」的整日差：`(target - today) / 86400000`，
     * 结果为 0 时**不显示**，负数显示「N天前」，正数显示「N天后」。
     */
    fun daysBetween(from: SolarDate, to: SolarDate): Int = to.epochDay - from.epochDay

    /**
     * 农历 → 公历（反向换算）。
     *
     * [isLeapMonth] 为 true 时表示取该月的闰月；若该年没有这个闰月，会忽略该参数按普通月处理。
     */
    fun lunarToSolar(lunarYear: Int, month: Int, day: Int, isLeapMonth: Boolean = false): SolarDate {
        require(lunarYear in LunarTables.MIN_YEAR..LunarTables.MAX_YEAR) { "农历表仅覆盖 1900–2101 年" }
        require(month in 1..12) { "月份需在 1..12" }
        val leap = leapMonth(lunarYear)
        val useLeap = isLeapMonth && leap == month
        val maxDay = if (useLeap) leapDays(lunarYear) else lunarMonthDays(lunarYear, month)
        require(day in 1..maxDay) { "${lunarYear}年${month}月只有 $maxDay 天" }

        var offset = 0
        for (y in LunarTables.MIN_YEAR until lunarYear) offset += lunarYearDays(y)
        for (m in 1 until month) {
            offset += lunarMonthDays(lunarYear, m)
            if (leap == m) offset += leapDays(lunarYear)
        }
        if (useLeap) offset += lunarMonthDays(lunarYear, month)
        offset += day - 1
        return EPOCH.plusDays(offset)
    }

    /** 某农历年某月的天数（闰月另算）。 */
    fun daysOfLunarMonth(lunarYear: Int, month: Int, isLeapMonth: Boolean = false): Int =
        if (isLeapMonth && leapMonth(lunarYear) == month) leapDays(lunarYear) else lunarMonthDays(lunarYear, month)

    // ------------------------------------------------------------------ 月历网格

    /**
     * 生成 [year] 年 [month] 月的月历网格（含相邻月补位，5 或 6 行 × 7 列）。
     *
     * 补位用**相邻月的真实日期**，与官方 App 一致；由调用方决定是否灰显。
     */
    fun monthGrid(year: Int, month: Int, weekStart: WeekStart = WeekStart.SUNDAY): List<MonthCell> {
        val first = SolarDate(year, month, 1)
        val leading = if (weekStart == WeekStart.SUNDAY) {
            first.dayOfWeek % 7 // 周日=0 … 周六=6
        } else {
            first.dayOfWeek - 1 // 周一=0 … 周日=6
        }
        val total = leading + first.daysInMonth
        val rows = if (total <= 35) 5 else 6
        val startDate = first.plusDays(-leading)
        return (0 until rows * 7).map { i ->
            val d = startDate.plusDays(i)
            MonthCell(dayOf(d), d.year == year && d.month == month)
        }
    }

    // --------------------------------------------------------------------- 工具

    /** 千分位友好的农历日期文本，用于月历格子的小字。 */
    fun cellLunarText(info: DayInfo): String = when {
        info.lunar.day == 1 -> info.lunar.monthName
        else -> info.lunar.dayName
    }
}

internal fun Int.floorMod(m: Int): Int = ((this % m) + m) % m
