import XCTest

/// 15 日预报卡（R57 像素复刻）回归：横向滑动、点击任意一天弹出单日详情。
final class Weather15CardUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    override func tearDownWithError() throws {
        app = nil
    }

    func testDaily15ScrollAndDayDetail() throws {
        app = XCUIApplication()
        app.launchArguments = ["-tab", "2", "-theme", "light", "-focus15"]
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))

        let title = app.staticTexts["15日预报"]
        XCTAssertTrue(title.waitForExistence(timeout: 25))
        saveShot("r57_weather_15d")

        let scroller = app.scrollViews["weather.daily15.scroll"]
        XCTAssertTrue(scroller.waitForExistence(timeout: 5), "15 日卡应支持横向滑动")

        // 点击一列（首列此时可见）。Canvas 曲线覆盖在列表之上但关闭了命中测试，
        // 点击应透传给下方列按钮。
        let dayButton = app.buttons.matching(
            NSPredicate(format: "identifier BEGINSWITH %@", "weather.day.")
        ).firstMatch
        XCTAssertTrue(dayButton.waitForExistence(timeout: 5))
        dayButton.tap()

        XCTAssertTrue(app.staticTexts["白天"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["晚上"].waitForExistence(timeout: 5))
        saveShot("r57_weather_15d_detail")

        let done = app.buttons["好的"]
        XCTAssertTrue(done.waitForExistence(timeout: 5))
        done.tap()
        XCTAssertTrue(app.staticTexts["15日预报"].waitForExistence(timeout: 5))

        // 横向滑动后应显示后续日期，且今日渐变列移出屏幕。
        scroller.swipeLeft()
        saveShot("r57_weather_15d_scrolled")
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
