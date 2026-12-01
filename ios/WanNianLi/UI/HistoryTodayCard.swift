import SwiftUI

/// 日历页「历史上的今天」卡（对齐原版 `layout_history_today_card.xml`）。
///
/// 几何全部取自反编译布局（1dp = 1pt）：
/// - 卡底 `#684520`，圆角 10；顶部 `home_calendar_history_header` 按 710:216 铺满卡宽，
///   高 ≈ 卡宽 × 0.304（370pt 卡约 112pt），后面的白色词条直接压在图上方
///   （原版 ConstraintLayout 就是这样叠的）。
/// - 标题行：左右 12/10、上 12、高 25；标题 18 medium 白，日期 18 medium 白、间距 10
///   （Android 写的是 bold，iOS 原版截图实测为 medium，见 docs/32）；
///   右侧「更多」14pt `white 80%` + 11pt 白色箭头（`icon_home_card_more_white`）。
/// - 词条容器：左右 12、标题行下 14、底 12；两条之间 10pt 连接线（1×10、`#E1D3C3`）。
/// - 单条：白底圆角 8、高 61；年份 15 medium `#222`（上 8、高 23、左 20、右 15）；
///   事件 14 `#777`（上 2、高 20、单行截断）；左侧时间轴竖线 1pt `#E1D3C3`（x=8.5）、
///   节点圆点 7pt `#D5C7B8`，首条不画上半段、末条不画下半段（原版 top/bottom indicator）。
struct HistoryTodayCard: View {
    let date: SolarDate

    private var events: [HistoryTodayEvent] {
        HistoryTodayRepository.shared.cardEvents(of: date)
    }

    var body: some View {
        if !events.isEmpty {
            // 原版整张卡都是点击区（`CalendarHistoryTodayCard.onViewClicked` → WebView），
            // 这里整卡进原生「更多」页；右侧「更多 ›」只是视觉提示。
            NavigationLink(value: AppRoute.historyToday(date)) {
                cardContent
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 10)
            .accessibilityIdentifier("calendar.history")
            .accessibilityLabel("历史上的今天，\(HistoryTodayRepository.title(of: date))")
        }
    }

    private var cardContent: some View {
        VStack(alignment: .leading, spacing: 0) {
            header
            eventsStack
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(alignment: .top) { banner }
        .background(Color(hex: 0x684520))
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    // MARK: - 顶部

    private var header: some View {
        HStack(alignment: .center, spacing: 0) {
            Text("历史上的今天")
                .font(.system(size: 18, weight: .medium))
                .foregroundStyle(.white)
                .lineLimit(1)

            Spacer().frame(width: 10)

            Text(HistoryTodayRepository.title(of: date))
                .font(.system(size: 18, weight: .medium))
                .foregroundStyle(.white)
                .lineLimit(1)

            Spacer(minLength: 8)

            HStack(spacing: 1) {
                Text("更多")
                    .font(.system(size: 14))
                    .foregroundStyle(Color.white.opacity(0.8))
                Image("icon_home_card_more_white")
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 11, height: 11)
                    .opacity(0.8)
            }
            // 原版「更多」TextView 高 44dp；整卡已可点，这里只负责视觉。
            .frame(height: 44)
            .padding(.leading, 10)
            .accessibilityIdentifier("calendar.history.more")
        }
        .frame(height: 25)
        .padding(.top, 12)
        .padding(.leading, 12)
        .padding(.trailing, 10)
    }

    /// 顶部时钟横幅：按原图 710:216 比例铺满卡宽，顶部对齐（原版 fitXY）。
    private var banner: some View {
        GeometryReader { geo in
            Image("home_calendar_history_header")
                .resizable()
                .interpolation(.high)
                .frame(width: geo.size.width, height: geo.size.width * 324 / 1065)
                .frame(maxHeight: .infinity, alignment: .top)
        }
    }

    // MARK: - 词条

    private var eventsStack: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(events.enumerated()), id: \.offset) { index, event in
                HistoryEventRow(
                    event: event,
                    showsTopConnector: index > 0,
                    showsBottomConnector: index < events.count - 1
                )
                if index < events.count - 1 {
                    // 两条白卡之间的 10pt 缺口，由 1×10 的竖线连起来。
                    Rectangle()
                        .fill(Color(hex: 0xE1D3C3))
                        .frame(width: 1, height: 10)
                        .padding(.leading, 8)
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.top, 14)
        .padding(.bottom, 12)
    }
}

/// 单条历史词条（白卡 + 左侧时间轴）。
private struct HistoryEventRow: View {
    let event: HistoryTodayEvent
    let showsTopConnector: Bool
    let showsBottomConnector: Bool
    /// 卡片里固定 61pt / 单行截断；「更多」页允许换行、高度自适应。
    var multiline = false

    private static let height: CGFloat = 61
    private static let axisX: CGFloat = 8.5

    var body: some View {
        rowContent
            .frame(maxWidth: .infinity, alignment: .leading)
            .modifier(FixedHeightIfSingleLine(active: !multiline, height: Self.height))
            .background(alignment: .topLeading) {
                timeline
            }
            .background(Color.white)
            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
    }

    private var rowContent: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(event.year + "年")
                // 16dp 是 Android 布局值；iOS 原版截图里这一行相对卡片略小，
                // 按「标题 18pt 的墨宽 : 年份墨宽」反推为 15pt。
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(Color(hex: 0x222222))
                .lineLimit(1)
                .frame(height: 23, alignment: .leading)
                .padding(.top, 8)

            Text(event.title)
                .font(.system(size: 14))
                .foregroundStyle(Color(hex: 0x777777))
                .lineLimit(multiline ? 3 : 1)
                .truncationMode(.tail)
                .fixedSize(horizontal: false, vertical: multiline)
                .frame(height: multiline ? nil : 20, alignment: .leading)
                .padding(.top, 2)
        }
        .padding(.leading, 20)
        .padding(.trailing, 15)
        .padding(.bottom, 8)
    }

    private var timeline: some View {
        GeometryReader { geo in
            let midY = geo.size.height / 2
            Path { path in
                if showsTopConnector {
                    path.move(to: CGPoint(x: Self.axisX, y: 0))
                    path.addLine(to: CGPoint(x: Self.axisX, y: midY))
                }
                if showsBottomConnector {
                    path.move(to: CGPoint(x: Self.axisX, y: midY))
                    path.addLine(to: CGPoint(x: Self.axisX, y: geo.size.height))
                }
            }
            .stroke(Color(hex: 0xE1D3C3), lineWidth: 1)

            Circle()
                .fill(Color(hex: 0xD5C7B8))
                .frame(width: 7, height: 7)
                .position(x: Self.axisX, y: midY)
        }
    }
}

/// 「更多」页：当天全部历史词条。
///
/// 原版点击「更多」跳 WebView（`CalendarHistoryTodayCard.onViewClicked` → `WebViewActivity`）；
/// 离线版没有对应网页，这里用同视觉语言的原生列表承接：同款棕底横幅 + 白卡时间轴。
struct HistoryTodayDetailView: View {
    let date: SolarDate
    @Environment(\.dismiss) private var dismiss

    private var events: [HistoryTodayEvent] {
        HistoryTodayRepository.shared.allEvents(of: date)
    }

    var body: some View {
        VStack(spacing: 0) {
            AndroidNavBar(title: "历史上的今天", onBack: { dismiss() })
            ScrollView(.vertical, showsIndicators: false) {
                VStack(spacing: 10) {
                    banner
                    if events.isEmpty {
                        emptyState
                    } else {
                        eventList
                    }
                }
                .padding(.horizontal, 10)
                .padding(.top, 10)
                .padding(.bottom, 24)
            }
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .accessibilityIdentifier("history.detail")
    }

    private var banner: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("历史上的今天")
                .font(.system(size: 18, weight: .medium))
                .foregroundStyle(.white)
            Spacer().frame(height: 4)
            Text("\(HistoryTodayRepository.title(of: date)) · 共 \(events.count) 条")
                .font(.system(size: 13))
                .foregroundStyle(Color.white.opacity(0.8))
        }
        .padding(.horizontal, 16)
        .padding(.top, 20)
        .padding(.bottom, 18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(alignment: .top) {
            GeometryReader { geo in
                Image("home_calendar_history_header")
                    .resizable()
                    .interpolation(.high)
                    .frame(width: geo.size.width, height: geo.size.width * 324 / 1065)
                    .frame(maxHeight: .infinity, alignment: .top)
            }
        }
        .background(Color(hex: 0x684520))
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    private var eventList: some View {
        VStack(spacing: 0) {
            ForEach(Array(events.enumerated()), id: \.offset) { index, event in
                HistoryEventRow(
                    event: event,
                    showsTopConnector: index > 0,
                    showsBottomConnector: index < events.count - 1,
                    multiline: true
                )
                if index < events.count - 1 {
                    Rectangle()
                        .fill(Color(hex: 0xE1D3C3))
                        .frame(width: 1, height: 10)
                        .padding(.leading, 8)
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 12)
        .background(Color(hex: 0x684520))
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    private var emptyState: some View {
        VStack(spacing: 8) {
            Text("暂无内容")
                .font(.system(size: 15))
                .foregroundStyle(AppColor.textPrimary)
            Text("换一天再看看")
                .font(.system(size: 12))
                .foregroundStyle(AppColor.textSecondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 48)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

/// 只在固定高度模式下套 `.frame(height:)`；多行模式保持自适应高度。
private struct FixedHeightIfSingleLine: ViewModifier {
    let active: Bool
    let height: CGFloat

    func body(content: Content) -> some View {
        if active {
            content.frame(height: height)
        } else {
            content
        }
    }
}
