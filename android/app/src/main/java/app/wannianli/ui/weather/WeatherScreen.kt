package app.wannianli.ui.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.input.pointer.pointerInput
import android.Manifest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wannianli.ui.theme.AppColor
import app.wannianli.R
import app.wannianli.ui.common.shareText
import app.wannianli.ui.theme.AppDimen
import app.wannianli.weather.AirQuality
import app.wannianli.weather.City
import app.wannianli.weather.DailyForecast
import app.wannianli.weather.HourlyForecast
import app.wannianli.weather.LifeIndex
import app.wannianli.weather.WeatherAnomaly
import app.wannianli.weather.WeatherAnomalyBuilder
import app.wannianli.weather.WeatherCategory
import app.wannianli.weather.WeatherIcon
import app.wannianli.weather.WeatherSnapshot
import app.wannianli.weather.WeatherWarning

/**
 * 天气页：和风天气数据，一次刷新渲染全部区块。
 *
 * 结构对照官方 `fragment_weather_view.xml` 的 14 个区块（见 docs/04），
 * 这里合并为 7 张卡片：主卡 / 今明 / 24 小时 / 15 日 / 生活指数 / 空气质量 / 日出日落月相。
 *
 * 失败态对齐官方：刷新失败时保留上一次内容（内存或磁盘缓存），只在顶部加一条
 * 「数据加载失败，点击重试」；完全没有数据时才显示整页空态，文案/图片取官方
 * `weather_empty_layout` 与 `net_load_error`。
 */
@Composable
fun WeatherScreen(
    vm: WeatherViewModel = viewModel(),
    onOpenAnomaly: (WeatherAnomaly) -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showSearch by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) vm.locate { msg -> toast(context, msg) } else toast(context, "未授予定位权限")
    }
    val snapshot = state.snapshot
    val anomalies = remember(snapshot) {
        snapshot?.let { WeatherAnomalyBuilder.from(it) } ?: emptyList()
    }

    // 每次进入天气 Tab 都走一次；仓库有 10 分钟缓存，命中时不会真的发请求
    LaunchedEffect(Unit) { vm.refresh(force = false) }

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        WeatherTopBar(
            city = state.city,
            loading = state.loading,
            onSearch = { showSearch = true },
            onRefresh = { vm.refresh() },
            onLocate = {
                permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
            locating = state.locating,
            snapshot = snapshot,
        )

        if (state.cities.size > 1) {
            CityChips(
                cities = state.cities,
                current = state.city,
                onSelect = { vm.selectCity(it) },
                onRemove = { vm.removeCity(it) },
            )
        }

        when {
            snapshot != null -> {
                if (state.error != null) {
                    WeatherStaleBanner(
                        message = "数据加载失败，点击重试",
                        onClick = { vm.refresh() },
                    )
                }
                WeatherContent(snapshot, anomalies, onOpenAnomaly)
            }
            state.error != null -> WeatherErrorPage(state.error!!) { vm.refresh() }
            else -> LoadingBox()
        }
    }

    if (showSearch) {
        CitySearchDialog(
            state = state,
            onSearch = vm::search,
            onPick = {
                // 先收键盘再关弹窗：否则 IME 关闭会向 Activity 发一次 back，
                // 触发 AppRoot 的 BackHandler 把 Tab 切回「日历」。
                keyboard?.hide()
                focusManager.clearFocus()
                vm.selectCity(it)
                showSearch = false
            },
            onDismiss = {
                keyboard?.hide()
                focusManager.clearFocus()
                showSearch = false
                vm.clearSearch()
            },
        )
    }
}

/**
 * 刷新失败但仍有缓存时的顶部提示条（官方没有整页错误页，刷新失败只结束下拉动画、
 * 保留旧数据；这里用一条可点重试的细提示，避免遮住内容）。
 */
@Composable
private fun WeatherStaleBanner(message: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFF4E5))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⚠️", fontSize = 12.sp)
        Spacer(Modifier.width(6.dp))
        Text(message, color = Color(0xFFB25B00), fontSize = 12.sp)
    }
}

/**
 * 整页失败态：参数取官方 `fragment_weather_page.xml` 的 `weather_empty_layout`。
 *
 * - 背景 `@color/color_f4f5f7`；
 * - `img_weather_empty`（306×174px @xxhdpi → 102×58dp）；
 * - 文案 `common_text_size_34px` = 16sp、`color_999999`、上边距 15dp；
 * - 按钮 116×38dp、圆角 17dp、官方主色 `i0.B`（#D03D3D）、文字 17sp 白色。
 */
@Composable
private fun WeatherErrorPage(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F5F7)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.img_weather_empty),
                contentDescription = null,
                modifier = Modifier.size(102.dp, 58.dp),
            )
            Spacer(Modifier.height(15.dp))
            Text(message, color = Color(0xFF999999), fontSize = 16.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(19.dp))
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(AppColor.Primary)
                    .clickable(onClick = onRetry),
                contentAlignment = Alignment.Center,
            ) {
                Text("重新加载", color = Color.White, fontSize = 17.sp)
            }
        }
    }
}

@Composable
private fun WeatherTopBar(
    city: City,
    loading: Boolean,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    onLocate: () -> Unit,
    locating: Boolean,
    snapshot: WeatherSnapshot?,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(AppDimen.TitleBarHeight)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.clickable(onClick = onSearch),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("📍", fontSize = 13.sp)
            Spacer(Modifier.width(4.dp))
            Text(
                text = city.fullName,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text("  ▾", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = if (locating) "定位中…" else "📍定位",
            color = Color.White,
            fontSize = 11.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.18f))
                .clickable(enabled = !locating, onClick = onLocate)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "↗",
            color = Color.White,
            fontSize = 16.sp,
            modifier = Modifier
                .clickable { snapshot?.let { shareWeather(it, context) } }
                .padding(horizontal = 4.dp),
        )
        Spacer(Modifier.width(8.dp))
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = "⟳",
            color = Color.White,
            fontSize = 18.sp,
            modifier = Modifier.clickable(onClick = onRefresh).padding(4.dp),
        )
    }
}

@Composable
private fun LoadingBox() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = AppColor.Primary, strokeWidth = 3.dp)
            Spacer(Modifier.height(12.dp))
            Text("正在获取天气…", color = AppColor.TextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun WeatherContent(
    snapshot: WeatherSnapshot,
    anomalies: List<WeatherAnomaly>,
    onOpenAnomaly: (WeatherAnomaly) -> Unit,
) {
    val night = remember(snapshot.now.icon) { WeatherIcon.isNight(snapshot.now.icon) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            HeroCard(
                snapshot = snapshot,
                night = night,
                anomalies = anomalies,
                onOpenAnomaly = onOpenAnomaly,
            )
        }
        item { TodayTomorrowRow(snapshot) }
        item { HourlyCard(snapshot.hourly, snapshot.air) }
        item { DailyCard(snapshot.daily) }
        if (snapshot.daily30.isNotEmpty()) {
            item { TrendCard(snapshot.daily30) }
        }
        item { IndicesCard(snapshot.indices) }
        snapshot.air?.let { item { AirCard(it) } }
        snapshot.today?.let { item { SunMoonCard(it) } }
    }
}

// --------------------------------------------------------------------- 主卡

@Composable
private fun HeroCard(
    snapshot: WeatherSnapshot,
    night: Boolean,
    anomalies: List<WeatherAnomaly>,
    onOpenAnomaly: (WeatherAnomaly) -> Unit,
) {
    val category = WeatherIcon.category(snapshot.now.icon)
    val colors = when (category) {
        WeatherCategory.CLEAR -> if (night) listOf(Color(0xFF2C3E70), Color(0xFF1B2447))
        else listOf(Color(0xFF4E9DE6), Color(0xFF77BEF0))
        WeatherCategory.CLOUDY -> if (night) listOf(Color(0xFF3A4258), Color(0xFF262C3A))
        else listOf(Color(0xFF7C93AE), Color(0xFFA9BED4))
        WeatherCategory.RAIN -> listOf(Color(0xFF4A5A72), Color(0xFF6C7F99))
        WeatherCategory.SNOW -> listOf(Color(0xFF7E93A8), Color(0xFFB9C9D8))
        WeatherCategory.HAZE -> listOf(Color(0xFF8C8579), Color(0xFFB3AB9C))
        WeatherCategory.UNKNOWN -> listOf(AppColor.Primary, AppColor.PrimaryDark)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(Brush.verticalGradient(colors))
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = snapshot.city.fullName,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "更新于 ${snapshot.now.obsTimeLabel}",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                )
            }
            Text(WeatherIcon.emoji(snapshot.now.icon, night), fontSize = 34.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "${snapshot.now.temp}",
                color = Color.White,
                fontSize = 64.sp,
                fontWeight = FontWeight.Light,
            )
            Text(
                text = "°",
                color = Color.White,
                fontSize = 34.sp,
                modifier = Modifier.padding(bottom = 22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.padding(bottom = 12.dp)) {
                Text(snapshot.now.text, color = Color.White, fontSize = 18.sp)
                Spacer(Modifier.height(3.dp))
                Text(
                    "体感 ${snapshot.now.feelsLike}°",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf(
                "风向" to snapshot.now.windDir,
                "风力" to "${snapshot.now.windScale}级",
                "湿度" to "${snapshot.now.humidity}%",
                "能见度" to "${snapshot.now.visibility}km",
            ).forEach { (k, v) ->
                Column(Modifier.weight(1f)) {
                    Text(k, color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(v, color = Color.White, fontSize = 12.sp)
                }
            }
        }
        // 官方预警滚动条在今日卡内（`weather_alarm_rolling_view`，距左 22dp、高 26dp），
        // 这里跟随主卡放在风向行下方，底色 20% 黑，保证在蓝底上可读。
        if (anomalies.isNotEmpty()) {
            Spacer(Modifier.height(11.dp))
            anomalies.forEach { anomaly ->
                AnomalyPill(anomaly, onOpenAnomaly)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

// ------------------------------------------------------------------- 今明两日

@Composable
private fun TodayTomorrowRow(snapshot: WeatherSnapshot) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        snapshot.today?.let { DayMiniCard("今天", it, Modifier.weight(1f)) }
        snapshot.tomorrow?.let { DayMiniCard("明天", it, Modifier.weight(1f)) }
    }
}

@Composable
private fun DayMiniCard(label: String, day: DailyForecast, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, color = AppColor.TextSecondary)
            Spacer(Modifier.weight(1f))
            Text(WeatherIcon.emoji(day.iconDay), fontSize = 18.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${day.tempMax}° / ${day.tempMin}°",
            fontSize = 20.sp,
            color = AppColor.TextPrimary,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${day.textDay}转${day.textNight}",
            fontSize = 12.sp,
            color = AppColor.TextSecondary,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------------- 24 小时

@Composable
private fun HourlyCard(hourly: List<HourlyForecast>, air: AirQuality?) {
    if (hourly.isEmpty()) return
    val itemWidth = 64.dp
    val chartHeight = 158.dp
    val temps = hourly.map { it.temp }
    val maxTemp = temps.max()
    val minTemp = temps.min()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AppColor.CardBg)
            .padding(top = 12.dp, bottom = 12.dp),
    ) {
        Text(
            "24小时预报",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = AppColor.TextPrimary,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(3.dp))

        Row(Modifier.fillMaxWidth()) {
            // 左侧刻度：最高温 / 最低温（官方 `tv_high` / `tv_low`）
            Column(
                modifier = Modifier
                    .width(44.dp)
                    .height(chartHeight)
                    .padding(start = 10.dp, top = 2.dp),
            ) {
                Text("${maxTemp}°", fontSize = 13.sp, color = Color(0xFF333333))
                Spacer(Modifier.height(52.dp))
                Text("${minTemp}°", fontSize = 13.sp, color = Color(0xFF333333))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(chartHeight)
                    .horizontalScroll(rememberScrollState()),
            ) {
                val totalWidth = itemWidth * hourly.size
                Box(Modifier.width(totalWidth).height(chartHeight)) {
                    HourlyChart(
                        hourly = hourly,
                        itemWidth = itemWidth,
                        height = chartHeight,
                        maxTemp = maxTemp,
                        minTemp = minTemp,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (air != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text("空气", fontSize = 10.sp, color = AppColor.TextSecondary, modifier = Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                    Text(air.category, fontSize = 10.sp, color = aqiColor(air.level))
                    Spacer(Modifier.height(3.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                    ) {
                        repeat(10) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .background(aqiColor(air.level).copy(alpha = 0.28f + 0.06f * it)),
                            )
                        }
                    }
                }
            }
        }

        val currentWind = hourly.firstOrNull()?.windScale?.let { scaleLevel(it) } ?: 0
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("风力", fontSize = 10.sp, color = AppColor.TextSecondary, modifier = Modifier.width(30.dp))
            Text("${currentWind}级", fontSize = 10.sp, color = AppColor.TextSecondary, modifier = Modifier.width(26.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFFEDEDED)),
            )
        }
    }
}

/**
 * 官方 `Today24HourView` 的核心视觉：温度曲线 + 面积渐变 + 当前小时气泡 + 逐时天气图标 + 2 小时刻度。
 * 横向宽度 = 24 × 64dp，可左右滑动。
 */
@Composable
private fun HourlyChart(
    hourly: List<HourlyForecast>,
    itemWidth: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    maxTemp: Int,
    minTemp: Int,
) {
    val span = (maxTemp - minTemp).coerceAtLeast(1)
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val colW = itemWidth.toPx()
        val top = 36.dp.toPx()
        val bottom = 88.dp.toPx()
        fun yOf(temp: Int): Float = bottom - (temp - minTemp).toFloat() / span * (bottom - top)
        val points = hourly.mapIndexed { i, item ->
            Offset((i + 0.5f) * colW, yOf(item.temp))
        }

        // 面积渐变
        val fill = Path().apply {
            moveTo(points.first().x, bottom)
            points.forEach { lineTo(it.x, it.y) }
            lineTo(points.last().x, bottom)
            close()
        }
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(
                listOf(Color(0x334FB6F7), Color(0x004FB6F7)),
                startY = top,
                endY = bottom,
            ),
        )

        // 平滑曲线
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val cur = points[i]
                val midX = (prev.x + cur.x) / 2
                quadraticBezierTo(prev.x, prev.y, midX, (prev.y + cur.y) / 2)
            }
            val last = points.last()
            lineTo(last.x, last.y)
        }
        drawPath(line, Color(0xFF4FB6F7), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

        // 当前小时白心蓝点
        drawCircle(Color.White, radius = 4.dp.toPx(), center = points.first())
        drawCircle(Color(0xFF4FB6F7), radius = 2.5.dp.toPx(), center = points.first())
    }

    // 当前小时气泡（官方蓝色圆角框）
    Row(
        modifier = Modifier
            .offset(x = 4.dp, y = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF4FB6F7))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val firstHour = hourly.first().timeLabel.substringBefore(':').toIntOrNull() ?: 0
        Text(
            "${firstHour}点 ${hourly.first().temp}°${hourly.first().text}",
            fontSize = 12.sp,
            color = Color.White,
        )
    }

    // 逐时天气图标 + 每 2 小时时间刻度
    hourly.forEachIndexed { index, item ->
        if (index % 2 == 0) {
            Text(
                text = item.timeLabel,
                fontSize = 11.sp,
                color = Color(0xFF555555),
                modifier = Modifier.offset(x = itemWidth * index + 8.dp, y = 138.dp),
            )
        }
        if (index % 2 == 0) {
            Text(
                text = WeatherIcon.emoji(item.icon),
                fontSize = 20.sp,
                modifier = Modifier.offset(x = itemWidth * index + 18.dp, y = 92.dp),
            )
        }
    }
}

/** 「1-3」→ 3（取上限）。 */
private fun scaleLevel(scale: String): Int =
    scale.split('-', '~').mapNotNull { it.trim().toIntOrNull() }.maxOrNull() ?: 1

// ------------------------------------------------------------------- 15 日

@Composable
private fun DailyCard(daily: List<DailyForecast>) {
    if (daily.isEmpty()) return
    val globalMin = daily.minOf { it.tempMin }
    val globalMax = daily.maxOf { it.tempMax }
    val span = (globalMax - globalMin).coerceAtLeast(1)
    val columnWidth = 58.dp
    val chartHeight = 168.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(vertical = 12.dp),
    ) {
        SectionTitle("15日预报")
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            Box(Modifier.width(columnWidth * daily.size).height(chartHeight)) {
                TemperatureCurve(daily, globalMin, span, chartHeight)
                Row(Modifier.fillMaxSize()) {
                    daily.forEachIndexed { index, day ->
                        Column(
                            modifier = Modifier.width(columnWidth).fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (index == 0) "今天" else day.date.weekLabel().removePrefix("周"),
                                fontSize = 10.sp,
                                color = if (index == 0) AppColor.Accent else AppColor.TextSecondary,
                            )
                            Text(
                                text = "%02d/%02d".format(day.date.month, day.date.day),
                                fontSize = 9.sp,
                                color = AppColor.TextTertiary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(WeatherIconMap.emojiOf(day.iconDay), fontSize = 13.sp)
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 15 日温度双折线（高温蓝 / 低温红）。
 *
 * 与官方 `TemperatureView4Detail` 同思路：按全局最低/最高温归一化，
 * 今天之前的日期用 50% 透明度区分。
 */
@Composable
private fun TemperatureCurve(
    daily: List<DailyForecast>,
    globalMin: Int,
    span: Int,
    height: androidx.compose.ui.unit.Dp,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(Modifier.fillMaxSize()) {
        val colW = size.width / daily.size
        val top = 62f
        val bottom = size.height - 44f
        fun y(temp: Int): Float = bottom - (temp - globalMin).toFloat() / span * (bottom - top)

        val highs = daily.mapIndexed { i, d -> Offset((i + 0.5f) * colW, y(d.tempMax)) }
        val lows = daily.mapIndexed { i, d -> Offset((i + 0.5f) * colW, y(d.tempMin)) }

        fun drawSeries(points: List<Offset>, color: Color) {
            val path = Path()
            points.forEachIndexed { i, p ->
                if (i == 0) path.moveTo(p.x, p.y)
                else {
                    val prev = points[i - 1]
                    val midX = (prev.x + p.x) / 2
                    path.quadraticBezierTo(prev.x, prev.y, midX, (prev.y + p.y) / 2)
                    path.lineTo(p.x, p.y)
                }
            }
            drawPath(path, color, style = Stroke(width = 1.8f))
            points.forEach { drawCircle(color, radius = 2.2f, center = it) }
        }

        drawSeries(highs, Color(0xFF44CBFF))
        drawSeries(lows, Color(0xFFFF5454))

        // 温度数字直接画在折线旁，位置随曲线走（官方同款）
        daily.forEachIndexed { i, d ->
            drawText(
                textMeasurer = measurer,
                text = "${d.tempMax}°",
                topLeft = Offset(highs[i].x - 12f, highs[i].y - 16f),
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = 10.sp,
                    color = Color(0xFF44CBFF),
                ),
            )
            drawText(
                textMeasurer = measurer,
                text = "${d.tempMin}°",
                topLeft = Offset(lows[i].x - 12f, lows[i].y + 4f),
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = 10.sp,
                    color = Color(0xFFFF5454),
                ),
            )
        }
    }
}

/** 天气代码 → emoji（Android 侧封装）。 */
private object WeatherIconMap {
    fun emojiOf(code: String): String = WeatherIcon.emoji(code, false)
}

private fun app.wannianli.lunar.SolarDate.weekLabel(): String =
    arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")[dayOfWeek % 7]

// ------------------------------------------------------------------ 趋势

/**
 * 未来 30 日趋势（官方原版是「未来 40 日」，和风免费套餐最长 30 天）。
 *
 * 统计升温/降温/降水/降雪天数，并给出一句总结；「开启提醒」为本地占位。
 */
@Composable
private fun TrendCard(daily: List<DailyForecast>) {
    var remindOn by remember { mutableStateOf(false) }
    val warmUp = daily.zipWithNext().count { (a, b) -> b.tempMax - a.tempMax >= 3 }
    val coolDown = daily.zipWithNext().count { (a, b) -> a.tempMax - b.tempMax >= 3 }
    val rainy = daily.count { it.textDay.contains("雨") }
    val snowy = daily.count { it.textDay.contains("雪") }
    val summary = buildString {
        append(if (warmUp == 0 && coolDown == 0) "未来 ${daily.size} 天温度平稳" else "未来 ${daily.size} 天有 $warmUp 次升温、$coolDown 次降温")
        append(if (rainy + snowy == 0) "，无降水" else "，${rainy + snowy} 天有降水")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("未来 ${daily.size} 日天气", fontSize = 14.sp, color = AppColor.TextPrimary)
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (remindOn) AppColor.Primary else AppColor.Accent.copy(alpha = 0.12f))
                    .clickable { remindOn = !remindOn }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (remindOn) "已开启提醒" else "开启提醒",
                    fontSize = 11.sp,
                    color = if (remindOn) Color.White else AppColor.Accent,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(summary, fontSize = 12.sp, color = AppColor.TextSecondary)

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(
                "升温" to "$warmUp 天",
                "降温" to "$coolDown 天",
                "降水" to "${rainy + snowy} 天",
            ).forEach { (k, v) ->
                Column {
                    Text(k, fontSize = 10.sp, color = AppColor.TextTertiary)
                    Text(v, fontSize = 13.sp, color = AppColor.TextPrimary)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        // 30 日温度区间条（每天一根，位置对应当日最低/最高温）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFFF7F7F7)),
        ) {
            val gMin = daily.minOf { it.tempMin }
            val gMax = daily.maxOf { it.tempMax }
            val gSpan = (gMax - gMin).coerceAtLeast(1)
            Canvas(Modifier.fillMaxSize()) {
                val slot = size.width / daily.size
                daily.forEachIndexed { i, d ->
                    val yTop = size.height * (1f - (d.tempMax - gMin).toFloat() / gSpan)
                    val yBot = size.height * (1f - (d.tempMin - gMin).toFloat() / gSpan)
                    drawRect(
                        color = Color(0xFF5AA9E6).copy(alpha = 0.35f + 0.45f * (yBot - yTop) / size.height),
                        topLeft = Offset(slot * i + 0.5f, yTop.coerceIn(0f, size.height - 2f)),
                        size = androidx.compose.ui.geometry.Size(
                            (slot - 1.5f).coerceAtLeast(1f),
                            (yBot - yTop).coerceAtLeast(2f),
                        ),
                    )
                }
            }
        }
    }
}

// --------------------------------------------------------------- 生活指数

@Composable
private fun IndicesCard(indices: List<LifeIndex>) {
    if (indices.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(vertical = 12.dp),
    ) {
        SectionTitle("生活指数")
        Spacer(Modifier.height(8.dp))
        indices.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { item ->
                    Column(
                        modifier = Modifier.weight(1f).padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(indexColor(item.type).copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) { Text(indexEmoji(item.type), fontSize = 17.sp) }
                        Spacer(Modifier.height(5.dp))
                        Text(indexShortName(item), fontSize = 11.sp, color = AppColor.TextSecondary, maxLines = 1)
                        Text(
                            text = item.category,
                            fontSize = 11.sp,
                            color = AppColor.TextPrimary,
                            maxLines = 1,
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 和风生活指数的类型号 → 两字简称（避免「空气污染扩散条件」这类长名称破坏宫格对齐）。 */
private fun indexShortName(item: LifeIndex): String = when (item.type) {
    1 -> "运动"; 2 -> "洗车"; 3 -> "穿衣"; 4 -> "钓鱼"
    5 -> "紫外线"; 6 -> "旅游"; 7 -> "过敏"; 8 -> "舒适度"
    9 -> "感冒"; 10 -> "污染扩散"; 11 -> "空调"; 12 -> "太阳镜"
    13 -> "化妆"; 14 -> "晾晒"; 15 -> "交通"; 16 -> "防晒"
    else -> item.shortName
}

/** 生活指数配色（每个类型一个主色，用于圆形底板）。 */
private fun indexColor(type: Int): Color = when (type) {
    1, 4 -> Color(0xFF4CAF50)
    2 -> Color(0xFF42A5F5)
    3 -> Color(0xFFEF6C00)
    5, 16 -> Color(0xFFF9A825)
    6 -> Color(0xFF8E24AA)
    7, 9 -> Color(0xFFE53935)
    8 -> Color(0xFFFF7043)
    10 -> Color(0xFF6D4C41)
    11, 12, 13 -> Color(0xFF00ACC1)
    14, 15 -> Color(0xFF5E35B1)
    else -> AppColor.Primary
}

private fun indexEmoji(type: Int): String = when (type) {
    1 -> "🏃" // 运动
    2 -> "🚗" // 洗车
    3 -> "🧥" // 穿衣
    4 -> "🎣" // 钓鱼
    5 -> "🧴" // 紫外线
    6 -> "🧳" // 旅游
    7 -> "🌿" // 花粉过敏
    8 -> "😊" // 舒适度
    9 -> "🤧" // 感冒
    10 -> "🌬️" // 空气污染扩散
    11 -> "❄️" // 空调
    12 -> "🕶️" // 太阳镜
    13 -> "💄" // 化妆
    14 -> "👕" // 晾晒
    15 -> "🚦" // 交通
    16 -> "🧢" // 防晒
    else -> "📌"
}

// --------------------------------------------------------------- 空气质量

@Composable
private fun AirCard(air: AirQuality) {
    val color = aqiColor(air.level)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(14.dp),
    ) {
        SectionTitle("空气质量")
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("${air.aqi}", fontSize = 18.sp, color = color, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(air.category, fontSize = 15.sp, color = color, fontWeight = FontWeight.Medium)
                Text(
                    text = if (air.primary.isBlank() || air.primary == "NA") "首要污染物：无"
                    else "首要污染物：${air.primary}",
                    fontSize = 11.sp,
                    color = AppColor.TextSecondary,
                )
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text("PM2.5 ${air.pm25}", fontSize = 11.sp, color = AppColor.TextSecondary)
                Text("PM10 ${air.pm10}", fontSize = 11.sp, color = AppColor.TextSecondary)
            }
        }
    }
}

private fun aqiColor(level: Int): Color = when (level) {
    0 -> Color(0xFF4CAF50)
    1 -> Color(0xFFCDBB35)
    2 -> Color(0xFFE68A2E)
    3 -> Color(0xFFD9534F)
    4 -> Color(0xFF9B59B6)
    else -> Color(0xFF7B241C)
}

// ----------------------------------------------------------- 日出日落月相

@Composable
private fun SunMoonCard(day: DailyForecast) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(14.dp),
    ) {
        SectionTitle("日出日落 · 月相")
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            AstroCell("日出", day.sunrise, "🌅", Modifier.weight(1f))
            AstroCell("日落", day.sunset, "🌇", Modifier.weight(1f))
            AstroCell("月升", day.moonrise, "🌙", Modifier.weight(1f))
            AstroCell("月落", day.moonset, "🌘", Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("月相", fontSize = 12.sp, color = AppColor.TextSecondary)
            Spacer(Modifier.width(8.dp))
            Text(day.moonPhase, fontSize = 14.sp, color = AppColor.TextPrimary)
            Spacer(Modifier.weight(1f))
            Text("紫外线 ${day.uvIndex}", fontSize = 11.sp, color = AppColor.TextSecondary)
            Spacer(Modifier.width(12.dp))
            Text("湿度 ${day.humidity}%", fontSize = 11.sp, color = AppColor.TextSecondary)
        }
    }
}

@Composable
private fun AstroCell(label: String, value: String, emoji: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 16.sp)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 11.sp, color = AppColor.TextSecondary)
        Text(value.ifBlank { "--:--" }, fontSize = 13.sp, color = AppColor.TextPrimary)
    }
}

// ------------------------------------------------------------------- 预警

/**
 * 天气预警 / 异常天气入口。
 *
 * 视觉取官方 `item_weather_alarm.xml`：高 26dp、`shape_20_black_r14`
 * （`@color/black_alpha_80` = #33000000，圆角 `common_len_30px`=14dp）、
 * 图标 22dp、文案 13sp 白色单行、尾部 `weather_icon_arrow1`；
 * 滚动条整体 `layout_width=wrap_content`、最大宽度 `common_len_334px`=159dp。
 * 点击进入官方同款「异常天气详情」页。
 */
@Composable
private fun AnomalyPill(anomaly: WeatherAnomaly, onOpenAnomaly: (WeatherAnomaly) -> Unit) {
    Row(
        modifier = Modifier
            .widthIn(max = 159.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x33000000))
            // 官方是普通 OnClickListener，不加 48dp 最小点击区，保持 26dp 高
            .pointerInput(anomaly) {
                detectTapGestures { onOpenAnomaly(anomaly) }
            }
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

// ------------------------------------------------------------------- 公共

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 14.sp,
        color = AppColor.TextPrimary,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 14.dp),
    )
}

@Composable
private fun CitySearchDialog(
    state: WeatherUiState,
    onSearch: (String) -> Unit,
    onPick: (City) -> Unit,
    onDismiss: () -> Unit,
) {
    var keyword by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择城市", fontSize = 16.sp) },
        text = {
            Column {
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
                    state.searching -> Text("搜索中…", fontSize = 12.sp, color = AppColor.TextSecondary)
                    state.searchError != null -> Text(
                        state.searchError!!,
                        fontSize = 12.sp,
                        color = AppColor.JiRed,
                    )
                    state.searchResults.isEmpty() && keyword.isNotBlank() -> Text(
                        "没有找到匹配的城市",
                        fontSize = 12.sp,
                        color = AppColor.TextSecondary,
                    )
                }
                state.searchResults.take(8).forEach { city ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(city) }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(city.name, fontSize = 14.sp, color = AppColor.TextPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = listOf(city.adm1, city.adm2)
                                .filter { it.isNotBlank() && it != city.name }
                                .distinct()
                                .joinToString(" "),
                            fontSize = 11.sp,
                            color = AppColor.TextTertiary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

/** 多城市切换条：点选切换、长按删除。 */
@Composable
private fun CityChips(
    cities: List<City>,
    current: City,
    onSelect: (City) -> Unit,
    onRemove: (City) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cities.forEach { city ->
            val selected = city.id == current.id
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.18f))
                    .clickable { onSelect(city) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = city.name,
                    fontSize = 11.sp,
                    color = if (selected) AppColor.Primary else Color.White,
                )
            }
        }
    }
}

private fun toast(context: android.content.Context, message: String) {
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
}

/** 分享当前天气文本。 */
private fun shareWeather(s: WeatherSnapshot, context: android.content.Context) {
    val text = buildString {
        appendLine("【${s.city.fullName}】${s.now.temp}° ${s.now.text}")
        appendLine("${s.now.windDir}${s.now.windScale}级　湿度${s.now.humidity}%　能见度${s.now.visibility}km")
        s.today?.let { appendLine("今天 ${it.tempMax}°/${it.tempMin}° ${it.textDay}转${it.textNight}") }
        s.tomorrow?.let { appendLine("明天 ${it.tempMax}°/${it.tempMin}° ${it.textDay}转${it.textNight}") }
        append("—— 来自「万年历」")
    }
    context.shareText(text, "天气分享")
}
