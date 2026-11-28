import XCTest
@testable import WanNianLi

/// 与 Android 侧 `tools/verify_almanac.py` 对齐的黄金用例。
final class CoreTests: XCTestCase {

    func testLunar20261127() {
        let info = LunarEngine.dayOf(SolarDate(2026, 11, 27))
        XCTAssertEqual(info.lunar.displayName, "十月十九")
        XCTAssertEqual(info.ganzhi.year, "丙午")
        XCTAssertEqual(info.ganzhi.month, "己亥")
        XCTAssertEqual(info.ganzhi.day, "乙巳")
        XCTAssertEqual(info.zodiac, "马")
        XCTAssertEqual(info.weekName, "周五")
        XCTAssertEqual(info.weekOfYear, 48)
    }

    func testAlmanac20261127() {
        let a = AlmanacRepository.shared.detailOf(SolarDate(2026, 11, 27))
        XCTAssertEqual(a.yi, ["祭祀", "解除", "破屋", "坏垣", "求医", "治病", "馀事勿取"])
        XCTAssertEqual(a.ji, ["嫁娶", "安葬"])
        XCTAssertEqual(a.wuxing, "覆灯火")
        XCTAssertEqual(a.zhiShen, "勾陈")
        XCTAssertEqual(a.chongSha, "冲猪(己亥)煞东")
        XCTAssertEqual(a.xingXiu, "娄金狗")
        XCTAssertEqual(a.jianChu, "破")
        XCTAssertEqual(a.pengZu, "乙不栽植千株不长 巳不远行财物伏藏")
        XCTAssertEqual(a.taiShen, "碓磨床房内东")
        XCTAssertEqual(Array(a.jiShen.prefix(6)), ["天德", "月恩", "四相", "驿马", "天后", "天仓"])
        XCTAssertEqual(a.xiongShen, ["月破", "大耗", "重日", "勾陈"])
        XCTAssertEqual(a.huangDiYear, 4723)
        XCTAssertEqual(a.directions.caiShen, "西南")
        XCTAssertEqual(a.directions.xiShen, "西北")
        XCTAssertEqual(a.directions.fuShen, "西南")
        XCTAssertEqual(a.directions.yangGui, "西南")
    }

    func testAlmanac20270315() {
        let a = AlmanacRepository.shared.detailOf(SolarDate(2027, 3, 15))
        XCTAssertEqual(a.day.lunar.displayName, "二月初八")
        XCTAssertEqual(Array(a.yi.prefix(2)), ["纳财", "开市"])
        XCTAssertEqual(Array(a.ji.prefix(2)), ["动土", "破土"])
        XCTAssertEqual(LunarEngine.solarTermOf(SolarDate(2027, 3, 6)), "惊蛰")
    }

    func testKnownLunarDates() {
        let cases: [(SolarDate, String)] = [
            (SolarDate(1900, 1, 31), "正月初一"),
            (SolarDate(2000, 2, 5), "正月初一"),
            (SolarDate(2024, 2, 10), "正月初一"),
            (SolarDate(2020, 5, 23), "闰四月初一"),
            (SolarDate(1987, 7, 26), "闰六月初一"),
            (SolarDate(2033, 12, 22), "闰冬月初一"),
        ]
        for (date, expected) in cases {
            XCTAssertEqual(LunarEngine.dayOf(date).lunar.displayName, expected, "\(date)")
        }
    }

    func testRoundTrip() {
        var cursor = SolarDate(1901, 1, 1)
        var count = 0
        while cursor < SolarDate(2100, 12, 31) {
            let info = LunarEngine.dayOf(cursor)
            let back = LunarEngine.lunarToSolar(info.lunar.year, info.lunar.month, info.lunar.day, isLeapMonth: info.lunar.isLeapMonth)
            XCTAssertEqual(back, cursor)
            cursor = cursor.plusDays(29)
            count += 1
        }
        XCTAssertGreaterThan(count, 2000)
    }

    func testSanfu2025() {
        guard let fu = SeasonalPeriods.fuStart(2025) else { return XCTFail("no fu") }
        XCTAssertEqual(fu.chuFu, SolarDate(2025, 7, 20))
        XCTAssertEqual(fu.zhongFu, SolarDate(2025, 7, 30))
        XCTAssertEqual(fu.moFu, SolarDate(2025, 8, 9))
    }

    func testGridSeasonalLabelsOnlyOnStartDays() {
        // 官方 CnJieQiManager.getShuJiuOrShufu 只在每段第 1 天给标签，月历格其余日子显示农历日；
        // 「二九」写成「冬二九」（MyMonthView.java:2770）。
        XCTAssertEqual(SeasonalPeriods.gridLabelOf(SolarDate(2026, 12, 31)), "冬二九")
        XCTAssertEqual(SeasonalPeriods.gridLabelOf(SolarDate(2027, 1, 9)), "三九")
        XCTAssertEqual(SeasonalPeriods.gridLabelOf(SolarDate(2027, 1, 18)), "四九")
        XCTAssertEqual(SeasonalPeriods.gridLabelOf(SolarDate(2027, 1, 27)), "五九")
        XCTAssertNil(SeasonalPeriods.gridLabelOf(SolarDate(2027, 1, 10)))
        XCTAssertNil(SeasonalPeriods.gridLabelOf(SolarDate(2027, 1, 19)))

        let fu = SeasonalPeriods.fuStart(2026)!
        XCTAssertEqual(SeasonalPeriods.gridLabelOf(fu.chuFu), "初伏")
        XCTAssertNil(SeasonalPeriods.gridLabelOf(fu.chuFu.plusDays(1)))
        XCTAssertEqual(SeasonalPeriods.gridLabelOf(fu.zhongFu), "中伏")
        XCTAssertEqual(SeasonalPeriods.gridLabelOf(fu.moFu), "末伏")

        // 段中「时令」详情仍给段名
        XCTAssertEqual(SeasonalPeriods.labelOf(SolarDate(2027, 1, 10)), "二九")
        XCTAssertNil(SeasonalPeriods.gridLabelOf(SolarDate(2026, 5, 1)))
    }

    func testFestivalLabel() {
        let label = FestivalRepository.shared.labelOf(LunarEngine.dayOf(SolarDate(2027, 3, 15)))
        XCTAssertEqual(label.text, "消费者权益日")
    }

    func testHoliday2027SpringFestival() {
        XCTAssertEqual(FestivalRepository.shared.holidayStatusOf(SolarDate(2027, 2, 6)), .rest)
        XCTAssertEqual(FestivalRepository.shared.holidayStatusOf(SolarDate(2027, 2, 14)), .work)
    }
}
