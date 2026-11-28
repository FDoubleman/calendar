import SwiftUI

/// 节日 · 节气列表（对应 Android `FestivalListScreen`）。
struct FestivalListView: View {
    @State private var year: Int = SolarDate.today.year

    private var rows: [(date: SolarDate, name: String, isTerm: Bool)] {
        var list: [(SolarDate, String, Bool)] = FestivalRepository.shared
            .festivalsOfYear(year)
            .map { ($0.date, $0.festival.name, false) }
        for k in 0..<24 {
            let day = LunarEngine.solarTermDay(year, k)
            guard day >= 1, day <= 28 else { continue }
            list.append((SolarDate(year, k / 2 + 1, day), LunarEngine.solarTerms[k], true))
        }
        return list.sorted { $0.0 < $1.0 }.map { (date: $0.0, name: $0.1, isTerm: $0.2) }
    }

    var body: some View {
        List {
            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                let content = HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 1) {
                        Text(String(format: "%02d-%02d", row.date.month, row.date.day))
                            .font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                        Text(LunarEngine.weekNames[row.date.dayOfWeek % 7])
                            .font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
                    }
                    .frame(width: 58, alignment: .leading)

                    Text(row.name)
                        .font(.system(size: 14, weight: row.isTerm ? .regular : .medium))
                        .foregroundStyle(row.isTerm ? AppColor.solarTermRed : AppColor.festivalGreen)
                    Spacer()
                    if row.date == .today {
                        Text("今天").font(.system(size: 10)).foregroundStyle(AppColor.accent)
                    }
                }
                .padding(.vertical, 2)

                if row.isTerm {
                    content
                } else {
                    NavigationLink(value: AppRoute.festivalDetail(row.name, row.date)) { content }
                }
            }
        }
        .listStyle(.plain)
        .navigationTitle("节日 · 节气")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                HStack(spacing: 8) {
                    Button { year -= 1 } label: { ApkIconView(.rowArrow).rotationEffect(.degrees(180)) }
                    Text("\(year)").font(.system(size: 14))
                    Button { year += 1 } label: { ApkIconView(.rowArrow) }
                }
            }
        }
    }
}

/// 节日 / 节气详情（对应 Android `FestivalDetailScreen`）。
struct FestivalDetailView: View {
    let name: String
    let date: SolarDate

    private var detail: FestivalDetail? { FestivalDetailRepository.shared.detailOf(name) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 10) {
                    Text(name).font(.system(size: 22, weight: .medium)).foregroundStyle(AppColor.accentSoft)
                    Text("\(date.year)年\(date.month)月\(date.day)日")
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
        .background(AppColor.pageBg)
        .navigationTitle(name)
        .navigationBarTitleDisplayMode(.inline)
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

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }

    var body: some View {
        var d: AlmanacDetail { detail }
        return ScrollView(showsIndicators: false) {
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
        .background(AppColor.pageBg)
        .navigationTitle("白话解读")
        .navigationBarTitleDisplayMode(.inline)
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
