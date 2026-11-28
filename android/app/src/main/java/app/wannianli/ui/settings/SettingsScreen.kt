package app.wannianli.ui.settings

import android.Manifest
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.BuildConfig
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
 * 设置页（版式对照官方 `activity_setting.xml`：分组 + 行式条目 + 右侧箭头）。
 *
 * 官方条目包括「系统设置 / 账号与数据 / 主题皮肤 / 时间管理 / 支付 / 收藏 / 意见反馈 /
 * 个人主页 / 第三方授权 / 关于我们 / 退出登录」；本项目只保留能真正工作的一部分：
 * 外观、提醒、账号与数据、关于。
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
) {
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

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColor.Primary)
                .statusBarsPadding()
                .height(AppDimen.TitleBarHeight)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Text("‹", color = Color.White, fontSize = 20.sp) }
            Spacer(Modifier.weight(1f))
            Text("设置", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(40.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 外观
            Group {
                RowItem(
                    icon = "🎨",
                    title = "主题",
                    value = theme.label,
                    onClick = { showThemePicker = true },
                )
            }

            // 提醒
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

            // 账号与数据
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

            // 关于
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
