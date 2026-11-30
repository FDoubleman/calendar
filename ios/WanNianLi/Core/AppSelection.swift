import Foundation

/// 全局选中日期（对应 Android 根容器里跨 Tab 共享的 `date` 状态）。
///
/// 官方/Android 版中，日历页点选某天后再切到黄历，黄历展示的就是这一天；
/// 底部「听日历」朗读的也是当前选中日期。iOS 早期各 Tab 各自持有日期，
/// 这里提升为单例，保证三处行为一致。
@MainActor
final class AppSelection: ObservableObject {
    static let shared = AppSelection()

    @Published var date: SolarDate = .today

    private init() {}

    /// 只在新日期不同的时候写入，避免 SwiftUI 循环刷新。
    func select(_ newDate: SolarDate) {
        guard newDate != date else { return }
        date = newDate
    }

    func resetToToday() {
        select(.today)
    }
}
