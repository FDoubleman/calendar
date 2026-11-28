package app.wannianli.ui.schedule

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.data.AuthStore
import app.wannianli.data.Schedule
import app.wannianli.data.ScheduleRepository
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import kotlinx.coroutines.launch

/** 顶部红条（返回 + 标题 + 右侧动作）。 */
@Composable
private fun TopBar(
    title: String,
    onBack: () -> Unit,
    action: (@Composable () -> Unit)? = null,
) {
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
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { action?.invoke() }
    }
}

private fun weekdayLabel(date: String): String = runCatching {
    val parts = date.split("-").map { it.toInt() }
    LunarEngine.WEEK_NAMES[SolarDate(parts[0], parts[1], parts[2]).dayOfWeek % 7]
}.getOrDefault("")

private fun lunarLabel(date: String): String = runCatching {
    val parts = date.split("-").map { it.toInt() }
    LunarEngine.dayOf(SolarDate(parts[0], parts[1], parts[2])).lunarDisplay
}.getOrDefault("")

/**
 * 日程列表：默认展示今天及以后；可按单个日期筛选（从日历「日程查询」进入时）。
 */
@Composable
fun ScheduleListScreen(
    filterDate: String?,
    onBack: () -> Unit,
    onEdit: (String?) -> Unit,
    onLogin: () -> Unit,
) {
    val schedules by ScheduleRepository.schedules.collectAsState()
    val syncing by ScheduleRepository.syncing.collectAsState()
    val account by AuthStore.account.collectAsState()
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Schedule?>(null) }

    val visible = remember(schedules, filterDate) {
        val list = if (filterDate != null) schedules.filter { it.date == filterDate }
        else {
            val today = AppContainer.today()
            val todayText = "%04d-%02d-%02d".format(today.year, today.month, today.day)
            schedules.filter { it.date >= todayText }
        }
        list.sortedWith(compareBy({ it.date }, { it.time }))
    }

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        TopBar(
            title = if (filterDate != null) "$filterDate 日程" else "日程安排",
            onBack = onBack,
            action = {
                Text(
                    text = "＋",
                    color = Color.White,
                    fontSize = 24.sp,
                    modifier = Modifier.clickable { onEdit(null) },
                )
            },
        )

        // 登录 / 同步状态条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (account != null) AppColor.YiBg else AppColor.WarmCardBg)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = account?.let { "已登录 ${it.nickname}（${it.phone}）· 云同步已开启" }
                    ?: "未登录：日程仅保存在本机",
                fontSize = 11.sp,
                color = if (account != null) AppColor.YiGreen else AppColor.TextSecondary,
            )
            Spacer(Modifier.weight(1f))
            if (account == null) {
                Text(
                    "去登录",
                    fontSize = 11.sp,
                    color = AppColor.Accent,
                    modifier = Modifier.clickable(onClick = onLogin),
                )
            } else {
                Text(
                    text = if (syncing) "同步中…" else "立即同步",
                    fontSize = 11.sp,
                    color = AppColor.Accent,
                    modifier = Modifier.clickable(enabled = !syncing) {
                        scope.launch { ScheduleRepository.sync() }
                    },
                )
            }
        }

        if (visible.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(60.dp))
                Text("🗓", fontSize = 40.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (filterDate != null) "这一天还没有安排" else "还没有日程，点右上角 ＋ 新建",
                    fontSize = 13.sp,
                    color = AppColor.TextSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visible, key = { it.uid }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppDimen.CardRadius))
                            .background(AppColor.CardBg)
                            .clickable { onEdit(item.uid) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.width(64.dp)) {
                            Text(
                                text = item.date.substring(5),
                                fontSize = 15.sp,
                                color = AppColor.TextPrimary,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "${weekdayLabel(item.date)} ${lunarLabel(item.date)}",
                                fontSize = 9.sp,
                                color = AppColor.TextTertiary,
                                maxLines = 1,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.title, fontSize = 15.sp, color = AppColor.TextPrimary, maxLines = 1)
                            if (item.note.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(item.note, fontSize = 11.sp, color = AppColor.TextSecondary, maxLines = 1)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = item.time.ifBlank { "全天" },
                                fontSize = 12.sp,
                                color = AppColor.Accent,
                            )
                            if (item.remind) Text("提醒", fontSize = 9.sp, color = AppColor.TextTertiary)
                        }
                        Text(
                            text = "×",
                            fontSize = 16.sp,
                            color = AppColor.TextTertiary,
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .clickable { deleting = item },
                        )
                    }
                }
            }
        }
    }

    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除日程") },
            text = { Text("确定删除「${target.title}」？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { ScheduleRepository.delete(target.uid) }
                    deleting = null
                }) { Text("删除", color = AppColor.JiRed) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }
}

/** 新建 / 编辑日程。 */
@Composable
fun ScheduleEditScreen(
    initial: Schedule?,
    defaultDate: String,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var date by remember { mutableStateOf(initial?.date ?: defaultDate) }
    var time by remember { mutableStateOf(initial?.time.orEmpty()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var remind by remember { mutableStateOf(initial?.remind ?: false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        if (title.isBlank()) { error = "请填写标题"; return }
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(date)) { error = "日期格式应为 2026-12-01"; return }
        if (time.isNotBlank() && !Regex("""\d{2}:\d{2}""").matches(time)) { error = "时间格式应为 09:30"; return }
        val schedule = Schedule(
            uid = initial?.uid ?: ScheduleRepository.newUid(),
            title = title.trim(),
            date = date,
            time = time,
            note = note.trim(),
            remind = remind,
            updatedAt = System.currentTimeMillis(),
        )
        scope.launch {
            ScheduleRepository.save(schedule)
            onSaved()
        }
    }

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        TopBar(title = if (initial == null) "新建日程" else "编辑日程", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(60); error = null },
                label = { Text("标题") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it.take(10) },
                    label = { Text("日期") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                )
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it.take(5) },
                    label = { Text("时间（可空）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppColor.CardBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("同城提醒", fontSize = 13.sp, color = AppColor.TextPrimary)
                Spacer(Modifier.weight(1f))
                Switch(checked = remind, onCheckedChange = { remind = it })
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(500) },
                label = { Text("备注") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { Text(it, color = AppColor.JiRed, fontSize = 12.sp) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(AppColor.Primary)
                    .clickable { save() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("保存", color = Color.White, fontSize = 15.sp) }

            if (initial == null) {
                val preview = runCatching {
                    val p = date.split("-").map { it.toInt() }
                    val info = LunarEngine.dayOf(SolarDate(p[0], p[1], p[2]))
                    "农历 ${info.lunarDisplay}　${info.ganzhi.day}日　宜 ${info.let { AppContainer.almanac.detailOf(it.date).yi.take(3).joinToString(" ") }}"
                }.getOrDefault("")
                if (preview.isNotBlank()) {
                    Text(preview, fontSize = 11.sp, color = AppColor.TextSecondary)
                }
            }
        }
    }
}
