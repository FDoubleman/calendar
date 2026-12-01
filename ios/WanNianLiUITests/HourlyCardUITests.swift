import XCTest

/// 24h 预报卡（R56 像素复刻）回归：整卡构图 + 时间轴左右滑动 + 气泡跟随 + 空气/风力轴对齐。
///
/// 产物：`ios/screenshots/r56_weather_24h*.png`，供与原版真机截图逐像素比对。
final class HourlyCardUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    override func tearDownWithError() throws {
        app = nil
    }

    func testHourlyCardLayoutAndTimelineScroll() throws {
        app = XCUIApplication()
        app.launchArguments = ["-tab", "2", "-theme", "light"]
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))

        let title = app.staticTexts["24小时预报"]
        XCTAssertTrue(title.waitForExistence(timeout: 25))

        // 把 24h 卡滚到屏幕中部，整卡（含空气/风力/时间行）入画
        scrollPage(titleMinY: 330)
        saveShot("r56_weather_24h")

        // 时间轴：横向滚动容器可命中，滑动后气泡/时间文字跟随
        let scroller = app.scrollViews["weather.hourly.scroll"]
        XCTAssertTrue(scroller.waitForExistence(timeout: 5), "24h 时间轴应是可横向滚动的 scrollView")

        let bubbleBefore = scroller.value as? String
        scroller.swipeLeft()
        saveShot("r56_weather_24h_scrolled")
        let bubbleAfter = scroller.value as? String
        XCTAssertNotNil(bubbleBefore)
        XCTAssertNotEqual(bubbleBefore, bubbleAfter, "气泡内容应随时间轴滚动而变化")

        scroller.swipeLeft()
        saveShot("r56_weather_24h_scrolled2")

        // 一路滑到最右端：按气泡小时收敛，避免惯性差半列
        let targetEnd = bubbleHour(bubbleBefore).map { ($0 + 23) % 24 }
        for _ in 0..<10 {
            scroller.swipeLeft()
            Thread.sleep(forTimeInterval: 0.5)
            if let targetEnd, bubbleHour(scroller.value as? String) == targetEnd { break }
        }
        Thread.sleep(forTimeInterval: 0.8)
        saveShot("r56_weather_24h_end")

        // 滑到最右：气泡停在最后一列（首列 + 23 小时）
        let bubbleEnd = scroller.value as? String
        XCTAssertNotNil(bubbleEnd)
        if let first = bubbleBefore, let end = bubbleEnd,
           let firstHour = Int(first.prefix(while: { $0.isNumber })),
           let endHour = Int(end.prefix(while: { $0.isNumber })) {
            XCTAssertEqual(endHour, (firstHour + 23) % 24, "滑到最右端气泡应停在最后一列")
        }

        for _ in 0..<10 { scroller.swipeRight() }
        Thread.sleep(forTimeInterval: 1.2)
        saveShot("r56_weather_24h_back")

        // 滑回后气泡回到起始小时
        let bubbleBack = scroller.value as? String
        XCTAssertEqual(bubbleBack, bubbleBefore, "滑回起点后气泡应回到第一列")
    }

    private func bubbleHour(_ text: String?) -> Int? {
        guard let text else { return nil }
        return Int(text.prefix(while: { $0.isNumber }))
    }

    /// 缓慢拖动页面，让「24小时预报」标题落到指定 y（带尾部停顿，避免惯性滑过头）。
    private func scrollPage(titleMinY target: CGFloat) {
        let screenH = app.frame.height
        for _ in 0..<6 {
            let y = app.staticTexts["24小时预报"].frame.minY
            if abs(y - target) < 24 { return }
            let delta = (y - target) / screenH
            let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.03, dy: 0.86))
            let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.03, dy: 0.86 - delta))
            start.press(forDuration: 0.05, thenDragTo: end, withVelocity: .slow, thenHoldForDuration: 0.4)
        }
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
