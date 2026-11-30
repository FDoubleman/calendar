import SwiftUI

@MainActor
final class WeatherViewModel: ObservableObject {
    @Published var state = State()
    @Published var loading = false
    @Published var locating = false
    @Published var error: String?

    struct State {
        var city: WeatherCity = .beijing
        var data: WeatherFull?
        var cities: [WeatherCity] = [.beijing]
    }

    private let store = WeatherCityStore.shared
    private let repository = WeatherRepository.shared

    init() {
        let city = store.current
        state = State(city: city, data: repository.cachedSnapshot(city: city), cities: store.cities)
    }

    /// 拉取天气。`force=false` 且当前城市已有数据时直接复用（与 Android 10 分钟缓存等价）。
    func load(city: WeatherCity? = nil, force: Bool = false) async {
        if let city {
            store.select(city)
            state.city = city
            state.cities = store.cities
        }
        if !force, let cached = state.data, cached.city.id == state.city.id {
            // 命中缓存也要把快照发布给日历三小卡（否则冷启动首屏天气卡是「—°」）。
            WeatherCache.shared.put(WeatherSnapshot(now: cached.now, city: cached.city))
            return
        }
        loading = true
        error = nil
        do {
            let data = try await repository.load(city: state.city, force: force)
            state.data = data
            state.cities = store.cities
            WeatherCache.shared.put(WeatherSnapshot(now: data.now, city: data.city))
        } catch {
            // 刷新失败保留旧数据（官方行为），无旧数据时才显示错误页
            if let cached = repository.cachedSnapshot(city: state.city) {
                state.data = cached
            }
            self.error = friendly(error)
        }
        loading = false
    }

    func selectCity(_ city: WeatherCity) async {
        guard city.id != state.city.id || state.data == nil else { return }
        store.select(city)
        state.city = city
        state.cities = store.cities
        state.data = nil
        await load(force: true)
    }

    func pickNewCity(_ city: WeatherCity) async {
        store.add(city)
        await selectCity(city)
    }

    func removeCity(_ city: WeatherCity) {
        store.remove(city)
        state.cities = store.cities
        if state.city.id != store.current.id {
            state.city = store.current
            state.data = nil
            Task { await load(force: true) }
        }
    }

    func search(_ keyword: String) async -> [WeatherCity] {
        (try? await WeatherClient.shared.searchCity(keyword)) ?? []
    }

    func locate() async {
        locating = true
        error = nil
        do {
            let city = try await LocationProvider.shared.currentCity()
            store.locate(city)
            state.city = city
            state.cities = store.cities
            state.data = nil
            await load(force: true)
        } catch {
            self.error = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
        }
        locating = false
    }

    private func friendly(_ error: Error) -> String {
        let raw = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
        if raw.contains("网络") || raw.contains("timeout") || raw.contains("timed out")
            || raw.contains("offline") || raw.contains("Internet") {
            return "网络问题,数据加载失败"
        }
        return raw
    }
}

struct WeatherScreen: View {
    @StateObject private var vm = WeatherViewModel()
    @State private var showCities = false
    @State private var showRain = false
    @State private var showVip = false
    @State private var lifeTip: LifeIndexItem?
    @State private var dayDetail: WeatherDaily?

    private var data: WeatherFull? { vm.state.data }
    private var night: Bool {
        guard let data else { return false }
        return WeatherArt.isNight(now: data.now, day: data.daily.first)
    }
    private var anomalies: [WeatherAnomaly] {
        data.map(WeatherAnomalyBuilder.build) ?? []
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar
            content
        }
        .background(WeatherPalette.page)
        .task { await vm.load() }
        .sheet(isPresented: $showCities) {
            WeatherCitySheet(
                cities: vm.state.cities,
                current: vm.state.city,
                locating: vm.locating,
                onLocate: { Task { await vm.locate() } },
                onSearch: { await vm.search($0) },
                onPickNew: { city in
                    showCities = false
                    Task { await vm.pickNewCity(city) }
                },
                onPickSaved: { city in
                    showCities = false
                    Task { await vm.selectCity(city) }
                },
                onRemove: { vm.removeCity($0) },
                onDismiss: { showCities = false }
            )
        }
        .sheet(item: $lifeTip) { item in
            WeatherLifeDetailSheet(item: item)
                .presentationDetents([.height(360)])
                .presentationDragIndicator(.visible)
        }
        .sheet(item: $dayDetail) { day in
            WeatherDayDetailSheet(day: day)
                .presentationDetents([.height(430)])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $showRain) {
            WeatherRainDetailSheet(
                hourly: data?.hourly ?? [],
                summary: rainCardText(data)
            )
            .presentationDetents([.height(330)])
            .presentationDragIndicator(.visible)
        }
        .alert("会员专享", isPresented: $showVip) {
            Button("知道了", role: .cancel) {}
        } message: {
            Text("台风灾害预警、天气周报为官方会员功能。")
        }
    }

    // MARK: - 顶栏（对齐 Android `WeatherTopBar`）

    private var topBar: some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            VStack(spacing: 0) {
                HStack(spacing: 0) {
                    Button { showCities = true } label: {
                        HStack(spacing: 9) {
                            Image("weather_icon_tianjia")
                                .resizable()
                                .interpolation(.high)
                                .aspectRatio(contentMode: .fit)
                                .frame(width: 14, height: 14)
                            Text(vm.state.city.fullName)
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(.white)
                                .lineLimit(1)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("weather.city")

                    if vm.locating {
                        ProgressView().tint(.white).scaleEffect(0.6)
                    }

                    if let data = vm.state.data {
                        ShareLink(item: shareWeatherText(data)) {
                            HStack(spacing: 2) {
                                ApkIconView(.share, size: 30)
                                Text("分享")
                                    .font(.system(size: 15))
                                    .foregroundStyle(.white)
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }
                .frame(height: 34)
                .padding(.horizontal, 14)

                // 多城市指示点（原版 `weather_top_view`：选中 6pt、其它 4pt）
                if vm.state.cities.count > 1 {
                    HStack(spacing: 6) {
                        ForEach(vm.state.cities, id: \.id) { city in
                            Button {
                                Task { await vm.selectCity(city) }
                            } label: {
                                Circle()
                                    .fill(city.id == vm.state.city.id ? Color.white : Color.white.opacity(0.5))
                                    .frame(width: city.id == vm.state.city.id ? 6 : 4,
                                           height: city.id == vm.state.city.id ? 6 : 4)
                                    .frame(width: 14, height: 8)
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(city.name)
                            .accessibilityIdentifier("weather.dot.\(city.id)")
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.leading, 40)
                    .frame(height: 8)
                } else {
                    Spacer().frame(height: 8)
                }
                Spacer().frame(height: 4)
            }
        }
    }

    // MARK: - 内容

    @ViewBuilder
    private var content: some View {
        if let data {
            ScrollView(showsIndicators: false) {
                VStack(spacing: 0) {
                    WeatherHeroView(
                        data: data,
                        anomalies: anomalies,
                        night: night,
                        onRain: { showRain = true },
                        onLifeTip: { lifeTip = $0 },
                        onDayDetail: { dayDetail = $0 }
                    )

                    VStack(spacing: 10) {
                        WeatherHourlyCard(snapshot: data)
                        daily15Card(data)
                        WeatherFortyDayCard(trend: data.trend40) { showVip = true }
                        WeatherSeniorCard { showVip = true }
                        WeatherLifeServiceCard(items: data.lifeIndexes, moreUrl: data.moreIndexUrl) {
                            lifeTip = $0
                        }
                        .accessibilityIdentifier("weather.lifeService")
                        sunMoonCard(data.daily.first)
                        airCard(data.air)
                        WeatherSourceFooter()
                    }
                    .padding(.horizontal, 10)
                    .padding(.top, 10)
                    .padding(.bottom, 20)
                }
            }
            .refreshable { await vm.load(force: true) }
            .overlay(alignment: .top) {
                if let error = vm.error {
                    Button {
                        Task { await vm.load(force: true) }
                    } label: {
                        Text("\(error)，点击重试")
                            .font(.system(size: 12))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(Color(hex: 0x333333).opacity(0.8))
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                    .padding(.top, 8)
                }
            }
        } else if let error = vm.error {
            VStack(spacing: 12) {
                Image("img_weather_empty")
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 102, height: 58)
                Text(error).font(.system(size: 16)).foregroundStyle(Color(hex: 0x999999))
                Button {
                    Task { await vm.load(force: true) }
                } label: {
                    Text("重新加载")
                        .font(.system(size: 17))
                        .foregroundStyle(.white)
                        .frame(width: 120, height: 40)
                        .background(AppColor.primary)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Color(hex: 0xF4F5F7))
        } else {
            VStack(spacing: 12) {
                ProgressView()
                Text("正在获取天气…")
                    .font(.system(size: 13))
                    .foregroundStyle(AppColor.textSecondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    // MARK: - 15 日

    private func daily15Card(_ data: WeatherFull) -> some View {
        let days = ([data.yesterday].compactMap { $0 } + data.daily)
        let today = SolarDate.today
        return VStack(alignment: .leading, spacing: 0) {
            Text("15日预报")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(AppColor.textPrimary)
                .padding(.leading, 12)
                .padding(.top, 12)
                .padding(.bottom, 8)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 0) {
                    ForEach(days) { day in
                        Button { dayDetail = day } label: {
                            dayColumn(day, today: today)
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("weather.day.\(day.date.description)")
                        .frame(width: 62)
                    }
                }
                .padding(.horizontal, 4)
            }
            .padding(.bottom, 12)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardStyle()
    }

    private func dayColumn(_ day: WeatherDaily, today: SolarDate) -> some View {
        let diff = day.date.epochDay - today.epochDay
        let label: String
        switch diff {
        case -1: label = "昨天"
        case 0: label = "今天"
        case 1: label = "明天"
        default: label = String(LunarEngine.weekNames[day.date.dayOfWeek % 7].dropFirst())
        }
        let isToday = diff == 0
        let holiday = FestivalRepository.shared.holidayStatusOf(day.date)
        let lunar = LunarEngine.dayOf(day.date).lunarDisplay
        return VStack(spacing: 3) {
            Text(label)
                .font(.system(size: 11, weight: isToday ? .medium : .regular))
                .foregroundStyle(isToday ? AppColor.primary : (diff < 0 ? AppColor.textTertiary : AppColor.textSecondary))
            Text(lunar)
                .font(.system(size: 9))
                .foregroundStyle(AppColor.textTertiary)
                .lineLimit(1)
            HStack(spacing: 2) {
                Text(String(format: "%02d/%02d", day.date.month, day.date.day))
                    .font(.system(size: 9))
                    .foregroundStyle(AppColor.textTertiary)
                if let holiday {
                    Text(holiday == .rest ? "休" : "班")
                        .font(.system(size: 7))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 1.5)
                        .background(holiday == .rest ? Color(hex: 0x24A44F) : AppColor.primary)
                        .clipShape(RoundedRectangle(cornerRadius: 2))
                }
            }
            WeatherIconView(code: day.iconDay, size: 20)
                .padding(.vertical, 2)
            Text("\(day.tempMax)°")
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(Color(hex: 0x44CBFF))
            Text("\(day.tempMin)°")
                .font(.system(size: 12))
                .foregroundStyle(Color(hex: 0xFF5454))
            if day.aqi >= 0 {
                AqiBadgeView(level: day.aqiLevel, label: day.aqiLabel)
            }
            Text(day.windScale.isEmpty ? "--" : "\(day.windDir)\(day.windScale)级")
                .font(.system(size: 8))
                .foregroundStyle(AppColor.textTertiary)
                .lineLimit(1)
                .frame(height: 12)
        }
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity)
        .background {
            if isToday {
                LinearGradient(
                    colors: [Color(hex: 0xEAF9FF), Color(hex: 0xF4FCFF), AppColor.cardBg],
                    startPoint: .top, endPoint: .bottom
                )
                .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
            }
        }
        .contentShape(Rectangle())
    }

    // MARK: - 日月

    private func sunMoonCard(_ day: WeatherDaily?) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("日出日落·月相")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(AppColor.textPrimary)
                .padding(.leading, 12)
                .padding(.top, 12)
            if let day {
                HStack(spacing: 0) {
                    astroCell("日出", day.sunrise, icon: "home_icon_richu")
                    astroCell("日落", day.sunset, icon: "home_icon_riluo")
                    astroCell("昼长", dayLength(day.sunrise, day.sunset), icon: "home_icon_zouchang")
                }
                .padding(.horizontal, 12)
                .padding(.top, 12)
                HStack(spacing: 0) {
                    astroCell("月出", day.moonrise, icon: "home_icon_yuechu")
                    astroCell("月落", day.moonset, icon: "home_icon_yueluo")
                    astroCell("月相", day.moonPhase, icon: "home_icon_yuexiang")
                }
                .padding(.horizontal, 12)
                .padding(.top, 12)
                HStack(spacing: 12) {
                    Text("紫外线 \(day.uvIndex)").font(.system(size: 11))
                    Text("湿度 \(day.humidity)%").font(.system(size: 11))
                    Spacer()
                }
                .foregroundStyle(AppColor.textSecondary)
                .padding(.horizontal, 14)
                .padding(.top, 8)
            }
            Spacer().frame(height: 12)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardStyle()
    }

    private func astroCell(_ label: String, _ value: String, icon: String) -> some View {
        HStack(spacing: 6) {
            Image(icon)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 28, height: 28)
            VStack(alignment: .leading, spacing: 1) {
                Text(label).font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
                Text(value.isEmpty ? "--:--" : value)
                    .font(.system(size: 13))
                    .foregroundStyle(AppColor.textPrimary)
                    .lineLimit(1)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity)
    }

    private func dayLength(_ sunrise: String, _ sunset: String) -> String {
        func minutes(_ t: String) -> Int? {
            let p = t.split(separator: ":").compactMap { Int($0) }
            guard p.count == 2 else { return nil }
            return p[0] * 60 + p[1]
        }
        guard let rise = minutes(sunrise), let set = minutes(sunset), set > rise else { return "--" }
        let diff = set - rise
        return "\(diff / 60)时\(diff % 60)分"
    }

    private func airCard(_ air: WeatherAir?) -> some View {
        Group {
            if let air {
                let color = aqiColor(level: air.level)
                VStack(alignment: .leading, spacing: 10) {
                    Text("空气质量").font(.system(size: 18, weight: .bold))
                        .foregroundStyle(AppColor.textPrimary)
                    HStack(spacing: 14) {
                        Text("\(air.aqi)").font(.system(size: 18, weight: .medium)).foregroundStyle(color)
                            .frame(width: 52, height: 52)
                            .background(color.opacity(0.14))
                            .clipShape(Circle())
                        VStack(alignment: .leading, spacing: 2) {
                            Text(air.category).font(.system(size: 15, weight: .medium)).foregroundStyle(color)
                            Text("PM2.5 \(air.pm25)　PM10 \(air.pm10)")
                                .font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
                            if !air.primary.isEmpty {
                                Text("首要污染物 \(air.primary)")
                                    .font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
                            }
                        }
                        Spacer()
                    }
                }
                .padding(14)
                .cardStyle()
            }
        }
    }
}

// MARK: - 工具

/// AQI 数值 → 等级（0 优 … 5 严重）；-1 表示无数据。
func aqiLevelOf(_ aqi: Int) -> Int {
    guard aqi >= 0 else { return 0 }
    if aqi <= 50 { return 0 }
    if aqi <= 100 { return 1 }
    if aqi <= 150 { return 2 }
    if aqi <= 200 { return 3 }
    if aqi <= 300 { return 4 }
    return 5
}

func weatherRangeText(_ day: WeatherDaily) -> String {
    if day.textDay == day.textNight { return day.textDay }
    return day.textDay + "转" + day.textNight
}

func rainCardText(_ data: WeatherFull?) -> String {
    guard let data else { return "暂无降水数据" }
    let next = data.hourly.prefix(2)
    if next.contains(where: { $0.text.contains("雪") }) {
        return "未来两小时有雪，出门注意防滑"
    }
    if next.contains(where: { $0.text.contains("雨") || $0.pop >= 40 }) {
        return "未来两小时可能下雨，出门记得带伞"
    }
    return "未来两小时不会下雨，放心出门吧"
}

func shareWeatherText(_ data: WeatherFull) -> String {
    var s = "【\(data.city.fullName)】\(data.now.temp)° \(data.now.text)\n"
    s += "\(data.now.windDir)\(data.now.windScale)级　湿度\(data.now.humidity)%　能见度\(data.now.visibility)km\n"
    if let today = data.daily.first {
        s += "今天 \(today.tempMax)°/\(today.tempMin)° \(today.textDay)转\(today.textNight)\n"
    }
    if data.daily.count > 1 {
        let t = data.daily[1]
        s += "明天 \(t.tempMax)°/\(t.tempMin)° \(t.textDay)转\(t.textNight)\n"
    }
    s += "—— 来自「万年历」"
    return s
}
