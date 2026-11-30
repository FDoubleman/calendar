import Foundation

/// 官方「节日与节气」页的现代公众节日（离线内置）。
///
/// 数据来自 `public_festivals.tsv`（官方静态接口 `holiday-in-law.json` 中 `pop == 1`
/// 的 151 条）与 `national_holidays.tsv`（2027 法定节假日表），与 Android
/// `PublicFestivalRepository.kt` 同源同格式。
struct PublicFestival: Hashable {
    let name: String
    /// true = 公历，false = 农历（Android 字段 `lunar = c[0] == "0"`）。
    let lunar: Bool
    let month: Int
    let day: Int
    let startYear: Int
    let desc: String
}

struct PublicFestivalOccurrence: Hashable {
    let festival: PublicFestival
    let date: SolarDate
}

struct NationalHoliday: Hashable, Identifiable {
    let date: SolarDate
    let name: String
    /// 如「1月1日-1月3日」。
    let rangeText: String
    /// 如「1月31日(星期日)、2月14日(星期日)上班」，可为空。
    let workText: String
    let totalDays: Int

    var id: Int { date.epochDay }
}

/// 公众节日 / 法定节假日仓库（对应 Android `PublicFestivalRepository`）。
final class PublicFestivalRepository {
    static let shared = PublicFestivalRepository()

    private var publicFestivals: [PublicFestival] = []
    private var nationalHolidays: [NationalHoliday] = []
    private var loaded = false

    private init() {}

    func loadIfNeeded() {
        guard !loaded else { return }
        loaded = true

        if let url = AlmanacRepository.resourceURL("public_festivals", "tsv"),
           let text = try? String(contentsOf: url, encoding: .utf8) {
            for line in text.split(separator: "\n", omittingEmptySubsequences: true) {
                let c = line.components(separatedBy: "\t")
                guard c.count >= 6,
                      let startYear = Int(c[1]),
                      let month = Int(c[2]),
                      let day = Int(c[3]) else { continue }
                publicFestivals.append(PublicFestival(
                    name: c[4],
                    lunar: c[0] == "0",
                    month: month,
                    day: day,
                    startYear: startYear,
                    desc: c[5]
                ))
            }
        }

        if let url = AlmanacRepository.resourceURL("national_holidays", "tsv"),
           let text = try? String(contentsOf: url, encoding: .utf8) {
            for line in text.split(separator: "\n", omittingEmptySubsequences: true) {
                let c = line.components(separatedBy: "\t")
                guard c.count >= 5, c[0].count == 8 else { continue }
                let raw = c[0]
                guard let y = Int(raw.prefix(4)),
                      let m = Int(raw.dropFirst(4).prefix(2)),
                      let d = Int(raw.dropFirst(6).prefix(2)),
                      (1...12).contains(m),
                      (1...SolarDate.daysInMonth(y, m)).contains(d) else { continue }
                nationalHolidays.append(NationalHoliday(
                    date: SolarDate(y, m, d),
                    name: c[1],
                    rangeText: c[2],
                    workText: c[3],
                    totalDays: Int(c[4]) ?? 0
                ))
            }
        }
    }

    var publicCount: Int {
        loadIfNeeded()
        return publicFestivals.count
    }

    var holidayCount: Int {
        loadIfNeeded()
        return nationalHolidays.count
    }

    func allNationalHolidays() -> [NationalHoliday] {
        loadIfNeeded()
        return nationalHolidays.sorted { $0.date < $1.date }
    }

    func nationalHolidaysOfYear(_ year: Int) -> [NationalHoliday] {
        loadIfNeeded()
        return nationalHolidays
            .filter { $0.date.year == year }
            .sorted { $0.date < $1.date }
    }

    /// 某个公众节日在 `today` 之后（含当天）的最近一次发生日。
    func nextOccurrence(of festival: PublicFestival, today: SolarDate) -> SolarDate? {
        loadIfNeeded()
        if today.year < festival.startYear && today.year + 1 < festival.startYear { return nil }

        if !festival.lunar {
            let thisYear = validSolar(festival.month, festival.day, year: today.year)
            if let thisYear, thisYear >= today { return thisYear }
            return validSolar(festival.month, festival.day, year: today.year + 1)
        }

        var best: SolarDate?
        for y in (today.year - 1)...(today.year + 1) {
            if y < festival.startYear { continue }
            let maxDay = LunarEngine.daysOfLunarMonth(y, festival.month, isLeapMonth: false)
            if festival.day > maxDay { continue }
            guard let d = LunarEngine.lunarToSolar(y, festival.month, festival.day) else { continue }
            if d >= today, best == nil || d < best! { best = d }
        }
        return best
    }

    /// 未来 `months` 个月内的公众节日（官方 12 个月滚动窗口）。
    func upcoming(today: SolarDate, months: Int = 12) -> [PublicFestivalOccurrence] {
        loadIfNeeded()
        let end = today.plusMonths(months)
        var seen = Set<String>()
        var result: [PublicFestivalOccurrence] = []
        for f in publicFestivals {
            guard let date = nextOccurrence(of: f, today: today) else { continue }
            if date > end { continue }
            let key = "\(date.epochDay)-\(f.name)"
            if !seen.insert(key).inserted { continue }
            result.append(PublicFestivalOccurrence(festival: f, date: date))
        }
        return result.sorted {
            $0.date.epochDay == $1.date.epochDay ? $0.festival.name < $1.festival.name
                : $0.date.epochDay < $1.date.epochDay
        }
    }

    private func validSolar(_ month: Int, _ day: Int, year: Int) -> SolarDate? {
        guard (1...12).contains(month),
              (1...SolarDate.daysInMonth(year, month)).contains(day) else { return nil }
        return SolarDate(year, month, day)
    }
}
