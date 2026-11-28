import SwiftUI
import AVFoundation

struct AlmanacScreen: View {
    @State private var date: SolarDate = .today
    @State private var explaining: String?
    @State private var speakEnabled = true

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }

    var body: some View {
        let d = detail
        VStack(spacing: 0) {
            topBar(d)
            ScrollView(showsIndicators: false) {
                VStack(spacing: 10) {
                    dateHeader(d)
                    yiJiCard(d)
                    listenBar(d)
                    quickLinks(d)
                    huangDiCard(d)
                    shichenCard(d)
                }
                .padding(.horizontal, 12)
                .padding(.top, 12)
                .padding(.bottom, 90)
            }
        }
        .background(AppColor.pageBg)
        .alert(explaining ?? "", isPresented: Binding(
            get: { explaining != nil },
            set: { if !$0 { explaining = nil } }
        )) {
            Button("知道了", role: .cancel) { explaining = nil }
        } message: {
            Text(AlmanacRepository.shared.explain(explaining ?? "") ?? "暂无解释")
        }
    }

    // MARK: - 顶栏

    private func topBar(_ d: AlmanacDetail) -> some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            ZStack {
                VStack(spacing: 4) {
                    HStack(spacing: 14) {
                        Text("黄历")
                            .font(.system(size: 18, weight: .medium))
                            .foregroundStyle(.white)
                        Text("好运")
                            .font(.system(size: 18))
                            .foregroundStyle(.white.opacity(0.55))
                    }
                    Rectangle()
                        .fill(.white)
                        .frame(width: 26, height: 2.5)
                }

                // 官方顶栏：微信分享图标（30dp）+「分享」15sp；收听仍在橙色条上。
                HStack {
                    Spacer()
                    ShareLink(item: shareText(d)) {
                        HStack(spacing: 4) {
                            ApkIconView(.share)
                            Text("分享").font(.system(size: 15)).foregroundStyle(.white)
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func shareText(_ d: AlmanacDetail) -> String {
        let day = d.day
        var s = "【\(day.date.month)月\(day.date.day)日 农历\(day.lunarDisplay)】"
        s += "\(day.ganzhi.year)年 \(day.ganzhi.month)月 \(day.ganzhi.day)日"
        s += "\n宜：\(d.yi.joined(separator: " "))"
        s += "\n忌：\(d.ji.joined(separator: " "))"
        s += "\n—— 来自「万年历」"
        return s
    }

    // MARK: - 日期头

    private func dateHeader(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 6) {
            Text(String(format: "%d年%d月%d日", d.day.date.year, d.day.date.month, d.day.date.day))
                .font(.system(size: 14))
                .foregroundStyle(AppColor.textSecondary)
            HStack(spacing: 16) {
                Text("❧").font(.system(size: 20)).foregroundStyle(AppColor.accentSoft.opacity(0.45))
                Text(d.day.lunarDisplay)
                    .font(.system(size: 40, weight: .medium))
                    .foregroundStyle(AppColor.accentSoft)
                Text("❧").font(.system(size: 20)).foregroundStyle(AppColor.accentSoft.opacity(0.45))
            }
            Text(String(format: "%@年 %@月 %@日[属%@]  %@ 第%d周",
                        d.day.ganzhi.year, d.day.ganzhi.month, d.day.ganzhi.day,
                        d.day.zodiac, d.day.weekName, d.day.weekOfYear))
                .font(.system(size: 13))
                .foregroundStyle(AppColor.textPrimary)
        }
        .padding(.top, 4)
    }

    // MARK: - 宜忌

    private func yiJiCard(_ d: AlmanacDetail) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top) {
                ApkIconView(.yiBadge)
                chips(d.yi, color: AppColor.yiGreen, bg: AppColor.yiBg)
                Spacer(minLength: 8)
                VStack(spacing: 8) {
                    pillButton("日程", color: AppColor.jiRed, bg: AppColor.jiBg) { speak(d) }
                    pillButton("问问", color: Color(hex: 0x8A6D3B), bg: AppColor.warmCardBg) { speak(d) }
                }
            }
            HStack(alignment: .top) {
                ApkIconView(.jiBadge)
                chips(d.ji, color: AppColor.jiRed, bg: AppColor.jiBg)
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func chips(_ terms: [String], color: Color, bg: Color) -> some View {
        FlowLayout(spacing: 6) {
            ForEach(terms, id: \.self) { term in
                Button {
                    explaining = term
                } label: {
                    Text(term)
                        .font(.system(size: 14))
                        .foregroundStyle(color)
                        .padding(.horizontal, 11)
                        .padding(.vertical, 6)
                        .background(bg)
                        .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 6, style: .continuous)
                                .stroke(color.opacity(0.45), lineWidth: 0.8)
                        )
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func pillButton(_ title: String, color: Color, bg: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 12))
                .foregroundStyle(color)
                .frame(width: 56)
                .padding(.vertical, 5)
                .background(bg)
                .clipShape(Capsule())
                .overlay(Capsule().stroke(color.opacity(0.5), lineWidth: 0.8))
        }
        .buttonStyle(.plain)
    }

    private func listenBar(_ d: AlmanacDetail) -> some View {
        Button {
            speak(d)
        } label: {
            HStack(spacing: 8) {
                ApkIconView(.play)
                Text("今日宜忌，点击收听")
                    .font(.system(size: 14))
                    .foregroundStyle(.white)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 11)
            .background(
                LinearGradient(colors: [Color(hex: 0xE8863C), Color(hex: 0xE0702E)],
                               startPoint: .leading, endPoint: .trailing)
            )
            .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    /// 白话解读 / 罗盘 / 时辰 快捷入口。
    private func quickLinks(_ d: AlmanacDetail) -> some View {
        HStack(spacing: 8) {
            NavigationLink(value: AppRoute.baihua(date)) {
                linkCard(.baihuaBook, "白话解读", "宜忌现代汉语")
            }.buttonStyle(.plain)
            NavigationLink(value: AppRoute.compass(date)) {
                linkCard(.compass, "罗盘", "五神方位")
            }.buttonStyle(.plain)
            NavigationLink(value: AppRoute.shichen(date)) {
                linkCard(.clock, "十二时辰", "吉凶宜忌")
            }.buttonStyle(.plain)
        }
    }

    private func linkCard(_ icon: ApkIcon, _ title: String, _ subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            ApkIconView(icon)
            Text(title).font(.system(size: 13, weight: .medium)).foregroundStyle(AppColor.textPrimary)
            Text(subtitle).font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .cardStyle()
    }

    // MARK: - 黄帝纪元卡

    private func huangDiCard(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 12) {
            Text("黄帝纪元" + chineseNumber(d.huangDiYear) + "年")
                .font(.system(size: 16, weight: .medium))
                .foregroundStyle(AppColor.textPrimary)

            HStack(alignment: .top, spacing: 0) {
                quad("五行", d.wuxing)
                quad("值神", d.zhiShen)
                quad("冲煞", d.chongSha)
                quad("星宿", d.xingXiu)
            }

            CompassView(directions: d.directions)

            VStack(spacing: 0) {
                keyValue("今日胎神", d.taiShen)
                keyValue("建除十二神", d.jianChuDay)
                Divider().overlay(AppColor.divider)
                keyValue("彭祖百忌", d.pengZu)
                Divider().overlay(AppColor.divider)
                keyValue("吉神宜趋", d.jiShen.joined(separator: " "))
                keyValue("凶神宜忌", d.xiongShen.joined(separator: " "))
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func quad(_ title: String, _ value: String) -> some View {
        VStack(spacing: 5) {
            Text(title).font(.system(size: 14)).foregroundStyle(AppColor.accent)
            Text(value).font(.system(size: 13)).foregroundStyle(AppColor.textPrimary).lineLimit(2)
                .minimumScaleFactor(0.85).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
    }

    private func keyValue(_ key: String, _ value: String) -> some View {
        HStack(alignment: .top, spacing: 0) {
            Text(key)
                .font(.system(size: 12))
                .foregroundStyle(AppColor.accent)
                .frame(width: 84, alignment: .leading)
            Text(value)
                .font(.system(size: 12))
                .foregroundStyle(AppColor.textPrimary)
            Spacer(minLength: 0)
        }
        .padding(.vertical, 6)
    }

    // MARK: - 时辰

    private func shichenCard(_ d: AlmanacDetail) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("时辰吉凶").font(.system(size: 15, weight: .medium)).foregroundStyle(AppColor.textPrimary)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 2), spacing: 8) {
                ForEach(d.shichen) { row in
                    VStack(alignment: .leading, spacing: 3) {
                        HStack {
                            Text(row.ganzhi).font(.system(size: 13, weight: .medium))
                            Text(row.lucky ? "吉" : "凶")
                                .font(.system(size: 10))
                                .foregroundStyle(row.lucky ? AppColor.yiGreen : AppColor.jiRed)
                            Spacer()
                            Text(row.range).font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
                        }
                        Text(shichenText(row))
                            .font(.system(size: 10))
                            .foregroundStyle(AppColor.textSecondary)
                            .lineLimit(2)
                    }
                    .padding(8)
                    .background(AppColor.pageBg)
                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                }
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func shichenText(_ row: ShichenRow) -> String {
        var s = ""
        if !row.yi.isEmpty { s += "宜 " + row.yi.prefix(3).joined(separator: " ") }
        if !row.ji.isEmpty { s += (s.isEmpty ? "" : "  ") + "忌 " + row.ji.prefix(3).joined(separator: " ") }
        return s.isEmpty ? "—" : s
    }

    // MARK: - TTS

    private func speak(_ d: AlmanacDetail) {
        let text = "农历\(d.day.lunarDisplay)。宜：\(d.yi.joined(separator: "，"))。忌：\(d.ji.joined(separator: "，"))。"
        SpeechService.shared.speak(text)
    }

    private func chineseNumber(_ value: Int) -> String {
        let digits = ["零", "一", "二", "三", "四", "五", "六", "七", "八", "九"]
        let units = ["", "十", "百", "千"]
        if value == 0 { return "零" }
        var result = ""
        var zeroPending = false
        let chars = Array(String(value))
        for (i, ch) in chars.enumerated() {
            let digit = Int(String(ch))!
            let unit = units[chars.count - 1 - i]
            if digit == 0 {
                zeroPending = !result.isEmpty
            } else {
                if zeroPending { result += "零"; zeroPending = false }
                result += digits[digit] + unit
            }
        }
        if result.hasPrefix("一十") { result.removeFirst() }
        return result
    }
}

/// 简易流式布局（SwiftUI 没有内置 FlowLayout）。
struct FlowLayout: Layout {
    var spacing: CGFloat = 6

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowHeight: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x + size.width > maxWidth, x > 0 {
                x = 0
                y += rowHeight + spacing
                rowHeight = 0
            }
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: maxWidth == .infinity ? x : maxWidth, height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowHeight: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x + size.width > bounds.maxX, x > bounds.minX {
                x = bounds.minX
                y += rowHeight + spacing
                rowHeight = 0
            }
            view.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}

/// 罗盘：24 刻度 + 12 地支 + 五神方位。
struct CompassView: View {
    let directions: Directions

    private let zhi = ["子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥"]

    var body: some View {
        VStack(spacing: 10) {
            ZStack {
                Circle().stroke(AppColor.warmCardBorder, lineWidth: 1.5)
                Circle().stroke(AppColor.warmCardBorder, lineWidth: 1).padding(14)
                ForEach(0..<24, id: \.self) { i in
                    Rectangle()
                        .fill(AppColor.warmCardBorder)
                        .frame(width: 1, height: i % 6 == 0 ? 7 : 4)
                        .offset(y: -52)
                        .rotationEffect(.degrees(Double(i) * 15))
                }
                ForEach(Array(zhi.enumerated()), id: \.offset) { index, name in
                    let angle = Double(index) * 30.0 - 90.0
                    let rad = angle * .pi / 180
                    Text(name)
                        .font(.system(size: 9))
                        .foregroundStyle(AppColor.textTertiary)
                        .offset(x: cos(rad) * 34, y: sin(rad) * 34)
                }
                Text("罗盘").font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
            }
            .frame(width: 110, height: 110)

            VStack(spacing: 6) {
                HStack(spacing: 20) {
                    dirItem("财神", directions.caiShen)
                    dirItem("喜神", directions.xiShen)
                    dirItem("福神", directions.fuShen)
                }
                HStack(spacing: 20) {
                    dirItem("阳贵", directions.yangGui)
                    dirItem("阴贵", directions.yinGui)
                }
            }
        }
        .frame(maxWidth: .infinity)
    }

    private func dirItem(_ name: String, _ value: String) -> some View {
        HStack(spacing: 4) {
            Text(name).font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
            Text(value).font(.system(size: 12)).foregroundStyle(AppColor.accentSoft)
        }
    }
}

/// 系统 TTS 朗读。
final class SpeechService {
    static let shared = SpeechService()
    private let synthesizer = AVSpeechSynthesizer()

    func speak(_ text: String) {
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = AVSpeechSynthesisVoice(language: "zh-CN")
        utterance.rate = 0.45
        synthesizer.stopSpeaking(at: .immediate)
        synthesizer.speak(utterance)
    }
}
