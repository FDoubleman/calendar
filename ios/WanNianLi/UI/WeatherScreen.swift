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

    init() {
        state = State(city: store.current, data: nil, cities: store.cities)
    }

    /// 拉取天气。`force=false` 且当前城市已有数据时直接复用（与 Android 10 分钟缓存等价）。
    func load(city: WeatherCity? = nil, force: Bool = false) async {
        if let city {
            store.select(city)
            state.city = city
            state.cities = store.cities
        }
        if !force, state.data != nil, state.data?.city.id == state.city.id { return }
        loading = true
        error = nil
        do {
            let data = try await WeatherClient.shared.load(city: state.city)
            state.data = data
            state.cities = store.cities
            WeatherCache.shared.put(WeatherSnapshot(now: data.now, city: data.city))
        } catch {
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
            cityChips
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

    // MARK: - 顶栏

    private var topBar: some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            HStack {
                Button { showCities = true } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "mappin.and.ellipse").font(.system(size: 11))
                        Text(vm.state.city.fullName)
                            .font(.system(size: 15, weight: .medium))
                            .lineLimit(1)
                        ApkIconView(.chevronDown, size: 12)
                    }
                    .foregroundStyle(.white)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("weather.city")

                Spacer()

                if vm.loading {
                    ProgressView().tint(.white).scaleEffect(0.7)
                }
                Button {
                    Task { await vm.locate() }
                } label: {
                    HStack(spacing: 3) {
                        Image(systemName: "location.fill").font(.system(size: 10))
                        Text(vm.locating ? "定位中" : "定位").font(.system(size: 11))
                    }
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8).padding(.vertical, 3)
                    .background(.white.opacity(0.18))
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)
                .disabled(vm.locating)

                if let data {
                    ShareLink(item: shareWeatherText(data)) {
                        HStack(spacing: 4) {
                            ApkIconView(.share, size: 24)
                            Text("分享").font(.system(size: 15)).foregroundStyle(.white)
                        }
                    }
                    .buttonStyle(.plain)
                }

                Button {
                    Task { await vm.load(force: true) }
                } label: {
                    ApkIconView(.refresh, size: 26)
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private var cityChips: some View {
        if vm.state.cities.count > 1 {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(vm.state.cities, id: \.id) { city in
                        Button {
                            Task { await vm.selectCity(city) }
                        } label: {
                            Text(city.name)
                                .font(.system(size: 12, weight: city.id == vm.state.city.id ? .medium : .regular))
                                .foregroundStyle(city.id == vm.state.city.id ? .white : AppColor.textPrimary)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 5)
                                .background(city.id == vm.state.city.id ? AppColor.primary : AppColor.cardBg)
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("weather.chip.\(city.id)")
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
            }
            .background(WeatherPalette.page)
        }
    }

    // MARK: - 内容

    @ViewBuilder
    private var content: some View {
        if let data {
            ScrollView(showsIndicators: false) {
                VStack(spacing: 0) {
                    WeatherHeroView(data: data, anomalies: anomalies, night: night)

                    VStack(spacing: 10) {
                        WeatherRainCard(text: rainCardText(data)) { showRain = true }
                            .accessibilityIdentifier("weather.rain")
                        WeatherLifeTipsView(tips: data.lifeTips) { lifeTip = $0 }
                        todayTomorrow(data)
                        hourlyCard(data.hourly, air: data.air)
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
                    .padding(.horizontal, 12)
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

    // MARK: - 今明

    private func todayTomorrow(_ data: WeatherFull) -> some View {
        HStack(spacing: 10) {
            if let today = data.daily.first { dayCard("今天", today) }
            if data.daily.count > 1 { dayCard("明天", data.daily[1]) }
        }
    }

    private func dayCard(_ label: String, _ day: WeatherDaily) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 4) {
                Text(label).font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                if day.aqi >= 0 {
                    AqiBadgeView(level: day.aqiLevel, label: day.aqiLabel)
                }
                Spacer()
                WeatherIconView(code: day.iconDay, size: 24)
            }
            Text("\(day.tempMax)° / \(day.tempMin)°")
                .font(.system(size: 20, weight: .medium))
            Text(weatherRangeText(day))
                .font(.system(size: 12)).foregroundStyle(AppColor.textSecondary).lineLimit(1)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardStyle()
    }

    // MARK: - 24 小时

    private func hourlyCard(_ hourly: [WeatherHourly], air: WeatherAir?) -> some View {
        let maxTemp = hourly.map(\.temp).max() ?? 0
        let minTemp = hourly.map(\.temp).min() ?? 0
        let itemWidth: CGFloat = 64
        let chartHeight: CGFloat = 158
        return VStack(alignment: .leading, spacing: 3) {
            Text("24小时预报")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(AppColor.textPrimary)
                .padding(.horizontal, 12)
                .padding(.top, 12)

            HStack(alignment: .top, spacing: 0) {
                VStack(alignment: .leading, spacing: 0) {
                    Text("\(maxTemp)°").font(.system(size: 13)).foregroundStyle(Color(hex: 0x333333))
                    Spacer().frame(height: 52)
                    Text("\(minTemp)°").font(.system(size: 13)).foregroundStyle(Color(hex: 0x333333))
                }
                .frame(width: 44, height: chartHeight, alignment: .topLeading)
                .padding(.leading, 10)
                .padding(.top, 2)

                ScrollView(.horizontal, showsIndicators: false) {
                    ZStack(alignment: .topLeading) {
                        Canvas { context, size in
                            let colW = itemWidth
                            let top: CGFloat = 36
                            let bottom: CGFloat = 88
                            let span = max(maxTemp - minTemp, 1)
                            func y(_ temp: Int) -> CGFloat {
                                bottom - CGFloat(temp - minTemp) / CGFloat(span) * (bottom - top)
                            }
                            let points = hourly.enumerated().map { i, item in
                                CGPoint(x: (CGFloat(i) + 0.5) * colW, y: y(item.temp))
                            }
                            guard let first = points.first, let last = points.last else { return }

                            var area = Path()
                            area.move(to: CGPoint(x: first.x, y: bottom))
                            for p in points { area.addLine(to: p) }
                            area.addLine(to: CGPoint(x: last.x, y: bottom))
                            area.closeSubpath()
                            context.fill(area, with: .linearGradient(
                                Gradient(colors: [Color(hex: 0x4FB6F7).opacity(0.20), Color(hex: 0x4FB6F7).opacity(0.0)]),
                                startPoint: CGPoint(x: 0, y: top),
                                endPoint: CGPoint(x: 0, y: bottom)
                            ))

                            var line = Path()
                            line.move(to: first)
                            for i in 1..<points.count {
                                let prev = points[i - 1]
                                let cur = points[i]
                                let midX = (prev.x + cur.x) / 2
                                line.addQuadCurve(to: CGPoint(x: midX, y: (prev.y + cur.y) / 2),
                                                  control: prev)
                                line.addLine(to: cur)
                            }
                            context.stroke(line, with: .color(Color(hex: 0x4FB6F7)), lineWidth: 2)
                            context.fill(Path(ellipseIn: CGRect(x: first.x - 4, y: first.y - 4, width: 8, height: 8)),
                                         with: .color(.white))
                            context.fill(Path(ellipseIn: CGRect(x: first.x - 2.5, y: first.y - 2.5, width: 5, height: 5)),
                                         with: .color(Color(hex: 0x4FB6F7)))
                        }
                        .frame(width: itemWidth * CGFloat(hourly.count), height: chartHeight)

                        Text("\(hourly.first?.hour ?? 0)点 \(hourly.first?.temp ?? 0)°\(hourly.first?.text ?? "")")
                            .font(.system(size: 12))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 5)
                            .background(Color(hex: 0x4FB6F7))
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                            .offset(x: 4, y: 2)

                        ForEach(Array(hourly.enumerated()), id: \.offset) { index, item in
                            if index % 2 == 0 {
                                WeatherIconView(code: item.icon,
                                                night: item.hour >= 19 || item.hour <= 6,
                                                size: 20)
                                    .offset(x: itemWidth * CGFloat(index) + 18, y: 92)
                                Text(String(format: "%02d:00", item.hour))
                                    .font(.system(size: 11))
                                    .foregroundStyle(Color(hex: 0x555555))
                                    .offset(x: itemWidth * CGFloat(index) + 8, y: 138)
                            }
                        }
                    }
                    .frame(width: itemWidth * CGFloat(hourly.count), height: chartHeight)
                }
            }

            if let air {
                HStack(alignment: .bottom, spacing: 0) {
                    Text("空气").font(.system(size: 10)).foregroundStyle(AppColor.textSecondary)
                        .frame(width: 30, alignment: .leading)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(air.category).font(.system(size: 10)).foregroundStyle(aqiColor(level: air.level))
                        HStack(spacing: 0) {
                            ForEach(0..<10, id: \.self) { i in
                                Rectangle().fill(aqiColor(level: air.level).opacity(0.28 + 0.06 * Double(i)))
                            }
                        }
                        .frame(height: 10)
                        .clipShape(RoundedRectangle(cornerRadius: 5, style: .continuous))
                    }
                }
                .padding(.horizontal, 12)
                .padding(.top, 10)
            }

            let currentWind = hourly.first?.windLevel ?? 0
            HStack(spacing: 0) {
                Text("风力").font(.system(size: 10)).foregroundStyle(AppColor.textSecondary)
                    .frame(width: 30, alignment: .leading)
                Text("\(currentWind)级").font(.system(size: 10)).foregroundStyle(AppColor.textSecondary)
                    .frame(width: 26, alignment: .leading)
                HStack(spacing: 2) {
                    ForEach(Array(hourly.enumerated()), id: \.offset) { _, item in
                        Capsule()
                            .fill(Color(hex: 0x4FB6F7).opacity(0.25 + 0.15 * Double(min(item.windLevel, 5))))
                            .frame(width: 8, height: 10)
                    }
                }
            }
            .padding(.horizontal, 12)
            .padding(.top, 8)
            .padding(.bottom, 12)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardStyle()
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
