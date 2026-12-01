import SwiftUI
import CoreText

/// 官方 `iconfont.ttf` 的农历/时辰书法字形（对应 Android `ui/ChineseCalligraphy.kt`）。
///
/// 官方把「十月二十」「未时」映射到字体私有区 U+E684–U+E812，普通中文并不在这个字体里。
/// 工程通过 `project.rb` 把 `Data/iconfont.ttf` 拷进 bundle，启动时用 CoreText 注册。
enum Calligraphy {
    static let family: String = {
        if let url = Bundle.main.url(forResource: "iconfont", withExtension: "ttf") {
            CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
        }
        return "iconfont"
    }()

    /// 三小卡「时辰」用的毛笔行书字形。
    ///
    /// 原版该处是服务端下发的手写书法图片（APK `HomePunchBarBean.shichen[].icon`），
    /// `iconfont.ttf` 只有楷书字形，无法还原。这里改用 OFL 授权的「马善政毛笔楷书」
    /// 子集（仅 12 时辰 + 「时」共 13 字），字形更接近原版手写观感。
    static let brushFamily: String = {
        if let url = Bundle.main.url(forResource: "shichen_brush", withExtension: "ttf") {
            CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
        }
        return "Ma Shan Zheng"
    }()

    static func font(_ size: CGFloat) -> Font { .custom(family, size: size) }

    /// 时辰书法字体（毛笔行书）。
    static func brushFont(_ size: CGFloat) -> Font { .custom(brushFamily, size: size) }

    private static let glyphs: [Character: Character] = [
        "正": "\u{E687}", "一": "\u{E694}", "二": "\u{E69F}", "三": "\u{E69A}",
        "四": "\u{E68D}", "五": "\u{E690}", "六": "\u{E695}", "七": "\u{E698}",
        "八": "\u{E6AD}", "九": "\u{E6A4}", "十": "\u{E68B}", "月": "\u{E685}",
        "冬": "\u{E6B2}", "腊": "\u{E6A7}", "闰": "\u{E699}", "初": "\u{E6B0}",
        "廿": "\u{E6AC}", "年": "\u{E812}",
        "子": "\u{E6B3}", "丑": "\u{E6B4}", "寅": "\u{E6B5}", "卯": "\u{E6B6}",
        "辰": "\u{E6B7}", "巳": "\u{E6B8}", "午": "\u{E6B9}", "未": "\u{E6BA}",
        "申": "\u{E6BB}", "酉": "\u{E6BC}", "戌": "\u{E6A9}", "亥": "\u{E6AB}",
        "时": "\u{E69E}",
    ]

    static func text(_ input: String) -> String {
        String(input.map { glyphs[$0] ?? $0 })
    }
}
