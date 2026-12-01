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
        saveShot("feature_weather_24h")

        // 24h 卡：横向滑动后气泡/空气轴应跟随（不崩溃、仍在原位）。
        // 卡片时间轴是 UIKit UIScrollView（R56 像素复刻），按标识符定位。
        let hourlyScroll = app.scrollViews["weather.hourly.scroll"]
        if hourlyScroll.waitForExistence(timeout: 5) {
            hourlyScroll.swipeLeft()
            saveShot("feature_weather_24h_scrolled")
        }

        // 下方区块：SwiftUI 的 VStack 会一次性渲染，用 exists 断言渲染完整性，
        // 可点性交由交互用例覆盖（长页面滚动在模拟器上不稳定）。
        XCTAssertTrue(app.staticTexts["15日预报"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["未来40日天气"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["高级功能"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["生活服务"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["日出日落·月相"].waitForExistence(timeout: 10))

        for _ in 0..<6 { scrollUp() }
        saveShot("feature_weather_life")
        for _ in 0..<6 { scrollUp() }
        saveShot("feature_weather_sunmoon")
    }

    func testSettingsPagesAndTheme() throws {
        launch(["-theme", "light", "-tab", "3", "-route", "settings"])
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
        while !(life.exists && life.isHittable) && tries < 20 {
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

        // 语音播报：点击后按钮切到「停止语音播报」
        tries = 0
        while !(app.buttons["weather.speech"].exists && app.buttons["weather.speech"].isHittable) && tries < 20 {
            scrollDown()
            tries += 1
        }
        XCTAssertTrue(app.buttons["weather.speech"].isHittable)
        app.buttons["weather.speech"].tap()
        XCTAssertTrue(app.buttons["停止语音播报"].waitForExistence(timeout: 5))
        app.buttons["停止语音播报"].tap()
    }

    /// 点日期后摘要卡必须立即更新（回归：月网格曾因重复计算整月数据而卡 5s+）。
    func testCalendarTapUpdatesSummary() throws {
        // 用 `-select` 固定落在 11 月：日期跨月后「今天所在月」变化，
        // 靠 12 月页里的补位格取 11/26 会拿不到可点 frame。
        launch(["-tab", "0", "-select", "2026-11-20"])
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

    /// 日历摘要卡 R60：12/01 有节日 → 第二行显示「·艾滋病日」而非干支；
    /// 右上角广告位（原版真机截图里的「日程查询」其实是服务端广告）留空；
    /// 三小卡与摘要卡同处通栏白底（截图存档 `feature_calendar_top.png`）。
    func testCalendarSummaryFestivalLine() throws {
        launch(["-tab", "0", "-theme", "light", "-select", "2026-12-01"])
        let lunar = app.staticTexts["calendar.summary.lunar"]
        XCTAssertTrue(lunar.waitForExistence(timeout: 20))
        XCTAssertEqual(lunar.label, "十月廿三")

        // 节日行：与 Android `jieRi[]` 同口径（12/01 = 艾滋病日）。
        XCTAssertTrue(app.staticTexts["艾滋病日"].waitForExistence(timeout: 5))
        // 原版该位置是广告位，本工程不复刻广告 → 不再有「日程查询」胶囊。
        XCTAssertFalse(app.staticTexts["日程查询"].exists)
        // 三小卡仍在「实用工具」上方。
        XCTAssertTrue(app.staticTexts["查吉日"].exists)
        XCTAssertTrue(app.staticTexts["实用工具"].exists)
        saveShot("feature_calendar_top")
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

    /// 深色主题下从「宜 / 忌」点「入宅」进入择吉结果页：页面文字必须可读（截图存档），
    /// 并且自定义红顶栏不能吃掉系统边缘侧滑返回。
    func testChooseDayDarkThemeAndSwipeBack() throws {
        launch(["-theme", "dark", "-tab", "0", "-route", "auspicious"])
        let entry = app.buttons["入宅"].firstMatch
        XCTAssertTrue(entry.waitForExistence(timeout: 20))
        saveShot("feature_auspicious_dark")
        entry.tap()

        XCTAssertTrue(app.staticTexts["宜入宅"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts.matching(
            NSPredicate(format: "label CONTAINS %@", "近期宜入宅的日子共有")
        ).firstMatch.waitForExistence(timeout: 8))
        saveShot("feature_choose_day_dark")

        // 左边缘向右滑：应回到「宜 / 忌」页，且页面仍可交互。
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.005, dy: 0.5))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.5))
        start.press(forDuration: 0.08, thenDragTo: end)
        XCTAssertTrue(entry.waitForExistence(timeout: 5), "侧滑返回未生效")
        XCTAssertFalse(app.staticTexts["宜入宅"].exists)
        saveShot("feature_auspicious_after_swipe")
    }

    /// 根页侧滑不应卡死或误退 Tab。
    func testSwipeBackAtRootKeepsTab() throws {
        launch(["-theme", "light", "-tab", "0"])
        XCTAssertTrue(app.buttons["tab.0"].waitForExistence(timeout: 20))
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.005, dy: 0.5))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.5))
        start.press(forDuration: 0.08, thenDragTo: end)
        XCTAssertTrue(app.buttons["tab.1"].waitForExistence(timeout: 5))
        app.buttons["tab.1"].tap()
        XCTAssertTrue(app.buttons["almanac.title.黄历"].waitForExistence(timeout: 10))
    }

    /// 日历页「历史上的今天」卡：滚到卡片 → 截卡片 → 点「更多」进详情页。
    func testHistoryTodayCardAndMore() throws {
        launch(["-tab", "0", "-scroll", "history"])

        let card = app.buttons["calendar.history"]
        XCTAssertTrue(card.waitForExistence(timeout: 20), "历史上的今天卡未渲染")
        // 卡片在页面最末：首帧数据（节日卡）加载后会再长高，可能还没完全进入可点区域，
        // 再上滑几次把卡片完全带进视口。
        var attempts = 0
        while !card.isHittable && attempts < 3 {
            app.swipeUp()
            attempts += 1
        }
        XCTAssertTrue(card.isHittable, "历史上今天的今天卡应可点")
        saveShot("feature_calendar_history")

        // 整卡可点（原版 LitView 卡片点击 → 更多）；点卡片进详情页。
        card.tap()

        XCTAssertTrue(app.staticTexts["历史上的今天"].firstMatch.waitForExistence(timeout: 10))
        XCTAssertTrue(
            app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "共 ")).firstMatch
                .waitForExistence(timeout: 10),
            "详情页应显示当天词条总数"
        )
        // 12/01 全量第一条是 1135 年（按年份升序）。
        XCTAssertTrue(app.staticTexts["1135年"].waitForExistence(timeout: 10))
        saveShot("feature_calendar_history_detail")
    }

    // MARK: - Helpers

    private func scrollDown() {
        app.swipeDown()
    }

    private func scrollUp() {
        // 从页面左边距起手（卡片有 10pt 外边距）：24h 卡是横向 ScrollView，
        // 在卡片区域内起手容易被横向手势吃掉。
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.02, dy: 0.88))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.02, dy: 0.12))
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
