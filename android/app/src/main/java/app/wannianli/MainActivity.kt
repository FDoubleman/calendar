package app.wannianli

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.Route
import app.wannianli.ui.Tab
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
import app.wannianli.ui.theme.WanNianLiTheme
import app.wannianli.ui.tools.AuspiciousScreen
import app.wannianli.ui.tools.CompassScreen
import app.wannianli.ui.tools.DateCalcScreen
import app.wannianli.ui.weather.WeatherScreen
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
                            onOpenFestival = { name, d -> date = d; route = Route.Festival(name, d) },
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
                        )

                        Tab.ALMANAC -> AlmanacScreen(
                            date = date,
                            onDateChange = { date = it },
                            onOpenCompass = { route = Route.Compass },
                            onOpenShichen = { route = Route.Shichen(date) },
                            onOpenBaihua = { route = Route.Baihua(date) },
                            onOpenSchedule = { iso -> route = Route.Schedule(iso) },
                            onOpenAuspicious = { route = Route.Auspicious },
                        )

                        Tab.WEATHER -> WeatherScreen(vm = weatherVm)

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
                AppTabBar(current = tab, onSelect = { tab = it })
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
            BackHandler { route = Route.Day(current.date) }
            FestivalDetailScreen(
                name = current.name,
                date = current.date,
                onBack = { route = Route.Day(current.date) },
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
            DateCalcScreen(onBack = { route = Route.Tabs })
        }

        Route.Auspicious -> {
            BackHandler { route = Route.Tabs }
            AuspiciousScreen(
                onBack = { route = Route.Tabs },
                onOpenDay = { date = it; route = Route.Day(it) },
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
                onOpenFestival = { name, d -> date = d; route = Route.Festival(name, d) },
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
                onOpenFestival = { name -> route = Route.Festival(name, date) },
            )
        }
    }
}

@Composable
private fun AppTabBar(current: Tab, onSelect: (Tab) -> Unit) {
    // 官方 tab_line_view 写死 1px（不是 dp）：换算成 1 物理像素，避免 3x 屏上画成 3px。
    val hairline = with(LocalDensity.current) { 1.toDp() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.CardBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { item ->
                val selected = item == current
                // 官方底部 Tab（MainTabLayout.java:156-181 + layout_main_tab*.xml）只挂
                // setOnClickListener，没有 selectableItemBackground / ripple；
                // 这里用 indication = null 去掉 Compose 默认水波纹，点按不再出现灰色阴影。
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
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
                            .clip(RoundedCornerShape(17.dp))
                            .then(if (selected) Modifier.background(AppColor.Primary) else Modifier)
                            .padding(horizontal = 18.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = item.label,
                            color = if (selected) AppColor.CardBg else AppColor.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
        }
        // 官方 layout_main_tab.xml:11-16：高 1px、色 #E6E6E6，贴在 Tab 栏顶部。
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .height(hairline)
                .background(AppColor.TabBarLine),
        )
    }
}

/** 供预览与测试使用的日期构造。 */
internal fun date(y: Int, m: Int, d: Int): SolarDate = SolarDate(y, m, d)
