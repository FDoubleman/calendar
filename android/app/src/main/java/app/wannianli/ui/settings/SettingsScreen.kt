package app.wannianli.ui.settings

import android.Manifest
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.BuildConfig
import app.wannianli.R
import app.wannianli.data.AuthStore
import app.wannianli.data.ScheduleRepository
import app.wannianli.data.SettingsStore
import app.wannianli.data.ThemeMode
import app.wannianli.notify.ReminderScheduler
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 设置页：按官方 `activity_setting.xml` 的分组列表重做。
 *
 * 分组：系统设置/账号与数据、时间观念/我的订单/支付设置、常见问题/收藏/
 * 个人信息收集清单/第三方信息共享清单/关于我们。行高 50dp、文字 17sp #222、
 * 右侧 arrow_gray；分隔线 1px #EFEFEF、左右 8.6dp。
 *
 * 「系统设置」进入本项目原有的外观/提醒/同步/清除等真实设置。
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    var systemOpen by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val account by AuthStore.account.collectAsState()

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color(0xFFF5F5F5))) {
        SettingsToolbar(
            title = if (systemOpen) "系统设置" else "设置",
            onBack = { if (systemOpen) systemOpen = false else onBack() },
        )
        if (systemOpen) {
            SystemSettingsContentV2()
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(0.dp))
                SettingsCard {
                    SettingRow("系统设置") { systemOpen = true }
                    RowDivider()
                    SettingRow("账号与数据") {
                        info = account?.let { "已登录：${it.nickname}（${it.phone}）" } ?: "未登录"
                        if (account == null) onOpenLogin()
                    }
                }
                Spacer(Modifier.height(7.4.dp))
                SettingsCard {
                    SettingRow("时间观念") { info = "时间观念：按节气与时辰安排作息，当前版本提供黄历时辰宜忌。" }
                    RowDivider()
                    SettingRow("我的订单") { info = "当前账号暂无订单（本应用不含付费项目）。" }
                    RowDivider()
                    SettingRow("支付设置") { info = "本应用不含支付功能，无需设置。" }
                }
                Spacer(Modifier.height(6.8.dp))
                SettingsCard {
                    SettingRow("常见问题") { info = FAQ_TEXT }
                    RowDivider()
                    SettingRow("收藏", startPad = 13.3.dp) { info = "暂无收藏。" }
                    RowDivider()
                    SettingRow("个人信息收集清单") { info = PRIVACY_TEXT }
                    RowDivider()
                    SettingRow("第三方信息共享清单") { info = THIRD_PARTY_TEXT }
                    RowDivider()
                    SettingRow("关于我们") {
                        info = "中华万年历复刻版 v${BuildConfig.VERSION_NAME}\n" +
                            "基于官方 v10.1.0 反编译资源与布局逐像素复刻，仅用于学习研究。"
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
                .background(Color.Black),
        )
    }

    if (info != null) {
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text("提示") },
            text = { Text(info!!, fontSize = 14.sp, lineHeight = 21.sp) },
            confirmButton = {
                TextButton(onClick = { info = null }) { Text("知道了") }
            },
        )
    }
}

private const val FAQ_TEXT = "1. 如何添加日程？在日历页点日期后选择「日程查询」。\n" +
    "2. 提醒不响？请在系统设置中允许通知权限。\n" +
    "3. 天气数据来源？和风天气 QWeather。\n" +
    "4. 黄历数据范围？1900–2101 年。"

private const val PRIVACY_TEXT = "本应用仅在本地保存日程、账号与设置数据；" +
    "天气查询会向和风天气发送城市坐标，不包含个人身份信息。"

private const val THIRD_PARTY_TEXT = "天气：和风天气 QWeather（城市、经纬度）。\n" +
    "系统组件：AndroidX、Jetpack Compose、Kotlin。"

@Composable
private fun SettingsToolbar(title: String = "设置", onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(46.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Text("‹", color = Color.White, fontSize = 20.sp) }
        Spacer(Modifier.weight(1f))
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.size(40.dp))
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White),
        content = { content() },
    )
}

@Composable
private fun SettingRow(
    title: String,
    startPad: androidx.compose.ui.unit.Dp? = null,
    yOffset: androidx.compose.ui.unit.Dp = 0.dp,
    trailingText: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .offset(y = yOffset)
            .clickable(onClick = onClick)
            .padding(start = startPad ?: 15.dp, end = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            fontSize = 17.sp,
            letterSpacing = 0.28.sp,
            color = Color(0xFF222222),
            textAlign = TextAlign.Start,
            style = TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
            modifier = Modifier.offset(y = (-0.86).dp),
        )
        Spacer(Modifier.weight(1f))
        if (trailingText != null) {
            Text(
                trailingText,
                fontSize = 13.sp,
                letterSpacing = 1.2.sp,
                color = Color(0xFF999999),
                modifier = Modifier.offset(y = (-1.14).dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Image(
            painter = painterResource(R.drawable.arrow_gray),
            contentDescription = null,
            modifier = Modifier
                .size(13.dp)
                .offset(y = (-0.3).dp),
        )
    }
}

@Composable
private fun RowDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.6.dp)
            .height(0.29.dp)
            .background(Color(0xFFEFEFEF)),
    )
}

/** 原设置页内容（外观/提醒/同步/清除），作为「系统设置」子页保留。 */
@Composable
private fun SystemSettingsContent(onOpenLogin: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val theme by SettingsStore.theme.collectAsState()
    val remind by SettingsStore.remindEnabled.collectAsState()
    val account by AuthStore.account.collectAsState()
    val schedules by ScheduleRepository.schedules.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        Toast.makeText(context, if (granted) "已开启通知权限" else "未授权通知，提醒无法弹出", Toast.LENGTH_SHORT).show()
    }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Group {
            RowItem(
                icon = "🎨",
                title = "主题",
                value = theme.label,
                onClick = { showThemePicker = true },
            )
        }
        Group {
            RowItem(
                icon = "🔔",
                title = "日程提醒",
                value = if (remind) "已开启" else "已关闭",
                trailing = {
                    Switch(
                        checked = remind,
                        onCheckedChange = { on ->
                            SettingsStore.setRemindEnabled(on)
                            if (on) {
                                ensureNotificationPermission()
                                ReminderScheduler.rescheduleAll(context)
                            } else {
                                schedules.forEach { ReminderScheduler.cancel(context, it) }
                            }
                        },
                    )
                },
                onClick = {
                    SettingsStore.setRemindEnabled(!remind)
                    if (!remind) {
                        ensureNotificationPermission()
                        ReminderScheduler.rescheduleAll(context)
                    } else {
                        schedules.forEach { ReminderScheduler.cancel(context, it) }
                    }
                },
            )
            Divider()
            RowItem(
                icon = "📤",
                title = "发送测试提醒",
                value = "10 秒后",
                onClick = {
                    ensureNotificationPermission()
                    val cal = Calendar.getInstance().apply { add(Calendar.SECOND, 10) }
                    val demo = app.wannianli.data.Schedule(
                        uid = "demo-reminder",
                        title = "测试提醒",
                        date = "%04d-%02d-%02d".format(
                            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH),
                        ),
                        time = "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)),
                        note = "若看到这条通知，说明提醒链路正常",
                        remind = true,
                    )
                    ReminderScheduler.schedule(context, demo)
                    Toast.makeText(context, "10 秒后你会收到一条测试提醒", Toast.LENGTH_LONG).show()
                },
            )
        }
        Group {
            RowItem(
                icon = "👤",
                title = "账号",
                value = account?.let { "${it.nickname}（${it.phone}）" } ?: "未登录",
                onClick = if (account == null) onOpenLogin else ({}),
            )
            Divider()
            RowItem(
                icon = "🔄",
                title = "立即同步",
                value = if (account == null) "需登录" else "本地 ${schedules.size} 条",
                onClick = {
                    scope.launch {
                        val ok = ScheduleRepository.sync()
                        Toast.makeText(
                            context,
                            if (ok) "同步完成" else "同步失败：${ScheduleRepository.lastSyncError.value ?: "请先登录"}",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
            Divider()
            RowItem(
                icon = "🗑",
                title = "清除本地日程",
                value = "云端不受影响",
                valueColor = AppColor.JiRed,
                onClick = { confirmClear = true },
            )
            if (account != null) {
                Divider()
                RowItem(
                    icon = "🚪",
                    title = "退出登录",
                    value = "",
                    onClick = { AuthStore.logout() },
                )
            }
        }
        Group {
            RowItem(icon = "📖", title = "版本", value = "v${BuildConfig.VERSION_NAME}", onClick = {})
            Divider()
            RowItem(icon = "🌐", title = "服务端", value = BuildConfig.WNL_API_BASE, onClick = {})
            Divider()
            RowItem(icon = "☁️", title = "天气数据", value = "和风天气 QWeather", onClick = {})
            Divider()
            RowItem(icon = "📅", title = "农历范围", value = "1900–2101", onClick = {})
        }
        Text(
            text = "日历与黄历数据来自对官方「中华万年历」v10.1.0 的逆向分析，仅用于学习研究。",
            fontSize = 10.sp,
            color = AppColor.TextTertiary,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(12.dp))
    }

    if (showThemePicker) {
        AlertDialog(
            onDismissRequest = { showThemePicker = false },
            title = { Text("主题") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    SettingsStore.setTheme(mode)
                                    showThemePicker = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(mode.label, fontSize = 14.sp, color = AppColor.TextPrimary)
                            Spacer(Modifier.weight(1f))
                            if (mode == theme) Text("✓", fontSize = 14.sp, color = AppColor.Accent)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showThemePicker = false }) { Text("关闭") } },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除本地日程") },
            text = { Text("将删除本机所有日程（含未同步的）。确定继续？") },
            confirmButton = {
                TextButton(onClick = {
                    runCatching { context.deleteDatabase("wnl_schedule.db") }
                    ScheduleRepository.reload()
                    confirmClear = false
                    Toast.makeText(context, "已清除本地日程", Toast.LENGTH_SHORT).show()
                }) { Text("清除", color = AppColor.JiRed) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun SystemSettingsContentV2() {
    val context = LocalContext.current
    val theme by SettingsStore.theme.collectAsState()
    var info by remember { mutableStateOf<String?>(null) }
    var themeOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F5))
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsCard {
            SettingRow("皮肤设置") { themeOpen = true }
            RowDivider()
            SettingRow("更换应用图标") { info = "应用图标由系统桌面管理，请在桌面快捷方式中更换。" }
            RowDivider()
            SettingRow("桌面插件设置") { info = "长按桌面空白处 → 小组件 → 中华万年历，可添加日历/黄历插件。" }
            RowDivider()
            SettingRow("通知栏设置") { info = "通知权限请在系统设置 → 应用 → 中华万年历 → 通知中管理。" }
            RowDivider()
            SettingRow("日历设置") { info = "日历以周一为一周起始，农历范围 1900–2101。" }
            RowDivider()
            SettingRow("提醒设置") { info = "日程提醒默认提前 10 分钟；可在日程详情中修改。" }
        }
        Spacer(Modifier.height(7.1.dp))
        SettingsCard {
            SettingRow("天气设置") { info = "天气数据来自和风天气，默认跟随定位城市。" }
        }
        RowDivider()
        Column(Modifier.fillMaxWidth().background(Color.White)) {
            Spacer(Modifier.height(4.dp))
            SettingRow(
                "检查更新",
                yOffset = (-4).dp,
                trailingText = "当前版本${BuildConfig.VERSION_NAME}",
            ) { info = "当前已是最新版本 v${BuildConfig.VERSION_NAME}。" }
            SettingRow("清除缓存", yOffset = 3.14.dp) {
                val ok = runCatching { context.cacheDir.deleteRecursively() }.getOrDefault(false)
                Toast.makeText(context, if (ok) "缓存已清除" else "清除失败", Toast.LENGTH_SHORT).show()
            }
            Spacer(Modifier.height(4.dp))
            SettingRow("隐私设置", yOffset = (-0.57).dp) { info = PRIVACY_TEXT }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (themeOpen) {
        AlertDialog(
            onDismissRequest = { themeOpen = false },
            title = { Text("皮肤设置") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    SettingsStore.setTheme(mode)
                                    themeOpen = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(mode.label, fontSize = 14.sp, color = AppColor.TextPrimary)
                            Spacer(Modifier.weight(1f))
                            if (mode == theme) Text("✓", fontSize = 14.sp, color = AppColor.Accent)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { themeOpen = false }) { Text("关闭") } },
        )
    }

    if (info != null) {
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text("提示") },
            text = { Text(info!!, fontSize = 14.sp, lineHeight = 21.sp) },
            confirmButton = { TextButton(onClick = { info = null }) { Text("知道了") } },
        )
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg),
        content = { content() },
    )
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().padding(start = 46.dp).height(0.6.dp).background(AppColor.Divider))
}

@Composable
private fun RowItem(
    icon: String,
    title: String,
    value: String,
    valueColor: Color = AppColor.TextTertiary,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Text(title, fontSize = 14.sp, color = AppColor.TextPrimary)
        Spacer(Modifier.weight(1f))
        if (value.isNotBlank()) {
            Text(value, fontSize = 11.sp, color = valueColor, maxLines = 1)
            Spacer(Modifier.width(4.dp))
        }
        if (trailing != null) trailing() else Text("›", fontSize = 14.sp, color = AppColor.TextTertiary)
    }
}
