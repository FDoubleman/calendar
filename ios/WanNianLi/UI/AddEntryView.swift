import SwiftUI

/// 官方「＋」多类型新建页（对应 Android `AddEntryScreen`）。
struct AddEntryView: View {
    @Environment(\.dismiss) private var dismiss

    private let types = ["记事", "日程", "记账", "生日", "纪念日", "记上班"]
    @State private var typeIndex = 0
    @State private var title = ""
    @State private var content = ""
    @State private var date: String
    @State private var time = ""
    @State private var note = ""
    @State private var remind = false
    @State private var error: String?
    @State private var saving = false

    init(initialDate: String? = nil) {
        _date = State(initialValue: initialDate ?? AddEntryView.todayText())
    }

    private var type: String { types[typeIndex] }
    private var supported: Bool { ["记事", "日程", "生日", "纪念日"].contains(type) }

    var body: some View {
        VStack(spacing: 0) {
            RedTopBar(height: Metrics.titleBarHeight) {
                HStack {
                    Button { dismiss() } label: {
                        Image(systemName: "arrow.left")
                            .font(.system(size: 17, weight: .medium))
                            .foregroundStyle(.white)
                            .frame(width: 36, height: 36, alignment: .leading)
                    }
                    .buttonStyle(.plain)
                    Spacer()
                    Text("新建").font(.system(size: 18, weight: .medium)).foregroundStyle(.white)
                    Spacer()
                    Button { Task { await save() } } label: {
                        Text("完成").font(.system(size: 15)).foregroundStyle(.white)
                    }
                    .buttonStyle(.plain)
                    .frame(width: 36, alignment: .trailing)
                    .disabled(saving)
                }
            }

            typeTabs

            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 12) {
                    if !supported {
                        VStack(spacing: 10) {
                            Text("📒").font(.system(size: 36))
                            Text("「\(type)」暂未开放").font(.system(size: 15)).foregroundStyle(AppColor.textPrimary)
                            Text("当前版本先支持记事、日程、生日与纪念日")
                                .font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(24)
                        .background(AppColor.cardBg)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    } else {
                        field("请输入记事标题", text: $title)
                        if type == "记事" {
                            field("请输入记事内容", text: $content, lines: 5)
                            HStack(spacing: 8) {
                                Text("🎙").font(.system(size: 18))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("语音输入").font(.system(size: 13)).foregroundStyle(AppColor.textPrimary)
                                    Text("自动转文字").font(.system(size: 10)).foregroundStyle(AppColor.textSecondary)
                                }
                                Spacer()
                                Text("默认分类 ›").font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)
                            }
                            .padding(12)
                            .background(AppColor.cardBg)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        } else {
                            HStack(spacing: 10) {
                                field("日期", text: $date)
                                if type == "日程" {
                                    field("时间（可空）", text: $time)
                                }
                            }
                            if type == "日程" {
                                HStack {
                                    Text("提醒").font(.system(size: 13)).foregroundStyle(AppColor.textPrimary)
                                    Spacer()
                                    Toggle("", isOn: $remind).labelsHidden()
                                }
                                .padding(12)
                                .background(AppColor.cardBg)
                                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                            }
                            field("备注", text: $note, lines: 3)
                        }
                    }

                    if let error {
                        Text(error).font(.system(size: 12)).foregroundStyle(AppColor.jiRed)
                    }
                    Text(previewText)
                        .font(.system(size: 11))
                        .foregroundStyle(AppColor.textSecondary)
                        .padding(.top, 4)
                }
                .padding(16)
            }
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
    }

    private var typeTabs: some View {
        HStack(spacing: 0) {
            ForEach(Array(types.enumerated()), id: \.offset) { index, label in
                Button { typeIndex = index; error = nil } label: {
                    VStack(spacing: 8) {
                        Text(label)
                            .font(.system(size: 14, weight: index == typeIndex ? .medium : .regular))
                            .foregroundStyle(index == typeIndex ? AppColor.accent : AppColor.textPrimary)
                        Rectangle()
                            .fill(index == typeIndex ? AppColor.accent : .clear)
                            .frame(width: 22, height: 2)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 12)
                }
                .buttonStyle(.plain)
            }
        }
        .background(AppColor.cardBg)
    }

    private func field(_ placeholder: String, text: Binding<String>, lines: Int = 1) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(placeholder).font(.system(size: 12)).foregroundStyle(AppColor.textTertiary)
            TextField("", text: text, axis: lines > 1 ? .vertical : .horizontal)
                .font(.system(size: 15))
                .lineLimit(lines...lines)
                .padding(12)
                .background(AppColor.cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        }
    }

    private var previewText: String {
        guard let d = Self.parse(date) else { return "" }
        let info = LunarEngine.dayOf(d)
        let detail = AlmanacRepository.shared.detailOf(d)
        return "农历 \(info.lunarDisplay)　\(info.ganzhi.day)日　宜 \(detail.yi.prefix(3).joined(separator: " "))"
    }

    private func save() async {
        guard supported else { error = "该类型暂未开放"; return }
        let realTitle = (type == "生日" || type == "纪念日") ? (title.isEmpty ? type : title) : title
        guard !realTitle.trimmingCharacters(in: .whitespaces).isEmpty else { error = "请填写标题"; return }
        guard Self.parse(date) != nil else { error = "日期格式应为 2026-12-01"; return }
        if !time.isEmpty && !Self.timeValid(time) { error = "时间格式应为 09:30"; return }
        let body: String
        switch type {
        case "记事": body = content
        case "生日", "纪念日": body = [type, note].filter { !$0.isEmpty }.joined(separator: " ")
        default: body = note
        }
        let item = ScheduleItem(
            uid: UUID().uuidString,
            title: realTitle.trimmingCharacters(in: .whitespaces),
            date: date,
            time: (type == "记事" || type == "生日" || type == "纪念日") ? "" : time,
            note: body,
            remind: remind || type == "生日" || type == "纪念日",
            updatedAt: Int(Date().timeIntervalSince1970 * 1000)
        )
        saving = true
        await ScheduleStore.shared.save(item)
        saving = false
        dismiss()
    }

    private static func todayText() -> String {
        let d = SolarDate.today
        return String(format: "%04d-%02d-%02d", d.year, d.month, d.day)
    }

    private static func parse(_ text: String) -> SolarDate? {
        let parts = text.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        let d = SolarDate(parts[0], parts[1], parts[2])
        return (1...SolarDate.daysInMonth(d.year, d.month)).contains(d.day) ? d : nil
    }

    private static func timeValid(_ text: String) -> Bool {
        text.range(of: #"^\d{2}:\d{2}$"#, options: .regularExpression) != nil
    }
}
