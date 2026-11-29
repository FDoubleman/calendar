package app.wannianli.ui.weather

import android.app.Activity
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wannianli.R
import app.wannianli.ui.common.shareText
import app.wannianli.ui.theme.AppColor
import app.wannianli.weather.City
import app.wannianli.weather.DailyForecast
import app.wannianli.weather.LifeIndex
import app.wannianli.weather.WeatherAnomaly
import app.wannianli.weather.WeatherAnomalyBuilder
import app.wannianli.weather.WeatherIcon
import app.wannianli.weather.WeatherSnapshot

/**
 * 天气 Tab —— 结构、尺寸、颜色、文案全部对齐官方 `fragment_weather_page.xml` +
 * `fragment_weather_view.xml` + `weather_today_view.xml`（见 docs/04）。
 *
 * 官方页面是「背景插画固定 + RecyclerView 内容滚动 + 顶栏随滚动渐显红底」：
 * - 插画 1125×1686，按 `centerCrop` 铺 502dp 高（`z.b()`，真机 1758px）；
 * - 顶栏高 46dp + 状态栏，初始透明，滚动到 `插画高 - 78dp` 时完全变成 `#D03D3D`；
 * - 今日卡：大字 75sp Avenir、天气、AQI 徽标、风力/湿度，右侧原版人物位（Spine 运行时
 *   未引入，见 docs/11 R31 的差异说明）；
 * - 42dp 雨卡、74dp 今明卡、70dp 双生活提示、24h/15d/40d/高级功能/生活服务/日出日落月相/页脚。
 *
 * 所有 dp/颜色/字号/文案均取自 apktool 反编译产物；截图只用于最终像素校验。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    vm: WeatherViewModel = viewModel(),
    onOpenAnomaly: (WeatherAnomaly) -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showSearch by remember { mutableStateOf(false) }
    var lifeTip by remember { mutableStateOf<LifeTipDialog?>(null) }
    var showRain by remember { mutableStateOf(false) }
    var showVip by remember { mutableStateOf(false) }
    var dayDetail by remember { mutableStateOf<DailyForecast?>(null) }

    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            vm.locate { msg -> toast(context, msg) }
        } else {
            toast(context, "未授予定位权限")
        }
    }
    val snapshot = state.snapshot
    val anomalies = remember(snapshot) {
        snapshot?.let { WeatherAnomalyBuilder.from(it) } ?: emptyList()
    }
    val night = remember(snapshot) { snapshot?.let { isNightNow(it) } ?: false }

    // 官方天气页是插画/红顶栏：状态栏图标用白色
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val old = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { old?.let { controller?.isAppearanceLightStatusBars = it } }
    }

    LaunchedEffect(Unit) { vm.refresh(force = false) }

    val listState = rememberLazyListState()
    val scrollPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 10_000
        }
    }
    val fadeEnd = with(androidx.compose.ui.platform.LocalDensity.current) { (HERO_HEIGHT - 78.dp).toPx() }
    val topAlpha = ((scrollPx - fadeEnd * 0.5f) / (fadeEnd * 0.5f)).coerceIn(0f, 1f)
    // 插画属于滚动内容：官方 `WeatherBackgroundView` 随列表上移（真机验证：滚动 261px 后
    // 插画底边也上移 261px）。这里按 1:1 平移，滚过 hero 后不再露出插画。
    val heroHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { HERO_HEIGHT.roundToPx() }
    val imageOffsetPx = scrollPx.coerceAtMost(heroHeightPx)

    Box(Modifier.fillMaxSize().background(WP.page)) {
        // 插画：官方 `weather_bg_view`，与 hero 内容一起滚动
        if (snapshot != null) {
            Image(
                painter = painterResource(WeatherArt.heroBackground(snapshot.now.icon, night)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HERO_HEIGHT)
                    .offset { androidx.compose.ui.unit.IntOffset(0, -imageOffsetPx) },
            )
        }

        Column(Modifier.fillMaxSize()) {
            WeatherTopBar(
                alpha = topAlpha,
                city = state.city,
                cities = state.cities,
                locating = state.locating,
                onAddCity = { showSearch = true },
                onShare = { snapshot?.let { shareWeather(it, context) } },
                onPickCity = { vm.selectCity(it) },
            )

            when {
                snapshot != null -> {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        PullToRefreshBox(
                            isRefreshing = state.loading,
                            onRefresh = { vm.refresh() },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    bottom = 8.dp,
                                ),
                            ) {
                                item("hero") {
                                    HeroSection(
                                        snapshot = snapshot,
                                        night = night,
                                        anomalies = anomalies,
                                        onOpenAnomaly = onOpenAnomaly,
                                        onOpenRain = { showRain = true },
                                        onLifeTip = { lifeTip = it },
                                    )
                                }
                                item("hourly") { HourlyCard(snapshot) }
                                item("daily15") { Daily15Card(snapshot) { dayDetail = it } }
                                item("trend40") { Trend40Card(snapshot, onRemind = { showVip = true }) }
                                item("senior") { SeniorCard(onClick = { showVip = true }) }
                                item("index") { IndexGridCard(snapshot.indices, onPick = { lifeTip = it }) }
                                item("sunmoon") { SunMoonCard(snapshot) }
                                item("source") { SourceFooter() }
                            }
                        }
                        // 刷新失败的轻提示：官方刷新失败保留旧数据、不占布局高度
                        if (state.error != null) {
                            StalePill(
                                text = "数据加载失败，点击重试",
                                onClick = { vm.refresh() },
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                            )
                        }
                    }
                }

                state.error != null -> WeatherErrorPage(state.error!!) { vm.refresh() }
                else -> LoadingBox()
            }
        }
    }

    if (showSearch) {
        CitySearchDialog(
            state = state,
            onSearch = vm::search,
            onLocate = {
                permissionLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
            },
            onPick = {
                keyboard?.hide()
                focusManager.clearFocus()
                vm.addCity(it)
                vm.selectCity(it)
                showSearch = false
            },
            onPickSaved = {
                vm.selectCity(it)
                showSearch = false
            },
            onRemove = { vm.removeCity(it) },
            onDismiss = {
                keyboard?.hide()
                focusManager.clearFocus()
                showSearch = false
                vm.clearSearch()
            },
        )
    }

    lifeTip?.let { tip ->
        AlertDialog(
            onDismissRequest = { lifeTip = null },
            title = { Text(tip.title, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(tip.value, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = WP.text)
                    if (tip.desc.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(tip.desc, fontSize = 14.sp, color = WP.sub, lineHeight = 21.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { lifeTip = null }) { Text("知道了") } },
        )
    }

    if (showRain) {
        RainDialog(snapshot) { showRain = false }
    }

    if (showVip) {
        AlertDialog(
            onDismissRequest = { showVip = false },
            title = { Text("会员专享", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text("台风灾害预警、天气周报为官方会员功能。", fontSize = 14.sp, color = WP.sub) },
            confirmButton = { TextButton(onClick = { showVip = false }) { Text("知道了") } },
        )
    }

    dayDetail?.let { day ->
        WeatherDayDetailDialog(day = day, onDismiss = { dayDetail = null })
    }
}

/** 天气页主题色（官方浅色皮肤；深色模式跟随 App）。 */
internal object WP {
    private val dark get() = AppColor.isDark
    val page get() = if (dark) Color(0xFF0F0F0F) else Color(0xFFF1F1F1)
    val card get() = if (dark) Color(0xFF1E1E1E) else Color.White
    val text get() = if (dark) Color(0xFFE9E9E9) else Color(0xFF222222)
    val text3 get() = if (dark) Color(0xFFBDBDBD) else Color(0xFF333333)
    val text4 get() = if (dark) Color(0xFFBDBDBD) else Color(0xFF444444)
    val sub get() = if (dark) Color(0xFF9A9A9A) else Color(0xFF777777)
    val faint get() = if (dark) Color(0xFF7A7A7A) else Color(0xFFAAAAAA)
    val divider get() = if (dark) Color(0xFF2C2C2C) else Color(0xFFF4F4F4)
    val lifeLeftEnd get() = if (dark) Color(0xFF22272E) else Color(0xFFEFF5FE)
    val lifeRightEnd get() = if (dark) Color(0xFF2A241E) else Color(0xFFFFF8F0)
    val shadow get() = Color(0x33000000)
}

/** 插画高度：官方 1758px / 3.5 = 502.3dp（`z.b()` 在本机的结果）。 */
private val HERO_HEIGHT = 502.dp

/** 今日底块（插画内的内容区）高度：官方 1492px / 3.5 = 426.3dp（`z.f()`）。 */
private val HERO_BASE = 426.dp

/** 首页 hero 区块总高（含今明卡与生活提示）：官方 1917px / 3.5 ≈ 548dp。 */
private val HERO_TOTAL = 548.dp

private val AvenirFamily = FontFamily(Font(R.font.avenir_weather))

/** 大字温度字体：官方 `d.a()` → `Avenir-Medium-woff-7.ttf`。 */

// --------------------------------------------------------------------- 顶栏

@Composable
private fun WeatherTopBar(
    alpha: Float,
    city: City,
    cities: List<City>,
    locating: Boolean,
    onAddCity: () -> Unit,
    onShare: () -> Unit,
    onPickCity: (City) -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        // 官方 `weather_top_view`：初始透明，滚动后渐变到主题红
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        if (alpha > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp + statusTop)
                    .background(Color(0xFFD03D3D).copy(alpha = alpha)),
            )
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(start = 14.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).clickable(onClick = onAddCity),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.weather_icon_tianjia),
                        contentDescription = "添加城市",
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = city.fullName,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(shadow = Shadow(Color(0x40000000), Offset(1f, 1f), 3f)),
                    )
                }
                if (locating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = Color.White,
                        strokeWidth = 1.5.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onShare)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_home_weather_share),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text("分享", color = Color.White, fontSize = 15.sp)
                }
            }
            if (cities.size > 1) {
                Row(
                    modifier = Modifier
                        .height(8.dp)
                        .padding(start = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    cities.forEach { item ->
                        val selected = item.id == city.id
                        Box(
                            modifier = Modifier
                                .size(if (selected) 6.dp else 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) Color.White else Color.White.copy(alpha = 0.5f),
                                )
                                .clickable { onPickCity(item) },
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- 首屏 hero

@Composable
private fun HeroSection(
    snapshot: WeatherSnapshot,
    night: Boolean,
    anomalies: List<WeatherAnomaly>,
    onOpenAnomaly: (WeatherAnomaly) -> Unit,
    onOpenRain: () -> Unit,
    onLifeTip: (LifeTipDialog) -> Unit,
) {
    val today = snapshot.today
    val air = snapshot.air
    val temp = remember(snapshot) {
        val raw = snapshot.now.temp
        if (today == null) raw else raw.coerceIn(today.tempMin, today.tempMax)
    }
    val weatherText = snapshot.now.text
    val dress = snapshot.indices.firstOrNull { it.type == 3 }
    val rain = remember(snapshot) { rainGearNeeded(snapshot) }
    val rainCardText = remember(snapshot) { rainCardText(snapshot) }

    Box(Modifier.fillMaxWidth().height(HERO_TOTAL)) {
        // ---- 今日概览（官方 weather_content_cl：0..168dp）
        Box(Modifier.fillMaxWidth().height(169.dp)) {
            Text(
                text = "$temp°",
                color = Color.White,
                fontSize = 75.sp,
                fontFamily = AvenirFamily,
                style = TextStyle(shadow = Shadow(Color(0x66000000), Offset(2f, 2f), 2f)),
                modifier = Modifier.offset(x = 22.dp, y = 0.dp),
            )
            Row(
                modifier = Modifier.offset(x = 22.dp, y = 82.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = weatherText,
                    color = Color.White,
                    fontSize = 20.sp,
                    style = TextStyle(shadow = Shadow(Color(0x66000000), Offset(2f, 2f), 2f)),
                )
                if (air != null && air.aqi > 0) {
                    Spacer(Modifier.width(6.dp))
                    AqiTag(air.aqi, air.category)
                }
            }
            Row(
                modifier = Modifier.offset(x = 22.dp, y = 114.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = snapshot.now.windDir + snapshot.now.windScale + "级",
                    color = Color.White,
                    fontSize = 14.sp,
                    style = TextStyle(shadow = Shadow(Color(0x66000000), Offset(2f, 2f), 2f)),
                )
                Box(
                    Modifier
                        .padding(horizontal = 5.dp)
                        .width(1.dp)
                        .height(10.dp)
                        .background(Color(0xFFF7F7F7)),
                )
                Text(
                    text = "湿度${snapshot.now.humidity}%",
                    color = Color.White,
                    fontSize = 14.sp,
                    style = TextStyle(shadow = Shadow(Color(0x66000000), Offset(2f, 2f), 2f)),
                )
            }
            // 官方 `weather_alarm_rolling_view`：距左 22dp、高 26dp，位于风力行下方
            if (anomalies.isNotEmpty()) {
                Column(Modifier.offset(x = 22.dp, y = 140.dp)) {
                    anomalies.take(2).forEach { anomaly ->
                        AnomalyPill(anomaly, onOpenAnomaly)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }

        // ---- 原版右侧人物：官方为 Spine「小丽」（380×656px 区域）。此处用原版 res 里的
        //      小丽静态立绘 `ic_ai_chat_xl_big`（390×625 ink bbox）按同位置/同尺寸摆放，
        //      详见 docs/15 §5 差异说明。
        Image(
            painter = painterResource(R.drawable.weather_character_xl),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .offset(x = 217.dp, y = 121.dp)
                .size(109.dp, 187.dp),
        )
        // 官方语音入口 `fl_speak_weather`（qipao 40dp + 24dp 麦克风，位于人物左上）
        Box(
            modifier = Modifier
                .offset(x = 305.dp, y = 175.dp)
                .size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.weather_icon_qipao),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painterResource(R.drawable.weather_icon_sound),
                contentDescription = "语音播报",
                modifier = Modifier.size(24.dp),
            )
        }

        // ---- 插画底部白色渐变（官方 `ivWeatherShadow` 108dp）
        Image(
            painter = painterResource(R.drawable.weather_img_zhezhao),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp)
                .offset(y = HERO_BASE - 108.dp),
        )

        // ---- 分钟级降水卡（官方 42dp 高、左右 10dp、距插画底 60dp）
        RainCard(
            text = rainCardText,
            icon = if (rainCardText.contains("雪")) R.drawable.new_weather_chancesnow
            else R.drawable.new_weather_lightrain,
            onClick = onOpenRain,
            modifier = Modifier.offset(x = 10.dp, y = 342.dp),
        )

        // ---- 今明两日卡（官方 74dp，浮在插画底块之上）
        TodayTomorrowCard(
            snapshot = snapshot,
            modifier = Modifier
                .offset(x = 10.dp, y = 394.dp)
                .fillMaxWidth()
                .padding(end = 20.dp),
        )

        // ---- 两个生活提示（官方 70dp）
        LifeTipRow(
            dress = dress,
            rain = rain,
            onTip = onLifeTip,
            modifier = Modifier
                .offset(x = 10.dp, y = 478.dp)
                .fillMaxWidth()
                .padding(end = 20.dp),
        )
    }
}

@Composable
private fun AqiTag(aqi: Int, category: String) {
    val level = when {
        aqi <= 50 -> 0
        aqi <= 100 -> 1
        aqi <= 150 -> 2
        aqi <= 200 -> 3
        aqi <= 300 -> 4
        else -> 5
    }
    Box(
        modifier = Modifier
            .height(17.dp)
            .widthIn(min = 30.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(WeatherArt.aqiColor(level))
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$category $aqi",
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun TodayTomorrowCard(snapshot: WeatherSnapshot, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(WP.card)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DayHalf(
            label = "今天",
            day = snapshot.today,
            air = snapshot.air,
            modifier = Modifier.weight(1f).fillMaxSize(),
            endPadding = 15.dp,
        )
        Box(Modifier.width(1.dp).height(32.dp).background(WP.divider))
        DayHalf(
            label = "明天",
            day = snapshot.tomorrow,
            air = null,
            modifier = Modifier.weight(1f).fillMaxSize(),
            startPadding = 15.dp,
        )
    }
}

@Composable
private fun DayHalf(
    label: String,
    day: DailyForecast?,
    air: app.wannianli.weather.AirQuality?,
    modifier: Modifier = Modifier,
    startPadding: Dp = 0.dp,
    endPadding: Dp = 0.dp,
) {
    Column(modifier.padding(start = startPadding, end = endPadding)) {
        Row(
            Modifier.fillMaxWidth().height(23.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = WP.text)
            if (air != null && air.aqi > 0) {
                Spacer(Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .width(27.dp)
                        .height(17.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(WeatherArt.aqiColor(air.level)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(air.category, color = Color.White, fontSize = 10.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            if (day != null) {
                Image(
                    painter = painterResource(WeatherArt.icon(day.iconDay, false)),
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (day != null) "${day.tempMax}/${day.tempMin}˚C" else "--/--˚C",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = WP.text,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = day?.let { weatherRangeText(it) } ?: "--",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = WP.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 今明卡的 27×17dp AQI 徽标；官方数据没有逐日 AQI 时隐藏。 */
@Composable
private fun DayAqiChip(day: DailyForecast) {
    // 和风 15 日接口不带逐日 AQI，官方 `today_weather_aqi_txt` 在无值时是 GONE。
}

@Composable
private fun RainCard(
    text: String,
    @androidx.annotation.DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = 20.dp)
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(WP.card)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 15.sp,
            color = WP.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Image(
            painter = painterResource(R.drawable.icon_home_card_more_gray),
            contentDescription = null,
            modifier = Modifier.size(11.dp),
        )
    }
}

// ------------------------------------------------------------- 生活提示卡

@Composable
private fun LifeTipRow(
    dress: LifeIndex?,
    rain: Boolean,
    onTip: (LifeTipDialog) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.height(70.dp)) {
        Row(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(WP.card)
                .padding(1.dp),
        ) {
            LifeTipCell(
                icon = WeatherArt.lifeTipIcon(false),
                title = "穿衣指数",
                value = dress?.category ?: "—",
                desc = dress?.text.orEmpty(),
                start = true,
                onClick = {
                    onTip(
                        LifeTipDialog(
                            title = "穿衣指数",
                            value = dress?.category ?: "—",
                            desc = dress?.text.orEmpty(),
                        ),
                    )
                },
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
            Spacer(Modifier.width(2.dp))
            LifeTipCell(
                icon = WeatherArt.lifeTipIcon(true),
                title = "雨具指数",
                value = if (rain) "需要" else "不需要",
                desc = if (rain) "未来有降水，出门记得带伞" else "不必带雨具",
                start = false,
                onClick = {
                    onTip(
                        LifeTipDialog(
                            title = "雨具指数",
                            value = if (rain) "需要" else "不需要",
                            desc = if (rain) "未来有降水，出门记得带伞" else "不必带雨具",
                        ),
                    )
                },
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
        }
        // 官方 `v_weather_life_tip_divider`：30dp 宽渐变分隔图，叠在两张卡中间
        Image(
            painter = painterResource(R.drawable.ic_weather_remind_bg_mid),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .align(Alignment.Center)
                .width(30.dp)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun LifeTipCell(
    icon: Int,
    title: String,
    value: String,
    desc: String,
    start: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(
                if (start) RoundedCornerShape(topStart = 11.dp, bottomStart = 11.dp)
                else RoundedCornerShape(topEnd = 11.dp, bottomEnd = 11.dp),
            )
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = if (AppColor.isDark) 0.06f else 1f), if (start) WP.lifeLeftEnd else WP.lifeRightEnd),
                ),
            )
            .clickable(onClick = onClick)
            .padding(start = if (start) 10.dp else 15.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = WP.faint, maxLines = 1)
            Spacer(Modifier.height(1.dp))
            Text(
                value,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = WP.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(21.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (AppColor.isDark) 0.12f else 1f))
                .padding(5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.icon_weather_life_more),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

// ---------------------------------------------------------------- 预警胶囊

@Composable
private fun AnomalyPill(anomaly: WeatherAnomaly, onOpen: (WeatherAnomaly) -> Unit) {
    Row(
        modifier = Modifier
            .widthIn(max = 159.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x33000000))
            .pointerInput(anomaly) { detectTapGestures { onOpen(anomaly) } }
            .padding(start = 2.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(anomalyBigIconRes(anomaly.icon)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = anomaly.shortDesc,
            color = Color.White,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Image(
            painter = painterResource(R.drawable.weather_icon_arrow1),
            contentDescription = null,
            modifier = Modifier.size(10.dp),
        )
    }
}

// ---------------------------------------------------------------- 状态页

@Composable
private fun LoadingBox() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Color(0xFFD03D3D), strokeWidth = 3.dp)
            Spacer(Modifier.height(12.dp))
            Text("正在获取天气…", color = WP.sub, fontSize = 13.sp)
        }
    }
}

@Composable
private fun WeatherErrorPage(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xFFF4F5F7)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.img_weather_empty),
                contentDescription = null,
                modifier = Modifier.size(102.dp, 58.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(message, color = Color(0xFF999999), fontSize = 16.sp)
            Spacer(Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFFD03D3D))
                    .clickable(onClick = onRetry),
                contentAlignment = Alignment.Center,
            ) {
                Text("重新加载", color = Color.White, fontSize = 17.sp)
            }
        }
    }
}

@Composable
private fun StalePill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC333333))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Color.White, fontSize = 12.sp)
    }
}

// ---------------------------------------------------------------- 弹窗

@Composable
private fun RainDialog(snapshot: WeatherSnapshot?, onDismiss: () -> Unit) {
    val next = snapshot?.hourly?.take(4).orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("分钟级降水", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(rainCardText(snapshot), fontSize = 14.sp, color = WP.text)
                Spacer(Modifier.height(10.dp))
                next.forEach { hour ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(hour.timeLabel, fontSize = 13.sp, color = WP.sub)
                        Text(hour.text, fontSize = 13.sp, color = WP.sub)
                        Text("降水概率 ${hour.pop}%", fontSize = 13.sp, color = WP.sub)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun CitySearchDialog(
    state: WeatherUiState,
    onSearch: (String) -> Unit,
    onLocate: () -> Unit,
    onPick: (City) -> Unit,
    onPickSaved: (City) -> Unit,
    onRemove: (City) -> Unit,
    onDismiss: () -> Unit,
) {
    var keyword by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择城市", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onLocate).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("📍", fontSize = 13.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (state.locating) "正在定位…" else "定位到当前城市",
                        fontSize = 14.sp,
                        color = Color(0xFFD03D3D),
                    )
                }
                if (state.cities.size > 1) {
                    Text("已添加", fontSize = 12.sp, color = WP.sub)
                    state.cities.take(6).forEach { city ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                city.fullName,
                                fontSize = 14.sp,
                                color = if (city.id == state.city.id) Color(0xFFD03D3D) else WP.text,
                                modifier = Modifier.weight(1f).clickable { onPickSaved(city) },
                            )
                            Text(
                                "删除",
                                fontSize = 12.sp,
                                color = WP.faint,
                                modifier = Modifier.clickable { onRemove(city) },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedTextField(
                    value = keyword,
                    onValueChange = {
                        keyword = it
                        onSearch(it)
                    },
                    singleLine = true,
                    placeholder = { Text("输入城市名，如「海淀」「上海」", fontSize = 13.sp) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(keyword) }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                when {
                    state.searching -> Text("搜索中…", fontSize = 12.sp, color = WP.sub)
                    state.searchError != null -> Text(state.searchError!!, fontSize = 12.sp, color = Color(0xFFC94A3F))
                    state.searchResults.isEmpty() && keyword.isNotBlank() -> Text(
                        "没有找到匹配的城市",
                        fontSize = 12.sp,
                        color = WP.sub,
                    )
                }
                state.searchResults.take(8).forEach { city ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onPick(city) }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(city.name, fontSize = 14.sp, color = WP.text)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = listOf(city.adm1, city.adm2)
                                .filter { it.isNotBlank() && it != city.name }
                                .distinct()
                                .joinToString(" "),
                            fontSize = 11.sp,
                            color = WP.faint,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

// ---------------------------------------------------------------- 数据辅助

/** 数据类：生活提示弹窗内容。 */
internal data class LifeTipDialog(val title: String, val value: String, val desc: String)

/** 当前是否夜间：官方 `checkIsDateOrNight` 用日出/日落的分钟级闭区间。 */
internal fun isNightNow(s: WeatherSnapshot): Boolean {
    if (WeatherIcon.isNight(s.now.icon)) return true
    val day = s.today ?: return false
    val now = java.util.Calendar.getInstance()
    val nowMin = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
    fun parse(t: String): Int? {
        val p = t.split(":")
        return if (p.size == 2) p[0].toIntOrNull()?.times(60)?.plus(p[1].toIntOrNull() ?: return null) else null
    }
    val rise = parse(day.sunrise) ?: return false
    val set = parse(day.sunset) ?: return false
    return nowMin < rise || nowMin > set
}

/** 今明卡右侧文案：官方「晴转多云」，相同时只显示一个。 */
internal fun weatherRangeText(day: DailyForecast): String {
    if (day.textDay == day.textNight) return day.textDay
    val text = day.textDay + "转" + day.textNight
    return text
}

/** 雨具指数：官方来自 `basic_life_indexes`；和风无此项，这里按未来 2 小时降水/天气推导。 */
internal fun rainGearNeeded(s: WeatherSnapshot): Boolean {
    val day = s.today
    if (day != null && (day.textDay.contains("雨") || day.textDay.contains("雪") || day.precip > 0.0)) return true
    return s.hourly.take(2).any { it.pop >= 40 || it.text.contains("雨") || it.text.contains("雪") }
}

/** 分钟级降水卡文案（官方 `WeatherRainCardView` 文案区）。 */
internal fun rainCardText(s: WeatherSnapshot?): String {
    if (s == null) return "暂无降水数据"
    val next = s.hourly.take(2)
    val snow = next.any { it.text.contains("雪") }
    val rain = next.any { it.text.contains("雨") } || next.any { it.pop >= 40 }
    return when {
        snow -> "未来两小时有雪，出门注意防滑"
        rain -> "未来两小时可能下雨，出门记得带伞"
        else -> "未来两小时不会下雨，放心出门吧"
    }
}

/** 和风生活指数 → 官方两字简称（`weather_zhishu_item` 的 `tv_life_tip`）。 */
internal fun indexShortName(item: LifeIndex): String = when (item.type) {
    1 -> "运动"; 2 -> "洗车"; 3 -> "穿衣"; 4 -> "钓鱼"
    5 -> "紫外线强度"; 6 -> "旅游"; 7 -> "过敏"; 8 -> "舒适度"
    9 -> "感冒"; 10 -> "污染"; 11 -> "空调"; 12 -> "太阳镜"
    13 -> "化妆"; 14 -> "晾晒"; 15 -> "交通"; 16 -> "防晒"
    else -> item.shortName
}

private fun toast(context: Context, message: String) {
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
}

/** 分享当前天气文本（官方顶栏「分享」）。 */
private fun shareWeather(s: WeatherSnapshot, context: Context) {
    val text = buildString {
        appendLine("【${s.city.fullName}】${s.now.temp}° ${s.now.text}")
        appendLine("${s.now.windDir}${s.now.windScale}级　湿度${s.now.humidity}%　能见度${s.now.visibility}km")
        s.today?.let { appendLine("今天 ${it.tempMax}°/${it.tempMin}° ${weatherRangeText(it)}") }
        s.tomorrow?.let { appendLine("明天 ${it.tempMax}°/${it.tempMin}° ${weatherRangeText(it)}") }
        append("—— 来自「中华万年历」")
    }
    context.shareText(text, "天气分享")
}
