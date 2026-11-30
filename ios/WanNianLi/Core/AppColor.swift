import SwiftUI
import UIKit

/// 设计 token（与 Android 版 `AppColor` 同值），支持深色模式：
/// 每个色值都是动态色，跟随系统外观自动切换，无需在每个页面写两套。
enum AppColor {
    /// 官方默认主题红：`i0.B` / `color_d03d3d = #D03D3D`（sources/…/common/i0.java:87、colors.xml:910）。
    static let primary = Color.dynamic(light: 0xD03D3D, dark: 0xB5433C)
    static let primaryDark = Color.dynamic(light: 0xA83C37, dark: 0x8E332E)
    static let accent = Color.dynamic(light: 0xD03D3D, dark: 0xE4554B)
    static let accentSoft = Color.dynamic(light: 0xD64E2F, dark: 0xE3705A)

    static let festivalGreen = Color.dynamic(light: 0x24A44F, dark: 0x4FC46F)
    static let solarTermRed = Color.dynamic(light: 0xEB3C3C, dark: 0xFF6B6B)
    static let weekendRed = Color.dynamic(light: 0xD03F3F, dark: 0xE9695F)

    static let textPrimary = Color.dynamic(light: 0x222222, dark: 0xE9E9E9)

    /// 月历格公历号：官方 `color_gongli = #000000`（`MyMonthView.java:170`）。
    static let monthDay = Color.dynamic(light: 0x000000, dark: 0xE9E9E9)
    static let textSecondary = Color.dynamic(light: 0x8A8A8A, dark: 0xA0A0A0)
    static let textTertiary = Color.dynamic(light: 0xB5B5B5, dark: 0x6E6E6E)
    /// 非本月：官方 `argb(38,0,0,0)`（#000 15%）叠白 ≈ #D9D9D9。
    static let outOfMonth = Color.dynamic(light: 0xD9D9D9, dark: 0x4A4A4A)
    /// 月历格农历小字：官方 `color_nongli = #000000`。
    static let lunarDay = Color.dynamic(light: 0x000000, dark: 0xA0A0A0)
    /// 星期行：官方 `WeekTitleView` 用 `gray5 = #333333`（11dp）。
    static let weekTitle = Color.dynamic(light: 0x333333, dark: 0xB0B0B0)

    static let pageBg = Color.dynamic(light: 0xF6F6F6, dark: 0x121212)
    static let cardBg = Color.dynamic(light: 0xFFFFFF, dark: 0x1E1E1E)
    static let warmCardBg = Color.dynamic(light: 0xFDF6EE, dark: 0x2A2019)
    static let warmCardBorder = Color.dynamic(light: 0xF2E3D2, dark: 0x3A2E24)
    static let divider = Color.dynamic(light: 0xEDEDED, dark: 0x2C2C2C)

    /// 底部 Tab 栏顶部细线：官方 `layout_main_tab.xml` 的 `tab_line_view`（高 1px、色 `#E6E6E6`）。
    static let tabBarLine = Color.dynamic(light: 0xE6E6E6, dark: 0x2C2C2C)

    static let yiGreen = Color.dynamic(light: 0x3E9B56, dark: 0x5FD07E)
    static let jiRed = Color.dynamic(light: 0xC94A3F, dark: 0xE9695F)
    static let yiBg = Color.dynamic(light: 0xEAF6EC, dark: 0x1B2B1F)
    static let jiBg = Color.dynamic(light: 0xFBEDEB, dark: 0x2E1C1A)

    // MARK: - 择吉（宜 / 忌）与择吉结果

    /// 择吉页原版米色底 `color_F7F5EF`；深色下换成同色系的暖黑，避免整页刺眼。
    static let auspiciousBg = Color.dynamic(light: 0xF7F5EF, dark: 0x15120E)
    /// 原版金色标题 `#9B6A31`；深色下提亮到仍可辨识的暖金。
    static let auspiciousGold = Color.dynamic(light: 0x9B6A31, dark: 0xD2A768)
    /// 深色下格子代替米色位图：暖黑填充 + 金色描边。
    static let auspiciousCellBg = Color.dynamic(light: 0xF7F0E4, dark: 0x2A2118)
    /// 择吉结果页强调色 `#F5521F`（深色下略提亮保证对比度）。
    static let chooseAccent = Color.dynamic(light: 0xF5521F, dark: 0xFF7448)
    /// 择吉结果页浅灰底 `#F7F7F7`。
    static let choosePageBg = Color.dynamic(light: 0xF7F7F7, dark: 0x121212)
    /// 黄历「收起更多」条：官方 `#FCD7A7` 80%。
    static let expandBarBg = Color.dynamic(light: 0xFCD7A7, dark: 0x3A2A18)
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255.0,
            green: Double((hex >> 8) & 0xFF) / 255.0,
            blue: Double(hex & 0xFF) / 255.0,
            opacity: alpha
        )
    }

    /// 随系统浅色/深色切换的动态颜色。
    static func dynamic(light: UInt32, dark: UInt32) -> Color {
        Color(UIColor { trait in
            trait.userInterfaceStyle == .dark ? UIColor(hexValue: dark) : UIColor(hexValue: light)
        })
    }
}

extension UIColor {
    convenience init(hexValue: UInt32) {
        self.init(
            red: CGFloat((hexValue >> 16) & 0xFF) / 255.0,
            green: CGFloat((hexValue >> 8) & 0xFF) / 255.0,
            blue: CGFloat(hexValue & 0xFF) / 255.0,
            alpha: 1.0
        )
    }
}
