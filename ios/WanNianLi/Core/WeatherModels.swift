import Foundation

/// 一条生活指数（对应 Android `LifeIndexItem`）。
///
/// 原版 `basic_life_indexes`（穿衣/雨具两条生活提示）与 `all_life_indexes`
/// （生活服务 4×4 宫格）字段一一对应；和风没有同款扩展字段时由
/// `WeatherClient`/`WeatherFactory` 用 `indices` + 预报推导出同构数据。
struct LifeIndexItem: Identifiable, Hashable {
    var name: String = ""
    var shortName: String = ""
    var value: String = ""
    var valueV2: String = ""
    var desc: String = ""
    var link: String = ""
    var icon: String = ""
    var backgroundColor: String = ""
    var buttonColor: String = ""

    var id: String { name + "|" + shortName }

    var displayTitle: String {
        if !name.isEmpty { return name }
        return shortName.isEmpty ? "生活指数" : shortName
    }

    /// 原版 `WeatherIndexAdapter.tv_text`：`valueV2` 非空取它，否则 `value`。
    var displayValue: String { valueV2.isEmpty ? value : valueV2 }

    /// 原版 `WeatherLifeTipView.getTipValue` 的回退链。
    var tipValue: String {
        let v = displayValue
        if !v.isEmpty { return v }
        if !shortName.isEmpty { return shortName }
        if !desc.isEmpty { return desc }
        return "--"
    }

    var gridLabel: String { shortName }
}

/// 未来 40 日趋势统计（对应 Android `FortyDayTrend`）。
struct FortyDayTrend: Hashable {
    var upDays: Int = 0
    var downDays: Int = 0
    var rainDays: Int = 0
    var snowDays: Int = 0

    var tempText: String {
        var parts: [String] = []
        if upDays > 0 { parts.append("\(upDays)天升温") }
        if downDays > 0 { parts.append("\(downDays)天降温") }
        return parts.isEmpty ? "预计近期气温平稳" : parts.joined(separator: "/")
    }

    var rainText: String {
        var parts: [String] = []
        if rainDays > 0 { parts.append("\(rainDays)天有雨") }
        if snowDays > 0 { parts.append("\(snowDays)天有雪") }
        return parts.isEmpty ? "预计近期无雨水" : parts.joined(separator: "/")
    }

    /// 用 30 天预报推导（Android `Trend40Card` 的同款回退算法）。
    static func derive(from days: [WeatherDaily]) -> FortyDayTrend {
        guard !days.isEmpty else { return FortyDayTrend() }
        var up = 0
        var down = 0
        for (a, b) in zip(days, days.dropFirst()) {
            if b.tempMax - a.tempMax > 0 { up += 1 }
            if a.tempMax - b.tempMax > 0 { down += 1 }
        }
        let rain = days.filter { $0.textDay.contains("雨") }.count
        let snow = days.filter { $0.textDay.contains("雪") }.count
        return FortyDayTrend(upDays: up, downDays: down, rainDays: rain, snowDays: snow)
    }
}

/// 「异常天气详情」的数据结构（对应 Android `WeatherAnomaly`）。
struct WeatherAnomaly: Identifiable, Hashable {
    let id = UUID()
    let desc: String
    let detail: String
    let shortDesc: String
    let icon: String
    let bigIcon: String
    let defenses: [AnomalyDefense]
    let weekly: [WeeklyAnomaly]
    let url: String
}

struct AnomalyDefense: Identifiable, Hashable {
    let id = UUID()
    let icon: String
    let suggests: [String]
}

struct WeeklyAnomaly: Identifiable, Hashable {
    let id = UUID()
    let name: String
    let value: Int
    let icon: String
}

/// APK 内置天气图标 key → 资源名（与 Android `AnomalyIcons.kt` 一致）。
enum AnomalyIcon {
    static func big(_ key: String) -> String {
        switch key {
        case "typhoon", "storm": return "icon_weather_calendar_white_storm"
        case "wind": return "icon_weather_calendar_white_cloudy"
        case "rain": return "icon_weather_calendar_white_rain"
        case "snow", "cold": return "icon_weather_calendar_white_snow"
        case "hail": return "icon_weather_calendar_white_chancesnow"
        case "hot": return "icon_weather_calendar_white_sunny"
        case "dust": return "icon_weather_calendar_white_dust"
        case "fog": return "icon_weather_calendar_white_fog"
        default: return "icon_weather_calendar_white_cloudy"
        }
    }

    static func weekly(_ key: String) -> String {
        switch key {
        case "typhoon", "storm": return "icon_weather_calendar_storm"
        case "wind": return "icon_weather_calendar_cloudy"
        case "rain": return "icon_weather_calendar_rain"
        case "snow", "cold": return "icon_weather_calendar_snow"
        case "hail": return "icon_weather_calendar_chancesnow"
        case "hot": return "icon_weather_calendar_sunny"
        case "dust": return "icon_weather_calendar_dust"
        case "fog": return "icon_weather_calendar_fog"
        default: return "icon_weather_calendar_cloudy"
        }
    }

    /// 与 Android `LifeStyle.icon(item:)` 一一对应的 APK 生活指数图标。
    static func life(_ item: LifeIndexItem) -> String {
        let name = item.name.isEmpty ? item.shortName : item.name
        let short = item.shortName
        func has(_ s: String) -> Bool { name.hasPrefix(s) || short == s }
        // 原版 `WeatherIndexView` 的限行项用专属图标（`ic_weather_xh_tip`）。
        if name.contains("限行") || short.contains("限行") { return "ic_weather_xh_tip" }
        if has("穿衣") { return "zs_dress" }
        if has("雨具") || has("雨伞") { return "zs_raingear" }
        if has("路况") { return "zs_road" }
        if has("约会") { return "zs_date" }
        if has("运动") { return "zs_sport" }
        if has("骑行") { return "zs_cycling" }
        if has("钓鱼") { return "zs_fishing" }
        if has("紫外线") || short == "紫外线强度" { return "zs_uv" }
        if has("晾晒") { return "zs_drying" }
        if has("心情") { return "zs_mood" }
        if has("舒适度") { return "zs_comfort" }
        if has("旅游") { return "zs_travel" }
        if has("洗车") { return "zs_carwash" }
        if has("晨练") { return "zs_morning" }
        if has("感冒") { return "zs_cold" }
        if has("过敏") { return "zs_allergy" }
        if has("污染") { return "zs_pollution" }
        if has("中暑") { return "zs_heat" }
        if has("空调") { return "zs_comfort" }
        if name.hasPrefix("太阳镜") { return "zs_uv" }
        if name.hasPrefix("化妆") { return "zs_date" }
        if name.hasPrefix("防晒") { return "zs_uv" }
        if name.hasPrefix("交通") { return "zs_road" }
        return "zs_ic_unknown"
    }

    /// 生活服务配色（原版 `all_life_indexes` 实测值，Android `lifeColors`）。
    static func lifeColors(_ shortName: String) -> (String, String) {
        switch shortName {
        case "路况": return ("#FFF6E1", "#F2B02F")
        case "约会": return ("#FFEFF4", "#F480B2")
        case "运动": return ("#E1FFEA", "#4BD587")
        case "骑行": return ("#E1F5FF", "#73BCF0")
        case "钓鱼": return ("#E1F5FF", "#88B2E9")
        case "紫外线", "紫外线强度": return ("#FFECE1", "#F48B71")
        case "晾晒": return ("#FFE7E1", "#F57D78")
        case "心情": return ("#FFEEE0", "#F09073")
        case "舒适度": return ("#E7FFE4", "#84CB58")
        case "旅游": return ("#E1F5FF", "#70BCF3")
        case "洗车": return ("#DCF9FC", "#5CC9E4")
        case "晨练": return ("#E1F5FF", "#73BCF0")
        case "感冒": return ("#E7FFE4", "#84CB58")
        case "过敏": return ("#FFF6E1", "#F2B02F")
        case "污染": return ("#FFF0DF", "#F89F5B")
        case "中暑": return ("#DCF9FC", "#5CC9E4")
        case "穿衣": return ("#E1F5FF", "#70BCF3")
        case "雨具": return ("#FFF0DF", "#F89F5B")
        default: return ("#E1FFEA", "#4BD587")
        }
    }
}

/// 把和风预警 + 15 日预报转换成官方「异常天气详情」页所需数据。
enum WeatherAnomalyBuilder {
    static func build(from data: WeatherFull) -> [WeatherAnomaly] {
        data.warnings.map { warning in
            from(warning, daily: data.daily)
        }
    }

    static func from(_ warning: WeatherWarning, daily: [WeatherDaily]) -> WeatherAnomaly {
        let typeName = warning.typeName.isEmpty ? inferTypeName(warning.title) : warning.typeName
        let level = warning.level.isEmpty ? inferLevel(warning.title) : warning.level
        let shortDesc: String
        if typeName.isEmpty {
            shortDesc = warning.title.isEmpty ? "天气异常" : warning.title
        } else if level.isEmpty {
            shortDesc = "\(typeName)预警"
        } else {
            shortDesc = "\(typeName)\(level)预警"
        }
        let icon = iconKey(of: typeName)
        return WeatherAnomaly(
            desc: warning.title.isEmpty ? shortDesc : warning.title,
            detail: warning.text,
            shortDesc: shortDesc,
            icon: icon,
            bigIcon: icon,
            defenses: defenses(of: typeName),
            weekly: weekly(from: daily),
            url: ""
        )
    }

    private static func iconKey(of typeName: String) -> String {
        if typeName.contains("台风") { return "typhoon" }
        if typeName.contains("大风") { return "wind" }
        if typeName.contains("暴雨") { return "rain" }
        if typeName.contains("暴雪") { return "snow" }
        if typeName.contains("雷电") || typeName.contains("雷暴") { return "storm" }
        if typeName.contains("冰雹") { return "hail" }
        if typeName.contains("寒潮") || typeName.contains("低温")
            || typeName.contains("冰冻") || typeName.contains("霜冻") { return "cold" }
        if typeName.contains("高温") || typeName.contains("干旱")
            || typeName.contains("火险") { return "hot" }
        if typeName.contains("沙尘") { return "dust" }
        if typeName.contains("雾") || typeName.contains("霾") { return "fog" }
        if typeName.contains("结冰") { return "snow" }
        if typeName.contains("降水") || typeName.contains("雨") { return "rain" }
        return "cloudy"
    }

    private static func defense(_ icon: String, _ lines: String...) -> AnomalyDefense {
        AnomalyDefense(icon: icon, suggests: lines)
    }

    private static func defenses(of typeName: String) -> [AnomalyDefense] {
        if typeName.contains("台风") {
            return [defense("🏠", "尽量停留在室内，避免外出", "加固门窗和阳台上的易坠物品"),
                    defense("🌊", "远离海边、江边和低洼地带", "不要在临时建筑、大树下躲避"),
                    defense("🚗", "驾车避开积水路段和强风区", "关注交通管制和停运信息")]
        }
        if typeName.contains("暴雨") {
            return [defense("🏠", "避开地下通道、涵洞等低洼处", "切断低洼地带有危险的电源"),
                    defense("🚶", "不要在积水中行走", "远离围墙、老旧房屋和广告牌"),
                    defense("🚗", "驾车减速慢行，保持车距", "遇到深水路段不要强行通过")]
        }
        if typeName.contains("暴雪") {
            return [defense("🏠", "减少外出，注意防寒防滑", "加固棚架等易被雪压的临时搭建物"),
                    defense("🚗", "驾车安装防滑链，低速行驶", "车辆不要停放在大树和广告牌下"),
                    defense("🌾", "做好农作物和牲畜防冻", "及时清除大棚、屋顶积雪")]
        }
        if typeName.contains("寒潮") || typeName.contains("低温") {
            return [defense("👕", "注意添衣保暖，老人小孩减少外出", "外出戴好帽子、围巾和手套"),
                    defense("🏠", "关好门窗，固定室外物品", "检查水管、水表防冻措施"),
                    defense("🌾", "做好农作物、水产养殖防寒", "牲畜圈舍注意保温")]
        }
        if typeName.contains("大风") {
            return [defense("🏠", "关好门窗，收好阳台物品", "远离广告牌、临时搭建物和大树"),
                    defense("🚗", "驾车注意横风，减速慢行", "不要在高楼、广告牌下停留"),
                    defense("🚢", "海上船只回港避风", "停止高空、水上等户外作业")]
        }
        if typeName.contains("沙尘") {
            return [defense("😷", "关闭门窗，减少外出", "外出佩戴口罩、护目镜"),
                    defense("🚗", "驾车开启雾灯，减速慢行", "注意保持车距，谨慎驾驶"),
                    defense("🏠", "妥善安置易受风沙影响的物品", "及时清理室内积尘")]
        }
        if typeName.contains("高温") {
            return [defense("💧", "多补充水分和盐分", "避免午后高温时段外出"),
                    defense("🧢", "外出做好防晒，戴遮阳帽", "穿浅色、透气衣物"),
                    defense("👷", "户外作业缩短连续工作时间", "关注老人、儿童和慢性病人")]
        }
        if typeName.contains("干旱") {
            return [defense("💧", "节约用水，合理灌溉", "优先保障生活用水"),
                    defense("🌾", "加强田间管理，减少水分蒸发", "做好抗旱保苗工作"),
                    defense("🔥", "注意森林和野外防火", "不要随意丢弃烟头")]
        }
        if typeName.contains("雷电") || typeName.contains("雷暴") {
            return [defense("🚫", "避免在空旷地、大树下停留", "不要在雷雨中奔跑"),
                    defense("🏠", "关闭电器，拔掉电源插头", "不要使用太阳能热水器"),
                    defense("🚗", "驾车关好车窗，停在安全处", "远离金属栏杆和高压线")]
        }
        if typeName.contains("冰雹") {
            return [defense("🏠", "迅速进入坚固建筑内", "远离玻璃门窗和简易棚屋"),
                    defense("🧢", "保护头部，避免被冰雹砸伤", "妥善安置室外物品"),
                    defense("🌾", "做好农作物和设施农业防护", "及时覆盖大棚和幼苗")]
        }
        if typeName.contains("大雾") || typeName.contains("霾") {
            return [defense("🚗", "驾车减速，开启雾灯", "保持车距，不要随意变道"),
                    defense("😷", "外出佩戴口罩", "减少户外活动和剧烈运动"),
                    defense("🏠", "关好门窗，开启空气净化器", "呼吸道疾病患者尽量留在室内")]
        }
        if typeName.contains("结冰") || typeName.contains("冰冻") || typeName.contains("霜冻") {
            return [defense("🚶", "步行注意防滑，穿防滑鞋", "老人小孩尽量减少外出"),
                    defense("🚗", "驾车低速行驶，避免急刹", "车辆加装防滑链"),
                    defense("🌾", "做好农作物、水管防冻", "夜间覆盖保温，防止冻害")]
        }
        if typeName.contains("火险") {
            return [defense("🔥", "严禁野外用火", "不要在林区吸烟、烧纸"),
                    defense("🏠", "注意排查家中火灾隐患", "检查电器线路和燃气"),
                    defense("🚨", "发现火情及时报警", "牢记逃生路线")]
        }
        return [defense("📢", "关注最新天气预报和预警", "及时了解天气变化"),
                defense("🏠", "减少不必要的外出", "关好门窗，注意安全"),
                defense("🚗", "出行注意交通安全", "随身携带雨具和保暖衣物")]
    }

    private static func weekly(from daily: [WeatherDaily]) -> [WeeklyAnomaly] {
        let week = Array(daily.prefix(7))
        guard !week.isEmpty else { return [] }
        var items: [WeeklyAnomaly] = []
        func add(_ name: String, _ icon: String, _ count: Int) {
            if count > 0 { items.append(WeeklyAnomaly(name: name, value: count, icon: icon)) }
        }
        add("大风", "wind", week.filter { windLevel($0.windScale) >= 6 }.count)
        add("降水", "rain", week.filter {
            $0.precip > 0.1 || $0.textDay.contains("雨") || $0.textDay.contains("雪")
        }.count)
        add("高温", "hot", week.filter { $0.tempMax >= 35 }.count)
        add("低温", "cold", week.filter { $0.tempMin <= -8 }.count)
        add("雾霾", "fog", week.filter { $0.textDay.contains("雾") || $0.textDay.contains("霾") }.count)
        return Array(items.sorted { $0.value > $1.value }.prefix(6))
    }

    static func windLevel(_ scale: String) -> Int {
        scale.split(whereSeparator: { "-~～".contains($0) })
            .compactMap { Int($0.trimmingCharacters(in: .whitespaces)) }
            .max() ?? 0
    }

    static func inferTypeName(_ title: String) -> String {
        let known = ["台风", "暴雨", "暴雪", "寒潮", "大风", "沙尘暴", "高温", "干旱",
                     "雷电", "冰雹", "霜冻", "大雾", "霾", "道路结冰", "森林火险", "雷暴大风",
                     "冰冻", "低温", "海上大风"]
        return known.first { title.contains($0) } ?? ""
    }

    static func inferLevel(_ title: String) -> String {
        ["红色", "橙色", "黄色", "蓝色", "黑色"].first { title.contains($0) } ?? ""
    }
}

/// 天气数据工厂：把和风原始数据补齐成页面所需结构（生活提示、生活服务、40 日趋势）。
enum WeatherFactory {
    /// 穿衣/雨具两条生活提示（Android `fallbackLifeTips` 同口径）。
    static func lifeTips(indices: [WeatherIndex], daily: [WeatherDaily], hourly: [WeatherHourly]) -> [LifeIndexItem] {
        let dress = indices.first { $0.type == 3 }
        let today = daily.first
        let rain = (today.map {
            $0.textDay.contains("雨") || $0.textDay.contains("雪") || $0.precip > 0
        } ?? false) || hourly.prefix(2).contains {
            $0.pop >= 40 || $0.text.contains("雨") || $0.text.contains("雪")
        }
        return [
            LifeIndexItem(
                name: "穿衣指数", shortName: "穿衣",
                value: dress?.category.isEmpty == false ? dress!.category : "--",
                valueV2: dress?.category ?? "",
                desc: dress?.text ?? "",
                backgroundColor: "#E1F5FF", buttonColor: "#70BCF3"
            ),
            LifeIndexItem(
                name: "雨具指数", shortName: "雨具",
                value: rain ? "需要" : "不需要",
                valueV2: rain ? "需要" : "不需要",
                desc: rain ? "未来有降水，出门记得带伞" : "不必带雨具",
                backgroundColor: "#FFF0DF", buttonColor: "#F89F5B"
            ),
        ]
    }

    /// 和风 `indices` → 生活服务 16 项（保留和风顺序，配色按原版同义指数）。
    static func lifeIndexes(from indices: [WeatherIndex]) -> [LifeIndexItem] {
        indices.map { item in
            let short = item.name.replacingOccurrences(of: "指数", with: "")
            let (bg, button) = AnomalyIcon.lifeColors(short)
            return LifeIndexItem(
                name: item.name.isEmpty ? short + "指数" : item.name,
                shortName: short,
                value: item.category,
                valueV2: item.category,
                desc: item.text,
                backgroundColor: bg, buttonColor: button
            )
        }
    }
}
