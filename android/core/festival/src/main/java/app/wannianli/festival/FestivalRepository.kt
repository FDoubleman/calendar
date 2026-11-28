package app.wannianli.festival

import app.wannianli.lunar.DayInfo
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SeasonalPeriods
import app.wannianli.lunar.SolarDate

/** 一个节日条目。 */
data class Festival(
    val name: String,
    /** true = 农历固定日期，false = 公历固定日期。 */
    val lunar: Boolean,
    val month: Int,
    val day: Int,
    /** 该节日开始生效的年份（官方 festivals.txt 的第 2 个字段）。 */
    val startYear: Int,
    /** 是否为中国传统大节/法定节日（用于强调色）。 */
    val important: Boolean = false,
)

/** 节假日状态：休（放假）/ 班（调休上班）。 */
enum class HolidayStatus { REST, WORK }

/**
 * 节日与节假日数据。
 *
 * 数据来自官方 APK 的 `assets/festivals.txt`（55 条）与 `assets/holidays.json`（调休表），
 * 已导出为 `festivals.tsv` / `holidays.tsv`。
 *
 * 注意：**法定节假日调休每年变化**，内置数据需要每年更新一次（见 docs/07 R2）。
 */
class FestivalRepository(
    festivalText: String,
    holidayText: String,
) {
    companion object {
        private val IMPORTANT = setOf(
            "春节", "元宵节", "端午节", "七夕", "中元节", "中秋节", "重阳节", "腊八节",
            "北方小年", "南方小年", "除夕", "元旦", "国庆节", "劳动节", "清明节",
        )

        fun fromClasspath(): FestivalRepository = FestivalRepository(
            readResource("festivals.tsv"),
            readResource("holidays.tsv"),
        )

        private fun readResource(name: String): String =
            FestivalRepository::class.java.classLoader
                .getResourceAsStream(name)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("$name 未打包进 APK")
    }

    private val festivals: List<Festival> = festivalText.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            val c = line.split('\t')
            if (c.size < 5) return@mapNotNull null
            val name = c[4]
            Festival(
                name = name,
                lunar = c[0] == "L",
                month = c[2].toInt(),
                day = c[3].toInt(),
                startYear = c[1].toInt(),
                important = name in IMPORTANT,
            )
        }
        .toList()

    private val holidays: Map<Int, HolidayStatus> = holidayText.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            val c = line.split('\t')
            if (c.size < 3) return@mapNotNull null
            if (c[0] != "cn") return@mapNotNull null // 仅用中国大陆调休表
            c[1].toInt() to if (c[2].toInt() == 0) HolidayStatus.REST else HolidayStatus.WORK
        }
        .toMap()

    /** 该日的所有节日（可能多个同名或撞车）。 */
    fun festivalsOf(info: DayInfo): List<Festival> {
        val date = info.date
        val lunar = info.lunar
        val result = ArrayList<Festival>(2)

        for (f in festivals) {
            if (date.year < f.startYear) continue
            if (f.lunar) {
                if (f.month != lunar.month) continue
                // 除夕记作腊月三十，小月只有廿九时要兜底到最后一天
                val isLastMonth = lunar.month == 12 && !lunar.isLeapMonth
                val matches = when {
                    f.day == 30 && isLastMonth ->
                        lunar.day == LunarEngine.lunarMonthDays(lunar.year, 12)
                    else -> lunar.day == f.day
                }
                if (matches) result += f
            } else {
                if (date.month == f.month && date.day == f.day) result += f
            }
        }
        // 浮动节日（第 n 个星期几）
        result += floatingFestivalsOf(date)
        return result
    }

    private fun floatingFestivalsOf(date: SolarDate): List<Festival> {
        val list = ArrayList<Festival>(1)
        // 母亲节：5 月第 2 个周日
        if (date.month == 5 && date.dayOfWeek == 7 && (date.day + 6) / 7 == 2) {
            list += Festival("母亲节", lunar = false, month = 5, day = date.day, startYear = 1900)
        }
        // 父亲节：6 月第 3 个周日
        if (date.month == 6 && date.dayOfWeek == 7 && (date.day + 6) / 7 == 3) {
            list += Festival("父亲节", lunar = false, month = 6, day = date.day, startYear = 1900)
        }
        // 感恩节：11 月第 4 个周四
        if (date.month == 11 && date.dayOfWeek == 4 && (date.day + 6) / 7 == 4) {
            list += Festival("感恩节", lunar = false, month = 11, day = date.day, startYear = 1900)
        }
        return list
    }

    fun holidayStatusOf(date: SolarDate): HolidayStatus? =
        holidays[date.year * 10000 + date.month * 100 + date.day]

    /** 全部节日（不含浮动节日，浮动节日按年计算）。 */
    fun all(): List<Festival> = festivals

    /**
     * 某年的全部节日及其公历日期（含浮动节日）。
     *
     * 农历节日用 [LunarEngine.lunarToSolar] 换算；除夕按「腊月最后一天」处理。
     */
    fun festivalsOfYear(year: Int): List<Pair<Festival, SolarDate>> {
        val result = ArrayList<Pair<Festival, SolarDate>>(festivals.size + 3)
        for (f in festivals) {
            if (year < f.startYear) continue
            val date = if (f.lunar) {
                val leap = LunarEngine.leapMonth(year)
                val isLeap = leap == f.month && f.name.startsWith("闰")
                val maxDay = LunarEngine.daysOfLunarMonth(year, f.month, isLeap)
                val day = if (f.day == 30) maxDay else f.day
                if (day > maxDay) continue
                runCatching { LunarEngine.lunarToSolar(year, f.month, day, isLeap) }.getOrNull()
            } else {
                SolarDate(year, f.month, f.day)
            } ?: continue
            result += f to date
        }
        // 浮动节日：母亲节（5 月第 2 个周日）、父亲节（6 月第 3 个周日）、感恩节（11 月第 4 个周四）
        result += Festival("母亲节", false, 5, 0, 1900) to nthWeekday(year, 5, 7, 2)
        result += Festival("父亲节", false, 6, 0, 1900) to nthWeekday(year, 6, 7, 3)
        result += Festival("感恩节", false, 11, 0, 1900) to nthWeekday(year, 11, 4, 4)
        return result.sortedBy { it.second.epochDay }
    }

    private fun nthWeekday(year: Int, month: Int, weekday: Int, nth: Int): SolarDate {
        var d = SolarDate(year, month, 1)
        while (d.dayOfWeek != weekday) d = d.plusDays(1)
        return d.plusDays((nth - 1) * 7)
    }

    val festivalCount: Int get() = festivals.size
    val holidayCount: Int get() = holidays.size
}

/** 月历格子小字的类型，决定配色。 */
enum class DayLabelKind {
    IMPORTANT_FESTIVAL,
    FESTIVAL,
    SOLAR_TERM,
    SEASONAL,
    LUNAR_MONTH,
    LUNAR_DAY,
}

/** 月历格子下方的小字。 */
data class DayLabel(
    val text: String,
    val kind: DayLabelKind,
) {
    val colorful: Boolean
        get() = kind != DayLabelKind.LUNAR_DAY
}

/**
 * 决定月历格子小字显示什么。
 *
 * 优先级（与官方 App 一致，见 docs/02）：
 * 重要节日 > 普通节日 > 节气 > 农历初一月名 > 农历日。
 */
object DayLabelResolver {

    /**
     * 官方月历格子不展示的节日名单。
     *
     * `festivals.txt` 里有「大学生节」，但真机 11/17 格子显示的是农历「初九」，
     * 说明官方月历只渲染服务端下发的一部分事件；这里按真机表现把它从格子小字中剔除。
     * 节日列表页仍保留该条目。
     */
    private val GRID_HIDDEN = setOf("大学生节")

    /**
     * 月历格节日短名表，逐条照抄官方 `cn.etouch.ecalendar.tools.notice.b.f21470a`
     * （APK 10.1.0，`:13-33`）。官方只在名称超过 4 字时命中该表。
     */
    private val SHORT_NAMES = mapOf(
        "消费者权益日" to "消费者日",
        "世界知识产权日" to "产权日",
        "世界微笑日" to "微笑日",
        "国际家庭日" to "家庭日",
        "中国旅游日" to "旅游日",
        "世界环境保护日" to "环境日",
        "世界环境日" to "环境日",
        "国际奥林匹克日" to "奥林匹克",
        "中国航海日" to "航海日",
        "全国律师咨询日" to "律师日",
        "抗日战争胜利纪念日" to "抗战胜利",
        "九一八纪念日" to "九一八",
        "中国农民丰收节" to "丰收节",
        "中国烈士纪念日" to "烈士纪念",
        "世界保健日" to "保健日",
        "南京大屠杀死难者国家公祭日" to "公祭日",
        "日本无条件投降日" to "日本投降",
    )

    /**
     * 月历格最终文案：先查短名表，再硬截断到 4 个字。
     *
     * 官方在 `MyMonthView.java:2779-2780` 对**任何**非空标签做 `substring(0, 4)`（按字符数，不是
     * 按像素宽度），所以 `澳门回归纪念日` 显示为 `澳门回归`、`辛亥革命纪念日` 显示为 `辛亥革命`；
     * 表内名称先缩写成 `公祭日` / `消费者日` 等，避免被截成 `南京大屠`。
     */
    private fun gridText(text: String): String {
        val mapped = SHORT_NAMES[text] ?: text
        return if (mapped.length > 4) mapped.substring(0, 4) else mapped
    }

    fun resolve(
        info: DayInfo,
        festivals: FestivalRepository,
        preferTermOverFestival: Boolean = false,
    ): DayLabel {
        val festivalList = festivals.festivalsOf(info).filterNot { it.name in GRID_HIDDEN }
        val term = info.solarTerm

        val important = festivalList.firstOrNull { it.important }
        val normal = festivalList.firstOrNull()

        if (preferTermOverFestival && term != null) {
            return DayLabel(gridText(term), DayLabelKind.SOLAR_TERM)
        }
        important?.let { return DayLabel(gridText(it.name), DayLabelKind.IMPORTANT_FESTIVAL) }
        term?.let { return DayLabel(gridText(it), DayLabelKind.SOLAR_TERM) }
        normal?.let { return DayLabel(gridText(it.name), DayLabelKind.FESTIVAL) }
        // 数九 / 三伏：官方只在「交九 / 交伏」当天在格子里标时令（`CnJieQiManager:getShuJiuOrShufu`
        // 只在该段第 1 天返回 strArr[0]，`n.java:820` 写入 f4662u），其余日子继续显示农历日；
        // 其中「二九」按官方写成「冬二九」（`MyMonthView.java:2770`）。
        SeasonalPeriods.gridLabelOf(info.date)?.let { return DayLabel(gridText(it), DayLabelKind.SEASONAL) }

        return if (info.lunar.day == 1) {
            DayLabel(gridText(info.lunar.monthName), DayLabelKind.LUNAR_MONTH)
        } else {
            DayLabel(gridText(info.lunar.dayName), DayLabelKind.LUNAR_DAY)
        }
    }

    /** 摘要卡/黄历页用的完整节日串，如「消费者权益日」。 */
    fun festivalText(info: DayInfo, festivals: FestivalRepository): String? =
        festivals.festivalsOf(info).firstOrNull()?.name
}
