package app.wannianli.ui.festival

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
import app.wannianli.festival.DetailCard
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.theme.AppColor
import app.wannianli.ui.theme.AppDimen

/**
 * 节日 / 节气详情页：渲染官方 `festivalDetail2016` 的卡片结构（简介、来历、习俗…）。
 */
@Composable
fun FestivalDetailScreen(
    name: String,
    date: SolarDate,
    onBack: () -> Unit,
) {
    val detail = remember(name) { AppContainer.festivalDetails.detailOf(name) }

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
            Text(name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(40.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, fontSize = 22.sp, color = AppColor.AccentSoft, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${date.year}年${date.month}月${date.day}日",
                    fontSize = 12.sp,
                    color = AppColor.TextSecondary,
                )
            }

            if (detail == null || detail.isEmpty) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppDimen.CardRadius))
                        .background(AppColor.CardBg)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("暂无该节日的详细介绍", fontSize = 13.sp, color = AppColor.TextSecondary)
                }
            } else {
                detail.cards.forEach { card -> CardBlock(card) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CardBlock(card: DetailCard) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimen.CardRadius))
            .background(AppColor.CardBg)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = 14.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(AppColor.Accent),
            )
            Spacer(Modifier.width(8.dp))
            Text(card.title, fontSize = 15.sp, color = AppColor.TextPrimary, fontWeight = FontWeight.Medium)
        }

        if (card.tags.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            card.tags.forEach { tag ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(
                        text = tag.title,
                        fontSize = 12.sp,
                        color = AppColor.TextSecondary,
                        modifier = Modifier.width(72.dp),
                    )
                    Text(tag.value, fontSize = 12.sp, color = AppColor.TextPrimary)
                }
            }
        }

        card.paragraphs.forEach { paragraph ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = paragraph,
                fontSize = 13.sp,
                color = AppColor.TextPrimary,
                lineHeight = 21.sp,
            )
        }
    }
}
