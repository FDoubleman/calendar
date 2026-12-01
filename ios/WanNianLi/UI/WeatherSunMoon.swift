import SwiftUI

/// 天气「日出日落·月相」卡（按 iPhone 原版截图像素复刻，逻辑对齐 APK 反编译实现）。
///
/// 原版结构（402pt 宽屏、参考截图 1.5429px/pt，卡片 382×288.7pt、圆角 12）：
/// 1. 标题「日出日落·月相」18pt bold，左/上边距 12；
/// 2. 两行 × 三列：日出 / 日落 / 昼长，月出 / 月落 / 月相；
///    每列 = 30pt 图标 + 12pt 灰色标签 + 15pt 深灰取值，三列等宽（水平 11.4、列距 6.5）；
/// 3. 日 / 月两条 180° 虚线半圆弧（宽 157pt、半径 78.5、水平留白 24、弧间距 20），
///    圆弧下方是日出/日落、月出/月落时间，与弧两端对齐。
///
/// 弧线是「已过时间」进度条：区间内从升起点沿弧画到当前时刻、竖直收口到基线，
/// 当前时刻放一个 8.6pt 橙色圆点；**区间外（未升 / 已落）整弧填满、不画点** ——
/// 与 `CalendarSunView.java` / `CalendarMoonView.java` 的 `drawArc` 逻辑一致。
/// 月升/月落带「昨/今/明」flag 时，按原版 `getNowRiseTime` / `getNowSetTime` 的 ±24h 展开
/// 计算进度，并在时间后显示 `-1天` / `+1天`。
struct WeatherSunMoonCard: View {
    let day: WeatherDaily?
    /// 计算弧线进度用的“当前时间”。默认取 `Date()`；UI 测试/截图可用启动参数固定。
    var now: Date = Date()

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("日出日落·月相")
                .font(.system(size: SunMoonMetrics.titleSize, weight: .bold))
                // 原版标题 ink 173×25 参考像素；本机系统字宽 171.2，用 +0.24pt/字 的
                // tracking 补齐到 173（高度不变），与 R58 的逐项对齐表一致。
                .tracking(0.24)
                .foregroundStyle(AppColor.textPrimary)
                .padding(.leading, SunMoonMetrics.titleLeading)
                .padding(.top, SunMoonMetrics.titleTop)
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityIdentifier("weather.sunmoon.title")

            HStack(spacing: SunMoonMetrics.cellSpacing) {
                astroCell("日出", timeText(day?.sunrise), icon: "home_icon_richu", id: "weather.sunmoon.sunrise")
                astroCell("日落", timeText(day?.sunset), icon: "home_icon_riluo", id: "weather.sunmoon.sunset")
                astroCell("昼长", dayLengthText, icon: "home_icon_zouchang", id: "weather.sunmoon.daylength")
            }
            .padding(.horizontal, SunMoonMetrics.rowLeading)
            .padding(.top, SunMoonMetrics.firstRowTop)

            HStack(spacing: SunMoonMetrics.cellSpacing) {
                astroCell("月出", timeText(day?.moonrise), icon: "home_icon_yuechu",
                          id: "weather.sunmoon.moonrise",
                          dayMark: SunMoonWindow.dayMark(day?.moonriseFlag ?? 0))
                astroCell("月落", timeText(day?.moonset), icon: "home_icon_yueluo",
                          id: "weather.sunmoon.moonset",
                          dayMark: SunMoonWindow.dayMark(day?.moonsetFlag ?? 0))
                astroCell("月相", phaseText, icon: "home_icon_yuexiang", id: "weather.sunmoon.phase")
            }
            .padding(.horizontal, SunMoonMetrics.rowLeading)
            .padding(.top, SunMoonMetrics.rowGap)

            HStack(alignment: .top, spacing: SunMoonMetrics.arcSpacing) {
                arcColumn(kind: .sun,
                          riseLabel: "日出", rise: day?.sunrise, riseFlag: 0,
                          setLabel: "日落", set: day?.sunset, setFlag: 0,
                          id: "weather.sunmoon.arc.sun")
                arcColumn(kind: .moon,
                          riseLabel: "月出", rise: day?.moonrise, riseFlag: day?.moonriseFlag ?? 0,
                          setLabel: "月落", set: day?.moonset, setFlag: day?.moonsetFlag ?? 0,
                          id: "weather.sunmoon.arc.moon")
            }
            .padding(.horizontal, SunMoonMetrics.arcHorizontalPadding)
            .padding(.top, SunMoonMetrics.arcTopGap)
            .padding(.bottom, SunMoonMetrics.cardBottomPadding)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: SunMoonMetrics.cardRadius, style: .continuous))
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("weather.sunmoon")
    }

    // MARK: - 单元格

    private func astroCell(
        _ label: String,
        _ value: String,
        icon: String,
        id: String,
        dayMark: String? = nil
    ) -> some View {
        HStack(spacing: SunMoonMetrics.iconTextGap) {
            Image(icon)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: SunMoonMetrics.iconSize, height: SunMoonMetrics.iconSize)
                .offset(y: SunMoonMetrics.iconYOffset)
            VStack(alignment: .leading, spacing: SunMoonMetrics.labelValueGap) {
                SunMoonText.mixed(label, size: SunMoonMetrics.labelSize)
                    .foregroundStyle(SunMoonColor.label)
                    .frame(height: SunMoonMetrics.labelLineHeight, alignment: .leading)
                HStack(alignment: .firstTextBaseline, spacing: 2) {
                    SunMoonText.mixed(value, size: SunMoonMetrics.valueSize)
                        .foregroundStyle(SunMoonColor.value)
                        .lineLimit(1)
                    if let dayMark {
                        Text(dayMark)
                            .font(.system(size: SunMoonMetrics.dayMarkSize))
                            .foregroundStyle(SunMoonColor.label)
                    }
                }
                .frame(height: SunMoonMetrics.valueLineHeight, alignment: .leading)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier(id)
    }

    // MARK: - 弧线

    private func arcColumn(
        kind: SunMoonArcKind,
        riseLabel: String,
        rise: String?,
        riseFlag: Int,
        setLabel: String,
        set: String?,
        setFlag: Int,
        id: String
    ) -> some View {
        let window = SunMoonWindow(rise: rise, set: set, riseFlag: riseFlag, setFlag: setFlag)
        return VStack(spacing: SunMoonMetrics.arcLabelGap) {
            SunMoonArcCanvas(
                kind: kind,
                progress: window.progress(at: now),
                showsDot: window.isActive(at: now),
                accessibilityID: id
            )
            .frame(height: SunMoonMetrics.arcRadius)
            HStack(spacing: 0) {
                SunMoonText.mixed("\(riseLabel)\(timeText(rise))", size: SunMoonMetrics.bottomLabelSize)
                Spacer(minLength: 0)
                SunMoonText.mixed("\(setLabel)\(timeText(set))", size: SunMoonMetrics.bottomLabelSize)
            }
            .foregroundStyle(SunMoonColor.bottomLabel)
            .lineLimit(1)
            .frame(height: SunMoonMetrics.bottomLineHeight, alignment: .leading)
        }
        .frame(maxWidth: .infinity)
    }

    // MARK: - 文案

    private func timeText(_ raw: String?) -> String {
        guard let raw, !raw.isEmpty else { return "--:--" }
        return raw
    }

    private var dayLengthText: String {
        guard let day else { return "--" }
        return SunMoonWindow.dayLength(from: day.sunrise, to: day.sunset)
    }

    private var phaseText: String {
        guard let phase = day?.moonPhase, !phase.isEmpty else { return "--" }
        return phase
    }
}

// MARK: - 常量（全部来自原版截图测量）

enum SunMoonMetrics {
    static let cardRadius: CGFloat = 12

    static let titleSize: CGFloat = 18
    static let titleTop: CGFloat = 12.9
    static let titleLeading: CGFloat = 12

    static let rowLeading: CGFloat = 11.4
    static let cellSpacing: CGFloat = 6.5
    static let iconSize: CGFloat = 30
    static let iconTextGap: CGFloat = 5.7
    /// 图标相对文字块的竖直微调（原版图标中心比文字块中心低约 0.2pt）。
    static let iconYOffset: CGFloat = 0.2
    static let firstRowTop: CGFloat = 18.0
    static let rowGap: CGFloat = 26.75
    /// 标签 / 取值 / 底部时间三行文字的固定行高（保证 ink 居中，便于逐像素对齐）。
    static let labelLineHeight: CGFloat = 14.5
    static let valueLineHeight: CGFloat = 19.5
    static let bottomLineHeight: CGFloat = 14.0
    static let labelSize: CGFloat = 12
    static let valueSize: CGFloat = 15
    static let bottomLabelSize: CGFloat = 11.2
    /// 「-1天 / +1天」标记字号（原版是时间旁边的小 TextView）。
    static let dayMarkSize: CGFloat = 9
    static let labelValueGap: CGFloat = 2.45

    static let arcHorizontalPadding: CGFloat = 24
    static let arcSpacing: CGFloat = 20
    static let arcRadius: CGFloat = 78.5
    static let arcTopGap: CGFloat = 24.7
    static let arcLabelGap: CGFloat = 6.2
    static let cardBottomPadding: CGFloat = 13.35

    /// 原版虚线很细（≈0.7pt），是「短划 + 间隙」约 1.5 / 2.5pt 的圆点状。
    static let arcLineWidth: CGFloat = 0.7
    static let arcDash: [CGFloat] = [1.5, 2.5]
    static let dotDiameter: CGFloat = 8.6
}

private enum SunMoonColor {
    static let label = Color.dynamic(light: 0x666666, dark: 0x9E9E9E)
    static let value = Color.dynamic(light: 0x555555, dark: 0xE0E0E0)
    static let bottomLabel = Color.dynamic(light: 0x666666, dark: 0x9E9E9E)

    static let sunFill = Color.dynamic(light: 0xFFFAEE, dark: 0x2B2617)
    static let sunStroke = Color.dynamic(light: 0xE9B83C, dark: 0xE9B83C)
    static let moonFill = Color.dynamic(light: 0xFAF6FE, dark: 0x1F1C2C)
    static let moonStroke = Color.dynamic(light: 0x28165F, dark: 0x8F86C8)
    static let dot = Color.dynamic(light: 0xFFB500, dark: 0xFFB500)
}

// MARK: - 混排文字

/// 原版把「数字 / 中文」按脚本分别排版：数字走 SF（0.556em），中文走苹方（1em）。
/// 单个 SwiftUI Text 在中文语境里会把数字按 CJK 宽度排版（0.746em，整串宽约 10%），
/// 因此这里用 AttributedString 按脚本显式指定字体（拉丁 → system / 中文 → PingFang），
/// 还原原版字宽（15pt 的「9时34分」63.3pt → 57.9pt）。
enum SunMoonText {
    static func mixed(_ text: String, size: CGFloat) -> Text {
        let segments = split(text)
        var attributed = AttributedString()
        for segment in segments {
            var part = AttributedString(segment.text)
            part.font = segment.isCJK
                ? .custom("PingFangSC-Regular", size: size)
                : .system(size: size)
            attributed.append(part)
        }
        return Text(attributed)
    }

    /// 按「中文（含全角） / 其它」切段，保持原顺序。
    static func split(_ text: String) -> [(text: String, isCJK: Bool)] {
        var result: [(String, Bool)] = []
        for ch in text {
            let cjk = ch.unicodeScalars.contains { $0.value >= 0x2E80 }
            if var last = result.last, last.1 == cjk {
                last.0.append(ch)
                result[result.count - 1] = last
            } else {
                result.append((String(ch), cjk))
            }
        }
        return result
    }
}

// MARK: - 时间窗口（对齐原版 CalendarSunView / CalendarMoonView）

/// 一次「升→落」时间窗及其进度换算。
///
/// 复刻 APK 反编译实现（`CalendarSunView.onDraw` / `CalendarMoonView.onDraw`）：
/// - 区间内：按 `已过时长 / 总时长` 线性换算成弧线扫过角度，画部分填充 + 进度标记；
/// - 区间外（未升 / 已落）：**整条弧填满**、不画标记（原版 else 分支 `drawArc(FILL)`）；
/// - 月升/月落带「昨/今/明」标记（`rise_time_flag` / `fall_time_flag`），
///   跨零点时用 ±24h 展开计算已过时长与总时长（原版 `getNowRiseTime` / `getNowSetTime`）。
struct SunMoonWindow {
    static let totalMinutes = 24 * 60

    let riseMinutes: Int?
    let setMinutes: Int?
    /// -1 昨天 / 0 今天 / 1 明天
    let riseFlag: Int
    let setFlag: Int

    init(rise: String?, set: String?, riseFlag: Int = 0, setFlag: Int = 0) {
        riseMinutes = SunMoonWindow.minutes(rise)
        setMinutes = SunMoonWindow.minutes(set)
        self.riseFlag = riseFlag
        self.setFlag = setFlag
    }

    static func minutes(_ text: String?) -> Int? {
        guard let text, !text.isEmpty else { return nil }
        let parts = text.split(separator: ":").compactMap { Int($0) }
        guard parts.count == 2 else { return nil }
        return parts[0] * 60 + parts[1]
    }

    private func minutesOfDay(_ date: Date) -> Int {
        let comps = Calendar.current.dateComponents([.hour, .minute], from: date)
        return (comps.hour ?? 0) * 60 + (comps.minute ?? 0)
    }

    /// 原版 `getNowRiseTime`：从升起点到此刻的分钟数（按 flag 展开跨零点）。
    func elapsedMinutes(at date: Date) -> Int? {
        guard let rise = riseMinutes else { return nil }
        let now = minutesOfDay(date)
        switch riseFlag {
        case -1: return (Self.totalMinutes - rise) + now
        case 0: return now - rise
        default: return 0
        }
    }

    /// 原版 `getNowSetTime`：升→落总时长（分钟）。
    var totalTimeMinutes: Int? {
        guard let rise = riseMinutes, let set = setMinutes else { return nil }
        switch riseFlag {
        case 0:
            if setFlag == 0 { return set - rise }
            if setFlag == 1 { return (set + Self.totalMinutes) - rise }
            return nil
        case -1:
            if setFlag == 0 { return (Self.totalMinutes - rise) + set }
            if setFlag == 1 { return (Self.totalMinutes - rise) + Self.totalMinutes + set }
            return nil
        default:
            return nil
        }
    }

    /// 原版 `isNeedDrawMoon`（太阳即 flag 0/0 → 今天 [升, 落] 区间）。
    /// 区间内才画「部分填充 + 进度点」，否则整弧填满。
    func isActive(at date: Date) -> Bool {
        guard let rise = riseMinutes, let set = setMinutes else { return false }
        let now = minutesOfDay(date)
        switch riseFlag {
        case 0:
            switch setFlag {
            case 0: return now >= rise && now <= set
            case 1: return now >= rise
            default: return false
            }
        case -1:
            switch setFlag {
            case 0: return now <= set
            case 1: return true
            default: return false
            }
        default:
            return false
        }
    }

    /// 弧线填充进度 0…1：区间内按已过时长插值，区间外整弧填满（原版 else 分支行为）。
    /// 升/落时间缺失时返回 nil（不画填充）；flag 表明此刻必然不在区间内时也整弧填满。
    func progress(at date: Date) -> Double? {
        guard riseMinutes != nil, setMinutes != nil else { return nil }
        guard isActive(at: date),
              let total = totalTimeMinutes, total > 0,
              let elapsed = elapsedMinutes(at: date) else { return 1 }
        return min(1, max(0, Double(elapsed) / Double(total)))
    }

    /// 原版 `showMoonInfo`：`rise_time_flag != 0` 时在时间旁显示「-1天 / +1天」。
    static func dayMark(_ flag: Int) -> String? {
        switch flag {
        case -1: return "-1天"
        case 1: return "+1天"
        default: return nil
        }
    }

    /// 「9时34分」；与原版 `calendar_day_duration_title`（`%1$s时%2$s分`）一致，差值 ≤0 时不显示。
    static func dayLength(from sunrise: String, to sunset: String) -> String {
        guard let rise = minutes(sunrise), let set = minutes(sunset) else { return "--" }
        let diff = set - rise
        guard diff > 0 else { return "--" }
        return "\(diff / 60)时\(diff % 60)分"
    }
}

// MARK: - 弧线画布

enum SunMoonArcKind {
    case sun
    case moon

    var fillColor: Color {
        switch self {
        case .sun: return SunMoonColor.sunFill
        case .moon: return SunMoonColor.moonFill
        }
    }

    var strokeColor: Color {
        switch self {
        case .sun: return SunMoonColor.sunStroke
        case .moon: return SunMoonColor.moonStroke
        }
    }
}

/// 180° 虚线半圆弧 + 进度填充 + 进度点。
///
/// 坐标系：宽度 = 直径，高度 = 半径；圆心在底边中点，弧从左侧基线经顶点到右侧基线。
private struct SunMoonArcCanvas: View {
    let kind: SunMoonArcKind
    /// 0…1，沿弧从左侧（升）到右侧（落）；nil 表示升落时间缺失（不填充）。
    let progress: Double?
    let showsDot: Bool
    let accessibilityID: String

    var body: some View {
        Canvas { context, size in
            let radius = min(size.width / 2, size.height)
            let center = CGPoint(x: size.width / 2, y: size.height)
            let startAngle: Double = 180
            let fillProgress = progress ?? 0
            let endAngle: Double = 180 - 180 * fillProgress
            let progressPoint = point(center: center, radius: radius, degrees: endAngle)

            if let progress, progress > 0 {
                var fill = Path()
                fill.move(to: CGPoint(x: center.x - radius, y: size.height))
                fill.addPath(arcPath(center: center, radius: radius, from: startAngle, to: endAngle))
                fill.addLine(to: CGPoint(x: progressPoint.x, y: size.height))
                fill.closeSubpath()
                context.fill(fill, with: .color(kind.fillColor))
            }

            let arc = arcPath(center: center, radius: radius, from: startAngle, to: 0)
            context.stroke(
                arc,
                with: .color(kind.strokeColor),
                style: StrokeStyle(
                    lineWidth: SunMoonMetrics.arcLineWidth,
                    lineCap: .round,
                    dash: SunMoonMetrics.arcDash
                )
            )

            if showsDot {
                let d = SunMoonMetrics.dotDiameter
                let rect = CGRect(
                    x: progressPoint.x - d / 2,
                    y: progressPoint.y - d / 2,
                    width: d,
                    height: d
                )
                context.fill(Path(ellipseIn: rect), with: .color(SunMoonColor.dot))
            }
        }
        .accessibilityElement()
        .accessibilityIdentifier(accessibilityID)
        .accessibilityValue("\(Int(((progress ?? 0) * 100).rounded()))%")
    }

    /// 采样折线画弧：避免 SwiftUI `addArc(clockwise:)` 在翻转坐标系下的方向歧义。
    private func arcPath(center: CGPoint, radius: CGFloat, from: Double, to: Double) -> Path {
        var path = Path()
        let steps = 90
        for i in 0...steps {
            let degrees = from + (to - from) * Double(i) / Double(steps)
            let p = point(center: center, radius: radius, degrees: degrees)
            if i == 0 {
                path.move(to: p)
            } else {
                path.addLine(to: p)
            }
        }
        return path
    }

    private func point(center: CGPoint, radius: CGFloat, degrees: Double) -> CGPoint {
        let rad = degrees * Double.pi / 180
        return CGPoint(
            x: center.x + radius * CGFloat(cos(rad)),
            y: center.y - radius * CGFloat(sin(rad))
        )
    }
}
