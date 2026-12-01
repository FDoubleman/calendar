import SwiftUI

struct CalendarScreen: View {
    @Binding var selection: Int
    @State private var selectedDate: SolarDate = CalendarScreen.initialDate
    @State private var currentMonthID: Int? = CalendarScreen.monthID(for: CalendarScreen.initialDate)
    @State private var showMonthPicker = false
    @ObservedObject private var appSelection = AppSelection.shared

    private static let baseYear = 1901
    private static let monthCount = 200 * 12

    /// 标题右侧「年月下拉」白圆的直径。
    ///
    /// 反编译原版（`fragment_ecalendar2.xml` + `ETIconButtonTextView.java`）：
    /// `tv_arrow_down` 是 `ETIconButtonTextView`，`buttonType=36` → `ic_home_calendar_more.png`，
    /// 布局里写 `layout_width/height=dp_14`、`layout_marginStart=4dp`、`translationY=2dp`。
    /// 但真机/官方 iOS 截图里这个白圆明显比 14dp 大一圈（约 20pt，与 18sp 标题几乎等高），
    /// 按 14dp 铺会显得「太小、看不清三角」。这里按原版观感渲染 20pt；
    /// 位图本身是 42×42（3x = 14pt），放大到 20pt 仍是纯白圆 + 实心三角，边缘不会糊。
    private static let monthDropDiameter: CGFloat = 20

    /// 调试用：`-month 2027-01` 直接落到指定年月（便于自动化截图，复核 5/6 行月份切换）。
    private static var debugMonth: (year: Int, month: Int)? {
        let args = ProcessInfo.processInfo.arguments
        guard let idx = args.firstIndex(of: "-month"), idx + 1 < args.count else { return nil }
        let parts = args[idx + 1].split(separator: "-")
        guard parts.count == 2,
              let year = Int(parts[0]), let month = Int(parts[1]),
              (baseYear...(baseYear + monthCount / 12 - 1)).contains(year),
              (1...12).contains(month) else { return nil }
        return (year, month)
    }

    /// 调试用：`-select 2026-11-20` 预选某一天，便于截图「今日未选中 + 其它日期选中」状态。
    private static var debugSelectedDate: SolarDate? {
        let args = ProcessInfo.processInfo.arguments
        guard let idx = args.firstIndex(of: "-select"), idx + 1 < args.count else { return nil }
        let parts = args[idx + 1].split(separator: "-")
        guard parts.count == 3,
              let year = Int(parts[0]), let month = Int(parts[1]), let day = Int(parts[2]),
              (baseYear...(baseYear + monthCount / 12 - 1)).contains(year),
              (1...12).contains(month),
              (1...SolarDate.daysInMonth(year, month)).contains(day) else { return nil }
        return SolarDate(year, month, day)
    }

    private static var initialDate: SolarDate {
        if let d = debugSelectedDate { return d }
        if let m = debugMonth { return SolarDate(m.year, m.month, 1) }
        return .today
    }

    private static func monthID(for date: SolarDate) -> Int {
        (date.year - baseYear) * 12 + (date.month - 1)
    }

    private static func date(fromMonthID id: Int) -> (year: Int, month: Int) {
        let clamped = min(max(id, 0), monthCount - 1)
        return (baseYear + clamped / 12, clamped % 12 + 1)
    }

    private var activeMonthID: Int { currentMonthID ?? Self.monthID(for: .today) }

    private var shownYear: Int { Self.date(fromMonthID: activeMonthID).year }
    private var shownMonth: Int { Self.date(fromMonthID: activeMonthID).month }

    /// 调试用：`-scroll cards` 启动后把卡片区滚到顶，等价于「用户把月历整块上滑出屏幕」，
    /// 用于自动化截图验证整页滚动（与 `-tab` / `-month` / `-select` 同一套调试入口）。
    private static var debugScrollAnchor: String? {
        let args = ProcessInfo.processInfo.arguments
        guard let idx = args.firstIndex(of: "-scroll"), idx + 1 < args.count else { return nil }
        switch args[idx + 1] {
        case "cards": return cardsAnchor
        case "festive": return festiveAnchor
        case "history": return historyAnchor
        default: return nil
        }
    }

    private static let cardsAnchor = "calendar.cards"
    /// 「节日节气」模块锚点（调试 `-scroll festive` 截图用）。
    private static let festiveAnchor = "calendar.festive"
    /// 「历史上的今天」卡锚点（`-scroll history` 截图用）。
    private static let historyAnchor = "calendar.history.anchor"
    /// 顶栏「今」点击后滚回顶部的锚点（星期行）。
    private static let topAnchor = "calendar.top"

    @State private var scrollTopTick = 0

    /// 摘要卡切换方向：`true` = 新日期更大（旧卡向左滑出、新卡从右滑入）。
    /// 官方 `LifeTimeLineAlmanacWeatherNewCard.java:844-860` 的 `isNextDate()` 用
    /// 「卡片当前显示日期」与新日期比较决定方向（`:444-457` 再据此选 in/out 动画）。
    @State private var cardSlideForward = true

    /// 点「补位日期」后才有的临时高亮日：官方 `h0.java:306-315` 点相邻月补位格时，
    /// 先给目标月页 `setDate(f9266l=点击日)` 再翻页，同时旧页 clicked 格本身也留着选中态
    /// （`MyMonthView.onSingleTapUp` 先写 nowView_date）。原版旧页补位格 + 新页目标日都有红框。
    ///
    /// 注意它只用于「点补位」这一条路径：不能用「全局 selectedDate 是否在本页 42 格」来替代，
    /// 否则选中 11/30 左滑到 12 月时，12 月页首行的 11/30 补位格会先画红框、到站再跳到 12/1。
    @State private var pendingFillerDate: SolarDate?

    /// 官方逻辑：选中日期 == 今天 → 「今」INVISIBLE（占位保留），否则 VISIBLE
    /// （`ECalendarFragment.java:660-708`，`main_backToday_Button01`）。
    private var showToday: Bool { selectedDate != SolarDate.today }

    /// 修改选中日期的**唯一入口**：先按新旧日期比较算好摘要卡滑动方向，再写 `selectedDate`，
    /// 保证 `SlidingAlmanacSummaryCard` 在动画开始那一帧拿到的方向就是正确的。
    /// 官方方向判定见 `LifeTimeLineAlmanacWeatherNewCard.java:844-860`。
    private func selectDate(_ newDate: SolarDate) {
        if newDate != selectedDate {
            cardSlideForward = newDate.epochDay > selectedDate.epochDay
        }
        selectedDate = newDate
        appSelection.select(newDate)
    }

    /// 官方翻月到站后的选中日（`h0.java:118-190`，`MyFlowViewHorizontal.a` 回调）：
    /// 月份变了 → f9266l 归 0 → `i14 = i13 != 0 ? i13 : 1`，即选中 1 号；
    /// 若新月份是今天所在月 → f9266l = 今天日号（`h0.java:144-146`），即选中今天。
    /// 不再保留原日号（旧实现 `min(selectedDate.day, daysInMonth)` 与官方不符）。
    private static func settledDate(inMonthOf id: Int) -> SolarDate {
        let m = date(fromMonthID: id)
        let today = SolarDate.today
        let day = (m.year == today.year && m.month == today.month) ? today.day : 1
        return SolarDate(m.year, m.month, min(day, SolarDate.daysInMonth(m.year, m.month)))
    }

    /// 官方「今」按钮点击（`ECalendarFragment.java:2410-2435`）：归位到今天、隐藏按钮、
    /// 若在日页则回到月历屏。这里等价为「选中今天 + 翻回本月 + 滚回顶部」。
    private func goToday() {
        pendingFillerDate = nil
        selectDate(SolarDate.today)
        currentMonthID = Self.monthID(for: SolarDate.today)
        scrollTopTick += 1
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar

            // 与官方 `VerticalPagerView` 一致：顶栏（红条）固定，其下「星期行 + 月历网格 + 卡片」
            // 属于同一条纵向滚动流。上滑时月历整块跟着滚出顶部，而不是把月历钉死在顶上、
            // 只让下方卡片区在一条窄缝里滚。
            //
            // 官方是「月历屏 ↔ 日页屏」两屏结构（`VerticalPagerView`）：收起后日页占满整屏，
            // 所以月历能 100% 滚出视野。这里用「卡片区至少一屏高」等价实现：内容再短，
            // 也能把月历整块顶出去，而不是滚到一半卡住、顶上永远压着几行日期。
            GeometryReader { geo in
                ScrollViewReader { proxy in
                    ScrollView(.vertical, showsIndicators: false) {
                        VStack(spacing: 0) {
                            weekHeader
                            monthPager

                            // 间距对齐官方（真机 1260px@3.5x + iPhone 原版截图像素量测）：
                            // 月历区底 → 摘要卡 15pt（月历页底部留白 10 + 卡片 marginTop 5）；
                            // 摘要卡 → 三小卡 5pt（三小卡行 marginTop 5）；
                            // 三小卡底 → 通栏白底结束 10pt（白底 paddingBottom 10，底部圆角 12）；
                            // 白底结束 → 实用工具卡 10pt 灰缝（layout_calendar_tools_card marginTop 10）。
                            VStack(spacing: 0) {
                                // 官方 `view_home_weather_function_card.xml`：摘要卡 + 三小卡同处
                                // 一块通栏白底（底部圆角 12、卡底再留 10dp），下面才是 10dp 灰缝
                                // + 实用工具卡。此前 iOS 只画了三小卡自身渐变，页面灰底直接露出，
                                // 与 iPhone 原版整块白底的观感不一致。
                                VStack(spacing: 0) {
                                    NavigationLink(value: AppRoute.day(selectedDate)) {
                                        // 官方摘要卡切换是 ViewFlipper 新旧两卡反向平移动画：
                                        // 旧卡内容在动画期间保持旧日期，不能被原地换字。
                                        // 方向 `cardSlideForward` 由 `selectDate(_:)` 统一算好。
                                        SlidingAlmanacSummaryCard(date: selectedDate, forward: cardSlideForward)
                                    }
                                    .buttonStyle(.plain)
                                    // 摘要卡 → 三小卡 5dp（官方三小卡行 marginTop 5dp）。
                                    MiniCardsRow(date: selectedDate, selection: $selection, scrollProxy: proxy)
                                }
                                .padding(.top, 15)
                                .background(AppColor.cardBg)
                                .clipShape(
                                    UnevenRoundedRectangle(
                                        bottomLeadingRadius: 12,
                                        bottomTrailingRadius: 12,
                                        style: .continuous
                                    )
                                )
                                Spacer().frame(height: 10)
                                ToolsGrid()
                                Spacer().frame(height: 10)
                                NavigationLink(value: AppRoute.wellness) {
                                    WellnessCard()
                                }
                                .buttonStyle(.plain)
                                .id("calendar.wellness")
                                Spacer().frame(height: 10)
                                // 「节日节气」模块（官方 CalendarFestiveHomeCard，R56）：
                                // 时历养生卡之后、官方滚动流同位置；替代旧「近期节日」卡。
                                // 官方卡片数据基准是「今天」（服务端 star_sign_day=今天），
                                // 与日历选中日期无关 —— 这里固定传 .today。
                                FestivalHomeCard(date: .today)
                                    .id(Self.festiveAnchor)
                                Spacer().frame(height: 10)
                                HistoryTodayCard(date: selectedDate)
                                    .id(Self.historyAnchor)
                            }
                            .padding(.bottom, Self.debugScrollAnchor == Self.festiveAnchor ? 1200 : 90)
                            // 官方卡片区（月历下方）是浅灰底 #F6F5F8，白卡才有圆角边界；
                            // 月历区保持白色。
                            .background(AppColor.pageBg)
                            .frame(minHeight: geo.size.height, alignment: .top)
                            .id(Self.cardsAnchor)
                        }
                    }
                    .scrollBounceBehavior(.basedOnSize)
                    .onChange(of: scrollTopTick) { _, _ in
                        withAnimation(.easeOut(duration: 0.2)) {
                            proxy.scrollTo(Self.topAnchor, anchor: .top)
                        }
                    }
                    .task {
                        guard let anchor = Self.debugScrollAnchor else { return }
                        // 等首帧布局完成再滚，否则 scrollTo 找不到锚点。
                        try? await Task.sleep(for: .milliseconds(400))
                        proxy.scrollTo(anchor, anchor: .top)
                    }
                }
            }
        }
        .background(AppColor.cardBg)
        .sheet(isPresented: $showMonthPicker) {
            MonthPickerSheet(year: shownYear, month: shownMonth) { year, month in
                showMonthPicker = false
                let id = Self.monthID(for: SolarDate(year, month, 1))
                // 与官方一致：月份选择器只负责翻月，选中日由「翻月到站」的官方规则统一决议
                // （`h0.java:118-190`：今天所在月取今天、否则 1 号），不保留原日号。
                // 月份没变时 `onChange(of: currentMonthID)` 不会触发，这里补一次同样规则。
                if id == currentMonthID {
                    selectDate(Self.settledDate(inMonthOf: id))
                } else {
                    currentMonthID = id
                }
            }
        }
        .onChange(of: appSelection.date) { _, newValue in
            // 黄历 Tab / 「听日历」改日期后同步回日历：选中该日并翻到所在月。
            guard newValue != selectedDate else { return }
            selectedDate = newValue
            currentMonthID = Self.monthID(for: newValue)
        }
        .onChange(of: currentMonthID) { _, newValue in
            guard let newValue else { return }
            let m = Self.date(fromMonthID: newValue)
            // 点补位日期触发的翻页：旧页补位格的红框要撑过整段翻页动画，等 ScrollView 到站
            // （约 0.3s）后再清空，避免旧页在动画中途闪回「今天/1 号」红框。
            // 官方旧页 nowView_date 在点击时已设为补位日、翻页全程不变（`h0.java:306-315`）。
            if let pending = pendingFillerDate {
                Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(450))
                    if pendingFillerDate == pending { pendingFillerDate = nil }
                }
            }
            // `selectedDate` 已经落在新月份里时不动：点补位日期是「先 selectDate、再 currentMonthID」，
            // 官方该路径在点击回调里已把 f9266l 设为点击日（`h0.java:306-315`），到站后 z11 判定为
            // 未换月、保留点击日，所以这里也要保留（否则点击 11/29 这类补位日会被改成今天/1 号）。
            guard selectedDate.year != m.year || selectedDate.month != m.month else { return }
            selectDate(Self.settledDate(inMonthOf: newValue))
        }
    }

    // MARK: - 顶栏

    private var topBar: some View {
        // 官方 `fragment_ecalendar2.xml`：标题 `LinearLayout02` 用 layout_centerInParent 居中；
        // 右侧 `main_backToday_Button01`（今，buttonType=18）+ `ivUgcAdd`（＋，icon_home_notehub，46dp 槽位）。
        RedTopBar(height: Metrics.titleBarHeight) {
            ZStack {
                Button {
                    showMonthPicker = true
                } label: {
                    // 官方 fragment_ecalendar2.xml：标题 18sp + 4dp 间距 + 下拉白圆。
                    HStack(spacing: 4) {
                        Text(String(format: "%d年%02d月", shownYear, shownMonth))
                            .font(.system(size: 18, weight: .medium))
                            .foregroundStyle(.white)
                            .accessibilityIdentifier("calendar.monthTitle")
                        ApkIconView(.calendarMore, size: Self.monthDropDiameter)
                    }
                }
                .buttonStyle(.plain)

                HStack(spacing: 0) {
                    NavigationLink(value: AppRoute.wellness) {
                        Image("ic_header_wellness")
                            .resizable()
                            .interpolation(.high)
                            .aspectRatio(contentMode: .fit)
                            .frame(height: 28)
                    }
                    .buttonStyle(.plain)

                    Spacer(minLength: 0)

                    // 官方 `ivUgcAdd` 的 46dp 槽位贴右（右内边距约 4dp）；
                    // RedTopBar 统一 12dp，这里抵消 8pt 让 ＋ 与官方落在同一位置。
                    HStack(spacing: 6) {
                        Button {
                            goToday()
                        } label: {
                            ApkIconView(.today)
                                .frame(width: 46, height: 46)
                        }
                        .buttonStyle(.plain)
                        .opacity(showToday ? 1 : 0)
                        .disabled(!showToday)
                        .accessibilityHidden(!showToday)
                        .accessibilityIdentifier("calendar.today")

                        NavigationLink(value: AppRoute.add) {
                            ApkIconView(.add)
                                .frame(width: 46, height: 46)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.trailing, -8)
                }
            }
        }
    }

    private var weekHeader: some View {
        // 官方 `main_monthview2.xml:42-45`：WeekTitleView 高 18dp、paddingTop 6dp；
        // `WeekTitleView.init()` 字号 11dp、颜色 `gray5 = #333333`，文字在剩余 12dp 内垂直居中。
        VStack(spacing: 0) {
            Color.clear.frame(height: 6)
            HStack(spacing: 0) {
                ForEach(Array(["日", "一", "二", "三", "四", "五", "六"].enumerated()), id: \.offset) { index, label in
                    Text(label)
                        .font(.system(size: 11))
                        .foregroundStyle(AppColor.weekTitle)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .accessibilityIdentifier("calendar.weekLabel.\(index)")
                }
            }
            .frame(height: 12)
        }
        .frame(height: 18)
        .background(AppColor.cardBg)
        .id(Self.topAnchor)
    }

    private var monthPager: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            LazyHStack(spacing: 0) {
                ForEach(0..<Self.monthCount, id: \.self) { id in
                    let m = Self.date(fromMonthID: id)
                    MonthGridView(
                        year: m.year,
                        month: m.month,
                        areaHeight: Metrics.monthAreaHeight,
                        selectedDate: selectedDate,
                        pendingFillerDate: pendingFillerDate,
                        today: SolarDate.today,
                        onSelect: { cell in
                            // 与官方一致：点补位日期 → 必须先选中该日、再翻到它所在的月
                            // （`h0.java:306-315`：先 `getNextView()/getPreView().setDate(f9266l)`
                            // 再 `scrollToNextScreen()/scrollToPreScreen()`）。
                            // 顺序保持「先 selectedDate 再 currentMonthID」：这样旧页补位格立刻有红框，
                            // 新页目标日也带红框（SPEC §1.2）。
                            pendingFillerDate = cell.inCurrentMonth ? nil : cell.info.date
                            selectDate(cell.info.date)
                            if !cell.inCurrentMonth {
                                currentMonthID = Self.monthID(for: cell.info.date)
                            }
                        }
                    )
                    .frame(maxWidth: .infinity)
                    .containerRelativeFrame(.horizontal)
                    // 官方翻月整页 alpha 渐变（`MyFlowViewHorizontal.java:143-155`）：拖动/回弹全程
                    // 旧页 alpha = max(0.1, 1-拖动比例)、新页 alpha = max(0.1, 拖动比例)，
                    // 到站时当前页 alpha = 1（`:99-101 OnScrollEnd` 复位）。
                    // `.scrollTransition` 的 `phase.value` 就是「本页相对视口的页偏移」(±1)，abs 后
                    // 与官方同一公式；只作用在月格内容上，星期行/顶栏（它们在 Pager 外）不动。
                    .scrollTransition(.interactive, axis: .horizontal) { content, phase in
                        content.opacity(max(0.1, 1 - abs(phase.value)))
                    }
                    .id(id)
                }
            }
            .scrollTargetLayout()
        }
        .scrollTargetBehavior(.paging)
        .scrollPosition(id: $currentMonthID)
        .frame(height: Metrics.monthAreaHeight)
    }
}

// MARK: - 月历网格

private struct MonthGridView: View {
    let year: Int
    let month: Int
    /// 固定区高，行高按当月行数均分（官方 `MyMonthView.cellHeight = 320dp / 行数`）。
    let areaHeight: CGFloat
    /// 全局选中的日期（可能不在本页 42 格里）。
    let selectedDate: SolarDate
    /// 点补位日期时的临时高亮日（见 `CalendarScreen.pendingFillerDate`）。
    let pendingFillerDate: SolarDate?
    /// 今天（用于「本页是今天所在月 → 预选今天」规则）。
    let today: SolarDate
    let onSelect: (MonthCell) -> Void

    private var cells: [MonthCell] {
        LunarEngine.monthGrid(year, month, weekStart: .sunday)
    }

    /// 本页 42 格（含前后补位格）的选中日 —— 复刻官方相邻页「翻出来之前就已画好选中框」。
    ///
    /// 官方 `h0.java:246-251` / `:269-274`：相邻月 View 的数据回调是 `setData(arrayList, 1)`，
    /// 即相邻页提前按 **1 号**画好红框；而当前月 `h0.java:205-228` 用 `setData(arrayList, f9266l)`
    /// （当前选中日号）。回到今天所在月时 `h0.java:144-146` 把 f9266l 设成今天。
    /// 点补位日期时 `h0.java:306-315` 会先把目标页 `setDate(f9266l=点击日)` 再翻页。
    ///
    /// 规则（顺序不能变）：
    /// 1) 本页月份 == 全局选中日所在月份 → 用全局选中日（当前页/回弹页保持原选中态）；
    /// 2) `pendingFillerDate` 非空且落在本页 42 格里 → 用它（**仅**点补位日期路径：旧页补位格
    ///    在翻页全程保持红框、目标页也画点击日）；
    /// 3) 本页是今天所在月 → 今天；
    /// 4) 其它页 → 1 号。
    ///
    /// 不能沿用「全局选中日在本页 42 格（含补位）→ 用它」：选中 11/30 左滑到 12 月时，12 月首行
    /// 的 11/30 是补位格，会让进入中的 12 月页先画 11/30 红框、到站再跳到 12/1（原版进入页应为 1 号）。
    private var pageSelectedDate: SolarDate {
        if selectedDate.year == year && selectedDate.month == month { return selectedDate }
        if let pending = pendingFillerDate, cells.contains(where: { $0.info.date == pending }) {
            return pending
        }
        if year == today.year && month == today.month { return today }
        return SolarDate(year, month, 1)
    }

    var body: some View {
        // 每页只计算一次网格与行高：`cells` / `rows` 都是纯函数，若在 ForEach、
        // compact、rowHeight 里反复访问计算属性，一页会重复算几十次整月网格，
        // 点选日期时主线程明显卡顿。
        let cells = self.cells
        let rows = self.rows(of: cells)
        let rowHeight = areaHeight / CGFloat(max(rows.count, 1))
        let compact = rows.count >= 6
        return VStack(spacing: 0) {
            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                HStack(spacing: 0) {
                    ForEach(row) { cell in
                        DayCellView(
                            cell: cell,
                            selectedDate: pageSelectedDate,
                            compact: compact,
                            onSelect: onSelect
                        )
                        .frame(maxWidth: .infinity)
                    }
                }
                .frame(height: rowHeight)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 2)
    }

    private func rows(of cells: [MonthCell]) -> [[MonthCell]] {
        stride(from: 0, to: cells.count, by: 7).map { Array(cells[$0..<min($0 + 7, cells.count)]) }
    }
}

/// 日期单元格 —— 视觉状态严格对齐官方 `MyMonthView.drawRow()`
/// （jadx 证据：`common/MyMonthView.java:1314-1392`，另见 docs/02 §3.2）。
///
/// | 状态 | 底/框 | 公历号 | 农历小字 |
/// |---|---|---|---|
/// | 今日 + 选中 | `#D03D3D` 实心圆角块（1.5pt 同色描边） | 白 | 白 |
/// | 今日 + 未选中 | `#D03D3D` 50% 透明实心块（同色描边 50%） | 白 | 白 |
/// | 选中 + 非今日 | 无底，`#D03D3D` 1.5pt 描边圆角框 | 正常色（周末红/平日黑） | 正常色（节日绿/节气红） |
/// | 普通 | 无 | 同上 | 同上 |
///
/// 几何：`cell_ad_width(44pt) + 2.5 * 2pt = 49pt` 宽，高 51pt（5 行月）/50pt（6 行月），
/// 距行首 5pt，圆角 8pt（`MyMonthView.java:1297`、`:1341`、`:1353`、`:1366`）。
/// 字体：日号 `assets/avenir_medium.ttf` 25pt（`MyMonthView.Init()` / `textSize_gongli_m`），
/// 农历小字系统字体 12pt（`textSize_nongli_m`）；颜色 `color_gongli/color_nongli = #000000`。
private struct DayCellView: View {
    let cell: MonthCell
    let selectedDate: SolarDate
    /// 6 行月：格子更矮，高亮块 50pt、小字基线抬 1pt。
    let compact: Bool
    let onSelect: (MonthCell) -> Void

    private static let highlightWidth: CGFloat = 49
    private static let highlightHeight: CGFloat = 51
    private static let highlightHeightCompact: CGFloat = 50
    /// 框顶 = 行首 + `twodp * 1.5 + twodp` = 行首 + 5pt（`MyMonthView.java:1297`、`:1341`）。
    /// 旧值 2pt 只取了 `twodp`，漏掉行首的 `1.5 * twodp`，导致框整体偏上 3pt、
    /// 小字距下边框只剩 6pt（官方恒为 9pt）—— R31 反馈的「节日贴边框」即此。
    private static let highlightTop: CGFloat = 5
    /// 官方基线：行顶 + 3 + 25 + 5 = 33pt（日号）、+ 12 + 2 = 47pt（小字）。
    /// 换算成 Text 行盒顶部偏移，数值经模拟器像素对照校准。
    private static let dayNumberTopOffset: CGFloat = 8.2
    private static let lunarTopOffset: CGFloat = 35.3
    private static let lunarTopOffsetCompact: CGFloat = 34.3

    private var label: DayLabel { FestivalRepository.shared.labelOf(cell.info) }
    private var holiday: HolidayStatus? { FestivalRepository.shared.holidayStatusOf(cell.info.date) }
    private var isToday: Bool { cell.info.date == .today }
    private var isSelectedToday: Bool { isToday && cell.info.date == selectedDate }
    private var isSelectedOnly: Bool { !isToday && cell.info.date == selectedDate }

    private var weekend: Bool {
        cell.info.date.dayOfWeek == 6 || cell.info.date.dayOfWeek == 7
    }

    // 非本月补位：官方用「同色 15% alpha」而不是统一灰（`color_*_other = argb(38, …)`）：
    // 周末日号 #D03F3F 15%、平日 #000 15%；节日 #24A44F 15%、节气/月名/数九 #EB3C3C 15%。
    private var dayColor: Color {
        if isToday { return .white }
        if !cell.inCurrentMonth {
            return (weekend ? AppColor.weekendRed : AppColor.monthDay).opacity(0.15)
        }
        return weekend ? AppColor.weekendRed : AppColor.monthDay
    }

    private var labelColor: Color {
        if isToday { return .white }
        let base: Color
        switch label.kind {
        case .importantFestival, .festival: base = AppColor.festivalGreen
        case .solarTerm, .seasonal: base = AppColor.solarTermRed
        // 农历初一的月名：官方按节气红（type=2）绘制（MyMonthView.java:2619-2624、docs/02 §3.3）
        case .lunarMonth: base = AppColor.solarTermRed
        case .lunarDay: base = AppColor.lunarDay
        }
        return cell.inCurrentMonth ? base : base.opacity(0.15)
    }

    var body: some View {
        Button {
            onSelect(cell)
        } label: {
            ZStack(alignment: .top) {
                highlight
                    .offset(y: Self.highlightTop)
                Text("\(cell.info.date.day)")
                    .font(.custom("Avenir-Medium", size: 25))
                    .foregroundStyle(dayColor)
                    .offset(y: Self.dayNumberTopOffset)
                Text(label.text)
                    .font(.system(size: 12))
                    .foregroundStyle(labelColor)
                    .lineLimit(1)
                    .offset(y: compact ? Self.lunarTopOffsetCompact : Self.lunarTopOffset)
            }
            // 必须显式 top 对齐：ZStack 自身高度只有文字行盒那么高，默认会在格子里垂直居中。
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .overlay(alignment: .topTrailing) {
                if let holiday, cell.inCurrentMonth {
                    Text(holiday == .rest ? "休" : "班")
                        .font(.system(size: 7.5))
                        .foregroundStyle(.white)
                        .frame(width: 13, height: 13)
                        .background(holiday == .rest ? AppColor.weekendRed : AppColor.textTertiary)
                        .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
                        .padding(.top, 6)
                        .padding(.trailing, 6)
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("calendar.cell.\(cell.info.date.description)")
    }

    @ViewBuilder
    private var highlight: some View {
        let shape = RoundedRectangle(cornerRadius: 8, style: .continuous)
        if isToday {
            let tint = isSelectedToday ? AppColor.accent : AppColor.accent.opacity(0.5)
            shape
                .fill(tint)
                .overlay(shape.stroke(tint, lineWidth: 1.5))
                .frame(
                    width: Self.highlightWidth,
                    height: compact ? Self.highlightHeightCompact : Self.highlightHeight
                )
        } else if isSelectedOnly {
            shape
                .stroke(AppColor.accent, lineWidth: 1.5)
                .frame(
                    width: Self.highlightWidth,
                    height: compact ? Self.highlightHeightCompact : Self.highlightHeight
                )
        }
    }
}
