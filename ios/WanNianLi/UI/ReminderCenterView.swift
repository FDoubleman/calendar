import SwiftUI

/// 提醒中心（「我的」页消息图标的落地页，对应 Android `ReminderCenterScreen`）。
///
/// 列出所有设置了提醒的日程，并显示各自的下次触发时间（无触发时间表示已过期）。
/// 顶部两个 Tab 与官方「消息中心」一致；「评论点赞」无后端，展示空态。
struct ReminderCenterView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var store = ScheduleStore.shared
    @State private var tab = 0

    private var items: [ScheduleItem] {
        store.items.filter(\.remind).sorted { ($0.date, $0.time) < ($1.date, $1.time) }
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar
            tabBar
            Rectangle().fill(Color(hex: 0xEFEFEF)).frame(height: 1)

            if tab == 1 {
                VStack {
                    Spacer()
                    Text("暂无评论").font(.system(size: 13)).foregroundStyle(AppColor.textSecondary)
                    Spacer()
                }
            } else if items.isEmpty {
                VStack(spacing: 10) {
                    Spacer().frame(height: 60)
                    Text("🔔").font(.system(size: 40))
                    Text("还没有设置提醒的日程")
                        .font(.system(size: 13))
                        .foregroundStyle(AppColor.textSecondary)
                    NavigationLink(value: AppRoute.schedule(nil)) {
                        Text("去日程里加一个")
                            .font(.system(size: 13))
                            .foregroundStyle(AppColor.accent)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 7)
                            .background(AppColor.accent.opacity(0.1))
                            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    }
                    .buttonStyle(.plain)
                    Spacer()
                }
                .frame(maxWidth: .infinity)
            } else {
                ScrollView(showsIndicators: false) {
                    LazyVStack(spacing: 8) {
                        ForEach(items) { item in
                            NavigationLink(value: AppRoute.schedule(nil)) {
                                row(item)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(12)
                }
            }
        }
        .background(AppColor.cardBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
    }

    private var topBar: some View {
        RedTopBar(height: Metrics.titleBarHeight) {
            ZStack {
                Text("消息中心")
                    .font(.system(size: 18, weight: .medium))
                    .foregroundStyle(.white)
                    .offset(x: 2, y: -0.86)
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
                    Text("编辑")
                        .font(.system(size: 16))
                        .foregroundStyle(.white)
                        .padding(.trailing, 12)
                }
            }
        }
    }

    private var tabBar: some View {
        HStack(spacing: 0) {
            ForEach(Array(["我的消息", "评论点赞"].enumerated()), id: \.offset) { index, label in
                Button { tab = index } label: {
                    VStack(spacing: 0) {
                        Text(label)
                            .font(.system(size: 17))
                            .foregroundStyle(tab == index ? AppColor.primary : Color(hex: 0x444444))
                            .offset(y: -1.14)
                            .frame(maxHeight: .infinity)
                        Rectangle()
                            .fill(tab == index ? AppColor.primary : .clear)
                            .frame(width: 40, height: 2)
                            .padding(.bottom, 4)
                    }
                    .frame(maxWidth: .infinity, minHeight: 44)
                }
                .buttonStyle(.plain)
            }
        }
        .frame(height: 44)
        .background(AppColor.cardBg)
    }

    private func row(_ item: ScheduleItem) -> some View {
        HStack(spacing: 10) {
            Text("🔔").font(.system(size: 15))
            VStack(alignment: .leading, spacing: 2) {
                Text(item.title)
                    .font(.system(size: 15))
                    .foregroundStyle(AppColor.textPrimary)
                    .lineLimit(1)
                Text("\(item.date) \(item.time.isEmpty ? "全天" : item.time)")
                    .font(.system(size: 11))
                    .foregroundStyle(AppColor.textSecondary)
            }
            Spacer()
            if let label = ReminderScheduler.triggerLabel(for: item) {
                Text("将于 \(label)")
                    .font(.system(size: 10))
                    .foregroundStyle(AppColor.accent)
            } else {
                Text("已过期")
                    .font(.system(size: 10))
                    .foregroundStyle(AppColor.textTertiary)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
        .contentShape(Rectangle())
    }
}
