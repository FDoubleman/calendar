import Foundation

/// 天气多城市：当前城市 + 已添加城市（≤6），持久化到 `UserDefaults`。
///
/// 对应 Android `WeatherViewModel` 的 `KEY_CITIES` / `KEY_ID` 等偏好项；
/// 城市栏点击切换、搜索弹窗内删除、定位后追加都走这里。
@MainActor
final class WeatherCityStore: ObservableObject {
    static let shared = WeatherCityStore()

    static let maxCities = 6

    @Published private(set) var cities: [WeatherCity] = []
    @Published private(set) var current: WeatherCity = .beijing

    private let defaults = UserDefaults.standard
    private let keyCities = "wnl.weather.cities"
    private let keyCurrent = "wnl.weather.current"

    private init() {
        load()
    }

    private func load() {
        if let data = defaults.data(forKey: keyCities),
           let decoded = try? JSONDecoder().decode([WeatherCity].self, from: data),
           !decoded.isEmpty {
            cities = decoded
        } else {
            cities = [.beijing]
        }
        if let data = defaults.data(forKey: keyCurrent),
           let decoded = try? JSONDecoder().decode(WeatherCity.self, from: data) {
            current = decoded
        } else {
            current = cities.first ?? .beijing
        }
        if !cities.contains(current) {
            cities.insert(current, at: 0)
        }
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(cities) {
            defaults.set(data, forKey: keyCities)
        }
        if let data = try? JSONEncoder().encode(current) {
            defaults.set(data, forKey: keyCurrent)
        }
    }

    /// 切到某个已保存/搜索结果城市（调用方负责先 `add`）。
    func select(_ city: WeatherCity) {
        current = city
        if !cities.contains(city) {
            cities.insert(city, at: 0)
        }
        persist()
    }

    /// 收藏城市（去重，最多 6 个；超出时移除第 2 个，保留当前城市与最新添加）。
    func add(_ city: WeatherCity) {
        guard !cities.contains(city) else { return }
        cities.append(city)
        if cities.count > Self.maxCities {
            cities.remove(at: 1)
        }
        persist()
    }

    func remove(_ city: WeatherCity) {
        let remaining = cities.filter { $0.id != city.id }
        guard !remaining.isEmpty else { return }
        cities = remaining
        if current.id == city.id {
            current = remaining[0]
        }
        persist()
    }

    /// 定位成功后追加并切换。
    func locate(_ city: WeatherCity) {
        add(city)
        select(city)
    }
}
