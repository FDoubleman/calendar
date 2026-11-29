package app.wannianli.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.R
import app.wannianli.data.ScheduleRepository
import app.wannianli.notify.ReminderScheduler
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 提醒中心：「我的」页消息图标的落地页。
 *
 * 列出所有设置了提醒的日程，并显示各自的下次触发时间（无触发时间表示已过期）。
 */
@Composable
fun ReminderCenterScreen(
    onBack: () -> Unit,
    onOpenSchedule: () -> Unit,
) {
    val schedules by ScheduleRepository.schedules.collectAsState()
    val withReminder = schedules.filter { it.remind }.sortedWith(compareBy({ it.date }, { it.time }))
    val formatter = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    var tab by remember { mutableStateOf(0) }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColor.Primary)
                .statusBarsPadding()
                .height(46.dp)
                .padding(start = 3.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.icon_back),
                    contentDescription = "返回",
                    modifier = Modifier
                        .size(30.5.dp)
                        .offset(y = (-0.29).dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "消息中心",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.offset(x = 2.14.dp, y = (-0.86).dp),
            )
            Spacer(Modifier.weight(1f))
            Text(
                "编辑",
                color = Color.White,
                fontSize = 16.sp,
                modifier = Modifier.offset(x = 5.71.dp, y = (-0.86).dp).padding(end = 12.dp),
            )
        }

        Row(Modifier.fillMaxWidth().height(44.dp).background(Color.White)) {
            listOf("我的消息", "评论点赞").forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { tab = index },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        fontSize = 17.sp,
                        color = if (tab == index) AppColor.Primary else Color(0xFF444444),
                        modifier = Modifier.offset(y = (-1.14).dp),
                    )
                    if (tab == index) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .offset(y = (-4).dp)
                                .width(40.dp)
                                .height(2.dp)
                                .background(AppColor.Primary),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEFEFEF)))

        if (tab == 1) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无评论", fontSize = 13.sp, color = AppColor.TextSecondary)
            }
            return@Column
        }

        if (withReminder.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(60.dp))
                Text("🔔", fontSize = 40.sp)
                Spacer(Modifier.height(10.dp))
                Text("还没有设置提醒的日程", fontSize = 13.sp, color = AppColor.TextSecondary)
                Spacer(Modifier.height(14.dp))
                Text(
                    "去日程里加一个",
                    fontSize = 13.sp,
                    color = AppColor.Accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppColor.Accent.copy(alpha = 0.1f))
                        .clickable(onClick = onOpenSchedule)
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(withReminder, key = { it.uid }) { item ->
                    val trigger = ReminderScheduler.triggerAt(item)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppDimen.CardRadius))
                            .background(AppColor.CardBg)
                            .clickable(onClick = onOpenSchedule)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("🔔", fontSize = 15.sp)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, fontSize = 15.sp, color = AppColor.TextPrimary, maxLines = 1)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${item.date} ${item.time.ifBlank { "全天" }}",
                                fontSize = 11.sp,
                                color = AppColor.TextSecondary,
                            )
                        }
                        Text(
                            text = trigger?.let { "将于 ${formatter.format(Date(it))}" } ?: "已过期",
                            fontSize = 10.sp,
                            color = if (trigger != null) AppColor.Accent else AppColor.TextTertiary,
                        )
                    }
                }
            }
        }
    }
}
