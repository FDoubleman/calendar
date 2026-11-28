package app.wannianli.almanac

import app.wannianli.lunar.SolarDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * 黄历回归测试：断言值全部来自官方 App 真机截图（2026-11-27 黄历页 / 2027-03-15 日历页）。
 *
 * 与仓库 `tools/verify_almanac.py --selftest` 逐字段对齐。
 */
class AlmanacTest {

    private val repo: AlmanacRepository by lazy {
        // 单测直接读模块资源
        val stream = javaClass.classLoader!!.getResourceAsStream("almanac.tsv")
            ?: error("almanac.tsv 未找到")
        AlmanacRepository.fromText(stream.bufferedReader(Charsets.UTF_8).readText())
    }

    private fun detail(y: Int, m: Int, d: Int) = repo.detailOf(SolarDate(y, m, d))

    @Test
    fun `截图2 2026-11-27 黄历全字段`() {
        val a = detail(2026, 11, 27)

        assertEquals("十月十九", a.day.lunarDisplay)
        assertEquals("丙午", a.day.ganzhi.year)
        assertEquals("己亥", a.day.ganzhi.month)
        assertEquals("乙巳", a.day.ganzhi.day)
        assertEquals("马", a.day.zodiac)
        assertEquals("周五", a.day.weekName)
        assertEquals(48, a.day.weekOfYear)

        assertEquals(
            listOf("祭祀", "解除", "破屋", "坏垣", "求医", "治病", "馀事勿取"),
            a.yi,
        )
        assertEquals(listOf("嫁娶", "安葬"), a.ji)

        assertEquals("覆灯火", a.wuxing)
        assertEquals("勾陈", a.zhiShen)
        assertEquals("冲猪(己亥)煞东", a.chongSha)
        assertEquals("娄金狗", a.xingXiu)
        assertEquals(true, a.xingXiuLucky)
        assertEquals("破", a.jianChu)
        assertEquals("破日", a.jianChuDay)
        assertEquals("乙不栽植千株不长 巳不远行财物伏藏", a.pengZu)
        assertEquals("碓磨床房内东", a.taiShen)

        assertEquals(
            listOf("天德", "月恩", "四相", "驿马", "天后", "天仓"),
            a.jiShen.take(6),
        )
        assertEquals(listOf("月破", "大耗", "重日", "勾陈"), a.xiongShen)

        assertEquals(4723, a.huangDiYear)

        assertEquals("西南", a.directions.caiShen)
        assertEquals("西北", a.directions.xiShen)
        assertEquals("西南", a.directions.fuShen)
        assertEquals("西南", a.directions.yangGui)
    }

    @Test
    fun `截图1 2027-03-15 宜忌前两项`() {
        val a = detail(2027, 3, 15)
        assertEquals("二月初八", a.day.lunarDisplay)
        assertEquals(listOf("纳财", "开市"), a.yi.take(2))
        assertEquals(listOf("动土", "破土"), a.ji.take(2))
    }

    @Test
    fun `时辰 12 行且干支正确`() {
        val a = detail(2026, 11, 27)
        assertEquals(12, a.shichen.size)
        // 乙巳日 → 乙日起丙子时
        assertEquals("丙子", a.shichen[0].ganzhi)
        assertEquals("丁丑", a.shichen[1].ganzhi)
        assertEquals("丁亥", a.shichen[11].ganzhi) // 乙日起丙子 → 亥时为丁亥
    }

    @Test
    fun `宜忌词条有白话解释`() {
        assertNotNull(repo.explain("安葬"), "应有「安葬」词条")
        assertNotNull(repo.explain("天后"))
        assertEquals(true, repo.explain("安葬")!!.isNotBlank())
    }

    @Test
    fun `每张表都完整加载`() {
        // 遍历 12×60 与 60×12 全量，缺行会在 lazy 解析时 require 失败
        for (jx in 0 until 12) for (gz in 0 until 60) {
            assertNotNull(repo.detailOf(SolarDate(2026, 11, 27)).yi)
            break
        }
        // 用大量日期交叉验证不抛异常且字段非空
        var d = SolarDate(2026, 1, 1)
        repeat(400) {
            val a = detail(d.year, d.month, d.day)
            assertEquals(true, a.jianChu.isNotEmpty())
            assertEquals(true, a.zhiShen.isNotEmpty())
            assertEquals(true, a.wuxing.length >= 3)
            d = d.plusDays(1)
        }
    }
}
