import SwiftUI

/// 黄历摘要卡（书法大字 + 干支 + 周次 + 宜忌）。
struct AlmanacSummaryCard: View {
    let date: SolarDate

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }

    var body: some View {
        let d = detail
        // 行距对齐官方卡内节奏（真机实测：大字行底→干支 178px、干支→周次 258px，均相对卡顶）；
        // 本卡大字 33pt 行盒比官方 30sp 略高、按钮 29dp 又成为首行最高元素，故 4/5pt 收一点，
        // 把卡高拉回官方 342px（97.7dp）。
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .center) {
                Text(Calligraphy.text(d.day.lunarDisplay))
                    .font(Calligraphy.font(33))
                    .foregroundStyle(AppColor.accentSoft)
                Spacer()
                // 「日程查询」按钮：官方为白底圆角矩形（不是胶囊）+ 日历图标。
                // 官方真机 1260px@3.5x 实测：容器 346×101px ≈ 99×29dp，圆角 ~3dp，
                // 填充 #FFFDF8、1px 描边 #F5EDE1，图标 ~20dp、文字 14sp #5C423A。
                HStack(spacing: 0) {
                    Text("📅").font(.system(size: 20))
                    Spacer().frame(width: 6)
                    Text("日程查询")
                        .font(.system(size: 14))
                        .foregroundStyle(Color(hex: 0x5C423A))
                    Spacer().frame(width: 4)
                    Text("›")
                        .font(.system(size: 14))
                        .foregroundStyle(Color(hex: 0x5C423A))
                }
                .padding(.horizontal, 4)
                .padding(.vertical, 3)
                .background(Color(hex: 0xFFFDF8))
                .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 3, style: .continuous)
                        .stroke(Color(hex: 0xF5EDE1), lineWidth: 0.5)
                )
            }

            Spacer().frame(height: 4)

            Text("\(d.day.ganzhi.year)年 \(d.day.ganzhi.month)月 \(d.day.ganzhi.day)日[属\(d.day.zodiac)]")
                .font(.system(size: 13))
                .foregroundStyle(AppColor.textPrimary)

            Spacer().frame(height: 5)

            HStack(spacing: 4) {
                Text("第\(d.day.weekOfYear)周  \(d.day.weekName)")
                    .font(.system(size: 12))
                    .foregroundStyle(AppColor.textSecondary)
                Spacer(minLength: 6)
                TinyTag(text: "宜", color: AppColor.yiGreen, background: AppColor.yiBg)
                Text(d.yi.prefix(3).joined(separator: " "))
                    .font(.system(size: 11.5))
                    .foregroundStyle(AppColor.yiGreen)
                    .lineLimit(1)
                TinyTag(text: "忌", color: AppColor.jiRed, background: AppColor.jiBg)
                Text(d.ji.prefix(3).joined(separator: " "))
                    .font(.system(size: 11.5))
                    .foregroundStyle(AppColor.jiRed)
                    .lineLimit(1)
                ApkIconView(.rowArrow)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .warmCardStyle()
        .padding(.horizontal, 10)
    }
}

/// 摘要卡滑动切换容器 —— 对齐官方 `ViewFlipper` 的新旧卡反向平移动画。
///
/// 证据（`jadx_out/sources/cn/etouch/ecalendar/tools/life/LifeTimeLineAlmanacWeatherNewCard.java`）：
/// - 卡片容器是 `ViewFlipper`（`:798-825`，4 个同构卡片 View 循环复用）；
/// - `performMonthSwitch()`（`:863-951`）里 `mIsAnimating` 时忽略新切换，日期变化时先 `updateViewData`
///   写隐藏子卡再 `post` 切换（`:444-465`）；
/// - 方向：`isNextDate(y,m,d)`（`:844-860`）与新卡**当前显示日期**比较，新 > 旧走
///   `card_slide_in_right`（fromXDelta 100%p→0）+ `card_slide_out_left`（0→-100%p），否则反向；
/// - `res/anim/card_slide_*.xml`：`duration=360`、纯 `<translate>`、无 alpha；
/// - 位移 `%p` = parent 宽度 = 整行宽度（含卡片左右 10dp 留白）；ViewFlipper 裁剪超出容器的部分。
///
/// SwiftUI 等价实现：按 `date` 重建 identity（`.id(date)`），旧视图走 removal transition、新视图走
/// insertion transition —— 移除动画期间旧卡仍是「旧日期」的视图，不会被原地换字。
/// 方向由调用方在改 `selectedDate` 之前算好（见 `CalendarScreen.selectDate(_:)`），
/// 与官方「先比较新旧日期再切卡」一致。
struct SlidingAlmanacSummaryCard: View {
    /// 新卡日期。
    let date: SolarDate
    /// 方向：新日期更大 → 旧卡向左滑出、新卡从右滑入；否则相反。
    let forward: Bool

    /// Android View Animation 默认 `AccelerateDecelerateInterpolator`
    /// `(cos((t+1)π)/2 + 0.5)` 的等价三次贝塞尔近似 `(0.4, 0, 0.6, 1)` + 官方 360ms 时长。
    private static let slideAnimation = Animation.timingCurve(0.4, 0.0, 0.6, 1.0, duration: 0.36)

    var body: some View {
        ZStack {
            AlmanacSummaryCard(date: date)
                .id(date)
                .transition(
                    .asymmetric(
                        insertion: .move(edge: forward ? .trailing : .leading),
                        removal: .move(edge: forward ? .leading : .trailing)
                    )
                )
        }
        .animation(Self.slideAnimation, value: date)
        // 官方 ViewFlipper 裁剪：滑出/滑入的卡片被限制在整行容器内，不盖到上下相邻卡片。
        .clipped()
    }
}

/// 三小卡：实时天气 / 查吉日 / 当前时辰养生（未时 → 清小肠）。
struct MiniCardsRow: View {
    let date: SolarDate
    @Binding var selection: Int
    @ObservedObject private var weather = WeatherCache.shared

    private var shichen: ShichenNow { ShichenNow.current() }

    var body: some View {
        // 卡宽对齐官方 `HomeWeatherFunctionCardView.setDefaultWeights()`（jadx `:1776-1793`）：
        // 2 个功能卡时天气槽 weight=2、功能区 weight=2 → 天气占整行一半、功能卡各占四分之一；
        // 功能槽自带 5dp 左边距（`item_home_function_slot.xml` layout_marginStart）。
        // 官方真机 1260px@3.5x 实测：天气 595px=170dp、功能卡各 280px=80dp、间距 18px≈5dp。
        HStack(spacing: 0) {
            Button { selection = 2 } label: { weatherCard }
                .buttonStyle(.plain)
                .frame(maxWidth: .infinity)

            HStack(spacing: 0) {
                NavigationLink(value: AppRoute.auspicious) {
                    functionCard(title: "查吉日") {
                        Image("ic_tile_ji")
                            .resizable()
                            .interpolation(.high)
                            .aspectRatio(contentMode: .fit)
                            .frame(height: 30)
                    }
                }
                .buttonStyle(.plain)
                .padding(.leading, 5)
                .frame(maxWidth: .infinity, alignment: .leading)

                Button { selection = 3 } label: {
                    functionCard(title: shichen.action) {
                        // 官方为「时辰书法 + 红色小方角标」（实测书法 ink 153×75px≈43.7×21.4dp，
                        // 角标 23×27px≈6.6×7.7dp、红 #BA0C09、白字，垂直贴书法下沿）。
                        HStack(alignment: .bottom, spacing: 3) {
                            Text(Calligraphy.text(shichen.name))
                                .font(Calligraphy.font(23))
                                .foregroundStyle(Color(hex: 0x0D0C0C))
                            Text(String(shichen.name.prefix(1)))
                                .font(.system(size: 5.5))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 0.5)
                                .padding(.vertical, 0.25)
                                .background(Color(hex: 0xBA0C09))
                                .clipShape(RoundedRectangle(cornerRadius: 1.5, style: .continuous))
                                .padding(.bottom, 1)
                        }
                    }
                }
                .buttonStyle(.plain)
                .padding(.leading, 5)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(maxWidth: .infinity)
        }
        .padding(.leading, 10)
        .padding(.trailing, 10)
        .padding(.top, 5)
        .padding(.bottom, 10)
    }

    private var weatherCard: some View {
        miniShell(topPadding: 6) {
            VStack(spacing: 0) {
                HStack(alignment: .bottom, spacing: 0) {
                    Text(weather.snapshot.map { "\($0.now.temp)°" } ?? "—°")
                        .font(.system(size: 24, weight: .bold))
                        .foregroundStyle(Color(hex: 0x007AFF))
                    Spacer()
                    WeatherIconView(code: weather.snapshot?.now.icon ?? "104", size: 30)
                }
                Spacer(minLength: 0)
                HStack(spacing: 2) {
                    Text(weather.snapshot?.now.text ?? "天气")
                        .font(.system(size: 13))
                        .foregroundStyle(Color(hex: 0x222222))
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    if let s = weather.snapshot {
                        Image("home_weather_location")
                            .resizable()
                            .frame(width: 12, height: 12)
                        Text(Self.cityLabel(s.city.name))
                            .font(.system(size: 13))
                            .foregroundStyle(Color(hex: 0x666666))
                            .lineLimit(1)
                            .frame(maxWidth: 70, alignment: .leading)
                    }
                    Image("home_function_more")
                        .resizable()
                        .frame(width: 11, height: 11)
                        .padding(.leading, 2)
                }
            }
            .padding(.horizontal, 8)
            .padding(.vertical, 6)
        }
    }

    private func functionCard<Icon: View>(title: String, @ViewBuilder icon: () -> Icon) -> some View {
        miniShell(topPadding: 4) {
            VStack(alignment: .leading, spacing: 2) {
                HStack { icon(); Spacer(minLength: 0) }
                    .frame(height: 32)
                HStack(spacing: 0) {
                    Text(title)
                        .font(.system(size: 13))
                        .foregroundStyle(Color(hex: 0x2B2B2B))
                        .lineLimit(1)
                    Spacer(minLength: 0)
                    Image("home_function_more")
                        .resizable()
                        .frame(width: 11, height: 11)
                }
                .frame(height: 18)
            }
            .padding(.horizontal, 8)
            .padding(.top, 4)
            .padding(.bottom, 6)
        }
    }

    private func miniShell<Content: View>(topPadding: CGFloat, @ViewBuilder content: () -> Content) -> some View {
        content()
            .frame(maxWidth: .infinity, minHeight: 62, maxHeight: 62, alignment: .topLeading)
            .background(
                LinearGradient(
                    colors: [Color(hex: 0xFFF8EC), Color(hex: 0xF5F8FD)],
                    startPoint: .top,
                    endPoint: .bottom
                )
            )
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    private static let beijingDistricts: Set<String> = [
        "海淀", "朝阳", "丰台", "石景山", "通州", "昌平", "大兴", "顺义", "房山",
        "门头沟", "怀柔", "平谷", "密云", "延庆",
    ]

    private static func cityLabel(_ name: String) -> String {
        beijingDistricts.contains(name) ? "\(name)区" : name
    }
}

/// 当前时辰与养生短句（对应 Android `currentShichen()`）。
struct ShichenNow {
    let name: String
    let action: String
    let range: String

    static func current(_ date: Date = Date()) -> ShichenNow {
        let h = Calendar.current.component(.hour, from: date)
        switch h {
        case 23, 0: return .init(name: "子时", action: "养胆", range: "23:00-01:00")
        case 1, 2: return .init(name: "丑时", action: "养肝", range: "01:00-03:00")
        case 3, 4: return .init(name: "寅时", action: "养肺", range: "03:00-05:00")
        case 5, 6: return .init(name: "卯时", action: "通大肠", range: "05:00-07:00")
        case 7, 8: return .init(name: "辰时", action: "养胃", range: "07:00-09:00")
        case 9, 10: return .init(name: "巳时", action: "养脾", range: "09:00-11:00")
        case 11, 12: return .init(name: "午时", action: "养心", range: "11:00-13:00")
        case 13, 14: return .init(name: "未时", action: "清小肠", range: "13:00-15:00")
        case 15, 16: return .init(name: "申时", action: "通膀胱", range: "15:00-17:00")
        case 17, 18: return .init(name: "酉时", action: "固肾", range: "17:00-19:00")
        case 19, 20: return .init(name: "戌时", action: "护心包", range: "19:00-21:00")
        default: return .init(name: "亥时", action: "养三焦", range: "21:00-23:00")
        }
    }
}

/// 实用工具 4 宫格。
struct ToolsGrid: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("实用工具").font(.system(size: 16, weight: .medium)).foregroundStyle(AppColor.textPrimary)
                Spacer()
                HStack(spacing: 2) {
                    Text("更多").font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
                    ApkIconView(.cardMore)
                }
            }
            .padding(.horizontal, 14)

            HStack(spacing: 0) {
                NavigationLink(value: AppRoute.festivalList) { tool(.toolFestival, "节日节气") }
                    .buttonStyle(.plain)
                NavigationLink(value: AppRoute.dateCalc) { tool(.toolCalculator, "日期计算") }
                    .buttonStyle(.plain)
                NavigationLink(value: AppRoute.auspicious) { tool(.toolAuspicious, "吉日查询") }
                    .buttonStyle(.plain)
                NavigationLink(value: AppRoute.compass(SolarDate.today)) { tool(.compass, "罗盘") }
                    .buttonStyle(.plain)
            }
            .padding(.horizontal, 8)
        }
        .padding(.vertical, 12)
        .warmCardStyle()
        .padding(.horizontal, 10)
    }

    private func tool(_ icon: ApkIcon, _ label: String) -> some View {
        VStack(spacing: 6) {
            ApkIconView(icon, size: 48)
            Text(label)
                .font(.system(size: 12))
                .foregroundStyle(AppColor.textPrimary)
        }
        .frame(maxWidth: .infinity)
    }
}

/// 年月选择器。
struct MonthPickerSheet: View {
    @State var year: Int
    @State var month: Int
    let onPick: (Int, Int) -> Void

    var body: some View {
        VStack(spacing: 16) {
            HStack {
                Button { year = max(1901, year - 1) } label: { ApkIconView(.rowArrow).rotationEffect(.degrees(180)) }
                Spacer()
                Text("\(year) 年").font(.system(size: 17, weight: .medium))
                Spacer()
                Button { year = min(2100, year + 1) } label: { ApkIconView(.rowArrow) }
            }
            .padding(.horizontal, 24)

            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 8) {
                ForEach(1...12, id: \.self) { m in
                    Button {
                        onPick(year, m)
                    } label: {
                        Text("\(m)月")
                            .font(.system(size: 14))
                            .foregroundStyle(m == month ? .white : AppColor.textPrimary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(m == month ? AppColor.primary : AppColor.pageBg)
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 20)

            Button("回到本月") {
                let today = SolarDate.today
                onPick(today.year, today.month)
            }
            .padding(.top, 4)
        }
        .padding(.vertical, 20)
        .presentationDetents([.height(360)])
    }
}

/// 近期节日：官方日历滚动区的「近期节日」列表（取未来 3 个）。
struct UpcomingFestivalsCard: View {
    let date: SolarDate

    private var items: [(Festival, SolarDate)] {
        var list = FestivalRepository.shared.festivalsOfYear(date.year)
        list += FestivalRepository.shared.festivalsOfYear(date.year + 1)
        var seen = Set<String>()
        return list
            .filter { $0.date >= date }
            .filter { seen.insert("\($0.festival.name)-\($0.date.epochDay)").inserted }
            .sorted { $0.date.epochDay < $1.date.epochDay }
            .prefix(3)
            .map { ($0.festival, $0.date) }
    }

    var body: some View {
        if !items.isEmpty {
            VStack(alignment: .leading, spacing: 0) {
                HStack {
                    Text("近期节日").font(.system(size: 16, weight: .medium)).foregroundStyle(AppColor.textPrimary)
                    Spacer()
                    NavigationLink(value: AppRoute.festivalList) {
                        Text("更多 ›").font(.system(size: 11)).foregroundStyle(AppColor.textTertiary)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 14)
                .padding(.top, 12)
                .padding(.bottom, 6)
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                    NavigationLink(value: AppRoute.festivalDetail(item.0.name, item.1)) {
                        HStack(spacing: 0) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(String(format: "%02d-%02d", item.1.month, item.1.day))
                                    .font(.system(size: 13, weight: .medium))
                                    .foregroundStyle(AppColor.accentSoft)
                                Text(LunarEngine.dayOf(item.1).weekName)
                                    .font(.system(size: 10))
                                    .foregroundStyle(AppColor.textTertiary)
                            }
                            .frame(width: 56, alignment: .leading)
                            Text(item.0.name)
                                .font(.system(size: 14))
                                .foregroundStyle(AppColor.textPrimary)
                                .lineLimit(1)
                            Spacer()
                            Text(daysText(item.1))
                                .font(.system(size: 11))
                                .foregroundStyle(AppColor.textSecondary)
                            ApkIconView(.rowArrow)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                    }
                    .buttonStyle(.plain)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(AppColor.cardBg)
            .clipShape(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous).stroke(AppColor.warmCardBorder, lineWidth: 1))
            .padding(.horizontal, 10)
        }
    }

    private func daysText(_ d: SolarDate) -> String {
        let days = d.epochDay - date.epochDay
        return days == 0 ? "今天" : "\(days)天后"
    }
}
