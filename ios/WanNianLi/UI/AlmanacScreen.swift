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
                dateTitleRow(d)
                bigLunarRow(d)
                yiJiCard(d)
                listenBar(d)
                huangDiCard(d)
                expandMoreCard(d)
            }
            .padding(.horizontal, 12)
            .padding(.top, 10)
            .padding(.bottom, 90)
        }
    }

    /// 日期行：「2026年11月28日 ⌄」居中 + 右侧「今」（非今日才显示，对齐官方 btn_jin）。
    private func dateTitleRow(_ d: AlmanacDetail) -> some View {
        ZStack {
            Button {
                showDayPicker = true
            } label: {
                HStack(spacing: 2) {
                    Text(String(format: "%d年%02d月%02d日", d.day.date.year, d.day.date.month, d.day.date.day))
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(AppColor.textPrimary)
                    Text("⌄").font(.system(size: 12)).foregroundStyle(AppColor.textTertiary)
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
                        Text("今")
                            .font(.system(size: 13))
                            .foregroundStyle(AppColor.primary)
                            .frame(width: 26, height: 26)
                            .overlay(Circle().stroke(AppColor.primary, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                    .padding(.trailing, 10)
                }
            }
        }
        .padding(.top, 4)
    }

    /// 大字农历 + 左右翻日箭头（官方 img_pre_date / img_next_date）+ 节气角标。
    private func bigLunarRow(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 4) {
            HStack(spacing: 14) {
                dayArrow("‹") { shiftDay(-1) }
                VStack(spacing: 2) {
                    Text(Calligraphy.text(d.day.lunarDisplay))
                        .font(Calligraphy.font(40))
                        .foregroundStyle(AppColor.accentSoft)
                    if let term = d.day.solarTerm {
                        Text(term)
                            .font(.system(size: 11))
                            .foregroundStyle(AppColor.solarTermRed)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 1)
                            .background(AppColor.solarTermRed.opacity(0.1))
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                    }
                }
                dayArrow("›") { shiftDay(1) }
            }
            Text(String(format: "%@年 %@月 %@日［属%@］ %@ 第%d周",
                        d.day.ganzhi.year, d.day.ganzhi.month, d.day.ganzhi.day,
                        d.day.zodiac, d.day.weekName, d.day.weekOfYear))
                .font(.system(size: 13))
                .foregroundStyle(AppColor.textPrimary)
        }
        .padding(.vertical, 2)
    }

    private func dayArrow(_ text: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text)
                .font(.system(size: 22))
                .foregroundStyle(AppColor.accentSoft.opacity(0.6))
                .frame(width: 34, height: 34)
        }
        .buttonStyle(.plain)
    }

    private func shiftDay(_ n: Int) {
        let next = date.plusDays(n)
        date = min(max(next, LunarEngine.minDate), LunarEngine.maxDate)
        appSelection.select(date)
    }

    // MARK: - 宜忌

    private func yiJiCard(_ d: AlmanacDetail) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top) {
                ApkIconView(.yiBadge)
                chips(d.yi, color: AppColor.yiGreen, bg: AppColor.yiBg)
                Spacer(minLength: 8)
                // 官方 ll_jiri_search：日程（select_day_query）+ 问问（almanac_test_jiXon）
                VStack(spacing: 8) {
                    NavigationLink(value: AppRoute.schedule(isoDate(d.day.date))) {
                        pillLabel("日程", color: AppColor.jiRed, bg: AppColor.jiBg)
                    }
                    .buttonStyle(.plain)
                    Button {
                        page = 1
                    } label: {
                        pillLabel("问问", color: Color(hex: 0x8A6D3B), bg: AppColor.warmCardBg)
                    }
                    .buttonStyle(.plain)
                }
            }
            HStack(alignment: .top) {
                ApkIconView(.jiBadge)
                chips(d.ji, color: AppColor.jiRed, bg: AppColor.jiBg)
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func isoDate(_ d: SolarDate) -> String {
        String(format: "%04d-%02d-%02d", d.year, d.month, d.day)
    }

    private func pillLabel(_ title: String, color: Color, bg: Color) -> some View {
        Text(title)
            .font(.system(size: 12))
            .foregroundStyle(color)
            .frame(width: 56)
            .padding(.vertical, 5)
            .background(bg)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(color.opacity(0.5), lineWidth: 0.8))
    }

    private func chips(_ terms: [String], color: Color, bg: Color) -> some View {
        FlowLayout(spacing: 6) {
            ForEach(terms, id: \.self) { term in
                Button {
                    explaining = term
                } label: {
                    Text(term)
                        .font(.system(size: 14))
                        .foregroundStyle(color)
                        .padding(.horizontal, 11)
                        .padding(.vertical, 6)
                        .background(bg)
                        .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 6, style: .continuous)
                                .stroke(color.opacity(0.45), lineWidth: 0.8)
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
            HStack(spacing: 8) {
                ApkIconView(.play)
                Text("今日宜忌，点击收听")
                    .font(.system(size: 14))
                    .foregroundStyle(.white)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 11)
            .background(
                LinearGradient(colors: [Color(hex: 0xE8863C), Color(hex: 0xE0702E)],
                               startPoint: .leading, endPoint: .trailing)
            )
            .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    // MARK: - 黄历大卡（官方 huangli_guide）

    private func huangDiCard(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 10) {
            Text("黄帝纪元" + chineseNumber(d.huangDiYear) + "年")
                .font(.system(size: 16, weight: .medium))
                .foregroundStyle(AppColor.textPrimary)

            HStack(alignment: .top, spacing: 0) {
                quad("五行", d.wuxing)
                quad("值神", d.zhiShen)
                quad("冲煞", d.chongSha)
                quad("星宿", d.xingXiu)
            }

            divider
            compassSection(d)
            divider
            detailColumns(d)
            divider
            shichenSection(d)
            divider

            // 官方 ll_almanac_fanyi：📖 查看白话文
            NavigationLink(value: AppRoute.baihua(d.day.date)) {
                HStack(spacing: 6) {
                    ApkIconView(.baihuaBook)
                    Text("查看白话文")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(AppColor.accentSoft)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 4)
            }
            .buttonStyle(.plain)
        }
        .padding(14)
        .cardStyle()
    }

    private var divider: some View {
        Divider().overlay(AppColor.divider)
    }

    private func quad(_ title: String, _ value: String) -> some View {
        VStack(spacing: 5) {
            Text(title).font(.system(size: 14)).foregroundStyle(AppColor.accent)
            Text(value).font(.system(size: 13)).foregroundStyle(AppColor.textPrimary).lineLimit(2)
                .minimumScaleFactor(0.85).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 58)
        .frame(maxHeight: .infinity)
    }

    /// 方位区：财神/喜神 | 罗盘图 | 福神/阳贵（对齐 Android `AlmanacOfficialPage` 的 74dp 三列）。
    private func compassSection(_ d: AlmanacDetail) -> some View {
        HStack(spacing: 0) {
            VStack(spacing: 0) {
                dirItem("财神", d.directions.caiShen)
                hairline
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
                hairline
                dirItem("阳贵", d.directions.yangGui)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .frame(height: 74)
    }

    private func dirItem(_ name: String, _ value: String) -> some View {
        HStack(spacing: 5) {
            Text(name).font(.system(size: 12)).foregroundStyle(Color(hex: 0xC28237))
            Text(value).font(.system(size: 13, weight: .medium)).foregroundStyle(AppColor.accentSoft)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var hairline: some View {
        Rectangle().fill(AppColor.divider).frame(height: 0.5)
    }

    /// 三列明细：胎神+吉神宜趋 | 彭祖百忌 | 建除十二神+凶神宜忌（Android 163dp，列内 59/104 配比）。
    private func detailColumns(_ d: AlmanacDetail) -> some View {
        HStack(alignment: .top, spacing: 0) {
            VStack(spacing: 0) {
                detailBlock("今日胎神", d.taiShen, lines: 1)
                    .frame(maxHeight: .infinity)
                hairline
                detailBlock("吉神宜趋", d.jiShen.joined(separator: " "), lines: 2)
                    .frame(maxHeight: .infinity)
            }
            .frame(maxWidth: .infinity)
            vLineFull
            VStack(spacing: 0) {
                detailBlock("彭祖百忌", d.pengZu.split(separator: " ").joined(separator: "\n"), lines: 4)
                    .frame(maxHeight: .infinity)
            }
            .frame(maxWidth: .infinity)
            vLineFull
            VStack(spacing: 0) {
                detailBlock("建除十二神", d.jianChuDay, lines: 1)
                    .frame(maxHeight: .infinity)
                hairline
                detailBlock("凶神宜忌", d.xiongShen.joined(separator: " "), lines: 2)
                    .frame(maxHeight: .infinity)
            }
            .frame(maxWidth: .infinity)
        }
        .frame(height: 163)
        .padding(.top, 0.71)
    }

    private var vLine: some View {
        Rectangle().fill(AppColor.divider).frame(width: 0.5).frame(maxHeight: .infinity)
    }

    private var vLineFull: some View {
        Rectangle().fill(AppColor.divider).frame(width: 0.5)
    }

    private func detailBlock(_ title: String, _ value: String, lines: Int = 1) -> some View {
        VStack(spacing: 4) {
            Text(title).font(.system(size: 12)).foregroundStyle(AppColor.accent)
            Text(value)
                .font(.system(size: 12))
                .foregroundStyle(AppColor.textPrimary)
                .multilineTextAlignment(.center)
                .lineSpacing(4)
                .lineLimit(lines)
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 4)
    }

    /// 时辰宜忌：官方三段式 12 列（干 / 支 / 吉凶）。
    private func shichenSection(_ d: AlmanacDetail) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .top, spacing: 8) {
                VStack(alignment: .leading, spacing: 0) {
                    Text("时辰").font(.system(size: 13)).foregroundStyle(AppColor.accent)
                    Text("宜忌").font(.system(size: 13)).foregroundStyle(AppColor.accent)
                }
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 4) {
                        ForEach(d.shichen) { row in
                            shichenColumn(row)
                        }
                    }
                }
            }
            NavigationLink(value: AppRoute.shichen(d.day.date)) {
                HStack {
                    Spacer()
                    Text("点击查看十二时辰详情 ›")
                        .font(.system(size: 10))
                        .foregroundStyle(AppColor.textTertiary)
                }
            }
            .buttonStyle(.plain)
        }
        .padding(.vertical, 2)
    }

    private func shichenColumn(_ row: ShichenRow) -> some View {
        let gan = String(row.ganzhi.prefix(1))
        let zhi = String(row.ganzhi.suffix(1))
        return VStack(spacing: 2) {
            Text(gan).font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
            Text(zhi).font(.system(size: 14, weight: .medium)).foregroundStyle(AppColor.textPrimary)
            Text(row.lucky ? "吉" : "凶")
                .font(.system(size: 11))
                .foregroundStyle(row.lucky ? AppColor.yiGreen : AppColor.jiRed)
        }
        .frame(width: 40)
        .padding(.vertical, 6)
        .background(row.lucky ? AppColor.yiBg : Color.clear)
        .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))
    }

    /// 「点击查看更多 / 收起更多」→ 每日黄历指南（收听 / 挑日子 / 查吉日）。
    private func expandMoreCard(_ d: AlmanacDetail) -> some View {
        VStack(spacing: 10) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) { expandedMore.toggle() }
            } label: {
                HStack(spacing: 6) {
                    Text(expandedMore ? "收起更多" : "点击查看更多")
                        .font(.system(size: 13))
                        .foregroundStyle(AppColor.textSecondary)
                    Text(expandedMore ? "⌃" : "⌄")
                        .font(.system(size: 12))
                        .foregroundStyle(AppColor.textTertiary)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 2)
            }
            .buttonStyle(.plain)

            if expandedMore {
                divider
                VStack(alignment: .leading, spacing: 10) {
                    Text("每日黄历指南")
                        .font(.system(size: 14, weight: .medium))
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
            }
        }
        .padding(14)
        .cardStyle()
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

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowHeight: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x + size.width > maxWidth, x > 0 {
                x = 0
                y += rowHeight + spacing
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
                y += rowHeight + spacing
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
