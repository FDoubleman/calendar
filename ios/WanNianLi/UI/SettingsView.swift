import SwiftUI

/// 设置页（对应 Android `ui/settings/SettingsScreen.kt`）。
///
/// 版式按官方 `activity_setting.xml` 的分组列表：行高 50、文字 17pt `#222`、
/// 右侧 `arrow_gray`；分组之间 7pt 灰缝；「系统设置」进入外观/提醒/清理等真实设置。
struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var account = AccountStore.shared
    @ObservedObject private var settings = SettingsStore.shared
    @State private var systemOpen = false
    @State private var info: String?
    @State private var showLogin = false
    @State private var showThemePicker = false
    @State private var showReminderSheet = false

    var body: some View {
        VStack(spacing: 0) {
            SettingsTopBar(title: systemOpen ? "系统设置" : "设置") {
                if systemOpen { systemOpen = false } else { dismiss() }
            }
            ScrollView(showsIndicators: false) {
                if systemOpen {
                    systemSettings
                } else {
                    mainSettings
                }
            }
        }
        .background(AppColor.pageBg.ignoresSafeArea())
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .sheet(isPresented: $showLogin) {
            NavigationStack { LoginView(onSuccess: { showLogin = false }) }
        }
        .confirmationDialog("皮肤设置", isPresented: $showThemePicker, titleVisibility: .visible) {
            ForEach(ThemeMode.allCases) { mode in
                Button(mode == settings.theme ? "✓ \(mode.label)" : mode.label) {
                    settings.setTheme(mode)
                }
            }
            Button("取消", role: .cancel) {}
        }
        .sheet(isPresented: $showReminderSheet) {
            NavigationStack {
                ReminderSettingsSheet()
            }
            .presentationDetents([.medium])
        }
        .alert("提示", isPresented: Binding(
            get: { info != nil },
            set: { if !$0 { info = nil } }
        )) {
            Button("知道了", role: .cancel) { info = nil }
        } message: {
            Text(info ?? "")
        }
    }

    // MARK: - 主设置

    private var mainSettings: some View {
        VStack(spacing: 0) {
            SettingsCard {
                SettingsRow("系统设置") { systemOpen = true }
                SettingsDivider()
                SettingsRow("账号与数据") {
                    if let account = account.account {
                        info = "已登录：\(account.nickname)（\(account.phone)）"
                    } else {
                        showLogin = true
                    }
                }
            }
            Spacer().frame(height: 7.4)

            SettingsCard {
                SettingsRow("时间观念") {
                    info = "时间观念：按节气与时辰安排作息，当前版本提供黄历时辰宜忌。"
                }
                SettingsDivider()
                SettingsRow("我的订单") { info = "当前账号暂无订单（本应用不含付费项目）。" }
                SettingsDivider()
                SettingsRow("支付设置") { info = "本应用不含支付功能，无需设置。" }
            }
            Spacer().frame(height: 6.8)

            SettingsCard {
                SettingsRow("常见问题") { info = SettingsStore.faqText }
                SettingsDivider()
                SettingsRow("收藏", startPad: 13.3) { info = "暂无收藏。" }
                SettingsDivider()
                SettingsRow("个人信息收集清单") { info = SettingsStore.privacyText }
                SettingsDivider()
                SettingsRow("第三方信息共享清单") { info = SettingsStore.thirdPartyText }
                SettingsDivider()
                SettingsRow("关于我们") {
                    info = "中华万年历复刻版 v\(SettingsStore.appVersion)\n" +
                        "基于官方 v10.1.0 反编译资源与布局逐像素复刻，仅用于学习研究。"
                }
            }
            Spacer().frame(height: 20)
        }
    }

    // MARK: - 系统设置

    private var systemSettings: some View {
        VStack(spacing: 0) {
            SettingsCard {
                SettingsRow("皮肤设置") { showThemePicker = true }
                SettingsDivider()
                SettingsRow("更换应用图标") {
                    info = "应用图标由系统桌面管理，请在桌面快捷方式中更换。"
                }
                SettingsDivider()
                SettingsRow("桌面插件设置") {
                    info = "长按桌面空白处 → 小组件 → 中华万年历，可添加日历/黄历插件。"
                }
                SettingsDivider()
                SettingsRow("通知栏设置") {
                    info = "通知权限请在系统设置 → 万年历 → 通知中管理。"
                }
                SettingsDivider()
                SettingsRow("日历设置") { info = "日历以周日为一周起始，农历范围 1900–2101。" }
                SettingsDivider()
                SettingsRow("提醒设置") { showReminderSheet = true }
            }
            Spacer().frame(height: 7.1)

            SettingsCard {
                SettingsRow("天气设置") { info = "天气数据来自和风天气，默认跟随定位城市。" }
            }
            SettingsDivider()
            VStack(spacing: 0) {
                Spacer().frame(height: 4)
                SettingsRow("检查更新", yOffset: -4, trailingText: "当前版本\(SettingsStore.appVersion)") {
                    info = "当前已是最新版本 v\(SettingsStore.appVersion)。"
                }
                SettingsRow("清除缓存", yOffset: 3.14) {
                    URLCache.shared.removeAllCachedResponses()
                    let tmp = FileManager.default.temporaryDirectory
                    if let files = try? FileManager.default.contentsOfDirectory(at: tmp, includingPropertiesForKeys: nil) {
                        for file in files where file.lastPathComponent.hasPrefix("wnl-") {
                            try? FileManager.default.removeItem(at: file)
                        }
                    }
                    info = "缓存已清除"
                }
                Spacer().frame(height: 4)
                SettingsRow("隐私设置", yOffset: -0.57) { info = SettingsStore.privacyText }
            }
            .background(AppColor.cardBg)
            Spacer().frame(height: 20)
        }
    }
}

/// 提醒设置弹窗：日程提醒总开关 + 测试提醒 + 权限状态。
struct ReminderSettingsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var settings = SettingsStore.shared
    @ObservedObject private var scheduler = ReminderScheduler.shared
    @State private var testSent = false

    var body: some View {
        List {
            Section {
                Toggle("日程提醒", isOn: Binding(
                    get: { settings.remindEnabled },
                    set: { on in
                        settings.setRemindEnabled(on)
                        scheduler.applyRemindSetting(enabled: on)
                    }
                ))
                Button {
                    Task {
                        await scheduler.sendTestReminder()
                        testSent = true
                    }
                } label: {
                    HStack {
                        Text("发送测试提醒")
                        Spacer()
                        Text(testSent ? "已发送" : "10 秒后")
                            .foregroundStyle(AppColor.textTertiary)
                    }
                }
                .disabled(!settings.remindEnabled)
            } footer: {
                Text("日程会在当天时间到点提醒（全天日程为 09:00）。若收不到通知，请在系统设置中允许「万年历」的通知权限。")
            }

            Section {
                HStack {
                    Text("通知权限")
                    Spacer()
                    Text(authorizationText)
                        .foregroundStyle(authorizationColor)
                }
                Button("去开启通知权限") {
                    if let url = URL(string: UIApplication.openSettingsURLString) {
                        UIApplication.shared.open(url)
                    }
                }
            }
        }
        .navigationTitle("提醒设置")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button("完成") { dismiss() }
            }
        }
        .task { await scheduler.refreshAuthorizationStatus() }
    }

    private var authorizationText: String {
        switch scheduler.authorized {
        case true: return "已授权"
        case false: return "未授权"
        case nil: return "检查中…"
        }
    }

    private var authorizationColor: Color {
        scheduler.authorized == false ? AppColor.jiRed : AppColor.yiGreen
    }
}

// MARK: - 组件

private struct SettingsTopBar: View {
    let title: String
    let onBack: () -> Void

    var body: some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            ZStack {
                Text(title)
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(.white)
                HStack {
                    Button(action: onBack) {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 18, weight: .medium))
                            .foregroundStyle(.white)
                            .frame(width: 40, height: 40)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    Spacer()
                }
            }
        }
    }
}

private struct SettingsCard<Content: View>: View {
    @ViewBuilder var content: Content

    var body: some View {
        VStack(spacing: 0) { content }
            .frame(maxWidth: .infinity)
            .background(AppColor.cardBg)
    }
}

private struct SettingsRow: View {
    let title: String
    var startPad: CGFloat = 15
    var yOffset: CGFloat = 0
    var trailingText: String?
    let action: () -> Void

    init(
        _ title: String,
        startPad: CGFloat = 15,
        yOffset: CGFloat = 0,
        trailingText: String? = nil,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.startPad = startPad
        self.yOffset = yOffset
        self.trailingText = trailingText
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 0) {
                Text(title)
                    .font(.system(size: 17))
                    .tracking(0.28)
                    .foregroundStyle(AppColor.textPrimary)
                    .offset(y: -0.86)
                Spacer()
                if let trailingText {
                    Text(trailingText)
                        .font(.system(size: 13))
                        .tracking(1.2)
                        .foregroundStyle(Color(hex: 0x999999))
                        .offset(y: -1.14)
                        .padding(.trailing, 4)
                }
                ApkIconView(.rowArrow, size: 13)
                    .offset(y: -0.3)
            }
            .padding(.leading, startPad)
            .padding(.trailing, 15)
            .frame(height: 50)
            .offset(y: yOffset)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct SettingsDivider: View {
    var body: some View {
        Rectangle()
            .fill(AppColor.divider)
            .frame(height: 0.5)
            .padding(.horizontal, 8.6)
    }
}
