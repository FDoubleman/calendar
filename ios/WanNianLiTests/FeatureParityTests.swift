import XCTest
@testable import WanNianLi

/// iOS 端功能对齐（设置 / 搜索 / 提醒 / 择吉 / 天气）的纯逻辑单测。
final class FeatureParityTests: XCTestCase {

    // MARK: - 搜索

    func testSearchDateParsing() {
        let today = SolarDate(2026, 11, 30)
        XCTAssertEqual(SearchEngine.parseDate("2026-12-01", today: today), SolarDate(2026, 12, 1))
        XCTAssertEqual(SearchEngine.parseDate("12-01", today: today), SolarDate(2026, 12, 1))
        XCTAssertEqual(SearchEngine.parseDate("12月1日", today: today), SolarDate(2026, 12, 1))
        XCTAssertEqual(SearchEngine.parseDate("2026/12/01", today: today), SolarDate(2026, 12, 1))
        XCTAssertNil(SearchEngine.parseDate("2026-13-01", today: today))
        XCTAssertNil(SearchEngine.parseDate("2026-02-30", today: today))
        XCTAssertNil(SearchEngine.parseDate("abc", today: today))
    }

    func testSearchReturnsFestivalTermAndSchedule() {
        let today = SolarDate(2026, 11, 30)
        let schedule = ScheduleItem(
            uid: "u1", title: "春节回家", date: "2027-02-06", time: "09:00",
            note: "提前买票", remind: true, updatedAt: 1
        )
        let festivalHits = SearchEngine.search("春节", today: today, schedules: [])
        XCTAssertTrue(festivalHits.contains { $0.kind == .festival && $0.title == "春节" })

        let termHits = SearchEngine.search("立冬", today: today, schedules: [])
        XCTAssertTrue(termHits.contains { $0.kind == .solarTerm && $0.title == "立冬" })

        let scheduleHits = SearchEngine.search("回家", today: today, schedules: [schedule])
        XCTAssertEqual(scheduleHits.first?.kind, .schedule)
        XCTAssertEqual(scheduleHits.first?.scheduleUid, "u1")

        let dateHits = SearchEngine.search("2027-02-06", today: today, schedules: [])
        XCTAssertEqual(dateHits.first?.kind, .date)
        XCTAssertEqual(dateHits.first?.date, SolarDate(2027, 2, 6))
    }

    // MARK: - 择吉

    func testChooseDayDateRangeValidation() {
        let start = SolarDate(2027, 1, 1)
        XCTAssertNil(ChooseDayEngine.validateEnd(SolarDate(2027, 1, 2), start: start))
        XCTAssertNotNil(ChooseDayEngine.validateEnd(SolarDate(2026, 12, 31), start: start))
        XCTAssertNotNil(ChooseDayEngine.validateEnd(start.plusDays(181), start: start))
        XCTAssertNil(ChooseDayEngine.validateEnd(start.plusDays(180), start: start))
        XCTAssertEqual(ChooseDayEngine.defaultEnd(for: start), SolarDate(2027, 4, 1))
    }

    func testChooseDayResultsMatchYiTermsAndWeekend() {
        let start = SolarDate(2027, 1, 1)
        let end = SolarDate(2027, 3, 31)
        let all = ChooseDayEngine.results(term: "嫁娶", isYi: true, start: start, end: end, weekendOnly: false)
        XCTAssertFalse(all.isEmpty, "2027 Q1 应存在宜嫁娶的日子")
        for item in all {
            XCTAssertTrue(item.detail.yi.joined(separator: " ").contains("嫁娶"))
        }
        // 结果按公历升序。
        XCTAssertEqual(all.map(\.date.epochDay), all.map(\.date.epochDay).sorted())

        let weekend = ChooseDayEngine.results(term: "嫁娶", isYi: true, start: start, end: end, weekendOnly: true)
        XCTAssertTrue(weekend.allSatisfy { $0.date.dayOfWeek >= 6 })
        XCTAssertEqual(weekend.count, all.filter { $0.date.dayOfWeek >= 6 }.count)
    }

    // MARK: - 提醒

    func testReminderTriggerDate() {
        let calendar = Calendar(identifier: .gregorian)
        let now = calendar.date(from: DateComponents(year: 2026, month: 11, day: 30, hour: 8, minute: 0))!
        var allDay = ScheduleItem(
            uid: "a", title: "全天", date: "2026-12-01", time: "",
            note: "", remind: true, updatedAt: 0
        )
        let fire = ReminderScheduler.triggerDate(for: allDay, now: now, calendar: calendar)
        XCTAssertNotNil(fire)
        let comps = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: fire!)
        XCTAssertEqual(comps.year, 2026)
        XCTAssertEqual(comps.month, 12)
        XCTAssertEqual(comps.day, 1)
        XCTAssertEqual(comps.hour, 9)
        XCTAssertEqual(comps.minute, 0)

        allDay.time = "10:30"
        let fire2 = ReminderScheduler.triggerDate(for: allDay, now: now, calendar: calendar)
        let comps2 = calendar.dateComponents([.hour, .minute], from: fire2!)
        XCTAssertEqual(comps2.hour, 10)
        XCTAssertEqual(comps2.minute, 30)

        var past = allDay
        past.date = "2026-11-01"
        XCTAssertNil(ReminderScheduler.triggerDate(for: past, now: now, calendar: calendar))

        var invalid = allDay
        invalid.date = "2026/12/01"
        XCTAssertNil(ReminderScheduler.triggerDate(for: invalid, now: now, calendar: calendar))
    }

    func testReminderTriggerLabel() {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd HH:mm"
        let now = formatter.date(from: "2026-11-30 08:00")!
        let item = ScheduleItem(
            uid: "b", title: "会议", date: "2026-12-01", time: "14:05",
            note: "", remind: true, updatedAt: 0
        )
        XCTAssertEqual(ReminderScheduler.triggerLabel(for: item, now: now), "12-01 14:05")
        XCTAssertNil(ReminderScheduler.triggerLabel(for: ScheduleItem(
            uid: "c", title: "过期", date: "2026-01-01", time: "", note: "",
            remind: true, updatedAt: 0
        ), now: now))
    }

    // MARK: - 天气

    private func day(
        _ date: SolarDate = SolarDate(2026, 12, 1),
        max: Int = 10, min: Int = 0,
        text: String = "晴", aqi: Int = -1
    ) -> WeatherDaily {
        var d = WeatherDaily(
            date: date, tempMax: max, tempMin: min, textDay: text, iconDay: "100",
            textNight: text, iconNight: "150", windDir: "北风", windScale: "3-4",
            sunrise: "07:00", sunset: "17:00", moonrise: "18:00", moonset: "06:00",
            moonPhase: "峨眉月", uvIndex: 3, humidity: 50
        )
        d.aqi = aqi
        return d
    }

    func testAqiLabels() {
        XCTAssertEqual(day(aqi: 35).aqiLabel, "优")
        XCTAssertEqual(day(aqi: 75).aqiLevel, 1)
        XCTAssertEqual(day(aqi: 75).aqiLabel, "良")
        XCTAssertEqual(day(aqi: 160).aqiLabel, "中度")
        XCTAssertEqual(day(aqi: -1).aqiLevel, -1)
        XCTAssertEqual(day(aqi: -1).aqiLabel, "")
    }

    func testAnomalyBuilder() {
        let warning = WeatherWarning(
            title: "江苏省气象台发布寒潮蓝色预警",
            text: "受冷空气影响，未来48小时最低气温将下降8℃。",
            typeName: "寒潮", level: "蓝色", severity: ""
        )
        let days = [day(), day(SolarDate(2026, 12, 2), max: 36, text: "小雨"), day(SolarDate(2026, 12, 3), text: "雪")]
        let anomaly = WeatherAnomalyBuilder.from(warning, daily: days)
        XCTAssertEqual(anomaly.shortDesc, "寒潮蓝色预警")
        XCTAssertEqual(anomaly.icon, "cold")
        XCTAssertEqual(anomaly.defenses.count, 3)
        XCTAssertTrue(anomaly.weekly.contains { $0.name == "高温" && $0.value == 1 })
        XCTAssertTrue(anomaly.weekly.contains { $0.name == "降水" && $0.value == 2 })

        let inferred = WeatherAnomalyBuilder.from(
            WeatherWarning(title: "暴雨黄色预警", text: "x"), daily: []
        )
        XCTAssertEqual(inferred.shortDesc, "暴雨黄色预警")
        XCTAssertEqual(inferred.icon, "rain")
        XCTAssertTrue(inferred.weekly.isEmpty)
    }

    func testFortyDayTrendDerivation() {
        let days = [
            day(SolarDate(2026, 12, 1), max: 10),
            day(SolarDate(2026, 12, 2), max: 12),
            day(SolarDate(2026, 12, 3), max: 11, text: "雨"),
            day(SolarDate(2026, 12, 4), max: 15, text: "雪"),
        ]
        let trend = FortyDayTrend.derive(from: days)
        XCTAssertEqual(trend.upDays, 2)
        XCTAssertEqual(trend.downDays, 1)
        XCTAssertEqual(trend.rainDays, 1)
        XCTAssertEqual(trend.snowDays, 1)
        XCTAssertEqual(trend.tempText, "2天升温/1天降温")
        XCTAssertEqual(trend.rainText, "1天有雨/1天有雪")
    }

    func testWeatherLifeTipsAndGrid() {
        let indices = [
            WeatherIndex(type: 3, name: "穿衣指数", category: "较冷", text: "建议穿厚外套"),
            WeatherIndex(type: 2, name: "洗车指数", category: "不宜", text: "有雨"),
        ]
        let hourly = [WeatherHourly(hour: 10, temp: 5, text: "小雨", icon: "305", pop: 80, windScale: "2-3")]
        let tips = WeatherFactory.lifeTips(indices: indices, daily: [day(text: "小雨")], hourly: hourly)
        XCTAssertEqual(tips.count, 2)
        XCTAssertEqual(tips[0].displayTitle, "穿衣指数")
        XCTAssertEqual(tips[0].tipValue, "较冷")
        XCTAssertEqual(tips[1].displayTitle, "雨具指数")
        XCTAssertEqual(tips[1].tipValue, "需要")

        let grid = WeatherFactory.lifeIndexes(from: indices)
        XCTAssertEqual(grid.map(\.shortName), ["穿衣", "洗车"])
        XCTAssertEqual(grid[0].backgroundColor, "#E1F5FF")
        XCTAssertEqual(AnomalyIcon.life(grid[0]), "zs_dress")
        XCTAssertEqual(AnomalyIcon.life(grid[1]), "zs_carwash")
    }

    func testCityFullName() {
        XCTAssertEqual(WeatherCity(id: "1", name: "海淀", adm1: "北京市", adm2: "北京").fullName,
                       "北京市 海淀")
        XCTAssertEqual(WeatherCity(id: "2", name: "上海", adm1: "上海", adm2: "上海").fullName, "上海")
    }

    func testTabAudioTextUsesSelectedDate() {
        let text = TabAudioText.today(SolarDate(2026, 11, 30))
        XCTAssertTrue(text.contains("农历"))
        XCTAssertTrue(text.contains("宜"))
        XCTAssertTrue(text.contains("忌"))
    }

    // MARK: - 时历养生

    /// 首页卡片：13:00–15:00 必须走「未时 13点–15点」短区间，
    /// 且卡片短句与详情页宜忌分开（官方首页卡片与详情页文案不一致）。
    func testWellnessHomeCardUsesShortRangeAndCardTips() {
        var comps = DateComponents()
        comps.year = 2026; comps.month = 12; comps.day = 1; comps.hour = 14
        let date = Calendar.current.date(from: comps)!
        let shichen = ShichenNow.current(date)
        XCTAssertEqual(shichen.name, "未时")

        let period = WellnessData.period(for: shichen)
        XCTAssertEqual(period.homeRange, "13点–15点")
        XCTAssertEqual(period.range, "13:00-15:00")
        XCTAssertEqual(period.homeYi, ["宜轻量运动", "宜梳理思虑"])
        XCTAssertEqual(period.homeJi, ["忌午睡过长", "忌剧烈运动"])
        // 详情页仍用官方详情文案，不受首页卡片覆盖。
        XCTAssertEqual(period.yi, ["宜消化午餐", "宜梳理思虑"])
        XCTAssertEqual(period.ji, ["忌剧烈运动", "忌油腻辛辣"])
    }

    /// 子时跨日短区间格式：23:00–01:00 → 23点–01点。
    func testWellnessZiHourHomeRange() {
        let period = WellnessData.period(for: ShichenNow(name: "子时", action: "养胆", range: "23:00-01:00"))
        XCTAssertEqual(period.homeRange, "23点–01点")
    }
}
