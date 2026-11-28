package app.wannianli.lunar

/**
 * 纯公历日期值类型（不依赖 java.time，minSdk 24 上无需 desugaring）。
 *
 * 内部以「1970-01-01 起的天数」为基准，所有运算走整数，跨世纪也不会溢出。
 */
data class SolarDate(val year: Int, val month: Int, val day: Int) : Comparable<SolarDate> {

    /** 距 1970-01-01 的天数（1970-01-01 = 0，负数即 1970 之前）。 */
    val epochDay: Int
        get() = daysFromCivil(year, month, day)

    /** 星期：1 = 周一 … 7 = 周日。 */
    val dayOfWeek: Int
        get() = ((epochDay + 3).mod(7)) + 1 // 1970-01-01 是周四

    val daysInMonth: Int
        get() = daysInMonth(year, month)

    fun plusDays(n: Int): SolarDate = ofEpochDay(epochDay + n)

    fun plusMonths(n: Int): SolarDate {
        var y = year
        var m = month + n
        while (m > 12) { m -= 12; y++ }
        while (m < 1) { m += 12; y-- }
        val d = day.coerceAtMost(daysInMonth(y, m))
        return SolarDate(y, m, d)
    }

    fun firstDayOfMonth(): SolarDate = SolarDate(year, month, 1)

    override fun compareTo(other: SolarDate): Int = epochDay.compareTo(other.epochDay)

    override fun toString(): String = "%04d-%02d-%02d".format(year, month, day)

    companion object {
        fun ofEpochDay(epochDay: Int): SolarDate {
            // Howard Hinnant 的 days_from_civil 逆运算
            val z = epochDay + 719468
            val era = (if (z >= 0) z else z - 146096) / 146097
            val doe = z - era * 146097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = if (mp < 10) mp + 3 else mp - 9
            return SolarDate(if (m <= 2) y + 1 else y, m, d)
        }

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> throw IllegalArgumentException("bad month $month")
        }

        fun isLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

        internal fun daysFromCivil(y: Int, m: Int, d: Int): Int {
            val yy = if (m <= 2) y - 1 else y
            val era = (if (yy >= 0) yy else yy - 399) / 400
            val yoe = yy - era * 400
            val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146097 + doe - 719468
        }
    }
}
