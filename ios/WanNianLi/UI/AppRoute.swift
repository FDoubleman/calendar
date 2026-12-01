import SwiftUI

/// 二级页面路由（对应 Android 版 `Route`）。
enum AppRoute: Hashable {
    case day(SolarDate)
    case shichen(SolarDate)
    case baihua(SolarDate)
    /// 节日与节气三 Tab（0=公众节日 / 1=节气 / 2=节假日）。
    case festivalList(Int)
    case festivalDetail(String, SolarDate)
    case dateCalc
    case auspicious
    case compass(SolarDate)
    case schedule(String?)        // 非空 = 按该日期筛选
    case login
    case wellness
    case fullAlmanac(SolarDate)
    case add
    case settings
    case search
    case reminderCenter
    case chooseDay(String, Bool)
    case weatherAnomaly(WeatherAnomaly)
    case historyToday(SolarDate)
}

extension View {
    /// 统一注册二级页面（每个 NavigationStack 各挂一次）。
    func appDestinations() -> some View {
        self.navigationDestination(for: AppRoute.self) { route in
            destinationView(for: route)
                // 自定义红顶栏隐藏了系统返回键，这里把边缘侧滑返回一并恢复。
                .enableSwipeBack()
        }
    }
}

/// 二级页目的地。独立成函数，便于统一挂 `enableSwipeBack()`。
@ViewBuilder
private func destinationView(for route: AppRoute) -> some View {
    switch route {
    case .day(let date): DayOverviewView(date: date)
    case .shichen(let date): ShichenView(date: date)
    case .baihua(let date): BaihuaView(date: date)
    case .festivalList(let tab): FestivalListView(initialTab: tab)
    case .festivalDetail(let name, let date): FestivalDetailView(name: name, date: date)
    case .dateCalc: DateCalcView()
    case .auspicious: AuspiciousView()
    case .compass(let date): CompassRoseView(date: date)
    case .schedule(let date): ScheduleListView(filterDate: date)
    case .login: LoginDestinationView()
    case .wellness: WellnessScreen()
    case .fullAlmanac(let date): DayDetailView(date: date)
    case .add: AddEntryView()
    case .settings: SettingsView()
    case .search: SearchView()
    case .reminderCenter: ReminderCenterView()
    case .chooseDay(let term, let isYi): ChooseDayView(term: term, isYi: isYi)
    case .weatherAnomaly(let anomaly): WeatherAnomalyView(anomaly: anomaly)
    case .historyToday(let date): HistoryTodayDetailView(date: date)
    }
}

/// 登录页路由包装：成功后自动返回上一页（Android `onSuccess` 回 Tabs）。
private struct LoginDestinationView: View {
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        LoginView(onSuccess: { dismiss() })
    }
}

/// 分享文本（对应 Android `toShareText()`）。
func shareText(_ d: AlmanacDetail) -> String {
    var s = ""
    s += "【\(d.day.date.year)年\(d.day.date.month)月\(d.day.date.day)日 \(d.day.weekName)】\n"
    s += "农历\(d.day.lunarDisplay)  \(d.day.ganzhi.year)年 \(d.day.ganzhi.month)月 \(d.day.ganzhi.day)日\n\n"
    s += "宜：\(d.yi.joined(separator: " "))\n"
    s += "忌：\(d.ji.joined(separator: " "))\n\n"
    s += "五行 \(d.wuxing)　值神 \(d.zhiShen)　\(d.jianChu)日\n"
    s += "冲煞 \(d.chongSha)　星宿 \(d.xingXiu)\n"
    s += "财神 \(d.directions.caiShen)　喜神 \(d.directions.xiShen)　福神 \(d.directions.fuShen)\n"
    s += "胎神 \(d.taiShen)\n"
    s += "彭祖 \(d.pengZu)\n"
    s += "—— 来自「万年历」"
    return s
}
