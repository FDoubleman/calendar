package app.wannianli.ui.day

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.festival.DayLabelKind
import app.wannianli.lunar.SeasonalPeriods
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.common.shareText
import app.wannianli.ui.common.toShareText
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen

/**
 * 日期详情页（官方称作「日页」）。
 *
 * 内容顺序：日期头 → 农历/干支 → 节日·节气 chips → 时令（数九/三伏）→ 宜忌 →
 * 五行/值神/冲煞/星宿 → 胎神/建除/彭祖/吉神/凶神 → 时辰（点击进详情）→ 操作按钮。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayDetailScreen(
    date: SolarDate,
    onBack: () -> Unit,
    onOpenFestival: (String) -> Unit,
    onOpenShichen: () -> Unit,
    onOpenAlmanac: () -> Unit,
) {
    val context = LocalContext.current
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    val festivals = remember(date) {
        AppContainer.festivals.festivalsOf(detail.day)
    }
    val seasonal = remember(date) { SeasonalPeriods.labelOf(date) }
    var explaining by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(AppColor.PageBg)) {
        // 顶部栏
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
            Text(
                text = "${date.month}月${date.day}日 ${detail.day.weekName}",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { context.shareText(detail.toShareText()) },
                contentAlignment = Alignment.Center,
            ) { Text("↗", color = Color.White, fontSize = 16.sp) }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 日期头
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppDimen.CardRadius))
                    .background(AppColor.CardBg)
                    .padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "${date.year}年${date.month}月${date.day}日",
                    fontSize = 13.sp,
                    color = AppColor.TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = detail.day.lunarDisplay,
                    fontSize = 30.sp,
                    color = AppColor.AccentSoft,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${detail.day.ganzhi.year}年 ${detail.day.ganzhi.month}月 ${detail.day.ganzhi.day}日" +
                        "[属${detail.day.zodiac}]  ${detail.day.weekName} 第${detail.day.weekOfYear}周",
                    fontSize = 12.sp,
                    color = AppColor.TextPrimary,
                )

                if (festivals.isNotEmpty() || detail.day.solarTerm != null || seasonal != null) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        festivals.distinctBy { it.name }.forEach { f ->
                            Pill(
                                text = f.name,
                                color = AppColor.FestivalGreen,
                                bg = AppColor.YiBg,
                                onClick = { onOpenFestival(f.name) },
                            )
                        }
                        detail.day.solarTerm?.let { term ->
                            Pill(term, AppColor.SolarTermRed, AppColor.JiBg) { onOpenFestival(term) }
                        }
                        seasonal?.let { Pill(it, AppColor.AccentSoft, AppColor.WarmCardBg, null) }
                    }
                }
            }

            // 宜 / 忌
            SectionCard {
                Row(verticalAlignment = Alignment.Top) {
                    TagMark("宜", AppColor.YiGreen)
                    Spacer(Modifier.width(10.dp))
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        detail.yi.forEach { term ->
                            Pill(term, AppColor.YiGreen, AppColor.YiBg) { explaining = term }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    TagMark("忌", AppColor.JiRed)
                    Spacer(Modifier.width(10.dp))
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        detail.ji.forEach { term ->
                            Pill(term, AppColor.JiRed, AppColor.JiBg) { explaining = term }
                        }
                    }
                }
            }

            // 四宫格
            SectionCard {
                Row(Modifier.fillMaxWidth()) {
                    Quad("五行", detail.wuxing, Modifier.weight(1f))
                    Quad("值神", detail.zhiShen, Modifier.weight(1f))
                    Quad("冲煞", detail.chongShaShort(), Modifier.weight(1f))
                    Quad("星宿", detail.xingXiu, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                InfoRow("今日胎神", detail.taiShen)
                InfoRow("建除十二神", detail.jianChuDay)
                InfoRow("财神方位", detail.directions.caiShen)
                InfoRow("彭祖百忌", detail.pengZu)
            }

            // 吉神 / 凶神
            SectionCard {
                InfoRow("吉神宜趋", detail.jiShen.joinToString(" "), valueColor = AppColor.YiGreen)
                Spacer(Modifier.height(6.dp))
                InfoRow("凶神宜忌", detail.xiongShen.joinToString(" "), valueColor = AppColor.JiRed)
            }

            // 时辰（点进详情）
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenShichen),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("十二时辰", fontSize = 14.sp, color = AppColor.TextPrimary)
                    Spacer(Modifier.weight(1f))
                    Text("查看详情 ›", fontSize = 12.sp, color = AppColor.TextSecondary)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    detail.shichen.take(6).forEach { row ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(AppColor.PageBg)
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(row.ganzhi, fontSize = 11.sp, color = AppColor.TextPrimary)
                            Text(
                                text = if (row.lucky) "吉" else "凶",
                                fontSize = 9.sp,
                                color = if (row.lucky) AppColor.YiGreen else AppColor.JiRed,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    detail.shichen.drop(6).forEach { row ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(AppColor.PageBg)
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(row.ganzhi, fontSize = 11.sp, color = AppColor.TextPrimary)
                            Text(
                                text = if (row.lucky) "吉" else "凶",
                                fontSize = 9.sp,
                                color = if (row.lucky) AppColor.YiGreen else AppColor.JiRed,
                            )
                        }
                    }
                }
            }

            // 操作
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ActionButton("查看完整黄历", Modifier.weight(1f), onOpenAlmanac)
                ActionButton("分享今日黄历", Modifier.weight(1f)) {
                    context.shareText(detail.toShareText())
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    explaining?.let { term ->
        AlertDialog(
            onDismissRequest = { explaining = null },
            confirmButton = { TextButton(onClick = { explaining = null }) { Text("知道了") } },
            title = { Text(term, fontWeight = FontWeight.Medium) },
            text = { Text(AppContainer.almanac.explain(term) ?: "暂无解释", fontSize = 14.sp) },
        )
    }
}

private fun AlmanacDetail.chongShaShort(): String =
    chongSha.replace(Regex("\\([^)]*\\)"), "")

@Composable
private fun SectionCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .border(1.dp, AppColor.WarmCardBorder, RoundedCornerShape(AppDimen.CardRadius))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        content = content,
    )
}

@Composable
private fun TagMark(text: String, color: Color) {
    Box(
        modifier = Modifier.size(22.dp).clip(CircleShape).border(1.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, fontSize = 11.sp) }
}

@Composable
private fun Pill(text: String, color: Color, bg: Color, onClick: (() -> Unit)?) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .border(0.8.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) { Text(text, fontSize = 12.sp, color = color) }
}

@Composable
private fun Quad(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 11.sp, color = AppColor.TextSecondary)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 12.sp, color = AppColor.TextPrimary, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun InfoRow(key: String, value: String, valueColor: Color = AppColor.TextPrimary) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(key, fontSize = 12.sp, color = AppColor.Accent, modifier = Modifier.width(84.dp))
        Text(value, fontSize = 12.sp, color = valueColor)
    }
}

@Composable
private fun ActionButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(AppColor.Primary)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontSize = 13.sp) }
}
