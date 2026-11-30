import Foundation

struct Directions: Hashable {
    let caiShen: String
    let xiShen: String
    let fuShen: String
    let yangGui: String
    let yinGui: String
}

struct ShichenRow: Identifiable, Hashable {
    let index: Int
    /// 时辰干支序号（0..59）；冲煞/神煞按它推导，与 Android `ShichenRow.ganzhiIndex` 一致。
    let ganzhiIndex: Int
    let ganzhi: String
    let yi: [String]
    let ji: [String]
    let lucky: Bool
    /// 时辰冲煞：`冲X(甲乙)煞Y`。
    let chongSha: String
    /// 神煞方位：`财神—X 喜神—Y 福神—Z 阳贵—W`。
    let zhuShen: String
    var id: Int { index }
    var range: String {
        let r = ShichenRow.hourRange
        return "\(r[index * 2])–\(r[index * 2 + 1])"
    }
    static let hourRange = [
        "23:00", "01:00", "01:00", "03:00", "03:00", "05:00", "05:00", "07:00",
        "07:00", "09:00", "09:00", "11:00", "11:00", "13:00", "13:00", "15:00",
        "15:00", "17:00", "17:00", "19:00", "19:00", "21:00", "21:00", "23:00",
    ]
}

struct AlmanacDetail {
    let day: DayInfo
    let yi: [String]
    let ji: [String]
    let jiShen: [String]
    let xiongShen: [String]
    let wuxing: String
    let zhiShen: String
    let jianChu: String
    let zhiWei: String
    let chongSha: String
    let xingXiu: String
    let xingXiuLucky: Bool
    let taiShen: String
    let pengZu: String
    let directions: Directions
    let huangDiYear: Int
    let shichen: [ShichenRow]

    var jianChuDay: String { jianChu + "日" }
    var chongShaShort: String { chongSha.replacingOccurrences(of: "\\([^)]*\\)", with: "", options: .regularExpression) }
}

/// 黄历公式引擎（与 Android 版 `AlmanacEngine` 逐条对齐）。
enum AlmanacEngine {
    static let jianChuNames = ["建", "除", "满", "平", "定", "执", "破", "危", "成", "收", "开", "闭"]
    static let zhiShenNames = ["青龙", "明堂", "天刑", "朱雀", "金匮", "天德", "白虎", "玉堂", "天牢", "玄武", "司命", "勾陈"]

    private static let nayin = [
        "海中", "炉中", "大林", "路旁", "剑锋", "山头", "涧下", "城头", "白蜡", "杨柳",
        "井泉", "屋上", "霹雳", "松柏", "长流", "沙石", "山下", "平地", "壁上", "金箔",
        "覆灯", "天河", "大驿", "钗钏", "桑拓", "大溪", "沙中", "天上", "石榴", "大海",
    ]
    private static let wuxingNames = ["土", "木", "金", "水", "火"]
    private static let wuxingGan = [1, 1, 2, 2, 3, 3, 4, 4, 5, 5]
    private static let wuxingZhi = [1, 1, 2, 2, 3, 3, 1, 1, 2, 2, 3, 3]

    private static let stars = [
        "东方角木蛟-吉", "东方亢金龙-凶", "东方氐土貉-凶", "东方房日兔-吉", "东方心月狐-凶",
        "东方尾火虎-吉", "东方箕水豹-吉", "北方斗木獬-吉", "北方牛金牛-凶", "北方女土蝠-凶",
        "北方虚日鼠-凶", "北方危月燕-凶", "北方室火猪-吉", "北方壁水貐-吉", "西方奎木狼-凶",
        "西方娄金狗-吉", "西方胃土雉-吉", "西方昴日鸡-凶", "西方毕月乌-吉", "西方觜火猴-凶",
        "西方参水猿-吉", "南方井木犴-吉", "南方鬼金羊-凶", "南方柳土獐-凶", "南方星日马-凶",
        "南方张月鹿-吉", "南方翼火蛇-凶", "南方轸水蚓-吉",
    ]
    private static let pengzuGan = [
        "甲不开仓财物耗散", "乙不栽植千株不长", "丙不修灶必见灾殃", "丁不剃头头必生疮",
        "戊不受田田主不祥", "己不破券二比并亡", "庚不经络织机虚张", "辛不合酱主人不尝",
        "壬不汲水更难提防", "癸不词讼理弱敌强",
    ]
    private static let pengzuZhi = [
        "子不问卜自惹祸殃", "丑不冠带主不还乡", "寅不祭祀神鬼不尝", "卯不穿井水泉不香",
        "辰不哭泣必主重丧", "巳不远行财物伏藏", "午不苫盖屋主更张", "未不服药毒气入肠",
        "申不安床鬼祟入房", "酉不会客醉坐颠狂", "戌不吃犬作怪上床", "亥不嫁娶不利新郎",
    ]
    private static let fangwei = ["东", "北", "西", "南"]
    private static let caiShen = ["东北", "西南", "正西", "正西", "正北", "正北", "正东", "正东", "正南", "正南"]
    private static let xiShen = ["东北", "西北", "西南", "正南", "东南", "东北", "西北", "西南", "正南", "东南"]
    private static let fuShen = ["正北", "西南", "西北", "东南", "东北", "正北", "西南", "西北", "东南", "东北"]
    private static let yangGui = ["西南", "西南", "正西", "西北", "东北", "正北", "东北", "东北", "正东", "东南"]
    private static let yinGui = ["东北", "正北", "西北", "正西", "西南", "西南", "西南", "正南", "东南", "正东"]
    private static let taiShenA = ["占门", "碓磨", "厨灶", "仓库", "房床"]
    private static let taiShenB = ["碓", "厕", "炉", "门", "栖", "床"]
    private static let shichenLuck: [[Int]] = [
        [1, 1, 0, 1, 0, 0, 1, 0, 1, 1, 0, 0],
        [0, 0, 1, 1, 0, 1, 0, 0, 1, 0, 1, 1],
        [1, 1, 0, 0, 1, 1, 0, 1, 0, 0, 1, 0],
        [1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 0, 0],
        [0, 0, 1, 0, 1, 1, 0, 0, 1, 1, 0, 1],
        [0, 1, 0, 0, 1, 0, 1, 1, 0, 0, 1, 1],
    ]

    static func jianChuIndex(_ monthIdx: Int, _ dayNum: Int) -> Int {
        (dayNum - (monthIdx %% 12)) %% 12
    }

    static func jianChu(_ monthIdx: Int, _ dayNum: Int) -> String { jianChuNames[jianChuIndex(monthIdx, dayNum)] }

    static func zhiWei(_ monthIdx: Int, _ dayNum: Int) -> String {
        let seq = ["开", "闭", "建", "除", "满", "平", "定", "执", "破", "危", "成", "收"]
        return seq[(dayNum - ((monthIdx - 2) %% 12)) %% 12] + "执位"
    }

    static func zhiShen(_ monthIdx: Int, _ dayNum: Int) -> String {
        let idx = (dayNum + 4) - (monthIdx %% 60) * 2
        return zhiShenNames[idx %% 12]
    }

    static func wuxing(_ dayNum: Int) -> String {
        let idx = (dayNum %% 60) / 2
        let w = (wuxingGan[dayNum %% 10] + wuxingZhi[dayNum %% 12]) %% 5
        return nayin[idx] + wuxingNames[w]
    }

    static func xingXiu(_ dayNum: Int) -> (name: String, lucky: Bool) {
        let star = stars[((dayNum - 6) %% 28)]
        let name = String(Array(star)[2..<5])
        return (name, star.hasSuffix("吉"))
    }

    static func chongSha(_ dayNum: Int) -> String {
        let zhiIdx = (dayNum + 6) %% 12
        return "冲" + LunarEngine.zodiac[zhiIdx] + "(" + LunarEngine.gan[(dayNum + 4) %% 10] + LunarEngine.zhi[zhiIdx] + ")煞" + fangwei[(dayNum + 3) %% 4]
    }

    static func pengZu(_ dayNum: Int) -> String {
        pengzuGan[dayNum %% 10] + " " + pengzuZhi[dayNum %% 12]
    }

    static func taiShen(_ dayNum: Int) -> String {
        let n = dayNum %% 60
        let where_: String
        switch n {
        case ..<2: where_ = "外东南"
        case ..<7: where_ = "外正南"
        case ..<14: where_ = "外西南"
        case ..<16: where_ = "外正南"
        case ..<18: where_ = "外正西"
        case ..<24: where_ = "外西北"
        case ..<29: where_ = "外正北"
        case ..<34: where_ = "房内北"
        case ..<40: where_ = "房内南"
        case ..<45: where_ = "房内东"
        case ..<51: where_ = "外东北"
        case ..<56: where_ = "外正东"
        default: where_ = "外东南"
        }
        let raw = taiShenA[dayNum %% 5] + taiShenB[dayNum %% 6]
        let fixed: String
        switch raw {
        case "占门门": fixed = "占大门"
        case "碓磨碓": fixed = "占碓磨"
        case "房床床": fixed = "占房床"
        case "占门栖": fixed = "门鸡栖"
        default: fixed = raw
        }
        return fixed + where_
    }

    static func directions(_ dayNum: Int) -> Directions {
        let g = dayNum %% 10
        return Directions(caiShen: caiShen[g], xiShen: xiShen[g], fuShen: fuShen[g], yangGui: yangGui[g], yinGui: yinGui[g])
    }

    static func shichenGanzhi(_ dayNum: Int, _ index: Int) -> String {
        let offset = (dayNum %% 10) % 5 * 12
        return LunarEngine.gan[(index + offset) %% 10] + LunarEngine.zhi[index %% 12]
    }

    /// 时辰干支序号（官方五鼠遁）：`(index + (dayNum % 10 % 5) * 12) % 60`。
    static func shichenGanzhiIndex(_ dayNum: Int, _ index: Int) -> Int {
        (index + (dayNum %% 10 % 5) * 12) %% 60
    }

    /// 时辰冲煞：`冲X(甲乙)煞Y`（官方 `calChongSha(gz)`）。
    static func shichenChongSha(_ gzIndex: Int) -> String {
        let zhi = (gzIndex + 6) %% 12
        return "冲" + LunarEngine.zodiac[zhi] + "(" + LunarEngine.gan[(gzIndex + 4) %% 10]
            + LunarEngine.zhi[zhi] + ")煞" + fangwei[(gzIndex + 3) %% 4]
    }

    /// 时辰神煞方位（官方 `d.o()` 取前 4 项，末尾带空格）。
    static func shichenZhuShen(_ gzIndex: Int) -> String {
        let gan = gzIndex %% 10
        return "财神—" + caiShen[gan] + " " + "喜神—" + xiShen[gan] + " "
            + "福神—" + fuShen[gan] + " " + "阳贵—" + yangGui[gan] + " "
    }

    static func shichenLucky(_ dayNum: Int, _ index: Int) -> Bool {
        shichenLuck[(dayNum %% 12) % 6][index] == 1
    }

    static func build(
        day: DayInfo,
        yiJi: (Int, Int) -> (yi: [String], ji: [String]),
        jiXiong: (Int, Int) -> (js: [String], xs: [String]),
        shichen: (Int, Int) -> (yi: [String], ji: [String])
    ) -> AlmanacDetail {
        let monthIdx = day.monthIdx
        let dayNum = day.dayNum
        let gz = dayNum %% 60

        let yj = yiJi((dayNum - ((monthIdx - 2) %% 12)) %% 12, gz)
        let jx = jiXiong((day.monthZhiIndex + 10) % 12, gz)
        let xiu = xingXiu(dayNum)

        let rows = (0..<12).map { i -> ShichenRow in
            let s = shichen(gz, i)
            let index = shichenGanzhiIndex(dayNum, i)
            return ShichenRow(
                index: i,
                ganzhiIndex: index,
                ganzhi: shichenGanzhi(dayNum, i),
                yi: s.yi,
                ji: s.ji,
                lucky: shichenLucky(dayNum, i),
                chongSha: shichenChongSha(index),
                zhuShen: shichenZhuShen(index)
            )
        }

        return AlmanacDetail(
            day: day,
            yi: yj.yi,
            ji: yj.ji,
            jiShen: jx.js,
            xiongShen: jx.xs,
            wuxing: wuxing(dayNum),
            zhiShen: zhiShen(monthIdx, dayNum),
            jianChu: jianChu(monthIdx, dayNum),
            zhiWei: zhiWei(monthIdx, dayNum),
            chongSha: chongSha(dayNum),
            xingXiu: xiu.name,
            xingXiuLucky: xiu.lucky,
            taiShen: taiShen(dayNum),
            pengZu: pengZu(dayNum),
            directions: directions(dayNum),
            huangDiYear: day.lunar.year + 2697,
            shichen: rows
        )
    }
}
