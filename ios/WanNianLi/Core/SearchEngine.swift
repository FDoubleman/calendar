import Foundation

/// 全局搜索命中（对应 Android `ui/search/SearchScreen.kt` 的 `Hit`）。
struct SearchHit: Identifiable, Hashable {
    enum Kind: Hashable { case schedule, festival, solarTerm, date }
    let id: String
    let title: String
    let subtitle: String
    let kind: Kind
    let date: SolarDate
    let scheduleUid: String?

    static func == (lhs: SearchHit, rhs: SearchHit) -> Bool { lhs.id == rhs.id }
    func hash(into hasher: inout Hasher) { hasher.combine(id) }
}

/// 搜索匹配逻辑（纯函数，可单测）。
///
/// 与 Android 版同顺序：日期（置顶）→ 日程 → 节日 → 节气。
enum SearchEngine {

    static func search(
        _ keyword: String,
        today: SolarDate,
        schedules: [ScheduleItem]
    ) -> [SearchHit] {
        let query = keyword.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else { return [] }

        var results: [SearchHit] = []

        // 1) 日程：标题/备注包含关键字
        for item in schedules
        where item.title.localizedCaseInsensitiveContains(query)
            || item.note.localizedCaseInsensitiveContains(query) {
            results.append(SearchHit(
                id: "schedule-\(item.uid)",
                title: item.title,
                subtitle: "日程 · \(item.date) \(item.time.isEmpty ? "全天" : item.time)",
                kind: .schedule,
                date: parseDate(item.date, today: today) ?? today,
                scheduleUid: item.uid
            ))
            if results.filter({ $0.kind == .schedule }).count >= 10 { break }
        }

        // 2) 节日：查当年的节日表
        let festivals = FestivalRepository.shared.festivalsOfYear(today.year)
        var festivalCount = 0
        for (festival, date) in festivals where festival.name.localizedCaseInsensitiveContains(query) {
            results.append(SearchHit(
                id: "festival-\(festival.name)-\(date.epochDay)",
                title: festival.name,
                subtitle: String(format: "%d-%02d-%02d · 节日", date.year, date.month, date.day),
                kind: .festival,
                date: date,
                scheduleUid: nil
            ))
            festivalCount += 1
            if festivalCount >= 6 { break }
        }

        // 3) 节气
        var termCount = 0
        for (index, term) in LunarEngine.solarTerms.enumerated() where term.contains(query) {
            let day = LunarEngine.solarTermDay(today.year, index)
            guard (1...28).contains(day) else { continue }
            let date = SolarDate(today.year, index / 2 + 1, day)
            results.append(SearchHit(
                id: "term-\(term)-\(date.epochDay)",
                title: term,
                subtitle: "\(date.month)月\(date.day)日 · 节气",
                kind: .solarTerm,
                date: date,
                scheduleUid: nil
            ))
            termCount += 1
            if termCount >= 4 { break }
        }

        // 4) 日期：yyyy-MM-dd / MM-dd / MM月dd日（置顶）
        if let date = parseDate(query, today: today) {
            let info = LunarEngine.dayOf(date)
            results.insert(SearchHit(
                id: "date-\(date.epochDay)",
                title: "\(date.year)年\(date.month)月\(date.day)日",
                subtitle: "\(info.lunarDisplay) · \(info.ganzhi.day)日 · \(info.weekName)",
                kind: .date,
                date: date,
                scheduleUid: nil
            ), at: 0)
        }
        return results
    }

    /// 支持 2026-12-01 / 12-01 / 12月1日 三种写法；非法返回 nil。
    static func parseDate(_ text: String, today: SolarDate) -> SolarDate? {
        let normalized = text
            .replacingOccurrences(of: "月", with: "-")
            .replacingOccurrences(of: "日", with: "")
            .replacingOccurrences(of: "/", with: "-")
            .replacingOccurrences(of: ".", with: "-")
        let parts = normalized
            .split(separator: "-", omittingEmptySubsequences: true)
            .compactMap { Int($0.trimmingCharacters(in: .whitespaces)) }
        let year: Int
        let month: Int
        let day: Int
        switch parts.count {
        case 3:
            year = parts[0]; month = parts[1]; day = parts[2]
        case 2:
            year = today.year; month = parts[0]; day = parts[1]
        default:
            return nil
        }
        guard (1...12).contains(month),
              (1...SolarDate.daysInMonth(year, month)).contains(day) else { return nil }
        return SolarDate(year, month, day)
    }
}
