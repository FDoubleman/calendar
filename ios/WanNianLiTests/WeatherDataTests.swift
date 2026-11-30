import XCTest
@testable import WanNianLi

/// 天气数据层（对应 Android `core:weather`）的单测：彩云映射、原版扩展数据解析、仓库降级链。
final class WeatherDataTests: XCTestCase {

    // MARK: - 彩云映射（CaiyunClient）

    func testSkyconMapping() {
        XCTAssertEqual(CaiyunClient.skyconText("CLEAR_DAY"), "晴")
        XCTAssertEqual(CaiyunClient.skyconText("PARTLY_CLOUDY_NIGHT"), "多云")
        XCTAssertEqual(CaiyunClient.skyconText("HEAVY_RAIN"), "大雨")
        XCTAssertEqual(CaiyunClient.skyconCode("CLEAR_NIGHT"), "150")
        XCTAssertEqual(CaiyunClient.skyconCode("STORM_RAIN"), "310")
        XCTAssertEqual(CaiyunClient.skyconCode("UNKNOWN"), "999")
    }

    /// 原版 `wp` 是粗分级（非蒲福），阈值取自 Android 96 条样本拟合。
    func testWindLevelThresholds() {
        XCTAssertEqual(CaiyunClient.windLevel(nil), 1)
        XCTAssertEqual(CaiyunClient.windLevel(0), 1)
        XCTAssertEqual(CaiyunClient.windLevel(5.9), 1)
        XCTAssertEqual(CaiyunClient.windLevel(6.0), 2)
        XCTAssertEqual(CaiyunClient.windLevel(11.4), 2)
        XCTAssertEqual(CaiyunClient.windLevel(11.5), 3)
        XCTAssertEqual(CaiyunClient.windLevel(19.5), 4)
        XCTAssertEqual(CaiyunClient.windLevel(28.5), 5)
        XCTAssertEqual(CaiyunClient.windLevel(32.7), 6)
    }

    func testAqiCategory() {
        XCTAssertEqual(CaiyunClient.aqiCategory(30), "优")
        XCTAssertEqual(CaiyunClient.aqiCategory(80), "良")
        XCTAssertEqual(CaiyunClient.aqiCategory(120), "轻度污染")
        XCTAssertEqual(CaiyunClient.aqiCategory(280), "重度污染")
        XCTAssertEqual(CaiyunClient.aqiCategory(400), "严重污染")
    }

    // MARK: - 原版扩展数据（EtouchWeatherClient）

    /// 「未来40天无降温、1天升温、2天降雨」→ 升温 1 / 降雨 2 / 其余 0。
    func testTrend40Parsing() {
        let trend = EtouchWeatherClient.parseTrend40("未来40天无降温、1天升温、2天降雨")
        XCTAssertNotNil(trend)
        XCTAssertEqual(trend?.upDays, 1)
        XCTAssertEqual(trend?.downDays, 0)
        XCTAssertEqual(trend?.rainDays, 2)
        XCTAssertEqual(trend?.snowDays, 0)

        let snow = EtouchWeatherClient.parseTrend40("未来40天2天降温、3天降雪")
        XCTAssertEqual(snow?.downDays, 2)
        XCTAssertEqual(snow?.snowDays, 3)

        XCTAssertNil(EtouchWeatherClient.parseTrend40(nil))
        XCTAssertNil(EtouchWeatherClient.parseTrend40(""))
    }

    /// 限行 `f_number`「5,0」→「5，0」，名称/短名按原版回退链。
    func testXianhaoToLifeIndex() {
        let item = XianhaoItem(
            date: SolarDate(2026, 11, 30), number: "5,0",
            title: "限行", newTitle: "限行尾号",
            clickURL: "https://example.com", iconURL: ""
        ).toLifeIndex()
        XCTAssertEqual(item.name, "限行")
        XCTAssertEqual(item.shortName, "限行尾号")
        XCTAssertEqual(item.displayValue, "5，0")
        XCTAssertEqual(AnomalyIcon.life(item), "ic_weather_xh_tip")

        let blank = XianhaoItem(date: nil, number: "1", title: "", newTitle: "",
                                clickURL: "", iconURL: "").toLifeIndex()
        XCTAssertEqual(blank.name, "限行")
        XCTAssertEqual(blank.shortName, "限行尾号")
        XCTAssertEqual(blank.displayValue, "1")
    }

    // MARK: - 生活指数回退

    /// 和风 indices 回退时保留顺序与配色（Android `fallbackLifeGrid`）。
    func testLifeIndexFallback() {
        let indices = [
            WeatherIndex(type: 1, name: "运动指数", category: "较适宜", text: "适合运动"),
            WeatherIndex(type: 3, name: "穿衣指数", category: "凉爽", text: "穿薄外套"),
        ]
        let grid = WeatherFactory.lifeIndexes(from: indices)
        XCTAssertEqual(grid.map(\.shortName), ["运动", "穿衣"])
        XCTAssertEqual(grid[0].backgroundColor, "#E1FFEA")
        XCTAssertEqual(grid[1].backgroundColor, "#E1F5FF")
        XCTAssertEqual(AnomalyIcon.life(grid[0]), "zs_sport")
    }

    // MARK: - 磁盘缓存

    /// 快照写入后能原样读回（字段级抽查）。
    func testWeatherStoreRoundTrip() {
        var day = WeatherDaily(
            date: SolarDate(2026, 12, 1), tempMax: 12, tempMin: -2,
            textDay: "晴", iconDay: "100", textNight: "多云", iconNight: "151",
            windDir: "北风", windScale: "3-4",
            sunrise: "07:10", sunset: "16:58", moonrise: "17:30", moonset: "07:20",
            moonPhase: "峨眉月", uvIndex: 3, humidity: 40
        )
        day.aqi = 66
        let snapshot = WeatherFull(
            city: WeatherCity(id: "101010100", name: "北京", adm1: "北京", adm2: "北京"),
            now: WeatherNow(temp: 5, feelsLike: 3, text: "晴", icon: "100",
                            windDir: "北风", windScale: "2", humidity: 40,
                            visibility: 20, obsTime: "2026-12-01T10:00"),
            hourly: [WeatherHourly(hour: 10, temp: 5, text: "晴", icon: "100",
                                   pop: 0, windScale: "2", aqi: 66, aqiCategory: "良")],
            daily: [day],
            indices: [WeatherIndex(type: 1, name: "运动指数", category: "适宜")],
            air: WeatherAir(aqi: 66, category: "良", pm25: 30, pm10: 60, primary: ""),
            warnings: [],
            daily30: [day],
            yesterday: day,
            lifeTips: [LifeIndexItem(name: "穿衣指数", shortName: "穿衣", value: "凉爽")],
            lifeIndexes: [LifeIndexItem(name: "限行", shortName: "限行尾号", value: "5，0")],
            trend40: FortyDayTrend(upDays: 1, downDays: 0, rainDays: 2, snowDays: 0),
            moreIndexUrl: "",
            updateTime: Date(timeIntervalSince1970: 1_800_000_000)
        )
        WeatherStore.shared.save(snapshot)
        defer { WeatherStore.shared.clear() }

        let loaded = WeatherStore.shared.load()
        XCTAssertNotNil(loaded)
        XCTAssertEqual(loaded?.city.id, "101010100")
        XCTAssertEqual(loaded?.now.temp, 5)
        XCTAssertEqual(loaded?.hourly.first?.aqi, 66)
        XCTAssertEqual(loaded?.daily.first?.aqi, 66)
        XCTAssertEqual(loaded?.lifeIndexes.first?.shortName, "限行尾号")
        XCTAssertEqual(loaded?.trend40?.rainDays, 2)
        XCTAssertEqual(loaded?.yesterday?.date, SolarDate(2026, 12, 1))
    }
}
