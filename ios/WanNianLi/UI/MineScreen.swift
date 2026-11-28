import SwiftUI

/// 「我的」页（未登录态），版式对照 Android 版 `MineScreen`。
struct MineScreen: View {
    @ObservedObject private var account = AccountStore.shared
    @ObservedObject private var scheduleStore = ScheduleStore.shared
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
        .ignoresSafeArea(edges: .top)
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 0) {
                ApkIconView(.search)
                Spacer()
                ZStack(alignment: .topTrailing) {
                    ApkIconView(.message)
                    Text("\(scheduleStore.upcoming().count)").font(.system(size: 10, weight: .medium))
                        .foregroundStyle(AppColor.jiRed)
                        .padding(.horizontal, 4).padding(.vertical, 0.5)
                        .background(Color.white).clipShape(Capsule())
                        .overlay(Capsule().stroke(AppColor.jiRed.opacity(0.55), lineWidth: 0.6))
                        .offset(x: 9, y: -7)
                }
                ApkIconView(.settings)
                    .padding(.leading, 18)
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
                    Text("立即登录").font(.system(size: 20, weight: .medium)).foregroundStyle(.white)
                    Text("每天记得来打卡哦").font(.system(size: 11)).foregroundStyle(.white.opacity(0.9))
                        .padding(.horizontal, 8).padding(.vertical, 3)
                        .background(.white.opacity(0.18)).clipShape(Capsule())
                }
                Spacer()
                Text("主页｜关注").font(.system(size: 12)).foregroundStyle(.white)
                    .padding(.horizontal, 12).padding(.vertical, 6)
                    .background(.white.opacity(0.18)).clipShape(Capsule())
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
                Text("立即查看").font(.system(size: 11)).foregroundStyle(Color(hex: 0x8A5A22))
                    .padding(.horizontal, 12).padding(.vertical, 4)
                    .background(.white.opacity(0.75)).clipShape(Capsule())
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
        VStack(spacing: 5) {
            Text(icon).font(.system(size: 12)).foregroundStyle(Color(hex: 0x5A3A18))
                .frame(width: 26, height: 26)
                .background(Color(hex: 0x5A3A18).opacity(0.12))
                .clipShape(Circle())
            Text(label).font(.system(size: 11)).foregroundStyle(Color(hex: 0x6B4A22))
        }
        .frame(maxWidth: .infinity)
    }

    private var statCard: some View {
        HStack {
            NavigationLink(value: AppRoute.schedule(nil)) {
                stat("\(scheduleStore.upcoming().count)", "我的日程")
            }.buttonStyle(.plain)
            stat("0", "好运值")
            stat("0", "我的福币")
            stat("0", "我的提问")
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
    }

    private var banner: some View {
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
        .padding(.horizontal, 12)
    }

    private var toolsCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("常用工具").font(.system(size: 15, weight: .medium))
                Spacer()
                HStack(spacing: 2) {
                    Text("更多").font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
                    ApkIconView(.cardMore)
                }
            }
            .padding(.horizontal, 16)

            // 与官方「常用工具」8 宫格一一对应（item_mine_fuc_view.xml，48dp 原图）。
            let tools: [(ApkIcon, String)] = [
                (.toolFestival, "节日节气"),
                (.toolCalculator, "日期计算"),
                (.toolAuspicious, "吉日查询"),
                (.toolPhysiology, "生理规律"),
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
            ApkIconView(item.0)
            Text(item.1).font(.system(size: 13)).foregroundStyle(AppColor.textPrimary)
        }
        switch item.1 {
        case "节日节气":
            NavigationLink(value: AppRoute.festivalList) { content }.buttonStyle(.plain)
        case "日期计算":
            NavigationLink(value: AppRoute.dateCalc) { content }.buttonStyle(.plain)
        case "吉日查询":
            NavigationLink(value: AppRoute.auspicious) { content }.buttonStyle(.plain)
        default:
            content
        }
    }

    private var aboutCard: some View {
        VStack(spacing: 0) {
            NavigationLink(value: account.isLoggedIn ? AppRoute.schedule(nil) : AppRoute.login) {
                HStack {
                    Text(account.isLoggedIn ? "账号与云同步" : "登录 / 注册").font(.system(size: 13))
                    Spacer()
                    ApkIconView(.rowArrow)
                }
                .padding(.horizontal, 16).padding(.vertical, 11)
            }
            .buttonStyle(.plain)

            HStack {
                Text("罗盘").font(.system(size: 13))
                Spacer()
                ApkIconView(.rowArrow)
            }
            .padding(.horizontal, 16).padding(.vertical, 11)
            HStack {
                Text("关于万年历").font(.system(size: 13))
                Spacer()
                ApkIconView(.rowArrow)
            }
            .padding(.horizontal, 16).padding(.vertical, 11)
            HStack {
                Text("版本 v1.0.0 · 离线农历/黄历 + 和风天气")
                    .font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
                Spacer()
            }
            .padding(.horizontal, 16).padding(.vertical, 8)
        }
        .cardStyle()
        .padding(.horizontal, 12)
    }
}
