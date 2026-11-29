package app.wannianli.festival

import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate

/**
 * 官方「节日与节气」页使用的两组服务端数据（离线内置）。
 *
 * 1. `public_festivals.tsv`：取自官方静态接口 `holiday-in-law.json` 的 `festivals.cn` 中
 *    `pop == 1` 的 151 条公众节日（字段：gl=1 公历/0 农历、起始年、月、日、名称、一句话描述）。
 *    官方「公众节日」Tab 的列表 = 系统大节（本项目 `festivals.tsv`）+ 这些现代公众节日。
 * 2. `national_holidays.tsv`：官方同一接口的 `national_holiday.cn`（2027 年 7 条），
 *    字段：date(yyyyMMdd) / 名称 / 假期说明 / 调休说明 / 共 N 天。
 */
data class PublicFestival(
    val name: String,
    val lunar: Boolean,
    val month: Int,
    val day: Int,
    val startYear: Int,
    val desc: String,
)

data class PublicFestivalOccurrence(
    val festival: PublicFestival,
    val date: SolarDate,
)

data class NationalHoliday(
    val date: SolarDate,
    val name: String,
    /** 如「1月1日-1月3日」。 */
    val rangeText: String,
    /** 如「1月31日(星期日)、2月14日(星期日)上班」，可为空。 */
    val workText: String,
    val totalDays: Int,
)

class PublicFestivalRepository(
    festivalText: String,
    holidayText: String,
) {
    companion object {
        fun fromClasspath(): PublicFestivalRepository = PublicFestivalRepository(
            readResource("public_festivals.tsv"),
            readResource("national_holidays.tsv"),
        )

        private fun readResource(name: String): String =
            PublicFestivalRepository::class.java.classLoader
                .getResourceAsStream(name)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: ""
    }

    private val publicFestivals: List<PublicFestival> = festivalText.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            val c = line.split('\t')
            if (c.size < 6) return@mapNotNull null
            PublicFestival(
                lunar = c[0] == "0",
                startYear = c[1].toIntOrNull() ?: 1900,
                month = c[2].toIntOrNull() ?: return@mapNotNull null,
                day = c[3].toIntOrNull() ?: return@mapNotNull null,
                name = c[4],
                desc = c[5],
            )
        }
        .toList()

    private val nationalHolidays: List<NationalHoliday> = holidayText.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            val c = line.split('\t')
            if (c.size < 5) return@mapNotNull null
            val raw = c[0]
            if (raw.length != 8) return@mapNotNull null
            val date = runCatching {
                SolarDate(raw.substring(0, 4).toInt(), raw.substring(4, 6).toInt(), raw.substring(6, 8).toInt())
            }.getOrNull() ?: return@mapNotNull null
            NationalHoliday(
                date = date,
                name = c[1],
                rangeText = c[2],
                workText = c[3],
                totalDays = c[4].toIntOrNull() ?: 0,
            )
        }
        .toList()

    val publicCount: Int get() = publicFestivals.size

    val holidayCount: Int get() = nationalHolidays.size

    fun nationalHolidaysOfYear(year: Int): List<NationalHoliday> =
        nationalHolidays.filter { it.date.year == year }.sortedBy { it.date.epochDay }

    fun allNationalHolidays(): List<NationalHoliday> = nationalHolidays.sortedBy { it.date.epochDay }

    /** 某个公众节日在 [today] 之后（含当天）的最近一次发生日。 */
    fun nextOccurrence(festival: PublicFestival, today: SolarDate): SolarDate? {
        if (today.year < festival.startYear && today.year + 1 < festival.startYear) return null
        return if (!festival.lunar) {
            val thisYear = runCatching { SolarDate(today.year, festival.month, festival.day) }.getOrNull()
            when {
                thisYear == null -> null
                thisYear >= today -> thisYear
                else -> runCatching { SolarDate(today.year + 1, festival.month, festival.day) }.getOrNull()
            }
        } else {
            var best: SolarDate? = null
            for (y in today.year - 1..today.year + 1) {
                if (y < festival.startYear) continue
                val maxDay = runCatching { LunarEngine.daysOfLunarMonth(y, festival.month, false) }.getOrDefault(0)
                if (festival.day > maxDay) continue
                val d = runCatching {
                    LunarEngine.lunarToSolar(y, festival.month, festival.day, false)
                }.getOrNull() ?: continue
                if (d >= today && (best == null || d < best)) best = d
            }
            best
        }
    }

    /**
     * 未来 [months] 个月内的公众节日（官方 12 个月滚动窗口）。
     * 结果按公历升序；同名同日的条目只保留一条。
     */
    fun upcoming(today: SolarDate, months: Int = 12): List<PublicFestivalOccurrence> {
        val end = today.plusMonths(months)
        val seen = HashSet<Long>()
        val out = ArrayList<PublicFestivalOccurrence>()
        for (f in publicFestivals) {
            val d = nextOccurrence(f, today) ?: continue
            if (d > end) continue
            val key = (d.epochDay.toLong() shl 20) or f.name.hashCode().toLong()
            if (!seen.add(key)) continue
            out += PublicFestivalOccurrence(f, d)
        }
        return out.sortedWith(compareBy({ it.date.epochDay }, { it.festival.name }))
    }
}
