import XCTest
@testable import WanNianLi

/// 「节日节气」模块数据层（`FestivalHomeRepository`）单测。
///
/// 基准：官方 iOS 版 2026-12-01 截图 —— 头图「大雪」（12/7，6天后），
/// 近期两条为「南京大屠杀死难者国家公祭日」（12/13，12天后）与
/// 「澳门回归纪念日」（12/20，19天后）。
final class FestivalHomeCardTests: XCTestCase {
    private func day(_ y: Int, _ m: Int, _ d: Int) -> SolarDate { SolarDate(y, m, d) }

    func testDecemberFirstMatchesOfficialScreenshot() throws {
        let model = try XCTUnwrap(FestivalHomeRepository.build(today: day(2026, 12, 1)))
        XCTAssertEqual(model.hero.name, "大雪")
        XCTAssertEqual(model.hero.date, day(2026, 12, 7))
        XCTAssertEqual(model.hero.distanceDays, 6)
        XCTAssertEqual(model.hero.dateDesc, "12月7日·农历十月廿九")
        XCTAssertEqual(model.hero.title, "人间大雪至，岁寒情更暖")
        XCTAssertEqual(model.hero.kind, .solarTerm)
        XCTAssertEqual(model.hero.nameImage, "jieqi_name_daxue")
        XCTAssertEqual(model.hero.heroImage, "jieqi_hero_daxue")

        XCTAssertEqual(model.upcoming.map(\.name), ["南京大屠杀死难者国家公祭日", "澳门回归纪念日"])
        XCTAssertEqual(model.upcoming.map(\.distanceDays), [12, 19])
        XCTAssertEqual(model.upcoming.first?.dateDesc, "12月13日·农历冬月初五")
        XCTAssertEqual(model.upcoming.last?.dateDesc, "12月20日·农历冬月十二")
        XCTAssertEqual(model.upcoming.first?.coverImage, "festival_cover_gongjiri")
        XCTAssertEqual(model.upcoming.last?.coverImage, "festival_cover_aomen")
    }

    /// 官方卡片只收录「重点节日/纪念日」：12/1 艾滋病日、12/2 交通安全日、
    /// 12/10 人权日都不进卡片（官方 11-28 / 12-01 截图同一结果）。
    func testMinorPublicDaysAreNotInCardList() throws {
        let model = try XCTUnwrap(FestivalHomeRepository.build(today: day(2026, 12, 1)))
        XCTAssertFalse(model.upcoming.contains { $0.name.contains("人权日") })
        XCTAssertFalse(model.upcoming.contains { $0.name.contains("交通安全") })
        let jan = try XCTUnwrap(FestivalHomeRepository.build(today: day(2027, 1, 20)))
        XCTAssertEqual(jan.hero.name, "大寒")
        XCTAssertEqual(jan.upcoming.first?.name, "北方小年")
    }

    /// 官方 items 是一条「节气 + 重点节日」按日期合并的列表，头图条目会切换成节日：
    /// 2026-12-08（大雪已过、公祭日未到）→ 头图 = 南京大屠杀死难者国家公祭日（5 天后）。
    func testHeroSwitchesToFestivalWhenItIsNearest() throws {
        let model = try XCTUnwrap(FestivalHomeRepository.build(today: day(2026, 12, 8)))
        XCTAssertEqual(model.hero.kind, .festival)
        XCTAssertEqual(model.hero.name, "南京大屠杀死难者国家公祭日")
        XCTAssertEqual(model.hero.date, day(2026, 12, 13))
        XCTAssertEqual(model.hero.distanceDays, 5)
        XCTAssertEqual(model.hero.title, "愿悲剧不再重演，愿祖国繁荣昌盛")
        XCTAssertEqual(model.upcoming.map(\.name), ["澳门回归纪念日", "冬至"])
        XCTAssertEqual(model.upcoming.map(\.distanceDays), [12, 14])
    }

    func testCountdownCopy() throws {
        let onTerm = try XCTUnwrap(FestivalHomeRepository.build(today: day(2026, 12, 7)))
        XCTAssertEqual(onTerm.hero.name, "大雪")
        XCTAssertEqual(onTerm.hero.distanceDays, 0)
        XCTAssertEqual(onTerm.hero.countdownText, "今天")
        XCTAssertEqual(onTerm.hero.countdownUnit, "")

        let tomorrow = try XCTUnwrap(FestivalHomeRepository.build(today: day(2026, 12, 6)))
        XCTAssertEqual(tomorrow.hero.countdownText, "明天")

        // 12/21：次日冬至成为头图（明天的文案）
        let beforeTerm = try XCTUnwrap(FestivalHomeRepository.build(today: day(2026, 12, 21)))
        XCTAssertEqual(beforeTerm.hero.name, "冬至")
        XCTAssertEqual(beforeTerm.hero.date, day(2026, 12, 22))
        XCTAssertEqual(beforeTerm.hero.distanceDays, 1)
        XCTAssertEqual(beforeTerm.hero.countdownText, "明天")
        XCTAssertEqual(beforeTerm.hero.countdownUnit, "")
        // 没有素材的节气走字体/渐变兜底
        XCTAssertNil(beforeTerm.hero.nameImage)
        XCTAssertNil(beforeTerm.hero.heroImage)

        // 当天是节气：距离 0 → 今天
        let onTermDay = try XCTUnwrap(FestivalHomeRepository.build(today: day(2026, 12, 22)))
        XCTAssertEqual(onTermDay.hero.name, "冬至")
        XCTAssertEqual(onTermDay.hero.countdownText, "今天")
    }

    func testUpcomingIsCappedAtTwoAndStrictlyFuture() throws {
        for offset in 0..<40 {
            let today = day(2026, 12, 1).plusDays(offset)
            let model = try XCTUnwrap(FestivalHomeRepository.build(today: today))
            XCTAssertLessThanOrEqual(model.upcoming.count, 2)
            for item in model.upcoming {
                XCTAssertGreaterThan(item.distanceDays, 0)
            }
            XCTAssertGreaterThanOrEqual(model.hero.distanceDays, 0)
        }
    }

    func testAllTwentyFourTermsHaveSlogan() {
        XCTAssertEqual(LunarEngine.solarTerms.count, 24)
        for term in LunarEngine.solarTerms {
            XCTAssertNotNil(FestivalHomeRepository.slogans[term], "缺少 \(term) 的头图文案")
        }
        XCTAssertEqual(FestivalHomeRepository.slogans["大雪"], "人间大雪至，岁寒情更暖")
    }

    /// 全年任意一天都能构造出模型（不会因为跨年/闰月取不到节气）。
    func testBuildNeverReturnsNilAcrossYear() {
        var date = SolarDate(2026, 1, 1)
        for _ in 0..<366 {
            XCTAssertNotNil(FestivalHomeRepository.build(today: date), "\(date) 构造失败")
            date = date.plusDays(1)
        }
    }
}
