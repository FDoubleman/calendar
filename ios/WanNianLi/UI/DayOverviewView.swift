import SwiftUI

/// 官方「今日一览」：插图头图 + 农历宜忌 + 今日天气 + 今日美好（对应 Android `DayOverviewScreen`）。
struct DayOverviewView: View {
    let date: SolarDate
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var weather = WeatherCache.shared

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }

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
                    Text("今日一览").font(.system(size: 18, weight: .medium)).foregroundStyle(.white)
                    Spacer()
                    ShareLink(item: shareText(detail)) {
                        Text("分享").font(.system(size: 14)).foregroundStyle(.white)
                    }
                    .frame(width: 36, alignment: .trailing)
                }
            }

            ScrollView(showsIndicators: false) {
                VStack(spacing: 12) {
                    hero
                    dateCard
                    weatherCard
                    todayBeauty
                    NavigationLink(value: AppRoute.fullAlmanac(date)) {
                        Text("查看完整黄历 ›")
                            .font(.system(size: 13))
                            .foregroundStyle(AppColor.accent)
                            .padding(.vertical, 8)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.bottom, 150)
            }
        }
        .background(Color(hex: 0xF4F5F7))
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
            .toolbar(.hidden, for: .tabBar)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            ShareLink(item: shareText(detail)) {
                Text("分享今日")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity, minHeight: 48)
                    .background(AppColor.primary)
                    .clipShape(Capsule())
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .background(Color(hex: 0xF4F5F7))
            }
        }
    }

    private var hero: some View {
        ZStack(alignment: .topLeading) {
            Image("day_hero_pavilion")
                .resizable()
                .aspectRatio(contentMode: .fill)
                .frame(height: 214)
                .frame(maxWidth: .infinity)
                .clipped()
            LinearGradient(
                colors: [Color.black.opacity(0.38), Color.black.opacity(0.10), .clear],
                startPoint: .leading,
                endPoint: .trailing,
            )
            VStack(alignment: .leading, spacing: 8) {
                Text("今日一览").font(.system(size: 26)).foregroundStyle(.white)
                Text("\(String(date.year))年\(date.month)月\(date.day)日 \(detail.day.weekName)")
                    .font(.system(size: 12))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(.white.opacity(0.2))
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            }
            .padding(.leading, 18)
            .padding(.top, 18)

            calendarCard
                .rotationEffect(.degrees(7))
                .padding(.top, 20)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .padding(.trailing, 16)
        }
        .frame(height: 214)
    }

    private var calendarCard: some View {
        VStack(spacing: 0) {
            ZStack {
                Color(hex: 0xCB4A3E)
                HStack {
                    Circle().fill(Color(hex: 0xE9C89A)).frame(width: 5, height: 5)
                    Spacer()
                    Circle().fill(Color(hex: 0xE9C89A)).frame(width: 5, height: 5)
                }
                .padding(.horizontal, 8)
            }
            .frame(height: 30)
            VStack(spacing: 2) {
                Text("\(date.day)")
                    .font(.system(size: 26, weight: .medium))
                    .foregroundStyle(Color(hex: 0x3A2A1E))
                Text(detail.day.lunarDisplay)
                    .font(.system(size: 10))
                    .foregroundStyle(Color(hex: 0x9A7A5A))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .frame(width: 112, height: 124)
        .background(Color(hex: 0xFDF8F0))
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(.white.opacity(0.2), lineWidth: 1))
    }

    private var dateCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(Calligraphy.text(detail.day.lunarDisplay))
                .font(Calligraphy.font(35))
                .foregroundStyle(Color(hex: 0xC7442F))
            Text("\(detail.day.ganzhi.year)年 \(detail.day.ganzhi.month)月 \(detail.day.ganzhi.day)日【属\(detail.day.zodiac)】")
                .font(.system(size: 13))
                .foregroundStyle(Color(hex: 0x222222))
            HStack(alignment: .top, spacing: 8) {
                badge("宜", Color(hex: 0x3E9B56), Color(hex: 0xEAF6EC))
                Text(detail.yi.prefix(9).joined(separator: "  "))
                    .font(.system(size: 13))
                    .foregroundStyle(Color(hex: 0x222222))
                    .lineSpacing(7)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            HStack(alignment: .top, spacing: 8) {
                badge("忌", Color(hex: 0xC94A3F), Color(hex: 0xFBEDEB))
                Text(detail.ji.prefix(6).joined(separator: "  "))
                    .font(.system(size: 13))
                    .foregroundStyle(Color(hex: 0x222222))
                    .lineSpacing(7)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .padding(16)
        .background(Color.white)
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .padding(.horizontal, 12)
    }

    private func badge(_ text: String, _ color: Color, _ bg: Color) -> some View {
        Text(text)
            .font(.system(size: 12))
            .foregroundStyle(color)
            .frame(width: 22, height: 22)
            .background(bg)
            .clipShape(RoundedRectangle(cornerRadius: 5, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 5, style: .continuous).stroke(color.opacity(0.5), lineWidth: 1))
    }

    private var weatherCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("今日天气").font(.system(size: 17, weight: .medium)).foregroundStyle(Color(hex: 0x222222))
            if let s = weather.snapshot {
                HStack {
                    Text("📍 \(s.city.name)")
                        .font(.system(size: 12))
                        .foregroundStyle(Color(hex: 0x555555))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(Color.white)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    Spacer()
                    WeatherIconView(code: s.now.icon, size: 40)
                }
                HStack(alignment: .bottom, spacing: 2) {
                    Text("\(s.now.temp)°")
                        .font(.system(size: 46, weight: .light))
                        .foregroundStyle(Color(hex: 0x2D7FF9))
                    Text("/\(s.now.temp)°C")
                        .font(.system(size: 16))
                        .foregroundStyle(Color(hex: 0x2D7FF9))
                        .padding(.bottom, 8)
                }
                HStack(spacing: 8) {
                    Text(s.now.text).font(.system(size: 15)).foregroundStyle(Color(hex: 0x222222))
                    Text("优")
                        .font(.system(size: 10))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(Color(hex: 0x4CAF50))
                        .clipShape(Capsule())
                }
                Text("\(s.now.windDir) \(s.now.windScale)级  |  湿度\(s.now.humidity)%")
                    .font(.system(size: 12))
                    .foregroundStyle(Color(hex: 0x777777))
            } else {
                Text("天气加载中…").font(.system(size: 13)).foregroundStyle(Color(hex: 0x8A8A8A))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(
            LinearGradient(colors: [Color(hex: 0xF8FBFE), Color(hex: 0xF1F6FC)], startPoint: .top, endPoint: .bottom)
        )
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .padding(.horizontal, 12)
    }

    private var todayBeauty: some View {
        NavigationLink(value: AppRoute.wellness) {
            VStack(alignment: .leading, spacing: 8) {
                Text("今日美好").font(.system(size: 17, weight: .medium)).foregroundStyle(Color(hex: 0x222222))
                Text("今日\(detail.day.weekName)，\(detail.jianChu)日。宜\(detail.yi.prefix(2).joined(separator: "、"))；忌\(detail.ji.prefix(2).joined(separator: "、"))。")
                    .font(.system(size: 13))
                    .foregroundStyle(Color(hex: 0x555555))
                    .lineSpacing(6)
                Text("时历养生 ›").font(.system(size: 12)).foregroundStyle(Color(hex: 0xC7442F))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(16)
            .background(Color.white)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .padding(.horizontal, 12)
        }
        .buttonStyle(.plain)
    }
}
