import SwiftUI

/// 根容器路由：四个 Tab 各自一个导航栈 + 全局切换（对应 Android `MainActivity` 的 `route`/`tab` 状态）。
///
/// 之前 iOS 只绑定第一个 Tab 的路径，导致二级页面隐藏自定义 Tab 栏的行为不一致；
/// 这里把四个栈的路径统一提升，`activePathIsEmpty` 决定是否显示底栏。
@MainActor
final class AppRouter: ObservableObject {
    static let shared = AppRouter()

    @Published var selectedTab = 0
    @Published var calendarPath = NavigationPath()
    @Published var almanacPath = NavigationPath()
    @Published var weatherPath = NavigationPath()
    @Published var minePath = NavigationPath()

    private init() {}

    /// 当前 Tab 是否在根页面（根页面才显示底栏）。
    var activePathIsEmpty: Bool {
        switch selectedTab {
        case 0: return calendarPath.isEmpty
        case 1: return almanacPath.isEmpty
        case 2: return weatherPath.isEmpty
        case 3: return minePath.isEmpty
        default: return true
        }
    }

    /// 清空全部二级页面（对应 Android「跳回 Tabs 根」）。
    func resetAllPaths() {
        calendarPath = NavigationPath()
        almanacPath = NavigationPath()
        weatherPath = NavigationPath()
        minePath = NavigationPath()
    }

    /// 跳到黄历 Tab 并展示指定日期（择吉结果卡 / 日历入口）。
    func openAlmanac(date: SolarDate) {
        AppSelection.shared.select(date)
        resetAllPaths()
        selectedTab = 1
    }

    /// 跳到指定 Tab 根页面。
    func openTab(_ index: Int) {
        resetAllPaths()
        selectedTab = index
    }
}
