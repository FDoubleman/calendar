import Foundation

/// 彩云天气客户端（对应 Android `CaiyunClient`，Caiyun Weather API v2.6）。
///
/// 原版「中华万年历」的天气数据来自彩云；Android 工程据此接入彩云作为**实时 + 24h + 实时 AQI**
/// 的主数据源，和风只作兜底。iOS 本轮照搬同一实现：
///
/// - 只负责实时 + 24 小时 + 逐小时 AQI（24h 卡片与顶部 hero 所需）；
/// - 15 日 / 生活指数 / 预警仍由和风提供；
/// - 任何失败（含 429 限流）返回 nil，由 `WeatherRepository` 回退和风。
final class CaiyunClient {
    static let shared = CaiyunClient()
    static let defaultBaseURL = "https://api.caiyunapp.com"
    static let apiVersion = "v2.6"

    /// 与 Android `BuildConfig.CAIYUN_TOKEN` 缺省值一致。
    private let token = "g4F36JhY1mn9XyWS"

    /// 一次彩云调用拿到的三块数据；`hourly` 为空时调用方应回退和风。
    struct Result {
        let now: WeatherNow
        let hourly: [WeatherHourly]
        let air: WeatherAir?
        /// 彩云当日最高/最低；用于把「今天」的高低温对齐 24h 同源数据。
        let todayMax: Int?
        let todayMin: Int?
    }

    private let session: URLSession = {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 15
        config.timeoutIntervalForResource = 20
        return URLSession(configuration: config)
    }()

    private init() {}

    func load(cityId: String) async -> Result? {
        guard !token.isEmpty else { return nil }
        guard let coords = await WeatherClient.shared.coordinates(cityId: cityId) else { return nil }
        var components = URLComponents(string: "\(Self.defaultBaseURL)/\(Self.apiVersion)/\(token)/\(coords.lon),\(coords.lat)/weather")!
        components.queryItems = [
            URLQueryItem(name: "alert", value: "false"),
            URLQueryItem(name: "dailysteps", value: "1"),
            URLQueryItem(name: "hourlysteps", value: "24"),
            URLQueryItem(name: "lang", value: "zh_CN"),
            URLQueryItem(name: "unit", value: "metric"),
        ]
        guard let url = components.url else { return nil }

        guard let (data, response) = try? await session.data(from: url),
              let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              root["status"] as? String == "ok",
              let result = root["result"] as? [String: Any] else { return nil }

        guard let hourly = parseHourly(result["hourly"] as? [String: Any]),
              !hourly.isEmpty else { return nil }
        let realtime = result["realtime"] as? [String: Any]
        let first = hourly[0]
        let sky = realtime?["skycon"] as? String ?? "UNKNOWN"
        let instant = realtime?["apparent_temperature"] as? Double
        let temperature = realtime?["temperature"] as? Double
        let humidity = realtime?["humidity"] as? Double
        let pressure = realtime?["pressure"] as? Double
        let visibility = realtime?["visibility"] as? Double
        let wind = realtime?["wind"] as? [String: Any]
        let windSpeed = wind?["speed"] as? Double
        let windDirection = wind?["direction"] as? Double ?? 0

        let now = WeatherNow(
            temp: temperature.map { Int($0.rounded()) } ?? first.temp,
            feelsLike: instant.map { Int($0.rounded()) } ?? first.temp,
            text: Self.skyconText(sky),
            icon: Self.skyconCode(sky),
            windDir: Self.windDirection(windDirection),
            windScale: String(Self.windLevel(windSpeed)),
            humidity: humidity.map { Int(($0 * 100).rounded()) } ?? 0,
            visibility: visibility.map { Int($0.rounded()) } ?? 0,
            obsTime: Self.formatObsTime(
                serverTime: root["server_time"] as? TimeInterval,
                timezone: root["timezone"] as? String
            )
        )

        let air: WeatherAir? = (realtime?["air_quality"] as? [String: Any]).flatMap { aq in
            let aqi = ((aq["aqi"] as? [String: Any])?["chn"] as? Int) ?? -1
            guard aqi >= 0 else { return nil }
            let desc = (aq["description"] as? [String: Any])?["chn"] as? String
            return WeatherAir(
                aqi: aqi,
                category: (desc?.isEmpty == false) ? desc! : Self.aqiCategory(aqi),
                pm25: aq["pm25"] as? Int ?? -1,
                pm10: aq["pm10"] as? Int ?? -1,
                primary: ""
            )
        }

        let todayTemps = ((result["daily"] as? [String: Any])?["temperature"] as? [[String: Any]])?.first
        let todayMax = (todayTemps?["max"] as? Double).map { Int($0.rounded()) }
        let todayMin = (todayTemps?["min"] as? Double).map { Int($0.rounded()) }

        return Result(now: now, hourly: hourly, air: air, todayMax: todayMax, todayMin: todayMin)
    }

    // MARK: - 解析

    private func parseHourly(_ hourly: [String: Any]?) -> [WeatherHourly]? {
        guard let hourly else { return nil }
        let temps = hourly["temperature"] as? [[String: Any]] ?? []
        guard !temps.isEmpty else { return [] }
        let skycons = hourly["skycon"] as? [[String: Any]] ?? []
        let winds = hourly["wind"] as? [[String: Any]] ?? []
        let precs = hourly["precipitation"] as? [[String: Any]] ?? []
        let aqis = ((hourly["air_quality"] as? [String: Any])?["aqi"] as? [[String: Any]]) ?? []

        return temps.prefix(24).enumerated().compactMap { index, item in
            guard let dt = item["datetime"] as? String, dt.count >= 16 else { return nil }
            let hourPart = dt.dropFirst(11).prefix(2)
            guard let hour = Int(hourPart) else { return nil }
            let sky = skycons[safe: index]?["value"] as? String ?? "UNKNOWN"
            let wind = winds[safe: index]
            let speed = wind?["speed"] as? Double
            let aqi = (aqis[safe: index]?["value"] as? [String: Any])?["chn"] as? Int ?? -1
            let temp = (item["value"] as? Double).map { Int($0.rounded()) } ?? 0
            return WeatherHourly(
                hour: hour,
                temp: temp,
                text: Self.skyconText(sky),
                icon: Self.skyconCode(sky),
                pop: precs[safe: index]?["probability"] as? Int ?? 0,
                windScale: String(Self.windLevel(speed)),
                aqi: aqi,
                aqiCategory: aqi >= 0 ? Self.aqiCategory(aqi) : ""
            )
        }
    }

    // MARK: - 映射

    static func skyconText(_ sky: String) -> String {
        switch sky.uppercased() {
        case "CLEAR_DAY", "CLEAR_NIGHT": return "晴"
        case "PARTLY_CLOUDY_DAY", "PARTLY_CLOUDY_NIGHT": return "多云"
        case "CLOUDY": return "阴"
        case "LIGHT_HAZE", "MODERATE_HAZE", "HEAVY_HAZE": return "霾"
        case "LIGHT_RAIN": return "小雨"
        case "MODERATE_RAIN": return "中雨"
        case "HEAVY_RAIN": return "大雨"
        case "STORM_RAIN": return "暴雨"
        case "FOG": return "雾"
        case "LIGHT_SNOW": return "小雪"
        case "MODERATE_SNOW": return "中雪"
        case "HEAVY_SNOW": return "大雪"
        case "STORM_SNOW": return "暴雪"
        case "DUST": return "浮尘"
        case "SAND": return "扬沙"
        case "WIND": return "大风"
        default: return "未知"
        }
    }

    /// 映射到和风 icon code，复用现有原版天气图标表。
    static func skyconCode(_ sky: String) -> String {
        switch sky.uppercased() {
        case "CLEAR_DAY": return "100"
        case "CLEAR_NIGHT": return "150"
        case "PARTLY_CLOUDY_DAY": return "101"
        case "PARTLY_CLOUDY_NIGHT": return "151"
        case "CLOUDY": return "104"
        case "LIGHT_HAZE", "MODERATE_HAZE", "HEAVY_HAZE": return "502"
        case "LIGHT_RAIN": return "305"
        case "MODERATE_RAIN": return "306"
        case "HEAVY_RAIN": return "307"
        case "STORM_RAIN": return "310"
        case "FOG": return "501"
        case "LIGHT_SNOW": return "400"
        case "MODERATE_SNOW": return "401"
        case "HEAVY_SNOW": return "402"
        case "STORM_SNOW": return "403"
        case "DUST": return "503"
        case "SAND": return "504"
        default: return "999"
        }
    }

    private static func windDirection(_ degrees: Double) -> String {
        let dirs = ["北风", "东北风", "东风", "东南风", "南风", "西南风", "西风", "西北风"]
        let d = ((degrees.truncatingRemainder(dividingBy: 360)) + 360).truncatingRemainder(dividingBy: 360)
        let index = Int((d + 22.5) / 45) % 8
        return dirs[index]
    }

    /// 彩云 `wind.speed`(m/s) → 原版 `wp` 的「N级」。
    ///
    /// 原版 `wp` 不是标准蒲福风级：按北京/乌鲁木齐/大连/昌平 96 条逐小时样本拟合的阈值，
    /// 保证 24h 风力轴与原版同值。与 Android `CaiyunClient.windLevel` 完全一致。
    static func windLevel(_ speed: Double?) -> Int {
        guard let s = speed else { return 1 }
        if s < 6.0 { return 1 }
        if s < 11.5 { return 2 }
        if s < 19.5 { return 3 }
        if s < 28.5 { return 4 }
        if s < 32.7 { return 5 }
        return 6
    }

    static func aqiCategory(_ aqi: Int) -> String {
        if aqi <= 50 { return "优" }
        if aqi <= 100 { return "良" }
        if aqi <= 150 { return "轻度污染" }
        if aqi <= 200 { return "中度污染" }
        if aqi <= 300 { return "重度污染" }
        return "严重污染"
    }

    private static func formatObsTime(serverTime: TimeInterval?, timezone: String?) -> String {
        let tz = TimeZone(identifier: timezone ?? "Asia/Shanghai") ?? .current
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = tz
        let date = serverTime.map { Date(timeIntervalSince1970: $0) } ?? Date()
        let c = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: date)
        return String(format: "%04d-%02d-%02dT%02d:%02d",
                      c.year ?? 0, c.month ?? 1, c.day ?? 1, c.hour ?? 0, c.minute ?? 0)
    }
}

extension Array {
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}
