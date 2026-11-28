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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

/**
 * 白话解读（对应官方 `AlmanacModernChineseActivity`）。
 *
 * 把黄历里的专业词（宜忌词、值神、建除）逐个翻译成现代汉语，
 * 词条来自官方 `huanglibaihua` 表（416 条）。
 */
@Composable
fun BaihuaScreen(date: SolarDate, onBack: () -> Unit) {
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    val explain: (String) -> String? = { AppContainer.almanac.explain(it) }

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
            Text("白话解读", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppDimen.CardRadius))
                    .background(AppColor.CardBg)
                    .padding(14.dp),
            ) {
                Text(
                    text = "${date.year}年${date.month}月${date.day}日 · ${detail.day.lunarDisplay}",
                    fontSize = 13.sp,
                    color = AppColor.TextSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "宜忌与神煞的现代汉语解释",
                    fontSize = 15.sp,
                    color = AppColor.TextPrimary,
                    fontWeight = FontWeight.Medium,
                )
            }

            Section("宜", AppColor.YiGreen, detail.yi, explain)
            Section("忌", AppColor.JiRed, detail.ji, explain)

            if (detail.jiShen.isNotEmpty() || detail.xiongShen.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppDimen.CardRadius))
                        .background(AppColor.CardBg)
                        .padding(14.dp),
                ) {
                    Text("神煞", fontSize = 14.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    (detail.jiShen + detail.xiongShen).distinct().forEach { term ->
                        val text = explain(term) ?: return@forEach
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(
                                text = term,
                                fontSize = 12.sp,
                                color = AppColor.TextPrimary,
                                modifier = Modifier.width(56.dp),
                                fontWeight = FontWeight.Medium,
                            )
                            Text(text, fontSize = 12.sp, color = AppColor.TextSecondary, lineHeight = 18.sp)
                        }
                    }
                    if ((detail.jiShen + detail.xiongShen).none { explain(it) != null }) {
                        Text("暂无神煞解释", fontSize = 12.sp, color = AppColor.TextTertiary)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Section(
    title: String,
    color: Color,
    terms: List<String>,
    explain: (String) -> String?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(20.dp).clip(CircleShape)
                    .background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Text(title, fontSize = 10.sp, color = color) }
            Spacer(Modifier.width(8.dp))
            Text("$title · ${terms.size} 项", fontSize = 14.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(8.dp))
        terms.forEach { term ->
            val text = explain(term)
            Row(Modifier.padding(vertical = 4.dp)) {
                Text(
                    text = term,
                    fontSize = 12.sp,
                    color = color,
                    modifier = Modifier.width(64.dp),
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = text ?: "（暂无解释）",
                    fontSize = 12.sp,
                    color = if (text != null) AppColor.TextSecondary else AppColor.TextTertiary,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}
