import Foundation

/// 择吉结果（对应 Android `ChooseDayScreen` 的 `(SolarDate, AlmanacDetail)`）。
struct ChooseDayResult: Identifiable {
    let date: SolarDate
    let detail: AlmanacDetail
    var id: Int { date.epochDay }
}

/// 择吉查询（纯函数，可单测）。
///
/// 与 Android `ChooseDayScreen` / 原版 `c2.java` 同口径：
/// 从 `start` 到 `end`（含两端）逐日匹配宜/忌文本，可选只看周末，结果按公历升序。
enum ChooseDayEngine {
    static let maxRangeDays = 180

    static func defaultEnd(for start: SolarDate) -> SolarDate {
        let end = start.plusMonths(3)
        return end > LunarEngine.maxDate ? LunarEngine.maxDate : end
    }

    static func results(
        term: String,
        isYi: Bool,
        start: SolarDate,
        end: SolarDate,
        weekendOnly: Bool
    ) -> [ChooseDayResult] {
        guard start <= end else { return [] }
        var output: [ChooseDayResult] = []
        var date = start
        while date <= end {
            if !weekendOnly || date.dayOfWeek >= 6 {
                let detail = AlmanacRepository.shared.detailOf(date)
                let text = (isYi ? detail.yi : detail.ji).joined(separator: " ")
                if text.contains(term) {
                    output.append(ChooseDayResult(date: date, detail: detail))
                }
            }
            date = date.plusDays(1)
        }
        return output
    }

    /// 结束日期校验：早于开始 / 超过 180 天返回提示文案。
    static func validateEnd(_ end: SolarDate, start: SolarDate) -> String? {
        let diff = end.epochDay - start.epochDay
        if diff < 0 { return "结束时间不能在开始时间之前，请重新选择" }
        if diff > maxRangeDays { return "抱歉，只能查询180天之内的信息，请重新选择" }
        return nil
    }
}
