import XCTest

/// 日历页滚动手势回归。
///
/// 官方 `fragment_ecalendar2.xml` 里顶栏（红条）在 `VerticalPagerView` 之外，所以是固定的；
/// 其下「星期行 + 月历网格 + 日页内容」属于同一条纵向滚动流 —— 上滑时整块月历跟着滚出顶部
/// （docs/02 §2.4）。这里用真实手势验证三件事：
///
/// 1. 从月历网格上起手向上拖，月历能整块滚出顶部（不被横向翻月 Pager 吃掉）；
/// 2. 下滑能回到月历；
/// 3. 月历放进纵向 ScrollView 之后，横向翻月仍然可用。
final class CalendarScrollUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["-tab", "0"]
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))
    }

    override func tearDownWithError() throws {
        app = nil
    }

    func testMonthBlockScrollsWithPage() throws {
        // 「日」是星期行第一格；它随月历一起滚动，用来判断月历是否已滚出屏幕。
        let weekLabel = app.staticTexts["calendar.weekLabel.0"]
        XCTAssertTrue(weekLabel.waitForExistence(timeout: 20))
        XCTAssertTrue(weekLabel.isHittable, "初始状态星期行应在屏幕内")
        attach(name: "01-calendar-top")

        // 从月历网格中部起手向上拖 —— 这正是横向翻月 Pager 的区域。
        drag(from: CGVector(dx: 0.5, dy: 0.50), to: CGVector(dx: 0.5, dy: 0.06))
        XCTAssertTrue(waitUntil { !weekLabel.isHittable }, "上滑后月历应整块滚出顶部")
        attach(name: "02-calendar-collapsed")

        // 下滑回到顶部的月历。
        drag(from: CGVector(dx: 0.5, dy: 0.20), to: CGVector(dx: 0.5, dy: 0.80))
        XCTAssertTrue(waitUntil { weekLabel.isHittable }, "下滑后月历应回到屏幕内")
        attach(name: "03-calendar-restored")
    }

    func testMonthPagerStillPagesHorizontally() throws {
        let title = app.staticTexts
            .matching(NSPredicate(format: "label MATCHES %@", "^[0-9]{4}年[0-9]{2}月$"))
            .firstMatch
        XCTAssertTrue(title.waitForExistence(timeout: 20))
        let before = title.label

        // 在月历网格内横向拖动（月历区约在屏幕 30%~50% 高度）。
        drag(from: CGVector(dx: 0.85, dy: 0.35), to: CGVector(dx: 0.15, dy: 0.35))

        let changed = XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "label != %@", before),
            object: title
        )
        XCTAssertEqual(
            XCTWaiter().wait(for: [changed], timeout: 5),
            .completed,
            "横向翻月后顶栏标题应从「\(before)」变化"
        )
    }

    // MARK: - Helpers

    private func drag(from: CGVector, to: CGVector) {
        let window = app.windows.firstMatch
        window.coordinate(withNormalizedOffset: from)
            .press(forDuration: 0.05, thenDragTo: window.coordinate(withNormalizedOffset: to))
    }

    private func waitUntil(timeout: TimeInterval = 3, _ condition: () -> Bool) -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            if condition() { return true }
            RunLoop.current.run(until: Date().addingTimeInterval(0.05))
        }
        return condition()
    }

    private func attach(name: String) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
