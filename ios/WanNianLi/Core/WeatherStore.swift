import Foundation

/// 天气快照的磁盘缓存（对应 Android `WeatherStore`）。
///
/// 官方 App 把每个城市的天气写进 SQLite 并带 TTL；断网时先渲染缓存、刷新失败也不清空页面。
/// 这里用 `Codable` 存到 Application Support，冷启动/断网先读它。
final class WeatherStore {
    static let shared = WeatherStore()

    private let fileURL: URL = {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("weather-cache.json")
    }()

    private init() {}

    struct Stored: Codable {
        var city: StoredCity
        var now: StoredNow
        var hourly: [StoredHourly]
        var daily: [StoredDaily]
        var daily30: [StoredDaily]
        var indices: [StoredIndex]
        var air: StoredAir?
        var warnings: [StoredWarning]
        var updateTimeMillis: Double
        var yesterday: StoredDaily?
        var lifeTips: [StoredLife]
        var lifeIndexes: [StoredLife]
        var moreIndexURL: String
        var trend40: StoredTrend40?
    }

    struct StoredCity: Codable { var id, name, adm1, adm2: String }
    struct StoredNow: Codable {
        var temp, feelsLike: Int
        var text, icon, windDir, windScale: String
        var humidity, visibility: Int
        var obsTime: String
    }
    struct StoredHourly: Codable {
        var hour, temp: Int
        var text, icon: String
        var pop: Int
        var windScale: String
        var aqi: Int
        var aqiCategory: String
    }
    struct StoredDaily: Codable {
        var year, month, day: Int
        var tempMax, tempMin: Int
        var textDay, iconDay, textNight, iconNight: String
        var windDir, windScale, windDirNight, windScaleNight: String
        var sunrise, sunset, moonrise, moonset, moonPhase: String
        var uvIndex, humidity, aqi: Int
        var precip: Double
        /// 原版月升/月落「昨/今/明」标记；旧缓存没有该字段时按 0 处理。
        var moonriseFlag: Int?
        var moonsetFlag: Int?
    }
    struct StoredIndex: Codable { var type: Int; var name, category, text, level: String }
    struct StoredAir: Codable { var aqi: Int; var category: String; var pm25, pm10: Int; var primary: String }
    struct StoredWarning: Codable { var title, text, typeName, level, severity: String }
    struct StoredLife: Codable {
        var name, shortName, value, valueV2, desc, link, icon, backgroundColor, buttonColor: String
    }
    struct StoredTrend40: Codable { var upDays, downDays, rainDays, snowDays: Int }

    func save(_ data: WeatherFull) {
        let stored = Stored(
            city: StoredCity(id: data.city.id, name: data.city.name, adm1: data.city.adm1, adm2: data.city.adm2),
            now: StoredNow(
                temp: data.now.temp, feelsLike: data.now.feelsLike, text: data.now.text, icon: data.now.icon,
                windDir: data.now.windDir, windScale: data.now.windScale,
                humidity: data.now.humidity, visibility: data.now.visibility, obsTime: data.now.obsTime
            ),
            hourly: data.hourly.map {
                StoredHourly(hour: $0.hour, temp: $0.temp, text: $0.text, icon: $0.icon,
                             pop: $0.pop, windScale: $0.windScale, aqi: $0.aqi, aqiCategory: $0.aqiCategory)
            },
            daily: data.daily.map(Self.daily),
            daily30: data.daily30.map(Self.daily),
            indices: data.indices.map {
                StoredIndex(type: $0.type, name: $0.name, category: $0.category, text: $0.text, level: $0.level)
            },
            air: data.air.map {
                StoredAir(aqi: $0.aqi, category: $0.category, pm25: $0.pm25, pm10: $0.pm10, primary: $0.primary)
            },
            warnings: data.warnings.map {
                StoredWarning(title: $0.title, text: $0.text, typeName: $0.typeName,
                              level: $0.level, severity: $0.severity)
            },
            updateTimeMillis: data.updateTime.timeIntervalSince1970 * 1000,
            yesterday: data.yesterday.map(Self.daily),
            lifeTips: data.lifeTips.map(Self.life),
            lifeIndexes: data.lifeIndexes.map(Self.life),
            moreIndexURL: data.moreIndexUrl,
            trend40: data.trend40.map {
                StoredTrend40(upDays: $0.upDays, downDays: $0.downDays, rainDays: $0.rainDays, snowDays: $0.snowDays)
            }
        )
        let encoder = JSONEncoder()
        if let encoded = try? encoder.encode(stored) {
            try? encoded.write(to: fileURL, options: .atomic)
        }
    }

    func load() -> WeatherFull? {
        guard let data = try? Data(contentsOf: fileURL),
              let stored = try? JSONDecoder().decode(Stored.self, from: data) else { return nil }
        return WeatherFull(
            city: WeatherCity(id: stored.city.id, name: stored.city.name,
                              adm1: stored.city.adm1, adm2: stored.city.adm2),
            now: WeatherNow(
                temp: stored.now.temp, feelsLike: stored.now.feelsLike, text: stored.now.text,
                icon: stored.now.icon, windDir: stored.now.windDir, windScale: stored.now.windScale,
                humidity: stored.now.humidity, visibility: stored.now.visibility, obsTime: stored.now.obsTime
            ),
            hourly: stored.hourly.map {
                WeatherHourly(hour: $0.hour, temp: $0.temp, text: $0.text, icon: $0.icon, pop: $0.pop,
                              windScale: $0.windScale, aqi: $0.aqi, aqiCategory: $0.aqiCategory)
            },
            daily: stored.daily.map(Self.daily),
            indices: stored.indices.map {
                WeatherIndex(type: $0.type, name: $0.name, category: $0.category, text: $0.text, level: $0.level)
            },
            air: stored.air.map {
                WeatherAir(aqi: $0.aqi, category: $0.category, pm25: $0.pm25, pm10: $0.pm10, primary: $0.primary)
            },
            warnings: stored.warnings.map {
                WeatherWarning(title: $0.title, text: $0.text, typeName: $0.typeName,
                               level: $0.level, severity: $0.severity)
            },
            daily30: stored.daily30.map(Self.daily),
            yesterday: stored.yesterday.map(Self.daily),
            lifeTips: stored.lifeTips.map(Self.life),
            lifeIndexes: stored.lifeIndexes.map(Self.life),
            trend40: stored.trend40.map {
                FortyDayTrend(upDays: $0.upDays, downDays: $0.downDays, rainDays: $0.rainDays, snowDays: $0.snowDays)
            },
            moreIndexUrl: stored.moreIndexURL,
            updateTime: Date(timeIntervalSince1970: stored.updateTimeMillis / 1000)
        )
    }

    func clear() {
        try? FileManager.default.removeItem(at: fileURL)
    }

    // MARK: - 映射

    private static func daily(_ day: WeatherDaily) -> StoredDaily {
        StoredDaily(
            year: day.date.year, month: day.date.month, day: day.date.day,
            tempMax: day.tempMax, tempMin: day.tempMin,
            textDay: day.textDay, iconDay: day.iconDay, textNight: day.textNight, iconNight: day.iconNight,
            windDir: day.windDir, windScale: day.windScale,
            windDirNight: day.windDirNight, windScaleNight: day.windScaleNight,
            sunrise: day.sunrise, sunset: day.sunset, moonrise: day.moonrise, moonset: day.moonset,
            moonPhase: day.moonPhase, uvIndex: day.uvIndex, humidity: day.humidity, aqi: day.aqi,
            precip: day.precip, moonriseFlag: day.moonriseFlag, moonsetFlag: day.moonsetFlag
        )
    }

    private static func daily(_ day: StoredDaily) -> WeatherDaily {
        WeatherDaily(
            date: SolarDate(day.year, day.month, day.day),
            tempMax: day.tempMax, tempMin: day.tempMin,
            textDay: day.textDay, iconDay: day.iconDay, textNight: day.textNight, iconNight: day.iconNight,
            windDir: day.windDir, windScale: day.windScale,
            sunrise: day.sunrise, sunset: day.sunset, moonrise: day.moonrise, moonset: day.moonset,
            moonPhase: day.moonPhase, uvIndex: day.uvIndex, humidity: day.humidity,
            precip: day.precip, windDirNight: day.windDirNight, windScaleNight: day.windScaleNight,
            aqi: day.aqi, moonriseFlag: day.moonriseFlag ?? 0, moonsetFlag: day.moonsetFlag ?? 0
        )
    }

    private static func life(_ item: LifeIndexItem) -> StoredLife {
        StoredLife(name: item.name, shortName: item.shortName, value: item.value, valueV2: item.valueV2,
                   desc: item.desc, link: item.link, icon: item.icon,
                   backgroundColor: item.backgroundColor, buttonColor: item.buttonColor)
    }

    private static func life(_ item: StoredLife) -> LifeIndexItem {
        LifeIndexItem(name: item.name, shortName: item.shortName, value: item.value, valueV2: item.valueV2,
                      desc: item.desc, link: item.link, icon: item.icon,
                      backgroundColor: item.backgroundColor, buttonColor: item.buttonColor)
    }
}
