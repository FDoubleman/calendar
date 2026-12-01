import Foundation

/// 「节日节气」模块（官方 `CalendarFestiveHomeCard`）的展示模型。
///
/// 官方数据来自服务端 `/zhwnl/cal_module/datas` 的 `festival` 卡片：
/// 服务端把「节气 + 重点节日」合并成一条按日期升序的列表，取今天起最近 3 条下发：
/// `items[0]` = 最近的一条（头图，可能是节气**也可能是节日**），
/// `items[1..2]` = 其后的两条（近期节日行），每条的 `distance_days` 相对**今天**计算。
///
/// 依据（反编译）：
/// * `module/calendar/model/b.java` 请求参数 `star_sign_day = 今天`
///   （`new SimpleDateFormat(...).format(new Date())`），与用户选中的日期无关；
/// * `CalendarFestiveHomeCard.bindCardData()` 只按数组顺序取 items[0]/[1]/[2]，
///   不区分节气/节日 —— 所以头图条目会随日期推移在节气与节日之间切换；
/// * `bindDistance()`：0=今天、1=明天、N=N天后、负数=N天前。
///
/// 服务端那份「重点节日」白名单不可见，这里按「24 节气 + 重大节日/纪念日」近似；
/// 2026-11-28 与 2026-12-01 两份官方截图都只出现 大雪(12/7)、公祭日(12/13)、
/// 澳门回归(12/20)，本规则逐条命中（艾滋病日、人权日、交通安全日等不入卡片）。
struct FestivalHomeItem: Hashable {
    enum Kind: Hashable { case solarTerm, festival }

    let name: String
    let date: SolarDate
    /// `12月7日·农历十月廿九`
    let dateDesc: String
    /// 距今天数（正数=未来，0=今天，1=明天，负数=已过）。
    let distanceDays: Int
    /// 头图文案（节气 slogan；节日用公众节日的一句寄语）。
    let title: String
    let kind: Kind
    /// 书法字资源名（APK/参考图提取，缺失时用衬线字体回退）。
    let nameImage: String?
    /// 头图背景资源名（缺失时按季节渐变回退）。
    let heroImage: String?
    /// 节日缩略图资源名（缺失时用节名首字占位）。
    let coverImage: String?
    /// 头图强调色（官方 `color` 字段，默认 #3E71B3）。
    let accentColor: UInt32
    /// 休/班标签（官方 `holiday_days_desc`）。
    let holidayTag: String?

    var isToday: Bool { distanceDays == 0 }
    var isTomorrow: Bool { distanceDays == 1 }

    /// 倒计时徽标文案：今天/明天/N天后/N天前（官方 `bindDistance`）。
    var countdownText: String {
        if distanceDays == 0 { return "今天" }
        if distanceDays == 1 { return "明天" }
        return "\(abs(distanceDays))"
    }

    var countdownUnit: String {
        if distanceDays == 0 || distanceDays == 1 { return "" }
        return distanceDays < 0 ? "天前" : "天后"
    }
}

struct FestivalHomeModel: Hashable {
    /// 头图：今天起最近的一条（节气或节日）。
    let hero: FestivalHomeItem
    /// 其后两条（不足时可为 0~2 个）。
    let upcoming: [FestivalHomeItem]
}

enum FestivalHomeRepository {
    /// 24 节气头图文案（官方由服务端下发；`大雪` 取自官方 iOS 截图实测，
    /// 其余按节气意象补齐，保证任意日期都有文案）。
    static let slogans: [String: String] = [
        "立春": "东风解冻，蛰虫始振",
        "雨水": "好雨知时节，当春乃发生",
        "惊蛰": "春雷乍动，万物生机",
        "春分": "昼夜均分，春色正中",
        "清明": "清明风至，万物皆显",
        "谷雨": "雨生百谷，万物生长",
        "立夏": "万物繁茂，夏日初长",
        "小满": "小得盈满，麦穗初齐",
        "芒种": "时雨及芒种，四野皆插秧",
        "夏至": "昼晷已云极，宵漏自此长",
        "小暑": "倏忽温风至，因循小暑来",
        "大暑": "赤日几时过，清风无处寻",
        "立秋": "云天收夏色，木叶动秋声",
        "处暑": "离离暑云散，袅袅凉风起",
        "白露": "露从今夜白，月是故乡明",
        "秋分": "暑退秋澄气转凉",
        "寒露": "寒露惊秋晚，朝看菊渐黄",
        "霜降": "霜降水返壑，风落木归山",
        "立冬": "小春此去无多日，何处梅花一绽香",
        "小雪": "莫怪虹无影，如今小雪时",
        "大雪": "人间大雪至，岁寒情更暖",
        "冬至": "天时人事日相催，冬至阳生春又来",
        "小寒": "小寒连大吕，欢鹊垒新巢",
        "大寒": "旧雪未及消，新雪又拥户",
    ]

    /// 官方卡片只收录「重点节日」（服务端精选，带编辑配图）。这里按
    /// 「法定/传统节日 + 重大纪念日」近似，排除国际日等小节日。
    static let curatedFestivals: Set<String> = [
        // 法定节假日（含调休节日）
        "元旦", "春节", "清明节", "劳动节", "端午节", "中秋节", "国庆节",
        // 传统节日
        "元宵节", "七夕", "重阳节", "腊八节", "北方小年", "南方小年", "除夕",
        // 公众节日
        "情人节", "妇女节", "植树节", "儿童节", "教师节", "母亲节", "父亲节",
        "感恩节", "平安夜", "圣诞节", "万圣夜", "光棍节",
        // 重大纪念日
        "南京大屠杀死难者国家公祭日", "澳门回归纪念日", "香港回归纪念日",
        "辛亥革命纪念日", "抗日战争胜利纪念日", "九一八纪念日", "七七事变",
        "中国烈士纪念日", "长津湖战役胜利纪念日", "中国航海日", "建军节", "建党节",
    ]

    /// 已有书法字素材的节气（其余用衬线字体回退）。
    private static let nameArtAssets: [String: String] = [
        "大雪": "jieqi_name_daxue",
    ]

    /// 已有头图素材的节气。
    private static let heroAssets: [String: String] = [
        "大雪": "jieqi_hero_daxue",
    ]

    /// 已有缩略图的节日（官方为服务端配图，离线版只备份参考图里出现的两个）。
    private static let coverAssets: [String: String] = [
        "南京大屠杀死难者国家公祭日": "festival_cover_gongjiri",
        "澳门回归纪念日": "festival_cover_aomen",
    ]

    /// 官方默认强调色 `color_3E71B3`。
    private static let defaultAccent: UInt32 = 0x3E71B3

    static func build(today: SolarDate = .today) -> FestivalHomeModel? {
        let candidates = upcomingCandidates(from: today, limit: 3)
        guard let first = candidates.first else { return nil }
        let hero = item(for: first, today: today)
        let upcoming = candidates.dropFirst().map { item(for: $0, today: today) }
        return FestivalHomeModel(hero: hero, upcoming: upcoming)
    }

    private static func item(for candidate: Candidate, today: SolarDate) -> FestivalHomeItem {
        let info = LunarEngine.dayOf(candidate.date)
        let dateDesc = "\(candidate.date.month)月\(candidate.date.day)日·农历\(info.lunar.monthName)\(info.lunar.dayName)"
        let holiday = FestivalRepository.shared.holidayStatusOf(candidate.date).map { $0 == .rest ? "休" : "班" }
        let title: String
        switch candidate.kind {
        case .solarTerm:
            title = slogans[candidate.name] ?? "二十四节气"
        case .festival:
            title = festivalTagline(candidate.name)
        }
        return FestivalHomeItem(
            name: candidate.name,
            date: candidate.date,
            dateDesc: dateDesc,
            distanceDays: candidate.date.epochDay - today.epochDay,
            title: title,
            kind: candidate.kind,
            nameImage: candidate.kind == .solarTerm ? nameArtAssets[candidate.name] : nil,
            heroImage: candidate.kind == .solarTerm ? heroAssets[candidate.name] : nil,
            coverImage: coverAssets[candidate.name],
            accentColor: defaultAccent,
            holidayTag: holiday
        )
    }

    // MARK: - 候选列表

    struct Candidate: Hashable {
        let name: String
        let date: SolarDate
        let kind: FestivalHomeItem.Kind
    }

    /// 「今天起最近的 limit 条」= 24 节气 + 重点节日，按日期升序合并。
    static func upcomingCandidates(from today: SolarDate, limit: Int) -> [Candidate] {
        var list: [Candidate] = []

        // 节气（前后两年足够覆盖跨年）
        for year in (today.year - 1)...(today.year + 1) {
            for (index, name) in LunarEngine.solarTerms.enumerated() {
                let day = LunarEngine.solarTermDay(year, index)
                guard (1...31).contains(day), day <= SolarDate.daysInMonth(year, index / 2 + 1) else { continue }
                list.append(Candidate(name: name, date: SolarDate(year, index / 2 + 1, day), kind: .solarTerm))
            }
        }

        // 重点节日
        for year in (today.year - 1)...(today.year + 1) {
            for entry in FestivalRepository.shared.festivalsOfYear(year)
            where curatedFestivals.contains(entry.festival.name) {
                list.append(Candidate(name: entry.festival.name, date: entry.date, kind: .festival))
            }
        }

        var seen = Set<String>()
        return list
            .filter { $0.date.epochDay >= today.epochDay }
            .sorted { $0.date.epochDay == $1.date.epochDay ? $0.name < $1.name : $0.date.epochDay < $1.date.epochDay }
            .filter { seen.insert("\($0.name)@\($0.date.epochDay)").inserted }
            .prefix(limit)
            .map { $0 }
    }

    /// 节日头图文案：公众节日自带的一句寄语（官方 `title` 字段同源）。
    private static func festivalTagline(_ name: String) -> String {
        loadTaglinesIfNeeded()
        return festivalTaglines[name] ?? ""
    }

    private static var festivalTaglines: [String: String] = [:]
    private static var taglinesLoaded = false
    private static func loadTaglinesIfNeeded() {
        guard !taglinesLoaded else { return }
        taglinesLoaded = true
        // 公众节日表第 6 列就是官方「一句寄语」（含公祭日 / 澳门回归等）。
        guard let url = AlmanacRepository.resourceURL("public_festivals", "tsv"),
              let text = try? String(contentsOf: url, encoding: .utf8) else { return }
        for line in text.split(separator: "\n", omittingEmptySubsequences: true) {
            let c = line.components(separatedBy: "\t")
            guard c.count >= 6, !c[5].isEmpty else { continue }
            festivalTaglines[c[4]] = c[5]
        }
    }
}
