package app.wannianli.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import app.wannianli.data.Schedule
import app.wannianli.data.ScheduleRepository
import app.wannianli.ui.theme.AppColor
import kotlinx.coroutines.launch

/**
 * 官方「＋」新建页（`UGCDataAddActivity`）：顶部 6 个类型 Tab + 对应表单。
 *
 * 本项目后端只有一套日程表，因此：
 * - 记事：标题 + 正文，保存为全天日程（正文进备注）
 * - 日程：标题 + 日期 + 时间 + 提醒 + 备注
 * - 生日 / 纪念日：标题 + 日期，保存为带「生日 / 纪念日」备注的日程
 * - 记账 / 记上班：保留 Tab 与官方结构，暂显示未开放（无对应账本/班次模型）
 */
@Composable
fun AddEntryScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val types = listOf("记事", "日程", "记账", "生日", "纪念日", "记上班")
    var typeIndex by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayText()) }
    var time by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var remind by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val type = types[typeIndex]
    val supported = type in setOf("记事", "日程", "生日", "纪念日")

    fun save() {
        if (!supported) { error = "该类型暂未开放"; return }
        val realTitle = when (type) {
            "生日", "纪念日" -> title.ifBlank { type }
            else -> title
        }
        if (realTitle.isBlank()) { error = "请填写标题"; return }
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(date)) { error = "日期格式应为 2026-12-01"; return }
        if (time.isNotBlank() && !Regex("""\d{2}:\d{2}""").matches(time)) { error = "时间格式应为 09:30"; return }
        val body = when (type) {
            "记事" -> content
            "生日", "纪念日" -> listOf(type, note).filter { it.isNotBlank() }.joinToString(" ")
            else -> note
        }
        val schedule = Schedule(
            uid = ScheduleRepository.newUid(),
            title = realTitle.trim(),
            date = date,
            time = if (type == "记事" || type == "生日" || type == "纪念日") "" else time,
            note = body.trim(),
            remind = remind || type == "生日" || type == "纪念日",
            updatedAt = System.currentTimeMillis(),
        )
        scope.launch {
            ScheduleRepository.save(schedule)
            onSaved()
        }
    }

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColor.Primary)
                .statusBarsPadding()
                .height(46.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "‹",
                color = Color.White,
                fontSize = 28.sp,
                modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 6.dp),
            )
            Spacer(Modifier.weight(1f))
            Text("新建", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(
                "完成",
                color = Color.White,
                fontSize = 15.sp,
                modifier = Modifier.clickable { save() }.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .background(AppColor.CardBg),
        ) {
            types.forEachIndexed { index, label ->
                val selected = index == typeIndex
                Column(
                    modifier = Modifier.weight(1f).clickable { typeIndex = index; error = null },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = label,
                        fontSize = 14.sp,
                        color = if (selected) AppColor.Accent else AppColor.TextPrimary,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .width(22.dp)
                            .height(2.dp)
                            .background(if (selected) AppColor.Accent else Color.Transparent),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!supported) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColor.CardBg)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("📒", fontSize = 36.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("「$type」暂未开放", fontSize = 15.sp, color = AppColor.TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text("当前版本先支持记事、日程、生日与纪念日", fontSize = 12.sp, color = AppColor.TextSecondary)
                }
                return@Column
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(60); error = null },
                label = { Text(if (type == "记事") "请输入记事标题" else "标题") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (type == "记事") {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it.take(1000) },
                    label = { Text("请输入记事内容") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppColor.CardBg)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🎙", fontSize = 18.sp)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("语音输入", fontSize = 13.sp, color = AppColor.TextPrimary)
                        Text("自动转文字", fontSize = 10.sp, color = AppColor.TextSecondary)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("默认分类 ›", fontSize = 12.sp, color = AppColor.TextSecondary)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it.take(10) },
                        label = { Text("日期") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f),
                    )
                    if (type == "日程") {
                        OutlinedTextField(
                            value = time,
                            onValueChange = { time = it.take(5) },
                            label = { Text("时间（可空）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (type == "日程") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppColor.CardBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("提醒", fontSize = 13.sp, color = AppColor.TextPrimary)
                        Spacer(Modifier.weight(1f))
                        Switch(checked = remind, onCheckedChange = { remind = it })
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    label = { Text("备注") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            error?.let { Text(it, color = AppColor.JiRed, fontSize = 12.sp) }

            Text(
                text = previewText(date),
                fontSize = 11.sp,
                color = AppColor.TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

private fun todayText(): String {
    val d = AppContainer.today()
    return "%04d-%02d-%02d".format(d.year, d.month, d.day)
}

private fun previewText(date: String): String = runCatching {
    val p = date.split("-").map { it.toInt() }
    val info = app.wannianli.lunar.LunarEngine.dayOf(app.wannianli.lunar.SolarDate(p[0], p[1], p[2]))
    val detail = AppContainer.almanac.detailOf(info.date)
    "农历 ${info.lunarDisplay}　${info.ganzhi.day}日　宜 ${detail.yi.take(3).joinToString(" ")}"
}.getOrDefault("")
