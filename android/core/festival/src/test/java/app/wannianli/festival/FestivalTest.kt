package app.wannianli.festival

import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FestivalTest {

    private fun text(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)?.bufferedReader(Charsets.UTF_8)?.readText()
            ?: error("$name missing")

    private val repo by lazy { FestivalRepository(text("festivals.tsv"), text("holidays.tsv")) }

    private fun label(y: Int, m: Int, d: Int): DayLabel =
        DayLabelResolver.resolve(LunarEngine.dayOf(SolarDate(y, m, d)), repo)

    @Test
    fun `月历格长节日名先查短名表再截断到 4 字`() {
        assertEquals(DayLabelKind.FESTIVAL, label(2027, 3, 15).kind)
        // 官方 tools/notice/b.f21470a：消费者权益日 → 消费者日
        assertEquals("消费者日", label(2027, 3, 15).text)
        // 表外长名硬截断到 4 字（MyMonthView.java:2779-2780）
        assertEquals("澳门回归", label(2026, 12, 20).text)
        assertEquals("辛亥革命", label(2026, 10, 10).text)
        // 7/1 同时是「建党节」和「香港回归纪念日」：主标签取建党节，
        // 香港回归按官方是主标签下方的小标签（本轮未做，见 docs/11 R19）
        assertEquals("建党节", label(2026, 7, 1).text)
        // 表内长名按短名显示
        assertEquals("公祭日", label(2026, 12, 13).text)
        assertEquals("抗战胜利", label(2026, 9, 3).text)
        assertEquals("九一八", label(2026, 9, 18).text)
        assertEquals("烈士纪念", label(2026, 9, 30).text)
        assertEquals("日本投降", label(2026, 8, 15).text)
        assertEquals("航海日", label(2026, 7, 11).text)
    }

    @Test
    fun `截图1 节气优先于普通农历日但低于节日`() {
        // 2027-03-06 是惊蛰，且无节日 → 显示节气
        assertEquals("惊蛰", label(2027, 3, 6).text)
        assertEquals(DayLabelKind.SOLAR_TERM, label(2027, 3, 6).kind)
        // 2027-03-08 妇女节
        assertEquals("妇女节", label(2027, 3, 8).text)
    }

    @Test
    fun `农历节日与春节`() {
        assertEquals("春节", label(2027, 2, 6).text) // 2027 正月初一
        assertEquals("元宵节", label(2027, 2, 20).text)
        assertEquals("中秋节", label(2027, 9, 15).text)
    }

    @Test
    fun `除夕在小月也能命中`() {
        // 2027 腊月是小月（29 天），除夕应落在腊月最后一天
        val lastDay = SolarDate(2028, 1, 25) // 2028-01-25 = 2027 年腊月廿九
        val info = LunarEngine.dayOf(lastDay)
        assertEquals(12, info.lunar.month)
        val names = repo.festivalsOf(info).map { it.name }
        assertTrue("除夕" in names, "2027 除夕应命中腊月最后一天，实际 $names")
    }

    @Test
    fun `起始年限制生效`() {
        // 消费者权益日自 1983 年起
        assertTrue(repo.festivalsOf(LunarEngine.dayOf(SolarDate(1980, 3, 15))).none { it.name == "消费者权益日" })
        assertTrue(repo.festivalsOf(LunarEngine.dayOf(SolarDate(1985, 3, 15))).any { it.name == "消费者权益日" })
    }

    @Test
    fun `浮动节日`() {
        assertEquals("母亲节", label(2027, 5, 9).text)   // 2027 年 5 月第 2 个周日
        assertEquals("父亲节", label(2027, 6, 20).text)  // 6 月第 3 个周日
        assertEquals("感恩节", label(2027, 11, 25).text) // 11 月第 4 个周四
    }

    @Test
    fun `初一月名与普通农历日`() {
        // 2027-03-08 是农历二月初一，但被「妇女节」覆盖
        assertEquals("妇女节", label(2027, 3, 8).text)

        // 在 2027 年 4 月找一天没有任何节日/节气/时令覆盖，应落到农历日或初一月名
        var checked = 0
        var cursor = SolarDate(2027, 4, 1)
        while (cursor.month == 4) {
            val info = LunarEngine.dayOf(cursor)
            val l = DayLabelResolver.resolve(info, repo)
            if (l.kind == DayLabelKind.LUNAR_DAY) {
                assertEquals(info.lunar.dayName, l.text)
                checked++
            } else if (l.kind == DayLabelKind.LUNAR_MONTH) {
                assertEquals(info.lunar.monthName, l.text)
                checked++
            }
            cursor = cursor.plusDays(1)
        }
        assertTrue(checked >= 20, "4 月应有大部分日期落到农历日/月名，实际 $checked")
    }

    @Test
    fun `数九只在交九当天出现在月历`() {
        // 2026 冬至 = 12/22：二九 12/31、三九 2027-01-09、四九 01-18、五九 01-27。
        // 官方月历只在每段第 1 天标时令，段中日子回到农历日。
        val seasonal = (1..31).mapNotNull { day ->
            label(2027, 1, day).takeIf { it.kind == DayLabelKind.SEASONAL }
        }
        assertEquals(listOf("三九", "四九", "五九"), seasonal.map { it.text })

        assertEquals("冬二九", label(2026, 12, 31).text)
        assertEquals(DayLabelKind.LUNAR_DAY, label(2027, 1, 10).kind)
        assertEquals(DayLabelKind.LUNAR_DAY, label(2027, 1, 19).kind)

        // 三伏期间（2026-07-15 初伏 / 07-25 中伏）只在首日出现
        assertEquals("初伏", label(2026, 7, 15).text)
        assertEquals(DayLabelKind.LUNAR_DAY, label(2026, 7, 16).kind)
        assertEquals("中伏", label(2026, 7, 25).text)
    }

    @Test
    fun `调休表可查`() {
        assertEquals(HolidayStatus.REST, repo.holidayStatusOf(SolarDate(2025, 1, 1)))
        assertEquals(HolidayStatus.WORK, repo.holidayStatusOf(SolarDate(2025, 1, 26)))
        assertNull(repo.holidayStatusOf(SolarDate(2027, 3, 15)))
        assertNotNull(repo.holidayStatusOf(SolarDate(2025, 10, 1)))
    }

    @Test
    fun `寒衣节与下元节按农历显示`() {
        assertEquals("寒衣节", label(2026, 11, 9).text)
        assertEquals(DayLabelKind.FESTIVAL, label(2026, 11, 9).kind)
        assertEquals("下元节", label(2026, 11, 23).text)
        assertEquals(DayLabelKind.FESTIVAL, label(2026, 11, 23).kind)
    }

    @Test
    fun `大学生节不占用月历格子`() {
        // 2026-11-17 是农历十月初九；官方格子显示「初九」而不是「大学生节」
        assertEquals("初九", label(2026, 11, 17).text)
        assertEquals(DayLabelKind.LUNAR_DAY, label(2026, 11, 17).kind)
    }

    @Test
    fun `数据完整性`() {
        assertEquals(58, repo.festivalCount)
        assertTrue(repo.holidayCount > 100)
    }
}

/** 节日详情数据测试。 */
class FestivalDetailTest {

    private val repo by lazy { FestivalDetailRepository.fromClasspath() }

    @Test
    fun `详情数据完整加载`() {
        assertTrue(repo.count >= 150, "应载入 ≥150 条详情，实际 ${repo.count}")
    }

    @Test
    fun `春节详情含简介与标签`() {
        val d = repo.detailOf("春节")
        assertNotNull(d, "春节应有详情")
        assertEquals("春节", d.disp_name)
        assertTrue(d.cards.isNotEmpty())
        val intro = d.cards.first()
        assertEquals("简介", intro.title)
        assertTrue(intro.tags.any { it.title == "别称" && it.value == "新春" })
        assertTrue(intro.paragraphs.isNotEmpty())
    }

    @Test
    fun `节气也有详情`() {
        assertTrue(repo.hasDetail("大寒"))
        assertTrue(repo.hasDetail("惊蛰"))
    }

    @Test
    fun `不存在的节日返回 null`() {
        assertNull(repo.detailOf("不存在的节日"))
        assertTrue(!repo.hasDetail("不存在的节日"))
    }

    @Test
    fun `空行会被过滤`() {
        repo.detailOf("春节")!!.cards.forEach { card ->
            assertTrue(card.paragraphs.none { it.isBlank() }, "卡片「${card.title}」不应有空段落")
        }
    }
}

/** 年度节日枚举测试。 */
class YearFestivalsTest {

    private fun text(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)?.bufferedReader(Charsets.UTF_8)?.readText()
            ?: error("$name missing")

    private val repo by lazy { FestivalRepository(text("festivals.tsv"), text("holidays.tsv")) }

    @Test
    fun `2027 年节日日期换算正确`() {
        val list = repo.festivalsOfYear(2027)
        fun dateOf(name: String) = list.first { it.first.name == name }.second
        assertEquals(app.wannianli.lunar.SolarDate(2027, 2, 6), dateOf("春节"))
        // 除夕属于「农历 2027 年」的年末，即 2028-01-25（2027 年腊月是小月 29 天）
        assertEquals(app.wannianli.lunar.SolarDate(2028, 1, 25), dateOf("除夕"))
        assertEquals(app.wannianli.lunar.SolarDate(2027, 3, 15), dateOf("消费者权益日"))
        assertEquals(app.wannianli.lunar.SolarDate(2027, 10, 1), dateOf("国庆节"))
    }

    @Test
    fun `浮动节日按星期计算`() {
        val list = repo.festivalsOfYear(2027)
        fun dateOf(name: String) = list.first { it.first.name == name }.second
        assertEquals(7, dateOf("母亲节").dayOfWeek)
        assertEquals(7, dateOf("父亲节").dayOfWeek)
        assertEquals(4, dateOf("感恩节").dayOfWeek)
    }

    @Test
    fun `按日期排序且数量合理`() {
        val list = repo.festivalsOfYear(2027)
        assertTrue(list.size > 40, "一年应有 40+ 节日，实际 ${list.size}")
        list.zipWithNext().forEach { (a, b) ->
            assertTrue(a.second <= b.second, "未按日期排序：${a.second} > ${b.second}")
        }
    }
}

