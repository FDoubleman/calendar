import SwiftUI

/// 择吉结果三级页（对应 Android `ChooseDayScreen` / 原版 `ChooseDayActivity`）。
///
/// 红底导航（返回 + 「宜嫁娶」+ 分享）→ 白底区间条（开始/结束 + 只看周末）→
/// 词条解释与命中天数 → 结果卡片列表（点卡片进黄历、右下角加号加日程）。
struct ChooseDayView: View {
    let term: String
    let isYi: Bool

    @Environment(\.dismiss) private var dismiss
    @State private var start = SolarDate.today
    @State private var end = ChooseDayEngine.defaultEnd(for: .today)
    @State private var weekendOnly = false
    @State private var results: [ChooseDayResult] = []
    @State private var picking: Int?
    @State private var showPicker = false
    @State private var rangeError: String?
    @State private var adding: AddDate?

    private var prefix: String { isYi ? "宜" : "忌" }
    private var queryKey: String {
        "\(start.epochDay)-\(end.epochDay)-\(term)-\(isYi)-\(weekendOnly)"
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar
            rangeCard
            ScrollView(showsIndicators: false) {
                LazyVStack(spacing: 0) {
                    header
                    ForEach(results) { result in
                        resultCard(result)
                    }
                    Spacer().frame(height: 12)
                }
            }
            .background(Color(hex: 0xF7F7F7))
        }
        .background(Color(hex: 0xF7F7F7))
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .task(id: queryKey) {
            results = ChooseDayEngine.results(
                term: term, isYi: isYi, start: start, end: end, weekendOnly: weekendOnly
            )
        }
        .sheet(isPresented: $showPicker) {
            DayPickerSheet(initial: picking == 1 ? end : start) { picked in
                showPicker = false
                applyPicked(picked)
            }
        }
        .sheet(item: $adding) { target in
            NavigationStack { AddEntryView(initialDate: target.id) }
        }
        .alert("提示", isPresented: Binding(
            get: { rangeError != nil },
            set: { if !$0 { rangeError = nil } }
        )) {
            Button("知道了", role: .cancel) { rangeError = nil }
        } message: {
            Text(rangeError ?? "")
        }
    }

    // MARK: - 顶栏

    private var topBar: some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            ZStack {
                Text(prefix + term)
                    .font(.system(size: 20))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                HStack {
                    Button { dismiss() } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 18, weight: .medium))
                            .foregroundStyle(.white)
                            .frame(width: 40, height: 40)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    Spacer()
                    ShareLink(item: shareText) {
                        HStack(spacing: 4) {
                            ApkIconView(.share, size: 24)
                            Text("分享").font(.system(size: 15)).foregroundStyle(.white)
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private var shareText: String {
        "近期\(prefix)\(term)的日子（\(rangeText(start)) 至 \(rangeText(end))）共 \(results.count) 天\n—— 来自「万年历」"
    }

    // MARK: - 区间条

    private var rangeCard: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                VStack(spacing: 0) {
                    rangeRow(label: "开始", date: start) { picking = 0; showPicker = true }
                    Rectangle().fill(Color(hex: 0xDEDEDE)).frame(height: 0.5)
                        .padding(.leading, 15)
                    rangeRow(label: "结束", date: end) { picking = 1; showPicker = true }
                }
                Rectangle().fill(Color(hex: 0xDEDEDE)).frame(width: 0.5, height: 100)
                Button { weekendOnly.toggle() } label: {
                    VStack(spacing: 8) {
                        Image(weekendOnly ? "check_true" : "check_false")
                            .resizable()
                            .interpolation(.high)
                            .aspectRatio(contentMode: .fit)
                            .frame(width: 56, height: 32)
                        Text("只看周末").font(.system(size: 16)).foregroundStyle(Color(hex: 0x888888))
                    }
                    .frame(width: 110, height: 100)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            .background(AppColor.cardBg)
            Rectangle().fill(Color(hex: 0xDEDEDE)).frame(height: 0.5)
        }
    }

    private func rangeRow(label: String, date: SolarDate, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Text(label).font(.system(size: 16)).foregroundStyle(Color(hex: 0xF5521F))
                Text(rangeText(date))
                    .font(.system(size: 16))
                    .foregroundStyle(Color(hex: 0x222222))
                    .lineLimit(2)
                Spacer()
            }
            .padding(.leading, 15)
            .frame(height: 50)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    // MARK: - 说明

    private var header: some View {
        VStack(spacing: 8) {
            Text("\(term)：\(AlmanacRepository.shared.explain(term) ?? "暂无解释")")
                .font(.system(size: 16))
                .foregroundStyle(Color(hex: 0x222222))
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 15)
                .padding(.top, 15)
            HStack(spacing: 4) {
                Text(results.isEmpty ? "近期没有\(prefix)\(term)的日子" : "近期\(prefix)\(term)的日子共有")
                    .font(.system(size: 16))
                    .foregroundStyle(Color(hex: 0x888888))
                if !results.isEmpty {
                    Text("\(results.count)")
                        .font(.system(size: 24, design: .monospaced))
                        .foregroundStyle(Color(hex: 0xF5521F))
                    Text("天")
                        .font(.system(size: 16))
                        .foregroundStyle(Color(hex: 0x888888))
                }
            }
            .padding(.top, 8)
            .padding(.bottom, 14)
        }
        .frame(maxWidth: .infinity)
        .background(AppColor.cardBg)
    }

    // MARK: - 结果卡

    private func resultCard(_ result: ChooseDayResult) -> some View {
        let date = result.date
        let detail = result.detail
        let weekend = date.dayOfWeek >= 6
        let accent = Color(hex: 0xF5521F)
        let dayColor = weekend ? accent : Color(hex: 0x222222)
        return HStack(spacing: 0) {
            VStack(spacing: 2) {
                Text(String(format: "%d.%02d", date.year, date.month))
                    .font(.system(size: 14))
                    .foregroundStyle(weekend ? accent : Color(hex: 0x333333))
                Text(String(format: "%02d", date.day))
                    .font(.system(size: 36))
                    .foregroundStyle(dayColor)
                Text(detail.day.weekName)
                    .font(.system(size: 14))
                    .foregroundStyle(weekend ? accent : Color(hex: 0x888888))
            }
            .frame(width: 62)
            Rectangle().fill(accent).frame(width: 0.5, height: 86)
                .padding(.horizontal, 15)
            VStack(alignment: .leading, spacing: 2) {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(detail.day.lunarDisplay)
                            .font(.system(size: 15)).foregroundStyle(Color(hex: 0x222222))
                        Text("\(detail.day.ganzhi.year)年 \(detail.day.ganzhi.month)月 \(detail.day.ganzhi.day)日[属\(detail.day.zodiac)]")
                            .font(.system(size: 15)).foregroundStyle(Color(hex: 0x222222))
                            .lineLimit(1)
                        Text("值神：\(detail.zhiShen)    十二神：\(detail.jianChuDay)")
                            .font(.system(size: 15)).foregroundStyle(Color(hex: 0x666666))
                            .padding(.top, 4)
                        Text("星宿：\(detail.xingXiu)")
                            .font(.system(size: 15)).foregroundStyle(Color(hex: 0x666666))
                    }
                    Spacer(minLength: 4)
                    Text(relativeDay(date))
                        .font(.system(size: 14))
                        .foregroundStyle(Color(hex: 0x999999))
                }
                HStack {
                    Spacer()
                    Button {
                        adding = AddDate(id: iso(date))
                    } label: {
                        Image("icon_yiji_add")
                            .resizable()
                            .interpolation(.high)
                            .aspectRatio(contentMode: .fit)
                            .frame(width: 18, height: 18)
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("chooseDay.add")
                }
                .padding(.top, 4)
            }
        }
        .padding(15)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 3, style: .continuous)
                .stroke(accent, lineWidth: 0.5)
        )
        .padding(.horizontal, 6)
        .padding(.top, 8)
        .contentShape(Rectangle())
        .onTapGesture {
            AppRouter.shared.openAlmanac(date: date)
        }
    }

    // MARK: - 逻辑

    private func applyPicked(_ picked: SolarDate) {
        if picking == 1 {
            if let error = ChooseDayEngine.validateEnd(picked, start: start) {
                rangeError = error
            } else {
                end = picked
            }
        } else {
            start = picked
            end = ChooseDayEngine.defaultEnd(for: picked)
        }
        picking = nil
    }

    private func relativeDay(_ date: SolarDate) -> String {
        let diff = date.epochDay - SolarDate.today.epochDay
        switch diff {
        case ..<0: return ""
        case 0: return "今天"
        case 1: return "明天"
        default: return "\(diff)天后"
        }
    }

    private func rangeText(_ date: SolarDate) -> String {
        let info = LunarEngine.dayOf(date)
        return String(format: "%04d.%02d.%02d %@ %@", date.year, date.month, date.day,
                      info.weekName, info.lunarDisplay)
    }

    private func iso(_ date: SolarDate) -> String {
        String(format: "%04d-%02d-%02d", date.year, date.month, date.day)
    }
}

// MARK: - 辅助

private struct AddDate: Identifiable {
    let id: String
}
