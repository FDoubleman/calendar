import SwiftUI

/// 全局搜索（对应 Android `ui/search/SearchScreen.kt`）。
///
/// 数据全部本地：节日表 + 农历引擎 + 本地日程，无需网络。
/// 结果点击：节日/节气 → 节日详情；日期 → 今日一览；日程 → 日程列表。
struct SearchView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var store = ScheduleStore.shared
    @State private var keyword = ""
    @FocusState private var focused: Bool

    private var hits: [SearchHit] {
        SearchEngine.search(keyword, today: .today, schedules: store.items)
    }

    var body: some View {
        VStack(spacing: 0) {
            searchBar
            if keyword.trimmingCharacters(in: .whitespaces).isEmpty {
                emptyState
            } else if hits.isEmpty {
                Text("没有找到「\(keyword)」相关内容")
                    .font(.system(size: 13))
                    .foregroundStyle(AppColor.textSecondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(24)
                Spacer()
            } else {
                List {
                    ForEach(hits) { hit in
                        row(hit)
                            .listRowBackground(AppColor.cardBg)
                            .listRowSeparator(.hidden)
                            .listRowInsets(EdgeInsets(top: 4, leading: 12, bottom: 4, trailing: 12))
                    }
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
            }
        }
        .background(AppColor.cardBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .onAppear { focused = true }
    }

    private var searchBar: some View {
        HStack(spacing: 0) {
            Button { dismiss() } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 18, weight: .medium))
                    .foregroundStyle(Color(hex: 0x222222))
                    .frame(width: 40, height: 40)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            HStack(spacing: 6) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 14))
                    .foregroundStyle(Color(hex: 0x999999))
                TextField("在这里输入搜索内容", text: $keyword)
                    .font(.system(size: 15))
                    .foregroundStyle(Color(hex: 0x222222))
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .focused($focused)
                    .submitLabel(.search)
                    .onSubmit { focused = false }
                if !keyword.isEmpty {
                    Button { keyword = "" } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(Color(hex: 0xBBBBBB))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 14)
            .frame(height: 38)
            .background(Color(hex: 0xF4F4F4))
            .clipShape(RoundedRectangle(cornerRadius: 19, style: .continuous))

            Button("搜索") { focused = false }
                .font(.system(size: 15))
                .foregroundStyle(Color(hex: 0x222222))
                .frame(width: 58, height: 44)
        }
        .padding(.horizontal, 4)
        .padding(.top, 4)
        .background(AppColor.cardBg)
    }

    private var emptyState: some View {
        VStack(spacing: 8) {
            Spacer().frame(height: 60)
            Text("🔍").font(.system(size: 34))
            Text("搜索节日、节气、日程或日期")
                .font(.system(size: 13))
                .foregroundStyle(AppColor.textSecondary)
            Text("例如：春节 / 立冬 / 2026-12-01 / 12-01")
                .font(.system(size: 11))
                .foregroundStyle(AppColor.textTertiary)
            Spacer()
        }
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder
    private func row(_ hit: SearchHit) -> some View {
        switch hit.kind {
        case .schedule:
            NavigationLink(value: AppRoute.schedule(nil)) { rowContent(hit) }
                .buttonStyle(.plain)
        case .date:
            NavigationLink(value: AppRoute.day(hit.date)) { rowContent(hit) }
                .buttonStyle(.plain)
        case .festival, .solarTerm:
            NavigationLink(value: AppRoute.festivalDetail(hit.title, hit.date)) { rowContent(hit) }
                .buttonStyle(.plain)
        }
    }

    private func rowContent(_ hit: SearchHit) -> some View {
        HStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text(hit.title)
                    .font(.system(size: 15))
                    .foregroundStyle(AppColor.textPrimary)
                Text(hit.subtitle)
                    .font(.system(size: 11))
                    .foregroundStyle(AppColor.textSecondary)
            }
            Spacer()
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .background(AppColor.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
        .contentShape(Rectangle())
    }
}
