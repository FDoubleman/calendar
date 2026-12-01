import XCTest

/// 日出日落·月相卡（R58 像素复刻）回归：整卡截图 + 弧线进度/文案可访问性。
final class WeatherSunMoonUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    override func tearDownWithError() throws {
        app = nil
    }

    func testSunMoonCardRenders() throws {
        app = XCUIApplication()
        // 14:41 固定在 12/01 的日照区间内（日出 07:16 / 日落 16:50），保证进度点位置可复现。
        app.launchArguments = ["-tab", "2", "-theme", "light", "-focusSunMoon", "-sunMoonAt", "14:41"]
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))

        let title = app.staticTexts["日出日落·月相"]
        XCTAssertTrue(title.waitForExistence(timeout: 25))
        saveShot("r58_weather_sunmoon")

        // 六个单元（日出/日落/昼长/月出/月落/月相）
        for id in ["sunrise", "sunset", "daylength", "moonrise", "moonset", "phase"] {
            let cell = app.descendants(matching: .any)["weather.sunmoon.\(id)"]
            XCTAssertTrue(cell.waitForExistence(timeout: 5), "缺少 \(id) 单元格")
        }

        // 日弧进度必须与页面显示的日出/日落时间自洽（城市/数据可变，故不写死百分比）。
        let sunArc = app.descendants(matching: .any)["weather.sunmoon.arc.sun"]
        XCTAssertTrue(sunArc.waitForExistence(timeout: 5))
        let sunriseCell = app.descendants(matching: .any)["weather.sunmoon.sunrise"]
        let sunsetCell = app.descendants(matching: .any)["weather.sunmoon.sunset"]
        XCTAssertTrue(sunriseCell.waitForExistence(timeout: 5))
        XCTAssertTrue(sunsetCell.waitForExistence(timeout: 5))
        if let rise = Self.minutes(of: sunriseCell.label),
           let set = Self.minutes(of: sunsetCell.label),
           let value = sunArc.value as? String {
            let now = 14 * 60 + 41
            let expected = min(1, max(0, Double(now - rise) / Double(set - rise)))
            XCTAssertEqual(value, "\(Int((expected * 100).rounded()))%",
                           "日弧进度应与日出/日落时间自洽（\(rise)…\(set) @14:41），实际 \(value)")
        } else {
            XCTFail("无法解析日出/日落时间：'\(sunriseCell.label)' / '\(sunsetCell.label)'")
        }

        // 月弧：月落已过时整段填满（100%），否则为区间内进度；两者都必须是合法百分比。
        let moonArc = app.descendants(matching: .any)["weather.sunmoon.arc.moon"]
        XCTAssertTrue(moonArc.waitForExistence(timeout: 5))
        if let value = moonArc.value as? String {
            XCTAssertTrue(value.hasSuffix("%"), "月弧进度格式异常：\(value)")
        }
    }

    /// 从「日出 06:34」这类无障碍文案里取出 HH:mm 的分钟数。
    private static func minutes(of label: String) -> Int? {
        let pattern = #"(\d{1,2}):(\d{2})"#
        guard let regex = try? NSRegularExpression(pattern: pattern),
              let match = regex.firstMatch(in: label, range: NSRange(label.startIndex..., in: label)),
              let hRange = Range(match.range(at: 1), in: label),
              let mRange = Range(match.range(at: 2), in: label),
              let hour = Int(label[hRange]), let minute = Int(label[mRange]) else { return nil }
        return hour * 60 + minute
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
