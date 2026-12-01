import XCTest
@testable import WanNianLi

/// 日出日落·月相的数据口径（R61）：
/// 与 Android `WeatherSunMoonView.initData(a1)` 一致——日出/日落取 `forecast15` 今天那条，
/// 月升/月落/月相取 `moon_phases` 今天那条，两者都按本地日期匹配。
final class WeatherAstroSourceTests: XCTestCase {
    private func day(_ date: SolarDate, sunrise: String, sunset: String,
                     moonrise: String = "18:00", moonset: String = "07:00",
                     phase: String = "下弦月") -> WeatherDaily {
        WeatherDaily(
            date: date, tempMax: 10, tempMin: 0, textDay: "晴", iconDay: "100",
            textNight: "晴", iconNight: "150", windDir: "北风", windScale: "2",
            sunrise: sunrise, sunset: sunset, moonrise: moonrise, moonset: moonset,
            moonPhase: phase, uvIndex: 2, humidity: 40
        )
    }

    private func snapshot(_ daily: [WeatherDaily], updateTime: Date = Date()) -> WeatherFull {
        WeatherFull(
            city: .beijing,
            now: WeatherNow(temp: 5, feelsLike: 3, text: "晴", icon: "100",
                            windDir: "北风", windScale: "2", humidity: 40,
                            visibility: 20, obsTime: "2026-12-01T10:00"),
            hourly: [], daily: daily, indices: [], air: nil, warnings: [],
            daily30: daily, updateTime: updateTime
        )
    }

    func testWithAstroUsesOnlySameDateEntries() {
        let today = SolarDate(2026, 12, 1)
        let tomorrow = SolarDate(2026, 12, 2)
        // 输入模拟和风值（与接口差 1 分钟），断言被原版 forecast15 覆盖。
        let a = day(today, sunrise: "07:15", sunset: "16:51")
        let b = day(tomorrow, sunrise: "07:16", sunset: "16:50")

        var extras = EtouchWeatherClient.Extras()
        extras.sunByDate[today.epochDay] = .init(rise: "07:16", set: "16:50")
        extras.moonByDate[today.epochDay] = .init(
            rise: "00:24", set: "12:31", name: "下弦月",
            riseFlag: 0, setFlag: 0, type: 7, icon: "23"
        )
        extras.sunByDate[tomorrow.epochDay] = .init(rise: "07:17", set: "16:49")
        extras.moonByDate[tomorrow.epochDay] = .init(
            rise: "01:31", set: "12:54", name: "下弦月",
            riseFlag: 0, setFlag: 0, type: 7, icon: "24"
        )

        let out = WeatherRepository.shared.withAstro([a, b], extras: extras)
        XCTAssertEqual(out[0].sunrise, "07:16")
        XCTAssertEqual(out[0].sunset, "16:50")
        XCTAssertEqual(out[0].moonrise, "00:24")
        XCTAssertEqual(out[0].moonset, "12:31")
        XCTAssertEqual(out[0].moonPhase, "下弦月")

        // 第二天的数据只覆盖第二天，绝不把明天的月升写成今天。
        XCTAssertEqual(out[1].moonrise, "01:31")
        XCTAssertEqual(out[1].moonset, "12:54")

        // 没有命中的日期保留和风原值。
        let c = day(SolarDate(2026, 12, 3), sunrise: "07:18", sunset: "16:49")
        let out2 = WeatherRepository.shared.withAstro([c], extras: extras)
        XCTAssertEqual(out2[0].sunrise, "07:18")
        XCTAssertEqual(out2[0].moonrise, "18:00")
    }

    /// 昨天 11/30 的接口值（07:15 / 23:10 / 12:09 / 亏凸月）不能被当成今天 12/01 的值。
    func testYesterdayValuesAreNotToday() {
        let today = SolarDate.today
        let yesterday = today.plusDays(-1)
        let old = day(yesterday, sunrise: "07:15", sunset: "16:50",
                      moonrise: "23:10", moonset: "12:09", phase: "亏凸月")
        let fresh = day(today, sunrise: "07:16", sunset: "16:50",
                        moonrise: "00:24", moonset: "12:31", phase: "下弦月")

        XCTAssertNil(snapshot([old]).todayDaily, "只有昨天数据时不能当今天用")
        XCTAssertNotNil(snapshot([fresh]).todayDaily)
        XCTAssertEqual(snapshot([old, fresh]).todayDaily?.moonrise, "00:24")
    }

    func testFreshnessRequiresTodayAndTTL() {
        let today = SolarDate.today
        let yesterday = today.plusDays(-1)
        let now = Date()
        let fresh = snapshot([day(today, sunrise: "07:16", sunset: "16:50")], updateTime: now)
        XCTAssertTrue(fresh.isFresh(now: now))
        XCTAssertFalse(fresh.isFresh(now: now.addingTimeInterval(WeatherRepository.defaultTTL + 1)))

        let stale = snapshot([day(yesterday, sunrise: "07:15", sunset: "16:50")], updateTime: now)
        XCTAssertFalse(stale.isFresh(now: now), "跨零点后必须重新拉取，不能因为 10 分钟 TTL 未到就复用昨天")
    }
}
