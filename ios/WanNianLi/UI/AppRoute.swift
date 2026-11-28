import SwiftUI

/// 二级页面路由（对应 Android 版 `Route`）。
enum AppRoute: Hashable {
    case day(SolarDate)
    case shichen(SolarDate)
    case baihua(SolarDate)
    case festivalList
    case festivalDetail(String, SolarDate)
    case dateCalc
    case auspicious
    case compass(SolarDate)
    case schedule(String?)        // 非空 = 按该日期筛选
    case login
    case wellness
    case fullAlmanac(SolarDate)
    case add
}

extension View {
    /// 统一注册二级页面（每个 NavigationStack 各挂一次）。
    func appDestinations() -> some View {
        self.navigationDestination(for: AppRoute.self) { route in
            switch route {
            case .day(let date): DayOverviewView(date: date)
            case .shichen(let date): ShichenView(date: date)
            case .baihua(let date): BaihuaView(date: date)
            case .festivalList: FestivalListView()
            case .festivalDetail(let name, let date): FestivalDetailView(name: name, date: date)
            case .dateCalc: DateCalcView()
            case .auspicious: AuspiciousView()
            case .compass(let date): CompassRoseView(date: date)
            case .schedule(let date): ScheduleListView(filterDate: date)
            case .login: LoginView(onSuccess: {})
            case .wellness: WellnessScreen()
            case .fullAlmanac(let date): DayDetailView(date: date)
            case .add: AddEntryView()
            }
        }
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
