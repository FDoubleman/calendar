import XCTest
@testable import WanNianLi

/// 原版 `hourfc[]` 解析（R60）：24h 卡的温度 / 天气 / 图标 / 风力 / AQI 直接来自原版接口。
final class EtouchHourlyTests: XCTestCase {
    private func item(_ time: String, temp: String, type: Int, desc: String,
                      wp: String = "1级", aqi: Int = 24, aqiName: String = "优") -> [String: Any] {
        ["time": time, "wthr": temp, "type": type, "type_desc": desc,
         "wp": wp, "aqi": aqi, "aqi_level_name": aqiName]
    }

    func testParseHourlyMapsOriginalFields() {
        let parsed = EtouchWeatherClient.parseHourly([
            item("202612011700", temp: "9", type: 2, desc: "多云"),
            item("202612011800", temp: "8", type: 2, desc: "多云"),
            item("202612012000", temp: "5", type: 34, desc: "阴", aqi: 51, aqiName: "良"),
            item("202612020200", temp: "0", type: 1, desc: "晴"),
            item("202612020900", temp: "3", type: 1, desc: "晴", wp: "2级"),
        ], sunriseHour: 7, sunsetHour: 16)

        XCTAssertEqual(parsed.map(\.hour), [17, 18, 20, 2, 9])
        XCTAssertEqual(parsed.map(\.temp), [9, 8, 5, 0, 3])
        XCTAssertEqual(parsed.map(\.text), ["多云", "多云", "阴", "晴", "晴"])
        XCTAssertEqual(parsed.map(\.windScale), ["1级", "1级", "1级", "1级", "2级"])
        XCTAssertEqual(parsed[2].aqi, 51)
        XCTAssertEqual(parsed[2].aqiCategory, "良")
        // 17:00 / 20:00 / 02:00 在日落 16:00 之后 → 夜；09:00 → 日。
        XCTAssertEqual(parsed[0].icon, "new_weather_mostlycloudy_n")
        XCTAssertEqual(parsed[2].icon, "new_weather_cloudy")
        XCTAssertEqual(parsed[3].icon, "new_weather_sunny_n")
        XCTAssertEqual(parsed[4].icon, "new_weather_sunny")
    }

    func testParseHourlySkipsBadRows() {
        let parsed = EtouchWeatherClient.parseHourly([
            item("202612011700", temp: "9", type: 2, desc: "多云"),
            ["time": "bad", "wthr": "9"],
            ["time": "202612011800", "wthr": "1000", "type": 2],
        ], sunriseHour: 7, sunsetHour: 17)
        XCTAssertEqual(parsed.count, 1)
        XCTAssertEqual(parsed[0].hour, 17)
    }

    func testNewWeatherIconMatchesD1Mapping() {
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(1, isDay: true), "new_weather_sunny")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(1, isDay: false), "new_weather_sunny_n")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(2, isDay: true), "new_weather_mostlycloudy")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(3, isDay: false), "new_weather_chancerain_n")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(5, isDay: true), "new_weather_storm")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(8, isDay: true), "new_weather_lightrain")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(15, isDay: false), "new_weather_rain")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(19, isDay: true), "new_weather_chancesnow")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(22, isDay: true), "new_weather_snow")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(27, isDay: false), "new_weather_fog_n")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(29, isDay: true), "new_weather_dust")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(34, isDay: true), "new_weather_cloudy")
        XCTAssertEqual(EtouchWeatherClient.newWeatherIcon(99, isDay: true), "new_weather_no")
    }

    func testAxisUsesHourlyMaxMin() {
        let parsed = EtouchWeatherClient.parseHourly([
            item("202612011700", temp: "9", type: 2, desc: "多云"),
            item("202612020500", temp: "-1", type: 1, desc: "晴"),
            item("202612020600", temp: "0", type: 2, desc: "多云"),
        ], sunriseHour: 7, sunsetHour: 16)
        XCTAssertEqual(parsed.map(\.temp).max(), 9)
        XCTAssertEqual(parsed.map(\.temp).min(), -1)
    }
}

/// 仓库合并：原版 `hourfc` 覆盖彩云/和风的逐小时字段，只保留后者的 `pop`（降水概率）。
final class EtouchHourlyMergeTests: XCTestCase {
    func testOriginalHourlyOverridesFallbackButKeepsPop() {
        let fallback = [
            WeatherHourly(hour: 17, temp: 7, text: "晴", icon: "100", pop: 55,
                          windScale: "1-3", aqi: 88, aqiCategory: "良"),
            WeatherHourly(hour: 18, temp: 5, text: "晴", icon: "100", pop: 80,
                          windScale: "1-3", aqi: 90, aqiCategory: "良"),
        ]
        var extras = EtouchWeatherClient.Extras()
        extras.hourly = [
            WeatherHourly(hour: 17, temp: 9, text: "多云", icon: "new_weather_mostlycloudy_n",
                          pop: 0, windScale: "1级", aqi: 24, aqiCategory: "优"),
            WeatherHourly(hour: 18, temp: 8, text: "多云", icon: "new_weather_mostlycloudy_n",
                          pop: 0, windScale: "1级", aqi: 30, aqiCategory: "优"),
        ]
        let merged = WeatherRepository.mergeOriginalHourly(extras: extras, fallback: fallback)
        XCTAssertEqual(merged.map(\.temp), [9, 8], "温度以原版 hourfc 为准")
        XCTAssertEqual(merged.map(\.text), ["多云", "多云"])
        XCTAssertEqual(merged.map(\.aqi), [24, 30])
        XCTAssertEqual(merged.map(\.pop), [55, 80], "pop 从彩云/和风按小时补齐")
        XCTAssertEqual(merged.map(\.icon), ["new_weather_mostlycloudy_n", "new_weather_mostlycloudy_n"])
    }

    func testOriginalHourlyEmptyFallsBack() {
        let fallback = [WeatherHourly(hour: 17, temp: 7, text: "晴", icon: "100", pop: 55,
                                      windScale: "1-3", aqi: 88, aqiCategory: "良")]
        let merged = WeatherRepository.mergeOriginalHourly(extras: nil, fallback: fallback)
        XCTAssertEqual(merged.count, 1)
        XCTAssertEqual(merged[0].temp, 7)
    }
}
