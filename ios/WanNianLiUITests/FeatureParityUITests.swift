import XCTest

/// iOS 功能补齐回归：设置 / 系统设置 / 提醒 / 搜索 / 择吉 / 天气下半屏。
///
/// 产物写入 `ios/screenshots/feature_*.png`，作为本轮「Android → iOS 功能复刻」的证据。
final class FeatureParityUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    override func tearDownWithError() throws {
        app = nil
    }

    private func launch(_ arguments: [String]) {
        app = XCUIApplication()
        app.launchArguments = arguments
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))
    }

    func testWeatherBottomSections() throws {
        launch(["-tab", "2"])
        XCTAssertTrue(app.staticTexts["24小时预报"].waitForExistence(timeout: 20))

        let forty = app.staticTexts["未来40日天气"]
        var tries = 0
        while !(forty.exists && forty.isHittable) && tries < 8 {
            scrollUp()
            tries += 1
        }
        XCTAssertTrue(forty.isHittable, "未来40日天气卡应滚动可见")
        saveShot("feature_weather_40d")

        let life = app.staticTexts["生活服务"]
        tries = 0
        while !(life.exists && life.isHittable) && tries < 8 {
            scrollUp()
            tries += 1
        }
        XCTAssertTrue(life.isHittable, "生活服务卡应滚动可见")
        saveShot("feature_weather_life")

        let sun = app.staticTexts["日出日落·月相"]
        tries = 0
        while !(sun.exists && sun.isHittable) && tries < 8 {
            scrollUp()
            tries += 1
        }
        XCTAssertTrue(sun.isHittable, "日出日落月相卡应滚动可见")
        saveShot("feature_weather_sunmoon")
    }

    func testSettingsPagesAndTheme() throws {
        launch(["-tab", "3", "-route", "settings"])
        let system = app.buttons["系统设置"]
        XCTAssertTrue(system.waitForExistence(timeout: 15))
        saveShot("feature_settings_root")

        system.tap()
        let skin = app.buttons["皮肤设置"]
        XCTAssertTrue(skin.waitForExistence(timeout: 10))
        saveShot("feature_settings_system")

        // 皮肤设置 → 深色（验证跟随系统/浅色/深色三态可切换）
        skin.tap()
        let dark = app.buttons["深色"]
        XCTAssertTrue(dark.waitForExistence(timeout: 5))
        dark.tap()
        XCTAssertTrue(app.buttons["皮肤设置"].waitForExistence(timeout: 5))
        saveShot("feature_settings_dark")
        // 恢复浅色，避免影响后续截图
        app.buttons["皮肤设置"].tap()
        let light = app.buttons["浅色"]
        XCTAssertTrue(light.waitForExistence(timeout: 5))
        light.tap()

        // 提醒设置 → 开关 + 测试提醒 + 权限状态
        let reminder = app.buttons["提醒设置"]
        XCTAssertTrue(reminder.waitForExistence(timeout: 5))
        reminder.tap()
        XCTAssertTrue(app.staticTexts["日程提醒"].waitForExistence(timeout: 8))
        saveShot("feature_reminder_settings")
    }

    func testReminderCenter() throws {
        launch(["-tab", "3", "-route", "reminders"])
        XCTAssertTrue(app.staticTexts["消息中心"].waitForExistence(timeout: 15))
        XCTAssertTrue(app.buttons["我的消息"].waitForExistence(timeout: 5))
        saveShot("feature_reminder_center")
    }

    func testSearchResults() throws {
        launch(["-tab", "3", "-route", "search"])
        let field = app.textFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 15))
        field.typeText("春节")
        XCTAssertTrue(app.staticTexts.matching(identifier: "春节").firstMatch.waitForExistence(timeout: 8))
        saveShot("feature_search_result")
    }

    func testChooseDayAndAddSchedule() throws {
        launch(["-tab", "0", "-route", "chooseDay"])
        let summary = app.staticTexts.matching(
            NSPredicate(format: "label CONTAINS %@", "近期宜嫁娶的日子共有")
        ).firstMatch
        XCTAssertTrue(summary.waitForExistence(timeout: 20))
        saveShot("feature_choose_day")

        let add = app.buttons["chooseDay.add"].firstMatch
        XCTAssertTrue(add.waitForExistence(timeout: 5))
        add.tap()
        XCTAssertTrue(app.staticTexts["新建"].waitForExistence(timeout: 8))
        saveShot("feature_choose_day_add")
    }

    func testWeatherCityDayDetailAndLifeSheet() throws {
        launch(["-tab", "2"])
        XCTAssertTrue(app.staticTexts["24小时预报"].waitForExistence(timeout: 20))

        // 城市切换：北京 → 上海 → 回北京
        app.buttons["weather.city"].tap()
        let field = app.textFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 8))
        field.tap()
        field.typeText("上海")
        let shanghai = app.buttons["weather.result.101020100"]
        XCTAssertTrue(shanghai.waitForExistence(timeout: 10))
        Thread.sleep(forTimeInterval: 2)
        shanghai.tap()
        Thread.sleep(forTimeInterval: 2)
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "上海")).firstMatch
            .waitForExistence(timeout: 20))
        saveShot("feature_weather_city_shanghai")

        // 多城市指示点（与 Android `weather_top_view` 一致）：点「北京」切回
        let beijingDot = app.buttons["weather.dot.101010100"]
        XCTAssertTrue(beijingDot.waitForExistence(timeout: 10))
        beijingDot.tap()
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "北京")).firstMatch
            .waitForExistence(timeout: 20))

        // 15 日单日详情
        let dailyHeader = app.staticTexts["15日预报"]
        var tries = 0
        while !(dailyHeader.exists && dailyHeader.isHittable) && tries < 8 {
            scrollUp()
            tries += 1
        }
        XCTAssertTrue(dailyHeader.isHittable)
        let dayButton = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH %@", "weather.day.")).firstMatch
        XCTAssertTrue(dayButton.waitForExistence(timeout: 10))
        dayButton.tap()
        XCTAssertTrue(app.staticTexts["白天"].waitForExistence(timeout: 8))
        XCTAssertTrue(app.staticTexts["晚上"].waitForExistence(timeout: 5))
        saveShot("feature_weather_day_detail")
        app.buttons["好的"].tap()

        // 生活服务单指数弹窗
        let life = app.staticTexts["生活服务"]
        tries = 0
        while !(life.exists && life.isHittable) && tries < 8 {
            scrollUp()
            tries += 1
        }
        // 生活服务 16 项来自原版 `all_life_indexes`（首项被当天限行替换），取第一项打开弹窗。
        let lifeItem = app.buttons.matching(
            NSPredicate(format: "identifier BEGINSWITH %@", "weather.life.")
        ).firstMatch
        XCTAssertTrue(lifeItem.waitForExistence(timeout: 5))
        lifeItem.tap()
        // 弹窗底部按钮：有 link 时是「查看更多」，否则「知道了」。
        let closeButton = app.buttons.matching(
            NSPredicate(format: "label == %@ OR label == %@", "知道了", "查看更多")
        ).firstMatch
        XCTAssertTrue(closeButton.waitForExistence(timeout: 8))
        saveShot("feature_weather_life_detail")
        closeButton.tap()

        // 语音播报：点击后底栏音频入口切到暂停态
        tries = 0
        while !(app.buttons["weather.speech"].exists && app.buttons["weather.speech"].isHittable) && tries < 10 {
            scrollDown()
            tries += 1
        }
        XCTAssertTrue(app.buttons["weather.speech"].isHittable)
        app.buttons["weather.speech"].tap()
        XCTAssertTrue(app.buttons["暂停听日历"].waitForExistence(timeout: 5))
        app.buttons["暂停听日历"].tap()
    }

    /// 点日期后摘要卡必须立即更新（回归：月网格曾因重复计算整月数据而卡 5s+）。
    func testCalendarTapUpdatesSummary() throws {
        launch(["-tab", "0"])
        let cell = app.buttons["calendar.cell.2026-11-26"].firstMatch
        XCTAssertTrue(cell.waitForExistence(timeout: 20))
        let lunar = app.staticTexts["calendar.summary.lunar"]
        XCTAssertTrue(lunar.waitForExistence(timeout: 5))
        cell.tap()
        let changed = XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "label == %@", "十月十八"),
            object: lunar
        )
        XCTAssertEqual(XCTWaiter().wait(for: [changed], timeout: 5), .completed)
    }

    func testFestivalListThreeTabs() throws {
        launch(["-tab", "0", "-route", "festivalList"])
        XCTAssertTrue(app.buttons["公众节日"].waitForExistence(timeout: 15))
        XCTAssertTrue(app.staticTexts["2026年"].waitForExistence(timeout: 5))
        saveShot("feature_festival_public")

        app.buttons["节气"].tap()
        XCTAssertTrue(app.staticTexts["立冬"].waitForExistence(timeout: 8))
        saveShot("feature_festival_terms")

        app.buttons["节假日"].tap()
        XCTAssertTrue(app.staticTexts["元旦"].waitForExistence(timeout: 8))
        XCTAssertTrue(app.staticTexts["共3天"].waitForExistence(timeout: 5))
        saveShot("feature_festival_holidays")
    }

    func testDateCalcThreeTabs() throws {
        launch(["-tab", "0", "-route", "dateCalc"])
        XCTAssertTrue(app.staticTexts["查询两个日期的间隔天数"].waitForExistence(timeout: 15))
        app.buttons["查询"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["间隔 0 天"].waitForExistence(timeout: 8))
        saveShot("feature_datecalc_interval")

        app.buttons["日期计算"].tap()
        XCTAssertTrue(app.staticTexts["某日期前后几天是什么日子"].waitForExistence(timeout: 8))
        let days = app.textFields.firstMatch
        XCTAssertTrue(days.waitForExistence(timeout: 5))
        days.tap()
        days.typeText("10")
        app.buttons["查询"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["10天后"].waitForExistence(timeout: 8))
        saveShot("feature_datecalc_add")

        app.buttons["阴阳转换"].tap()
        XCTAssertTrue(app.staticTexts["公历和农历相互转换"].waitForExistence(timeout: 8))
        app.buttons["查询"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "周")).firstMatch
            .waitForExistence(timeout: 8))
        saveShot("feature_datecalc_yinyang")
    }

    func testCalendarSelectionSharedWithAlmanac() throws {
        launch(["-tab", "0"])
        let cell = app.buttons["calendar.cell.2026-11-26"].firstMatch
        XCTAssertTrue(cell.waitForExistence(timeout: 20))
        cell.tap()
        app.buttons["tab.1"].tap()
        XCTAssertTrue(app.staticTexts["2026年11月26日"].waitForExistence(timeout: 10))
        saveShot("feature_calendar_shared_almanac")
    }

    // MARK: - Helpers

    private func scrollDown() {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.25))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.80))
        start.press(forDuration: 0.02, thenDragTo: end)
    }

    private func scrollUp() {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.80))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.25))
        start.press(forDuration: 0.02, thenDragTo: end)
    }

    private func saveShot(_ name: String) {
        let shot = app.screenshot()
        let url = URL(fileURLWithPath: "/Users/fmm/temp/rea_rili/ios/screenshots/\(name).png")
        do {
            try shot.pngRepresentation.write(to: url)
        } catch {
            XCTFail("截图写入失败: \(error)")
        }
    }
}
