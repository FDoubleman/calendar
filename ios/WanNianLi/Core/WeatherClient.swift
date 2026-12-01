import Foundation

// MARK: - 模型

struct WeatherHourly: Identifiable, Hashable {
    let id = UUID()
    let hour: Int
    let temp: Int
    let text: String
    let icon: String
    let pop: Int
    /// 风力文本，如「1-3」，用于 24h 风力条。
    let windScale: String
    /// 逐小时 AQI（原版 `x0.aqi`）；-1 表示该小时无数据。
    var aqi: Int = -1
    var aqiCategory: String = ""

    /// 「1-3」→ 3
    var windLevel: Int {
        windScale.split(whereSeparator: { $0 == "-" || $0 == "~" })
            .compactMap { Int($0.trimmingCharacters(in: .whitespaces)) }
            .max() ?? 1
    }
}

struct WeatherDaily: Identifiable, Hashable {
    let id = UUID()
    let date: SolarDate
    var tempMax: Int
    var tempMin: Int
    let textDay: String
    let iconDay: String
    let textNight: String
    let iconNight: String
    let windDir: String
    let windScale: String
    /// 日出/日落：优先用原版 `forecast15[]`（与 Android `WeatherSunMoonView.showSunInfo` 同源），
    /// 缺失时才保留和风值。
    var sunrise: String
    var sunset: String
    /// 月升/月落/月相：和风免费档常缺 `moonrise`，由原版 `moon_phases[]` 覆盖（见 `WeatherRepository.withAstro`）。
    var moonrise: String
    var moonset: String
    var moonPhase: String
    let uvIndex: Int
    let humidity: Int
    /// 降水量（mm），生活提示/异常统计用。
    var precip: Double = 0
    var windDirNight: String = ""
    var windScaleNight: String = ""
    /// 当天 AQI（和风 `air/5d` 补前 5 天；-1 表示无数据，徽标隐藏）。
    var aqi: Int = -1
    /// 月升/月落相对「今天」的偏移（原版 `rise_time_flag` / `fall_time_flag`：-1 昨天 / 0 今天 / 1 明天）。
    var moonriseFlag: Int = 0
    var moonsetFlag: Int = 0

    var aqiLevel: Int {
        guard aqi >= 0 else { return -1 }
        switch aqi {
        case ...50: return 0
        case ...100: return 1
        case ...150: return 2
        case ...200: return 3
        case ...300: return 4
        default: return 5
        }
    }

    /// 原版徽标短名称：优/良/轻度/中度/重度/严重。
    var aqiLabel: String {
        let labels = ["优", "良", "轻度", "中度", "重度", "严重"]
        guard aqiLevel >= 0, aqiLevel < labels.count else { return "" }
        return labels[aqiLevel]
    }
}

struct WeatherIndex: Identifiable, Hashable {
    let id = UUID()
    let type: Int
    let name: String
    let category: String
    var text: String = ""
    var level: String = ""
}

struct WeatherAir: Hashable {
    let aqi: Int
    let category: String
    let pm25: Int
    let pm10: Int
    let primary: String
    var level: Int {
        switch aqi {
        case ..<51: return 0
        case ..<101: return 1
        case ..<151: return 2
        case ..<201: return 3
        case ..<301: return 4
        default: return 5
        }
    }

    /// 原版 `d1.i()` 的短等级：优/良/轻度/中度/重度/严重。
    var shortLabel: String {
        let labels = ["优", "良", "轻度", "中度", "重度", "严重"]
        return labels[min(max(level, 0), labels.count - 1)]
    }
}

struct WeatherWarning: Identifiable, Hashable {
    let id = UUID()
    let title: String
    let text: String
    var typeName: String = ""
    var level: String = ""
    var severity: String = ""
}

struct WeatherFull {
    let city: WeatherCity
    let now: WeatherNow
    let hourly: [WeatherHourly]
    let daily: [WeatherDaily]
    let indices: [WeatherIndex]
    let air: WeatherAir?
    let warnings: [WeatherWarning]
    /// 未来 30 日（趋势卡）。
    let daily30: [WeatherDaily]
    /// 昨天实况（15 日卡首列「昨天」；原版 forecast15 首条是昨天）。
    var yesterday: WeatherDaily?
    /// 穿衣 / 雨具两条生活提示。
    var lifeTips: [LifeIndexItem] = []
    /// 生活服务 16 项。
    var lifeIndexes: [LifeIndexItem] = []
    /// 未来 40 日趋势摘要（用 30 日预报推导）。
    var trend40: FortyDayTrend?
    var moreIndexUrl: String = ""
    var updateTime: Date = Date()

    /// 今天的逐日预报（按本地日期匹配；原版 `a1.g()` 的等价实现）。
    var todayDaily: WeatherDaily? {
        let today = SolarDate.today
        return daily.first { $0.date == today }
    }

    /// 快照是否属于「今天」。跨零点后旧的一天数据即使还没超过 TTL 也不能当今天用。
    var isForToday: Bool { todayDaily != nil }

    /// 10 分钟 TTL + 同一自然日，二者都满足才算可直接复用。
    func isFresh(ttl: TimeInterval = WeatherRepository.defaultTTL, now: Date = Date()) -> Bool {
        isForToday && now.timeIntervalSince(updateTime) < ttl
    }
}

enum WeatherIconMap {
    static func emoji(_ code: String, night: Bool = false) -> String {
        guard let c = Int(code) else { return "🌡️" }
        switch c {
        case 100, 150: return (night || c >= 150) ? "🌙" : "☀️"
        case 101, 102, 151, 152: return "🌤️"
        case 103, 153: return "⛅"
        case 104: return "☁️"
        case 300...399: return [304, 302, 303].contains(c) ? "⛈️" : "🌧️"
        case 400...499: return "❄️"
        case 500...515: return "🌫️"
        default: return "🌡️"
        }
    }

    static func isNight(_ code: String) -> Bool {
        guard let c = Int(code) else { return false }
        return (150...153).contains(c)
    }
}

// MARK: - 客户端

/// 和风天气客户端（与 Android 版同接口、同 key 机制）。
final class WeatherClient {
    static let shared = WeatherClient()

    /// 与 Android 版一致的公共 API Host；新账号换成专属 Host 即可。
    private let baseURL = "https://devapi.qweather.com"
    private let geoURL = "https://geoapi.qweather.com"
    private let key = "5988e16bce934153b7692af4070391cc"

    /// `coordinates` 会被多条异步链并发调用（天气页 + 日历天气卡同时冷启动），
    /// 字典必须串行访问；同一城市的并发查询合并成一次请求。
    private var coordCache: [String: (lat: Double, lon: Double)] = [:]
    private let coordLock = NSLock()
    private var coordInFlight: [String: Task<(lat: Double, lon: Double)?, Never>] = [:]

    private let session: URLSession = {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 15
        return URLSession(configuration: config)
    }()

    struct ApiError: LocalizedError {
        let code: String
        var errorDescription: String? {
            switch code {
            case "401": return "天气服务认证失败（key 与 Host 不匹配）"
            case "402": return "天气接口调用次数已用完"
            case "403": return "当前套餐不支持该数据"
            case "404": return "该城市暂无天气数据"
            case "429": return "请求过于频繁"
            default: return "天气加载失败（\(code)）"
            }
        }
    }

    private func get(_ path: String, _ query: [String: String], base: String? = nil) async throws -> [String: Any] {
        var components = URLComponents(string: (base ?? baseURL) + path)!
        components.queryItems = query.map { URLQueryItem(name: $0.key, value: $0.value) } + [URLQueryItem(name: "key", value: key)]
        let (data, _) = try await session.data(from: components.url!)
        guard let json = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw ApiError(code: "parse")
        }
        let code = json["code"] as? String ?? "?"
        if code != "200" && code != "204" { throw ApiError(code: code) }
        return json
    }

    /// 和风原始数据（实时 + 24h + 15d + 30d + 指数 + 空气 + 预警 + 昨天 + 5 日 AQI）。
    /// 只作为彩云失败时的兜底与"没有彩云对应能力"的区块来源。
    func load(city: WeatherCity) async throws -> WeatherFull {
        let historyDate: String = {
            let d = SolarDate.today.plusDays(-1)
            return String(format: "%04d%02d%02d", d.year, d.month, d.day)
        }()
        async let nowJson = get("/v7/weather/now", ["location": city.id])
        async let hourlyJson = get("/v7/weather/24h", ["location": city.id])
        async let dailyJson = get("/v7/weather/15d", ["location": city.id])
        async let daily30Json = try? get("/v7/weather/30d", ["location": city.id])
        async let indicesJson = get("/v7/indices/1d", ["location": city.id, "type": "0"])
        async let airJson = try? get("/v7/air/now", ["location": city.id])
        async let airDailyJson = try? get("/v7/air/5d", ["location": city.id])
        async let warnJson = try? get("/v7/warning/now", ["location": city.id])
        async let historyJson = try? get("/v7/historical/weather", ["location": city.id, "date": historyDate])

        let now = parseNow(try await nowJson)
        let hourly = parseHourly(try await hourlyJson)
        let aqiByDate = parseAirDaily((try await airDailyJson) ?? [:])
        func withAqi(_ list: [WeatherDaily]) -> [WeatherDaily] {
            guard !aqiByDate.isEmpty else { return list }
            return list.map { day in
                guard let aqi = aqiByDate[day.date.description] else { return day }
                var copy = day
                copy.aqi = aqi
                return copy
            }
        }
        let daily = withAqi(parseDaily(try await dailyJson))
        let rawDaily30 = (try await daily30Json).map(parseDaily) ?? []
        let daily30 = rawDaily30.isEmpty ? daily : withAqi(rawDaily30)
        let indices = parseIndices(try await indicesJson)
        let air = (try await airJson).flatMap(parseAir)
        let warnings = (try await warnJson).map(parseWarnings) ?? []
        let yesterday = (try await historyJson).flatMap(parseHistorical)

        return WeatherFull(
            city: city, now: now, hourly: hourly, daily: daily, indices: indices,
            air: air, warnings: warnings, daily30: daily30,
            yesterday: yesterday,
            lifeTips: WeatherFactory.lifeTips(indices: indices, daily: daily, hourly: hourly),
            lifeIndexes: WeatherFactory.lifeIndexes(from: indices),
            trend40: FortyDayTrend.derive(from: daily30),
            updateTime: Date()
        )
    }

    private func parseNow(_ json: [String: Any]) -> WeatherNow {
        let now = json["now"] as? [String: Any] ?? [:]
        func int(_ k: String) -> Int { Int(now[k] as? String ?? "") ?? 0 }
        func str(_ k: String) -> String { now[k] as? String ?? "" }
        return WeatherNow(
            temp: int("temp"), feelsLike: int("feelsLike"), text: str("text"), icon: str("icon"),
            windDir: str("windDir"), windScale: str("windScale"), humidity: int("humidity"),
            visibility: int("vis"), obsTime: str("obsTime")
        )
    }

    private func parseHourly(_ json: [String: Any]) -> [WeatherHourly] {
        (json["hourly"] as? [[String: Any]] ?? []).compactMap { item in
            guard let time = item["fxTime"] as? String else { return nil }
            let hourPart = time.split(separator: "T").last.map { String($0.prefix(2)) } ?? "0"
            return WeatherHourly(
                hour: Int(hourPart) ?? 0,
                temp: Int(item["temp"] as? String ?? "") ?? 0,
                text: item["text"] as? String ?? "",
                icon: item["icon"] as? String ?? "",
                pop: Int(item["pop"] as? String ?? "") ?? 0,
                windScale: item["windScale"] as? String ?? ""
            )
        }
    }

    private func parseDaily(_ json: [String: Any]) -> [WeatherDaily] {
        (json["daily"] as? [[String: Any]] ?? []).compactMap { item in
            guard let fx = item["fxDate"] as? String else { return nil }
            let parts = fx.split(separator: "-").compactMap { Int($0) }
            guard parts.count == 3 else { return nil }
            return WeatherDaily(
                date: SolarDate(parts[0], parts[1], parts[2]),
                tempMax: Int(item["tempMax"] as? String ?? "") ?? 0,
                tempMin: Int(item["tempMin"] as? String ?? "") ?? 0,
                textDay: item["textDay"] as? String ?? "",
                iconDay: item["iconDay"] as? String ?? "",
                textNight: item["textNight"] as? String ?? "",
                iconNight: item["iconNight"] as? String ?? "",
                windDir: item["windDirDay"] as? String ?? "",
                windScale: item["windScaleDay"] as? String ?? "",
                sunrise: item["sunrise"] as? String ?? "",
                sunset: item["sunset"] as? String ?? "",
                moonrise: item["moonrise"] as? String ?? "",
                moonset: item["moonset"] as? String ?? "",
                moonPhase: item["moonPhase"] as? String ?? "",
                uvIndex: Int(item["uvIndex"] as? String ?? "") ?? 0,
                humidity: Int(item["humidity"] as? String ?? "") ?? 0,
                precip: Double(item["precip"] as? String ?? "") ?? 0,
                windDirNight: item["windDirNight"] as? String ?? "",
                windScaleNight: item["windScaleNight"] as? String ?? ""
            )
        }
    }

    private func parseIndices(_ json: [String: Any]) -> [WeatherIndex] {
        (json["daily"] as? [[String: Any]] ?? []).compactMap { item in
            guard let name = item["name"] as? String else { return nil }
            return WeatherIndex(
                type: Int(item["type"] as? String ?? "") ?? 0,
                name: name,
                category: item["category"] as? String ?? "",
                text: item["text"] as? String ?? "",
                level: item["level"] as? String ?? ""
            )
        }
    }

    private func parseAirDaily(_ json: [String: Any]) -> [String: Int] {
        guard json["code"] as? String == "200" else { return [:] }
        var result: [String: Int] = [:]
        for item in (json["daily"] as? [[String: Any]] ?? []) {
            guard let fx = item["fxDate"] as? String,
                  let aqi = Int(item["aqi"] as? String ?? "-1"), aqi >= 0 else { continue }
            result[fx] = aqi
        }
        return result
    }

    /// 昨天的实况日汇总（`/v7/historical/weather`），用于 15 日卡「昨天」列。
    private func parseHistorical(_ json: [String: Any]) -> WeatherDaily? {
        guard json["code"] as? String == "200",
              let day = json["weatherDaily"] as? [String: Any],
              let fx = day["date"] as? String else { return nil }
        let parts = fx.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        let textDay = day["textDay"] as? String ?? ""
        let textNight = day["textNight"] as? String ?? ""
        let iconDay = numericIcon(day["iconDay"] as? String) ?? inferIcon(textDay)
        let iconNight = numericIcon(day["iconNight"] as? String) ?? inferIcon(textNight)
        return WeatherDaily(
            date: SolarDate(parts[0], parts[1], parts[2]),
            tempMax: Int(day["tempMax"] as? String ?? "") ?? 0,
            tempMin: Int(day["tempMin"] as? String ?? "") ?? 0,
            textDay: textDay,
            iconDay: iconDay,
            textNight: textNight,
            iconNight: iconNight,
            windDir: day["windDirDay"] as? String ?? "",
            windScale: day["windScaleDay"] as? String ?? "",
            sunrise: day["sunrise"] as? String ?? "",
            sunset: day["sunset"] as? String ?? "",
            moonrise: day["moonrise"] as? String ?? "",
            moonset: day["moonset"] as? String ?? "",
            moonPhase: day["moonPhase"] as? String ?? "",
            uvIndex: Int(day["uvIndex"] as? String ?? "") ?? 0,
            humidity: Int(day["humidity"] as? String ?? "") ?? 0,
            precip: Double(day["precip"] as? String ?? "") ?? 0,
            windDirNight: day["windDirNight"] as? String ?? "",
            windScaleNight: day["windScaleNight"] as? String ?? ""
        )
    }

    /// 历史接口在免费套餐下可能返回 `N/A`；只有纯数字才是有效图标码。
    private func numericIcon(_ raw: String?) -> String? {
        guard let raw, !raw.isEmpty, raw.allSatisfy(\.isNumber) else { return nil }
        return raw
    }

    private func inferIcon(_ text: String) -> String {
        if text.contains("雷") { return "302" }
        if text.contains("雪") { return "400" }
        if text.contains("雨") { return "305" }
        if text.contains("雾") || text.contains("霾") { return "501" }
        if text.contains("沙") { return "503" }
        if text.contains("阴") { return "104" }
        if text.contains("云") { return "101" }
        return "100"
    }

    /// 昨天的实况日汇总（`/v7/historical/weather`），供 15 日卡「昨天」列使用。
    func historicalDaily(cityId: String, date: SolarDate) async -> WeatherDaily? {
        let text = String(format: "%04d%02d%02d", date.year, date.month, date.day)
        guard let json = try? await get("/v7/historical/weather", ["location": cityId, "date": text]) else {
            return nil
        }
        return parseHistorical(json)
    }

    private func parseAir(_ json: [String: Any]) -> WeatherAir? {
        guard let now = json["now"] as? [String: Any] else { return nil }
        return WeatherAir(
            aqi: Int(now["aqi"] as? String ?? "") ?? -1,
            category: now["category"] as? String ?? "",
            pm25: Int(now["pm2p5"] as? String ?? "") ?? -1,
            pm10: Int(now["pm10"] as? String ?? "") ?? -1,
            primary: now["primary"] as? String ?? ""
        )
    }

    private func parseWarnings(_ json: [String: Any]) -> [WeatherWarning] {
        (json["warning"] as? [[String: Any]] ?? []).map {
            WeatherWarning(
                title: $0["title"] as? String ?? "",
                text: $0["text"] as? String ?? "",
                typeName: $0["typeName"] as? String ?? "",
                level: $0["level"] as? String ?? "",
                severity: $0["severity"] as? String ?? ""
            )
        }
    }

    /// 城市 ID → 经纬度（彩云等按 lon,lat 取数的接口用），复用 GeoAPI 并做进程内缓存。
    /// 与 Android `QWeatherClient.coordinates(cityId)` 同实现。
    func coordinates(cityId: String) async -> (lat: Double, lon: Double)? {
        coordLock.lock()
        if let cached = coordCache[cityId] {
            coordLock.unlock()
            return cached
        }
        if let running = coordInFlight[cityId] {
            coordLock.unlock()
            return await running.value
        }
        let task = Task<(lat: Double, lon: Double)?, Never> { [weak self] in
            guard let self else { return nil }
            return await self.fetchCoordinates(cityId: cityId)
        }
        coordInFlight[cityId] = task
        coordLock.unlock()

        let value = await task.value
        coordLock.lock()
        if let value { coordCache[cityId] = value }
        coordInFlight[cityId] = nil
        coordLock.unlock()
        return value
    }

    /// GeoAPI 查经纬度（不做缓存，由 `coordinates` 串行化并合并并发请求）。
    private func fetchCoordinates(cityId: String) async -> (lat: Double, lon: Double)? {
        var components = URLComponents(string: geoURL + "/v2/city/lookup")!
        components.queryItems = [
            URLQueryItem(name: "location", value: cityId),
            URLQueryItem(name: "number", value: "1"),
            URLQueryItem(name: "key", value: key),
        ]
        guard let url = components.url,
              let (data, _) = try? await session.data(from: url),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              json["code"] as? String == "200",
              let loc = (json["location"] as? [[String: Any]])?.first,
              let latText = loc["lat"] as? String, let lonText = loc["lon"] as? String,
              let lat = Double(latText), let lon = Double(lonText) else { return nil }
        return (lat: lat, lon: lon)
    }

    /// 逐小时空气质量（和风 `airquality/v1/hourly/{lat}/{lon}`）。
    /// 彩云不可用时，用它给 24h 空气轴补数据（Android `QWeatherClient.hourlyAir`）。
    func hourlyAir(cityId: String) async -> [Int: WeatherAir] {
        guard let coords = await coordinates(cityId: cityId) else { return [:] }
        var components = URLComponents(string: baseURL + "/airquality/v1/hourly/\(coords.lat)/\(coords.lon)")!
        components.queryItems = [URLQueryItem(name: "key", value: key)]
        guard let url = components.url,
              let (data, _) = try? await session.data(from: url),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let hours = json["hours"] as? [[String: Any]] else { return [:] }
        var result: [Int: WeatherAir] = [:]
        for hour in hours {
            guard let time = hour["forecastTime"] as? String, time.count >= 13,
                  let hourValue = Int(time.dropFirst(11).prefix(2)) else { continue }
            let indexes = hour["indexes"] as? [[String: Any]] ?? []
            let index = indexes.first { $0["code"] as? String == "cn-mee" } ?? indexes.first
            guard let aqiValue = (index?["aqi"] as? Int), aqiValue >= 0 else { continue }
            // 和风逐小时空气在无数据时会给 "N/A"，按空处理，交给上层按 AQI 值推导等级。
            let rawCategory = index?["category"] as? String ?? ""
            let category = (rawCategory == "N/A" || rawCategory.isEmpty) ? "" : rawCategory
            result[hourValue] = WeatherAir(
                aqi: aqiValue, category: category,
                pm25: -1, pm10: -1, primary: ""
            )
        }
        return result
    }

    /// 经纬度反查城市（GeoAPI 支持 `lon,lat`）。
    func cityByLocation(latitude: Double, longitude: Double) async throws -> WeatherCity? {
        try await searchCity(String(format: "%.6f,%.6f", longitude, latitude)).first
    }

    func searchCity(_ keyword: String) async throws -> [WeatherCity] {
        let json = try await get("/v2/city/lookup", ["location": keyword, "number": "10"], base: geoURL)
        return (json["location"] as? [[String: Any]] ?? []).compactMap { item in
            guard let id = item["id"] as? String, let name = item["name"] as? String else { return nil }
            return WeatherCity(
                id: id, name: name,
                adm1: item["adm1"] as? String ?? "",
                adm2: item["adm2"] as? String ?? ""
            )
        }
    }
}
