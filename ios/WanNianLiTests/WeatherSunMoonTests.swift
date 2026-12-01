import XCTest
@testable import WanNianLi

/// 日出日落·月相卡（R58）：时间窗口进度、昼长文案、混排切分、关键尺寸。
final class WeatherSunMoonTests: XCTestCase {
    private func date(_ hour: Int, _ minute: Int) -> Date {
        var comps = DateComponents()
        comps.year = 2026
        comps.month = 12
        comps.day = 1
        comps.hour = hour
        comps.minute = minute
        return Calendar.current.date(from: comps)!
    }

    func testProgressInsideWindow() {
        let window = SunMoonWindow(rise: "07:16", set: "16:50")
        // 09:00 → (9:00-7:16)/(16:50-7:16) = 104/574
        XCTAssertEqual(window.progress(at: date(9, 0)) ?? -1, 104.0 / 574.0, accuracy: 0.0001)
        // 16:50 正好日落 → 100%
        XCTAssertEqual(window.progress(at: date(16, 50)) ?? -1, 1.0, accuracy: 0.0001)
        XCTAssertEqual(window.progress(at: date(7, 16)) ?? -1, 0.0, accuracy: 0.0001)
        XCTAssertTrue(window.isActive(at: date(9, 0)))
        XCTAssertTrue(window.isActive(at: date(16, 50)))
        XCTAssertFalse(window.isActive(at: date(20, 0)))
    }

    /// 原版 `CalendarSunView`：日出前 / 日落后都不在区间内 → 整弧填满、不画进度点。
    func testProgressOutsideWindowFillsArc() {
        let window = SunMoonWindow(rise: "07:16", set: "16:50")
        XCTAssertEqual(window.progress(at: date(5, 0)) ?? -1, 1.0, accuracy: 0.0001)
        XCTAssertEqual(window.progress(at: date(23, 0)) ?? -1, 1.0, accuracy: 0.0001)
        XCTAssertFalse(window.isActive(at: date(5, 0)))
        XCTAssertFalse(window.isActive(at: date(23, 0)))
    }

    /// 原版 `CalendarMoonView`：月升带「昨天」标记（-1），今天落到 12:31 之前都算「月亮在天上」。
    func testMoonWindowWithYesterdayRise() {
        let window = SunMoonWindow(rise: "23:10", set: "12:09", riseFlag: -1, setFlag: 0)
        XCTAssertTrue(window.isActive(at: date(0, 30)))
        XCTAssertTrue(window.isActive(at: date(11, 0)))
        XCTAssertFalse(window.isActive(at: date(13, 0)))
        // elapsed = 1440-1390+30 = 80；total = 1440-1390+729 = 779
        XCTAssertEqual(window.progress(at: date(0, 30)) ?? -1, 80.0 / 779.0, accuracy: 0.001)
    }

    /// 原版 `CalendarMoonView`：月落带「明天」标记（+1）→ 升起来之后整段都算月亮在天上。
    func testMoonWindowWithTomorrowSet() {
        let window = SunMoonWindow(rise: "23:10", set: "00:35", riseFlag: 0, setFlag: 1)
        XCTAssertFalse(window.isActive(at: date(20, 0)))
        XCTAssertTrue(window.isActive(at: date(23, 30)))
        // total = 0:35 + 1440 - 23:10 = 85；23:30 已过 20 分钟
        XCTAssertEqual(window.progress(at: date(23, 30)) ?? -1, 20.0 / 85.0, accuracy: 0.001)
        // 00:10 在「今天 23:10 升起」之前 → 原版视为不在区间内（整弧填满）
        XCTAssertFalse(window.isActive(at: date(0, 10)))
        XCTAssertEqual(window.progress(at: date(0, 10)) ?? -1, 1.0, accuracy: 0.001)
    }

    /// 原版：未知/明天升（riseFlag=+1）不画进度；时间缺失不填充。
    func testInactiveFlagAndMissingData() {
        let tomorrow = SunMoonWindow(rise: "00:23", set: "12:31", riseFlag: 1, setFlag: 0)
        XCTAssertFalse(tomorrow.isActive(at: date(14, 41)))
        XCTAssertEqual(tomorrow.progress(at: date(14, 41)) ?? -1, 1.0, accuracy: 0.0001)
        XCTAssertNil(tomorrow.totalTimeMinutes)

        let missing = SunMoonWindow(rise: "", set: "12:31")
        XCTAssertNil(missing.progress(at: date(10, 0)))
        XCTAssertFalse(missing.isActive(at: date(10, 0)))
    }

    func testDayMarkText() {
        XCTAssertEqual(SunMoonWindow.dayMark(-1), "-1天")
        XCTAssertEqual(SunMoonWindow.dayMark(1), "+1天")
        XCTAssertNil(SunMoonWindow.dayMark(0))
    }

    func testDayLengthText() {
        XCTAssertEqual(SunMoonWindow.dayLength(from: "07:16", to: "16:50"), "9时34分")
        XCTAssertEqual(SunMoonWindow.dayLength(from: "07:16", to: "16:50"), "9时34分")
        XCTAssertEqual(SunMoonWindow.dayLength(from: "", to: "16:50"), "--")
        XCTAssertEqual(SunMoonWindow.dayLength(from: "16:50", to: "07:16"), "--")
    }

    /// 混排切分：数字走 SF、中文走苹方（还原原版字宽）。
    func testMixedTextSplit() {
        let segments = SunMoonText.split("9时34分")
        XCTAssertEqual(segments.map(\.text), ["9", "时", "34", "分"])
        XCTAssertEqual(segments.map(\.isCJK), [false, true, false, true])

        XCTAssertEqual(SunMoonText.split("日出07:16").map(\.text), ["日出", "07:16"])
        XCTAssertEqual(SunMoonText.split("下弦月").map(\.text), ["下弦月"])
        XCTAssertEqual(SunMoonText.split("07:16").map(\.isCJK), [false])
    }

    /// 关键尺寸：卡片高度与「原版 589×445.5 参考像素 / 1.5429」一致（±1pt）。
    func testCardHeightMatchesOriginal() {
        let height = SunMoonMetrics.titleTop + 21.5 // 18pt 标题行高
            + SunMoonMetrics.firstRowTop
            + SunMoonMetrics.labelLineHeight + SunMoonMetrics.labelValueGap + SunMoonMetrics.valueLineHeight
            + SunMoonMetrics.rowGap
            + SunMoonMetrics.labelLineHeight + SunMoonMetrics.labelValueGap + SunMoonMetrics.valueLineHeight
            + SunMoonMetrics.arcTopGap
            + SunMoonMetrics.arcRadius
            + SunMoonMetrics.arcLabelGap
            + SunMoonMetrics.bottomLineHeight
            + SunMoonMetrics.cardBottomPadding
        XCTAssertEqual(height, 288.7, accuracy: 2.0)
    }

    func testArcMetricsMatchOriginal() {
        // 原版弧直径 242px/1.5429 = 156.8pt；半径 78.5、左右留白 24、弧间距 20。
        let diameter = SunMoonMetrics.arcRadius * 2
        XCTAssertEqual(diameter, 156.8, accuracy: 0.5)
        // 原版卡片宽 382：左留白 24 + 弧 157 + 间距 20 + 弧 157 + 右留白 24 = 382
        let total = SunMoonMetrics.arcHorizontalPadding * 2 + diameter * 2 + SunMoonMetrics.arcSpacing
        XCTAssertEqual(total, 382, accuracy: 0.7)
        XCTAssertEqual(SunMoonMetrics.iconSize, 30, accuracy: 0.01)
    }
}
