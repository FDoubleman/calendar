import XCTest
@testable import WanNianLi

/// 24h 卡片数据整理（原版 `WeatherHourView.setHourItems` + `Today24HourView` 规则）。
final class HourlyCardTests: XCTestCase {
    private func hour(_ h: Int, temp: Int, text: String = "晴", icon: String = "100",
                      wind: String = "2", aqi: Int = 30, aqiName: String = "优") -> WeatherHourly {
        WeatherHourly(hour: h, temp: temp, text: text, icon: icon, pop: 0,
                      windScale: wind, aqi: aqi, aqiCategory: aqiName)
    }

    private func snapshot(_ hours: [WeatherHourly], air: WeatherAir? = nil,
                          obsTime: String = "2026-12-01T13:00") -> WeatherFull {
        let day = WeatherDaily(
            date: SolarDate(2026, 12, 1),
            tempMax: 10, tempMin: -1, textDay: "多云", iconDay: "101",
            textNight: "阴", iconNight: "104", windDir: "北风", windScale: "1-3",
            sunrise: "07:12", sunset: "16:52", moonrise: "18:00", moonset: "07:00",
            moonPhase: "下弦月", uvIndex: 3, humidity: 40
        )
        let now = WeatherNow(temp: 9, feelsLike: 8, text: "多云", icon: "101",
                             windDir: "北风", windScale: "2", humidity: 40,
                             visibility: 10, obsTime: obsTime)
        return WeatherFull(city: .beijing, now: now, hourly: hours, daily: [day],
                           indices: [], air: air, warnings: [], daily30: [])
    }

    func testTempMappingUsesWindowHighLow() {
        let items = HourlyModel.build(snapshot: snapshot([
            hour(13, temp: 9), hour(14, temp: 10), hour(15, temp: 3), hour(16, temp: -1),
        ]))
        XCTAssertEqual(items.count, 4)
        XCTAssertEqual(items[1].y, HourlyMetrics.tempTop, accuracy: 0.001, "最高温应在曲线顶")
        XCTAssertEqual(items[3].y, HourlyMetrics.tempBottom, accuracy: 0.001, "最低温应在曲线底")
        XCTAssertTrue(items[0].y > HourlyMetrics.tempTop && items[0].y < HourlyMetrics.tempBottom)
    }

    func testWindDedupeAndRuns() {
        let items = HourlyModel.build(snapshot: snapshot([
            hour(13, temp: 9, wind: "2"), hour(14, temp: 9, wind: "2"),
            hour(15, temp: 9, wind: "2"), hour(16, temp: 9, wind: "3"),
            hour(17, temp: 9, wind: "3"),
        ]))
        XCTAssertEqual(items.map(\.wind), ["2级", "", "", "3级", ""])
        let runs = HourlyModel.windRuns(items)
        XCTAssertEqual(runs.map(\.start), [0, 3])
        XCTAssertEqual(runs.map(\.end), [3, 5])
        XCTAssertEqual(runs.map(\.text), ["2级", "3级"])
    }

    func testWindScaleTakesLowerBound() {
        XCTAssertEqual(HourlyModel.windText("1-3"), "1级")
        XCTAssertEqual(HourlyModel.windText("3~4"), "3级")
        XCTAssertEqual(HourlyModel.windText(""), "")
    }

    /// 时间轴首列固定为当前小时：和风 24h 从下一个整点起，需补当前小时（R59）。
    func testHourlyAxisStartsAtCurrentHour() {
        let qweather = snapshot((0..<24).map { hour(($0 + 17) % 24, temp: 10 + $0 % 3) },
                                obsTime: "2026-12-01T16:52+08:00")
        let anchored = HourlyModel.build(snapshot: qweather)
        XCTAssertEqual(anchored.count, 24, "补一列后仍应保持 24 列")
        XCTAssertEqual(anchored.first?.hour, 16, "首列应回到当前小时 16:00")
        XCTAssertEqual(anchored.first?.temp, 9, "当前小时用实时温度")
        XCTAssertEqual(anchored[1].hour, 17)
        XCTAssertEqual(anchored.last?.hour, 15, "末尾多出的一列被丢弃")

        // 彩云本身已从当前小时开始：不重复补列。
        let caiyun = snapshot((0..<24).map { hour(($0 + 16) % 24, temp: 10) },
                              obsTime: "2026-12-01T16:12")
        let plain = HourlyModel.build(snapshot: caiyun)
        XCTAssertEqual(plain.count, 24)
        XCTAssertEqual(plain.first?.hour, 16)
        XCTAssertEqual(plain.last?.hour, 15)

        // 缺 obsTime 时保持原样（无法判断当前小时）。
        let noTime = snapshot((0..<24).map { hour(($0 + 17) % 24, temp: 10) }, obsTime: "")
        XCTAssertEqual(HourlyModel.build(snapshot: noTime).first?.hour, 17)
    }

    /// 原版 `hourfc` 自带当前小时起点：不得补列/裁剪（R60）。
    func testOriginalHourlyIsNotPrepended() {
        let original = snapshot((0..<24).map {
            WeatherHourly(hour: ($0 + 17) % 24, temp: 9 - $0 % 3, text: "多云",
                          icon: "new_weather_mostlycloudy_n", pop: 0,
                          windScale: "1级", aqi: 30, aqiCategory: "优")
        }, obsTime: "2026-12-01T16:48")
        let items = HourlyModel.build(snapshot: original)
        XCTAssertEqual(items.count, 24)
        XCTAssertEqual(items.first?.hour, 17, "原版 hourfc 从当前小时开始，不再补 16:00")
        XCTAssertEqual(items.last?.hour, 16)
        XCTAssertEqual(items.first?.iconName, "new_weather_mostlycloudy_n")
    }

    /// 原版只按 `wp` 相邻相等去重，天气类型 / 昼夜变化不应另起一段（R59）。
    func testWindDedupeIgnoresIconAndNight() {
        let items = HourlyModel.build(snapshot: snapshot([
            hour(13, temp: 9, text: "晴", icon: "100", wind: "1"),
            hour(14, temp: 9, text: "多云", icon: "104", wind: "1"),
            hour(15, temp: 9, text: "阴", icon: "104", wind: "1"),
            hour(16, temp: 9, text: "小雨", icon: "305", wind: "1"),
            hour(17, temp: 9, text: "小雨", icon: "305", wind: "2"),
        ]))
        XCTAssertEqual(items.map(\.wind), ["1级", "", "", "", "2级"],
                       "风力相同即合并，与图标 / 昼夜无关")
        XCTAssertEqual(HourlyModel.windRuns(items).map(\.start), [0, 4])
        XCTAssertEqual(HourlyModel.windRuns(items).map(\.end), [4, 5])
    }

    /// 原版 `listItems` 末尾复制一列：曲线 / 面积要画到第 n 列（R59 缺角修复）。
    func testChartGeometryAppendsTerminalColumn() {
        let items = HourlyModel.build(snapshot: snapshot([
            hour(13, temp: 9), hour(14, temp: 7), hour(15, temp: 5),
        ]))
        let points = HourlyModel.chartPoints(items)
        XCTAssertEqual(points.count, items.count + 1)
        XCTAssertEqual(points.last?.x, CGFloat(items.count) * HourlyMetrics.colW)
        XCTAssertEqual(points.last?.y, items.last?.y)
    }

    /// 原版 `getScrollBarX()` 的行程：0 … (n-1)·列宽，末端落在最后一列。
    func testScrollBarTravelStopsAtLastColumn() {
        let count = 24
        XCTAssertEqual(HourlyModel.scrollBarX(progress: 0, count: count), 0, accuracy: 0.001)
        XCTAssertEqual(HourlyModel.scrollBarX(progress: 1, count: count),
                       CGFloat(count - 1) * HourlyMetrics.colW, accuracy: 0.001)
        XCTAssertEqual(HourlyModel.scrollBarX(progress: 0.75, count: count),
                       CGFloat(count - 1) * HourlyMetrics.colW * 0.75, accuracy: 0.001)
        XCTAssertEqual(HourlyModel.itemIndex(scrollBarX: 0, count: count), 0)
        XCTAssertEqual(HourlyModel.itemIndex(
            scrollBarX: CGFloat(count - 1) * HourlyMetrics.colW, count: count), count - 1)
        XCTAssertEqual(HourlyModel.itemIndex(
            scrollBarX: 1.5 * HourlyMetrics.colW, count: count), 1)
        XCTAssertEqual(HourlyModel.itemIndex(scrollBarX: 0, count: 1), 0)
    }

    func testIconRunsMergeSameIcon() {
        let items = HourlyModel.build(snapshot: snapshot([
            hour(13, temp: 9, icon: "101"), hour(14, temp: 9, icon: "101"),
            hour(15, temp: 8, icon: "104"), hour(16, temp: 7, icon: "305"),
        ]))
        let runs = HourlyModel.iconRuns(items)
        XCTAssertEqual(runs.map(\.start), [0, 2, 3])
        XCTAssertEqual(runs.map(\.end), [2, 3, 4])
    }

    func testAqiFallsBackToCityAir() {
        let air = WeatherAir(aqi: 76, category: "良", pm25: 50, pm10: 80, primary: "PM2.5")
        let items = HourlyModel.build(snapshot: snapshot([
            hour(13, temp: 9, aqi: -1, aqiName: ""),
        ], air: air))
        XCTAssertEqual(items[0].aqi, 76)
        XCTAssertEqual(items[0].aqiName, "良")
    }
}
