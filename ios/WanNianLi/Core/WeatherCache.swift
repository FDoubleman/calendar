import Foundation

/// 进程内最近一次天气快照（与 Android 版 `WeatherCache` 对应）。
///
/// 用 `ObservableObject` 让日历三小卡在天气页/启动预取完成后自动刷新。
final class WeatherCache: ObservableObject {
    static let shared = WeatherCache()
    @Published private(set) var snapshot: WeatherSnapshot?
    private init() {}
    func put(_ s: WeatherSnapshot) { snapshot = s }
}

/// 天气模型（精简版，字段与 Android 版对齐）。
struct WeatherNow: Hashable {
    let temp: Int
    let feelsLike: Int
    let text: String
    let icon: String
    let windDir: String
    let windScale: String
    let humidity: Int
    let visibility: Int
    let obsTime: String

    var obsTimeLabel: String {
        let t = obsTime.split(separator: "T")
        guard t.count == 2 else { return "--:--" }
        return String(t[1].prefix(5))
    }
}

struct WeatherCity: Hashable, Codable {
    let id: String
    let name: String
    let adm1: String
    let adm2: String
    var fullName: String {
        if adm1.isEmpty && adm2.isEmpty { return name }
        if adm1.contains(name) { return adm1 }
        return adm1.isEmpty ? name : "\(adm1) \(name)"
    }
    static let beijing = WeatherCity(id: "101010100", name: "北京", adm1: "北京", adm2: "北京")
}

struct WeatherSnapshot {
    let now: WeatherNow
    let city: WeatherCity
}
