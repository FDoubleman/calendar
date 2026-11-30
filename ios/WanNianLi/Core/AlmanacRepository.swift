import Foundation

/// 黄历数据仓库：解析 `almanac.tsv`（与 Android 版同源），提供宜忌/神煞/时辰/词条查表。
final class AlmanacRepository {
    static let shared = AlmanacRepository()

    private var yiJi: [[(yi: [String], ji: [String])]] = []
    private var jiXiong: [[(js: [String], xs: [String])]] = []
    private var shichen: [[(yi: [String], ji: [String])]] = []
    private var baihua: [String: String] = [:]
    private var loaded = false
    /// 黄历详情是纯函数结果；摘要卡/黄历页/日页会反复读取同一天，缓存后点选日期不再重算 12 时辰。
    private var detailCache: [Int: AlmanacDetail] = [:]

    private init() {}

    func loadIfNeeded() {
        guard !loaded else { return }
        loaded = true
        guard let url = Self.resourceURL("almanac", "tsv"),
              let text = try? String(contentsOf: url, encoding: .utf8) else {
            assertionFailure("almanac.tsv 未打包进 App")
            return
        }
        yiJi = Array(repeating: Array(repeating: (yi: [], ji: []), count: 60), count: 12)
        jiXiong = Array(repeating: Array(repeating: (js: [], xs: []), count: 60), count: 12)
        shichen = Array(repeating: Array(repeating: (yi: [], ji: []), count: 12), count: 60)

        var section = ""
        for line in text.split(separator: "\n", omittingEmptySubsequences: true) {
            let s = String(line)
            if s == "V1" { continue }
            if ["YIJI", "JIXIONG", "SHICHEN", "BAIHUA"].contains(s) { section = s; continue }
            if s.hasPrefix("YIJI\t") { section = "YIJI"; continue }
            let cols = s.components(separatedBy: "\t")
            switch section {
            case "YIJI":
                guard cols.count >= 4, let jx = Int(cols[0]), let gz = Int(cols[1]),
                      jx >= 0, jx < 12, gz >= 0, gz < 60 else { continue }
                yiJi[jx][gz] = (words(cols[2]), words(cols[3]))
            case "JIXIONG":
                guard cols.count >= 4, let jx = Int(cols[0]), let gz = Int(cols[1]),
                      jx >= 0, jx < 12, gz >= 0, gz < 60 else { continue }
                jiXiong[jx][gz] = (words(cols[2]), words(cols[3]))
            case "SHICHEN":
                guard cols.count >= 4, let gz = Int(cols[0]), let sc = Int(cols[1]),
                      gz >= 0, gz < 60, sc >= 0, sc < 12 else { continue }
                shichen[gz][sc] = (words(cols[2]), words(cols[3]))
            case "BAIHUA":
                guard cols.count >= 2 else { continue }
                baihua[cols[0]] = cols[1]
            default: break
            }
        }
    }

    private func words(_ s: String) -> [String] {
        s.split(separator: " ").map(String.init).filter { !$0.isEmpty }
    }

    func detailOf(_ date: SolarDate) -> AlmanacDetail {
        loadIfNeeded()
        if let cached = detailCache[date.epochDay] { return cached }
        return cache(detailOf(LunarEngine.dayOf(date)))
    }

    func detailOf(_ day: DayInfo) -> AlmanacDetail {
        loadIfNeeded()
        if let cached = detailCache[day.date.epochDay] { return cached }
        let detail = AlmanacEngine.build(
            day: day,
            yiJi: { jx, gz in self.yiJi[jx][gz] },
            jiXiong: { jx, gz in self.jiXiong[jx][gz] },
            shichen: { gz, sc in self.shichen[gz][sc] }
        )
        return cache(detail)
    }

    private func cache(_ detail: AlmanacDetail) -> AlmanacDetail {
        // 简单容量上限：正常使用只会缓存最近查看的日期，避免 1900–2101 全量常驻。
        if detailCache.count >= 512 { detailCache.removeAll(keepingCapacity: true) }
        detailCache[detail.day.date.epochDay] = detail
        return detail
    }

    func explain(_ term: String) -> String? {
        loadIfNeeded()
        return baihua[term]
    }

    static func resourceURL(_ name: String, _ ext: String) -> URL? {
        Bundle.main.url(forResource: name, withExtension: ext)
    }
}
