import Foundation

/// 纯公历日期值类型（与 Android 版同构，基于 1970-01-01 的天数）。
struct SolarDate: Hashable, Comparable, Codable, CustomStringConvertible {
    let year: Int
    let month: Int
    let day: Int

    init(_ year: Int, _ month: Int, _ day: Int) {
        self.year = year; self.month = month; self.day = day
    }

    /// 距 1970-01-01 的天数。
    var epochDay: Int { SolarDate.daysFromCivil(year, month, day) }

    /// 1 = 周一 … 7 = 周日。
    var dayOfWeek: Int { ((epochDay + 3) % 7 + 7) % 7 + 1 }

    var daysInMonth: Int { SolarDate.daysInMonth(year, month) }

    func plusDays(_ n: Int) -> SolarDate { SolarDate.ofEpochDay(epochDay + n) }

    func plusMonths(_ n: Int) -> SolarDate {
        var y = year
        var m = month + n
        while m > 12 { m -= 12; y += 1 }
        while m < 1 { m += 12; y -= 1 }
        return SolarDate(y, m, min(day, SolarDate.daysInMonth(y, m)))
    }

    var firstDayOfMonth: SolarDate { SolarDate(year, month, 1) }

    static func < (lhs: SolarDate, rhs: SolarDate) -> Bool { lhs.epochDay < rhs.epochDay }

    var description: String { String(format: "%04d-%02d-%02d", year, month, day) }

    static func ofEpochDay(_ epochDay: Int) -> SolarDate {
        let z = epochDay + 719468
        let era = (z >= 0 ? z : z - 146096) / 146097
        let doe = z - era * 146097
        let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        let y = yoe + era * 400
        let doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        let mp = (5 * doy + 2) / 153
        let d = doy - (153 * mp + 2) / 5 + 1
        let m = mp < 10 ? mp + 3 : mp - 9
        return SolarDate(m <= 2 ? y + 1 : y, m, d)
    }

    static func daysInMonth(_ year: Int, _ month: Int) -> Int {
        switch month {
        case 1, 3, 5, 7, 8, 10, 12: return 31
        case 4, 6, 9, 11: return 30
        case 2: return isLeapYear(year) ? 29 : 28
        default: return 30
        }
    }

    static func isLeapYear(_ year: Int) -> Bool {
        (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
    }

    static func daysFromCivil(_ y: Int, _ m: Int, _ d: Int) -> Int {
        let yy = m <= 2 ? y - 1 : y
        let era = (yy >= 0 ? yy : yy - 399) / 400
        let yoe = yy - era * 400
        let doy = (153 * (m > 2 ? m - 3 : m + 9) + 2) / 5 + d - 1
        let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    /// 本地「今天」。
    static var today: SolarDate {
        let c = Calendar.current.dateComponents([.year, .month, .day], from: Date())
        return SolarDate(c.year ?? 2000, c.month ?? 1, c.day ?? 1)
    }
}
