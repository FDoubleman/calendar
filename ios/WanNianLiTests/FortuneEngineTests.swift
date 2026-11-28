import XCTest
@testable import WanNianLi

/// 好运页「心情指数」回归测试 —— 断言值与 Android `FortuneEngineTest` 完全一致，
/// 保证同一天两端算出同样的分数（FNV-1a 哈希跨语言锚点）。
final class FortuneEngineTests: XCTestCase {

    private func fortune(_ y: Int, _ m: Int, _ d: Int) -> FortuneDay {
        FortuneEngine.of(AlmanacRepository.shared.detailOf(SolarDate(y, m, d)))
    }

    func testFnv1aVectors() {
        // FNV-1a 32 位标准测试向量（跨端一致性锚点）
        XCTAssertEqual(FortuneEngine.fnv1a(""), Int32(bitPattern: 0x811C9DC5))
        XCTAssertEqual(FortuneEngine.fnv1a("a"), Int32(bitPattern: 0xE40C292C))
        XCTAssertEqual(FortuneEngine.fnv1a("foobar"), Int32(bitPattern: 0xBF9CF968))
        // 引擎实际使用的键（纯 ASCII，Python 独立重算锚定）
        XCTAssertEqual(FortuneEngine.fnv1a("2026-11-28#love"), Int32(bitPattern: 0x606B091A))
        XCTAssertEqual(FortuneEngine.fnv1a("2026-11-28#wealth"), Int32(bitPattern: 0xFFC4CBE7))
        XCTAssertEqual(FortuneEngine.fnv1a("2026-11-28#career"), Int32(bitPattern: 0x34E8E1F8))
        XCTAssertEqual(FortuneEngine.fnv1a("2026-11-28#study"), Int32(bitPattern: 0x2439E57F))
        XCTAssertEqual(FortuneEngine.fnv1a("2026-11-28#social"), Int32(bitPattern: 0x70CBE599))
    }

    func testDeterministic() {
        XCTAssertEqual(fortune(2026, 11, 28), fortune(2026, 11, 28))
    }

    func testScoreRanges() {
        var d = SolarDate(2026, 1, 1)
        for _ in 0..<60 {
            let f = FortuneEngine.of(AlmanacRepository.shared.detailOf(d))
            XCTAssertTrue((45...98).contains(f.overall), "overall=\(f.overall) @ \(d)")
            XCTAssertTrue((40...99).contains(f.love) && (40...99).contains(f.wealth)
                          && (40...99).contains(f.career) && (40...99).contains(f.study)
                          && (40...99).contains(f.social), "dims @ \(d)")
            XCTAssertTrue((1...9).contains(f.luckyNumber))
            XCTAssertFalse(f.title.isEmpty)
            XCTAssertFalse(f.content.isEmpty)
            XCTAssertEqual(f.dimensions.count, 5)
            d = d.plusDays(7)
        }
    }

    func test20261128() {
        // 真机官方黄历（2026-11-28）：青龙值事、危日、胃土雉(吉)、天河水、
        // 吉神3(普护 青龙 鸣吠)、凶神4(天吏 致死 四废 五虚)、宜11 忌4。
        let f = fortune(2026, 11, 28)
        // 72 +10(青龙黄道) -8(危日) +5(星宿吉) +6(吉神3×2) -8(凶神4×2) +6(min(11,6)) -3(min(4,3)) = 80
        XCTAssertEqual(f.overall, 80)
        XCTAssertEqual(f.title, "平稳顺遂的一天")
        XCTAssertEqual(f.luckyColor, "黑色")      // 天河水 → 水 → 黑
        XCTAssertEqual(f.luckyNumber, 9)          // (42 + 20) % 9 + 1
        XCTAssertEqual(f.luckyDirection, "正西")  // 丙日财神正西（与官方一致）
        XCTAssertEqual(f.peachDirection, "正东")  // 午日咸池在卯 → 正东
        XCTAssertTrue(f.content.contains("危日"))
        XCTAssertTrue(f.content.contains("青龙"))
        XCTAssertTrue(f.content.contains("天河水"))
        // 五维与 Android 端逐值一致（跨端同分锚点）
        XCTAssertEqual(f.dimensions.map { $0.name }, ["爱情", "财富", "事业", "学习", "人际"])
        XCTAssertEqual(f.love, 73)
        XCTAssertEqual(f.wealth, 83)
        XCTAssertEqual(f.career, 79)
        XCTAssertEqual(f.study, 85)
        XCTAssertEqual(f.social, 82)
    }

    func testPoDayLowerScore() {
        // 2026-11-27 为破日：综合分应低于 72 基线
        let po = fortune(2026, 11, 27)
        XCTAssertLessThan(po.overall, 72)
    }
}
