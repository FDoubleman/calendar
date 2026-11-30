import SwiftUI

/// 日期详情页（对应 Android `DayDetailScreen`）。
struct DayDetailView: View {
    let date: SolarDate
    @Environment(\.dismiss) private var dismiss
    @State private var explaining: String?

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }
    private var festivals: [Festival] { FestivalRepository.shared.festivalsOf(detail.day) }
    private var seasonal: String? { SeasonalPeriods.labelOf(date) }

    var body: some View {
        let d = detail
        VStack(spacing: 0) {
            AndroidNavBar(title: "\(date.month)月\(date.day)日 \(d.day.weekName)") { dismiss() }
            content(d)
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .alert(explaining ?? "", isPresented: Binding(
            get: { explaining != nil },
            set: { if !$0 { explaining = nil } }
        )) {
            Button("知道了", role: .cancel) { explaining = nil }
        } message: {
            Text(AlmanacRepository.shared.explain(explaining ?? "") ?? "暂无解释")
        }
    }

    private func content(_ d: AlmanacDetail) -> some View {
        ScrollView(showsIndicators: false) {
            VStack(spacing: 10) {
                headerCard(d)
                yiJiCard(d)
                quadCard(d)
                shenshaCard(d)
                shichenCard(d)
                actions(d)
            }
            .padding(.horizontal, 12)
            .padding(.top, 12)
            .padding(.bottom, 100)
        }
    }

    private func headerCard(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 6) {
            Text(String(format: "%d年%d月%d日", date.year, date.month, date.day))
                .font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
            Text(d.day.lunarDisplay)
                .font(.system(size: 30, weight: .medium))
                .foregroundStyle(AppColor.accentSoft)
            Text(String(format: "%@年 %@月 %@日[属%@]  %@ 第%d周",
                        d.day.ganzhi.year, d.day.ganzhi.month, d.day.ganzhi.day,
                        d.day.zodiac, d.day.weekName, d.day.weekOfYear))
                .font(.system(size: 12)).foregroundStyle(AppColor.textPrimary)

            if !festivals.isEmpty || d.day.solarTerm != nil || seasonal != nil {
                FlowLayout(spacing: 6) {
                    ForEach(festivals, id: \.name) { f in
                        NavigationLink(value: AppRoute.festivalDetail(f.name, date)) {
                            tag(f.name, AppColor.festivalGreen, AppColor.yiBg)
                        }.buttonStyle(.plain)
                    }
                    if let term = d.day.solarTerm {
                        NavigationLink(value: AppRoute.festivalDetail(term, date)) {
                            tag(term, AppColor.solarTermRed, AppColor.jiBg)
                        }.buttonStyle(.plain)
                    }
                    if let seasonal { tag(seasonal, AppColor.accentSoft, AppColor.warmCardBg) }
                }
                .padding(.horizontal, 10)
            }
        }
        .padding(.vertical, 16)
        .frame(maxWidth: .infinity)
        .cardStyle()
    }

    private func tag(_ text: String, _ color: Color, _ bg: Color) -> some View {
        Text(text)
            .font(.system(size: 12))
            .foregroundStyle(color)
            .padding(.horizontal, 9)
            .padding(.vertical, 4)
            .background(bg)
            .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 6, style: .continuous).stroke(color.opacity(0.45), lineWidth: 0.8))
    }

    private func yiJiCard(_ d: AlmanacDetail) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top) {
                mark("宜", AppColor.yiGreen)
                FlowLayout(spacing: 6) {
                    ForEach(d.yi, id: \.self) { term in
                        Button { explaining = term } label: { chip(term, AppColor.yiGreen, AppColor.yiBg) }
                            .buttonStyle(.plain)
                    }
                }
            }
            HStack(alignment: .top) {
                mark("忌", AppColor.jiRed)
                FlowLayout(spacing: 6) {
                    ForEach(d.ji, id: \.self) { term in
                        Button { explaining = term } label: { chip(term, AppColor.jiRed, AppColor.jiBg) }
                            .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func mark(_ text: String, _ color: Color) -> some View {
        Text(text)
            .font(.system(size: 11))
            .foregroundStyle(color)
            .frame(width: 22, height: 22)
            .overlay(Circle().stroke(color, lineWidth: 1))
    }

    private func chip(_ text: String, _ color: Color, _ bg: Color) -> some View {
        Text(text)
            .font(.system(size: 12))
            .foregroundStyle(color)
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .background(bg)
            .clipShape(RoundedRectangle(cornerRadius: 5, style: .continuous))
    }

    private func quadCard(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 12) {
            HStack {
                quad("五行", d.wuxing)
                quad("值神", d.zhiShen)
                quad("冲煞", d.chongShaShort)
                quad("星宿", d.xingXiu)
            }
            VStack(spacing: 0) {
                row("今日胎神", d.taiShen)
                row("建除十二神", d.jianChuDay)
                row("财神方位", d.directions.caiShen)
                row("彭祖百忌", d.pengZu)
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func quad(_ title: String, _ value: String) -> some View {
        VStack(spacing: 4) {
            Text(title).font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
            Text(value).font(.system(size: 12)).lineLimit(2).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
    }

    private func row(_ key: String, _ value: String, valueColor: Color = AppColor.textPrimary) -> some View {
        HStack(alignment: .top, spacing: 0) {
            Text(key).font(.system(size: 12)).foregroundStyle(AppColor.accent)
                .frame(width: 84, alignment: .leading)
            Text(value).font(.system(size: 12)).foregroundStyle(valueColor)
            Spacer(minLength: 0)
        }
        .padding(.vertical, 5)
    }

    private func shenshaCard(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 4) {
            row("吉神宜趋", d.jiShen.joined(separator: " "), valueColor: AppColor.yiGreen)
            row("凶神宜忌", d.xiongShen.joined(separator: " "), valueColor: AppColor.jiRed)
        }
        .padding(14)
        .cardStyle()
    }

    private func shichenCard(_ d: AlmanacDetail) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("十二时辰").font(.system(size: 14)).foregroundStyle(AppColor.textPrimary)
                Spacer()
                NavigationLink(value: AppRoute.shichen(date)) {
                    HStack(spacing: 2) {
                        Text("查看详情").font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                        ApkIconView(.rowArrow)
                    }
                }.buttonStyle(.plain)
            }
            let rows = d.shichen
            HStack(spacing: 4) {
                ForEach(rows.prefix(6)) { r in cell(r) }
            }
            HStack(spacing: 4) {
                ForEach(rows.suffix(6)) { r in cell(r) }
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func cell(_ r: ShichenRow) -> some View {
        VStack(spacing: 2) {
            Text(r.ganzhi).font(.system(size: 11))
            Text(r.lucky ? "吉" : "凶")
                .font(.system(size: 9))
                .foregroundStyle(r.lucky ? AppColor.yiGreen : AppColor.jiRed)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 6)
        .background(AppColor.pageBg)
        .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
    }

    private func actions(_ d: AlmanacDetail) -> some View {
        HStack(spacing: 10) {
            NavigationLink(value: AppRoute.baihua(date)) {
                Text("白话解读")
                    .font(.system(size: 13))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 11)
                    .background(AppColor.primary)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)

            ShareLink(item: shareText(d)) {
                Text("分享今日黄历")
                    .font(.system(size: 13))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 11)
                    .background(AppColor.primary)
                    .clipShape(Capsule())
            }
        }
    }
}

/// 十二时辰详情。
struct ShichenView: View {
    let date: SolarDate
    @Environment(\.dismiss) private var dismiss

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }

    /// 当前时辰（0=子时 … 11=亥时），对齐 Android `ShichenScreen` 的当前行高亮。
    private var currentIndex: Int {
        let hour = Calendar.current.component(.hour, from: Date())
        return ((hour + 1) / 2) %% 12
    }

    var body: some View {
        VStack(spacing: 0) {
            AndroidNavBar(title: "时辰宜忌") { dismiss() }
            ScrollView(showsIndicators: false) {
                LazyVStack(spacing: 0) {
                    ForEach(Array(detail.shichen.enumerated()), id: \.offset) { index, row in
                        shichenRow(row, selected: index == currentIndex)
                        Rectangle()
                            .fill(Color(hex: 0xDEDEDE))
                            .frame(height: 0.5)
                    }
                }
            }
        }
        .background(AppColor.cardBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
    }

    /// 单行：左栏 81pt（书法干支 17pt bold + 吉/凶图标 21pt），右栏 时段/冲煞 16pt +
    /// 神煞 12pt `#999` + 宜/忌 14pt 两行；当前时辰行底色 `#F9F7F3`、主色转 `#D03F3F`。
    private func shichenRow(_ row: ShichenRow, selected: Bool) -> some View {
        let mainColor = selected ? Color(hex: 0xD03F3F) : Color(hex: 0x666666)
        return HStack(alignment: .center, spacing: 0) {
            VStack(spacing: 5) {
                Text(Calligraphy.text(row.ganzhi) + "时")
                    .font(Calligraphy.font(17))
                    .foregroundStyle(mainColor)
                    .lineLimit(1)
                Image(row.lucky ? "ic_almanac_ji" : "ic_almanac_xiong")
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 21, height: 21)
            }
            .frame(width: 81)

            Rectangle()
                .fill(Color(hex: 0xDEDEDE))
                .frame(width: 0.5)

            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 6) {
                    Text(row.range)
                        .font(.system(size: 16))
                        .foregroundStyle(mainColor)
                    Text(row.chongSha)
                        .font(.system(size: 16))
                        .foregroundStyle(mainColor)
                        .lineLimit(1)
                }
                Text(row.zhuShen)
                    .font(.system(size: 12))
                    .foregroundStyle(Color(hex: 0x999999))
                    .lineLimit(1)
                    .padding(.top, 4)
                yiJiLine(icon: "ic_yi", text: row.yi, color: Color(hex: 0x464646), top: 12)
                yiJiLine(icon: "ic_ji", text: row.ji, color: Color(hex: 0x464646), top: 15)
            }
            .padding(.leading, 10)
            .padding(.trailing, 16)
            .padding(.vertical, 12)
        }
        .frame(minHeight: 133)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(selected ? Color.dynamic(light: 0xF9F7F3, dark: 0x2A2622) : AppColor.cardBg)
    }

    private func yiJiLine(icon: String, text: [String], color: Color, top: CGFloat) -> some View {
        HStack(alignment: .center, spacing: 12) {
            Image(icon)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 20, height: 20)
            Text(text.isEmpty ? "暂无" : text.joined(separator: " "))
                .font(.system(size: 14))
                .lineSpacing(1)
                .foregroundStyle(color)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.top, top)
    }
}
