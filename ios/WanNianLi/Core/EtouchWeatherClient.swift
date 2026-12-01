import Foundation

/// 原版天气接口（`v2-zhwnlapi.etouch.cn/Ecalender/api/sign/weather`）。
///
/// 对应 Android `EtouchWeatherClient`：用来补齐和风免费档拿不到、但原版页面需要的字段——
///
/// - `forecast15[i].aqi`：15 日卡逐日 AQI（16 天，含昨天）；
/// - `basic_life_indexes`：24h 上方的穿衣/雨具两条生活提示；
/// - `all_life_indexes`：生活服务 4×4 宫格的 16 项；
/// - `xianhao`：限行尾号（命中当天时替换宫格第 1 项）；
/// - `weatherUrls.w_life_index_more`：「更多指数」入口；
/// - `future_remind`：原版 40 日趋势汇总文案。
///
/// 失败时返回 nil，上层静默回退和风数据。
final class EtouchWeatherClient {
    static let shared = EtouchWeatherClient()

    /// 与 Android `EtouchWeatherClient.DEFAULT_APP_KEY` 一致。
    private let appKey = "99817749"
    private let baseURL = "https://v2-zhwnlapi.etouch.cn"

    private let session: URLSession = {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 8
        config.timeoutIntervalForResource = 10
        return URLSession(configuration: config)
    }()

    private init() {}

    /// 一次请求拿到的原版扩展数据；字段缺省都是空集合。
    /// 原版 `moon_phases[]` 一条：月升/月落/月相 + 升落「昨/今/明」标记。
    /// 原版天气页「日出日落·月相」直接用这份数据（和风免费档经常缺 `moonrise`）。
    struct MoonPhase {
        var rise: String = ""
        var set: String = ""
        var name: String = ""
        var riseFlag: Int = 0
        var setFlag: Int = 0
        var type: Int = 0
        var icon: String = ""
    }

    /// 原版 `forecast15[]` 一条里的日出/日落。
    struct SunTimes {
        var rise: String = ""
        var set: String = ""
    }

    struct Extras {
        var aqiByDate: [Int: Int] = [:]        // epochDay -> aqi
        var moonByDate: [Int: MoonPhase] = [:] // epochDay -> 月升月落/月相
        /// 原版 `forecast15[].sunrise/sunset`，按日期索引。日出日落卡与 Android
        /// `WeatherSunMoonView.initData` 一样直接取「今天」那条（`a1.D.get(a1.g())`）。
        var sunByDate: [Int: SunTimes] = [:]
        /// 原版 `hourfc[]`（24 条，从当前小时开始）。
        var hourly: [WeatherHourly] = []
        /// 今天（`forecast15` 中 date == 今天）的日出/日落小时，用于 24h 图标昼夜。
        var sunriseHour: Int = 7
        var sunsetHour: Int = 17
        var basicLife: [LifeIndexItem] = []
        var allLife: [LifeIndexItem] = []
        var xianhao: [XianhaoItem] = []
        var moreIndexURL: String = ""
        var trend40: FortyDayTrend?
    }

    func extras(cityId: String, today: SolarDate) async -> Extras? {
        var components = URLComponents(string: baseURL + "/Ecalender/api/sign/weather")!
        components.queryItems = [
            URLQueryItem(name: "app_key", value: appKey),
            URLQueryItem(name: "citykey", value: cityId),
            URLQueryItem(name: "date", value: String(format: "%04d%02d%02d", today.year, today.month, today.day)),
            URLQueryItem(name: "pic_ver", value: "4"),
            URLQueryItem(name: "alarm_ver", value: "2"),
        ]
        guard let url = components.url,
              let (data, response) = try? await session.data(from: url),
              let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }

        var extras = Extras()

        // 原版 24h 数据：`hourfc[]`，从当前小时开始；图标走 `new_weather_*`，
        // 昼夜由今天 `forecast15` 的 sunrise/sunset 小时决定（原版 `isDay()`）。
        let dayItems = (root["forecast15"] as? [[String: Any]]) ?? []
        let todayKey = String(format: "%04d%02d%02d", today.year, today.month, today.day)
        let todayForecast = dayItems.first { ($0["date"] as? String) == todayKey }
        extras.sunriseHour = Self.hourOf(todayForecast?["sunrise"] as? String) ?? 7
        extras.sunsetHour = Self.hourOf(todayForecast?["sunset"] as? String) ?? 17
        extras.hourly = Self.parseHourly(
            root["hourfc"] as? [[String: Any]],
            sunriseHour: extras.sunriseHour,
            sunsetHour: extras.sunsetHour
        )

        for item in dayItems {
            guard let dateText = item["date"] as? String, let date = Self.parseDate(dateText) else { continue }
            let aqi: Int?
            if let value = item["aqi"] as? Int {
                aqi = value
            } else if let text = item["aqi"] as? String {
                aqi = Int(text)
            } else {
                aqi = nil
            }
            guard let aqi, aqi >= 0 else { continue }
            extras.aqiByDate[date.epochDay] = aqi
        }

        for item in dayItems {
            guard let dateText = item["date"] as? String, let date = Self.parseDate(dateText) else { continue }
            let rise = (item["sunrise"] as? String) ?? ""
            let set = (item["sunset"] as? String) ?? ""
            guard !rise.isEmpty, !set.isEmpty else { continue }
            extras.sunByDate[date.epochDay] = SunTimes(rise: rise, set: set)
        }

        for item in (root["moon_phases"] as? [[String: Any]]) ?? [] {
            guard let dateText = item["date"] as? String, let date = Self.parseDate(dateText) else { continue }
            extras.moonByDate[date.epochDay] = MoonPhase(
                rise: item["rise_time"] as? String ?? "",
                set: item["fall_time"] as? String ?? "",
                name: item["name"] as? String ?? "",
                riseFlag: Self.intValue(item["rise_time_flag"]),
                setFlag: Self.intValue(item["fall_time_flag"]),
                type: Self.intValue(item["type"]),
                icon: item["moon_icon"] as? String ?? ""
            )
        }

        extras.basicLife = ((root["basic_life_indexes"] as? [[String: Any]]) ?? []).compactMap(Self.lifeItem)
        extras.allLife = ((root["all_life_indexes"] as? [[String: Any]]) ?? []).compactMap(Self.lifeItem)
        extras.xianhao = ((root["xianhao"] as? [[String: Any]]) ?? []).map(Self.xianhaoItem)
        extras.moreIndexURL = ((root["weatherUrls"] as? [String: Any])?["w_life_index_more"] as? String) ?? ""
        extras.trend40 = Self.parseTrend40(root["future_remind"] as? String)
        return extras
    }

    // MARK: - 解析

    /// 原版 `hourfc[]` → 24h 卡片数据。
    ///
    /// 字段与原版 `d7/b.java` 一一对应：`time`（yyyyMMddHHmm）、`wthr`（温度整数）、
    /// `type`/`type_desc`（天气类型/文案）、`wp`（风力）、`aqi`/`aqi_level_name`。
    /// 图标按 `d1.m(type, isDay)` 映射到 `new_weather_*`，与原版 24h 卡一致。
    static func parseHourly(
        _ items: [[String: Any]]?,
        sunriseHour: Int,
        sunsetHour: Int
    ) -> [WeatherHourly] {
        guard let items else { return [] }
        return items.compactMap { item in
            guard let time = item["time"] as? String, time.count >= 12,
                  let hour = Int(time.dropFirst(8).prefix(2)),
                  (0...23).contains(hour) else { return nil }
            let temp = intValue(item["wthr"])
            // 原版 `WeatherHourView.e()` 只统计 <1000 的温度；异常值直接丢弃。
            guard temp < 1000, temp > -100 else { return nil }
            let type = intValue(item["type"])
            let isDay = hour >= sunriseHour && hour < sunsetHour
            let desc = (item["type_desc"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                ?? text(of: type)
            let aqi = intValue(item["aqi"])
            return WeatherHourly(
                hour: hour,
                temp: temp,
                text: desc,
                icon: newWeatherIcon(type, isDay: isDay),
                pop: 0,
                windScale: item["wp"] as? String ?? "",
                aqi: aqi > 0 ? aqi : -1,
                aqiCategory: item["aqi_level_name"] as? String ?? ""
            )
        }
    }

    /// 原版 `d1.m()`：天气类型 + 昼夜 → `new_weather_*` 图标（24h 卡专用）。
    static func newWeatherIcon(_ type: Int, isDay: Bool) -> String {
        switch type {
        case 1: return isDay ? "new_weather_sunny" : "new_weather_sunny_n"
        case 2: return isDay ? "new_weather_mostlycloudy" : "new_weather_mostlycloudy_n"
        case 3: return isDay ? "new_weather_chancerain" : "new_weather_chancerain_n"
        case 4: return isDay ? "new_weather_chancestorm" : "new_weather_chancestorm_n"
        case 5: return "new_weather_storm"
        case 6, 7: return "new_weather_icyrain"
        case 8, 9: return "new_weather_lightrain"
        case 10...18: return "new_weather_rain"
        case 19: return isDay ? "new_weather_chancesnow" : "new_weather_chancesnow_n"
        case 20...26: return "new_weather_snow"
        case 27, 33: return isDay ? "new_weather_fog" : "new_weather_fog_n"
        case 28...31: return "new_weather_dust"
        case 34: return "new_weather_cloudy"
        default: return "new_weather_no"
        }
    }

    /// `type` 的兜底文案（`type_desc` 缺失时）。
    static func text(of type: Int) -> String {
        switch type {
        case 1: return "晴"
        case 2: return "多云"
        case 3: return "阵雨"
        case 4: return "雷阵雨"
        case 5: return "暴雨"
        case 6, 7: return "冻雨"
        case 8, 9: return "小雨"
        case 10...18: return "雨"
        case 19: return "阵雪"
        case 20...26: return "雪"
        case 27, 33: return "雾"
        case 28...31: return "浮尘"
        case 34: return "阴"
        default: return "未知"
        }
    }

    /// `"07:16"` → 7。
    static func hourOf(_ text: String?) -> Int? {
        guard let text, text.count >= 2 else { return nil }
        return Int(text.prefix(2))
    }

    private static func intValue(_ raw: Any?) -> Int {
        if let value = raw as? Int { return value }
        if let text = raw as? String {
            return Int(text.trimmingCharacters(in: .whitespaces)) ?? 0
        }
        return 0
    }

    private static func parseDate(_ text: String) -> SolarDate? {
        guard text.count >= 8 else { return nil }
        guard let y = Int(text.prefix(4)),
              let m = Int(text.dropFirst(4).prefix(2)),
              let d = Int(text.dropFirst(6).prefix(2)),
              (1...12).contains(m), (1...31).contains(d) else { return nil }
        return SolarDate(y, m, d)
    }

    private static func lifeItem(_ dict: [String: Any]) -> LifeIndexItem? {
        let name = dict["name"] as? String ?? ""
        let shortName = dict["short_name"] as? String ?? ""
        guard !name.isEmpty || !shortName.isEmpty else { return nil }
        let ext = dict["ext"] as? [String: Any]
        return LifeIndexItem(
            name: name,
            shortName: shortName,
            value: dict["value"] as? String ?? "",
            valueV2: dict["valueV2"] as? String ?? "",
            desc: dict["desc"] as? String ?? "",
            link: dict["link"] as? String ?? "",
            icon: ext?["icon"] as? String ?? "",
            backgroundColor: dict["background_color"] as? String ?? "",
            buttonColor: dict["button_color"] as? String ?? ""
        )
    }

    private static func xianhaoItem(_ dict: [String: Any]) -> XianhaoItem {
        XianhaoItem(
            date: parseXianhaoDate(dict["f_date"] as? String),
            number: dict["f_number"] as? String ?? "",
            title: dict["title"] as? String ?? "",
            newTitle: dict["new_title"] as? String ?? "",
            clickURL: dict["click_url"] as? String ?? "",
            iconURL: dict["icon"] as? String ?? ""
        )
    }

    /// `f_date` 形如 `20261130`（旧数据里也有 `20131202` 这种占位）。
    private static func parseXianhaoDate(_ text: String?) -> SolarDate? {
        guard let text, text.count == 8,
              let y = Int(text.prefix(4)), y >= 2000,
              let m = Int(text.dropFirst(4).prefix(2)), (1...12).contains(m),
              let d = Int(text.dropFirst(6).prefix(2)), (1...31).contains(d) else { return nil }
        return SolarDate(y, m, d)
    }

    /// 解析原版 `future_remind`：「未来40天无降温、2天升温、1天降雨」。
    /// 原版 40 日卡按 40 天统计（服务端已汇总），客户端不能只用 30 天重算。
    static func parseTrend40(_ text: String?) -> FortyDayTrend? {
        guard let text, !text.isEmpty else { return nil }
        func count(_ keyword: String) -> Int {
            let pattern = "(\\d+)\\s*天" + keyword
            guard let regex = try? NSRegularExpression(pattern: pattern) else { return 0 }
            let range = NSRange(text.startIndex..., in: text)
            guard let match = regex.firstMatch(in: text, range: range),
                  let valueRange = Range(match.range(at: 1), in: text) else { return 0 }
            return Int(text[valueRange]) ?? 0
        }
        return FortyDayTrend(
            upDays: count("升温"),
            downDays: count("降温"),
            rainDays: count("降雨"),
            snowDays: count("降雪")
        )
    }
}

/// 原版 `xianhao[]` 的一条限行数据。
struct XianhaoItem {
    let date: SolarDate?
    let number: String
    let title: String
    let newTitle: String
    let clickURL: String
    let iconURL: String

    /// 原版 `WeatherIndexView.i()` 的 e1 组装规则：number 形如「2,7」→「2，7」。
    func toLifeIndex() -> LifeIndexItem {
        let parts = number.split(separator: ",")
        let value = parts.count >= 2
            ? parts[0].trimmingCharacters(in: .whitespaces) + "，" + parts[1].trimmingCharacters(in: .whitespaces)
            : number
        return LifeIndexItem(
            name: title.isEmpty ? "限行" : title,
            shortName: newTitle.isEmpty ? "限行尾号" : newTitle,
            value: value,
            valueV2: value,
            link: clickURL,
            icon: iconURL
        )
    }
}
