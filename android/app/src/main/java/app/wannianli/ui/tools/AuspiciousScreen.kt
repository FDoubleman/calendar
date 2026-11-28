package app.wannianli.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen

/**
 * 择吉（吉日查询）：选定事项后，在未来 N 天内筛出「宜」包含该事项的日子。
 *
 * 官方对应 `QueryYiJiActivity`；这里用同一套离线宜忌数据，纯本地计算。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuspiciousScreen(
    onBack: () -> Unit,
    onOpenDay: (app.wannianli.lunar.SolarDate) -> Unit,
) {
    val today = remember { AppContainer.today() }
    val matters = listOf(
        "嫁娶", "开市", "搬家", "出行", "动土", "安床", "祭祀", "祈福",
        "入宅", "交易", "理发", "安葬", "起基", "修造", "纳财", "求医",
    )
    var selected by remember { mutableStateOf("嫁娶") }
    var rangeDays by remember { mutableStateOf(60) }

    val results = remember(selected, rangeDays) {
        (0 until rangeDays).mapNotNull { offset ->
            val date = today.plusDays(offset)
            val detail = AppContainer.almanac.detailOf(date)
            if (detail.yi.contains(selected)) Triple(date, detail.yi, detail.ji) else null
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
            Text("吉日查询", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(40.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .clip(RoundedCornerShape(AppDimen.CardRadius))
                .background(AppColor.CardBg)
                .padding(14.dp),
        ) {
            Text("选择事项", fontSize = 13.sp, color = AppColor.TextSecondary)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                matters.forEach { matter ->
                    val on = matter == selected
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (on) AppColor.Primary else AppColor.PageBg)
                            .border(
                                0.8.dp,
                                if (on) AppColor.Primary else AppColor.Divider,
                                RoundedCornerShape(6.dp),
                            )
                            .clickable { selected = matter }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = matter,
                            fontSize = 12.sp,
                            color = if (on) Color.White else AppColor.TextPrimary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("范围", fontSize = 12.sp, color = AppColor.TextSecondary)
                Spacer(Modifier.width(10.dp))
                listOf(30, 60, 120).forEach { days ->
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (rangeDays == days) AppColor.Accent.copy(alpha = 0.12f) else AppColor.PageBg)
                            .clickable { rangeDays = days }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "未来 $days 天",
                            fontSize = 11.sp,
                            color = if (rangeDays == days) AppColor.Accent else AppColor.TextSecondary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "「$selected」的吉日共 ${results.size} 天（未来 $rangeDays 天）",
                fontSize = 12.sp,
                color = AppColor.YiGreen,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(results) { (date, yi, ji) ->
                val info = remember(date) { AppContainer.almanac.detailOf(date).day }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppColor.CardBg)
                        .clickable { onOpenDay(date) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.width(74.dp)) {
                        Text(
                            text = "${date.month}/${date.day}",
                            fontSize = 15.sp,
                            color = AppColor.TextPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "${info.weekName} ${info.lunarDayName}",
                            fontSize = 10.sp,
                            color = AppColor.TextTertiary,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "宜 " + yi.take(5).joinToString(" "),
                            fontSize = 11.sp,
                            color = AppColor.YiGreen,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "忌 " + ji.take(5).joinToString(" "),
                            fontSize = 11.sp,
                            color = AppColor.JiRed,
                            maxLines = 1,
                        )
                    }
                    Text("›", fontSize = 14.sp, color = AppColor.TextTertiary)
                }
            }
        }
    }
}
