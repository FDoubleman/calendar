import SwiftUI

/// 时历养生（对应 Android `WellnessScreen` / 官方 `ShiliWellnessActivity`）。
struct WellnessScreen: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { context in
            let period = WellnessData.period(for: ShichenNow.current(context.date))
            VStack(spacing: 0) {
                RedTopBar(height: Metrics.titleBarHeight) {
                    HStack {
                        BackButton { dismiss() }
                        Spacer()
                        Text("时历养生").font(.system(size: 18, weight: .medium)).foregroundStyle(.white)
                        Spacer()
                        ShareLink(item: share(period, at: context.date)) {
                            Text("分享").font(.system(size: 14)).foregroundStyle(.white)
                        }
                        .frame(width: 36, alignment: .trailing)
                    }
                }

                ScrollView(showsIndicators: false) {
                    VStack(spacing: 10) {
                        clockBar(at: context.date, period: period)
                        WellnessDialView(date: context.date)
                            .padding(.horizontal, 14)
                            .padding(.top, 8)
                        yiJiCard(period)
                        adviceCard(period)
                        HStack(spacing: 12) {
                            Image("wellness_line_left").resizable().frame(width: 42, height: 7)
                            Text("十二时辰养生")
                                .font(.system(size: 18, weight: .bold))
                                .foregroundStyle(Color(hex: 0xA1301F))
                            Image("wellness_line_right").resizable().frame(width: 42, height: 7)
                        }
                        .padding(.top, 8)
                        Text("内容取自《中华万年历》时历养生资料，仅供日常参考，不能替代医疗建议。")
                            .font(.system(size: 10))
                            .foregroundStyle(Color(hex: 0xB49771))
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 20)
                            .padding(.bottom, 24)
                    }
                    .padding(.horizontal, 14)
                    .padding(.top, 12)
                }
            }
            .background(Color(hex: 0xFAE9D3))
            .navigationBarBackButtonHidden(true)
            .toolbar(.hidden, for: .navigationBar)
            .toolbar(.hidden, for: .tabBar)
        }
    }

    private func clockBar(at date: Date, period: WellnessPeriod) -> some View {
        let day = AlmanacRepository.shared.detailOf(.today).day
        let h = Calendar.current.component(.hour, from: date)
        let branch = ((h + 1) / 2) % 12
        let stem = (day.dayGanIndex * 2 + branch) % 10
        let hourGanzhi = "\(LunarEngine.gan[stem])\(LunarEngine.zhi[branch])时"
        let calendar = Calendar.current
        let hh = String(format: "%02d", calendar.component(.hour, from: date))
        let mm = String(format: "%02d", calendar.component(.minute, from: date))
        let ss = String(format: "%02d", calendar.component(.second, from: date))
        return HStack(spacing: 4) {
            Text("\(day.ganzhi.year)年 \(day.ganzhi.month)月 \(day.ganzhi.day)日 \(hourGanzhi)")
                .font(.system(size: 14))
                .foregroundStyle(Color(hex: 0x53140A))
                .lineLimit(1)
            Spacer(minLength: 4)
            timeCell(hh); Text(":").font(.system(size: 14)).foregroundStyle(Color(hex: 0x53140A))
            timeCell(mm); Text(":").font(.system(size: 14)).foregroundStyle(Color(hex: 0x53140A))
            timeCell(ss)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(Color(hex: 0xFFF2E0))
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Color(hex: 0xE7CDAB), lineWidth: 1))
    }

    private func timeCell(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 14))
            .foregroundStyle(Color(hex: 0x53140A))
            .frame(width: 26, height: 26)
            .background(Color(hex: 0xFFE1BB))
            .clipShape(RoundedRectangle(cornerRadius: 5, style: .continuous))
    }

    private func yiJiCard(_ period: WellnessPeriod) -> some View {
        VStack(spacing: 10) {
            Text("\(period.name) \(period.range)")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(Color(hex: 0xA1301F))
            HStack(alignment: .center, spacing: 0) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 7) {
                        Image("wellness_badge_yi").resizable().frame(width: 24, height: 24)
                        VStack(alignment: .leading, spacing: 3) {
                            ForEach(period.yi, id: \.self) { item in
                                HStack(spacing: 6) {
                                    Circle().fill(Color(hex: 0x09924D)).frame(width: 4, height: 4)
                                    Text(item).font(.system(size: 13)).foregroundStyle(Color(hex: 0x53140A))
                                }
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Rectangle().fill(Color(hex: 0xBD7D34).opacity(0.1)).frame(width: 1, height: 40)
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 7) {
                        Image("wellness_badge_ji").resizable().frame(width: 24, height: 24)
                        VStack(alignment: .leading, spacing: 3) {
                            ForEach(period.ji, id: \.self) { item in
                                HStack(spacing: 6) {
                                    Circle().fill(Color(hex: 0xC81F16)).frame(width: 4, height: 4)
                                    Text(item).font(.system(size: 13)).foregroundStyle(Color(hex: 0x53140A))
                                }
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.leading, 12)
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 12)
        .background(Color(hex: 0xFFF2E0))
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Color(hex: 0xE7CDAB), lineWidth: 1))
    }

    private func adviceCard(_ period: WellnessPeriod) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("时辰养生建议")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundStyle(Color(hex: 0xA1301F))
                Spacer()
                Text(period.tag)
                    .font(.system(size: 10))
                    .foregroundStyle(Color(hex: 0xA1301F))
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(Color(hex: 0xA1301F).opacity(0.08))
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            }
            Text(period.detail)
                .font(.system(size: 14))
                .foregroundStyle(Color(hex: 0x53140A))
                .lineSpacing(6)
            Text("宜：\(period.detailYi)")
                .font(.system(size: 13))
                .foregroundStyle(Color(hex: 0x3E7D4A))
            Text("忌：\(period.detailJi)")
                .font(.system(size: 13))
                .foregroundStyle(Color(hex: 0xB23B2E))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(Color(hex: 0xFFF2E0))
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Color(hex: 0xE7CDAB), lineWidth: 1))
    }

    private func share(_ period: WellnessPeriod, at date: Date) -> String {
        let day = AlmanacRepository.shared.detailOf(.today).day
        return """
        【时历养生】\(day.ganzhi.year)年 \(day.ganzhi.month)月 \(day.ganzhi.day)日 \(period.name) \(period.range)
        宜：\(period.yi.joined(separator: "、"))
        忌：\(period.ji.joined(separator: "、"))
        \(period.detail)
        """
    }
}

/// 表盘：APK 四层素材 + 时针/分针/秒针位图。
///
/// 绘制顺序、比例、角度逐项照抄官方 `ShiliWellnessDialView.onDraw()`：
/// - `outer` 铺满；`selected` / `body` 内缩 `0.07971015`、尺寸 `0.84057975`，
///   `selected` 按当前时辰 ordinal × 30° 旋转；
/// - `wuxing` 偏移 `0.2768116`、尺寸 `0.4463768`（在 144pt 盘面上即 64.3pt、居中）；
/// - 三根指针位图尺寸 `0.3768116`，绕外圆中心旋转：分针 `m*6°`、秒针 `s*6°`。
///
/// 时针按页面区分：
/// - 日历首页卡片：24 小时盘面 `(h + m/60)*15°`，与官方首页卡片截图一致（未时 13:58 指向左下）；
/// - 时历养生详情页：12 小时盘面 `((h%12) + m/60)*30°`，与官方详情页截图一致
///   （15:13 时针与分针都指向右上）。
///
/// 时间由外层 `TimelineView` 每秒注入一次，秒针每秒走 6°，指针持续走动。
struct WellnessDialView: View {
    let date: Date
    /// 首页卡片按 24 小时盘面走针；详情页按 12 小时盘面。
    var uses24HourHand: Bool = false

    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            let calendar = Calendar.current
            let hour = calendar.component(.hour, from: date)
            let minute = calendar.component(.minute, from: date)
            let second = calendar.component(.second, from: date)
            let minuteF = Double(minute) + Double(second) / 60
            let periodOrdinal = ((hour + 1) / 2) % 12
            let hourAngle = uses24HourHand
                ? (Double(hour) + minuteF / 60) * 15
                : (Double(hour % 12) + minuteF / 60) * 30

            ZStack {
                dialImage("shili_wellness_dial_outer", side: side)
                dialImage("shili_wellness_dial_selected", side: side * 0.84057975)
                    .rotationEffect(.degrees(Double(periodOrdinal) * 30))
                dialImage("shili_wellness_dial_body", side: side * 0.84057975)
                dialImage("shili_wellness_dial_wuxing", side: side * 0.4463768)
                dialImage("shili_wellness_dial_hour", side: side * 0.3768116)
                    .rotationEffect(.degrees(hourAngle))
                dialImage("shili_wellness_dial_minute", side: side * 0.3768116)
                    .rotationEffect(.degrees(minuteF * 6))
                dialImage("shili_wellness_dial_second", side: side * 0.3768116)
                    .rotationEffect(.degrees(Double(second) * 6))
            }
            .frame(width: side, height: side)
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityLabel("时历养生实时时钟")
    }

    private func dialImage(_ name: String, side: CGFloat) -> some View {
        Image(name)
            .resizable()
            .interpolation(.high)
            .frame(width: side, height: side)
    }
}

/// 日历首页「时历养生」卡（逐项对齐官方 `view_calendar_shili_wellness_card.xml`）。
///
/// 卡宽 = 屏宽 - 20pt、卡高 211.4pt、竖向渐变 `#FFEFD5 → #FFE4C0`、12pt 圆角；
/// 底部装饰图 72.9pt；表盘 144pt（left 20 / top 52）、时辰胶囊（left 184 / top 53、right 15、
/// 28pt 高、圆角 15、8% #A1301F）、宜/忌两块（left 184 / top 97.4、right 15，
/// 徽章 27pt + 9pt 间距 + 5pt 圆点 + 15pt 文案，文案 70% 不透明度）。
///
/// 每个自然秒重绘一次：表盘秒针每秒走 6°，分针/时针同步推进；跨时辰时胶囊与宜忌自动换。
struct WellnessCard: View {
    /// 对齐到整秒的时间轴：`TimelineView(.periodic(from: .now, by: 1))` 的相位取决于视图创建时刻，
    /// 会让秒针在「.37 秒」这种非整秒位置跳；取整到当前整秒作为起点，可保证与原版 ticker 一样整秒跳动。
    private static let tickStart = Date(timeIntervalSince1970: Date().timeIntervalSince1970.rounded(.down))

    var body: some View {
        TimelineView(.periodic(from: Self.tickStart, by: 1)) { context in
            card(at: context.date)
        }
    }

    private func card(at date: Date) -> some View {
        let shichen = ShichenNow.current(date)
        let period = WellnessData.period(for: shichen)

        return ZStack(alignment: .topLeading) {
            LinearGradient(colors: [Color(hex: 0xFFEFD5), Color(hex: 0xFFE4C0)],
                           startPoint: .top, endPoint: .bottom)

            Image("shili_wellness_card_bottom")
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fill)
                .frame(maxWidth: .infinity)
                .frame(height: 72.9)
                .clipped()
                .frame(maxHeight: .infinity, alignment: .bottom)

            Text("时历养生")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(Color(hex: 0x222222))
                // 先锁定 25pt 文案行盒，再补 12pt 外边距；顺序反过来会让 `.frame`
                // 把上面 12pt padding 压扁，标题会贴到卡顶（与官方截图差 8pt）。
                .frame(height: 25, alignment: .center)
                .padding(.leading, 12)
                .padding(.top, 12)

            HStack(spacing: 1) {
                Text("查看详情").font(.system(size: 14)).foregroundStyle(Color(hex: 0x222222))
                Image("icon_home_card_more_gray")
                    .renderingMode(.template)
                    .resizable()
                    .frame(width: 11, height: 11)
                    .foregroundStyle(Color(hex: 0x222222))
            }
            .opacity(0.5)
            .frame(maxWidth: .infinity, alignment: .trailing)
            .padding(.trailing, 10)
            .offset(y: 3.3)
            .frame(height: 44, alignment: .center)

            WellnessDialView(date: date, uses24HourHand: true)
                .frame(width: 144, height: 144)
                .offset(x: 20, y: 52)

            Text("\(shichen.name) \(period.homeRange)")
                .font(.system(size: 17.5, weight: .bold))
                .foregroundStyle(Color(hex: 0xA1301F))
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .center)
                .frame(height: 28)
                .background(Color(hex: 0xA1301F).opacity(0.08))
                .clipShape(RoundedRectangle(cornerRadius: 15, style: .continuous))
                .padding(.leading, 184)
                .padding(.trailing, 15)
                .offset(y: 53)

            VStack(alignment: .leading, spacing: 9.1) {
                wellnessItems(badge: "wellness_badge_yi", dot: Color(hex: 0x09924D), items: period.homeYi)
                wellnessItems(badge: "wellness_badge_ji", dot: Color(hex: 0xC81F16), items: period.homeJi)
            }
            .padding(.leading, 184)
            .padding(.trailing, 15)
            .offset(y: 97.4)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 211.4)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .padding(.horizontal, 10)
    }

    private func wellnessItems(badge: String, dot: Color, items: [String]) -> some View {
        HStack(alignment: .center, spacing: 9) {
            Image(badge)
                .resizable()
                .interpolation(.high)
                .aspectRatio(contentMode: .fit)
                .frame(width: 27, height: 27)
            VStack(alignment: .leading, spacing: 2) {
                ForEach(Array(items.prefix(2).enumerated()), id: \.offset) { _, item in
                    HStack(spacing: 7) {
                        Circle().fill(dot).frame(width: 5, height: 5)
                        Text(item)
                            .font(.system(size: 15))
                            .foregroundStyle(Color(hex: 0x53140A).opacity(0.7))
                            .lineLimit(1)
                    }
                    .frame(height: 21.3)
                }
            }
            Spacer(minLength: 0)
        }
    }
}

// MARK: - 数据

struct WellnessPeriod {
    let name: String
    let range: String
    let detail: String
    let detailYi: String
    let detailJi: String
    let tag: String
    let yi: [String]
    let ji: [String]
    /// 首页卡片短句（官方首页卡片与详情页文案并不完全一致，例如未时卡片为
    /// 「宜轻量运动 / 宜梳理思虑 / 忌午睡过长 / 忌剧烈运动」）。
    let homeYi: [String]
    let homeJi: [String]

    init(name: String, range: String, detail: String, detailYi: String, detailJi: String,
         tag: String, yi: [String], ji: [String],
         homeYi: [String]? = nil, homeJi: [String]? = nil) {
        self.name = name
        self.range = range
        self.detail = detail
        self.detailYi = detailYi
        self.detailJi = detailJi
        self.tag = tag
        self.yi = yi
        self.ji = ji
        self.homeYi = homeYi ?? yi
        self.homeJi = homeJi ?? ji
    }

    var start: String { String(range.prefix(2)) }
    var end: String { String(range.suffix(5).prefix(2)) }

    /// 首页卡片的短区间，与官方 `ShiliWellnessPeriod.homeTimeRange` 同格式：`13点–15点`。
    var homeRange: String {
        let parts = range.split(separator: "-")
        guard parts.count == 2 else { return range }
        return "\(parts[0].prefix(2))点–\(parts[1].prefix(2))点"
    }
}

private struct HealthTimeDTO: Decodable {
    let time_type: Int
    let time_range: String
    let time_name: String
    let health_part: String
    let health_detail: String
    let health_yi: String
    let health_ji: String
}

enum WellnessData {
    private static var loaded = false
    private static var raw: [String: HealthTimeDTO] = [:]

    private static let fallback: [String: WellnessPeriod] = [
        "子时": .init(name: "子时", range: "23:00-01:00", detail: "此时胆经当令，宜进入睡眠，让阳气初生。", detailYi: "宜安静入睡，保护初生阳气。", detailJi: "忌熬夜、剧烈用脑。", tag: "胆经当令，五行属水", yi: ["宜安睡养胆", "宜静心"], ji: ["忌熬夜", "忌进食"]),
        "丑时": .init(name: "丑时", range: "01:00-03:00", detail: "此时肝经当令，熟睡有助于肝脏修复与藏血。", detailYi: "宜保持熟睡，让肝脏得到充足能量。", detailJi: "忌饮酒、熬夜。", tag: "肝经当令，五行属土", yi: ["宜熟睡养肝", "宜深睡"], ji: ["忌饮酒", "忌熬夜"]),
        "寅时": .init(name: "寅时", range: "03:00-05:00", detail: "肺经当令，人体气血开始重新分配，宜处于深度睡眠。", detailYi: "宜保持深度睡眠，注意保暖。", detailJi: "忌过早起床晨练。", tag: "肺经当令，五行属木", yi: ["宜深度睡眠", "宜保暖"], ji: ["忌早起晨练", "忌受凉"]),
        "卯时": .init(name: "卯时", range: "05:00-07:00", detail: "大肠经当令，喝杯温水有助于排便与排毒。", detailYi: "宜喝温水、按时排便。", detailJi: "忌久卧、憋便。", tag: "大肠经当令，五行属木", yi: ["宜喝温水", "宜排便"], ji: ["忌久卧", "忌憋便"]),
        "辰时": .init(name: "辰时", range: "07:00-09:00", detail: "胃经当令，是吃早餐、营养吸收最快的时间。", detailYi: "宜按时吃温热早餐。", detailJi: "忌空腹、生冷。", tag: "胃经当令，五行属土", yi: ["宜吃早餐", "宜温热饮食"], ji: ["忌空腹", "忌生冷"]),
        "巳时": .init(name: "巳时", range: "09:00-11:00", detail: "脾经当令，宜慢慢喝水，让脾脏保持活跃。", detailYi: "宜多喝水、缓慢饮。", detailJi: "忌辛辣燥热。", tag: "脾经当令，五行属火", yi: ["宜多喝水", "宜缓慢饮"], ji: ["忌辛辣", "忌燥热"]),
        "午时": .init(name: "午时", range: "11:00-13:00", detail: "心经当令，适度午睡对养心大有好处。", detailYi: "宜适度午睡、静心养神。", detailJi: "忌剧烈运动、情绪激动。", tag: "心经当令，五行属火", yi: ["宜适度午睡", "宜静心"], ji: ["忌剧烈运动", "忌情绪激动"]),
        "未时": .init(name: "未时", range: "13:00-15:00", detail: "未时为小肠经当令，小肠主受盛化物、分清泌浊。此时小肠正吸收午餐营养，宜静养、多喝水，帮助营养输布与代谢废物排出。", detailYi: "宜消化午餐、梳理思虑。", detailJi: "忌剧烈运动、油腻辛辣。", tag: "小肠经当令，五行属土", yi: ["宜消化午餐", "宜梳理思虑"], ji: ["忌剧烈运动", "忌油腻辛辣"], homeYi: ["宜轻量运动", "宜梳理思虑"], homeJi: ["忌午睡过长", "忌剧烈运动"]),
        "申时": .init(name: "申时", range: "15:00-17:00", detail: "膀胱经当令，是身体排毒与补水的时段。", detailYi: "宜多喝水、适当活动。", detailJi: "忌憋尿、久坐。", tag: "膀胱经当令，五行属金", yi: ["宜多喝水", "宜适当活动"], ji: ["忌憋尿", "忌久坐"]),
        "酉时": .init(name: "酉时", range: "17:00-19:00", detail: "肾经当令，宜注意休息，不宜过劳。", detailYi: "宜休息、按摩肾经。", detailJi: "忌过劳、大量饮水。", tag: "肾经当令，五行属金", yi: ["宜休息", "宜按摩肾经"], ji: ["忌过劳", "忌大量饮水"]),
        "戌时": .init(name: "戌时", range: "19:00-21:00", detail: "心包经当令，晚饭后散步有助于消化与护心。", detailYi: "宜散步、保持心情舒畅。", detailJi: "忌晚餐过饱、情绪波动。", tag: "心包经当令，五行属土", yi: ["宜散步", "宜心情舒畅"], ji: ["忌晚餐过饱", "忌情绪波动"]),
        "亥时": .init(name: "亥时", range: "21:00-23:00", detail: "三焦经当令，睡前泡脚有助于排寒助眠。", detailYi: "宜泡脚、尽早入睡。", detailJi: "忌多喝水、熬夜。", tag: "三焦经当令，五行属水", yi: ["宜泡脚", "宜早睡"], ji: ["忌多喝水", "忌熬夜"]),
    ]

    static func period(for shichen: ShichenNow) -> WellnessPeriod {
        let base = fallback[shichen.name] ?? fallback["未时"]!
        loadIfNeeded()
        guard let dto = raw[shichen.name] else { return base }
        return WellnessPeriod(
            name: base.name,
            range: normalize(dto.time_range),
            detail: dto.health_detail,
            detailYi: dto.health_yi,
            detailJi: dto.health_ji,
            tag: "\(dto.health_part)经当令，五行属\(element(shichen.name))",
            yi: base.yi,
            ji: base.ji,
            homeYi: base.homeYi,
            homeJi: base.homeJi
        )
    }

    private static func loadIfNeeded() {
        guard !loaded else { return }
        loaded = true
        guard let url = AlmanacRepository.resourceURL("health_time", "json"),
              let data = try? Data(contentsOf: url),
              let list = try? JSONDecoder().decode([HealthTimeDTO].self, from: data) else { return }
        raw = Dictionary(uniqueKeysWithValues: list.map { ($0.time_name, $0) })
    }

    private static func normalize(_ text: String) -> String {
        let nums = text.split(whereSeparator: { !$0.isNumber }).compactMap { Int($0) }
        guard nums.count >= 2 else { return text }
        return String(format: "%02d:00-%02d:00", nums[0], nums[1])
    }

    private static func element(_ name: String) -> String {
        switch name {
        case "子时", "亥时": return "水"
        case "丑时", "辰时", "未时", "戌时": return "土"
        case "寅时", "卯时": return "木"
        case "巳时", "午时": return "火"
        default: return "金"
        }
    }
}
