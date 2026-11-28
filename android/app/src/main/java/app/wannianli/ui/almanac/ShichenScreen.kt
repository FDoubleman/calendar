package app.wannianli.ui.almanac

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen

/** 十二时辰详情：每行的干支、时段、吉凶、宜、忌。 */
@Composable
fun ShichenScreen(date: SolarDate, onBack: () -> Unit) {
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }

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
            Text("十二时辰", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${date.month}/${date.day}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(detail.shichen) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppDimen.CardRadius))
                        .background(AppColor.CardBg)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    // 左侧：干支 + 吉凶 + 时段
                    Column(Modifier.width(78.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = row.ganzhi,
                                fontSize = 15.sp,
                                color = AppColor.TextPrimary,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (row.lucky) AppColor.YiBg else AppColor.JiBg
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = if (row.lucky) "吉" else "凶",
                                    fontSize = 9.sp,
                                    color = if (row.lucky) AppColor.YiGreen else AppColor.JiRed,
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(row.range, fontSize = 10.sp, color = AppColor.TextTertiary)
                    }

                    Spacer(Modifier.width(10.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "宜 " + (row.yi.joinToString(" ").ifBlank { "—" }),
                            fontSize = 12.sp,
                            color = AppColor.YiGreen,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "忌 " + (row.ji.joinToString(" ").ifBlank { "—" }),
                            fontSize = 12.sp,
                            color = AppColor.JiRed,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }
    }
}
