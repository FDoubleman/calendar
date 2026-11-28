import SwiftUI

@MainActor
final class WeatherViewModel: ObservableObject {
    @Published var state = State()
    @Published var loading = false
    @Published var error: String?

    struct State {
        var city: WeatherCity = .beijing
        var data: WeatherFull?
    }

    func load(city: WeatherCity? = nil, force: Bool = false) async {
        if let city { state.city = city }
        if !force, state.data != nil { return }
        loading = true
        error = nil
        do {
            let data = try await WeatherClient.shared.load(city: state.city)
            state.data = data
            WeatherCache.shared.put(WeatherSnapshot(
                now: data.now,
                city: data.city
            ))
        } catch {
            self.error = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
        }
        loading = false
    }

    func search(_ keyword: String) async -> [WeatherCity] {
        (try? await WeatherClient.shared.searchCity(keyword)) ?? []
    }

    func locate() async {
        loading = true
        error = nil
        do {
            let city = try await LocationProvider.shared.currentCity()
            await load(city: city, force: true)
        } catch {
            self.error = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
            loading = false
        }
    }
}

struct WeatherScreen: View {
    @StateObject private var vm = WeatherViewModel()
    @State private var showSearch = false

    var body: some View {
        VStack(spacing: 0) {
            topBar
            content
        }
        .background(AppColor.pageBg)
        .task { await vm.load() }
        .sheet(isPresented: $showSearch) {
            CitySearchSheet { city in
                showSearch = false
                Task { await vm.load(city: city, force: true) }
            }
        }
    }

    private var topBar: some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            HStack {
                Button { showSearch = true } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "location.fill").font(.system(size: 11))
                        Text(vm.state.city.fullName).font(.system(size: 15, weight: .medium))
                        ApkIconView(.chevronDown)
                    }
                    .foregroundStyle(.white)
                }
                .buttonStyle(.plain)

                Spacer()

                if vm.loading {
                    ProgressView().tint(.white).scaleEffect(0.7)
                }
                Button {
                    Task { await vm.locate() }
                } label: {
                    HStack(spacing: 3) {
                        Image(systemName: "location.fill").font(.system(size: 10))
                        Text("定位").font(.system(size: 11))
                    }
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8).padding(.vertical, 3)
                    .background(.white.opacity(0.18))
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)

                if let data = vm.state.data {
                    // 官方 ivWeatherShare：ic_home_weather_share 30dp +「分享」15sp。
                    ShareLink(item: shareWeatherText(data)) {
                        HStack(spacing: 4) {
                            ApkIconView(.share)
                            Text("分享").font(.system(size: 15)).foregroundStyle(.white)
                        }
                    }
                    .buttonStyle(.plain)
                }

                Button {
                    Task { await vm.load(force: true) }
                } label: {
                    ApkIconView(.refresh)
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private var content: some View {
        if let data = vm.state.data {
            ScrollView(showsIndicators: false) {
                VStack(spacing: 10) {
                    hero(data)
                    if !data.warnings.isEmpty { warningCard(data.warnings) }
                    todayTomorrow(data)
                    hourlyCard(data.hourly, air: data.air)
                    dailyCard(data.daily)
                    if !data.daily30.isEmpty { trendCard(data.daily30) }
                    if !data.indices.isEmpty { indexCard(data.indices) }
                    if let air = data.air { airCard(air) }
                    if let today = data.daily.first { sunMoonCard(today) }
                }
                .padding(.horizontal, 12)
                .padding(.top, 10)
                .padding(.bottom, 90)
            }
        } else if let error = vm.error {
            VStack(spacing: 12) {
                Text("☁️").font(.system(size: 40))
                Text(error).font(.system(size: 14)).foregroundStyle(AppColor.textSecondary)
                Button("重新加载") { Task { await vm.load(force: true) } }
                    .padding(.horizontal, 22).padding(.vertical, 8)
                    .background(AppColor.primary).foregroundStyle(.white)
                    .clipShape(Capsule())
            }
            .frame(maxHeight: .infinity)
        } else {
            ProgressView("正在获取天气…").frame(maxHeight: .infinity)
        }
    }

    // MARK: - 主卡

    private func hero(_ data: WeatherFull) -> some View {
        let night = WeatherIconMap.isNight(data.now.icon)
        let colors: [Color] = night
            ? [Color(hex: 0x2C3E70), Color(hex: 0x1B2447)]
            : [Color(hex: 0x4E9DE6), Color(hex: 0x77BEF0)]
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(data.city.fullName).font(.system(size: 15, weight: .medium))
                    Text("更新于 \(data.now.obsTimeLabel)").font(.system(size: 11)).opacity(0.7)
                }
                Spacer()
                WeatherIconView(code: data.now.icon, night: night, size: 40)
            }
            HStack(alignment: .bottom, spacing: 12) {
                HStack(alignment: .top, spacing: 0) {
                    Text("\(data.now.temp)").font(.system(size: 64, weight: .light))
                    Text("°").font(.system(size: 30)).padding(.top, 6)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(data.now.text).font(.system(size: 18))
                    Text("体感 \(data.now.feelsLike)°").font(.system(size: 12)).opacity(0.8)
                }
                .padding(.bottom, 10)
            }
            HStack {
                miniMetric("风向", data.now.windDir)
                miniMetric("风力", "\(data.now.windScale)级")
                miniMetric("湿度", "\(data.now.humidity)%")
                miniMetric("能见度", "\(data.now.visibility)km")
            }
        }
        .foregroundStyle(.white)
        .padding(16)
        .background(LinearGradient(colors: colors, startPoint: .top, endPoint: .bottom))
        .clipShape(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
    }

    private func miniMetric(_ key: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(key).font(.system(size: 10)).opacity(0.65)
            Text(value).font(.system(size: 12))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func warningCard(_ warnings: [WeatherWarning]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            ForEach(warnings) { w in
                HStack(spacing: 6) {
                    Text("⚠️").font(.system(size: 13))
                    Text(w.title).font(.system(size: 13, weight: .medium)).foregroundStyle(AppColor.jiRed)
                }
                if !w.text.isEmpty {
                    Text(w.text).font(.system(size: 11)).foregroundStyle(AppColor.jiRed.opacity(0.85)).lineLimit(3)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(Color(hex: 0xFDEBEA))
        .clipShape(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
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
            HStack {
                Text(label).font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                Spacer()
                WeatherIconView(code: day.iconDay, size: 24)
            }
            Text("\(day.tempMax)° / \(day.tempMin)°")
                .font(.system(size: 20, weight: .medium))
            Text("\(day.textDay)转\(day.textNight)")
                .font(.system(size: 12)).foregroundStyle(AppColor.textSecondary).lineLimit(1)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardStyle()
    }

    // MARK: - 24 小时

    private func hourlyCard(_ hourly: [WeatherHourly]) -> some View {
        hourlyCard(hourly, air: vm.state.data?.air)
    }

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
                        Text(air.category).font(.system(size: 10)).foregroundStyle(aqiColor(air.level))
                        HStack(spacing: 0) {
                            ForEach(0..<10, id: \.self) { i in
                                Rectangle().fill(aqiColor(air.level).opacity(0.28 + 0.06 * Double(i)))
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
                RoundedRectangle(cornerRadius: 5, style: .continuous)
                    .fill(Color(hex: 0xEDEDED))
                    .frame(height: 10)
            }
            .padding(.horizontal, 12)
            .padding(.top, 8)
            .padding(.bottom, 12)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardStyle()
    }

    // MARK: - 15 日

    private func dailyCard(_ daily: [WeatherDaily]) -> some View {
        let globalMin = daily.map(\.tempMin).min() ?? 0
        let globalMax = daily.map(\.tempMax).max() ?? 1
        let span = max(globalMax - globalMin, 1)
        let columnWidth: CGFloat = 58
        let chartHeight: CGFloat = 196
        return VStack(alignment: .leading, spacing: 8) {
            Text("15日预报").font(.system(size: 14, weight: .medium)).padding(.horizontal, 14)
            ScrollView(.horizontal, showsIndicators: false) {
                ZStack(alignment: .topLeading) {
                    Canvas { context, size in
                        let colW = size.width / CGFloat(daily.count)
                        let top: CGFloat = 64
                        let bottom = size.height - 44
                        func y(_ temp: Int) -> CGFloat {
                            bottom - CGFloat(temp - globalMin) / CGFloat(span) * (bottom - top)
                        }
                        var highPoints: [CGPoint] = []
                        var lowPoints: [CGPoint] = []
                        for (i, day) in daily.enumerated() {
                            let x = (CGFloat(i) + 0.5) * colW
                            highPoints.append(CGPoint(x: x, y: y(day.tempMax)))
                            lowPoints.append(CGPoint(x: x, y: y(day.tempMin)))
                        }
                        func drawSeries(_ points: [CGPoint], _ color: Color) {
                            var path = Path()
                            path.move(to: points[0])
                            for i in 1..<points.count {
                                let prev = points[i - 1]
                                let cur = points[i]
                                let midX = (prev.x + cur.x) / 2
                                path.addQuadCurve(to: CGPoint(x: midX, y: (prev.y + cur.y) / 2),
                                                  control: CGPoint(x: prev.x, y: prev.y))
                                path.addLine(to: cur)
                            }
                            context.stroke(path, with: .color(color), lineWidth: 1.8)
                            for p in points {
                                context.fill(Path(ellipseIn: CGRect(x: p.x - 2, y: p.y - 2, width: 4, height: 4)),
                                             with: .color(color))
                            }
                        }
                        drawSeries(highPoints, Color(hex: 0x44CBFF))
                        drawSeries(lowPoints, Color(hex: 0xFF5454))

                        for (i, day) in daily.enumerated() {
                            context.draw(
                                Text("\(day.tempMax)°").font(.system(size: 10)).foregroundStyle(Color(hex: 0x44CBFF)),
                                at: CGPoint(x: highPoints[i].x, y: highPoints[i].y - 12)
                            )
                            context.draw(
                                Text("\(day.tempMin)°").font(.system(size: 10)).foregroundStyle(Color(hex: 0xFF5454)),
                                at: CGPoint(x: lowPoints[i].x, y: lowPoints[i].y + 12)
                            )
                        }
                    }
                    .frame(width: columnWidth * CGFloat(daily.count), height: chartHeight)

                    HStack(spacing: 0) {
                        ForEach(Array(daily.enumerated()), id: \.element.id) { index, day in
                            VStack(spacing: 2) {
                                Text(index == 0 ? "今天" : String(LunarEngine.weekNames[day.date.dayOfWeek % 7].dropFirst()))
                                    .font(.system(size: 10))
                                    .foregroundStyle(index == 0 ? AppColor.accent : AppColor.textSecondary)
                                Text(String(format: "%02d/%02d", day.date.month, day.date.day))
                                    .font(.system(size: 9)).foregroundStyle(AppColor.textTertiary)
                                WeatherIconView(code: day.iconDay, size: 16)
                                Spacer()
                            }
                            .frame(width: columnWidth)
                        }
                    }
                    .frame(height: chartHeight)
                }
            }
        }
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardStyle()
    }

    // MARK: - 趋势

    /// 未来 30 日趋势（对应 Android `TrendCard`）。
    private func trendCard(_ daily: [WeatherDaily]) -> some View {
        var warmUp = 0, coolDown = 0, wet = 0
        for i in 1..<daily.count {
            let delta = daily[i].tempMax - daily[i - 1].tempMax
            if delta >= 3 { warmUp += 1 }
            if delta <= -3 { coolDown += 1 }
        }
        for d in daily where d.textDay.contains("雨") || d.textDay.contains("雪") { wet += 1 }
        let summary = (warmUp == 0 && coolDown == 0)
            ? "未来 \(daily.count) 天温度平稳"
            : "未来 \(daily.count) 天有 \(warmUp) 次升温、\(coolDown) 次降温"
        let globalMin = daily.map(\.tempMin).min() ?? 0
        let globalMax = daily.map(\.tempMax).max() ?? 1
        let span = max(globalMax - globalMin, 1)

        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("未来 \(daily.count) 日天气").font(.system(size: 14, weight: .medium))
                Spacer()
                Text("开启提醒").font(.system(size: 11)).foregroundStyle(AppColor.accent)
                    .padding(.horizontal, 12).padding(.vertical, 5)
                    .background(AppColor.accent.opacity(0.12)).clipShape(Capsule())
            }
            Text(summary + (wet == 0 ? "，无降水" : "，\(wet) 天有降水"))
                .font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
            HStack(spacing: 16) {
                statBlock("升温", "\(warmUp) 天")
                statBlock("降温", "\(coolDown) 天")
                statBlock("降水", "\(wet) 天")
            }
            Canvas { context, size in
                let slot = size.width / CGFloat(daily.count)
                for (i, day) in daily.enumerated() {
                    let yTop = size.height * (1 - CGFloat(day.tempMax - globalMin) / CGFloat(span))
                    let yBot = size.height * (1 - CGFloat(day.tempMin - globalMin) / CGFloat(span))
                    let rect = CGRect(x: slot * CGFloat(i) + 0.5, y: yTop,
                                      width: max(slot - 1.5, 1), height: max(yBot - yTop, 2))
                    context.fill(Path(roundedRect: rect, cornerRadius: 1),
                                 with: .color(Color(hex: 0x5AA9E6).opacity(0.55)))
                }
            }
            .frame(height: 26)
            .background(Color(hex: 0xF7F7F7))
            .clipShape(RoundedRectangle(cornerRadius: 6))
        }
        .padding(14)
        .cardStyle()
    }

    private func statBlock(_ key: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(key).font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
            Text(value).font(.system(size: 13))
        }
    }

    // MARK: - 生活指数 / 空气 / 日月

    private func indexCard(_ indices: [WeatherIndex]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("生活指数").font(.system(size: 14, weight: .medium)).padding(.horizontal, 14)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 4), spacing: 10) {
                ForEach(indices.prefix(16)) { item in
                    VStack(spacing: 4) {
                        Text(indexEmoji(item.type))
                            .font(.system(size: 17))
                            .frame(width: 38, height: 38)
                            .background(indexColor(item.type).opacity(0.16))
                            .clipShape(Circle())
                        Text(indexShort(item)).font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
                        Text(item.category).font(.system(size: 11)).lineLimit(1)
                    }
                }
            }
            .padding(.horizontal, 10)
        }
        .padding(.vertical, 12)
        .cardStyle()
    }

    private func indexEmoji(_ t: Int) -> String {
        switch t {
        case 1: return "🏃"; case 2: return "🚗"; case 3: return "🧥"; case 4: return "🎣"
        case 5: return "🧴"; case 6: return "🧳"; case 7: return "🌿"; case 8: return "😊"
        case 9: return "🤧"; case 10: return "🌬️"; case 11: return "❄️"; case 12: return "🕶️"
        case 13: return "💄"; case 14: return "👕"; case 15: return "🚦"; case 16: return "🧢"
        default: return "📌"
        }
    }

    private func indexColor(_ type: Int) -> Color {
        switch type {
        case 1, 4: return Color(hex: 0x4CAF50)
        case 2: return Color(hex: 0x42A5F5)
        case 3: return Color(hex: 0xEF6C00)
        case 5, 16: return Color(hex: 0xF9A825)
        case 6: return Color(hex: 0x8E24AA)
        case 7, 9: return Color(hex: 0xE53935)
        case 8: return Color(hex: 0xFF7043)
        case 10: return Color(hex: 0x6D4C41)
        case 11, 12, 13: return Color(hex: 0x00ACC1)
        case 14, 15: return Color(hex: 0x5E35B1)
        default: return AppColor.primary
        }
    }

    private func indexShort(_ item: WeatherIndex) -> String {
        switch item.type {
        case 1: return "运动"; case 2: return "洗车"; case 3: return "穿衣"; case 4: return "钓鱼"
        case 5: return "紫外线"; case 6: return "旅游"; case 7: return "过敏"; case 8: return "舒适度"
        case 9: return "感冒"; case 10: return "污染扩散"; case 11: return "空调"; case 12: return "太阳镜"
        case 13: return "化妆"; case 14: return "晾晒"; case 15: return "交通"; case 16: return "防晒"
        default: return item.name.replacingOccurrences(of: "指数", with: "")
        }
    }

    private func airCard(_ air: WeatherAir) -> some View {
        let color: Color = [Color(hex: 0x4CAF50), Color(hex: 0xCDBB35), Color(hex: 0xE68A2E),
                            Color(hex: 0xD9534F), Color(hex: 0x9B59B6), Color(hex: 0x7B241C)][min(air.level, 5)]
        return VStack(alignment: .leading, spacing: 10) {
            Text("空气质量").font(.system(size: 14, weight: .medium))
            HStack(spacing: 14) {
                Text("\(air.aqi)").font(.system(size: 18, weight: .medium)).foregroundStyle(color)
                    .frame(width: 52, height: 52)
                    .background(color.opacity(0.14))
                    .clipShape(Circle())
                VStack(alignment: .leading, spacing: 2) {
                    Text(air.category).font(.system(size: 15, weight: .medium)).foregroundStyle(color)
                    Text("PM2.5 \(air.pm25)　PM10 \(air.pm10)")
                        .font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
                }
                Spacer()
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func sunMoonCard(_ day: WeatherDaily) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("日出日落 · 月相").font(.system(size: 14, weight: .medium))
            HStack {
                astro("日出", day.sunrise, .sunrise)
                astro("日落", day.sunset, .sunset)
                astro("月升", day.moonrise, .moon)
                astro("月落", day.moonset, .moon)
            }
            HStack(spacing: 12) {
                Text("月相 \(day.moonPhase)").font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                Spacer()
                Text("紫外线 \(day.uvIndex)").font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
                Text("湿度 \(day.humidity)%").font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func astro(_ label: String, _ value: String, _ icon: ApkIcon) -> some View {
        VStack(spacing: 3) {
            ApkIconView(icon)
            Text(label).font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
            Text(value.isEmpty ? "--:--" : value).font(.system(size: 13))
        }
        .frame(maxWidth: .infinity)
    }
}

struct CitySearchSheet: View {
    let onPick: (WeatherCity) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var keyword = ""
    @State private var results: [WeatherCity] = []
    @State private var loading = false

    var body: some View {
        NavigationStack {
            VStack {
                TextField("输入城市名，如「海淀」「上海」", text: $keyword)
                    .textFieldStyle(.roundedBorder)
                    .padding(.horizontal)
                    .onSubmit { Task { await search() } }
                    .onChange(of: keyword) { _, newValue in
                        Task {
                            try? await Task.sleep(nanoseconds: 300_000_000)
                            await search()
                        }
                    }
                List(results, id: \.id) { city in
                    Button {
                        onPick(city)
                    } label: {
                        HStack {
                            Text(city.name)
                            Text(city.adm1).font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
                            Spacer()
                        }
                    }
                }
                .listStyle(.plain)
                .overlay {
                    if loading { ProgressView() }
                }
            }
            .navigationTitle("选择城市")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
        }
    }

    private func search() async {
        guard keyword.count >= 2 else { results = []; return }
        loading = true
        results = await WeatherViewModel().search(keyword)
        loading = false
    }
}


/// AQI 等级配色（与 Android 版一致）。
private func aqiColor(_ level: Int) -> Color {
    switch level {
    case 0: return Color(hex: 0x4CAF50)
    case 1: return Color(hex: 0xCDBB35)
    case 2: return Color(hex: 0xE68A2E)
    case 3: return Color(hex: 0xD9534F)
    case 4: return Color(hex: 0x9B59B6)
    default: return Color(hex: 0x7B241C)
    }
}

private func shareWeatherText(_ data: WeatherFull) -> String {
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
