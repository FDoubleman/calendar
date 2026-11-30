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

/// 二级页统一红顶栏（对应 Android `AppDimen.TitleBarHeight` 的 46dp 导航条）。
///
/// Android 所有二级页都是同一条：红底 46dp、左侧 40dp 圆形返回「‹」、居中 16sp Medium 标题、
/// 右侧 40dp 动作槽。iOS 之前有多页用系统 `navigationTitle`，观感与 Android 不一致，这里统一。
struct AndroidNavBar<Action: View>: View {
    let title: String
    let onBack: () -> Void
    @ViewBuilder var action: Action

    var body: some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            ZStack {
                Text(title)
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                    .padding(.horizontal, 44)
                HStack(spacing: 0) {
                    Button(action: onBack) {
                        Text("‹")
                            .font(.system(size: 20))
                            .foregroundStyle(.white)
                            .frame(width: 40, height: 40)
                            .contentShape(Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("返回")
                    Spacer(minLength: 0)
                    action
                        .frame(width: 40, height: 40)
                }
                .padding(.horizontal, 6)
            }
        }
    }
}

extension AndroidNavBar where Action == EmptyView {
    init(title: String, onBack: @escaping () -> Void) {
        self.init(title: title, onBack: onBack) { EmptyView() }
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
