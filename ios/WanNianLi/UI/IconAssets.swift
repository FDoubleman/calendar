import SwiftUI

/// 反编译 APK 原始图标（`Assets.xcassets`，全部按 3x（xxhdpi）声明）。
///
/// 用法约定：**不要再给图标手写 size**。3x 图集会让 `UIImage` 的 pointSize
/// 自动等于设计稿 dp（px / 3），所以 `Image(...)` 的固有尺寸就是官方尺寸。
/// 需要换尺寸时只改 `ApkIcon.size` 一处，所有页面自动一致。
///
/// 来源与再生成方式见 `ios/scripts/import_apk_icons.py`。
enum ApkIcon: String {
    // 日历页顶栏（fragment_ecalendar2.xml）
    case calendarMore = "ic_home_calendar_more"   // 14dp
    case today = "icon_home_jin"                  // 30dp
    case add = "icon_home_notehub"                // 30dp

    // 通用
    case cardMore = "icon_home_card_more_gray"    // 11dp
    case rowArrow = "arrow_gray"                  // 13dp
    case chevronDown = "icon_home_xiangxiajiantou" // 15dp

    // 日历卡
    case schedule = "ic_time_line_schedule"       // 16dp
    case lucky = "ic_cal_lucky"                   // 吉字挂签（高 26dp）

    // 我的页
    case search = "mine_icon_search"              // 30dp
    case settings = "mine_icon_setting"           // 30dp
    case message = "ic_mine_team_msg"             // 30dp
    case avatar = "message_head_single"           // 38dp
    case vip = "me_img_vip"                       // 22dp
    case woodFish = "ic_wood_fish"

    // 我的·常用工具（官方 item_mine_fuc_view：48dp）
    case toolFestival = "tool_festival"
    case toolCalculator = "tool_calculator"
    case toolAuspicious = "tool_ji"
    case toolPhysiology = "tool_shengli"
    case toolHistory = "tool_lishi"
    case toolWish = "tools_mem"
    case toolWidget = "tools_desk"
    case toolFeedback = "tools_feedback"

    // 顶栏 / 黄历
    case share = "ic_home_weather_share"          // 30dp
    case play = "home_almanac_audio_play"         // 24dp
    case refresh = "icon_refurbish"               // 30dp

    // 天气·日出日落月相
    case sunrise = "home_icon_richu"               // 29dp
    case sunset = "home_icon_riluo"                // 29dp
    case moon = "home_icon_moon_calendar"          // 15dp

    // 黄历快捷入口
    case baihuaBook = "icon_huangli_book"          // 19x14dp
    case compass = "huangli_img_luopan"            // 65dp
    case clock = "health_time_img_clock"           // 17dp
    case yiBadge = "huangli_img_yi"                // 21dp
    case jiBadge = "huangli_img_ji"                // 21dp

    /// 官方设计稿点尺寸。
    var size: CGFloat {
        switch self {
        case .calendarMore: return 14
        case .cardMore: return 11
        case .rowArrow: return 13
        case .chevronDown: return 15
        case .schedule: return 16
        case .lucky: return 26
        case .avatar: return 38
        case .vip: return 22
        case .play: return 24
        case .sunrise, .sunset: return 28
        case .moon: return 18
        case .baihuaBook: return 24
        case .compass: return 24
        case .clock: return 22
        case .yiBadge, .jiBadge: return 24
        case .today, .add, .search, .settings, .message, .share, .refresh: return 30
        case .woodFish: return 64
        default: return 48   // 工具宫格
        }
    }

    /// 官方语义（用于无障碍标签，避免只有图没有文字）。
    var label: String {
        switch self {
        case .calendarMore: return "选择年月"
        case .today: return "回到今天"
        case .add: return "新建"
        case .search: return "搜索"
        case .settings: return "设置"
        case .message: return "消息"
        case .share: return "分享"
        case .refresh: return "刷新"
        case .play: return "播放"
        default: return ""
        }
    }
}

/// 原样渲染一张 APK 图标（保持彩色/白色原貌，不做 template 染色）。
struct ApkIconView: View {
    let icon: ApkIcon
    let size: CGFloat
    var template: Bool = false
    var tint: Color?

    init(_ icon: ApkIcon, size: CGFloat? = nil, template: Bool = false, tint: Color? = nil) {
        self.icon = icon
        self.size = size ?? icon.size
        self.template = template
        self.tint = tint
    }

    var body: some View {
        Image(icon.rawValue)
            .renderingMode(template ? .template : .original)
            .resizable()
            .interpolation(.high)
            .aspectRatio(contentMode: .fit)
            .frame(width: size, height: size)
            .foregroundStyle(tint ?? .white)
            .accessibilityLabel(icon.label)
    }
}

/// 天气码 → APK 原始天气图标（`icon_weather_calendar_*`，20dp）。
enum WeatherAsset {
    static func icon(_ code: String, night: Bool = false) -> String {
        guard let c = Int(code) else { return "icon_weather_calendar_no" }
        let n = night || (150...154).contains(c)
        switch c {
        case 100, 150:
            return n ? "icon_weather_calendar_sunny_n" : "icon_weather_calendar_sunny"
        case 101, 102, 103, 151, 152, 153:
            return n ? "icon_weather_calendar_mostlycloudy_n" : "icon_weather_calendar_mostlycloudy"
        case 104, 154:
            return "icon_weather_calendar_cloudy"
        case 300, 301, 305, 309, 310:
            return n ? "icon_weather_calendar_chancerain_n" : "icon_weather_calendar_chancerain"
        case 302, 303, 304:
            return n ? "icon_weather_calendar_chancestorm_n" : "icon_weather_calendar_storm"
        case 306, 307, 308, 311, 312, 315, 316, 317, 318, 399:
            return "icon_weather_calendar_rain"
        case 313:
            return "icon_weather_calendar_icyrain"
        case 400, 401:
            return n ? "icon_weather_calendar_chancesnow_n" : "icon_weather_calendar_chancesnow"
        case 402...499:
            return "icon_weather_calendar_snow"
        case 503, 504, 507, 508:
            return "icon_weather_calendar_dust"
        case 500...515:
            return n ? "icon_weather_calendar_fog_n" : "icon_weather_calendar_fog"
        default:
            return "icon_weather_calendar_no"
        }
    }

    static func image(_ code: String, night: Bool = false) -> Image {
        Image(icon(code, night: night))
    }
}

/// 天气图标视图：默认按原始 20dp 渲染，大图用 size 显式放大。
struct WeatherIconView: View {
    let code: String
    var night: Bool = false
    var size: CGFloat?

    var body: some View {
        Image(WeatherAsset.icon(code, night: night))
            .resizable()
            .interpolation(.high)
            .aspectRatio(contentMode: .fit)
            .frame(width: size ?? 20, height: size ?? 20)
    }
}
