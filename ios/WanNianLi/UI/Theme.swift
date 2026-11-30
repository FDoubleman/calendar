import SwiftUI
import UIKit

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

/// 全局统一的返回按钮：直接使用 APK `icon_back.png`（30dp），点击区 46pt。
///
/// 之前各页面混用 `‹` 文字、SF Symbol `chevron.left` 与 `arrow.left`，字号/线宽/视觉大小都不一致；
/// 这里收敛成一个组件，所有二级页与弹层一律使用它。
struct BackButton: View {
    var size: CGFloat = 30
    var tint: Color = .white
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Image("icon_back")
                .renderingMode(.template)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: size, height: size)
                .foregroundStyle(tint)
                .frame(width: 46, height: 46)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("返回")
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
                    BackButton(action: onBack)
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

// MARK: - 边缘侧滑返回

/// 自定义红顶栏的页面都调用了 `.navigationBarBackButtonHidden(true)`，
/// SwiftUI `NavigationStack` 会因此停用 `interactivePopGestureRecognizer`。
/// 在二级页背景挂一个透明控制器，接管手势 delegate 恢复系统边缘侧滑；
/// 仅当导航栈里还有上一页时放行，避免在根页面侧滑把界面卡死。
private final class SwipeBackGestureDelegate: NSObject, UIGestureRecognizerDelegate {
    weak var navigationController: UINavigationController?

    func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard let nav = navigationController, nav.viewControllers.count > 1 else { return false }
        if let coordinator = nav.transitionCoordinator, coordinator.isInteractive {
            return false
        }
        return nav.topViewController?.presentedViewController == nil
    }
}

private struct SwipeBackEnabler: UIViewControllerRepresentable {
    final class Coordinator {
        let delegate = SwipeBackGestureDelegate()
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIViewController(context: Context) -> UIViewController {
        let vc = PassthroughViewController()
        vc.view.backgroundColor = .clear
        install(on: vc, coordinator: context.coordinator)
        return vc
    }

    func updateUIViewController(_ vc: UIViewController, context: Context) {
        install(on: vc, coordinator: context.coordinator)
    }

    private func install(on vc: UIViewController, coordinator: Coordinator) {
        // make 时 vc 还没进导航栈，等一个 runloop 再取 navigationController。
        DispatchQueue.main.async {
            guard let nav = vc.navigationController else { return }
            coordinator.delegate.navigationController = nav
            let gesture = nav.interactivePopGestureRecognizer
            if gesture?.delegate !== coordinator.delegate {
                gesture?.delegate = coordinator.delegate
            }
            gesture?.isEnabled = true
        }
    }
}

/// 零尺寸透明容器：只用来拿到宿主 UINavigationController，不拦截任何事件。
private final class PassthroughViewController: UIViewController {
    override func loadView() {
        let v = UIView()
        v.backgroundColor = .clear
        v.isUserInteractionEnabled = false
        view = v
    }
}

extension View {
    /// 恢复二级页的左右边缘侧滑返回（与 Android 的返回手势行为一致）。
    func enableSwipeBack() -> some View {
        background(SwipeBackEnabler().frame(width: 0, height: 0))
    }
}
