package app.wannianli.lunar

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 农历引擎回归测试。
 *
 * 基准值来自：① 两张官方 App 真机截图；② 公开历法（春节、闰月、2033 年问题）。
 * 参考实现对拍脚本见仓库 `tools/verify_almanac.py`。
 */
class LunarEngineTest {

    private fun d(y: Int, m: Int, day: Int) = SolarDate(y, m, day)

    @Test
    fun `截图2 2026-11-27 农历与干支`() {
        val info = LunarEngine.dayOf(d(2026, 11, 27))
        assertEquals("十月十九", info.lunarDisplay)
        assertEquals("丙午", info.ganzhi.year)
        assertEquals("己亥", info.ganzhi.month)
        assertEquals("乙巳", info.ganzhi.day)
        assertEquals("马", info.zodiac)
        assertEquals("周五", info.weekName)
        assertEquals(48, info.weekOfYear)
    }

    @Test
    fun `截图1 2027-03-15 农历`() {
        val info = LunarEngine.dayOf(d(2027, 3, 15))
        assertEquals("二月初八", info.lunarDisplay)
        assertEquals("癸巳", info.ganzhi.day)
    }

    @Test
    fun `节气 2027-03-06 是惊蛰`() {
        assertEquals("惊蛰", LunarEngine.solarTermOf(d(2027, 3, 6)))
        assertNull(LunarEngine.solarTermOf(d(2027, 3, 7)))
        assertTrue(LunarEngine.isJie(d(2027, 3, 6)))
        assertTrue(!LunarEngine.isJie(d(2027, 3, 21)), "春分是「气」不是「节」")
    }

    @Test
    fun `春节与闰月（公开历法基准）`() {
        val cases = mapOf(
            d(1900, 1, 31) to "正月初一",
            d(2000, 2, 5) to "正月初一",
            d(2024, 2, 10) to "正月初一",
            d(2020, 5, 23) to "闰四月初一",
            d(1987, 7, 26) to "闰六月初一",
            d(2033, 12, 22) to "闰冬月初一", // 著名的「2033 年问题」
        )
        cases.forEach { (date, expect) ->
            assertEquals(expect, LunarEngine.dayOf(date).lunarDisplay, "date=$date")
        }
    }

    @Test
    fun `日干支基准 1900-01-31 为甲辰`() {
        val info = LunarEngine.dayOf(d(1900, 1, 31))
        assertEquals("甲辰", info.ganzhi.day)
    }

    @Test
    fun `农历年长度与闰月天数自洽`() {
        for (year in 1900..2101) {
            var sum = 0
            for (m in 1..12) sum += LunarEngine.lunarMonthDays(year, m)
            sum += LunarEngine.leapDays(year)
            assertEquals(LunarEngine.lunarYearDays(year), sum, "year=$year")
        }
    }

    @Test
    fun `月历网格：6 行或 5 行且补位是相邻月真实日期`() {
        val grid = LunarEngine.monthGrid(2027, 3, WeekStart.SUNDAY)
        assertEquals(35, grid.size, "2027-03 从周日开头、共 32 格 → 5 行足够")
        assertEquals(SolarDate(2027, 2, 28), grid.first().info.date, "周日开头 → 前面补 2 月 28 日")
        assertEquals(31, grid.count { it.inCurrentMonth })
        // 连续 42 天
        grid.zipWithNext().forEach { (a, b) ->
            assertEquals(1, b.info.date.epochDay - a.info.date.epochDay)
        }
    }

    @Test
    fun `周一为起始时网格行数正确`() {
        val grid = LunarEngine.monthGrid(2027, 2, WeekStart.MONDAY)
        assertEquals(35, grid.size, "2027-02 从周一开始只需 5 行")
        assertEquals(1, grid.first().info.date.day)
    }

    @Test
    fun `需要 6 行的月份`() {
        // 2026-11：周日开头，11/1 是周日 → 1 + 30 = 31 格；但 2027-08 之类需要 6 行
        val grid = LunarEngine.monthGrid(2027, 8, WeekStart.MONDAY) // 8/1 是周日 → leading 6
        assertEquals(42, grid.size, "2027-08 leading=6 → 37 格 → 6 行")
    }

    @Test
    fun `1900-2101 每天可算且农历日序连续`() {
        var cursor = LunarEngine.MIN_DATE
        var prev = LunarEngine.dayOf(cursor)
        var count = 0
        while (cursor < LunarEngine.MAX_DATE) {
            cursor = cursor.plusDays(1)
            val cur = LunarEngine.dayOf(cursor)
            assertTrue(cur.lunar.day in 1..30, "bad lunar day at $cursor")
            assertTrue(cur.lunar.month in 1..12, "bad lunar month at $cursor")
            val expected = if (prev.lunar.day >= 29 && cur.lunar.day == 1) 1 else prev.lunar.day + 1
            assertEquals(expected, cur.lunar.day, "date=$cursor")
            prev = cur
            count++
        }
        assertTrue(count > 73000, "应覆盖 7.3 万天以上，实际 $count")
    }

    @Test
    fun `官方周次（minimalDaysInFirstWeek = 1，不是 ISO）`() {
        // 真机对照：原版 APK 10.1.0（1260x2800@560dpi）
        //   · 2026-11-30 选中 → 摘要卡「第49周 周一 2天后」
        //   · 2027-01-01 选中 → 摘要卡「第1周 周五 34天后」（ISO 口径这里是 2026 年第 53 周）
        assertEquals(48, LunarEngine.dayOf(d(2026, 11, 27)).weekOfYear)
        assertEquals(49, LunarEngine.dayOf(d(2026, 11, 30)).weekOfYear)
        assertEquals(1, LunarEngine.dayOf(d(2026, 1, 1)).weekOfYear)
        assertEquals(1, LunarEngine.dayOf(d(2027, 1, 1)).weekOfYear)
        // 含 1/1 的那一周恒为第 1 周 → 2021-01-01（周五）是第 1 周，ISO 会是 2020 年第 53 周
        assertEquals(1, LunarEngine.dayOf(d(2021, 1, 1)).weekOfYear)
        // 每周起始日可配：周一起始时 2026-01-01（周四）仍落在含元旦的那一周
        assertEquals(1, LunarEngine.weekOfYear(d(2026, 1, 1), WeekStart.MONDAY))
    }

    @Test
    fun `摘要卡天差口径`() {
        // 官方 getDayIntervalDescription：今天 → 选中日的整日差，0 表示不显示
        assertEquals(0, LunarEngine.daysBetween(d(2026, 11, 28), d(2026, 11, 28)))
        assertEquals(2, LunarEngine.daysBetween(d(2026, 11, 28), d(2026, 11, 30)))
        assertEquals(34, LunarEngine.daysBetween(d(2026, 11, 28), d(2027, 1, 1)))
        assertEquals(-1, LunarEngine.daysBetween(d(2026, 11, 28), d(2026, 11, 27)))
    }

    @Test
    fun `农历转公历与反向换算互为逆运算`() {
        var cursor = SolarDate(1901, 1, 1)
        var count = 0
        while (cursor < SolarDate(2100, 12, 31)) {
            val info = LunarEngine.dayOf(cursor)
            val back = LunarEngine.lunarToSolar(
                info.lunar.year, info.lunar.month, info.lunar.day, info.lunar.isLeapMonth,
            )
            assertEquals(cursor, back, "round-trip 失败：$cursor -> ${info.lunarDisplay}")
            cursor = cursor.plusDays(17)
            count++
        }
        assertTrue(count > 4000, "应校验 4000+ 天，实际 $count")
    }

    @Test
    fun `闰月反向换算`() {
        // 2020 闰四月
        val leapStart = LunarEngine.lunarToSolar(2020, 4, 1, isLeapMonth = true)
        assertEquals(SolarDate(2020, 5, 23), leapStart)
        val normalStart = LunarEngine.lunarToSolar(2020, 4, 1, isLeapMonth = false)
        assertEquals(SolarDate(2020, 4, 23), normalStart)
        val leapDays = LunarEngine.daysOfLunarMonth(2020, 4, isLeapMonth = true)
        assertEquals(29, leapDays)
    }

    @Test
    fun `春节用农历换算可直接得到公历`() {
        assertEquals(SolarDate(2027, 2, 6), LunarEngine.lunarToSolar(2027, 1, 1))
        assertEquals(SolarDate(2026, 2, 17), LunarEngine.lunarToSolar(2026, 1, 1))
    }
}
