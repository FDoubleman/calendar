import Foundation

/// 「历史上的今天」词条。
struct HistoryTodayEvent: Hashable, Decodable {
    /// 年份字符串（原版服务端就是字符串，例如 `"1878"`）。
    let year: String
    let title: String
}

/// 「历史上的今天」数据仓库。
///
/// 数据文件 `history_today.json` 由 `tools/build_history_data.py` 生成：
/// - `card`：卡片展示的两条（模拟原版服务端挑选的「大事」；12/01 用原版截图文案覆盖）；
/// - `all`：当天全部词条（按年份升序），「更多」页展示。
///
/// 原版卡片数据来自服务端 `CalendarHistoryTodayCard`（`CalendarCardBean.HISTORY =
/// "today_history"`），这里离线内置，断网也有内容；某天没有词条时卡片整体隐藏
/// （对应原版 `showData()` 里 `contents == null || size == 0 → setVisibility(8)`）。
final class HistoryTodayRepository {
    static let shared = HistoryTodayRepository()

    private struct Payload: Decodable {
        let days: [String: HistoryDay]
    }

    private struct HistoryDay: Decodable {
        let card: [HistoryTodayEvent]
        let all: [HistoryTodayEvent]
    }

    private var days: [String: HistoryDay] = [:]
    private var loaded = false

    private init() {}

    func loadIfNeeded() {
        guard !loaded else { return }
        loaded = true
        guard let url = AlmanacRepository.resourceURL("history_today", "json"),
              let data = try? Data(contentsOf: url),
              let payload = try? JSONDecoder().decode(Payload.self, from: data) else {
            assertionFailure("history_today.json 未打包进 App")
            return
        }
        days = payload.days
    }

    /// 卡片上的两条词条（最多 2 条）。
    func cardEvents(of date: SolarDate) -> [HistoryTodayEvent] {
        loadIfNeeded()
        return Array((days[Self.key(date)]?.card ?? []).prefix(2))
    }

    /// 「更多」页的全部词条（按年份升序）。
    func allEvents(of date: SolarDate) -> [HistoryTodayEvent] {
        loadIfNeeded()
        return days[Self.key(date)]?.all ?? []
    }

    /// 标题日期：原版 `12月01日`（月、日均补零）。
    static func title(of date: SolarDate) -> String {
        String(format: "%02d月%02d日", date.month, date.day)
    }

    private static func key(_ date: SolarDate) -> String {
        String(format: "%02d%02d", date.month, date.day)
    }
}
