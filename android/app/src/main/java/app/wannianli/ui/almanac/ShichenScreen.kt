package app.wannianli.ui.almanac

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wannianli.AppContainer
import app.wannianli.R
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.CalligraphyFont
import app.wannianli.ui.calligraphy
import java.util.Calendar

/**
 * 时辰宜忌（官方 `TimeJiXiongActivity` + `time_jixiong_activity.xml` / `time_yiji_view.xml`）。
 *
 * 顶栏：46dp 红底；左 `btn_back`（`icon_back` 染白，46dp 宽）、中「时辰宜忌」20dp 白字、右 `btn_share`
 * （`icon_share`，46dp 宽）。
 *
 * 列表（ListView：白底、分割线 `#DEDEDE` 1px）每行：
 * - 左栏 **81dp**、垂直居中：`tv_time_nong`（`ETAlmanacTextView` 17dp **bold**，iconfont 字形「戊辰时」，
 *   色 `choose_text2=#333333`；当前时辰为 `i0.A=#D03F3F`）+ `iv_ji_xiong`（`ic_almanac_ji/xiong`）
 * - 1px 竖线 `#DEDEDE`
 * - 右栏（weight 1、左 10dp、右 16dp、上下 12dp）：
 *   - 时段 `tv_time` 16dp `#666666` + 冲煞 `tv_chong` 16dp `#666666`（左间距 6dp）
 *   - 神煞 `tv_zhushen` 12dp `#999999`（上间距 4dp）
 *   - 宜 `tx_yi` 14dp `#464646`（图标 `ic_yi` 20dp + 文字左间距 12dp，上间距 12dp）
 *   - 忌 `tx_ji` 同上（上间距 15dp）
 * - 行高实测 133.1dp（466px）；当前时辰整行底色 `#F9F7F3`
 */
@Composable
fun ShichenScreen(date: SolarDate, onBack: () -> Unit) {
    val detail = remember(date) { AppContainer.almanac.detailOf(date) }
    val today = remember { AppContainer.today() }
    val isToday = date == today
    // 官方 getCurrentOldTimeIndex()：23 点归子时
    val currentIndex = remember(isToday) {
        if (!isToday) {
            -1
        } else {
            val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            when {
                h >= 23 || h < 1 -> 0
                h < 3 -> 1
                h < 5 -> 2
                h < 7 -> 3
                h < 9 -> 4
                h < 11 -> 5
                h < 13 -> 6
                h < 15 -> 7
                h < 17 -> 8
                h < 19 -> 9
                h < 21 -> 10
                h < 23 -> 11
                else -> 0
            }
        }
    }

    Column(Modifier.fillMaxSize().background(ShichenColor.PageBg)) {
        ShichenTopBar(onBack = onBack)
        LazyColumn(Modifier.fillMaxSize().background(Color.White)) {
            itemsIndexed(detail.shichen) { i, row ->
                if (i > 0) {
                    // 官方 ListView dividerHeight = 1px
                    Box(Modifier.fillMaxWidth().height(0.29.dp).background(ShichenColor.Divider))
                }
                ShichenRowView(row = row, selected = i == currentIndex)
            }
        }
    }
}

// ------------------------------------------------------------------ 顶栏

@Composable
private fun ShichenTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ShichenColor.NavBg)
            .statusBarsPadding()
            .height(46.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(46.dp).fillMaxHeight().clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.icon_back),
                contentDescription = "返回",
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = "时辰宜忌",
            color = Color.White,
            fontSize = 20.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f).offset(y = (-0.86).dp).padding(horizontal = 4.dp),
        )
        // 官方 btn_share：nav_btn_text_style（28dp 图标 + 8dp 左右内边距）
        Box(
            modifier = Modifier.width(46.dp).fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            // 官方 btn_share：ETIconButtonTextView type=9 → R.drawable.icon_theme_share，
            // wrap_content + 46dp 高 box → 绘制约 64px
            Image(
                painter = painterResource(R.drawable.icon_theme_share),
                contentDescription = "分享",
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ 单行

@Composable
private fun ShichenRowView(row: app.wannianli.almanac.ShichenRow, selected: Boolean) {
    val bg = if (selected) ShichenColor.SelectedRowBg else Color.White
    val mainColor = if (selected) ShichenColor.Accent else ShichenColor.TimeText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .heightIn(min = 133.14.dp),
    ) {
        // 左栏：81dp，垂直居中（行盒 61px + 图标 5dp 间距 + 74px）
        Column(
            modifier = Modifier.width(81.dp).align(Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Box(Modifier.height(17.43.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = calligraphyTime(row.ganzhi),
                    fontFamily = CalligraphyFont,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = mainColor,
                    maxLines = 1,
                    style = ShichenBoxText,
                )
            }
            Image(
                painter = painterResource(
                    if (row.lucky) R.drawable.ic_almanac_ji else R.drawable.ic_almanac_xiong,
                ),
                contentDescription = if (row.lucky) "吉" else "凶",
                modifier = Modifier.padding(top = 5.dp).size(21.14.dp),
            )
        }
        // 右栏：左 10dp、右 16dp、上下 12dp；左边缘画 1px 竖线（官方列间分隔线）
        Column(
            modifier = Modifier
                .weight(1f)
                .drawBehind {
                    drawRect(
                        color = ShichenColor.Divider,
                        topLeft = androidx.compose.ui.geometry.Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(0.29.dp.toPx(), size.height),
                    )
                }
                .padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        ) {
            // 时段 + 冲煞：16dp，行盒 21.7dp（76px）；冲煞左侧 6dp 内边距
            Row {
                Box(Modifier.height(21.7.dp), contentAlignment = Alignment.CenterStart) {
                    Text(
                        text = row.timeRange,
                        fontSize = 16.sp,
                        color = mainColor,
                        maxLines = 1,
                        lineHeight = 21.7.sp,
                        style = ShichenBoxText,
                        modifier = Modifier.offset(y = (-1.14).dp),
                    )
                }
                Box(
                    modifier = Modifier.height(21.7.dp).padding(start = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = row.chongSha,
                        fontSize = 16.sp,
                        color = mainColor,
                        maxLines = 1,
                        lineHeight = 21.7.sp,
                        style = ShichenBoxText,
                        modifier = Modifier.offset(y = (-1.14).dp),
                    )
                }
            }
            // 神煞：12dp，节点高 20.3dp（71px），上内边距 4dp
            Box(Modifier.height(20.3.dp).fillMaxWidth()) {
                Box(Modifier.padding(top = 4.dp)) {
                    Text(
                        text = row.zhuShen,
                        fontSize = 12.sp,
                        color = ShichenColor.SubText,
                        maxLines = 1,
                        lineHeight = 16.3.sp,
                        style = ShichenBoxText,
                        modifier = Modifier.offset(y = (-1.14).dp),
                    )
                }
            }
            YiJiLine(
                iconRes = R.drawable.ic_yi,
                text = row.yi.joinToString(" ").ifBlank { "暂无" },
                topPadding = 12.dp,
            )
            YiJiLine(
                iconRes = R.drawable.ic_ji,
                text = row.ji.joinToString(" ").ifBlank { "暂无" },
                topPadding = 15.dp,
            )
        }
    }
}

@Composable
private fun YiJiLine(iconRes: Int, text: String, topPadding: androidx.compose.ui.unit.Dp) {
    // 官方 tx_yi/tx_ji：14dp、lineSpacingExtra 1dp；单行时行高 20dp（=图标高度），折行时按 20.9dp 行距撑高
    var lines by remember { mutableIntStateOf(1) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = topPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            fontSize = 14.sp,
            color = ShichenColor.BodyText,
            lineHeight = 20.9.sp,
            style = ShichenBoxText,
            onTextLayout = { lines = it.lineCount },
            modifier = Modifier
                .padding(start = 12.dp)
                .offset(y = if (lines <= 1) (-0.86).dp else 0.dp)
                .height(if (lines <= 1) 20.dp else (20.9 * lines).dp),
        )
    }
}

/** 时辰干支 → iconfont 字形（官方 `q1.f18809f[干] + q1.f18810g[支] + "时"`，时的字形是 \\ue6c6）。 */
private fun calligraphyTime(ganzhi: String): String =
    if (ganzhi.length >= 2) calligraphy(ganzhi.substring(0, 2)) + "\uE6C6" else calligraphy(ganzhi)

// ------------------------------------------------------------------ 官方色板 / 文本样式

private object ShichenColor {
    val NavBg = Color(0xFFD03D3D)
    val PageBg = Color.White
    val Divider = Color(0xFFDEDEDE)
    val SelectedRowBg = Color(0xFFF9F7F3)
    val Accent = Color(0xFFD03F3F)
    val TimeText = Color(0xFF666666)
    val SubText = Color(0xFF999999)
    val BodyText = Color(0xFF464646)
}

/** 官方是 `TextView`（includeFontPadding=true）。 */
private val ShichenText = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = true),
)

/** 固定行盒的文本：不含字体留白，行高由调用方给定。 */
private val ShichenBoxText = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)
