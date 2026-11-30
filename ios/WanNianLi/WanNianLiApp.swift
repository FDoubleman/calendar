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
    @StateObject private var router = AppRouter.shared
    @StateObject private var settings = SettingsStore.shared
    @StateObject private var weatherBootstrap = WeatherViewModel()
    @State private var didBootstrap = false

    /// 调试用：`-route day|shichen|baihua|festivalList|dateCalc|auspicious|compass|...`
    /// 可直接把某个二级页面压栈，便于自动化截图。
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
        case "settings": return .settings
        case "search": return .search
        case "reminders": return .reminderCenter
        case "chooseDay": return .chooseDay("嫁娶", true)
        case "anomaly": return .weatherAnomaly(Self.sampleAnomaly())
        default: return nil
        }
    }

    /// 调试用：异常天气详情页样例（真实预警需要恰好有预警的城市）。
    private static func sampleAnomaly() -> WeatherAnomaly {
        WeatherAnomaly(
            desc: "北京市气象台发布寒潮蓝色预警",
            detail: "受强冷空气影响，预计未来 48 小时最低气温将下降 8℃ 以上，并伴有 4 级左右偏北风，请注意防范。",
            shortDesc: "寒潮蓝色预警",
            icon: "cold",
            bigIcon: "cold",
            defenses: [
                AnomalyDefense(icon: "👕", suggests: ["注意添衣保暖，老人小孩减少外出", "外出戴好帽子、围巾和手套"]),
                AnomalyDefense(icon: "🏠", suggests: ["关好门窗，固定室外物品", "检查水管、水表防冻措施"]),
                AnomalyDefense(icon: "🌾", suggests: ["做好农作物、水产养殖防寒", "牲畜圈舍注意保温"]),
            ],
            weekly: [
                WeeklyAnomaly(name: "降水", value: 2, icon: "rain"),
                WeeklyAnomaly(name: "大风", value: 1, icon: "wind"),
                WeeklyAnomaly(name: "低温", value: 3, icon: "cold"),
            ],
            url: ""
        )
    }

    /// 调试用：`-tab N` 直接落到指定 Tab（便于自动化截图）。
    private static func debugTab() -> Int? {
        let args = ProcessInfo.processInfo.arguments
        guard let idx = args.firstIndex(of: "-tab"), idx + 1 < args.count else { return nil }
        return Int(args[idx + 1])
    }

    var body: some View {
        TabView(selection: $router.selectedTab) {
            NavigationStack(path: $router.calendarPath) {
                CalendarScreen(selection: $router.selectedTab).appDestinations()
            }
            .tag(0)

            NavigationStack(path: $router.almanacPath) {
                AlmanacScreen().appDestinations()
            }
            .tag(1)

            NavigationStack(path: $router.weatherPath) {
                WeatherScreen().appDestinations()
            }
            .tag(2)

            NavigationStack(path: $router.minePath) {
                MineScreen().appDestinations()
            }
            .tag(3)
        }
        .toolbar(.hidden, for: .tabBar)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if router.activePathIsEmpty {
                AppTabBar(selection: $router.selectedTab)
            }
        }
        .tint(AppColor.primary)
        .preferredColorScheme(settings.theme.colorScheme)
        .onAppear {
            if !didBootstrap {
                didBootstrap = true
                if let index = Self.debugTab(), (0...3).contains(index) {
                    router.selectedTab = index
                }
                ReminderScheduler.shared.installDelegateIfNeeded()
                ReminderScheduler.shared.rescheduleAll()
                if let route = debugRoute() {
                    switch router.selectedTab {
                    case 1: router.almanacPath.append(route)
                    case 2: router.weatherPath.append(route)
                    case 3: router.minePath.append(route)
                    default: router.calendarPath.append(route)
                    }
                }
            }
        }
        .task {
            await weatherBootstrap.load()
            if AccountStore.shared.isLoggedIn {
                await AccountStore.shared.refresh()
                await ScheduleStore.shared.sync()
            }
        }
    }
}

/// 底部 Tab（对齐官方 `layout_main_tab.xml`）：
/// 60pt = 10pt 透明 + 1 物理像素 `#E6E6E6` 线 + 50pt 白底；
/// 5 槽：日历 / 黄历 / 听日历（音频）/ 天气 / 我的；选中项 53×30 红胶囊 + 官方位图文字。
struct AppTabBar: View {
    @Binding var selection: Int
    @Environment(\.displayScale) private var displayScale
    @ObservedObject private var audio = TabAudio.shared

    private let items: [(index: Int, normal: String, selected: String, label: String)] = [
        (0, "tab_button_calendar", "tab_button_calendar_selected", "日历"),
        (1, "tab_button_huangli", "tab_button_huangli_selected", "黄历"),
        (2, "tab_button_tianqi", "tab_button_tianqi_selected", "天气"),
        (3, "tab_button_mine", "tab_button_mine_selected", "我的"),
    ]

    /// 调试用：异常天气详情页样例（真实预警需要恰好有预警的城市）。
    private static func sampleAnomaly() -> WeatherAnomaly {
        WeatherAnomaly(
            desc: "北京市气象台发布寒潮蓝色预警",
            detail: "受强冷空气影响，预计未来 48 小时最低气温将下降 8℃ 以上，并伴有 4 级左右偏北风，请注意防范。",
            shortDesc: "寒潮蓝色预警",
            icon: "cold",
            bigIcon: "cold",
            defenses: [
                AnomalyDefense(icon: "👕", suggests: ["注意添衣保暖，老人小孩减少外出", "外出戴好帽子、围巾和手套"]),
                AnomalyDefense(icon: "🏠", suggests: ["关好门窗，固定室外物品", "检查水管、水表防冻措施"]),
                AnomalyDefense(icon: "🌾", suggests: ["做好农作物、水产养殖防寒", "牲畜圈舍注意保温"]),
            ],
            weekly: [
                WeeklyAnomaly(name: "降水", value: 2, icon: "rain"),
                WeeklyAnomaly(name: "大风", value: 1, icon: "wind"),
                WeeklyAnomaly(name: "低温", value: 3, icon: "cold"),
            ],
            url: ""
        )
    }

    /// 调试用：`-tab N` 直接落到指定 Tab（便于自动化截图）。
    private static func debugTab() -> Int? {
        let args = ProcessInfo.processInfo.arguments
        guard let idx = args.firstIndex(of: "-tab"), idx + 1 < args.count else { return nil }
        return Int(args[idx + 1])
    }

    var body: some View {
        VStack(spacing: 0) {
            Spacer().frame(height: 10)
            Rectangle()
                .fill(AppColor.tabBarLine)
                .frame(height: 1 / displayScale)
            HStack(spacing: 0) {
                tabSlot(items[0])
                tabSlot(items[1])
                audioSlot
                tabSlot(items[2])
                tabSlot(items[3])
            }
            .frame(height: 50)
            .background(AppColor.cardBg)
        }
        .frame(height: 60)
    }

    private func tabSlot(_ item: (index: Int, normal: String, selected: String, label: String)) -> some View {
        let isSelected = selection == item.index
        return Button {
            selection = item.index
        } label: {
            ZStack {
                Capsule()
                    .fill(isSelected ? AppColor.primary : Color.clear)
                    .frame(width: 53, height: 30)
                Image(isSelected ? item.selected : item.normal)
                    .renderingMode(isSelected ? .original : .template)
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 36, height: 19)
                    .foregroundStyle(isSelected ? Color.white : AppColor.textPrimary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(item.label)
        .accessibilityIdentifier("tab.\(item.index)")
    }

    private var audioSlot: some View {
        Button {
            TabAudio.shared.toggle(TabAudioText.today(AppSelection.shared.date))
        } label: {
            VStack {
                Spacer()
                if audio.playing {
                    Image("ic_tabbar_btn_pause")
                        .resizable()
                        .interpolation(.high)
                        .aspectRatio(contentMode: .fit)
                        .frame(width: 41, height: 41)
                        .padding(.bottom, 5)
                } else {
                    Image("tab_audio_cover")
                        .resizable()
                        .interpolation(.high)
                        .aspectRatio(contentMode: .fit)
                        .frame(width: 36, height: 36)
                        .clipShape(Circle())
                        .padding(.bottom, 7)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(audio.playing ? "暂停听日历" : "听日历")
        .accessibilityIdentifier("tab.audio")
    }
}
