import XCTest

/// 黄历 Tab 双页（黄历 | 好运）自动化截图。
///
/// 产物写入 `ios/screenshots/almanac_v2_*.png`，用于与官方真机截图
/// （`compare/real_almanac_20261128*.png`、`compare/real_fortune_20261128.png`）并排比对。
///
/// 注意：SwiftUI 会把屏幕外元素也暴露进无障碍树，`exists == true` 不代表可见；
/// 滚动用坐标拖拽、可见性断言用 `isHittable`。
final class AlmanacShotsUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["-theme", "light", "-tab", "1"]
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))
    }

    override func tearDownWithError() throws {
        app = nil
    }

    func testCaptureAlmanacAndFortunePages() throws {
        // 黄历页首屏
        let listen = app.staticTexts["今日宜忌，点击收听"]
        XCTAssertTrue(listen.waitForExistence(timeout: 20), "收听条应渲染")
        XCTAssertTrue(listen.isHittable)
        saveShot("almanac_v2_top")

        // 滚到大卡底部：时辰宜忌 + 查看白话文
        let baihua = app.staticTexts["查看白话文"]
        var tries = 0
        while !(baihua.exists && baihua.isHittable) && tries < 12 {
            scrollUp()
            tries += 1
        }
        XCTAssertTrue(baihua.isHittable, "白话文入口应滚动可见")
        saveShot("almanac_v2_bottom")

        // 展开「点击查看更多」→ 每日黄历指南
        let more = app.staticTexts["点击查看更多"]
        if more.exists && more.isHittable {
            more.tap()
            let guide = app.staticTexts["每日黄历指南"]
            XCTAssertTrue(guide.waitForExistence(timeout: 5), "展开后应显示每日黄历指南")
            scrollUp()
            saveShot("almanac_v2_expand")
        }

        // 切到好运页（identifier 定位双标题按钮）
        let haoyun = app.descendants(matching: .any)["almanac.title.好运"].firstMatch
        XCTAssertTrue(haoyun.waitForExistence(timeout: 5))
        haoyun.tap()
        let mood = app.staticTexts["心情指数"]
        XCTAssertTrue(mood.waitForExistence(timeout: 10), "好运页心情指数卡应渲染")
        var t = 0
        while !mood.isHittable && t < 5 { scrollDown(); t += 1 }
        XCTAssertTrue(app.staticTexts["综合分数"].waitForExistence(timeout: 5))
        saveShot("almanac_v2_fortune")

        // 好运页下半部分：快速咨询
        let consult = app.staticTexts["快速咨询"]
        t = 0
        while !(consult.exists && consult.isHittable) && t < 6 {
            scrollUp()
            t += 1
        }
        XCTAssertTrue(consult.isHittable, "快速咨询卡应滚动可见")
        saveShot("almanac_v2_fortune_bottom")
    }

    /// 坐标拖拽滚动（比 swipeUp 更可靠：明确起点终点，不会被 Pager 吃掉）。
    private func scrollUp() {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.75))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.25))
        start.press(forDuration: 0, thenDragTo: end)
    }

    private func scrollDown() {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.25))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.75))
        start.press(forDuration: 0, thenDragTo: end)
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
