import SwiftUI
import AVFoundation

/// 黄历 Tab：官方为「黄历 | 好运」双页 ViewPager。
///
/// 第 1 页黄历：日期行（⌄ 选择器 + 今）→ 大字农历（‹ › 翻日 + 节气角标）→ 干支行 →
/// 宜忌卡（chips + 日程/问问）→ 收听条 → 大卡（黄帝纪元 + 四宫格 + 罗盘方位 +
/// 胎神/彭祖/建除 + 时辰宜忌 12 列 + 查看白话文）→ 查看更多（每日黄历指南）。
/// 第 2 页好运：心情指数卡（综合分 + 五维）+ 幸运指引 + 快速咨询。
/// 官方好运数据为服务端 AI 下发；本项目由 `FortuneEngine` 离线确定性生成（与 Android 同分）。
struct AlmanacScreen: View {
    @State private var date: SolarDate = .today
    @State private var explaining: String?
    @State private var page = 0
    @State private var showDayPicker = false
    @State private var expandedMore = false
    @State private var infoAlert: String?
    @ObservedObject private var appSelection = AppSelection.shared
    @Environment(\.colorScheme) private var colorScheme

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }
    private var fortune: FortuneDay { FortuneEngine.of(detail) }

    var body: some View {
        let d = detail
        VStack(spacing: 0) {
            topBar(d)
            TabView(selection: $page) {
                almanacPage(d).tag(0)
                fortunePage.tag(1)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .animation(.easeInOut(duration: 0.2), value: page)
        }
        .background(AppColor.pageBg)
        .alert(explaining ?? "", isPresented: Binding(
            get: { explaining != nil },
            set: { if !$0 { explaining = nil } }
        )) {
            Button("知道了", role: .cancel) { explaining = nil }
        } message: {
            Text(AlmanacRepository.shared.explain(explaining ?? "") ?? "暂无解释")
        }
        .alert("提示", isPresented: Binding(
            get: { infoAlert != nil },
            set: { if !$0 { infoAlert = nil } }
        )) {
            Button("知道了", role: .cancel) { infoAlert = nil }
        } message: {
            Text(infoAlert ?? "")
        }
        .sheet(isPresented: $showDayPicker) {
            DayPickerSheet(initial: date) { picked in
                date = picked
                appSelection.select(picked)
                showDayPicker = false
            }
        }
        .onAppear {
            if appSelection.date != date { date = appSelection.date }
        }
        .onChange(of: appSelection.date) { _, newValue in
            if newValue != date { date = newValue }
        }
    }

    // MARK: - 顶栏（黄历 | 好运 双标题，可点击切换，下划线跟随）

    private func topBar(_ d: AlmanacDetail) -> some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            ZStack {
                VStack(spacing: 4) {
                    HStack(spacing: 14) {
                        dualTitle("黄历", selected: page == 0) { page = 0 }
                        dualTitle("好运", selected: page == 1) { page = 1 }
                    }
                    ZStack {
                        Color.clear.frame(width: 102, height: 2.5)
                        RoundedRectangle(cornerRadius: 2)
                            .fill(.white)
                            .frame(width: 26, height: 2.5)
                            .offset(x: page == 0 ? -29 : 29)
                    }
                }

                HStack {
                    Spacer()
                    ShareLink(item: shareText(d)) {
                        HStack(spacing: 4) {
                            ApkIconView(.share)
                            Text("分享").font(.system(size: 15)).foregroundStyle(.white)
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func dualTitle(_ text: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text)
                .font(.system(size: selected ? 19 : 17, weight: selected ? .semibold : .regular))
                .foregroundStyle(selected ? .white : .white.opacity(0.55))
                .frame(width: 44)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("almanac.title.\(text)")
    }

    private func shareText(_ d: AlmanacDetail) -> String {
        let day = d.day
        var s = "【\(day.date.year)年\(day.date.month)月\(day.date.day)日 \(day.weekName)】\n"
        s += "农历\(day.lunarDisplay)  \(day.ganzhi.year)年 \(day.ganzhi.month)月 \(day.ganzhi.day)日\n\n"
        s += "宜：\(d.yi.joined(separator: " "))\n"
        s += "忌：\(d.ji.joined(separator: " "))\n\n"
        s += "五行 \(d.wuxing)　值神 \(d.zhiShen)　\(d.jianChu)日\n"
        s += "冲煞 \(d.chongSha)　星宿 \(d.xingXiu)\n"
        s += "财神 \(d.directions.caiShen)　喜神 \(d.directions.xiShen)　福神 \(d.directions.fuShen)\n"
        s += "胎神 \(d.taiShen)\n"
        s += "彭祖 \(d.pengZu)\n\n"
        s += "心情指数 \(fortune.overall) 分 · \(fortune.title)\n"
        s += "—— 来自「万年历」"
        return s
    }

    // MARK: - 第 1 页 · 黄历

    private func almanacPage(_ d: AlmanacDetail) -> some View {
        ScrollView(showsIndicators: false) {
            VStack(spacing: 8) {
                headerBlock(d)
                listenBar(d).padding(.horizontal, 10)
                huangDiCard(d).padding(.horizontal, 10)
                expandMoreCard(d).padding(.horizontal, 10)
            }
            .padding(.bottom, 90)
        }
    }

    /// 顶部白底区（对应 Android 的白色 Column，底角 12dp）：日期行 + 大字农历 + 宜忌。
    private func headerBlock(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 8) {
            dateTitleRow(d)
            bigLunarRow(d)
            yiJiCard(d)
        }
        .padding(.horizontal, 10)
        .padding(.top, 10)
        .padding(.bottom, 10)
        .background(
            UnevenRoundedRectangle(bottomLeadingRadius: 12, bottomTrailingRadius: 12,
                                   style: .continuous)
                .fill(AppColor.cardBg)
        )
    }

    /// 日期行：「2026年11月28日 ⌄」居中 + 右侧「今」（非今日才显示，对齐官方 btn_jin）。
    private func dateTitleRow(_ d: AlmanacDetail) -> some View {
        ZStack {
            Button {
                showDayPicker = true
            } label: {
                HStack(spacing: 3) {
                    Text(String(format: "%d年%02d月%02d日", d.day.date.year, d.day.date.month, d.day.date.day))
                        .font(.system(size: 14))
                        .foregroundStyle(Color(hex: 0x666666))
                    Image("huangli_time_arrow_down")
                        .resizable()
                        .interpolation(.high)
                        .frame(width: 7, height: 4)
                }
            }
            .buttonStyle(.plain)

            HStack {
                Spacer()
                if d.day.date != .today {
                    Button {
                        date = .today
                        appSelection.select(.today)
                    } label: {
                        Image("huangli_time_backtoday")
                            .resizable()
                            .interpolation(.high)
                            .frame(width: 15, height: 15)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("回到今天")
                    .padding(.trailing, 10)
                }
            }
        }
        .frame(height: 25)
        .padding(.top, 6)
    }

    /// 大字农历 + 左右翻日箭头（官方 img_pre_date / img_next_date）+ 节气角标。
    private func bigLunarRow(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 4) {
            HStack(spacing: 20) {
                dayArrowImage("btn_huangli_left") { shiftDay(-1) }
                HStack(alignment: .top, spacing: 0) {
                    Text(Calligraphy.text(d.day.lunarDisplay))
                        .font(Calligraphy.font(41))
                        .foregroundStyle(AppColor.accentSoft)
                    if let term = d.day.solarTerm {
                        Text(term)
                            .font(.system(size: 10))
                            .foregroundStyle(.white)
                            .frame(width: 17, height: 30)
                            .background(
                                Image("jieqi_bg")
                                    .resizable()
                                    .aspectRatio(contentMode: .fill)
                            )
                            .offset(y: 2)
                    }
                }
                dayArrowImage("btn_huangli_right") { shiftDay(1) }
            }
            Text(String(format: "%@年 %@月 %@日［属%@］ %@ 第%d周",
                        d.day.ganzhi.year, d.day.ganzhi.month, d.day.ganzhi.day,
                        d.day.zodiac, d.day.weekName, d.day.weekOfYear))
                .font(.system(size: 13))
                .foregroundStyle(AppColor.textPrimary)
        }
        .padding(.vertical, 2)
    }

    private func dayArrowImage(_ name: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(name)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 32, height: 40)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(name == "btn_huangli_left" ? "前一天" : "后一天")
    }

    private func shiftDay(_ n: Int) {
        let next = date.plusDays(n)
        date = min(max(next, LunarEngine.minDate), LunarEngine.maxDate)
        appSelection.select(date)
    }

    // MARK: - 宜忌

    private func yiJiCard(_ d: AlmanacDetail) -> some View {
        HStack(alignment: .center, spacing: 11) {
            VStack(alignment: .leading, spacing: 3.14) {
                HStack(alignment: .top, spacing: 5) {
                    ApkIconView(.yiBadge, size: 21)
                    chips(d.yi, color: AppColor.yiGreen, bg: AppColor.yiBg)
                    Spacer(minLength: 0)
                }
                .padding(.top, 4.13)
                .padding(.bottom, 6.4)

                HStack(alignment: .top, spacing: 5) {
                    ApkIconView(.jiBadge, size: 21)
                    chips(d.ji, color: AppColor.jiRed, bg: AppColor.jiBg)
                    Spacer(minLength: 0)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            // 官方 ll_jiri_search：日程（select_day_query）+ 问问（almanac_test_jiXon）
            VStack(spacing: 7) {
                NavigationLink(value: AppRoute.schedule(isoDate(d.day.date))) {
                    actionButton("日程", color: Color(hex: 0xE0433A), asset: "huangli_btn_ze")
                }
                .buttonStyle(.plain)
                Button {
                    page = 1
                } label: {
                    actionButton("问问", color: Color(hex: 0xA34E1D), asset: "huangli_btn_ce")
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 10)
        .padding(.top, 5)
        .padding(.bottom, 5.86)
        .background(almanacCardBackground)
    }

    private func isoDate(_ d: SolarDate) -> String {
        String(format: "%04d-%02d-%02d", d.year, d.month, d.day)
    }

    private func actionButton(_ title: String, color: Color, asset: String) -> some View {
        ZStack {
            Image(asset)
                .resizable()
                .interpolation(.high)
                .frame(width: 56, height: 28)
            Text(title)
                .font(.system(size: 14))
                .foregroundStyle(color)
                .offset(y: -0.86)
        }
        .frame(width: 56, height: 28)
    }

    private func chips(_ terms: [String], color: Color, bg: Color) -> some View {
        FlowLayout(spacing: 8, lineSpacing: 4.85) {
            ForEach(terms, id: \.self) { term in
                Button {
                    explaining = term
                } label: {
                    Text(term)
                        .font(.system(size: 13))
                        .foregroundStyle(color)
                        .lineLimit(1)
                        .padding(.horizontal, 4)
                        .frame(height: 18.57)
                        .background(bg.opacity(0.55))
                        .clipShape(RoundedRectangle(cornerRadius: 4, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 4, style: .continuous)
                                .stroke(color.opacity(0.65), lineWidth: 1 / 3)
                        )
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func listenBar(_ d: AlmanacDetail) -> some View {
        Button {
            speak(d)
        } label: {
            HStack(spacing: 6) {
                ApkIconView(.play)
                Text("今日宜忌，点击收听")
                    .font(.system(size: 14))
                    .foregroundStyle(.white)
            }
            .frame(maxWidth: .infinity)
            .frame(height: 40)
            .background(
                Image("huangli_img_btn")
                    .resizable(capInsets: EdgeInsets(top: 12, leading: 32, bottom: 12, trailing: 32),
                               resizingMode: .stretch)
            )
        }
        .buttonStyle(.plain)
    }

    // MARK: - 黄历大卡（官方 huangli_guide）

    /// 官方 `huangli_img_kuang` 九宫格金框（四角有花口）。深色下换成暖黑卡片，
    /// 否则深色文字会落在暖白底上（保持与其它页一致的深色可读性）。
    @ViewBuilder
    private var almanacCardBackground: some View {
        if colorScheme == .dark {
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(AppColor.cardBg)
                .overlay(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .stroke(AppColor.warmCardBorder, lineWidth: 1)
                )
        } else {
            Image("huangli_img_kuang")
                .resizable(capInsets: EdgeInsets(top: 12, leading: 12, bottom: 12, trailing: 12),
                           resizingMode: .stretch)
        }
    }

    private var goldRule: some View {
        Rectangle().fill(Color(hex: 0x985F1C)).frame(height: 0.5)
    }

    private var goldRuleSoft: some View {
        Rectangle().fill(Color(hex: 0xC28237).opacity(0.5)).frame(height: 2).padding(.top, 2)
    }

    private var goldHairline: some View {
        Rectangle().fill(Color(hex: 0xC28237).opacity(0.7)).frame(height: 0.5)
    }

    private func huangDiCard(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 0) {
            Text("黄帝纪元" + chineseNumber(d.huangDiYear) + "年")
                .font(.system(size: 16))
                .foregroundStyle(AppColor.textPrimary)
                .padding(.top, 8.86)
                .padding(.bottom, 7.71)

            goldRule
            goldRuleSoft

            HStack(spacing: 0) {
                quad("五行", d.wuxing)
                goldVLine(14)
                quad("值神", d.zhiShen)
                goldVLine(14)
                quad("冲煞", chongShaShort(d.chongSha))
                goldVLine(14)
                quad("星宿", String(d.xingXiu.prefix(3)))
            }
            .frame(height: 58)

            goldHairline
            compassSection(d)
            goldHairline
            detailColumns(d)
            goldHairline
            shichenSection(d)
            goldHairline

            // 官方 ll_almanac_fanyi：📖 查看白话文（35dp 行）
            NavigationLink(value: AppRoute.baihua(d.day.date)) {
                HStack(spacing: 5) {
                    ApkIconView(.baihuaBook)
                    Text("查看白话文")
                        .font(.system(size: 15))
                        .foregroundStyle(Color(hex: 0xA34E1D))
                }
                .frame(maxWidth: .infinity)
                .frame(height: 35)
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 15)
        .background(almanacCardBackground)
    }

    private var divider: some View {
        Divider().overlay(AppColor.divider)
    }

    private func quad(_ title: String, _ value: String) -> some View {
        VStack(spacing: 1) {
            Text(title)
                .font(.system(size: 16))
                .foregroundStyle(AppColor.accent)
                .lineLimit(1)
            Text(value)
                .font(.system(size: 15))
                .foregroundStyle(AppColor.textPrimary)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
                .frame(height: 20.3)
        }
        .frame(maxWidth: .infinity)
    }

    private func goldVLine(_ height: CGFloat) -> some View {
        Rectangle()
            .fill(Color(hex: 0xC28237).opacity(0.7))
            .frame(width: 0.5, height: height)
    }

    /// 方位区：财神/喜神 | 罗盘图 | 福神/阳贵（对齐 Android `AlmanacOfficialPage` 的 74dp 三列）。
    private func compassSection(_ d: AlmanacDetail) -> some View {
        HStack(spacing: 0) {
            VStack(spacing: 0) {
                dirItem("财神", d.directions.caiShen)
                goldHairline
                dirItem("喜神", d.directions.xiShen)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            vLine

            NavigationLink(value: AppRoute.compass(d.day.date)) {
                Image("huangli_img_luopan")
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 65, height: 65)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .buttonStyle(.plain)

            vLine

            VStack(spacing: 0) {
                dirItem("福神", d.directions.fuShen)
                goldHairline
                dirItem("阳贵", d.directions.yangGui)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .frame(height: 74)
    }

    private func dirItem(_ name: String, _ value: String) -> some View {
        HStack(spacing: 2.5) {
            Text(name).font(.system(size: 16)).foregroundStyle(Color(hex: 0xC28237)).lineLimit(1)
            Text(value).font(.system(size: 15)).foregroundStyle(AppColor.textPrimary).lineLimit(1)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    /// 三列明细：胎神+吉神宜趋 | 彭祖百忌 | 建除十二神+凶神宜忌（Android 163dp，列内 59/104 配比）。
    private func detailColumns(_ d: AlmanacDetail) -> some View {
        HStack(alignment: .top, spacing: 0) {
            VStack(spacing: 0) {
                detailBlock("今日胎神", d.taiShen, lines: 1)
                    .frame(maxHeight: .infinity)
                goldHairline
                detailBlock("吉神宜趋", wrapPairs(d.jiShen, maxLines: 2), lines: 2)
                    .frame(maxHeight: .infinity)
            }
            .frame(maxWidth: .infinity)
            vLineFull
            VStack(spacing: 0) {
                detailBlock("彭祖百忌", pengZuLines(d.pengZu), lines: 4)
                    .frame(maxHeight: .infinity)
            }
            .frame(maxWidth: .infinity)
            vLineFull
            VStack(spacing: 0) {
                detailBlock("建除十二神", d.jianChuDay, lines: 1)
                    .frame(maxHeight: .infinity)
                goldHairline
                detailBlock("凶神宜忌", wrapPairs(d.xiongShen, maxLines: 2), lines: 2)
                    .frame(maxHeight: .infinity)
            }
            .frame(maxWidth: .infinity)
        }
        .frame(height: 163)
        .padding(.top, 0.71)
    }

    private var vLine: some View {
        Rectangle().fill(Color(hex: 0xC28237).opacity(0.7)).frame(width: 0.5).frame(maxHeight: .infinity)
    }

    private var vLineFull: some View {
        Rectangle().fill(Color(hex: 0xC28237).opacity(0.7)).frame(width: 0.5)
    }

    private func detailBlock(_ title: String, _ value: String, lines: Int = 1) -> some View {
        VStack(spacing: 1) {
            Text(title).font(.system(size: 16)).foregroundStyle(AppColor.accent).lineLimit(1)
            Text(value)
                .font(.system(size: 15))
                .foregroundStyle(AppColor.textPrimary)
                .multilineTextAlignment(.center)
                .lineSpacing(2.5)
                .lineLimit(lines)
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 3)
    }

    /// 时辰宜忌：官方三段式 12 列（干 / 支 / 吉凶），整行可点进时辰详情。
    private func shichenSection(_ d: AlmanacDetail) -> some View {
        NavigationLink(value: AppRoute.shichen(d.day.date)) {
            HStack(alignment: .center, spacing: 0) {
                VStack(spacing: 0) {
                    Text("时辰")
                    Text("宜忌")
                }
                .font(.system(size: 16))
                .foregroundStyle(AppColor.accent)
                .padding(.horizontal, 2)

                ForEach(Array(d.shichen.prefix(12).enumerated()), id: \.element.index) { index, row in
                    let highlight = index == currentShichenIndex
                    VStack(spacing: 0) {
                        Text(String(row.ganzhi.prefix(1))).font(.system(size: 13))
                        Text(String(row.ganzhi.suffix(1))).font(.system(size: 13))
                        Text(row.lucky ? "吉" : "凶").font(.system(size: 13))
                    }
                    .foregroundStyle(highlight ? AppColor.accent : AppColor.textPrimary)
                    .frame(maxWidth: .infinity)
                }
            }
            .padding(.top, 5)
            .padding(.bottom, 5)
            .padding(.trailing, 5)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var currentShichenIndex: Int? {
        guard date == .today else { return nil }
        let hour = Calendar.current.component(.hour, from: Date())
        return ((hour + 1) / 2) % 12
    }

    /// 冲煞简写：去掉括号干支，并在「煞」前补空格（Android `chongShaShort`）。
    private func chongShaShort(_ full: String) -> String {
        let noParen = full.replacingOccurrences(
            of: "\\([^)]*\\)", with: "", options: .regularExpression
        )
        if noParen.contains("煞") && !noParen.contains(" 煞") {
            return noParen.replacingOccurrences(of: "煞", with: " 煞")
        }
        return noParen
    }

    /// 吉神/凶神：每行 2 词，最多 maxLines 行（Android `wrapPairs`）。
    private func wrapPairs(_ words: [String], maxLines: Int) -> String {
        guard !words.isEmpty else { return "暂无" }
        let take = Array(words.prefix(maxLines * 2))
        return stride(from: 0, to: take.count, by: 2).map { start in
            take[start..<min(start + 2, take.count)].joined(separator: " ")
        }.joined(separator: "\n")
    }

    /// 彭祖百忌：两句各对半劈开，拼成 4 行（Android `pengZuLines`）。
    private func pengZuLines(_ pengZu: String) -> String {
        let parts = pengZu.split(separator: " ").map(String.init).filter { !$0.isEmpty }
        guard parts.count >= 2, !parts[0].isEmpty, !parts[1].isEmpty else { return pengZu }
        let a = parts[0], b = parts[1]
        let ai = a.count / 2, bi = b.count / 2
        let a1 = String(a.prefix(ai)), a2 = String(a.dropFirst(ai))
        let b1 = String(b.prefix(bi)), b2 = String(b.dropFirst(bi))
        return [a1, a2, b1, b2].joined(separator: "\n")
    }

    /// 「点击查看更多 / 收起更多」→ 每日黄历指南（收听 / 挑日子 / 查吉日）。
    private func expandMoreCard(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 10) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) { expandedMore.toggle() }
            } label: {
                HStack(spacing: 5) {
                    Text(expandedMore ? "收起更多" : "点击查看更多")
                        .font(.system(size: 15))
                        .foregroundStyle(Color(hex: 0xA34E1D))
                    Image(expandedMore ? "arrow_red_up" : "arrow_red_down")
                        .resizable()
                        .interpolation(.high)
                        .frame(width: 8.67, height: 4)
                }
                .frame(maxWidth: .infinity)
                .frame(height: 39)
                .background(AppColor.expandBarBg)
                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
            }
            .buttonStyle(.plain)

            if expandedMore {
                VStack(alignment: .leading, spacing: 10) {
                    Text("每日黄历指南")
                        .font(.system(size: 17, weight: .bold))
                        .foregroundStyle(AppColor.textPrimary)
                    HStack(spacing: 12) {
                        VStack(spacing: 1) {
                            Text("\(d.day.date.day)")
                                .font(.system(size: 34, weight: .semibold))
                                .foregroundStyle(AppColor.accent)
                            Text(d.day.lunarDisplay).font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
                            Text(d.day.weekName).font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
                        }
                        .frame(width: 84)

                        HStack(spacing: 8) {
                            guideButton("🔊", "收听") { speak(d) }
                            guideButton("📅", "挑日子") { showDayPicker = true }
                            NavigationLink(value: AppRoute.auspicious) {
                                guideLabel("🎯", "查吉日")
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(.bottom, 12)
                .padding(.horizontal, 12)
                .background(AppColor.cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            }
        }
    }

    private func guideButton(_ icon: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            guideLabel(icon, label)
        }
        .buttonStyle(.plain)
    }

    private func guideLabel(_ icon: String, _ label: String) -> some View {
        VStack(spacing: 3) {
            Text(icon).font(.system(size: 16))
            Text(label).font(.system(size: 11)).foregroundStyle(AppColor.textPrimary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 9)
        .background(AppColor.warmCardBg)
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .stroke(AppColor.warmCardBorder, lineWidth: 0.8)
        )
    }

    // MARK: - 第 2 页 · 好运

    private var fortunePage: some View {
        ScrollView(showsIndicators: false) {
            VStack(spacing: 10) {
                moodIndexCard
                luckyGuideCard
                consultCard
                Text("以上内容由当日黄历离线生成，仅供娱乐参考")
                    .font(.system(size: 10))
                    .foregroundStyle(AppColor.textTertiary)
                    .frame(maxWidth: .infinity)
                    .padding(.bottom, 90)
            }
            .padding(.horizontal, 12)
            .padding(.top, 10)
        }
    }

    /// 心情指数卡：左侧综合分大字，右侧五维竖条，下方运势文案。
    private var moodIndexCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("心情指数")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(AppColor.textPrimary)
                Spacer()
                Button {
                    infoAlert = "专属指南需填写生日信息，本地版未提供"
                } label: {
                    Text("点击获取专属指南 ›")
                        .font(.system(size: 11))
                        .foregroundStyle(AppColor.textTertiary)
                }
                .buttonStyle(.plain)
            }

            HStack(alignment: .bottom, spacing: 10) {
                VStack(spacing: 2) {
                    HStack(alignment: .lastTextBaseline, spacing: 2) {
                        Text("\(fortune.overall)")
                            .font(.system(size: 40, weight: .bold))
                            .foregroundStyle(AppColor.accent)
                        Text("分")
                            .font(.system(size: 14))
                            .foregroundStyle(AppColor.accent)
                    }
                    Text("综合分数")
                        .font(.system(size: 12))
                        .foregroundStyle(AppColor.textSecondary)
                }
                .frame(width: 86)

                HStack(spacing: 0) {
                    ForEach(fortune.dimensions, id: \.name) { dim in
                        dimensionBar(dim.name, dim.score)
                            .frame(maxWidth: .infinity)
                    }
                }
                .frame(height: 128, alignment: .bottom)
            }

            divider

            VStack(alignment: .leading, spacing: 6) {
                Text(fortune.title)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(AppColor.textPrimary)
                Text(fortune.content)
                    .font(.system(size: 13))
                    .foregroundStyle(AppColor.textSecondary)
                    .lineSpacing(6)
            }
        }
        .padding(14)
        .cardStyle()
    }

    /// 单根五维竖条：分数在上、进度条居中、维度名在下。
    private func dimensionBar(_ name: String, _ score: Int) -> some View {
        VStack(spacing: 4) {
            Text("\(score)")
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(AppColor.textPrimary)
            ZStack(alignment: .bottom) {
                RoundedRectangle(cornerRadius: 7)
                    .fill(AppColor.divider)
                    .frame(width: 14, height: 74)
                RoundedRectangle(cornerRadius: 7)
                    .fill(
                        LinearGradient(colors: [AppColor.accentSoft, AppColor.primary],
                                       startPoint: .top, endPoint: .bottom)
                    )
                    .frame(width: 14, height: 74 * CGFloat(score) / 100)
            }
            Text(name)
                .font(.system(size: 12))
                .foregroundStyle(AppColor.textSecondary)
        }
    }

    /// 幸运指引：幸运颜色 / 幸运数字 / 幸运财位 / 桃花方位。
    private var luckyGuideCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("今日幸运指引")
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(AppColor.textPrimary)
            HStack(spacing: 0) {
                luckyCell("幸运颜色") {
                    HStack(spacing: 5) {
                        Circle()
                            .fill(Self.colorOf(fortune.luckyColor))
                            .frame(width: 12, height: 12)
                            .overlay(Circle().stroke(AppColor.divider, lineWidth: 0.6))
                        Text(fortune.luckyColor)
                            .font(.system(size: 13))
                            .foregroundStyle(AppColor.textPrimary)
                    }
                }
                luckyCell("幸运数字") {
                    Text("\(fortune.luckyNumber)")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(AppColor.accent)
                }
                luckyCell("幸运财位") {
                    Text(fortune.luckyDirection)
                        .font(.system(size: 13))
                        .foregroundStyle(AppColor.textPrimary)
                }
                luckyCell("桃花方位") {
                    Text(fortune.peachDirection)
                        .font(.system(size: 13))
                        .foregroundStyle(AppColor.textPrimary)
                }
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func luckyCell(_ title: String, @ViewBuilder value: () -> some View) -> some View {
        VStack(spacing: 6) {
            Text(title).font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
            value()
        }
        .frame(maxWidth: .infinity)
    }

    private static func colorOf(_ name: String) -> Color {
        switch name {
        case "白色": return .white
        case "绿色": return Color(hex: 0x3E9B56)
        case "黑色": return Color(hex: 0x333333)
        case "红色": return Color(hex: 0xC94A3F)
        case "黄色": return Color(hex: 0xD9A53B)
        default: return Color(hex: 0xD9A53B)
        }
    }

    /// 快速咨询卡：官方热门问题文案（AI 问答不在复刻范围，点击提示）。
    private var consultCard: some View {
        let questions = [
            "心情郁闷该如何疏解？",
            "不敢表白，胆小自卑怎么办？",
            "与恋人发生争执并陷入冷战，该如何解决？",
        ]
        return VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Text("快速咨询")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(AppColor.textPrimary)
                Text("老师解答")
                    .font(.system(size: 10))
                    .foregroundStyle(AppColor.accentSoft)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 1)
                    .background(AppColor.warmCardBg)
                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
            }

            ForEach(questions, id: \.self) { q in
                Button {
                    infoAlert = "AI 问答未包含在本复刻中"
                } label: {
                    HStack(spacing: 8) {
                        Text("💬").font(.system(size: 12))
                        Text(q)
                            .font(.system(size: 13))
                            .foregroundStyle(AppColor.textPrimary)
                        Spacer()
                        Text("›").font(.system(size: 13)).foregroundStyle(AppColor.textTertiary)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 11)
                    .background(AppColor.pageBg)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                .buttonStyle(.plain)
            }

            Button {
                infoAlert = "AI 问答未包含在本复刻中"
            } label: {
                Text("我要提问")
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(
                        LinearGradient(colors: [AppColor.accentSoft, AppColor.primary],
                                       startPoint: .leading, endPoint: .trailing)
                    )
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
        }
        .padding(14)
        .cardStyle()
    }

    // MARK: - TTS

    private func speak(_ d: AlmanacDetail) {
        let text = "农历\(d.day.lunarDisplay)。宜：\(d.yi.joined(separator: "，"))。忌：\(d.ji.joined(separator: "，"))。"
        SpeechService.shared.speak(text)
    }

    private func chineseNumber(_ value: Int) -> String {
        let digits = ["零", "一", "二", "三", "四", "五", "六", "七", "八", "九"]
        let units = ["", "十", "百", "千"]
        if value == 0 { return "零" }
        var result = ""
        var zeroPending = false
        let chars = Array(String(value))
        for (i, ch) in chars.enumerated() {
            let digit = Int(String(ch))!
            let unit = units[chars.count - 1 - i]
            if digit == 0 {
                zeroPending = !result.isEmpty
            } else {
                if zeroPending { result += "零"; zeroPending = false }
                result += digits[digit] + unit
            }
        }
        if result.hasPrefix("一十") { result.removeFirst() }
        return result
    }
}

// MARK: - 日期选择器（对齐 Android AlmanacDatePickerDialog）

/// 黄历页日期选择器：上方切换年月、下方按周排列当月日期。
struct DayPickerSheet: View {
    let initial: SolarDate
    let onPick: (SolarDate) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var year: Int
    @State private var month: Int

    init(initial: SolarDate, onPick: @escaping (SolarDate) -> Void) {
        self.initial = initial
        self.onPick = onPick
        _year = State(initialValue: initial.year)
        _month = State(initialValue: initial.month)
    }

    private var cells: [MonthCell] { LunarEngine.monthGrid(year, month, weekStart: .sunday) }

    var body: some View {
        VStack(spacing: 12) {
            HStack {
                Button {
                    if month == 1 { year -= 1; month = 12 } else { month -= 1 }
                } label: {
                    Text("‹").font(.system(size: 20)).foregroundStyle(AppColor.primary)
                        .frame(width: 40, height: 40)
                }
                Spacer()
                Text(String(format: "%d年%d月", year, month))
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(AppColor.textPrimary)
                Spacer()
                Button {
                    if month == 12 { year += 1; month = 1 } else { month += 1 }
                } label: {
                    Text("›").font(.system(size: 20)).foregroundStyle(AppColor.primary)
                        .frame(width: 40, height: 40)
                }
            }

            HStack(spacing: 0) {
                ForEach(["日", "一", "二", "三", "四", "五", "六"], id: \.self) { w in
                    Text(w)
                        .font(.system(size: 11))
                        .foregroundStyle(AppColor.textTertiary)
                        .frame(maxWidth: .infinity)
                }
            }

            let columns = Array(repeating: GridItem(.flexible(), spacing: 4), count: 7)
            LazyVGrid(columns: columns, spacing: 4) {
                ForEach(cells) { cell in
                    let selected = cell.info.date == initial
                    Button {
                        onPick(cell.info.date)
                        dismiss()
                    } label: {
                        Text("\(cell.info.date.day)")
                            .font(.system(size: 13))
                            .foregroundStyle(
                                selected ? .white :
                                    (cell.inCurrentMonth ? AppColor.textPrimary : AppColor.outOfMonth)
                            )
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(selected ? AppColor.primary : Color.clear)
                            .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
            }

            HStack {
                Button("取消") { dismiss() }
                    .foregroundStyle(AppColor.textSecondary)
                Spacer()
                Button("今天") {
                    onPick(.today)
                    dismiss()
                }
                .foregroundStyle(AppColor.primary)
            }
            .font(.system(size: 15))
        }
        .padding(20)
        .background(AppColor.cardBg)
        .presentationDetents([.medium])
    }
}

// MARK: - 共享组件

/// 简易流式布局（SwiftUI 没有内置 FlowLayout）。
struct FlowLayout: Layout {
    var spacing: CGFloat = 6
    var lineSpacing: CGFloat? = nil

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowHeight: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x + size.width > maxWidth, x > 0 {
                x = 0
                y += rowHeight + (lineSpacing ?? spacing)
                rowHeight = 0
            }
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: maxWidth == .infinity ? x : maxWidth, height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowHeight: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x + size.width > bounds.maxX, x > bounds.minX {
                x = bounds.minX
                y += rowHeight + (lineSpacing ?? spacing)
                rowHeight = 0
            }
            view.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}

/// 罗盘盘面：24 刻度 + 12 地支 + 中心八卦（点击进入罗盘页）。
struct CompassDial: View {
    private let zhi = ["子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥"]
    private let bagua = ["☰", "☱", "☲", "☳", "☴", "☵", "☶", "☷"]

    var body: some View {
        ZStack {
            Circle().stroke(AppColor.warmCardBorder, lineWidth: 1.5)
            Circle().stroke(AppColor.warmCardBorder, lineWidth: 1).padding(14)
            Circle().stroke(AppColor.warmCardBorder, lineWidth: 1).padding(48)
            ForEach(0..<24, id: \.self) { i in
                Rectangle()
                    .fill(AppColor.warmCardBorder)
                    .frame(width: 1, height: i % 6 == 0 ? 7 : 4)
                    .offset(y: -52)
                    .rotationEffect(.degrees(Double(i) * 15))
            }
            ForEach(Array(zhi.enumerated()), id: \.offset) { index, name in
                let rad = (Double(index) * 30.0 - 90.0) * .pi / 180
                Text(name)
                    .font(.system(size: 8))
                    .foregroundStyle(AppColor.textTertiary)
                    .offset(x: cos(rad) * 40, y: sin(rad) * 40)
            }
            ForEach(Array(bagua.enumerated()), id: \.offset) { index, name in
                let rad = (Double(index) * 45.0 - 90.0) * .pi / 180
                Text(name)
                    .font(.system(size: 8))
                    .foregroundStyle(AppColor.accent.opacity(0.45))
                    .offset(x: cos(rad) * 20, y: sin(rad) * 20)
            }
        }
    }
}

/// 系统 TTS 朗读。
final class SpeechService {
    static let shared = SpeechService()
    private let synthesizer = AVSpeechSynthesizer()

    func speak(_ text: String) {
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = AVSpeechSynthesisVoice(language: "zh-CN")
        utterance.rate = 0.45
        synthesizer.stopSpeaking(at: .immediate)
        synthesizer.speak(utterance)
    }
}
