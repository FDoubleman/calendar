import SwiftUI

/// 主题模式（对应 Android 版 `data/SettingsStore.kt` 的 `ThemeMode`）。
enum ThemeMode: String, CaseIterable, Identifiable {
    case system
    case light
    case dark

    var id: String { rawValue }

    var label: String {
        switch self {
        case .system: return "跟随系统"
        case .light: return "浅色"
        case .dark: return "深色"
        }
    }

    /// 传给根视图 `preferredColorScheme`；`nil` 表示跟随系统。
    var colorScheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

/// 本地设置：主题、日程提醒总开关。
///
/// 与 Android 的 `SharedPreferences("wnl_settings")` 等价，落在 `UserDefaults`。
/// 用 `@Published` 暴露，SwiftUI 各页面直接观察；写入即持久化。
@MainActor
final class SettingsStore: ObservableObject {
    static let shared = SettingsStore()

    @Published private(set) var theme: ThemeMode
    @Published private(set) var remindEnabled: Bool

    private let defaults = UserDefaults.standard
    private let keyTheme = "wnl.settings.theme"
    private let keyRemind = "wnl.settings.remind"

    private init() {
        var saved = defaults.string(forKey: keyTheme).flatMap(ThemeMode.init(rawValue:))
        // 调试/截图：`-theme light|dark|system` 可临时覆盖并写回，便于 UI 测试固定外观。
        let args = ProcessInfo.processInfo.arguments
        if let idx = args.firstIndex(of: "-theme"), idx + 1 < args.count,
           let override = ThemeMode(rawValue: args[idx + 1]) {
            // 只影响本次进程，不回写用户设置。
            saved = override
        }
        theme = saved ?? .system
        remindEnabled = defaults.object(forKey: keyRemind) as? Bool ?? true
    }

    func setTheme(_ mode: ThemeMode) {
        guard mode != theme else { return }
        theme = mode
        defaults.set(mode.rawValue, forKey: keyTheme)
    }

    func setRemindEnabled(_ enabled: Bool) {
        guard enabled != remindEnabled else { return }
        remindEnabled = enabled
        defaults.set(enabled, forKey: keyRemind)
    }

    /// 设置页展示的版本号（对应 Android `BuildConfig.VERSION_NAME`）。
    static var appVersion: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0.0"
    }

    // MARK: - 设置页文案（与 Android 版逐字一致）

    static let faqText = """
    1. 如何添加日程？在日历页点日期后选择「日程查询」。
    2. 提醒不响？请在系统设置中允许通知权限。
    3. 天气数据来源？和风天气 QWeather。
    4. 黄历数据范围？1900–2101 年。
    """

    static let privacyText = "本应用仅在本地保存日程、账号与设置数据；天气查询会向和风天气发送城市坐标，不包含个人身份信息。"

    static let thirdPartyText = """
    天气：和风天气 QWeather（城市、经纬度）。
    系统组件：iOS、SwiftUI、Foundation。
    """
}
