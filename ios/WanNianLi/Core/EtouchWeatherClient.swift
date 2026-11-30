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
    struct Extras {
        var aqiByDate: [Int: Int] = [:]        // epochDay -> aqi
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

        for item in (root["forecast15"] as? [[String: Any]]) ?? [] {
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

        extras.basicLife = ((root["basic_life_indexes"] as? [[String: Any]]) ?? []).compactMap(Self.lifeItem)
        extras.allLife = ((root["all_life_indexes"] as? [[String: Any]]) ?? []).compactMap(Self.lifeItem)
        extras.xianhao = ((root["xianhao"] as? [[String: Any]]) ?? []).map(Self.xianhaoItem)
        extras.moreIndexURL = ((root["weatherUrls"] as? [String: Any])?["w_life_index_more"] as? String) ?? ""
        extras.trend40 = Self.parseTrend40(root["future_remind"] as? String)
        return extras
    }

    // MARK: - 解析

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
