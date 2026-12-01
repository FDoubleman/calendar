import XCTest

/// 日历页「节日节气」模块（官方 `CalendarFestiveHomeCard`）自动化截图 + 交互回归。
///
/// 产物：`ios/screenshots/feature_festive_home*.png`；
/// 基准：`compare/ios_festive_home_ref.png`（官方 iOS 版 2026-12-01 原生截图）。
final class FestivalHomeCardUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["-theme", "light", "-tab", "0", "-scroll", "festive"]
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))
    }

    override func tearDownWithError() throws { app = nil }

    func testFestiveHomeCardChrome() throws {
        // 头图：节气名、日期行、文案、倒计时、提醒胶囊
        XCTAssertTrue(app.staticTexts["人间大雪至，岁寒情更暖"].waitForExistence(timeout: 20),
                      "节日节气模块应渲染")
        XCTAssertTrue(app.descendants(matching: .any)["calendar.festiveCard"].exists)
        XCTAssertTrue(app.staticTexts["12月7日·农历十月廿九"].exists)
        XCTAssertTrue(app.staticTexts["人间大雪至，岁寒情更暖"].exists)
        XCTAssertTrue(app.staticTexts["6"].exists)
        XCTAssertTrue(app.staticTexts["天后"].firstMatch.exists)
        XCTAssertTrue(app.buttons["calendar.festive.play"].exists)
        XCTAssertTrue(app.buttons["calendar.festive.reminder"].exists)

        // 两条近期节日
        XCTAssertTrue(app.staticTexts["南京大屠杀死难者国家公祭日"].exists)
        XCTAssertTrue(app.staticTexts["澳门回归纪念日"].exists)
        XCTAssertTrue(app.staticTexts["12月13日·农历冬月初五"].exists)

        // 三个入口（NavigationLink → 按钮元素）
        XCTAssertTrue(app.buttons["calendar.festive.more"].exists)
        XCTAssertTrue(app.buttons["calendar.festive.chip.legal"].exists)
        XCTAssertTrue(app.buttons["calendar.festive.chip.solarTerm"].exists)
        XCTAssertTrue(app.buttons["calendar.festive.chip.public"].exists)

        // 播放键只触发朗读，不应误触头图跳转
        app.buttons["calendar.festive.play"].tap()
        XCTAssertTrue(app.staticTexts["人间大雪至，岁寒情更暖"].waitForExistence(timeout: 3))
        XCTAssertFalse(app.staticTexts["2026年12月07日"].exists)

        saveShot("feature_festive_home")
    }

    func testCategoryChipsOpenFestivalListOnRightTab() throws {
        let solarTermChip = app.buttons["calendar.festive.chip.solarTerm"]
        XCTAssertTrue(solarTermChip.waitForExistence(timeout: 20))
        solarTermChip.tap()

        // 二级页标题 + 三 Tab；「节气」Tab 应被选中（字号更大，这里用可点击性与内容校验）
        XCTAssertTrue(app.staticTexts["节日与节气"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.buttons["节气"].firstMatch.waitForExistence(timeout: 10))
        // 节气网格里通常有「大雪」条目（列表内第一个未来节气）
        XCTAssertTrue(app.staticTexts["大雪"].firstMatch.waitForExistence(timeout: 10))
        saveShot("feature_festive_terms_tab")

        // 自绘红顶栏用 BackButton（accessibilityLabel「返回」），系统 navigationBar 不存在。
        app.buttons["返回"].firstMatch.tap()
        XCTAssertTrue(app.buttons["calendar.festive.more"].waitForExistence(timeout: 10))
    }

    func testMoreLinkOpensPublicFestivalTab() throws {
        let more = app.buttons["calendar.festive.more"]
        XCTAssertTrue(more.waitForExistence(timeout: 20))
        more.tap()

        XCTAssertTrue(app.staticTexts["节日与节气"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.buttons["公众节日"].firstMatch.waitForExistence(timeout: 10))
        saveShot("feature_festive_more_link")
    }

    func testHeroOpensSolarTermDetail() throws {
        let hero = app.buttons["calendar.festive.hero"]
        XCTAssertTrue(hero.waitForExistence(timeout: 20))
        hero.tap()
        // 详情页导航标题 = 节气名；正文首行也是节气名
        XCTAssertTrue(app.staticTexts["大雪"].firstMatch.waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["2026年12月07日"].exists)
        saveShot("feature_festive_detail")
    }

    private func saveShot(_ name: String) {
        let shot = XCUIScreen.main.screenshot()
        let attachment = XCTAttachment(screenshot: shot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
        let url = URL(fileURLWithPath: "/Users/fmm/temp/rea_rili/ios/screenshots/\(name).png")
        try? shot.pngRepresentation.write(to: url)
    }
}
