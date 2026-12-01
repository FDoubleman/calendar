import XCTest
@testable import WanNianLi

/// 15 日卡资源映射与文案（R57）。
final class Weather15CardTests: XCTestCase {
    func testNewWeatherIconMapping() {
        XCTAssertEqual(Weather15Icon.name("100", night: false), "new_weather_sunny")
        XCTAssertEqual(Weather15Icon.name("150", night: false), "new_weather_sunny_n")
        XCTAssertEqual(Weather15Icon.name("101", night: false), "new_weather_mostlycloudy")
        XCTAssertEqual(Weather15Icon.name("104", night: false), "new_weather_cloudy")
        XCTAssertEqual(Weather15Icon.name("305", night: false), "new_weather_lightrain")
        XCTAssertEqual(Weather15Icon.name("306", night: false), "new_weather_rain")
        XCTAssertEqual(Weather15Icon.name("302", night: false), "new_weather_chancestorm")
        XCTAssertEqual(Weather15Icon.name("400", night: false), "new_weather_chancesnow")
        XCTAssertEqual(Weather15Icon.name("501", night: true), "new_weather_fog_n")
        XCTAssertEqual(Weather15Icon.name("bad", night: false), "new_weather_no")
    }

    func testHistoricalTextFallback() {
        XCTAssertEqual(Weather15Icon.text("100"), "晴")
        XCTAssertEqual(Weather15Icon.text("101"), "多云")
        XCTAssertEqual(Weather15Icon.text("104"), "阴")
        XCTAssertEqual(Weather15Icon.text("305"), "小雨")
        XCTAssertEqual(Weather15Icon.text("400"), "小雪")
        XCTAssertEqual(Weather15Icon.text("501"), "雾")
        XCTAssertEqual(Weather15Icon.text("bad"), "--")
    }

    func testWindLevelUsesLowerBound() {
        XCTAssertEqual(weatherWindLevelText("1-3"), "1级")
        XCTAssertEqual(weatherWindLevelText("2~4"), "2级")
        XCTAssertEqual(weatherWindLevelText("2"), "2级")
        XCTAssertEqual(weatherWindLevelText(""), "--")
    }

    func testMetricsMatchOriginalCard() {
        XCTAssertEqual(Weather15Metrics.columnsPerPage, 6)
        XCTAssertEqual(Weather15Metrics.headerHeight + Weather15Metrics.columnHeight, 461.5, accuracy: 0.01)
        XCTAssertGreaterThan(Weather15Metrics.chartMinY, Weather15Metrics.chartMaxY)
    }
}
