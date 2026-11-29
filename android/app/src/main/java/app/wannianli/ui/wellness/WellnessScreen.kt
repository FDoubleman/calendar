package app.wannianli.ui.wellness

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.lunar.LunarEngine
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.common.shareText
import app.wannianli.ui.theme.AppColor

/**
 * 时历养生页（原版 `cn.etouch.ecalendar.module.health.ui.ShiliWellnessActivity`）。
 *
 * 版式取自 `activity_shili_wellness.xml` + 真机 dump：
 * - 44dp 主题导航 + 30dp 分享图标/15dp「分享」；
 * - 页面底色 #FAE9D3 + 顶部背景图 `img_slys_pagebg_top`（15:19）；
 * - 当前时间条：50dp、左右 14dp、内边距 12dp、12dp 圆角、1dp #E7CDAB 描边、#FFF2E0 底；
 *   干支 15dp #53140A + 三个 26dp/16dp 时间格（#FFE1BB、5dp 圆角）；
 * - 表盘：左右 15dp、上 24dp，正方形，绘制逻辑见 [WellnessDial]；
 * - 宜忌卡：50dp 后 24dp，12dp 圆角/1dp 描边，18dp 时辰标题，27dp 宜忌徽章，
 *   每侧 2 条 14dp 文案（5dp 圆点 + 7dp 间距），中间 1dp×32dp 竖线；
 * - 建议卡：10dp 后，18dp 标题 + 右侧 11dp 标签（左上/左下 12dp 圆角），
 *   15dp 正文、行距 +4dp；
 * - 「为你推荐」为服务端文章流，离线版无数据时整段隐藏；底部装饰图 75:16 + 免责声明。
 *
 * 时辰短句/建议数据来自 [WellnessSchedule]（未时短句与官方线上卡片一致，其余按官方体质养生资料整理）。
 */
private val CPageBg = Color(0xFFFAE9D3)
private val CCardBg = Color(0xFFFFF2E0)
private val CStroke = Color(0xFFE7CDAB)
private val CInk = Color(0xFF53140A)
private val CInk50 = Color(0x8053140A)
private val CAccent = Color(0xFFA1301F)
private val CTagBg = Color(0x14A1301F)
private val CTimeCell = Color(0xFFFFE1BB)
private val CGreen = Color(0xFF09924D)
private val CRed = Color(0xFFC81F16)
private val CDivider = Color(0x1ABD7D34)

private fun wt(size: Int, color: Color, align: TextAlign = TextAlign.Start) = TextStyle(
    fontSize = size.sp,
    lineHeight = (size * 1.343f).sp,
    color = color,
    textAlign = align,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

@Composable
fun WellnessScreen(
    date: SolarDate = AppContainer.today(),
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val today = remember { AppContainer.today() }
    val now = rememberNow()
    val period = WellnessSchedule.at(now.hour)

    val day = remember(today) { AppContainer.almanac.detailOf(today).day }
    val hourBranch = ((now.hour + 1) / 2) % 12
    val hourGanzhi = LunarEngine.GAN[(day.dayGanIndex * 2 + hourBranch) % 10] +
        LunarEngine.ZHI[hourBranch] + "时"
    val ganzhiText = "${day.ganzhi.year}年 ${day.ganzhi.month}月 ${day.ganzhi.day}日 $hourGanzhi"

    Column(Modifier.fillMaxSize().background(CPageBg)) {
        WellnessTopBar(
            onBack = onBack,
            onShare = {
                context.shareText(
                    "【时历养生】$ganzhiText\n${period.name} ${period.detailRange}\n" +
                        "宜：${period.yi.joinToString("、")}\n忌：${period.ji.joinToString("、")}\n" +
                        period.detail,
                    "时历养生",
                )
            },
        )

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            Box(Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(R.drawable.img_slys_pagebg_top),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().aspectRatio(15f / 19f),
                    contentScale = ContentScale.FillBounds,
                    alignment = Alignment.TopCenter,
                )
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(16.9.dp))
                    ClockBar(ganzhiText, now)
                    Spacer(Modifier.height(24.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 15.dp)) {
                        WellnessDial(
                            size = maxWidth,
                            now = now,
                            periodOrdinal = WellnessSchedule.ordinalOf(now.hour),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                    YiJiCard(period)
                    Spacer(Modifier.height(10.dp))
                    AdviceCard(period)
                    Spacer(Modifier.height(14.dp))
                    BottomDecoration()
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun WellnessTopBar(onBack: () -> Unit, onShare: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColor.Primary)
            .statusBarsPadding()
            .height(44.dp),
    ) {
        Text(
            "时历养生",
            style = wt(20, Color.White, TextAlign.Center),
            modifier = Modifier.align(Alignment.Center),
        )
        Box(
            modifier = Modifier.align(Alignment.CenterStart).size(46.dp).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.icon_back),
                contentDescription = "返回",
                modifier = Modifier.size(30.dp),
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .height(44.dp)
                .clickable(onClick = onShare)
                .padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_almanac_daily_sign_share),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text("分享", style = wt(15, Color.White), maxLines = 1)
        }
    }
}

@Composable
private fun ClockBar(ganzhi: String, now: java.time.LocalDateTime) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CCardBg)
            .border(1.dp, CStroke, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = ganzhi,
            style = wt(15, CInk),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 10.dp),
        )
        TimeCell(now.hour.toString().padStart(2, '0'))
        Text(":", style = wt(15, CInk, TextAlign.Center), modifier = Modifier.width(8.dp))
        TimeCell(now.minute.toString().padStart(2, '0'))
        Text(":", style = wt(15, CInk, TextAlign.Center), modifier = Modifier.width(8.dp))
        TimeCell(now.second.toString().padStart(2, '0'))
    }
}

@Composable
private fun TimeCell(text: String) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(CTimeCell),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = wt(16, CInk, TextAlign.Center))
    }
}

@Composable
private fun YiJiCard(period: WellnessShichen) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CCardBg)
            .border(1.dp, CStroke, RoundedCornerShape(12.dp))
            .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 11.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(21.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "${period.name} ${period.detailRange}",
                style = wt(18, CAccent, TextAlign.Center).copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.img_slys_yi),
                    contentDescription = "宜",
                    modifier = Modifier.size(27.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    period.yi.take(2).forEachIndexed { index, item ->
                        if (index > 0) Spacer(Modifier.height(3.dp))
                        PeriodItem(item, CGreen)
                    }
                }
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.width(1.dp).height(32.dp).background(CDivider))
            Row(
                modifier = Modifier.weight(1f).padding(start = 25.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.img_slys_ji),
                    contentDescription = "忌",
                    modifier = Modifier.size(27.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    period.ji.take(2).forEachIndexed { index, item ->
                        if (index > 0) Spacer(Modifier.height(3.dp))
                        PeriodItem(item, CRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodItem(text: String, dot: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            style = wt(14, CInk),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdviceCard(period: WellnessShichen) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CCardBg)
            .border(1.dp, CStroke, RoundedCornerShape(12.dp))
            .padding(top = 12.dp, bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "时辰养生建议",
                style = wt(18, CAccent).copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(start = 10.dp, top = 2.dp).weight(1f),
            )
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                    .background(CTagBg)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(period.tag, style = wt(11, CAccent), maxLines = 1)
            }
        }
        Text(
            text = period.detail,
            style = TextStyle(
                fontSize = 15.sp,
                lineHeight = 24.sp,
                color = CInk,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
        )
    }
}

@Composable
private fun BottomDecoration() {
    Box(Modifier.fillMaxWidth()) {
        Image(
            painter = painterResource(R.drawable.img_slys_pagebg_down),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(75f / 16f).padding(top = 16.dp),
            contentScale = ContentScale.FillBounds,
        )
        Text(
            text = "根据中医理论和经验养生原则提供参考，但每个人的具体情况可能会有差异，请根据自身情况进行调整和适应。如有健康问题或身体不适，请及时就医。",
            style = wt(10, Color(0xFFB49771), TextAlign.Center),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp),
        )
    }
}
