import Foundation

struct Festival: Hashable {
    let name: String
    let lunar: Bool
    let month: Int
    let day: Int
    let startYear: Int
    let important: Bool
}

enum HolidayStatus: Int { case rest = 0, work = 1 }

struct DayLabel: Hashable {
    enum Kind: Hashable { case importantFestival, festival, solarTerm, seasonal, lunarMonth, lunarDay }
    let text: String
    let kind: Kind
}

final class FestivalRepository {
    static let shared = FestivalRepository()

    private var festivals: [Festival] = []
    private var holidays: [Int: HolidayStatus] = [:]
    private var loaded = false

    private static let important: Set<String> = [
        "春节", "元宵节", "端午节", "七夕", "中元节", "中秋节", "重阳节", "腊八节",
        "北方小年", "南方小年", "除夕", "元旦", "国庆节", "劳动节", "清明节",
    ]

    private init() {}

    func loadIfNeeded() {
        guard !loaded else { return }
        loaded = true

        if let url = AlmanacRepository.resourceURL("festivals", "tsv"),
           let text = try? String(contentsOf: url, encoding: .utf8) {
            for line in text.split(separator: "\n", omittingEmptySubsequences: true) {
                let c = line.components(separatedBy: "\t")
                guard c.count >= 5, let y = Int(c[1]), let m = Int(c[2]), let d = Int(c[3]) else { continue }
                let name = c[4]
                festivals.append(Festival(
                    name: name, lunar: c[0] == "L", month: m, day: d,
                    startYear: y, important: Self.important.contains(name)
                ))
            }
        }

        if let url = AlmanacRepository.resourceURL("holidays", "tsv"),
           let text = try? String(contentsOf: url, encoding: .utf8) {
            for line in text.split(separator: "\n", omittingEmptySubsequences: true) {
                let c = line.components(separatedBy: "\t")
                guard c.count >= 3, c[0] == "cn", let date = Int(c[1]), let st = Int(c[2]) else { continue }
                holidays[date] = HolidayStatus(rawValue: st)
            }
        }
    }

    func festivalsOf(_ info: DayInfo) -> [Festival] {
        loadIfNeeded()
        let date = info.date
        let lunar = info.lunar
        var result: [Festival] = []

        for f in festivals {
            if date.year < f.startYear { continue }
            if f.lunar {
                guard f.month == lunar.month else { continue }
                let isLastMonth = lunar.month == 12 && !lunar.isLeapMonth
                let matches: Bool
                if f.day == 30 && isLastMonth {
                    matches = lunar.day == LunarEngine.lunarMonthDays(lunar.year, 12)
                } else {
                    matches = lunar.day == f.day
                }
                if matches { result.append(f) }
            } else if date.month == f.month && date.day == f.day {
                result.append(f)
            }
        }

        // 浮动节日
        if date.month == 5, date.dayOfWeek == 7, (date.day + 6) / 7 == 2 {
            result.append(Festival(name: "母亲节", lunar: false, month: 5, day: date.day, startYear: 1900, important: false))
        }
        if date.month == 6, date.dayOfWeek == 7, (date.day + 6) / 7 == 3 {
            result.append(Festival(name: "父亲节", lunar: false, month: 6, day: date.day, startYear: 1900, important: false))
        }
        if date.month == 11, date.dayOfWeek == 4, (date.day + 6) / 7 == 4 {
            result.append(Festival(name: "感恩节", lunar: false, month: 11, day: date.day, startYear: 1900, important: false))
        }
        return result
    }

    func holidayStatusOf(_ date: SolarDate) -> HolidayStatus? {
        loadIfNeeded()
        return holidays[date.year * 10000 + date.month * 100 + date.day]
    }

    /// 某年全部节日（含浮动节日），按日期排序。
    func festivalsOfYear(_ year: Int) -> [(festival: Festival, date: SolarDate)] {
        loadIfNeeded()
        var result: [(Festival, SolarDate)] = []
        for f in festivals {
            if year < f.startYear { continue }
            if f.lunar {
                let leap = LunarEngine.leapMonth(year)
                let isLeap = leap == f.month && f.name.hasPrefix("闰")
                let maxDay = LunarEngine.daysOfLunarMonth(year, f.month, isLeapMonth: isLeap)
                var day = f.day
                if day == 30 { day = maxDay }
                guard day <= maxDay, let date = LunarEngine.lunarToSolar(year, f.month, day, isLeapMonth: isLeap) else { continue }
                result.append((f, date))
            } else {
                result.append((f, SolarDate(year, f.month, f.day)))
            }
        }
        result.append((Festival(name: "母亲节", lunar: false, month: 5, day: 0, startYear: 1900, important: false), nthWeekday(year, 5, 7, 2)))
        result.append((Festival(name: "父亲节", lunar: false, month: 6, day: 0, startYear: 1900, important: false), nthWeekday(year, 6, 7, 3)))
        result.append((Festival(name: "感恩节", lunar: false, month: 11, day: 0, startYear: 1900, important: false), nthWeekday(year, 11, 4, 4)))
        return result.sorted { $0.1 < $1.1 }
    }

    private func nthWeekday(_ year: Int, _ month: Int, _ weekday: Int, _ nth: Int) -> SolarDate {
        var d = SolarDate(year, month, 1)
        while d.dayOfWeek != weekday { d = d.plusDays(1) }
        return d.plusDays((nth - 1) * 7)
    }

    /// 官方月历不渲染的节日（与 Android `GRID_HIDDEN` 保持一致）。
    private static let gridHidden: Set<String> = ["大学生节"]

    /// 月历格节日短名表，逐条照抄官方 `cn.etouch.ecalendar.tools.notice.b.f21470a`
    /// （APK 10.1.0，`:13-33`）；官方只在名称超过 4 字时命中。
    private static let shortNames: [String: String] = [
        "消费者权益日": "消费者日",
        "世界知识产权日": "产权日",
        "世界微笑日": "微笑日",
        "国际家庭日": "家庭日",
        "中国旅游日": "旅游日",
        "世界环境保护日": "环境日",
        "世界环境日": "环境日",
        "国际奥林匹克日": "奥林匹克",
        "中国航海日": "航海日",
        "全国律师咨询日": "律师日",
        "抗日战争胜利纪念日": "抗战胜利",
        "九一八纪念日": "九一八",
        "中国农民丰收节": "丰收节",
        "中国烈士纪念日": "烈士纪念",
        "世界保健日": "保健日",
        "南京大屠杀死难者国家公祭日": "公祭日",
        "日本无条件投降日": "日本投降",
    ]

    /// 月历格最终文案：先查短名表，再硬截断到 4 个字。
    /// 官方 `MyMonthView.java:2779-2780` 对任何非空标签 `substring(0,4)`，
    /// 所以 `澳门回归纪念日` → `澳门回归`、`辛亥革命纪念日` → `辛亥革命`。
    private static func gridText(_ text: String) -> String {
        let mapped = shortNames[text] ?? text
        return mapped.count > 4 ? String(mapped.prefix(4)) : mapped
    }

    /// 月历小字：重要节日 > 节日 > 节气 > 数九三伏 > 初一月名 > 农历日。
    func labelOf(_ info: DayInfo) -> DayLabel {
        let list = festivalsOf(info).filter { !Self.gridHidden.contains($0.name) }
        if let important = list.first(where: { $0.important }) {
            return DayLabel(text: Self.gridText(important.name), kind: .importantFestival)
        }
        if let term = info.solarTerm { return DayLabel(text: Self.gridText(term), kind: .solarTerm) }
        if let normal = list.first { return DayLabel(text: Self.gridText(normal.name), kind: .festival) }
        // 数九 / 三伏：只在「交九 / 交伏」当天标时令（官方 `CnJieQiManager:getShuJiuOrShufu`
        // 只在该段第 1 天返回 strArr[0]，`n.java:820` 写入 f4662u），其余日子显示农历日；
        // 其中「二九」按官方写成「冬二九」（`MyMonthView.java:2770`）。
        if let seasonal = SeasonalPeriods.gridLabelOf(info.date) {
            return DayLabel(text: Self.gridText(seasonal), kind: .seasonal)
        }
        if info.lunar.day == 1 { return DayLabel(text: Self.gridText(info.lunar.monthName), kind: .lunarMonth) }
        return DayLabel(text: Self.gridText(info.lunar.dayName), kind: .lunarDay)
    }

    func festivalText(_ info: DayInfo) -> String? { festivalsOf(info).first?.name }
}

// MARK: - 节日详情

struct DetailTag: Decodable, Hashable { let title: String; let value: String }
struct DetailCard: Decodable, Hashable {
    let title: String
    let tags: [DetailTag]?
    let detail: [String]?
    var paragraphs: [String] { (detail ?? []).filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty } }
    var tagList: [DetailTag] { tags ?? [] }
}
struct FestivalDetail: Decodable {
    let disp_name: String?
    let cards: [DetailCard]?
    var cardList: [DetailCard] { cards ?? [] }
}

final class FestivalDetailRepository {
    static let shared = FestivalDetailRepository()
    private var map: [String: FestivalDetail] = [:]
    private var loaded = false

    private init() {}

    func loadIfNeeded() {
        guard !loaded else { return }
        loaded = true
        guard let url = AlmanacRepository.resourceURL("festival_details", "json"),
              let data = try? Data(contentsOf: url),
              let decoded = try? JSONDecoder().decode([String: FestivalDetail].self, from: data) else { return }
        map = decoded
    }

    func detailOf(_ name: String) -> FestivalDetail? {
        loadIfNeeded()
        return map[name]
    }

    func hasDetail(_ name: String) -> Bool {
        guard let d = detailOf(name) else { return false }
        return !d.cardList.isEmpty
    }
}
