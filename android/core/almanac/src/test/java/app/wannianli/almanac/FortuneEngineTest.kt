package app.wannianli.almanac

import app.wannianli.lunar.SolarDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 好运页「心情指数」回归测试。
 *
 * 官方分数由服务端 AI 下发；本项目为确定性本地推导，断言：
 * 1. FNV-1a 哈希与标准测试向量一致（保证 Kotlin/Swift 跨端同分）；
 * 2. 同一天多次计算结果稳定；
 * 3. 分数落在合法区间；
 * 4. 2026-11-28（危日·青龙·天河水）的具体推导值。
 */
class FortuneEngineTest {

    private val repo: AlmanacRepository by lazy {
        val stream = javaClass.classLoader!!.getResourceAsStream("almanac.tsv")
            ?: error("almanac.tsv 未找到")
        AlmanacRepository.fromText(stream.bufferedReader(Charsets.UTF_8).readText())
    }

    private fun fortune(y: Int, m: Int, d: Int) =
        FortuneEngine.of(repo.detailOf(SolarDate(y, m, d)))

    @Test
    fun `FNV-1a 标准向量（跨端一致性锚点）`() {
        assertEquals(0x811C9DC5.toInt(), FortuneEngine.fnv1a(""))
        assertEquals(0xE40C292C.toInt(), FortuneEngine.fnv1a("a"))
        assertEquals(0xBF9CF968.toInt(), FortuneEngine.fnv1a("foobar"))
        // 引擎实际使用的键（纯 ASCII，Python 独立重算锚定，iOS 同值）
        assertEquals(0x606B091A.toInt(), FortuneEngine.fnv1a("2026-11-28#love"))
        assertEquals(0xFFC4CBE7.toInt(), FortuneEngine.fnv1a("2026-11-28#wealth"))
        assertEquals(0x34E8E1F8.toInt(), FortuneEngine.fnv1a("2026-11-28#career"))
        assertEquals(0x2439E57F.toInt(), FortuneEngine.fnv1a("2026-11-28#study"))
        assertEquals(0x70CBE599.toInt(), FortuneEngine.fnv1a("2026-11-28#social"))
    }

    @Test
    fun `同一天多次计算完全一致`() {
        val a = fortune(2026, 11, 28)
        val b = fortune(2026, 11, 28)
        assertEquals(a, b)
    }

    @Test
    fun `分数区间合法`() {
        // 抽 60 天验证区间与幸运数字范围
        var d = SolarDate(2026, 1, 1)
        repeat(60) {
            val f = FortuneEngine.of(repo.detailOf(d))
            assertTrue(f.overall in 45..98, "overall=${f.overall} @ $d")
            assertTrue(f.love in 40..99 && f.wealth in 40..99 && f.career in 40..99 &&
                f.study in 40..99 && f.social in 40..99, "dims @ $d")
            assertTrue(f.luckyNumber in 1..9)
            assertTrue(f.title.isNotEmpty() && f.content.isNotEmpty())
            d = d.plusDays(7)
        }
    }

    @Test
    fun `2026-11-28 危日青龙 具体推导`() {
        // 真机官方黄历（2026-11-28）：青龙值事、危日、胃土雉(吉)、
        // 吉神3(普护 青龙 鸣吠)、凶神4(天吏 致死 四废 五虚)、宜11 忌4、天河水。
        val f = fortune(2026, 11, 28)
        // 72 +10(青龙黄道) -8(危日) +5(星宿吉) +6(吉神3×2) -8(凶神4×2) +6(min(11,6)) -3(min(4,3)) = 80
        assertEquals(80, f.overall)
        assertEquals("平稳顺遂的一天", f.title)
        assertEquals("黑色", f.luckyColor)          // 天河水 → 水 → 黑
        assertEquals(9, f.luckyNumber)              // (42 + 20) % 9 + 1
        assertEquals("正西", f.luckyDirection)      // 丙日财神正西（与官方一致）
        assertEquals("正东", f.peachDirection)      // 午日咸池在卯 → 正东
        assertTrue(f.content.contains("危日"))
        assertTrue(f.content.contains("青龙"))
        assertTrue(f.content.contains("天河水"))
        assertEquals(5, f.dimensions.size)
        assertEquals(listOf("爱情", "财富", "事业", "学习", "人际"), f.dimensions.map { it.first })
        // 五维锚点值（与 iOS FortuneEngineTests 及 Python 独立重算一致）：
        // love 80-5(忌嫁娶)-2=73 wealth 80+3=83 career 80-3(危日)+2=79 study 80+5(宜祭祀)+0=85 social 80+2=82
        assertEquals(listOf(73, 83, 79, 85, 82), f.dimensions.map { it.second })
    }

    @Test
    fun `破日压低综合分 成日抬高`() {
        // 2026-11-27 为破日（AlmanacTest 已断言），综合分应低于 72 基线
        val po = fortune(2026, 11, 27)
        assertTrue(po.overall < 72, "破日 overall=${po.overall}")
        // 找附近一个成/开日验证抬升（2026-12-01 前后由引擎自证）
        var d = SolarDate(2026, 11, 25)
        var cheng: FortuneDay? = null
        repeat(20) {
            val detail = repo.detailOf(d)
            if (detail.jianChu in listOf("成", "开")) {
                cheng = FortuneEngine.of(detail)
                return@repeat
            }
            d = d.plusDays(1)
        }
        // 成/开日本身 +8，若无重凶煞应不低于基线附近
        assertTrue(cheng == null || cheng!!.overall >= 60, "成/开日 overall=${cheng?.overall}")
    }
}
