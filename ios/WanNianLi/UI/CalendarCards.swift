import SwiftUI

/// 黄历摘要卡（书法大字 + 节日/干支行 + 周次宜忌行）。
///
/// 以 iPhone 原版截图（2026-12-01，节日态）＋ Android 反编译布局为准：
/// - 卡底 `#FFF8EC`、圆角 12pt、右上角 `bg_img_home_huangli_texture` 纹理（86×86pt 原图）；
/// - 大字农历书法 29pt `#D64E2F`；第二行有节日时显示「·节日」列表（最多 3 个、8pt 间隔、
///   3pt 圆点 #888 + 13pt #888），无节日时显示干支（13pt #888）；
/// - 第三行周次 13pt #222 + 18pt 宜/忌印章 + 11pt 更多箭头；
/// - 原版右上角是广告位（真机截图里的「日程查询」胶囊是服务端广告），本工程不复刻广告，
///   故该位置留空。
struct AlmanacSummaryCard: View {
    let date: SolarDate

    @Environment(\.colorScheme) private var colorScheme

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }
    private var isToday: Bool { date == .today }

    /// 当日节日（官方摘要卡 `jieRi` 数组，最多展示 3 个）。
    private var festivals: [String] {
        FestivalRepository.shared.festivalsOf(detail.day).map(\.name)
    }

    var body: some View {
        let d = detail
        VStack(alignment: .leading, spacing: 0) {
            Text(Calligraphy.text(d.day.lunarDisplay))
                .font(Calligraphy.font(29))
                .tracking(0.7)
                .foregroundStyle(AppColor.accentSoft)
                .accessibilityIdentifier("calendar.summary.lunar")
                .accessibilityLabel(d.day.lunarDisplay)

            Spacer().frame(height: 10.0)

            festivalRow
                .frame(height: 16, alignment: .topLeading)

            Spacer().frame(height: 10.4)

            weekRow(d)
        }
        .padding(.leading, 10)
        .padding(.trailing, 10)
        .padding(.top, 11.3)
        .padding(.bottom, 7)
        .background(summaryCardBackground)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .padding(.horizontal, 10)
    }

    // MARK: - 第二行：节日列表 / 干支

    @ViewBuilder private var festivalRow: some View {
        if festivals.isEmpty {
            Text(ganzhiLine)
                .font(.system(size: 13))
                .tracking(0.55)
                .foregroundStyle(Color(hex: 0x888888))
                .lineLimit(1)
                .accessibilityIdentifier("calendar.summary.ganzhi")
        } else {
            HStack(spacing: 8) {
                ForEach(Array(festivals.prefix(3).enumerated()), id: \.offset) { _, name in
                    HStack(spacing: 2) {
                        Circle()
                            .fill(Color(hex: 0x888888))
                            .frame(width: 3, height: 3)
                        Text(name)
                            .font(.system(size: 13))
                            .tracking(0.8)
                            .foregroundStyle(Color(hex: 0x888888))
                            .lineLimit(1)
                    }
                }
                Spacer(minLength: 0)
            }
            .accessibilityIdentifier("calendar.summary.festival")
        }
    }

    /// 官方 `tv_festival`：`丙午年 己亥月 己酉日[属马]`（中间单空格）。
    private var ganzhiLine: String {
        let day = detail.day
        return "\(day.ganzhi.year)年 \(day.ganzhi.month)月 \(day.ganzhi.day)日[属\(day.zodiac)]"
    }

    // MARK: - 第三行：周次 + 宜忌

    private func weekRow(_ d: AlmanacDetail) -> some View {
        HStack(alignment: .top, spacing: 0) {
            Text(summaryWeekLine)
                .font(.system(size: 13))
                .foregroundStyle(AppColor.textPrimary)
                .offset(x: 0.29, y: -2.57)
            Spacer().frame(width: 10.0)
            Image("home_summary_yi")
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 18, height: 18)
                // 官方 18dp 印章在行内垂直居中，比 13dp 文字高约 3.7pt；HStack 顶部对齐
                // 会把印章压低，这里上移 3.7pt 对齐原版 ink。
                .offset(y: -3.7)
            Spacer().frame(width: 2)
            Text(yiJiText(d.yi))
                .font(.system(size: 13))
                .foregroundStyle(AppColor.textPrimary)
                .lineLimit(1)
                .offset(y: -2.57)
            Spacer().frame(width: 13.6)
            Image("home_summary_ji")
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 18, height: 18)
                .offset(y: -3.7)
            Spacer().frame(width: 2)
            Text(yiJiText(d.ji))
                .font(.system(size: 13))
                .foregroundStyle(AppColor.textPrimary)
                .lineLimit(1)
                .offset(y: -2.57)
            Spacer().frame(width: 7.4)
            Image("ic_home_yi_ji_more")
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 11, height: 11)
        }
    }

    // MARK: - 卡底

    private var summaryCardBackground: some View {
        ZStack(alignment: .topTrailing) {
            Color.dynamic(light: 0xFFF8EC, dark: 0x2A2019)
            if colorScheme == .light {
                // 官方 `res/drawable-xxhdpi/bg_img_home_huangli_texture.webp`（258px@3x = 86pt），
                // CardView 内 ImageView `layout_gravity="end"` 原尺寸贴在右上角。
                Image("bg_home_huangli_texture")
                    .frame(width: 86, height: 86)
                    .accessibilityHidden(true)
            }
        }
    }

    /// 官方 `summaryWeekLine`：`第N周 周X`，非今天追加 ` N 天后/天前`（单空格）。
    private var summaryWeekLine: String {
        let dayDelta = date.epochDay - SolarDate.today.epochDay
        var text = "第\(detail.day.weekOfYear)周 \(detail.day.weekName)"
        if dayDelta != 0 {
            text += " \(abs(dayDelta))\(dayDelta < 0 ? "天前" : "天后")"
        }
        return text
    }

    /// 官方 `homeYiJiDescription`：按码点截断，单字词跳过，今天 6 码点/3 词、其它 4 码点/2 词。
    private func yiJiText(_ words: [String]) -> String {
        guard !words.isEmpty else { return "暂无" }
        let maxCodepoints = isToday ? 6 : 4
        let maxWords = isToday ? 3 : 2
        var parts: [String] = []
        var used = 0
        for word in words.prefix(maxWords) {
            let count = word.count
            if count < 2 { continue }
            if used + count > maxCodepoints { continue }
            parts.append(word)
            used += count
        }
        return parts.isEmpty ? "暂无" : parts.joined(separator: " ")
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
    /// 由日历页注入，用于「时辰卡 → 时历养生卡」定位（对应 Android `wellnessRequester.bringIntoView()`）。
    var scrollProxy: ScrollViewProxy? = nil
    @ObservedObject private var weather = WeatherCache.shared

    private var shichen: ShichenNow { ShichenNow.current() }

    var body: some View {
        // 卡宽按 iPhone 原版截图实测：天气卡 186.2pt、功能卡各 92.9pt、间距 5pt
        // （整行 382pt = 屏宽 402 - 左右 10pt）。
        HStack(spacing: 0) {
            Button { selection = 2 } label: { weatherCard }
                .buttonStyle(.plain)
                // 整行内容宽 = 屏宽-20；天气占 48.74%。（原版截图量测，非 50/50）
                .containerRelativeFrame(.horizontal) { length, _ in length * 0.4874 - 9.75 }

            HStack(spacing: 0) {
                NavigationLink(value: AppRoute.auspicious) {
                    functionCard(title: "查吉日") {
                        Image("ic_tile_ji")
                            .resizable()
                            .interpolation(.high)
                            .aspectRatio(contentMode: .fit)
                            .frame(height: 30)
                            .padding(.leading, 4)
                    }
                }
                .buttonStyle(.plain)
                .padding(.leading, 5)
                .frame(maxWidth: .infinity, alignment: .leading)

                // 官方 `ShichenMiniCard(onClick = onWellness)`：点当前时辰 → 定位到时历养生卡，
                // 不是切「我的」Tab（此前误写成 selection = 3）。
                Button {
                    withAnimation(.easeOut(duration: 0.25)) {
                        scrollProxy?.scrollTo("calendar.wellness", anchor: .center)
                    }
                } label: {
                    functionCard(title: shichen.action) {
                        // 官方是服务端下发的手写书法图片（APK `HomePunchBarBean.shichen[].icon`）：
                        // 毛笔字形 + 右下角红色小方角标。这里用 OFL 毛笔字体近似字形，
                        // 横向压到原版 41.5pt 宽，角标按原版位置（x≈42.5、贴书法下沿）。
                        ZStack(alignment: .topLeading) {
                            Text(shichen.name)
                                .font(Calligraphy.brushFont(26))
                                .foregroundStyle(Color(hex: 0x0D0C0C))
                                .scaleEffect(x: 0.86, y: 1.0, anchor: .leading)
                                .offset(x: 2, y: 3.9)
                            Text(String(shichen.name.prefix(1)))
                                .font(.system(size: 5))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 0.5)
                                .padding(.vertical, 0.25)
                                .background(Color(hex: 0xBA0C09))
                                .clipShape(RoundedRectangle(cornerRadius: 1.2, style: .continuous))
                                .offset(x: 47, y: 21.6)
                        }
                        .frame(width: 58, height: 32, alignment: .topLeading)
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
                        .font(.system(size: 21, weight: .bold))
                        .foregroundStyle(Color(hex: 0x007AFF))
                        .offset(y: -1)
                    Spacer()
                    // 原版三小卡与天气页同一套彩色天气图标（`new_weather_*`）；
                    // 此前误用了 APK 的扁平 `icon_weather_calendar_*`。
                    Image(Weather15Icon.name(weather.snapshot?.now.icon ?? "104", night: false))
                        .resizable()
                        .interpolation(.high)
                        .aspectRatio(contentMode: .fit)
                        .frame(width: 30, height: 30)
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
            .padding(.top, 4.3)
            .padding(.bottom, 7.5)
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
        case 15, 16: return .init(name: "申时", action: "利膀胱", range: "15:00-17:00")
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
                NavigationLink(value: AppRoute.festivalList(0)) { tool(.toolFestival, "节日节气") }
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
                Text(String(format: "%d 年", year)).font(.system(size: 17, weight: .medium))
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
