package app.wannianli

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.Route
import app.wannianli.ui.Tab
import app.wannianli.ui.TabAudio
import app.wannianli.ui.FestivalOrigin
import app.wannianli.ui.almanac.AlmanacScreen
import app.wannianli.ui.almanac.BaihuaScreen
import app.wannianli.ui.auth.LoginScreen
import app.wannianli.ui.schedule.AddEntryScreen
import app.wannianli.ui.schedule.ScheduleEditScreen
import app.wannianli.ui.schedule.ScheduleListScreen
import app.wannianli.data.AuthStore
import app.wannianli.data.ScheduleRepository
import app.wannianli.data.SettingsStore
import app.wannianli.data.ThemeMode
import app.wannianli.notify.ReminderScheduler
import app.wannianli.ui.search.SearchScreen
import app.wannianli.ui.settings.SettingsScreen
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import app.wannianli.ui.almanac.ShichenScreen
import app.wannianli.ui.calendar.CalendarScreen
import app.wannianli.ui.day.DayOverviewScreen
import app.wannianli.ui.festival.FestivalDetailScreen
import app.wannianli.ui.festival.FestivalListScreen
import app.wannianli.ui.mine.MineScreen
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import app.wannianli.ui.theme.WanNianLiTheme
import app.wannianli.ui.tools.AuspiciousScreen
import app.wannianli.ui.tools.ChooseDayScreen
import app.wannianli.ui.tools.CompassScreen
import app.wannianli.ui.tools.DateCalcScreen
import app.wannianli.ui.weather.WeatherScreen
import app.wannianli.ui.weather.WeatherAnomalyScreen
import app.wannianli.ui.weather.WeatherViewModel
import app.wannianli.ui.wellness.WellnessScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AppContainer.init(this)
        AuthStore.init(this)
        SettingsStore.init(this)
        ScheduleRepository.init(this)
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.rescheduleAll(this)
        setContent {
            val themeMode by SettingsStore.theme.collectAsState()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            WanNianLiTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize(), color = AppColor.PageBg) {
                    AppRoot()
                }
            }
        }
    }
}

/**
 * 应用根：底部 4 个 Tab + 一层二级页面栈。
 *
 * 二级页面共享同一个 `date` 状态，所以「日历选中 → 日页 → 时辰/节日/完整黄历」之间切换不会丢失上下文。
 */
private const val BACK_INTERVAL = 2_000L

private fun todayText(): String {
    val d = AppContainer.today()
    return "%04d-%02d-%02d".format(d.year, d.month, d.day)
}

@Composable
private fun AppRoot() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var backPressedAt by remember { mutableLongStateOf(0L) }
    var tab by remember { mutableStateOf(Tab.CALENDAR) }
    var date by remember { mutableStateOf(AppContainer.today()) }
    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    // R40：四个 Tab 页的滚动状态提升到根容器，二级页面返回后仍在原位置（用户反馈 #1）。
    // 之前的实现把 rememberScrollState() 放在各页面内部，页面离开组合树即重置到顶部。
    val calendarScroll = rememberScrollState()
    val almanacScroll = rememberScrollState()
    val fortuneScroll = rememberScrollState()
    // 「节日与节气」三 Tab 的选中页与各自滚动位置同样提升到根，二级详情返回后保持原样。
    var festivalTab by remember { mutableIntStateOf(0) }
    val festivalPublicState = rememberLazyListState()
    val festivalTermState = rememberLazyListState()
    val festivalHolidayState = rememberLazyListState()
    // 查吉日页的宜/忌 Tab 与滚动位置：进三级吉日结果页再返回时保持原状（R40.6）。
    var auspiciousIsYi by remember { mutableStateOf(true) }
    val auspiciousScroll = rememberScrollState()
    val weatherVm: WeatherViewModel = viewModel()
    val weatherState by weatherVm.state.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(Unit) {
        weatherVm.refresh(force = false)
        // 已授权定位时跟官方一样用当前位置反查城市（如「海淀区」）；未授权则保持收藏城市
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            weatherVm.locate { }
        }
        ScheduleRepository.reload()
        if (AuthStore.isLoggedIn) {
            AuthStore.refresh()
            ScheduleRepository.sync()
        }
    }

    when (val current = route) {
        Route.Tabs -> {
            BackHandler {
                if (tab != Tab.CALENDAR) {
                    tab = Tab.CALENDAR
                } else {
                    val now = System.currentTimeMillis()
                    if (now - backPressedAt <= BACK_INTERVAL) {
                        (context as? android.app.Activity)?.finish()
                    } else {
                        backPressedAt = now
                        Toast.makeText(context, "再按一次退出", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            // 官方 `main_tab_layout.xml`：`content`（RelativeLayout）用 ConstraintMatchParent 铺满整屏，
            // `main_tab_layout`（60dip，约束到底部）是**叠在内容之上**的，不是和内容上下分栏；
            // 配套 `fragment_ecalendar2.xml` 根布局 `paddingBottom="50.0dip"`，让页面内容恰好铺到
            // 白底带上沿。因此 tab 栏顶部那 10dp 透明区透出的是**页面内容**（真机 2527–2561px），
            // 不是 Activity 背景。R29 修正：这里改成内容铺满 + tab 栏底部叠加，内容区高度
            // 由「白底带 50dp + 导航栏」预留，和官方内容区结束于 2562px 完全一致。
            // 原版窗口高度跟随系统导航栏：18dp(63px)/24dp(84px) 都要动态取，
            // 否则 3 键导航 84px 时整条 Tab 栏会低/高 21px。
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            Tab.CALENDAR -> CalendarScreen(
                                selectedDate = date,
                                onSelectDate = { date = it },
                                onOpenDay = { date = it; route = Route.Day(it) },
                                onOpenAlmanac = { date = it; tab = Tab.ALMANAC },
                                onOpenWeather = { tab = Tab.WEATHER },
                                onOpenAuspicious = { route = Route.Auspicious },
                                onOpenFestivalList = { route = Route.FestivalList },
                                onOpenFestival = { name, d ->
                                    date = d
                                    route = Route.Festival(name, d, FestivalOrigin.CALENDAR)
                                },
                                onOpenDateCalc = { route = Route.DateCalc },
                                onOpenCompass = { route = Route.Compass },
                                onWellness = { route = Route.Wellness },
                                onOpenWellness = { route = Route.Wellness },
                                onAdd = { route = Route.AddEntry },
                                weather = weatherState.snapshot,
                                onOpenSchedule = { d ->
                                    route = Route.Schedule(
                                        "%04d-%02d-%02d".format(d.year, d.month, d.day)
                                    )
                                },
                                scrollState = calendarScroll,
                            )

                            Tab.ALMANAC -> AlmanacScreen(
                                date = date,
                                onDateChange = { date = it },
                                onOpenCompass = { route = Route.Compass },
                                onOpenShichen = { route = Route.Shichen(date) },
                                onOpenBaihua = { route = Route.Baihua(date) },
                                onOpenSchedule = { iso -> route = Route.Schedule(iso) },
                                onOpenAuspicious = { route = Route.Auspicious },
                                almanacScrollState = almanacScroll,
                                fortuneScrollState = fortuneScroll,
                            )

                            Tab.WEATHER -> WeatherScreen(
                                vm = weatherVm,
                                onOpenAnomaly = { route = Route.WeatherAnomaly(it) },
                            )

                            Tab.MINE -> MineScreen(
                                onOpenSchedule = { route = Route.Schedule() },
                                onOpenLogin = { route = Route.Login },
                                onOpenSettings = { route = Route.Settings },
                                onOpenSearch = { route = Route.Search },
                                onOpenReminders = { route = Route.ReminderCenter },
                                onOpenDateCalc = { route = Route.DateCalc },
                                onOpenAuspicious = { route = Route.Auspicious },
                                onOpenCompass = { route = Route.Compass },
                                onOpenFestivalList = { route = Route.FestivalList },
                            )
                        }
                    }
                    // 内容区预留：白底带 50dp + 导航栏高度。于是页面内容底部 = 白底带上沿
                    // （真机 1260×2800：2800 − (50×3.5 + 63) = 2562px，与官方内容区结束位置一致）。
                    Spacer(Modifier.height(AppDimen.TabBandHeight + navBottom))
                }
                AppTabBar(
                    current = tab,
                    onSelect = { tab = it },
                    onToggleAudio = {
                        val detail = AppContainer.almanac.detailOf(date)
                        val text = "农历${detail.day.lunarDisplay}。宜${detail.yi.joinToString("，")}。忌${detail.ji.joinToString("，")}。"
                        TabAudio.toggle(context, text)
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        is Route.Day -> {
            BackHandler { route = Route.Tabs }
            DayOverviewScreen(
                date = current.date,
                weather = weatherState.snapshot,
                onBack = { route = Route.Tabs },
                onOpenAlmanac = { date = current.date; tab = Tab.ALMANAC; route = Route.Tabs },
                onOpenWellness = { date = current.date; route = Route.Wellness },
            )
        }

        Route.AddEntry -> {
            BackHandler { route = Route.Tabs }
            AddEntryScreen(
                onBack = { route = Route.Tabs },
                onSaved = { route = Route.Tabs },
            )
        }

        Route.Wellness -> {
            BackHandler { route = Route.Tabs }
            WellnessScreen(date = date, onBack = { route = Route.Tabs })
        }

        is Route.Festival -> {
            val back: () -> Unit = {
                route = when (current.origin) {
                    FestivalOrigin.LIST -> Route.FestivalList
                    FestivalOrigin.CALENDAR -> Route.Tabs
                    FestivalOrigin.SEARCH -> Route.Search
                    FestivalOrigin.DAY -> Route.Day(current.date)
                }
            }
            BackHandler { back() }
            FestivalDetailScreen(
                name = current.name,
                date = current.date,
                onBack = back,
            )
        }

        is Route.Shichen -> {
            BackHandler { route = Route.Day(current.date) }
            ShichenScreen(date = current.date, onBack = { route = Route.Day(current.date) })
        }

        Route.Compass -> {
            BackHandler { route = Route.Tabs }
            CompassScreen(date = date, onBack = { route = Route.Tabs })
        }

        Route.DateCalc -> {
            BackHandler { route = Route.Tabs }
            DateCalcScreen(
                onBack = { route = Route.Tabs },
                onOpenAdd = { d -> date = d; route = Route.AddEntry },
            )
        }

        Route.Auspicious -> {
            BackHandler { route = Route.Tabs }
            AuspiciousScreen(
                isYi = auspiciousIsYi,
                onSelectYi = { auspiciousIsYi = it },
                scrollState = auspiciousScroll,
                onBack = { route = Route.Tabs },
                onOpenChooseDay = { term, isYi -> route = Route.ChooseDay(term, isYi) },
            )
        }

        is Route.ChooseDay -> {
            BackHandler { route = Route.Auspicious }
            ChooseDayScreen(
                term = current.term,
                isYi = current.isYi,
                onBack = { route = Route.Auspicious },
                onOpenAlmanac = { d ->
                    date = d
                    tab = Tab.ALMANAC
                    route = Route.Tabs
                },
                onOpenAdd = { d -> date = d; route = Route.AddEntry },
            )
        }

        is Route.Baihua -> {
            BackHandler { route = Route.Tabs }
            BaihuaScreen(date = current.date, onBack = { route = Route.Tabs })
        }

        is Route.Schedule -> {
            BackHandler { route = Route.Tabs }
            ScheduleListScreen(
                filterDate = current.date,
                onBack = { route = Route.Tabs },
                onEdit = { uid ->
                    route = Route.ScheduleEdit(uid, current.date ?: todayText())
                },
                onLogin = { route = Route.Login },
            )
        }

        is Route.ScheduleEdit -> {
            BackHandler { route = Route.Schedule(current.date) }
            val existing = current.uid?.let { uid ->
                ScheduleRepository.schedules.value.firstOrNull { it.uid == uid }
            }
            ScheduleEditScreen(
                initial = existing,
                defaultDate = current.date,
                onBack = { route = Route.Schedule(current.date) },
                onSaved = { route = Route.Schedule(current.date) },
            )
        }

        Route.Settings -> {
            BackHandler { route = Route.Tabs }
            SettingsScreen(
                onBack = { route = Route.Tabs },
                onOpenLogin = { route = Route.Login },
            )
        }

        Route.Search -> {
            BackHandler { route = Route.Tabs }
            SearchScreen(
                onBack = { route = Route.Tabs },
                onOpenFestival = { name, d ->
                    date = d
                    route = Route.Festival(name, d, FestivalOrigin.SEARCH)
                },
                onOpenDate = { d -> date = d; route = Route.Day(d) },
                onOpenSchedule = { route = Route.Schedule() },
            )
        }

        Route.ReminderCenter -> {
            BackHandler { route = Route.Tabs }
            app.wannianli.ui.settings.ReminderCenterScreen(
                onBack = { route = Route.Tabs },
                onOpenSchedule = { route = Route.Schedule() },
            )
        }

        Route.Login -> {
            BackHandler { route = Route.Tabs }
            LoginScreen(
                onBack = { route = Route.Tabs },
                onSuccess = { route = Route.Tabs },
            )
        }

        Route.FestivalList -> {
            BackHandler { route = Route.Tabs }
            FestivalListScreen(
                onBack = { route = Route.Tabs },
                onOpenFestival = { name, d ->
                    date = d
                    route = Route.Festival(name, d, FestivalOrigin.LIST)
                },
                selectedTab = festivalTab,
                onSelectTab = { festivalTab = it },
                publicState = festivalPublicState,
                termState = festivalTermState,
                holidayState = festivalHolidayState,
            )
        }

        is Route.WeatherAnomaly -> {
            BackHandler { route = Route.Tabs }
            WeatherAnomalyScreen(
                anomaly = current.anomaly,
                onBack = { route = Route.Tabs },
            )
        }
    }
}

/** 官方四个 Tab 的 label 位图（`initRes()`：`R.drawable.tab_button_*`，105×57px @xxhdpi）。 */
private val Tab.labelNormal: Int
    get() = when (this) {
        Tab.CALENDAR -> R.drawable.tab_button_calendar
        Tab.ALMANAC -> R.drawable.tab_button_huangli
        Tab.WEATHER -> R.drawable.tab_button_tianqi
        Tab.MINE -> R.drawable.tab_button_mine
    }

private val Tab.labelSelected: Int
    get() = when (this) {
        Tab.CALENDAR -> R.drawable.tab_button_calendar_selected
        Tab.ALMANAC -> R.drawable.tab_button_huangli_selected
        Tab.WEATHER -> R.drawable.tab_button_tianqi_selected
        Tab.MINE -> R.drawable.tab_button_mine_selected
    }

/**
 * 底部 Tab —— 完全按官方反编译产物还原（不参考截图，参数全部来自代码/res）：
 *
 * 1. 高度 60dp：`main_tab_layout.xml` 里 `MainTabLayout` = `layout_height="60.0dip"`，
 *    同时 `layout_main_tab.xml` 根布局 = `@dimen/common_len_125px` = 60dip。
 * 2. 结构（`layout_main_tab.xml`）：
 *    - `tab_bg_view`：底部 50dp 白色背景（`@dimen/dimen_50_dp`）；
 *    - `tab_line_view`：紧贴白底上沿的 `1.0px` 线，颜色 `color_e6e6e6`（#E6E6E6）；
 *    - `tab_content_layout`：`fill_parent`，四个 `LinearLayout` 各 `weight=1`。
 *    因此 60dp 里只有 50dp 是白底带，白底之上还有约 10dp 透出页面内容。
 * 3. 每个 Tab（以日历为例 `layout_main_tab_calendar.xml` + `CalendarTabView.java`）：
 *    - 选中胶囊 `calendar_local_view`：`@dimen/common_len_112px × common_len_64px` = **53dp×30dp**，
 *      `UtilsManager.setViewRoundBg(view, common_len_32px)` → 圆角 **15dp**，
 *      实心色 `i0.B`（`i0.java:87` 默认 `#D03D3D`，运行时取用户主题色 `l0.V()`）；
 *    - label `calendar_local_img`：`@dimen/common_len_75px × common_len_40px` = **36dp×19dp**，`FIT_CENTER` 显示
 *      `tab_button_*.png`（普通 `#333333`、选中 `#FFFFFF`，字已烤进位图）；
 *      位图内 2 个字墨迹 91×46px @3x ≈ 30.3×15.3dp，折算约 17sp 粗体。
 * 4. 官方点击只有 `setOnClickListener`（`MainTabLayout.java:156-181`），没有
 *    `selectableItemBackground`，所以这里用 `indication = null` 去掉水波纹。
 */
@Composable
private fun AppTabBar(
    current: Tab,
    onSelect: (Tab) -> Unit,
    onToggleAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 官方 tab_line_view 写死 1px（物理像素，不是 dp）：换算成 dp 才能保持 1 像素。
    val density = LocalDensity.current
    val hairline = with(density) { (1f / this.density).dp }
    // 原版窗口高度跟随系统导航栏（63/84px 两种都实测过），必须动态取 insets。
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dark = AppColor.isDark

    Column(modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppDimen.TabBarHeight),
        ) {
            // 白底带上方约 10dp：官方这一段是透明的，透出页面自身内容。
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(hairline)
                    .background(AppColor.TabBarLine),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimen.TabBandHeight)
                    .background(AppColor.CardBg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val slots = listOf(Tab.CALENDAR, Tab.ALMANAC, null, Tab.WEATHER, Tab.MINE)
                slots.forEach { item ->
                    if (item == null) {
                        // 官方 `layout_main_tab_audio_player.xml`：36dp 圆形封面 + 20dp 播放
                        // 图标，播放中换成 41dp 暂停按钮（`ivCurrentTabAudioPlay`）。
                        val interaction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .selectable(
                                    selected = false,
                                    interactionSource = interaction,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = onToggleAudio,
                                ),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (TabAudio.playing) {
                                Image(
                                    painter = painterResource(R.drawable.ic_tabbar_btn_pause),
                                    contentDescription = "暂停",
                                    modifier = Modifier
                                        .padding(bottom = 5.dp)
                                        .size(41.dp),
                                )
                            } else {
                                Image(
                                    painter = painterResource(R.drawable.tab_audio_cover),
                                    contentDescription = "听日历",
                                    modifier = Modifier
                                        .padding(bottom = 7.dp)
                                        .size(36.dp)
                                        .clip(CircleShape),
                                )
                            }
                        }
                    } else {
                        val selected = item == current
                        val interaction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .selectable(
                                    selected = selected,
                                    interactionSource = interaction,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = { onSelect(item) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(AppDimen.TabPillWidth, AppDimen.TabPillHeight)
                                    .clip(RoundedCornerShape(AppDimen.TabPillRadius))
                                    .background(if (selected) AppColor.Primary else Color.Transparent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(
                                        if (selected) item.labelSelected else item.labelNormal
                                    ),
                                    contentDescription = item.label,
                                    modifier = Modifier.size(
                                        AppDimen.TabLabelWidth,
                                        AppDimen.TabLabelHeight,
                                    ),
                                    contentScale = ContentScale.Fit,
                                    // 位图普通态是 #333333；深色模式下整体提亮，保持可读性。
                                    colorFilter = if (!selected && dark) {
                                        ColorFilter.tint(AppColor.TextPrimary)
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        // 导航栏区域：官方「我的」是白底，日历/黄历/听日历/天气是黑底。
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(navBottom)
                .background(if (current == Tab.MINE) AppColor.CardBg else Color.Black),
        )
    }
}

/** 供预览与测试使用的日期构造。 */
internal fun date(y: Int, m: Int, d: Int): SolarDate = SolarDate(y, m, d)
