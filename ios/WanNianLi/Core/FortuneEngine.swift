import Foundation

/// 「好运」页心情指数（对应官方 `DayFortuneView` / `FortuneDayBean`）。
///
/// 官方数据由服务端按日期下发（AI 生成）；本项目离线复刻：分数与文案全部由
/// 当日黄历特征确定性推导，与 Android 版 `FortuneEngine.kt` 逐条对齐，
/// 同一天两端结果完全一致（哈希用 FNV-1a，注意 Kotlin 字节符号扩展语义）。
/// 规则见 docs/03 §9、docs/11 R20。
struct FortuneDay: Equatable {
    let date: SolarDate
    /// 综合分数（45..98）
    let overall: Int
    let love: Int
    let wealth: Int
    let career: Int
    let study: Int
    let social: Int
    let title: String
    let content: String
    /// 幸运颜色（按当日纳音五行）
    let luckyColor: String
    /// 幸运数字 1..9
    let luckyNumber: Int
    /// 幸运财位（= 财神方位）
    let luckyDirection: String
    /// 桃花方位（咸池，按日支三合局推）
    let peachDirection: String

    /// 五维分数，官方展示顺序：爱情 财富 事业 学习 人际
    var dimensions: [(name: String, score: Int)] {
        [("爱情", love), ("财富", wealth), ("事业", career), ("学习", study), ("人际", social)]
    }

    static func == (lhs: FortuneDay, rhs: FortuneDay) -> Bool {
        lhs.date == rhs.date && lhs.overall == rhs.overall &&
            lhs.love == rhs.love && lhs.wealth == rhs.wealth &&
            lhs.career == rhs.career && lhs.study == rhs.study && lhs.social == rhs.social &&
            lhs.title == rhs.title && lhs.content == rhs.content &&
            lhs.luckyColor == rhs.luckyColor && lhs.luckyNumber == rhs.luckyNumber &&
            lhs.luckyDirection == rhs.luckyDirection && lhs.peachDirection == rhs.peachDirection
    }
}

enum FortuneEngine {

    /// 黄道六神（吉）
    private static let huangDao: Set<String> = ["青龙", "明堂", "金匮", "天德", "玉堂", "司命"]

    /// 建除十二神吉凶加减分（索引对齐 `AlmanacEngine.jianChuNames`）
    private static let jianChuScore = [-4, 6, 1, 0, 5, 3, -12, -8, 8, -3, 8, 2]

    /// 纳音五行 → 幸运色（五行配五色，取主色）
    private static let wuxingColor: [String: String] = [
        "金": "白色", "木": "绿色", "水": "黑色", "火": "红色", "土": "黄色",
    ]

    /// 咸池桃花：申子辰在酉、寅午戌在卯、巳酉丑在午、亥卯未在子
    private static let peachByDayZhi: [Int: String] = [
        0: "正西", 4: "正西", 8: "正西",
        2: "正东", 6: "正东", 10: "正东",
        5: "正南", 9: "正南", 1: "正南",
        11: "正北", 3: "正北", 7: "正北",
    ]

    static func of(_ detail: AlmanacDetail) -> FortuneDay {
        let day = detail.day

        // ---- 综合分：黄历特征加权 ----
        var score = 72
        score += huangDao.contains(detail.zhiShen) ? 10 : -8
        if let idx = AlmanacEngine.jianChuNames.firstIndex(of: detail.jianChu) {
            score += jianChuScore[idx]
        }
        score += detail.xingXiuLucky ? 5 : -5
        score += 2 * min(detail.jiShen.count, 4)
        score -= 2 * min(detail.xiongShen.count, 4)
        score += detail.yi.contains("诸事不宜") ? -15 : min(detail.yi.count, 6)
        score -= min(detail.ji.count, 3)
        let overall = min(max(score, 45), 98)

        // ---- 五维：主题加减 + 确定性微扰 ----
        let dateKey = String(format: "%04d-%02d-%02d", day.date.year, day.date.month, day.date.day)
        let love = dim(overall, dateKey, "love",
                       theme(detail, yiTerms: ["嫁娶", "订盟", "纳采", "会亲友"], jiTerms: ["嫁娶", "订盟"]))
        let wealth = dim(overall, dateKey, "wealth",
                         theme(detail, yiTerms: ["开市", "立券", "纳财", "交易", "挂匾", "纳畜"], jiTerms: ["开市", "立券"]))
        var careerAdj = theme(detail, yiTerms: ["赴任", "出行", "修造", "动土", "开市", "上梁", "竖柱"],
                              jiTerms: ["赴任", "开市"])
        switch detail.jianChu {
        case "成", "开": careerAdj += 3
        case "破": careerAdj -= 6
        case "危": careerAdj -= 3
        default: break
        }
        let career = dim(overall, dateKey, "career", careerAdj)
        var studyAdj = theme(detail, yiTerms: ["祈福", "祭祀", "开光", "求嗣", "入学"], jiTerms: ["祈福"])
        if detail.jianChu == "建" { studyAdj += 2 }
        let study = dim(overall, dateKey, "study", studyAdj)
        let social = dim(overall, dateKey, "social",
                         theme(detail, yiTerms: ["会亲友", "订盟", "纳采", "宴亲友", "出行"], jiTerms: ["会亲友", "订盟"]))

        // ---- 标题与文案（取第一个最高维，语义同 Kotlin maxByOrNull）----
        let dims = [("爱情", love), ("财富", wealth), ("事业", career), ("学习", study), ("人际", social)]
        var top = dims[0]
        for d in dims.dropFirst() where d.1 > top.1 { top = d }
        let title = titleOf(overall, topDim: top.0)
        let content = contentOf(detail, overall: overall)

        // ---- 幸运项 ----
        let element = String(detail.wuxing.last!)
        let luckyColor = wuxingColor[element] ?? "金色"
        let luckyNumber = (day.dayGanzhiIndex + day.lunar.day) %% 9 + 1
        let peach = peachByDayZhi[day.dayZhiIndex] ?? "正东"

        return FortuneDay(
            date: day.date,
            overall: overall,
            love: love, wealth: wealth, career: career, study: study, social: social,
            title: title,
            content: content,
            luckyColor: luckyColor,
            luckyNumber: luckyNumber,
            luckyDirection: detail.directions.caiShen,
            peachDirection: peach
        )
    }

    /// 主题加减分：宜中含主题词 +5，忌中含 -5（宜优先）
    private static func theme(_ detail: AlmanacDetail, yiTerms: [String], jiTerms: [String]) -> Int {
        if detail.yi.contains(where: { yiTerms.contains($0) }) { return 5 }
        if detail.ji.contains(where: { jiTerms.contains($0) }) { return -5 }
        return 0
    }

    /// 维度分 = 综合分 + 主题分 + FNV 哈希微扰(-3..+3)，夹在 40..99
    private static func dim(_ overall: Int, _ dateKey: String, _ name: String, _ themeAdj: Int) -> Int {
        let jitter = (Int(fnv1a("\(dateKey)#\(name)")) %% 7) - 3
        return min(max(overall + themeAdj + jitter, 40), 99)
    }

    /// FNV-1a 32 位哈希；与 Kotlin 版逐位一致（字节按有符号扩展后异或）。
    static func fnv1a(_ s: String) -> Int32 {
        var h = Int32(bitPattern: 0x811C9DC5)
        for b in Array(s.utf8) {
            let signed = Int32(Int8(bitPattern: b)) // Kotlin Byte.toInt() 语义
            h = (h ^ signed) &* 16777619
        }
        return h
    }

    private static func titleOf(_ overall: Int, topDim: String) -> String {
        switch overall {
        case 92...: return "万事如意的一天"
        case 85...:
            switch topDim {
            case "爱情": return "桃花朵朵的一天"
            case "财富": return "财富感爆棚的一天"
            case "事业": return "事业上扬的一天"
            case "学习": return "文思泉涌的一天"
            case "人际": return "贵人相助的一天"
            default: return "元气满满的一天"
            }
        case 75...: return "平稳顺遂的一天"
        case 65...: return "安守本分的一天"
        case 55...: return "宜静不宜动的一天"
        default: return "蛰伏蓄力的一天"
        }
    }

    private static func contentOf(_ detail: AlmanacDetail, overall: Int) -> String {
        let yiShow = Array(detail.yi.filter { $0 != "诸事不宜" }.prefix(3))
        let jiShow = Array(detail.ji.prefix(2))
        let head = "今天是\(detail.jianChu)日，\(detail.zhiShen)值事，\(detail.wuxing)命。"
        var mid = ""
        if !yiShow.isEmpty { mid += "宜" + yiShow.joined(separator: "、") + "；" }
        if !jiShow.isEmpty { mid += "忌" + jiShow.joined(separator: "、") + "。" }
        if mid.isEmpty { mid = "诸事宜静守。" }
        let tail: String
        switch overall {
        case 85...: tail = "整体气场走高，不妨大胆行动。"
        case 75...: tail = "节奏舒适，适合按部就班地推进。"
        case 65...: tail = "心态放平，顺势而为即可。"
        case 55...: tail = "少言慎行，养精蓄锐为上。"
        default: tail = "诸事宜藏，好好休整。"
        }
        return head + mid + tail
    }
}
