import SwiftUI

/// 日期计算（对应 Android `DateCalcScreen` / 原版 `CalculateActivity`）。
///
/// 红底导航 + 白底三段 Tab（日期间隔 / 日期计算 / 阴阳转换），三个子页共用 20pt 内缩；
/// 日期选择复用官方风格 `DayPickerSheet`，结果可「新建」为日程。
struct DateCalcView: View {
    @Environment(\.dismiss) private var dismiss

    @State private var tab = 0

    // A · 日期间隔
    @State private var aStart = SolarDate.today
    @State private var aEnd = SolarDate.today
    @State private var aResult: String?
    @State private var aQueried = false

    // B · 日期计算（某日前后 N 天）
    @State private var bStart = SolarDate.today
    @State private var bDays = ""
    @State private var bForward = false
    @State private var bError = false
    @State private var bResult: DateCalcResult?
    @State private var showRangeAlert = false

    // C · 阴阳转换
    @State private var cDate = SolarDate.today
    @State private var cSolarToLunar = true
    @State private var cResult: YinYangResult?

    @State private var picker: DateCalcPickerTarget?
    @State private var adding: DateCalcAddTarget?

    private let red = Color(hex: 0xD03D3D)
    private let cardBorder = Color.black.opacity(0.133)

    var body: some View {
        VStack(spacing: 0) {
            navBar
            tabsBar
            ScrollView(showsIndicators: false) {
                VStack(spacing: 0) {
                    switch tab {
                    case 0: intervalPage
                    case 1: dateAddPage
                    default: yinYangPage
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 20)
            }
        }
        .background(AppColor.cardBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .sheet(item: $picker) { target in
            DayPickerSheet(initial: target.initial) { picked in
                applyPicked(picked, kind: target.kind)
                picker = nil
            }
        }
        .sheet(item: $adding) { target in
            NavigationStack { AddEntryView(initialDate: target.id) }
        }
        .alert("天数超过查询范围", isPresented: $showRangeAlert) {
            Button("知道了", role: .cancel) {}
        }
    }

    // MARK: - 外层

    private var navBar: some View {
        RedTopBar(height: 46) {
            ZStack {
                Text("日期计算")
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
        HStack(spacing: 0) {
            ForEach(Array(["日期间隔", "日期计算", "阴阳转换"].enumerated()), id: \.offset) { index, label in
                let selected = tab == index
                Button { tab = index } label: {
                    Text(label)
                        .font(.system(size: 16))
                        .foregroundStyle(selected ? .white : red)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .background(selected ? red : Color.clear)
                        .clipShape(tabShape(index))
                        .overlay(
                            tabShape(index)
                                .stroke(selected ? Color.clear : red, lineWidth: 0.5)
                        )
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 15)
        .frame(height: 45)
        .background(AppColor.cardBg)
    }

    private func tabShape(_ index: Int) -> UnevenRoundedRectangle {
        UnevenRoundedRectangle(
            topLeadingRadius: index == 0 ? 4 : 0,
            bottomLeadingRadius: index == 0 ? 4 : 0,
            bottomTrailingRadius: index == 2 ? 4 : 0,
            topTrailingRadius: index == 2 ? 4 : 0
        )
    }

    // MARK: - A · 日期间隔

    private var intervalPage: some View {
        VStack(spacing: 0) {
            pageTitle("查询两个日期的间隔天数")
            datePickRow("日期1", aStart, topMargin: 15) {
                picker = DateCalcPickerTarget(kind: 0, initial: aStart)
            }
            hairline
            datePickRow("日期2", aEnd, topMargin: 16.4) {
                picker = DateCalcPickerTarget(kind: 1, initial: aEnd)
            }
            hairline
            queryButton(topMargin: 38) {
                aQueried = true
                aResult = dateIntervalText(aStart, aEnd)
            }
            if let aResult {
                resultBox(aResult)
            }
        }
    }

    // MARK: - B · 日期计算

    private var dateAddPage: some View {
        VStack(spacing: 0) {
            pageTitle("某日期前后几天是什么日子")
            datePickRow("起始日", bStart, topMargin: 15) {
                picker = DateCalcPickerTarget(kind: 2, initial: bStart)
            }
            hairline
            HStack(spacing: 8) {
                Text("天数")
                    .font(.system(size: 16))
                    .foregroundStyle(AppColor.textTertiary)
                TextField("请输入", text: $bDays)
                    .font(.system(size: 16))
                    .foregroundStyle(AppColor.textPrimary)
                    .multilineTextAlignment(.trailing)
                    .keyboardType(.numberPad)
                    .onChange(of: bDays) { _, value in
                        bDays = String(value.filter(\.isNumber).prefix(5))
                        bError = false
                    }
            }
            .padding(.vertical, 12)
            if bError {
                Text("请输入天数")
                    .font(.system(size: 12))
                    .foregroundStyle(red)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            hairline
            HStack(spacing: 29) {
                Spacer()
                radioOption("向前", selected: bForward) { bForward = true }
                radioOption("向后", selected: !bForward) { bForward = false }
            }
            .padding(.top, 22.4)
            .padding(.bottom, 5)
            queryButton(topMargin: 34) {
                guard let n = Int(bDays), !bDays.isEmpty else {
                    bError = true
                    bResult = nil
                    return
                }
                let signed = bForward ? -n : n
                let target = bStart.plusDays(signed)
                guard (1901...2100).contains(target.year) else {
                    showRangeAlert = true
                    bResult = nil
                    return
                }
                bResult = DateCalcResult(
                    date: target,
                    offsetDays: signed,
                    detail: AlmanacRepository.shared.detailOf(target)
                )
            }
            if let result = bResult {
                calcResultCard(result)
            }
        }
    }

    private func calcResultCard(_ result: DateCalcResult) -> some View {
        let detail = result.detail
        let target = result.date
        return HStack(alignment: .top, spacing: 0) {
            VStack(spacing: 0) {
                Text(String(format: "%04d/%02d", target.year, target.month))
                    .font(.system(size: 14))
                    .foregroundStyle(Color(hex: 0x333333))
                Text("\(target.day)")
                    .font(.system(size: 50))
                    .foregroundStyle(Color(hex: 0x333333))
                Text("\(detail.day.ganzhi.year)\(detail.day.zodiac)年")
                    .font(.system(size: 13))
                    .foregroundStyle(Color(hex: 0x333333))
            }
            .padding(.leading, 17)
            .padding(.top, 14)

            Rectangle()
                .fill(Color(hex: 0xD8D8D8))
                .frame(width: 0.5)
                .padding(.leading, 9)
                .padding(.top, 14)
                .frame(maxHeight: .infinity)

            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 9) {
                    Text(detail.day.lunarDisplay)
                        .font(.system(size: 15))
                        .foregroundStyle(AppColor.textPrimary)
                    Text(result.offsetDays >= 0 ? "\(result.offsetDays)天后" : "\(-result.offsetDays)天前")
                        .font(.system(size: 12))
                        .foregroundStyle(Color(hex: 0x666666))
                }
                Text("\(detail.day.ganzhi.month)月  \(detail.day.ganzhi.day)日")
                    .font(.system(size: 15))
                    .foregroundStyle(AppColor.textPrimary)
                    .padding(.top, 9)
                Text("宜：" + (detail.yi.joined(separator: " ").isEmpty ? "暂无" : detail.yi.joined(separator: " ")))
                    .font(.system(size: 11))
                    .foregroundStyle(Color(hex: 0x666666))
                    .lineLimit(1)
                    .padding(.top, 9)
                    .padding(.trailing, 6.5)
                Text("忌：" + (detail.ji.joined(separator: " ").isEmpty ? "暂无" : detail.ji.joined(separator: " ")))
                    .font(.system(size: 11))
                    .foregroundStyle(Color(hex: 0x666666))
                    .lineLimit(1)
                    .padding(.top, 6)
                    .padding(.trailing, 6.5)
            }
            .padding(.leading, 9)
            .padding(.top, 14)
            .frame(maxWidth: .infinity, alignment: .leading)

            newButton {
                adding = DateCalcAddTarget(id: iso(target))
            }
            .padding(.trailing, 14)
            .padding(.leading, 6)
            .padding(.top, 40)
        }
        .padding(.bottom, 11)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 3, style: .continuous)
                .stroke(cardBorder, lineWidth: 0.5)
        )
        .padding(.top, 29)
    }

    // MARK: - C · 阴阳转换

    private var yinYangPage: some View {
        let lunar = LunarEngine.dayOf(cDate).lunar
        let value = cSolarToLunar
            ? String(format: "%04d年%02d月%02d日", cDate.year, cDate.month, cDate.day)
            : "\(lunar.year)年\(lunar.monthName)\(lunar.dayName)"
        return VStack(spacing: 0) {
            pageTitle("公历和农历相互转换")
            datePickRow("选择日期", cDate, topMargin: 15, value: value) {
                picker = DateCalcPickerTarget(kind: 3, initial: cDate)
            }
            hairline
            HStack(spacing: 29) {
                Spacer()
                radioOption("公历转农历", selected: cSolarToLunar) { cSolarToLunar = true }
                radioOption("农历转公历", selected: !cSolarToLunar) { cSolarToLunar = false }
            }
            .padding(.top, 25)
            .padding(.bottom, 5)
            queryButton(topMargin: 38) {
                let info = LunarEngine.dayOf(cDate)
                let week = LunarEngine.weekNames[info.date.dayOfWeek % 7]
                let text = cSolarToLunar
                    ? "\(info.lunar.year)年\(info.lunar.monthName)\(info.lunar.dayName)"
                    : String(format: "%04d年%02d月%02d日", cDate.year, cDate.month, cDate.day)
                cResult = YinYangResult(week: week, text: text)
            }
            if let cResult {
                HStack(alignment: .center, spacing: 0) {
                    VStack(alignment: .leading, spacing: 9) {
                        Text(cResult.week)
                            .font(.system(size: 17))
                            .foregroundStyle(Color(hex: 0x333333))
                        Text(cResult.text)
                            .font(.system(size: 17))
                            .foregroundStyle(Color(hex: 0x333333))
                    }
                    .padding(.leading, 14)
                    .padding(.vertical, 14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    newButton {
                        adding = DateCalcAddTarget(id: iso(cDate))
                    }
                    .padding(.trailing, 14)
                }
                .background(AppColor.cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 3, style: .continuous)
                        .stroke(cardBorder, lineWidth: 0.5)
                )
                .padding(.top, 33)
            }
        }
    }

    // MARK: - 基础组件

    private func pageTitle(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 17))
            .foregroundStyle(AppColor.textPrimary)
            .frame(maxWidth: .infinity)
            .multilineTextAlignment(.center)
            .offset(y: -1.4)
    }

    private func datePickRow(
        _ label: String,
        _ date: SolarDate,
        topMargin: CGFloat,
        value: String? = nil,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 0) {
                Text(label)
                    .font(.system(size: 16))
                    .foregroundStyle(AppColor.textTertiary)
                Spacer()
                Text(value ?? String(format: "%04d年%02d月%02d日", date.year, date.month, date.day))
                    .font(.system(size: 17))
                    .foregroundStyle(AppColor.textPrimary)
                ApkIconView(.rowArrow, size: 13)
                    .opacity(0.63)
                    .padding(.leading, 5)
            }
            .padding(.top, topMargin + 9.7)
            .padding(.bottom, 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var hairline: some View {
        Rectangle()
            .fill(Color(hex: 0xF0F0F0))
            .frame(height: 0.5)
    }

    private func queryButton(topMargin: CGFloat, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text("查询")
                .font(.system(size: 16))
                .foregroundStyle(.white)
                .frame(width: 200, height: 48)
                .background(red)
                .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
        }
        .buttonStyle(.plain)
        .padding(.top, topMargin + 0.3)
    }

    private func resultBox(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 20))
            .foregroundStyle(AppColor.textPrimary)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(18)
            .background(AppColor.cardBg)
            .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 3, style: .continuous)
                    .stroke(cardBorder, lineWidth: 0.5)
            )
            .padding(.top, 29)
    }

    private func radioOption(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Image(selected ? "icon_box_filled" : "icon_box")
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 13, height: 13)
                Text(label)
                    .font(.system(size: 16))
                    .foregroundStyle(Color(hex: 0x333333))
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func newButton(action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text("新建")
                .font(.system(size: 15))
                .foregroundStyle(red)
                .frame(width: 56, height: 29)
                .overlay(
                    RoundedRectangle(cornerRadius: 4, style: .continuous)
                        .stroke(red, lineWidth: 2)
                )
        }
        .buttonStyle(.plain)
    }

    // MARK: - 逻辑

    private func applyPicked(_ picked: SolarDate, kind: Int) {
        switch kind {
        case 0:
            aStart = picked
            if aQueried { aResult = dateIntervalText(aStart, aEnd) }
        case 1:
            aEnd = picked
            if aQueried { aResult = dateIntervalText(aStart, aEnd) }
        case 2:
            bStart = picked
        default:
            cDate = picked
        }
    }

    private func iso(_ date: SolarDate) -> String {
        String(format: "%04d-%02d-%02d", date.year, date.month, date.day)
    }
}

// MARK: - 结果模型

private struct DateCalcResult {
    let date: SolarDate
    let offsetDays: Int
    let detail: AlmanacDetail
}

private struct YinYangResult {
    let week: String
    let text: String
}

private struct DateCalcPickerTarget: Identifiable {
    let id = UUID()
    let kind: Int
    let initial: SolarDate
}

private struct DateCalcAddTarget: Identifiable {
    let id: String
}

// MARK: - 间隔文案（逐字对齐 Android `a.p()`）

private func anniversary(_ e: SolarDate, year: Int) -> SolarDate {
    if e.month == 2 && e.day == 29 && !SolarDate.isLeapYear(year) {
        return SolarDate(year, 3, 1)
    }
    return SolarDate(year, e.month, e.day)
}

func dateIntervalText(_ a: SolarDate, _ b: SolarDate) -> String {
    let e = a <= b ? a : b
    let l = a <= b ? b : a
    let days = l.epochDay - e.epochDay
    let yd = l.year - e.year
    if yd == 0 { return "间隔 \(days) 天" }
    if yd == 1 {
        if l.month < e.month || (l.month == e.month && l.day <= e.day) {
            return "间隔 \(days) 天"
        }
        let rem = l.epochDay - anniversary(e, year: l.year).epochDay
        return "间隔 \(days) 天   1年零\(rem)天"
    }
    if l.month < e.month || (l.month == e.month && l.day < e.day) {
        let rem = l.epochDay - anniversary(e, year: l.year - 1).epochDay
        return "间隔 \(days) 天   \(yd - 1)年零\(rem)天"
    }
    if l.month == e.month && l.day == e.day {
        return "间隔 \(days) 天   \(yd)年"
    }
    let rem = l.epochDay - anniversary(e, year: l.year).epochDay
    return "间隔 \(days) 天   \(yd)年零\(rem)天"
}

/// 红底顶栏「宜 | 忌」双 Tab → 6 组事项（热门/婚姻/生活/工商/建筑/祭祀）→ 点格子进三级择吉结果页。
struct AuspiciousView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var isYi = true

    private struct Group {
        let title: String
        let icon: String
        let items: [String]
    }

    private let groups: [Group] = [
        Group(title: "热门", icon: "icon_remen",
              items: ["嫁娶", "入宅", "会亲友", "开市", "出行", "订盟", "置产", "盖屋", "祈福"]),
        Group(title: "婚姻", icon: "icon_hunyin",
              items: ["嫁娶", "纳采", "纳婿", "安床", "问名", "合帐"]),
        Group(title: "生活", icon: "icon_shenghuo",
              items: ["会亲友", "出行", "扫舍", "入学", "理发", "习艺", "伐木", "栽种",
                      "求医", "探病", "针灸", "移徙"]),
        Group(title: "工商", icon: "icon_gongshang",
              items: ["开市", "开仓", "出货财", "赴任", "订盟", "纳财", "立券", "交易", "置产"]),
        Group(title: "建筑", icon: "icon_jianzhu",
              items: ["入宅", "盖屋", "开渠", "动土", "作灶", "造仓", "作梁", "上梁", "掘井"]),
        Group(title: "祭祀", icon: "icon_jisi",
              items: ["祭祀", "求嗣", "开光", "祈福", "入殓", "安葬", "安香", "修坟", "行丧"]),
    ]

    private let gold = Color(hex: 0x9B6A31)

    var body: some View {
        VStack(spacing: 0) {
            topBar
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(groups, id: \.title) { group in
                        HStack(spacing: 8) {
                            Image(group.icon)
                                .resizable()
                                .interpolation(.high)
                                .aspectRatio(contentMode: .fit)
                                .frame(width: 17, height: 17)
                            Text(group.title)
                                .font(.system(size: 20, weight: .bold))
                                .foregroundStyle(gold)
                                .offset(y: -2)
                        }
                        .padding(.leading, 15)
                        .padding(.trailing, 15)
                        .padding(.top, 15)
                        .padding(.bottom, 9.7)

                        ForEach(Array(stride(from: 0, to: group.items.count, by: 3)), id: \.self) { start in
                            HStack(spacing: 15) {
                                ForEach(Array(group.items[start..<min(start + 3, group.items.count)]), id: \.self) { item in
                                    NavigationLink(value: AppRoute.chooseDay(item, isYi)) {
                                        cell(item)
                                    }
                                    .buttonStyle(.plain)
                                    .frame(maxWidth: .infinity)
                                }
                                if start + 3 > group.items.count {
                                    ForEach(0..<(3 - (group.items.count - start)), id: \.self) { _ in
                                        Spacer().frame(maxWidth: .infinity)
                                    }
                                }
                            }
                            .padding(.horizontal, 15)
                            .frame(height: 41)
                            Spacer().frame(height: 10)
                        }
                    }
                    Spacer().frame(height: 10)
                }
                .padding(.bottom, 80)
            }
        }
        .background(Color(hex: 0xF7F5EF))
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
    }

    private var topBar: some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            ZStack {
                HStack(spacing: 0) {
                    tab("宜", selected: isYi) { isYi = true }
                    tab("忌", selected: !isYi) { isYi = false }
                }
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

    private func tab(_ text: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack {
                Spacer()
                Text(text)
                    .font(.system(size: selected ? 18 : 16))
                    .foregroundStyle(selected ? .white : .white.opacity(0.8))
                Spacer()
                Rectangle()
                    .fill(selected ? Color.white : .clear)
                    .frame(width: 15, height: 2)
                    .padding(.bottom, 4)
            }
            .frame(width: 45, height: 46)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func cell(_ item: String) -> some View {
        ZStack {
            Image("yiji_img_kuang")
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fill)
            Text(item)
                .font(.system(size: 18))
                .foregroundStyle(gold)
                .offset(x: -0.57, y: -1.1)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 41)
        .contentShape(Rectangle())
    }
}
