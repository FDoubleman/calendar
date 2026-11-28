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

/// 吉日查询（对应 Android `AuspiciousScreen`）。
struct AuspiciousView: View {
    private let matters = ["嫁娶", "开市", "搬家", "出行", "动土", "安床", "祭祀", "祈福",
                           "入宅", "交易", "理发", "安葬", "起基", "修造", "纳财", "求医"]
    @State private var selected = "嫁娶"
    @State private var range = 60

    private var results: [(SolarDate, AlmanacDetail)] {
        let today = SolarDate.today
        return (0..<range).compactMap { offset in
            let date = today.plusDays(offset)
            let detail = AlmanacRepository.shared.detailOf(date)
            return detail.yi.contains(selected) ? (date, detail) : nil
        }
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 8) {
                    Text("选择事项").font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                    FlowLayout(spacing: 6) {
                        ForEach(matters, id: \.self) { matter in
                            Button { selected = matter } label: {
                                Text(matter)
                                    .font(.system(size: 12))
                                    .foregroundStyle(matter == selected ? .white : AppColor.textPrimary)
                                    .padding(.horizontal, 10).padding(.vertical, 5)
                                    .background(matter == selected ? AppColor.primary : AppColor.pageBg)
                                    .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    HStack(spacing: 8) {
                        Text("范围").font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                        ForEach([30, 60, 120], id: \.self) { days in
                            Button { range = days } label: {
                                Text("未来 \(days) 天")
                                    .font(.system(size: 11))
                                    .foregroundStyle(range == days ? AppColor.accent : AppColor.textSecondary)
                                    .padding(.horizontal, 10).padding(.vertical, 4)
                                    .background(range == days ? AppColor.accent.opacity(0.12) : AppColor.pageBg)
                                    .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    Text("「\(selected)」的吉日共 \(results.count) 天（未来 \(range) 天）")
                        .font(.system(size: 12)).foregroundStyle(AppColor.yiGreen)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(14)
                .cardStyle()

                ForEach(Array(results.enumerated()), id: \.offset) { _, item in
                    NavigationLink(value: AppRoute.day(item.0)) {
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 1) {
                                Text("\(item.0.month)/\(item.0.day)")
                                    .font(.system(size: 15, weight: .medium))
                                Text("\(item.1.day.weekName) \(item.1.day.lunar.dayName)")
                                    .font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
                            }
                            .frame(width: 74, alignment: .leading)
                            VStack(alignment: .leading, spacing: 3) {
                                Text("宜 " + item.1.yi.prefix(5).joined(separator: " "))
                                    .font(.system(size: 11)).foregroundStyle(AppColor.yiGreen).lineLimit(1)
                                Text("忌 " + item.1.ji.prefix(5).joined(separator: " "))
                                    .font(.system(size: 11)).foregroundStyle(AppColor.jiRed).lineLimit(1)
                            }
                            Spacer()
                            ApkIconView(.rowArrow)
                        }
                        .padding(12)
                        .cardStyle()
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(12)
            .padding(.bottom, 80)
        }
        .background(AppColor.pageBg)
        .navigationTitle("吉日查询")
        .navigationBarTitleDisplayMode(.inline)
    }
}
