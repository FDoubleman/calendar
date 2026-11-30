import SwiftUI

/// 日程列表（对应 Android `ScheduleListScreen`）。
struct ScheduleListView: View {
    /// 非空则按该日期筛选。
    var filterDate: String?
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var store = ScheduleStore.shared
    @ObservedObject private var account = AccountStore.shared
    @State private var editing: ScheduleItem?
    @State private var creating = false
    @State private var showLogin = false

    private var visible: [ScheduleItem] {
        if let filterDate {
            return store.items(on: filterDate).sorted { ($0.date, $0.time) < ($1.date, $1.time) }
        }
        return store.upcoming()
    }

    private var title: String {
        filterDate.map { "\($0) 日程" } ?? "日程安排"
    }

    var body: some View {
        VStack(spacing: 0) {
            AndroidNavBar(title: title) { dismiss() } action: {
                Button { creating = true } label: {
                    Image(systemName: "plus")
                        .font(.system(size: 17, weight: .medium))
                        .foregroundStyle(.white)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("新建")
            }
            statusBar
            if visible.isEmpty {
                VStack(spacing: 10) {
                    Text("🗓").font(.system(size: 40))
                    Text(filterDate != nil ? "这一天还没有安排" : "还没有日程，点右上角 ＋ 新建")
                        .font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                List {
                    ForEach(visible) { item in
                        Button { editing = item } label: { row(item) }
                            .buttonStyle(.plain)
                            .listRowBackground(AppColor.cardBg)
                            .swipeActions {
                                Button(role: .destructive) {
                                    Task { await store.delete(item.uid) }
                                } label: { Label("删除", systemImage: "trash") }
                            }
                    }
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
            }
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .sheet(isPresented: $creating) {
            NavigationStack {
                ScheduleEditView(initial: nil, defaultDate: filterDate ?? todayText())
            }
        }
        .sheet(item: $editing) { item in
            NavigationStack {
                ScheduleEditView(initial: item, defaultDate: item.date)
            }
        }
        .sheet(isPresented: $showLogin) {
            NavigationStack { LoginView(onSuccess: { showLogin = false }) }
        }
        .task {
            if account.isLoggedIn { await store.sync() }
        }
    }

    private var statusBar: some View {
        HStack(spacing: 6) {
            Text(account.account.map { "已登录 \($0.nickname)（\($0.phone)）· 云同步已开启" }
                 ?? "未登录：日程仅保存在本机")
                .font(.system(size: 11))
                .foregroundStyle(account.isLoggedIn ? AppColor.yiGreen : AppColor.textSecondary)
            Spacer()
            if account.isLoggedIn {
                Button(store.syncing ? "同步中…" : "立即同步") {
                    Task { await store.sync() }
                }
                .font(.system(size: 11))
                .disabled(store.syncing)
            } else {
                Button("去登录") { showLogin = true }
                    .font(.system(size: 11))
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(account.isLoggedIn ? AppColor.yiBg : AppColor.warmCardBg)
    }

    private func row(_ item: ScheduleItem) -> some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 1) {
                Text(String(item.date.suffix(5)))
                    .font(.system(size: 15, weight: .medium))
                Text("\(weekday(item.date)) \(lunar(item.date))")
                    .font(.system(size: 9)).foregroundStyle(AppColor.textTertiary).lineLimit(1)
            }
            .frame(width: 64, alignment: .leading)

            VStack(alignment: .leading, spacing: 2) {
                Text(item.title).font(.system(size: 15)).lineLimit(1)
                if !item.note.isEmpty {
                    Text(item.note).font(.system(size: 11))
                        .foregroundStyle(AppColor.textSecondary).lineLimit(1)
                }
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 2) {
                Text(item.time.isEmpty ? "全天" : item.time)
                    .font(.system(size: 12)).foregroundStyle(AppColor.accent)
                if item.remind {
                    Text("提醒").font(.system(size: 9)).foregroundStyle(AppColor.textTertiary)
                }
            }
        }
        .contentShape(Rectangle())
    }

    private func weekday(_ date: String) -> String {
        let parts = date.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return "" }
        return LunarEngine.weekNames[SolarDate(parts[0], parts[1], parts[2]).dayOfWeek % 7]
    }

    private func lunar(_ date: String) -> String {
        let parts = date.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return "" }
        return LunarEngine.dayOf(SolarDate(parts[0], parts[1], parts[2])).lunar.displayName
    }
}

/// 新建 / 编辑日程。
struct ScheduleEditView: View {
    let initial: ScheduleItem?
    let defaultDate: String
    @Environment(\.dismiss) private var dismiss

    @State private var title: String
    @State private var date: String
    @State private var time: String
    @State private var note: String
    @State private var remind: Bool
    @State private var error: String?

    init(initial: ScheduleItem?, defaultDate: String) {
        self.initial = initial
        self.defaultDate = defaultDate
        _title = State(initialValue: initial?.title ?? "")
        _date = State(initialValue: initial?.date ?? defaultDate)
        _time = State(initialValue: initial?.time ?? "")
        _note = State(initialValue: initial?.note ?? "")
        _remind = State(initialValue: initial?.remind ?? false)
    }

    var body: some View {
        Form {
            Section {
                TextField("标题", text: $title)
                TextField("日期（2026-12-01）", text: $date)
                TextField("时间（09:30，可空）", text: $time)
                    .keyboardType(.numbersAndPunctuation)
            }
            Section {
                Toggle("提醒", isOn: $remind)
                TextField("备注", text: $note, axis: .vertical).lineLimit(3...6)
            }
            if let error {
                Section { Text(error).foregroundStyle(AppColor.jiRed).font(.system(size: 12)) }
            }
            Section {
                Button("保存") { save() }
                    .frame(maxWidth: .infinity)
            }
        }
        .navigationTitle(initial == nil ? "新建日程" : "编辑日程")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("取消") { dismiss() }
            }
        }
    }

    private func save() {
        if title.trimmingCharacters(in: .whitespaces).isEmpty { error = "请填写标题"; return }
        if date.range(of: #"^\d{4}-\d{2}-\d{2}$"#, options: .regularExpression) == nil {
            error = "日期格式应为 2026-12-01"; return
        }
        if !time.isEmpty && time.range(of: #"^\d{2}:\d{2}$"#, options: .regularExpression) == nil {
            error = "时间格式应为 09:30"; return
        }
        let item = ScheduleItem(
            uid: initial?.uid ?? UUID().uuidString,
            title: title.trimmingCharacters(in: .whitespaces),
            date: date,
            time: time,
            note: note,
            remind: remind,
            updatedAt: Int(Date().timeIntervalSince1970 * 1000)
        )
        Task {
            await ScheduleStore.shared.save(item)
            dismiss()
        }
    }
}

/// 登录 / 注册（手机号 + 密码）。
struct LoginView: View {
    var onSuccess: () -> Void
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var account = AccountStore.shared

    @State private var isRegister = false
    @State private var phone = ""
    @State private var password = ""
    @State private var nickname = ""
    @State private var error: String?
    @State private var loading = false

    var body: some View {
        Form {
            Section {
                TextField("手机号", text: $phone).keyboardType(.numberPad)
                SecureField("密码（≥6 位）", text: $password)
                if isRegister {
                    TextField("昵称（可选）", text: $nickname)
                }
            } header: {
                Text(isRegister ? "注册新账号" : "登录后日程云同步")
            }

            if let error {
                Section { Text(error).foregroundStyle(AppColor.jiRed).font(.system(size: 12)) }
            }

            Section {
                Button {
                    submit()
                } label: {
                    HStack {
                        Spacer()
                        if loading { ProgressView() } else { Text(isRegister ? "注册并登录" : "登录") }
                        Spacer()
                    }
                }
                .disabled(loading)

                Button(isRegister ? "已有账号？去登录" : "没有账号？去注册") {
                    isRegister.toggle()
                    error = nil
                }
                .font(.system(size: 12))
            }

            Section {
                Text("服务端：\(ApiClient.baseURL)")
                    .font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
            }
        }
        .navigationTitle(isRegister ? "注册" : "登录")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("关闭") { dismiss() }
            }
        }
    }

    private func submit() {
        if phone.count != 11 || !phone.hasPrefix("1") { error = "请输入 11 位手机号"; return }
        if password.count < 6 { error = "密码至少 6 位"; return }
        error = nil
        loading = true
        Task {
            do {
                if isRegister {
                    try await account.register(phone: phone, password: password,
                                               nickname: nickname.isEmpty ? nil : nickname)
                } else {
                    try await account.login(phone: phone, password: password)
                }
                await ScheduleStore.shared.sync()
                onSuccess()
            } catch {
                self.error = (error as? LocalizedError)?.errorDescription ?? "网络异常"
            }
            loading = false
        }
    }
}

func todayText() -> String {
    let d = SolarDate.today
    return String(format: "%04d-%02d-%02d", d.year, d.month, d.day)
}
