package app.wannianli.almanac

import app.wannianli.lunar.DayInfo

/** 时辰吉凶与宜忌的一行。 */
data class ShichenRow(
    /** 0=子时 … 11=亥时。 */
    val index: Int,
    /** 时辰干支，如「丙子」。 */
    val ganzhi: String,
    /** 该时辰的宜。 */
    val yi: List<String>,
    /** 该时辰的忌。 */
    val ji: List<String>,
    /** 是否吉时（官方为 6 条硬编码 12 位数组，按日支取）。 */
    val lucky: Boolean,
) {
    val label: String get() = ZHI[ganzhi.last()] ?: ganzhi
    val range: String get() = "${HOUR_RANGE[index * 2]}–${HOUR_RANGE[index * 2 + 1]}"

    companion object {
        private val ZHI = mapOf(
            '子' to "子时", '丑' to "丑时", '寅' to "寅时", '卯' to "卯时",
            '辰' to "辰时", '巳' to "巳时", '午' to "午时", '未' to "未时",
            '申' to "申时", '酉' to "酉时", '戌' to "戌时", '亥' to "亥时",
        )
        /** 时辰边界，子时 23:00–01:00。 */
        val HOUR_RANGE = arrayOf(
            "23:00", "01:00", "01:00", "03:00", "03:00", "05:00", "05:00", "07:00",
            "07:00", "09:00", "09:00", "11:00", "11:00", "13:00", "13:00", "15:00",
            "15:00", "17:00", "17:00", "19:00", "19:00", "21:00", "21:00", "23:00",
        )
    }
}

/** 财神 / 喜神 / 福神 / 阳贵 / 阴贵 方位。 */
data class Directions(
    val caiShen: String,
    val xiShen: String,
    val fuShen: String,
    val yangGui: String,
    val yinGui: String,
)

/**
 * 某一天的完整黄历信息。
 *
 * 所有字段均可离线计算：公式移植自官方 `cn.etouch.ecalendar.tools.almanac.d`，
 * 宜忌/神煞/时辰查表数据来自官方 `etouch_ecalendar.db`（已导出为 `almanac.tsv`）。
 */
data class AlmanacDetail(
    val day: DayInfo,
    val yi: List<String>,
    val ji: List<String>,
    val jiShen: List<String>,
    val xiongShen: List<String>,
    /** 纳音五行，如「覆灯火」。 */
    val wuxing: String,
    /** 值神（黄道黑道十二神），如「勾陈」。 */
    val zhiShen: String,
    /** 建除十二神，如「破」。 */
    val jianChu: String,
    /** 建除执位，如「破执位」。 */
    val zhiWei: String,
    /** 冲煞，含干支，如「冲猪(己亥)煞东」。 */
    val chongSha: String,
    /** 冲煞（无空格、无干支），如「冲猪煞东」；官方白话文页 `a().substring(0,2)+substring(6,8)`。 */
    val chongShaPlain: String,
    /** 冲煞白话解释（官方 `d.c()`，含换行）。 */
    val chongShaExplain: String,
    /** 星宿，如「娄金狗」。 */
    val xingXiu: String,
    /** 星宿全称，如「娄金狗宿星」（官方 `d.m()`）。 */
    val xingXiuFull: String,
    /** 星宿吉凶。 */
    val xingXiuLucky: Boolean,
    /** 今日胎神，如「碓磨床房内东」。 */
    val taiShen: String,
    /** 彭祖百忌，两行以空格分隔。 */
    val pengZu: String,
    val directions: Directions,
    /** 黄帝纪元，农历年 + 2697。 */
    val huangDiYear: Int,
    val shichen: List<ShichenRow>,
) {
    /** 「破日」 */
    val jianChuDay: String get() = jianChu + "日"

    /** 宜忌里出现的所有词，供「点击查义」使用。 */
    val terms: List<String> get() = (yi + ji).distinct()
}
