package app.wannianli.almanac

import app.wannianli.lunar.DayInfo
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.LunarEngine.GAN
import app.wannianli.lunar.LunarEngine.ZHI
import app.wannianli.lunar.LunarEngine.ZODIAC

/**
 * 黄历公式引擎：建除 / 值神 / 纳音五行 / 星宿 / 冲煞 / 彭祖百忌 / 胎神 / 方位 / 时辰。
 *
 * 全部为纯函数 + 常量表，移植自官方 `tools/almanac/d.java`，
 * 并已用真机截图逐字段比对（见 `docs/06-数据与算法.md` §4 与 09）。
 */
object AlmanacEngine {

    val JIAN_CHU = arrayOf("建", "除", "满", "平", "定", "执", "破", "危", "成", "收", "开", "闭")
    val ZHI_SHEN = arrayOf("青龙", "明堂", "天刑", "朱雀", "金匮", "天德", "白虎", "玉堂", "天牢", "玄武", "司命", "勾陈")

    private val NAYIN = arrayOf(
        "海中", "炉中", "大林", "路旁", "剑锋", "山头", "涧下", "城头", "白蜡", "杨柳",
        "井泉", "屋上", "霹雳", "松柏", "长流", "沙石", "山下", "平地", "壁上", "金箔",
        "覆灯", "天河", "大驿", "钗钏", "桑拓", "大溪", "沙中", "天上", "石榴", "大海",
    )
    private val WUXING = arrayOf("土", "木", "金", "水", "火")
    private val WUXING_GAN = intArrayOf(1, 1, 2, 2, 3, 3, 4, 4, 5, 5)
    private val WUXING_ZHI = intArrayOf(1, 1, 2, 2, 3, 3, 1, 1, 2, 2, 3, 3)

    private val STARS = arrayOf(
        "东方角木蛟-吉", "东方亢金龙-凶", "东方氐土貉-凶", "东方房日兔-吉", "东方心月狐-凶",
        "东方尾火虎-吉", "东方箕水豹-吉", "北方斗木獬-吉", "北方牛金牛-凶", "北方女土蝠-凶",
        "北方虚日鼠-凶", "北方危月燕-凶", "北方室火猪-吉", "北方壁水貐-吉", "西方奎木狼-凶",
        "西方娄金狗-吉", "西方胃土雉-吉", "西方昴日鸡-凶", "西方毕月乌-吉", "西方觜火猴-凶",
        "西方参水猿-吉", "南方井木犴-吉", "南方鬼金羊-凶", "南方柳土獐-凶", "南方星日马-凶",
        "南方张月鹿-吉", "南方翼火蛇-凶", "南方轸水蚓-吉",
    )

    private val PENGZU_GAN = arrayOf(
        "甲不开仓财物耗散", "乙不栽植千株不长", "丙不修灶必见灾殃", "丁不剃头头必生疮",
        "戊不受田田主不祥", "己不破券二比并亡", "庚不经络织机虚张", "辛不合酱主人不尝",
        "壬不汲水更难提防", "癸不词讼理弱敌强",
    )
    private val PENGZU_ZHI = arrayOf(
        "子不问卜自惹祸殃", "丑不冠带主不还乡", "寅不祭祀神鬼不尝", "卯不穿井水泉不香",
        "辰不哭泣必主重丧", "巳不远行财物伏藏", "午不苫盖屋主更张", "未不服药毒气入肠",
        "申不安床鬼祟入房", "酉不会客醉坐颠狂", "戌不吃犬作怪上床", "亥不嫁娶不利新郎",
    )

    internal val FANGWEI = arrayOf("东", "北", "西", "南")

    internal val CAI_SHEN = arrayOf("东北", "西南", "正西", "正西", "正北", "正北", "正东", "正东", "正南", "正南")
    internal val XI_SHEN = arrayOf("东北", "西北", "西南", "正南", "东南", "东北", "西北", "西南", "正南", "东南")
    internal val FU_SHEN = arrayOf("正北", "西南", "西北", "东南", "东北", "正北", "西南", "西北", "东南", "东北")
    internal val YANG_GUI = arrayOf("西南", "西南", "正西", "西北", "东北", "正北", "东北", "东北", "正东", "东南")
    private val YIN_GUI = arrayOf("东北", "正北", "西北", "正西", "西南", "西南", "西南", "正南", "东南", "正东")

    private val TAI_SHEN_A = arrayOf("占门", "碓磨", "厨灶", "仓库", "房床")
    private val TAI_SHEN_B = arrayOf("碓", "厕", "炉", "门", "栖", "床")

    /** 时辰吉凶：6 条硬编码 12 位表，按日支（0..11）每两支一组选取。1 = 吉。 */
    private val SHICHEN_LUCK = arrayOf(
        intArrayOf(1, 1, 0, 1, 0, 0, 1, 0, 1, 1, 0, 0),
        intArrayOf(0, 0, 1, 1, 0, 1, 0, 0, 1, 0, 1, 1),
        intArrayOf(1, 1, 0, 0, 1, 1, 0, 1, 0, 0, 1, 0),
        intArrayOf(1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 0, 0),
        intArrayOf(0, 0, 1, 0, 1, 1, 0, 0, 1, 1, 0, 1),
        intArrayOf(0, 1, 0, 0, 1, 0, 1, 1, 0, 0, 1, 1),
    )

    // ------------------------------------------------------------------ 单项公式

    /** 建除十二神（0..11 索引）。[monthIdx] 月建计数，[dayNum] 干支日序号。 */
    fun jianChuIndex(monthIdx: Int, dayNum: Int): Int =
        ((dayNum - monthIdx.mod(12)) % 12 + 12) % 12

    /** 建除名，如「破」。 */
    fun jianChu(monthIdx: Int, dayNum: Int): String = JIAN_CHU[jianChuIndex(monthIdx, dayNum)]

    /** 建除执位，如「破执位」。官方实现用「开」起始的序列，与数据库 jx 编码一致。 */
    fun zhiWei(monthIdx: Int, dayNum: Int): String {
        val seq = arrayOf("开", "闭", "建", "除", "满", "平", "定", "执", "破", "危", "成", "收")
        val idx = ((dayNum - (monthIdx - 2).mod(12)) % 12 + 12) % 12
        return seq[idx] + "执位"
    }

    /** 值神（黄道黑道十二神）。 */
    fun zhiShen(monthIdx: Int, dayNum: Int): String {
        val idx = ((dayNum + 4) - (monthIdx.mod(60)) * 2)
        return ZHI_SHEN[((idx % 12) + 12) % 12]
    }

    /** 纳音五行，如「覆灯火」。 */
    fun wuxing(dayNum: Int): String {
        val nayinIdx = dayNum.mod(60) / 2
        val w = (WUXING_GAN[dayNum.mod(10)] + WUXING_ZHI[dayNum.mod(12)]).mod(5)
        return NAYIN[nayinIdx] + WUXING[w]
    }

    /** 28 宿，如「娄金狗」；返回 Pair(名称, 是否吉)。 */
    fun xingXiu(dayNum: Int): Pair<String, Boolean> {
        val star = STARS[((dayNum - 6) % 28 + 28) % 28]
        val name = star.substring(2, 5)
        return name to star.endsWith("吉")
    }

    /** 冲煞，如「冲猪(己亥)煞东」。 */
    fun chongSha(dayNum: Int): String {
        val zhi = (dayNum + 6).mod(12)
        return "冲" + ZODIAC[zhi] + "(" + GAN[(dayNum + 4).mod(10)] + ZHI[zhi] + ")煞" + FANGWEI[(dayNum + 3).mod(4)]
    }

    /** 冲煞简写，如「冲猪 煞东」。 */
    fun chongShaShort(dayNum: Int): String =
        "冲" + ZODIAC[(dayNum + 6).mod(12)] + " 煞" + FANGWEI[(dayNum + 3).mod(4)]

    /** 冲煞（无空格无干支），如「冲猪煞东」：官方白话文页取 `a()` 的 [0,2)+[6,8)。 */
    fun chongShaPlain(dayNum: Int): String =
        "冲" + ZODIAC[(dayNum + 6).mod(12)] + "煞" + FANGWEI[(dayNum + 3).mod(4)]

    /** 冲煞白话（官方 `d.c()`）：两行，方位后带「方」。 */
    fun chongShaExplain(dayNum: Int): String {
        val z = ZODIAC[(dayNum + 6).mod(12)]
        val d = FANGWEI[(dayNum + 3).mod(4)]
        return "本日对属" + z + "的人不太有利。\n本日煞神方位在" + d + "方，向" + d + "方行事要小心。"
    }

    /** 星宿全称，如「娄金狗宿星」（官方 `d.m()`）。 */
    fun xingXiuFull(dayNum: Int): String = xingXiu(dayNum).first + "宿星"

    /** 彭祖百忌（天干一句 + 地支一句）。 */
    fun pengZu(dayNum: Int): String = PENGZU_GAN[dayNum.mod(10)] + " " + PENGZU_ZHI[dayNum.mod(12)]

    /** 胎神方位，如「碓磨床房内东」。 */
    fun taiShen(dayNum: Int): String {
        val n = dayNum.mod(60)
        val where = when {
            n < 2 -> "外东南"
            n < 7 -> "外正南"
            n < 14 -> "外西南"
            n < 16 -> "外正南"
            n < 18 -> "外正西"
            n < 24 -> "外西北"
            n < 29 -> "外正北"
            n < 34 -> "房内北"
            n < 40 -> "房内南"
            n < 45 -> "房内东"
            n < 51 -> "外东北"
            n < 56 -> "外正东"
            else -> "外东南"
        }
        val raw = TAI_SHEN_A[dayNum.mod(5)] + TAI_SHEN_B[dayNum.mod(6)]
        val fixed = when (raw) {
            "占门门" -> "占大门"
            "碓磨碓" -> "占碓磨"
            "房床床" -> "占房床"
            "占门栖" -> "门鸡栖"
            else -> raw
        }
        return fixed + where
    }

    /** 五神方位（按日干）。 */
    fun directions(dayNum: Int): Directions {
        val g = dayNum.mod(10)
        return Directions(CAI_SHEN[g], XI_SHEN[g], FU_SHEN[g], YANG_GUI[g], YIN_GUI[g])
    }

    /**
     * 十二时辰的干支与吉凶。
     *
     * 时干用五鼠遁：子时干 = 日干 % 5 * 2，其后每个时辰 +1；
     * 吉凶用官方 6 条硬编码表按日支取。
     */
    fun shichenGanzhi(dayNum: Int, index: Int): String {
        val dayGan = dayNum.mod(10)
        val offset = (dayGan % 5) * 12
        val gan = (index + offset).mod(10)
        val zhi = index.mod(12)
        return GAN[gan] + ZHI[zhi]
    }

    /** 时辰干支序号（0..59）：官方 `calDayTimeCyclical` 的 `i + (日干%5)*12`。 */
    fun shichenGanzhiIndex(dayNum: Int, index: Int): Int =
        (index + (dayNum.mod(10) % 5) * 12).mod(60)

    /** 时辰冲煞：`冲X(甲乙)煞Y`，官方 `calChongSha(gz)`。 */
    fun shichenChongSha(gzIndex: Int): String {
        val zhi = (gzIndex + 6).mod(12)
        return "冲" + ZODIAC[zhi] + "(" + GAN[(gzIndex + 4).mod(10)] + ZHI[zhi] + ")煞" + FANGWEI[(gzIndex + 3).mod(4)]
    }

    /** 时辰神煞方位：`财神—X 喜神—Y 福神—Z 阳贵—W `（官方 `d.o()` 取前 4 项，末尾带空格）。 */
    fun shichenZhuShen(gzIndex: Int): String {
        val gan = gzIndex.mod(10)
        return "财神—" + CAI_SHEN[gan] + " " +
            "喜神—" + XI_SHEN[gan] + " " +
            "福神—" + FU_SHEN[gan] + " " +
            "阳贵—" + YANG_GUI[gan] + " "
    }

    fun shichenLucky(dayNum: Int, index: Int): Boolean =
        SHICHEN_LUCK[(dayNum.mod(12)) % 6][index] == 1

    // ------------------------------------------------------------------ 总装

    /**
     * 组装黄历详情。[yiJi] / [jiXiong] / [shichenYiJi] 为查表回调，
     * 由 [AlmanacRepository] 注入（核心公式与数据来源解耦）。
     */
    fun build(
        day: DayInfo,
        yiJi: (jx: Int, gz: Int) -> Pair<List<String>, List<String>>,
        jiXiong: (jx: Int, gz: Int) -> Pair<List<String>, List<String>>,
        shichen: (gz: Int, sc: Int) -> Pair<List<String>, List<String>>,
    ): AlmanacDetail {
        val monthIdx = day.monthIdx
        val dayNum = day.dayNum
        val gz = dayNum.mod(60)

        // 宜忌：jx = (dayNum - (monthIdx - 2)) % 12
        val (yi, ji) = yiJi(((dayNum - (monthIdx - 2).mod(12)) % 12 + 12) % 12, gz)
        // 神煞：jx = (月支 + 10) % 12
        val (js, xs) = jiXiong((day.monthZhiIndex + 10) % 12, gz)

        val (xingXiuName, xingXiuLucky) = xingXiu(dayNum)

        val rows = (0 until 12).map { i ->
            val (sYi, sJi) = shichen(gz, i)
            ShichenRow(
                index = i,
                ganzhiIndex = shichenGanzhiIndex(dayNum, i),
                ganzhi = shichenGanzhi(dayNum, i),
                yi = sYi,
                ji = sJi,
                lucky = shichenLucky(dayNum, i),
            )
        }

        return AlmanacDetail(
            day = day,
            yi = yi,
            ji = ji,
            jiShen = js,
            xiongShen = xs,
            wuxing = wuxing(dayNum),
            zhiShen = zhiShen(monthIdx, dayNum),
            jianChu = jianChu(monthIdx, dayNum),
            zhiWei = zhiWei(monthIdx, dayNum),
            chongSha = chongSha(dayNum),
            chongShaPlain = chongShaPlain(dayNum),
            chongShaExplain = chongShaExplain(dayNum),
            xingXiu = xingXiuName,
            xingXiuFull = xingXiuFull(dayNum),
            xingXiuLucky = xingXiuLucky,
            taiShen = taiShen(dayNum),
            pengZu = pengZu(dayNum),
            directions = directions(dayNum),
            huangDiYear = day.lunar.year + 2697,
            shichen = rows,
        )
    }

    /** 周次、生肖等展示用标签。 */
    fun weekdayLabel(day: DayInfo): String = day.weekName

    /** 便于调试：把某个 DayInfo 的核心下标打印出来。 */
    fun debugIndexes(day: DayInfo): String =
        "monthIdx=${day.monthIdx} (zhi=${day.monthZhiIndex}) dayNum=${day.dayNum} (gz=${day.dayNum.mod(60)})"
}