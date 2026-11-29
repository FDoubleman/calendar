package app.wannianli.ui.weather

import android.app.Activity
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import app.wannianli.weather.LifeIndexItem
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
    var lifeTip by remember { mutableStateOf<app.wannianli.weather.LifeIndexItem?>(null) }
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

    // 原版天气页的 14 个区块是一次性 addView 到 RecyclerView 的（非懒加载），
    // 这里同样用 Column + verticalScroll：所有卡片在数据到达时一次组合完成，
    // 避免滚到 15 日卡时第一次组合（6 列温度曲线 + 农历/节日计算）造成一次顿挫。
    //
    // 滚动状态只在顶栏的 drawBehind 里读取；页面根组合、插画都不读 scrollState，
    // 滚动时只移动滚动节点，不触发任何重组/重排。
    val listState = rememberLazyListState()
    // 顶栏高 = 状态栏 + 34dp 城市行 + 8dp 指示点 + 4dp；hero 内容从这之后开始。
    val contentTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 46.dp
    // 插画属于页面固定背景：官方 `weather_bg_view` 在 RecyclerView 外层，
    // 滚动时 bounds 始终是 [0,0][1260,1674]（只移动列表里的温度/天气/风湿度文字）。
    Box(Modifier.fillMaxSize().background(WP.page)) {
        // 固定插画：官方 `weather_bg_view`
        if (snapshot != null) {
            Image(
                painter = painterResource(WeatherArt.heroBackground(snapshot.now.icon, night)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HERO_IMAGE_HEIGHT),
            )
        }

        // 原版右侧人物与语音入口属于固定背景层（原版 `spine_anim_view` /
        // `fl_speak_weather` 的 bounds 在所有滚动位置都是 [759,696][1139,1352]），
        // 不随列表滚动。这里放在滚动 Column 之前，卡片向上滚时会盖住人物。
        if (snapshot != null) {
            Image(
                painter = painterResource(R.drawable.weather_character_xl),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset(x = 217.dp, y = contentTop + 121.dp)
                    .size(109.dp, 187.dp),
            )
            Box(
                modifier = Modifier
                    .offset(x = 305.dp, y = contentTop + 175.dp)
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
        }

        Column(Modifier.fillMaxSize()) {
            WeatherTopBar(
                listState = listState,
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
                                // 每个区块自己铺页面灰底，固定插画不会从缝隙/页边距透出。
                                item("hourly") {
                                    Box(Modifier.fillMaxWidth().background(WP.page)) {
                                        HourlyCard(snapshot)
                                    }
                                }
                                item("daily15") {
                                    Box(Modifier.fillMaxWidth().background(WP.page)) {
                                        Daily15Card(snapshot) { dayDetail = it }
                                    }
                                }
                                item("trend40") {
                                    Box(Modifier.fillMaxWidth().background(WP.page)) {
                                        Trend40Card(snapshot, onRemind = { showVip = true })
                                    }
                                }
                                item("senior") {
                                    Box(Modifier.fillMaxWidth().background(WP.page)) {
                                        SeniorCard(onClick = { showVip = true })
                                    }
                                }
                                item("index") {
                                    Box(Modifier.fillMaxWidth().background(WP.page)) {
                                        IndexGridCard(
                                            indices = snapshot.lifeIndexes,
                                            moreUrl = snapshot.moreIndexUrl,
                                            onPick = { item ->
                                                if (item.link.isNotBlank()) {
                                                    openUrl(context, item.link)
                                                } else {
                                                    lifeTip = item
                                                }
                                            },
                                            onMore = { openUrl(context, snapshot.moreIndexUrl) },
                                        )
                                    }
                                }
                                item("sunmoon") {
                                    Box(Modifier.fillMaxWidth().background(WP.page)) {
                                        SunMoonCard(snapshot)
                                    }
                                }
                                item("source") {
                                    Box(Modifier.fillMaxWidth().background(WP.page)) {
                                        SourceFooter()
                                    }
                                }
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

    lifeTip?.let { item ->
        // 原版 WeatherLifeDialog：315dp 宽、背景色/按钮色来自指数条目、dim 0.6。
        DisposableEffect(item) {
            val dialog = WeatherLifeDialog(context, item)
            dialog.show()
            onDispose { dialog.dismiss() }
        }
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

/** 插画高度：官方 `weather_bg_view` 实测 [0,0][1260,1674] = 478.3dp（不是 z.b() 的 502dp）。 */
private val HERO_IMAGE_HEIGHT = 478.3.dp

/** 顶栏渐变计算用的插画高（官方 `z.b()` 1758px / 3.5 = 502.3dp）。 */
private val HERO_HEIGHT = 502.dp

/**
 * 今日底块（插画内的内容区）高度：官方 `weatherTodayBaseView` 实测
 * [0,343][1260,1751] = 1408px / 3.5 = 402.3dp（`z.f()`）。
 */
private val HERO_BASE = 402.3.dp

/**
 * 首页 hero 区块总高：官方 `rl_content` [0,343][1260,1933] = 1590px / 3.5 = 454.3dp，
 * 再加生活提示下方 10dp 间距 → 24h 卡顶部相对 hero 起点 534.3dp。
 */
private val HERO_TOTAL = 534.3.dp

private val AvenirFamily = FontFamily(Font(R.font.avenir_weather))

/** 大字温度字体：官方 `d.a()` → `Avenir-Medium-woff-7.ttf`。 */

// --------------------------------------------------------------------- 顶栏

@Composable
private fun WeatherTopBar(
    listState: LazyListState,
    city: City,
    cities: List<City>,
    locating: Boolean,
    onAddCity: () -> Unit,
    onShare: () -> Unit,
    onPickCity: (City) -> Unit,
) {
    // 官方 `weather_top_view`：初始透明，滚动后渐变到主题红。
    // alpha 在 drawBehind 里按 scrollState 现算，滚动时不重组顶栏；节点也始终存在。
    val fadeEnd = with(androidx.compose.ui.platform.LocalDensity.current) { (HERO_HEIGHT - 78.dp).toPx() }
    Box(Modifier.fillMaxWidth()) {
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp + statusTop)
                .drawBehind {
                    val px = if (listState.firstVisibleItemIndex == 0) {
                        listState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        fadeEnd
                    }
                    val alpha = ((px - fadeEnd * 0.5f) / (fadeEnd * 0.5f)).coerceIn(0f, 1f)
                    drawRect(Color(0xFFD03D3D), alpha = alpha)
                },
        )
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(start = 14.dp, end = 8.dp),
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
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        // 原版 `llWeatherShare` 在 46dp 高的 actions 里垂直居中（中心 262px），
                        // 比城市行低约 9dp；这里用 offset 校正视觉位置，不改布局高度。
                        .offset(x = (-0.57).dp, y = 5.99.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_home_weather_share),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    AndroidTextView(
                        text = "分享",
                        sizeSp = 15f,
                        color = Color.White,
                        includeFontPadding = false,
                        gravity = Gravity.CENTER_VERTICAL,
                        heightDp = 18.dp,
                    )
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
            // 官方 `weather_top_view` 高 56dp（343px / 3.5）；城市行 34dp + 指示点 8dp
            // 之后再补 4dp，让 `weather_refresh_layout` 从 y=343px 开始。
            Spacer(Modifier.height(4.dp))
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
    onLifeTip: (LifeIndexItem) -> Unit,
) {
    val today = snapshot.today
    val air = snapshot.air
    val temp = remember(snapshot) {
        val raw = snapshot.now.temp
        if (today == null) raw else raw.coerceIn(today.tempMin, today.tempMax)
    }
    val weatherText = snapshot.now.text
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
                modifier = Modifier.offset(x = 22.dp, y = 80.dp),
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
                modifier = Modifier.offset(x = 22.57.dp, y = 112.dp),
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
            modifier = Modifier.offset(x = 10.dp, y = 318.3.dp),
        )

        // ---- 今明两日卡（官方 74dp，浮在插画底块之上）
        TodayTomorrowCard(
            snapshot = snapshot,
            modifier = Modifier
                .offset(x = 10.dp, y = 370.3.dp)
                .fillMaxWidth()
                .padding(end = 20.dp),
        )

        // ---- 两个生活提示（官方 70dp）
        // 穿衣/雨具提示区域（含今明卡下方 10dp 间隙、左右页边距）铺页面纯色底：
        // 原版插画只到 hero 底块，生活提示已经在插画下方；之前固定插画会从
        // 提示卡四周的透明区域露出来，看起来像图片背景漏了。
        Box(
            Modifier
                .offset(y = 444.3.dp)
                .fillMaxWidth()
                .height(90.dp)
                .background(WP.page),
        )

        LifeTipRow(
            tips = snapshot.lifeTips,
            onTip = onLifeTip,
            modifier = Modifier
                .offset(x = 10.dp, y = 454.3.dp)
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
    // 原版 `y.java:548`：`d1.i(ctx, aqi) + " " + aqi`，d1.i 返回短等级（优/良/轻度/…）。
    val label = DailyForecast.AQI_LABELS.getOrElse(level) { category }
    Box(
        modifier = Modifier
            .offset(y = 0.86.dp)
            .height(17.dp)
            .widthIn(min = 30.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(WeatherArt.aqiColor(level))
            .padding(horizontal = 4.86.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$label $aqi",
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
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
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

/**
 * 今明卡单侧：官方 `weather_today_layout` / `weather_tow_layout`（ConstraintLayout）。
 *
 * - 30dp 天气图标贴内容区顶部（与 23dp 的「今天」文字行重叠，不是同一行，避免被 23dp 裁切）；
 * - 「今天」16sp bold、高 23dp，垂直居中于 30dp 图标 → 距内容顶 3.5dp；
 * - AQI 27×17dp 10sp 白字，距文字 5dp，只显示短等级（优/良/轻度/…）；
 * - 温度 15sp bold、高 21dp 贴底；天气现象 14sp bold、高 20dp 贴底靠右；
 * - 中间 1×32dp `#F4F4F4` 分隔条。
 */
@Composable
private fun DayHalf(
    label: String,
    day: DailyForecast?,
    air: app.wannianli.weather.AirQuality?,
    modifier: Modifier = Modifier,
    startPadding: Dp = 0.dp,
    endPadding: Dp = 0.dp,
) {
    Box(modifier.padding(start = startPadding, end = endPadding)) {
        if (day != null) {
            Image(
                painter = painterResource(WeatherArt.icon(day.iconDay, false)),
                contentDescription = null,
                modifier = Modifier.align(Alignment.TopEnd).size(30.dp),
            )
        }
        Column(Modifier.fillMaxSize()) {
            // 23dp 文字行在 30dp 图标范围内垂直居中：上移 3.5dp
            Row(
                Modifier.fillMaxWidth().height(23.dp).offset(y = 3.5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AndroidTextView(
                    text = label,
                    sizeSp = 16f,
                    color = WP.text,
                    bold = true,
                    includeFontPadding = false,
                    gravity = Gravity.CENTER_VERTICAL,
                    heightDp = 23.dp,
                )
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
                        Text(
                            text = DailyForecast.AQI_LABELS.getOrElse(air.level) { air.category },
                            color = Color.White,
                            fontSize = 10.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().height(21.dp), verticalAlignment = Alignment.CenterVertically) {
                AndroidTextView(
                    text = if (day != null) "${day.tempMax}/${day.tempMin}°C" else "--/--°C",
                    sizeSp = 15f,
                    color = WP.text,
                    bold = true,
                    includeFontPadding = false,
                    gravity = Gravity.CENTER_VERTICAL,
                    heightDp = 21.dp,
                )
                Spacer(Modifier.weight(1f))
                AndroidTextView(
                    text = day?.let { weatherRangeText(it) } ?: "--",
                    sizeSp = 14f,
                    color = WP.text,
                    bold = true,
                    includeFontPadding = false,
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL,
                    heightDp = 20.dp,
                    maxLines = 1,
                    ellipsize = TextUtils.TruncateAt.END,
                    modifier = Modifier.offset(y = (-1.71).dp),
                )
            }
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
            fontSize = 14.sp,
            color = WP.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).offset(x = 0.57.dp, y = (-1.71).dp),
        )
        Image(
            painter = painterResource(R.drawable.icon_home_card_more_gray),
            contentDescription = null,
            modifier = Modifier.size(11.dp),
        )
    }
}

// ------------------------------------------------------------- 生活提示卡

/**
 * 24 小时预报上方的两条生活提示：官方 `WeatherLifeTipView` + `view_weather_life_tip.xml`。
 *
 * 文字/取值/弹窗数据全部来自原版 `basic_life_indexes`（见 `LifeIndexItem`）；
 * 颜色规则：第一条恒为 `#19B9F3`，第二条标题含「雨/伞」用 `#FF873D`，否则同第一条蓝色。
 */
@Composable
private fun LifeTipRow(
    tips: List<LifeIndexItem>,
    onTip: (LifeIndexItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tips.isEmpty()) return
    Box(modifier.height(70.dp)) {
        Row(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(WP.card)
                .padding(1.dp),
        ) {
            LifeTipCell(
                item = tips.getOrNull(0),
                index = 0,
                start = true,
                onTip = onTip,
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
            if (tips.size > 1) {
                LifeTipCell(
                    item = tips[1],
                    index = 1,
                    start = false,
                    onTip = onTip,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
            }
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
    item: LifeIndexItem?,
    index: Int,
    start: Boolean,
    onTip: (LifeIndexItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (item == null) return
    val title = item.displayTitle
    val valueColor = LifeStyle.tipValueColor(index, title)
    Row(
        modifier = modifier
            .clip(
                if (start) RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)
                else RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
            )
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (AppColor.isDark) 0.06f else 1f),
                        if (start) WP.lifeLeftEnd else WP.lifeRightEnd,
                    ),
                ),
            )
            .clickable { onTip(item) }
            .padding(start = if (start) 10.dp else 15.dp, end = if (start) 15.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(LifeStyle.icon(item)),
            contentDescription = null,
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.width(7.dp))
        // 原版两个 TextView 的基线比同参数原生 TextView 高约 5px（同一设备实测），
        // 这里把整列上移 1.5dp，让标题/数值墨迹与原版 0–1px（见 docs/25 参数表）。
        Column(Modifier.weight(1f).offset(y = 0.21.dp)) {
            // 原版 title：14sp #AAAAAA、高 20dp、includeFontPadding=false、gravity=center_vertical
            AndroidTextView(
                text = title,
                sizeSp = 14f,
                color = WP.faint,
                includeFontPadding = false,
                gravity = Gravity.CENTER_VERTICAL,
                heightDp = 20.dp,
                maxLines = 1,
                ellipsize = TextUtils.TruncateAt.END,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(1.dp))
            // 原版 value：16sp sans-serif-medium、高 23dp、颜色见上
            AndroidTextView(
                text = item.tipValue,
                sizeSp = 16f,
                color = valueColor,
                medium = true,
                includeFontPadding = false,
                gravity = Gravity.CENTER_VERTICAL,
                heightDp = 23.dp,
                maxLines = 1,
                ellipsize = TextUtils.TruncateAt.END,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(7.dp))
        // 原版 `iv_weather_life_tip_*_arrow`：21dp 白圆 + 0.5dp #26DCE0E7 描边、内边距 5dp
        Box(
            modifier = Modifier
                .size(21.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(0.5.dp, Color(0x26DCE0E7), CircleShape)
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

/** 原版「更多指数」/限行项是 WebViewActivity；项目内没有内嵌浏览器，交给系统打开。 */
private fun openUrl(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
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
