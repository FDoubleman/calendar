import SwiftUI

enum Metrics {
    static let titleBarHeight: CGFloat = 46
    static let tabBarHeight: CGFloat = 60
    static let cardRadius: CGFloat = 14

    /// 月历格基准行高（5 行月份）。
    static let cellHeight: CGFloat = 64

    /// 月历区固定高度：对齐官方 `MyMonthView`（月历区恒为 320dp，行高 = 区高 / 行数）。
    /// 取 5 行基准，5 行月保持原样、6 行月压缩，翻月时下方卡片不再跳动。
    static let monthAreaHeight: CGFloat = cellHeight * 5
}

extension View {
    func cardStyle(radius: CGFloat = Metrics.cardRadius, background: Color = AppColor.cardBg) -> some View {
        self
            .background(background)
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
    }

    func warmCardStyle() -> some View {
        self
            .background(AppColor.warmCardBg)
            .clipShape(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous)
                    .stroke(AppColor.warmCardBorder, lineWidth: 1)
            )
    }
}

extension Color {
    /// 解析 `#RRGGBB` / `RRGGBB`（原版生活指数配色是这种字符串）。
    init(hexString: String, fallback: UInt32 = 0xE1FFEA) {
        var text = hexString.trimmingCharacters(in: .whitespacesAndNewlines)
        if text.hasPrefix("#") { text.removeFirst() }
        guard text.count == 6, let value = UInt32(text, radix: 16) else {
            self.init(hex: fallback)
            return
        }
        self.init(hex: value)
    }
}

/// 顶部红条（沉浸式：红色背景一直铺到状态栏下沿，内容仍排在安全区内）。
struct RedTopBar<Content: View>: View {
    let height: CGFloat
    @ViewBuilder var content: Content

    var body: some View {
        ZStack {
            AppColor.primary
            content
                .padding(.horizontal, 12)
                .frame(height: height)
        }
        .frame(height: height)
        .frame(maxWidth: .infinity)
        // 关键：只让「背景」侵入顶部安全区，标题/按钮仍落在状态栏之下。
        .background(AppColor.primary.ignoresSafeArea(edges: .top))
    }
}

/// 小胶囊标签（宜 / 忌 之类）。
struct TinyTag: View {
    let text: String
    let color: Color
    let background: Color

    var body: some View {
        Text(text)
            .font(.system(size: 10))
            .foregroundStyle(color)
            .frame(width: 17, height: 17)
            .background(background)
            .clipShape(RoundedRectangle(cornerRadius: 4, style: .continuous))
    }
}
