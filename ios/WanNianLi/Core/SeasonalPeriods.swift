import Foundation

/// 数九 / 三伏（与 Android 版同规则）。
enum SeasonalPeriods {
    private static let jiuNames = ["一九", "二九", "三九", "四九", "五九", "六九", "七九", "八九", "九九"]
    private static let geng = 6
    private static let winterSolstice = 23
    private static let summerSolstice = 11
    private static let startOfAutumn = 14

    static func shuJiu(_ date: SolarDate) -> String? {
        guard let days = daysSinceWinterSolstice(date), days >= 0, days <= 80 else { return nil }
        return jiuNames[days / 9]
    }

    private static func daysSinceWinterSolstice(_ date: SolarDate) -> Int? {
        for year in [date.year, date.year - 1] {
            let d = LunarEngine.solarTermDay(year, winterSolstice)
            guard d >= 1, d <= 28 else { continue }
            let solstice = SolarDate(year, 12, d)
            if solstice <= date { return date.epochDay - solstice.epochDay }
        }
        return nil
    }

    struct FuDates { let chuFu: SolarDate; let zhongFu: SolarDate; let moFu: SolarDate }

    static func fuStart(_ year: Int) -> FuDates? {
        let xiaZhiDay = LunarEngine.solarTermDay(year, summerSolstice)
        let liQiuDay = LunarEngine.solarTermDay(year, startOfAutumn)
        guard xiaZhiDay >= 1, xiaZhiDay <= 28, liQiuDay >= 1, liQiuDay <= 28 else { return nil }

        let xiaZhi = SolarDate(year, 6, xiaZhiDay)
        let liQiu = SolarDate(year, 8, liQiuDay)

        var gengDays: [SolarDate] = []
        var cursor = xiaZhi
        while gengDays.count < 4 && cursor.epochDay - xiaZhi.epochDay < 60 {
            if isGeng(cursor) { gengDays.append(cursor) }
            cursor = cursor.plusDays(1)
        }
        guard gengDays.count >= 4 else { return nil }

        var moFu = liQiu
        while !isGeng(moFu) && moFu.epochDay - liQiu.epochDay < 20 {
            moFu = moFu.plusDays(1)
        }
        return FuDates(chuFu: gengDays[2], zhongFu: gengDays[3], moFu: moFu)
    }

    static func sanFu(_ date: SolarDate) -> String? {
        guard let fu = fuStart(date.year) else { return nil }
        let d = date.epochDay
        if d >= fu.chuFu.epochDay && d < fu.zhongFu.epochDay { return "初伏" }
        if d >= fu.zhongFu.epochDay && d < fu.moFu.epochDay { return "中伏" }
        if d >= fu.moFu.epochDay && d <= fu.moFu.epochDay + 9 { return "末伏" }
        return nil
    }

    private static func isGeng(_ date: SolarDate) -> Bool {
        let dayNum = LunarEngine.dayOf(date).dayNum
        return (dayNum %% 10) == geng
    }

    static func labelOf(_ date: SolarDate) -> String? { sanFu(date) ?? shuJiu(date) }

    /// 月历格子专用：官方只在「交九 / 交伏」当天标时令，其余日子仍显示农历日。
    ///
    /// 证据（APK 10.1.0）：`CnJieQiManager.getShuJiuOrShufu(day)` 只在该段第 1 天
    /// （`day % 9 == 0` / 初伏·中伏·末伏首日）返回 `strArr[0]`，其余为空；
    /// `n.java:820-821` 写入 `CnDayBean.f4662u`，月历格只渲染它；渲染时
    /// `MyMonthView.java:2770-2776` 把「二九」写成「冬二九」。
    /// 「时令」详情仍用 `labelOf`（任何一天都给段名）。
    static func gridLabelOf(_ date: SolarDate) -> String? {
        switch date.month {
        case 7, 8: return fuStartLabel(date)
        case 12, 1, 2, 3: return jiuStartLabel(date)
        default: return nil
        }
    }

    private static func fuStartLabel(_ date: SolarDate) -> String? {
        guard let fu = fuStart(date.year) else { return nil }
        if date == fu.chuFu { return "初伏" }
        if date == fu.zhongFu { return "中伏" }
        if date == fu.moFu { return "末伏" }
        return nil
    }

    private static func jiuStartLabel(_ date: SolarDate) -> String? {
        guard let days = daysSinceWinterSolstice(date), days >= 0, days <= 80, days % 9 == 0 else { return nil }
        let name = jiuNames[days / 9]
        // 官方把「二九」写成「冬二九」，避免与农历日「二九」混淆。
        return name == "二九" ? "冬二九" : name
    }
}
