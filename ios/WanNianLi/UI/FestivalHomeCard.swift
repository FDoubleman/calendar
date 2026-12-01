import SwiftUI
import UserNotifications
import UIKit

/// 日历页「节日节气」模块（官方 `CalendarFestiveHomeCard`，R56 像素级复刻）。
///
/// 参数全部取自反编译布局 `view_calendar_festive_home_card.xml`（dp 与 pt 1:1）：
/// * 卡片：左右边距 10、圆角 12、白底、无阴影；
/// * 头图：可见高 129（整图 200，向下被白底内容遮住）；
///   文字区 paddingTop 25 / bottom 15 / 左右 12；
/// * 书法字高 44、播放键 34（间距 4）、日期行高 17（13pt）、文案行高 20（15pt，上距 8）；
/// * 提醒胶囊：高 32、圆角 16、`#E0433B`、bold 14pt、左 padding 8 右 10、铃铛 18；
/// * 倒计时角标：高 29、右距 12.5（参考图实测；XML 为 15dp）、上无圆角/下左 10 下右 8、`#66000000`、
///   数字 16sp bold + 单位 13sp white70；
/// * 白底内容：padding 12；行高 44（缩略图 44 圆角 8、名称 16pt、日期 13pt 40%、
///   天数 17pt bold `#E0433B`）；分隔线 0.5（左缩进 54、上距 12）；
///   查看更多上距 18（装饰线 84×7、文字 14pt 40%）；三个入口高 36、圆角 8、
///   底色 `#14E0433B`、文字 14pt `#E0433B`、间距 8、上距 12。
///
/// 字号取反编译 `common_text_size_*px` 的 px 值 ÷2（26/28/30/32/34px → 13/14/15/16/17pt）：
/// 这是官方 iOS 版实测比例 —— 参考图与 13/14/15/16/17pt 渲染的文本宽度逐项相差 ≤1%，
/// 而按 Android dp 值（12/13/14/15/16pt）会窄 8%。
struct FestivalHomeCard: View {
    let date: SolarDate

    /// 官方卡片数据是「今天」基准（服务端 `star_sign_day=今天`），与选中日期无关；
    /// 调试参数 `-festive-date 2026-12-13` 可临时更换基准日，便于逐日截图核逻辑。
    private var effectiveDate: SolarDate {
        let args = ProcessInfo.processInfo.arguments
        guard let idx = args.firstIndex(of: "-festive-date"), idx + 1 < args.count else { return date }
        let parts = args[idx + 1].split(separator: "-")
        guard parts.count == 3, let y = Int(parts[0]), let m = Int(parts[1]), let d = Int(parts[2]),
              (1...12).contains(m), (1...SolarDate.daysInMonth(y, m)).contains(d) else { return date }
        return SolarDate(y, m, d)
    }

    @ObservedObject private var audio = TabAudio.shared
    @State private var showReminder = false

    // MARK: 布局常量（pt，与 XML dp 等值）

    private enum L {
        static let cardRadius: CGFloat = 12
        static let heroVisible: CGFloat = 129
        /// 头图在可见区以下还需延伸，供白卡圆角处透出。
        static let heroExtra: CGFloat = 12
        static let contentPadding: CGFloat = 12
        static let nameArtHeight: CGFloat = 31.7
        /// 书法字墨迹顶部（参考图实测 29.8pt，扣 0.5 抗锯齿余量）。
        static let nameArtTop: CGFloat = 29.3
        /// 播放键顶部（官方 34dp 框与 44dp 名图框垂直居中 → 29.9）。
        static let playTop: CGFloat = 29.9
        /// 书法字墨迹左缘（官方 name 图 x=12 + 透明边 1.6）。
        static let nameArtLeading: CGFloat = 13.6
        static let playSize: CGFloat = 34
        static let dateTop: CGFloat = 70.1
        static let dateHeight: CGFloat = 17
        static let descBottom: CGFloat = 114.7
        static let descHeight: CGFloat = 20
        static let pillHeight: CGFloat = 32
        static let badgeHeight: CGFloat = 29
        static let itemHeight: CGFloat = 44
        static let coverSize: CGFloat = 44
        static let dividerTop: CGFloat = 12
        static let moreTop: CGFloat = 18
        static let moreRowHeight: CGFloat = 22
        static let chipTop: CGFloat = 12
        static let chipHeight: CGFloat = 36
    }

    private static let accentRed = Color(hex: 0xE0433B)
    /// 正文色：浅色 #222222 / 深色 #E9E9E9（跟随 App 主题，深色下白卡变黑卡）。
    private static var textColor: Color { AppColor.textPrimary }

    var body: some View {
        if let model = FestivalHomeRepository.build(today: effectiveDate) {
            card(model)
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier("calendar.festiveCard")
                .task { await refreshReminderState() }
        } else {
            EmptyView()
        }
    }

    // MARK: - 卡片

    private func card(_ model: FestivalHomeModel) -> some View {
        ZStack(alignment: .top) {
            heroBackground(model.hero)
            heroOverlay(model.hero)
            VStack(spacing: 0) {
                Color.clear.frame(height: L.heroVisible)
                bottomContent(model)
            }
        }
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: L.cardRadius, style: .continuous))
        .padding(.horizontal, 10)
    }

    // MARK: - 头图

    @ViewBuilder
    private func heroBackground(_ item: FestivalHomeItem) -> some View {
        let height = L.heroVisible + L.heroExtra
        Group {
            if let name = item.heroImage, UIImage(named: name) != nil {
                Image(name)
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fill)
            } else {
                LinearGradient(
                    colors: seasonalGradient(item.name),
                    startPoint: .topLeading, endPoint: .bottomTrailing
                )
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: height)
        .clipped()
        .frame(maxHeight: .infinity, alignment: .top)
    }

    private func heroOverlay(_ item: FestivalHomeItem) -> some View {
        ZStack(alignment: .topLeading) {
            // 头图整体点击 → 节气/节日详情（官方 clFestiveHeroContent 点击进入
            // FestivalDetailWebActivity）；播放键/提醒胶囊画在其上层，优先响应。
            NavigationLink(value: AppRoute.festivalDetail(item.name, item.date)) {
                Color.clear.contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("calendar.festive.hero")

            // 倒计时角标（右上角，贴卡片顶边）
            countdownBadge(item)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .padding(.trailing, 12.5)

            // 书法字 + 播放键（各自按官方框位置定位：书法字墨迹顶 29.8、播放键顶 30.4）
            HStack(alignment: .top, spacing: 7.0) {
                nameView(item)
                playButton(item)
                    .offset(y: L.playTop - L.nameArtTop)
            }
            .offset(x: L.nameArtLeading, y: L.nameArtTop)

            // 日期行
            HStack(spacing: 5) {
                Text(item.dateDesc)
                    .font(.system(size: 12))
                    .foregroundStyle(.white)
                    .shadow(color: .black.opacity(0.2), radius: 1.2, x: 0, y: 0.6)
                    .lineLimit(1)
                if let tag = item.holidayTag {
                    Text(tag)
                        .font(.system(size: 12))
                        .foregroundStyle(Color(hex: item.accentColor))
                        .padding(.horizontal, 4)
                        .padding(.vertical, 1)
                        .background(.white)
                        .clipShape(RoundedRectangle(cornerRadius: 4, style: .continuous))
                }
            }
            .frame(height: L.dateHeight)
            .offset(x: L.contentPadding, y: L.dateTop)

            // 文案 + 提醒胶囊
            ZStack(alignment: .bottomLeading) {
                Text(item.title)
                    .font(.system(size: 14))
                    .foregroundStyle(.white)
                    .shadow(color: .black.opacity(0.2), radius: 1.2, x: 0, y: 0.6)
                    .lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.leading, L.contentPadding)
                    .padding(.trailing, showReminder ? 120 : 12)
                    .frame(height: L.descHeight, alignment: .center)

                if showReminder {
                    reminderPill
                        .frame(maxWidth: .infinity, alignment: .trailing)
                        .padding(.trailing, L.contentPadding)
                }
            }
            .frame(maxWidth: .infinity)
            .frame(height: L.pillHeight)
            .offset(y: L.descBottom - L.pillHeight)
        }
        .frame(maxWidth: .infinity)
        .frame(height: L.heroVisible, alignment: .topLeading)
        .clipped()
    }

    private func nameView(_ item: FestivalHomeItem) -> some View {
        Group {
            if let name = item.nameImage, UIImage(named: name) != nil {
                Image(name)
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(height: L.nameArtHeight)
                    .shadow(color: .black.opacity(0.2), radius: 1.2, x: 0, y: 0.6)
                    .accessibilityLabel(item.name)
            } else {
                Text(item.name)
                    .font(.custom("STSongti-SC-Light", size: item.kind == .festival ? 30 : 40))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                    .shadow(color: .black.opacity(0.2), radius: 1.2, x: 0, y: 0.6)
            }
        }
    }

    private func playButton(_ item: FestivalHomeItem) -> some View {
        let speaking = audio.playing
        return Button {
            let text = FestivalDetailRepository.shared.detailOf(item.name)?
                .cardList.first?.paragraphs.first ?? item.title
            audio.toggle("\(item.name)。\(text)")
        } label: {
            Image(speaking ? "ic_calendar_festive_pause" : "ic_calendar_festive_play")
                .resizable()
                .interpolation(.high)
                .scaledToFit()
                .frame(width: L.playSize, height: L.playSize)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("calendar.festive.play")
    }

    private func countdownBadge(_ item: FestivalHomeItem) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 2) {
            Text(item.countdownText)
                .font(.system(size: 15, weight: .bold))
                .foregroundStyle(.white)
            if !item.countdownUnit.isEmpty {
                Text(item.countdownUnit)
                    .font(.system(size: 12))
                    .foregroundStyle(.white.opacity(0.7))
            }
        }
        .padding(.horizontal, 8)
        .frame(height: L.badgeHeight)
        .background(Color.black.opacity(0.4))
        .clipShape(
            UnevenRoundedRectangle(
                topLeadingRadius: 0,
                bottomLeadingRadius: 10,
                bottomTrailingRadius: 8,
                topTrailingRadius: 0,
                style: .continuous
            )
        )
    }

    private var reminderPill: some View {
        Button {
            openNotificationSettings()
        } label: {
            HStack(spacing: 2) {
                Image("ic_calendar_festive_remind")
                    .resizable()
                    .interpolation(.high)
                    .scaledToFit()
                    .frame(width: 18, height: 18)
                Text("提醒")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(.white)
            }
            .padding(.leading, 8)
            .padding(.trailing, 10)
            .frame(height: L.pillHeight)
            .background(Self.accentRed)
            .clipShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("calendar.festive.reminder")
    }

    // MARK: - 白底内容

    private func bottomContent(_ model: FestivalHomeModel) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(model.upcoming.enumerated()), id: \.element) { index, item in
                NavigationLink(value: AppRoute.festivalDetail(item.name, item.date)) {
                    upcomingRow(item)
                }
                .buttonStyle(.plain)
                .padding(.top, index == 0 ? 0 : L.dividerTop)
                if index == 0, model.upcoming.count > 1 {
                    Rectangle()
                        .fill(Self.textColor.opacity(0.05))
                        .frame(height: 0.5)
                        .padding(.leading, 54)
                        .padding(.top, L.dividerTop)
                }
            }

            NavigationLink(value: AppRoute.festivalList(0)) {
                moreTitle
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("calendar.festive.more")
            .padding(.top, L.moreTop)

            HStack(spacing: 8) {
                NavigationLink(value: AppRoute.festivalList(2)) { categoryChip("法定节假日") }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("calendar.festive.chip.legal")
                NavigationLink(value: AppRoute.festivalList(1)) { categoryChip("二十四节气") }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("calendar.festive.chip.solarTerm")
                NavigationLink(value: AppRoute.festivalList(0)) { categoryChip("公众节日") }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("calendar.festive.chip.public")
            }
            .padding(.top, L.chipTop)
        }
        .padding(L.contentPadding)
        .frame(maxWidth: .infinity, alignment: .topLeading)
        .background(AppColor.cardBg)
        .clipShape(
            UnevenRoundedRectangle(
                topLeadingRadius: 12, bottomLeadingRadius: 0,
                bottomTrailingRadius: 0, topTrailingRadius: 12,
                style: .continuous
            )
        )
    }

    private func upcomingRow(_ item: FestivalHomeItem) -> some View {
        HStack(spacing: 0) {
            cover(item)
                .frame(width: L.coverSize, height: L.coverSize)

            VStack(alignment: .leading, spacing: 0) {
                Text(item.name)
                    .font(.system(size: 16))
                    .foregroundStyle(Self.textColor)
                    .lineLimit(1)
                    .frame(height: 23, alignment: .center)
                Text(item.dateDesc)
                    .font(.system(size: 13))
                    .foregroundStyle(Self.textColor.opacity(0.4))
                    .lineLimit(1)
                    .frame(height: 18, alignment: .center)
            }
            .padding(.leading, 10)

            Spacer(minLength: 8)

            HStack(alignment: .firstTextBaseline, spacing: 2) {
                Text(item.countdownText)
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(Self.accentRed)
                if !item.countdownUnit.isEmpty {
                    Text(item.countdownUnit)
                        .font(.system(size: 12))
                        .foregroundStyle(Self.textColor.opacity(0.4))
                }
            }
        }
        .frame(height: L.itemHeight)
    }

    @ViewBuilder
    private func cover(_ item: FestivalHomeItem) -> some View {
        if let name = item.coverImage, UIImage(named: name) != nil {
            Image(name)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fill)
                .frame(width: L.coverSize, height: L.coverSize)
                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
        } else {
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(placeholderGradient(item.name))
                .frame(width: L.coverSize, height: L.coverSize)
                .overlay(
                    Text(String(item.name.prefix(1)))
                        .font(.system(size: 20, weight: .medium))
                        .foregroundStyle(.white.opacity(0.95))
                )
        }
    }

    private var moreTitle: some View {
        HStack(spacing: 8) {
            Image("ic_calendar_festive_more_line")
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 84, height: 7)
                .scaleEffect(x: -1, y: 1)
            Text("查看更多节气节日")
                .font(.system(size: 14))
                .foregroundStyle(Self.textColor.opacity(0.4))
                .lineLimit(1)
            Image("ic_calendar_festive_more_line")
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 84, height: 7)
        }
        .frame(height: L.moreRowHeight)
        .frame(maxWidth: .infinity, alignment: .center)
    }

    private func categoryChip(_ title: String) -> some View {
        Text(title)
            .font(.system(size: 14))
            .foregroundStyle(Self.accentRed)
            .frame(maxWidth: .infinity)
            .frame(height: L.chipHeight)
            .background(Self.accentRed.opacity(0.08))
            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
    }

    // MARK: - 兜底样式

    /// 无头图素材的节气：按季节给同色系渐变（官方为服务端图片，离线版兜底）。
    private func seasonalGradient(_ term: String) -> [Color] {
        let spring = ["立春", "雨水", "惊蛰", "春分", "清明", "谷雨"]
        let summer = ["立夏", "小满", "芒种", "夏至", "小暑", "大暑"]
        let autumn = ["立秋", "处暑", "白露", "秋分", "寒露", "霜降"]
        if spring.contains(term) { return [Color(hex: 0x9CCB9A), Color(hex: 0xD8E8C0)] }
        if summer.contains(term) { return [Color(hex: 0x8FC6E8), Color(hex: 0xD6ECF7)] }
        if autumn.contains(term) { return [Color(hex: 0xE4B879), Color(hex: 0xF3DFC0)] }
        return [Color(hex: 0x7E9FC9), Color(hex: 0xC9DAEC)]
    }

    /// 无缩略图素材的节日：按节名哈希取一组柔和渐变色。
    private func placeholderGradient(_ name: String) -> LinearGradient {
        let palettes: [(UInt32, UInt32)] = [
            (0xE8A87C, 0xC38D6B), (0x9DB7D8, 0x6F8FB5), (0xC7A6C9, 0x9C7DA0),
            (0x9CCB9A, 0x6F9E6C), (0xE3B7A0, 0xC08B72), (0xA9C7D9, 0x7D9EB3),
        ]
        let hash = name.unicodeScalars.reduce(0) { ($0 &* 31 &+ Int($1.value)) & 0x7fffffff }
        let pair = palettes[hash % palettes.count]
        return LinearGradient(
            colors: [Color(hex: pair.0), Color(hex: pair.1)],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    }

    // MARK: - 提醒权限

    private func refreshReminderState() async {
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        let authorized = settings.authorizationStatus == .authorized
            || settings.authorizationStatus == .provisional
            || settings.authorizationStatus == .ephemeral
        await MainActor.run { showReminder = !authorized }
    }

    private func openNotificationSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }
}
