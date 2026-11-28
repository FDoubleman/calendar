import SwiftUI

@main
struct WanNianLiApp: App {
    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }
}

struct RootView: View {
    /// 调试用：`-tab N` 可直接落到指定 Tab（便于自动化截图）。
    @State private var selection: Int = {
        let args = ProcessInfo.processInfo.arguments
        if let idx = args.firstIndex(of: "-tab"), idx + 1 < args.count, let v = Int(args[idx + 1]) {
            return v
        }
        return 0
    }()

    /// 调试用：`-route day|shichen|baihua|festivalList|dateCalc|auspicious|compass`
    /// 可直接把某个二级页面压栈，便于自动化截图。
    @State private var routePath = NavigationPath()
    /// 启动即预取天气，日历三小卡与天气页共用同一份快照。
    @StateObject private var weatherBootstrap = WeatherViewModel()

    private func debugRoute() -> AppRoute? {
        let args = ProcessInfo.processInfo.arguments
        guard let idx = args.firstIndex(of: "-route"), idx + 1 < args.count else { return nil }
        let today = SolarDate.today
        switch args[idx + 1] {
        case "day": return .day(today)
        case "shichen": return .shichen(today)
        case "baihua": return .baihua(today)
        case "festivalList": return .festivalList
        case "dateCalc": return .dateCalc
        case "auspicious": return .auspicious
        case "compass": return .compass(today)
        case "festival": return .festivalDetail("春节", today)
        case "schedule": return .schedule(nil)
        case "login": return .login
        case "wellness": return .wellness
        case "add": return .add
        default: return nil
        }
    }

    var body: some View {
        TabView(selection: $selection) {
            NavigationStack(path: $routePath) { CalendarScreen(selection: $selection).appDestinations() }
                .tag(0)
            NavigationStack { AlmanacScreen().appDestinations() }
                .tag(1)
            NavigationStack { WeatherScreen() }
                .tag(2)
            NavigationStack { MineScreen().appDestinations() }
                .tag(3)
        }
        .toolbar(.hidden, for: .tabBar)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if routePath.isEmpty {
                AppTabBar(selection: $selection)
            }
        }
        .tint(AppColor.primary)
        .onAppear {
            if let route = debugRoute() { routePath.append(route) }
        }
        .task {
            await weatherBootstrap.load()
        }
    }
}

/// 与官方/Android 一致的四 Tab：白底、纯文字、选中项红色胶囊（不再用系统图标 TabBar）。
struct AppTabBar: View {
    @Binding var selection: Int
    @Environment(\.displayScale) private var displayScale
    private let tabs = ["日历", "黄历", "天气", "我的"]

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Array(tabs.enumerated()), id: \.offset) { index, title in
                Button {
                    selection = index
                } label: {
                    ZStack {
                        if selection == index {
                            Capsule()
                                .fill(AppColor.primary)
                                .frame(width: 88, height: 34)
                        }
                        Text(title)
                            .font(.system(size: 15, weight: selection == index ? .medium : .regular))
                            .foregroundStyle(selection == index ? AppColor.cardBg : AppColor.textPrimary)
                    }
                    .frame(maxWidth: .infinity, minHeight: 60)
                }
                .buttonStyle(.plain)
            }
        }
        .frame(height: 60)
        .background(AppColor.cardBg)
        .overlay(alignment: .top) {
            // 官方 Tab 栏顶线：`tab_line_view` 高 1px、色 #E6E6E6（layout_main_tab.xml:11-16）。
            // 用 1/displayScale 得到真正的 1 物理像素，而不是 1pt（3x 屏上会变成 3px）。
            Rectangle()
                .fill(AppColor.tabBarLine)
                .frame(height: 1 / displayScale)
        }
    }
}
