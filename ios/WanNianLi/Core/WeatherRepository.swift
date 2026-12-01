import Foundation

/// 天气仓库（对应 Android `WeatherRepository`）。
///
/// 关键策略与 Android 完全一致：
///
/// - **彩云是主数据源**（实时 + 24h + 实时 AQI），失败才回退和风实时；
/// - 逐小时/逐日/指数/空气/预警都是可选区块，单个接口失败不拖垮整页；
/// - 15d 不可用时回退 7d / 3d；
/// - **昨天**：优先复用磁盘缓存里的逐日预报，其次拉 `/v7/historical/weather`；
/// - **逐日 AQI**：原版 `forecast15` 覆盖 16 天，拿不到时回退和风 5 日；
/// - **生活提示/生活服务**：优先原版 `basic_life_indexes` / `all_life_indexes`
///   （含限行替换与「更多指数」），失败回退和风 `indices`；
/// - **40 日趋势**：优先原版 `future_remind` 汇总，失败用 30 日预报推导；
/// - 成功快照写内存 + 磁盘（`WeatherStore`），冷启动/断网先渲染缓存。
final class WeatherRepository {
    static let shared = WeatherRepository()

    /// 与 Android `WeatherRepository.DEFAULT_TTL` 一致：10 分钟。
    static let defaultTTL: TimeInterval = 10 * 60

    private struct Entry {
        let snapshot: WeatherFull
        let at: Date
    }

    private var cache: [String: Entry] = [:]
    private var yesterdayCache: [String: WeatherDaily] = [:]
    private let ttl: TimeInterval
    /// 天气页/日历预取可能并发调用 `load`；Swift Dictionary 不是线程安全的，
    /// 之前并发写 `yesterdayCache` 会偶发 `doesNotRecognizeSelector` 崩溃（R61）。
    private let stateLock = NSLock()

    private func locked<T>(_ body: () -> T) -> T {
        stateLock.lock()
        defer { stateLock.unlock() }
        return body()
    }

    init(ttl: TimeInterval = WeatherRepository.defaultTTL) {
        self.ttl = ttl
    }

    // MARK: - 主流程

    func load(city: WeatherCity, force: Bool = false) async throws -> WeatherFull {
        if !force, let cached = locked({ cache[city.id] }),
           Date().timeIntervalSince(cached.at) < ttl,
           cached.snapshot.isForToday {
            var copy = cached.snapshot
            copy = copy.withCity(city)
            return copy
        }

        let today = SolarDate.today
        let yesterdayDate = today.plusDays(-1)
        let stored = WeatherStore.shared.load().flatMap { $0.city.id == city.id ? $0 : nil }

        // 彩云（主数据源）与和风实时并行；彩云失败回退和风实时。
        async let caiyunTask = CaiyunClient.shared.load(cityId: city.id)
        async let qNowTask = try? WeatherClient.shared.load(city: city)

        let caiyun = await caiyunTask
        let qweather = try await qNowTask

        guard let now = caiyun?.now ?? qweather?.now else {
            throw WeatherClient.ApiError(code: "network")
        }
        let qweatherDaily = qweather?.daily ?? []
        let baseHourly = await mergedHourly(caiyun: caiyun, qweather: qweather, cityId: city.id)

        // 原版扩展数据（逐日 AQI / 生活提示 / 生活服务 / 限行 / 更多指数 / 40 日趋势 / 24h）
        let extras = await EtouchWeatherClient.shared.extras(cityId: city.id, today: today)
        // 原版 24h 卡的数据源就是 `hourfc[]`：温度、天气、图标、风力、逐小时 AQI
        // 全部以它为准（彩云/和风只补 `pop` 与兜底），这样竖轴最高/最低、每小时天气
        // 与原版完全同源。
        let hourly = Self.mergeOriginalHourly(extras: extras, fallback: baseHourly)
        let qIndices = qweather?.indices ?? []

        let daily = mergeToday(withAqi(withAstro(qweatherDaily, extras: extras), extras: extras), caiyun: caiyun)
        let daily30raw = (qweather?.daily30.isEmpty == false ? qweather!.daily30 : qweatherDaily)
        let daily30 = mergeToday(withAqi(withAstro(daily30raw, extras: extras), extras: extras), caiyun: caiyun)

        let yesterday = await resolveYesterday(
            stored: stored, date: yesterdayDate, cityId: city.id, extras: extras
        )

        let snapshot = WeatherFull(
            city: city,
            now: now,
            hourly: hourly,
            daily: daily,
            indices: qIndices,
            air: caiyun?.air ?? qweather?.air,
            warnings: qweather?.warnings ?? [],
            daily30: daily30,
            yesterday: yesterday,
            lifeTips: (extras?.basicLife.isEmpty == false
                ? extras!.basicLife
                : WeatherFactory.lifeTips(indices: qIndices, daily: daily, hourly: hourly)),
            lifeIndexes: buildLifeGrid(extras: extras, indices: qIndices, today: today),
            trend40: extras?.trend40 ?? FortyDayTrend.derive(from: daily30),
            moreIndexUrl: extras?.moreIndexURL ?? "",
            updateTime: Date()
        )

        locked { cache[city.id] = Entry(snapshot: snapshot, at: Date()) }
        WeatherStore.shared.save(snapshot)
        return snapshot
    }

    /// 最近一次快照：优先进程内缓存，其次磁盘缓存（冷启动/断网）。
    func lastSnapshot() -> WeatherFull? {
        locked { cache.values.max { $0.at < $1.at }?.snapshot } ?? WeatherStore.shared.load()
    }

    func cachedSnapshot(city: WeatherCity) -> WeatherFull? {
        if let hit = locked({ cache[city.id] }) { return hit.snapshot.withCity(city) }
        guard let stored = WeatherStore.shared.load(), stored.city.id == city.id else { return nil }
        return stored
    }

    func clearCache() {
        locked { cache.removeAll() }
        WeatherStore.shared.clear()
    }

    // MARK: - 24h 合并

    /// 原版 `hourfc[]` 优先：24 列全部用原版数据，`pop`（降水概率）从彩云/和风按小时补。
    /// `hourfc` 拿不到时回退原有的彩云/和风逐小时。
    static func mergeOriginalHourly(
        extras: EtouchWeatherClient.Extras?,
        fallback: [WeatherHourly]
    ) -> [WeatherHourly] {
        guard let original = extras?.hourly, !original.isEmpty else { return fallback }
        var popByHour: [Int: Int] = [:]
        for hour in fallback where popByHour[hour.hour] == nil {
            popByHour[hour.hour] = hour.pop
        }
        return original.map { hour in
            WeatherHourly(
                hour: hour.hour,
                temp: hour.temp,
                text: hour.text,
                icon: hour.icon,
                pop: popByHour[hour.hour] ?? 0,
                windScale: hour.windScale,
                aqi: hour.aqi,
                aqiCategory: hour.aqiCategory
            )
        }
    }

    /// 彩云有逐小时 AQI，直接用；否则用和风 24h + 和风逐小时空气补齐。
    private func mergedHourly(
        caiyun: CaiyunClient.Result?,
        qweather: WeatherFull?,
        cityId: String
    ) async -> [WeatherHourly] {
        if let caiyun, !caiyun.hourly.isEmpty { return caiyun.hourly }
        guard let qweather else { return [] }
        let air = await WeatherClient.shared.hourlyAir(cityId: cityId)
        guard !air.isEmpty else { return qweather.hourly }
        return qweather.hourly.map { hour in
            guard let matched = air[hour.hour] else { return hour }
            var copy = hour
            copy.aqi = matched.aqi
            copy.aqiCategory = matched.category
            return copy
        }
    }

    // MARK: - 逐日 AQI / 今日高低温

    /// 用原版 `forecast15[]` / `moon_phases[]` 覆盖日出日落、月升月落与月相。
    ///
    /// 对齐 Android `WeatherSunMoonView.initData(a1)`：
    /// - 日出/日落取 `a1.D.get(a1.g())`，即 `forecast15` 中 **本地今天** 那条的 `sunrise/sunset`；
    /// - 月升/月落/月相取 `a1.Q`（`moon_phases` 里 `isToday()` 那条）；
    /// - 两边都按日期匹配，绝不把昨天/明天的条目当作今天。
    ///
    /// 和风免费档常缺 `moonrise`，且日出日落可能与原版接口差 1 分钟；原版接口数据完整，
    /// 「日出日落·月相」卡与 15 日详情都以这份为准，缺失时才保留和风值。
    func withAstro(_ list: [WeatherDaily], extras: EtouchWeatherClient.Extras?) -> [WeatherDaily] {
        guard let extras else { return list }
        guard !extras.sunByDate.isEmpty || !extras.moonByDate.isEmpty else { return list }
        return list.map { day in
            var copy = day
            if let sun = extras.sunByDate[day.date.epochDay] {
                if !sun.rise.isEmpty { copy.sunrise = sun.rise }
                if !sun.set.isEmpty { copy.sunset = sun.set }
            }
            if let moon = extras.moonByDate[day.date.epochDay] {
                if !moon.rise.isEmpty { copy.moonrise = moon.rise }
                if !moon.set.isEmpty { copy.moonset = moon.set }
                if !moon.name.isEmpty { copy.moonPhase = moon.name }
                copy.moonriseFlag = moon.riseFlag
                copy.moonsetFlag = moon.setFlag
            }
            return copy
        }
    }

    /// 原版 forecast15 覆盖 16 天；拿不到时保留和风已有的 5 日值，再没有就 -1（徽标隐藏）。
    private func withAqi(_ list: [WeatherDaily], extras: EtouchWeatherClient.Extras?) -> [WeatherDaily] {
        guard let extras, !extras.aqiByDate.isEmpty else { return list }
        return list.map { day in
            guard let aqi = extras.aqiByDate[day.date.epochDay] else { return day }
            var copy = day
            copy.aqi = aqi
            return copy
        }
    }

    /// 彩云当日高低温与 24h 同源；只覆盖今天，其余日期仍用和风。
    private func mergeToday(_ list: [WeatherDaily], caiyun: CaiyunClient.Result?) -> [WeatherDaily] {
        guard let caiyun, let maxT = caiyun.todayMax, let minT = caiyun.todayMin else { return list }
        guard !list.isEmpty else { return list }
        var copy = list
        copy[0].tempMax = maxT
        copy[0].tempMin = minT
        return copy
    }

    // MARK: - 昨天

    /// 优先复用磁盘快照里的逐日预报（正好是昨天），否则拉历史接口。
    private func resolveYesterday(
        stored: WeatherFull?,
        date: SolarDate,
        cityId: String,
        extras: EtouchWeatherClient.Extras?
    ) async -> WeatherDaily? {
        if let stored {
            let candidates = [stored.yesterday].compactMap { $0 } + stored.daily
            if let hit = candidates.first(where: { $0.date == date }) {
                var copy = hit
                if let aqi = extras?.aqiByDate[date.epochDay] { copy.aqi = aqi }
                return copy
            }
        }
        let key = "\(cityId)|\(date.epochDay)"
        if let cached = locked({ yesterdayCache[key] }) {
            var copy = cached
            if let aqi = extras?.aqiByDate[date.epochDay] { copy.aqi = aqi }
            return copy
        }
        guard let fetched = await WeatherClient.shared.historicalDaily(cityId: cityId, date: date) else {
            return nil
        }
        locked { yesterdayCache[key] = fetched }
        var copy = fetched
        if let aqi = extras?.aqiByDate[date.epochDay] { copy.aqi = aqi }
        return copy
    }

    // MARK: - 生活服务宫格

    /// 生活服务宫格：优先原版 `all_life_indexes`（16 项），命中当天的 `xianhao` 覆盖第 1 项
    /// （原版 `WeatherIndexView.i()`），失败回退和风 `indices`。
    private func buildLifeGrid(
        extras: EtouchWeatherClient.Extras?,
        indices: [WeatherIndex],
        today: SolarDate
    ) -> [LifeIndexItem] {
        let all = extras?.allLife ?? []
        guard !all.isEmpty else { return WeatherFactory.lifeIndexes(from: indices) }
        var list = all
        if let xianhao = extras?.xianhao.first(where: { $0.date == today }) {
            list[0] = xianhao.toLifeIndex()
        }
        return Array(list.prefix(16))
    }
}

extension WeatherFull {
    func withCity(_ city: WeatherCity) -> WeatherFull {
        guard self.city.id != city.id else { return self }
        var copy = self
        copy = WeatherFull(
            city: city, now: now, hourly: hourly, daily: daily, indices: indices,
            air: air, warnings: warnings, daily30: daily30, yesterday: yesterday,
            lifeTips: lifeTips, lifeIndexes: lifeIndexes, trend40: trend40,
            moreIndexUrl: moreIndexUrl, updateTime: updateTime
        )
        return copy
    }
}
