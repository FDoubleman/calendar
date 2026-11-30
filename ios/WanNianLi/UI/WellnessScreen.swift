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

/// 表盘：APK 四层素材 + 时针/分针/秒针。
struct WellnessDialView: View {
    let date: Date

    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            let hour = Calendar.current.component(.hour, from: date)
            let minute = Calendar.current.component(.minute, from: date)
            let second = Calendar.current.component(.second, from: date)
            ZStack {
                Image("wellness_dial_outer").resizable().frame(width: side, height: side)
                Image("wellness_dial_selected")
                    .resizable()
                    .frame(width: side * 0.92, height: side * 0.92)
                    .rotationEffect(.degrees(Double(hour) * 15))
                Image("wellness_dial_body")
                    .resizable()
                    .frame(width: side * 0.92, height: side * 0.92)
                Image("wellness_dial_wuxing")
                    .resizable()
                    .frame(width: side * 0.48, height: side * 0.48)
                Canvas { ctx, size in
                    let c = CGPoint(x: size.width / 2, y: size.height / 2)
                    let r = min(size.width, size.height) / 2
                    func hand(_ angle: Double, _ length: CGFloat, _ color: Color, _ width: CGFloat) {
                        let a = (angle - 90) * .pi / 180
                        var path = Path()
                        path.move(to: c)
                        path.addLine(to: CGPoint(x: c.x + cos(a) * r * length, y: c.y + sin(a) * r * length))
                        ctx.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: width, lineCap: .round))
                    }
                    let hourAngle = (Double(hour % 12) + Double(minute) / 60) * 30
                    hand(hourAngle, 0.20, Color(hex: 0x4A2412), 7)
                    hand(Double(minute) * 6, 0.30, Color(hex: 0x4A2412), 4)
                    hand(Double(second) * 6, 0.34, Color(hex: 0xF26B21), 2)
                    ctx.fill(Path(ellipseIn: CGRect(x: c.x - 5, y: c.y - 5, width: 10, height: 10)), with: .color(Color(hex: 0x4A2412)))
                }
                .frame(width: side, height: side)
            }
            .frame(width: side, height: side)
        }
        .aspectRatio(1, contentMode: .fit)
    }
}

/// 日历页的时历养生卡。
/// 日历首页「时历养生」卡（逐项对齐 Android `WellnessCard` / `view_calendar_shili_wellness_card.xml`）。
///
/// 卡高 211.4pt、竖向渐变 `#FFEFD5 → #FFE4C0`、12pt 圆角；底部装饰图 72.9pt；
/// 表盘 144pt（left 15 / top 52）、时辰胶囊（left 179 / top 52、28pt 高、圆角 15）、
/// 宜/忌两行（left 177 / top 95.4，徽章 27pt + 5pt 圆点 + 15pt 文案）。
struct WellnessCard: View {
    private var shichen: ShichenNow { .current() }
    private var period: WellnessPeriod { WellnessData.period(for: shichen) }

    var body: some View {
        ZStack(alignment: .topLeading) {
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
                .padding(.leading, 12)
                .padding(.top, 12)
                .frame(height: 25, alignment: .center)

            HStack(spacing: 1) {
                Text("查看详情").font(.system(size: 14)).foregroundStyle(Color(hex: 0x222222))
                Image("ic_home_card_more_gray")
                    .renderingMode(.template)
                    .resizable()
                    .frame(width: 11, height: 11)
                    .foregroundStyle(Color(hex: 0x222222))
            }
            .opacity(0.5)
            .frame(maxWidth: .infinity, alignment: .trailing)
            .padding(.trailing, 10)
            .offset(y: 2.6)
            .frame(height: 44, alignment: .center)

            WellnessDialView(date: Date())
                .frame(width: 144, height: 144)
                .offset(x: 15, y: 52)

            Text("\(shichen.name) \(period.range)")
                .font(.system(size: 16, weight: .bold))
                .foregroundStyle(Color(hex: 0xA1301F))
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .center)
                .frame(height: 28)
                .background(Color(hex: 0xA1301F).opacity(0.08))
                .clipShape(RoundedRectangle(cornerRadius: 15, style: .continuous))
                .padding(.leading, 179)
                .padding(.trailing, 12)
                .offset(y: 52)

            VStack(alignment: .leading, spacing: 16.6) {
                wellnessItems(badge: "img_slys_yi", dot: Color(hex: 0x09924D), items: period.yi)
                wellnessItems(badge: "img_slys_ji", dot: Color(hex: 0xC81F16), items: period.ji)
            }
            .padding(.leading, 177)
            .padding(.trailing, 12)
            .offset(y: 95.4)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 211.4)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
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
                            .foregroundStyle(Color(hex: 0x53140A))
                            .lineLimit(1)
                    }
                    .frame(height: 17.7)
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

    var start: String { String(range.prefix(2)) }
    var end: String { String(range.suffix(5).prefix(2)) }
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
        "未时": .init(name: "未时", range: "13:00-15:00", detail: "未时为小肠经当令，小肠主受盛化物、分清泌浊。此时小肠正吸收午餐营养，宜静养、多喝水，帮助营养输布与代谢废物排出。", detailYi: "宜消化午餐、梳理思虑。", detailJi: "忌剧烈运动、油腻辛辣。", tag: "小肠经当令，五行属土", yi: ["宜消化午餐", "宜梳理思虑"], ji: ["忌剧烈运动", "忌油腻辛辣"]),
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
            ji: base.ji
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
