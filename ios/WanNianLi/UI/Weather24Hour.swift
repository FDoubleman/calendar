import SwiftUI

/// 天气 24 小时预报卡（按 Android `Weather24Hour` / 原版 `Today24HourView` 的行结构与交互复刻）。
///
/// 布局（自上而下，与 Android 的 195pt 画布一一对应）：
///
/// | 区域 | 高度 | 说明 |
/// |---|---|---|
/// | 曲线区 | 70 | 温度折线 + 面积渐变 + 当前小时气泡（跟随滚动） |
/// | 时间行 | 29 | 每 2 小时一个 "HH:00"，随内容横向滚动 |
/// | 空气轴 | 12 | 逐小时 AQI 色块；当前小时不透明并显示等级名 |
/// | 风力轴 | 17 | 同值合并为一段，文字居中 |
///
/// 横向滚动：`ScrollView(.horizontal)` + 偏移监听；气泡/当前点/空气轴高亮共用同一条时间轴。
struct WeatherHourlyCard: View {
    let snapshot: WeatherFull

    private static let itemWidth: CGFloat = 26
    private static let curveHeight: CGFloat = 88
    private static let timeRowHeight: CGFloat = 29
    private static let aqiHeight: CGFloat = 12
    private static let windHeight: CGFloat = 17
    private static let labelWidth: CGFloat = 36

    private static let lineColor = Color(hex: 0x44CBFF)
    private static let areaTop = Color(hex: 0xCCF1FF)
    private static let areaBottom = Color(hex: 0x4CFFFFFF)

    @State private var offsetX: CGFloat = 0

    private var hours: [WeatherHourly] { Array(snapshot.hourly.prefix(24)) }
    private var day: WeatherDaily? { snapshot.daily.first }
    private var items: [HourItem] {
        WeatherHourlyModel.buildItems(hours: hours, day: day, air: snapshot.air)
    }

    var body: some View {
        let items = self.items
        let high = hours.map(\.temp).max() ?? 0
        let low = hours.map(\.temp).min() ?? 0
        let count = max(hours.count, 1)
        let contentWidth = CGFloat(count) * Self.itemWidth

        VStack(alignment: .leading, spacing: 0) {
            Text("24小时预报")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(AppColor.textPrimary)
                .padding(.leading, 12)
                .padding(.top, 12)
                .accessibilityIdentifier("weather.hourly.title")

            HStack(alignment: .top, spacing: 0) {
                // 左列：最高/最低 + 空气/风力 标签（与右侧各行对齐）
                VStack(alignment: .leading, spacing: 0) {
                    Text("\(high)°")
                        .font(.system(size: 14))
                        .foregroundStyle(Color(hex: 0x222222))
                    Text("\(low)°")
                        .font(.system(size: 14))
                        .foregroundStyle(Color(hex: 0x222222))
                        .padding(.top, 10)
                    Spacer(minLength: 0)
                    Color.clear.frame(height: 6)
                    Text("空气")
                        .font(.system(size: 12))
                        .foregroundStyle(Color(hex: 0x333333))
                        .frame(height: Self.aqiHeight, alignment: .center)
                    Text("风力")
                        .font(.system(size: 12))
                        .foregroundStyle(Color(hex: 0x333333))
                        .frame(height: Self.windHeight, alignment: .center)
                        .padding(.top, 4)
                }
                .padding(.leading, 10)
                .frame(width: Self.labelWidth, alignment: .topLeading)

                // 右侧：整块横向滚动的时间轴
                ScrollView(.horizontal, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 0) {
                        curveCanvas(items: items)
                            .frame(width: contentWidth, height: Self.curveHeight)
                        aqiRow(items: items, viewport: nil)
                            .frame(width: contentWidth, height: Self.aqiHeight)
                        windRow(items: items)
                            .frame(width: contentWidth, height: Self.windHeight)
                            .padding(.top, 4)
                        timeRow(items: items)
                            .frame(width: contentWidth, height: Self.timeRowHeight)
                    }
                    .background(
                        GeometryReader { inner in
                            Color.clear.preference(
                                key: HourlyOffsetKey.self,
                                value: -inner.frame(in: .named("hourlyScroll")).minX
                            )
                        }
                    )
                }
                .coordinateSpace(name: "hourlyScroll")
                .onPreferenceChange(HourlyOffsetKey.self) { offsetX = $0 }
                .clipShape(Rectangle())
            }
            .padding(.top, 6)
            .padding(.bottom, 12)
        }
        .padding(.horizontal, 10)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    // MARK: - 曲线区

    private func curveCanvas(items: [HourItem]) -> some View {
        Canvas { context, size in
            let count = max(items.count - 2, 1)
            guard items.count >= 3 else { return }
            let colW = Self.itemWidth
            let maxTemp = items.prefix(count).map(\.temp).max() ?? 0
            let minTemp = items.prefix(count).map(\.temp).min() ?? 0
            let span = CGFloat(max(maxTemp - minTemp, 1))
            let top: CGFloat = 40
            let bottom: CGFloat = 72

            func y(_ t: Int) -> CGFloat {
                bottom - CGFloat(t - minTemp) / span * (bottom - top)
            }
            let points = items.map { CGPoint(x: $0.x + colW / 2, y: y($0.temp)) }
            let controls = WeatherHourlyModel.buildControlPoints(points, height: Self.curveHeight)

            // 面积
            if let first = points.first, let last = points.last {
                var area = Path()
                area.move(to: CGPoint(x: first.x, y: bottom))
                for p in points { area.addLine(to: CGPoint(x: p.x, y: p.y)) }
                area.addLine(to: CGPoint(x: last.x, y: bottom))
                area.closeSubpath()
                context.fill(area, with: .linearGradient(
                    Gradient(colors: [Self.areaTop, Self.areaBottom]),
                    startPoint: CGPoint(x: 0, y: 0),
                    endPoint: CGPoint(x: 0, y: 120)
                ))
            }

            // 曲线
            for i in 0..<(points.count - 1) {
                var line = Path()
                line.move(to: points[i])
                let c = controls[i]
                line.addCurve(to: points[i + 1], control1: c.0, control2: c.1)
                context.stroke(line, with: .color(Self.lineColor), lineWidth: 2)
            }

            // 当前小时点位 + 气泡（跟随滚动）
            let maxScroll = max(size.width - viewportWidth(), 1)
            let scrollBarX = max((CGFloat(count - 1) * colW) * min(offsetX / maxScroll, 1), 0)
            let currentIndex = min(Int(scrollBarX / colW), count - 1)
            let point = interpolated(scrollBarX, points: points, colW: colW, count: count)

            var dot = Path()
            dot.addEllipse(in: CGRect(x: point.x - 5, y: point.y - 5, width: 10, height: 10))
            context.fill(dot, with: .color(.white))
            var inner = Path()
            inner.addEllipse(in: CGRect(x: point.x - 3.5, y: point.y - 3.5, width: 7, height: 7))
            context.fill(inner, with: .color(Self.lineColor))

            let item = items[min(currentIndex, items.count - 1)]
            let desc = item.typeDesc.count > 3 ? String(item.typeDesc.prefix(3)) + ".." : item.typeDesc
            let hourText = "\(Int(item.time.split(separator: ":").first ?? "0") ?? 0)点"
            let bubbleText = "\(hourText) \(item.temp)°\(desc)"
            let textWidth = WeatherHourlyModel.measure(bubbleText, size: 14)
            let bubbleW = 16 + textWidth
            let bubbleH: CGFloat = 25
            let flipped = point.x >= viewportWidth() - 80
            let left = flipped ? point.x - bubbleW : point.x
            let rect = CGRect(x: left, y: point.y - bubbleH - 4, width: bubbleW, height: bubbleH)
            let radius = bubbleH / 2
            let bubble = Path(roundedRect: rect, cornerRadii: .init(
                topLeading: radius,
                bottomLeading: flipped ? radius : 0,
                bottomTrailing: flipped ? 0 : radius,
                topTrailing: radius
            ))
            context.fill(bubble, with: .color(Self.lineColor))
            context.draw(
                Text(bubbleText).font(.system(size: 14)).foregroundStyle(.white),
                at: CGPoint(x: left + 8, y: rect.midY),
                anchor: .leading
            )
        }
    }

    /// 当前滚动位置对应的视口宽度（用屏幕宽度减去左右留白估算）。
    private func viewportWidth() -> CGFloat {
        UIScreen.main.bounds.width - 20 - Self.labelWidth - 10
    }

    private func interpolated(_ x: CGFloat, points: [CGPoint], colW: CGFloat, count: Int) -> CGPoint {
        var index = 0
        while index < count - 1, x > points[index + 1].x { index += 1 }
        if index >= count - 1 { return points[count - 1] }
        let p = points[index]
        let q = points[index + 1]
        let t = min(max((x - p.x) / colW, 0), 1)
        return CGPoint(x: x, y: p.y + (q.y - p.y) * t)
    }

    // MARK: - 时间行 / 空气轴 / 风力轴

    private func timeRow(items: [HourItem]) -> some View {
        let count = max(items.count - 2, 0)
        return HStack(spacing: 0) {
            ForEach(0..<count, id: \.self) { i in
                Text(i % 2 == 0 ? items[i].time : "")
                    .font(.system(size: 14))
                    .foregroundStyle(Color(hex: 0x222222))
                    .fixedSize()
                    .frame(width: Self.itemWidth, alignment: .center)
            }
        }
        .frame(alignment: .leading)
    }

    private func aqiRow(items: [HourItem], viewport: CGFloat?) -> some View {
        let count = max(items.count - 2, 0)
        let current = currentIndex(items: items)
        return HStack(spacing: 2) {
            ForEach(0..<count, id: \.self) { i in
                RoundedRectangle(cornerRadius: 3, style: .continuous)
                    .fill(aqiColor(level: aqiLevelOf(items[i].aqi))
                        .opacity(i == current ? 1 : 0.4))
                    .frame(width: Self.itemWidth - 2, height: Self.aqiHeight)
                    .overlay(alignment: .top) {
                        if i == current, !items[i].aqiName.isEmpty {
                            Text(items[i].aqiName)
                                .font(.system(size: 12))
                                .foregroundStyle(Color(hex: 0x333333))
                                .fixedSize()
                                .offset(y: -15)
                        }
                    }
            }
        }
        .frame(width: nil, alignment: .leading)
    }

    private func windRow(items: [HourItem]) -> some View {
        let segments = WeatherHourlyModel.windSegments(items)
        return HStack(spacing: 2) {
            ForEach(Array(segments.enumerated()), id: \.offset) { _, seg in
                RoundedRectangle(cornerRadius: 3, style: .continuous)
                    .fill(Self.lineColor)
                    .frame(width: CGFloat(seg.span) * Self.itemWidth - 2, height: Self.windHeight)
                    .overlay(
                        Text(seg.text)
                            .font(.system(size: 12, weight: .bold))
                            .foregroundStyle(Color(hex: 0x333333))
                    )
            }
        }
        .frame(alignment: .leading)
    }

    /// 当前小时：按滚动偏移换算（与曲线气泡同一套公式）。
    private func currentIndex(items: [HourItem]) -> Int {
        let count = max(items.count - 2, 1)
        let maxScroll = max(CGFloat(count - 1) * Self.itemWidth - viewportWidth() + 100, 1)
        let scrollBarX = max((CGFloat(count - 1) * Self.itemWidth) * min(offsetX / maxScroll, 1), 0)
        return min(Int(scrollBarX / Self.itemWidth), count - 1)
    }
}

// MARK: - 数据模型

/// 24h 卡片的一列（对应 Android `HourItem`）。
struct HourItem {
    let x: CGFloat
    let temp: Int
    let time: String
    let typeDesc: String
    let wind: String
    let aqi: Int
    let aqiName: String
    let icon: String?
    let isNight: Bool
}

/// 24h 卡片的数据整理与几何工具（对应 Android `buildItems` / `controlPoint` 等）。
enum WeatherHourlyModel {
    static let itemWidth: CGFloat = 26

    /// 末尾追加一列重复项（原版 `listItems.add(list.get(list.size()-1))`），仅供曲线收尾。
    static func buildItems(hours: [WeatherHourly], day: WeatherDaily?, air: WeatherAir?) -> [HourItem] {
        guard !hours.isEmpty else { return [] }
        var out: [HourItem] = []
        let size = hours.count
        for i in 0...size {
            let h = i < size ? hours[i] : hours[size - 1]
            let night = isNightHour(h.hour, day: day)
            let baseIcon = normalizeIconCode(h.icon)
            var wind = windText(h.windScale)
            if i > 0 {
                let prev = hours[i - 1]
                let prevNight = isNightHour(prev.hour, day: day)
                if baseIcon == normalizeIconCode(prev.icon) && night == prevNight { wind = windText(h.windScale) }
                if wind == windText(prev.windScale) { wind = "" }
            }
            let aqi = h.aqi >= 0 ? h.aqi : (air?.aqi ?? -1)
            var aqiName = h.aqiCategory
            if aqiName.isEmpty || aqiName == "N/A" {
                if h.aqi >= 0 {
                    aqiName = CaiyunClient.aqiCategory(h.aqi)
                } else if let air, air.aqi >= 0 {
                    aqiName = air.shortLabel
                } else {
                    aqiName = ""
                }
            }
            out.append(HourItem(
                x: CGFloat(i) * itemWidth,
                temp: h.temp,
                time: String(format: "%02d:00", h.hour),
                typeDesc: h.text,
                wind: wind,
                aqi: aqi,
                aqiName: aqiName,
                icon: WeatherAsset.icon(baseIcon, night: night),
                isNight: night
            ))
        }
        if let last = out.last { out.append(last) }
        return out
    }

    static func normalizeIconCode(_ code: String) -> String {
        switch Int(code) {
        case 150: return "100"
        case 151: return "101"
        case 152: return "102"
        case 153: return "103"
        default: return code
        }
    }

    /// 和风回退给的是区间（如「1-3」），取区间下限更接近原版单值 `wp`。
    static func windText(_ scale: String) -> String {
        guard !scale.isEmpty else { return "" }
        let level = scale
            .split(whereSeparator: { $0 == "-" || $0 == "~" || $0 == " " })
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .first { !$0.isEmpty }?
            .filter { $0.isNumber } ?? ""
        return level.isEmpty ? "" : "\(level)级"
    }

    static func isNightHour(_ hour: Int, day: WeatherDaily?) -> Bool {
        guard let day else { return hour < 6 || hour >= 18 }
        let rise = Int(day.sunrise.split(separator: ":").first ?? "6") ?? 6
        let set = Int(day.sunset.split(separator: ":").first ?? "18") ?? 18
        return hour < rise || hour >= set
    }

    /// 风力轴分段：相邻同值合并（对应 Android `drawWindBar` 的「画到下一个有文字的点」）。
    struct WindSegment {
        let span: Int
        let text: String
    }

    static func windSegments(_ items: [HourItem]) -> [WindSegment] {
        let count = max(items.count - 2, 0)
        var out: [WindSegment] = []
        var i = 0
        while i < count {
            if items[i].wind.isEmpty {
                i += 1
                continue
            }
            let text = items[i].wind
            var j = i + 1
            while j < count, items[j].wind.isEmpty { j += 1 }
            out.append(WindSegment(span: max(j - i, 1), text: text))
            i = j
        }
        return out
    }

    static func nextWindIndex(_ items: [HourItem], _ index: Int) -> Int {
        var i = index + 1
        while i < items.count {
            if !items[i].wind.isEmpty { return i }
            i += 1
        }
        return items.count - 1
    }

    /// 原版 `calculateControlPointCoordinate`：p2 + 0.6·(m2 − t1)、p3 + 0.6·(m2 − t2)。
    static func buildControlPoints(_ points: [CGPoint], height: CGFloat) -> [(CGPoint, CGPoint)] {
        var out: [(CGPoint, CGPoint)] = []
        guard points.count >= 2 else { return out }
        for i in 0..<(points.count - 1) {
            if i == 0 {
                out.append(controlPoint(points[0], points[0], points[1],
                                        points.count > 2 ? points[2] : points[1]))
            } else if i == points.count - 2 {
                out.append(controlPoint(points[i - 1], points[i], points[i + 1],
                                        CGPoint(x: points[i + 1].x, y: height / 2)))
            } else {
                out.append(controlPoint(points[i - 1], points[i], points[i + 1], points[i + 2]))
            }
        }
        return out
    }

    static func controlPoint(_ p1: CGPoint, _ p2: CGPoint, _ p3: CGPoint, _ p4: CGPoint) -> (CGPoint, CGPoint) {
        let m1 = CGPoint(x: (p1.x + p2.x) / 2, y: (p1.y + p2.y) / 2)
        let m2 = CGPoint(x: (p2.x + p3.x) / 2, y: (p2.y + p3.y) / 2)
        let m3 = CGPoint(x: (p3.x + p4.x) / 2, y: (p3.y + p4.y) / 2)
        let l1 = hypot(p1.x - p2.x, p1.y - p2.y)
        let l2 = hypot(p2.x - p3.x, p2.y - p3.y)
        let l3 = hypot(p3.x - p4.x, p3.y - p4.y)
        let k1 = (l1 + l2) == 0 ? 0 : l1 / (l1 + l2)
        let k2 = (l3 + l2) == 0 ? 0 : l2 / (l3 + l2)
        let t1 = CGPoint(x: m1.x + (m2.x - m1.x) * k1, y: m1.y + (m2.y - m1.y) * k1)
        let t2 = CGPoint(x: m2.x + (m3.x - m2.x) * k2, y: m2.y + (m3.y - m2.y) * k2)
        return (
            CGPoint(x: p2.x + (m2.x - t1.x) * 0.6, y: p2.y + (m2.y - t1.y) * 0.6),
            CGPoint(x: p3.x + (m2.x - t2.x) * 0.6, y: p3.y + (m2.y - t2.y) * 0.6)
        )
    }

    /// 粗测文本宽度（气泡宽度用）：ASCII 约 0.55em，中文 1em。
    static func measure(_ text: String, size: CGFloat) -> CGFloat {
        var width: CGFloat = 0
        for ch in text {
            width += ch.isASCII ? size * 0.55 : size
        }
        return width
    }
}

/// 24h 卡横向滚动偏移（用于气泡与状态轴联动）。
private struct HourlyOffsetKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = nextValue()
    }
}
