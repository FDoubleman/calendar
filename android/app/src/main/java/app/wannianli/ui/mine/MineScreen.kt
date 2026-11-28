package app.wannianli.ui.mine

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import app.wannianli.BuildConfig
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen

/**
 * 「我的」页（未登录态）。
 *
 * 结构对照官方 `layout_mine_header_view.xml`（见 docs/05 §3）：
 * 顶部工具行 → 用户行 → VIP 卡 → 数据卡 → Banner → 常用工具宫格。
 * 官方数据来自 `/user/stats` 与广告位下发，这里用本地占位数据，避免引入后端。
 */
@Composable
fun MineScreen(
    onOpenSchedule: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenDateCalc: () -> Unit,
    onOpenAuspicious: () -> Unit,
    onOpenCompass: () -> Unit,
    onOpenFestivalList: () -> Unit,
) {
    val context = LocalContext.current
    val comingSoon = { name: String -> Toast.makeText(context, "$name · 即将开放", Toast.LENGTH_SHORT).show() }
    val account by app.wannianli.data.AuthStore.account.collectAsState()
    val schedules by app.wannianli.data.ScheduleRepository.schedules.collectAsState()
    val reminderCount = schedules.count { it.remind }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(AppColor.Primary, AppColor.PrimaryDark)),
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 18.dp),
        ) {
            // 顶部工具行
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconCircle("🔍") { onOpenSearch() }
                Spacer(Modifier.weight(1f))
                IconCircle("💬", badge = reminderCount.toString()) { onOpenReminders() }
                Spacer(Modifier.width(14.dp))
                IconCircle("⚙") { onOpenSettings() }
            }

            Spacer(Modifier.height(16.dp))

            // 用户行
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) { Text("👤", fontSize = 26.sp) }

                Spacer(Modifier.width(14.dp))

                Column(Modifier.weight(1f)) {
                    Text(
                        text = account?.nickname ?: "立即登录",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable {
                            if (account == null) onOpenLogin() else comingSoon("账号资料")
                        },
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = account?.let { "${it.phone} · 云同步已开启" } ?: "每天记得来打卡哦",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 11.sp,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable { comingSoon("主页｜关注") }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("主页｜关注", color = Color.White, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(18.dp))

            // VIP 卡
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppDimen.CardRadius))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFFF6E2C0), Color(0xFFEFD1A6)),
                        ),
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("👑", fontSize = 15.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "尊享各类免费服务",
                        color = Color(0xFF5A3A18),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.75f))
                            .clickable { comingSoon("会员服务") }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("立即查看", color = Color(0xFF8A5A22), fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    // 用单字图标，避免冷门 emoji 在部分设备上渲染成豆腐块
                    listOf("问" to "提问咨询", "视" to "国学视频", "服" to "专属客服", "复" to "数据恢复")
                        .forEach { (icon, label) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { comingSoon(label) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF5A3A18).copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(icon, fontSize = 12.sp, color = Color(0xFF5A3A18))
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(label, fontSize = 11.sp, color = Color(0xFF6B4A22))
                            }
                        }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(10.dp))

            // 数据卡
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppDimen.CardRadius))
                    .background(AppColor.CardBg)
                    .padding(vertical = 16.dp),
            ) {
                listOf(
                    "我的日程" to schedules.count { it.date >= todayText() }.toString(),
                    "好运值" to "0", "我的福币" to "0", "我的提问" to "0",
                ).forEach { (label, value) ->
                        Column(
                            modifier = Modifier.weight(1f).clickable {
                                if (label == "我的日程") onOpenSchedule() else comingSoon(label)
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = value,
                                fontSize = 24.sp,
                                color = AppColor.TextPrimary,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(label, fontSize = 13.sp, color = AppColor.TextTertiary)
                        }
                    }
            }

            // Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .clip(RoundedCornerShape(AppDimen.CardRadius))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF3B2A20), Color(0xFF7A5233)),
                        ),
                    )
                    .clickable { comingSoon("敲木鱼") },
            ) {
                Column(
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 20.dp),
                ) {
                    Text("敲木鱼", color = Color(0xFFF3E3C8), fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text("清杂念 静心神", color = Color(0xFFD9C3A3), fontSize = 12.sp)
                }
                Text(
                    text = "🪵",
                    fontSize = 40.sp,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 24.dp),
                )
            }

            // 常用工具
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppDimen.CardRadius))
                    .background(AppColor.CardBg)
                    .padding(vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("常用工具", fontSize = 15.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Text("更多 ›", fontSize = 11.sp, color = AppColor.TextTertiary)
                }
                Spacer(Modifier.height(12.dp))

                val tools = listOf(
                    Tool("📅", "节日节气", Color(0xFFEDE0FF)) { onOpenFestivalList() },
                    Tool("🧮", "日期计算", Color(0xFFE0F3E4)) { onOpenDateCalc() },
                    Tool("🧭", "吉日查询", Color(0xFFEDE3FF)) { onOpenAuspicious() },
                    Tool("🗓", "日程安排", Color(0xFFFFE0EA)) { onOpenSchedule() },
                    Tool("🏛", "历史年代", Color(0xFFFFE5E0)) { comingSoon("历史年代") },
                    Tool("🫙", "许愿花园", Color(0xFFE3F0FF)) { comingSoon("许愿花园") },
                    Tool("📲", "桌面插件", Color(0xFFE6F4FF)) { comingSoon("桌面插件") },
                    Tool("🧹", "意见反馈", Color(0xFFEFE6FF)) { comingSoon("意见反馈") },
                )
                tools.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        row.forEach { tool ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = tool.onClick)
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(tool.bg, tool.bg.copy(alpha = 0.75f)),
                                            ),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) { Text(tool.icon, fontSize = 20.sp) }
                                Spacer(Modifier.height(6.dp))
                                Text(tool.label, fontSize = 11.sp, color = AppColor.TextPrimary)
                            }
                        }
                    }
                }
            }

            // 关于
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppDimen.CardRadius))
                    .background(AppColor.CardBg)
                    .padding(vertical = 14.dp),
            ) {
                listOf(
                    if (account == null) "登录 / 注册" to { onOpenLogin() }
                    else "退出登录" to {
                        app.wannianli.data.AuthStore.logout()
                    },
                    "设置" to { onOpenSettings() },
                    "罗盘" to { onOpenCompass() },
                    "关于万年历" to { comingSoon("关于") },
                ).forEach { (label, action) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = action)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, fontSize = 13.sp, color = AppColor.TextPrimary)
                        Spacer(Modifier.weight(1f))
                        Text("›", fontSize = 14.sp, color = AppColor.TextTertiary)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "版本 v${BuildConfig.VERSION_NAME} · 离线农历/黄历 + 和风天气",
                        fontSize = 11.sp,
                        color = AppColor.TextTertiary,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

private data class Tool(
    val icon: String,
    val label: String,
    val bg: Color,
    val onClick: () -> Unit,
)

@Composable
private fun IconCircle(icon: String, badge: String? = null, onClick: () -> Unit) {
    Box(contentAlignment = Alignment.TopEnd) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) { Text(icon, color = Color.White, fontSize = 21.sp) }

        if (badge != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppColor.JiRed)
                    .padding(horizontal = 4.dp, vertical = 0.5.dp),
            ) {
                Text(badge, color = Color.White, fontSize = 8.sp)
            }
        }
    }
}


/** 今天（yyyy-MM-dd）。 */
private fun todayText(): String {
    val d = app.wannianli.AppContainer.today()
    return "%04d-%02d-%02d".format(d.year, d.month, d.day)
}
