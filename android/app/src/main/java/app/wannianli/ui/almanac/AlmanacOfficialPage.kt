package app.wannianli.ui.almanac

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import app.wannianli.R
import app.wannianli.almanac.AlmanacDetail
import app.wannianli.lunar.SolarDate
import app.wannianli.ui.CalligraphyFont
import app.wannianli.ui.calligraphy

/**
 * 黄历 Tab 第 1 页：逐项对齐官方 view_almanac.xml 与 layout_huangli_item.xml。
 *
 * 参数来源全部为反编译产物（不使用截图量取）：
 * - 布局 / 尺寸 / 文案：apktool_out/res/layout 下的 view_almanac、layout_huangli_item、
 *   layout_huangli_wuxing_item、layout_huangli_luopan_item、layout_view_almanac_yiji、
 *   fragment_almanac_main、fragment_huang_li、include_almanac_share_action
 * - 背景 / 图标：apktool_out/res/drawable-xxhdpi 下的原版 PNG（已拷入 app 模块 res）
 * - 颜色 / 字号：res/values/colors.xml，以及 AlmanacView.java 里的 setTextSize/setTextColor 覆盖
 * - 文本拼接：AlmanacView.java 的 setAlmanacData / setTraditionalAlmanacData /
 *   setTimeJiXiong / setChipGroupText
 */

// ---------------------------------------------------------------- 官方色板
private val C333 = Color(0xFF333333)
private val C666 = Color(0xFF666666)
private val CRed = Color(0xFFD03D3D)
private val C985F1C = Color(0xFF985F1C)
private val CC28237 = Color(0xFFC28237)
private val CC28237_50 = Color(0x7FC28237)
private val CC28237_70 = Color(0x4DC28237)
private val CA34E1D = Color(0xFFA34E1D)
private val CE0433A = Color(0xFFE0433A)
private val C389929 = Color(0xFF389929)
private val C444444 = Color(0xFF444444)
private val CFCD7A7_80 = Color(0x33FCD7A7)
private val C2B2B2B = Color(0xFF2B2B2B)
private val White = Color.White
private val PageBg = Color(0xFFF4F5F7)

/** 1 物理像素（官方大量 layout_height="1px"）：1px / 3.5density 约 0.29dp。 */
private val Hairline = 0.29.dp

@Composable
fun OfficialAlmanacPage(
    detail: AlmanacDetail,
    isToday: Boolean,
    nowHourIndex: Int,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onPickDate: () -> Unit,
    onToday: () -> Unit,
    onOpenCompass: () -> Unit,
    onOpenShichen: () -> Unit,
    onOpenBaihua: () -> Unit,
    onOpenSchedule: (String) -> Unit,
    onAsk: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                .background(White),
        ) {
            DateTitleRow(
                date = detail.day.date,
                isToday = isToday,
                onPick = onPickDate,
                onToday = onToday,
            )
            LunarHeader(detail = detail, onPrev = onPrevDay, onNext = onNextDay, onHeaderClick = onOpenBaihua)
            Text(
                text = yearLine(detail),
                color = C666,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 2.dp, top = 2.dp),
            )

            Spacer(Modifier.height(10.dp))
            NinePatchBox(
                id = R.drawable.huangli_img_kuang,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
            ) {
                YiJiCard(
                    detail = detail,
                    onTermClick = { onOpenBaihua() },
                    onSchedule = {
                        val d = detail.day.date
                        onOpenSchedule("%04d-%02d-%02d".format(d.year, d.month, d.day))
                    },
                    onAsk = onAsk,
                )
            }

            Spacer(Modifier.height(10.dp))
            AudioBar(onClick = { AudioSpeaker.speak(context, detail) })

            NinePatchBox(
                id = R.drawable.huangli_img_kuang,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
            ) {
                if (expanded) {
                    HuangLiItemCard(
                        detail = detail,
                        isToday = isToday,
                        nowHourIndex = nowHourIndex,
                        onOpenBaihua = onOpenBaihua,
                        onOpenCompass = onOpenCompass,
                        onOpenShichen = onOpenShichen,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 10.dp)
                    .height(39.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CFCD7A7_80)
                    .clickable { expanded = !expanded },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (expanded) "收起更多" else "点击查看更多",
                        color = CA34E1D,
                        fontSize = 15.sp,
                    )
                    Spacer(Modifier.width(5.dp))
                    Image(
                        painter = painterResource(
                            if (expanded) R.drawable.arrow_red_up else R.drawable.arrow_red_down,
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(8.67.dp, 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // 每日黄历指南卡（fragment_almanac_main 的 etTodayAlmanac；官方由广告位下发，
        // 离线时标题仍为「每日黄历指南」，banner 区留白）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(White)
                .clickable(onClick = onOpenGuide)
                .padding(bottom = 12.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "每日黄历指南",
                    color = C2B2B2B,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 12.dp, top = 12.dp),
                )
                Spacer(Modifier.height(12.dp))
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .aspectRatio(315f / 120f),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ------------------------------------------------------------------ 标题行

@Composable
private fun DateTitleRow(
    date: SolarDate,
    isToday: Boolean,
    onPick: () -> Unit,
    onToday: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(25.dp)
            .padding(top = 6.dp),
    ) {
        // 官方 RelativeLayout 只把 title_gtime 居中，箭头紧跟文字右侧，故自定义 Layout 摆放。
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Text(
                    text = "%d年%02d月%02d日".format(date.year, date.month, date.day),
                    color = C666,
                    fontSize = 14.sp,
                    maxLines = 1,
                    modifier = Modifier.clickable(onClick = onPick),
                )
                Image(
                    painter = painterResource(R.drawable.huangli_time_arrow_down),
                    contentDescription = null,
                    modifier = Modifier
                        .size(7.dp, 4.dp)
                        .clickable(onClick = onPick),
                )
                if (!isToday) {
                    Image(
                        painter = painterResource(R.drawable.huangli_time_backtoday),
                        contentDescription = "回到今天",
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(onClick = onToday),
                    )
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val placeables = measurables.map { it.measure(Constraints()) }
            val text = placeables[0]
            val arrow = placeables[1]
            val textLeft = (width - text.width) / 2
            layout(width, height) {
                text.place(textLeft, (height - text.height) / 2)
                val gap3 = 3.dp.roundToPx()
                arrow.place(textLeft + text.width + gap3, (height - arrow.height) / 2)
                if (placeables.size > 2) {
                    val gap6 = 6.dp.roundToPx()
                    placeables[2].place(
                        textLeft + text.width + gap3 + arrow.width + gap6,
                        (height - placeables[2].height) / 2,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 大字农历

@Composable
private fun LunarHeader(
    detail: AlmanacDetail,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onHeaderClick: () -> Unit,
) {
    val day = detail.day
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.btn_huangli_left),
            contentDescription = "前一天",
            modifier = Modifier
                .width(32.dp)
                .height(40.dp)
                .clickable(onClick = onPrev),
        )
        Spacer(Modifier.width(20.dp))
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = calligraphy(day.lunarDisplay),
                fontFamily = CalligraphyFont,
                fontSize = 41.sp,
                color = CRed,
                maxLines = 1,
                modifier = Modifier.clickable(onClick = onHeaderClick),
            )
            day.solarTerm?.let { term ->
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(30.dp)
                        .backgroundNinePatch(R.drawable.jieqi_bg)
                        .clickable(onClick = onHeaderClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = term, color = White, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.width(20.dp))
        Image(
            painter = painterResource(R.drawable.btn_huangli_right),
            contentDescription = "后一天",
            modifier = Modifier
                .width(32.dp)
                .height(40.dp)
                .clickable(onClick = onNext),
        )
    }
}

// ------------------------------------------------------------------ 宜忌

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YiJiCard(
    detail: AlmanacDetail,
    onTermClick: (String) -> Unit,
    onSchedule: () -> Unit,
    onAsk: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Image(
            painter = painterResource(R.drawable.huangli_img_yi),
            contentDescription = null,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(5.dp))
        Column(Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                detail.yi.ifEmpty { listOf("暂无") }.forEach { Chip(it, C389929, onTermClick) }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                detail.ji.ifEmpty { listOf("暂无") }.forEach { Chip(it, C444444, onTermClick) }
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(
            modifier = Modifier.align(Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ImageButton56("日程", CE0433A, R.drawable.huangli_btn_ze, onSchedule)
            Spacer(Modifier.height(7.dp))
            ImageButton56("问问", CA34E1D, R.drawable.huangli_btn_ce, onAsk)
        }
    }
}

@Composable
private fun Chip(text: String, color: Color, onClick: (String) -> Unit) {
    if (text == "暂无") {
        Text(text = text, color = color, fontSize = 13.sp)
        return
    }
    Text(
        text = text,
        color = color,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = Modifier
            .borderHairline(color, 4.dp)
            .clickable { onClick(text) }
            .padding(start = 4.dp, end = 4.dp, bottom = 1.dp),
    )
}

@Composable
private fun ImageButton56(text: String, textColor: Color, @DrawableRes bg: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(56.dp)
            .height(28.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(bg),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Text(text = text, color = textColor, fontSize = 14.sp, maxLines = 1)
    }
}

// ------------------------------------------------------------------ 收听条

@Composable
private fun AudioBar(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .height(40.dp)
            .backgroundNinePatch(R.drawable.huangli_img_btn)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 官方 ivAudioAnimation 只在上层有音频数据时才做扫光/呼吸动画，静默态 alpha=0（仍占位）
            Image(
                painter = painterResource(R.drawable.home_almanac_audio_play),
                contentDescription = null,
                alpha = 0f,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(text = "今日宜忌，点击收听", color = White, fontSize = 14.sp, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ 黄历大卡

@Composable
private fun HuangLiItemCard(
    detail: AlmanacDetail,
    isToday: Boolean,
    nowHourIndex: Int,
    onOpenBaihua: () -> Unit,
    onOpenCompass: () -> Unit,
    onOpenShichen: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp)) {
        Text(
            text = "黄帝纪元" + ChineseYearText.of(detail.huangDiYear) + "年",
            color = C333,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenBaihua)
                .padding(vertical = 9.dp),
        )
        HLine(0.5.dp, C985F1C)
        HLine(2.dp, CC28237_50, top = 2.dp)

        Row(
            modifier = Modifier.fillMaxWidth().height(58.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuadCell("五行", detail.wuxing, Modifier.weight(1f))
            VLine(height = 14.dp)
            QuadCell("值神", detail.zhiShen, Modifier.weight(1f))
            VLine(height = 14.dp)
            QuadCell("冲煞", detail.chongSha, Modifier.weight(1f))
            VLine(height = 14.dp)
            QuadCell("星宿", detail.xingXiu.take(3), Modifier.weight(1f))
        }
        HLine(Hairline, CC28237_70)

        Row(Modifier.fillMaxWidth().height(74.dp)) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DirCell("财神", detail.directions.caiShen, Modifier.weight(1f), onOpenCompass)
                HLine(Hairline, CC28237_70)
                DirCell("喜神", detail.directions.xiShen, Modifier.weight(1f), onOpenCompass)
            }
            VLine(fill = true)
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onOpenCompass),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.huangli_img_luopan),
                    contentDescription = "罗盘",
                    modifier = Modifier.size(65.dp),
                )
            }
            VLine(fill = true)
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DirCell("福神", detail.directions.fuShen, Modifier.weight(1f), onOpenCompass)
                HLine(Hairline, CC28237_70)
                DirCell("阳贵", detail.directions.yangGui, Modifier.weight(1f), onOpenCompass)
            }
        }
        HLine(Hairline, CC28237_70)

        Row(Modifier.fillMaxWidth().height(163.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                DetailCell("今日胎神", detail.taiShen, Modifier.weight(59f), onOpenBaihua)
                HLine(Hairline, CC28237_70)
                DetailCell("吉神宜趋", wrapPairs(detail.jiShen, 3), Modifier.weight(104f), onOpenBaihua)
            }
            VLine(fill = true)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                DetailCell("彭祖百忌", pengZuLines(detail.pengZu), Modifier.weight(1f), onOpenBaihua, lineSpacing = 0f)
            }
            VLine(fill = true)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                DetailCell("建除十二神", detail.jianChuDay, Modifier.weight(59f), onOpenBaihua)
                HLine(Hairline, CC28237_70)
                DetailCell("凶神宜忌", wrapPairs(detail.xiongShen, 3), Modifier.weight(104f), onOpenBaihua)
            }
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp)) {
        HLine(Hairline, CC28237_70)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp, end = 5.dp, bottom = 5.dp)
                .clickable(onClick = onOpenShichen),
        ) {
            Text(
                text = "时辰\n宜忌",
                color = CRed,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                lineHeight = 26.2.sp,
                modifier = Modifier.padding(horizontal = 2.dp).align(Alignment.CenterVertically),
            )
            detail.shichen.take(12).forEachIndexed { index, row ->
                val highlight = isToday && index == nowHourIndex
                val color = if (highlight) CRed else C333
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(row.ganzhi.take(1), color = color, fontSize = 13.sp, lineHeight = 17.4.sp)
                    Text(row.ganzhi.drop(1).take(1), color = color, fontSize = 13.sp, lineHeight = 17.4.sp)
                    Text(if (row.lucky) "吉" else "凶", color = color, fontSize = 13.sp, lineHeight = 17.4.sp)
                }
            }
        }
        HLine(2.dp, CC28237_50)
        HLine(0.5.dp, C985F1C, top = 2.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(35.dp)
                .clickable(onClick = onOpenBaihua),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.icon_huangli_book),
                contentDescription = null,
                modifier = Modifier.size(19.dp, 13.67.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(text = "查看白话文", color = CA34E1D, fontSize = 15.sp)
        }
    }
    }
}

@Composable
private fun QuadCell(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = title, color = CRed, fontSize = 16.sp, maxLines = 1)
        Text(text = value, color = C333, fontSize = 15.sp, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
    }
}

@Composable
private fun DirCell(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier = modifier.fillMaxWidth().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, color = CC28237, fontSize = 16.sp, maxLines = 1)
            Spacer(Modifier.width(2.5.dp))
            Text(text = value, color = C333, fontSize = 15.sp, maxLines = 1)
        }
    }
}

@Composable
private fun DetailCell(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    lineSpacing: Float? = null,
) {
    Box(modifier = modifier.fillMaxWidth().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = title, color = CRed, fontSize = 16.sp, maxLines = 1)
            Text(
                text = value,
                color = C333,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                lineHeight = if (lineSpacing != null) 18.3.sp else 20.3.sp,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ 线条 / 背景

@Composable
private fun HLine(thickness: Dp, color: Color, top: Dp = 0.dp) {
    Column {
        if (top > 0.dp) Spacer(Modifier.height(top))
        Box(Modifier.fillMaxWidth().height(thickness).background(color))
    }
}

@Composable
private fun VLine(height: Dp = 0.dp, fill: Boolean = false) {
    if (fill) {
        Box(Modifier.width(Hairline).fillMaxHeight().background(CC28237_70))
    } else {
        Box(Modifier.width(Hairline).height(height).background(CC28237_70))
    }
}

/** 用官方 9-patch / 位图作为背景：NinePatchDrawable 由系统按拉伸标记绘制，与官方渲染一致。 */
@Composable
private fun Modifier.backgroundNinePatch(@DrawableRes id: Int): Modifier {
    val context = LocalContext.current
    return this.drawBehind {
        val drawable = ResourcesCompat.getDrawable(context.resources, id, context.theme) ?: return@drawBehind
        drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
        drawIntoCanvas { canvas -> drawable.draw(canvas.nativeCanvas) }
    }
}

@Composable
private fun NinePatchBox(
    @DrawableRes id: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.backgroundNinePatch(id)) { content() }
}

@Composable
private fun Modifier.borderHairline(color: Color, radius: Dp): Modifier {
    val density = LocalDensity.current
    val onePx = with(density) { 1.toDp() }
    return this
        .clip(RoundedCornerShape(radius))
        .then(Modifier.border(onePx, color, RoundedCornerShape(radius)))
}

// ------------------------------------------------------------------ 文本拼接（对齐 AlmanacView）

/** tv_year 文案：丙午年 己亥月 丙午日[属马] 周六 第48周 （官方末尾还带一个空格）。 */
private fun yearLine(detail: AlmanacDetail): String {
    val day = detail.day
    return buildString {
        append(day.ganzhi.year).append("年 ")
        append(day.ganzhi.month).append("月 ")
        append(day.ganzhi.day).append("日[属").append(day.zodiac).append("] ")
        append(day.weekName)
        append(" 第").append(day.weekOfYear).append("周 ")
    }
}

/** 吉神宜趋 / 凶神宜忌：按官方规则每行 2 词、最多 maxLines 行（多余丢弃）。 */
private fun wrapPairs(words: List<String>, maxLines: Int): String {
    if (words.isEmpty()) return "暂无"
    val take = words.take(maxLines * 2)
    return take.chunked(2).joinToString("\n") { it.joinToString(" ") }
}

/** 彭祖百忌：两句各对半劈开，拼成 4 行（AlmanacView.java:1492-1508）。 */
private fun pengZuLines(pengZu: String): String {
    val parts = pengZu.split(" ").filter { it.isNotBlank() }
    if (parts.size < 2) return pengZu
    val a = parts[0]
    val b = parts[1]
    if (a.isEmpty() || b.isEmpty()) return pengZu
    val ai = a.length / 2
    val bi = b.length / 2
    return listOf(a.substring(0, ai), a.substring(ai), b.substring(0, bi), b.substring(bi))
        .joinToString("\n")
}

/** 黄帝纪元中文数字（官方 h1.e()：逐位 + 位权，非标准读数）。 */
private object ChineseYearText {
    private val DIGITS = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    private val UNITS = arrayOf("", "十", "百", "千", "万", "十", "百", "千", "亿")

    fun of(value: Int): String {
        val s = value.toString()
        val sb = StringBuilder()
        for ((i, ch) in s.withIndex()) {
            val d = ch - '0'
            sb.append(DIGITS[d])
            if (d != 0) sb.append(UNITS[s.length - 1 - i])
        }
        return sb.toString()
    }
}

/** 用系统 TTS 朗读当日宜忌（官方为音频节目，此处用本地 TTS 兜底）。 */
private object AudioSpeaker {
    fun speak(context: android.content.Context, detail: AlmanacDetail) {
        val text = "农历${detail.day.lunarDisplay}。宜：${detail.yi.joinToString("，")}。忌：${detail.ji.joinToString("，")}。"
        runCatching {
            val tts = android.speech.tts.TextToSpeech(context) { }
            tts.language = java.util.Locale.CHINESE
            tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "almanac")
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tts.stop(); tts.shutdown() }, 25_000)
        }.onFailure {
            Toast.makeText(context, "朗读不可用", Toast.LENGTH_SHORT).show()
        }
    }
}
