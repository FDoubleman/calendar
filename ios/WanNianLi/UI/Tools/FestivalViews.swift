import SwiftUI

/// 节日 · 节气列表（对应 Android `FestivalListScreen`，三 Tab：公众节日/节气/节假日）。
struct FestivalListView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var tab = 0

    private let today = SolarDate.today
    private let orange = Color(hex: 0xFF8600)
    private let selectedColor = Color(hex: 0xD03F3F)

    private struct FestivalEntry {
        let name: String
        let date: SolarDate
        let desc: String?
    }

    private struct TermEntry {
        let name: String
        let date: SolarDate
        let upcoming: Bool
    }

    var body: some View {
        VStack(spacing: 0) {
            navBar
            tabsBar
            TabView(selection: $tab) {
                publicList.tag(0)
                termGrid.tag(1)
                holidayList.tag(2)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
    }

    // MARK: - 外层

    private var navBar: some View {
        RedTopBar(height: 48) {
            ZStack {
                Text("节日与节气")
                    .font(.system(size: 20))
                    .foregroundStyle(.white)
                HStack {
                    Button { dismiss() } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 18, weight: .medium))
                            .foregroundStyle(.white)
                            .frame(width: 46, height: 46)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    Spacer()
                }
            }
        }
    }

    private var tabsBar: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                ForEach(Array(["公众节日", "节气", "节假日"].enumerated()), id: \.offset) { index, label in
                    Button { tab = index } label: {
                        VStack(spacing: 0) {
                            Spacer(minLength: 0)
                            Text(label)
                                .font(.system(size: index == tab ? 18 : 16))
                                .foregroundStyle(index == tab ? selectedColor : Color(hex: 0x333333))
                            Spacer(minLength: 0)
                            Rectangle()
                                .fill(index == tab ? selectedColor : .clear)
                                .frame(width: 15, height: 2)
                                .padding(.bottom, 4)
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            .frame(height: 40)
            .background(AppColor.cardBg)
            Rectangle().fill(AppColor.divider).frame(height: 0.5)
        }
        .background(AppColor.cardBg)
    }

    // MARK: - 公众节日

    private var publicList: some View {
        let entries = buildPublicEntries(today)
        return ScrollView(showsIndicators: false) {
            LazyVStack(spacing: 0) {
                ForEach(Array(entries.enumerated()), id: \.offset) { index, entry in
                    if index == 0 || entries[index - 1].date.year != entry.date.year {
                        yearHeader(entry.date.year, startPad: 16)
                    }
                    NavigationLink(value: AppRoute.festivalDetail(entry.name, entry.date)) {
                        festivalRow(entry)
                    }
                    .buttonStyle(.plain)
                }
                Spacer().frame(height: 8)
            }
        }
        .background(AppColor.pageBg)
    }

    private func buildPublicEntries(_ today: SolarDate) -> [FestivalEntry] {
        let end = today.plusMonths(12)
        var out: [FestivalEntry] = []
        var seen = Set<String>()

        func add(_ name: String, _ date: SolarDate, _ desc: String?) {
            guard date >= today, date <= end else { return }
            let key = "\(name)@\(date.epochDay)"
            guard seen.insert(key).inserted else { return }
            out.append(FestivalEntry(name: name, date: date, desc: desc))
        }

        for year in today.year...(today.year + 1) {
            for item in FestivalRepository.shared.festivalsOfYear(year) {
                add(item.festival.name, item.date, nil)
            }
            let qingMing = LunarEngine.solarTermDay(year, 6) // 清明
            if (1...31).contains(qingMing) {
                add("清明节", SolarDate(year, 4, qingMing), nil)
            }
        }
        for item in PublicFestivalRepository.shared.upcoming(today: today) {
            add(item.festival.name, item.date, item.festival.desc)
        }
        return out.sorted {
            $0.date.epochDay == $1.date.epochDay ? $0.name < $1.name
                : $0.date.epochDay < $1.date.epochDay
        }
    }

    private func festivalRow(_ entry: FestivalEntry) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                dateBadge(
                    top: String(format: "%02d", entry.date.day),
                    bottom: "\(entry.date.month)月",
                    topSize: 18,
                    bottomSize: 10
                )
                VStack(alignment: .leading, spacing: 1) {
                    Text(entry.name)
                        .font(.system(size: 18))
                        .foregroundStyle(AppColor.textPrimary)
                        .lineLimit(1)
                    Text(festivalDateText(entry.date))
                        .font(.system(size: 15))
                        .foregroundStyle(AppColor.textSecondary)
                }
                Spacer(minLength: 2)
                Text(countdownText(entry.date))
                    .font(.system(size: 14, design: .monospaced))
                    .foregroundStyle(orange)
            }
            .padding(.horizontal, 15)
            .padding(.vertical, 12)
            .background(AppColor.cardBg)
            .contentShape(Rectangle())
            Rectangle().fill(AppColor.divider).frame(height: 0.5)
                .padding(.horizontal, 15)
        }
    }

    // MARK: - 节气

    private var termGrid: some View {
        let terms = buildTerms(today)
        return ScrollView(showsIndicators: false) {
            LazyVStack(spacing: 0) {
                Spacer().frame(height: 8)
                ForEach(Array(stride(from: 0, to: terms.count, by: 3)), id: \.self) { start in
                    let row = Array(terms[start..<min(start + 3, terms.count)])
                    HStack(spacing: 0) {
                        ForEach(Array(row.enumerated()), id: \.offset) { index, term in
                            if index > 0 {
                                Rectangle()
                                    .fill(AppColor.divider)
                                    .frame(width: 0.5)
                            }
                            NavigationLink(value: AppRoute.festivalDetail(term.name, term.date)) {
                                VStack(spacing: 5) {
                                    Text(term.name)
                                        .font(.system(size: 18))
                                        .foregroundStyle(AppColor.textPrimary)
                                    Text(String(format: "%04d年%02d月%02d日",
                                                term.date.year, term.date.month, term.date.day))
                                        .font(.system(size: 11))
                                        .foregroundStyle(term.upcoming ? orange : AppColor.textTertiary)
                                }
                                .frame(maxWidth: .infinity, maxHeight: .infinity)
                                .background(AppColor.cardBg)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .frame(height: 90)
                    Rectangle().fill(AppColor.divider).frame(height: 0.5)
                }
            }
            .background(AppColor.pageBg)
        }
    }

    private func buildTerms(_ today: SolarDate) -> [TermEntry] {
        let baseYear = today.month == 1 ? today.year - 1 : today.year
        var raw: [(String, SolarDate)] = []
        for i in 1...12 {
            let month = i % 12 + 1
            let year = i >= 12 ? baseYear + 1 : baseYear
            let k0 = (i % 12) * 2
            for k in [k0, k0 + 1] {
                let name = LunarEngine.solarTerms[k]
                let day = LunarEngine.solarTermDay(year, k)
                guard (1...31).contains(day) else { continue }
                raw.append((name, SolarDate(year, month, day)))
            }
        }
        var flagged = false
        return raw.map { name, date in
            let upcoming = !flagged && date > today
            if upcoming { flagged = true }
            return TermEntry(name: name, date: date, upcoming: upcoming)
        }
    }

    // MARK: - 节假日

    private var holidayList: some View {
        let holidays = PublicFestivalRepository.shared.allNationalHolidays()
        return ScrollView(showsIndicators: false) {
            LazyVStack(spacing: 0) {
                if holidays.isEmpty {
                    Text("获取节假日数据失败")
                        .font(.system(size: 14))
                        .foregroundStyle(Color(hex: 0xBABABA))
                        .frame(maxWidth: .infinity)
                        .padding(.top, 107)
                } else {
                    ForEach(Array(holidays.enumerated()), id: \.element.id) { index, holiday in
                        if index == 0 || holidays[index - 1].date.year != holiday.date.year {
                            yearHeader(holiday.date.year, startPad: 15)
                        }
                        NavigationLink(value: AppRoute.festivalDetail(holiday.name, holiday.date)) {
                            holidayRow(holiday)
                        }
                        .buttonStyle(.plain)
                    }
                }
                Spacer().frame(height: 8)
            }
        }
        .background(AppColor.pageBg)
    }

    private func holidayRow(_ holiday: NationalHoliday) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                dateBadge(
                    top: String(format: "%02d月%02d日", holiday.date.month, holiday.date.day),
                    bottom: LunarEngine.dayOf(holiday.date).weekName,
                    topSize: 9,
                    bottomSize: 14,
                    bottomColor: AppColor.textTertiary,
                    paddingTop: 4
                )
                VStack(alignment: .leading, spacing: 2) {
                    Text(holiday.name)
                        .font(.system(size: 18))
                        .foregroundStyle(AppColor.textPrimary)
                        .lineLimit(1)
                    HStack(spacing: 16) {
                        Text("假期：" + (holiday.rangeText.isEmpty ? "无" : holiday.rangeText))
                            .font(.system(size: 14))
                            .foregroundStyle(AppColor.textTertiary)
                        if holiday.totalDays > 0 {
                            Text("共\(holiday.totalDays)天")
                                .font(.system(size: 14))
                                .foregroundStyle(orange)
                        }
                    }
                    if !holiday.workText.isEmpty {
                        Text("调休：" + holiday.workText)
                            .font(.system(size: 14))
                            .foregroundStyle(AppColor.textTertiary)
                            .lineLimit(2)
                    }
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 15)
            .padding(.vertical, 6)
            .frame(minHeight: 83)
            .background(AppColor.cardBg)
            .contentShape(Rectangle())
            Rectangle().fill(AppColor.divider).frame(height: 0.5)
                .padding(.horizontal, 15)
        }
    }

    // MARK: - 公共组件

    private func yearHeader(_ year: Int, startPad: CGFloat) -> some View {
        VStack(spacing: 0) {
            AppColor.pageBg.frame(height: 8)
            Rectangle().fill(AppColor.divider).frame(height: 0.5)
            HStack {
                Text(String(format: "%d年", year))
                    .font(.system(size: 13))
                    .foregroundStyle(AppColor.textTertiary)
                Spacer()
            }
            .padding(.leading, startPad)
            .frame(height: 30)
            .background(AppColor.cardBg)
            Rectangle().fill(AppColor.divider).frame(height: 0.5)
        }
    }

    private func dateBadge(
        top: String,
        bottom: String,
        topSize: CGFloat,
        bottomSize: CGFloat,
        bottomColor: Color = Color(hex: 0x222222),
        paddingTop: CGFloat = 0
    ) -> some View {
        VStack(spacing: paddingTop) {
            Text(top)
                .font(.system(size: topSize))
                .foregroundStyle(orange)
            Text(bottom)
                .font(.system(size: bottomSize))
                .foregroundStyle(bottomColor)
        }
        .frame(width: 45, height: 45)
        .overlay(
            RoundedRectangle(cornerRadius: 4, style: .continuous)
                .stroke(Color(hex: 0xDEDEDE), lineWidth: 0.5)
        )
    }

    private func festivalDateText(_ date: SolarDate) -> String {
        let info = LunarEngine.dayOf(date)
        return String(format: "%04d年%02d月%02d日  %@",
                      date.year, date.month, date.day, info.weekName)
    }

    private func countdownText(_ date: SolarDate) -> String {
        let diff = date.epochDay - today.epochDay
        switch diff {
        case 0: return "今天"
        case 1: return "明天"
        case 2...: return "\(diff)天"
        default: return "\(-diff)天前"
        }
    }
}

/// 节日 / 节气详情（对应 Android `FestivalDetailScreen`）。
struct FestivalDetailView: View {
    let name: String
    let date: SolarDate
    @Environment(\.dismiss) private var dismiss

    private var detail: FestivalDetail? { FestivalDetailRepository.shared.detailOf(name) }

    var body: some View {
        VStack(spacing: 0) {
            AndroidNavBar(title: name) { dismiss() }
            content
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
    }

    private var content: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 10) {
                    Text(name).font(.system(size: 22, weight: .medium)).foregroundStyle(AppColor.accentSoft)
                    Text(String(format: "%04d年%02d月%02d日", date.year, date.month, date.day))
                        .font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                }
                .padding(.top, 4)

                if let cards = detail?.cardList, !cards.isEmpty {
                    ForEach(Array(cards.enumerated()), id: \.offset) { _, card in
                        cardView(card)
                    }
                } else {
                    Text("暂无该节日的详细介绍")
                        .font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                        .frame(maxWidth: .infinity)
                        .padding(20)
                        .cardStyle()
                }
            }
            .padding(12)
        }
    }

    private func cardView(_ card: DetailCard) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                Rectangle().fill(AppColor.accent).frame(width: 3, height: 14)
                    .clipShape(RoundedRectangle(cornerRadius: 2))
                Text(card.title).font(.system(size: 15, weight: .medium))
            }
            ForEach(Array(card.tagList.enumerated()), id: \.offset) { _, tag in
                HStack(alignment: .top, spacing: 0) {
                    Text(tag.title).font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                        .frame(width: 72, alignment: .leading)
                    Text(tag.value).font(.system(size: 12))
                    Spacer(minLength: 0)
                }
            }
            ForEach(Array(card.paragraphs.enumerated()), id: \.offset) { _, p in
                Text(p).font(.system(size: 13)).lineSpacing(6)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .cardStyle()
    }
}

/// 白话解读（对应 Android `BaihuaScreen`）。
struct BaihuaView: View {
    let date: SolarDate
    @Environment(\.dismiss) private var dismiss

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }

    var body: some View {
        var d: AlmanacDetail { detail }
        return VStack(spacing: 0) {
            AndroidNavBar(title: "白话解读") { dismiss() }
            scrollBody(d)
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
    }

    private func scrollBody(_ d: AlmanacDetail) -> some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 10) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(String(format: "%d年%d月%d日 · %@", date.year, date.month, date.day, d.day.lunarDisplay))
                        .font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                    Text("宜忌与神煞的现代汉语解释").font(.system(size: 15, weight: .medium))
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(14)
                .cardStyle()

                section("宜", color: AppColor.yiGreen, terms: d.yi)
                section("忌", color: AppColor.jiRed, terms: d.ji)
                shensha(d)
            }
            .padding(12)
            .padding(.bottom, 80)
        }
    }

    private func section(_ title: String, color: Color, terms: [String]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("\(title) · \(terms.count) 项").font(.system(size: 14, weight: .medium))
            ForEach(terms, id: \.self) { term in
                HStack(alignment: .top, spacing: 0) {
                    Text(term)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(color)
                        .frame(width: 64, alignment: .leading)
                    Text(AlmanacRepository.shared.explain(term) ?? "（暂无解释）")
                        .font(.system(size: 12))
                        .foregroundStyle(AlmanacRepository.shared.explain(term) == nil
                                         ? AppColor.textTertiary : AppColor.textSecondary)
                        .lineSpacing(4)
                    Spacer(minLength: 0)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .cardStyle()
    }

    private func shensha(_ d: AlmanacDetail) -> some View {
        let terms = Array(Set(d.jiShen + d.xiongShen)).sorted()
        let explained = terms.filter { AlmanacRepository.shared.explain($0) != nil }
        return Group {
            if !explained.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    Text("神煞").font(.system(size: 14, weight: .medium))
                    ForEach(explained, id: \.self) { term in
                        HStack(alignment: .top, spacing: 0) {
                            Text(term).font(.system(size: 12, weight: .medium))
                                .frame(width: 56, alignment: .leading)
                            Text(AlmanacRepository.shared.explain(term)!)
                                .font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                                .lineSpacing(4)
                            Spacer(minLength: 0)
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(14)
                .cardStyle()
            }
        }
    }
}
