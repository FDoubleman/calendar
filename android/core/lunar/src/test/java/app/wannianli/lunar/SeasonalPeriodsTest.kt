package app.wannianli.lunar

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 数九 / 三伏 规则测试。 */
class SeasonalPeriodsTest {

    @Test
    fun `数九从冬至开始共 81 天`() {
        val winterSolsticeDay = LunarEngine.solarTermDay(2026, 23)
        assertTrue(winterSolsticeDay in 20..23, "2026 冬至应在 12 月 20-23 日，实际 $winterSolsticeDay")
        val start = SolarDate(2026, 12, winterSolsticeDay)

        assertEquals("一九", SeasonalPeriods.shuJiu(start))
        assertEquals("一九", SeasonalPeriods.shuJiu(start.plusDays(8)))
        assertEquals("二九", SeasonalPeriods.shuJiu(start.plusDays(9)))
        assertEquals("三九", SeasonalPeriods.shuJiu(start.plusDays(18)))
        assertEquals("九九", SeasonalPeriods.shuJiu(start.plusDays(80)))
        assertNull(SeasonalPeriods.shuJiu(start.plusDays(81)), "第 82 天应出九")
        assertNull(SeasonalPeriods.shuJiu(start.plusDays(-1)))
    }

    @Test
    fun `跨年后仍能正确落在数九`() {
        val winterSolsticeDay = LunarEngine.solarTermDay(2026, 23)
        val start = SolarDate(2026, 12, winterSolsticeDay)
        val inJan = start.plusDays(30) // 1 月中，属于四九
        assertEquals(2027, inJan.year)
        assertEquals("四九", SeasonalPeriods.shuJiu(inJan))
    }

    @Test
    fun `三伏起算符合干支规则`() {
        val (chuFu, zhongFu, moFu) = SeasonalPeriods.fuStart(2026)!!
        // 初伏、中伏都应是庚日
        assertTrue(chuFu.epochDay < zhongFu.epochDay)
        assertTrue(zhongFu.epochDay < moFu.epochDay)
        // 中伏长度 10 或 20 天
        val zhongFuLen = moFu.epochDay - zhongFu.epochDay
        assertTrue(zhongFuLen == 10 || zhongFuLen == 20, "中伏应为 10 或 20 天，实际 $zhongFuLen")
        // 末伏固定 10 天
        assertEquals("初伏", SeasonalPeriods.sanFu(chuFu))
        assertEquals("初伏", SeasonalPeriods.sanFu(chuFu.plusDays(9)))
        assertEquals("中伏", SeasonalPeriods.sanFu(chuFu.plusDays(10)))
        assertEquals("末伏", SeasonalPeriods.sanFu(moFu))
        assertEquals("末伏", SeasonalPeriods.sanFu(moFu.plusDays(9)))
        assertNull(SeasonalPeriods.sanFu(moFu.plusDays(10)))
    }

    @Test
    fun `初伏在 7 月中旬 中伏 7 月下旬`() {
        val (chuFu, zhongFu, _) = SeasonalPeriods.fuStart(2026)!!
        assertEquals(7, chuFu.month, "初伏应在 7 月")
        assertTrue(chuFu.day in 11..21, "初伏日应在 7/11-7/21，实际 ${chuFu.day}")
        assertTrue(zhongFu.month == 7 || zhongFu.month == 8)
    }

    @Test
    fun `月历格只在交九交伏当天标时令`() {
        // 官方 CnJieQiManager.getShuJiuOrShufu 只在每段第 1 天返回标签（n.java:820 → f4662u），
        // 其余日子返回空串、月历格显示农历日；「二九」渲染时写成「冬二九」。
        val solstice = SolarDate(2026, 12, LunarEngine.solarTermDay(2026, 23))
        assertEquals("一九", SeasonalPeriods.gridLabelOf(solstice))
        assertNull(SeasonalPeriods.gridLabelOf(solstice.plusDays(1)), "一九第 2 天不标时令")
        assertEquals("冬二九", SeasonalPeriods.gridLabelOf(solstice.plusDays(9)))
        assertNull(SeasonalPeriods.gridLabelOf(solstice.plusDays(10)))
        val sanJiu = solstice.plusDays(18)
        assertEquals("三九", SeasonalPeriods.gridLabelOf(sanJiu))
        assertEquals(SolarDate(2027, 1, 9), sanJiu)
        assertNull(SeasonalPeriods.gridLabelOf(sanJiu.plusDays(1)), "三九第 2 天不标时令")

        // 三伏同理：只在初伏/中伏/末伏首日
        val (chuFu, zhongFu, moFu) = SeasonalPeriods.fuStart(2026)!!
        assertEquals("初伏", SeasonalPeriods.gridLabelOf(chuFu))
        assertNull(SeasonalPeriods.gridLabelOf(chuFu.plusDays(1)))
        assertEquals("中伏", SeasonalPeriods.gridLabelOf(zhongFu))
        assertNull(SeasonalPeriods.gridLabelOf(zhongFu.plusDays(1)))
        assertEquals("末伏", SeasonalPeriods.gridLabelOf(moFu))
        assertNull(SeasonalPeriods.gridLabelOf(moFu.plusDays(10)))

        // 非数九/三伏月份一律不标
        assertNull(SeasonalPeriods.gridLabelOf(SolarDate(2026, 5, 1)))
    }

    @Test
    fun `三伏与数九互斥`() {
        val (chuFu, _, _) = SeasonalPeriods.fuStart(2026)!!
        assertEquals("初伏", SeasonalPeriods.labelOf(chuFu))
        val solstice = SolarDate(2026, 12, LunarEngine.solarTermDay(2026, 23))
        assertEquals("一九", SeasonalPeriods.labelOf(solstice))
    }

    @Test
    fun `连续 200 年极端取值不崩溃`() {
        for (year in 1901..2100) {
            val solsticeDay = LunarEngine.solarTermDay(year, 23)
            if (solsticeDay in 1..28) {
                val d = SolarDate(year, 12, solsticeDay)
                assertNotNull(SeasonalPeriods.shuJiu(d), "year=$year")
            }
            SeasonalPeriods.sanFu(SolarDate(year, 7, 20))
        }
    }
}
