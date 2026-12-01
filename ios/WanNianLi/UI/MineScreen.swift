import SwiftUI

/// 「我的」页（未登录态），版式对照 Android 版 `MineScreen`。
struct MineScreen: View {
    @ObservedObject private var account = AccountStore.shared
    @ObservedObject private var scheduleStore = ScheduleStore.shared
    @State private var info: String?

    private var reminderCount: Int {
        scheduleStore.items.filter(\.remind).count
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(spacing: 10) {
                header
                statCard
                banner
                toolsCard
                aboutCard
            }
            .padding(.bottom, 24)
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .ignoresSafeArea(edges: .top)
        .alert("提示", isPresented: Binding(
            get: { info != nil },
            set: { if !$0 { info = nil } }
        )) {
            Button("知道了", role: .cancel) { info = nil }
        } message: {
            Text(info ?? "")
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 0) {
                NavigationLink(value: AppRoute.search) {
                    ApkIconView(.search)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("mine.search")
                Spacer()
                NavigationLink(value: AppRoute.reminderCenter) {
                    ZStack(alignment: .topTrailing) {
                        ApkIconView(.message)
                        Text("\(reminderCount)").font(.system(size: 10, weight: .medium))
                            .foregroundStyle(AppColor.jiRed)
                            .padding(.horizontal, 4).padding(.vertical, 0.5)
                            .background(Color.white).clipShape(Capsule())
                            .overlay(Capsule().stroke(AppColor.jiRed.opacity(0.55), lineWidth: 0.6))
                            .offset(x: 9, y: -7)
                    }
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("mine.message")
                NavigationLink(value: AppRoute.settings) {
                    ApkIconView(.settings)
                }
                .buttonStyle(.plain)
                .padding(.leading, 18)
                .accessibilityIdentifier("mine.settings")
            }
            .padding(.top, 54)

            HStack(spacing: 14) {
                ZStack {
                    Circle().fill(LinearGradient(colors: [Color(hex: 0xF9D6DE), Color(hex: 0xEFA9BC)],
                                                 startPoint: .top, endPoint: .bottom))
                    ApkIconView(.avatar)
                }
                .frame(width: 58, height: 58)
                .overlay(Circle().stroke(.white, lineWidth: 2))
                VStack(alignment: .leading, spacing: 6) {
                    if let account = account.account {
                        Text(account.nickname.isEmpty ? account.phone : account.nickname)
                            .font(.system(size: 20, weight: .medium)).foregroundStyle(.white)
                        Text("\(account.phone) · 云同步已开启")
                            .font(.system(size: 11)).foregroundStyle(.white.opacity(0.9))
                            .padding(.horizontal, 8).padding(.vertical, 3)
                            .background(.white.opacity(0.18)).clipShape(Capsule())
                    } else {
                        NavigationLink(value: AppRoute.login) {
                            Text("立即登录").font(.system(size: 20, weight: .medium)).foregroundStyle(.white)
                        }
                        .buttonStyle(.plain)
                        Text("每天记得来打卡哦").font(.system(size: 11)).foregroundStyle(.white.opacity(0.9))
                            .padding(.horizontal, 8).padding(.vertical, 3)
                            .background(.white.opacity(0.18)).clipShape(Capsule())
                    }
                }
                Spacer()
                Button { info = "主页｜关注 · 即将开放" } label: {
                    Text("主页｜关注").font(.system(size: 12)).foregroundStyle(.white)
                        .padding(.horizontal, 12).padding(.vertical, 6)
                        .background(.white.opacity(0.18)).clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }

            vipCard
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 18)
        .background(
            LinearGradient(colors: [AppColor.primary, AppColor.primaryDark],
                           startPoint: .top, endPoint: .bottom)
        )
    }

    private var vipCard: some View {
        VStack(spacing: 14) {
            HStack {
                ApkIconView(.vip)
                Text("尊享各类免费服务").font(.system(size: 15, weight: .medium)).foregroundStyle(Color(hex: 0x5A3A18))
                Spacer()
                Button { info = "会员服务 · 即将开放" } label: {
                    Text("立即查看").font(.system(size: 11)).foregroundStyle(Color(hex: 0x8A5A22))
                        .padding(.horizontal, 12).padding(.vertical, 4)
                        .background(.white.opacity(0.75)).clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }
            HStack(spacing: 0) {
                vipItem("问", "提问咨询")
                vipItem("视", "国学视频")
                vipItem("服", "专属客服")
                vipItem("复", "数据恢复")
            }
        }
        .padding(14)
        .background(
            LinearGradient(colors: [Color(hex: 0xF6E2C0), Color(hex: 0xEFD1A6)],
                           startPoint: .leading, endPoint: .trailing)
        )
        .clipShape(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
    }

    private func vipItem(_ icon: String, _ label: String) -> some View {
        Button { info = "\(label) · 即将开放" } label: {
            VStack(spacing: 5) {
                Text(icon).font(.system(size: 12)).foregroundStyle(Color(hex: 0x5A3A18))
                    .frame(width: 26, height: 26)
                    .background(Color(hex: 0x5A3A18).opacity(0.12))
                    .clipShape(Circle())
                Text(label).font(.system(size: 11)).foregroundStyle(Color(hex: 0x6B4A22))
            }
            .frame(maxWidth: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var statCard: some View {
        HStack {
            NavigationLink(value: AppRoute.schedule(nil)) {
                stat("\(scheduleStore.upcoming().count)", "我的日程")
            }.buttonStyle(.plain)
            Button { info = "好运值 · 即将开放" } label: { stat("0", "好运值") }.buttonStyle(.plain)
            Button { info = "福币 · 即将开放" } label: { stat("0", "我的福币") }.buttonStyle(.plain)
            Button { info = "提问 · 即将开放" } label: { stat("0", "我的提问") }.buttonStyle(.plain)
        }
        .padding(.vertical, 16)
        .cardStyle()
        .padding(.horizontal, 12)
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 4) {
            Text(value).font(.system(size: 24, weight: .medium)).foregroundStyle(AppColor.textPrimary)
            Text(label).font(.system(size: 13)).foregroundStyle(AppColor.textTertiary)
        }
        .frame(maxWidth: .infinity)
        .contentShape(Rectangle())
    }

    private var banner: some View {
        Button { info = "敲木鱼 · 即将开放" } label: {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text("敲木鱼").font(.system(size: 20, weight: .medium)).foregroundStyle(Color(hex: 0xF3E3C8))
                    Text("清杂念 静心神").font(.system(size: 12)).foregroundStyle(Color(hex: 0xD9C3A3))
                }
                Spacer()
                Image("ic_wood_fish")
                    .resizable()
                    .interpolation(.high)
                    .aspectRatio(contentMode: .fit)
                    .frame(width: 150, height: 96)
                    .offset(y: 10)
            }
            .padding(.horizontal, 20)
            .frame(height: 100)
            .background(
                LinearGradient(colors: [Color(hex: 0x3B2A20), Color(hex: 0x7A5233)],
                               startPoint: .leading, endPoint: .trailing)
            )
            .clipShape(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .padding(.horizontal, 12)
    }

    private var toolsCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("常用工具").font(.system(size: 15, weight: .medium))
                Spacer()
                Button { info = "更多工具 · 即将开放" } label: {
                    HStack(spacing: 2) {
                        Text("更多").font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
                        ApkIconView(.cardMore)
                    }
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 16)

            // 与 Android 版「常用工具」8 宫格一一对应（item_mine_fuc_view.xml，48dp 原图）。
            let tools: [(ApkIcon, String)] = [
                (.toolFestival, "节日节气"),
                (.toolCalculator, "日期计算"),
                (.toolAuspicious, "吉日查询"),
                (.schedule, "日程安排"),
                (.toolHistory, "历史年代"),
                (.toolWish, "许愿花园"),
                (.toolWidget, "桌面插件"),
                (.toolFeedback, "意见反馈"),
            ]
            LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 4), spacing: 14) {
                ForEach(tools, id: \.1) { item in
                    toolCell(item)
                }
            }
            .padding(.horizontal, 8)
        }
        .padding(.vertical, 14)
        .cardStyle()
        .padding(.horizontal, 12)
    }

    @ViewBuilder
    private func toolCell(_ item: (ApkIcon, String)) -> some View {
        let content = VStack(spacing: 6) {
            ApkIconView(item.0, size: item.1 == "日程安排" ? 40 : nil)
            Text(item.1).font(.system(size: 13)).foregroundStyle(AppColor.textPrimary)
        }
        switch item.1 {
        case "节日节气":
            NavigationLink(value: AppRoute.festivalList(0)) { content }.buttonStyle(.plain)
        case "日期计算":
            NavigationLink(value: AppRoute.dateCalc) { content }.buttonStyle(.plain)
        case "吉日查询":
            NavigationLink(value: AppRoute.auspicious) { content }.buttonStyle(.plain)
        case "日程安排":
            NavigationLink(value: AppRoute.schedule(nil)) { content }.buttonStyle(.plain)
        default:
            Button { info = "\(item.1) · 即将开放" } label: { content }.buttonStyle(.plain)
        }
    }

    private var aboutCard: some View {
        VStack(spacing: 0) {
            if account.isLoggedIn {
                Button {
                    AccountStore.shared.logout()
                    info = "已退出登录"
                } label: {
                    rowLabel("退出登录")
                }
                .buttonStyle(.plain)
            } else {
                NavigationLink(value: AppRoute.login) {
                    rowLabel("登录 / 注册")
                }
                .buttonStyle(.plain)
            }
            NavigationLink(value: AppRoute.settings) {
                rowLabel("设置")
            }
            .buttonStyle(.plain)
            NavigationLink(value: AppRoute.compass(SolarDate.today)) {
                rowLabel("罗盘")
            }
            .buttonStyle(.plain)
            Button { info = "中华万年历复刻版 v\(SettingsStore.appVersion)\n基于官方 v10.1.0 反编译资源与布局复刻，仅用于学习研究。" } label: {
                rowLabel("关于万年历")
            }
            .buttonStyle(.plain)
            HStack {
                Text("版本 v\(SettingsStore.appVersion) · 离线农历/黄历 + 和风天气")
                    .font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
                Spacer()
            }
            .padding(.horizontal, 16).padding(.vertical, 8)
        }
        .cardStyle()
        .padding(.horizontal, 12)
    }

    private func rowLabel(_ title: String) -> some View {
        HStack {
            Text(title).font(.system(size: 17)).foregroundStyle(AppColor.textPrimary)
            Spacer()
            ApkIconView(.rowArrow)
        }
        .padding(.horizontal, 16).padding(.vertical, 11)
        .contentShape(Rectangle())
    }
}
