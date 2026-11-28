import Foundation

struct LunarDate: Hashable {
    let year: Int
    let month: Int
    let day: Int
    let isLeapMonth: Bool

    var monthName: String { (isLeapMonth ? "闰" : "") + LunarEngine.monthNames[month - 1] }
    var dayName: String { LunarEngine.dayNames[day - 1] }
    var displayName: String { monthName + dayName }
}

struct Ganzhi: Hashable {
    let year: String
    let month: String
    let day: String
}

struct DayInfo: Hashable {
    let date: SolarDate
    let lunar: LunarDate
    let monthIdx: Int
    let dayNum: Int
    let ganzhi: Ganzhi
    let solarTerm: String?
    let daysToNextJie: Int

    var lunarDisplay: String { lunar.displayName }
    var yearGanzhiIndex: Int { (lunar.year - 1864) %% 60 }
    var dayGanzhiIndex: Int { dayNum %% 60 }
    var monthZhiIndex: Int { monthIdx %% 12 }
    var dayZhiIndex: Int { dayNum %% 12 }
    var dayGanIndex: Int { dayNum %% 10 }
    var zodiac: String { LunarEngine.zodiac[(lunar.year - 4) %% 12] }
    var weekName: String { LunarEngine.weekNames[date.dayOfWeek %% 7] }

    var weekOfYear: Int {
        let thursday = date.plusDays(4 - date.dayOfWeek)
        let jan1 = SolarDate(thursday.year, 1, 1)
        return (thursday.epochDay - jan1.epochDay) / 7 + 1
    }
}

struct MonthCell: Identifiable {
    let info: DayInfo
    let inCurrentMonth: Bool
    var id: Int { info.date.epochDay }
}

enum WeekStart { case sunday, monday }

infix operator %%: MultiplicationPrecedence
func %% (lhs: Int, rhs: Int) -> Int { ((lhs % rhs) + rhs) % rhs }

/// 农历 / 节气 / 干支引擎（Swift 移植，与 Android 版逐条对齐）。
enum LunarEngine {
    static let monthNames = ["正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月"]
    static let dayNames = [
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
    ]
    static let gan = ["甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸"]
    static let zhi = ["子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥"]
    static let zodiac = ["鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪"]
    static let weekNames = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"]
    static let solarTerms = [
        "小寒", "大寒", "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
        "立夏", "小满", "芒种", "夏至", "小暑", "大暑", "立秋", "处暑",
        "白露", "秋分", "寒露", "霜降", "立冬", "小雪", "大雪", "冬至",
    ]

    static let epoch = SolarDate(1900, 1, 31)
    static let epochGanzhiIndex = 40

    static var minDate: SolarDate { epoch }
    static var maxDate: SolarDate { SolarDate(2101, 12, 31) }

    private static func info(_ year: Int) -> Int64 { LunarTables.lunarInfo[year - LunarTables.minYear] }

    static func leapMonth(_ year: Int) -> Int { Int(info(year) & 0xF) }

    static func leapDays(_ year: Int) -> Int {
        if leapMonth(year) == 0 { return 0 }
        return (info(year) & 0x10000) != 0 ? 30 : 29
    }

    static func lunarMonthDays(_ year: Int, _ month: Int) -> Int {
        (info(year) & (0x10000 >> month)) != 0 ? 30 : 29
    }

    static func lunarYearDays(_ year: Int) -> Int {
        var sum = 348
        for bit in stride(from: 15, through: 4, by: -1) where (info(year) & (1 << bit)) != 0 {
            sum += 1
        }
        return sum + leapDays(year)
    }

    static func solarTermDay(_ year: Int, _ index: Int) -> Int {
        guard year >= LunarTables.minYear, year <= LunarTables.maxYear else { return 0 }
        let idx = (year - LunarTables.minYear) * 6 + index / 4
        guard idx >= 0, idx < LunarTables.jieqi.count else { return 0 }
        let packed = LunarTables.jieqi[idx]
        return Int((packed >> Int32(24 - 8 * (index % 4))) & 0xFF)
    }

    static func jieDayOfMonth(_ year: Int, _ month: Int) -> Int {
        solarTermDay(year, (month - 1) * 2)
    }

    static func solarTermOf(_ date: SolarDate) -> String? {
        for k in 0..<24 {
            guard k / 2 + 1 == date.month else { continue }
            let d = solarTermDay(date.year, k)
            if d >= 1 && d <= 28 && d == date.day { return solarTerms[k] }
        }
        return nil
    }

    static func isJie(_ date: SolarDate) -> Bool {
        for k in stride(from: 0, to: 24, by: 2) {
            guard k / 2 + 1 == date.month else { continue }
            let d = solarTermDay(date.year, k)
            if d >= 1 && d <= 28 && d == date.day { return true }
        }
        return false
    }

    static func daysToNextJie(_ date: SolarDate) -> Int {
        var cursor = date
        for i in 0...62 {
            if isJie(cursor) { return i }
            cursor = cursor.plusDays(1)
        }
        return 0
    }

    static func dayOf(_ date: SolarDate) -> DayInfo {
        var offset = date.epochDay - epoch.epochDay
        var lunarYear = LunarTables.minYear
        while lunarYear < LunarTables.maxYear {
            let yd = lunarYearDays(lunarYear)
            if offset < yd { break }
            offset -= yd
            lunarYear += 1
        }

        let leap = leapMonth(lunarYear)
        var month = 1
        var isLeap = false
        while month <= 12 {
            if leap >= 1, leap <= 12, month == leap + 1, !isLeap {
                let ld = leapDays(lunarYear)
                if offset < ld { isLeap = true; month -= 1; break }
                offset -= ld
                isLeap = true
                continue
            }
            let md = lunarMonthDays(lunarYear, month)
            if offset < md { break }
            offset -= md
            month += 1
        }

        let lunar = LunarDate(year: lunarYear, month: month, day: offset + 1, isLeapMonth: isLeap)

        var monthIdx = 24 + 12 * (date.year - 2001) + (date.month - 1)
        let jieDay = jieDayOfMonth(date.year, date.month)
        if jieDay >= 1, jieDay <= 28, date.day >= jieDay { monthIdx += 1 }

        let dayNum = (date.epochDay - epoch.epochDay) + epochGanzhiIndex

        return DayInfo(
            date: date,
            lunar: lunar,
            monthIdx: monthIdx,
            dayNum: dayNum,
            ganzhi: Ganzhi(
                year: gan[(lunarYear - 4) %% 10] + zhi[(lunarYear - 4) %% 12],
                month: monthGanzhi(lunarYear, monthIdx),
                day: gan[dayNum %% 10] + zhi[dayNum %% 12]
            ),
            solarTerm: solarTermOf(date),
            daysToNextJie: daysToNextJie(date)
        )
    }

    static func monthGanzhi(_ lunarYear: Int, _ monthIdx: Int) -> String {
        let zhiIdx = monthIdx %% 12
        let order = (zhiIdx - 2) %% 12 + 1
        let yearGan = (lunarYear - 4) %% 10
        let ganIdx = ((yearGan % 5) * 2 + 2 + order - 1) %% 10
        return gan[ganIdx] + zhi[zhiIdx]
    }

    static func lunarToSolar(_ lunarYear: Int, _ month: Int, _ day: Int, isLeapMonth: Bool = false) -> SolarDate? {
        guard lunarYear >= LunarTables.minYear, lunarYear <= LunarTables.maxYear,
              month >= 1, month <= 12 else { return nil }
        let leap = leapMonth(lunarYear)
        let useLeap = isLeapMonth && leap == month
        let maxDay = useLeap ? leapDays(lunarYear) : lunarMonthDays(lunarYear, month)
        guard day >= 1, day <= maxDay else { return nil }

        var offset = 0
        for y in LunarTables.minYear..<lunarYear { offset += lunarYearDays(y) }
        for m in 1..<month {
            offset += lunarMonthDays(lunarYear, m)
            if leap == m { offset += leapDays(lunarYear) }
        }
        if useLeap { offset += lunarMonthDays(lunarYear, month) }
        offset += day - 1
        return epoch.plusDays(offset)
    }

    static func daysOfLunarMonth(_ lunarYear: Int, _ month: Int, isLeapMonth: Bool = false) -> Int {
        if isLeapMonth && leapMonth(lunarYear) == month { return leapDays(lunarYear) }
        return lunarMonthDays(lunarYear, month)
    }

    static func monthGrid(_ year: Int, _ month: Int, weekStart: WeekStart = .sunday) -> [MonthCell] {
        let first = SolarDate(year, month, 1)
        let leading = weekStart == .sunday ? first.dayOfWeek %% 7 : first.dayOfWeek - 1
        let total = leading + first.daysInMonth
        let rows = total <= 35 ? 5 : 6
        let startDate = first.plusDays(-leading)
        return (0..<(rows * 7)).map { i in
            let d = startDate.plusDays(i)
            return MonthCell(info: dayOf(d), inCurrentMonth: d.year == year && d.month == month)
        }
    }

    static func cellLunarText(_ info: DayInfo) -> String {
        info.lunar.day == 1 ? info.lunar.monthName : info.lunar.dayName
    }
}
