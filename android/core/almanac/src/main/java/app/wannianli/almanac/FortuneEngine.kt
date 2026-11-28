package app.wannianli.almanac

import app.wannianli.lunar.SolarDate

/**
 * 「好运」页心情指数（对应官方 `DayFortuneView` / `FortuneDayBean`）。
 *
 * 官方数据由服务端按日期下发（`/fortune/...`，AI 生成文案，未登录时全员同分）。
 * 本项目离线复刻：分数与文案全部由当日黄历特征**确定性推导**——同一天在两端
 * （Kotlin/Swift）算出完全一致的结果。规则见 docs/03 §7、docs/11 R18。
 */
data class FortuneDay(
    val date: SolarDate,
    /** 综合分数（45..98）。 */
    val overall: Int,
    val love: Int,
    val wealth: Int,
    val career: Int,
    val study: Int,
    val social: Int,
    /** 一句话标题，如「财富感爆棚的一天」。 */
    val title: String,
    /** 运势文案（2–3 句）。 */
    val content: String,
    /** 幸运颜色（按当日纳音五行）。 */
    val luckyColor: String,
    /** 幸运数字 1..9。 */
    val luckyNumber: Int,
    /** 幸运财位（= 财神方位）。 */
    val luckyDirection: String,
    /** 桃花方位（咸池，按日支三合局推）。 */
    val peachDirection: String,
) {
    /** 五维分数，按官方展示顺序：爱情 财富 事业 学习 人际。 */
    val dimensions: List<Pair<String, Int>>
        get() = listOf(
            "爱情" to love,
            "财富" to wealth,
            "事业" to career,
            "学习" to study,
            "人际" to social,
        )
}

object FortuneEngine {

    /** 黄道六神（吉）。 */
    private val HUANG_DAO = setOf("青龙", "明堂", "金匮", "天德", "玉堂", "司命")

    /** 建除十二神吉凶加减分（索引对齐 `AlmanacEngine.JIAN_CHU`）。 */
    private val JIAN_CHU_SCORE = intArrayOf(
        -4,  // 建
        +6,  // 除
        +1,  // 满
        0,   // 平
        +5,  // 定
        +3,  // 执
        -12, // 破
        -8,  // 危
        +8,  // 成
        -3,  // 收
        +8,  // 开
        +2,  // 闭
    )

    /** 纳音五行 → 幸运色（传统「五行配五色」，取主色）。 */
    private val WUXING_COLOR = mapOf(
        "金" to "白色",
        "木" to "绿色",
        "水" to "黑色",
        "火" to "红色",
        "土" to "黄色",
    )

    /** 咸池桃花：申子辰在酉、寅午戌在卯、巳酉丑在午、亥卯未在子。 */
    private val PEACH_BY_DAY_ZHI = mapOf(
        0 to "正西", 4 to "正西", 8 to "正西",      // 子辰申 → 酉
        2 to "正东", 6 to "正东", 10 to "正东",     // 寅午戌 → 卯
        5 to "正南", 9 to "正南", 1 to "正南",      // 巳酉丑 → 午
        11 to "正北", 3 to "正北", 7 to "正北",     // 亥卯未 → 子
    )

    fun of(detail: AlmanacDetail): FortuneDay {
        val day = detail.day

        // ---- 综合分：黄历特征加权 ----
        var score = 72
        score += if (detail.zhiShen in HUANG_DAO) 10 else -8
        score += JIAN_CHU_SCORE[AlmanacEngine.JIAN_CHU.indexOf(detail.jianChu)]
        score += if (detail.xingXiuLucky) 5 else -5
        score += 2 * minOf(detail.jiShen.size, 4)
        score -= 2 * minOf(detail.xiongShen.size, 4)
        score += if (detail.yi.contains("诸事不宜")) -15 else minOf(detail.yi.size, 6)
        score -= minOf(detail.ji.size, 3)
        val overall = score.coerceIn(45, 98)

        // ---- 五维：主题加减 + 确定性微扰 ----
        val dateKey = "%04d-%02d-%02d".format(day.date.year, day.date.month, day.date.day)
        val love = dim(overall, dateKey, "love",
            theme(detail, loveYi = listOf("嫁娶", "订盟", "纳采", "会亲友"), loveJi = listOf("嫁娶", "订盟")) )
        val wealth = dim(overall, dateKey, "wealth",
            theme(detail, loveYi = listOf("开市", "立券", "纳财", "交易", "挂匾", "纳畜"), loveJi = listOf("开市", "立券")) )
        val career = dim(overall, dateKey, "career",
            theme(detail, loveYi = listOf("赴任", "出行", "修造", "动土", "开市", "上梁", "竖柱"), loveJi = listOf("赴任", "开市")) +
                when (detail.jianChu) {
                    "成", "开" -> 3
                    "破" -> -6
                    "危" -> -3
                    else -> 0
                })
        val study = dim(overall, dateKey, "study",
            theme(detail, loveYi = listOf("祈福", "祭祀", "开光", "求嗣", "入学"), loveJi = listOf("祈福")) +
                if (detail.jianChu == "建") 2 else 0)
        val social = dim(overall, dateKey, "social",
            theme(detail, loveYi = listOf("会亲友", "订盟", "纳采", "宴亲友", "出行"), loveJi = listOf("会亲友", "订盟")))

        // ---- 标题与文案 ----
        val top = listOf("爱情" to love, "财富" to wealth, "事业" to career, "学习" to study, "人际" to social)
            .maxByOrNull { it.second }!!
        val title = titleOf(overall, top.first)
        val content = contentOf(detail, overall)

        // ---- 幸运项 ----
        val element = detail.wuxing.last().toString() // 纳音末字 = 五行
        val luckyColor = WUXING_COLOR[element] ?: "金色"
        val luckyNumber = (day.dayGanzhiIndex + day.lunar.day) % 9 + 1
        val peach = PEACH_BY_DAY_ZHI[day.dayZhiIndex] ?: "正东"

        return FortuneDay(
            date = day.date,
            overall = overall,
            love = love, wealth = wealth, career = career, study = study, social = social,
            title = title,
            content = content,
            luckyColor = luckyColor,
            luckyNumber = luckyNumber,
            luckyDirection = detail.directions.caiShen,
            peachDirection = peach,
        )
    }

    /** 主题加减分：宜中含主题词 +5，忌中含 -5（宜优先）。 */
    private fun theme(detail: AlmanacDetail, loveYi: List<String>, loveJi: List<String>): Int =
        when {
            detail.yi.any { it in loveYi } -> 5
            detail.ji.any { it in loveJi } -> -5
            else -> 0
        }

    /** 维度分 = 综合分 + 主题分 + FNV 哈希微扰(-3..+3)，夹在 40..99。 */
    private fun dim(overall: Int, dateKey: String, name: String, themeAdj: Int): Int {
        val jitter = (fnv1a("$dateKey#$name").mod(7)) - 3
        return (overall + themeAdj + jitter).coerceIn(40, 99)
    }

    /** FNV-1a 32 位哈希；Kotlin/Swift 两端实现一致，保证跨端同分。 */
    internal fun fnv1a(s: String): Int {
        var h = 0x811C9DC5.toInt() // FNV offset basis
        for (b in s.toByteArray(Charsets.UTF_8)) {
            h = h xor b.toInt()
            h *= 16777619 // 0x01000193，Int 溢出自然回绕
        }
        return h
    }

    private fun titleOf(overall: Int, topDim: String): String = when {
        overall >= 92 -> "万事如意的一天"
        overall >= 85 -> when (topDim) {
            "爱情" -> "桃花朵朵的一天"
            "财富" -> "财富感爆棚的一天"
            "事业" -> "事业上扬的一天"
            "学习" -> "文思泉涌的一天"
            "人际" -> "贵人相助的一天"
            else -> "元气满满的一天"
        }
        overall >= 75 -> "平稳顺遂的一天"
        overall >= 65 -> "安守本分的一天"
        overall >= 55 -> "宜静不宜动的一天"
        else -> "蛰伏蓄力的一天"
    }

    private fun contentOf(detail: AlmanacDetail, overall: Int): String {
        val yiShow = detail.yi.filter { it != "诸事不宜" }.take(3)
        val jiShow = detail.ji.take(2)
        val head = "今天是${detail.jianChu}日，${detail.zhiShen}值事，${detail.wuxing}命。"
        val mid = buildString {
            if (yiShow.isNotEmpty()) append("宜").append(yiShow.joinToString("、")).append("；")
            if (jiShow.isNotEmpty()) append("忌").append(jiShow.joinToString("、")).append("。")
            if (isEmpty()) append("诸事宜静守。")
        }
        val tail = when {
            overall >= 85 -> "整体气场走高，不妨大胆行动。"
            overall >= 75 -> "节奏舒适，适合按部就班地推进。"
            overall >= 65 -> "心态放平，顺势而为即可。"
            overall >= 55 -> "少言慎行，养精蓄锐为上。"
            else -> "诸事宜藏，好好休整。"
        }
        return head + mid + tail
    }
}
