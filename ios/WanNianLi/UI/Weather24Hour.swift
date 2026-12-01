import SwiftUI
import UIKit

/// 天气 24 小时预报卡（对齐手机原版 `Today24HourView` 的绘制与交互）。
///
/// 结构（全部为 pt，取自真机原版截图逐像素测量，见 `docs/33-天气24h像素复刻-R56.md`）：
///
/// ```
/// card  ┌───────────────────────────────────────────┐
///       │ 24小时预报                    (18pt bold) │  44
///       │ 10°  ┊ 曲线 / 面积 / 图标（横向滚动）      │
///       │ −1°  ┊                                     │
///       │  优  ┊ 空气条（逐小时 AQI）                │  12
///       │ 空气 ┊ 风力条（同值合并分段）              │  17
///       │ 风力 ┊ 13:00 15:00 …                       │  29
///       └───────────────────────────────────────────┘
///        ←56─→
/// ```
///
/// 交互：时间轴是 `UIScrollView`，可左右惯性滑动；当前小时气泡 / 空气高亮格
/// 按 `scrollBarX = (n-1)·列宽·offset/maxOffset` 随滚动移动（原版
/// `Today24HourView.getScrollBarX()` 同款映射），气泡接近右边缘时翻转到点位左侧。
struct WeatherHourlyCard: View {
    let snapshot: WeatherFull

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("24小时预报")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(AppColor.textPrimary)
                .padding(.leading, 12)
                .padding(.top, 11)
                .frame(height: HourlyMetrics.titleBlock, alignment: .topLeading)
                .accessibilityIdentifier("weather.hourly.title")

            HourlyChartRepresentable(snapshot: snapshot)
                .frame(height: HourlyMetrics.chartHeight)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }
}

// MARK: - 几何参数

/// 24h 卡片全部尺寸（pt）。来源：原版截图（iPhone 402×874pt）按 1.55px/pt 反算。
enum HourlyMetrics {
    /// 标题块高度：标题内边距 11pt，图表从 44pt 开始。
    static let titleBlock: CGFloat = 44
    /// 图表可视高度（卡片总高 44 + 190 = 234pt）。
    static let chartHeight: CGFloat = 190
    /// 左侧固定标签列宽；时间轴从这里开始。
    static let labelWidth: CGFloat = 56
    /// 每小时列宽。
    static let colW: CGFloat = 30

    /// 温度曲线顶 / 底（日最高 / 最低温度对应 y）。
    static let tempTop: CGFloat = 27
    static let tempBottom: CGFloat = 72
    /// 天气图标中心与尺寸（原版 20dp 图标）。
    static let iconCenterY: CGFloat = 79
    static let iconSize: CGFloat = 20

    /// 空气条：顶部 y 与高度。
    static let aqiTop: CGFloat = 122
    static let aqiHeight: CGFloat = 12
    /// 风力条。
    static let windTop: CGFloat = 142
    static let windHeight: CGFloat = 17
    /// 时间文字基线。
    static let timeBaseline: CGFloat = 174

    /// 气泡（原版 `shape_weather_hour_bg`）：高 30、三角圆角、贴点位一角直角。
    static let bubbleHeight: CGFloat = 30
    static let bubbleHeightRadius: CGFloat = 15
    /// 气泡文字左边距（原版 8dp）。
    static let bubbleTextInset: CGFloat = 8
    /// 圆点半径（白圈 + 蓝芯）。
    static let dotRadius: CGFloat = 5
    static let dotCoreRadius: CGFloat = 3.2
    /// 点位 → 气泡左边缘的间距（原版气泡贴住点位并略微右移）。
    static let bubbleGap: CGFloat = 3
    /// 内容末尾的额外留白：原版 `mWidth = size*ITEM_WIDTH + 100`，100 为设备像素，
    /// 3x 屏即 33.3pt（用 `tailPadding(scale:)` 按屏取）。
    static func tailPadding(scale: CGFloat) -> CGFloat { 100 / max(scale, 1) }

    /// 条状色块：列宽 - 2pt，圆角 3pt。
    static let barInset: CGFloat = 2
    static let barRadius: CGFloat = 3

    static let curveColor = UIColor(hexValue: 0x44CBFF)
    static let areaTopColor = UIColor(hexValue: 0xCCF1FF)
    static let areaFadeColor = UIColor(hexValue: 0xDDF4FF)
    static let areaTailColor = UIColor(hexValue: 0xF2FBFF)
    static let windBarColor = UIColor(hexValue: 0xECECEC)
}

/// 原版 `d1.b(aqi)` 的 AQI 分级色。
func hourlyAqiColor(_ aqi: Int) -> UIColor {
    switch aqi {
    case ..<51: return UIColor(hexValue: 0x5FC67B)
    case ..<101: return UIColor(hexValue: 0xF0D238)
    case ..<151: return UIColor(hexValue: 0xEC8E5D)
    case ..<201: return UIColor(hexValue: 0xEE8585)
    case ..<301: return UIColor(hexValue: 0xEE5858)
    default: return UIColor(hexValue: 0xA352DC)
    }
}

// MARK: - 数据

/// 24h 图表的一列（对应原版 `Today24HourView.f`）。
struct HourlyPoint {
    let hour: Int
    let time: String       // "13:00"
    let hourText: String   // "13点"
    let temp: Int
    let desc: String       // 天气文字（原版 `type_desc`）
    let iconName: String
    let isNight: Bool
    /// 风力文字：同值只在段首出现，其余为空（原版 `f23194h`）。
    let wind: String
    let aqi: Int
    let aqiName: String
    /// 曲线点位 y（图表坐标系）。
    let y: CGFloat
}

enum HourlyModel {
    /// 组列：24 小时 + 温度映射 + 风力去重 + 逐小时 AQI 回退。
    ///
    /// 时间轴起点固定为**当前小时**（原版 `hourfc` 第一条即当前小时）：
    /// 彩云逐小时已从当前小时开始；和风 24h 从下一个整点开始（如 16:5x 返回 17:00），
    /// 此时用实时数据补上当前小时并去掉末尾多出的一列，避免时间轴整体后移一小时。
    static func build(snapshot: WeatherFull) -> [HourlyPoint] {
        var hours = Array(snapshot.hourly.prefix(24))
        guard !hours.isEmpty else { return [] }
        // 原版 `hourfc` 自带「当前小时」起点，列数据不得再补/裁剪，否则就与原版不一致。
        // 只有彩云/和风兜底（和风从下一个整点开始）才补当前小时。
        let isOriginalHourly = hours.first?.icon.hasPrefix("new_weather_") == true
        if !isOriginalHourly, let nowHour = hourOf(snapshot.now.obsTime), let first = hours.first,
           (first.hour - nowHour + 24) % 24 == 1 {
            hours.insert(currentHourly(snapshot, hour: nowHour), at: 0)
            hours = Array(hours.prefix(24))
        }
        let day = snapshot.daily.first
        let highs = hours.map(\.temp).max() ?? 0
        let lows = hours.map(\.temp).min() ?? 0
        let span = max(highs - lows, 1)

        var out: [HourlyPoint] = []
        out.reserveCapacity(hours.count)
        for (i, h) in hours.enumerated() {
            let night = isNightHour(h.hour, day: day)
            let code = normalizeIconCode(h.icon)
            // 原版 `hourfc` 数据自带 `new_weather_*` 图标（按 `d1.m(type, isDay)` 解析），
            // 直接使用；彩云/和风兜底时才走 QWeather 图标表。
            let iconName = h.icon.hasPrefix("new_weather_")
                ? h.icon
                : WeatherAsset.icon(code, night: night)
            var wind = windText(h.windScale)
            // 原版 `Today24HourView.setHourItems` 只按 `wp` 是否与上一小时相同来去重
            // （`h.c(x0.wp, x0Prev.wp)`），与天气类型 / 昼夜无关。
            // R59 修正：此前把风力去重和图标去重绑在同一个条件里，天气一变就多画一段
            // 风力条，风力轴出现重复的「1级」。
            if i > 0, wind == windText(hours[i - 1].windScale) {
                wind = ""
            }
            var aqi = h.aqi
            if aqi < 0, let air = snapshot.air { aqi = air.aqi }
            var name = h.aqiCategory
            if name.isEmpty || name == "N/A" {
                if aqi >= 0 { name = CaiyunClient.aqiCategory(aqi) }
                else if let air = snapshot.air, air.aqi >= 0 { name = air.shortLabel }
                else { name = "" }
            }
            let y = HourlyMetrics.tempBottom
                - CGFloat(h.temp - lows) / CGFloat(span)
                * (HourlyMetrics.tempBottom - HourlyMetrics.tempTop)
            out.append(
                HourlyPoint(
                    hour: h.hour,
                    time: String(format: "%02d:00", h.hour),
                    hourText: "\(h.hour)点",
                    temp: h.temp,
                    desc: h.text,
                    iconName: iconName,
                    isNight: night,
                    wind: wind,
                    aqi: aqi,
                    aqiName: name,
                    y: y
                )
            )
        }
        return out
    }

    /// `obsTime` 的本地小时：`2026-12-01T16:33` / `2026-12-01T16:33+08:00`。
    static func hourOf(_ obsTime: String) -> Int? {
        guard let t = obsTime.firstIndex(of: "T") else { return nil }
        let rest = obsTime[obsTime.index(after: t)...]
        guard rest.count >= 2 else { return nil }
        return Int(rest.prefix(2))
    }

    /// 用实时数据补当前小时（和风 24h 缺这一列时）。
    private static func currentHourly(_ snapshot: WeatherFull, hour: Int) -> WeatherHourly {
        let air = snapshot.air
        let first = snapshot.hourly.first
        return WeatherHourly(
            hour: hour,
            temp: snapshot.now.temp,
            text: snapshot.now.text,
            icon: snapshot.now.icon,
            pop: 0,
            // 和风逐小时给的是区间（如「1-3」），而实时风力是单值蒲福级（如「3」）；
            // 直接拼会让首列多出一段与后文不同级的「3级」，取相邻小时同源的区间更贴近原版。
            windScale: first?.windScale ?? snapshot.now.windScale,
            aqi: air?.aqi ?? first?.aqi ?? -1,
            aqiCategory: air?.category ?? first?.aqiCategory ?? ""
        )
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

    /// 和风回退给的是区间（如「1-3」），取区间下限更接近原版单值 `wp`（R45）。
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

    /// 图标段：相邻同图标合并，图标画在「本段起点 ~ 下一段起点」的中点（原版 `findNextItem`）。
    static func iconRuns(_ items: [HourlyPoint]) -> [(start: Int, end: Int)] {
        var runs: [(Int, Int)] = []
        var i = 0
        while i < items.count {
            var j = i + 1
            while j < items.count, items[j].iconName == items[i].iconName { j += 1 }
            runs.append((i, j))
            i = j
        }
        return runs.map { (start: $0.0, end: $0.1) }
    }

    /// 风力段：`wind` 非空的列起一段，画到下一段起点前（原版 `findNextWindItem`）。
    static func windRuns(_ items: [HourlyPoint]) -> [(start: Int, end: Int, text: String)] {
        var runs: [(Int, Int, String)] = []
        var i = 0
        while i < items.count {
            if items[i].wind.isEmpty {
                i += 1
                continue
            }
            var j = i + 1
            while j < items.count, items[j].wind.isEmpty { j += 1 }
            runs.append((i, j, items[i].wind))
            i = j
        }
        return runs.map { (start: $0.0, end: $0.1, text: $0.2) }
    }

    /// 曲线 / 面积的几何点。
    ///
    /// 原版 `Today24HourView.setHourItems` 在 24 条数据之后还会补一列
    /// （`listItems.add(list.get(list.size()-1))`，x = n·列宽，温度复用最后一小时），
    /// 曲线与面积一直画到这一列；否则时间轴滑到最右时最后一列没有阴影（R59 修复）。
    static func chartPoints(_ items: [HourlyPoint]) -> [CGPoint] {
        guard let last = items.last else { return [] }
        var points = items.enumerated().map {
            CGPoint(x: CGFloat($0.offset) * HourlyMetrics.colW, y: $0.element.y)
        }
        points.append(CGPoint(x: CGFloat(items.count) * HourlyMetrics.colW, y: last.y))
        return points
    }

    /// 原版 `getScrollBarX()`：`(ITEM_SIZE-1)·列宽·offset/maxOffset`。
    ///
    /// 气泡沿 n-1 列移动，滚到最右端时停在**最后一列**（不是末尾的复制列）。
    static func scrollBarX(progress: CGFloat, count: Int) -> CGFloat {
        guard count > 1 else { return 0 }
        return CGFloat(count - 1) * HourlyMetrics.colW * min(max(progress, 0), 1)
    }

    /// 原版 `calculateItemIndex()`：第一个满足 `scrollBarX < (i+1)·列宽` 的列。
    static func itemIndex(scrollBarX: CGFloat, count: Int) -> Int {
        guard count > 1 else { return 0 }
        return min(max(Int(scrollBarX / HourlyMetrics.colW), 0), count - 1)
    }
}

// MARK: - SwiftUI ↔ UIKit

private struct HourlyChartRepresentable: UIViewRepresentable {
    let snapshot: WeatherFull

    func makeUIView(context: Context) -> HourlyChartContainer {
        let view = HourlyChartContainer()
        view.update(snapshot: snapshot)
        return view
    }

    func updateUIView(_ uiView: HourlyChartContainer, context: Context) {
        uiView.update(snapshot: snapshot)
    }
}

// MARK: - 容器（左侧固定标签 + 横向滚动图表 + 气泡覆盖层）

final class HourlyChartContainer: UIView, UIScrollViewDelegate {
    private let labels = HourlyLabelsView()
    private let scroller = UIScrollView()
    private let canvas = HourlyChartCanvas()
    private let bubbleOverlay = HourlyBubbleOverlay()

    private var items: [HourlyPoint] = []
    private var signature: String = ""
    private var contentLength: CGFloat = 0
    private var currentIndex = 0

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .clear
        isOpaque = false

        scroller.showsHorizontalScrollIndicator = false
        scroller.showsVerticalScrollIndicator = false
        scroller.alwaysBounceHorizontal = true
        scroller.alwaysBounceVertical = false
        scroller.contentInsetAdjustmentBehavior = .never
        scroller.scrollsToTop = false
        scroller.delaysContentTouches = false
        scroller.accessibilityIdentifier = "weather.hourly.scroll"
        scroller.accessibilityLabel = "24小时预报时间轴"
        scroller.accessibilityHint = "左右滑动查看逐小时天气"
        scroller.delegate = self

        bubbleOverlay.isUserInteractionEnabled = false

        addSubview(labels)
        addSubview(scroller)
        scroller.addSubview(canvas)
        addSubview(bubbleOverlay)
    }

    required init?(coder: NSCoder) { fatalError() }

    // MARK: 数据

    func update(snapshot: WeatherFull) {
        let next = HourlyModel.build(snapshot: snapshot)
        let newSignature = next.map { "\($0.hour)/\($0.temp)/\($0.iconName)/\($0.wind)/\($0.aqi)" }
            .joined(separator: "|")
        guard newSignature != signature else { return }
        signature = newSignature
        items = next
        contentLength = contentWidth(for: next.count)
        canvas.items = next
        labels.items = next
        canvas.invalidate()
        labels.setNeedsDisplay()
        setNeedsLayout()
    }

    /// 内容宽 = 列数×列宽 + 100 设备像素（原版 `Today24HourView.setHourItems`）。
    private func contentWidth(for count: Int) -> CGFloat {
        CGFloat(count) * HourlyMetrics.colW
            + HourlyMetrics.tailPadding(scale: traitCollection.displayScale)
    }

    override func traitCollectionDidChange(_ previous: UITraitCollection?) {
        super.traitCollectionDidChange(previous)
        if previous?.userInterfaceStyle != traitCollection.userInterfaceStyle {
            canvas.invalidate()
            labels.setNeedsDisplay()
            bubbleOverlay.setNeedsDisplay()
        }
    }

    // MARK: 布局

    override func layoutSubviews() {
        super.layoutSubviews()
        let labelW = HourlyMetrics.labelWidth
        labels.frame = CGRect(x: 0, y: 0, width: labelW, height: bounds.height)
        scroller.frame = CGRect(x: labelW, y: 0, width: max(bounds.width - labelW, 1), height: bounds.height)
        let width = max(contentLength, scroller.bounds.width)
        if canvas.frame.size != CGSize(width: width, height: bounds.height) {
            canvas.frame = CGRect(x: 0, y: 0, width: width, height: bounds.height)
            canvas.invalidate()
        }
        scroller.contentSize = CGSize(width: width, height: bounds.height)
        bubbleOverlay.frame = bounds
        // 调试用：`-hourlyEnd` 时每次布局都把时间轴钉在最右端，便于自动化截端态。
        if ProcessInfo.processInfo.arguments.contains("-hourlyEnd") {
            let maxX = max(scroller.contentSize.width - scroller.bounds.width, 0)
            if abs(scroller.contentOffset.x - maxX) > 0.5 {
                scroller.setContentOffset(CGPoint(x: maxX, y: 0), animated: false)
            }
        }
        updateBubble()
    }

    // MARK: 滚动联动

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        updateBubble()
    }

    /// 原版 `getScrollBarX()`：气泡在内容坐标系里的 x 由滚动进度决定。
    private func updateBubble() {
        guard !items.isEmpty, scroller.bounds.width > 1 else {
            bubbleOverlay.state = nil
            return
        }
        let maxOffset = max(scroller.contentSize.width - scroller.bounds.width, 1)
        var progress = min(max(scroller.contentOffset.x / maxOffset, 0), 1)
        // 浮点除法在末端可能得到 0.9999999，会让气泡停在倒数第二列（原版整数除法
        // 在 scrollOffset == maxScrollOffset 时正好等于 (n-1)·列宽）。贴边 0.5pt 内视为到底。
        if maxOffset - scroller.contentOffset.x <= 0.5 { progress = 1 }
        // 原版气泡行程 = (ITEM_SIZE-1)·列宽；末端停在最后一列（不是复制列）。
        let bubbleX = HourlyModel.scrollBarX(progress: progress, count: items.count)
        let index = HourlyModel.itemIndex(scrollBarX: bubbleX, count: items.count)
        let pointY = interpolatedY(bubbleX)

        let dotX = HourlyMetrics.labelWidth + bubbleX
            + HourlyMetrics.dotRadius / 2 - scroller.contentOffset.x
        let text = bubbleText(items[index])
        let width = HourlyText.bubbleWidth(text)
        var state = HourlyBubbleOverlay.State()
        state.dotX = dotX
        state.dotY = pointY
        state.text = text
        state.width = width
        // 气泡右边将要越出可视区时翻转到点位左侧（保持整条气泡可见）。
        state.flipped = dotX + HourlyMetrics.bubbleGap + width
            > HourlyMetrics.labelWidth + scroller.bounds.width
        bubbleOverlay.state = state
        // 供 VoiceOver / UI 测试读取当前气泡内容（随滚动变化）
        if scroller.accessibilityValue != text { scroller.accessibilityValue = text }

        if index != currentIndex {
            currentIndex = index
            canvas.currentIndex = index
            canvas.setNeedsDisplay()
        }
    }

    private func interpolatedY(_ contentX: CGFloat) -> CGFloat {
        var i = 0
        while i < items.count - 1, contentX > CGFloat(i + 1) * HourlyMetrics.colW { i += 1 }
        guard i < items.count - 1 else { return items[items.count - 1].y }
        let x0 = CGFloat(i) * HourlyMetrics.colW
        let t = min(max((contentX - x0) / HourlyMetrics.colW, 0), 1)
        return items[i].y + (items[i + 1].y - items[i].y) * t
    }

    /// 原版 `parseHourText + "点" + temp + "°" + type_desc`（>3 字截断）。
    private func bubbleText(_ item: HourlyPoint) -> String {
        var desc = item.desc
        if desc.count > 3 { desc = String(desc.prefix(3)) + ".." }
        return "\(item.hourText) \(item.temp)°\(desc)"
    }
}

// MARK: - 气泡覆盖层

/// 气泡与点位圆点画在滚动视图之上，避免贴左边缘时被裁掉（与原版一致）。
final class HourlyBubbleOverlay: UIView {
    struct State {
        var dotX: CGFloat = 0
        var dotY: CGFloat = 0
        var text: String = ""
        var width: CGFloat = 0
        var flipped: Bool = false
    }

    var state: State? {
        didSet { setNeedsDisplay() }
    }

    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        isAccessibilityElement = false
    }

    required init?(coder: NSCoder) { fatalError() }

    override func draw(_ rect: CGRect) {
        guard let state, let ctx = UIGraphicsGetCurrentContext(), !state.text.isEmpty else { return }
        let width = state.width
        let height = HourlyMetrics.bubbleHeight
        let radius = HourlyMetrics.bubbleHeightRadius
        let top = state.dotY - (height - 4)
        let left = state.flipped
            ? state.dotX - HourlyMetrics.bubbleGap - width
            : state.dotX + HourlyMetrics.bubbleGap
        let box = CGRect(x: left, y: top, width: width, height: height)

        // 气泡：三个圆角 + 贴点位一角直角
        let corners: UIRectCorner = state.flipped
            ? [.topLeft, .topRight, .bottomLeft]
            : [.topLeft, .topRight, .bottomRight]
        let path = UIBezierPath(roundedRect: box, byRoundingCorners: corners,
                               cornerRadii: CGSize(width: radius, height: radius))
        HourlyMetrics.curveColor.setFill()
        path.fill()

        // 文字
        let font = UIFont.systemFont(ofSize: 15)
        let attrs: [NSAttributedString.Key: Any] = [
            .font: font,
            .foregroundColor: UIColor.white,
        ]
        let textWidth = HourlyText.width(state.text, font: font)
        let baseline = box.midY + (font.ascender + font.descender) / 2
        (state.text as NSString).draw(
            at: CGPoint(x: box.minX + HourlyMetrics.bubbleTextInset
                        + (width - HourlyMetrics.bubbleTextInset * 2 - textWidth) / 2,
                        y: baseline - font.ascender),
            withAttributes: attrs
        )

        // 点位圆点（白圈 + 蓝芯）
        let dotRect = CGRect(x: state.dotX - HourlyMetrics.dotRadius,
                             y: state.dotY - HourlyMetrics.dotRadius,
                             width: HourlyMetrics.dotRadius * 2,
                             height: HourlyMetrics.dotRadius * 2)
        UIColor.white.setFill()
        ctx.addEllipse(in: dotRect)
        ctx.fillPath()
        let core = CGRect(x: state.dotX - HourlyMetrics.dotCoreRadius,
                          y: state.dotY - HourlyMetrics.dotCoreRadius,
                          width: HourlyMetrics.dotCoreRadius * 2,
                          height: HourlyMetrics.dotCoreRadius * 2)
        HourlyMetrics.curveColor.setFill()
        ctx.addEllipse(in: core)
        ctx.fillPath()
    }
}

// MARK: - 左侧固定标签列

final class HourlyLabelsView: UIView {
    var items: [HourlyPoint] = []

    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        isAccessibilityElement = false
    }

    required init?(coder: NSCoder) { fatalError() }

    override func draw(_ rect: CGRect) {
        guard !items.isEmpty else { return }
        let high = items.map(\.temp).max() ?? 0
        let low = items.map(\.temp).min() ?? 0
        let font = UIFont.systemFont(ofSize: 12)
        let attrs: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: HourlyText.secondary]

        func draw(_ text: String, left: CGFloat, centerY: CGFloat, cjk: Bool) {
            let baseline = centerY + (cjk ? font.pointSize * 0.42 : font.capHeight / 2)
            (text as NSString).draw(at: CGPoint(x: left, y: baseline - font.ascender), withAttributes: attrs)
        }

        draw("\(high)°", left: 17.5, centerY: HourlyMetrics.tempTop, cjk: false)
        draw("\(low)°", left: 17.5, centerY: HourlyMetrics.tempBottom, cjk: false)
        draw("空气", left: 16, centerY: HourlyMetrics.aqiTop + HourlyMetrics.aqiHeight / 2, cjk: true)
        draw("风力", left: 16, centerY: HourlyMetrics.windTop + HourlyMetrics.windHeight / 2, cjk: true)
    }
}

// MARK: - 图表画布（横向滚动内容）

final class HourlyChartCanvas: UIView {
    var items: [HourlyPoint] = []
    var currentIndex: Int = 0

    private var cached: UIImage?

    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        isAccessibilityElement = false
        contentMode = .redraw
    }

    required init?(coder: NSCoder) { fatalError() }

    func invalidate() {
        cached = nil
        setNeedsDisplay()
    }

    override func draw(_ rect: CGRect) {
        guard !items.isEmpty else { return }
        if cached == nil { cached = renderStatic() }
        cached?.draw(at: .zero)
        drawCurrent()
    }

    // MARK: 静态层

    private func renderStatic() -> UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = traitCollection.displayScale
        format.opaque = false
        let size = bounds.size
        let renderer = UIGraphicsImageRenderer(size: size, format: format)
        return renderer.image { context in
            let ctx = context.cgContext
            drawArea(ctx)
            drawCurve(ctx)
            drawRunSeams(ctx)
            drawIcons()
            drawAqiBars()
            drawWindBars()
            drawTimeLabels()
        }
    }

    private func points() -> [CGPoint] {
        items.enumerated().map { CGPoint(x: CGFloat($0.offset) * HourlyMetrics.colW, y: $0.element.y) }
    }

    /// 曲线 / 面积的几何点：比数据多一列（原版末尾复制的收尾列）。
    private func chartPoints() -> [CGPoint] {
        HourlyModel.chartPoints(items)
    }

    /// 原版控制点：`calculateControlPointCoordinate`，系数 0.6。
    private func controlPoints(_ p: [CGPoint]) -> [(CGPoint, CGPoint)] {
        var out: [(CGPoint, CGPoint)] = []
        guard p.count >= 2 else { return out }
        for i in 0..<(p.count - 1) {
            if i == 0 {
                out.append(controlPair(p[0], p[0], p[1], p.count > 2 ? p[2] : p[1]))
            } else if i == p.count - 2 {
                out.append(controlPair(p[i - 1], p[i], p[i + 1],
                                       CGPoint(x: p[i + 1].x, y: HourlyMetrics.chartHeight / 2)))
            } else {
                out.append(controlPair(p[i - 1], p[i], p[i + 1], p[i + 2]))
            }
        }
        return out
    }

    private func controlPair(_ p1: CGPoint, _ p2: CGPoint, _ p3: CGPoint, _ p4: CGPoint)
        -> (CGPoint, CGPoint) {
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

    /// 面积：按图标分段逐块填充（原版 `onDrawArea` 同样分段闭合并共用绝对坐标渐变，
    /// 段与段之间留下的 1px 接缝即原版截图里的浅色竖线）。
    private func drawArea(_ ctx: CGContext) {
        let p = chartPoints()
        guard p.count >= 2 else { return }
        let cps = controlPoints(p)
        let bottom = HourlyMetrics.aqiTop
        // 原版实测：曲线下方几乎是 #CCF1FF 实色，只有贴近空气条的最后 ~18pt 变淡。
        let gradient = CGGradient(
            colorsSpace: CGColorSpaceCreateDeviceRGB(),
            colors: [
                HourlyMetrics.areaTopColor.cgColor,
                HourlyMetrics.areaTopColor.cgColor,
                HourlyMetrics.areaFadeColor.cgColor,
                HourlyMetrics.areaTailColor.cgColor,
            ] as CFArray,
            locations: [0, 0.55, 0.645, 1]
        )
        guard let gradient else { return }
        for run in HourlyModel.iconRuns(items) {
            let start = min(max(run.start, 0), p.count - 1)
            let end = min(max(run.end, start + 1), p.count - 1)
            let path = UIBezierPath()
            path.move(to: p[start])
            for i in start..<end {
                let c = cps[i]
                path.addCurve(to: p[i + 1], controlPoint1: c.0, controlPoint2: c.1)
            }
            path.addLine(to: CGPoint(x: p[end].x, y: bottom))
            path.addLine(to: CGPoint(x: p[start].x, y: bottom))
            path.close()
            ctx.saveGState()
            path.addClip()
            ctx.drawLinearGradient(
                gradient,
                start: CGPoint(x: 0, y: 0),
                end: CGPoint(x: 0, y: HourlyMetrics.chartHeight),
                options: [.drawsBeforeStartLocation, .drawsAfterEndLocation]
            )
            ctx.restoreGState()
        }
    }

    /// 图标分段之间的浅色竖线（原版逐段填充留下的接缝）：从曲线画到空气条顶。
    private func drawRunSeams(_ ctx: CGContext) {
        let p = points()
        guard p.count >= 2 else { return }
        ctx.saveGState()
        ctx.setStrokeColor(UIColor.white.withAlphaComponent(0.55).cgColor)
        ctx.setLineWidth(1)
        for run in HourlyModel.iconRuns(items) where run.start > 0 && run.start < p.count {
            let x = CGFloat(run.start) * HourlyMetrics.colW
            let y = items[run.start].y
            ctx.move(to: CGPoint(x: x, y: y))
            ctx.addLine(to: CGPoint(x: x, y: HourlyMetrics.aqiTop))
        }
        ctx.strokePath()
        ctx.restoreGState()
    }

    private func drawCurve(_ ctx: CGContext) {
        let p = chartPoints()
        guard p.count >= 2 else { return }
        let cps = controlPoints(p)
        let path = UIBezierPath()
        path.move(to: p[0])
        for i in 0..<(p.count - 1) {
            path.addCurve(to: p[i + 1], controlPoint1: cps[i].0, controlPoint2: cps[i].1)
        }
        ctx.setStrokeColor(HourlyMetrics.curveColor.cgColor)
        ctx.setLineWidth(2)
        ctx.setLineCap(.round)
        ctx.setLineJoin(.round)
        ctx.addPath(path.cgPath)
        ctx.strokePath()
    }

    private func drawIcons() {
        let size = HourlyMetrics.iconSize
        for run in HourlyModel.iconRuns(items) {
            let next = min(run.end, items.count - 1)
            let centerX = (CGFloat(run.start) + CGFloat(next)) / 2 * HourlyMetrics.colW
            guard let image = UIImage(named: items[run.start].iconName) else { continue }
            image.draw(in: CGRect(x: centerX - size / 2,
                                  y: HourlyMetrics.iconCenterY - size / 2,
                                  width: size, height: size))
        }
    }

    private func drawAqiBars() {
        // 每列都画底色（含最后一小时）：原版少画最后一列，滑到最右时
        // 等级名会悬在空列上（R56.1 修复）。
        for i in 0..<items.count {
            let rect = CGRect(x: CGFloat(i) * HourlyMetrics.colW,
                              y: HourlyMetrics.aqiTop,
                              width: HourlyMetrics.colW - HourlyMetrics.barInset,
                              height: HourlyMetrics.aqiHeight)
            let path = UIBezierPath(roundedRect: rect, cornerRadius: HourlyMetrics.barRadius)
            hourlyAqiColor(items[i].aqi).withAlphaComponent(0.4).setFill()
            path.fill()
        }
    }

    private func drawWindBars() {
        let font = UIFont.boldSystemFont(ofSize: 12)
        let attrs: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: HourlyText.secondary]
        for run in HourlyModel.windRuns(items) {
            let startX = CGFloat(run.start) * HourlyMetrics.colW
            let endX = CGFloat(min(run.end, items.count)) * HourlyMetrics.colW - HourlyMetrics.barInset
            let rect = CGRect(x: startX, y: HourlyMetrics.windTop,
                              width: max(endX - startX, HourlyMetrics.colW - HourlyMetrics.barInset),
                              height: HourlyMetrics.windHeight)
            HourlyMetrics.windBarColor.setFill()
            UIBezierPath(roundedRect: rect, cornerRadius: HourlyMetrics.barRadius).fill()
            let width = HourlyText.width(run.text, font: font)
            let baseline = rect.midY + (font.ascender + font.descender) / 2
            (run.text as NSString).draw(
                at: CGPoint(x: rect.midX - width / 2, y: baseline - font.ascender),
                withAttributes: attrs
            )
        }
    }

    private func drawTimeLabels() {
        let font = UIFont.systemFont(ofSize: 12)
        let attrs: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: HourlyText.primary]
        for (i, item) in items.enumerated() where i % 2 == 0 {
            (item.time as NSString).draw(
                at: CGPoint(x: CGFloat(i) * HourlyMetrics.colW,
                            y: HourlyMetrics.timeBaseline - font.ascender),
                withAttributes: attrs
            )
        }
    }

    // MARK: 动态层（当前小时）

    private func drawCurrent() {
        guard currentIndex >= 0, currentIndex < items.count else { return }
        let item = items[currentIndex]
        let rect = CGRect(x: CGFloat(currentIndex) * HourlyMetrics.colW,
                          y: HourlyMetrics.aqiTop,
                          width: HourlyMetrics.colW - HourlyMetrics.barInset,
                          height: HourlyMetrics.aqiHeight)
        // 当前列一律画成不透明（含末列），保证等级名始终落在色条正上方。
        hourlyAqiColor(item.aqi).setFill()
        UIBezierPath(roundedRect: rect, cornerRadius: HourlyMetrics.barRadius).fill()
        guard !item.aqiName.isEmpty else { return }
        let font = UIFont.systemFont(ofSize: 12)
        let attrs: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: HourlyText.secondary]
        let width = HourlyText.width(item.aqiName, font: font)
        let baseline = HourlyMetrics.aqiTop - 7
        (item.aqiName as NSString).draw(
            at: CGPoint(x: rect.midX - width / 2, y: baseline - font.ascender),
            withAttributes: attrs
        )
    }
}

// MARK: - 文本工具

enum HourlyText {
    /// 原版 12dp 文字：`#333333`（深色模式取次级文字色）。
    static var secondary: UIColor {
        UIColor { trait in
            trait.userInterfaceStyle == .dark ? UIColor(hexValue: 0xB0B0B0) : UIColor(hexValue: 0x333333)
        }
    }

    /// 原版时间文字 `#222222`（12pt，深色模式取主文字色）。
    static var primary: UIColor {
        UIColor { trait in
            trait.userInterfaceStyle == .dark ? UIColor(hexValue: 0xE9E9E9) : UIColor(hexValue: 0x222222)
        }
    }

    static func width(_ text: String, font: UIFont) -> CGFloat {
        (text as NSString).size(withAttributes: [.font: font]).width
    }

    /// 气泡宽度：文字宽 + 左右各 8pt（原版 `dip2px(16) + textWidth`）。
    static func bubbleWidth(_ text: String) -> CGFloat {
        guard !text.isEmpty else { return 0 }
        return width(text, font: .systemFont(ofSize: 15)) + HourlyMetrics.bubbleTextInset * 2
    }
}
