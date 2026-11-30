import SwiftUI

/// 日期计算（对应 Android `DateCalcScreen`）：公历⇄农历、日期间隔、N 天后。
struct DateCalcView: View {
    @State private var mode = 0
    @State private var y1 = String(SolarDate.today.year)
    @State private var m1 = String(SolarDate.today.month)
    @State private var d1 = String(SolarDate.today.day)
    @State private var y2 = String(SolarDate.today.year)
    @State private var m2 = String(SolarDate.today.month)
    @State private var d2 = String(SolarDate.today.day)
    @State private var offset = "100"
    @State private var isLeap = false

    private let today = SolarDate.today

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(spacing: 10) {
                Picker("模式", selection: $mode) {
                    Text("公历转农历").tag(0)
                    Text("农历转公历").tag(1)
                    Text("日期间隔").tag(2)
                }
                .pickerStyle(.segmented)

                if mode == 0 { solarToLunar } else if mode == 1 { lunarToSolar } else { interval }
            }
            .padding(12)
            .padding(.bottom, 80)
        }
        .background(AppColor.pageBg)
        .navigationTitle("日期计算")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func fields(_ y: Binding<String>, _ m: Binding<String>, _ d: Binding<String>, title: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title).font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
            HStack(spacing: 8) {
                numField("年", y)
                numField("月", m)
                numField("日", d)
            }
        }
    }

    private func numField(_ label: String, _ value: Binding<String>) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
            TextField("", text: value)
                .keyboardType(.numberPad)
                .textFieldStyle(.roundedBorder)
        }
    }

    private var solarToLunar: some View {
        VStack(alignment: .leading, spacing: 12) {
            fields($y1, $m1, $d1, title: "输入公历日期")
            let date = makeDate(y1, m1, d1)
            if let date, date >= LunarEngine.minDate, date <= LunarEngine.maxDate {
                let info = LunarEngine.dayOf(date)
                resultRow("公历", "\(date.year)年\(date.month)月\(date.day)日 \(info.weekName)")
                resultRow("农历", info.lunar.displayName)
                resultRow("干支", "\(info.ganzhi.year)年 \(info.ganzhi.month)月 \(info.ganzhi.day)日")
                resultRow("生肖", "\(info.zodiac)年")
                resultRow("节气", info.solarTerm ?? "—")
                resultRow("时令", SeasonalPeriods.labelOf(date) ?? "—")
                resultRow("周次", "第\(info.weekOfYear)周")
            } else {
                Text("请输入 1900-01-31 至 2101-12-31 之间的合法日期")
                    .font(.system(size: 12)).foregroundStyle(AppColor.jiRed)
            }
        }
        .padding(14)
        .cardStyle()
    }

    private var lunarToSolar: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("输入农历日期").font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
            HStack(spacing: 8) {
                numField("年", $y1)
                numField("月", $m1)
                numField("日", $d1)
            }
            Toggle("闰月", isOn: $isLeap).font(.system(size: 12))
            if let y = Int(y1), (1900...2101).contains(y) {
                let leap = LunarEngine.leapMonth(y)
                Text(leap == 0 ? "该年无闰月" : "该年闰\(LunarEngine.monthNames[leap - 1])")
                    .font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
            }
            if let y = Int(y1), let m = Int(m1), let d = Int(d1),
               let solar = LunarEngine.lunarToSolar(y, m, d, isLeapMonth: isLeap) {
                let info = LunarEngine.dayOf(solar)
                resultRow("公历", "\(solar.year)年\(solar.month)月\(solar.day)日 \(info.weekName)")
                resultRow("干支", "\(info.ganzhi.year)年 \(info.ganzhi.month)月 \(info.ganzhi.day)日")
                resultRow("节气", info.solarTerm ?? "—")
                resultRow("距今天", "\(solar.epochDay - today.epochDay) 天")
            } else {
                Text("请输入合法的农历日期").font(.system(size: 12)).foregroundStyle(AppColor.jiRed)
            }
        }
        .padding(14)
        .cardStyle()
    }

    private var interval: some View {
        VStack(alignment: .leading, spacing: 12) {
            fields($y1, $m1, $d1, title: "开始日期")
            fields($y2, $m2, $d2, title: "结束日期")

            if let a = makeDate(y1, m1, d1), let b = makeDate(y2, m2, d2) {
                let days = b.epochDay - a.epochDay
                resultRow("相隔", "\(abs(days)) 天")
                resultRow("约", "\(abs(days) / 7) 周 \(abs(days) % 7) 天")
                if a >= LunarEngine.minDate && b >= LunarEngine.minDate {
                    resultRow("起", "\(a)（\(LunarEngine.dayOf(a).lunar.displayName)）")
                    resultRow("止", "\(b)（\(LunarEngine.dayOf(b).lunar.displayName)）")
                }
                HStack(spacing: 8) {
                    numField("N", $offset)
                    Text("天后").font(.system(size: 12))
                }
                if let n = Int(offset) {
                    let target = a.plusDays(n)
                    if target >= LunarEngine.minDate && target <= LunarEngine.maxDate {
                        resultRow("\(n) 天后", "\(target.year)年\(target.month)月\(target.day)日（\(LunarEngine.dayOf(target).lunar.displayName)）")
                    }
                }
            } else {
                Text("请输入两个合法日期").font(.system(size: 12)).foregroundStyle(AppColor.jiRed)
            }
        }
        .padding(14)
        .cardStyle()
    }

    private func resultRow(_ key: String, _ value: String) -> some View {
        HStack(alignment: .top, spacing: 0) {
            Text(key).font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                .frame(width: 64, alignment: .leading)
            Text(value).font(.system(size: 13))
            Spacer(minLength: 0)
        }
    }

    private func makeDate(_ y: String, _ m: String, _ d: String) -> SolarDate? {
        guard let yy = Int(y), let mm = Int(m), let dd = Int(d),
              (1...12).contains(mm), dd >= 1, dd <= SolarDate.daysInMonth(yy, mm) else { return nil }
        return SolarDate(yy, mm, dd)
    }
}

/// 查吉日（对应 Android `AuspiciousScreen` / 原版 `QueryYiJiActivity`）。
///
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
