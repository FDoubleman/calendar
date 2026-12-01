import SwiftUI

/// 天气页插画资源映射（与 Android `WeatherArt` 一致；资源由 APK drawable-nodpi 导入）。
enum WeatherArt {
    static func heroBackground(code: String, night: Bool) -> String {
        guard let c = Int(code) else { return "default_weather_bg" }
        switch c {
        case 100, 150...153:
            return night ? "weather_bg_sunny_night" : "weather_bg_sunny_day"
        case 104:
            return night ? "weather_bg_overcast_night" : "weather_bg_overcast_day"
        case 101...103:
            return night ? "weather_bg_cloudy_night" : "weather_bg_cloudy_day"
        case 503...506:
            return night ? "weather_bg_dust_night" : "weather_bg_dust_day"
        case 500...515:
            return night ? "weather_bg_haze_night" : "weather_bg_haze_day"
        default:
            return "default_weather_bg"
        }
    }

    /// 右侧人物（原版 `spine_anim_view` 的静态替代素材）。
    static let character = "weather_character_xl"

    /// 夜间判断：图标本身是夜间，或当前时间不在日出/日落之间（Android `isNightNow`）。
    static func isNight(now: WeatherNow, day: WeatherDaily?) -> Bool {
        if WeatherIconMap.isNight(now.icon) { return true }
        guard let day else { return false }
        func minutes(_ t: String) -> Int? {
            let p = t.split(separator: ":").compactMap { Int($0) }
            guard p.count == 2 else { return nil }
            return p[0] * 60 + p[1]
        }
        let calendar = Calendar.current
        let hour = calendar.component(.hour, from: Date())
        let minute = calendar.component(.minute, from: Date())
        let nowMin = hour * 60 + minute
        guard let rise = minutes(day.sunrise), let set = minutes(day.sunset) else { return false }
        return nowMin < rise || nowMin > set
    }
}

/// AQI 等级色（原版 `colors.xml:1103-1113`）。
func aqiColor(level: Int) -> Color {
    switch level {
    case 0: return Color(hex: 0x5FC67B)
    case 1: return Color(hex: 0xF0D238)
    case 2: return Color(hex: 0xEC8E5D)
    case 3: return Color(hex: 0xEE8585)
    case 4: return Color(hex: 0xEE5858)
    default: return Color(hex: 0xA352DC)
    }
}

/// 27×17 的 AQI 徽标（原版 `tv_text`）。
struct AqiBadgeView: View {
    let level: Int
    let label: String

    var body: some View {
        Text(label)
            .font(.system(size: 10))
            .foregroundStyle(.white)
            .padding(.horizontal, 4)
            .frame(minWidth: 27, minHeight: 17)
            .background(aqiColor(level: level))
            .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
    }
}

// MARK: - 顶部 Hero

/// 天气 hero（对齐 Android `HeroSection` + `WeatherTopBar`）。
///
/// 结构：固定插画 478.3pt → 大温度 75pt Avenir（x22,y0）→ 天气 20pt + AQI 标签（y80）
/// → 风向风力/湿度 14pt（y112）→ 预警胶囊（y140）→ 降水卡（y318.3）→ 今明卡（y370.3）
/// → 生活提示（y454.3）；右侧人物与语音气泡为固定背景层。
struct WeatherHeroView: View {
    let data: WeatherFull
    let anomalies: [WeatherAnomaly]
    let night: Bool
    /// 点击降水卡 / 生活提示 / 今明卡的联动由外层传入。
    let onRain: () -> Void
    let onLifeTip: (LifeIndexItem) -> Void
    let onDayDetail: (WeatherDaily) -> Void

    @ObservedObject private var audio = TabAudio.shared

    private static let heroImageHeight: CGFloat = 478.3
    private static let heroTotal: CGFloat = 534.3

    private var speechText: String {
        let day = data.daily.first
        var parts = ["今天\(data.now.text)，\(data.now.temp)度"]
        if let day {
            parts.append("最高\(day.tempMax)度，最低\(day.tempMin)度")
        }
        parts.append("\(data.now.windDir)\(data.now.windScale)级")
        parts.append("湿度\(data.now.humidity)%")
        if let air = data.air, air.aqi > 0 {
            parts.append("空气质量\(air.category)，AQI\(air.aqi)")
        }
        return parts.joined(separator: "，") + "。"
    }

    /// 今日温度钳制在当天最低/最高之间（Android `temp.coerceIn(min, max)`）。
    private var temp: Int {
        guard let day = data.daily.first else { return data.now.temp }
        return min(max(data.now.temp, day.tempMin), day.tempMax)
    }

    var body: some View {
        ZStack(alignment: .topLeading) {
            Image(WeatherArt.heroBackground(code: data.now.icon, night: night))
                .resizable()
                .interpolation(.high)
                .scaledToFill()
                .frame(width: UIScreen.main.bounds.width, height: Self.heroImageHeight)
                .clipped()
                .overlay(
                    LinearGradient(
                        colors: [Color.black.opacity(0.18), Color.black.opacity(0.02), Color.black.opacity(0.08)],
                        startPoint: .top, endPoint: .bottom
                    )
                )

            // 人物 + 语音气泡（原版固定背景层，不随卡片滚动）
            Image(WeatherArt.character)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 109, height: 187)
                .offset(x: 217, y: 121)
                .allowsHitTesting(false)

            Button { audio.toggle(speechText) } label: {
                ZStack {
                    Image("weather_icon_qipao")
                        .resizable()
                        .interpolation(.high)
                        .aspectRatio(contentMode: .fit)
                        .frame(width: 40, height: 40)
                    Image("weather_icon_sound")
                        .resizable()
                        .interpolation(.high)
                        .aspectRatio(contentMode: .fit)
                        .frame(width: 24, height: 24)
                }
                .contentShape(Circle())
            }
            .buttonStyle(.plain)
            .offset(x: 305, y: 175)
            .accessibilityLabel(audio.playing ? "停止语音播报" : "语音播报")
            .accessibilityIdentifier("weather.speech")

            // 大温度
            Text("\(temp)°")
                .font(.custom("Avenir-Medium", size: 75))
                .foregroundStyle(.white)
                .shadow(color: Color.black.opacity(0.4), radius: 1, x: 1, y: 1)
                .offset(x: 22, y: -14)

            // 天气 + AQI
            HStack(spacing: 6) {
                Text(data.now.text)
                    .font(.system(size: 20))
                    .foregroundStyle(.white)
                    .shadow(color: Color.black.opacity(0.4), radius: 1, x: 1, y: 1)
                if let air = data.air, air.aqi > 0 {
                    aqiTag(air)
                }
            }
            .offset(x: 22, y: 80)

            // 风向风力 | 湿度
            HStack(spacing: 0) {
                Text("\(data.now.windDir)\(data.now.windScale)级")
                Rectangle()
                    .fill(Color(hex: 0xF7F7F7))
                    .frame(width: 1, height: 10)
                    .padding(.horizontal, 5)
                Text("湿度\(data.now.humidity)%")
            }
            .font(.system(size: 14))
            .foregroundStyle(.white)
            .shadow(color: Color.black.opacity(0.4), radius: 1, x: 1, y: 1)
            .offset(x: 22.57, y: 112)

            // 预警胶囊（最多 2 条）
            if !anomalies.isEmpty {
                VStack(alignment: .leading, spacing: 4) {
                    ForEach(anomalies.prefix(2)) { anomaly in
                        NavigationLink(value: AppRoute.weatherAnomaly(anomaly)) {
                            anomalyPill(anomaly)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .offset(x: 22, y: 140)
            }

            WeatherRainCard(text: rainCardText(data)) { onRain() }
                .padding(.trailing, 20)
                .offset(x: 10, y: 318.3)
                .accessibilityIdentifier("weather.rain")

            todayTomorrow
                .padding(.trailing, 20)
                .offset(x: 10, y: 370.3)

            WeatherLifeTipsView(tips: data.lifeTips) { onLifeTip($0) }
                .padding(.trailing, 20)
                .offset(x: 10, y: 454.3)
        }
        .frame(maxWidth: .infinity)
        .frame(height: Self.heroTotal, alignment: .topLeading)
        .clipped()
    }

    private func aqiTag(_ air: WeatherAir) -> some View {
        Text("\(air.shortLabel) \(air.aqi)")
            .font(.system(size: 11))
            .foregroundStyle(.white)
            .padding(.horizontal, 4.86)
            .frame(minWidth: 30, minHeight: 17)
            .background(aqiColor(level: air.level))
            .clipShape(RoundedRectangle(cornerRadius: 5, style: .continuous))
            .offset(y: 0.86)
    }

    private var todayTomorrow: some View {
        HStack(spacing: 0) {
            if let today = data.daily.first {
                dayHalf("今天", today, air: data.air)
            }
            Rectangle()
                .fill(Color.dynamic(light: 0xF4F4F4, dark: 0x2C2C2C))
                .frame(width: 1, height: 32)
            if data.daily.count > 1 {
                dayHalf("明天", data.daily[1], air: nil)
            }
        }
        .padding(.leading, 12)
        .padding(.trailing, 12)
        .padding(.top, 8)
        .padding(.bottom, 10)
        .frame(height: 74)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    private func dayHalf(_ label: String, _ day: WeatherDaily, air: WeatherAir?) -> some View {
        Button { onDayDetail(day) } label: {
            HStack(alignment: .top, spacing: 0) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 5) {
                        Text(label)
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(AppColor.textPrimary)
                        if let air, air.aqi > 0 {
                            AqiBadgeView(level: air.level, label: air.shortLabel)
                        }
                    }
                    Spacer(minLength: 0)
                    Text("\(day.tempMin)°/\(day.tempMax)°")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(AppColor.textPrimary)
                }
                Spacer(minLength: 0)
                VStack(alignment: .trailing, spacing: 0) {
                    WeatherIconView(code: day.iconDay, size: 30)
                    Spacer(minLength: 0)
                    Text(weatherRangeText(day))
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(AppColor.textPrimary)
                        .lineLimit(1)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .padding(.leading, label == "明天" ? 15 : 0)
        .padding(.trailing, label == "今天" ? 15 : 0)
    }

    private func anomalyPill(_ anomaly: WeatherAnomaly) -> some View {
        HStack(spacing: 3) {
            Image(AnomalyIcon.big(anomaly.icon))
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 22, height: 22)
            Text(anomaly.shortDesc)
                .font(.system(size: 13))
                .foregroundStyle(.white)
                .lineLimit(1)
            Image("weather_icon_arrow1")
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 10, height: 10)
        }
        .padding(.leading, 2)
        .padding(.trailing, 7)
        .frame(height: 26)
        .background(Color.black.opacity(0.2))
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}

// MARK: - 降水卡

struct WeatherRainCard: View {
    let text: String
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 8) {
                Image("weather_img_umb")
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 30, height: 30)
                Text(text)
                    .font(.system(size: 14))
                    .foregroundStyle(AppColor.textPrimary)
                    .lineLimit(1)
                Spacer()
                ApkIconView(.cardMore)
            }
            .padding(.leading, 6)
            .padding(.trailing, 10)
            .frame(height: 42)
            .background(AppColor.cardBg)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

// MARK: - 生活提示

struct WeatherLifeTipsView: View {
    let tips: [LifeIndexItem]
    let onTap: (LifeIndexItem) -> Void

    static let firstColor = Color(hex: 0x19B9F3)
    static let secondColor = Color(hex: 0xFF873D)

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Array(tips.prefix(2).enumerated()), id: \.offset) { index, item in
                Button { onTap(item) } label: {
                    HStack(spacing: 7) {
                        Image(AnomalyIcon.life(item))
                            .resizable()
                            .interpolation(.high)
                            .aspectRatio(contentMode: .fit)
                            .frame(width: 36, height: 36)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(item.displayTitle)
                                .font(.system(size: 14))
                                .foregroundStyle(Color(hex: 0xAAAAAA))
                                .lineLimit(1)
                            Text(item.tipValue)
                                .font(.system(size: 16, weight: .medium))
                                .foregroundStyle(valueColor(index: index, title: item.displayTitle))
                                .lineLimit(1)
                        }
                        Spacer(minLength: 2)
                        Image(systemName: "chevron.right")
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundStyle(Color(hex: 0xC9C9C9))
                            .frame(width: 21, height: 21)
                            .background(Color.white)
                            .clipShape(Circle())
                            .overlay(Circle().stroke(Color(hex: 0xDCE0E7).opacity(0.55), lineWidth: 0.5))
                    }
                    .padding(.horizontal, index == 0 ? 10 : 14)
                    .frame(maxWidth: .infinity)
                    .frame(height: 70)
                    .background(
                        LinearGradient(
                            colors: index == 0
                                ? [AppColor.cardBg, Color(hex: 0xEFF5FE)]
                                : [AppColor.cardBg, Color(hex: 0xFFF8F0)],
                            startPoint: .top, endPoint: .bottom
                        )
                    )
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    private func valueColor(index: Int, title: String) -> Color {
        if index == 0 { return Self.firstColor }
        return (title.contains("雨") || title.contains("伞")) ? Self.secondColor : Self.firstColor
    }
}

// MARK: - 生活服务

struct WeatherLifeServiceCard: View {
    let items: [LifeIndexItem]
    let moreUrl: String
    let onPick: (LifeIndexItem) -> Void

    private let columns = Array(repeating: GridItem(.flexible(), spacing: 0), count: 4)

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("生活服务").font(.system(size: 18, weight: .bold))
                    .foregroundStyle(AppColor.textPrimary)
                Spacer()
                if !moreUrl.isEmpty, let url = URL(string: moreUrl) {
                    Link(destination: url) {
                        HStack(spacing: 1) {
                            Text("更多指数").font(.system(size: 14))
                                .foregroundStyle(AppColor.textTertiary)
                            ApkIconView(.cardMore)
                        }
                    }
                }
            }
            .padding(.top, 12)
            .padding(.horizontal, 12)
            .frame(height: 37)

            LazyVGrid(columns: columns, spacing: 0) {
                ForEach(items.prefix(16)) { item in
                    Button { onPick(item) } label: {
                        VStack(spacing: 2) {
                            Image(AnomalyIcon.life(item))
                                .resizable()
                                .interpolation(.high)
                                .aspectRatio(contentMode: .fit)
                                .frame(width: 36, height: 36)
                                .padding(.top, 9)
                            Text(item.displayValue)
                                .font(.system(size: 14))
                                .foregroundStyle(AppColor.textPrimary)
                                .lineLimit(1)
                                .frame(height: 20)
                            Text(item.gridLabel)
                                .font(.system(size: 12))
                                .foregroundStyle(AppColor.textTertiary)
                                .lineLimit(1)
                                .frame(height: 17)
                        }
                        .frame(maxWidth: .infinity)
                        .frame(height: 95)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("weather.life.\(item.shortName)")
                }
            }
            .padding(.horizontal, 4)
            .padding(.top, 4)
            .padding(.bottom, 3)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }
}

// MARK: - 未来 40 日 / 高级功能

struct WeatherFortyDayCard: View {
    let trend: FortyDayTrend?
    let onRemind: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("未来40日天气").font(.system(size: 18, weight: .bold))
                    .foregroundStyle(AppColor.textPrimary)
                Spacer()
                Button(action: onRemind) {
                    HStack(spacing: 1) {
                        Text("查看详情").font(.system(size: 14))
                            .foregroundStyle(AppColor.textTertiary)
                        ApkIconView(.cardMore)
                    }
                }
                .buttonStyle(.plain)
            }
            .padding(.top, 12)
            .padding(.horizontal, 12)
            .frame(height: 37)

            HStack(spacing: -10) {
                trendPanel(
                    title: "温度趋势",
                    value: trend?.tempText ?? "预计近期气温平稳",
                    colors: [Color.dynamic(light: 0xFDF7EC, dark: 0x2A2418),
                             Color.dynamic(light: 0xFFFBF4, dark: 0x2A2418)],
                    icon: "weather_img_tem",
                    textLeading: 10
                )
                trendPanel(
                    title: "降水趋势",
                    value: trend?.rainText ?? "预计近期无雨水",
                    colors: [Color.dynamic(light: 0xE8F2FF, dark: 0x1A2432),
                             Color.dynamic(light: 0xF4F9FF, dark: 0x1A2432)],
                    icon: "weather_img_umb",
                    textLeading: 32
                )
            }
            .padding(.horizontal, 12)
            .padding(.top, 10)

            Button(action: onRemind) {
                Text("开启提醒")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 49)
                    .background(Color(hex: 0xE0433A))
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 12)
            .padding(.top, 15)
            .padding(.bottom, 12)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    private func trendPanel(
        title: String,
        value: String,
        colors: [Color],
        icon: String,
        textLeading: CGFloat
    ) -> some View {
        ZStack(alignment: .topLeading) {
            LinearGradient(colors: colors, startPoint: .top, endPoint: .bottom)
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.system(size: 12, weight: .bold)).foregroundStyle(AppColor.textSecondary)
                Text(value).font(.system(size: 16, weight: .bold)).foregroundStyle(AppColor.textPrimary)
                    .lineLimit(2)
            }
            .padding(.leading, textLeading)
            .padding(.trailing, 12)
            .padding(.top, 37)
            Image(icon)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 60, height: 60)
                .offset(x: 97, y: 4)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 119)
    }
}

struct WeatherSeniorCard: View {
    let onTap: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 15) {
            HStack(spacing: 5) {
                Text("高级功能").font(.system(size: 18, weight: .bold))
                    .foregroundStyle(AppColor.textPrimary)
                Spacer()
                Image("weather_typhoon_vip_icon")
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 36, height: 16)
                Text("会员专享").font(.system(size: 14, weight: .bold))
                    .foregroundStyle(Color(hex: 0xBA772D))
            }
            HStack(spacing: 10) {
                seniorItem(title: "台风灾害预警", subtitle: "实时追踪台风动态", image: "home_img_tyhphoon")
                seniorItem(title: "天气周报", subtitle: "及时了解一周天气", image: "home_img_weekly_weather")
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    private func seniorItem(title: String, subtitle: String, image: String) -> some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 4) {
                Image(image)
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fill)
                    .frame(maxWidth: .infinity)
                    .frame(height: 109)
                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                Text(title).font(.system(size: 16, weight: .bold))
                    .foregroundStyle(AppColor.textPrimary)
                Text(subtitle).font(.system(size: 14))
                    .foregroundStyle(Color(hex: 0xAAAAAA))
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

struct WeatherSourceFooter: View {
    var body: some View {
        Text("天气信息来自和风天气")
            .font(.system(size: 12))
            .foregroundStyle(Color(hex: 0xD4D4D4))
            .frame(maxWidth: .infinity)
            .padding(.top, 15)
            .padding(.bottom, 8)
    }
}

// MARK: - 弹窗

/// 15 日单日详情（对应 Android `WeatherDayDetailDialog`）。
struct WeatherDayDetailSheet: View {
    let day: WeatherDaily
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 6) {
                Text("\(day.date.month)月\(day.date.day)日")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundStyle(Color(hex: 0x222222))
                if day.aqi >= 0 {
                    AqiBadgeView(level: day.aqiLevel, label: day.aqiLabel)
                }
            }
            .padding(.vertical, 15)

            HStack(alignment: .top, spacing: 12) {
                dayNightColumn(
                    label: "白天",
                    code: day.iconDay,
                    night: false,
                    text: "\(day.textDay.isEmpty ? Weather15Icon.text(day.iconDay) : day.textDay) \(day.tempMax)℃",
                    wind: day.windScale.isEmpty
                        ? "--"
                        : [day.windDir, weatherWindLevelText(day.windScale)].filter { !$0.isEmpty }.joined(separator: " "),
                    astroLabel: "日出",
                    astroValue: day.sunrise
                )
                dayNightColumn(
                    label: "晚上",
                    code: day.iconNight.isEmpty ? day.iconDay : day.iconNight,
                    night: true,
                    text: "\(day.textNight.isEmpty ? Weather15Icon.text(day.iconNight.isEmpty ? day.iconDay : day.iconNight, night: true) : day.textNight) \(day.tempMin)℃",
                    wind: day.windScaleNight.isEmpty
                        ? "--"
                        : [day.windDirNight, weatherWindLevelText(day.windScaleNight)].filter { !$0.isEmpty }.joined(separator: " "),
                    astroLabel: "日落",
                    astroValue: day.sunset
                )
            }
            .padding(.horizontal, 15)
            .padding(.bottom, 20)

            Button { dismiss() } label: {
                Text("好的")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(Color(hex: 0x222222))
                    .frame(maxWidth: .infinity)
                    .frame(height: 51)
                    .background(Color(hex: 0xF0F1F3))
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
        }
        .background(
            LinearGradient(
                colors: [Color(hex: 0xECF6FF), Color.white, Color.white],
                startPoint: .top, endPoint: .bottom
            )
        )
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .padding(.horizontal, 20)
    }

    private func dayNightColumn(
        label: String,
        code: String,
        night: Bool,
        text: String,
        wind: String,
        astroLabel: String,
        astroValue: String
    ) -> some View {
        VStack(spacing: 4) {
            Image(Weather15Icon.name(code, night: night))
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 64, height: 64)
                .padding(.bottom, 8)
            Text(label).font(.system(size: 13)).foregroundStyle(Color(hex: 0x888888))
            Text(text)
                .font(.system(size: 15))
                .foregroundStyle(Color(hex: 0x222222))
                .multilineTextAlignment(.center)
                .lineLimit(2)
            Text(wind)
                .font(.system(size: 11))
                .foregroundStyle(Color(hex: 0x999999))
                .multilineTextAlignment(.center)
                .lineLimit(2)
            if !astroValue.isEmpty {
                Rectangle()
                    .fill(Color(hex: 0xE5E6E8))
                    .frame(width: 24, height: 3)
                    .padding(.top, 8)
                HStack(spacing: 4) {
                    Text(astroLabel).font(.system(size: 12)).foregroundStyle(Color(hex: 0x999999))
                    Text(astroValue).font(.system(size: 12)).foregroundStyle(Color(hex: 0x999999))
                }
                .padding(.top, 6)
            }
        }
        .frame(maxWidth: .infinity)
    }
}

/// 生活指数详情（对应 Android `WeatherLifeDialog`）。
struct WeatherLifeDetailSheet: View {
    let item: LifeIndexItem
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

    private var background: Color { Color(hexString: item.backgroundColor, fallback: 0xE1FFEA) }
    private var buttonColor: Color { Color(hexString: item.buttonColor, fallback: 0x4BD587) }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(item.displayTitle)
                    .font(.system(size: 17, weight: .bold))
                    .foregroundStyle(Color(hex: 0x222222))
                Spacer()
                Button { dismiss() } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(Color(hex: 0x666666))
                        .frame(width: 28, height: 28)
                        .background(Color.white.opacity(0.7))
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 18)
            .padding(.top, 16)

            VStack(spacing: 10) {
                Image(AnomalyIcon.life(item))
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 58, height: 58)
                Text(item.tipValue)
                    .font(.system(size: 24, weight: .bold))
                    .foregroundStyle(Color(hex: 0x222222))
                Text(item.desc.isEmpty ? "暂无详细说明" : item.desc)
                    .font(.system(size: 14))
                    .foregroundStyle(Color(hex: 0x555555))
                    .multilineTextAlignment(.center)
                    .lineSpacing(4)
            }
            .padding(.horizontal, 22)
            .padding(.vertical, 18)

            Button {
                if !item.link.isEmpty, let url = URL(string: item.link) {
                    openURL(url)
                }
                dismiss()
            } label: {
                Text(item.link.isEmpty ? "知道了" : "查看更多")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 46)
                    .background(buttonColor)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 18)
            .padding(.bottom, 18)
        }
        .frame(maxWidth: 320)
        .background(
            LinearGradient(colors: [background, Color.white], startPoint: .top, endPoint: .bottom)
        )
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .padding(.horizontal, 20)
    }
}

/// 分钟级降水（对应 Android `RainDialog`）。
struct WeatherRainDetailSheet: View {
    let hourly: [WeatherHourly]
    let summary: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("分钟级降水").font(.system(size: 17, weight: .bold))
                .foregroundStyle(AppColor.textPrimary)
            Text(summary)
                .font(.system(size: 14))
                .foregroundStyle(AppColor.textSecondary)
            Divider()
            ForEach(hourly.prefix(4)) { hour in
                HStack {
                    Text(String(format: "%02d:00", hour.hour))
                        .font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                    Spacer()
                    Text(hour.text).font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                    Spacer()
                    Text("降水概率 \(hour.pop)%")
                        .font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                }
                .padding(.vertical, 3)
            }
            Button { dismiss() } label: {
                Text("关闭")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 44)
                    .background(AppColor.primary)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
            .padding(.top, 6)
        }
        .padding(20)
    }
}

// MARK: - 城市管理

struct WeatherCitySheet: View {
    let cities: [WeatherCity]
    let current: WeatherCity
    let locating: Bool
    let onLocate: () -> Void
    let onSearch: (String) async -> [WeatherCity]
    let onPickNew: (WeatherCity) -> Void
    let onPickSaved: (WeatherCity) -> Void
    let onRemove: (WeatherCity) -> Void
    let onDismiss: () -> Void

    @State private var keyword = ""
    @State private var results: [WeatherCity] = []
    @State private var searching = false
    @State private var searchTask: Task<Void, Never>?
    @FocusState private var focused: Bool

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Button(action: onLocate) {
                        HStack(spacing: 8) {
                            Text("📍")
                            Text(locating ? "正在定位…" : "定位到当前城市")
                                .foregroundStyle(AppColor.primary)
                        }
                    }
                }

                if cities.count > 1 {
                    Section("已添加") {
                        ForEach(cities.prefix(6), id: \.id) { city in
                            HStack {
                                Button { onPickSaved(city) } label: {
                                    Text(city.fullName)
                                        .foregroundStyle(city.id == current.id ? AppColor.primary : AppColor.textPrimary)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)
                                .accessibilityIdentifier("weather.saved.\(city.id)")
                                Spacer()
                                Button("删除") { onRemove(city) }
                                    .font(.system(size: 12))
                                    .foregroundStyle(AppColor.textTertiary)
                            }
                        }
                    }
                }

                Section("搜索城市") {
                    TextField("输入城市名，如「海淀」「上海」", text: $keyword)
                        .focused($focused)
                        .onChange(of: keyword) { _, value in
                            searchTask?.cancel()
                            guard !value.trimmingCharacters(in: .whitespaces).isEmpty else {
                                results = []
                                searching = false
                                return
                            }
                            searchTask = Task {
                                try? await Task.sleep(nanoseconds: 350_000_000)
                                if Task.isCancelled { return }
                                await MainActor.run { searching = true }
                                let found = await onSearch(value)
                                if Task.isCancelled { return }
                                await MainActor.run {
                                    results = found
                                    searching = false
                                }
                            }
                        }
                    if searching {
                        Text("搜索中…").font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                    } else if results.isEmpty && !keyword.isEmpty {
                        Text("没有找到匹配的城市")
                            .font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                    }
                    ForEach(results, id: \.id) { city in
                        Button { onPickNew(city) } label: {
                            HStack {
                                Text(city.name).foregroundStyle(AppColor.textPrimary)
                                Spacer()
                                Text([city.adm1, city.adm2]
                                    .filter { !$0.isEmpty && $0 != city.name }
                                    .joined(separator: " "))
                                    .font(.system(size: 11))
                                    .foregroundStyle(AppColor.textTertiary)
                            }
                            .frame(maxWidth: .infinity)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("weather.result.\(city.id)")
                    }
                }
            }
            .navigationTitle("选择城市")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("关闭") { onDismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
        .onAppear { focused = true }
    }
}

// MARK: - 异常天气详情

/// 对应 Android `WeatherAnomalyScreen` / 原版 `WeatherAnomalyActivity`。
struct WeatherAnomalyView: View {
    let anomaly: WeatherAnomaly
    @Environment(\.dismiss) private var dismiss

    private let blue = Color(hex: 0x4F9DFF)
    private let white80 = Color.white.opacity(0.8)

    var body: some View {
        VStack(spacing: 0) {
            topBar
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0) {
                    header
                    defenseGrid
                    if !anomaly.weekly.isEmpty {
                        weeklySection
                    }
                    Spacer().frame(height: 32)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .background(blue.ignoresSafeArea())
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .preferredColorScheme(.dark)
    }

    private var topBar: some View {
        ZStack {
            Text("异常天气详情")
                .font(.system(size: 20, weight: .bold))
                .foregroundStyle(.white)
            HStack {
                BackButton { dismiss() }
                Spacer()
            }
        }
        .frame(height: 46)
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 15) {
                Image(AnomalyIcon.big(anomaly.bigIcon))
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 20, height: 20)
                    .clipShape(RoundedRectangle(cornerRadius: 5, style: .continuous))
                Text(anomaly.desc)
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                Spacer()
            }
            .padding(.horizontal, 15)

            Text(anomaly.detail)
                .font(.system(size: 14))
                .foregroundStyle(white80)
                .lineSpacing(7)
                .lineLimit(4)
                .padding(.horizontal, 14)
                .padding(.top, 15)
        }
        .padding(.top, 20)
    }

    private var defenseGrid: some View {
        LazyVGrid(
            columns: Array(repeating: GridItem(.flexible(), spacing: 0), count: 4),
            spacing: 0
        ) {
            ForEach(anomaly.defenses) { item in
                defenseCell(item)
                    .padding(.horizontal, 8.5)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 8.5)
        .padding(.top, 15)
    }

    private func defenseCell(_ item: AnomalyDefense) -> some View {
        VStack(spacing: 13) {
            Text(item.icon)
                .font(.system(size: 20))
                .frame(width: 45, height: 45)
                .background(Color.white.opacity(0.18))
                .clipShape(Circle())
            Text(item.suggests.joined(separator: "\n"))
                .font(.system(size: 13))
                .foregroundStyle(.white)
                .multilineTextAlignment(.center)
                .lineSpacing(4)
                .lineLimit(4)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 138)
        .background(Color.black.opacity(0.07))
        .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
    }

    private var weeklySection: some View {
        VStack(alignment: .leading, spacing: 15) {
            HStack {
                Text("本周其他异常天气")
                    .font(.system(size: 15, weight: .bold))
                    .foregroundStyle(.white)
                Spacer()
                if !anomaly.url.isEmpty, let url = URL(string: anomaly.url) {
                    Link(destination: url) {
                        HStack(spacing: 2) {
                            Text("查看更多").font(.system(size: 13)).foregroundStyle(Color.white.opacity(0.6))
                            Image(systemName: "chevron.right")
                                .font(.system(size: 8))
                                .foregroundStyle(Color.white.opacity(0.6))
                        }
                    }
                }
            }
            .padding(.horizontal, 14)

            LazyVGrid(
                columns: Array(repeating: GridItem(.flexible(), spacing: 0), count: 3),
                spacing: 0
            ) {
                ForEach(anomaly.weekly) { item in
                    weeklyCell(item)
                        .padding(.horizontal, 9)
                }
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 8)
        }
        .padding(.top, 15)
    }

    private func weeklyCell(_ item: WeeklyAnomaly) -> some View {
        VStack(spacing: 2) {
            Image(AnomalyIcon.weekly(item.icon))
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 45, height: 45)
            HStack(alignment: .bottom, spacing: 2) {
                Text("\(item.value)")
                    .font(.system(size: 24, weight: .bold))
                Text("次").font(.system(size: 14))
            }
            .foregroundStyle(.white)
            Text(item.name)
                .font(.system(size: 14))
                .foregroundStyle(.white)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 138)
        .background(Color.black.opacity(0.07))
        .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
    }
}

// MARK: - 天气页主题色

enum WeatherPalette {
    static var page: Color { Color.dynamic(light: 0xF1F1F1, dark: 0x0F0F0F) }
    static var card: Color { AppColor.cardBg }
    static var text: Color { AppColor.textPrimary }
}
