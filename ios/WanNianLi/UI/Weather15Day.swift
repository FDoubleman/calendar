import SwiftUI

/// 天气「15日预报」卡（对齐 iPhone 原版 `25° 15日预报` 模块）。
///
/// 基准：用户 iPhone 原版截图（402pt 宽屏、1.552px/pt）。卡片横向按 6 等分列宽铺满，
/// 每列纵向 11 行：星期 / 农历或节日 / 公历日期 / 白天图标 / 白天天气 / 双温曲线 /
/// 夜间天气 / 夜间图标 / 风向 / 风力 / AQI。内容横向可滑动，点击任意一天弹出单日详情。
struct Weather15DayCard: View {
    let data: WeatherFull
    let onSelect: (WeatherDaily) -> Void

    private var days: [WeatherDaily] {
        Array(([data.yesterday].compactMap { $0 } + data.daily).prefix(16))
    }

    private var today: SolarDate { SolarDate.today }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("15日预报")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(AppColor.textPrimary)
                .padding(.leading, Weather15Metrics.titleLeading)
                .padding(.top, Weather15Metrics.titleTop)
                .frame(maxWidth: .infinity, alignment: .leading)
                .frame(height: Weather15Metrics.headerHeight, alignment: .top)
                .accessibilityIdentifier("weather.daily15.title")

            GeometryReader { proxy in
                let columnWidth = max(1, proxy.size.width / CGFloat(Weather15Metrics.columnsPerPage))
                let contentWidth = columnWidth * CGFloat(days.count)

                ScrollView(.horizontal, showsIndicators: false) {
                    ZStack(alignment: .topLeading) {
                        HStack(alignment: .top, spacing: 0) {
                            ForEach(days) { day in
                                Button {
                                    onSelect(day)
                                } label: {
                                    Weather15DayColumn(
                                        day: day,
                                        today: today,
                                        width: columnWidth
                                    )
                                }
                                .buttonStyle(.plain)
                                .frame(width: columnWidth, height: Weather15Metrics.columnHeight)
                                .accessibilityIdentifier("weather.day.\(day.date.description)")
                            }
                        }
                        .frame(width: contentWidth, height: Weather15Metrics.columnHeight, alignment: .topLeading)

                        Weather15TrendChart(days: days, columnWidth: columnWidth)
                            .frame(width: contentWidth, height: Weather15Metrics.columnHeight)
                            .allowsHitTesting(false)
                            .accessibilityHidden(true)
                    }
                    .frame(width: contentWidth, height: Weather15Metrics.columnHeight, alignment: .topLeading)
                }
                .accessibilityIdentifier("weather.daily15.scroll")
            }
            .frame(height: Weather15Metrics.columnHeight)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: Weather15Metrics.cardRadius, style: .continuous))
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("weather.daily15")
    }
}

// MARK: - 列

private struct Weather15DayColumn: View {
    let day: WeatherDaily
    let today: SolarDate
    let width: CGFloat

    private var dayDiff: Int { day.date.epochDay - today.epochDay }
    private var isToday: Bool { dayDiff == 0 }
    private var isPast: Bool { dayDiff < 0 }

    private var weekday: String {
        switch dayDiff {
        case -1: return "昨天"
        case 0: return "今天"
        case 1: return "明天"
        default: return LunarEngine.weekNames[day.date.dayOfWeek % 7]
        }
    }

    private var secondaryLabel: String {
        FestivalRepository.shared.labelOf(LunarEngine.dayOf(day.date)).text
    }

    private var holiday: HolidayStatus? {
        FestivalRepository.shared.holidayStatusOf(day.date)
    }

    private var primaryColor: Color {
        isPast ? Color.dynamic(light: 0xADADAD, dark: 0x7D7D7D) : AppColor.textPrimary
    }

    private var secondaryColor: Color {
        isPast ? Color.dynamic(light: 0xC4C4C4, dark: 0x666666) : AppColor.textSecondary
    }

    private var dayText: String {
        day.textDay.isEmpty ? Weather15Icon.text(day.iconDay, night: false) : day.textDay
    }

    private var nightText: String {
        let raw = day.textNight.isEmpty ? day.textDay : day.textNight
        return raw.isEmpty ? Weather15Icon.text(day.iconNight.isEmpty ? day.iconDay : day.iconNight, night: true) : raw
    }

    private var windLevel: String { weatherWindLevelText(day.windScale) }

    var body: some View {
        ZStack(alignment: .top) {
            if isToday {
                RoundedRectangle(cornerRadius: Weather15Metrics.todayRadius, style: .continuous)
                    .fill(todayGradient)
                    .frame(width: width, height: Weather15Metrics.columnHeight)
            }

            Text(weekday)
                .font(.system(size: 16, weight: .regular))
                .foregroundStyle(primaryColor)
                .frame(width: width - 2, height: 20)
                .position(x: width / 2, y: Weather15Metrics.weekdayY)

            Text(secondaryLabel)
                .font(.system(size: 13))
                .foregroundStyle(secondaryColor)
                .lineLimit(1)
                .minimumScaleFactor(0.78)
                .frame(width: width - 2, height: 17)
                .position(x: width / 2, y: Weather15Metrics.lunarY)

            dateLabel
                .position(x: width / 2, y: Weather15Metrics.dateY)

            Image(Weather15Icon.name(day.iconDay, night: false))
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: Weather15Metrics.iconSize, height: Weather15Metrics.iconSize)
                .opacity(isPast ? 0.52 : 1)
                .position(x: width / 2, y: Weather15Metrics.dayIconY)

            Text(dayText)
                .font(.system(size: 15, weight: .regular))
                .foregroundStyle(primaryColor)
                .lineLimit(1)
                .minimumScaleFactor(0.72)
                .frame(width: width - 1, height: 21)
                .position(x: width / 2, y: Weather15Metrics.dayTextY)

            Image(Weather15Icon.name(day.iconNight, night: true))
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: Weather15Metrics.iconSize, height: Weather15Metrics.iconSize)
                .opacity(isPast ? 0.52 : 1)
                .position(x: width / 2, y: Weather15Metrics.nightIconY)

            Text(nightText)
                .font(.system(size: 15, weight: .regular))
                .foregroundStyle(primaryColor)
                .lineLimit(1)
                .minimumScaleFactor(0.72)
                .frame(width: width - 1, height: 21)
                .position(x: width / 2, y: Weather15Metrics.nightTextY)

            Text(day.windDir.isEmpty ? "风向不定" : day.windDir)
                .font(.system(size: 13))
                .foregroundStyle(secondaryColor)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
                .frame(width: width - 1, height: 15)
                .position(x: width / 2, y: Weather15Metrics.windDirY)

            Text(windLevel)
                .font(.system(size: 13))
                .foregroundStyle(secondaryColor)
                .lineLimit(1)
                .frame(width: width - 1, height: 15)
                .position(x: width / 2, y: Weather15Metrics.windScaleY)

            if day.aqi >= 0 {
                Weather15AqiBadge(level: day.aqiLevel, text: day.aqiLabel)
                    .opacity(isPast ? 0.38 : 1)
                    .position(x: width / 2, y: Weather15Metrics.aqiY)
            }
        }
        .frame(width: width, height: Weather15Metrics.columnHeight)
        .contentShape(Rectangle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(weekday)，\(secondaryLabel)，\(dayText)，\(day.tempMax)度到\(day.tempMin)度")
    }

    private var todayGradient: LinearGradient {
        LinearGradient(
            stops: [
                .init(color: Color.dynamic(light: 0xE9F9FF, dark: 0x15323D), location: 0),
                .init(color: Color.dynamic(light: 0xF1FBFF, dark: 0x13282F), location: 0.42),
                .init(color: Color.dynamic(light: 0xFFFFFF, dark: 0x1E1E1E), location: 1),
            ],
            startPoint: .top,
            endPoint: .bottom
        )
    }

    private var dateLabel: some View {
        HStack(spacing: 2) {
            Text(String(format: "%02d/%02d", day.date.month, day.date.day))
                .font(.system(size: 14))
                .foregroundStyle(secondaryColor)
                .lineLimit(1)
            if let holiday {
                Text(holiday == .rest ? "休" : "班")
                    .font(.system(size: 8, weight: .medium))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 2)
                    .frame(height: 11)
                    .background(holiday == .rest ? AppColor.festivalGreen : AppColor.primary)
                    .clipShape(RoundedRectangle(cornerRadius: 2, style: .continuous))
            }
        }
        .frame(height: 18)
    }
}

// MARK: - 温度曲线

private struct Weather15TrendChart: View {
    let days: [WeatherDaily]
    let columnWidth: CGFloat

    private var maxHigh: Int { days.map(\.tempMax).max() ?? 1 }
    private var minLow: Int { days.map(\.tempMin).min() ?? 0 }

    var body: some View {
        Canvas(rendersAsynchronously: false) { context, _ in
            guard days.count > 0 else { return }
            let high = points(temp: \.tempMax)
            let low = points(temp: \.tempMin)
            let fadedFirst = isYesterday(0)
            stroke(high, color: Weather15Palette.high, fadedFirst: fadedFirst, in: &context)
            stroke(low, color: Weather15Palette.low, fadedFirst: fadedFirst, in: &context)

            for (index, point) in high.enumerated() {
                drawPoint(
                    at: point,
                    color: Weather15Palette.high.opacity(index == 0 && fadedFirst ? 0.5 : 1),
                    in: &context
                )
                drawLabel(
                    "\(days[index].tempMax)°",
                    at: CGPoint(x: point.x, y: point.y - Weather15Metrics.tempLabelOffset),
                    historical: index == 0 && fadedFirst,
                    in: &context
                )
            }

            for (index, point) in low.enumerated() {
                drawPoint(
                    at: point,
                    color: Weather15Palette.low.opacity(index == 0 && fadedFirst ? 0.5 : 1),
                    in: &context
                )
                drawLabel(
                    "\(days[index].tempMin)°",
                    at: CGPoint(x: point.x, y: point.y + Weather15Metrics.tempLabelOffset),
                    historical: index == 0 && fadedFirst,
                    in: &context
                )
            }
        }
    }

    private func isYesterday(_ index: Int) -> Bool {
        guard index == 0, let first = days.first else { return false }
        return first.date.epochDay == SolarDate.today.epochDay - 1
    }

    private func points(temp: KeyPath<WeatherDaily, Int>) -> [CGPoint] {
        let span = max(1, maxHigh - minLow)
        let top = Weather15Metrics.chartMaxY
        let bottom = Weather15Metrics.chartMinY
        return days.enumerated().map { index, day in
            let value = day[keyPath: temp]
            let ratio = CGFloat(maxHigh - value) / CGFloat(span)
            return CGPoint(
                x: columnWidth * (CGFloat(index) + 0.5),
                y: top + (bottom - top) * ratio
            )
        }
    }

    private func stroke(_ points: [CGPoint], color: Color, fadedFirst: Bool, in context: inout GraphicsContext) {
        guard points.count > 0 else { return }
        let style = StrokeStyle(lineWidth: Weather15Metrics.lineWidth, lineCap: .round, lineJoin: .round)
        guard points.count > 1 else {
            var dot = Path()
            dot.move(to: points[0])
            context.stroke(dot, with: .color(color), style: style)
            return
        }

        // 原版把「昨天」及更早的线段画成 50% 透明；今天之后恢复实色。
        let solidStart = fadedFirst ? 1 : 0
        if fadedFirst {
            context.stroke(
                segment(points, index: 0),
                with: .color(color.opacity(0.5)),
                style: style
            )
        }

        var path = Path()
        path.move(to: points[solidStart])
        if solidStart < points.count - 1 {
            for index in solidStart..<(points.count - 1) {
                appendCurve(points, index: index, to: &path)
            }
        }
        context.stroke(path, with: .color(color), style: style)
    }

    /// 单段三次贝塞尔（取相邻点计算 Catmull-Rom 控制点）。
    private func segment(_ points: [CGPoint], index: Int) -> Path {
        var path = Path()
        path.move(to: points[index])
        appendCurve(points, index: index, to: &path)
        return path
    }

    private func appendCurve(_ points: [CGPoint], index: Int, to path: inout Path) {
        let p0 = points[max(0, index - 1)]
        let p1 = points[index]
        let p2 = points[index + 1]
        let p3 = points[min(points.count - 1, index + 2)]
        let c1 = CGPoint(
            x: p1.x + (p2.x - p0.x) / 6,
            y: p1.y + (p2.y - p0.y) / 6
        )
        let c2 = CGPoint(
            x: p2.x - (p3.x - p1.x) / 6,
            y: p2.y - (p3.y - p1.y) / 6
        )
        path.addCurve(to: p2, control1: c1, control2: c2)
    }

    private func drawPoint(at point: CGPoint, color: Color, in context: inout GraphicsContext) {
        context.fill(
            Path(ellipseIn: CGRect(x: point.x - 6.6, y: point.y - 6.6, width: 13.2, height: 13.2)),
            with: .color(color.opacity(0.14))
        )
        context.fill(
            Path(ellipseIn: CGRect(x: point.x - 5.2, y: point.y - 5.2, width: 10.4, height: 10.4)),
            with: .color(Color.white)
        )
        context.fill(
            Path(ellipseIn: CGRect(x: point.x - 3.8, y: point.y - 3.8, width: 7.6, height: 7.6)),
            with: .color(color)
        )
    }

    private func drawLabel(
        _ text: String,
        at center: CGPoint,
        historical: Bool,
        in context: inout GraphicsContext
    ) {
        let label = Text(text)
            .font(.system(size: 16, weight: .semibold))
            .foregroundColor(
                historical
                    ? Color.dynamic(light: 0x8C8C8C, dark: 0x8C8C8C)
                    : Color.dynamic(light: 0x333333, dark: 0xE4E4E4)
            )
        context.draw(label, at: center, anchor: .center)
    }
}

// MARK: - 尺寸 / 配色 / 图标

enum Weather15Metrics {
    static let cardRadius: CGFloat = 12
    static let columnsPerPage: CGFloat = 6
    static let headerHeight: CGFloat = 44.5
    static let columnHeight: CGFloat = 417
    static let titleLeading: CGFloat = 11
    static let titleTop: CGFloat = 9

    static let todayRadius: CGFloat = 9
    static let iconSize: CGFloat = 24

    static let weekdayY: CGFloat = 16.5
    static let lunarY: CGFloat = 39.5
    static let dateY: CGFloat = 63
    static let dayIconY: CGFloat = 91.5
    static let dayTextY: CGFloat = 123
    static let nightTextY: CGFloat = 297.5
    static let nightIconY: CGFloat = 323.5
    static let windDirY: CGFloat = 360.5
    static let windScaleY: CGFloat = 375.5
    static let aqiY: CGFloat = 399

    /// 全窗口最高温 / 最低温对应的曲线纵坐标（列内 pt）。
    static let chartMaxY: CGFloat = 169.5
    static let chartMinY: CGFloat = 230.5
    static let tempLabelOffset: CGFloat = 17
    static let lineWidth: CGFloat = 2
}

private enum Weather15Palette {
    static let high = Color(hex: 0x55C9F7)
    static let low = Color(hex: 0xFF5A5A)
}

/// 「1-3」「2」「3-4」→ 原版单值风力文案「1级 / 2级 / 3级」。
func weatherWindLevelText(_ raw: String) -> String {
    let digits = raw.split(whereSeparator: { !$0.isNumber })
    if let first = digits.first { return "\(first)级" }
    return raw.isEmpty ? "--" : "\(raw)级"
}

struct Weather15AqiBadge: View {
    let level: Int
    let text: String

    var body: some View {
        Text(text)
            .font(.system(size: 10, weight: .medium))
            .foregroundStyle(.white)
            .lineLimit(1)
            .frame(width: 27, height: 16.5)
            .background(aqiColor(level: level))
            .clipShape(RoundedRectangle(cornerRadius: 4, style: .continuous))
    }
}

/// 15 日卡使用原版新一套彩色天气图标（`new_weather_*`），与天气页其它位置
/// 的 `icon_weather_calendar_*` 属于两套资源；本卡按截图逐项对应。
enum Weather15Icon {
    /// 历史天气接口在免费套餐下可能不返回 `textDay/textNight`，这里按图标码补文案，
    /// 避免「昨天」列出现「--」。
    static func text(_ code: String, night: Bool = false) -> String {
        guard let c = Int(code) else { return "--" }
        switch c {
        case 100, 150: return "晴"
        case 101, 102, 103, 151, 152, 153: return "多云"
        case 104, 154: return "阴"
        case 300, 301: return "阵雨"
        case 302, 303, 304: return "雷阵雨"
        case 305, 309: return "小雨"
        case 306: return "中雨"
        case 307, 308, 310, 311, 312: return "大雨"
        case 313: return "冻雨"
        case 400: return "小雪"
        case 401: return "中雪"
        case 402...499: return "大雪"
        case 500: return "薄雾"
        case 501: return "雾"
        case 502: return "霾"
        case 503: return "扬沙"
        case 504: return "浮尘"
        case 507, 508: return "沙尘暴"
        case 509: return "浓雾"
        case 510: return "强浓雾"
        case 511: return "中度霾"
        case 512: return "重度霾"
        case 513: return "严重霾"
        case 514: return "大雾"
        case 515: return "特强浓雾"
        default: return "--"
        }
    }

    static func name(_ code: String, night: Bool) -> String {
        guard let c = Int(code) else { return "new_weather_no" }
        let isNight = night || (150...154).contains(c)
        switch c {
        case 100, 150:
            return isNight ? "new_weather_sunny_n" : "new_weather_sunny"
        case 101, 102, 103, 151, 152, 153:
            return isNight ? "new_weather_mostlycloudy_n" : "new_weather_mostlycloudy"
        case 104, 154:
            return isNight ? "new_weather_mostlycloudy_n" : "new_weather_cloudy"
        case 300, 301:
            return isNight ? "new_weather_chancerain_n" : "new_weather_chancerain"
        case 302, 303, 304:
            return isNight ? "new_weather_chancestorm_n" : "new_weather_chancestorm"
        case 305, 309:
            return isNight ? "new_weather_chancerain_n" : "new_weather_lightrain"
        case 306, 307, 308, 310, 311, 312, 315, 316, 317, 318, 399:
            return isNight ? "new_weather_chancerain_n" : "new_weather_rain"
        case 313:
            return "new_weather_icyrain"
        case 400:
            return isNight ? "new_weather_chancesnow_n" : "new_weather_chancesnow"
        case 401...499:
            return isNight ? "new_weather_chancesnow_n" : "new_weather_snow"
        case 503, 504, 507, 508:
            return "new_weather_dust"
        case 500...515:
            return isNight ? "new_weather_fog_n" : "new_weather_fog"
        default:
            return "new_weather_no"
        }
    }
}
